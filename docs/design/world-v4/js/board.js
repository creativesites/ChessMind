import * as THREE from 'three';
import { MAT, Builder, pieceGeo, tween, ease, mix, Sound, calm } from './kit.js';
import { THEMES } from './data.js';

const WHITE = '#fbeacb', C = self.Chess, half = 3.5;
/** A playable 3D board: tiles, living pieces, marks and beams. White sits on the +z side. */
export class Board {
  constructor(scene, x, y, z, { cell = 1.3, rival = '#4b3a86', theme = 'Forest' } = {}) {
    this.cell = cell; this.g = new THREE.Group(); this.g.position.set(x, y, z); this.g.scale.setScalar(cell); scene.add(this.g);
    this.rival = rival; this.men = new Map(); this.marks = new Map(); this.beams = new THREE.Group(); this.g.add(this.beams); this.flip = false;
    this.frame = new Builder().box(9.1, .34, 9.1, '#ffffff', 0, .17, 0, 0, .16).done(); this.frameM = new THREE.Mesh(this.frame, new THREE.MeshStandardMaterial({ roughness: .4 })); this.frameM.castShadow = this.frameM.receiveShadow = true;
    this.tiles = new THREE.InstancedMesh(new Builder().box(.965, .12, .965, '#ffffff', 0, 0, 0, 0, .05).done(), new THREE.MeshStandardMaterial({ roughness: .38 }), 64); this.tiles.receiveShadow = true;
    const m = new THREE.Matrix4(); for (let i = 0; i < 64; i++) this.tiles.setMatrixAt(i, m.makeTranslation((i & 7) - half, .36, half - (i >> 3)));
    this.top = .42; this.g.add(this.frameM, this.tiles); this.theme(theme);
    this.dotG = new THREE.SphereGeometry(.14, 16, 10).scale(1, .45, 1); this.ringG = new THREE.TorusGeometry(.4, .055, 10, 32).rotateX(Math.PI / 2);
    this.dots = new THREE.Group(); this.g.add(this.dots); this.dotM = new THREE.MeshStandardMaterial({ color: '#ffc233', emissive: '#ffab1a', emissiveIntensity: .7 });
  }
  theme(n) { this.t = THEMES[n] || THEMES.Forest; this.frameM.material.color.set(this.t.frame); this.paint(); }
  paint() { const c = new THREE.Color(); for (let i = 0; i < 64; i++) { const s = (i >> 3) * 16 + (i & 7); c.set((i & 7) + (i >> 3) & 1 ? this.t.l : this.t.d); const k = this.marks.get(s); if (k) c.lerp(new THREE.Color(k), .72); this.tiles.setColorAt(i, c); } this.tiles.instanceColor.needsUpdate = true; }
  mark(map) { this.marks = new Map(map); this.paint(); }
  at(s) { return new THREE.Vector3((s & 7) - half, this.top, half - (s >> 4)); }
  world(s, y = 0) { const v = this.at(s); v.y += y; return this.g.localToWorld(v); }
  man(p, s) {
    const m = new THREE.Mesh(pieceGeo(Math.abs(p), p > 0 ? WHITE : this.rival, { seg: 24, mood: p < 0 ? 1 : 0 }), MAT.shiny); m.castShadow = m.receiveShadow = true;
    m.position.copy(this.at(s)); m.rotation.y = (p > 0 ? Math.PI : 0) + (Math.abs(p) === 2 ? -.55 : 0); m.userData = { p, s, home: m.rotation.y, ph: Math.random() * 6 }; this.g.add(m); this.men.set(s, m); return m;
  }
  clear() { for (const m of this.men.values()) this.g.remove(m); this.men.clear(); this.mark([]); this.showMoves([]); this.showBeams([]); this.sel = null; this.held = null; this.scared = new Set(); }
  /** Puts a position on the board; drop=true rains the pieces in. */
  set(game, drop = false) {
    this.clear();
    game.b.forEach((p, s) => { if (s & 0x88 || !p) return; const m = this.man(p, s); if (drop && !calm) { const y = m.position.y, d = ((s & 7) + (p > 0 ? s >> 4 : 7 - (s >> 4)) * 2) * .035; m.position.y = 9; m.visible = false; tween(.5, k => { m.visible = true; m.position.y = mix(9, y, k); m.scale.set(1, 1, 1); }, ease.in, d).then(() => { this.squash(m); if (Math.abs(p) > 3 || (s & 1)) Sound.step1(); }); } });
  }
  squash(m, a = .3) { tween(.32, k => { const q = Math.sin(k * Math.PI * 2) * (1 - k) * a; m.scale.set(1 + q, 1 - q, 1 + q); }, ease.lin).then(() => m.scale.set(1, 1, 1)); }
  turn(m, y) { const a = m.rotation.y; tween(.22, k => { m.rotation.y = a + (y - a) * k; }, ease.out); }
  async hop(m, to, d = .34, h = .8) { const a = m.position.clone(); await tween(d, k => { m.position.lerpVectors(a, to, k); m.position.y = mix(a.y, to.y, k) + Math.sin(k * Math.PI) * h; m.scale.y = 1 + Math.sin(k * Math.PI) * .14; }, ease.io); this.squash(m); }
  /** Animates a legal move. `g` is the game before the move. */
  async move(g, mv, fx, quick) {
    const m = this.men.get(mv.from); if (!m) return; const knight = Math.abs(m.userData.p) === 2, cap = mv.flag === 'e' ? mv.to - 16 * g.turn : mv.cap ? mv.to : -1; this.men.delete(mv.from); m.userData.s = mv.to;
    const victim = cap >= 0 ? this.men.get(cap) : null; if (victim) this.men.delete(cap); this.men.set(mv.to, m);
    if (mv.flag === 'k' || mv.flag === 'q') { const rf = mv.flag === 'k' ? mv.to + 1 : mv.to - 2, rt = mv.flag === 'k' ? mv.to - 1 : mv.to + 1, r = this.men.get(rf); if (r) { this.men.delete(rf); this.men.set(rt, r); r.userData.s = rt; tween(.16, () => {}).then(() => this.hop(r, this.at(rt), .36, 1.3)); } }
    const d = quick ? .18 : knight ? .46 : .36, go = this.hop(m, this.at(mv.to), d, knight ? 1.7 : victim ? 1.1 : .55);
    if (victim) tween(d * .72, () => {}).then(() => { this.launch(victim, m.userData.p); fx?.(this.world(cap, .4), true); });
    await go; if (!victim) { Sound.move(); fx?.(this.world(mv.to), false); }
    if (mv.promo) { this.g.remove(m); const n = this.man(g.turn * mv.promo, mv.to); Sound.good(); tween(.6, k => { n.scale.setScalar(.2 + .8 * k); n.rotation.y = n.userData.home + (1 - k) * 12; }, ease.back); fx?.(this.world(mv.to, .6), 'promo'); }
  }
  launch(m, p) { Sound.take(); const a = m.position.clone(), dx = (Math.random() - .5) * 5 + Math.sign(a.x || 1) * 4, dz = (p > 0 ? -1 : 1) * 1.5; m.scale.set(1.35, .45, 1.35); tween(.85, (k, t) => { m.position.set(a.x + dx * k, a.y + Math.sin(k * Math.PI * .9) * 3.4 - k * .6, a.z + dz * k); m.rotation.x = k * 9; m.rotation.z = k * 7; const s = Math.min(1, 1.5 - k * 1.4); m.scale.setScalar(Math.max(.01, s)); }, ease.lin).then(() => this.g.remove(m)); }
  topple(side) { for (const m of this.men.values()) if (m.userData.p === side * 6) { tween(.9, k => { m.rotation.z = k * 1.5; m.position.y = this.top + Math.sin(k * 1.5) * .2; }, ease.in, .25); } }
  showMoves(ms) { this.dots.clear(); for (const s of new Set(ms.map(m => m.to))) { const cap = ms.some(m => m.to === s && m.cap), d = new THREE.Mesh(cap ? this.ringG : this.dotG, this.dotM); d.position.copy(this.at(s)); d.position.y += .03; this.dots.add(d); } }
  /** Coach beams: arcs from attackers (coral) and defenders (emerald) to a square. */
  showBeams(list) {
    this.beams.children.forEach(c => c.geometry.dispose()); this.beams.clear();
    for (const { from, to, col } of list) { const a = this.at(from), b = this.at(to); a.y += .75; b.y += .55; const c = a.clone().lerp(b, .5); c.y += .5 + a.distanceTo(b) * .16; const m = new THREE.Mesh(new THREE.TubeGeometry(new THREE.QuadraticBezierCurve3(a, c, b), 24, .055, 8), new THREE.MeshStandardMaterial({ color: col, emissive: col, emissiveIntensity: 1.1 })); const tip = new THREE.Mesh(new THREE.ConeGeometry(.15, .34, 14), m.material); tip.position.copy(b); tip.quaternion.setFromUnitVectors(new THREE.Vector3(0, 1, 0), b.clone().sub(c).normalize()); this.beams.add(m, tip); }
  }
  select(s) { if (this.sel) { this.turn(this.sel, this.sel.userData.home); this.sel = null; } const m = this.men.get(s); if (m) { this.sel = m; this.turn(m, m.userData.p > 0 ? .25 : 0); this.squash(m, .2); } }
  update(t) {
    if (calm) return;
    for (const m of this.men.values()) {
      const u = m.userData, base = this.at(u.s);
      if (m === this.held) { m.position.y = base.y + 1 + Math.sin(t * 3) * .07; m.rotation.z = Math.sin(t * 28) * .05; }
      else if (m === this.sel) { m.position.y = base.y + .28 + Math.sin(t * 5) * .06; }
      else if (this.scared?.has(u.s)) m.rotation.z = Math.sin(t * 34 + u.ph) * .055;
      else if (m.rotation.z && Math.abs(m.rotation.z) < .1) m.rotation.z = 0;
    }
    this.dots.children.forEach((d, i) => d.scale.setScalar(1 + Math.sin(t * 5 + i) * .07));
  }
  pick(ray) {
    const inv = this.g.matrixWorld.clone().invert(), r = ray.clone().applyMatrix4(inv); let best = null, bd = 1e9; const v = new THREE.Vector3();
    for (const m of this.men.values()) { const p = Math.abs(m.userData.p), h = [0, .62, .87, .88, .72, 1.05, 1.17][p], box = new THREE.Box3(new THREE.Vector3(m.position.x - .27, m.position.y, m.position.z - .27), new THREE.Vector3(m.position.x + .27, m.position.y + h, m.position.z + .27)); if (r.intersectBox(box, v)) { const d = v.distanceTo(r.origin); if (d < bd) { bd = d; best = m.userData.s; } } }
    const k = (this.top - r.origin.y) / r.direction.y, x = r.origin.x + r.direction.x * k + 4, z = 4 - (r.origin.z + r.direction.z * k); const sq = k > 0 && x >= 0 && x < 8 && z >= 0 && z < 8 ? Math.floor(z) * 16 + Math.floor(x) : null;
    return { man: best, sq };
  }
}
/** Scenery boards: a whole set-up position in two draw calls. */
export function idleSet(rival) {
  const g = new C.Game(), w = new Builder(), b = new Builder();
  g.b.forEach((p, s) => { if (!(s & 0x88) && p) (p > 0 ? w : b).geo(pieceGeo(Math.abs(p), p > 0 ? WHITE : rival, { seg: 14, mood: p < 0 ? 1 : 0 }), (s & 7) - half, .42, half - (s >> 4), (p > 0 ? Math.PI : 0) + (Math.abs(p) === 2 ? -.55 : 0)); });
  return new THREE.Mesh(new Builder().geo(w.done()).geo(b.done()).done(), MAT.shiny);
}
