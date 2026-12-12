package app.chessmind.engine

import android.content.Context
import java.io.File
import java.io.IOException

/**
 * Copies the NNUE network out of the APK assets into app storage, where the engine can open it. Runs once per net
 * version; a partial copy is never used because the file is renamed into place only when complete.
 */
internal class NnueInstaller(private val context: Context) {

    fun install(): File {
        val name = context.assets.list(ASSET_DIR)?.firstOrNull { it.endsWith(".nnue") }
            ?: throw EngineUnavailableException("No NNUE network in this build")
        val dir = File(context.noBackupFilesDir, ASSET_DIR).apply { mkdirs() }
        val target = File(dir, name)
        val expected = context.assets.openFd("$ASSET_DIR/$name").use { it.length }
        if (target.isFile && target.length() == expected) return target
        dir.listFiles()?.filter { it.name != name }?.forEach { it.delete() }
        val tmp = File(dir, "$name.part")
        try {
            context.assets.open("$ASSET_DIR/$name").use { input -> tmp.outputStream().use { input.copyTo(it, 1 shl 16) } }
            if (!tmp.renameTo(target)) throw IOException("rename failed")
        } catch (e: IOException) {
            tmp.delete()
            throw EngineUnavailableException("Could not install the NNUE network", e)
        }
        return target
    }

    private companion object {
        const val ASSET_DIR = "nnue"
    }
}
