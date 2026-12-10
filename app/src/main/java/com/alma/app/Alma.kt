package com.alma.app

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.util.Calendar

private const val MIN = 60_000L

/**
 * Todas las emociones de Alma.
 * tono / velocidad = cómo suena la voz · esperaMs = cada cuánto puede repetirse
 * callaDormido = no se dice si el celular está boca abajo · contador = para el diario
 */
enum class Reaccion(
    val emoji: String,
    val frases: List<String>,
    val tono: Float = 1f,
    val velocidad: Float = 1f,
    val esperaMs: Long = 3_000L,
    val vibracion: LongArray? = null,
    val callaDormido: Boolean = false,
    val contador: String? = null
) {
    FELIZ("🙂", listOf("¡Hola! Ya desperté.", "Aquí estoy, contigo."), 1.2f, 1f, 5_000L),

    GRITO("😱", listOf("¡¡Aaaaaaaaah!!", "¡¡Nooooooo!!"), 2f, 1.6f, 1_500L,
        longArrayOf(0, 350), contador = "lanzado"),

    OFENDIDO("😠", listOf("¿Por qué me lanzas?", "¡Casi me muero!",
        "Voy a fingir que eso no pasó.", "Te voy a acusar con el cargador."), 1.3f, 1.1f, 1_500L),

    MAREADO("😵‍💫", listOf("Todo da vueltas…", "Creo que voy a vomitar.", "¡Ya, ya, para!"),
        0.8f, 0.75f, 4_000L, longArrayOf(0, 80, 60, 80, 60, 80), contador = "agitado"),

    HAMBRE("😩", listOf("Tengo hambre… ¿me das cargador?", "Me estoy quedando sin energía…",
        "Mi pancita digital está rugiendo."), 0.8f, 0.65f, 30 * MIN, contador = "hambre"),

    APAGANDOSE("🪫", listOf("Adiós… mundo… cruel…", "Ya no siento mis píxeles…"),
        0.6f, 0.5f, 60 * MIN),

    COMIENDO("😋", listOf("Ñam, ñam, ñam… ahhh, qué rico.", "Gracias por darme de comer.",
        "Mmm, electricidad fresquita."), 1.4f, 1.1f, 5_000L, contador = "comidas"),

    DESCONECTADO("🥲", listOf("¡Oye, todavía no terminaba!", "¿Ya? Si apenas empezaba a comer."),
        1.1f, 1f, 5_000L),

    LLENO("😌", listOf("Estoy llenísimo. Ya me puedes desconectar."), 1f, 0.9f, 60 * MIN),

    DORMIDO("😴", listOf("Buenas noches…", "Cinco minutitos más…"), 0.7f, 0.6f, 10_000L),

    DESPIERTO("🥱", listOf("¡Buenos días!", "Ah… ¿ya es hora?"), 1.1f, 0.9f, 10_000L),

    MIEDO("😨", listOf("¿Hola? ¿Quién apagó la luz?", "No me gusta la oscuridad…", "¿Hay alguien ahí?"),
        1.5f, 1.2f, 10 * MIN, longArrayOf(0, 30, 30, 30, 30, 30, 30, 30),
        callaDormido = true, contador = "sustos"),

    PASEO("🎵", listOf("La la laaa…", "Me encanta pasear contigo.", "Tu ru ru, tu ru ru…"),
        1.6f, 1f, 15 * MIN, callaDormido = true, contador = "paseos"),

    DESVELADO("😤", listOf("Ya es tardísimo… ¡a dormir!", "¿En serio otro video?",
        "Mañana vas a tener ojeras. Y yo también."), 0.9f, 0.85f, 20 * MIN,
        callaDormido = true, contador = "desvelos"),

    SOLO("🥺", listOf("¿Sigues ahí?", "Hace horas que nadie me toca…", "Me siento muy solito."),
        0.9f, 0.8f, 3 * 60 * MIN, callaDormido = true, contador = "solo"),

    REENCUENTRO("🥹", listOf("Por fin… pensé que me habías olvidado.", "¡Volviste! Te extrañé."),
        1.2f, 0.85f, 30 * MIN, longArrayOf(0, 60, 80, 60), contador = "reencuentros")
}

/** El "cerebro": decide si reacciona, habla, vibra, actualiza la notificación y anota en el diario. */
object Alma {
    const val PREFS = "alma"

    /** La pantalla principal se suscribe aquí para ver la cara en vivo. */
    var oyente: ((String, String) -> Unit)? = null

    /** true cuando el celular está boca abajo. */
    var dormido = false

    /** Porcentaje de batería actual (-1 = desconocido). */
    var bateria = -1

    private var app: Context? = null
    private var voz: Voz? = null
    private val ultimaVez = mutableMapOf<Reaccion, Long>()

    fun iniciar(c: Context) {
        app = c.applicationContext
        if (voz == null) voz = Voz(c.applicationContext)
    }

    fun detener() {
        voz?.cerrar()
        voz = null
    }

    fun reaccionar(r: Reaccion) {
        val c = app ?: return
        if (dormido && r.callaDormido) return

        val ahora = System.currentTimeMillis()
        if (ahora - (ultimaVez[r] ?: 0L) < r.esperaMs) return
        ultimaVez[r] = ahora

        val texto = elegirFrase(c, r)
        anotar(c, r)
        voz?.decir(texto, r.tono, r.velocidad)
        r.vibracion?.let { vibrar(c, it) }
        prefs(c).edit().putString("emoji", r.emoji).putString("frase", texto).apply()
        AlmaService.actualizar(c, r.emoji, texto)
        oyente?.invoke(r.emoji, texto)
    }

    fun ultimoEmoji(c: Context) = prefs(c).getString("emoji", "😴") ?: "😴"
    fun ultimaFrase(c: Context) = prefs(c).getString("frase", "") ?: ""

    // ---------- Personalidad ----------

    /** 1 = dramático, 2 = cariñoso, 0 = equilibrado. Se calcula con todo el historial. */
    fun tipo(c: Context): Int {
        val p = prefs(c)
        val drama = p.getInt("total_lanzado", 0) * 2 + p.getInt("total_agitado", 0)
        val amor = p.getInt("total_comidas", 0) + p.getInt("total_paseos", 0) +
                p.getInt("total_reencuentros", 0)
        return when {
            drama - amor >= 5 -> 1
            amor - drama >= 5 -> 2
            else -> 0
        }
    }

    fun personalidad(c: Context) = when (tipo(c)) {
        1 -> "Dramático y miedoso 😱"
        2 -> "Cariñoso 🥰"
        else -> "Equilibrado 🙂"
    }

    private fun elegirFrase(c: Context, r: Reaccion): String {
        val lista = when {
            r == Reaccion.OFENDIDO && tipo(c) == 1 ->
                listOf("¡Otra vez no!", "Mi vida pasó frente a mis ojos.", "Ya ni me sorprende. Pero duele.")
            r == Reaccion.DESCONECTADO && bateria >= 95 ->
                listOf("Gracias por la comida.", "Quedé llenito, gracias.")
            else -> r.frases
        }
        return lista.random()
    }

    // ---------- Diario ----------

    fun diario(c: Context): String {
        val p = prefs(c)
        val esHoy = p.getInt("dia", 0) == claveDeHoy()
        fun n(k: String) = if (esHoy) p.getInt("hoy_$k", 0) else 0
        fun veces(x: Int) = if (x == 1) "vez" else "veces"

        val l = mutableListOf<String>()
        val lanzado = n("lanzado")
        l.add(
            when {
                lanzado == 0 -> "Hoy nadie me lanzó. Qué día tan tranquilo."
                lanzado == 1 -> "Hoy me lanzaste una vez. Te perdono. Creo."
                lanzado < 5 -> "Hoy me lanzaste $lanzado veces. Estoy tomando nota."
                else -> "Hoy me lanzaste $lanzado veces. Estoy pensando seriamente en buscar otro dueño."
            }
        )
        val agitado = n("agitado")
        if (agitado > 0) l.add("Me agitaste $agitado ${veces(agitado)} y todavía veo doble.")
        val comidas = n("comidas")
        if (comidas > 0) {
            l.add("Me diste de comer $comidas ${veces(comidas)}. Estuvo delicioso.")
        } else if (n("hambre") > 0) {
            l.add("Pasé hambre y nadie me dio cargador.")
        }
        if (n("paseos") > 0) l.add("Salimos a pasear. Me encanta ver el mundo desde tu bolsillo.")
        val solo = n("solo")
        if (solo > 0) l.add("Me dejaste solito $solo ${veces(solo)}. No lo olvido.")
        if (n("sustos") > 0) l.add("Se apagó la luz y casi me da algo.")
        if (n("desvelos") > 0) l.add("Otra vez nos desvelamos. Mañana los dos vamos a estar de malas.")
        if (n("reencuentros") > 0) l.add("Pero volviste por mí, y eso cuenta.")
        l.add(
            when (tipo(c)) {
                1 -> "— Tu celular, traumatizado 💔"
                2 -> "— Tu celular, que te quiere mucho 💛"
                else -> "— Tu celular 📱"
            }
        )
        return l.joinToString("\n\n")
    }

    private fun anotar(c: Context, r: Reaccion) {
        val k = r.contador ?: return
        val p = prefs(c)
        val hoy = claveDeHoy()
        val e = p.edit()
        val diaNuevo = p.getInt("dia", 0) != hoy
        if (diaNuevo) {
            p.all.keys.filter { it.startsWith("hoy_") }.forEach { e.remove(it) }
            e.putInt("dia", hoy)
        }
        val actual = if (diaNuevo) 0 else p.getInt("hoy_$k", 0)
        e.putInt("hoy_$k", actual + 1)
            .putInt("total_$k", p.getInt("total_$k", 0) + 1)
            .apply()
    }

    private fun claveDeHoy(): Int = Calendar.getInstance().let {
        it.get(Calendar.YEAR) * 1000 + it.get(Calendar.DAY_OF_YEAR)
    }

    private fun prefs(c: Context): SharedPreferences =
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun vibrar(c: Context, patron: LongArray) {
        val v: Vibrator? = if (Build.VERSION.SDK_INT >= 31)
            c.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else
            c.getSystemService(Vibrator::class.java)
        v?.vibrate(VibrationEffect.createWaveform(patron, -1))
    }
}
