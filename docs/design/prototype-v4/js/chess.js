// ChessMind prototype v4: rules. Square 0 = a1, 63 = h8. White pieces are positive (1..6 = P N B R Q K).
(function (root) {
  'use strict';
  const PAWN = 1, KNIGHT = 2, BISHOP = 3, ROOK = 4, QUEEN = 5, KING = 6;
  const NAMES = ['', 'pawn', 'knight', 'bishop', 'rook', 'queen', 'king'];
  const LETTERS = ['', 'P', 'N', 'B', 'R', 'Q', 'K'];
  const FILES = 'abcdefgh';
  const sqName = (s) => FILES[s & 7] + ((s >> 3) + 1);
  const sqFrom = (n) => FILES.indexOf(n[0]) + 8 * (+n[1] - 1);

  // Precomputed rays and jumps.
  const DIRS = [[1, 0], [-1, 0], [0, 1], [0, -1], [1, 1], [-1, 1], [1, -1], [-1, -1]];
  const RAYS = [], KN = [], KI = [];
  for (let s = 0; s < 64; s++) {
    const f = s & 7, r = s >> 3;
    RAYS.push(DIRS.map(([df, dr]) => {
      const out = [];
      for (let x = f + df, y = r + dr; x >= 0 && x < 8 && y >= 0 && y < 8; x += df, y += dr) out.push(x + 8 * y);
      return out;
    }));
    const jump = (list) => list.map(([df, dr]) => [f + df, r + dr]).filter(([x, y]) => x >= 0 && x < 8 && y >= 0 && y < 8).map(([x, y]) => x + 8 * y);
    KN.push(jump([[1, 2], [2, 1], [2, -1], [1, -2], [-1, -2], [-2, -1], [-2, 1], [-1, 2]]));
    KI.push(jump(DIRS));
  }

  // Zobrist keys (two 32-bit halves), from a fixed seed so hashes are stable.
  let seed = 0x9e3779b9;
  const rnd = () => { seed ^= seed << 13; seed ^= seed >>> 17; seed ^= seed << 5; return seed | 0; };
  const Z1 = [], Z2 = [];
  for (let p = 0; p < 13; p++) { Z1.push([]); Z2.push([]); for (let s = 0; s < 64; s++) { Z1[p].push(rnd()); Z2[p].push(rnd()); } }
  const ZS1 = rnd(), ZS2 = rnd();
  const ZC = [], ZE = [];
  for (let i = 0; i < 16; i++) ZC.push([rnd(), rnd()]);
  for (let i = 0; i < 8; i++) ZE.push([rnd(), rnd()]);

  const CASTLE_MASK = new Array(64).fill(15);
  CASTLE_MASK[0] = 13; CASTLE_MASK[7] = 14; CASTLE_MASK[4] = 12;
  CASTLE_MASK[56] = 7; CASTLE_MASK[63] = 11; CASTLE_MASK[60] = 3;

  const START = 'rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1';

  class Position {
    constructor() {
      this.b = new Int8Array(64);
      this.side = 1; this.castle = 0; this.ep = -1; this.half = 0; this.full = 1;
      this.kw = 4; this.kb = 60; this.h1 = 0; this.h2 = 0;
      this.history = []; // hashes of earlier positions, for repetition
      this.undoStack = [];
    }

    static fromFen(fen) {
      const p = new Position();
      const [place, side, castle, ep, half, full] = fen.split(' ');
      let r = 7, f = 0;
      for (const c of place) {
        if (c === '/') { r--; f = 0; continue; }
        if (c >= '1' && c <= '8') { f += +c; continue; }
        const t = 'pnbrqk'.indexOf(c.toLowerCase()) + 1;
        const s = f + 8 * r;
        p.b[s] = c === c.toUpperCase() ? t : -t;
        if (t === KING) { if (p.b[s] > 0) p.kw = s; else p.kb = s; }
        f++;
      }
      p.side = side === 'b' ? -1 : 1;
      p.castle = (castle.includes('K') ? 1 : 0) | (castle.includes('Q') ? 2 : 0) | (castle.includes('k') ? 4 : 0) | (castle.includes('q') ? 8 : 0);
      p.ep = ep && ep !== '-' ? sqFrom(ep) : -1;
      p.half = +half || 0; p.full = +full || 1;
      p.rehash();
      return p;
    }

    fen() {
      let out = '';
      for (let r = 7; r >= 0; r--) {
        let empty = 0;
        for (let f = 0; f < 8; f++) {
          const v = this.b[f + 8 * r];
          if (!v) { empty++; continue; }
          if (empty) { out += empty; empty = 0; }
          const l = LETTERS[Math.abs(v)];
          out += v > 0 ? l : l.toLowerCase();
        }
        if (empty) out += empty;
        if (r) out += '/';
      }
      const c = (this.castle & 1 ? 'K' : '') + (this.castle & 2 ? 'Q' : '') + (this.castle & 4 ? 'k' : '') + (this.castle & 8 ? 'q' : '');
      return `${out} ${this.side > 0 ? 'w' : 'b'} ${c || '-'} ${this.ep < 0 ? '-' : sqName(this.ep)} ${this.half} ${this.full}`;
    }

    rehash() {
      let h1 = 0, h2 = 0;
      for (let s = 0; s < 64; s++) { const v = this.b[s]; if (v) { h1 ^= Z1[v + 6][s]; h2 ^= Z2[v + 6][s]; } }
      if (this.side < 0) { h1 ^= ZS1; h2 ^= ZS2; }
      h1 ^= ZC[this.castle][0]; h2 ^= ZC[this.castle][1];
      if (this.ep >= 0) { h1 ^= ZE[this.ep & 7][0]; h2 ^= ZE[this.ep & 7][1]; }
      this.h1 = h1; this.h2 = h2;
    }

    clone() {
      const p = new Position();
      p.b = this.b.slice(); p.side = this.side; p.castle = this.castle; p.ep = this.ep;
      p.half = this.half; p.full = this.full; p.kw = this.kw; p.kb = this.kb; p.h1 = this.h1; p.h2 = this.h2;
      p.history = this.history.slice();
      return p;
    }

    // Is square s attacked by side `by`?
    attacked(s, by) {
      const b = this.b, f = s & 7;
      const pr = (s >> 3) - by;
      if (pr >= 0 && pr < 8) {
        if (f > 0 && b[f - 1 + 8 * pr] === by * PAWN) return true;
        if (f < 7 && b[f + 1 + 8 * pr] === by * PAWN) return true;
      }
      for (const t of KN[s]) if (b[t] === by * KNIGHT) return true;
      for (const t of KI[s]) if (b[t] === by * KING) return true;
      const rays = RAYS[s];
      for (let d = 0; d < 8; d++) {
        const ray = rays[d];
        for (let i = 0; i < ray.length; i++) {
          const v = b[ray[i]];
          if (!v) continue;
          const t = v * by;
          if (t === QUEEN || t === (d < 4 ? ROOK : BISHOP)) return true;
          break;
        }
      }
      return false;
    }

    // All squares of side `by` that attack square s.
    attackers(s, by) {
      const b = this.b, f = s & 7, out = [];
      const pr = (s >> 3) - by;
      if (pr >= 0 && pr < 8) {
        if (f > 0 && b[f - 1 + 8 * pr] === by * PAWN) out.push(f - 1 + 8 * pr);
        if (f < 7 && b[f + 1 + 8 * pr] === by * PAWN) out.push(f + 1 + 8 * pr);
      }
      for (const t of KN[s]) if (b[t] === by * KNIGHT) out.push(t);
      for (const t of KI[s]) if (b[t] === by * KING) out.push(t);
      for (let d = 0; d < 8; d++) {
        for (const sq of RAYS[s][d]) {
          const v = b[sq];
          if (!v) continue;
          const t = v * by;
          if (t === QUEEN || t === (d < 4 ? ROOK : BISHOP)) out.push(sq);
          break;
        }
      }
      return out;
    }

    inCheck(side = this.side) { return this.attacked(side > 0 ? this.kw : this.kb, -side); }

    pseudo(capturesOnly = false) {
      const b = this.b, side = this.side, out = [];
      const add = (from, to, flag = 0, promo = 0) => out.push({ from, to, flag, promo });
      for (let s = 0; s < 64; s++) {
        const v = b[s] * side;
        if (v <= 0) continue;
        if (v === PAWN) {
          const f = s & 7, r = s >> 3, one = s + 8 * side, last = side > 0 ? 6 : 1, first = side > 0 ? 1 : 6;
          const push = (to, flag) => {
            if (r === last) for (const pr of [QUEEN, KNIGHT, ROOK, BISHOP]) add(s, to, flag, pr);
            else add(s, to, flag);
          };
          if (!b[one] && (!capturesOnly || r === last)) {
            push(one, 0);
            if (r === first && !b[one + 8 * side]) add(s, one + 8 * side, 8);
          }
          for (const df of [-1, 1]) {
            if (f + df < 0 || f + df > 7) continue;
            const to = one + df;
            if (b[to] * side < 0) push(to, 1);
            else if (to === this.ep) add(s, to, 3);
          }
        } else if (v === KNIGHT || v === KING) {
          for (const to of (v === KNIGHT ? KN : KI)[s]) {
            const t = b[to] * side;
            if (t > 0) continue;
            if (t < 0) add(s, to, 1); else if (!capturesOnly) add(s, to);
          }
          if (v === KING && !capturesOnly) {
            const home = side > 0 ? 4 : 60;
            if (s === home && !this.attacked(home, -side)) {
              const kBit = side > 0 ? 1 : 4, qBit = side > 0 ? 2 : 8;
              if ((this.castle & kBit) && !b[home + 1] && !b[home + 2] && b[home + 3] === side * ROOK &&
                !this.attacked(home + 1, -side) && !this.attacked(home + 2, -side)) add(s, home + 2, 4);
              if ((this.castle & qBit) && !b[home - 1] && !b[home - 2] && !b[home - 3] && b[home - 4] === side * ROOK &&
                !this.attacked(home - 1, -side) && !this.attacked(home - 2, -side)) add(s, home - 2, 4);
            }
          }
        } else {
          const lo = v === BISHOP ? 4 : 0, hi = v === ROOK ? 4 : 8;
          for (let d = lo; d < hi; d++) {
            for (const to of RAYS[s][d]) {
              const t = b[to] * side;
              if (t > 0) break;
              if (t < 0) { add(s, to, 1); break; }
              if (!capturesOnly) add(s, to);
            }
          }
        }
      }
      return out;
    }

    make(m) {
      const b = this.b, side = this.side;
      const piece = b[m.from];
      const capSq = m.flag === 3 ? m.to - 8 * side : m.to;
      const captured = b[capSq];
      this.undoStack.push({ m, piece, captured, capSq, castle: this.castle, ep: this.ep, half: this.half, h1: this.h1, h2: this.h2 });
      this.history.push(this.h1 + ':' + this.h2);
      let h1 = this.h1, h2 = this.h2;
      const toggle = (v, s) => { h1 ^= Z1[v + 6][s]; h2 ^= Z2[v + 6][s]; };
      if (captured) { toggle(captured, capSq); b[capSq] = 0; }
      toggle(piece, m.from); b[m.from] = 0;
      const placed = m.promo ? side * m.promo : piece;
      b[m.to] = placed; toggle(placed, m.to);
      if (m.flag === 4) {
        const rf = m.to > m.from ? m.from + 3 : m.from - 4, rt = m.to > m.from ? m.from + 1 : m.from - 1;
        const rook = b[rf];
        toggle(rook, rf); b[rf] = 0; b[rt] = rook; toggle(rook, rt);
      }
      if (piece === KING) this.kw = m.to; else if (piece === -KING) this.kb = m.to;
      if (this.ep >= 0) { h1 ^= ZE[this.ep & 7][0]; h2 ^= ZE[this.ep & 7][1]; }
      this.ep = -1;
      if (m.flag === 8) {
        const e = m.from + 8 * side;
        const f = m.to & 7;
        if ((f > 0 && b[m.to - 1] === -side * PAWN) || (f < 7 && b[m.to + 1] === -side * PAWN)) {
          this.ep = e; h1 ^= ZE[e & 7][0]; h2 ^= ZE[e & 7][1];
        }
      }
      const nc = this.castle & CASTLE_MASK[m.from] & CASTLE_MASK[m.to];
      h1 ^= ZC[this.castle][0] ^ ZC[nc][0]; h2 ^= ZC[this.castle][1] ^ ZC[nc][1];
      this.castle = nc;
      this.half = (captured || Math.abs(piece) === PAWN) ? 0 : this.half + 1;
      if (side < 0) this.full++;
      this.side = -side;
      this.h1 = h1 ^ ZS1; this.h2 = h2 ^ ZS2;
    }

    unmake() {
      const u = this.undoStack.pop();
      this.history.pop();
      const { m, piece, captured, capSq } = u;
      const b = this.b;
      this.side = -this.side;
      const side = this.side;
      b[m.from] = piece; b[m.to] = 0;
      if (captured) b[capSq] = captured;
      if (m.flag === 4) {
        const rf = m.to > m.from ? m.from + 3 : m.from - 4, rt = m.to > m.from ? m.from + 1 : m.from - 1;
        b[rf] = b[rt]; b[rt] = 0;
      }
      if (piece === KING) this.kw = m.from; else if (piece === -KING) this.kb = m.from;
      this.castle = u.castle; this.ep = u.ep; this.half = u.half; this.h1 = u.h1; this.h2 = u.h2;
      if (side < 0) this.full--;
    }

    legal() {
      const side = this.side;
      return this.pseudo().filter((m) => {
        this.make(m);
        const ok = !this.inCheck(side);
        this.unmake();
        return ok;
      });
    }

    repetitions() {
      const k = this.h1 + ':' + this.h2;
      let n = 1;
      for (const h of this.history) if (h === k) n++;
      return n;
    }

    insufficient() {
      const minors = [];
      for (let s = 0; s < 64; s++) {
        const t = Math.abs(this.b[s]);
        if (t === PAWN || t === ROOK || t === QUEEN) return false;
        if (t === KNIGHT || t === BISHOP) minors.push({ t, c: ((s & 7) + (s >> 3)) & 1 });
      }
      return minors.length <= 1 || minors.every((m) => m.t === BISHOP && m.c === minors[0].c);
    }

    // 'checkmate' | 'stalemate' | 'material' | 'fivefold' | 'seventyfive' | null
    status() {
      if (!this.legal().length) return this.inCheck() ? 'checkmate' : 'stalemate';
      if (this.insufficient()) return 'material';
      if (this.repetitions() >= 5) return 'fivefold';
      if (this.half >= 150) return 'seventyfive';
      return null;
    }
  }

  function san(pos, m) {
    const piece = Math.abs(pos.b[m.from]);
    let out;
    if (m.flag === 4) out = m.to > m.from ? 'O-O' : 'O-O-O';
    else {
      const capture = pos.b[m.to] !== 0 || m.flag === 3;
      if (piece === PAWN) {
        out = (capture ? FILES[m.from & 7] + 'x' : '') + sqName(m.to) + (m.promo ? '=' + LETTERS[m.promo] : '');
      } else {
        const others = pos.legal().filter((o) => o.to === m.to && o.from !== m.from && Math.abs(pos.b[o.from]) === piece);
        let dis = '';
        if (others.length) {
          if (!others.some((o) => (o.from & 7) === (m.from & 7))) dis = FILES[m.from & 7];
          else if (!others.some((o) => (o.from >> 3) === (m.from >> 3))) dis = String((m.from >> 3) + 1);
          else dis = sqName(m.from);
        }
        out = LETTERS[piece] + dis + (capture ? 'x' : '') + sqName(m.to);
      }
    }
    pos.make(m);
    if (pos.inCheck()) out += pos.legal().length ? '+' : '#';
    pos.unmake();
    return out;
  }

  const uci = (m) => sqName(m.from) + sqName(m.to) + (m.promo ? 'pnbrqk'[m.promo - 1] : '');
  const fromUci = (pos, u) => pos.legal().find((m) => uci(m) === u) || null;

  root.Chess = { Position, START, PAWN, KNIGHT, BISHOP, ROOK, QUEEN, KING, NAMES, LETTERS, FILES, RAYS, KN, KI, sqName, sqFrom, san, uci, fromUci };
})(typeof self !== 'undefined' ? self : globalThis);
