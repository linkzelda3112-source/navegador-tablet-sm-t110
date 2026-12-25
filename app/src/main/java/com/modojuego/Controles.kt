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
        cruzY = if (psp) h - u * 5f else h - u * 3f
        cruzR = u * 1.6f
        palX = u * 3.2f
        palY = h - u * 1.8f
        palR = u * 1.3f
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
        pintura.color = Color.argb(60, 255, 255, 255)
        val g = cruzR / 3f
        c.drawRect(cruzX - g, cruzY - cruzR, cruzX + g, cruzY + cruzR, pintura)
        c.drawRect(cruzX - cruzR, cruzY - g, cruzX - g, cruzY + g, pintura)
        c.drawRect(cruzX + g, cruzY - g, cruzX + cruzR, cruzY + g, pintura)
        if (psp) {
            c.drawCircle(palX, palY, palR, pintura)
            c.drawCircle(palX, palY, palR / 2.2f, pintura)
        }
    }

    private fun dibujar(c: Canvas, b: Boton) {
        pintura.color = Color.argb(if (b.codigo in presionadas) 150 else 60, 255, 255, 255)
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
            botones.forEach { if (it.codigo != 0 && hypot(x - it.x, y - it.y) < it.r * 1.25f) nuevas.add(it.codigo) }
            val dx = x - cruzX
            val dy = y - cruzY
            if (abs(dx) < cruzR * 1.3f && abs(dy) < cruzR * 1.3f) {
                if (dx < -cruzR / 3f) nuevas.add(KeyEvent.KEYCODE_DPAD_LEFT)
                if (dx > cruzR / 3f) nuevas.add(KeyEvent.KEYCODE_DPAD_RIGHT)
                if (dy < -cruzR / 3f) nuevas.add(KeyEvent.KEYCODE_DPAD_UP)
                if (dy > cruzR / 3f) nuevas.add(KeyEvent.KEYCODE_DPAD_DOWN)
            }
            if (psp && hypot(x - palX, y - palY) < palR * 1.4f) {
                px = ((x - palX) / palR).coerceIn(-1f, 1f)
                py = ((y - palY) / palR).coerceIn(-1f, 1f)
            }
        }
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
        if (psp) palanca(0f, 0f)
    }
}
