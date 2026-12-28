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
import app.chessmind.designsystem.GoldButton
import app.chessmind.designsystem.LineButton
import app.chessmind.designsystem.Segmented
import app.chessmind.review.AnalysisLevel
import app.chessmind.review.LearningReports
import app.chessmind.review.ReviewStatus
import app.chessmind.review.ReviewedGame

internal fun qualityColor(q: MoveQuality): Color = when (q) {
    MoveQuality.BOOK -> Color(0xFFC9B48A)
    MoveQuality.GREAT -> Color(0xFF6FD3FF)
    MoveQuality.BEST -> CmColors.Emerald
    MoveQuality.EXCELLENT -> Color(0xFF7FE0BF)
    MoveQuality.GOOD -> Color(0xFF9FD8C4)
    MoveQuality.INACCURACY -> CmColors.Gold
    MoveQuality.MISTAKE -> Color(0xFFFF9B85)
    MoveQuality.MISSED_WIN, MoveQuality.MISSED_DRAW -> Color(0xFFFF8A6B)
    MoveQuality.BLUNDER -> CmColors.Coral
}

internal fun importanceColor(i: Importance): Color = when (i) {
    Importance.CRITICAL -> CmColors.Coral
    Importance.HIGH -> CmColors.Gold
    Importance.MODERATE -> Color(0xFFB9B4A8)
    Importance.INFO -> Color.White.copy(alpha = 0.55f)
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
                    .background(if (on) Color.White.copy(alpha = 0.14f) else Color.Transparent)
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

/** Key moments or every move, with back, play and forward. In an engine line the buttons step through the line. */
@Composable
internal fun Transport(s: ReviewUiState, on: ReviewActions, modifier: Modifier = Modifier) {
    val line = s.line
    Row(modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (line != null) {
            TransportButton(CmIcons.Back, "Previous move in the line", line.shown > 0, Modifier.weight(1f)) { on.onLineStep(-1) }
            Text("${line.shown} / ${line.moves.size}", style = CmType.Number.copy(fontSize = 13.sp, color = CmColors.Muted), modifier = Modifier.padding(horizontal = 10.dp))
            TransportButton(CmIcons.Forward, "Next move in the line", line.shown < line.moves.size, Modifier.weight(1f)) { on.onLineStep(1) }
            return@Row
        }
        Box(Modifier.weight(1f)) { Segmented(ReviewMode.entries, s.mode, { it.label }, on.onMode) }
        if (s.autoplay) {
            val speed = ReviewViewModel.SPEEDS[s.speed]
            val text = if (speed < 1f) "½×" else "${speed.toInt()}×"
            Box(
                Modifier.size(width = 34.dp, height = 40.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClickLabel = "Autoplay speed $text", onClick = on.onSpeed),
                contentAlignment = Alignment.Center,
            ) { Text(text, style = CmType.Number.copy(fontSize = 12.5.sp, color = CmColors.Gold)) }
        }
        val every = s.mode == ReviewMode.EVERY
        TransportButton(CmIcons.Back, if (every) "Previous move" else "Previous key moment", true, Modifier.width(38.dp), onClick = on.onPrevious)
        TransportButton(if (s.autoplay) CmIcons.Pause else CmIcons.Autoplay, if (s.autoplay) "Pause" else "Play through the game", true, Modifier.width(38.dp), lit = s.autoplay, onClick = on.onAutoplay)
        TransportButton(CmIcons.Forward, if (every) "Next move" else "Next key moment", true, Modifier.width(38.dp), onClick = on.onNext)
    }
}

@Composable
private fun TransportButton(icon: ImageVector, label: String, enabled: Boolean, modifier: Modifier, lit: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier
            .height(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (lit) CmColors.Gold.copy(alpha = 0.16f) else Color.White.copy(alpha = if (enabled) 0.06f else 0.02f))
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = if (!enabled) CmColors.Dim else if (lit) CmColors.Gold else CmColors.Text)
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
                    .background(Color.White.copy(alpha = 0.04f))
                    .clickable(role = Role.Button, onClickLabel = "Play $tag on the board") { onLine(which) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tag, style = CmType.Label.copy(fontSize = 12.sp, color = if (which == 0) CmColors.Emerald else CmColors.Muted), modifier = Modifier.width(78.dp))
                Text(text, style = CmType.Number.copy(fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(eval, style = CmType.Number.copy(fontSize = 12.sp, color = CmColors.Muted), modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

/** A line being played out: the moves so far in notation, and the way back to the game. */
@Composable
internal fun LineCard(s: ReviewUiState, line: LineView, game: Game, on: ReviewActions) {
    val start = game.positionAt(line.from)
    val played = ReviewCopy.lineText(start, line.moves.take(line.shown), line.from)
    val rest = ReviewCopy.lineText(start, line.moves, line.from).removePrefix(played).trim()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Kicker(line.title, CmColors.Emerald, "Not played in the game")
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
            LineButton("Replay line", { on.onLineStep(-line.shown) })
            GoldButton("Back to the game", on.onCloseLine, Modifier.weight(1f))
        }
    }
}

/** Retry the move: find a better move than the one played, with up to two hints. */
@Composable
internal fun RetryCard(s: ReviewUiState, retry: Retry, note: MoveNote, game: Game, on: ReviewActions) {
    val before = game.positionAt(retry.ply)
    val playedSan = San.of(before, note.played)
    val triedSan = retry.tried?.let { San.of(before, it) }
    val bestSan = note.lines.firstOrNull()?.move?.let { San.of(before, it) }
    val after = retry.tried?.let { before.play(it) }
    val refSan = retry.refutation?.takeIf { after != null && it in after.legalMoves() }?.let { San.of(after!!, it) }
    val (kicker, color, text) = when {
        retry.checking -> Triple("Checking", CmColors.Muted, "Checking $triedSan with the engine…")
        retry.verdict == RetryVerdict.FOUND -> Triple("Found it", CmColors.Emerald, "$triedSan is the engine’s move. That’s what to look for next time.")
        retry.verdict == RetryVerdict.ALSO_GOOD -> Triple("That works", CmColors.Emerald, "$triedSan keeps the position: it’s within a few points of the engine’s $bestSan.")
        retry.verdict == RetryVerdict.SAME_MOVE -> Triple("Same move", CmColors.Coral, "That’s the move from the game." + (refSan?.let { " The problem is $it." } ?: ""))
        retry.verdict == RetryVerdict.NOT_IT -> Triple("Not quite", CmColors.Gold, "$triedSan isn’t it either" + (refSan?.let { ": the answer $it shows why." } ?: "."))
        else -> Triple(
            if (retry.asked) "Your turn · move ${ReviewCopy.moveNumber(retry.ply)}" else "Retry · move ${ReviewCopy.moveNumber(retry.ply)}",
            CmColors.Gold,
            (if (retry.asked) "This move mattered. You played $playedSan, and there was something better. What would you play now? " else "You played $playedSan here. Find something better. ") + when (retry.hints) {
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
            if (retry.asked) LineButton("Show me", on.onAnswer, tone = CmColors.Muted) else LineButton("Back", on.onCloseRetry, tone = CmColors.Muted)
            when {
                retry.tried == null && retry.hints < 2 -> GoldButton("Hint", on.onHint, Modifier.weight(1f))
                retry.tried == null -> Spacer(Modifier.weight(1f))
                retry.verdict == RetryVerdict.FOUND || retry.verdict == RetryVerdict.ALSO_GOOD -> GoldButton(if (retry.asked) "See why" else "Done", if (retry.asked) on.onAnswer else on.onCloseRetry, Modifier.weight(1f))
                !retry.checking -> GoldButton("Try again", on.onRetryAgain, Modifier.weight(1f))
                else -> Spacer(Modifier.weight(1f))
            }
        }
    }
}

// ---- the game report (spec §§A, C, E, F) --------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReportSheet(s: ReviewUiState, review: Review, record: GameRecord, game: Game, on: ReviewActions) {
    val player = s.player
    val opponent = s.opponent.firstName
    val learning = remember(review, s.history) { LearningReports.of(ReviewedGame(record, review), s.history) }
    ModalBottomSheet(onDismissRequest = on.onCloseReport, containerColor = CmColors.InkRaised) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Game report", style = CmType.display(36))
            Text(ReviewCopy.subtitle(record.moves.size, record.coached, review), style = CmType.Lead.copy(fontSize = 13.5.sp))

            // Accuracy, both sides.
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AccuracyTile("You", review.accuracy(player), CmColors.Gold, Modifier.weight(1f))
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
            LineButton(if (s.gameTake.open) "Hide the coach’s take" else "The coach’s take", on.onGameTake)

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
                PhaseRow(p, me, them, opponent) { if (first != null) { on.onCloseReport(); on.onJump(first) } }
            }

            // Key moments.
            val keys = review.keyMoments
            Section("Key moments · ${keys.count { it.importance != Importance.INFO }}")
            if (keys.isEmpty()) Text("A quiet game: no single move changed it much.", style = BodyText.copy(color = CmColors.Muted))
            keys.forEach { k -> KeyRow(k, review, game, player, opponent) { on.onCloseReport(); on.onJump(k.ply) } }

            // What this game teaches.
            Section("What to take from it")
            ReportLine("Did well", learning.didWell.joinToString(" "), CmColors.Emerald)
            learning.weakness?.let { w ->
                ReportLine("Biggest weakness", "${w.label}: ${learning.weaknessCount} costly ${if (learning.weaknessCount == 1) "move" else "moves"}" + (learning.weaknessPly?.let { ", the first on move ${ReviewCopy.moveNumber(it)}" } ?: "") + ".", CmColors.Coral)
            }
            learning.thinkingError?.let { ReportLine("The thinking behind it", it, CmColors.Gold) }
            learning.pattern?.let { ReportLine("Pattern", it, CmColors.Gold) }
            ReportLine("Practise", learning.practise, CmColors.Muted)
            ReportLine("Next game", learning.nextGameFocus, CmColors.Gold)
            learning.weaknessPly?.let { ply -> LineButton("Go to that move", { on.onCloseReport(); on.onJump(ply) }) }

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
                LineButton("Analyse deeper", on.onDeepen, tone = CmColors.Gold)
            }
            Spacer(Modifier.height(4.dp))
            GoldButton("Back to the review", on.onCloseReport, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(title.uppercase(), style = CmType.Kicker.copy(color = CmColors.Emerald), modifier = Modifier.padding(top = 6.dp))
}

@Composable
private fun AccuracyTile(who: String, accuracy: Int?, color: Color, modifier: Modifier) {
    val shape = RoundedCornerShape(18.dp)
    Column(modifier.clip(shape).background(CmColors.Glass).border(1.dp, CmColors.Line, shape).padding(14.dp)) {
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
        Bar(me, CmColors.Gold)
        Bar(them, CmColors.Muted.copy(alpha = 0.7f))
    }
}

@Composable
private fun Bar(value: Int?, color: Color) {
    Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.06f))) {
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
            .background(Color.White.copy(alpha = 0.04f))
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
