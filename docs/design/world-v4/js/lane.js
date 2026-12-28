import * as THREE from 'three';
import { Board } from './board.js';
import { Flat } from './flat.js';
import { MAT, Builder, Sound, tween, ease, clamp } from './kit.js';
import { platforms, LAKE } from './world.js';
import { OPERA } from './data.js';
import { ask } from './match.js';
const C = self.Chess, $ = s => document.querySelector(s);

/** Memory Lane: a finished game as a walkable path. Stone height is the advantage; the raft replays each move. */
export class Lane {
  constructor(X) { this.X = X; this.g = new THREE.Group(); X.scene.add(this.g); this.board = new Board(X.scene, LAKE.x, .74, LAKE.z, { cell: 1.22, rival: '#6d55d6', theme: X.S.theme, flat: new Flat($('#lB')) }); this.stones = []; this.ply = -1; $('#lP').onclick = () => this.step(-1); $('#lX').onclick = () => this.step(1); }
  async load(last) {
    const id = this.id = {}; this.info = last ? { title: `You against ${last.who}`, side: last.side } : { title: 'Morphy’s Opera Game, Paris 1858', side: 1, opera: true }; this.sans = last?.sans || OPERA; this.g.clear(); for (const s of this.stones) platforms.splice(platforms.indexOf(s.pf), 1); this.stones = []; this.ply = -1; this.board.g.rotation.y = this.info.side < 0 ? Math.PI : 0; this.board.set(new C.Game(), false, this.info.side);
    const scores = await ask('scores', { sans: this.sans }); if (id !== this.id) return; this.scores = scores; const n = this.sans.length, k = Math.ceil(n / 44); this.k = k; const cnt = Math.ceil(n / k), R = 15;
    for (let i = 0; i < cnt; i++) {
      const ply = Math.min(n - 1, i * k + k - 1), a = Math.PI / 2 + (i + .5) / cnt * Math.PI, x = LAKE.x + Math.cos(a) * R, z = LAKE.z + Math.sin(a) * R, adv = scores[ply] * this.info.side, h = 1.35 + clamp(adv / 500, -1, 1) * (adv > 0 ? 1.7 : .85), v = this.verdict(ply), white = ply % 2 === 0, rad = Math.min(.98, Math.PI * R / cnt * .56);
      const b = new Builder().cyl(rad, rad * .82, h + 3, v.col || (white ? '#fff6e2' : '#7a68b8'), 0, (h - 3) / 2, 0, 24).torus(rad * .93, .06, v.bad ? '#ffd9d4' : '#ffc233', 0, h, 0), m = b.mesh(MAT.shiny); m.position.set(x, -5, z); this.g.add(m); tween(.5, q => m.position.y = -5 * (1 - q), ease.back, i * .03); const pf = { x, z, r: rad + .12, top: h }; platforms.push(pf); this.stones.push({ x, z, h, ply, pf, m });
    }
  }
  verdict(p) { const s = i => i < 0 ? 0 : this.scores?.[i] ?? 0, side = p % 2 ? -1 : 1, d = (s(p) - s(p - 1)) * side, was = s(p - 1) * side; if (this.sans[p]?.includes('#')) return { t: 'Checkmate', col: '#ffc233' }; if (d < -250 && was > -900) return { t: 'Blunder', col: '#ff5a4d', bad: 1 }; if (d < -110 && was > -900) return { t: 'Mistake', col: '#ff9a7d', bad: 1 }; if (d > 60 && s(p) * side > 120) return { t: 'Strong', col: '#1fd6a0' }; return { t: 'Fine' }; }
  show(p) {
    if (p === this.ply && this.board.men.size) return; const g = new C.Game(), play = n => { for (let i = 0; i < n; i++) g.play(g.find(this.sans[i])); }; const old = this.ply; this.ply = p;
    if (p === old + 1 && p >= 0 && this.board.men.size) { play(p); const m = g.find(this.sans[p]); this.board.showBeams([]); this.board.mark([[m.from, '#ffd873'], [m.to, '#ffc233']]); this.board.move(g, m, (v, hit) => hit && this.X.puffs.emit(14, v.x, v.y, v.z, { col: ['#ffffff', '#ffe08a'], speed: 4, up: 3 }), true); g.play(m); }
    else { play(p + 1); this.board.set(g); if (p >= 0) { const g2 = new C.Game(); for (let i = 0; i < p; i++) g2.play(g2.find(this.sans[i])); const m = g2.find(this.sans[p]); this.board.mark([[m.from, '#ffd873'], [m.to, '#ffc233']]); if (old >= 0) Sound.move(); } }
    if (p < 0) return; const v = this.verdict(p), s = (this.scores?.[p] ?? 0), who = s > 0 ? 'White' : 'Black', a = Math.abs(s); $('#lM').textContent = `${Math.floor(p / 2) + 1}${p % 2 ? '…' : '.'} ${this.sans[p]}`; $('#lV').textContent = v.t; $('#lV').style.background = v.bad ? '#d2372a' : v.col === '#ffc233' ? '#a86400' : v.col ? '#0b7a5b' : ''; $('#lN').textContent = `${p + 1} of ${this.sans.length}`;
    $('#lT').textContent = (a > 1400 ? `${who} is winning by force.` : a > 300 ? `${who} is winning.` : a > 80 ? `${who} is a little better.` : 'Level.') + (v.bad ? ' The path drops here for whoever moved.' : '');
  }
  step(d) { const i = this.stones.findIndex(s => s.ply >= this.ply), j = clamp(i + d, 0, this.stones.length - 1), s = this.stones[j], pl = this.X.player; if (!s || pl.hopping) return; pl.hopping = pl.busy = true; const a = pl.p.clone(); pl.yaw = Math.atan2(s.x - a.x, s.z - a.z); Sound.hop(); tween(.32, k => { pl.p.set(a.x + (s.x - a.x) * k, a.y + (s.h - a.y) * k + Math.sin(k * Math.PI) * 1.3, a.z + (s.z - a.z) * k); }, ease.lin).then(() => { pl.busy = pl.hopping = false; pl.v.set(0, 0, 0); pl.pawn.squash(); }); }
  update(t, pl) {
    const near = Math.hypot(pl.p.x - LAKE.x, pl.p.z - LAKE.z) < 125; this.board.g.visible = near; if (near) this.board.update(this.t1 ? Math.min(.05, t - this.t1) : 0, t); this.t1 = t; let on = false;
    if (pl.on) for (const s of this.stones) if (s.pf === pl.on) { on = true; if (s.ply !== this.ply) { this.show(s.ply); s.m.position.y = -.14; tween(.3, k => s.m.position.y = -.14 * (1 - k), ease.back); } }
    if (on) this.t0 = t; const show = on || (this.t0 && t - this.t0 < .9 && pl.p.y > .3) || pl.hopping; if (!!show !== this.vis) { this.vis = !!show; $('#lane').hidden = !show; } return !!show;
  }
}
