// ChessMind prototype v4: a small alpha-beta engine. It stands in for Stockfish (which the app runs natively).
(function (root) {
  'use strict';
  const C = root.Chess;
  const { PAWN, KNIGHT, BISHOP, ROOK, QUEEN, KING } = C;
  const VAL = [0, 100, 320, 330, 500, 950, 0];
  const MATE = 100000;

  // Piece-square tables, written from White's side with rank 8 first.
  const T = {
    1: [0,0,0,0,0,0,0,0, 60,60,60,60,60,60,60,60, 14,16,24,34,34,24,16,14, 4,6,12,28,28,10,6,4, 0,0,4,24,24,0,0,0, 4,-2,-6,4,4,-10,-2,4, 5,8,8,-22,-22,10,8,5, 0,0,0,0,0,0,0,0],
    2: [-50,-40,-30,-30,-30,-30,-40,-50, -40,-18,0,4,4,0,-18,-40, -30,4,14,18,18,14,4,-30, -30,6,18,24,24,18,6,-30, -30,2,16,22,22,16,2,-30, -30,6,12,16,16,14,6,-30, -40,-20,0,6,6,0,-20,-40, -50,-36,-28,-28,-28,-28,-36,-50],
    3: [-20,-10,-10,-10,-10,-10,-10,-20, -10,0,0,0,0,0,0,-10, -10,0,6,10,10,6,0,-10, -10,8,6,12,12,6,8,-10, -10,0,14,12,12,14,0,-10, -10,10,10,8,8,10,10,-10, -10,14,0,4,4,0,14,-10, -20,-10,-14,-10,-10,-14,-10,-20],
    4: [0,0,0,0,0,0,0,0, 8,14,14,14,14,14,14,8, -4,0,0,0,0,0,0,-4, -4,0,0,0,0,0,0,-4, -4,0,0,0,0,0,0,-4, -4,0,0,0,0,0,0,-4, -4,0,0,0,0,0,0,-4, -2,0,4,10,10,6,0,-2],
    5: [-20,-10,-10,-5,-5,-10,-10,-20, -10,0,0,0,0,0,0,-10, -10,0,5,5,5,5,0,-10, -5,0,5,5,5,5,0,-5, 0,0,5,5,5,5,0,-5, -10,5,5,5,5,5,0,-10, -10,0,5,0,0,0,0,-10, -20,-10,-10,0,-5,-10,-10,-20],
    6: [-30,-40,-40,-50,-50,-40,-40,-30, -30,-40,-40,-50,-50,-40,-40,-30, -30,-40,-40,-50,-50,-40,-40,-30, -30,-40,-40,-50,-50,-40,-40,-30, -20,-30,-30,-40,-40,-30,-30,-20, -10,-20,-20,-20,-20,-20,-20,-10, 18,18,-4,-10,-10,-4,18,18, 20,34,14,-6,0,2,38,20],
    7: [-50,-40,-30,-20,-20,-30,-40,-50, -30,-20,-10,0,0,-10,-20,-30, -30,-10,20,30,30,20,-10,-30, -30,-10,30,40,40,30,-10,-30, -30,-10,30,40,40,30,-10,-30, -30,-10,20,30,30,20,-10,-30, -30,-30,0,0,0,0,-30,-30, -50,-30,-30,-30,-30,-30,-30,-50]
  };

  function evaluate(pos) {
    const b = pos.b;
    let score = 0, npm = 0, wb = 0, bb = 0;
    const pawnsW = [0,0,0,0,0,0,0,0], pawnsB = [0,0,0,0,0,0,0,0];
    for (let s = 0; s < 64; s++) {
      const v = b[s];
      if (!v) continue;
      const t = v > 0 ? v : -v;
      if (t !== PAWN && t !== KING) npm += VAL[t];
      if (t === PAWN) (v > 0 ? pawnsW : pawnsB)[s & 7]++;
      if (t === BISHOP) { if (v > 0) wb++; else bb++; }
    }
    const end = npm <= 2600;
    for (let s = 0; s < 64; s++) {
      const v = b[s];
      if (!v) continue;
      const t = v > 0 ? v : -v, c = v > 0 ? 1 : -1;
      const idx = v > 0 ? (7 - (s >> 3)) * 8 + (s & 7) : (s >> 3) * 8 + (s & 7);
      let x = VAL[t] + (t === KING && end ? T[7][idx] : T[t][idx]);
      if (t === PAWN) {
        const f = s & 7, own = v > 0 ? pawnsW : pawnsB;
        if (own[f] > 1) x -= 12;
        if (!(own[f - 1] > 0) && !(own[f + 1] > 0)) x -= 10;
        let passed = true;
        for (let r = (s >> 3) + c; r > 0 && r < 7 && passed; r += c)
          for (let df = -1; df <= 1; df++) if (f + df >= 0 && f + df < 8 && b[f + df + 8 * r] === -c * PAWN) passed = false;
        if (passed) { const adv = v > 0 ? (s >> 3) : 7 - (s >> 3); x += adv * adv * (end ? 5 : 2); }
      } else if (t === BISHOP || t === ROOK || t === QUEEN) {
        let mob = 0;
        const lo = t === BISHOP ? 4 : 0, hi = t === ROOK ? 4 : 8;
        for (let d = lo; d < hi; d++) for (const q of C.RAYS[s][d]) { if (b[q] * c > 0) break; mob++; if (b[q]) break; }
        x += t === QUEEN ? mob : mob * 3;
        if (t === ROOK && !(v > 0 ? pawnsW : pawnsB)[s & 7]) x += 18;
      } else if (t === KING && !end) {
        const home = v > 0 ? 0 : 7;
        if ((s >> 3) === home) for (const q of C.KI[s]) if (b[q] === c * PAWN) x += 9;
      }
      score += c * x;
    }
    if (wb > 1) score += 30;
    if (bb > 1) score -= 30;
    return (pos.side > 0 ? score : -score) + 8;
  }

  const TT_SIZE = 1 << 18, TT_MASK = TT_SIZE - 1;
  const ttKey = new Int32Array(TT_SIZE), ttDepth = new Int8Array(TT_SIZE), ttFlag = new Int8Array(TT_SIZE), ttScore = new Int32Array(TT_SIZE);
  let ttMove = new Array(TT_SIZE);
  let nodes = 0, deadline = 0, stopped = false;
  const killers = [];

  function order(pos, moves, hint, ply) {
    const k = killers[ply];
    for (const m of moves) {
      let s = 0;
      if (hint && m.from === hint.from && m.to === hint.to && m.promo === hint.promo) s = 1e6;
      else if (pos.b[m.to] || m.flag === 3) s = 1000 + VAL[Math.abs(pos.b[m.to]) || 1] * 10 - VAL[Math.abs(pos.b[m.from])];
      else if (m.promo) s = 900 + m.promo;
      else if (k && m.from === k.from && m.to === k.to) s = 500;
      else if (m.flag === 4) s = 200;
      m.s = s;
    }
    return moves.sort((a, b) => b.s - a.s);
  }

  function quiesce(pos, alpha, beta, qply) {
    nodes++;
    const stand = evaluate(pos);
    if (stand >= beta) return stand;
    if (stand > alpha) alpha = stand;
    if (qply > 7) return stand;
    const side = pos.side;
    let best = stand;
    for (const m of order(pos, pos.pseudo(true), null, 0)) {
      if (!m.promo && stand + VAL[Math.abs(pos.b[m.to]) || 1] + 150 < alpha) continue;
      pos.make(m);
      if (pos.inCheck(side)) { pos.unmake(); continue; }
      const sc = -quiesce(pos, -beta, -alpha, qply + 1);
      pos.unmake();
      if (sc > best) best = sc;
      if (sc > alpha) alpha = sc;
      if (alpha >= beta) break;
    }
    return best;
  }

  function search(pos, depth, alpha, beta, ply, ext) {
    if ((nodes & 2047) === 0 && Date.now() > deadline) stopped = true;
    if (stopped) return 0;
    if (ply > 0 && (pos.half >= 100 || pos.repetitions() >= 2)) return 0;
    const check = pos.inCheck();
    if (check && ext < 6) { depth++; ext++; }
    if (depth <= 0) return quiesce(pos, alpha, beta, 0);
    nodes++;
    const i = pos.h1 & TT_MASK;
    let hint = null;
    if (ttKey[i] === pos.h2) {
      hint = ttMove[i];
      if (ttDepth[i] >= depth && ply > 0) {
        const s = ttScore[i];
        if (Math.abs(s) < MATE - 1000) {
          if (ttFlag[i] === 0) return s;
          if (ttFlag[i] === 1 && s >= beta) return s;
          if (ttFlag[i] === 2 && s <= alpha) return s;
        }
      }
    }
    const side = pos.side, a0 = alpha;
    let best = -Infinity, bestMove = null, count = 0;
    for (const m of order(pos, pos.pseudo(), hint, ply)) {
      pos.make(m);
      if (pos.inCheck(side)) { pos.unmake(); continue; }
      count++;
      let sc;
      const quiet = !pos.undoStack[pos.undoStack.length - 1].captured && !m.promo;
      if (count > 4 && depth >= 3 && quiet && !check) {
        sc = -search(pos, depth - 2, -alpha - 1, -alpha, ply + 1, ext);
        if (sc > alpha) sc = -search(pos, depth - 1, -beta, -alpha, ply + 1, ext);
      } else sc = -search(pos, depth - 1, -beta, -alpha, ply + 1, ext);
      pos.unmake();
      if (stopped) return 0;
      if (sc > best) { best = sc; bestMove = m; }
      if (sc > alpha) alpha = sc;
      if (alpha >= beta) { if (quiet) killers[ply] = m; break; }
    }
    if (!count) return check ? -MATE + ply : 0;
    ttKey[i] = pos.h2; ttDepth[i] = depth; ttScore[i] = best; ttMove[i] = bestMove;
    ttFlag[i] = best <= a0 ? 2 : best >= beta ? 1 : 0;
    return best;
  }

  function pvFrom(pos, first, max) {
    const pv = [first];
    pos.make(first);
    let made = 1;
    while (pv.length < max) {
      const i = pos.h1 & TT_MASK;
      if (ttKey[i] !== pos.h2 || !ttMove[i]) break;
      const hm = ttMove[i];
      const m = pos.legal().find((x) => x.from === hm.from && x.to === hm.to && x.promo === hm.promo);
      if (!m) break;
      pv.push(m); pos.make(m); made++;
    }
    while (made--) pos.unmake();
    return pv;
  }

  const plain = (m) => ({ from: m.from, to: m.to, flag: m.flag, promo: m.promo });

  // Scores every legal move. Returns lines best first: {move, cp, mate, pv}. cp is from the mover's side.
  function analyse(input, opts) {
    const pos = input.clone();
    const maxDepth = opts.depth || 4;
    const window = opts.window == null ? 450 : opts.window;
    deadline = Date.now() + (opts.movetime || 800);
    stopped = false; nodes = 0;
    let moves = order(pos, pos.legal(), null, 0);
    if (!moves.length) return { lines: [], depth: 0 };
    let result = null, reached = 0;
    for (let d = 1; d <= maxDepth; d++) {
      let best = -Infinity;
      const lines = [];
      for (const m of moves) {
        pos.make(m);
        const floor = best === -Infinity ? -Infinity : best - window;
        const sc = -search(pos, d - 1, -Infinity, floor === -Infinity ? Infinity : -floor, 1, 0);
        pos.unmake();
        if (stopped) break;
        if (sc > best) best = sc;
        lines.push({ move: plain(m), cp: sc });
      }
      if (stopped && result) break;
      if (lines.length < moves.length) { if (!result) result = lines; break; }
      lines.sort((a, b) => b.cp - a.cp);
      result = lines; reached = d;
      moves = lines.map((l) => l.move);
      if (best > MATE - 100) break;
      if (d >= 2) stopped = false;
      if (Date.now() > deadline) break;
    }
    result.sort((a, b) => b.cp - a.cp);
    result.forEach((l, i) => {
      l.mate = Math.abs(l.cp) > MATE - 1000 ? Math.sign(l.cp) * Math.ceil((MATE - Math.abs(l.cp)) / 2) : 0;
      l.pv = i < 4 || opts.pvAll === l.move.from + '-' + l.move.to ? pvFrom(pos, l.move, 6).map(plain) : [l.move];
    });
    return { lines: result, depth: reached, nodes };
  }

  root.Engine = { analyse, evaluate, VAL, MATE };
})(typeof self !== 'undefined' ? self : globalThis);
