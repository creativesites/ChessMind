import * as THREE from 'three';
import { mergeGeometries } from 'three/addons/utils/BufferGeometryUtils.js';
import { RoundedBoxGeometry } from 'three/addons/geometries/RoundedBoxGeometry.js';

export const U = { time: { value: 0 }, player: { value: new THREE.Vector3() }, sun: { value: new THREE.Vector3(.5, .6, .4) } };
export const clamp = (v, a = 0, b = 1) => Math.max(a, Math.min(b, v));
export const mix = (a, b, t) => a + (b - a) * t;
export const smooth = (a, b, v) => { const t = clamp((v - a) / (b - a)); return t * t * (3 - 2 * t); };
export const damp = (a, b, k, dt) => mix(a, b, 1 - Math.exp(-k * dt));
export const rng = seed => () => { seed = seed + 0x6D2B79F5 | 0; let t = Math.imul(seed ^ seed >>> 15, 1 | seed); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; };
export const calm = matchMedia('(prefers-reduced-motion: reduce)').matches;

// ---- tweens ----
const tw = new Set();
export const ease = { io: t => t < .5 ? 4 * t * t * t : 1 - (-2 * t + 2) ** 3 / 2, out: t => 1 - (1 - t) ** 3, in: t => t * t, lin: t => t, back: t => 1 + 2.7 * (t - 1) ** 3 + 1.7 * (t - 1) ** 2 };
export const tween = (d, f, e = ease.io, delay = 0) => new Promise(res => tw.add({ t: -delay, d, f, e, res }));
export const wait = s => tween(s, () => {});
export const runTweens = dt => { for (const w of tw) { w.t += dt; if (w.t < 0) continue; const k = clamp(w.t / w.d); w.f(w.e(k), k); if (k >= 1) { tw.delete(w); w.res(); } } };

// ---- materials ----
/** Standard material with vertex colours, a soft sky-coloured rim and optional wind. */
export function toy({ rough = .55, metal = 0, rim = .35, wind = 0, flat = false, emissive = 0x000000, glow = 1, side } = {}) {
  const m = new THREE.MeshStandardMaterial({ vertexColors: true, roughness: rough, metalness: metal, flatShading: flat, emissive, emissiveIntensity: glow });
  if (side) m.side = side;
  m.onBeforeCompile = s => {
    s.uniforms.uTime = U.time;
    if (wind) s.vertexShader = s.vertexShader.replace('#include <common>', '#include <common>\nuniform float uTime;').replace('#include <begin_vertex>', `#include <begin_vertex>
      #ifdef USE_INSTANCING
      vec2 ip = instanceMatrix[3].xz;
      #else
      vec2 ip = modelMatrix[3].xz;
      #endif
      float sw = max(0., position.y - .4) * ${wind.toFixed(3)};
      transformed.x += sin(uTime * 1.3 + ip.x * .3 + position.y) * sw; transformed.z += cos(uTime * 1.1 + ip.y * .3 + position.x) * sw * .7;`);
    s.fragmentShader = s.fragmentShader.replace('#include <opaque_fragment>', `
      float rimF = pow(1. - saturate(dot(normalize(vViewPosition), normal)), 3.);
      outgoingLight += rimF * ${rim.toFixed(3)} * (diffuseColor.rgb * .7 + .3) * ambientLightColor;
      #include <opaque_fragment>`);
  };
  m.customProgramCacheKey = () => `toy${rim}${wind}`;
  return m;
}
export const MAT = { toy: toy(), shiny: toy({ rough: .24, rim: .5 }), leaf: toy({ rough: .85, rim: .5, wind: .035 }), rock: toy({ rough: .95, flat: true, rim: .2 }), gold: toy({ rough: .22, metal: .85, rim: .5 }) };

// ---- geometry ----
export function paint(g, color) {
  g = g.index ? g.toNonIndexed() : g; g.deleteAttribute('uv');
  const c = new THREE.Color(color), n = g.attributes.position.count, a = new Float32Array(n * 3);
  for (let i = 0; i < n; i++) a.set([c.r, c.g, c.b], i * 3);
  g.setAttribute('color', new THREE.BufferAttribute(a, 3)); return g;
}
/** Collects painted primitives into one draw call. */
export class Builder {
  constructor() { this.parts = []; }
  add(g, color, x = 0, y = 0, z = 0, ry = 0, rx = 0, rz = 0, s = 1) {
    g = paint(g, color);
    const m = new THREE.Matrix4().compose(new THREE.Vector3(x, y, z), new THREE.Quaternion().setFromEuler(new THREE.Euler(rx, ry, rz, 'YXZ')), typeof s === 'number' ? new THREE.Vector3(s, s, s) : new THREE.Vector3(...s));
    this.parts.push(g.applyMatrix4(m)); return this;
  }
  box(w, h, d, c, x, y, z, ry = 0, r = .08, rx = 0, rz = 0) { return this.add(new RoundedBoxGeometry(w, h, d, 2, Math.min(r, w / 2.1, h / 2.1, d / 2.1)), c, x, y, z, ry, rx, rz); }
  cyl(r1, r2, h, c, x, y, z, seg = 24, ry = 0, rx = 0, rz = 0) { return this.add(new THREE.CylinderGeometry(r1, r2, h, seg), c, x, y, z, ry, rx, rz); }
  cone(r, h, c, x, y, z, seg = 24, rx = 0, rz = 0) { return this.add(new THREE.ConeGeometry(r, h, seg), c, x, y, z, 0, rx, rz); }
  sph(r, c, x, y, z, s = 1, d = 3) { return this.add(new THREE.SphereGeometry(r, Math.round(8 * d), Math.round(6 * d)), c, x, y, z, 0, 0, 0, s); }
  torus(r, t, c, x, y, z, rx = Math.PI / 2, ry = 0) { return this.add(new THREE.TorusGeometry(r, t, r < .5 ? 6 : 8, r < .5 ? 20 : r > 5 ? 72 : 30), c, x, y, z, ry, rx); }
  geo(g, x = 0, y = 0, z = 0, ry = 0, s = 1) { this.parts.push(g.clone().applyMatrix4(new THREE.Matrix4().compose(new THREE.Vector3(x, y, z), new THREE.Quaternion().setFromAxisAngle(new THREE.Vector3(0, 1, 0), ry), new THREE.Vector3(s, s, s)))); return this; }
  done() { return mergeGeometries(this.parts); }
  mesh(mat = MAT.toy, shadow = true) { const m = new THREE.Mesh(this.done(), mat); m.castShadow = shadow; m.receiveShadow = true; return m; }
}

// The app's Staunton profiles (android/core/board3d/ChessSet.kt): 1 unit = one square.
const BASE = [0, 0, .37, 0, .385, .02, .385, .05, .36, .075, .34, .085, .34, .11, .31, .125];
const PROFILE = {
  1: [[.31, .125, .25, .15, .19, .19, .14, .25, .115, .32, .17, .35, .17, .37, .11, .39, 0, .40]],
  2: [[.31, .125, .28, .14, .26, .16, .24, .17], [0, .17]],
  3: [[.31, .125, .25, .15, .18, .2, .13, .28, .11, .4, .2, .44, .2, .46, .11, .48, .15, .53, .18, .6, .16, .68, .1, .75, .04, .8, 0, .81]],
  4: [[.31, .125, .26, .15, .22, .2, .2, .3, .2, .48, .22, .53, .27, .57, .27, .64], [.21, .64, .21, .6, 0, .6]],
  5: [[.31, .125, .26, .15, .19, .21, .14, .3, .115, .48, .22, .53, .22, .55, .13, .58, .16, .68, .21, .8, .235, .85], [.17, .85, .1, .9, 0, .92]],
  6: [[.31, .125, .26, .15, .2, .21, .15, .3, .125, .52, .23, .57, .23, .59, .14, .62, .17, .72, .21, .86, .215, .9], [.15, .9, .1, .95, 0, .965]],
};
// The set you play with: no faces, bigger heads, one unmistakable top per piece.
const PLAY = {
  1: [[.33, .12, .24, .15, .16, .21, .12, .3, .2, .34, .2, .37, .1, .39, 0, .4]],
  2: [[.34, .12, .31, .15, .29, .18, .27, .2], [0, .2]],
  3: [[.34, .12, .24, .16, .15, .24, .12, .42, .23, .47, .23, .5, .12, .53, .2, .62, .22, .72, .16, .84, .06, .95, 0, .97]],
  4: [[.35, .12, .29, .16, .235, .24, .22, .5, .24, .54, .33, .58, .33, .66], [.24, .66, .24, .6, 0, .6]],
  5: [[.35, .12, .26, .16, .17, .25, .125, .52, .25, .58, .25, .61, .13, .65, .17, .8, .31, 1], [.24, 1, .13, .93, 0, .93]],
  6: [[.35, .12, .27, .16, .19, .25, .15, .54, .27, .6, .27, .64, .16, .68, .19, .82, .27, .97, .25, 1.02, .1, 1.08, 0, 1.09]],
};
/** One merged mesh for a playable piece. `trim` picks out the parts that tell pieces apart. */
export function playGeo(type, color, trim, seg = 28) {
  const key = ['play', type, color, trim, seg].join(); if (cache.has(key)) return cache.get(key); const [tail, end = []] = PLAY[type], b = new Builder(), q = seg > 20 ? 2.4 : 1.3;
  b.add(new THREE.LatheGeometry([...v2(BASE), ...new THREE.SplineCurve(v2(tail)).getPoints(seg > 20 ? 26 : 12), ...v2(end)].map(p => new THREE.Vector2(Math.max(0, p.x), p.y)), seg), color).torus(.355, .03, trim, 0, .075, 0);
  if (type === 1) b.sph(.185, color, 0, .53, 0, 1, q);
  if (type === 3) b.sph(.07, trim, 0, 1, 0, 1, q * .7).add(new THREE.TorusGeometry(.198, .024, 8, 28), trim, 0, .73, 0, 0, Math.PI / 2 + .75).torus(.215, .028, trim, 0, .485, 0);
  if (type === 4) { b.cyl(.235, .235, .02, trim, 0, .605, 0, seg); for (let i = 0; i < 4; i++) { const a = (i + .5) / 2 * Math.PI; b.box(.24, .16, .12, color, Math.sin(a) * .265, .72, Math.cos(a) * .265, a, .025); } }
  if (type === 5) { b.torus(.235, .028, trim, 0, .595, 0).sph(.1, trim, 0, 1.02, 0, 1, q); for (let i = 0; i < 8; i++) { const a = i / 4 * Math.PI; b.cone(.075, .2, color, Math.sin(a) * .28, 1.05, Math.cos(a) * .28, 10).sph(.055, trim, Math.sin(a) * .285, 1.16, Math.cos(a) * .285, 1, q * .6); } }
  if (type === 6) b.torus(.255, .03, trim, 0, .62, 0).box(.12, .46, .1, trim, 0, 1.3, 0, 0, .02).box(.38, .12, .1, trim, 0, 1.35, 0, 0, .02);
  if (type === 2) {
    const c = new THREE.CatmullRomCurve3(v2([-.22, .15, .22, .15, .19, .25, .11, .34, .12, .42, .24, .47, .35, .52, .4, .59, .35, .67, .2, .76, .13, .84, .1, .98, .02, .89, -.08, .86, -.18, .76, -.24, .62, -.27, .46, -.27, .28]).map(p => new THREE.Vector3(p.x, p.y, 0)), true), ex = (pts, depth, bv) => new THREE.ExtrudeGeometry(new THREE.Shape(pts), { depth, bevelThickness: bv, bevelSize: bv * .7, bevelSegments: seg > 20 ? 3 : 1, curveSegments: 4 }).translate(0, 0, -depth / 2);
    b.add(ex(c.getPoints(seg > 20 ? 48 : 24).map(p => new THREE.Vector2(p.x, p.y)), .2, .06), color, 0, 0, 0, -Math.PI / 2);
    for (let i = 0; i < 5; i++) b.box(.1, .15, .13, trim, 0, .84 - i * .125, -.13 - Math.sin((i + .6) / 5 * 2.2) * .13, 0, .03, .5 - i * .16); for (const s of [-1, 1]) b.sph(.04, color === '#f4e3c1' ? '#1c1230' : trim, s * .163, .7, .15, [.6, 1.1, 1], 1.4);
  }
  const g = b.done(); cache.set(key, g); return g;
}
/** Ink line around a piece, so it stands off any square: the same mesh, swollen and seen from behind. */
export const INK = new THREE.MeshBasicMaterial({ color: '#1c1230', side: THREE.BackSide }); INK.onBeforeCompile = s => { s.vertexShader = s.vertexShader.replace('#include <begin_vertex>', 'vec3 transformed = position + normalize(normal) * .022;'); };
const v2 = a => { const o = []; for (let i = 0; i < a.length; i += 2) o.push(new THREE.Vector2(a[i], a[i + 1])); return o; };
const FACE = { 1: [.485, .128, .85], 3: [.62, .176, 1], 4: [.42, .2, 1.15], 5: [.72, .175, 1], 6: [.76, .182, 1] };
const cache = new Map();
/** One merged, painted mesh per piece. mood: 0 calm, 1 fierce, 2 stately. Faces look along +z. */
export function pieceGeo(type, color, { face = true, mood = 0, seg = 32, trim } = {}) {
  const key = [type, color, face, mood, seg, trim].join(); if (cache.has(key)) return cache.get(key);
  const [tail, end = []] = PROFILE[type], b = new Builder();
  const pts = [...v2(BASE), ...new THREE.SplineCurve(v2(tail)).getPoints(seg > 30 ? 30 : seg > 20 ? 20 : 12), ...v2(end)].map(p => new THREE.Vector2(Math.max(0, p.x), p.y));
  b.add(new THREE.LatheGeometry(pts, seg), color);
  const t = trim || color;
  if (type === 1) b.sph(.135, color, 0, .48, 0, 1, seg > 20 ? 3 : 2);
  if (type === 3) b.sph(.05, t, 0, .84, 0, 1, 1.5);
  if (type === 4) for (let i = 0; i < 6; i++) b.box(.11, .1, .08, color, Math.sin(i / 3 * Math.PI) * .235, .68, Math.cos(i / 3 * Math.PI) * .235, i / 3 * Math.PI, .02);
  if (type === 5) { b.sph(.065, t, 0, .985, 0, 1, 2); for (let i = 0; i < 9; i++) b.sph(.034, t, Math.sin(i / 4.5 * Math.PI) * .215, .875, Math.cos(i / 4.5 * Math.PI) * .215, 1, seg > 24 ? 1 : .6); }
  if (type === 6) b.box(.06, .22, .055, t, 0, 1.06, 0, 0, .015).box(.17, .06, .055, t, 0, 1.08, 0, 0, .015);
  if (type === 2) {
    const c = new THREE.CatmullRomCurve3(v2([-.2, .13, .2, .13, .17, .22, .1, .3, .12, .38, .22, .46, .31, .52, .335, .58, .29, .635, .16, .7, .1, .76, .085, .87, .02, .8, -.06, .78, -.14, .7, -.19, .58, -.22, .44, -.23, .28]).map(p => new THREE.Vector3(p.x, p.y, 0)), true);
    const g = new THREE.ExtrudeGeometry(new THREE.Shape(c.getPoints(seg > 30 ? 70 : seg > 20 ? 40 : 24).map(p => new THREE.Vector2(p.x, p.y))), { depth: .13, bevelThickness: .055, bevelSize: .035, bevelSegments: seg > 30 ? 5 : 2, curveSegments: 4 });
    b.add(g.translate(0, 0, -.065), color, 0, 0, 0, -Math.PI / 2);
    if (face) for (const s of [-1, 1]) b.sph(.042, '#1d1230', s * .115, .635, .13, [.5, 1.2, 1], 2).sph(.015, '#ffffff', s * .135, .655, .145, 1, 1).sph(.022, '#ff9d8f', s * .115, .55, .2, [.4, .7, 1], 1);
  } else if (face) {
    const e = seg > 24 ? 2 : seg > 20 ? 1.4 : 1, [y, r, k] = FACE[type], dx = .058 * k, z = Math.sqrt(r * r - dx * dx);
    for (const s of [-1, 1]) {
      b.sph(.027 * k, '#1d1230', s * dx, y, z - .004, [1, 1.45, .55], e).sph(.0095 * k, '#ffffff', s * dx + .009 * k, y + .015 * k, z + .012, 1, .7);
      const cx = dx * 1.75; b.sph(.02 * k, '#ff9d8f', s * cx, y - .036 * k, Math.sqrt(Math.max(.001, r * r - cx * cx)) - .006, [1.1, .6, .5], 1);
      if (mood) b.box(.06 * k, .016, .02, '#1d1230', s * dx, y + (mood === 1 ? .056 : .064) * k, z + .008, 0, .006, 0, s * (mood === 1 ? .42 : -.16));
    }
    b.add(new THREE.TorusGeometry(.016 * k, .0045 * k, 4, 8, Math.PI), '#1d1230', 0, y - .034 * k, r + .002, 0, 0, Math.PI);
  }
  const g = b.done(); cache.set(key, g); return g;
}
export function piece(type, color, opt) { const m = new THREE.Mesh(pieceGeo(type, color, opt), MAT.shiny); m.castShadow = m.receiveShadow = true; return m; }

// ---- particles: one pool of instanced puffs ----
const dot = (() => { const c = document.createElement('canvas'); c.width = c.height = 64; const x = c.getContext('2d'), g = x.createRadialGradient(32, 32, 0, 32, 32, 32); g.addColorStop(0, '#fff'); g.addColorStop(.55, 'rgba(255,255,255,.9)'); g.addColorStop(1, 'rgba(255,255,255,0)'); x.fillStyle = g; x.fillRect(0, 0, 64, 64); return new THREE.CanvasTexture(c); })();
export class Puffs {
  constructor(scene, max = 420, additive = false) {
    this.max = max; this.i = 0; this.p = Array.from({ length: max }, () => ({ life: 0 }));
    const g = this.g = new THREE.BufferGeometry();
    this.pos = new Float32Array(max * 3); this.col = new Float32Array(max * 4); this.size = new Float32Array(max);
    g.setAttribute('position', new THREE.BufferAttribute(this.pos, 3)); g.setAttribute('aCol', new THREE.BufferAttribute(this.col, 4)); g.setAttribute('aSize', new THREE.BufferAttribute(this.size, 1));
    this.u = { map: { value: dot }, h: { value: 800 } };
    const m = new THREE.ShaderMaterial({ uniforms: this.u, transparent: true, depthWrite: false, blending: additive ? THREE.AdditiveBlending : THREE.NormalBlending,
      vertexShader: 'attribute vec4 aCol; attribute float aSize; uniform float h; varying vec4 vC; void main(){ vC=aCol; vec4 p=modelViewMatrix*vec4(position,1.); gl_Position=projectionMatrix*p; gl_PointSize=aSize*h/max(.1,-p.z); }',
      fragmentShader: 'uniform sampler2D map; varying vec4 vC; void main(){ vec4 t=texture2D(map,gl_PointCoord); gl_FragColor=vec4(vC.rgb,vC.a*t.a); if(gl_FragColor.a<.01) discard; \n#include <tonemapping_fragment>\n#include <colorspace_fragment>\n}' });
    this.mesh = new THREE.Points(g, m); this.mesh.frustumCulled = false; this.mesh.renderOrder = 5; scene.add(this.mesh);
  }
  emit(n, x, y, z, o = {}) {
    const { col = '#ffffff', speed = 3, up = 2, size = .5, life = .7, grav = -4, spread = .3, grow = 1.4 } = o;
    for (let k = 0; k < n; k++) {
      const c = new THREE.Color(Array.isArray(col) ? col[Math.random() * col.length | 0] : col), a = Math.random() * 6.283, v = speed * (.4 + Math.random() * .8);
      this.p[this.i] = { x: x + (Math.random() - .5) * spread, y: y + (Math.random() - .5) * spread, z: z + (Math.random() - .5) * spread, vx: Math.cos(a) * v, vy: up * (.4 + Math.random()), vz: Math.sin(a) * v, r: c.r, g: c.g, b: c.b, life, max: life * (.7 + Math.random() * .6), size: size * (.6 + Math.random() * .8), grav, grow };
      this.i = (this.i + 1) % this.max;
    }
  }
  update(dt, h) {
    this.u.h.value = h;
    this.p.forEach((q, i) => {
      if (q.life <= 0) { this.size[i] = 0; return; }
      q.life -= dt; q.vy += q.grav * dt; const f = 1 - 1.6 * dt; q.vx *= f; q.vz *= f; q.x += q.vx * dt; q.y += q.vy * dt; q.z += q.vz * dt;
      const k = clamp(q.life / q.max); this.pos.set([q.x, q.y, q.z], i * 3); this.col.set([q.r, q.g, q.b, Math.min(1, k * 2)], i * 4); this.size[i] = q.size * mix(q.grow, 1, k);
    });
    for (const a of ['position', 'aCol', 'aSize']) this.g.attributes[a].needsUpdate = true;
  }
}

// ---- sound: everything is synthesised ----
export const Sound = {
  on: true, ctx: null,
  start() {
    if (this.ctx) return this.ctx.resume?.();
    try {
      const C = window.AudioContext || window.webkitAudioContext, c = this.ctx = new C();
      this.out = c.createGain(); this.out.gain.value = .5; this.out.connect(c.destination);
      this.echo = c.createDelay(1); this.echo.delayTime.value = .27; const fb = c.createGain(); fb.gain.value = .32; const lp = c.createBiquadFilter(); lp.frequency.value = 2200;
      this.echo.connect(lp).connect(fb).connect(this.echo); fb.connect(this.out);
      const n = c.createBuffer(1, c.sampleRate, c.sampleRate), d = n.getChannelData(0); for (let i = 0; i < d.length; i++) d[i] = Math.random() * 2 - 1; this.noise = n;
      this.next = c.currentTime + .3; this.step = 0; setInterval(() => this.music(), 120);
    } catch { this.ctx = null; }
  },
  set(on) { this.on = on; if (this.ctx) this.out.gain.setTargetAtTime(on ? .5 : 0, this.ctx.currentTime, .1); },
  tone(f, { t = 0, d = .2, v = .2, type = 'triangle', to, wet = .3 } = {}) {
    if (!this.ctx || !this.on) return; const c = this.ctx, s = c.currentTime + t, o = c.createOscillator(), g = c.createGain();
    o.type = type; o.frequency.setValueAtTime(f, s); if (to) o.frequency.exponentialRampToValueAtTime(to, s + d);
    g.gain.setValueAtTime(0, s); g.gain.linearRampToValueAtTime(v, s + .008); g.gain.exponentialRampToValueAtTime(.0008, s + d);
    o.connect(g); g.connect(this.out); const w = c.createGain(); w.gain.value = wet; g.connect(w).connect(this.echo); o.start(s); o.stop(s + d + .05);
  },
  hiss(d = .15, v = .15, f = 1200, q = 1, t = 0) {
    if (!this.ctx || !this.on) return; const c = this.ctx, s = c.currentTime + t, b = c.createBufferSource(), g = c.createGain(), l = c.createBiquadFilter();
    b.buffer = this.noise; l.type = 'bandpass'; l.frequency.value = f; l.Q.value = q; g.gain.setValueAtTime(v, s); g.gain.exponentialRampToValueAtTime(.001, s + d); b.connect(l).connect(g).connect(this.out); b.start(s, Math.random() * .5, d + .05);
  },
  hop() { this.tone(330, { to: 620, d: .13, v: .12, wet: .1 }); }, hop2() { this.tone(520, { to: 980, d: .16, v: .12 }); },
  step1() { this.hiss(.05, .05, 900 + Math.random() * 500, 1.5); this.tone(190 + Math.random() * 40, { d: .05, v: .035, wet: 0 }); },
  land() { this.tone(140, { to: 70, d: .12, v: .2, wet: 0 }); this.hiss(.08, .08, 600); },
  coin(n = 0) { const f = 880 * 2 ** ([0, 2, 4, 7, 9, 12][n % 6] / 12); this.tone(f, { d: .12, v: .12 }); this.tone(f * 1.5, { t: .07, d: .3, v: .12 }); },
  tap() { this.tone(660, { d: .06, v: .1, wet: .1 }); },
  move() { this.tone(210, { to: 120, d: .1, v: .4, wet: .1 }); this.hiss(.04, .25, 1800, .7); },
  take() { this.tone(160, { to: 60, d: .2, v: .5, wet: .2 }); this.hiss(.16, .3, 900, .6); this.tone(900, { to: 200, t: .03, d: .2, v: .1, type: 'square' }); },
  check() { [660, 830].forEach((f, i) => this.tone(f, { t: i * .09, d: .25, v: .16, type: 'square' })); },
  hold() { this.tone(300, { d: .5, v: .16, type: 'sine' }); this.tone(318, { d: .5, v: .16, type: 'sine' }); },
  good() { [523, 659, 784, 1047].forEach((f, i) => this.tone(f, { t: i * .07, d: .35, v: .15 })); },
  win() { [392, 523, 659, 784, 1047, 1319].forEach((f, i) => this.tone(f, { t: i * .1, d: .6, v: .2 })); }, lose() { [440, 392, 330, 262].forEach((f, i) => this.tone(f, { t: i * .16, d: .5, v: .16 })); },
  splash() { this.hiss(.4, .3, 700, .5); }, whoosh() { this.hiss(.9, .28, 500, .6); this.tone(180, { to: 700, d: .7, v: .12, type: 'sine' }); }, neigh() { [600, 760, 520, 680, 430].forEach((f, i) => this.tone(f, { to: f * .85, t: i * .06, d: .09, v: .1, type: 'sawtooth' })); },
  // A soft kalimba loop over four chords.
  music() {
    const c = this.ctx; if (!c || !this.on || document.hidden) { if (c) this.next = Math.max(this.next, c.currentTime + .1); return; }
    while (this.next < c.currentTime + .3) {
      const chords = [[0, 4, 7, 11, 14], [9, 12, 16, 19, 23], [5, 9, 12, 16, 19], [7, 11, 14, 17, 21]], bar = Math.floor(this.step / 16), ch = chords[bar % 4], i = this.step % 16, t = this.next - c.currentTime, f = n => 261.63 * 2 ** (n / 12);
      if (i === 0) { this.tone(f(ch[0] - 24), { t, d: 1.8, v: .1, type: 'sine', wet: 0 }); for (const n of ch.slice(1, 4)) this.tone(f(n - 12), { t, d: 2.6, v: .018, type: 'sine' }); }
      if ([0, 3, 6, 8, 11, 14].includes(i) && Math.random() < .82) this.tone(f(ch[(i * 7 + bar) % 5] + (Math.random() < .25 ? 12 : 0)), { t, d: .55, v: .045, wet: .5 });
      if (i % 8 === 4) this.hiss(.04, .012, 6000, 2, t);
      this.step++; this.next += .16;
    }
  },
};
