import * as THREE from 'three';
import { U, MAT, Builder, piece, tween, ease, mix, clamp, smooth, damp, Sound, toy, calm } from './kit.js';
import { ground, height, colliders, platforms } from './world.js';
import { SCARVES } from './data.js';

/** The player: a chubby pawn with feet, a scarf and opinions. Feet at y = 0, about 1.75 tall. */
export class Pawn {
  constructor(scene, color = '#fff4dd', scarf = SCARVES[0]) {
    this.g = new THREE.Group(); this.sq = new THREE.Group(); this.g.add(this.sq); scene.add(this.g);
    const pts = new THREE.SplineCurve([[.5, .14], [.52, .22], [.49, .34], [.38, .44], [.29, .6], [.235, .78], [.25, .9], [.33, .95], [.33, 1], [.2, 1.05], [.001, 1.08]].map(p => new THREE.Vector2(...p))).getPoints(36);
    const body = new Builder().add(new THREE.LatheGeometry([new THREE.Vector2(0, .13), ...pts], 40), color).torus(.5, .045, '#ffc233', 0, .3, 0).sph(.4, color, 0, 1.33, 0, [1, .97, 1], 4);
    for (const s of [-1, 1]) body.sph(.065, '#ff9d8f', s * .245, 1.235, .29, [1.1, .65, .4], 2); body.add(new THREE.TorusGeometry(.055, .014, 8, 14, Math.PI), '#1d1230', 0, 1.235, .388, 0, 0, Math.PI);
    this.body = body.mesh(MAT.shiny); this.sq.add(this.body);
    const eyes = new Builder(); for (const s of [-1, 1]) eyes.sph(.066, '#1d1230', s * .135, 0, 0, [.85, 1.35, .5], 3).sph(.024, '#ffffff', s * .135 + .02, .035, .028, 1, 1); this.eyes = eyes.mesh(MAT.shiny, false); this.eyes.position.set(0, 1.36, .365); this.sq.add(this.eyes);
    this.feet = [-1, 1].map(s => { const f = new Builder().sph(.17, '#5b4a86', 0, 0, .04, [.85, .62, 1.25], 2).mesh(MAT.shiny); f.position.set(s * .22, .1, 0); this.sq.add(f); return f; });
    this.scarfG = new THREE.Group(); this.sq.add(this.scarfG); this.tail = []; this.scarf(scarf); this.hatG = new THREE.Group(); this.hatG.position.y = 1.66; this.sq.add(this.hatG); this.blink = 2; this.walk = 0;
  }
  scarf(c) { this.scarfG.clear(); this.scarfG.add(new Builder().torus(.27, .095, c, 0, .98, 0).sph(.11, c, -.12, .95, -.27, 1, 2).mesh(MAT.toy)); this.tail = [0, 1, 2].map(i => { const m = new Builder().box(.2 - i * .015, .06, .3, c, 0, 0, -.13, 0, .03).mesh(MAT.toy); this.scarfG.add(m); return m; }); }
  hat(id) {
    this.hatG.clear(); const b = new Builder();
    if (id === 'cap') b.cone(.21, .5, '#ff5a4d', 0, .22, 0, 24).torus(.2, .035, '#ffffff', 0, 0, 0).torus(.12, .025, '#ffc233', 0, .2, 0).sph(.08, '#ffc233', 0, .49, 0, 1, 2);
    else if (id === 'horse') { for (const s of [-1, 1]) b.cone(.1, .34, '#ffcf52', s * .2, .06, -.02, 12, 0, -s * .3).cone(.055, .22, '#ff9d8f', s * .2, .05, .04, 10, 0, -s * .3); for (let i = 0; i < 5; i++) b.sph(.1, '#8a5a3c', 0, .06 - i * i * .025, -.02 - i * .1, 1, 2); }
    else if (id === 'wizard') b.cyl(.46, .46, .04, '#5b46b8', 0, -.06, 0, 32).cone(.29, .72, '#6d55d6', 0, .28, 0, 28, -.12).torus(.28, .04, '#ffc233', 0, -.01, 0).sph(.045, '#ffe27a', .12, .2, .19, 1, 1).sph(.035, '#ffe27a', -.1, .35, .1, 1, 1);
    else if (id === 'crown') { b.torus(.22, .045, '#ffc233', 0, .0, 0); for (let i = 0; i < 6; i++) { const a = i * 1.047; b.cone(.06, .2, '#ffc233', Math.cos(a) * .22, .12, Math.sin(a) * .22, 8).sph(.035, i % 2 ? '#ff5a4d' : '#4a8dff', Math.cos(a) * .22, .24, Math.sin(a) * .22, 1, 1); } }
    else return; this.hatG.add(b.mesh(id === 'crown' ? MAT.gold : MAT.toy));
  }
  squash(a = .3, d = .35) { this.k = 0; tween(d, k => { this.k = Math.sin(k * Math.PI * 2) * (1 - k) * a; }, ease.lin).then(() => this.k = 0); }
  pose(dt, t, speed, air, vy, swim) {
    this.walk += dt * speed * 1.75; const w = this.walk, run = clamp(speed / 9);
    this.feet.forEach((f, i) => { const p = w + i * Math.PI; f.position.z = air ? mix(f.position.z, i ? .12 : -.12, .2) : Math.sin(p) * .3 * run; f.position.y = air ? .02 : .1 + Math.max(0, Math.cos(p)) * .2 * run; f.rotation.x = air ? .5 : -Math.sin(p) * .5 * run; });
    const st = air ? clamp(Math.abs(vy) * .012, 0, .14) : 0, q = this.k || 0, br = Math.sin(t * 2.4) * .012; this.sq.scale.set(1 - st + q, 1 + st - q + br, 1 - st + q);
    this.sq.position.y = air ? 0 : Math.abs(Math.sin(w)) * .09 * run; this.sq.rotation.z = Math.sin(w) * .07 * run; this.sq.rotation.x = damp(this.sq.rotation.x, swim ? .2 : run * .17, 8, dt);
    this.blink -= dt; if (this.blink < -.12) this.blink = 1.5 + Math.random() * 3.5; this.eyes.scale.y = this.blink < 0 ? .12 : 1;
    let px = -.12, py = .95, pz = -.3, rx = mix(-1.25, .12, clamp(speed / 7)); this.tail.forEach((m, i) => { m.position.set(px, py, pz); const r = rx + Math.sin(t * 7 - i * 1.1) * .22 * (.3 + run) + (air ? vy * .03 : 0); m.rotation.set(r, Math.sin(t * 5 - i) * .16 * run, 0); py += Math.sin(r) * .25; pz -= Math.cos(r) * .25; });
  }
}

export const solids = []; // square boards you walk around
/** Movement: run, double jump, swim, bounce, ride. */
export class Player {
  constructor(scene, puffs) {
    this.p = new THREE.Vector3(0, 3, 74); this.v = new THREE.Vector3(); this.yaw = Math.PI; this.pawn = new Pawn(scene); this.puffs = puffs; this.jumps = 0; this.air = false; this.busy = false; this.onLand = null; this.on = null;
    this.horse = new THREE.Group(); const k = piece(2, '#ffcf52', { seg: 32 }); k.scale.setScalar(2.5); k.position.set(0, 0, .15); this.horse.add(k, new Builder().box(.62, .16, .8, '#ff5a4d', 0, 1.1, -.55, 0, .08, -.2).box(.5, 1, .5, '#ffcf52', 0, .62, -.42, 0, .2).mesh(MAT.shiny)); this.horse.visible = false; scene.add(this.horse); this.ride = false; this.gait = 0;
  }
  mount(on = !this.ride) { if (this.swim && on) return false; this.ride = on; this.horse.visible = on; Sound.neigh(); this.puffs.emit(16, this.p.x, this.p.y + .5, this.p.z, { col: ['#ffe9b0', '#ffffff'], speed: 4, size: .7 }); if (on) { this.horse.scale.setScalar(.1); tween(.4, k => this.horse.scale.setScalar(Math.max(.1, k)), ease.back); } return true; }
  jump() {
    if (this.busy) return; if (this.swim) { this.v.y = 10.5; this.air = true; this.swim = false; this.jumps = 1; Sound.splash(); this.splash(); return; }
    if (this.jumps >= 2) return; this.v.y = this.jumps ? 10.5 : this.ride ? 13.5 : 11.5; if (this.jumps) { Sound.hop2(); this.spin = 1; this.puffs.emit(8, this.p.x, this.p.y, this.p.z, { col: '#fff6e2', size: .45, up: 0 }); } else Sound.hop(); this.jumps++; this.air = true; this.pawn.squash(-.25);
  }
  splash() { this.puffs.emit(22, this.p.x, .15, this.p.z, { col: ['#ffffff', '#bff4ff'], speed: 3.5, up: 5, size: .4, grav: -13 }); }
  update(dt, t, mx, mz) {
    const mag = Math.min(1, Math.hypot(mx, mz)), top = this.swim ? 5 : this.ride ? 19 : 10;
    if (!this.busy) {
      const acc = this.air ? 4 : 11; this.v.x = damp(this.v.x, mx * top, acc, dt); this.v.z = damp(this.v.z, mz * top, acc, dt);
      this.v.y -= (this.v.y > 0 ? 27 : 36) * dt; if (this.v.y < -34) this.v.y = -34;
      this.p.x += this.v.x * dt; this.p.z += this.v.z * dt; this.p.y += this.v.y * dt;
      const R = .5; for (const c of colliders) { const dx = this.p.x - c.x, dz = this.p.z - c.z, r = c.r + R; if (dx * dx + dz * dz < r * r && !(c.top && this.p.y > c.top) && this.p.y < height(c.x, c.z) + 9) { const d = Math.hypot(dx, dz) || .01; this.p.x = c.x + dx / d * r; this.p.z = c.z + dz / d * r; } }
      for (const b of solids) { const dx = this.p.x - b.x, dz = this.p.z - b.z, ox = b.w + R - Math.abs(dx), oz = b.w + R - Math.abs(dz); if (ox > 0 && oz > 0 && Math.abs(this.p.y - b.y) < 9) { if (ox < oz) this.p.x += Math.sign(dx || 1) * ox; else this.p.z += Math.sign(dz || 1) * oz; } }
      const far = Math.hypot(this.p.x, this.p.z); if (far > 150) { this.p.x *= 150 / far; this.p.z *= 150 / far; }
      const { h, on } = ground(this.p.x, this.p.z, this.p.y + (this.swim ? .9 : this.v.y < -12 ? .5 : 0)); this.on = on;
      if (h < -.55 && this.p.y < -.42) { if (!this.swim) { this.splash(); Sound.splash(); if (this.ride) this.mount(false); } this.swim = true; this.air = false; this.jumps = 0; this.v.y = 0; this.p.y = damp(this.p.y, -.55 + Math.sin(t * 2.4) * .07, 8, dt); }
      else if (this.p.y <= h) {
        const hard = this.v.y; this.p.y = h; this.v.y = 0; this.swim = false; this.jumps = 0;
        if (on?.lava) { this.v.y = 24; this.jumps = 1; this.air = true; Sound.whoosh(); this.puffs.emit(40, this.p.x, h, this.p.z, { col: ['#ff5a2e', '#ffc233', '#ff8a2e'], speed: 6, up: 9, size: .8, life: 1 }); this.onLava?.(); }
        else if (on?.bounce && this.air) { this.v.y = on.bounce; this.jumps = 1; Sound.hop2(); Sound.hop(); this.pawn.squash(.5); this.puffs.emit(12, this.p.x, h, this.p.z, { col: ['#ff7fc0', '#ffffff'] }); }
        else if (this.air) { this.air = false; if (hard < -9) { this.pawn.squash(.38); Sound.land(); this.puffs.emit(9, this.p.x, h + .1, this.p.z, { col: '#fff1d6', size: .5, up: .7, grav: 0 }); } this.onLand?.(on); }
      } else if (this.p.y > h + .35) { if (!this.air) { this.air = true; if (!this.jumps && this.v.y < 0) this.jumps = 1; } }
      else if (this.v.y <= 0 && !this.air) this.p.y = h; // hug slopes
      if (mag > .1) { const want = Math.atan2(mx, mz); this.yaw += Math.atan2(Math.sin(want - this.yaw), Math.cos(want - this.yaw)) * (1 - Math.exp(-13 * dt)); }
    }
    const sp = Math.hypot(this.v.x, this.v.z); this.speed = this.busy ? 0 : sp;
    this.pawn.g.position.copy(this.p); this.pawn.g.rotation.set(0, this.yaw, 0);
    if (this.spin > 0) { this.spin -= dt * 2.6; this.pawn.g.rotation.x = ease.io(clamp(1 - this.spin)) * 0; this.pawn.g.rotation.y += ease.out(clamp(1 - this.spin)) * Math.PI * 2; }
    if (this.ride) { this.gait += dt * sp * .62; const b = Math.abs(Math.sin(this.gait)) * .55 * clamp(sp / 10); this.horse.position.copy(this.p); this.horse.position.y += b; this.horse.rotation.set(-Math.cos(this.gait * 2) * .1 * clamp(sp / 10), this.yaw, 0, 'YXZ'); this.pawn.g.position.y += 1.15 + b * 1.15; const o = .5; this.pawn.g.position.x -= Math.sin(this.yaw) * o; this.pawn.g.position.z -= Math.cos(this.yaw) * o; this.pawn.pose(dt, t, 0, false, 0); if (!this.air && Math.floor(this.gait / Math.PI) !== this.lg) { this.lg = Math.floor(this.gait / Math.PI); if (sp > 3) { Sound.land(); this.puffs.emit(4, this.p.x, this.p.y + .1, this.p.z, { col: '#f6e4bd', size: .55, up: .6, grav: 0 }); } } }
    else { this.pawn.pose(dt, t, this.busy ? 0 : sp, this.air, this.v.y, this.swim); const s = Math.floor(this.pawn.walk / Math.PI); if (!this.air && !this.swim && sp > 3 && s !== this.ls) { this.ls = s; Sound.step1(); if (sp > 7) this.puffs.emit(1, this.p.x, this.p.y + .1, this.p.z, { col: '#fbeccb', size: .4, up: .5, grav: 0, speed: .6 }); } }
    U.player.value.set(this.p.x, this.p.y, this.p.z);
  }
  /** Fired from a rook: a big arc to somewhere else on the island. */
  async fly(x, z) {
    if (this.ride) this.mount(false); this.busy = true; this.v.set(0, 0, 0); this.swim = false; const a = this.p.clone(), g = ground(x, z).h, d = Math.hypot(x - a.x, z - a.z), T = clamp(.9 + d / 90, 1, 2.3), H = 10 + d * .22; this.yaw = Math.atan2(x - a.x, z - a.z); this.pawn.squash(.5); Sound.whoosh();
    await tween(calm ? .05 : T, (k, r) => { this.p.set(mix(a.x, x, r), mix(a.y, g, r) + Math.sin(r * Math.PI) * H, mix(a.z, z, r)); this.pawn.sq.rotation.x = Math.sin(r * Math.PI) * 1.1; if (Math.random() < .7) this.puffs.emit(2, this.p.x, this.p.y + .5, this.p.z, { col: ['#ffffff', '#ffe08a', '#ff9d8f'], size: .6, speed: .5, up: .2, grav: 0, life: .9 }); }, ease.lin);
    this.p.set(x, g, z); this.busy = false; this.air = true; this.v.y = -10; Sound.land(); this.puffs.emit(24, x, g + .2, z, { col: ['#fff6e2', '#ffe08a'], speed: 6, size: .8, grav: 0 });
  }
}

/** The coach: an emerald light that keeps you company. */
export class CoachOrb {
  constructor(scene, puffs) { this.g = new THREE.Group(); this.puffs = puffs; this.m = new THREE.Mesh(new THREE.SphereGeometry(.26, 28, 20), new THREE.MeshStandardMaterial({ color: '#3df0ba', emissive: '#12c890', emissiveIntensity: 1.15, roughness: .15 })); const e = new Builder(); for (const s of [-1, 1]) e.sph(.042, '#06382a', s * .085, .03, .235, [.85, 1.35, .5], 2).sph(.014, '#ffffff', s * .085 + .012, .055, .258, 1, 1); this.g.add(this.m, e.mesh(MAT.shiny, false)); this.light = new THREE.PointLight('#5cf2c0', .7, 9, 1.6); this.g.add(this.light); this.halo = new THREE.Mesh(new THREE.TorusGeometry(.4, .018, 8, 40), new THREE.MeshStandardMaterial({ color: '#c9fff0', emissive: '#5cf2c0', emissiveIntensity: .9 })); this.g.add(this.halo); scene.add(this.g); this.to = null; this.g.position.set(1, 5, 75); }
  update(dt, t, pl, cam) { const y = pl.yaw, w = this.to || new THREE.Vector3(pl.p.x + Math.cos(y) * 1.15 - Math.sin(y) * .5, pl.p.y + (pl.ride ? 3.3 : 1.95), pl.p.z - Math.sin(y) * 1.15 - Math.cos(y) * .5), p = this.g.position; const k = 1 - Math.exp(-(this.to ? 4 : 5.5) * dt); p.x += (w.x - p.x) * k; p.z += (w.z - p.z) * k; p.y += (w.y + Math.sin(t * 2.2) * .13 - p.y) * k; this.g.rotation.y = this.talk ? Math.atan2(cam.position.x - p.x, cam.position.z - p.z) : y; this.halo.rotation.set(1.2 + Math.sin(t) * .3, t * 1.3, 0); this.m.scale.setScalar(this.talk ? 1 + Math.sin(t * 13) * .05 : 1); if (Math.random() < dt * 7) this.puffs.emit(1, p.x, p.y, p.z, { col: '#8ff5d6', size: .17, speed: .3, up: .1, grav: -.3, life: .8 }); }
}
