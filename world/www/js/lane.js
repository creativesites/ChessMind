import * as THREE from 'three';
import { Board } from './board.js';
import { Flat } from './flat.js';
import { MAT, Builder, Sound, tween, ease, clamp, wait } from './kit.js';
import { platforms, LAKE } from './world.js';
import { OPERA, COL } from './data.js';
import { ask, bold, keep } from './match.js';
import * as T from './teach.js';
import { app } from './app.js';
const C = self.Chess, $ = s => document.querySelector(s), lite = m => ({ from: m.from, to: m.to, promo: m.promo });

/** Memory Lane: a finished game as a walkable path. Stone height is the advantage; the raft replays each move.
 *  It is also the guided review: Next goes to the next key moment (or every move), the coach says what happened and why, and at
 *  your own mistakes it asks before it tells. */
export class Lane {
  constructor(X) {
    this.X = X; this.g = new THREE.Group(); X.scene.add(this.g); this.stones = []; this.ply = -1; this.mode = 'key';
    this.flat = new Flat($('#lB'), { can: s => !!this.quiz && !this.busy && this.pos.b[s] * this.pos.turn > 0, choose: s => this.pick(s), drop: (a, b) => { const m = this.pos.moves().find(m => m.from === a && m.to === b); if (!m || !this.quiz) return false; this.guess(m); return true; } });
    this.board = new Board(X.scene, LAKE.x, .74, LAKE.z, { cell: 1.22, rival: '#6d55d6', theme: X.S.theme, flat: this.flat });
    $('#lP').onclick = () => this.step(-1); $('#lX').onclick = () => this.step(1); $('#lO').onclick = () => { Sound.tap(); this.leave(); }; $('#lS').onclick = e => { const v = e.target.closest('[data-v]')?.dataset.v; if (!v) return; this.mode = v; Sound.tap(); this.switch(); };
  }
  switch() { for (const b of $('#lS').children) b.setAttribute('aria-pressed', b.dataset.v === this.mode); }
  async load(last) {
    const id = this.id = {}; this.info = last ? { title: `You against ${last.who}`, side: last.side, who: last.who } : { title: 'Morphy’s Opera Game, Paris 1858', side: 1, opera: true }; this.you = last ? last.side : 0; this.game = last?.game; this.sans = last?.sans || OPERA; this.g.clear(); for (const s of this.stones) platforms.splice(platforms.indexOf(s.pf), 1); this.stones = []; this.ply = -1; this.st = null; this.want = null; this.quiz = null; this.told = new Set(); this.notes = {}; this.done = false; this.board.g.rotation.y = this.info.side < 0 ? Math.PI : 0; this.board.set(new C.Game(), false, this.info.side); this.switch();
    // every position once, so any move can be shown and explained without replaying the game
    const g = new C.Game(); this.fens = [g.fen()]; this.ms = []; for (const s of this.sans) { const m = g.find(s); if (!m) break; this.ms.push(m); g.play(m); this.fens.push(g.fen()); } this.sans = this.sans.slice(0, this.ms.length);
    const w = await ask('walk', { sans: this.sans, game: last?.game }); if (id !== this.id || !w) return; this.scores = w.s; this.bad = w.bad; this.plan(); const n = this.sans.length, k = Math.ceil(n / 44), cnt = Math.ceil(n / k), R = 15; this.k = k;
    for (let i = 0; i < cnt; i++) {
      const ply = Math.min(n - 1, i * k + k - 1), a = Math.PI / 2 + (i + .5) / cnt * Math.PI, x = LAKE.x + Math.cos(a) * R, z = LAKE.z + Math.sin(a) * R, adv = this.scores[ply] * this.info.side, h = 1.35 + clamp(adv / 500, -1, 1) * (adv > 0 ? 1.7 : .85), v = this.verdict(ply), white = ply % 2 === 0, rad = Math.min(.98, Math.PI * R / cnt * .56);
      const b = new Builder().cyl(rad, rad * .82, h + 3, v.col || (white ? '#fff6e2' : '#7a68b8'), 0, (h - 3) / 2, 0, 24).torus(rad * .93, .06, v.bad ? '#ffd9d4' : '#ffc233', 0, h, 0), m = b.mesh(MAT.shiny); m.position.set(x, -5, z); this.g.add(m); tween(.5, q => m.position.y = -5 * (1 - q), ease.back, i * .03); const pf = { x, z, r: rad + .12, top: h }; platforms.push(pf); this.stones.push({ x, z, h, ply, pf, m });
    }
  }
  side(p) { return p % 2 ? -1 : 1; }
  mine(p) { return this.you === this.side(p); }
  verdict(p) { const L = this.bad[p], v = L && T.grade(L), s = i => i < 0 ? 0 : this.scores[i] ?? 0; if (this.sans[p]?.includes('#')) return { t: 'Checkmate', col: '#ffc233', k: 'top' }; if (v?.k === 'bad') return { t: v.t, col: v.t === 'Mistake' ? '#ff9a7d' : '#ff5a4d', bad: 1, k: 'bad' }; if (v?.k === 'slip') return { t: v.t, k: 'slip' }; return p > 1 && this.bad[p - 1] && T.grade(this.bad[p - 1]).k === 'bad' && s(p) * this.side(p) > 60 ? { t: 'Made it count', col: '#1fd6a0', k: 'top' } : { t: 'Fine', k: 'ok' }; }
  /** The stops: every real mistake by either side, and the start of each part of the game. */
  plan() {
    const n = this.ms.length, at = p => new C.Game(this.fens[p]), ph = this.ms.map((_, p) => T.phase(at(p), p)); this.stops = new Map(); this.ms.forEach((_, p) => { if (this.verdict(p).k === 'bad') this.stops.set(p, {}); });
    const put = (p, text) => { let q = [...this.stops.keys()].sort((a, b) => a - b).find(x => x >= p && x <= p + 3 && !this.stops.get(x).lead); q ??= p; this.stops.set(q, { lead: text }); }, name = T.opening(this.sans), mid = ph.indexOf('middlegame'), end = ph.indexOf('endgame'), first = Math.min(...[mid, end, n].filter(x => x > 0));
    put(Math.min(first, n) - 1, name ? `<b>The opening:</b> ${this.you ? 'you played the ' : 'the '}${name}. ` : '<b>The opening:</b> get your pieces out, take a share of the centre and castle. '); if (mid > 0) put(mid, '<b>The middlegame:</b> from here a plan matters more than single moves. '); if (end > 0) { const e = T.ending(at(end)); put(end, `<b>The endgame:</b> this is ${e[0]}. ${e[1]} `); }
    if (!this.stops.has(n - 1)) this.stops.set(n - 1, {}); this.order = [...this.stops.keys()].sort((a, b) => a - b);
    if (this.you) { const own = this.order.filter(p => this.bad[p] && this.mine(p)).sort((a, b) => T.grade(this.bad[b]).d - T.grade(this.bad[a]).d); this.worst = own[0]; } else this.worst = undefined;
  }
  note(p) { const g = new C.Game(this.fens[p]), no = (p >> 1) + 1, L = this.bad[p] || this.notes[p]; const e = T.explain(g, this.ms[p], L, this.you, this.ms[p - 1], no, !this.bad[p] && !L); e.no = no; e.fen = this.fens[p]; e.skill = T.skillOf(e.why, g, no); return e; }
  // ---- the board on the raft ----
  put(p) { this.pos = new C.Game(this.fens[p + 1]); this.board.showBeams([]); this.board.set(this.pos); const m = this.ms[p]; if (m) this.board.mark([[m.from, '#ffd873'], [m.to, '#ffc233']]); this.ply = p; }
  one(p) { const g = new C.Game(this.fens[p]), m = this.ms[p]; this.board.showBeams([]); this.flat.badge(); this.board.mark([[m.from, '#ffd873'], [m.to, '#ffc233']]); this.board.move(g, m, (v, hit) => hit && this.X.puffs.emit(14, v.x, v.y, v.z, { col: ['#ffffff', '#ffe08a'], speed: 4, up: 3 }), true); this.pos = new C.Game(this.fens[p + 1]); this.ply = p; }
  /** Plays on from where the board is; skipped moves go by quickly. */
  async run(p) { const id = this.go = {}; if (!this.board.men.size || p < this.ply || p - this.ply > 24) { this.put(p); return true; } while (this.ply < p) { this.one(this.ply + 1); if (this.ply < p) await wait(.24); if (id !== this.go) return false; } return true; }
  async show(p) {
    if (!this.scores) return; this.quiz = null; this.at = p; const L = this.bad[p], quiz = L && this.mine(p) && !this.told.has(p) && T.grade(L).k === 'bad'; $('#lane').classList.remove('quiz'); $('#lA').replaceChildren(); $('#lG').replaceChildren(); this.head(p, quiz);
    if (!await this.run(quiz ? p - 1 : p) || this.at !== p) return; quiz ? this.asking(p) : this.telling(p);
  }
  head(p, quiz) { const v = this.verdict(p), s = quiz ? (p ? this.scores[p - 1] : 0) : this.scores[p], who = !this.you ? (s > 0 ? 'White is' : 'Black is') : s * this.you > 0 ? 'You’re' : `${this.info.who} is`, a = Math.abs(s); $('#lM').textContent = `${(p >> 1) + 1}${p % 2 ? '…' : '.'} ${quiz ? 'Your move' : this.sans[p]}`; const e = $('#lV'); e.textContent = quiz ? 'Think again' : v.t; e.className = quiz ? 'top' : v.k; $('#lE').textContent = a > 1400 ? `${who} winning by force` : a > 300 ? `${who} winning` : a > 80 ? `${who} a little better` : 'Level'; $('#lT').innerHTML = quiz ? '' : '…'; $('#lX').textContent = p === this.ms.length - 1 && !quiz ? (this.you ? 'Finish' : 'Done') : 'Next'; }
  btns(list) { $('#lA').replaceChildren(...list.filter(Boolean).map(([t, f, k]) => { const b = document.createElement('button'); b.textContent = t; b.className = k ? 'q' : 'b sm'; b.onclick = () => { Sound.tap(); f(b); }; return b; })); }
  /** Your own mistake: you get the position back before anyone tells you anything. */
  asking(p) {
    const s = this.stops.get(p), who = this.info.who, was = (p ? this.scores[p - 1] : 0) * this.you; this.quiz = { p, tries: 0 }; $('#lane').classList.add('quiz'); this.flat.badge();
    $('#lT').innerHTML = `${s?.lead || ''}You played <b>${this.sans[p]}</b> here, and it ${was > 80 ? `let ${who} back in` : 'made things harder'}. What would you play instead? <b>Try it on the board.</b>`;
    this.btns([['Hint', b => { const m = this.bad[p].best.m; this.quiz && (this.quiz.tries++, this.board.mark([[m.from, COL.coach]]), this.board.nudge(m.from, .4)); b.remove(); }], ['Show me', () => this.reveal(p), 1]]);
  }
  pick(s) { const g = this.pos, m = this.sel != null && g.moves().find(m => m.from === this.sel && m.to === s); if (m) return this.guess(m); this.sel = s != null && g.b[s] * g.turn > 0 && s !== this.sel ? s : null; this.board.select(this.sel); this.board.showMoves(this.sel === null ? [] : g.moves().filter(m => m.from === this.sel)); }
  async guess(m) {
    const p = this.quiz.p, L = this.bad[p], g = this.pos, san = g.san(m), id = this.id; this.sel = null; this.board.select(null); this.board.showMoves([]); this.busy = true; this.board.lift(m.from, m.to); const k = C.same(m, L.best.m) ? { ...L, is: true } : await ask('look', { fen: g.fen(), move: lite(m), ms: 420 }); this.busy = false; if (id !== this.id || this.at !== p || !this.quiz) return; const v = k && T.grade(k), e = k && T.explain(g, m, k, this.you, this.ms[p - 1], (p >> 1) + 1);
    if (k && (k.is || v.d < 6)) { this.board.drop(); this.board.showBeams([]); Sound.good(); this.told.add(p); this.solved = (this.solved || 0) + (this.quiz.tries ? 0 : 1); this.quiz = null; $('#lane').classList.remove('quiz'); await this.board.move(g, m, null, true); this.flat.badge(m.to, 'top'); this.X.coins(3); const n = this.note(p); $('#lV').textContent = 'Found it'; $('#lT').innerHTML = `${bold(e.text, e.moves)} In the game, ${bold(n.text, n.moves)}`; this.gap = true; this.btns([['What I played', () => this.show(p)]]); this.more(p, n); return; }
    this.quiz.tries++; Sound.lose(); await wait(.35); this.board.drop(); this.board.hop(this.board.men.get(m.from), this.board.at(m.from), .24, .2); $('#lT').innerHTML = C.same(m, this.ms[p]) ? `That’s what you played. ${bold(this.note(p).text, this.note(p).moves)} What else is there?` : `${bold(e?.text || `${san} isn’t it.`, e?.moves || [san])} Try another move.`;
  }
  reveal(p) { this.told.add(p); this.show(p); }
  async telling(p) {
    const s = this.stops.get(p), v = this.verdict(p), id = this.id, m = this.ms[p], from = this.bad[p]; if (!from && !this.notes[p]) { this.notes[p] = await ask('look', { fen: this.fens[p], move: lite(m), ms: 260 }); if (id !== this.id || this.at !== p) return; }
    const n = this.note(p), weak = v.k === 'bad' || v.k === 'slip'; if (!from && (n.v.k === 'slip' || n.v.k === 'bad')) { n.text = `${n.san} is playable. ${n.best ? `${n.bs} was a touch more accurate.` : ''}`; } this.flat.badge(m.to, v.k); if (weak && n.best) this.board.showBeams([]);
    $('#lT').innerHTML = `${s?.lead || ''}${bold(n.text, n.moves)}${weak && n.better ? ` Better was ${bold(n.better, n.moves)}.` : ''}${weak && this.mine(p) ? ` <span class="g">${n.habit}</span>` : ''}`; this.btns([weak && n.best && ['See the better move', b => { b.remove(); this.put(p - 1); this.board.showBeams([{ from: n.best.from, to: n.best.to, col: COL.coach }, { from: m.from, to: m.to, col: COL.danger }]); this.gap = true; }]]); this.more(p, n);
  }
  more(p, n) { this.X.more($('#lG'), $('#lA'), () => ({ fen: this.fens[p], side: this.you || this.side(p), level: this.X.S.voice, facts: [`${n.san} was played by ${this.you ? (this.mine(p) ? 'the player' : 'the opponent') : this.side(p) > 0 ? 'White' : 'Black'} and is rated: ${this.verdict(p).t}.`, ...n.all.map(r => `${n.san} ${r.text}.`), n.better && `Better was ${n.better}.`].filter(Boolean), moves: n.moves, q: `Explain what ${n.san} did in this game, and what the player can learn from it.` })); }
  // ---- moving along the path ----
  step(d) { if (!this.stones.length || this.X.player.hopping) return; const n = this.ms.length, from = this.at ?? -1; if (d > 0 && this.quiz) return this.reveal(this.quiz.p); if (d > 0 && from === n - 1) return this.finish(); const p = this.mode === 'all' ? clamp(from + d, 0, n - 1) : d > 0 ? this.order.find(x => x > from) ?? n - 1 : [...this.order].reverse().find(x => x < from) ?? 0; this.to(p); }
  to(p) {
    const s = this.stones.find(s => s.ply >= p), pl = this.X.player; if (!s) return; if (this.gap) { this.gap = false; this.put(this.ply); } if (s === this.st) { this.show(p); return; } this.want = p; pl.hopping = pl.busy = true; const a = pl.p.clone(), L = Math.hypot(s.x - a.x, s.z - a.z), T1 = clamp(L * .07, .32, .75); pl.yaw = Math.atan2(s.x - a.x, s.z - a.z); Sound.hop(); tween(T1, k => { pl.p.set(a.x + (s.x - a.x) * k, a.y + (s.h - a.y) * k + Math.sin(k * Math.PI) * (1.1 + L * .1), a.z + (s.z - a.z) * k); }, ease.lin).then(() => { pl.busy = pl.hopping = false; pl.v.set(0, 0, 0); pl.pawn.squash(); });
  }
  /** One lesson, one position to practise, and what the coach will watch for next. */
  finish() {
    const X = this.X, p = this.worst; this.quiz = null; if (!this.you) { X.coach('That’s Morphy’s masterpiece. Finish a game of your own and it takes this one’s place on the lake.', [], 8); return; } if (this.done) return; this.done = true; const n = p !== undefined && this.note(p), added = n && keep(X.S, n, this.you); X.save(); X.refresh();
    const own = this.order.filter(q => this.bad[q] && this.mine(q)), req = () => ({ kind: 'reflect', side: this.you, level: X.S.voice, facts: [this.solved ? `In the review the player found the better move on their own ${this.solved} time(s).` : null, ...own.slice(0, 6).map(q => { const e = this.note(q); return `Move ${e.no}: ${e.text} ${e.better ? `Better was ${e.better}.` : ''}`; }), own.length ? null : 'The player made no big mistakes.'].filter(Boolean), moves: own.flatMap(q => this.note(q).moves), q: 'Write the reflection.' });
    X.coach(n ? `<b>One thing to take away.</b> Move ${n.no}, ${bold(n.text, n.moves)}${n.better ? ` Better was ${bold(n.better, n.moves)}.` : ''} <span class="g">${n.habit}</span> ${added ? 'I saved the position for you, and next game I’ll watch for this.' : 'Next game I’ll watch for this.'}` : 'No big mistakes in this one. Keep the same routine: their threats first, then your checks and captures.', [n && ['Practise it now', () => X.practise(n.fen)], app.on && this.game && ['Full report', () => app.send('go', { to: 'review', game: this.game }), 1], ['Done', () => this.leave(), 1]], 0, req);
  }
  leave() { this.quiz = null; this.X.player.fly(0, 37); }
  update(t, pl) {
    const near = Math.hypot(pl.p.x - LAKE.x, pl.p.z - LAKE.z) < 125; this.board.g.visible = near; if (near) this.board.update(this.t1 ? Math.min(.05, t - this.t1) : 0, t); this.t1 = t; let on = null;
    if (pl.on) for (const s of this.stones) if (s.pf === pl.on) { on = s; if (s !== this.st) { this.st = s; const w = this.want, i = this.stones.indexOf(s), lo = i ? this.stones[i - 1].ply : -1; this.want = null; this.show(w !== null && w > lo && w <= s.ply ? w : s.ply); s.m.position.y = -.14; tween(.3, k => s.m.position.y = -.14 * (1 - k), ease.back); } }
    if (on) this.t0 = t; const show = on || (this.t0 && t - this.t0 < .9 && pl.p.y > .3) || pl.hopping; if (!!show !== this.vis) { this.vis = !!show; $('#lane').hidden = !show; if (!show) { this.st = null; this.quiz = null; } } return !!show;
  }
}
