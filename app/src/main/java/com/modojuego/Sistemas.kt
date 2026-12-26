package com.modojuego

/** Consolas incluidas y el núcleo libretro que ejecuta cada una. */
object Sistemas {
    class Sistema(val id: String, val nombre: String, val nucleo: String, val extensiones: List<String>)

    @JvmField
    val TODOS = arrayOf(
        Sistema("psp", "PSP", "ppsspp", listOf("iso", "cso", "pbp", "chd")),
    )

    @JvmStatic
    fun porId(id: String) = TODOS.firstOrNull { it.id == id }

    /** Las consolas que usan esa extensión (puede haber más de una). */
    @JvmStatic
    fun porExtension(ext: String) = TODOS.filter { ext.lowercase() in it.extensiones }.toTypedArray()

    @JvmStatic
    fun libreria(s: Sistema) = "lib${s.nucleo}_libretro_android.so"
}
