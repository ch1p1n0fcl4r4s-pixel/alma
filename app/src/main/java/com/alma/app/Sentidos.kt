package com.alma.app

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Los "sentidos" de Alma: lee los sensores y traduce lo que pasa en emociones.
 *
 *  - Caída libre (acelerómetro ≈ 0 durante 120 ms)  → GRITO y, al caer, OFENDIDO
 *  - Sacudidas fuertes repetidas                       → MAREADO
 *  - Pantalla hacia abajo 3 s                          → DORMIDO / al voltearlo, DESPIERTO
 *  - La luz baja de golpe (sin estar en el bolsillo)   → MIEDO
 *  - Muchos pasos seguidos                             → PASEO
 */
class Sentidos(context: Context) : SensorEventListener {

    private val sm = context.getSystemService(SensorManager::class.java)
    private val handler = Handler(Looper.getMainLooper())

    var bocaAbajo = false
        private set

    // Caída libre
    private var inicioCaida = 0L
    private var cayendo = false
    private var ultimaCaida = 0L

    // Agitado
    private val picos = ArrayDeque<Long>()
    private var ultimoPico = 0L

    // Boca abajo (gravedad filtrada)
    private val g = floatArrayOf(0f, 0f, SensorManager.GRAVITY_EARTH)
    private var desdeBocaAbajo = 0L
    private var desdeBocaArriba = 0L

    // Luz y proximidad
    private var cerca = false
    private var luzAnterior = -1f

    // Pasos
    private val pasos = ArrayDeque<Long>()
    private var ultimoPaso = 0L

    fun encender() {
        sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)   // ~50 lecturas por segundo
        }
        listOf(Sensor.TYPE_LIGHT, Sensor.TYPE_PROXIMITY, Sensor.TYPE_STEP_DETECTOR).forEach { tipo ->
            sm.getDefaultSensor(tipo)?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        }
    }

    fun apagar() {
        sm.unregisterListener(this)
        handler.removeCallbacksAndMessages(null)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onSensorChanged(e: SensorEvent) {
        val ahora = SystemClock.elapsedRealtime()
        when (e.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> acelerometro(e.values, ahora)
            Sensor.TYPE_PROXIMITY -> cerca = e.values[0] < e.sensor.maximumRange
            Sensor.TYPE_LIGHT -> luz(e.values[0])
            Sensor.TYPE_STEP_DETECTOR -> paso(ahora)
        }
    }

    private fun acelerometro(v: FloatArray, ahora: Long) {
        val x = v[0]; val y = v[1]; val z = v[2]
        val m = sqrt(x * x + y * y + z * z)

        // 1) CAÍDA LIBRE: mientras vuela, el acelerómetro marca casi 0
        if (m < 2.5f) {
            if (inicioCaida == 0L) inicioCaida = ahora
            else if (!cayendo && ahora - inicioCaida > 120) {
                cayendo = true
                ultimaCaida = ahora
                Alma.reaccionar(Reaccion.GRITO)
            }
        } else {
            if (cayendo) {
                cayendo = false
                handler.postDelayed({ Alma.reaccionar(Reaccion.OFENDIDO) }, 900)
            }
            inicioCaida = 0L
        }

        // 2) AGITADO: 4 golpes fuertes en menos de 1.2 s (ignorando el impacto de una caída)
        val fuerza = abs(m - SensorManager.GRAVITY_EARTH)
        if (fuerza > 13f && ahora - ultimaCaida > 2_500 && ahora - ultimoPico > 120) {
            ultimoPico = ahora
            picos.addLast(ahora)
            while (picos.isNotEmpty() && ahora - picos.first() > 1_200) picos.removeFirst()
            if (picos.size >= 4) {
                picos.clear()
                Alma.reaccionar(Reaccion.MAREADO)
            }
        }

        // 3) BOCA ABAJO: filtramos para quedarnos solo con la gravedad
        for (i in 0..2) g[i] = 0.9f * g[i] + 0.1f * v[i]
        val abajo = g[2] < -8.5f && abs(g[0]) < 2.5f && abs(g[1]) < 2.5f
        val arriba = g[2] > 3f

        if (abajo) {
            desdeBocaArriba = 0L
            if (desdeBocaAbajo == 0L) desdeBocaAbajo = ahora
            if (!bocaAbajo && ahora - desdeBocaAbajo > 3_000) {
                bocaAbajo = true
                Alma.dormido = true
                Alma.reaccionar(Reaccion.DORMIDO)
            }
        } else {
            desdeBocaAbajo = 0L
            if (bocaAbajo && arriba) {
                if (desdeBocaArriba == 0L) desdeBocaArriba = ahora
                if (ahora - desdeBocaArriba > 1_000) {
                    bocaAbajo = false
                    desdeBocaArriba = 0L
                    Alma.dormido = false
                    Alma.reaccionar(Reaccion.DESPIERTO)
                }
            }
        }
    }

    // 4) MIEDO: la luz pasa de normal a casi nada, y no está en el bolsillo ni caminando
    private fun luz(lux: Float) {
        val caminandoHacePoco = SystemClock.elapsedRealtime() - ultimoPaso < 60_000
        if (luzAnterior >= 30f && lux < 3f && !cerca && !bocaAbajo && !caminandoHacePoco) {
            Alma.reaccionar(Reaccion.MIEDO)
        }
        luzAnterior = lux
    }

    // 5) PASEO: 10 pasos en menos de 10 segundos
    private fun paso(ahora: Long) {
        ultimoPaso = ahora
        pasos.addLast(ahora)
        while (pasos.isNotEmpty() && ahora - pasos.first() > 10_000) pasos.removeFirst()
        if (pasos.size >= 10) Alma.reaccionar(Reaccion.PASEO)
    }
}
