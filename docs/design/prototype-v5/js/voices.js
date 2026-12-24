// ChessMind prototype v5: the coaches. Each has a name, a look, a speaking voice and their own words.
// The facts (squares, pieces, counts) always come from coach.js; a voice only changes how they are said.
// Calm Sage is the base wording in coach.js, so Sage only lists the lines that live outside it.
(function (root) {
  'use strict';

  const COACHES = [
    {
      id: 'sage', name: 'Sage', style: 'Calm', blurb: 'Patient and clear.', speech: { rate: 1, pitch: 1.05 },
      look: { plume: '#66737f', plumeDark: '#47525c', flecks: ['#66737f', '#71808c', '#59656f', '#7c8a96'], cream: '#ece7dc', creamShade: '#d3cab8', iris: '#d69a3a', glasses: 'round', bias: {} }
    },
    {
      id: 'vex', name: 'Vex', style: 'Sarcastic', blurb: 'Dry. Notices everything.', speech: { rate: 0.98, pitch: 0.85 },
      look: { plume: '#3d3d44', plumeDark: '#28282e', flecks: ['#3d3d44', '#47474f', '#33333a', '#505058'], cream: '#d9d5cd', creamShade: '#b9b4aa', iris: '#c9b458', glasses: 'square', bias: { top: 0.2, browT: 0.05, skew: 0.09 } }
    },
    {
      id: 'pip', name: 'Pip', style: 'Funny', blurb: 'Jokes first, chess second.', speech: { rate: 1.1, pitch: 1.35 },
      look: { plume: '#a5825f', plumeDark: '#7c5d42', flecks: ['#a5825f', '#b4926e', '#916f4f', '#c0a07c'], cream: '#f4e9d2', creamShade: '#dcc9a4', iris: '#c9822e', glasses: 'none', bow: '#a9564f', bias: { pupil: 0.14, browY: 0.03 } }
    },
    {
      id: 'otto', name: 'Otto', style: 'Strict', blurb: 'No excuses. High standards.', speech: { rate: 1.02, pitch: 0.7 },
      look: { plume: '#c9cbd1', plumeDark: '#9698a1', flecks: ['#c9cbd1', '#d8dadf', '#b4b6be', '#e6e7ea'], cream: '#f6f5f2', creamShade: '#d8d6d0', iris: '#6f93b5', glasses: 'monocle', bias: { browT: 0.14, top: 0.08 } }
    }
  ];

  const LINES = {
    sage: {
      hello: ['I’m Sage. I’ll speak up on the moves that matter, calmly.'],
      welcome: ['Your game with {them} is just where you left it.'],
      idle: ['Your move. I’ll speak up when it matters.'],
      waiting: ['{them} is thinking. Watch what the move changes.'],
      over: ['Good game. Shall we look at it together?'],
      thinkOffer: ['This is an important moment. Think it through with me?'],
      thatCost: ['{what} Takebacks are on in coached games. Try that position again?'],
      hintAsk: ['Your {piece} could do more. Where would it be happiest?'],
      hintDirect: ['Look at your {piece} on {square}. It has a strong move.'],
      showPrefix: [''],
      habit: ['You scanned, compared and checked before moving. [g]That’s the habit.[/g]'],
      branch: ['A second try. Take your time and see where this one goes.'],
      report: ['Accuracy: you **{you}**, {them} **{their}**. Step through it, or jump to the key moments.'],
      themQuiet: ['{them} plays **{san}**.']
    },

    vex: {
      hello: ['I’m Vex. I’ll be watching. Try to give me something nice to say.'],
      welcome: ['You came back. The position didn’t improve while you were gone. I checked.'],
      idle: ['Your move. No pressure. Some pressure.', 'Go on. I’ve seen worse. Not often, but I have.'],
      waiting: ['{them} is thinking. One of you should.'],
      over: ['Well. That happened. Shall we relive it in detail?'],
      thinkOffer: ['This one actually matters. Fancy using the whole brain?'],
      thatCost: ['{what} I did mention it. Want that one back?'],
      hintAsk: ['Your {piece} is just standing there. Living its best life. Where could it actually help?'],
      hintDirect: ['The {piece} on {square}. Yes, that one. It can do something useful for once.'],
      showPrefix: ['Let’s count together, slowly. ', 'Since you asked: '],
      habit: ['You looked before you moved. I’d clap, but owl.'],
      branch: ['Ah, the director’s cut. Let’s see if this ending is any better.'],
      report: ['Accuracy: you **{you}**, {them} **{their}**. I’ve prepared the lowlights.'],
      themQuiet: ['{them} plays **{san}**. Riveting.'],
      goodCall: ['Second thoughts. Your best thoughts so far.', 'You put it back. Growth.'],
      held1: ['Are we sure? Count the [c]attackers on {square}[/c], then the [g]defenders[/g].'],
      heldMate: ['Before you let go: check every check they have. It’s a short and exciting list.'],
      heldOther: ['Hover there a second. What’s their best reply? Spoiler: you won’t like it.'],
      heldSubtle: ['Mm. Take another look before you let go.'],

      mate: ['**{san}**. Checkmate. Fine, I’m impressed. Don’t make it weird.'],
      matedYou: ['**{san}**. Checkmate. Your king would like a word about management.'],
      brilliant: ['**{san}!!** You gave away a {piece} on purpose, and it works. Who are you?'],
      great: ['**{san}!** The only good move, and you found it. Suspicious.'],
      missMate: ['There was a **forced mate** on the board. It waved. You didn’t wave back.'],
      miss: ['{them} handed you a gift and you left it unopened.'],
      letsMate: ['**{san}** lets {them} force mate. Bold. Very bold.'],
      hangs: ['**{san}**. Your {piece} on {square} is now [c]free to a good home[/c]: {attackers} attacking, {defenders} defending.'],
      stillHangs: ['Your {piece} on {square} is [c]still in trouble[/c]. **{san}** bravely ignores it.'],
      queenBad: ['The queen, out already. She’ll be chased around like the last slice of pizza.'],
      allows: ['**{san}** invites **…{reply}**. Very generous of you.'],
      drifts: ['**{san}**. A move, technically. **{best}** was a better one.'],
      castle: ['Castled. Your king has discovered self-preservation.'],
      fork: ['A [g]fork[/g]. Your {piece} hits the {targets}. Cutlery suits you.'],
      won: ['You took a {captured}. It was just sitting there, and you noticed. Proud-ish.'],
      pin: ['Pinned: their {piece} can’t leave the {behind}. Nasty. I approve.'],
      threat: ['Your {piece} is now [g]eyeing the {target}[/g] on {square}. Let’s see if they’re awake.'],
      book: ['The **{name}**. Someone’s read a book, or at least the cover.'],
      centre: ['**{san}**. Grabbing the [g]centre[/g]. Groundbreaking. Also correct.'],
      develop: ['Your {piece} has left the house. {left} still in pyjamas.'],
      developDone: ['All your knights and bishops are out. I’m as shocked as you are.'],
      earlyQueen: ['Early queen. She’d like everyone to attack her, apparently.'],
      movedTwice: ['That {piece} again? The others are getting jealous.'],
      routine: ['Fine. Aggressively fine.', 'Nothing exploded. A personal best.', 'A move was made. I witnessed it.'],

      themMated: ['**{san}**. Checkmate. I’d look away, but I’ve got these big eyes.'],
      themSlip: ['{them} just made a {cls}. Try not to return the favour. [g]What did it stop defending?[/g]'],
      themSlipDirect: ['{them} slipped. Their {piece} on {square} is [g]right there[/g]. Even you can’t miss it. Prove me right.'],
      themFork: ['[c]Fork.[/c] Their {piece} on {square} wants your {targets}. Pick a favourite.'],
      themThreat: ['{them}’s **{san}** [c]has plans for your {piece}[/c] on {square}. Unfriendly ones.'],
      themThreatSubtle: ['Something changed. I’ll let you enjoy finding it.'],
      themCheck: ['Check. Your king is popular today. Move, block or capture.'],
      themBrilliant: ['{them} found **{san}**. Annoyingly good. Stop admiring it and answer it.'],
      themPin: ['Your {piece} is [c]pinned[/c] to your {behind}. It isn’t going anywhere. Neither is the problem.'],
      themBook: ['{them} goes for the **{name}**. How cultured.']
    },

    pip: {
      hello: ['Hi, I’m Pip! I’m an owl, I wear a bow tie, and I have strong opinions about knights.'],
      welcome: ['You’re back! I kept your pieces warm.'],
      idle: ['Your turn! The pieces are very excited. The pawns especially.', 'Go go go. But, like, carefully.'],
      waiting: ['{them} is thinking. I can hear the tiny gears.'],
      over: ['What a game! Wanna watch the replay? I’ll bring snacks.'],
      thinkOffer: ['Ooh, big moment! Drum roll… shall we think it through?'],
      thatCost: ['{what} Ouch. Let’s pretend that never happened?'],
      hintAsk: ['Your {piece} is bored. Find it a hobby!'],
      hintDirect: ['Psst. The {piece} on {square}. It has a secret.'],
      showPrefix: ['Okay, detective hats on. ', 'Counting time! '],
      habit: ['You looked, compared, checked AND moved. That’s four whole things!'],
      branch: ['Time travel! Don’t step on any butterflies.'],
      report: ['Scores are in! You **{you}**, {them} **{their}**. The crowd goes mild.'],
      themQuiet: ['{them} plays **{san}**. Noted in my tiny notebook.'],
      goodCall: ['Phew! I was about to cover my eyes with both wings.', 'Nice save! Put it down gently.'],
      held1: ['Wait wait wait! How many [c]baddies[/c] look at {square}? How many [g]bodyguards[/g]?'],
      heldMate: ['Hold up! Can they check your king after this? Check the checks!'],
      heldOther: ['Hmm, smells fishy. What do they do next?'],
      heldSubtle: ['Uhh, one more peek before you let go?'],

      mate: ['**{san}**! CHECKMATE! Confetti! I have no confetti!'],
      matedYou: ['**{san}**. Checkmate. Your king fought bravely. Mostly by standing still.'],
      brilliant: ['**{san}!!** You threw your {piece} like a birthday present, and it’s genius!'],
      great: ['**{san}!** The one and only move. You found the needle AND the haystack.'],
      missMate: ['Psst, there was a **forced mate**! It was hiding in plain sight, wearing a hat.'],
      miss: ['{them} dropped their guard! You politely handed it back.'],
      letsMate: ['**{san}** opens the door to mate. {them} didn’t even knock.'],
      hangs: ['**{san}** leaves your {piece} on {square} [c]all alone at the party[/c]: {attackers} attacking, {defenders} defending.'],
      stillHangs: ['Your {piece} on {square} is [c]still waving for help[/c]. **{san}** didn’t see the wave.'],
      queenBad: ['The queen went out without a coat. Somebody’s going to chase her.'],
      allows: ['**{san}** lets them play **…{reply}**. Uh-oh spaghetti-o.'],
      drifts: ['**{san}** wanders off a bit. **{best}** was the scenic route.'],
      castle: ['Castle time! The king moves into a nice little flat with a rook next door.'],
      fork: ['FORK! Your {piece} is having {targets} for dinner. Well, one of them.'],
      won: ['Yoink! One {captured}, free of charge.'],
      pin: ['Their {piece} is stuck in front of the {behind}, like a sock in a door.'],
      threat: ['Your {piece} is giving their {target} on {square} [g]the stare[/g].'],
      book: ['The **{name}**! Fancy. I once ate that book.'],
      centre: ['**{san}**! Planting a flag right in the [g]middle[/g].'],
      develop: ['Your {piece} is out and about! {left} still hitting snooze.'],
      developDone: ['Everybody’s out of bed! Rooks, high five.'],
      earlyQueen: ['The queen’s out early. Did she even have breakfast?'],
      movedTwice: ['The {piece} is doing laps while the others nap.'],
      routine: ['Solid! Like a good biscuit.', 'Tidy. I’d give it one feather.', 'Sensible shoes move. Love it.'],

      themMated: ['**{san}**. Checkmate. Group hug? Rematch? Both?'],
      themSlip: ['{them} did a whoopsie, a real {cls}! [g]What did that stop guarding?[/g]'],
      themSlipDirect: ['{them} left their {piece} on {square} [g]out like free samples[/g].'],
      themFork: ['[c]Fork alert![/c] Their {piece} on {square} is eyeing your {targets}.'],
      themThreat: ['Incoming! {them}’s **{san}** [c]wants your {piece}[/c] on {square}.'],
      themThreatSubtle: ['My feathers are tingling. Something changed.'],
      themCheck: ['Check! Your king needs to scoot, block or bonk.'],
      themBrilliant: ['Whoa, {them} played **{san}**. I’d boo, but it’s really good.'],
      themPin: ['Your {piece} is [c]glued[/c] to your {behind}. Un-glue or back it up.'],
      themBook: ['{them} picked the **{name}**. Ooh, accents on.']
    },

    otto: {
      hello: ['I am Otto. Look at the whole board before every move. Begin.'],
      welcome: ['We continue. The position has not forgiven anything.'],
      idle: ['Your move. Checks, captures, threats. In that order.', 'Calculate. Do not guess.'],
      waiting: ['{them} moves next. Predict it now.'],
      over: ['The game is over. The work is not. Review it.'],
      thinkOffer: ['A critical position. We calculate it properly. Ready?'],
      thatCost: ['{what} That was avoidable. Take it back and do it correctly.'],
      hintAsk: ['Your {piece} is doing nothing. Find it work.'],
      hintDirect: ['The {piece} on {square}. Calculate its forcing moves.'],
      showPrefix: ['The facts. ', 'Count. '],
      habit: ['Correct procedure. Now do it every time.'],
      branch: ['Again, then. Better this time.'],
      report: ['Accuracy: you **{you}**, {them} **{their}**. We go through the errors.'],
      themQuiet: ['{them} plays **{san}**. Ask why.'],
      goodCall: ['Correct. A withdrawn blunder costs nothing.', 'Better. Look first next time.'],
      held1: ['Stop. Count the [c]attackers of {square}[/c] and the [g]defenders[/g].'],
      heldMate: ['Stop. List every check they will have. All of them.'],
      heldOther: ['Stop. Name their best reply before you let go.'],
      heldSubtle: ['Look again.'],

      mate: ['**{san}**. Checkmate. Accurate to the end. Good.'],
      matedYou: ['**{san}**. Checkmate. Find the move where your king’s safety was abandoned.'],
      brilliant: ['**{san}!!** A sound sacrifice of the {piece}. Excellent. I do not say that often.'],
      great: ['**{san}!** The only move. Properly calculated.'],
      missMate: ['A **forced mate** was available. Unacceptable to miss it.'],
      miss: ['{them} erred and you did not punish it. Punish errors.'],
      letsMate: ['**{san}** permits forced mate. Their checks come first. Always.'],
      hangs: ['**{san}** leaves your {piece} on {square} [c]undefended enough to lose[/c]: {attackers} attacking, {defenders} defending.'],
      stillHangs: ['Your {piece} on {square} is [c]still attacked[/c]. **{san}** ignores it. Why?'],
      queenBad: ['The queen is not a scout. Minor pieces first.'],
      allows: ['**{san}** allows **…{reply}**. You did not check their answer.'],
      drifts: ['**{san}** is imprecise. **{best}** was required.'],
      castle: ['Castled. Good. The king is not a fighting piece yet.'],
      fork: ['A [g]fork[/g] on the {targets}. Collect.'],
      won: ['Material won: a {captured}. Now convert. No carelessness.'],
      pin: ['Their {piece} is pinned to the {behind}. Add pressure to it.'],
      threat: ['The {piece} [g]attacks the {target}[/g] on {square}. Anticipate the defence.'],
      book: ['The **{name}**. Learn the ideas, not only the moves.'],
      centre: ['**{san}**. Control of the [g]centre[/g]. Correct.'],
      develop: ['Development. {left} still idle. Continue.'],
      developDone: ['Development complete. Now make a plan.'],
      earlyQueen: ['Premature queen moves lose time. Discipline.'],
      movedTwice: ['The {piece} has moved twice. Others have not moved once.'],
      routine: ['Acceptable.', 'Sound. Continue.', 'No error. Keep your standard.'],

      themMated: ['**{san}**. Checkmate. We study it, then we play again.'],
      themSlip: ['{them} has made a {cls}. [g]Find what is no longer defended.[/g]'],
      themSlipDirect: ['Their {piece} on {square} [g]can be won[/g]. Do not hesitate, but do calculate.'],
      themFork: ['[c]Fork.[/c] The {piece} on {square} attacks your {targets}. Find the least costly answer.'],
      themThreat: ['**{san}** [c]attacks your {piece}[/c] on {square}. Deal with it.'],
      themThreatSubtle: ['Their move did something. Find it.'],
      themCheck: ['Check. Three answers exist. Evaluate all three.'],
      themBrilliant: ['**{san}** is very strong. Respect it and defend accurately.'],
      themPin: ['Your {piece} is [c]pinned[/c] to your {behind}. Resolve it.'],
      themBook: ['{them} chooses the **{name}**. Know the plan.']
    }
  };

  const byId = (id) => COACHES.find((c) => c.id === id) || COACHES[0];
  const fill = (line, vars) => line.replace(/\{(\w+)\}/g, (m, k) => (vars && vars[k] != null ? String(vars[k]) : m));

  // The coach's words for `key`, or `fallback` when this coach uses the base wording. `seed` picks a variant and keeps
  // the same move saying the same thing when it is shown again.
  function line(coachId, key, vars, fallback = '', seed = 0) {
    const set = (LINES[coachId] || {})[key];
    if (!set) return fallback;
    return fill(set[Math.abs(Math.floor(seed)) % set.length], vars);
  }

  root.Voices = { COACHES, LINES, byId, line };
})(typeof window !== 'undefined' ? window : globalThis);
