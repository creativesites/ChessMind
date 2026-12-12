package app.chessmind.board3d

import android.content.Context
import android.os.Process
import com.google.android.filament.gltfio.Gltfio
import com.google.android.filament.utils.Utils

/**
 * Whether this device can show the 3D board. The renderer is native code, so a driver that crashes it would take the
 * app down with it, where no exception can be caught. So the board notes when it starts a renderer and when the first
 * frame is on screen: a start that never reached its first frame in an earlier process means the renderer crashed,
 * and this install falls back to the 2D board from then on. An update or reinstall tries again.
 */
object Board3DSupport {
    private var libraries: Boolean? = null
    private const val PREFS = "board3d"
    private const val PENDING = "pending"

    @Synchronized
    fun available(context: Context): Boolean {
        val loaded = libraries ?: runCatching { Gltfio.init(); Utils.init() }.isSuccess.also { libraries = it }
        return loaded && !crashedBefore(context)
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Identifies this install: it changes with every update or reinstall, so a new build gets another try. */
    private fun build(context: Context): Long =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime }.getOrDefault(0L)

    private fun crashedBefore(context: Context): Boolean {
        val pending = prefs(context).getString(PENDING, null) ?: return false
        val (build, pid) = pending.split(':').let { it.getOrNull(0)?.toLongOrNull() to it.getOrNull(1)?.toIntOrNull() }
        return build == build(context) && pid != Process.myPid()
    }

    /** Called just before a renderer is created. Written synchronously: a crash may follow. */
    internal fun starting(context: Context) {
        prefs(context).edit().putString(PENDING, "${build(context)}:${Process.myPid()}").commit()
    }

    /** Called once a frame has been presented: this device renders the board. */
    internal fun started(context: Context) {
        prefs(context).edit().remove(PENDING).apply()
    }
}
