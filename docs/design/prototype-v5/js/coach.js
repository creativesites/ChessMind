// ChessMind prototype v5: the coach. Every claim is built from board facts or the engine's line.
// Markup in coach text: **bold**, [c]coral[/c] for threats, [g]emerald[/g] for support.
(function (root) {
  'use strict';
  const C = root.Chess, E = root.Engine;
  const { PAWN, KNIGHT, BISHOP, ROOK, QUEEN, KING, NAMES, sqName } = C;
  const VAL = E.VAL;

  const CLASSES = {
    brilliant: { label: 'Brilliant', glyph: '!!', color: '#3fb8ae' },
    great: { label: 'Great move', glyph: '!', color: '#5b8fd8' },
    best: { label: 'Best move', glyph: '★', color: '#64a66c' },
    excellent: { label: 'Excellent', glyph: '✓', color: '#7ea873' },
    good: { label: 'Good', glyph: '✓', color: '#8b9885' },
    book: { label: 'Book', glyph: '≡', color: '#a7937b' },
    inaccuracy: { label: 'Inaccuracy', glyph: '?!', color: '#d6aa42' },
    mistake: { label: 'Mistake', glyph: '?', color: '#d68742' },
    miss: { label: 'Missed chance', glyph: '✕', color: '#cf6d79' },
    blunder: { label: 'Blunder', glyph: '??', color: '#ce544b' },
    threat: { label: 'Watch out', glyph: '!', color: '#d8735c' },
    chance: { label: 'Your chance', glyph: '◎', color: '#bb9b55' },
    idea: { label: 'Idea', glyph: '✦', color: '#5aa793' }
  };

  const BOOK = [
    ['Italian Game', 'e2e4 e7e5 g1f3 b8c6 f1c4 f8c5 c2c3 g8f6 d2d3 d7d6 e1g1'],
    ['Two Knights Defence', 'e2e4 e7e5 g1f3 b8c6 f1c4 g8f6 d2d3 f8c5'],
    ['Ruy López', 'e2e4 e7e5 g1f3 b8c6 f1b5 a7a6 b5a4 g8f6 e1g1 f8e7'],
    ['Scotch Game', 'e2e4 e7e5 g1f3 b8c6 d2d4 e5d4 f3d4 g8f6'],
    ['Petrov Defence', 'e2e4 e7e5 g1f3 g8f6 f3e5 d7d6 e5f3 f6e4'],
    ['Philidor Defence', 'e2e4 e7e5 g1f3 d7d6 d2d4 e5d4 f3d4'],
    ['Vienna Game', 'e2e4 e7e5 b1c3 g8f6 f2f4'],
    ["King's Gambit", 'e2e4 e7e5 f2f4 e5f4 g1f3'],
    ['Sicilian Defence', 'e2e4 c7c5 g1f3 d7d6 d2d4 c5d4 f3d4 g8f6 b1c3 a7a6'],
    ['Sicilian Defence', 'e2e4 c7c5 g1f3 b8c6 d2d4 c5d4 f3d4'],
    ['French Defence', 'e2e4 e7e6 d2d4 d7d5 b1c3 g8f6'],
    ['Caro-Kann Defence', 'e2e4 c7c6 d2d4 d7d5 b1c3 d5e4 c3e4'],
    ['Scandinavian Defence', 'e2e4 d7d5 e4d5 d8d5 b1c3 d5a5'],
    ["Queen's Gambit", 'd2d4 d7d5 c2c4 e7e6 b1c3 g8f6 c1g5 f8e7'],
    ['Slav Defence', 'd2d4 d7d5 c2c4 c7c6 g1f3 g8f6'],
    ['London System', 'd2d4 d7d5 g1f3 g8f6 c1f4 c7c5 e2e3 b8c6'],
    ['London System', 'd2d4 g8f6 c1f4 d7d5 e2e3'],
    ["King's Indian Defence", 'd2d4 g8f6 c2c4 g7g6 b1c3 f8g7 e2e4 d7d6'],
    ['English Opening', 'c2c4 e7e5 b1c3 g8f6 g1f3 b8c6'],
    ['Réti Opening', 'g1f3 d7d5 g2g3 g8f6 f1g2']
  ].map(([name, s]) => ({ name, moves: s.split(' ') }));

  const linesThrough = (ucis) => (ucis.length ? BOOK.filter((l) => ucis.length <= l.moves.length && ucis.every((u, i) => l.moves[i] === u)) : []);
  // Whether the moves are still in the book at all.
  const theory = (ucis) => linesThrough(ucis).length > 0;
  // The opening's name, once the moves settle which one it is (1. e4 alone could become many).
  function opening(ucis) {
    const names = new Set(linesThrough(ucis).map((l) => l.name));
    return names.size === 1 ? names.values().next().value : null;
  }

  const wp = (cp) => 1 / (1 + Math.exp(-cp / 260));
  const nm = (v) => NAMES[Math.abs(v)];
  const list = (items) => items.length < 2 ? items.join('') : items.slice(0, -1).join(', ') + ' and ' + items[items.length - 1];
  const plural = (n, w) => `${n} ${w}${n === 1 ? '' : 's'}`;
  const pick = (arr, k) => arr[Math.abs(k) % arr.length];

  // Best material the side to move can win on `sq` by trading (smallest attacker first).
  function exchange(pos, sq) {
    const victim = Math.abs(pos.b[sq]);
    const from = pos.attackers(sq, pos.side).sort((a, b) => (Math.abs(pos.b[a]) === KING ? 1e6 : VAL[Math.abs(pos.b[a])]) - (Math.abs(pos.b[b]) === KING ? 1e6 : VAL[Math.abs(pos.b[b])]));
    for (const f of from) {
      const side = pos.side;
      const promo = Math.abs(pos.b[f]) === PAWN && (sq >> 3 === 0 || sq >> 3 === 7) ? QUEEN : 0;
      pos.make({ from: f, to: sq, flag: 1, promo });
      if (pos.inCheck(side)) { pos.unmake(); continue; }
      const gain = VAL[victim] - exchange(pos, sq);
      pos.unmake();
      return Math.max(0, gain);
    }
    return 0;
  }

  // Pieces of `side` the other side could win material from.
  function hanging(position, side) {
    const pos = position.clone();
    if (pos.side === side) { pos.side = -side; pos.ep = -1; }
    const out = [];
    for (let s = 0; s < 64; s++) {
      const v = pos.b[s];
      if (v * side <= 0 || Math.abs(v) === KING) continue;
      const gain = exchange(pos, s);
      if (gain >= 90) out.push({ square: s, piece: v, gain });
    }
    return out.sort((a, b) => b.gain - a.gain);
  }

  // Squares attacked by the piece standing on `from`.
  function reach(pos, from) {
    const v = pos.b[from], side = Math.sign(v), t = Math.abs(v), out = [];
    if (t === KNIGHT) return C.KN[from].filter((q) => pos.b[q] * side < 0);
    if (t === KING) return C.KI[from].filter((q) => pos.b[q] * side < 0);
    if (t === PAWN) {
      const f = from & 7, r = (from >> 3) + side;
      if (r >= 0 && r < 8) for (const df of [-1, 1]) if (f + df >= 0 && f + df < 8 && pos.b[f + df + 8 * r] * side < 0) out.push(f + df + 8 * r);
      return out;
    }
    const lo = t === BISHOP ? 4 : 0, hi = t === ROOK ? 4 : 8;
    for (let d = lo; d < hi; d++) for (const q of C.RAYS[from][d]) { if (pos.b[q]) { if (pos.b[q] * side < 0) out.push(q); break; } }
    return out;
  }

  function forkTargets(after, to) {
    const v = after.b[to], side = Math.sign(v), mine = VAL[Math.abs(v)];
    return reach(after, to).filter((q) => {
      const t = Math.abs(after.b[q]);
      return t === KING || (t !== PAWN && VAL[t] > mine) || (t !== PAWN && !after.attackers(q, -side).length);
    });
  }

  function pinFrom(after, sq) {
    const v = after.b[sq], side = Math.sign(v), t = Math.abs(v);
    if (t !== BISHOP && t !== ROOK && t !== QUEEN) return null;
    const lo = t === BISHOP ? 4 : 0, hi = t === ROOK ? 4 : 8;
    for (let d = lo; d < hi; d++) {
      let front = -1;
      for (const q of C.RAYS[sq][d]) {
        const p = after.b[q];
        if (!p) continue;
        if (p * side > 0) break;
        if (front < 0) { if (Math.abs(p) === KING) break; front = q; continue; }
        const behind = Math.abs(p), first = Math.abs(after.b[front]);
        if (first !== PAWN && (behind === KING || VAL[behind] > VAL[first] + 100)) return { pinned: front, behind: q };
        break;
      }
    }
    return null;
  }

  const homeMinors = (pos, side) => {
    const r = side > 0 ? 0 : 56;
    return [[1, KNIGHT], [6, KNIGHT], [2, BISHOP], [5, BISHOP]].filter(([f, t]) => pos.b[r + f] === side * t).map(([f, t]) => ({ square: r + f, type: t }));
  };

  // ---- Classification -----------------------------------------------------------------------------------------------

  /**
   * ctx: {pos (before), move, san, lines (all legal moves, mover's view), ucis (including this move), prevCls}
   */
  function classify(ctx) {
    const { pos, move, lines, ucis, prevCls } = ctx;
    const best = lines[0];
    const mine = lines.find((l) => l.move.from === move.from && l.move.to === move.to && l.move.promo === move.promo) || best;
    const loss = Math.max(0, wp(best.cp) - wp(mine.cp));
    const isBest = mine === best || best.cp - mine.cp <= 8;
    const after = pos.clone(); after.make(move);
    const captured = move.flag === 3 ? PAWN : Math.abs(pos.b[move.to]);
    const moved = Math.abs(pos.b[move.from]);
    // Material offered: what the opponent can win on the destination, minus what we just took.
    const probe = after.clone();
    const offered = moved === PAWN || moved === KING ? 0 : exchange(probe, move.to) - VAL[captured];
    const res = { loss, mine, best, after, captured, moved, offered, cls: 'good' };
    const mated = after.inCheck() && !after.legal().length;
    if (mated) res.cls = 'best';
    else if (lines.length === 1) res.cls = 'good';
    else if (offered >= 180 && loss < 0.06 && mine.cp > -60 && wp(lines[lines.length > 1 ? 1 : 0].cp) < 0.93) res.cls = 'brilliant';
    // A known opening move is never called a mistake: a shallow search is a poor judge of theory.
    else if (loss < 0.12 && theory(ucis) && ucis.length <= 12) res.cls = 'book';
    else if (isBest && lines[1] && wp(best.cp) - wp(lines[1].cp) > 0.17 && !(captured && VAL[captured] >= VAL[moved]) && wp(lines[1].cp) < 0.85) res.cls = 'great';
    else if (isBest) res.cls = 'best';
    else if (loss < 0.025) res.cls = 'excellent';
    else if (loss < 0.06) res.cls = 'good';
    else if ((prevCls === 'blunder' || prevCls === 'mistake') && wp(best.cp) > 0.68 && loss >= 0.1 && wp(mine.cp) > 0.3) res.cls = 'miss';
    else if (loss < 0.11) res.cls = 'inaccuracy';
    else if (loss < 0.22) res.cls = 'mistake';
    else res.cls = 'blunder';
    if (res.cls !== 'brilliant' && res.cls !== 'best' && best.mate > 0 && !(mine.mate > 0) && loss >= 0.03) res.cls = 'miss';
    return res;
  }

  // ---- What the coach says about a move -----------------------------------------------------------------------------

  const lineSan = (pos, pv, n) => {
    const p = pos.clone(), out = [];
    for (const m of pv.slice(0, n)) { out.push(C.san(p, m)); p.make(m); }
    return out;
  };

  const threatArrows = (pos, square) => pos.attackers(square, -Math.sign(pos.b[square])).map((from) => ({ from, to: square, kind: 'threat' }));

  /**
   * The note on a move. `who` is 'you' or 'them'. Returns {cls, priority, text, more, mood, marks, arrows, best}.
   * priority: 3 critical, 2 notable, 1 teaching, 0 routine.
   */
  function comment(ctx) {
    const { pos, move, san, who, names, prevMoves, ucis, level } = ctx;
    const k = classify(ctx);
    const { after, cls, best, mine, captured, moved } = k;
    const side = pos.side, me = who === 'you';
    const them = names.opp;
    const ply = ucis.length;
    const bestSan = C.san(pos.clone(), best.move);
    const reply = mine.pv[1];
    const replySan = reply ? lineSan(pos, mine.pv, 2)[1] : null;
    const openingName = opening(ucis);
    const prevName = opening(ucis.slice(0, -1));
    const wasHanging = hanging(pos, side);
    const nowHanging = hanging(after, side);
    const theirHanging = hanging(after, -side);
    const theirBefore = hanging(pos, -side);
    const out = { cls, key: null, vars: { san, them }, priority: 0, text: '', more: '', mood: 'calm', marks: [], arrows: [], bestMove: null, classification: k };
    const to = sqName(move.to), piece = nm(moved);
    const showBest = () => { out.bestMove = best.move; };
    const mated = after.inCheck() && !after.legal().length;
    const is = (key, vars) => { out.key = key; Object.assign(out.vars, vars); };

    const engineMore = () => {
      const bl = lineSan(pos, best.pv, 4).join(' ');
      const ml = lineSan(pos, mine.pv, 4).join(' ');
      return mine === best || best.pv[0] === mine.pv[0]
        ? `The line I see: **${bl}**.`
        : `${me ? 'You played' : them + ' played'} **${ml}**. Stronger was **${bl}**.`;
    };

    if (mated) {
      out.priority = 3; out.mood = me ? 'excited' : 'concerned';
      is(me ? 'mate' : 'themMated');
      out.text = me ? `**${san}** is checkmate. Every escape square is covered. Beautifully finished.` : `**${san}** is checkmate. Let’s look at where your king ran out of squares, then go again.`;
      return out;
    }

    const fork = forkTargets(after, move.to);
    const pin = pinFrom(after, move.to);
    const safe = !nowHanging.some((h) => h.square === move.to);
    const newThreats = theirHanging.filter((h) => !theirBefore.some((b) => b.square === h.square));

    if (me) {
      if (cls === 'brilliant') {
        is('brilliant', { piece });
        out.priority = 3; out.mood = 'excited';
        out.text = `**${san}!!** You offered your ${piece} and it’s sound. ${replySan ? `If ${them} takes it, the attack or the material comes back with interest.` : ''}`;
        out.more = engineMore();
        out.marks = [{ square: move.to, kind: 'support' }];
      } else if (cls === 'great') {
        is('great');
        out.priority = 3; out.mood = 'proud';
        out.text = pick([`**${san}!** That was the only move that keeps your edge. You found it.`, `**${san}!** A precise one. The other moves let ${them} back in.`], ply);
        out.more = engineMore();
      } else if (cls === 'miss') {
        out.priority = 2; out.mood = 'concerned'; showBest();
        is(best.mate > 0 ? 'missMate' : 'miss');
        out.text = best.mate > 0 ? `${them} left the door open: there was a **forced mate** here.` : `That’s playable, but ${them} had just slipped. There was a way to [g]punish it[/g].`;
        out.more = engineMore();
      } else if (cls === 'blunder' || cls === 'mistake' || cls === 'inaccuracy') {
        out.priority = cls === 'inaccuracy' ? 2 : 3; out.mood = cls === 'inaccuracy' ? 'thinking' : 'concerned'; showBest();
        const lost = nowHanging[0];
        if (mine.mate < 0) { is('letsMate'); out.text = `**${san}** lets ${them} force mate. Always count their checks first.`; }
        else if (lost && !wasHanging.some((h) => h.square === lost.square)) {
          const at = after.attackers(lost.square, -side), de = after.attackers(lost.square, side);
          is('hangs', { piece: nm(lost.piece), square: sqName(lost.square), attackers: at.length, defenders: de.length });
          out.text = `**${san}** leaves your ${nm(lost.piece)} on ${sqName(lost.square)} [c]loose[/c]: ${plural(at.length, 'attacker')}, ${plural(de.length, 'defender')}.`;
          out.arrows = threatArrows(after, lost.square);
          out.marks = [{ square: lost.square, kind: 'threat' }];
        } else if (lost) {
          is('stillHangs', { piece: nm(lost.piece), square: sqName(lost.square) });
          out.text = `Your ${nm(lost.piece)} on ${sqName(lost.square)} [c]still needs help[/c]. **${san}** looks elsewhere.`;
          out.arrows = threatArrows(after, lost.square);
        } else if (moved === QUEEN && ply <= 14) { is('queenBad'); out.text = `The queen out this early becomes a target. Knights and bishops first.`; }
        else if (replySan) {
          is('allows', { reply: replySan });
          out.text = `**${san}** allows **…${replySan}**, a strong answer. ${cls === 'inaccuracy' ? 'A small slip.' : 'Look for their reply before you move.'}`;
          if (reply) out.arrows = [{ from: reply.from, to: reply.to, kind: 'threat' }];
        } else { is('drifts', { best: bestSan }); out.text = `**${san}** gives away some of your position. **${bestSan}** kept more.`; }
        out.more = engineMore();
      } else if (move.flag === 4) {
        out.priority = 1; out.mood = 'happy';
        is('castle');
        out.text = 'Castled. Your king is tucked away and your rook joins the game. [g]Two jobs, one move[/g].';
      } else if (fork.length >= 2 && safe) {
        out.priority = 2; out.mood = 'proud';
        is('fork', { piece, targets: list(fork.slice(0, 2).map((q) => nm(after.b[q]))) });
        out.text = `A [g]fork[/g]: your ${piece} hits the ${list(fork.slice(0, 2).map((q) => nm(after.b[q])))} at once.`;
        out.arrows = fork.map((q) => ({ from: move.to, to: q, kind: 'support' }));
      } else if (captured && VAL[captured] - (safe ? 0 : VAL[moved]) >= 180) {
        out.priority = 2; out.mood = 'happy';
        is('won', { captured: nm(captured) });
        out.text = `Nice. You won ${VAL[captured] >= 500 ? 'the ' + nm(captured) : 'material: that ' + nm(captured) + ' was there for the taking'}. Now keep your pieces protected.`;
      } else if (pin && safe) {
        out.priority = 2; out.mood = 'proud';
        is('pin', { piece: nm(after.b[pin.pinned]), behind: nm(after.b[pin.behind]) });
        out.text = `That [g]pins[/g] their ${nm(after.b[pin.pinned])} to the ${nm(after.b[pin.behind])}. It can’t move without a price.`;
        out.arrows = [{ from: move.to, to: pin.behind, kind: 'support' }];
      } else if (newThreats.length && safe) {
        out.priority = 1; out.mood = 'happy';
        is('threat', { piece, target: nm(newThreats[0].piece), square: sqName(newThreats[0].square) });
        out.text = `Good pressure: your ${piece} now [g]threatens the ${nm(newThreats[0].piece)}[/g] on ${sqName(newThreats[0].square)}. See how they answer.`;
        out.arrows = [{ from: move.to, to: newThreats[0].square, kind: 'support' }];
      } else if (cls === 'book' && openingName && openingName !== prevName) {
        out.priority = 1; out.mood = 'happy';
        is('book', { name: openingName });
        out.text = `This is the **${openingName}**. Fight for the centre, develop, then castle.`;
      } else if (moved === PAWN && ply <= 6 && [27, 28, 35, 36].includes(move.to)) {
        out.priority = 1; out.mood = 'happy';
        is('centre');
        out.text = `**${san}** claims the [g]centre[/g] and opens lines for your pieces.`;
      } else if ((moved === KNIGHT || moved === BISHOP) && ply <= 20 && (side > 0 ? move.from < 8 : move.from >= 56)) {
        out.priority = 1; out.mood = 'happy';
        const left = homeMinors(after, side).length;
        is(left ? 'develop' : 'developDone', { piece, left: plural(left, 'minor piece') });
        out.text = left ? `Good development. Your ${piece} is in play; ${plural(left, 'minor piece')} still at home.` : 'All your knights and bishops are out. Time to connect the rooks.';
      } else if (moved === QUEEN && ply <= 10 && homeMinors(after, side).length >= 3 && !captured) {
        out.priority = 1; out.mood = 'thinking';
        is('earlyQueen');
        out.text = 'Early queen moves can cost time: every attack on her develops their pieces.';
      } else if (cls !== 'book' && ply <= 16 && !captured && moved !== PAWN && moved !== KING && prevMoves.some((m, i) => i % 2 === (ply - 1) % 2 && m.to === move.from)) {
        out.priority = 1; out.mood = 'thinking';
        is('movedTwice', { piece });
        out.text = `The ${piece} has moved twice while others wait at home. Could a new piece join instead?`;
      } else {
        is('routine');
        out.text = pick(['A solid move.', 'That keeps things tidy.', 'Sensible. Nothing is left loose.'], ply);
        out.mood = 'calm';
      }
    } else {
      // The opponent's move: point out what it does, without giving the answer away.
      const myLoose = theirHanging; // "their" from the mover's view = the player's pieces
      if (cls === 'blunder' || cls === 'mistake') {
        out.priority = 3; out.mood = 'surprised'; out.cls = 'chance';
        if (level === 'direct' && nowHanging[0]) is('themSlipDirect', { piece: nm(nowHanging[0].piece), square: sqName(nowHanging[0].square) });
        else is('themSlip', { cls });
        out.text = level === 'direct' && nowHanging[0]
          ? `${them} slipped. Their ${nm(nowHanging[0].piece)} on ${sqName(nowHanging[0].square)} is [g]there to be won[/g].`
          : `${them} just made a ${cls}. [g]Look closely[/g]: what did that move stop defending?`;
        if (level === 'direct' && nowHanging[0]) out.marks = [{ square: nowHanging[0].square, kind: 'gold' }];
      } else if (fork.length >= 2 && safe) {
        out.priority = 3; out.mood = 'surprised'; out.cls = 'threat';
        is('themFork', { piece, square: to, targets: list(fork.slice(0, 2).map((q) => nm(after.b[q]))) });
        out.text = `[c]Fork.[/c] The ${piece} on ${to} attacks your ${list(fork.slice(0, 2).map((q) => nm(after.b[q])))} together.`;
        out.arrows = fork.map((q) => ({ from: move.to, to: q, kind: 'threat' }));
      } else if (myLoose.length && !theirBefore.some((b) => b.square === myLoose[0].square)) {
        out.priority = 2; out.mood = 'surprised'; out.cls = 'threat';
        const h = myLoose[0];
        is(level === 'subtle' ? 'themThreatSubtle' : 'themThreat', { piece: nm(h.piece), square: sqName(h.square) });
        out.text = level === 'subtle' ? 'Look around before you reply. Something changed.'
          : `Careful: ${them}’s **${san}** [c]threatens your ${nm(h.piece)}[/c] on ${sqName(h.square)}.`;
        if (level !== 'subtle') { out.arrows = threatArrows(after, h.square); out.marks = [{ square: h.square, kind: 'threat' }]; }
      } else if (after.inCheck()) {
        out.priority = 1; out.mood = 'thinking'; out.cls = 'threat';
        is('themCheck');
        out.text = 'Check. You can move the king, block, or capture. Compare all three.';
      } else if (cls === 'brilliant' || cls === 'great') {
        out.priority = 2; out.mood = 'surprised';
        is('themBrilliant');
        out.text = `${them} found **${san}**, ${cls === 'brilliant' ? 'a real sacrifice' : 'the only good move'}. Respect it, then find your answer.`;
      } else if (pin) {
        out.priority = 2; out.mood = 'thinking'; out.cls = 'idea';
        is('themPin', { piece: nm(after.b[pin.pinned]), behind: nm(after.b[pin.behind]) });
        out.text = `Your ${nm(after.b[pin.pinned])} is [c]pinned[/c] to your ${nm(after.b[pin.behind])}. You could break the pin or protect it.`;
        out.arrows = [{ from: move.to, to: pin.behind, kind: 'threat' }];
      } else if (cls === 'book' && openingName && openingName !== prevName) {
        out.priority = 1; out.mood = 'happy';
        is('themBook', { name: openingName });
        out.text = `${them} chooses the **${openingName}**.`;
      }
      if (!out.key) is('themQuiet');
      out.more = out.priority ? engineMore() : '';
    }
    return out;
  }

  // ---- Think Before You Move: held moves ----------------------------------------------------------------------------

  const THRESHOLD = { subtle: 300, guided: 180, direct: 140 };

  function assessHold(pos, move, lines, level) {
    const best = lines[0];
    const mine = lines.find((l) => l.move.from === move.from && l.move.to === move.to && l.move.promo === move.promo);
    if (!mine || mine === best) return null;
    const loss = best.cp - mine.cp;
    if (loss < THRESHOLD[level]) return null;
    if (mine.cp > 600) return null; // still completely winning
    const side = pos.side;
    const after = pos.clone(); after.make(move);
    const reply = mine.pv[1] || null;
    const base = { loss, move, better: best.move, reply };
    if (mine.mate < 0 && !(best.mate < 0)) return { ...base, reason: 'mate', mateIn: Math.abs(mine.mate) };
    const loose = hanging(after, side)[0];
    if (loose) return { ...base, reason: 'piece', victim: loose.square, piece: loose.piece, attackers: after.attackers(loose.square, -side), defenders: after.attackers(loose.square, side) };
    return { ...base, reason: 'worse' };
  }

  function heldPanel(pos, hold, level, shown) {
    const after = pos.clone(); after.make(hold.move);
    const opp = pos.side > 0 ? 'Black' : 'White';
    const s = C.san(pos.clone(), hold.move);
    const replySan = hold.reply ? '…' + C.san(after.clone(), hold.reply) : null;
    const better = C.san(pos.clone(), hold.better);
    const stronger = ` Stronger is **${better}**.`;
    const pieces = (sqs) => list(sqs.map((q) => `${nm(after.b[q])} ${sqName(q)}`));
    if (level === 'subtle') return hold.reason === 'piece' ? `Take another look at **${sqName(hold.victim)}** before you let go.` : `Take another look before you let go. What can ${opp} do next?`;
    if (level === 'guided' && !shown) {
      if (hold.reason === 'piece') return `Before you let go: how many [c]${opp} pieces attack ${sqName(hold.victim)}[/c], and how many of yours [g]defend it[/g]?`;
      if (hold.reason === 'mate') return `Before you let go: what checks does ${opp} have after this?`;
      return `Before you let go: what is ${opp}’s best answer to this?`;
    }
    if (level === 'guided') {
      if (hold.reason === 'piece') return `[c]${plural(hold.attackers.length, 'attacker')}[/c] (${pieces(hold.attackers)}) and [g]${plural(hold.defenders.length, 'defender')}[/g]. Your ${nm(hold.piece)} ${hold.reply && hold.reply.to === hold.victim ? 'would be lost' : 'is short of defenders there'}.`;
      if (hold.reason === 'mate') return replySan ? `After **${replySan}**, ${opp} has mate in ${hold.mateIn}.` : `${opp} gets a forced mate after this.`;
      return (replySan ? `**${replySan}** is a strong answer. ` : '') + `This move gives away about ${(hold.loss / 100).toFixed(1)} pawns.`;
    }
    if (hold.reason === 'piece') return `**${s}** loses your ${nm(hold.piece)}: [c]${pieces(hold.attackers)}[/c] ${hold.attackers.length === 1 ? 'attacks' : 'attack'} ${sqName(hold.victim)}, and ${hold.defenders.length === 0 ? 'nothing defends it' : `only ${hold.defenders.length} of your pieces defend${hold.defenders.length === 1 ? 's' : ''} it`}.${stronger}`;
    if (hold.reason === 'mate') return `**${s}** lets ${opp} force mate${replySan ? `, starting with **${replySan}**` : ''}.${stronger}`;
    return (replySan ? `**${s}** runs into **${replySan}**` : `**${s}**`) + `, which costs you about ${(hold.loss / 100).toFixed(1)} pawns.${stronger}`;
  }

  function holdDrawing(pos, hold) {
    const after = pos.clone(); after.make(hold.move);
    if (hold.reason === 'piece') {
      return {
        marks: [...hold.attackers.map((q) => ({ square: q, kind: 'threat' })), ...hold.defenders.map((q) => ({ square: q, kind: 'support' }))],
        arrows: [...hold.attackers.map((q) => ({ from: q, to: hold.victim, kind: 'threat' })), ...hold.defenders.map((q) => ({ from: q, to: hold.victim, kind: 'support' }))],
        callout: { square: hold.victim, attack: hold.attackers.length, defend: hold.defenders.length }
      };
    }
    return hold.reply ? { marks: [{ square: hold.reply.to, kind: 'threat' }], arrows: [{ from: hold.reply.from, to: hold.reply.to, kind: 'threat' }] } : { marks: [], arrows: [] };
  }

  function goodCall(pos, hold, plyCount) {
    if (hold.reason === 'mate') return 'Good call. Now look for a move that keeps your king safe. Check every check first.';
    const home = plyCount < 30 ? homeMinors(pos, pos.side).map((m) => nm(m.type)) : [];
    if (!home.length) return 'Good call. Look for a move that keeps every piece protected.';
    return home.length === 1 ? `Good call. Your ${home[0]} is still at home. Could it join the game?` : `Good call. Your ${list(home)} are still at home. Which one wants to join the game?`;
  }

  root.Coach = { CLASSES, THRESHOLD, wp, theory, opening, classify, comment, assessHold, heldPanel, holdDrawing, goodCall, hanging, exchange, lineSan, homeMinors, nm, list, plural };
})(typeof self !== 'undefined' ? self : globalThis);
