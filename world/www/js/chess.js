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

  // Zobrist keys, two 32-bit halves: one finds the slot in the hash table, the other proves it's the same position.
  let seed = 20240711; const r32 = () => { seed = Math.imul(seed ^ seed >>> 15, 0x2c1b3c6d) + 0x9e3779b9 | 0; let x = seed; x = Math.imul(x ^ x >>> 12, 0x297a2d39); return x ^ x >>> 15; };
  const fill = n => Int32Array.from({ length: n }, r32), Z1 = fill(13 * 128), Z2 = fill(13 * 128), E1 = fill(256), E2 = fill(256), T1 = r32(), T2 = r32();

  const WP = new Int8Array(8), BP = new Int8Array(8), WR = new Int8Array(8), BR = new Int8Array(8), PASS = [0, 5, 10, 22, 42, 75, 130, 0], DANGER = [0, 0, 8, 22, 42, 66, 95, 128, 165, 200], near = (a, b) => Math.max(Math.abs((a & 7) - (b & 7)), Math.abs((a >> 4) - (b >> 4)));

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
      this.h1 = this.h2 = 0; this.b.forEach((p, s) => { if (p) this.flip(p, s); }); this.meta(); if (this.turn < 0) { this.h1 ^= T1; this.h2 ^= T2; }
      this.keys = [this.key()];
      return this;
    }
    flip(p, s) { const i = (p + 6) * 128 + s; this.h1 ^= Z1[i]; this.h2 ^= Z2[i]; }
    meta() { this.h1 ^= E1[this.cast] ^ E1[17 + this.ep]; this.h2 ^= E2[this.cast] ^ E2[17 + this.ep]; }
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
      this.stack.push([m, p, this.cast, this.ep, this.half, this.h1, this.h2]); this.meta();
      if (m.cap) this.flip(m.cap, m.flag === 'e' ? m.to - 16 * us : m.to); this.flip(p, m.from);
      b[m.to] = m.promo ? us * m.promo : p; b[m.from] = 0; this.flip(b[m.to], m.to);
      if (m.flag === 'e') b[m.to - 16 * us] = 0;
      if (m.flag === 'k') { b[m.to - 1] = b[m.to + 1]; b[m.to + 1] = 0; this.flip(us * R, m.to + 1); this.flip(us * R, m.to - 1); }
      if (m.flag === 'q') { b[m.to + 1] = b[m.to - 2]; b[m.to - 2] = 0; this.flip(us * R, m.to - 2); this.flip(us * R, m.to + 1); }
      if (p === us * K) { this.kings[us] = m.to; this.cast &= us > 0 ? 12 : 3; }
      for (const s of [m.from, m.to]) { if (s === 0) this.cast &= ~2; if (s === 7) this.cast &= ~1; if (s === 112) this.cast &= ~8; if (s === 119) this.cast &= ~4; }
      this.ep = m.flag === 'd' ? m.from + 16 * us : -1;
      this.half = m.cap || p === us * P ? 0 : this.half + 1;
      this.turn = -us; this.meta(); this.h1 ^= T1; this.h2 ^= T2;
      return !this.inCheck(us);
    }
    undo() {
      const [m, p, cast, ep, half, h1, h2] = this.stack.pop(), b = this.b, us = -this.turn;
      this.turn = us; b[m.from] = p; b[m.to] = m.flag === 'e' ? 0 : m.cap;
      if (m.flag === 'e') b[m.to - 16 * us] = m.cap;
      if (m.flag === 'k') { b[m.to + 1] = b[m.to - 1]; b[m.to - 1] = 0; }
      if (m.flag === 'q') { b[m.to - 2] = b[m.to + 1]; b[m.to + 1] = 0; }
      if (p === us * K) this.kings[us] = m.from;
      this.cast = cast; this.ep = ep; this.half = half; this.h1 = h1; this.h2 = h2;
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
    /** Has something besides pawns and the king. */
    pieces(side) { for (let s = 0; s < 120; s++) { const p = this.b[s] * side; if (p > P && p < K) return true; } return false; }
    eval() {
      let s = 0, mat = 0; const b = this.b; WP.fill(0); BP.fill(0); WR.fill(9); BR.fill(-1); let wb = 0, bb = 0, wa = 0, ba = 0; const wk = this.kings[1], bk = this.kings[-1];
      for (let i = 16; i < 112; i++) { if (i & 0x88) { i += 7; continue; } const f = i & 7, r = i >> 4; if (b[i] === P) { WP[f]++; if (r < WR[f]) WR[f] = r; } else if (b[i] === -P) { BP[f]++; if (r > BR[f]) BR[f] = r; } }
      for (let i = 0; i < 128; i++) {
        if (i & 0x88) { i += 7; continue; }
        const p = b[i]; if (!p) continue;
        const a = Math.abs(p); if (a !== P && a !== K) mat += VAL[a];
        if (a === K) continue;
        const t = p > 0 ? (7 - (i >> 4)) * 8 + (i & 7) : (i >> 4) * 8 + (i & 7);
        s += Math.sign(p) * (VAL[a] + T[a][t]); const f = i & 7, r = i >> 4;
        if (a === P) {
          if (p > 0) { if (!(f && WP[f - 1]) && !(f < 7 && WP[f + 1])) s -= 12; if (BR[f] <= r && (!f || BR[f - 1] <= r) && (f > 6 || BR[f + 1] <= r)) s += PASS[r]; }
          else { if (!(f && BP[f - 1]) && !(f < 7 && BP[f + 1])) s += 12; if (WR[f] >= r && (!f || WR[f - 1] >= r) && (f > 6 || WR[f + 1] >= r)) s -= PASS[7 - r]; }
          continue;
        }
        if (a === N) { const e = p > 0 ? near(i, bk) : near(i, wk); if (e < 4) p > 0 ? wa += 1 : ba += 1; continue; }
        let mob = 0, hit = 0; const k = p > 0 ? bk : wk, D = STEPS[a]; for (let j = 0; j < D.length; j++) for (let q = i + D[j]; !(q & 0x88); q += D[j]) { mob++; if (near(q, k) < 2) hit = 1; if (b[q]) break; }
        if (a === B) { if (p > 0) wb++; else bb++; s += Math.sign(p) * 4 * (mob - 6); } else if (a === R) s += Math.sign(p) * 3 * (mob - 6); else s += Math.sign(p) * (mob - 12); if (hit) { const w = a === Q ? 3 : a === R ? 2 : 1; if (p > 0) wa += w; else ba += w; }
      }
      if (wb > 1) s += 30; if (bb > 1) s -= 30; for (let f = 0; f < 8; f++) { if (WP[f] > 1) s -= 14 * (WP[f] - 1); if (BP[f] > 1) s += 14 * (BP[f] - 1); }
      const w = this.kings[1], k = this.kings[-1], mid = clamp((mat - 1500) / 4000, 0, 1);
      // a king's cover: pawns in front of it, and how many pieces look at the squares around it
      const cover = (k, side) => { let c = 0; for (let f = Math.max(0, (k & 7) - 1); f <= Math.min(7, (k & 7) + 1); f++) { const a = b[k - (k & 7) + f + 16 * side], z = b[k - (k & 7) + f + 32 * side]; c += a === side * P ? 0 : z === side * P ? 8 : (side > 0 ? WP[f] : BP[f]) ? 20 : 30; } return c; };
      s += mid * (cover(bk, -1) - cover(wk, 1)) + mid * (DANGER[Math.min(wa, 9)] - DANGER[Math.min(ba, 9)]);
      s += mid * (T[K][(7 - (w >> 4)) * 8 + (w & 7)] - T[K][(k >> 4) * 8 + (k & 7)]);
      const edge = x => Math.abs((x & 7) - 3.5) + Math.abs((x >> 4) - 3.5);
      s += (1 - mid) * 6 * (edge(k) - edge(w));
      if (mid < .3 && Math.abs(s) > 300) s += Math.sign(s) * 4 * (14 - Math.abs((w & 7) - (k & 7)) - Math.abs((w >> 4) - (k >> 4)));
      return Math.round(s * this.turn + 8);
    }
  }

  // ---- search ----
  let stop = 0, nodes = 0; const OUT = {}, SIZE = 1 << 19, LOW = 1, HIGH = 2;
  let tab = null; const hist = new Int32Array(128 * 128), kill = Array.from({ length: 40 }, () => [0, 0]), code = m => m.from << 7 | m.to | (m.promo || 0) << 14;
  const table = () => tab ||= { key: new Int32Array(SIZE), s: new Int16Array(SIZE), m: new Int32Array(SIZE), d: new Int8Array(SIZE), f: new Uint8Array(SIZE) };
  const order = (g, ms, first = 0, ply = 39) => {
    const [k1, k2] = kill[ply]; for (const m of ms) { const c = code(m); m.o = c === first ? 1e9 : m.cap ? 1e7 + VAL[Math.abs(m.cap)] * 10 - VAL[Math.abs(g.b[m.from])] : m.promo ? 1e7 + VAL[m.promo] : c === k1 ? 9e6 : c === k2 ? 8e6 : hist[m.from << 7 | m.to]; }
    return ms.sort((a, b) => b.o - a.o);
  };
  const tick = () => { if (!(++nodes & 511) && performance.now() > stop) throw OUT; };
  function quiet(g, a, b, d) {
    tick(); const s = g.eval();
    if (s >= b) return b; if (s > a) a = s; if (d > 7) return a;
    for (const m of order(g, g.pseudo(true))) {
      if (s + VAL[Math.abs(m.cap)] + (m.promo ? 900 : 0) + 180 < a) continue;
      const ok = g.make(m); let v; try { v = ok ? -quiet(g, -b, -a, d + 1) : -1e9; } finally { g.undo(); }
      if (v >= b) return b; if (v > a) a = v;
    }
    return a;
  }
  /** Alpha-beta with a hash table, null move, killers and late move reductions. Mate scores aren't stored: they depend on the ply. */
  function ab(g, d, a, b, ply, nul) {
    tick(); if (g.half >= 100) return 0;
    const chk = g.inCheck(); if (chk) d++; if (d <= 0) return quiet(g, a, b, 0); if (ply > 30) return g.eval();
    const t = table(), i = g.h1 & SIZE - 1, a0 = a, hit = t.key[i] === g.h2 && t.f[i]; let first = 0;
    if (hit) { first = t.m[i]; if (t.d[i] >= d && b - a === 1) { const s = t.s[i], f = t.f[i] & 3; if (!f || (f === LOW && s >= b) || (f === HIGH && s <= a)) return s; } }
    if (!chk && !nul && d > 2 && b - a === 1 && Math.abs(b) < 20000 && g.eval() >= b && g.pieces(g.turn)) { const e = g.ep; g.meta(); g.ep = -1; g.turn = -g.turn; g.meta(); g.h1 ^= T1; g.h2 ^= T2; let v; try { v = -ab(g, d - 3, -b, 1 - b, ply + 1, true); } finally { g.meta(); g.ep = e; g.turn = -g.turn; g.meta(); g.h1 ^= T1; g.h2 ^= T2; } if (v >= b) return b; }
    let n = 0, best = 0;
    for (const m of order(g, g.pseudo(), first, ply)) {
      const ok = g.make(m); let v = 0;
      try { if (ok) { n++; const still = !m.cap && !m.promo && !chk, less = still && n > 4 && d > 2 && !g.inCheck() ? 1 + (n > 14) : 0; if (n === 1) v = -ab(g, d - 1, -b, -a, ply + 1); else { v = -ab(g, d - 1 - less, -a - 1, -a, ply + 1); if (v > a && less) v = -ab(g, d - 1, -a - 1, -a, ply + 1); if (v > a && v < b) v = -ab(g, d - 1, -b, -a, ply + 1); } } } finally { g.undo(); }
      if (!ok) continue;
      if (v > a) { a = v; best = code(m); if (v >= b) { if (!m.cap) { const k = kill[ply]; if (k[0] !== best) { k[1] = k[0]; k[0] = best; } hist[m.from << 7 | m.to] += d * d; } a = b; break; } }
    }
    if (!n) return chk ? -30000 + ply : 0;
    if (Math.abs(a) < 20000) { t.key[i] = g.h2; t.s[i] = a; t.m[i] = best || first; t.d[i] = d; t.f[i] = 4 | (a >= b ? LOW : a > a0 ? 0 : HIGH); }
    return a;
  }
  /** Scores for every legal move, best first, by iterative deepening. `wide` keeps true scores this far below the best. */
  function rank(g, ms = 300, maxDepth = 12, wide = 0) {
    let list = g.moves().map(m => ({ m, s: 0 })); if (!list.length) return [];
    stop = performance.now() + ms; nodes = 0; for (let i = 0; i < hist.length; i++) hist[i] >>= 3;
    try {
      for (let d = 1; d <= maxDepth; d++) {
        const next = []; let a = -1e6;
        for (const { m } of list) { g.make(m); let v; const lo = Math.max(-1e6, a - wide); try { v = next.length ? -ab(g, d - 1, -lo - 1, -lo, 1) : -ab(g, d - 1, -1e6, 1e6, 1); if (next.length && v > lo) v = -ab(g, d - 1, -1e6, -lo, 1); } finally { g.undo(); } next.push({ m, s: v }); if (v > a) a = v; }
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
    const list = rank(g, ms * .6, 12, 0), best = list[0];
    if (!best) return null;
    if (same(best.m, mv)) return { loss: 0, best: lite(best.m), score: best.s };
    const m = g.moves().find(x => same(x, mv));
    g.make(m); const r = rank(g, ms * .4, 12, 0); const score = r.length ? -r[0].s : g.inCheck() ? 30000 : 0; g.undo();
    return { loss: Math.max(0, best.s - score), best: lite(best.m), reply: lite(r[0]?.m), score, mate: score < -29000 };
  }
  /** The line the search expects, starting with `first`: found move by move, so the coach can follow what gets taken. */
  function pv(g, first, plies = 6, ms = 40) {
    const out = [lite(first)]; let n = 0; g.make(first); n++;
    try { while (n < plies) { const r = rank(g, ms, 9, 0)[0]; if (!r) break; out.push(lite(r.m)); g.make(r.m); n++; } } finally { while (n--) g.undo(); }
    return out;
  }
  /** The best few moves with their lines; moves more than `wide` behind the best are left out. */
  function lines(g, { ms = 300, n = 3, wide = 40, step = 18 }) { const l = rank(g, ms, 12, wide); return l.filter((x, i) => !i || x.s > l[0].s - wide).slice(0, n).map(x => ({ m: lite(x.m), s: x.s, pv: pv(g, x.m, 7, step) })); }
  /** Everything the coach needs to explain a move: the best line, the reply's line and what the move cost. */
  function look(g, mv, ms = 400) {
    const m = g.moves().find(x => same(x, mv)), list = rank(g, ms * .45, 12, 0), best = list[0]; if (!m || !best) return null;
    const top = { m: lite(best.m), s: best.s, pv: pv(g, best.m, 7, ms * .05) }; g.make(m); let r, s;
    try { r = rank(g, ms * .35, 12, 0)[0]; s = r ? -r.s : g.inCheck() ? 30000 : 0; if (r) r = { m: lite(r.m), s: r.s, pv: pv(g, r.m, 6, ms * .05) }; } finally { g.undo(); }
    const is = same(best.m, m); return { best: top, reply: r || null, is, score: s, loss: is ? 0 : Math.max(0, Math.min(1500, best.s) - Math.min(1500, s)) };
  }
  /** A whole game for the review: White's score before every move, and a second, longer look at each move that seems to slip. */
  function walk(sans, fen) {
    const g = new Game(fen), ms = Math.min(70, 5000 / sans.length), s = [], bad = {}; let was = 0; const cap = v => clamp(v, -1500, 1500);
    const now = () => { const st = g.status(); return st === 'mate' ? -g.turn * 1500 : st ? 0 : cap(rank(g, ms, 9, 0)[0].s * g.turn); };
    was = now(); for (let i = 0; i < sans.length; i++) { const m = g.find(sans[i]); if (!m) break; const us = g.turn; g.play(m); const v = now(); if ((was - v) * us > 70 && was * us > -900) { g.back(); const l = look(g, m, 360); g.play(m); if (l) bad[i] = l; } s.push(v); was = v; }
    return { s, bad };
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
  const run = { pick: d => lite(pick(new Game(d.fen), d)), judge: d => judge(new Game(d.fen), d.move, d.ms), scores: d => scores(d.sans, d.fen), lines: d => lines(new Game(d.fen), d), look: d => look(new Game(d.fen), d.move, d.ms), walk: d => walk(d.sans, d.fen), rank: d => rank(new Game(d.fen), d.ms || 300, 12, 200).map(x => ({ m: lite(x.m), s: x.s })) };
  self.Chess.run = run;
  if (typeof WorkerGlobalScope !== 'undefined' && self instanceof WorkerGlobalScope) self.onmessage = e => { let r = null; try { r = run[e.data.op](e.data); } catch (x) { r = null; } self.postMessage({ id: e.data.id, r }); };
})();
