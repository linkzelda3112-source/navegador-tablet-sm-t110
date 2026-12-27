package com.modojuego

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.hypot

/** Controles en pantalla con varios dedos a la vez. Las teclas usan la disposición RetroPad. */
class Controles(
    context: Context,
    private val psp: Boolean,
    private val tecla: (accion: Int, codigo: Int) -> Unit,
    private val palanca: (x: Float, y: Float) -> Unit,
    private val menu: () -> Unit,
) : View(context) {

    private companion object {
        const val PALANCA = 1
        const val CRUZ = 2
        const val BOTONES = 3
    }

    private class Boton(val texto: String, val codigo: Int, var x: Float = 0f, var y: Float = 0f, var r: Float = 0f)

    private val botones = listOf(
        Boton(if (psp) "△" else "X", KeyEvent.KEYCODE_BUTTON_X),
        Boton(if (psp) "○" else "A", KeyEvent.KEYCODE_BUTTON_A),
        Boton(if (psp) "✕" else "B", KeyEvent.KEYCODE_BUTTON_B),
        Boton(if (psp) "□" else "Y", KeyEvent.KEYCODE_BUTTON_Y),
        Boton("L", KeyEvent.KEYCODE_BUTTON_L1),
        Boton("R", KeyEvent.KEYCODE_BUTTON_R1),
        Boton("SELECT", KeyEvent.KEYCODE_BUTTON_SELECT),
        Boton("START", KeyEvent.KEYCODE_BUTTON_START),
        Boton("☰", 0),
    )
    private val pintura = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private var cruzX = 0f
    private var cruzY = 0f
    private var cruzR = 0f
    private var palX = 0f
    private var palY = 0f
    private var palR = 0f
    private var presionadas = emptySet<Int>()
    /** Cada dedo pertenece a la zona donde empezó, hasta que se levanta. */
    private val zonas = HashMap<Int, Int>()
    private var perillaX = 0f
    private var perillaY = 0f
    private var menuTocado = false

    var ocultos = false
        set(valor) {
            if (field != valor) {
                field = valor
                soltar()
                invalidate()
            }
        }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        val u = h / 10f
        cruzX = u * 2.2f
        cruzY = if (psp) h - u * 5.6f else h - u * 3f
        cruzR = u * 1.5f
        palX = u * 3.6f
        palY = h - u * 1.9f
        palR = u * 1.35f
        val cx = w - u * 2.4f
        val cy = h - u * 3.3f
        val d = u * 1.25f
        val pos = listOf(
            cx to cy - d, cx + d to cy, cx to cy + d, cx - d to cy,
            u * 1.4f to u * 1.3f, w - u * 1.4f to u * 1.3f,
            w / 2f - u * 1.2f to h - u * 0.8f, w / 2f + u * 1.2f to h - u * 0.8f,
            w / 2f to u * 0.8f,
        )
        botones.forEachIndexed { i, b ->
            b.x = pos[i].first
            b.y = pos[i].second
            b.r = if (i < 4) u * 0.7f else u * 0.65f
        }
    }

    override fun onDraw(c: Canvas) {
        if (ocultos) {
            dibujar(c, botones.last())
            return
        }
        botones.forEach { dibujar(c, it) }
        val g = cruzR / 3f
        // Cada flecha se enciende al tocarla.
        fun flecha(codigo: Int, l: Float, t: Float, r: Float, b: Float) {
            pintura.color = color(codigo in presionadas)
            c.drawRect(l, t, r, b, pintura)
        }
        flecha(KeyEvent.KEYCODE_DPAD_UP, cruzX - g, cruzY - cruzR, cruzX + g, cruzY - g)
        flecha(KeyEvent.KEYCODE_DPAD_DOWN, cruzX - g, cruzY + g, cruzX + g, cruzY + cruzR)
        flecha(KeyEvent.KEYCODE_DPAD_LEFT, cruzX - cruzR, cruzY - g, cruzX - g, cruzY + g)
        flecha(KeyEvent.KEYCODE_DPAD_RIGHT, cruzX + g, cruzY - g, cruzX + cruzR, cruzY + g)
        pintura.color = color(false)
        c.drawRect(cruzX - g, cruzY - g, cruzX + g, cruzY + g, pintura)
        if (psp) {
            // Palanca: base fija y perilla que se mueve con el dedo.
            val enUso = perillaX != 0f || perillaY != 0f
            pintura.color = Color.argb(50, 255, 255, 255)
            c.drawCircle(palX, palY, palR, pintura)
            pintura.style = Paint.Style.STROKE
            pintura.strokeWidth = palR * 0.07f
            pintura.color = Color.argb(160, 255, 255, 255)
            c.drawCircle(palX, palY, palR, pintura)
            pintura.style = Paint.Style.FILL
            val x = palX + perillaX * palR * 0.75f
            val y = palY + perillaY * palR * 0.75f
            pintura.color = if (enUso) Color.argb(230, 0, 229, 255) else Color.argb(150, 255, 255, 255)
            c.drawCircle(x, y, palR * 0.55f, pintura)
        }
    }

    private fun color(encendido: Boolean) =
        if (encendido) Color.argb(220, 0, 229, 255) else Color.argb(60, 255, 255, 255)

    private fun dibujar(c: Canvas, b: Boton) {
        pintura.color = color(b.codigo in presionadas)
        c.drawCircle(b.x, b.y, b.r, pintura)
        pintura.color = Color.argb(200, 255, 255, 255)
        pintura.textSize = if (b.texto.length > 2) b.r * 0.45f else b.r * 0.9f
        c.drawText(b.texto, b.x, b.y + pintura.textSize / 3f, pintura)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val accion = e.actionMasked
        val nuevas = mutableSetOf<Int>()
        var px = 0f
        var py = 0f
        var enMenu = false
        for (i in 0 until e.pointerCount) {
            val levantado = accion == MotionEvent.ACTION_UP || accion == MotionEvent.ACTION_CANCEL ||
                (accion == MotionEvent.ACTION_POINTER_UP && i == e.actionIndex)
            if (levantado) continue
            val x = e.getX(i)
            val y = e.getY(i)
            val m = botones.last()
            if (hypot(x - m.x, y - m.y) < m.r * 1.3f) enMenu = true
            if (ocultos) continue
            val id = e.getPointerId(i)
            val tocando = (accion == MotionEvent.ACTION_DOWN || accion == MotionEvent.ACTION_POINTER_DOWN) &&
                i == e.actionIndex
            if (tocando) {
                zonas[id] = when {
                    psp && hypot(x - palX, y - palY) < palR * 1.5f -> PALANCA
                    abs(x - cruzX) < cruzR * 1.2f && abs(y - cruzY) < cruzR * 1.2f -> CRUZ
                    else -> BOTONES
                }
            }
            when (zonas[id]) {
                PALANCA -> {
                    // La palanca sigue al dedo aunque se salga del círculo.
                    val dx = (x - palX) / palR
                    val dy = (y - palY) / palR
                    val largo = maxOf(hypot(dx, dy), 1f)
                    px = dx / largo
                    py = dy / largo
                }
                CRUZ -> {
                    val dx = x - cruzX
                    val dy = y - cruzY
                    if (dx < -cruzR / 3f) nuevas.add(KeyEvent.KEYCODE_DPAD_LEFT)
                    if (dx > cruzR / 3f) nuevas.add(KeyEvent.KEYCODE_DPAD_RIGHT)
                    if (dy < -cruzR / 3f) nuevas.add(KeyEvent.KEYCODE_DPAD_UP)
                    if (dy > cruzR / 3f) nuevas.add(KeyEvent.KEYCODE_DPAD_DOWN)
                }
                BOTONES -> botones.forEach {
                    if (it.codigo != 0 && hypot(x - it.x, y - it.y) < it.r * 1.25f) nuevas.add(it.codigo)
                }
            }
        }
        when (accion) {
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> zonas.clear()
            MotionEvent.ACTION_POINTER_UP -> zonas.remove(e.getPointerId(e.actionIndex))
        }
        perillaX = px
        perillaY = py
        // El menú se abre al soltar.
        if (enMenu) menuTocado = true
        else if (menuTocado) {
            menuTocado = false
            menu()
        }
        (nuevas - presionadas).forEach { tecla(KeyEvent.ACTION_DOWN, it) }
        (presionadas - nuevas).forEach { tecla(KeyEvent.ACTION_UP, it) }
        presionadas = nuevas
        if (psp) palanca(px, py)
        invalidate()
        return true
    }

    private fun soltar() {
        presionadas.forEach { tecla(KeyEvent.ACTION_UP, it) }
        presionadas = emptySet()
        zonas.clear()
        perillaX = 0f
        perillaY = 0f
        if (psp) palanca(0f, 0f)
    }
}
