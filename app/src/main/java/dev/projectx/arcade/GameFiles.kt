package dev.projectx.arcade

import java.io.File
import java.security.MessageDigest

enum class Console(
    val label: String,
    val core: String,
    val extensions: Set<String>,
    val aspect: Float,
    /** Vertical displacement of each face button in button diameters. */
    val buttonRise: Float,
) {
    NES("NES", "libfceumm_libretro_android.so", setOf("nes", "fds", "unf", "unif"), 4f / 3, 0f),
    GAME_BOY("Game Boy", "libgambatte_libretro_android.so", setOf("gb", "gbc", "dmg"), 10f / 9, .32f);

    companion object {
        fun forFile(file: File): Console? = entries.firstOrNull { file.extension.lowercase() in it.extensions }
    }
}

fun importName(path: String): String? {
    val name = path.substringAfterLast('/').substringAfterLast('\\')
    return name.takeIf {
        it.isNotBlank() && !it.startsWith('.') && '\u0000' !in it &&
            it.toByteArray().size <= 255 && Console.forFile(File(it)) != null
    }
}

fun saveKey(game: File): String {
    val console = requireNotNull(Console.forFile(game))
    val name = game.name
    // Reserve room for the suffix and temporary file even at the filesystem's name limit.
    val id = if (name.toByteArray().size <= 220) name else
        MessageDigest.getInstance("SHA-256").digest(name.toByteArray()).joinToString("") { "%02x".format(it) }
    return "${console.name}-$id"
}

class GameFiles(private val root: File, val game: File) {
    private val key = File(File(root, "v2"), saveKey(game))
    private fun slot(ext: String) = File("${key.path}.$ext")
    val sram = slot("srm")
    val quick = slot("state")
    val auto = slot("auto")
    val handoff = slot("handoff")
    val art = slot("jpg")

    // A 0.1 save has no console info. Preserve a copy for every matching ROM before removing it.
    fun migrate(library: List<File>) {
        key.parentFile!!.mkdirs()
        for (ext in listOf("srm", "state")) {
            val old = File(root, "${game.nameWithoutExtension}.$ext")
            if (!old.isFile) continue
            val matches = library.filter { it.nameWithoutExtension == game.nameWithoutExtension }
            for (other in matches) {
                val target = GameFiles(root, other).slot(ext)
                if (!target.exists()) target.replaceBytes(old.readBytes())
            }
            if (matches.isNotEmpty()) old.delete()
        }
    }

    fun delete() {
        for (file in listOf(quick, auto, sram, handoff, art)) {
            check(!file.exists() || file.delete())
        }
        check(game.delete())
    }
}

fun File.replaceBytes(bytes: ByteArray) {
    val temp = File(parentFile, "$name.tmp")
    try {
        temp.writeBytes(bytes)
        check(temp.renameTo(this))
    } finally {
        temp.delete()
    }
}
