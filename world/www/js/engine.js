// Stockfish, through the app. The coach asks the same questions as the page's own search answers (chess.js `run`), and gets the
// same shapes back, so nothing above this file knows which engine is behind it.
import { app } from './app.js';
const C = self.Chess, MATE = 30000, clamp = (v, a, b) => Math.max(a, Math.min(b, v));
export const uci = m => C.name(m.from) + C.name(m.to) + (m.promo ? ' nbrq'[m.promo - 1] : '');
export const move = u => ({ from: C.sq(u), to: C.sq(u.slice(2)), promo: u[4] ? ' nbrq'.indexOf(u[4]) + 1 : undefined });
const score = l => l.mate != null ? (l.mate > 0 ? MATE - 2 * l.mate : -MATE - 2 * l.mate) : clamp(l.cp ?? 0, -28000, 28000), line = l => ({ m: move(l.move), s: score(l), pv: (l.pv?.length ? l.pv : [l.move]).map(move) });
const seen = new Map();
/** The best `n` lines in a position. Asked once per position: the coach often wants the same one twice. */
function search(fen, n = 1, ms = 300, depth = 14) {
  const k = fen.split(' ').slice(0, 4).join(' ') + n; if (seen.has(k)) return seen.get(k); const p = app.call('search', { fen, n, ms, depth }).then(r => r.map(line)); p.catch(() => seen.delete(k)); seen.set(k, p); if (seen.size > 60) seen.delete(seen.keys().next().value); return p;
}
const after = (fen, m) => { const g = new C.Game(fen); g.play(g.moves().find(x => C.same(x, m))); return g; };
/** What a move cost, from the lines before and after it. `end` is the score when the move finished the game. */
function compare(m, best, reply, end) {
  if (!best) return null; if (C.same(best.m, m)) return { best, is: true, score: best.s, loss: 0, reply: reply || (best.pv[1] ? { m: best.pv[1], s: -best.s, pv: best.pv.slice(1) } : null) };
  const s = reply ? -reply.s : end; return { best, reply: reply || null, is: false, score: s, loss: Math.max(0, Math.min(1500, best.s) - Math.min(1500, s)) };
}
async function look({ fen, move: m, ms = 300 }) {
  const [best] = await search(fen, 1, ms); if (!best) return null; if (C.same(best.m, m)) return compare(m, best); const g = after(fen, m), st = g.status(); if (st) return compare(m, best, null, st === 'mate' ? MATE : 0);
  return compare(m, best, (await search(g.fen(), 1, ms))[0], 0);
}
/** A whole game: White's score after every move, and the full comparison for each move that slipped. Analysed games come from the
 *  app's review, which reads each one once and keeps it; Morphy's is searched here and kept in the page's storage. */
async function walk({ sans, game }) {
  const g = new C.Game(), fens = [g.fen()], ms = []; for (const s of sans) { const m = g.find(s); if (!m) break; ms.push(m); g.play(m); fens.push(g.fen()); } let L;
  if (game) L = (await app.call('review', { game })).map(p => p.map(line));
  else { const key = 'walk-' + sans.join(''); try { L = JSON.parse(localStorage.getItem(key)); } catch { /* search it again */ } if (!L) { L = []; for (const f of fens) L.push(new C.Game(f).status() ? [] : await search(f, 1, 120, 12)); try { localStorage.setItem(key, JSON.stringify(L)); } catch { /* fine */ } } }
  const cap = v => clamp(v, -1500, 1500), s = [], bad = {}; let was = L[0]?.[0] ? cap(L[0][0].s) : 0;
  ms.forEach((m, p) => { const us = p % 2 ? -1 : 1, st = p === ms.length - 1 && g.status(), end = st === 'mate' ? MATE : 0, r = L[p + 1]?.[0], v = cap(r ? -r.s : end) * us; if (L[p]?.[0] && (was - v) * us > 70 && was * us > -900) { const k = compare(m, L[p][0], r, end); if (!k.is) bad[p] = k; } s.push(v); was = v; });
  return { s, bad };
}
const run = {
  look, walk,
  async judge(d) { const l = await look(d); return l && { loss: l.loss, best: l.best.m, score: l.score, reply: l.reply?.m, mate: l.score < -29000 }; },
  async lines({ fen, ms = 400, n = 3, wide = 40 }) { const l = await search(fen, n, ms); return l.filter((x, i) => !i || x.s > l[0].s - wide); },
  rank: ({ fen, ms }) => search(fen, 1, ms),
  /** The rival's move: the app's bot for this character, with the whole game so it knows about repetitions. */
  async pick({ style, start, moves }) { return move(await app.call('pick', { style, start, moves })); },
};
export const stockfish = { ask: (op, d) => run[op](d), ready: fen => { search(fen).catch(() => {}); } };
