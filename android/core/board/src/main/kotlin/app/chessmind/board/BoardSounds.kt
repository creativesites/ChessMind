package app.chessmind.board

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.runtime.staticCompositionLocalOf
import app.chessmind.chess.Move
import app.chessmind.chess.Position
import app.chessmind.core.board.R

/** The board's sounds (synthesised by tools/sounds/make_sounds.py). */
enum class BoardSound { Move, Capture, Castle, Check, Promote, GameEnd }

/** Plays board sounds. The boards call it the moment a piece lands, so the sound matches the motion. */
fun interface BoardSounds {
    fun play(sound: BoardSound)

    companion object {
        val Silent = BoardSounds { }

        /** The sound for [move] played from [before]: game end, then check, then capture/castle/promotion. */
        fun soundOf(before: Position, move: Move): BoardSound {
            val after = runCatching { before.play(move) }.getOrNull() ?: return BoardSound.Move
            return when {
                after.legalMoves().isEmpty() -> BoardSound.GameEnd
                after.isInCheck() -> BoardSound.Check
                move.promotion != null -> BoardSound.Promote
                before.capturedPiece(move) != null -> BoardSound.Capture
                before.isCastling(move) -> BoardSound.Castle
                else -> BoardSound.Move
            }
        }
    }
}

/** Board sounds for everything below; the app provides [SoundPoolBoardSounds], previews and tests stay silent. */
val LocalBoardSounds = staticCompositionLocalOf { BoardSounds.Silent }

/**
 * Low-latency playback through [SoundPool]: the samples are decoded once, so a sound starts within a frame of the
 * piece landing. [enabled] is read on every call (the Settings toggle).
 */
class SoundPoolBoardSounds(context: Context, private val enabled: () -> Boolean) : BoardSounds {
    private val pool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()
    private val ids: Map<BoardSound, Int> = mapOf(
        BoardSound.Move to R.raw.cm_move,
        BoardSound.Capture to R.raw.cm_capture,
        BoardSound.Castle to R.raw.cm_castle,
        BoardSound.Check to R.raw.cm_check,
        BoardSound.Promote to R.raw.cm_promote,
        BoardSound.GameEnd to R.raw.cm_game_end,
    ).mapValues { (_, res) -> pool.load(context.applicationContext, res, 1) }

    override fun play(sound: BoardSound) {
        if (!enabled()) return
        val id = ids[sound] ?: return
        val volume = if (sound == BoardSound.GameEnd) 0.7f else 0.9f
        pool.play(id, volume, volume, 1, 0, 1f)
    }

    fun release() = pool.release()
}
