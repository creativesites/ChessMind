import * as THREE from 'three';
import { Board } from './board.js';
import { Flat, taken } from './flat.js';
import { tween, ease, wait, Sound, clamp } from './kit.js';
import { OPP, DRILLS, PLACES, COL } from './data.js';
import { npcs, SCELL } from './world.js';

const C = self.Chess, NAMES = ['', 'pawn', 'knight', 'bishop', 'rook', 'queen', 'king'], $ = s => document.querySelector(s);
// The search runs in a worker; if one can't start, on the page.
let worker = null, seq = 0; const waiting = new Map();
const giveUp = () => { worker = null; for (const [, w] of waiting) w.res(C.run[w.d.op](w.d)); waiting.clear(); };
try { worker = new Worker('js/chess.js'); worker.onmessage = e => { const w = waiting.get(e.data.id); waiting.delete(e.data.id); w?.res(e.data.r ?? C.run[w.d.op](w.d)); }; worker.onerror = giveUp; } catch { worker = null; }
export const ask = (op, d) => new Promise(res => { d = { ...d, op }; if (!worker) return setTimeout(() => res(C.run[op](d)), 20); const id = ++seq; waiting.set(id, { d, res }); worker.postMessage({ id, ...d }); setTimeout(() => { if (waiting.has(id)) { waiting.delete(id); res(C.run[op]({ ...d, ms: 80 })); } }, 9000); });

const plural = (n, w) => `${n} ${w}${n === 1 ? '' : 's'}`;
const list = a => a.length < 2 ? a.join('') : a.slice(0, -1).join(', ') + ' and ' + a[a.length - 1];
const TALK = { take: { ada: 'Into the vault.', elena: 'As planned.', tomasz: 'Loose! Mine!', marco: 'Ha! More!', iris: 'Ooh, shiny.' }, lost: { ada: 'The wall has a crack.', elena: 'Hm. I allowed for that.', tomasz: 'Hey! That was a good one.', marco: 'It was in my way.', iris: 'Take it. I have ideas.' }, check: { ada: 'Check. Politely.', elena: 'Check.', tomasz: 'Check! And what else?', marco: 'CHECK!', iris: 'Check, from over here.' } };

export class Match {
  constructor(X) {
    this.X = X; this.on = false; const mine = s => this.game.b[s] * this.me > 0;
    this.flat = new Flat($('#fB'), { can: s => this.on && !this.busy && !this.over && this.step !== 'scan' && this.game.turn === this.me && mine(s), choose: s => this.choose(this.game?.b[s] ? s : null, s), drop: (a, b) => this.drop(a, b) });
  }
  /** Names, captured pieces, clocks and whose turn it is, on the strips above and below the 2D board. */
  strips() {
    if (!this.on) return; const g = this.game, f = s => { s = Math.max(0, Math.ceil(s)); return `${s / 60 | 0}:${String(s % 60).padStart(2, '0')}`; }, mine = g.turn === this.me && !this.over;
    for (const [id, side, name] of [['#sO', -this.me, this.drill ? 'Think it through' : this.cfg.rival || this.o.name], ['#sM', this.me, 'You']]) { const e = $(id); e.classList.toggle('go', !this.over && g.turn === side); e.querySelector('b').textContent = name; e.querySelector('small').textContent = this.drill ? (side === this.me ? '' : this.drill.name) : side === this.me ? this.X.S.rating : this.cfg.rival ? 1195 : this.o.rating; e.querySelector('span').innerHTML = this.drill ? '' : taken(g, side); const c = e.querySelector('time'); c.hidden = !this.clock; if (this.clock) c.textContent = f(this.clock[side === this.me ? 0 : 1]); }
    $('#sO').classList.toggle('think', !mine && !this.over && !this.drill);
  }
  /** cfg: {id, mode:'coached'|'rated'|'online', side:1|-1, rival?} or {drill:n} */
  async start(cfg) {
    const X = this.X; this.cfg = cfg; this.on = true; this.over = false; this.busy = true; this.sans = []; this.past = []; this.hintStep = 0; this.pass = new Set(); this.token = {}; const tk = this.token;
    this.drill = cfg.drill !== undefined ? DRILLS[cfg.drill] : null; this.o = this.drill ? null : OPP.find(o => o.id === cfg.id); this.me = cfg.side || 1; this.game = new C.Game(this.drill?.fen); this.coached = cfg.mode === 'coached' || !!this.drill;
    const at = this.drill ? PLACES[1] : this.o, base = this.drill ? at.h : at.h + .45; X.idle(this.drill ? 'grove' : this.o.id, false);
    this.board = new Board(X.scene, at.x, base, at.z, { cell: SCELL, rival: this.o?.col || '#4b3a86', theme: X.S.theme, flat: this.flat }); this.board.g.rotation.y = this.me < 0 ? Math.PI : 0; this.board.g.updateMatrixWorld(true);
    document.body.classList.add('inmatch'); document.body.classList.remove('free'); $('#match').hidden = false; $('#mO').style.setProperty('--acc', this.o?.col || COL.coach); $('#mO b').textContent = cfg.rival || this.o?.name || 'Think it through'; $('#mO span').textContent = this.drill ? this.drill.name : cfg.rival ? '1195, sample rival' : this.o.rating + (this.coached ? ', coached' : ', rated'); $('#log').textContent = '';
    $('#tH').hidden = $('#tB').hidden = !this.coached; $('#tools').classList.toggle('bare', !this.coached); $('#tools').hidden = !!this.drill; $('#sO').style.setProperty('--acc', this.o?.col || COL.coach); X.layout();
    this.clock = cfg.mode === 'online' ? [cfg.mins * 60, cfg.mins * 60] : null; $('#mC').hidden = !this.clock; this.tick(); this.strips();
    X.hush(); X.player.v.set(0, 0, 0); if (X.player.ride) X.player.mount(false); X.player.busy = true; const p0 = X.player.p.clone(), p1 = new THREE.Vector3(at.x, base, at.z + 7.4); X.player.yaw = Math.PI; tween(.7, k => { X.player.p.lerpVectors(p0, p1, k); X.player.p.y += Math.sin(k * Math.PI) * 2; }, ease.io).then(() => X.player.pawn.squash());
    X.cam.match(this.board, () => this.X.talking());
    if (this.o) { npcs[this.o.id].hop = 1; X.say(npcs[this.o.id].g, cfg.rival ? 'Sitting in for your rival. Good luck!' : this.o.hi, 3.4, 4.6); }
    this.board.set(this.game, true, this.me); await wait(X.flat() ? .75 : 1.7); if (tk !== this.token) return; this.busy = false;
    if (this.drill) return this.scan(); if (this.coached && X.once('trem')) X.coach('Tap a piece, then a square. If a piece of yours starts to <b>shiver</b>, it can be taken for free.', [['Got it', () => this.turn()]]); else this.turn();
  }
  scan() { const d = this.drill; this.need = new Set(d.find); this.step = 'scan'; this.X.coach(`<b>Scan.</b> ${d.scan}`, []); }
  turn() {
    if (this.over) return; const st = this.game.status(); if (st) return this.end(st); this.tick(); this.strips();
    if (this.game.turn === this.me) { this.busy = false; this.hintStep = 0; this.board.scared = new Set(this.coached ? this.game.loose(this.me) : []); } else { this.board.scared = new Set(); this.reply(); }
  }
  async reply() {
    this.busy = true; const tk = this.token, g = this.game, fen = g.fen(), slip = { ada: 62, elena: 56, tomasz: 50, marco: 46, iris: 40 }[this.o.id]; const t0 = performance.now();
    const m = await ask('pick', { fen, style: this.o.id, ms: 420, slip }); await wait(Math.max(0, .6 - (performance.now() - t0) / 1000)); if (tk !== this.token || this.over) return;
    await this.play(g.moves().find(x => C.same(x, m)) || g.moves()[0]); if (tk === this.token) this.turn();
  }
  async play(m) {
    const g = this.game, mine = g.turn === this.me, san = g.san(m), o = this.o; this.board.select(null); this.board.showMoves([]); this.board.showBeams([]); this.board.scared = new Set(); this.past.push(m);
    const go = this.board.move(g, m, (p, hit) => this.X.puffs.emit(hit ? 22 : 7, p.x, p.y, p.z, { col: hit === 'promo' ? ['#ffc233', '#ffffff'] : hit ? ['#ffffff', o?.col || '#ffc233', '#ffe08a'] : '#fff6e2', speed: hit ? 5 : 1.6, up: hit ? 4 : .5, size: hit ? .7 : .4, grav: hit ? -8 : 0 }));
    g.play(m); this.sans.push(san); this.strips(); this.board.mark([[m.from, '#ffd873'], [m.to, '#ffc233']]); const li = document.createElement('span'); li.textContent = (this.sans.length % 2 ? Math.ceil(this.sans.length / 2) + '. ' : '') + san; $('#log').append(li); $('#log').scrollTop = 1e6;
    await go; if (this.clock) this.tick(); if (!o) return; const n = npcs[o.id];
    if (san.includes('+')) { Sound.check(); this.X.shake(.25); const k = this.board.men.get(g.kings[g.turn]); if (k) { this.board.nudge(g.kings[g.turn], .4); this.board.mark([[m.from, '#ffd873'], [m.to, '#ffc233'], [g.kings[g.turn], COL.danger]]); } if (!mine) this.X.say(n.g, TALK.check[o.id], 1.8, 4.6); }
    else if (m.cap && Math.abs(m.cap) > 1) { n.hop = 1; n.mad = mine ? 1 : 0; this.X.say(n.g, TALK[mine ? 'lost' : 'take'][o.id], 1.9, 4.6); if (Math.abs(m.cap) > 2) this.X.shake(.16); }
  }
  /** Pointer released on the board. */
  tap(ray) { if (this.on) { const { man, sq } = this.board.pick(ray); this.choose(man, sq); } }
  /** A piece let go over a square on the 2D board. False means it goes back. */
  drop(from, to) { if (this.busy || this.over || this.game.turn !== this.me) return false; const mv = this.game.moves().filter(m => m.from === from && m.to === to); if (!mv.length) return false; mv.length > 1 ? this.promote(mv) : this.attempt(mv[0]); return true; }
  /** `man` is the square of the piece under the pointer and `sq` the square itself; on the 3D board they can differ. */
  choose(man, sq) {
    if (!this.on || this.busy || this.over) return; const g = this.game; let s = sq;
    if (this.step === 'scan' && this.drill) { s = [man, sq].find(x => x !== null && this.need.has(C.name(x))) ?? man ?? sq; if (s === null) return; const n = C.name(s); if (this.need.has(n)) { this.need.delete(n); Sound.coin(this.drill.find.length - this.need.size); this.board.mark([...this.board.marks, [s, COL.coach]]); this.board.nudge(s, .4); if (!this.need.size) { this.step = 'go'; this.X.coach(`${this.drill.got} <b>Commit.</b> ${this.drill.go}`, []); } } else { this.board.nudge(s, .15); Sound.tap(); } return; }
    if (g.turn !== this.me) return; const legal = this.sel != null ? g.moves().filter(m => m.from === this.sel) : [], hit = legal.filter(m => m.to === sq), hit2 = legal.filter(m => m.to === man), mv = man !== null && hit2.length ? hit2 : hit;
    if (mv.length) return mv.length > 1 ? this.promote(mv) : this.attempt(mv[0]);
    s = man !== null && g.b[man] * this.me > 0 ? man : sq !== null && g.b[sq] * this.me > 0 ? sq : null; if (s === this.sel) s = null; this.sel = s; this.board.showBeams([]); this.board.select(s); if (s !== null) Sound.tap(); this.board.showMoves(s === null ? [] : g.moves().filter(m => m.from === s));
  }
  promote(ms) {
    if (this.X.flat()) { const { from, to } = ms[0], man = this.board.men.get(from); this.busy = true; this.board.lift(from, to); return this.flat.promo(this.me, to, t => this.attempt(ms.find(m => m.promo === t)), () => { this.board.drop(); this.board.hop(man, this.board.at(from), .2, 0); this.busy = false; this.sel = null; this.board.select(null); this.board.showMoves([]); }); }
    this.X.sheet('Pick a new life', ['Queen', 'Rook', 'Bishop', 'Knight'].map((n, i) => [n, () => this.attempt(ms.find(m => m.promo === 5 - i))])); }
  async attempt(m) {
    const X = this.X, g = this.game, tk = this.token; this.sel = null; this.busy = true; this.board.showMoves([]);
    if (this.drill) return this.commit(m); const key = g.keys.length + '-' + m.from + '-' + m.to;
    if (this.coached && !this.pass.has(key)) {
      const man = this.board.men.get(m.from); this.board.lift(m.from, m.to);
      const j = await ask('judge', { fen: g.fen(), move: { from: m.from, to: m.to, promo: m.promo }, ms: 420 }); if (tk !== this.token) return;
      const bad = j && j.loss >= 160 && (j.score < 350 || j.mate) && j.score + j.loss > -500;
      if (bad) { this.board.select(null); Sound.hold(); return this.hold(m, j, key, man); }
    }
    await this.play(m); if (tk === this.token) this.turn();
  }
  /** The held move: the piece hangs in the air until you decide. */
  hold(m, j, key, man, shown = false) {
    const X = this.X, g = this.game, us = this.me, opp = us > 0 ? 'Black' : 'White', lvl = X.S.voice, san = g.san(m), betterM = g.moves().find(x => C.same(x, j.best)), better = betterM && g.san(betterM);
    g.make(m); const r = g.moves().find(x => C.same(x, j.reply)), rs = r && g.san(r); let text, beams = [], v = -1; const nm = s => NAMES[Math.abs(g.b[s])] + ' ' + C.name(s);
    if (r && r.cap && !j.mate) { v = r.to; const A = g.attackers(v, -us), D = g.attackers(v, us), what = NAMES[Math.abs(g.b[v])]; beams = [...A.map(s => ({ from: s, to: v, col: COL.danger })), ...D.map(s => ({ from: s, to: v, col: COL.coach }))];
      text = lvl === 0 ? `Take another look at <b>${C.name(v)}</b> before you let go.` : lvl === 1 && !shown ? `Before you let go: how many <span class="d">${opp} pieces attack ${C.name(v)}</span>, and how many of yours <span class="g">defend it</span>?` : lvl === 1 ? `<span class="d">${plural(A.length, 'attacker')}</span> (${list(A.map(nm))}) and <span class="g">${plural(D.length, 'defender')}</span>. Your ${what} is in trouble there.` : `<b>${san}</b> costs you the ${what}: <span class="d">${list(A.map(nm))}</span> ${A.length > 1 ? 'attack' : 'attacks'} ${C.name(v)}.${better ? ` Stronger is <b>${better}</b>.` : ''}`;
    } else { if (r) beams = [{ from: r.from, to: r.to, col: COL.danger }]; const cost = j.mate ? `lets ${opp} force mate` : `gives away about ${plural(Math.max(1, Math.round(j.loss / 100)), 'pawn')}`; text = lvl === 0 ? `Take another look before you let go. What can ${opp} do next?` : lvl === 1 && !shown ? `Before you let go: what is ${opp}’s best answer to this?` : `<b>${san}</b> ${cost}${rs ? ` after <b>${rs}</b>` : ''}.${lvl === 2 && better ? ` Stronger is <b>${better}</b>.` : ''}`; }
    g.undo(); if (shown || lvl === 2) this.board.showBeams(beams);
    const drop = () => { this.board.showBeams([]); X.hush(); };
    X.orbTo(this.board.world(m.to, 1.9).add(new THREE.Vector3(1.7, 0, 0))); X.coach(text, [['Reconsider', () => { drop(); this.board.drop(); this.board.hop(man, this.board.at(m.from), .35, .5).then(() => { this.busy = false; this.turn(); }); this.saves = (this.saves || 0) + 1; }], lvl === 1 && !shown && ['Show me', () => this.hold(m, j, key, man, true), 1], ['Play anyway', async () => { const tk = this.token; drop(); this.pass.add(key); await this.play(m); if (tk === this.token) this.turn(); }, 2]]);
  }
  async commit(m) {
    const X = this.X, tk = this.token, g = this.game, j = await ask('judge', { fen: g.fen(), move: { from: m.from, to: m.to, promo: m.promo }, ms: 600 }); if (tk !== this.token) return;
    if (j && j.loss <= this.drill.max) { await this.play(m); Sound.good(); const p = this.board.world(m.to, 1); X.puffs.emit(50, p.x, p.y, p.z, { col: ['#1fd6a0', '#ffc233', '#ffffff'], speed: 6, up: 7, life: 1.3, grav: -7 }); const n = this.cfg.drill, sk = this.drill.skill, first = !X.S.drills.includes(n); if (first) { X.S.drills.push(n); X.S.grow[sk] = (X.S.grow[sk] || 0) + 4; X.coins(15); } X.save(); this.over = true;
      const next = DRILLS.findIndex((_, i) => !X.S.drills.includes(i)); X.coach(`<b>${this.sans[0]}</b> holds up.${first ? ` Your <b>${X.skills[sk].k}</b> tree just grew.` : ''}`, [next >= 0 ? ['Next position', () => { this.close(true); this.start({ drill: next }); }] : null, ['Back to the grove', () => { this.close(); X.growTree(sk); }, next >= 0 ? 1 : 0]]);
    } else { g.make(m); const r = j && g.moves().find(x => C.same(x, j.reply)), rs = r && g.san(r); g.undo(); this.board.select(null); const s = this.board.men.get(m.from); this.board.lift(m.from, m.to); wait(.3).then(() => { if (tk !== this.token) return; this.board.drop(); this.board.hop(s, this.board.at(m.from), .24, .2); }); Sound.lose(); X.coach(`<b>Check.</b> ${rs ? `After <b>${g.san(m)}</b>, ${rs} hurts.` : 'There’s something stronger.'} Try another move.`, []); this.busy = false; }
  }
  async hint() { if (this.busy || this.over || this.game.turn !== this.me) return; this.busy = true; const tk = this.token, j = await ask('rank', { fen: this.game.fen(), ms: 450 }); if (tk !== this.token) return; this.busy = false; const m = j?.[0]?.m; if (!m) return; if (!this.hintStep) { this.hintStep = 1; this.board.mark([[m.from, COL.coach]]); this.board.nudge(m.from, .4); this.X.toast('This piece has the best idea. Tap Hint again to see it.'); } else { this.board.mark([[m.from, COL.coach], [m.to, COL.coach]]); this.board.showBeams([{ from: m.from, to: m.to, col: COL.coach }]); } Sound.coin(); }
  back() { if (this.busy || this.over) return; const n = this.game.turn === this.me ? 2 : 1; if (this.past.length < n) return; for (let i = 0; i < n; i++) { this.game.back(); this.past.pop(); this.sans.pop(); $('#log').lastChild?.remove(); } this.sel = null; this.board.set(this.game); const p = this.past[this.past.length - 1]; if (p) this.board.mark([[p.from, '#ffd873'], [p.to, '#ffc233']]); Sound.hop2(); this.turn(); }
  tick() { if (!this.clock) return; const f = s => { s = Math.max(0, Math.ceil(s)); return `${s / 60 | 0}:${String(s % 60).padStart(2, '0')}`; }; $('#mC').textContent = `You ${f(this.clock[0])}  ·  ${f(this.clock[1])}`; }
  update(dt, t) { if (!this.on) return; this.board.update(dt, t); if (this.clock && !this.over && this.sans.length) { const i = this.game.turn === this.me ? 0 : 1; this.clock[i] -= dt; this.tk = (this.tk || 0) + dt; if (this.tk > .25) { this.tk = 0; this.tick(); this.strips(); } if (this.clock[i] <= 0) this.end('time'); } }
  async end(st, resigned) {
    if (this.over) return; this.over = true; this.busy = true; this.strips(); this.flat.promoOff(); const X = this.X, S = X.S, o = this.o, g = this.game, tk = this.token, r = resigned ? -1 : st === 'mate' || st === 'time' ? -g.turn * this.me : 0; X.hush();
    if (st === 'mate') { this.board.topple(g.turn); X.shake(.5); } r > 0 ? Sound.win() : r < 0 ? Sound.lose() : Sound.good();
    const n = npcs[o.id]; n.hop = r < 0 ? 3 : 1; n.mad = r > 0 ? 1 : 0; X.say(n.g, r > 0 ? o.win : r < 0 ? o.loss : o.draw, 5, 4.6);
    if (r > 0) for (let i = 0; i < 5; i++) tween(.1, () => {}, ease.lin, i * .28).then(() => X.puffs.emit(34, o.x + (Math.random() - .5) * 9, o.h + 5 + Math.random() * 2, o.z + (Math.random() - .5) * 6, { col: ['#ffc233', '#ff5a4d', '#1fd6a0', '#4a8dff', '#ffffff'], speed: 5, up: 4, life: 1.8, grav: -5, size: .5 }));
    let d = 0; if (this.cfg.mode === 'rated') { const e = 1 / (1 + 10 ** ((o.rating - S.rating) / 400)); d = Math.round(24 * ((r + 1) / 2 - e)); S.rating += d; }
    const firstWin = r > 0 && !this.cfg.rival && !S.beaten.includes(o.id); if (firstWin) S.beaten.push(o.id); const prize = r > 0 ? (this.coached ? 20 : 30) : 5; X.coins(prize); if (this.sans.length > 3) S.last = { sans: this.sans.slice(0, 200), who: this.cfg.rival || o.first, side: this.me, r }; X.save();
    await wait(2.6); if (tk !== this.token) return; const why = { mate: 'Checkmate', stalemate: 'Stalemate', fifty: 'Fifty quiet moves', threefold: 'Same position three times', material: 'Not enough pieces left', time: 'Out of time' }[st] || 'You resigned';
    X.result({ r, why, d, o, prize, firstWin, saves: this.saves || 0, coached: this.coached, long: this.sans.length > 3, again: () => { const c = this.cfg; this.close(true); this.start(c); }, back: () => this.close(), review: () => { this.close(); X.toLane(); } }); this.saves = 0;
  }
  close(stay) { const X = this.X; this.token = {}; this.on = false; this.over = true; this.step = null; this.sel = null; this.board.g.removeFromParent(); this.flat.promoOff(); X.idle(this.drill ? 'grove' : this.o.id, true); $('#match').hidden = true; X.hush(); if (!stay) { document.body.classList.remove('inmatch'); document.body.classList.add('free'); X.player.busy = false; X.cam.free(); X.refresh(); } }
}
