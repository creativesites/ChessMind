package app.chessmind.board3d.mesh

import app.chessmind.chess.PieceType
import app.chessmind.chess.Side
import app.chessmind.model.PieceSet

/** glTF files for the set, built on demand from [ChessSet] (a few milliseconds each) and cached. */
object SetAssets {
    private val pieces = HashMap<Triple<PieceType, Side, PieceSet>, ByteArray>()
    private val boards = HashMap<Pair<Int, Int>, ByteArray>()

    @Synchronized
    fun piece(type: PieceType, side: Side, set: PieceSet = PieceSet.CLASSIC): ByteArray = pieces.getOrPut(Triple(type, side, set)) {
        val mesh = ChessSet.piece(type)
        val body = SetMaterial.body(side, set)
        // The knight's eyes: dark on ivory, gold on obsidian (prototype `piece()`).
        val accent = if (side == Side.WHITE) SetMaterial.OBSIDIAN else SetMaterial.METAL
        Glb.write(listOfNotNull(Glb.Part("body", mesh.body, body), mesh.accent?.let { Glb.Part("accent", it, accent) }))
    }

    /** Builds the whole set and the board ahead of time (off the main thread), so the first frame doesn't wait. */
    fun warm(light: Int, dark: Int, set: PieceSet = PieceSet.CLASSIC) {
        board(light, dark)
        for (type in PieceType.entries) for (side in Side.entries) piece(type, side, set)
    }

    /** The board with squares in the player's theme colours (ARGB or RGB ints). */
    @Synchronized
    fun board(light: Int, dark: Int): ByteArray = boards.getOrPut((light and 0xFFFFFF) to (dark and 0xFFFFFF)) {
        val b = ChessSet.board()
        Glb.write(
            listOf(
                Glb.Part("frame", b.frame, SetMaterial.FRAME),
                Glb.Part("light", b.light, SetMaterial.lightSquares(light and 0xFFFFFF)),
                Glb.Part("dark", b.dark, SetMaterial.darkSquares(dark and 0xFFFFFF)),
                Glb.Part("inlay", b.inlay, SetMaterial.METAL),
            ),
        )
    }
}
