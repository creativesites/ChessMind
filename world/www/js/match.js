import * as THREE from 'three';
import { Board } from './board.js';
import { Flat, taken } from './flat.js';
import { tween, ease, wait, Sound, clamp } from './kit.js';
import { OPP, PLACES, COL } from './data.js';
import { npcs, SCELL } from './world.js';
import * as T from './teach.js';
import { app } from './app.js';
import { stockfish, uci } from './engine.js';

const C = self.Chess, NAMES = ['', 'pawn', 'knight', 'bishop', 'rook', 'queen', 'king'], $ = s => document.querySelector(s);
// The search runs in two workers, one for the game and one for the coach, so an explanation never holds up a reply. If they can't
// start, it runs on the page.
class Mind {
  constructor() { this.n = 0; this.wait = new Map(); try { this.w = new Worker('js/chess.js'); this.w.onmessage = e => { const j = this.wait.get(e.data.id); this.wait.delete(e.data.id); j?.res(e.data.r ?? C.run[j.d.op](j.d)); }; this.w.onerror = () => this.quit(); } catch { this.w = null; } }
  quit() { this.w = null; for (const j of this.wait.values()) j.res(C.run[j.d.op](j.d)); this.wait.clear(); }
  ask(d, limit) { return new Promise(res => { if (!this.w) return setTimeout(() => res(C.run[d.op](d)), 20); const id = ++this.n; this.wait.set(id, { d, res }); this.w.postMessage({ id, ...d }); setTimeout(() => { if (this.wait.delete(id)) res(C.run[d.op]({ ...d, ms: 80 })); }, limit); }); }
}
const player = new Mind(), tutor = new Mind();
const own = (op, d) => ['look', 'walk'].includes(op) ? tutor.ask({ ...d, op }, op === 'walk' ? 45000 : 15000) : player.ask({ ...d, op }, 9000);
let lost = false; /** Stockfish in the app; the page's own search in a browser, and if the engine can't run on this phone. */
export const ask = (op, d) => app.on && !lost ? stockfish.ask(op, d).catch(e => { if (/engine/i.test(e.message)) { lost = true; ask.lost?.(); } return own(op, d); }) : own(op, d);

const plural = (n, w) => `${n} ${w}${n === 1 ? '' : 's'}`;
const list = a => a.length < 2 ? a.join('') : a.slice(0, -1).join(', ') + ' and ' + a[a.length - 1];
const ENDED = { mate: 'CHECKMATE', stalemate: 'STALEMATE', fifty: 'FIFTY_MOVES', threefold: 'THREEFOLD_REPETITION', material: 'INSUFFICIENT_MATERIAL', time: 'TIMEOUT' };
const TALK = { take: { pip: 'Ooh! Mine now!', bea: 'Spotted it!', ada: 'Into the vault.', elena: 'As planned.', tomasz: 'Loose! Mine!', marco: 'Ha! More!', iris: 'Ooh, shiny.' }, lost: { pip: 'Oh. I needed that.', bea: 'Oops. Wandered off.', ada: 'The wall has a crack.', elena: 'Hm. I allowed for that.', tomasz: 'Hey! That was a good one.', marco: 'It was in my way.', iris: 'Take it. I have ideas.' }, check: { pip: 'Is that check? It is!', bea: 'Check!', ada: 'Check. Politely.', elena: 'Check.', tomasz: 'Check! And what else?', marco: 'CHECK!', iris: 'Check, from over here.' } };

/** Makes the moves in a sentence bold. The words come from teach.js, never from a player or a model. */
export const bold = (t, moves) => { for (const m of [...new Set(moves)].sort((a, b) => b.length - a.length)) t = t.replace(new RegExp(`(^|[^\\w>])(${m.replace(/[+#=]/g, '\\$&')})(?![\\w+#=])`, 'g'), '$1<b>$2</b>'); return t; };
/** Saves a mistake for practice and tells the coach what to watch next game. n: {fen, san, why, v, skill, text}. */
export function keep(S, n, me) { S.focus = { skill: n.skill, text: `${n.san} ${n.why ? n.why.text : 'gave the most away'}.` }; if (S.prac.some(p => p.fen === n.fen)) return false; S.prac.unshift({ fen: n.fen, me, san: n.san, why: n.why ? n.why.text : 'gave something away', skill: n.skill, step: 0, due: Date.now() }); S.prac.length = Math.min(S.prac.length, 12); return true; }

export class Match {
  constructor(X) {
    this.X = X; this.on = false; const mine = s => this.game.b[s] * this.me > 0;
    this.flat = new Flat($('#fB'), { can: s => this.on && !this.busy && !this.over && this.step !== 'scan' && this.game.turn === this.me && mine(s), choose: s => this.choose(this.game?.b[s] ? s : null, s), drop: (a, b) => this.drop(a, b) });
  }
  /** Names, captured pieces, clocks and whose turn it is, on the strips above and below the 2D board. */
  strips() {
    if (!this.on) return; const g = this.game, f = s => { s = Math.max(0, Math.ceil(s)); return `${s / 60 | 0}:${String(s % 60).padStart(2, '0')}`; }, mine = g.turn === this.me && !this.over;
    for (const [id, side, name] of [['#sO', -this.me, this.drill ? this.set.name : this.cfg.rival || this.o.name], ['#sM', this.me, this.drill ? `You play ${this.me > 0 ? 'White' : 'Black'}` : 'You']]) { const e = $(id); e.classList.toggle('go', !this.over && g.turn === side); e.querySelector('b').textContent = name; e.querySelector('small').textContent = this.drill ? (side === this.me ? '' : this.drill.name) : side === this.me ? this.X.S.rating : this.cfg.rival ? 1195 : this.o.rating; e.querySelector('span').innerHTML = this.drill ? '' : taken(g, side); const c = e.querySelector('time'); c.hidden = !this.clock; if (this.clock) c.textContent = f(this.clock[side === this.me ? 0 : 1]); }
    $('#sO').classList.toggle('think', !mine && !this.over && !this.drill);
  }
  /** cfg: {id, mode:'coached'|'rated'|'online', side:1|-1, rival?} or {drill:n} */
  async start(cfg) {
    const X = this.X; this.cfg = cfg; this.on = true; this.over = false; this.busy = true; this.sans = []; this.past = []; this.hintStep = 0; this.pass = new Set(); this.notes = []; this.offered = new Set(); this.saw = null; this.spoke = -99; this.owed = null; this.lesson = null; this.slips = 0; this.tally = { hints: 0, takebacks: 0, held: 0, rethought: 0, anyway: 0 }; if (cfg.resume) { const { hints, takebacks, held, rethought, anyway } = cfg.resume; this.tally = { hints, takebacks, held, rethought, anyway }; } this.gid = cfg.resume?.id || crypto.randomUUID(); const was = X.S.assist; this.tally.shown = was && was.id === this.gid ? was.shown : 0; if (was && was.id === this.gid) this.tally.takebacks = Math.max(this.tally.takebacks, was.back); this.t0 = cfg.resume?.at || Date.now(); this.note(); this.token = {}; const tk = this.token;
    this.set = cfg.set || null; this.item = cfg.item || null; this.drill = cfg.item ? this.position(cfg.item) : null; const L = cfg.lesson && T.lessons.find(l => l.id === cfg.lesson); if (L) cfg.side = L.side; this.o = this.drill ? null : OPP.find(o => o.id === cfg.id); this.me = this.drill?.me || cfg.side || 1; this.game = new C.Game(this.drill?.fen); this.coached = cfg.mode === 'coached' || !!this.drill; for (const u of cfg.resume?.moves || []) { const m = this.game.moves().find(m => uci(m) === u); if (!m) break; this.sans.push(this.game.san(m)); this.past.push(m); this.game.play(m); }
    const at = this.drill ? PLACES[1] : this.o, base = this.drill ? at.h : at.h + .45; X.idle(this.drill ? 'grove' : this.o.id, false);
    this.board = new Board(X.scene, at.x, base, at.z, { cell: SCELL, rival: this.o?.col || '#4b3a86', theme: X.S.theme, flat: this.flat }); this.board.g.rotation.y = this.me < 0 ? Math.PI : 0; this.board.g.updateMatrixWorld(true);
    document.body.classList.add('inmatch'); document.body.classList.remove('free'); $('#match').hidden = false; $('#mO').style.setProperty('--acc', this.o?.col || COL.coach); $('#mO b').textContent = cfg.rival || this.o?.name || 'Think it through'; $('#mO span').textContent = this.drill ? this.drill.name : cfg.rival ? '1195, sample rival' : this.o.rating + (this.coached ? ', coached' : ', rated'); $('#log').replaceChildren(...this.sans.map((s, i) => this.entry(s, i)));
    for (const b of ['#tH', '#tB', '#tP', '#tA']) $(b).hidden = !this.coached; $('#tools').classList.toggle('bare', !this.coached); $('#tools').hidden = !!this.drill; $('#sO').style.setProperty('--acc', this.o?.col || COL.coach); X.layout();
    this.clock = cfg.mode === 'online' ? [cfg.mins * 60, cfg.mins * 60] : null; $('#mC').hidden = !this.clock; this.tick(); this.strips();
    X.hush(); X.player.v.set(0, 0, 0); if (X.player.ride) X.player.mount(false); X.player.busy = true; const p0 = X.player.p.clone(), p1 = new THREE.Vector3(at.x, base, at.z + 7.4); X.player.yaw = Math.PI; tween(.7, k => { X.player.p.lerpVectors(p0, p1, k); X.player.p.y += Math.sin(k * Math.PI) * 2; }, ease.io).then(() => X.player.pawn.squash());
    X.cam.match(this.board, () => this.X.talking());
    if (this.o) { npcs[this.o.id].hop = 1; X.say(npcs[this.o.id].g, cfg.rival ? 'Sitting in for your rival. Good luck!' : this.o.hi, 3.4, 4.6); }
    this.board.set(this.game, true, this.me); await wait(X.flat() ? .75 : 1.7); if (tk !== this.token) return; this.busy = false; const p = this.past.at(-1); if (p) { this.board.mark([[p.from, '#ffd873'], [p.to, '#ffc233']]); return this.turn(); }
    if (this.drill) return this.begin(); if (L) this.teach(L); if (this.coached && X.once('trem')) X.coach('Tap a piece, then a square. If a piece of yours starts to <b>shiver</b>, it can be taken for free. After each move I’ll say what it did.', [['Got it', () => this.turn()]]); else { this.turn(); const f = X.S.focus; if (this.coached && !L && f && !X.talking()) X.coach(`${f.text ? `Last time: ${f.text} ` : ''}<b>This game:</b> ${T.HABITS[f.skill].toLowerCase().replace(/^./, c => c.toUpperCase())}`, [], 9); }
  }
  /** A position to work on, from the path, the daily three or one of your own games. */
  position(it) {
    const turn = new C.Game(it.fen).turn;
    if (it.type === 'card') return { card: true, fen: it.fen, me: turn };
    if (it.type === 'line') return { fen: it.fen, me: -turn, line: it.line, go: it.go, skill: it.skill };
    if (it.type === 'safe') return { fen: it.fen, me: turn, find: [it.sq], scan: 'Something of yours can be taken for free. Tap it.', got: 'Yes, nothing defends it.', go: 'Now save it. More than one move may work.', max: 140, skill: it.skill };
    const p = it.p; return { fen: p.fen, me: p.me, find: [], max: 70, skill: p.skill, go: it.no ? `Move ${it.no}. You played <b>${p.san}</b>. What would you play instead?` : `Last time you played <b>${p.san}</b>. It ${p.why}. Find something better.` };
  }
  /** Plays a list of positions, one after another. set: {name, items, on(item, clean), done(), doneText} */
  run(set) { set.i = 0; if (this.on) this.close(true); this.start({ item: set.items[0], set }); }
  advance() { const set = this.set; if (++set.i < set.items.length) { this.close(true); this.start({ item: set.items[set.i], set }); } else { this.close(); set.done(); } }
  get head() { const set = this.set; return `<small class="k">${set.name}${set.items.length > 1 ? `, ${set.i + 1} of ${set.items.length}` : ''}</small>`; }
  get onward() { const set = this.set; return set.i + 1 < set.items.length ? 'Next' : set.doneText || 'Done'; }
  /** The position is on the board: show the lesson card, or play their move and hand it over. */
  async begin() {
    const d = this.drill, tk = this.token; this.ply = 0; this.missed = false; this.tipped = 0;
    if (d.card) { this.busy = true; this.board.mark((this.item.marks || []).map(n => [C.sq(n), COL.coach])); return this.X.coach(`${this.head}${this.item.text}`, [[this.onward, () => this.advance()]]); }
    if (d.line) { this.busy = true; await wait(.35); if (tk !== this.token) return; await this.follow(); if (tk !== this.token) return; this.busy = false; this.from = this.game.fen(); return this.prompt(d.go); }
    this.from = this.game.fen(); this.scan();
  }
  /** The next move of the stored line, played for whichever side it belongs to. */
  async follow() { const u = this.drill.line[this.ply++], m = this.game.moves().find(m => uci(m) === u); if (m) await this.play(m); }
  scan() { const d = this.drill; if (!d.scan) { this.step = 'go'; return this.prompt(d.go); } this.need = new Set(d.find); this.step = 'scan'; this.X.coach(`${this.head}${d.scan}`, [['Show me', () => { this.missed = true; const s = C.sq([...this.need][0]); this.board.mark([...this.board.marks, [s, COL.coach]]); this.board.nudge(s, .4); this.scanned(s); }]]); }
  scanned(s) { const d = this.drill; this.need.delete(C.name(s)); if (!this.need.size) { this.step = 'go'; this.prompt(`${d.got} ${d.go}`); } }
  prompt(text) { this.asked = text; this.X.coach(`${this.head}${text}`, [[this.tipped ? 'Show me' : 'Hint', () => this.tip()]]); }
  /** First the piece, then the move itself. Being shown the move means it comes back another day. */
  async tip() {
    if (this.busy || this.over) return; const tk = this.token, d = this.drill; let m;
    if (d.line) m = this.game.moves().find(m => uci(m) === d.line[this.ply]); else { this.busy = true; const j = await ask('rank', { fen: this.game.fen(), ms: 500 }); if (tk !== this.token) return; this.busy = false; m = this.game.moves().find(x => j?.[0] && C.same(x, j[0].m)); }
    if (!m) return; if (!this.tipped++) { this.board.mark([[m.from, COL.coach]]); this.board.nudge(m.from, .4); } else { this.missed = true; this.board.mark([[m.from, COL.coach], [m.to, COL.coach]]); this.board.showBeams([{ from: m.from, to: m.to, col: COL.coach }]); } this.prompt(this.asked);
  }
  /** A move in a puzzle: right, or back it goes. */
  async solve(m) {
    const X = this.X, g = this.game, d = this.drill, tk = this.token; X.hush(); this.board.showBeams([]);
    let ok = uci(m) === d.line[this.ply]; if (!ok) { g.make(m); ok = g.status() === 'mate'; g.undo(); }
    if (!ok) return this.refuse(m, 'Not that one. Look again: checks first, then captures, then threats.');
    await this.play(m); if (tk !== this.token) return; this.ply++; this.tipped = 0;
    if (this.ply < d.line.length && !g.status()) { Sound.coin(1); await wait(.45); if (tk !== this.token) return; await this.follow(); if (tk !== this.token) return; if (this.ply < d.line.length) { this.busy = false; return this.prompt('Good. They answered. Finish the job.'); } }
    this.solved(m);
  }
  refuse(m, text) { const tk = this.token, s = this.board.men.get(m.from); this.missed = true; this.board.select(null); this.board.lift(m.from, m.to); wait(.3).then(() => { if (tk !== this.token) return; this.board.drop(); this.board.hop(s, this.board.at(m.from), .24, .2); this.busy = false; }); Sound.lose(); this.X.coach(`${this.head}${text}`, [['Try again', () => {}], ['Show me', () => { this.tipped = 1; this.tip(); }, 2]]); }
  solved(m) {
    const X = this.X, it = this.item, clean = !this.missed; this.over = true; this.busy = true; Sound.good(); const p = this.board.world(m.to, 1); X.puffs.emit(50, p.x, p.y, p.z, { col: ['#1fd6a0', '#ffc233', '#ffffff'], speed: 6, up: 7, life: 1.3, grav: -7 });
    this.set.on(it, clean); const say = it.type === 'mine' && it.note ? `<span class="g">That holds up.</span> In the game: ${bold(it.note, it.moves || [])}` : clean ? '<span class="g">Solved.</span>' : 'There it is. This one will come back so you can find it yourself.';
    X.coach(`${this.head}${say}`, [[this.onward, () => this.advance()]], 0, this.about(it));
  }
  /** What the AI coach is told about a finished position: the engine's choice from the start of it and why, never more. */
  about(it) {
    const fen = this.from, side = this.me, level = this.X.S.voice, played = [...this.sans];
    return async () => {
      const g = new C.Game(fen), [l] = await ask('lines', { fen, ms: 400, n: 1 }) || [], m = l && g.moves().find(x => C.same(x, l.m)), facts = [], moves = [...played, ...(it.moves || [])];
      if (m) { const s = g.san(m), r = T.good(g, m, side, l, null, 1); moves.push(s); facts.push(`${s} is the engine's choice here${r[0] ? `: it ${r.slice(0, 2).map(x => x.text).join(' and ')}` : ''}.`); }
      if (it.note) facts.push(`In the game the player chose ${it.p.san}. ${it.note}`); else facts.push(`This is a practice puzzle about: ${it.theme}. The moves on the board were ${played.join(', ')}.`);
      return { fen, side, level, facts, moves, q: 'Explain why this is the right idea and how the player can spot it next time.' };
    };
  }
  turn() {
    if (this.over) return; const st = this.game.status(); if (st) return this.end(st); this.tick(); this.strips();
    if (this.game.turn === this.me) { this.busy = false; this.hintStep = 0; this.board.scared = new Set(this.coached ? this.game.loose(this.me) : []); if (this.coached) { app.on && stockfish.ready(this.game.fen()); this.mentor(); } } else { this.board.scared = new Set(); this.reply(); }
  }
  async reply() {
    this.busy = true; const tk = this.token, g = this.game, fen = g.fen(), slip = { pip: 260, bea: 150, ada: 62, elena: 56, tomasz: 50, marco: 46, iris: 40 }[this.o.id]; const t0 = performance.now();
    const L = this.lesson, r = L?.l.reply(g, this.learnt(L.l).done); if (L && !r) this.graduate(); if (r) L.note = r.note;
    const known = r ? r.san : T.book(this.o.id, this.sans, g.turn), m = known && g.find(known) || await ask('pick', { fen, style: this.o.id, ms: 420, slip, start: C.START, moves: this.past.map(uci) }); if (L && L.read) await wait(L.read); await wait(Math.max(0, .6 - (performance.now() - t0) / 1000)); if (tk !== this.token || this.over) return;
    await this.play(g.moves().find(x => C.same(x, m)) || g.moves()[0]); if (tk === this.token) { if (this.coached && !this.lesson) this.watch(g, fen, m); this.turn(); }
  }
  async play(m) {
    const g = this.game, mine = g.turn === this.me, san = g.san(m), o = this.o; this.board.select(null); this.board.showMoves([]); this.board.showBeams([]); this.board.scared = new Set(); this.past.push(m); if (mine) this.note();
    const go = this.board.move(g, m, (p, hit) => this.X.puffs.emit(hit ? 22 : 7, p.x, p.y, p.z, { col: hit === 'promo' ? ['#ffc233', '#ffffff'] : hit ? ['#ffffff', o?.col || '#ffc233', '#ffe08a'] : '#fff6e2', speed: hit ? 5 : 1.6, up: hit ? 4 : .5, size: hit ? .7 : .4, grav: hit ? -8 : 0 }));
    g.play(m); this.sans.push(san); this.strips(); this.board.mark([[m.from, '#ffd873'], [m.to, '#ffc233']]); $('#log').append(this.entry(san, this.sans.length - 1)); $('#log').scrollTop = 1e6; this.record();
    await go; if (this.clock) this.tick(); if (!o) return; const n = npcs[o.id];
    if (san.includes('+')) { Sound.check(); this.X.shake(.25); const k = this.board.men.get(g.kings[g.turn]); if (k) { this.board.nudge(g.kings[g.turn], .4); this.board.mark([[m.from, '#ffd873'], [m.to, '#ffc233'], [g.kings[g.turn], COL.danger]]); } if (!mine) this.X.say(n.g, TALK.check[o.id], 1.8, 4.6); }
    else if (m.cap && Math.abs(m.cap) > 1) { n.hop = 1; n.mad = mine ? 1 : 0; this.X.say(n.g, TALK[mine ? 'lost' : 'take'][o.id], 1.9, 4.6); if (Math.abs(m.cap) > 2) this.X.shake(.16); }
  }
  entry(san, i) { const e = document.createElement('span'); e.textContent = (i % 2 ? '' : (i >> 1) + 1 + '. ') + san; return e; }
  /** Keeps the game in the app after every move, so it can be picked up again and reviewed. */
  record(result, end) {
    if (!app.on || this.drill || !this.past.length) return; const t = this.tally, r = { id: this.gid, opponent: this.o.id, side: this.me > 0 ? 'w' : 'b', at: this.t0, moves: this.past.map(uci), result, end, coached: this.coached, level: ['SUBTLE', 'GUIDED', 'DIRECT'][this.X.S.voice], hints: t.hints, takebacks: t.takebacks, held: t.held, rethought: t.rethought, anyway: t.anyway, lesson: this.lesson?.l.id };
    app.boot.open = app.boot.open.filter(x => x.id !== r.id); if (!result) app.boot.open.unshift(r); app.send('game', { game: r });
  }
  /** Pointer released on the board. */
  tap(ray) { if (this.on) { const { man, sq } = this.board.pick(ray); this.choose(man, sq); } }
  /** A piece let go over a square on the 2D board. False means it goes back. */
  drop(from, to) { if (this.busy || this.over || this.game.turn !== this.me) return false; const mv = this.game.moves().filter(m => m.from === from && m.to === to); if (!mv.length) return false; mv.length > 1 ? this.promote(mv) : this.attempt(mv[0]); return true; }
  /** `man` is the square of the piece under the pointer and `sq` the square itself; on the 3D board they can differ. */
  choose(man, sq) {
    if (!this.on || this.busy || this.over) return; const g = this.game; let s = sq;
    if (this.step === 'scan' && this.drill) { s = [man, sq].find(x => x !== null && this.need.has(C.name(x))) ?? man ?? sq; if (s === null) return; const n = C.name(s); if (this.need.has(n)) { Sound.coin(1); this.board.mark([...this.board.marks, [s, COL.coach]]); this.board.nudge(s, .4); this.scanned(s); } else { this.board.nudge(s, .15); Sound.tap(); } return; }
    if (g.turn !== this.me) return; const legal = this.sel != null ? g.moves().filter(m => m.from === this.sel) : [], hit = legal.filter(m => m.to === sq), hit2 = legal.filter(m => m.to === man), mv = man !== null && hit2.length ? hit2 : hit;
    if (mv.length) return mv.length > 1 ? this.promote(mv) : this.attempt(mv[0]);
    s = man !== null && g.b[man] * this.me > 0 ? man : sq !== null && g.b[sq] * this.me > 0 ? sq : null; if (s === this.sel) s = null; this.sel = s; this.board.showBeams([]); this.board.select(s); if (s !== null) Sound.tap(); this.board.showMoves(s === null ? [] : g.moves().filter(m => m.from === s));
  }
  promote(ms) {
    if (this.X.flat()) { const { from, to } = ms[0], man = this.board.men.get(from); this.busy = true; this.board.lift(from, to); return this.flat.promo(this.me, to, t => this.attempt(ms.find(m => m.promo === t)), () => { this.board.drop(); this.board.hop(man, this.board.at(from), .2, 0); this.busy = false; this.sel = null; this.board.select(null); this.board.showMoves([]); }); }
    this.X.sheet('Pick a new life', ['Queen', 'Rook', 'Bishop', 'Knight'].map((n, i) => [n, () => this.attempt(ms.find(m => m.promo === 5 - i))])); }
  async attempt(m) {
    const X = this.X, g = this.game, tk = this.token, fen = g.fen(); this.sel = null; this.busy = true; this.board.showMoves([]); if (!this.drill) X.hush();
    if (this.drill) return this.drill.line ? this.solve(m) : this.commit(m); if (this.lesson && await this.study(m)) return; const key = g.keys.length + '-' + m.from + '-' + m.to;
    if (this.coached && !this.pass.has(key)) {
      const man = this.board.men.get(m.from); this.board.lift(m.from, m.to);
      const move = { from: m.from, to: m.to, promo: m.promo }, deep = ask('look', { fen, move, ms: 420 }), j = await ask('judge', { fen, move, ms: 380 }); this.ahead = { fen, m, deep }; if (tk !== this.token) return;
      const care = [0, 1, 4].includes(X.S.focus?.skill), bad = j && j.loss >= (care ? 130 : 160) && (j.score < 350 || j.mate) && j.score + j.loss > -500;
      if (bad) { const look = await deep; if (tk !== this.token) return; j.why = look ? T.bad(g, m, look, this.me, this.no) : []; if (look && !look.is) { j.best = look.best.m; j.reply = look.reply?.m || j.reply; } this.board.select(null); this.note(); Sound.hold(); return this.hold(m, j, key, man); }
    }
    await this.play(m); if (tk === this.token) { this.reflect(fen, m); this.turn(); }
  }
  /** The held move: the piece hangs in the air until you decide. */
  hold(m, j, key, man, shown = false) {
    if (!shown) this.tally.held++; const X = this.X, g = this.game, us = this.me, opp = us > 0 ? 'Black' : 'White', lvl = X.S.voice, san = g.san(m), betterM = g.moves().find(x => C.same(x, j.best)), better = betterM && g.san(betterM);
    g.make(m); const r = g.moves().find(x => C.same(x, j.reply)), rs = r && g.san(r), why = j.why?.[0], v = why?.victim ?? null; let text, beams = []; const nm = s => NAMES[Math.abs(g.b[s])] + ' ' + C.name(s), more = why ? `<b>${san}</b> ${why.text}.` : `<b>${san}</b> ${j.mate ? `lets ${opp} force mate` : `gives away about ${plural(Math.max(1, Math.round(j.loss / 100)), 'pawn')}`}${rs ? ` after <b>${rs}</b>` : ''}.`;
    if (v !== null) { const A = g.attackers(v, -us), D = g.attackers(v, us); beams = [...A.map(s => ({ from: s, to: v, col: COL.danger })), ...D.map(s => ({ from: s, to: v, col: COL.coach }))];
      text = lvl === 0 ? `Take another look at <b>${C.name(v)}</b> before you let go.` : lvl === 1 && !shown ? `Before you let go: how many <span class="d">${opp} pieces attack ${C.name(v)}</span>, and how many of yours <span class="g">defend it</span>?` : lvl === 1 ? `<span class="d">${plural(A.length, 'attacker')}</span> (${list(A.map(nm))}) and <span class="g">${plural(D.length, 'defender')}</span>. ${more}` : more;
    } else { if (r) beams = [{ from: r.from, to: r.to, col: COL.danger }]; text = lvl === 0 ? `Take another look before you let go. What can ${opp} do next?` : lvl === 1 && !shown ? `Before you let go: ${why?.kind === 'allowsMate' ? `what checks does ${opp} have after this?` : why?.kind === 'misses' ? 'is there a check or a capture you haven’t looked at?' : `what is ${opp}’s best answer to this?`}` : more; }
    if (lvl === 2 && better) { text += ` Stronger is <b>${better}</b>.`; if (!shown) { this.tally.shown++; this.lean(); } }
    g.undo(); if (shown || lvl === 2) this.board.showBeams(beams);
    const drop = () => { this.board.showBeams([]); X.hush(); }, req = () => ({ fen: g.fen(), side: us, level: lvl, facts: [...(j.why || []).map(w => `${san} ${w.text}.`), !j.why?.length && `The engine rates ${san} as a clear mistake.`, rs && `After ${san}, ${opp}'s best reply is ${rs}.`, better && `A stronger move is ${better}.`, this.story().recall && `Earlier in the game: ${this.story().recall}`].filter(Boolean), moves: [san, rs, better, ...(j.why || []).flatMap(w => w.moves)].filter(Boolean), q: `Explain why ${san} is a mistake and how to spot this kind of problem before moving.` });
    X.orbTo(this.board.world(m.to, 1.9).add(new THREE.Vector3(1.7, 0, 0))); X.coach(text, [['Reconsider', () => { drop(); this.board.drop(); this.board.hop(man, this.board.at(m.from), .35, .5).then(() => { this.busy = false; this.turn(); if (!X.talking()) X.coach(this.nudge(j), [], 6); }); this.saves = (this.saves || 0) + 1; this.tally.rethought++; }], lvl === 1 && !shown && ['Show me', () => this.hold(m, j, key, man, true), 1], ['Play anyway', async () => { const tk = this.token, fen = g.fen(); drop(); this.tally.anyway++; this.pass.add(key); await this.play(m); if (tk !== this.token) return; this.owed = { reply: j.reply, n: this.past.length, san, rs }; this.reflect(fen, m); this.turn(); }, 2]], 0, (shown || lvl === 2) && req);
  }
  async commit(m) {
    const X = this.X, tk = this.token, g = this.game, j = await ask('judge', { fen: g.fen(), move: { from: m.from, to: m.to, promo: m.promo }, ms: 600 }); if (tk !== this.token) return;
    if (j && j.loss <= this.drill.max) { await this.play(m); if (tk === this.token) this.solved(m); }
    else { g.make(m); const r = j && g.moves().find(x => C.same(x, j.reply)), rs = r && g.san(r); g.undo(); this.refuse(m, `${rs ? `After <b>${g.san(m)}</b>, ${rs} hurts.` : 'There’s something stronger.'} Try another move.`); }
  }
  // ---- the coach while you play ----
  get no() { return (this.past.length >> 1) + 1; }
  story() { return T.story(this.past, this.sans, this.me); }
  /** The line under the board: what a move did. Tap it for the full reason. */
  note(n) { const e = $('#note'); this.open = n || null; e.hidden = !n; this.flat.badge(); if (!n) return; e.className = n.v.k; e.querySelector('em').textContent = n.v.t; e.querySelector('span').innerHTML = n.line; e.querySelector('i').hidden = !n.more; if (n.to !== undefined) this.flat.badge(n.to, n.v.k); }
  /** After your move: a verdict and a reason, worked out while the rival thinks. */
  async reflect(fen, m) {
    const X = this.X, tk = this.token, ply = this.past.length, prev = this.past[ply - 2], no = (ply + 1) >> 1; if (!this.coached) return; const book = !this.lesson && T.inBook(this.sans.slice(0, ply)), a = this.ahead, look = await (a && a.fen === fen && C.same(a.m, m) ? a.deep : ask('look', { fen, move: { from: m.from, to: m.to, promo: m.promo }, ms: 420 })); if (tk !== this.token || !look || this.past[ply - 1] !== m) return;
    const g = new C.Game(fen), e = T.explain(g, m, look, this.me, prev, no, book), skill = T.skillOf(e.why, g, no); this.notes[ply] = { ...e, fen, m, no, look, skill }; if (this.over || this.lesson && e.v.k !== 'bad') return; const weak = e.v.k === 'slip' || e.v.k === 'bad'; if (X.S.voice === 0 && !weak) return;
    this.note({ v: e.v, to: m.to, more: true, line: X.S.voice === 0 ? `<b>${e.san}</b>. Tap to see why.` : bold(e.text, e.moves), full: () => this.why(ply) });
  }
  why(ply) { const n = this.notes[ply], X = this.X; if (!n || this.busy) return; if (n.best) this.board.showBeams([]); X.coach(`${bold(n.text, n.moves)}${n.better ? ` Stronger was ${bold(n.better, n.moves)}.` : ''}${n.habit ? ` <span class="g">${n.habit}</span>` : ''}`, [['Got it', () => {}], (n.v.k === 'slip' || n.v.k === 'bad') && ['Take it back', () => { while (this.past.length >= ply) this.undo1(); this.settle(); }, 1]], 0, () => this.factsOf(n)); }
  factsOf(n) { return { fen: n.fen, side: this.me, level: this.X.S.voice, facts: [`${n.san} was rated: ${n.v.t}.`, ...n.all.map(r => `${n.san} ${r.text}.`), n.better && `Better was ${n.better}.`, this.story().recall].filter(Boolean), moves: n.moves, q: `Explain what ${n.san} did, in words the player can reuse to find or avoid moves like it.` }; }
  /** After the rival's move: did they leave you something? */
  async watch(g0, fen, m) { const tk = this.token, ply = this.past.length, look = await ask('look', { fen, move: { from: m.from, to: m.to, promo: m.promo }, ms: 300 }); if (tk !== this.token || !look || this.past.length !== ply || this.over || this.X.S.voice === 0) return; const g = new C.Game(fen), v = T.grade(look); if (v.k !== 'bad' || !look.reply) return; const san = g.san(g.moves().find(x => C.same(x, m))), r = T.bad(g, m, look, this.me, this.no)[0], told = this.X.S.voice === 2 && r; this.note({ v: { t: 'Your chance', k: 'top' }, to: m.to, line: told ? bold(`${san} ${r.text}.`, [san, ...r.moves]) : `${this.o.first} slipped with <b>${san}</b>. What did it leave behind?`, more: !!r, full: () => this.busy || this.X.coach(r ? bold(`${san} ${r.text}.`, [san, ...r.moves]) : '', [['Got it', () => {}]]) }); }
  /** Your turn in a coached game: at most one thing worth saying, most important first. */
  mentor() {
    const X = this.X, g = this.game, ply = this.past.length, o = this.owed; this.owed = null; if (this.lesson) return this.question();
    if (o && o.reply && this.past[ply - 1] && C.same(this.past[ply - 1], o.reply) && ply === o.n + 1) return X.coach(`${this.o.first} found <b>…${this.sans[ply - 1]}</b>. That’s what I was worried about. Takebacks are on in coached games: try that position again?`, [['Take back', () => this.back()], ['Play on', () => {}, 2]]);
    if (X.talking() || this.drill) return; const now = this.story(), was = this.saw; this.saw = now;
    const l = T.lessons.find(l => l.side === this.me && !this.offered.has(l.id) && this.learnt(l).no < 3 && l.step(g) && (T.spot(g) === l.at || this.seen === l.at)); this.seen = T.spot(g);
    if (l) { this.offered.add(l.id); const again = this.learnt(l).done.length; return X.coach(again ? `The <b>${l.name}</b> again. Want to practise it? I’ll ask, you find the moves, and ${this.o.first} may try another line.` : `This is becoming the <b>${l.name}</b>. Want to learn it as we play? ${this.o.first} will follow the opening with you.`, [[again ? 'Practise it' : 'Teach me', () => { this.learnt(l).no = 0; this.teach(l); this.question(); }], ['Just play', () => { this.learnt(l).no++; X.save(); }, 2]]); }
    const lead = T.turning(was, now); if (lead && X.S.voice > 0 && ply - this.spoke >= 10) { this.spoke = ply; this.plan(lead); }
  }
  /** The plan from here: a question first (Guided), or straight out (Direct). */
  async plan(lead) {
    if (this.busy || this.over || this.game.turn !== this.me) return; const X = this.X, tk = this.token, ply = this.past.length, g = this.game, now = this.story(); if (!lead) X.toast('Looking for a plan'); const lines = await ask('lines', { fen: g.fen(), ms: 320, n: 3 }); if (tk !== this.token || this.past.length !== ply || lead && (X.talking() || this.busy)) return; this.spoke = ply;
    const p = T.plans(g, lines || [])[0], req = () => ({ fen: g.fen(), side: this.me, level: X.S.voice, facts: [...now.facts, p ? p.text : T.general(now)], moves: [], q: 'Explain this plan for the next few moves and how the player can recognise it in other games.' }); if (!p) { if (!lead || now.ending) X.coach(T.general(now), [['Got it', () => {}]], 0, req); return; }
    const show = () => { this.board.mark(p.sq.slice(0, 8).map(s => [s, COL.coach])); X.coach(`${lead && X.S.voice === 2 ? lead + ' ' : ''}${p.text}`, [['Got it', () => this.remark()], ['Where do I start?', () => { X.coach(`One way in is <b>${p.first}</b>.`, [['Got it', () => this.remark()]]); }, 1]], 0, req); };
    if (X.S.voice === 2) return show(); const same = p.kind === 'convert' || p.kind === 'hold'; X.coach(`${lead && !same ? lead + ' ' : ''}${now.recall && !same ? now.recall + ' ' : ''}<b>${p.ask}</b>`, [['Show me the plan', show], ['I’ll find it', () => {}, 2]]);
  }
  remark() { const p = this.past[this.past.length - 1]; this.board.mark(p ? [[p.from, '#ffd873'], [p.to, '#ffc233']] : []); }
  /** After a good "Reconsider": a direction, never the move. */
  nudge(j) { const h = T.atHome(this.game, this.me).map(s => NAMES[Math.abs(this.game.b[s])]); return `<b>Good call.</b> ${j.mate ? 'Look for a move that keeps your king safe. Check every check first.' : !h.length ? 'Look for a move that keeps every piece protected.' : h.length === 1 ? `Your ${h[0]} is still at home. Could it join the game?` : `${h.length} of your pieces are still at home. Which one wants to join the game?`}`; }
  // ---- opening lessons ----
  learnt(l) { const all = this.X.S.learn; return all[l.id] ??= { done: [], met: [], no: 0 }; }
  teach(l) { this.lesson = { l, help: null, slips: 0, first: true, note: '', met: [] }; this.offered.add(l.id); this.note(); }
  question(help) {
    const L = this.lesson, X = this.X, g = this.game, s = L.l.step(g); if (!s) return this.graduate(); L.read = 0; const m = g.find(s.san), knows = this.learnt(L.l).met.includes(T.spot(g)); L.help = help ?? (knows ? 0 : 1); this.lm = m;
    const pre = L.help < 2 ? `${L.first ? `Let’s play the <b>${L.l.name}</b>. ` : ''}${L.note ? L.note + ' ' : ''}` : '', text = [`${pre}You’ve been here before. What do you play?`, `${pre}<b>${s.ask}</b>`, `It’s a move with this ${NAMES[Math.abs(g.b[m.from])]}. ${s.ask}`, `<b>${s.san}.</b> ${s.why}`][L.help]; if (L.help > 1) { L.slips += L.help === 2; this.board.mark([[m.from, COL.coach]]); this.board.nudge(m.from, .3); } if (L.help > 2) this.board.showBeams([{ from: m.from, to: m.to, col: COL.coach }]);
    X.coach(`<small class="k">${L.l.name}</small>${text}`, [L.help < 3 && [['Give me a clue', 'Which piece?', 'Show me the move'][L.help], () => this.question(L.help + 1)], ['Just play', () => { this.board.showBeams([]); this.remark(); this.lesson = null; X.toast('Lesson over. The game goes on.'); }, 2]]);
  }
  /** A move during a lesson. True if the lesson is dealing with it. */
  async study(m) {
    const L = this.lesson, g = this.game, X = this.X, s = L.l.step(g), san = g.san(m), same = a => a.replace(/[+#]/g, ''), tk = this.token, fen = g.fen(); if (!s) return false;
    if (same(san) === same(s.san)) { L.first = false; L.met.push(T.spot(g)); await this.play(m); if (tk !== this.token) return true; this.notes[this.past.length] = null; Sound.coin(1); X.coach(`<small class="k">${L.l.name}</small><span class="g"><b>${s.san}.</b></span> ${s.why}`, []); L.read = Math.min(3.4, .5 + s.why.length * .02); this.turn(); return true; }
    const man = this.board.men.get(m.from), d = L.l.detour(g, san); this.board.select(null); this.board.lift(m.from, m.to); L.slips++; let look = null, why = null; if (!d) { look = await ask('look', { fen, move: { from: m.from, to: m.to, promo: m.promo }, ms: 420 }); if (tk !== this.token) return true; const e = look && T.explain(g, m, look, this.me, null, this.no); if (e && (e.v.k === 'bad' || e.v.k === 'slip')) why = e; }
    const text = d ? `<b>${san}.</b> ${d.text}` : why ? `${bold(why.text, why.moves)} ${s.ask}` : L.l.later(g, san) ? `<b>${san}</b> is part of this opening, only not yet. ${s.ask}` : `<b>${san}</b> is playable, but it leaves the ${L.l.name}. ${s.ask}`;
    X.coach(`<small class="k">${why || d?.wrong ? 'Not this one' : 'Another road'}</small>${text}`, [['Try again', () => { this.board.drop(); this.board.hop(man, this.board.at(m.from), .3, .4).then(() => { this.busy = false; this.question(Math.max(1, L.help)); }); }], ['Play it anyway', async () => { this.lesson = null; this.board.drop(); await this.play(m); if (tk === this.token) { this.reflect(fen, m); this.turn(); } }, 2]]); return true;
  }
  /** The end of the lesson: what you have, the plan from here, and what to look out for. */
  graduate() {
    const L = this.lesson, X = this.X, S = X.S, me = this.learnt(L.l), end = T.spot(this.game), fresh = !me.done.includes(end); this.lesson = null; if (fresh) { me.done.push(end); S.grow[2] = (S.grow[2] || 0) + 3; X.coins(10); } me.met = [...new Set([...me.met, ...L.met])]; X.save(); Sound.good(); const n = L.l.lines, st = this.story();
    X.coach(`<small class="k">${L.l.name}, line ${me.done.length} of ${n}</small>${L.slips ? 'That’s the opening. ' : 'Every move found on your own. '}${L.l.achieved} <b>${st.castled ? '' : 'Castle first. '}${L.l.plan}</b>`, [['Let’s play', () => {}], ['What do I watch for?', () => X.coach(L.l.watch, [['Let’s play', () => {}]]), 1]]);
  }
  // ---- after the game ----
  /** The costliest move of a coached game: the one thing to take away, and a position to practise. */
  takeaway() { const S = this.X.S, all = this.notes.filter(n => n && n.v.k === 'bad'), w = all.sort((a, b) => b.v.d - a.v.d)[0]; if (!w) return this.coached && this.past.length > 11 ? { good: true, text: 'No move of yours gave much away. Keep the same routine.' } : null; keep(S, w, this.me); return { text: `Move ${w.no}, ${bold(w.text, w.moves)}`, habit: w.habit, better: w.better && bold(w.better, w.moves), req: () => this.gist() }; }
  gist() { const l = this.notes.filter(Boolean), ev = l.filter(n => n.v.k === 'bad' || n.v.k === 'slip').slice(0, 6).map(n => `Move ${n.no}: ${n.text} ${n.better ? `Better was ${n.better}.` : ''}`), top = l.filter(n => n.v.k === 'top' && n.why && n.v.t !== 'Book').slice(0, 3).map(n => `Move ${n.no}, a strong move: ${n.text}`); return { kind: 'reflect', side: this.me, level: this.X.S.voice, facts: [`Result: ${{ 1: 'the player won', 0: 'a draw' }[this.X.S.last?.r] || 'the player lost'}.`, this.saves0 ? `The player rethought ${this.saves0} held moves.` : null, ...top, ...ev, ...(ev.length ? [] : ['The coach did not need to step in.'])].filter(Boolean), moves: l.flatMap(n => n.moves), q: 'Write the reflection.' }; }
  /** Answers a question about the position with what the search and the board can show. */
  async answer(q) {
    const g = this.game, tk = this.token, fen = g.fen(), lines = await ask('lines', { fen, ms: 350, n: 3 }), now = this.story(), facts = [...now.facts], moves = [], legal = g.moves(), mine = g.turn === this.me; if (tk !== this.token) return null;
    for (const l of lines || []) { const m = legal.find(x => C.same(x, l.m)), s = g.san(m), r = T.good(g, m, this.me, l, this.past.at(-1), this.no); moves.push(s); facts.push(`${s} is one of the engine's best moves here${r[0] ? `: it ${r.slice(0, 2).map(x => x.text).join(' and ')}` : ''}.`); }
    const p = mine && T.plans(g, lines || [])[0]; if (p) { facts.push(`A plan the engine's lines support: ${p.text}`); moves.push(p.first); }
    for (const w of new Set(q.match(/O-O-O|O-O|[KQRBN]?[a-h]?[1-8]?x?[a-h][1-8](?:=[QRBN])?/g) || [])) { const m = g.find(w); if (!m) continue; const look = await ask('look', { fen, move: { from: m.from, to: m.to, promo: m.promo }, ms: 420 }), e = look && T.explain(g, m, look, this.me, null, this.no); if (tk !== this.token) return null; if (e) { facts.push(`The player asked about ${e.san}. It is rated: ${e.v.t}.`, ...e.all.map(r => `${e.san} ${r.text}.`)); if (e.better) facts.push(`Better than ${e.san}: ${e.better}.`); moves.push(...e.moves); } }
    const last = this.notes[this.past.length - 1] || this.notes[this.past.length]; if (last) { facts.push(`The player's last move was ${last.san} (${last.v.t}): ${last.text}`); moves.push(...last.moves); } const loose = [...T.hanging(g, this.me).keys()].map(s => `${NAMES[Math.abs(g.b[s])]} on ${C.name(s)}`); facts.push(loose.length ? `The player's pieces in danger right now: ${list(loose)}.` : 'None of the player’s pieces can be won right now.'); const prey = [...T.hanging(g, -this.me).keys()].map(s => `${NAMES[Math.abs(g.b[s])]} on ${C.name(s)}`); if (prey.length) facts.push(`Opponent pieces that can be won right now: ${list(prey)}.`);
    return { kind: 'ask', fen, side: this.me, level: this.X.S.voice, facts, moves, q: `The player asks: "${q.slice(0, 300)}"`, plain: { plan: p ? p.text : T.general(now), safe: loose.length ? `Your ${list(loose)} can be won right now. Deal with that first.` : `Nothing of yours is hanging.${prey.length ? ` Your opponent’s ${list(prey)} can be won, though.` : ''}`, last: last ? `${bold(last.text, last.moves)}${last.better ? ` Better was ${bold(last.better, last.moves)}.` : ''}` : 'Make a move and I’ll tell you what it did.' } };
  }
  async hint() { if (this.busy || this.over || this.game.turn !== this.me) return; this.busy = true; const tk = this.token, j = await ask('rank', { fen: this.game.fen(), ms: 450 }); if (tk !== this.token) return; this.busy = false; const m = j?.[0]?.m; if (!m) return; if (!this.hintStep) { this.hintStep = 1; this.tally.hints++; this.board.mark([[m.from, COL.coach]]); this.board.nudge(m.from, .4); this.X.toast('This piece has the best idea. Tap Hint again to see it.'); } else { if (this.hintStep === 1) { this.hintStep = 2; this.tally.shown++; this.lean(); } this.board.mark([[m.from, COL.coach], [m.to, COL.coach]]); this.board.showBeams([{ from: m.from, to: m.to, col: COL.coach }]); } Sound.coin(); }
  /** How much help this game has had, kept so that leaving and coming back doesn't wipe it. */
  lean() { this.X.S.assist = { id: this.gid, shown: this.tally.shown, back: this.tally.takebacks }; this.X.save(); }
  get assisted() { return (this.tally.shown || 0) > 1 || this.tally.takebacks > 3; }
  undo1() { this.game.back(); this.past.pop(); this.sans.pop(); $('#log').lastChild?.remove(); }
  back() { if (this.busy || this.over) return; const n = this.game.turn === this.me ? 2 : 1; if (this.past.length < n) return; for (let i = 0; i < n; i++) this.undo1(); this.settle(); }
  settle() { this.tally.takebacks++; this.lean(); this.record(); this.notes.length = Math.min(this.notes.length, this.past.length); this.owed = null; this.note(); this.X.hush(); this.sel = null; this.board.set(this.game); const p = this.past[this.past.length - 1]; if (p) this.board.mark([[p.from, '#ffd873'], [p.to, '#ffc233']]); Sound.hop2(); this.turn(); }
  tick() { if (!this.clock) return; const f = s => { s = Math.max(0, Math.ceil(s)); return `${s / 60 | 0}:${String(s % 60).padStart(2, '0')}`; }; $('#mC').textContent = `You ${f(this.clock[0])}  ·  ${f(this.clock[1])}`; }
  update(dt, t) { if (!this.on) return; this.board.update(dt, t); if (this.clock && !this.over && this.sans.length) { const i = this.game.turn === this.me ? 0 : 1; this.clock[i] -= dt; this.tk = (this.tk || 0) + dt; if (this.tk > .25) { this.tk = 0; this.tick(); this.strips(); } if (this.clock[i] <= 0) this.end('time'); } }
  async end(st, resigned) {
    if (this.over) return; this.over = true; this.busy = true; this.strips(); this.flat.promoOff(); this.note(); const X = this.X, S = X.S, o = this.o, g = this.game, tk = this.token, r = resigned ? -1 : st === 'mate' || st === 'time' ? -g.turn * this.me : 0; X.hush();
    if (st === 'mate') { this.board.topple(g.turn); X.shake(.5); } r > 0 ? Sound.win() : r < 0 ? Sound.lose() : Sound.good();
    const n = npcs[o.id]; n.hop = r < 0 ? 3 : 1; n.mad = r > 0 ? 1 : 0; X.say(n.g, r > 0 ? o.win : r < 0 ? o.loss : o.draw, 5, 4.6);
    if (r > 0) for (let i = 0; i < 5; i++) tween(.1, () => {}, ease.lin, i * .28).then(() => X.puffs.emit(34, o.x + (Math.random() - .5) * 9, o.h + 5 + Math.random() * 2, o.z + (Math.random() - .5) * 6, { col: ['#ffc233', '#ff5a4d', '#1fd6a0', '#4a8dff', '#ffffff'], speed: 5, up: 4, life: 1.8, grav: -5, size: .5 }));
    let d = 0; if (this.cfg.mode === 'rated') { const e = 1 / (1 + 10 ** ((o.rating - S.rating) / 400)); d = Math.round(24 * ((r + 1) / 2 - e)); S.rating += d; }
    const assisted = this.assisted, firstWin = r > 0 && !assisted && !this.cfg.rival && !S.beaten.includes(o.id); if (firstWin) S.beaten.push(o.id); const prize = r > 0 && !assisted ? (this.coached ? 20 : 30) : 5; X.coins(prize); if (this.sans.length > 3) S.last = { sans: this.sans.slice(0, 400), who: this.cfg.rival || o.first, side: this.me, r, game: app.on && this.past.length > 5 ? this.gid : undefined }; const won = r * this.me; this.lesson = null; this.record(won > 0 ? '1-0' : won < 0 ? '0-1' : '1/2-1/2', resigned ? 'RESIGNATION' : ENDED[st]); let take = this.takeaway(); if (assisted && take?.good) take = { good: true, text: 'The hints and takebacks did a lot of the work this time. Play one with fewer and see which moves you find yourself.' }; const passed = this.cfg.rival ? null : X.path.played({ r, mated: st === 'mate' && r > 0, assisted, rating: o.rating, ...this.proof() }); if (!this.coached && this.sans.length > 11 && S.last) X.path.harvest(S.last); X.save();
    await wait(2.6); if (tk !== this.token) return; const why = { mate: 'Checkmate', stalemate: 'Stalemate', fifty: 'Fifty quiet moves', threefold: 'Same position three times', material: 'Not enough pieces left', time: 'Out of time' }[st] || 'You resigned';
    X.result({ r, why, d, o, prize, firstWin, saves: this.saves || 0, coached: this.coached, assisted, passed, take, long: this.sans.length > 3, again: () => { const c = this.cfg; this.close(true); this.start(c); }, back: () => this.close(), review: () => { this.close(); X.path.review(S.last); } }); this.saves0 = this.saves || 0; this.saves = 0;
  }
  /** What the finished game shows about you: its length, pieces given away for nothing, and who has more left. */
  proof() {
    const value = [0, 1, 3, 3, 5, 9, 0], me = this.me; let gifts = 0;
    for (let i = 0; i < this.past.length; i++) { const m = this.past[i], theirs = (i % 2 ? -1 : 1) !== me; if (theirs && m.cap && Math.abs(m.cap) > 1 && this.past[i + 1]?.to !== m.to) gifts++; }
    return { moves: Math.ceil(this.past.length / 2), gifts, material: this.game.b.reduce((a, p, s) => s & 0x88 ? a : a + Math.sign(p) * value[Math.abs(p)] * me, 0) };
  }
  close(stay) { const X = this.X; this.token = {}; this.on = false; this.over = true; this.step = null; this.sel = null; this.note(); this.board.g.removeFromParent(); this.flat.promoOff(); X.idle(this.drill ? 'grove' : this.o.id, true); $('#match').hidden = true; X.hush(); if (!stay) { document.body.classList.remove('inmatch'); document.body.classList.add('free'); X.player.busy = false; X.cam.free(); X.refresh(); } }
}
