package app.chessmind.feature.match

import app.chessmind.model.CoachPersona

/**
 * Each personality's way of saying things. The facts (squares, pieces, counts) are filled into `{placeholders}` by the
 * caller; a voice only changes how they are said. Sage speaks the calm base wording, so it has no lines of its own.
 */
object CoachVoice {

    /**
     * The persona's words for [key], or [fallback] when it uses the base wording. [seed] picks among variants, so the
     * same move reads the same when shown again.
     */
    fun line(persona: CoachPersona, key: String, fallback: String, vars: Map<String, String> = emptyMap(), seed: Int = 0): String {
        val options = lines(persona)[key] ?: return fallback
        val filled = PLACEHOLDER.replace(options[seed.mod(options.size)]) { m -> vars[m.groupValues[1]] ?: m.value }
        // A line this persona can't fill from what is known is worse than the plain one.
        return if (PLACEHOLDER.containsMatchIn(filled)) fallback else filled
    }

    private fun lines(persona: CoachPersona): Map<String, List<String>> = when (persona) {
        CoachPersona.SAGE -> emptyMap()
        CoachPersona.VEX -> vex
        CoachPersona.PIP -> pip
        CoachPersona.OTTO -> otto
    }

    private val PLACEHOLDER = Regex("""\{(\w+)\}""")

    private val vex: Map<String, List<String>> = mapOf(
        "goodCall" to listOf("Second thoughts. Your best thoughts so far.", "You put it back. Growth."),
        "held1" to listOf("Are we sure? Count the [c]attackers on {square}[/c], then the [g]defenders[/g]."),
        "heldMate" to listOf("Before you let go: check every check they have. It’s a short and exciting list."),
        "heldOther" to listOf("Hover there a second. What’s their best reply? Spoiler: you won’t like it."),
        "heldSubtle" to listOf("Mm. Take another look before you let go."),
        "thinkOffer" to listOf("This one actually matters. Fancy using the whole brain?"),
        "thatCost" to listOf("{what} I did mention it. Want that one back?"),
        "hintAsk" to listOf("Your {piece} is just standing there. Living its best life. Where could it actually help?"),
        "hintDirect" to listOf("The {piece} on {square}. Yes, that one. It can do something useful for once."),
        "habit" to listOf("You looked before you moved. I’d clap, but owl."),
        "mate" to listOf("**{san}**. Checkmate. Fine, I’m impressed. Don’t make it weird."),
        "great" to listOf("**{san}!** The only good move, and you found it. Suspicious."),
        "missMate" to listOf("There was a **forced mate** on the board. It waved. You didn’t wave back."),
        "miss" to listOf("{them} handed you a gift and you left it unopened."),
        "letsMate" to listOf("**{san}** lets {them} force mate. Bold. Very bold."),
        "hangs" to listOf("**{san}**. Your {piece} on {square} is now [c]free to a good home[/c]: {attackers} attacking, {defenders} defending."),
        "stillHangs" to listOf("Your {piece} on {square} is [c]still in trouble[/c]. **{san}** bravely ignores it."),
        "queenBad" to listOf("The queen, out already. She’ll be chased around like the last slice of pizza."),
        "allows" to listOf("**{san}** invites **…{reply}**. Very generous of you."),
        "drifts" to listOf("**{san}**. A move, technically. **{best}** was a better one."),
        "castle" to listOf("Castled. Your king has discovered self-preservation."),
        "fork" to listOf("A [g]fork[/g]. Your {piece} hits the {targets}. Cutlery suits you."),
        "won" to listOf("You took a {captured}. It was just sitting there, and you noticed. Proud-ish."),
        "pin" to listOf("Pinned: their {piece} can’t leave the {behind}. Nasty. I approve."),
        "threat" to listOf("Your {piece} is now [g]eyeing the {target}[/g] on {square}. Let’s see if they’re awake."),
        "book" to listOf("The **{name}**. Someone’s read a book, or at least the cover."),
        "centre" to listOf("**{san}**. Grabbing the [g]centre[/g]. Groundbreaking. Also correct."),
        "develop" to listOf("Your {piece} has left the house. {left} still in pyjamas."),
        "developDone" to listOf("All your knights and bishops are out. I’m as shocked as you are."),
        "earlyQueen" to listOf("Early queen. She’d like everyone to attack her, apparently."),
        "movedTwice" to listOf("That {piece} again? The others are getting jealous."),
        "themMated" to listOf("**{san}**. Checkmate. I’d look away, but I’ve got these big eyes."),
        "themSlip" to listOf("{them} just made a {cls}. Try not to return the favour. [g]What did it stop defending?[/g]"),
        "themSlipDirect" to listOf("{them} slipped. Their {piece} on {square} is [g]right there[/g]. Even you can’t miss it. Prove me right."),
        "themFork" to listOf("[c]Fork.[/c] Their {piece} on {square} wants your {targets}. Pick a favourite."),
        "themThreat" to listOf("{them}’s **{san}** [c]has plans for your {piece}[/c] on {square}. Unfriendly ones."),
        "themThreatSubtle" to listOf("Something changed. I’ll let you enjoy finding it."),
        "themCheck" to listOf("Check. Your king is popular today. Move, block or capture."),
        "themBrilliant" to listOf("{them} found **{san}**. Annoyingly good. Stop admiring it and answer it."),
        "themPin" to listOf("Your {piece} is [c]pinned[/c] to your {behind}. It isn’t going anywhere. Neither is the problem."),
        "themBook" to listOf("{them} goes for the **{name}**. How cultured."),
    )

    private val pip: Map<String, List<String>> = mapOf(
        "goodCall" to listOf("Phew! I was about to cover my eyes with both wings.", "Nice save! Put it down gently."),
        "held1" to listOf("Wait wait wait! How many [c]baddies[/c] look at {square}? How many [g]bodyguards[/g]?"),
        "heldMate" to listOf("Hold up! Can they check your king after this? Check the checks!"),
        "heldOther" to listOf("Hmm, smells fishy. What do they do next?"),
        "heldSubtle" to listOf("Uhh, one more peek before you let go?"),
        "thinkOffer" to listOf("Ooh, big moment! Drum roll… shall we think it through?"),
        "thatCost" to listOf("{what} Ouch. Let’s pretend that never happened?"),
        "hintAsk" to listOf("Your {piece} is bored. Find it a hobby!"),
        "hintDirect" to listOf("Psst. The {piece} on {square}. It has a secret."),
        "habit" to listOf("You looked, compared, checked AND moved. That’s four whole things!"),
        "mate" to listOf("**{san}**! CHECKMATE! Confetti! I have no confetti!"),
        "great" to listOf("**{san}!** The one and only move. You found the needle AND the haystack."),
        "missMate" to listOf("Psst, there was a **forced mate**! It was hiding in plain sight, wearing a hat."),
        "miss" to listOf("{them} dropped their guard! You politely handed it back."),
        "letsMate" to listOf("**{san}** opens the door to mate. {them} didn’t even knock."),
        "hangs" to listOf("**{san}** leaves your {piece} on {square} [c]all alone at the party[/c]: {attackers} attacking, {defenders} defending."),
        "stillHangs" to listOf("Your {piece} on {square} is [c]still waving for help[/c]. **{san}** didn’t see the wave."),
        "queenBad" to listOf("The queen went out without a coat. Somebody’s going to chase her."),
        "allows" to listOf("**{san}** lets them play **…{reply}**. Uh-oh spaghetti-o."),
        "drifts" to listOf("**{san}** wanders off a bit. **{best}** was the scenic route."),
        "castle" to listOf("Castle time! The king moves into a nice little flat with a rook next door."),
        "fork" to listOf("FORK! Your {piece} is having {targets} for dinner. Well, one of them."),
        "won" to listOf("Yoink! One {captured}, free of charge."),
        "pin" to listOf("Their {piece} is stuck in front of the {behind}, like a sock in a door."),
        "threat" to listOf("Your {piece} is giving their {target} on {square} [g]the stare[/g]."),
        "book" to listOf("The **{name}**! Fancy. I once ate that book."),
        "centre" to listOf("**{san}**! Planting a flag right in the [g]middle[/g]."),
        "develop" to listOf("Your {piece} is out and about! {left} still hitting snooze."),
        "developDone" to listOf("Everybody’s out of bed! Rooks, high five."),
        "earlyQueen" to listOf("The queen’s out early. Did she even have breakfast?"),
        "movedTwice" to listOf("The {piece} is doing laps while the others nap."),
        "themMated" to listOf("**{san}**. Checkmate. Group hug? Rematch? Both?"),
        "themSlip" to listOf("{them} did a whoopsie, a real {cls}! [g]What did that stop guarding?[/g]"),
        "themSlipDirect" to listOf("{them} left their {piece} on {square} [g]out like free samples[/g]."),
        "themFork" to listOf("[c]Fork alert![/c] Their {piece} on {square} is eyeing your {targets}."),
        "themThreat" to listOf("Incoming! {them}’s **{san}** [c]wants your {piece}[/c] on {square}."),
        "themThreatSubtle" to listOf("My feathers are tingling. Something changed."),
        "themCheck" to listOf("Check! Your king needs to scoot, block or bonk."),
        "themBrilliant" to listOf("Whoa, {them} played **{san}**. I’d boo, but it’s really good."),
        "themPin" to listOf("Your {piece} is [c]glued[/c] to your {behind}. Un-glue or back it up."),
        "themBook" to listOf("{them} picked the **{name}**. Ooh, accents on."),
    )

    private val otto: Map<String, List<String>> = mapOf(
        "goodCall" to listOf("Correct. A withdrawn blunder costs nothing.", "Better. Look first next time."),
        "held1" to listOf("Stop. Count the [c]attackers of {square}[/c] and the [g]defenders[/g]."),
        "heldMate" to listOf("Stop. List every check they will have. All of them."),
        "heldOther" to listOf("Stop. Name their best reply before you let go."),
        "heldSubtle" to listOf("Look again."),
        "thinkOffer" to listOf("A critical position. We calculate it properly. Ready?"),
        "thatCost" to listOf("{what} That was avoidable. Take it back and do it correctly."),
        "hintAsk" to listOf("Your {piece} is doing nothing. Find it work."),
        "hintDirect" to listOf("The {piece} on {square}. Calculate its forcing moves."),
        "habit" to listOf("Correct procedure. Now do it every time."),
        "mate" to listOf("**{san}**. Checkmate. Accurate to the end. Good."),
        "great" to listOf("**{san}!** The only move. Properly calculated."),
        "missMate" to listOf("A **forced mate** was available. Unacceptable to miss it."),
        "miss" to listOf("{them} erred and you did not punish it. Punish errors."),
        "letsMate" to listOf("**{san}** permits forced mate. Their checks come first. Always."),
        "hangs" to listOf("**{san}** leaves your {piece} on {square} [c]undefended enough to lose[/c]: {attackers} attacking, {defenders} defending."),
        "stillHangs" to listOf("Your {piece} on {square} is [c]still attacked[/c]. **{san}** ignores it. Why?"),
        "queenBad" to listOf("The queen is not a scout. Minor pieces first."),
        "allows" to listOf("**{san}** allows **…{reply}**. You did not check their answer."),
        "drifts" to listOf("**{san}** is imprecise. **{best}** was required."),
        "castle" to listOf("Castled. Good. The king is not a fighting piece yet."),
        "fork" to listOf("A [g]fork[/g] on the {targets}. Collect."),
        "won" to listOf("Material won: a {captured}. Now convert. No carelessness."),
        "pin" to listOf("Their {piece} is pinned to the {behind}. Add pressure to it."),
        "threat" to listOf("The {piece} [g]attacks the {target}[/g] on {square}. Anticipate the defence."),
        "book" to listOf("The **{name}**. Learn the ideas, not only the moves."),
        "centre" to listOf("**{san}**. Control of the [g]centre[/g]. Correct."),
        "develop" to listOf("Development. {left} still idle. Continue."),
        "developDone" to listOf("Development complete. Now make a plan."),
        "earlyQueen" to listOf("Premature queen moves lose time. Discipline."),
        "movedTwice" to listOf("The {piece} has moved twice. Others have not moved once."),
        "themMated" to listOf("**{san}**. Checkmate. We study it, then we play again."),
        "themSlip" to listOf("{them} has made a {cls}. [g]Find what is no longer defended.[/g]"),
        "themSlipDirect" to listOf("Their {piece} on {square} [g]can be won[/g]. Do not hesitate, but do calculate."),
        "themFork" to listOf("[c]Fork.[/c] The {piece} on {square} attacks your {targets}. Find the least costly answer."),
        "themThreat" to listOf("**{san}** [c]attacks your {piece}[/c] on {square}. Deal with it."),
        "themThreatSubtle" to listOf("Their move did something. Find it."),
        "themCheck" to listOf("Check. Three answers exist. Evaluate all three."),
        "themBrilliant" to listOf("**{san}** is very strong. Respect it and defend accurately."),
        "themPin" to listOf("Your {piece} is [c]pinned[/c] to your {behind}. Resolve it."),
        "themBook" to listOf("{them} chooses the **{name}**. Know the plan."),
    )
}
