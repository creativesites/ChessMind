package app.chessmind.feature.review

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chessmind.chess.Game
import app.chessmind.chess.San
import app.chessmind.chess.Side
import app.chessmind.chess.review.Importance
import app.chessmind.chess.review.KeyMoment
import app.chessmind.chess.review.MoveNote
import app.chessmind.chess.review.MoveQuality
import app.chessmind.chess.review.Phase
import app.chessmind.chess.review.Review
import app.chessmind.data.GameRecord
import app.chessmind.designsystem.CmColors
import app.chessmind.designsystem.CmIcons
import app.chessmind.designsystem.CmType
import app.chessmind.designsystem.PrimaryButton
import app.chessmind.designsystem.LineButton
import androidx.compose.ui.graphics.luminance
import app.chessmind.review.AnalysisLevel
import app.chessmind.review.LearningReports
import app.chessmind.review.ReviewStatus
import app.chessmind.review.ReviewedGame

internal fun qualityColor(q: MoveQuality): Color {
    // Each verdict has a pale tone for the dark page and a deep one for the light page, so the words stay readable.
    val light = CmColors.Bg.luminance() > 0.5f
    return when (q) {
        MoveQuality.BOOK -> if (light) Color(0xFF75603A) else Color(0xFFC9B48A)
        MoveQuality.GREAT -> if (light) Color(0xFF1D6A8C) else Color(0xFF6FD3FF)
        MoveQuality.BEST -> CmColors.Good
        MoveQuality.EXCELLENT -> if (light) Color(0xFF1F7058) else Color(0xFF7FE0BF)
        MoveQuality.GOOD -> if (light) Color(0xFF3D6B5B) else Color(0xFF9FD8C4)
        MoveQuality.INACCURACY -> CmColors.Primary
        MoveQuality.MISTAKE -> if (light) Color(0xFFA8492F) else Color(0xFFFF9B85)
        MoveQuality.MISSED_WIN, MoveQuality.MISSED_DRAW -> if (light) Color(0xFFA5432A) else Color(0xFFFF8A6B)
        MoveQuality.BLUNDER -> CmColors.Warn
    }
}

internal fun importanceColor(i: Importance): Color = when (i) {
    Importance.CRITICAL -> CmColors.Warn
    Importance.HIGH -> CmColors.Primary
    Importance.MODERATE -> CmColors.Muted
    Importance.INFO -> CmColors.wash(0.55f)
}

/** Every move of the game in a row of chips (tap to jump); the current one is lit and kept in view. */
@Composable
internal fun NotationStrip(s: ReviewUiState, game: Game, onJump: (Int) -> Unit, modifier: Modifier = Modifier) {
    val sans = remember(game) { game.sanMoves() }
    val list = rememberLazyListState()
    val at = s.browse ?: 0
    LaunchedEffect(at) { list.animateScrollToItem((at - 3).coerceAtLeast(0)) }
    LazyRow(
        modifier.fillMaxWidth().height(34.dp),
        state = list,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        contentPadding = PaddingValues(horizontal = 6.dp),
    ) {
        itemsIndexed(sans) { i, san ->
            val note = s.notes.getOrNull(i)
            val on = i == s.browse
            val white = game.positionAt(i).sideToMove == Side.WHITE
            val label = (if (white) "${i / 2 + 1}. " else if (i == 0) "${i / 2 + 1}… " else "") + san + (note?.let { ReviewCopy.symbol(it.quality) } ?: "")
            val tint = note?.quality?.takeIf { it.isError || it == MoveQuality.GREAT }?.let(::qualityColor)
            val shape = RoundedCornerShape(10.dp)
            Box(
                Modifier
                    .fillMaxHeight()
                    .clip(shape)
                    .background(if (on) CmColors.wash(0.14f) else Color.Transparent)
                    .then(if (on) Modifier.border(1.dp, CmColors.Line, shape) else Modifier)
                    .clickable(role = Role.Tab, onClickLabel = "Go to $label") { onJump(i) }
                    .semantics { selected = on }
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = CmType.Number.copy(fontSize = 13.sp, color = tint ?: if (on) CmColors.Text else CmColors.Muted), maxLines = 1)
            }
        }
    }
}

/** First, previous, previous key moment, autoplay, next key moment, next, final, and the autoplay speed. */
@Composable
internal fun Transport(s: ReviewUiState, onStep: (Int) -> Unit, more: ReviewMore, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    val line = s.line
    Row(
        modifier.fillMaxWidth().height(44.dp).clip(shape).background(CmColors.Surface).border(1.dp, CmColors.Line, shape).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (line != null) {
            // In a line, the controls step through the line.
            TransportButton(CmIcons.Back, "Previous move in the line", line.shown > 0, Modifier.weight(1f)) { more.onLineStep(-1) }
            Text("${line.shown} / ${line.moves.size}", style = CmType.Number.copy(fontSize = 13.sp, color = CmColors.Muted), modifier = Modifier.padding(horizontal = 10.dp))
            TransportButton(CmIcons.Forward, "Next move in the line", line.shown < line.moves.size, Modifier.weight(1f)) { more.onLineStep(1) }
            return@Row
        }
        val at = s.browse ?: 0
        val end = s.notes.size - 1
        TransportButton(CmIcons.First, "First move", at > 0, Modifier.weight(1f), onClick = more.onFirst)
        TransportButton(CmIcons.Back, "Previous move", at > 0, Modifier.weight(1f)) { onStep(-1) }
        TransportButton(CmIcons.PrevKey, "Previous key moment", true, Modifier.weight(1f)) { more.onKey(false) }
        TransportButton(if (s.autoplay) CmIcons.Pause else CmIcons.Autoplay, if (s.autoplay) "Pause" else "Play through the game", true, Modifier.weight(1f), lit = s.autoplay, onClick = more.onAutoplay)
        TransportButton(CmIcons.NextKey, "Next key moment", true, Modifier.weight(1f)) { more.onKey(true) }
        TransportButton(CmIcons.Forward, "Next move", at < end, Modifier.weight(1f)) { onStep(1) }
        TransportButton(CmIcons.Last, "Final position", at < end, Modifier.weight(1f), onClick = more.onLast)
        val speed = ReviewViewModel.SPEEDS[s.speed]
        val speedText = if (speed < 1f) "½×" else "${speed.toInt()}×"
        Box(
            Modifier
                .size(width = 38.dp, height = 36.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button, onClickLabel = "Autoplay speed $speedText", onClick = more.onSpeed),
            contentAlignment = Alignment.Center,
        ) {
            Text(speedText, style = CmType.Number.copy(fontSize = 12.5.sp, color = if (s.autoplay) CmColors.Primary else CmColors.Muted))
        }
    }
}

@Composable
private fun TransportButton(icon: ImageVector, label: String, enabled: Boolean, modifier: Modifier, lit: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier
            .height(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (lit) CmColors.Primary.copy(alpha = 0.16f) else CmColors.wash(if (enabled) 0.06f else 0.02f))
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = if (!enabled) CmColors.Dim else if (lit) CmColors.Primary else CmColors.Text)
    }
}

/** The engine's lines for the move shown: the best line, the others, and the strongest reply to the move played. */
@Composable
internal fun EngineLines(note: MoveNote, game: Game, player: Side, onLine: (Int) -> Unit) {
    val before = game.positionAt(note.ply)
    val after = game.positionAt(note.ply + 1)
    val rows = remember(note) {
        buildList {
            note.lines.take(3).forEachIndexed { i, c ->
                val moves = c.pv.ifEmpty { listOf(c.move) }
                val tag = when {
                    i == 0 && note.best == null -> "Best (played)"
                    i == 0 -> "Best"
                    c.move == note.played -> "Played"
                    else -> "Line ${i + 1}"
                }
                add(Triple(i, tag, ReviewCopy.lineText(before, moves.take(6), note.ply) to ReviewCopy.evalText(c.score.centipawns.coerceIn(-1000, 1000) * if (before.sideToMove == Side.WHITE) 1 else -1, player)))
            }
            note.replies.firstOrNull()?.let { r ->
                val moves = r.pv.ifEmpty { listOf(r.move) }
                add(Triple(-1, "Reply", ReviewCopy.lineText(after, moves.take(6), note.ply + 1) to ReviewCopy.evalText(r.score.centipawns.coerceIn(-1000, 1000) * if (after.sideToMove == Side.WHITE) 1 else -1, player)))
            }
        }
    }
    if (rows.isEmpty()) return
    Column(Modifier.padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("ENGINE LINES · TAP TO PLAY", style = CmType.Kicker.copy(color = CmColors.Dim, fontSize = 10.sp))
        rows.forEach { (which, tag, body) ->
            val (text, eval) = body
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(CmColors.wash(0.04f))
                    .clickable(role = Role.Button, onClickLabel = "Play $tag on the board") { onLine(which) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tag, style = CmType.Label.copy(fontSize = 12.sp, color = if (which == 0) CmColors.Good else CmColors.Muted), modifier = Modifier.width(78.dp))
                Text(text, style = CmType.Number.copy(fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(eval, style = CmType.Number.copy(fontSize = 12.sp, color = CmColors.Muted), modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

/** A line being played out: the moves so far in notation, and the way back to the game. */
@Composable
internal fun LineCard(s: ReviewUiState, line: LineView, game: Game, more: ReviewMore) {
    val start = game.positionAt(line.from)
    val played = ReviewCopy.lineText(start, line.moves.take(line.shown), line.from)
    val rest = ReviewCopy.lineText(start, line.moves, line.from).removePrefix(played).trim()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Kicker(line.title, CmColors.Good, "Not played in the game")
        Text(
            androidx.compose.ui.text.buildAnnotatedString {
                pushStyle(androidx.compose.ui.text.SpanStyle(color = CmColors.Text, fontWeight = FontWeight.Bold))
                append(played)
                pop()
                if (rest.isNotEmpty()) {
                    pushStyle(androidx.compose.ui.text.SpanStyle(color = CmColors.Dim))
                    append(if (played.isEmpty()) rest else " $rest")
                    pop()
                }
            },
            style = CmType.Number.copy(fontSize = 15.sp, lineHeight = 22.sp),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Text(
            "The engine’s line from this position. It’s here to show the idea; your game carries on from move ${ReviewCopy.moveNumber(s.browse ?: 0)}.",
            style = BodyText.copy(color = CmColors.Muted, fontSize = 13.sp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LineButton("Replay line", { more.onLineStep(-line.shown) })
            PrimaryButton("Back to the game", more.onCloseLine, Modifier.weight(1f))
        }
    }
}

/** Retry the move: find a better move than the one played, with up to two hints. */
@Composable
internal fun RetryCard(s: ReviewUiState, retry: Retry, note: MoveNote, game: Game, more: ReviewMore) {
    val before = game.positionAt(retry.ply)
    val playedSan = San.of(before, note.played)
    val triedSan = retry.tried?.let { San.of(before, it) }
    val bestSan = note.lines.firstOrNull()?.move?.let { San.of(before, it) }
    val after = retry.tried?.let { before.play(it) }
    val refSan = retry.refutation?.takeIf { after != null && it in after.legalMoves() }?.let { San.of(after!!, it) }
    val (kicker, color, text) = when {
        retry.checking -> Triple("Checking", CmColors.Muted, "Checking $triedSan with the engine…")
        retry.verdict == RetryVerdict.FOUND -> Triple("Found it", CmColors.Good, "$triedSan is the engine’s move. That’s what to look for next time.")
        retry.verdict == RetryVerdict.ALSO_GOOD -> Triple("That works", CmColors.Good, "$triedSan keeps the position: it’s within a few points of the engine’s $bestSan.")
        retry.verdict == RetryVerdict.SAME_MOVE -> Triple("Same move", CmColors.Warn, "That’s the move from the game." + (refSan?.let { " The problem is $it." } ?: ""))
        retry.verdict == RetryVerdict.NOT_IT -> Triple("Not quite", CmColors.Primary, "$triedSan isn’t it either" + (refSan?.let { ": the answer $it shows why." } ?: "."))
        else -> Triple(
            "Retry · move ${ReviewCopy.moveNumber(retry.ply)}",
            CmColors.Primary,
            "You played $playedSan here. Find something better. " + when (retry.hints) {
                0 -> "Look at checks, captures and threats first."
                1 -> "Hint: the marked piece has the move."
                else -> "Hint: the arrow shows it."
            },
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Kicker(kicker, color, if (retry.hints > 0 && retry.tried == null) "${retry.hints} of 2 hints" else null)
        Text(text, style = BodyText, modifier = Modifier.heightIn(min = 44.dp).semantics { liveRegion = LiveRegionMode.Polite })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            LineButton("Back", more.onCloseRetry, tone = CmColors.Muted)
            when {
                retry.tried == null && retry.hints < 2 -> PrimaryButton("Hint", more.onHint, Modifier.weight(1f))
                retry.tried == null -> Spacer(Modifier.weight(1f))
                retry.verdict == RetryVerdict.FOUND || retry.verdict == RetryVerdict.ALSO_GOOD -> PrimaryButton("Done", more.onCloseRetry, Modifier.weight(1f))
                !retry.checking -> PrimaryButton("Try again", more.onRetryAgain, Modifier.weight(1f))
                else -> Spacer(Modifier.weight(1f))
            }
        }
    }
}

// ---- the game report (spec §§A, C, E, F) --------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReportSheet(s: ReviewUiState, review: Review, record: GameRecord, game: Game, more: ReviewMore) {
    val player = s.player
    val opponent = s.opponent.firstName
    val learning = remember(review, s.history) { LearningReports.of(ReviewedGame(record, review), s.history) }
    ModalBottomSheet(onDismissRequest = more.onCloseReport, containerColor = CmColors.Surface) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Game report", style = CmType.display(36))
            Text(ReviewCopy.subtitle(record.moves.size, record.coached, review), style = CmType.Lead.copy(fontSize = 13.5.sp))

            // Accuracy, both sides.
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AccuracyTile("You", review.accuracy(player), CmColors.Primary, Modifier.weight(1f))
                AccuracyTile(opponent, review.accuracy(player.opposite), CmColors.Muted, Modifier.weight(1f))
            }

            // The coach's summary: the built-in one, or the AI's take on the same facts.
            Section("Summary")
            Text(ReviewCopy.summary(review, game, record.result, player, opponent), style = BodyText)
            AnimatedVisibility(s.gameTake.open, enter = fadeIn(), exit = fadeOut()) {
                Text(
                    if (s.gameTake.loading) "The coach is thinking…" else s.gameTake.text.orEmpty(),
                    style = BodyText.copy(color = CmColors.Muted),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            LineButton(if (s.gameTake.open) "Hide the coach’s take" else "The coach’s take", more.onGameTake)

            // Every rating, both sides.
            Section("Moves")
            Row(Modifier.fillMaxWidth()) {
                Spacer(Modifier.weight(1f))
                Text("You", style = CmType.Small.copy(color = CmColors.Dim), modifier = Modifier.width(56.dp))
                Text(opponent, style = CmType.Small.copy(color = CmColors.Dim), modifier = Modifier.width(72.dp), maxLines = 1)
            }
            val mine = review.counts(player)
            val theirs = review.counts(player.opposite)
            MoveQuality.entries.filter { (mine[it] ?: 0) + (theirs[it] ?: 0) > 0 }.forEach { q ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(qualityColor(q)))
                    Text(q.label, style = BodyText.copy(fontSize = 14.sp), modifier = Modifier.weight(1f).padding(start = 10.dp))
                    Text("${mine[q] ?: 0}", style = CmType.Number.copy(fontSize = 14.sp), modifier = Modifier.width(56.dp))
                    Text("${theirs[q] ?: 0}", style = CmType.Number.copy(fontSize = 14.sp, color = CmColors.Muted), modifier = Modifier.width(72.dp))
                }
            }

            // Opening and phases.
            Section("Opening")
            val o = review.opening
            Text(
                o.opening?.let { "${it.eco} · ${it.name}" } ?: "A set-up position or an opening off the main lines.",
                style = BodyText,
            )
            if (o.bookPlies > 0) {
                val left = review.notes.getOrNull(o.bookPlies)
                Text(
                    "In book until move ${ReviewCopy.moveNumber(o.bookPlies)}" +
                        (left?.let { " · ${if (it.mover == player) "you" else opponent} left theory with ${San.of(game.positionAt(it.ply), it.played)}" } ?: "") + ".",
                    style = BodyText.copy(color = CmColors.Muted, fontSize = 13.5.sp),
                )
            }
            Section("Phases")
            Phase.entries.forEach { p ->
                val me = review.accuracy(player, p)
                val them = review.accuracy(player.opposite, p)
                if (me == null && them == null) return@forEach
                val first = review.notes.firstOrNull { it.phase == p }?.ply
                PhaseRow(p, me, them, opponent) { if (first != null) { more.onCloseReport(); more.onJump(first) } }
            }

            // Key moments.
            val keys = review.keyMoments
            Section("Key moments · ${keys.count { it.importance != Importance.INFO }}")
            if (keys.isEmpty()) Text("A quiet game: no single move changed it much.", style = BodyText.copy(color = CmColors.Muted))
            keys.forEach { k -> KeyRow(k, review, game, player, opponent) { more.onCloseReport(); more.onJump(k.ply) } }

            // What this game teaches.
            Section("What to take from it")
            ReportLine("Did well", learning.didWell.joinToString(" "), CmColors.Good)
            learning.weakness?.let { w ->
                ReportLine("Biggest weakness", "${w.label}: ${learning.weaknessCount} costly ${if (learning.weaknessCount == 1) "move" else "moves"}" + (learning.weaknessPly?.let { ", the first on move ${ReviewCopy.moveNumber(it)}" } ?: "") + ".", CmColors.Warn)
            }
            learning.thinkingError?.let { ReportLine("The thinking behind it", it, CmColors.Primary) }
            learning.pattern?.let { ReportLine("Pattern", it, CmColors.Primary) }
            ReportLine("Practise", learning.practise, CmColors.Muted)
            ReportLine("Next game", learning.nextGameFocus, CmColors.Primary)
            learning.weaknessPly?.let { ply -> LineButton("Go to that move", { more.onCloseReport(); more.onJump(ply) }) }

            // How deep the engine looked.
            Section("Analysis")
            val ready = s.ready
            val work = s.work
            Text(
                when {
                    work is ReviewStatus.Analysing -> "Deep analysis running: ${work.done} of ${work.total} positions. The review updates when it’s done."
                    work is ReviewStatus.Failed -> work.message
                    ready?.level == AnalysisLevel.DEEP -> "Deep analysis: the engine looked longer at every position, three lines each."
                    ready?.hasLines == false -> "Standard analysis, saved before engine lines were kept. A deep analysis adds them."
                    else -> "Standard analysis: three engine lines at every position, on your phone."
                },
                style = BodyText.copy(color = CmColors.Muted, fontSize = 13.5.sp),
            )
            if (ready != null && (ready.level < AnalysisLevel.DEEP || !ready.hasLines) && work !is ReviewStatus.Analysing) {
                LineButton("Analyse deeper", more.onDeepen, tone = CmColors.Primary)
            }
            Spacer(Modifier.height(4.dp))
            PrimaryButton("Back to the review", more.onCloseReport, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(title.uppercase(), style = CmType.Kicker.copy(color = CmColors.Good), modifier = Modifier.padding(top = 6.dp))
}

@Composable
private fun AccuracyTile(who: String, accuracy: Int?, color: Color, modifier: Modifier) {
    val shape = RoundedCornerShape(18.dp)
    Column(modifier.clip(shape).background(CmColors.Surface).border(1.dp, CmColors.Line, shape).padding(14.dp)) {
        Text(who, style = CmType.Small.copy(color = CmColors.Muted), maxLines = 1)
        Text(accuracy?.let { "$it%" } ?: "–", style = CmType.display(34).copy(color = color))
        Text("accuracy", style = CmType.Small.copy(color = CmColors.Dim))
    }
}

@Composable
private fun PhaseRow(phase: Phase, me: Int?, them: Int?, opponent: String, onJump: () -> Unit) {
    val name = phase.name.lowercase()
    Column(
        Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClickLabel = "Go to the $name", onClick = onJump).padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row {
            Text(phase.name.lowercase().replaceFirstChar { it.uppercase() }, style = BodyText.copy(fontSize = 14.sp), modifier = Modifier.weight(1f))
            Text("You ${me?.let { "$it%" } ?: "–"} · $opponent ${them?.let { "$it%" } ?: "–"}", style = CmType.Number.copy(fontSize = 13.sp, color = CmColors.Muted))
        }
        Bar(me, CmColors.Primary)
        Bar(them, CmColors.Muted.copy(alpha = 0.7f))
    }
}

@Composable
private fun Bar(value: Int?, color: Color) {
    Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(CmColors.wash(0.06f))) {
        if (value != null) Box(Modifier.fillMaxWidth(value / 100f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(color))
    }
}

@Composable
private fun KeyRow(k: KeyMoment, review: Review, game: Game, player: Side, opponent: String, onClick: () -> Unit) {
    val note = review.notes.getOrNull(k.ply) ?: return
    val before = game.positionAt(k.ply)
    val who = if (note.mover == player) "You" else opponent
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(CmColors.wash(0.04f))
            .clickable(role = Role.Button, onClickLabel = "Go to move ${ReviewCopy.moveNumber(k.ply)}", onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(importanceColor(k.importance)))
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text("${ReviewCopy.moveLabel(before, note.played, k.ply)}${ReviewCopy.symbol(note.quality)} · ${k.reason.label}", style = CmType.Label.copy(fontSize = 13.5.sp, color = CmColors.Text))
            Text("${k.importance.label} · $who", style = CmType.Small.copy(color = importanceColor(k.importance)))
        }
        Icon(CmIcons.Forward, null, Modifier.size(16.dp), tint = CmColors.Dim)
    }
}

@Composable
private fun ReportLine(title: String, text: String, color: Color) {
    if (text.isBlank()) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = CmType.Label.copy(fontSize = 13.sp, color = color))
        Text(text, style = BodyText.copy(fontSize = 14.sp))
    }
}
