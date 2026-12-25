package com.modojuego

/** Consolas incluidas y el núcleo libretro que ejecuta cada una. */
object Sistemas {
    class Sistema(val id: String, val nombre: String, val nucleo: String, val extensiones: List<String>)

    @JvmField
    val TODOS = arrayOf(
        Sistema("psp", "PSP", "ppsspp", listOf("iso", "cso", "pbp", "chd")),
        Sistema("ps1", "PlayStation", "pcsx_rearmed", listOf("cue", "pbp", "chd", "m3u")),
        Sistema("snes", "Super Nintendo", "snes9x", listOf("sfc", "smc")),
        Sistema("nes", "NES", "fceumm", listOf("nes")),
        Sistema("gba", "Game Boy Advance", "mgba", listOf("gba")),
        Sistema("gb", "Game Boy / Color", "gambatte", listOf("gb", "gbc")),
        Sistema("md", "Mega Drive / Master System", "genesis_plus_gx", listOf("md", "gen", "smd", "sms", "gg")),
    )

    @JvmStatic
    fun porId(id: String) = TODOS.firstOrNull { it.id == id }

    /** Las consolas que usan esa extensión (puede haber más de una). */
    @JvmStatic
    fun porExtension(ext: String) = TODOS.filter { ext.lowercase() in it.extensiones }.toTypedArray()

    @JvmStatic
    fun libreria(s: Sistema) = "lib${s.nucleo}_libretro_android.so"
}
