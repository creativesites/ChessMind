package app.chessmind.engine

import java.io.BufferedReader
import java.io.Closeable
import java.io.OutputStreamWriter
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel

/** A line-based connection to a UCI engine. */
interface UciChannel : Closeable {
    /** Lines from the engine. Closed when the engine exits. */
    val output: ReceiveChannel<String>

    fun send(command: String)

    val isAlive: Boolean
}

/** A UCI engine running as a child process. A daemon thread pumps its output into [output]. */
class ProcessUciChannel(private val process: Process) : UciChannel {
    private val lines = Channel<String>(Channel.UNLIMITED)
    private val writer = OutputStreamWriter(process.outputStream, Charsets.US_ASCII)

    init {
        Thread({
            try {
                BufferedReader(process.inputStream.reader(Charsets.US_ASCII)).useLines { seq ->
                    seq.forEach { lines.trySend(it) }
                }
            } catch (_: java.io.IOException) {
                // Process went away; the channel closes below.
            } finally {
                lines.close()
            }
        }, "uci-reader").apply { isDaemon = true }.start()
    }

    override val output: ReceiveChannel<String> get() = lines

    override fun send(command: String) {
        writer.write(command)
        writer.write("\n")
        writer.flush()
    }

    override val isAlive: Boolean get() = process.isAlive

    override fun close() {
        runCatching { send("quit") }
        runCatching { writer.close() }
        if (!process.waitFor(500, java.util.concurrent.TimeUnit.MILLISECONDS)) process.destroyForcibly()
    }
}
