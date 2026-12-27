package com.modojuego

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.os.Process
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.GLRetroViewData
import com.swordfish.libretrodroid.Variable
import kotlinx.coroutines.launch
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/** Ejecuta un juego con el núcleo incluido. Vive en su propio proceso. */
class EmuActivity : ComponentActivity() {
    private var vista: GLRetroView? = null
    private lateinit var controles: Controles
    private lateinit var clave: String
    private var listo = false
    private val presionados = HashSet<Int>()

    private val carpetaSaves get() = File(filesDir, "saves").apply { mkdirs() }
    private val archivoSram get() = File(carpetaSaves, "$clave.srm")
    private val archivoEstado get() = File(carpetaSaves, "$clave.state")

    override fun onCreate(estado: Bundle?) {
        super.onCreate(estado)
        val ruta = intent.getStringExtra("ruta")
        val sistema = Sistemas.porId(intent.getStringExtra("sistema") ?: "")
        if (ruta == null || sistema == null || !File(ruta).canRead()) {
            fallo("No se puede leer el juego. ¿Lo moviste o falta el permiso de archivos?")
            return
        }
        val nucleo = File(applicationInfo.nativeLibraryDir, Sistemas.libreria(sistema))
        if (!nucleo.exists()) {
            fallo("Falta el núcleo de ${sistema.nombre} (se necesita un teléfono de 64 bits).")
            return
        }
        clave = sistema.id + "-" + MessageDigest.getInstance("MD5").digest(ruta.toByteArray())
            .joinToString("") { "%02x".format(it) }

        val carpetaSistema = File(filesDir, "system").apply { mkdirs() }
        if (sistema.id == "psp" && !prepararPsp(carpetaSistema)) return

        val datos = GLRetroViewData(this).apply {
            coreFilePath = nucleo.absolutePath
            gameFilePath = ruta
            systemDirectory = carpetaSistema.absolutePath
            savesDirectory = carpetaSaves.absolutePath
            saveRAMState = if (archivoSram.exists()) archivoSram.readBytes() else null
            if (sistema.id == "psp") {
                variables = ajustes(perfil())
            }
        }

        val juego = GLRetroView(this, datos)
        vista = juego
        lifecycle.addObserver(juego)
        controles = Controles(
            this, sistema.id == "psp",
            { accion, codigo -> juego.sendKeyEvent(accion, codigo) },
            { x, y -> juego.sendMotionEvent(GLRetroView.MOTION_SOURCE_ANALOG_LEFT, x, y) },
            ::menuPausa,
        )
        val raiz = FrameLayout(this)
        raiz.addView(juego, FrameLayout.LayoutParams(-1, -1, android.view.Gravity.CENTER))
        raiz.addView(controles, FrameLayout.LayoutParams(-1, -1))
        setContentView(raiz)

        lifecycleScope.launch { juego.getGLRetroEvents().collect { if (it is GLRetroView.GLRetroEvents.FrameRendered) listo = true } }
        lifecycleScope.launch {
            juego.getGLRetroErrors().collect { fallo("El emulador no pudo abrir este juego (error $it).") }
        }
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = menuPausa()
        })
    }

    /** 0 = calidad, 1 = fluido, 2 = máximo rendimiento. Se guarda por juego. */
    private fun perfil() = Datos.prefs(this).getInt("perfil-$clave", 1)

    private fun ajustes(p: Int): Array<Variable> {
        val maximo = p == 2
        return mapOf(
            "ppsspp_cpu_core" to "JIT",
            "ppsspp_fast_memory" to "enabled",
            "ppsspp_internal_resolution" to if (p == 0) "960x544" else "480x272",
            "ppsspp_frameskip" to if (maximo) "2" else "disabled",
            "ppsspp_auto_frameskip" to if (maximo) "enabled" else "disabled",
            "ppsspp_skip_gpu_readbacks" to if (maximo) "enabled" else "disabled",
            "ppsspp_lower_resolution_for_effects" to if (maximo) "Aggressive" else "disabled",
            "ppsspp_texture_scaling_level" to "disabled",
            "ppsspp_texture_anisotropic_filtering" to if (p == 0) "16x" else "disabled",
            "ppsspp_inflight_frames" to if (maximo) "Up to 2" else "Up to 1",
        ).map { Variable(it.key, it.value) }.toTypedArray()
    }

    /** Copia una sola vez los archivos que PPSSPP necesita (fuentes, flash0...). */
    private fun prepararPsp(sistema: File): Boolean {
        val marca = File(sistema, "ppsspp.ok")
        if (marca.exists()) return true
        return try {
            ZipInputStream(assets.open("PPSSPP.zip")).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    val destino = File(sistema, e.name)
                    require(destino.canonicalPath.startsWith(sistema.canonicalPath + File.separator))
                    if (e.isDirectory) destino.mkdirs() else {
                        destino.parentFile?.mkdirs()
                        destino.outputStream().use { zip.copyTo(it) }
                    }
                }
            }
            marca.createNewFile()
            true
        } catch (e: Exception) {
            fallo("No se pudieron preparar los archivos de PSP: ${e.message}")
            false
        }
    }

    private fun fallo(mensaje: String) {
        Toast.makeText(this, mensaje, Toast.LENGTH_LONG).show()
        finish()
    }

    private fun guardarSram() {
        val v = vista ?: return
        if (!listo) return
        try {
            val datos = v.serializeSRAM()
            if (datos.isNotEmpty()) archivoSram.writeBytes(datos)
        } catch (e: Exception) {
            Toast.makeText(this, "No se pudo guardar la partida: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun menuPausa() {
        val v = vista ?: return
        val psp = intent.getStringExtra("sistema") == "psp"
        val nombres = arrayOf("Calidad", "Fluido", "Máximo rendimiento")
        val opciones = mutableListOf("Continuar", "Guardar estado", "Cargar estado", "Reiniciar juego", "Volver al menú")
        if (psp) opciones.add("Rendimiento: ${nombres[perfil()]}")
        AlertDialog.Builder(this).setTitle("Pausa").setItems(opciones.toTypedArray()) { _, i ->
            when (i) {
                1 -> aviso(
                    try {
                        check(listo)
                        archivoEstado.writeBytes(v.serializeState())
                        "Estado guardado"
                    } catch (e: Exception) {
                        "No se pudo guardar el estado"
                    }
                )
                2 -> aviso(
                    if (listo && archivoEstado.exists() && v.unserializeState(archivoEstado.readBytes())) "Estado cargado"
                    else "No hay un estado que se pueda cargar"
                )
                3 -> v.reset()
                4 -> finish()
                5 -> AlertDialog.Builder(this).setTitle("Rendimiento (se cierra el juego)")
                    .setSingleChoiceItems(nombres, perfil()) { d, p ->
                        d.dismiss()
                        cambiarPerfil(p)
                    }.show()
            }
        }.show()
    }

    /** Guarda la partida y vuelve a abrir el juego en un proceso nuevo con los ajustes elegidos. */
    private fun cambiarPerfil(p: Int) {
        if (p == perfil()) return
        guardarSram()
        Datos.prefs(this).edit().putInt("perfil-$clave", p).commit()
        aviso("Listo. Abre el juego otra vez para aplicar el cambio.")
        finish()
    }

    private fun aviso(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    /** El control usa la disposición de Android; el núcleo usa la de RetroPad (A/B y X/Y invertidos). */
    private fun aRetro(codigo: Int) = when (codigo) {
        KeyEvent.KEYCODE_BUTTON_A -> KeyEvent.KEYCODE_BUTTON_B
        KeyEvent.KEYCODE_BUTTON_B -> KeyEvent.KEYCODE_BUTTON_A
        KeyEvent.KEYCODE_BUTTON_X -> KeyEvent.KEYCODE_BUTTON_Y
        KeyEvent.KEYCODE_BUTTON_Y -> KeyEvent.KEYCODE_BUTTON_X
        else -> codigo
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val v = vista
        val k = e.keyCode
        val esControl = e.isFromSource(InputDevice.SOURCE_GAMEPAD) || KeyEvent.isGamepadButton(k)
        if (v == null || !esControl) return super.dispatchKeyEvent(e)
        controles.ocultos = true
        if (e.action == KeyEvent.ACTION_DOWN) {
            if (e.repeatCount > 0) return true
            presionados.add(k)
            val combo = BotonService.combo(this)
            if (k in combo && presionados.containsAll(combo)) {
                finish()
                return true
            }
        } else {
            presionados.remove(k)
        }
        v.sendKeyEvent(e.action, aRetro(k), maxOf((e.device?.controllerNumber ?: 1) - 1, 0))
        return true
    }

    override fun dispatchGenericMotionEvent(e: MotionEvent): Boolean {
        val v = vista
        if (v == null || !e.isFromSource(InputDevice.SOURCE_JOYSTICK)) return super.dispatchGenericMotionEvent(e)
        val puerto = maxOf((e.device?.controllerNumber ?: 1) - 1, 0)
        fun enviar(fuente: Int, x: Int, y: Int) =
            v.sendMotionEvent(fuente, e.getAxisValue(x), e.getAxisValue(y), puerto)
        enviar(GLRetroView.MOTION_SOURCE_DPAD, MotionEvent.AXIS_HAT_X, MotionEvent.AXIS_HAT_Y)
        enviar(GLRetroView.MOTION_SOURCE_ANALOG_LEFT, MotionEvent.AXIS_X, MotionEvent.AXIS_Y)
        enviar(GLRetroView.MOTION_SOURCE_ANALOG_RIGHT, MotionEvent.AXIS_Z, MotionEvent.AXIS_RZ)
        return true
    }

    override fun onWindowFocusChanged(foco: Boolean) {
        super.onWindowFocusChanged(foco)
        presionados.clear()
        if (!foco) return
        window.insetsController?.let {
            it.hide(WindowInsets.Type.systemBars())
            it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onPause() {
        guardarSram()
        super.onPause()
    }

    override fun onDestroy() {
        super.onDestroy()
        // El núcleo es global: al cerrar se termina el proceso para que el siguiente empiece limpio.
        if (isFinishing) Process.killProcess(Process.myPid())
    }
}
