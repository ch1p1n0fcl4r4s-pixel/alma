package com.alma.app

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import java.util.Calendar

private const val HORA = 60 * 60_000L

/**
 * Servicio en primer plano: mantiene a Alma "viva" aunque cierres la app.
 * Android obliga a mostrar una notificación fija; la usamos como la carita de Alma.
 */
class AlmaService : Service() {

    private lateinit var sentidos: Sentidos
    private var wakeLock: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())

    private var pantallaApagadaDesde = 0L
    private var bateriaAnterior = -1
    private var cargando = false

    private val receptor = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_POWER_CONNECTED -> Alma.reaccionar(Reaccion.COMIENDO)
                Intent.ACTION_POWER_DISCONNECTED -> Alma.reaccionar(Reaccion.DESCONECTADO)
                Intent.ACTION_BATTERY_CHANGED -> revisarBateria(i)
                Intent.ACTION_SCREEN_OFF -> pantallaApagadaDesde = System.currentTimeMillis()
                Intent.ACTION_USER_PRESENT -> alDesbloquear()
            }
        }
    }

    /** Revisión cada 10 minutos: desvelo, soledad y hambre. */
    private val revision = object : Runnable {
        override fun run() {
            revisar()
            handler.postDelayed(this, 10 * 60_000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        activo = true
        Alma.iniciar(this)

        val n = notificacion(this, "🙂", "Despertando…")
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(ID, n)
        }

        mantenerDespierto()
        sentidos = Sentidos(this).also { it.encender() }

        val filtro = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(receptor, filtro, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(receptor, filtro)
        }

        handler.postDelayed(revision, 10 * 60_000L)
        Alma.reaccionar(Reaccion.FELIZ)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == DETENER) {
            getSharedPreferences(Alma.PREFS, MODE_PRIVATE).edit().putBoolean("encendido", false).apply()
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY   // si Android lo mata, que lo vuelva a levantar
    }

    override fun onDestroy() {
        activo = false
        handler.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(receptor) }
        sentidos.apagar()
        wakeLock?.let { if (it.isHeld) it.release() }
        Alma.oyente?.invoke("😴", "Me fui a dormir. Despiértame cuando quieras.")
        Alma.detener()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    // ---------- Lógica ----------

    private fun revisarBateria(i: Intent) {
        val nivel = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val escala = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (nivel < 0 || escala <= 0) return
        val pct = nivel * 100 / escala
        cargando = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0

        if (bateriaAnterior >= 0) {
            if (!cargando && pct <= 15 && bateriaAnterior > 15) Alma.reaccionar(Reaccion.HAMBRE)
            if (!cargando && pct <= 5 && bateriaAnterior > 5) Alma.reaccionar(Reaccion.APAGANDOSE)
            if (cargando && pct >= 100 && bateriaAnterior < 100) Alma.reaccionar(Reaccion.LLENO)
        }
        bateriaAnterior = pct
        Alma.bateria = pct
    }

    private fun alDesbloquear() {
        val ahora = System.currentTimeMillis()
        val hora = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (pantallaApagadaDesde > 0 && ahora - pantallaApagadaDesde > 3 * HORA) {
            Alma.reaccionar(Reaccion.REENCUENTRO)
        } else if (hora in 0..4) {
            Alma.reaccionar(Reaccion.DESVELADO)
        }
        pantallaApagadaDesde = 0L
    }

    private fun revisar() {
        val pm = getSystemService(PowerManager::class.java)
        val ahora = System.currentTimeMillis()
        val hora = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)

        // Usando el celular de madrugada
        if (pm.isInteractive && hora in 0..4) Alma.reaccionar(Reaccion.DESVELADO)

        // Más de 3 horas sin usarlo (solo de día, para no hablar en la noche)
        if (!pm.isInteractive && pantallaApagadaDesde > 0 &&
            ahora - pantallaApagadaDesde > 3 * HORA && hora in 9..21 && !sentidos.bocaAbajo
        ) Alma.reaccionar(Reaccion.SOLO)

        // Recordatorio de hambre
        if (Alma.bateria in 0..15 && !cargando) Alma.reaccionar(Reaccion.HAMBRE)
    }

    /** Sin esto, los sensores se pausan cuando la pantalla se apaga. Gasta un poco más de batería. */
    @SuppressLint("WakelockTimeout")
    private fun mantenerDespierto() {
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Alma::sentidos")
            .apply { acquire() }
    }

    companion object {
        const val ID = 7
        const val CANAL = "alma"
        const val DETENER = "com.alma.app.DETENER"

        @Volatile
        var activo = false

        fun notificacion(c: Context, emoji: String, texto: String): Notification {
            val nm = c.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CANAL) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CANAL, "Cómo se siente tu celular", NotificationManager.IMPORTANCE_LOW)
                        .apply { setShowBadge(false) }
                )
            }
            val abrir = PendingIntent.getActivity(
                c, 0, Intent(c, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val dormir = PendingIntent.getService(
                c, 1, Intent(c, AlmaService::class.java).setAction(DETENER),
                PendingIntent.FLAG_IMMUTABLE
            )
            return Notification.Builder(c, CANAL)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle("$emoji  Alma")
                .setContentText(texto)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(abrir)
                .addAction(Notification.Action.Builder(null as Icon?, "Dormir a Alma", dormir).build())
                .build()
        }

        fun actualizar(c: Context, emoji: String, texto: String) {
            if (!activo) return
            c.getSystemService(NotificationManager::class.java).notify(ID, notificacion(c, emoji, texto))
        }
    }
}

/** Si Alma estaba despierta, vuelve a despertar cuando se reinicia el teléfono. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action != Intent.ACTION_BOOT_COMPLETED) return
        val encendido = c.getSharedPreferences(Alma.PREFS, Context.MODE_PRIVATE).getBoolean("encendido", false)
        if (encendido) c.startForegroundService(Intent(c, AlmaService::class.java))
    }
}
