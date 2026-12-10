package com.alma.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** Pantalla principal: la carita grande, el botón para despertarla y su diario. */
class MainActivity : Activity() {

    private lateinit var cara: TextView
    private lateinit var frase: TextView
    private lateinit var personalidad: TextView
    private lateinit var interruptor: Button
    private lateinit var bateriaBtn: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (24 * resources.displayMetrics.density).toInt()

        cara = TextView(this).apply { textSize = 120f; gravity = Gravity.CENTER }
        frase = TextView(this).apply {
            textSize = 20f; gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#2B2433"))
            setPadding(0, pad / 2, 0, pad / 2)
        }
        personalidad = TextView(this).apply {
            textSize = 15f; gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#5A4F6B"))
            setPadding(0, 0, 0, pad)
        }
        interruptor = Button(this).apply { setOnClickListener { alternar() } }
        val diario = Button(this).apply {
            text = "📔 Leer mi diario"
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Querido diario:")
                    .setMessage(Alma.diario(this@MainActivity))
                    .setPositiveButton("Cerrar", null)
                    .show()
            }
        }
        bateriaBtn = Button(this).apply {
            text = "🔋 Que Android no me duerma"
            setOnClickListener { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        }

        val raiz = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(pad, pad * 2, pad, pad)
            setBackgroundColor(Color.parseColor("#FFD84D"))
            listOf(cara, frase, personalidad, interruptor, diario, bateriaBtn).forEach {
                addView(it, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }
        }
        setContentView(raiz)
        pedirPermisos()
    }

    override fun onResume() {
        super.onResume()
        Alma.oyente = { emoji, texto ->
            runOnUiThread {
                cara.text = emoji
                frase.text = texto
                refrescar(soloBotones = true)
            }
        }
        refrescar()
    }

    override fun onPause() {
        super.onPause()
        Alma.oyente = null
    }

    private fun refrescar(soloBotones: Boolean = false) {
        if (!soloBotones) {
            if (AlmaService.activo) {
                cara.text = Alma.ultimoEmoji(this)
                frase.text = Alma.ultimaFrase(this)
            } else {
                cara.text = "😴"
                frase.text = "Estoy dormido. Despiértame para empezar a sentir."
            }
        }
        personalidad.text = "Me estoy volviendo: ${Alma.personalidad(this)}"
        interruptor.text = if (AlmaService.activo) "😴 Dormir a Alma" else "✨ Despertar a Alma"
        val pm = getSystemService(PowerManager::class.java)
        bateriaBtn.visibility =
            if (pm.isIgnoringBatteryOptimizations(packageName)) View.GONE else View.VISIBLE
    }

    private fun alternar() {
        val prefs = getSharedPreferences(Alma.PREFS, MODE_PRIVATE)
        val servicio = Intent(this, AlmaService::class.java)
        if (AlmaService.activo) {
            stopService(servicio)
            prefs.edit().putBoolean("encendido", false).apply()
        } else {
            startForegroundService(servicio)
            prefs.edit().putBoolean("encendido", true).apply()
        }
        interruptor.postDelayed({ refrescar() }, 400)
    }

    private fun pedirPermisos() {
        val faltan = buildList {
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            if (Build.VERSION.SDK_INT >= 29) add(Manifest.permission.ACTIVITY_RECOGNITION)
        }.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (faltan.isNotEmpty()) requestPermissions(faltan.toTypedArray(), 1)
    }
}
