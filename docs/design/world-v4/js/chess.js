/* Chess rules and a small search. Classic script: loaded by the page (self.Chess) and run again as a Worker.
   Squares are 0x88 indices: rank*16+file, a1 = 0. Pieces are 1..6 (P N B R Q K), negative for Black.
   Demo strength: the shipping app keeps Stockfish. */
(() => {
  const P = 1, N = 2, B = 3, R = 4, Q = 5, K = 6;
  const VAL = [0, 100, 320, 335, 500, 950, 0];
  const LET = ' pnbrqk';
  const STEPS = { [N]: [31, 33, 14, 18, -31, -33, -14, -18], [B]: [15, 17, -15, -17], [R]: [1, -1, 16, -16], [Q]: [1, -1, 16, -16, 15, 17, -15, -17], [K]: [1, -1, 16, -16, 15, 17, -15, -17] };
  const START = 'rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1';
  const sq = n => (n.charCodeAt(1) - 49) * 16 + n.charCodeAt(0) - 97;
  const name = s => 'abcdefgh'[s & 7] + ((s >> 4) + 1);
  const clamp = (v, a, b) => Math.max(a, Math.min(b, v));

  // Piece-square tables, White's view, a8 first.
  const T = {
    [P]: '0,0,0,0,0,0,0,0,50,50,50,50,50,50,50,50,10,10,20,30,30,20,10,10,5,5,10,27,27,10,5,5,0,0,0,25,25,0,0,0,5,-5,-10,0,0,-10,-5,5,5,10,10,-25,-25,10,10,5,0,0,0,0,0,0,0,0',
    [N]: '-50,-40,-30,-30,-30,-30,-40,-50,-40,-20,0,0,0,0,-20,-40,-30,0,10,15,15,10,0,-30,-30,5,15,20,20,15,5,-30,-30,0,15,20,20,15,0,-30,-30,5,10,15,15,10,5,-30,-40,-20,0,5,5,0,-20,-40,-50,-40,-30,-30,-30,-30,-40,-50',
    [B]: '-20,-10,-10,-10,-10,-10,-10,-20,-10,0,0,0,0,0,0,-10,-10,0,5,10,10,5,0,-10,-10,5,5,10,10,5,5,-10,-10,0,10,10,10,10,0,-10,-10,10,10,10,10,10,10,-10,-10,5,0,0,0,0,5,-10,-20,-10,-12,-10,-10,-12,-10,-20',
    [R]: '0,0,0,0,0,0,0,0,5,10,10,10,10,10,10,5,-5,0,0,0,0,0,0,-5,-5,0,0,0,0,0,0,-5,-5,0,0,0,0,0,0,-5,-5,0,0,0,0,0,0,-5,-5,0,0,0,0,0,0,-5,0,0,0,5,5,0,0,0',
    [Q]: '-20,-10,-10,-5,-5,-10,-10,-20,-10,0,0,0,0,0,0,-10,-10,0,5,5,5,5,0,-10,-5,0,5,5,5,5,0,-5,0,0,5,5,5,5,0,-5,-10,5,5,5,5,5,0,-10,-10,0,5,0,0,0,0,-10,-20,-10,-10,-5,-5,-10,-10,-20',
    [K]: '-30,-40,-40,-50,-50,-40,-40,-30,-30,-40,-40,-50,-50,-40,-40,-30,-30,-40,-40,-50,-50,-40,-40,-30,-30,-40,-40,-50,-50,-40,-40,-30,-20,-30,-30,-40,-40,-30,-30,-20,-10,-20,-20,-20,-20,-20,-20,-10,20,20,0,0,0,0,20,20,20,30,10,0,0,10,30,20',
  };
  for (const k in T) T[k] = T[k].split(',').map(Number);

  class Game {
    constructor(fen = START) { this.load(fen); }
    load(fen) {
      const [pos, turn, cast, ep, half] = fen.split(' ');
      this.b = new Int8Array(128); this.kings = {}; this.stack = [];
      pos.split('/').forEach((row, i) => {
        let f = 0;
        for (const c of row) {
          if (c > '0' && c < '9') { f += +c; continue; }
          const t = LET.indexOf(c.toLowerCase()), s = (7 - i) * 16 + f++;
          this.b[s] = c === c.toLowerCase() ? -t : t;
          if (t === K) this.kings[Math.sign(this.b[s])] = s;
        }
      });
      this.turn = turn === 'b' ? -1 : 1;
      this.cast = ['K', 'Q', 'k', 'q'].reduce((a, c, i) => a | ((cast || '-').includes(c) ? 1 << i : 0), 0);
      this.ep = ep && ep !== '-' ? sq(ep) : -1;
      this.half = +half || 0;
      this.keys = [this.key()];
      return this;
    }
    key() { return this.b.join('') + this.turn + '/' + this.cast + '/' + this.ep; }
    fen() {
      const rows = [];
      for (let r = 7; r >= 0; r--) {
        let row = '', gap = 0;
        for (let f = 0; f < 8; f++) {
          const p = this.b[r * 16 + f];
          if (!p) { gap++; continue; }
          if (gap) row += gap; gap = 0;
          row += p > 0 ? LET[p].toUpperCase() : LET[-p];
        }
        rows.push(row + (gap || ''));
      }
      return `${rows.join('/')} ${this.turn > 0 ? 'w' : 'b'} ${['K', 'Q', 'k', 'q'].filter((_, i) => this.cast & 1 << i).join('') || '-'} ${this.ep < 0 ? '-' : name(this.ep)} ${this.half} 1`;
    }
    /** Squares of `side` pieces that attack `s`; with first=true, a boolean. */
    attackers(s, side, first) {
      const b = this.b, out = [];
      for (const d of side > 0 ? [-15, -17] : [15, 17]) if (!(s + d & 0x88) && b[s + d] === side * P) { if (first) return true; out.push(s + d); }
      for (const d of STEPS[N]) if (!(s + d & 0x88) && b[s + d] === side * N) { if (first) return true; out.push(s + d); }
      for (const d of STEPS[Q]) {
        const diag = d % 16 !== 0 && Math.abs(d) !== 1;
        for (let t = s + d, i = 1; !(t & 0x88); t += d, i++) {
          const p = b[t] * side;
          if (!b[t]) continue;
          if (p === Q || p === (diag ? B : R) || (p === K && i === 1)) { if (first) return true; out.push(t); }
          break;
        }
      }
      return first ? false : out;
    }
    inCheck(side = this.turn) { return this.attackers(this.kings[side], -side, true); }
    pseudo(capsOnly) {
      const b = this.b, us = this.turn, out = [];
      const add = (from, to, cap, flag, promo) => out.push({ from, to, cap, flag, promo });
      for (let s = 0; s < 128; s++) {
        if (s & 0x88) { s += 7; continue; }
        const p = b[s] * us;
        if (p <= 0) continue;
        if (p === P) {
          const up = 16 * us, last = us > 0 ? 7 : 0;
          const pawn = (to, cap, flag) => { if (to >> 4 === last) for (const q of capsOnly ? [Q] : [Q, R, B, N]) add(s, to, cap, flag, q); else add(s, to, cap, flag); };
          if (!b[s + up] && !(s + up & 0x88)) {
            if (!capsOnly || (s + up) >> 4 === last) pawn(s + up, 0);
            if (!capsOnly && s >> 4 === (us > 0 ? 1 : 6) && !b[s + 2 * up]) add(s, s + 2 * up, 0, 'd');
          }
          for (const d of [up - 1, up + 1]) {
            const t = s + d;
            if (t & 0x88) continue;
            if (b[t] * us < 0) pawn(t, b[t]);
            else if (t === this.ep) add(s, t, -us * P, 'e');
          }
          continue;
        }
        for (const d of STEPS[p]) for (let t = s + d; !(t & 0x88); t += d) {
          if (b[t]) { if (b[t] * us < 0) add(s, t, b[t]); break; }
          if (!capsOnly) add(s, t, 0);
          if (p === N || p === K) break;
        }
        if (p === K && !capsOnly) {
          const c = us > 0 ? this.cast : this.cast >> 2;
          if (c & 3 && !this.inCheck()) {
            if (c & 1 && !b[s + 1] && !b[s + 2] && !this.attackers(s + 1, -us, true)) add(s, s + 2, 0, 'k');
            if (c & 2 && !b[s - 1] && !b[s - 2] && !b[s - 3] && !this.attackers(s - 1, -us, true)) add(s, s - 2, 0, 'q');
          }
        }
      }
      return out;
    }
    moves() { return this.pseudo().filter(m => { const ok = this.make(m); this.undo(); return ok; }); }
    /** Returns false if it leaves the mover's king in check; call undo() either way. */
    make(m) {
      const b = this.b, us = this.turn, p = b[m.from];
      this.stack.push([m, p, this.cast, this.ep, this.half]);
      b[m.to] = m.promo ? us * m.promo : p; b[m.from] = 0;
      if (m.flag === 'e') b[m.to - 16 * us] = 0;
      if (m.flag === 'k') { b[m.to - 1] = b[m.to + 1]; b[m.to + 1] = 0; }
      if (m.flag === 'q') { b[m.to + 1] = b[m.to - 2]; b[m.to - 2] = 0; }
      if (p === us * K) { this.kings[us] = m.to; this.cast &= us > 0 ? 12 : 3; }
      for (const s of [m.from, m.to]) { if (s === 0) this.cast &= ~2; if (s === 7) this.cast &= ~1; if (s === 112) this.cast &= ~8; if (s === 119) this.cast &= ~4; }
      this.ep = m.flag === 'd' ? m.from + 16 * us : -1;
      this.half = m.cap || p === us * P ? 0 : this.half + 1;
      this.turn = -us;
      return !this.inCheck(us);
    }
    undo() {
      const [m, p, cast, ep, half] = this.stack.pop(), b = this.b, us = -this.turn;
      this.turn = us; b[m.from] = p; b[m.to] = m.flag === 'e' ? 0 : m.cap;
      if (m.flag === 'e') b[m.to - 16 * us] = m.cap;
      if (m.flag === 'k') { b[m.to + 1] = b[m.to - 1]; b[m.to - 1] = 0; }
      if (m.flag === 'q') { b[m.to - 2] = b[m.to + 1]; b[m.to + 1] = 0; }
      if (p === us * K) this.kings[us] = m.from;
      this.cast = cast; this.ep = ep; this.half = half;
    }
    /** Play for real: remembers the position for repetition. */
    play(m) { this.make(m); this.keys.push(this.key()); return this; }
    back() { this.undo(); this.keys.pop(); return this; }
    san(m) {
      const p = Math.abs(this.b[m.from]), legal = this.moves();
      let s;
      if (m.flag === 'k') s = 'O-O'; else if (m.flag === 'q') s = 'O-O-O';
      else if (p === P) s = (m.cap ? 'abcdefgh'[m.from & 7] + 'x' : '') + name(m.to) + (m.promo ? '=' + LET[m.promo].toUpperCase() : '');
      else {
        const twins = legal.filter(o => o.to === m.to && o.from !== m.from && Math.abs(this.b[o.from]) === p);
        const file = twins.some(o => (o.from & 7) === (m.from & 7)), rank = twins.some(o => o.from >> 4 === m.from >> 4);
        const dis = !twins.length ? '' : !file ? name(m.from)[0] : !rank ? name(m.from)[1] : name(m.from);
        s = LET[p].toUpperCase() + dis + (m.cap ? 'x' : '') + name(m.to);
      }
      this.make(m);
      if (this.inCheck()) s += this.moves().length ? '+' : '#';
      this.undo();
      return s;
    }
    find(san) { const c = s => s.replace(/[+#!?]/g, ''); return this.moves().find(m => c(this.san(m)) === c(san)); }
    status() {
      if (!this.moves().length) return this.inCheck() ? 'mate' : 'stalemate';
      if (this.half >= 100) return 'fifty';
      const k = this.keys[this.keys.length - 1];
      if (this.keys.filter(x => x === k).length >= 3) return 'threefold';
      const left = []; this.b.forEach((p, s) => { if (!(s & 0x88) && p && Math.abs(p) !== K) left.push(Math.abs(p)); });
      if (!left.length || (left.length === 1 && (left[0] === N || left[0] === B))) return 'material';
      return '';
    }
    /** `side`'s pieces that can be won where they stand: attacked and unprotected, or attacked by something cheaper. */
    loose(side) {
      const out = [];
      for (let s = 0; s < 120; s++) {
        if (s & 0x88 || this.b[s] * side <= 0) continue;
        const p = Math.abs(this.b[s]); if (p === K || p === P) continue;
        const a = this.attackers(s, -side);
        if (a.length && (!this.attackers(s, side).length || a.some(x => VAL[Math.abs(this.b[x])] < VAL[p] - 40 && Math.abs(this.b[x]) !== K))) out.push(s);
      }
      return out;
    }
    eval() {
      let s = 0, mat = 0; const b = this.b;
      for (let i = 0; i < 128; i++) {
        if (i & 0x88) { i += 7; continue; }
        const p = b[i]; if (!p) continue;
        const a = Math.abs(p); if (a !== P && a !== K) mat += VAL[a];
        if (a === K) continue;
        const t = p > 0 ? (7 - (i >> 4)) * 8 + (i & 7) : (i >> 4) * 8 + (i & 7);
        s += Math.sign(p) * (VAL[a] + T[a][t]);
      }
      const w = this.kings[1], k = this.kings[-1], mid = clamp((mat - 1500) / 4000, 0, 1);
      s += mid * (T[K][(7 - (w >> 4)) * 8 + (w & 7)] - T[K][(k >> 4) * 8 + (k & 7)]);
      const edge = x => Math.abs((x & 7) - 3.5) + Math.abs((x >> 4) - 3.5);
      s += (1 - mid) * 6 * (edge(k) - edge(w));
      if (mid < .3 && Math.abs(s) > 300) s += Math.sign(s) * 4 * (14 - Math.abs((w & 7) - (k & 7)) - Math.abs((w >> 4) - (k >> 4)));
      return s * this.turn;
    }
  }

  // ---- search ----
  let stop = 0, nodes = 0; const OUT = {};
  const order = (g, ms, first) => {
    for (const m of ms) m.o = (first && m.from === first.from && m.to === first.to ? 1e6 : 0) + (m.cap ? 1e4 + VAL[Math.abs(m.cap)] * 10 - VAL[Math.abs(g.b[m.from])] : 0) + (m.promo ? VAL[m.promo] : 0);
    return ms.sort((a, b) => b.o - a.o);
  };
  function quiet(g, a, b, d) {
    if (!(++nodes & 1023) && performance.now() > stop) throw OUT;
    const s = g.eval();
    if (s >= b) return b; if (s > a) a = s; if (d > 6) return a;
    for (const m of order(g, g.pseudo(true))) {
      const ok = g.make(m); let v; try { v = ok ? -quiet(g, -b, -a, d + 1) : -1e9; } finally { g.undo(); }
      if (v >= b) return b; if (v > a) a = v;
    }
    return a;
  }
  function ab(g, d, a, b, ply) {
    if (!(++nodes & 1023) && performance.now() > stop) throw OUT;
    if (g.half >= 100) return 0;
    const chk = g.inCheck();
    if (d <= 0 && !chk) return quiet(g, a, b, 0);
    if (ply > 14) return g.eval();
    let any = false;
    for (const m of order(g, g.pseudo())) {
      const ok = g.make(m); let v = 0; try { if (ok) v = -ab(g, d - 1, -b, -a, ply + 1); } finally { g.undo(); }
      if (!ok) continue; any = true;
      if (v >= b) return b; if (v > a) a = v;
    }
    return any ? a : chk ? -30000 + ply : 0;
  }
  /** Scores for every legal move, best first, by iterative deepening. `wide` keeps true scores this far below the best. */
  function rank(g, ms = 300, maxDepth = 5, wide = 0) {
    let list = g.moves().map(m => ({ m, s: 0 })); if (!list.length) return [];
    stop = performance.now() + ms; nodes = 0;
    try {
      for (let d = 1; d <= maxDepth; d++) {
        const next = []; let a = -1e6;
        for (const { m } of list) { g.make(m); let v; try { v = -ab(g, d - 1, -1e6, -(a - wide), 1); } finally { g.undo(); } next.push({ m, s: v }); if (v > a) a = v; }
        list = next.sort((x, y) => y.s - x.s);
        if (Math.abs(list[0].s) > 29000) break;
      }
    } catch (e) { if (e !== OUT) throw e; }
    return list;
  }
  const lite = m => m && { from: m.from, to: m.to, promo: m.promo };
  const same = (a, b) => a && b && a.from === b.from && a.to === b.to && (a.promo || 0) === (b.promo || 0);

  /** Each opponent leans towards the moves they like, then slips by a human amount. */
  const STYLE = {
    ada: (g, m, p) => (m.flag === 'k' || m.flag === 'q' ? 60 : 0) + (p === P && !m.cap ? 8 : 0) - ((m.to >> 4) < 4 && p !== P ? 18 : 0),
    elena: (g, m, p) => (p === P && [2, 3, 4, 5].includes(m.to & 7) ? 16 : 0) - (m.cap ? 8 : 0),
    tomasz: (g, m, p) => (m.cap ? 18 : 0) + (p === N ? 14 : 0),
    marco: (g, m, p) => ((m.to & 7) > 4 && (m.to >> 4) < 5 ? 20 : 0) + (p === P && (m.to & 7) > 4 ? 12 : 0) + (m.cap ? 10 : 0),
    iris: (g, m, p) => (m.from * 7 + m.to * 13) % 5 * 9,
  };
  function pick(g, { style = 'ada', ms = 350, slip = 45 }) {
    const list = rank(g, ms, 4, 220); if (!list.length) return null;
    const best = list[0].s;
    if (best > 29000) return list[0].m;
    const like = STYLE[style] || (() => 0);
    const gauss = () => (Math.random() + Math.random() + Math.random() - 1.5) * slip;
    return list.filter(x => x.s > best - 170).map(x => ({ m: x.m, v: x.s + like(g, x.m, Math.abs(g.b[x.m.from])) + gauss() })).sort((a, b) => b.v - a.v)[0].m;
  }
  /** What the coach needs to know about a move: what it costs, the reply that hurts, and what was better. */
  function judge(g, mv, ms = 500) {
    const list = rank(g, ms * .6, 4, 0), best = list[0];
    if (!best) return null;
    if (same(best.m, mv)) return { loss: 0, best: lite(best.m), score: best.s };
    const m = g.moves().find(x => same(x, mv));
    g.make(m); const r = rank(g, ms * .4, 3, 0); const score = r.length ? -r[0].s : g.inCheck() ? 30000 : 0; g.undo();
    return { loss: Math.max(0, best.s - score), best: lite(best.m), reply: lite(r[0]?.m), score, mate: score < -29000 };
  }
  /** White's view of the score after every move of a game. */
  function scores(sans, fen, ms = 70) {
    const g = new Game(fen), out = [];
    for (const s of sans) {
      const m = g.find(s); if (!m) break; g.play(m);
      const st = g.status(), r = st ? null : rank(g, ms, 3, 0);
      out.push(clamp(st === 'mate' ? -g.turn * 1500 : r ? r[0].s * g.turn : 0, -1500, 1500));
    }
    return out;
  }

  self.Chess = { Game, START, VAL, sq, name, same, rank, pick, judge, scores, P, N, B, R, Q, K };
  const run = { pick: d => lite(pick(new Game(d.fen), d)), judge: d => judge(new Game(d.fen), d.move, d.ms), scores: d => scores(d.sans, d.fen), rank: d => rank(new Game(d.fen), d.ms || 300, 4, 200).map(x => ({ m: lite(x.m), s: x.s })) };
  self.Chess.run = run;
  if (typeof WorkerGlobalScope !== 'undefined' && self instanceof WorkerGlobalScope) self.onmessage = e => { let r = null; try { r = run[e.data.op](e.data); } catch (x) { r = null; } self.postMessage({ id: e.data.id, r }); };
})();
