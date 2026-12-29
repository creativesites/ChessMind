// Why a move is good or bad, what the plan is, and what the game so far has been about. Ported from the Android app's explain
// package (shared/chess: Exchange, Board, Reasons, Plans, GameStory on claude/nice-lovelace-wx2gst). The rule is the same: every
// claim comes from the board or from a line the search found. Nothing found, nothing said. No DOM in here.
import { LESSONS, BOOK, hash } from './lessons.js';
const C = self.Chess, { P, N, B, R, Q, K } = C, VAL = [0, 1, 3, 3, 5, 9, 0], NAMES = ['', 'pawn', 'knight', 'bishop', 'rook', 'queen', 'king'], abs = Math.abs;
const CENTRE = ['d4', 'e4', 'd5', 'e5'].map(C.sq), ALL = [...Array(128).keys()].filter(s => !(s & 0x88));
export const join = a => a.length < 2 ? a.join('') : a.slice(0, -1).join(', ') + ' and ' + a[a.length - 1];
const type = (g, s) => abs(g.b[s]), sideAt = (g, s) => Math.sign(g.b[s]), rel = (s, side) => side > 0 ? s >> 4 : 7 - (s >> 4), fileOf = s => 'abcdefgh'[s & 7] + '-file', copy = g => new C.Game(g.fen());
const at = (g, side, t) => ALL.filter(s => g.b[s] === side * t), dist = (a, b) => Math.max(abs((a & 7) - (b & 7)), abs((a >> 4) - (b >> 4))), toCentre = s => Math.min(...CENTRE.map(c => dist(s, c)));
const legal = (g, m) => m && g.moves().find(x => C.same(x, m)), after = (g, m) => copy(g).play(legal(g, m)), has = (g, side, t) => at(g, side, t).length > 0;
export const material = (g, side) => ALL.reduce((n, s) => n + Math.sign(g.b[s]) * side * VAL[abs(g.b[s])], 0);

// ---- counting material properly: "takes the knight" wins a piece only if nothing is taken back ----
function bestCapture(g, s) { const c = g.b[s] && sideAt(g, s) !== g.turn ? g.moves().filter(m => m.to === s && (!m.promo || m.promo === Q)) : []; if (!c.length) return 0; const w = m => { const t = type(g, m.from); return t === K ? 100 : VAL[t]; }; return Math.max(0, gain(g, c.sort((a, b) => w(a) - w(b))[0])); }
function gain(g, m) { const n = VAL[abs(m.cap || 0)] + (m.promo ? VAL[m.promo] - 1 : 0); g.make(m); const back = bestCapture(g, m.to); g.undo(); return n - back; }
/** `side`'s pieces that can be won right now by simply taking them: square -> what it costs. */
export function hanging(g, side) { const p = copy(g); if (p.turn === side) { if (p.inCheck()) return new Map(); p.turn = -side; p.ep = -1; } return new Map(ALL.filter(s => p.b[s] * side > 0 && type(p, s) !== K && p.attackers(s, -side, true)).map(s => [s, bestCapture(p, s)]).filter(x => x[1] > 0)); }
function run(g0, line, side, patience) {
  const g = copy(g0), won = [], lost = []; let quiet = 0, promo = 0, last = null;
  for (const [i, x] of line.slice(0, 10).entries()) { const m = legal(g, x); if (!m) break; const mine = g.turn === side; if (m.cap) (mine ? won : lost).push({ t: abs(m.cap), s: m.flag === 'e' ? m.to - 16 * g.turn : m.to, ply: i }); if (m.promo) promo += (VAL[m.promo] - 1) * (mine ? 1 : -1); g.play(m); last = m.cap ? m : null; quiet = m.cap || m.promo || g.inCheck() ? 0 : quiet + 1; if (quiet >= patience) break; }
  const open = last ? bestCapture(g, last.to) : 0, sum = a => a.reduce((n, x) => n + VAL[x.t], 0); return { net: sum(won) - sum(lost) + promo + (g.turn === side ? open : -open), won, lost };
}
/** Equal pieces are set against each other from the end of the line, so the one taken first is the one that gets named.
 *  Follows a line until the captures settle. A gain or loss that is gone again by the end of the line counts as none. */
export function follow(g, line, side, patience = 2) {
  const a = run(g, line, side, patience), b = run(g, line, side, 10); if (!(a.net > 0 && b.net > 0 || a.net < 0 && b.net < 0)) a.net = 0;
  const left = (x, y) => { y = y.map(e => VAL[e.t]); return [...x].reverse().filter(e => { const i = y.indexOf(VAL[e.t]); if (i < 0) return true; y.splice(i, 1); return false; }).reverse(); }; a.wonNet = left(a.won, a.lost); a.lostNet = left(a.lost, a.won); return a;
}
const top = a => a.reduce((m, x) => !m || VAL[x.t] > VAL[m.t] ? x : m, null);

// ---- features of a position a player can recognise ----
const passer = (g, s) => { const me = sideAt(g, s); return type(g, s) === P && !at(g, -me, P).some(p => abs((p & 7) - (s & 7)) < 2 && rel(p, me) > rel(s, me)); };
const passed = (g, side) => at(g, side, P).filter(s => passer(g, s)), isolated = (g, side) => { const p = at(g, side, P); return p.filter(s => !p.some(x => abs((x & 7) - (s & 7)) === 1)); };
const fileState = (g, f, side) => { const p = [0, 1, 2, 3, 4, 5, 6, 7].map(r => g.b[r * 16 + f]).filter(x => abs(x) === P); return !p.length ? 'open' : p.every(x => x * side < 0) ? 'half' : 'closed'; };
export const atHome = (g, side) => [[1, N], [6, N], [2, B], [5, B]].map(([f, t]) => [(side > 0 ? 0 : 112) + f, t]).filter(([s, t]) => g.b[s] === side * t).map(x => x[0]);
const kingInCentre = (g, side) => { const k = g.kings[side]; return rel(k, side) <= 1 && [3, 4].includes(k & 7); }, shield = (g, side) => { const k = g.kings[side]; return at(g, side, P).filter(p => abs((p & 7) - (k & 7)) < 2 && [1, 2].includes(rel(p, side) - rel(k, side))).length; };
const scope = (g, s) => { const me = sideAt(g, s); return me ? ALL.filter(t => t !== s && sideAt(g, t) !== me && g.attackers(t, me).includes(s)).length : 0; };
const outpost = (g, s, side) => rel(s, side) >= 3 && rel(s, side) <= 5 && !at(g, -side, P).some(p => abs((p & 7) - (s & 7)) === 1 && rel(p, side) > rel(s, side));
const RAYS = { [R]: [1, -1, 16, -16], [B]: [15, 17, -15, -17], [Q]: [1, -1, 16, -16, 15, 17, -15, -17] };
function pin(g, s) { const t = type(g, s), me = sideAt(g, s); for (const d of RAYS[t] || []) { const hit = []; for (let q = s + d; !(q & 0x88) && hit.length < 2; q += d) if (g.b[q]) hit.push(q); if (hit.length < 2) continue; const [a, b] = hit, A = type(g, a), Z = type(g, b); if (sideAt(g, a) !== me && sideAt(g, b) !== me && A !== P && A !== K && (Z === K || VAL[Z] > VAL[A] && VAL[Z] > VAL[t])) return hit; } return null; }
function fork(g, s) { const me = sideAt(g, s), t = ALL.filter(x => sideAt(g, x) === -me && g.attackers(x, me).includes(s) && (type(g, x) === K || VAL[type(g, x)] > VAL[type(g, s)] || !g.attackers(x, -me, true))); return t.length > 1 && (!g.attackers(s, -me, true) || g.attackers(s, me, true) || t.some(x => type(g, x) === K)) ? t : null; }
export const isEndgame = g => ALL.reduce((n, s) => n + (type(g, s) > P ? VAL[type(g, s)] : 0), 0) <= 14;
export const phase = (g, ply) => isEndgame(g) ? 'endgame' : ply < 10 || ply < 30 && atHome(g, 1).length + atHome(g, -1).length > 2 ? 'opening' : 'middlegame';
const rights = (g, side) => (side > 0 ? g.cast & 3 : g.cast >> 2);

// ---- reasons, most telling first ----
const ORDER = 'mate allowsMate wins loses fork allows sacrifice promotes escapes misses pin threatens recaptures trades protects castles passed evades check clears develops centre file king outpost prevents supports cover castlingLost tempo structure scope'.split(' '), rank = k => ORDER.indexOf(k);
const DULL = new Set('evades check scope recaptures trades supports develops protects clears cover castles escapes prevents'.split(' ')), sorted = o => o.filter((r, i) => o.findIndex(x => x.text === r.text) === i).sort((a, b) => rank(a.kind) - rank(b.kind));
const mateIn = s => s > 29000 ? Math.round((30001 - s) / 2) : 0;

/** What `mv` does. `you` is the player's side: their pieces are "your", the others "the". line: {s, pv}; prev: the move before it. */
export function good(g, mv, you, line, prev, no = 9) {
  const m = legal(g, mv); if (!m) return []; const me = g.turn, them = -me, a = after(g, m), t = type(g, m.from), to = m.to, sq = C.name(to), out = [], own = s => s === you ? 'your' : 'the', add = (kind, text, ...sq) => out.push({ kind, text, sq, moves: [] }), ref = (s, p = a) => `${own(sideAt(p, s))} ${NAMES[type(p, s)]}`;
  if (a.status() === 'mate') return [{ kind: 'mate', text: 'is checkmate', sq: [to], moves: [] }]; const mi = line && mateIn(line.s); if (mi) add('mate', `forces mate in ${mi}`);
  const pv = line?.pv && C.same(line.pv[0], m) ? line.pv : [m], r = follow(g, pv, me), hit = fork(a, to), hits = hit?.map(s => ref(s)), retake = m.cap && prev?.cap && prev.to === to;
  if (retake) add('recaptures', `takes back on ${sq}`, to);
  else if (r.net >= 1 && r.won.length) { const w = top(r.wonNet), paid = top(r.lostNet), what = !w ? 'material' : !paid || paid.t === P && w.t !== P ? `${own(them)} ${NAMES[w.t]} on ${C.name(w.s)}` : VAL[paid.t] > VAL[w.t] ? 'material' : `a ${NAMES[w.t]} for a ${NAMES[paid.t]}`; hits ? add('fork', `attacks ${join(hits)} at once and wins ${what}`, ...hit) : add('wins', `wins ${what}${m.cap || pv.length < 3 ? '' : ' a few moves later'}`, to); }
  else if (m.cap && r.net <= -1 && line) add('sacrifice', 'offers material that pays off later in the line', to);
  else if (m.cap && !r.net && r.lost.length) { const w = r.won[0].t, l = r.lost[0].t; add('trades', (w === l ? `trades ${NAMES[w]}s` : `trades the ${NAMES[l]} for the ${NAMES[w]}`) + (material(g, me) >= 2 ? ', which suits the side that is ahead' : ''), to); }
  if (hits && r.net < 1) add('fork', `attacks ${join(hits)} at once`, ...hit);
  const take = pv[1] && legal(a, pv[1]); if (take && !hit && take.to === to && type(a, take.from) === K && rel(to, them) >= 1 && has(a, me, Q)) { const eyes = ALL.filter(s => sideAt(a, s) === them && VAL[type(a, s)] > VAL[t] && a.attackers(s, me).includes(to)); if (eyes.length) add('fork', `hits ${join(eyes.map(s => ref(s)))}, and taking it pulls ${own(them)} king into the open`, ...eyes); }
  if (m.promo) add('promotes', `promotes to a ${NAMES[m.promo]}`, to);
  const chk = g.inCheck(), before = hanging(g, me), still = hanging(a, me);
  if (chk) add('evades', t === K ? 'steps out of check' : m.cap ? 'takes the piece giving check' : 'blocks the check', to);
  else { if (before.has(m.from) && !still.has(to) && !m.cap) add('escapes', `gets ${own(me)} ${NAMES[t]} out of danger`, to); const s = [...before.keys()].filter(s => s !== m.from && !still.has(s) && sideAt(a, s) === me).sort((x, y) => VAL[type(g, y)] - VAL[type(g, x)])[0]; if (s !== undefined) add('protects', `protects ${ref(s)} on ${C.name(s)}`, s); }
  const pn = t !== K && pin(a, to); if (pn && String(pin(g, m.from)) !== String(pn)) add('pin', `pins ${ref(pn[0])} to the ${NAMES[type(a, pn[1])]}`, ...pn);
  if (a.inCheck()) add('check', 'gives check', a.kings[them]); else if (!hits && !bestCapture(a, to)) { const was = hanging(g, them), n = [...hanging(a, them)].filter(([s, v]) => v > (was.get(s) || 0)).sort((x, y) => y[1] - x[1])[0]; if (n) add('threatens', `threatens ${ref(n[0])} on ${C.name(n[0])}`, n[0]); }
  if (m.flag === 'k' || m.flag === 'q') add('castles', `gets ${own(me)} king safe and brings the rook toward the centre`, to);
  const end = isEndgame(g), home = atHome(g, me);
  if (t === P) pawn(g, a, m, me, own, add, ref);
  else if (t === N || t === B) {
    if (home.includes(m.from)) { const sees = CENTRE.filter(s => a.attackers(s, me).includes(to)).map(C.name); add('develops', `develops ${own(me)} ${NAMES[t]}${sees.length ? ` and covers ${join(sees)}` : ''}`, to); const r0 = me > 0 ? 0 : 112, clear = (p, f) => f.every(i => !p.b[r0 + i]), c = rights(a, me); if (c & 1 && clear(a, [5, 6]) && !clear(g, [5, 6]) || c & 2 && clear(a, [1, 2, 3]) && !clear(g, [1, 2, 3])) add('clears', 'clears the way to castle', to); }
    else if (t === N && outpost(a, to, me) && !outpost(g, m.from, me)) add('outpost', `lands on ${sq}, where no pawn can chase it away`, to);
  } else if (t === R || t === Q) {
    const moved = (to & 7) !== (m.from & 7), st = fileState(a, to & 7, me), was = fileState(g, m.from & 7, me); if (moved && st === 'open' && was !== 'open') add('file', `takes the open ${fileOf(to)}`, to); else if (t === R && moved && st === 'half') add('file', `puts pressure down the ${fileOf(to)}`, to);
    if (t === R && rel(to, me) === 6 && rel(m.from, me) !== 6) add('file', 'reaches the seventh rank, where the pawns are', to); const p = passed(a, me).find(s => (s & 7) === (to & 7) && rel(s, me) > rel(to, me)); if (t === R && end && p !== undefined && moved) add('passed', `gets behind the passed pawn on ${C.name(p)}`, p);
  } else if (end && !chk && toCentre(to) < toCentre(m.from)) add('king', `brings ${own(me)} king into the game`, to);
  if (!out.some(r => rank(r.kind) < rank('check') || r.kind === 'develops' || r.kind === 'file')) {
    const s = ALL.filter(s => s !== to && sideAt(a, s) === me && type(a, s) !== K && a.attackers(s, me).includes(to) && a.attackers(s, them, true) && !g.attackers(s, me).includes(m.from)).sort((x, y) => VAL[type(a, y)] - VAL[type(a, x)])[0]; if (s !== undefined) add('supports', `adds a defender to ${ref(s)} on ${C.name(s)}`, s);
    if (t !== P && t !== K) { if (scope(a, to) - scope(g, m.from) >= 3) add('scope', `gives ${own(me)} ${NAMES[t]} more squares to work with`, to); const o = [...at(a, me, B), ...at(a, me, R)].find(s => s !== to && scope(a, s) - scope(g, s) >= 3); if (o !== undefined) add('scope', `opens a line for ${ref(o)} on ${C.name(o)}`, o); }
    if (no > 1 && t === K && !end && shield(a, me) > shield(g, me)) add('cover', `tucks ${own(me)} king behind its pawns`, to);
  }
  return sorted(out);
}
function pawn(g, a, m, me, own, add) {
  const to = m.to, them = -me, f = to & 7, r = rel(to, me); if (passer(a, to) && r >= 3) add('passed', passer(g, m.from) ? 'pushes the passed pawn closer to queening' : `creates a passed pawn on the ${fileOf(to)}`, to);
  const hits = at(a, them, P).filter(s => a.attackers(s, me).includes(to)); if ((f === 3 || f === 4) && r === 3) add('centre', 'takes space in the centre', to); else if (hits.length) add('centre', `challenges ${own(them)} pawn on ${C.name(hits[0])}`, ...hits);
  const b = at(g, me, B).find(s => scope(a, s) - scope(g, s) >= 2); if (b !== undefined) add('scope', `opens the way for ${own(me)} bishop on ${C.name(b)}`, b);
  const cov = CENTRE.filter(s => rel(s, me) === 3 && a.attackers(s, me).includes(to)); if (cov.length && !hits.length) add('supports', `supports the centre from ${C.name(to)}`, ...cov);
  if (!hits.length && !cov.length) for (const s of [...at(a, them, B), ...at(a, them, N)]) { const k = ALL.find(x => rel(x, me) === 3 && !a.b[x] && a.attackers(x, me).includes(to) && a.attackers(x, them).includes(s) && !g.attackers(x, me).includes(m.from)); if (k !== undefined) { add('prevents', `keeps ${own(them)} ${NAMES[type(a, s)]} out of ${C.name(k)}`, k); break; } }
}

/** What goes wrong with `mv`. look: {best:{m,s,pv}, reply:{m,s,pv}} from the search. */
export function bad(g, mv, look, you, no = 9) {
  const m = legal(g, mv); if (!m || !look) return []; const me = g.turn, a = after(g, m), t = type(g, m.from), rp = look.reply && legal(a, look.reply.m), best = look.best && !C.same(look.best.m, m) ? look.best : null, out = [], own = me === you ? 'your' : 'the', rs = rp && a.san(rp);
  const mi = rp && mateIn(look.reply.s); if (mi && look.best.s > -29000) out.push({ kind: 'allowsMate', text: mi === 1 ? `allows ${rs}, which is mate` : `lets in a forced mate, starting with ${rs}`, sq: [rp.to], moves: [rs] });
  const bestNet = best ? follow(g, best.pv, me).net : 0;
  if (rp) {
    const r = follow(g, [m, ...look.reply.pv], me, 3), l = top(r.lostNet); if (r.net < 0 && r.net < bestNet && l) { const now = a.b[l.s] === me * l.t ? l.s : null, guard = now !== null && now !== m.to && g.attackers(now, me).includes(m.from) && !a.attackers(now, me).includes(m.to), got = top(r.wonNet), it = `${own} ${NAMES[l.t]}${now !== null ? ' on ' + C.name(now) : ''}`, what = !got || got.t === P && l.t !== P ? it : VAL[got.t] > VAL[l.t] ? 'material' : `${it} for a ${NAMES[got.t]}`; out.push({ kind: 'loses', text: `loses ${what}${l.ply <= 1 ? ' to' : ' after'} ${rs}${guard ? `, because the ${NAMES[t]} was guarding it` : ''}`, sq: now !== null ? [now] : [], moves: [rs], victim: l.ply <= 1 ? now : null }); }
    const gives = good(a, rp, you, look.reply, m, no).find(r => !DULL.has(r.kind)); if (gives && !out.some(r => r.kind === 'allowsMate') && !(gives.kind === 'wins' && out.length)) out.push({ kind: 'allows', text: `allows ${rs}, which ${gives.text}`, sq: gives.sq, moves: [rs] });
  }
  if (best && (bestNet >= 1 || mateIn(best.s))) { const w = good(g, best.m, you, best, null, no).find(r => ['wins', 'fork', 'mate'].includes(r.kind)); if (w) { const s = g.san(legal(g, best.m)); out.push({ kind: 'misses', text: `misses ${s}, which ${w.text}`, sq: w.sq, moves: [s] }); } }
  const say = (kind, text, sq = []) => out.push({ kind, text, sq, moves: [] }), home = atHome(g, me);
  if (t === K && !m.flag && rights(g, me)) say('castlingLost', 'gives up the right to castle', [m.to]);
  if (t === P && !kingInCentre(g, me) && has(g, -me, Q) && shield(a, me) < shield(g, me)) say('cover', `loosens the pawns in front of ${own} king`, [g.kings[me]]);
  if (no <= 12 && home.length >= 2 && !home.includes(m.from) && t !== P && t !== K && !m.cap) say('tempo', `${t === Q ? 'brings the queen out' : `moves the ${NAMES[t]} again`} while ${['', '', 'two', 'three', 'four'][home.length]} pieces are still at home`, home);
  const iso = isolated(a, me); if (iso.length > isolated(g, me).length && !passer(a, m.to)) say('structure', 'leaves a pawn with no neighbours to defend it', iso); return sorted(out);
}

// ---- verdicts: how much of your winning chances a move gives away ----
const chance = s => 100 / (1 + Math.exp(-.00368 * Math.max(-1500, Math.min(1500, s))));
export function grade(look) { const d = look.is ? 0 : chance(look.best.s) - chance(look.score); return d < 2 ? { t: look.is ? 'Best move' : 'Strong', k: 'top', d } : d < 6 ? { t: 'Good', k: 'ok', d } : d < 12 ? { t: 'Slip', k: 'slip', d } : d < 22 ? { t: 'Mistake', k: 'bad', d } : { t: look.best.s > 250 && look.score > -80 ? 'Missed win' : 'Blunder', k: 'bad', d }; }

/** One move in words: verdict, why, what was better and the habit to keep. */
export function explain(g, mv, look, you, prev, no, book) {
  const m = legal(g, mv), san = g.san(m), v = book ? { t: 'Book', k: 'top', d: 0 } : grade(look), weak = v.k === 'slip' || v.k === 'bad'; let why, better = '', moves = [san], sq = [];
  if (weak) { const r = bad(g, m, look, you, no), bm = legal(g, look.best.m), bs = g.san(bm), b = good(g, bm, you, look.best, prev, no).find(r => r.kind !== 'sacrifice'); why = r[0]; better = b ? `${bs}, which ${b.text}` : bs; if (why && r[0].kind === 'misses') better = ''; moves.push(bs, ...r.flatMap(x => x.moves)); sq = why?.sq || []; return { san, v, why, text: why ? `${san} ${why.text}.` : `${san} gives something away, but the point is a few moves deep.`, better, best: bm, bs, all: r, moves, sq, habit: habit(why, g, m, no) }; }
  const r = good(g, m, you, look && { s: look.is ? look.best.s : 0, pv: look.is ? look.best.pv : look.reply ? [m, ...look.reply.pv] : [m] }, prev, no); why = r[0]; const two = r[1] && !DULL.has(r[1].kind) ? ` and ${r[1].text}` : ''; if (v.k === 'top' && !book && (!why || DULL.has(why.kind) && why.kind !== 'castles' && why.kind !== 'develops' && why.kind !== 'recaptures')) { v.t = 'Looks fine'; v.k = 'ok'; }
  return { san, v, why, text: why ? `${san} ${why.text}${two}.` : `I don’t see a problem with ${san}.`, better, all: r, moves, sq: why?.sq || [] };
}
/** The skill a slip belongs to (index into SKILLS) and the habit that prevents it. */
export function skillOf(why, g, no) { const k = why?.kind; return k === 'allowsMate' || k === 'cover' || k === 'castlingLost' ? 3 : k === 'misses' || k === 'allows' ? 0 : k === 'loses' ? 1 : isEndgame(g) ? 6 : no <= 10 || k === 'tempo' ? 2 : k === 'structure' ? 5 : 4; }
export const HABITS = ['Before every quiet move, list your checks and captures first.', 'Before you let go of a piece, count who attacks and who defends its new square.', 'Get both knights and a bishop out, and castle before move 10.', 'Castle early, and ask “what do they threaten?” every move.', 'For every capture or check, find their best answer before you play it.', 'When nothing is happening, find your worst-placed piece and improve it.', 'In the endgame, bring your king to the centre first.', 'Move quickly in the opening and save your time for the big moments.'];
const habit = (why, g, m, no) => HABITS[skillOf(why, g, no)];

// ---- plans: offered only when the search's own lines carry them out ----
export function plans(g, lines) {
  const best = lines[0]; if (!best) return []; const me = g.turn, them = -me, cp = best.s, mat = material(g, me), end = isEndgame(g), out = [], nm = s => `${NAMES[type(g, s)]} on ${C.name(s)}`, up = 16;
  const steps = []; for (const l of lines) { let p = copy(g), n = 0; for (const [i, x] of l.pv.entries()) { const m = legal(p, x); if (!m || n > 3) break; const a = after(p, m); if (i % 2 === 0) { steps.push({ p, m, a }); n++; } p = a; } }
  const plan = (kind, ask, text, sq, by) => { const s = steps.find(by); if (s && !out.some(o => o.kind === kind)) out.push({ kind, ask, text, sq, first: s.p.san(s.m) }); };
  if (mat >= 2 && cp >= 200) plan('convert', 'You’re ahead in material. What kind of trades help you: pieces or pawns?', 'You’re ahead in material, so make the game simpler: trade pieces, not pawns, and don’t rush. Every piece that comes off makes your extra material count for more.', [], () => true);
  else if (mat <= -2 && cp <= -200) plan('hold', 'You’re behind in material. Do you want pieces to come off, or stay on?', 'You’re behind in material, so keep the game complicated: avoid trading pieces, keep yours active, and set a small problem with every move.', [], () => true);
  const far = (l, side) => l.sort((x, y) => rel(y, side) - rel(x, side))[0], mine = far(passed(g, me).filter(s => rel(s, me) >= 3), me), runs = far(passed(g, them).filter(s => rel(s, them) >= 4), them);
  if (mine !== undefined) { const on = mine + up * me; plan('push', 'One of your pawns has no enemy pawn left to stop it. Which one, and what would help it forward?', `Your pawn on ${C.name(mine)} is passed: no enemy pawn can stop it. Put your pieces behind it and push it when the next square is safe.`, [mine], s => s.m.from === mine || s.a.attackers(on, me).includes(s.m.to) && !s.p.attackers(on, me).includes(s.m.from)); }
  if (runs !== undefined) { const on = runs + up * them; plan('stop', 'Your opponent has a pawn that can run. Which one, and where would you stop it?', `The pawn on ${C.name(runs)} is passed, so it comes first: put a piece in front of it on ${C.name(on)}, or attack it, before it moves again.`, [runs, on], s => s.m.to === on || s.m.to === runs || s.a.b[runs] && s.a.attackers(runs, me).includes(s.m.to)); }
  if (end && !g.inCheck() && toCentre(g.kings[me]) >= 2) plan('king', 'Few pieces are left. Which of yours is doing nothing yet, but no longer has to hide?', 'With few pieces left the king is a strong piece. Bring it toward the centre, where it helps your pawns and attacks theirs.', [g.kings[me]], s => type(s.p, s.m.from) === K && toCentre(s.m.to) < toCentre(s.m.from));
  const home = atHome(g, me), un = kingInCentre(g, me) && has(g, them, Q) && !end, castle = s => s.m.flag === 'k' || s.m.flag === 'q';
  if (home.length && !end) plan('develop', 'Which of your pieces haven’t joined the game yet?', `Finish getting your pieces out: the ${join(home.map(nm))} ${home.length === 1 ? 'is' : 'are'} still at home.${un ? ' Then castle.' : ''}`, home, s => home.includes(s.m.from) || castle(s)); else if (un) plan('develop', 'Is your king where you want it to be when the centre opens?', 'Castle soon: your king is still in the centre, where files can open.', [g.kings[me]], castle);
  const k = g.kings[them]; if (!end && kingInCentre(g, them) && !rel(k, them) && atHome(g, them).length < 3) plan('open', 'Where is your opponent’s king, and what would make it uncomfortable there?', 'Your opponent’s king is still in the centre. Open lines there before it castles: pawn breaks and trades in the middle work for you.', [k], s => (s.m.to & 7) >= 2 && (s.m.to & 7) <= 5 && (s.m.cap || type(s.p, s.m.from) === P) || s.a.inCheck());
  else if (!end && shield(g, them) <= 1 && has(g, me, Q)) plan('attack', 'Look at the pawns around your opponent’s king. What do you notice?', 'Your opponent’s king has little cover. Bring your queen and one more piece toward it, and look at every check.', [k], s => s.a.inCheck() || dist(s.m.to, s.a.kings[them]) <= 2 && type(s.p, s.m.from) !== K);
  for (const p of isolated(g, them)) if (fileState(g, p & 7, me) === 'half' && !passer(g, p)) plan('weak', 'One of your opponent’s pawns can’t be defended by another pawn. Which one?', `The pawn on ${C.name(p)} has no pawns beside it, so only pieces can defend it. Aim your rooks and pieces at it and tie your opponent down.`, [p], s => s.m.to === p || s.a.b[p] && s.a.attackers(p, me).includes(s.m.to) && !s.p.attackers(p, me).includes(s.m.from));
  const rooks = at(g, me, R); if (rooks.length) for (let f = 0; f < 8; f++) if (fileState(g, f, me) === 'open' && !rooks.some(s => (s & 7) === f)) plan('file', 'One file has no pawns on it. Which of your pieces belongs there?', `The ${fileOf(f)} is open. Put a rook on it: open files are how rooks get into the other side’s position.`, [0, 1, 2, 3, 4, 5, 6, 7].map(r => r * 16 + f), s => (s.m.to & 7) === f && type(s.p, s.m.from) === R);
  const hits = s => at(s.a, them, P).find(q => (q & 7) >= 2 && (q & 7) <= 5 && s.a.attackers(q, me).includes(s.m.to)), br = steps.find(s => type(s.p, s.m.from) === P && !s.m.cap && hits(s) !== undefined); if (br) { const q = hits(br), n = C.name(q); plan('break', `Your pieces need room. Which pawn move would challenge the pawn on ${n}?`, `The move to prepare is ${br.p.san(br.m)}. It challenges the pawn on ${n} and opens the position for your pieces.`, [br.m.to, q], s => s === br); }
  if (!end && !home.length) { const idle = [...at(g, me, N), ...at(g, me, B)].map(s => [s, scope(g, s)]).sort((x, y) => x[1] - y[1])[0]; if (idle && idle[1] <= 3) plan('improve', 'Which of your pieces is doing the least?', `Your ${nm(idle[0])} has little to do. Before starting anything, find it a square where it takes part.`, [idle[0]], s => s.m.from === idle[0]); }
  return out;
}
const END = { pawn: ['a king and pawn ending', 'King first: walk it in front of your pawn, and try to face the other king with one square between you, so it has to step aside.'], rook: ['a rook ending', 'Rooks belong behind passed pawns, yours or theirs, and an active rook is worth more than a pawn.'], queen: ['a queen ending', 'Look for checks before every move, and keep your own king covered: one careless move allows endless checks.'], minor: ['a minor-piece ending', 'Put your pawns where your opponent’s piece can’t attack them, and bring your king up early.'], mixed: ['an ending', 'Bring the king toward the centre, keep your pieces active and look for a pawn that can become passed.'] };
export function ending(g) { if (!isEndgame(g)) return null; const t = new Set(ALL.map(s => type(g, s)).filter(x => x > P && x < K)), only = x => t.size === 1 && t.has(x); return END[!t.size ? 'pawn' : only(R) ? 'rook' : only(Q) ? 'queen' : [...t].every(x => x === N || x === B) ? 'minor' : 'mixed']; }

// ---- the game so far ----
const NAMED = [['e4 e5 Nf3 Nc6 Bc4', 'Italian Game'], ['e4 e5 Nf3 Nc6 Bb5', 'Ruy Lopez'], ['e4 e5 Nf3 Nc6 d4', 'Scotch Game'], ['e4 e5 Nf3 d6', 'Philidor Defence'], ['e4 e5 Nf3 Nf6', 'Petroff Defence'], ['e4 e5 Nf3 Nc6 Nc3 Nf6', 'Four Knights Game'], ['e4 e5 f4', 'King’s Gambit'], ['e4 e5 Nc3', 'Vienna Game'], ['e4 e5 Bc4', 'Bishop’s Opening'], ['e4 e5', 'Open Game'], ['e4 c5', 'Sicilian Defence'], ['e4 e6', 'French Defence'], ['e4 c6', 'Caro-Kann Defence'], ['e4 d5', 'Scandinavian Defence'], ['e4 g6', 'Modern Defence'], ['e4 d6', 'Pirc Defence'], ['d4 d5 Bf4', 'London System'], ['d4 Nf6 Bf4', 'London System'], ['d4 d5 c4 e6', 'Queen’s Gambit Declined'], ['d4 d5 c4 c6', 'Slav Defence'], ['d4 d5 c4', 'Queen’s Gambit'], ['d4 Nf6 c4 g6', 'King’s Indian Defence'], ['d4 Nf6 c4 e6', 'Indian Defence'], ['d4 f5', 'Dutch Defence'], ['d4 d5', 'Queen’s Pawn Game'], ['d4 Nf6', 'Indian Defence'], ['c4', 'English Opening'], ['Nf3', 'Réti Opening']];
export const opening = sans => { const s = sans.slice(0, 8).join(' ') + ' '; return NAMED.filter(([p]) => s.startsWith(p + ' ')).sort((a, b) => b[0].length - a[0].length)[0]?.[1] || null; };
const kingOpen = (g, side) => has(g, -side, Q) && shield(g, side) <= 1;
export function story(moves, sans, me) {
  const g = new C.Game(), S = { castled: 0, queensOff: 0, setback: null, gain: null, bishop: null }; let rest = 0, taken = [];
  moves.forEach((x, i) => { const n = (i >> 1) + 1, us = g.turn, m = x; if (us === me && (m.flag === 'k' || m.flag === 'q')) S.castled = n; if (m.cap) taken.push([abs(m.cap), us === me]); g.play(m); if (!S.queensOff && !has(g, 1, Q) && !has(g, -1, Q)) S.queensOff = n;
    if (!m.cap || !g.attackers(m.to, g.turn, true)) { const now = material(g, me), big = mine => taken.filter(t => t[1] === mine).sort((a, b) => VAL[b[0]] - VAL[a[0]])[0]?.[0]; let b; if (now <= rest - 2 && (b = big(false)) && (!S.setback || VAL[b] > VAL[S.setback[1]])) S.setback = [n, b]; if (now >= rest + 2 && (b = big(true)) && (!S.gain || VAL[b] > VAL[S.gain[1]])) S.gain = [n, b]; const bs = at(g, me, B); if (!S.bishop && taken.some(t => t[0] === B && !t[1]) && taken.some(t => t[0] === N && t[1]) && bs.length === 1 && abs(now - rest) < 2) S.bishop = [n, ((bs[0] & 7) + (bs[0] >> 4)) % 2 === 1]; rest = now; taken = []; } });
  const last = moves[moves.length - 1]; Object.assign(S, { opening: opening(sans), phase: phase(g, moves.length), ending: ending(g), material: material(g, me) + (last?.cap ? bestCapture(g, last.to) * (g.turn === me ? 1 : -1) : 0), yourKing: kingOpen(g, me), theirKing: kingOpen(g, -me), passers: passed(g, me).filter(s => rel(s, me) >= 3).length, me });
  const lost = S.bishop && (S.bishop[1] ? 'dark' : 'light');
  S.recall = S.setback && S.material <= -2 ? `You lost a ${NAMES[S.setback[1]]} on move ${S.setback[0]}, so every trade from here helps your opponent.` : S.gain && S.material >= 2 ? `You won a ${NAMES[S.gain[1]]} on move ${S.gain[0]}. The rest of the game is about keeping it simple.` : !S.castled && S.phase !== 'endgame' && !S.queensOff && S.yourKing ? 'You haven’t castled yet, so check what could open in the centre before you attack.' : S.bishop && S.phase === 'middlegame' ? `You gave up your ${lost}-squared bishop on move ${S.bishop[0]}, so keep an eye on the ${lost} squares.` : S.queensOff && S.phase === 'middlegame' ? `Queens came off on move ${S.queensOff}, so your king can come toward the centre sooner.` : null;
  S.facts = [S.opening && `The opening was the ${S.opening}.`, `The game is in the ${S.phase}${S.ending ? ` (${S.ending[0]})` : ''}.`, S.material ? `The player is ${S.material > 0 ? 'ahead' : 'behind'} by ${abs(S.material)} in material.` : 'Material is level.', S.castled ? `The player castled on move ${S.castled}.` : 'The player hasn’t castled.', S.recall].filter(Boolean); return S;
}
/** What changed between two of your turns, most important first; the moment a coach has something to say. */
export const turning = (a, b) => !a ? null : a.phase !== 'endgame' && b.phase === 'endgame' ? (b.ending[0] === 'an ending' ? 'The endgame has begun.' : `This is now ${b.ending[0]}.`) : b.material <= -2 && a.material > -2 ? 'You’re behind in material.' : b.material >= 2 && a.material < 2 ? 'You’re ahead in material.' : a.phase === 'opening' && b.phase === 'middlegame' ? 'The opening is over, so now a plan matters.' : b.phase !== 'middlegame' ? b.passers > a.passers ? 'You have a passed pawn now.' : null : b.yourKing && !a.yourKing ? 'Your king has lost some of its cover, so check your opponent’s checks first.' : b.theirKing && !a.theirKing ? 'Your opponent’s king has lost its cover.' : b.passers > a.passers ? 'You have a passed pawn now.' : null;
export const general = s => s.ending ? `This is ${s.ending[0]}. ${s.ending[1]}` : s.phase === 'opening' ? 'No special plan yet: bring out a piece that is still at home, keep an eye on the centre and get your king safe.' : `${s.recall ? s.recall + ' ' : ''}No single plan stands out here. Find your piece with the least to do and give it a better square, and ask what your opponent wants next.`;

// ---- opening lessons ----
const spot = g => hash(g.key());
export class Lesson {
  constructor(L) { Object.assign(this, L); this.y = new Map(); this.t = new Map(); this.d = new Map(); const push = (m, k, v) => m.set(k, [...(m.get(k) || []), v]); for (const [k, h, san, a, b, c] of L.T) k === 'y' ? this.y.set(h, { san, next: a, ask: b, why: c }) : k === 't' ? push(this.t, h, { san, next: a, w: b, note: c }) : push(this.d, h, { san, text: a, wrong: k === 'w' }); }
  step(g) { return this.y.get(spot(g)); }
  /** How many different lines the lesson has. */
  get lines() { return this.n ??= new Set(this.ends(spot(new C.Game()))).size; }
  detour(g, san) { return this.d.get(spot(g))?.find(x => x.san === san); }
  ends(h) { const s = this.y.get(h); if (s) return this.ends(s.next); const r = this.t.get(h); return r ? r.flatMap(x => this.ends(x.next)) : [h]; }
  /** The main line first, then whatever has been practised least. */
  reply(g, done) { const r = this.t.get(spot(g)); if (!r) return null; const left = x => this.ends(x.next).filter(e => !done.includes(e)).length, seen = x => this.ends(x.next).filter(e => done.includes(e)).length; return [...r].sort((a, b) => !left(a) - !left(b) || seen(a) - seen(b) || b.w - a.w)[0]; }
  later(g, san) { const s = this.step(g), seen = new Set(), go = h => { if (seen.has(h)) return false; seen.add(h); const y = this.y.get(h); return y ? y.san === san || go(y.next) : (this.t.get(h) || []).some(r => go(r.next)); }; return !!s && go(s.next); }
}
export const lessons = LESSONS.map(l => new Lesson(l)); export { spot };
/** The rivals' opening books: a move from memory, or null once they have to think. */
const TASTE = { bea: 'classical', ada: 'solid', elena: 'classical', tomasz: 'sharp', marco: 'sharp', iris: 'mixed' };
export function book(id, sans, side) { if (!TASTE[id]) return null; const at = sans.length ? sans.join(' ') + ' ' : '', l = BOOK[TASTE[id]][side > 0 ? 'w' : 'b'].filter(x => (x[1] + ' ').startsWith(at) && x[1].split(' ').length > sans.length); let n = Math.random() * l.reduce((a, x) => a + x[0], 0); for (const x of l) if ((n -= x[0]) < 0) return x[1].split(' ')[sans.length]; return null; }
/** Is this position still in any opening line we know? */
export const inBook = sans => sans.length < 13 && Object.values(BOOK).some(b => [...b.w, ...b.b].some(x => (x[1] + ' ').startsWith(sans.join(' ') + ' ')));
