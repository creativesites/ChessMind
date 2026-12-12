{

const T = THREE, $ = s => document.querySelector(s), $$ = s => [...document.querySelectorAll(s)];
T.ColorManagement.legacyMode = false;
const RM = matchMedia('(prefers-reduced-motion: reduce)').matches;
const ease = p => p < .5 ? 4*p*p*p : 1 - ((-2*p+2)**3)/2;
const tweens = [];
function tween(ms, fn, done) { tweens.push({ t0: performance.now(), ms: RM ? 1 : ms, fn, done }); }
let toastT;
function toast(msg) { const t = $('#toast'); t.textContent = msg; t.classList.add('on'); clearTimeout(toastT); toastT = setTimeout(() => t.classList.remove('on'), 2400); }

/* ---------- materials ---------- */
function marbleTex() {
  const c = document.createElement('canvas'); c.width = c.height = 512; const x = c.getContext('2d');
  x.fillStyle = '#EEE9E1'; x.fillRect(0, 0, 512, 512);
  for (let i = 0; i < 26; i++) {
    x.strokeStyle = `rgba(${90 + Math.random()*40},${95 + Math.random()*40},${110 + Math.random()*40},${.08 + Math.random()*.22})`;
    x.lineWidth = .6 + Math.random()*2.2; x.beginPath();
    let px = Math.random()*512, py = 0; x.moveTo(px, py);
    while (py < 512) { px += (Math.random() - .45) * 40; py += 14 + Math.random()*20; x.lineTo(px, py); }
    x.stroke();
  }
  const t = new T.CanvasTexture(c); t.encoding = T.sRGBEncoding; t.wrapS = t.wrapT = T.RepeatWrapping; return t;
}
const M = {
  ivory: new T.MeshPhysicalMaterial({ color: 0xE2D3B8, roughness: .34, clearcoat: 1, clearcoatRoughness: .14 }),
  obsid: new T.MeshPhysicalMaterial({ color: 0x121317, roughness: .18, metalness: .05, clearcoat: 1, clearcoatRoughness: .06 }),
  oxblood: new T.MeshPhysicalMaterial({ color: 0x8A1C24, roughness: .24, clearcoat: 1, clearcoatRoughness: .05 }),
  marble: new T.MeshPhysicalMaterial({ map: marbleTex(), roughness: .22, clearcoat: .8, clearcoatRoughness: .1 }),
  brass: new T.MeshStandardMaterial({ color: 0xD7AE62, metalness: 1, roughness: .24 }),
  jade: new T.MeshPhysicalMaterial({ color: 0x2C8A66, roughness: .16, clearcoat: 1, transmission: .35, thickness: 1.2, ior: 1.6 }),
  glass: new T.MeshPhysicalMaterial({ color: 0xD9E2FF, roughness: .03, transmission: 1, thickness: 1.4, ior: 1.5, iridescence: 1, iridescenceIOR: 1.35, iridescenceThicknessRange: [200, 600], clearcoat: 1 }),
  gold: new T.MeshStandardMaterial({ color: 0xD9B46A, metalness: 1, roughness: .28 }),
  frame: new T.MeshPhysicalMaterial({ color: 0x101116, roughness: .32, metalness: .2, clearcoat: 1, clearcoatRoughness: .2 }),
  light: new T.MeshPhysicalMaterial({ color: 0xD9CBB0, roughness: .42, clearcoat: .35, clearcoatRoughness: .3 }),
  dark: new T.MeshPhysicalMaterial({ color: 0x23463A, roughness: .3, clearcoat: .6, clearcoatRoughness: .2 }),
  pedestal: new T.MeshPhysicalMaterial({ color: 0x0A0B0E, roughness: .18, metalness: .3, clearcoat: 1 })
};

const ENV = { ivory:.4, obsid:.45, oxblood:.45, marble:.45, brass:.9, jade:.55, glass:1, gold:.8, frame:.25, light:.28, dark:.22, pedestal:.3 };
for (const k in ENV) M[k].envMapIntensity = ENV[k];

/* ---------- piece geometry ---------- */
const BASE = [[0,0],[.37,0],[.385,.02],[.385,.05],[.36,.075],[.34,.085],[.34,.11],[.31,.125]];
function smooth(pts, n = 70) { return new T.SplineCurve(pts.map(p => new T.Vector2(p[0], p[1]))).getPoints(n).map(v => [Math.max(0, v.x), v.y]); }
function lathe(pts) { return new T.LatheGeometry(pts.map(p => new T.Vector2(p[0], p[1])), 64); }
const sph = (r, y) => { const g = new T.SphereGeometry(r, 40, 24); g.translate(0, y, 0); return g; };
const box = (w, h, d, x, y, z, ry = 0) => { const g = new T.BoxGeometry(w, h, d); if (ry) g.rotateY(ry); g.translate(x, y, z); return g; };
const GEO = {};
GEO.P = [lathe([...BASE, ...smooth([[.31,.125],[.25,.15],[.19,.19],[.14,.25],[.115,.32],[.17,.35],[.17,.37],[.11,.39],[0,.40]])]), sph(.125, .475)];
GEO.R = [lathe([...BASE, ...smooth([[.31,.125],[.26,.15],[.22,.2],[.2,.3],[.2,.48],[.22,.53],[.27,.57],[.27,.64]]), [.21,.64],[.21,.6],[0,.6]])];
for (let i = 0; i < 6; i++) { const a = i / 6 * Math.PI * 2; GEO.R.push(box(.1, .085, .07, Math.sin(a)*.24, .68, Math.cos(a)*.24, a)); }
GEO.B = [lathe([...BASE, ...smooth([[.31,.125],[.25,.15],[.18,.2],[.13,.28],[.11,.4],[.2,.44],[.2,.46],[.11,.48],[.15,.53],[.18,.6],[.16,.68],[.1,.75],[.04,.8],[0,.81]])]), sph(.048, .84)];
GEO.Q = [lathe([...BASE, ...smooth([[.31,.125],[.26,.15],[.19,.21],[.14,.3],[.115,.48],[.22,.53],[.22,.55],[.13,.58],[.16,.68],[.21,.8],[.235,.85]]), [.17,.85],[.1,.9],[0,.92]]), sph(.062, .985)];
for (let i = 0; i < 9; i++) { const a = i / 9 * Math.PI * 2; GEO.Q.push(sph(.032, .875).translate(Math.sin(a)*.215, 0, Math.cos(a)*.215)); }
GEO.K = [lathe([...BASE, ...smooth([[.31,.125],[.26,.15],[.2,.21],[.15,.3],[.125,.52],[.23,.57],[.23,.59],[.14,.62],[.17,.72],[.21,.86],[.215,.9]]), [.15,.9],[.1,.95],[0,.965]]), box(.055, .22, .055, 0, 1.06, 0), box(.16, .055, .055, 0, 1.08, 0)];
(() => {
  const s = new T.Shape(), p = [[-.2,.13],[.2,.13],[.17,.22],[.1,.3],[.12,.38],[.22,.46],[.31,.52],[.335,.58],[.29,.635],[.16,.7],[.1,.76],[.085,.87],[.02,.8],[-.06,.78],[-.14,.7],[-.19,.58],[-.22,.44],[-.23,.28]];
  s.moveTo(p[0][0], p[0][1]); s.splineThru(p.slice(1).map(q => new T.Vector2(q[0], q[1]))); s.lineTo(p[0][0], p[0][1]);
  const g = new T.ExtrudeGeometry(s, { depth: .15, bevelEnabled: true, bevelThickness: .04, bevelSize: .03, bevelSegments: 5, curveSegments: 40 });
  g.translate(0, 0, -.075); g.rotateY(Math.PI);
  GEO.N = [lathe([...BASE, ...smooth([[.31,.125],[.28,.14],[.26,.16],[.24,.17]]), [0,.17]]), g, sph(.028, .66).translate(-.13, 0, .1), sph(.028, .66).translate(-.13, 0, -.1)];
})();
function piece(type, mat, eyes) {
  const g = new T.Group();
  GEO[type].forEach((geo, i) => {
    const m = new T.Mesh(geo, type === 'N' && i > 1 ? M.obsid : mat);
    if (type === 'N' && i > 1 && mat === M.obsid) m.material = M.gold;
    m.castShadow = true; m.receiveShadow = true; g.add(m);
  });
  return g;
}

/* ---------- glow sprite ---------- */
const glowTex = (() => { const c = document.createElement('canvas'); c.width = c.height = 128; const x = c.getContext('2d'); const gr = x.createRadialGradient(64,64,0,64,64,64); gr.addColorStop(0,'rgba(255,255,255,1)'); gr.addColorStop(.25,'rgba(255,255,255,.55)'); gr.addColorStop(1,'rgba(255,255,255,0)'); x.fillStyle = gr; x.fillRect(0,0,128,128); return new T.CanvasTexture(c); })();
function glow(color, s) { const sp = new T.Sprite(new T.SpriteMaterial({ map: glowTex, color, blending: T.AdditiveBlending, depthWrite: false, transparent: true })); sp.scale.set(s, s, s); return sp; }

/* ---------- renderer helpers ---------- */
const views = [];
function mkRenderer(el, opts = {}) {
  const r = new T.WebGLRenderer({ antialias: true, alpha: true, preserveDrawingBuffer: !!opts.keep });
  r.setPixelRatio(Math.min(devicePixelRatio, 2));
  r.outputEncoding = T.sRGBEncoding; r.toneMapping = T.ACESFilmicToneMapping; r.toneMappingExposure = .92;
  r.shadowMap.enabled = true; r.shadowMap.type = T.PCFSoftShadowMap;
  if (el) el.appendChild(r.domElement);
  return r;
}
function envFor(r) { const pm = new T.PMREMGenerator(r); const t = pm.fromScene(new T.RoomEnvironment(), .04).texture; pm.dispose(); return t; }

/* ---------- opponents ---------- */
const OPP = [
  { id:'ada', name:'Ada Lindqvist', elo:1100, style:'The Defender', p:'R', mat:'jade', acc:'#4FD1A1', sp:'rgba(79,209,161,.18)', desc:'Builds fortresses and waits for you to overreach. Patience beats her; hurry and she counterattacks.', st:[3,5,9,8], rec:[2,3,1], note:'You trade queens early against her, then struggle to break through.' },
  { id:'elena', name:'Elena Voss', elo:1150, style:'The Strategist', p:'B', mat:'marble', acc:'#A9C2EE', sp:'rgba(169,194,238,.18)', desc:'Quiet moves and long plans. She squeezes with pawn structure rather than tricks.', st:[4,6,8,9], rec:[3,2,0], note:'Your bishops often end up behind your own pawns.' },
  { id:'tomasz', name:'Tomasz Král', elo:1200, style:'The Tactician', p:'N', mat:'brass', acc:'#E6C27A', sp:'rgba(230,194,122,.20)', desc:'Hunts for forks, pins and loose pieces on every single move.', st:[6,9,5,5], rec:[1,3,0], note:'Loose pieces. He found one in 3 of your 4 games.' },
  { id:'marco', name:'Marco Reyes', elo:1250, style:'The Aggressor', p:'Q', mat:'oxblood', acc:'#FF7D5C', sp:'rgba(255,107,87,.22)', desc:'Throws pawns at your king early and dares you to defend accurately under pressure.', st:[9,7,3,4], rec:[2,3,1], note:'You castle after move 12 in 5 of 6 games. He has started to aim at your king sooner.' },
  { id:'iris', name:'Iris Okafor', elo:1300, style:'The Creative', p:'K', mat:'glass', acc:'#C3B4FF', sp:'rgba(195,180,255,.18)', desc:'Unusual but sound ideas that pull you out of familiar patterns.', st:[7,7,6,6], rec:[0,1,0], note:'One game together. Iris hasn’t read you yet.' }
];
const portraits = {};
function makePortraits() {
  const r = mkRenderer(null, { keep: true }); r.setPixelRatio(1); r.setSize(256, 256);
  const sc = new T.Scene(); sc.environment = envFor(r);
  const cam = new T.PerspectiveCamera(24, 1, .1, 50);
  const key = new T.DirectionalLight(0xffffff, 1.6); key.position.set(-3, 5, 4); sc.add(key);
  const rim = new T.DirectionalLight(0xffe2b0, 2.2); rim.position.set(3, 3, -4); sc.add(rim);
  const shot = (type, mat, id, bg) => {
    const g = piece(type, mat); g.rotation.y = type === 'N' ? -.5 : .5; sc.add(g);
    const h = { P:.6, R:.72, N:.86, B:.86, Q:1.04, K:1.12 }[type];
    cam.position.set(0, h * .66, 3.2); cam.lookAt(0, h * .55, 0);
    sc.background = new T.Color(bg);
    r.render(sc, cam); portraits[id] = r.domElement.toDataURL('image/png'); sc.remove(g);
  };
  OPP.forEach(o => shot(o.p, M[o.mat], o.id, 0x121419));
  shot('K', M.ivory, 'dana', 0x15171e);
  ['P', 'N', 'B', 'R'].forEach(p => shot(p, M.ivory, 'iv' + p, 0x15171e));
  r.dispose(); r.forceContextLoss();
}

/* ---------- Stage (sculpture on pedestal) ---------- */
class Stage {
  constructor(el, o) {
    this.el = el; this.r = mkRenderer(el); this.sc = new T.Scene(); this.sc.environment = envFor(this.r);
    this.cam = new T.PerspectiveCamera(o.fov || 26, 1, .1, 60); this.o = o;
    const spot = new T.SpotLight(0xffffff, 2.2, 30, .42, .6, 1); spot.position.set(1.5, 9, 4); spot.target.position.set(0, .8, 0);
    spot.castShadow = true; spot.shadow.mapSize.set(1024, 1024); spot.shadow.bias = -.0004; this.sc.add(spot, spot.target);
    this.rim = new T.DirectionalLight(0xff7d5c, 2.4); this.rim.position.set(-3, 3, -4); this.sc.add(this.rim);
    this.rim2 = new T.DirectionalLight(0xffe7c2, 1.1); this.rim2.position.set(4, 2, -3); this.sc.add(this.rim2);
    this.sc.add(new T.HemisphereLight(0x9aa4c0, 0x0a0a0a, .25));
    const ped = new T.Group();
    const c1 = new T.Mesh(new T.CylinderGeometry(1.25, 1.36, .5, 96), M.pedestal); c1.position.y = -.25; c1.receiveShadow = true;
    const ringM = new T.Mesh(new T.TorusGeometry(1.285, .02, 12, 128), M.gold); ringM.rotation.x = Math.PI / 2; ringM.position.y = -.06;
    const c2 = new T.Mesh(new T.CylinderGeometry(1.5, 1.6, .18, 96), M.pedestal); c2.position.y = -.59;
    const ringB = new T.Mesh(new T.TorusGeometry(1.55, .015, 12, 128), M.gold); ringB.rotation.x = Math.PI / 2; ringB.position.y = -.5;
    const floor = new T.Mesh(new T.PlaneGeometry(14, 14), new T.ShadowMaterial({ opacity: .55 })); floor.rotation.x = -Math.PI / 2; floor.position.y = -.68; floor.receiveShadow = true;
    ped.add(c1, ringM, c2, ringB, floor); this.sc.add(ped);
    this.halo = glow(0xff7d5c, 5); this.halo.position.set(0, 1.4, -1.6); this.halo.material.opacity = .35; this.sc.add(this.halo);
    this.holder = new T.Group(); this.sc.add(this.holder);
    this.rot = .4; this.vel = 0; this.drag = null;
    const cv = this.r.domElement;
    cv.addEventListener('pointerdown', e => { this.drag = e.clientX; cv.setPointerCapture(e.pointerId); });
    cv.addEventListener('pointermove', e => { if (this.drag == null) return; const d = (e.clientX - this.drag) * .012; this.drag = e.clientX; this.rot += d; this.vel = d; });
    cv.addEventListener('pointerup', () => { this.drag = null; });
    new ResizeObserver(() => this.fit()).observe(el); this.fit();
    views.push(this);
  }
  fit() { const w = this.el.clientWidth, h = this.el.clientHeight; if (!w) return; this.r.setSize(w, h, false); this.cam.aspect = w / h; this.cam.updateProjectionMatrix(); this.cam.position.set(0, 2.05, this.o.dist || 9.6); this.cam.lookAt(0, this.o.look || 1.05, 0); }
  set(o, instant) {
    const make = () => { const g = piece(o.p, M[o.mat]); g.scale.setScalar(2.15); return g; };
    const col = new T.Color(o.acc); this.rim.color.copy(col); this.halo.material.color.copy(col);
    const old = this.cur, nu = make(); this.cur = nu; this.holder.add(nu);
    if (instant || !old) return;
    nu.position.y = -2.6; nu.scale.setScalar(.01);
    tween(700, p => { const e = ease(p); old.position.y = -2.4 * e; old.scale.setScalar(2.15 * (1 - e) + .01); nu.position.y = -2.6 * (1 - e); nu.scale.setScalar(2.15 * e + .01); }, () => this.holder.remove(old));
    this.rot += Math.PI * .6;
  }
  frame(dt, t) {
    if (this.drag == null) { this.vel *= .94; this.rot += this.vel + (RM ? 0 : dt * .25); }
    this.holder.rotation.y = this.rot; this.holder.position.y = RM ? 0 : Math.sin(t * 1.3) * .03;
    this.r.render(this.sc, this.cam);
  }
}

/* ---------- chess logic (demo-grade) ---------- */
const FILES = 'abcdefgh';
const VAL = { P:1, N:3, B:3.2, R:5, Q:9, K:200 };
const NAMES = { P:'pawn', N:'knight', B:'bishop', R:'rook', Q:'queen', K:'king' };
function parseFen(f) { const b = {}; f.split(' ')[0].split('/').forEach((row, i) => { let x = 0; for (const c of row) { if (/\d/.test(c)) x += +c; else { b[FILES[x] + (8 - i)] = (c === c.toUpperCase() ? 'w' : 'b') + c.toUpperCase(); x++; } } }); return b; }
const sqOf = (f, r) => f >= 0 && f < 8 && r >= 1 && r <= 8 ? FILES[f] + r : null;
function gen(b, side) {
  const out = [];
  for (const sq in b) {
    const p = b[sq]; if (p[0] !== side) continue;
    const f = sq.charCodeAt(0) - 97, r = +sq[1], t = p[1];
    const add = to => { if (!to) return false; const q = b[to]; if (q && q[0] === side) return false; out.push({ from: sq, to, piece: p, cap: q || null }); return !q; };
    if (t === 'P') {
      const d = side === 'w' ? 1 : -1, one = sqOf(f, r + d);
      if (one && !b[one]) { out.push({ from: sq, to: one, piece: p, cap: null }); const two = sqOf(f, r + 2 * d); if (r === (side === 'w' ? 2 : 7) && two && !b[two]) out.push({ from: sq, to: two, piece: p, cap: null }); }
      for (const df of [-1, 1]) { const c = sqOf(f + df, r + d); if (c && b[c] && b[c][0] !== side) out.push({ from: sq, to: c, piece: p, cap: b[c] }); }
    } else if (t === 'N') { for (const [a, c] of [[1,2],[2,1],[-1,2],[-2,1],[1,-2],[2,-1],[-1,-2],[-2,-1]]) add(sqOf(f + a, r + c)); }
    else if (t === 'K') { for (let a = -1; a <= 1; a++) for (let c = -1; c <= 1; c++) if (a || c) add(sqOf(f + a, r + c)); }
    else {
      const dirs = []; if (t !== 'B') dirs.push([1,0],[-1,0],[0,1],[0,-1]); if (t !== 'R') dirs.push([1,1],[1,-1],[-1,1],[-1,-1]);
      for (const [a, c] of dirs) for (let k = 1; ; k++) { if (!add(sqOf(f + a * k, r + c * k))) break; }
    }
  }
  return out;
}
function apply(b, m) { const n = { ...b }; delete n[m.from]; let p = m.piece; if (p[1] === 'P' && (m.to[1] === '8' || m.to[1] === '1')) p = p[0] + 'Q'; n[m.to] = p; return n; }
const CENTER = { d4:.25, e4:.25, d5:.25, e5:.25, c3:.1, d3:.08, e3:.08, f3:.1, c6:.1, d6:.08, e6:.08, f6:.1, c4:.1, f4:.08, c5:.1, f5:.08 };
function ev(b) { let s = 0; for (const q in b) { const p = b[q]; let v = VAL[p[1]]; if (p[1] !== 'K') v += (CENTER[q] || 0) * (p[1] === 'Q' ? .2 : 1); if ((p[1] === 'N' || p[1] === 'B') && q[1] !== (p[0] === 'w' ? '1' : '8')) v += .15; s += p[0] === 'w' ? v : -v; } return s; }
const other = s => s === 'w' ? 'b' : 'w';
function nega(b, side, d, a, be) {
  if (d === 0) return side === 'w' ? ev(b) : -ev(b);
  const ms = gen(b, side); if (!ms.length) return 0;
  ms.sort((x, y) => (y.cap ? VAL[y.cap[1]] : 0) - (x.cap ? VAL[x.cap[1]] : 0));
  let best = -1e9;
  for (const m of ms) {
    if (m.cap && m.cap[1] === 'K') return 1000;
    const v = -nega(apply(b, m), other(side), d - 1, -be, -a);
    if (v > best) best = v; if (v > a) a = v; if (a >= be) break;
  }
  return best;
}
function bestMove(b, side, depth, jitter = 0) { let best = null, bv = -1e9; for (const m of gen(b, side)) { const v = -nega(apply(b, m), other(side), depth - 1, -1e9, 1e9) + Math.random() * jitter; if (v > bv) { bv = v; best = m; } } return { m: best, v: bv }; }
function attackersOf(b, sq, side) { return gen(b, side).filter(m => m.to === sq).map(m => m.from); }
function defendersOf(b, sq, side) { const t = { ...b }; t[sq] = other(side) + 'P'; return gen(t, side).filter(m => m.to === sq).map(m => m.from); }
function san(m) { const t = m.piece[1]; return (t === 'P' ? (m.cap ? m.from[0] + 'x' : '') : t + (m.cap ? 'x' : '')) + m.to; }

/* ---------- Board3D ---------- */
const TOP = .06;
const sqPos = (sq, y = TOP) => new T.Vector3(sq.charCodeAt(0) - 97 - 3.5, y, 4.5 - +sq[1]);
function rrect(s, x, y, w, h, r) { s.moveTo(x + r, y); s.lineTo(x + w - r, y); s.quadraticCurveTo(x + w, y, x + w, y + r); s.lineTo(x + w, y + h - r); s.quadraticCurveTo(x + w, y + h, x + w - r, y + h); s.lineTo(x + r, y + h); s.quadraticCurveTo(x, y + h, x, y + h - r); s.lineTo(x, y + r); s.quadraticCurveTo(x, y, x + r, y); }
function coordTex() {
  const c = document.createElement('canvas'); c.width = c.height = 1024; const x = c.getContext('2d');
  x.fillStyle = 'rgba(214,178,108,.9)'; x.font = '600 30px Manrope, sans-serif'; x.textAlign = 'center'; x.textBaseline = 'middle';
  const px = v => (v + 4.65) / 9.3 * 1024;
  for (let f = 0; f < 8; f++) x.fillText(FILES[f], px(f - 3.5), px(4.33));
  for (let r = 1; r <= 8; r++) x.fillText(r, px(-4.33), px(4.5 - r));
  const t = new T.CanvasTexture(c); t.encoding = T.sRGBEncoding; t.anisotropy = 8; return t;
}
class Board3D {
  constructor(el, o) {
    this.el = el; this.o = o; this.r = mkRenderer(el, o); this.sc = new T.Scene(); this.sc.environment = envFor(this.r);
    this.cam = new T.PerspectiveCamera(o.fov || 34, 1, .1, 100);
    this.root = new T.Group(); this.sc.add(this.root);
    const key = new T.SpotLight(0xfff3e0, 1.9, 40, .55, .5, 1); key.position.set(-4, 13, 7); key.target.position.set(0, 0, 0);
    key.castShadow = true; key.shadow.mapSize.set(2048, 2048); key.shadow.bias = -.0003; key.shadow.radius = 4; this.sc.add(key, key.target);
    const rim = new T.DirectionalLight(0xffd89a, .9); rim.position.set(3, 5, -9); this.sc.add(rim);
    this.sc.add(new T.HemisphereLight(0xb7c3e0, 0x0b0b0b, .2));
    // board
    const s = new T.Shape(); rrect(s, -4.65, -4.65, 9.3, 9.3, .42);
    const fg = new T.ExtrudeGeometry(s, { depth: .36, bevelEnabled: true, bevelThickness: .05, bevelSize: .05, bevelSegments: 4, curveSegments: 16 });
    fg.rotateX(-Math.PI / 2); fg.translate(0, -.36, 0);
    const frame = new T.Mesh(fg, M.frame); frame.receiveShadow = true; frame.castShadow = true; this.root.add(frame);
    const lab = new T.Mesh(new T.PlaneGeometry(9.3, 9.3), new T.MeshBasicMaterial({ map: coordTex(), transparent: true, depthWrite: false }));
    lab.rotation.x = -Math.PI / 2; lab.position.y = .052; this.root.add(lab);
    for (const [w, d, x, z] of [[8.2,.035,0,4.08],[8.2,.035,0,-4.08],[.035,8.2,4.08,0],[.035,8.2,-4.08,0]]) { const m = new T.Mesh(new T.BoxGeometry(w, .02, d), M.gold); m.position.set(x, .055, z); this.root.add(m); }
    this.tiles = [];
    const tg = new T.BoxGeometry(.994, .06, .994);
    for (let f = 0; f < 8; f++) for (let r = 1; r <= 8; r++) {
      const sq = FILES[f] + r, m = new T.Mesh(tg, (f + r) % 2 ? M.dark : M.light);
      m.position.copy(sqPos(sq, .03)); m.receiveShadow = true; m.userData.sq = sq; this.root.add(m); this.tiles.push(m);
    }
    const shadowPlane = new T.Mesh(new T.PlaneGeometry(30, 30), new T.ShadowMaterial({ opacity: .5 })); shadowPlane.rotation.x = -Math.PI / 2; shadowPlane.position.y = -.42; shadowPlane.receiveShadow = true; this.root.add(shadowPlane);
    this.marks = new T.Group(); this.fx = new T.Group(); this.root.add(this.marks, this.fx);
    this.pieces = {}; this.pos = {};
    // coach wisp
    if (o.wisp) {
      const w = new T.Group();
      w.add(new T.Mesh(new T.SphereGeometry(.13, 32, 16), new T.MeshBasicMaterial({ color: 0xC9FFEE })));
      const g1 = glow(0x5CF2C0, .8), g2 = glow(0x5CF2C0, 1.8); g1.material.opacity = .8; g2.material.opacity = .22; w.add(g1, g2);
      const pl = new T.PointLight(0x5CF2C0, .7, 3.5); w.add(pl);
      this.wHome = new T.Vector3(4.25, 1.05, 4.85); w.position.copy(this.wHome); this.wisp = w; this.wTarget = this.wHome.clone(); this.root.add(w);
    }
    this.ray = new T.Raycaster(); this.ptr = new T.Vector2();
    this.r.domElement.addEventListener('pointerdown', e => this.pick(e));
    new ResizeObserver(() => this.fit()).observe(el);
    this.k = 1; views.push(this);
  }
  fit() {
    const W = this.el.clientWidth, H = this.el.clientHeight; if (!W) return;
    this.r.setSize(W, H, false); this.cam.aspect = W / H; this.cam.clearViewOffset(); this.cam.updateProjectionMatrix();
    const e = this.o.elev, top = 1 - 2 * this.o.top / H, bot = -1 + 2 * this.o.bot / H, pts = [];
    for (const x of [-4.75, 4.75]) for (const z of [-4.75, 4.75]) pts.push(new T.Vector3(x, 0, z));
    pts.push(new T.Vector3(-4, 1.15, -3.5), new T.Vector3(4, 1.15, -3.5));
    let d = 40, box;
    for (; d > 6; d -= .1) {
      this.cam.position.set(0, d * Math.sin(e), d * Math.cos(e)); this.cam.lookAt(0, 0, 0); this.cam.updateMatrixWorld();
      let x0 = 9, x1 = -9, y0 = 9, y1 = -9;
      for (const p of pts) { const v = p.clone().project(this.cam); x0 = Math.min(x0, v.x); x1 = Math.max(x1, v.x); y0 = Math.min(y0, v.y); y1 = Math.max(y1, v.y); }
      if (x1 - x0 > (this.o.wide || 1.97) || y1 - y0 > top - bot) { d += .1; break; }
      box = [y0, y1];
    }
    this.cam.position.set(0, d * Math.sin(e), d * Math.cos(e)); this.cam.lookAt(0, 0, 0); this.cam.updateMatrixWorld();
    let y0 = 9, y1 = -9; for (const p of pts) { const v = p.clone().project(this.cam); y0 = Math.min(y0, v.y); y1 = Math.max(y1, v.y); }
    const off = ((top + bot) / 2 - (y0 + y1) / 2) / 2 * H;
    this.cam.setViewOffset(W, H, 0, off, W, H); this.camPos = this.cam.position.clone();
  }
  intro() { this.k = 0; tween(1500, p => this.k = ease(p)); }
  setPosition(b) {
    for (const sq in this.pieces) this.root.remove(this.pieces[sq]);
    this.pieces = {}; this.pos = { ...b };
    for (const sq in b) { const g = piece(b[sq][1], b[sq][0] === 'w' ? M.ivory : M.obsid); g.position.copy(sqPos(sq)); g.userData.sq = sq; this.root.add(g); this.pieces[sq] = g; }
  }
  move(from, to, cb, lift = true) {
    const g = this.pieces[from]; if (!g) { cb && cb(); return; }
    const cap = this.pieces[to], a = g.position.clone(), b = sqPos(to), hop = this.pos[from][1] === 'N' ? 1.1 : .45;
    delete this.pieces[from]; this.pieces[to] = g; g.userData.sq = to;
    const p = this.pos[from]; delete this.pos[from]; this.pos[to] = p;
    tween(520, q => { const e = ease(q); g.position.lerpVectors(a, b, e); g.position.y = b.y + Math.sin(Math.PI * e) * hop * (lift ? 1 : 0) + (a.y - TOP) * (1 - e); if (cap && q > .6) { const s = Math.max(.01, 1 - (q - .6) / .4); cap.scale.setScalar(s); cap.position.y = TOP - (1 - s) * .3; } },
      () => { if (cap) this.root.remove(cap); g.scale.set(1.04, .93, 1.04); tween(220, q => g.scale.set(1.04 - .04 * q, .93 + .07 * q, 1.04 - .04 * q)); cb && cb(); });
  }
  liftTo(sq, y, ms = 260) { const g = this.pieces[sq]; if (!g) return; const y0 = g.position.y; tween(ms, q => g.position.y = y0 + (y - y0) * ease(q)); }
  hoverOver(from, to) {
    const g = this.pieces[from], a = g.position.clone(), b = sqPos(to, TOP + .75); const hv = this.hover = { g, from, to, moving: true };
    tween(620, q => { const e = ease(q); g.position.lerpVectors(a, b, e); g.position.y += Math.sin(Math.PI * e) * .5; }, () => hv.moving = false);
    this.under = glow(0xFF7D5C, 1.1); this.under.position.copy(sqPos(to, TOP + .05)); this.fx.add(this.under);
  }
  dropHover(back, cb) {
    const h = this.hover; if (!h) return; this.hover = null; if (this.under) { this.fx.remove(this.under); this.under = null; }
    const a = h.g.position.clone(), b = sqPos(back ? h.from : h.to);
    if (back) { tween(560, q => { const e = ease(q); h.g.position.lerpVectors(a, b, e); h.g.position.y = b.y + (a.y - b.y) * (1 - e) + Math.sin(Math.PI * e) * .4; }, cb); }
    else { this.pieces[h.from] = h.g; this.move(h.from, h.to, cb, false); }
  }
  mark(sq, kind) {
    const C = { last: [0xE6C27A, .42], sel: [0xF4EFE6, .25], held: [0xFF7D5C, .55], att: [0xFF7D5C, .5], def: [0x5CF2C0, .45], good: [0x5CF2C0, .4], hint: [0x5CF2C0, .35] }[kind];
    const m = new T.Mesh(new T.PlaneGeometry(.98, .98), new T.MeshBasicMaterial({ color: C[0], transparent: true, opacity: C[1], depthWrite: false, blending: kind === 'last' ? T.NormalBlending : T.AdditiveBlending }));
    m.rotation.x = -Math.PI / 2; m.position.copy(sqPos(sq, TOP + .004)); m.userData.kind = kind; m.userData.base = C[1]; this.marks.add(m); return m;
  }
  dot(sq, cap) {
    const geo = cap ? new T.RingGeometry(.38, .46, 48) : new T.CircleGeometry(.13, 32);
    const m = new T.Mesh(geo, new T.MeshBasicMaterial({ color: 0xF4EFE6, transparent: true, opacity: cap ? .6 : .5, depthWrite: false }));
    m.rotation.x = -Math.PI / 2; m.position.copy(sqPos(sq, TOP + .006)); m.userData.kind = 'dot'; this.marks.add(m);
  }
  clear(kinds) { [...this.marks.children].forEach(m => { if (!kinds || kinds.includes(m.userData.kind)) this.marks.remove(m); }); }
  beam(from, to, color, delay = 0) {
    const a = sqPos(from, TOP + .12), b = sqPos(to, TOP + .12), mid = a.clone().lerp(b, .5); mid.y += .35 + a.distanceTo(b) * .28;
    const curve = new T.QuadraticBezierCurve3(a, mid, b.clone().lerp(mid, .12));
    const g = new T.Group(), segs = 64;
    const mk = (r, op) => { const geo = new T.TubeGeometry(curve, segs, r, 10, false); const m = new T.Mesh(geo, new T.MeshBasicMaterial({ color, transparent: true, opacity: op, blending: T.AdditiveBlending, depthWrite: false, depthTest: false })); m.renderOrder = 10; geo.setDrawRange(0, 0); g.add(m); return geo; };
    const core = mk(.045, 1), halo = mk(.13, .32);
    const head = new T.Mesh(new T.ConeGeometry(.12, .3, 20), new T.MeshBasicMaterial({ color, transparent: true, opacity: .95, blending: T.AdditiveBlending, depthWrite: false, depthTest: false })); head.renderOrder = 10;
    const end = curve.getPoint(1), tan = curve.getTangent(1); head.position.copy(end); head.quaternion.setFromUnitVectors(new T.Vector3(0, 1, 0), tan); head.visible = false; g.add(head);
    const fl = glow(color, .9); fl.position.copy(b); fl.visible = false; g.add(fl);
    this.fx.add(g);
    const total = core.index.count;
    setTimeout(() => tween(520, q => { const n = Math.floor(total * ease(q) / 6) * 6; core.setDrawRange(0, n); halo.setDrawRange(0, Math.floor(halo.index.count * ease(q) / 6) * 6); if (q === 1) { head.visible = true; fl.visible = true; } }), delay);
    return g;
  }
  clearFx() { [...this.fx.children].forEach(c => { if (c !== this.under) this.fx.remove(c); }); }
  project(sq, y = 1) { const v = sqPos(sq, y).applyMatrix4(this.root.matrixWorld).project(this.cam); return [(v.x + 1) / 2 * this.el.clientWidth, (1 - v.y) / 2 * this.el.clientHeight]; }
  pick(e) {
    if (!this.onSquare) return;
    const rc = this.r.domElement.getBoundingClientRect();
    this.ptr.set((e.clientX - rc.left) / rc.width * 2 - 1, -(e.clientY - rc.top) / rc.height * 2 + 1);
    this.ray.setFromCamera(this.ptr, this.cam);
    const hits = this.ray.intersectObjects([...this.tiles, ...Object.values(this.pieces)], true);
    for (const h of hits) { let o = h.object; while (o && !o.userData.sq) o = o.parent; if (o) { this.onSquare(o.userData.sq); return; } }
  }
  frame(dt, t) {
    if (this.k < 1 && this.camPos) { const k = this.k, p = this.camPos.clone().applyAxisAngle(new T.Vector3(0, 1, 0), (1 - k) * -.9).multiplyScalar(1 + (1 - k) * .55); p.y += (1 - k) * 4; this.cam.position.copy(p); this.cam.lookAt(0, 0, 0); }
    else if (this.camPos && !this.cam.position.equals(this.camPos)) { this.cam.position.copy(this.camPos); this.cam.lookAt(0, 0, 0); }
    if (this.hover && !this.hover.moving) this.hover.g.position.y = TOP + .75 + Math.sin(t * 2.4) * .06;
    if (this.under) this.under.material.opacity = .4 + Math.sin(t * 4) * .15;
    this.marks.children.forEach(m => { if (m.userData.kind === 'att' || m.userData.kind === 'held') m.material.opacity = m.userData.base * (.7 + .3 * Math.sin(t * 5)); });
    if (this.wisp) { this.wisp.position.lerp(this.wTarget, Math.min(1, dt * 3)); this.wisp.position.y += Math.sin(t * 2) * .003; this.wisp.children[2].material.opacity = .18 + Math.sin(t * 3) * .06; }
    this.r.render(this.sc, this.cam);
  }
}


/* ---------- extra Board3D API ---------- */
Board3D.prototype.settle = function (sq) { const g = this.pieces[sq]; if (g) g.position.y = TOP; };
Board3D.prototype.wispTo = function (sq) { if (this.wisp) this.wTarget = sqPos(sq, 1.9).add(new T.Vector3(.8, 0, .25)); };
Board3D.prototype.wispHome = function () { if (this.wisp) this.wTarget = this.wHome.clone(); };
Board3D.prototype.flip = function () { const r0 = this.root.rotation.y; tween(800, p => this.root.rotation.y = r0 + Math.PI * ease(p)); };

/* ---------- 2D board ---------- */
const hex = c => '#' + c.toString(16).padStart(6, '0');
class Board2D {
  constructor(el, o) {
    this.el = el; this.o = o; this.flipped = false; this.pos = {}; this.pc = {}; this.mks = []; this.fxs = [];
    el.innerHTML = `<div class="b2"><div class="b2f"></div><div class="b2c"></div><div class="b2in"><div class="b2g">${Array.from({ length: 64 }, (_, i) => `<i class="${((i % 8) + (i >> 3)) % 2 ? 'd' : ''}"></i>`).join('')}</div><div class="b2m"></div><div class="b2p"></div><svg class="b2x"></svg></div>${o.wisp ? '<span class="orb b2w"></span>' : ''}</div>`;
    const q = s => el.querySelector(s);
    this.box = q('.b2'); this.inn = q('.b2in'); this.cEl = q('.b2c'); this.mEl = q('.b2m'); this.pEl = q('.b2p'); this.svg = q('.b2x'); this.w = q('.b2w');
    this.fid = 'bgl' + (Board2D.n = (Board2D.n || 0) + 1);
    this.svg.innerHTML = `<defs><filter id="${this.fid}" x="-50%" y="-50%" width="200%" height="200%"><feGaussianBlur stdDeviation="3"/></filter></defs>`;
    if (!o.static) this.inn.addEventListener('pointerdown', e => {
      if (!this.onSquare) return;
      const r = this.inn.getBoundingClientRect(), f = Math.floor((e.clientX - r.left) / r.width * 8), rr = Math.floor((e.clientY - r.top) / r.height * 8);
      let file = f, rank = 8 - rr; if (this.flipped) { file = 7 - f; rank = rr + 1; }
      if (file >= 0 && file < 8 && rank >= 1 && rank <= 8) this.onSquare(FILES[file] + rank);
    });
    new ResizeObserver(() => this.fit()).observe(el); this.fit();
  }
  fit() {
    const W = this.el.clientWidth, H = this.el.clientHeight; if (!W || !H) return;
    const top = this.o.top || 0, bot = this.o.bot || 0, avail = H - top - bot;
    const size = Math.floor(Math.min(W - (this.o.pad ?? 18), avail)), m = Math.round(size * .05), L = (W - size) / 2, Tp = top + (avail - size) / 2;
    Object.assign(this.box.style, { left: L + 'px', top: Tp + 'px', width: size + 'px', height: size + 'px' });
    Object.assign(this.inn.style, { left: m + 'px', top: m + 'px', width: size - 2 * m + 'px', height: size - 2 * m + 'px' });
    this.S = (size - 2 * m) / 8; this.m = m; this.size = size; this.L = L; this.Tp = Tp;
    this.cEl.innerHTML = [...Array(8)].map((_, i) => `<span style="left:${m + (i + .5) * this.S}px;top:${size - m / 2}px">${FILES[this.flipped ? 7 - i : i]}</span><span style="left:${m / 2}px;top:${m + (i + .5) * this.S}px">${this.flipped ? i + 1 : 8 - i}</span>`).join('');
    for (const sq in this.pc) this.place(this.pc[sq], sq);
    this.mks.forEach(k => this.place(k.el, k.sq));
    if (this.w) this.wsq ? this.wispTo(this.wsq) : this.wispHome();
  }
  xy(sq) { let f = sq.charCodeAt(0) - 97, r = +sq[1]; if (this.flipped) { f = 7 - f; r = 9 - r; } return [f * this.S, (8 - r) * this.S]; }
  tr(el, x, y, s = 1) { el.style.width = el.style.height = this.S + 'px'; el.style.transform = `translate(${x}px,${y}px) scale(${s})`; }
  place(el, sq) { const [x, y] = this.xy(sq); this.tr(el, x, y); }
  setPosition(b) {
    this.pEl.innerHTML = ''; this.pc = {}; this.pos = { ...b }; this.hover = null; this.ghost = null;
    for (const sq in b) { const d = document.createElement('div'); d.className = 'pc'; d.innerHTML = `<img src="${PSVG[b[sq]]}" alt="">`; this.pEl.appendChild(d); this.pc[sq] = d; this.place(d, sq); }
  }
  move(from, to, cb, lift = true) {
    const el = this.pc[from]; if (!el) { cb && cb(); return; }
    const cap = this.pc[to], [ax, ay] = this.xy(from), [bx, by] = this.xy(to);
    delete this.pc[from]; this.pc[to] = el; const p = this.pos[from]; delete this.pos[from]; this.pos[to] = p;
    el.classList.remove('lift', 'held'); el.style.zIndex = 5;
    tween(420, q => { const e = ease(q); this.tr(el, ax + (bx - ax) * e, ay + (by - ay) * e, 1 + Math.sin(Math.PI * e) * (lift ? .16 : .04)); if (cap) cap.style.opacity = Math.max(0, 1 - Math.max(0, q - .5) * 2); },
      () => { if (cap) cap.remove(); el.style.zIndex = ''; this.place(el, to); cb && cb(); });
  }
  liftTo(sq, y) { const el = this.pc[sq]; if (el) el.classList.toggle('lift', y > TOP + .01); }
  settle(sq) { const el = this.pc[sq]; if (el) el.classList.remove('lift'); }
  hoverOver(from, to) {
    const el = this.pc[from]; if (!el) return;
    const g = el.cloneNode(true); g.classList.remove('lift'); g.classList.add('ghost'); this.pEl.appendChild(g); this.ghost = g;
    const [ax, ay] = this.xy(from), [bx, by] = this.xy(to); el.classList.remove('lift'); el.style.zIndex = 6; this.hover = { el, from, to };
    tween(480, q => { const e = ease(q); this.tr(el, ax + (bx - ax) * e, ay + (by - ay) * e); }, () => el.classList.add('held'));
  }
  dropHover(back, cb) {
    const h = this.hover; if (!h) return; this.hover = null; if (this.ghost) { this.ghost.remove(); this.ghost = null; }
    h.el.classList.remove('held');
    if (back) { const [ax, ay] = this.xy(h.to), [bx, by] = this.xy(h.from); tween(420, q => { const e = ease(q); this.tr(h.el, ax + (bx - ax) * e, ay + (by - ay) * e); }, () => { h.el.style.zIndex = ''; cb && cb(); }); }
    else {
      const cap = this.pc[h.to]; delete this.pc[h.from]; this.pc[h.to] = h.el; const p = this.pos[h.from]; delete this.pos[h.from]; this.pos[h.to] = p;
      if (cap) { cap.style.transition = 'opacity .3s'; cap.style.opacity = 0; }
      setTimeout(() => { cap && cap.remove(); h.el.style.zIndex = ''; cb && cb(); }, 260);
    }
  }
  mark(sq, kind, look) { const d = document.createElement('div'); d.className = 'mk'; d.dataset.k = look || kind; this.mEl.appendChild(d); this.place(d, sq); this.mks.push({ sq, el: d, kind }); return d; }
  dot(sq, cap) { this.mark(sq, 'dot', cap ? 'cap' : 'dot'); }
  clear(kinds) { this.mks = this.mks.filter(k => { if (!kinds || kinds.includes(k.kind)) { k.el.remove(); return false; } return true; }); }
  beam(from, to, color, delay = 0) {
    const S = this.S, [ax, ay] = this.xy(from), [bx, by] = this.xy(to);
    const x1 = ax + S / 2, y1 = ay + S / 2, x2 = bx + S / 2, y2 = by + S / 2, dx = x2 - x1, dy = y2 - y1, L = Math.hypot(dx, dy) || 1;
    const ex = x2 - dx / L * S * .24, ey = y2 - dy / L * S * .24, cx = (x1 + ex) / 2 - dy * .16, cy = (y1 + ey) / 2 + dx * .16;
    const col = hex(color), ns = 'http://www.w3.org/2000/svg', g = document.createElementNS(ns, 'g'), d = `M${x1} ${y1} Q${cx} ${cy} ${ex} ${ey}`;
    g.innerHTML = `<path d="${d}" fill="none" stroke="${col}" stroke-width="${S * .3}" stroke-linecap="round" opacity=".32" filter="url(#${this.fid})"/><path d="${d}" fill="none" stroke="${col}" stroke-width="${S * .1}" stroke-linecap="round"/>`;
    const tx = ex - cx, ty = ey - cy, tl = Math.hypot(tx, ty) || 1, ux = tx / tl, uy = ty / tl, hw = S * .2, hl = S * .34;
    const head = document.createElementNS(ns, 'polygon');
    head.setAttribute('points', `${ex + ux * hl * .7},${ey + uy * hl * .7} ${ex - ux * hl * .3 - uy * hw},${ey - uy * hl * .3 + ux * hw} ${ex - ux * hl * .3 + uy * hw},${ey - uy * hl * .3 - ux * hw}`);
    head.setAttribute('fill', col); head.style.opacity = 0; g.appendChild(head);
    this.svg.appendChild(g); this.fxs.push(g);
    const paths = [...g.querySelectorAll('path')]; let len = 1; try { len = paths[1].getTotalLength() || L; } catch (e) { len = L; }
    paths.forEach(p => { p.style.strokeDasharray = len; p.style.strokeDashoffset = len; });
    setTimeout(() => tween(480, q => { paths.forEach(p => p.style.strokeDashoffset = len * (1 - ease(q))); if (q === 1) head.style.opacity = 1; }), delay);
    return g;
  }
  clearFx() { this.fxs.forEach(g => g.remove()); this.fxs = []; }
  project(sq) { const [x, y] = this.xy(sq); return [this.L + this.m + x + this.S / 2, this.Tp + this.m + y - this.S * .3]; }
  intro() { const b = this.box; b.style.transition = 'none'; b.style.opacity = 0; b.style.transform = 'scale(.94)'; void b.offsetWidth; b.style.transition = ''; b.style.opacity = ''; b.style.transform = ''; }
  flip() { this.flipped = !this.flipped; this.clearFx(); this.fit(); }
  wispTo(sq) { if (!this.w) return; this.wsq = sq; const [x, y] = this.xy(sq); this.w.style.left = this.m + x + this.S * .92 + 'px'; this.w.style.top = this.m + y + this.S * .08 + 'px'; }
  wispHome() { if (!this.w) return; this.wsq = null; this.w.style.left = this.size - this.m * .5 + 'px'; this.w.style.top = this.size - this.m * .5 + 'px'; }
}

/* ---------- board facade: one API, 3D or 2D ---------- */
const BV = [];
const PREF = { board: '3d', theme: 'forest' };
class BoardView {
  constructor(el, o, active) { this.el = el; this.o = o; this.isActive = active; this.v = {}; this.mode = null; BV.push(this); this.setMode(PREF.board, true); }
  get b() { return this.v[this.mode]; }
  setMode(m, first) {
    if (!this.v[m]) {
      const c = document.createElement('div'); c.className = 'bv'; this.el.appendChild(c);
      const b = m === '3d' ? new Board3D(c, this.o) : new Board2D(c, this.o);
      b.onSquare = sq => this.onSquare && this.onSquare(sq); b.active = () => this.isActive() && this.mode === m; this.v[m] = b;
    }
    const prev = this.mode; this.mode = m;
    for (const k in this.v) this.v[k].el.style.display = k === m ? '' : 'none';
    this.b.fit();
    if (!first && prev !== m && this.onSwitch) this.onSwitch();
  }
  project(sq, y) { const [x, yy] = this.b.project(sq, y); return [x + this.el.offsetLeft, yy + this.el.offsetTop]; }
}
['setPosition', 'move', 'liftTo', 'hoverOver', 'dropHover', 'mark', 'dot', 'clear', 'beam', 'clearFx', 'intro', 'flip', 'settle', 'wispTo', 'wispHome', 'fit'].forEach(n => BoardView.prototype[n] = function (...a) { const b = this.b; return b && b[n] ? b[n](...a) : undefined; });

/* ---------- static mini boards ---------- */
function mini(fen, o = {}) {
  const b = typeof fen === 'string' ? parseFen(fen) : fen; let h = '';
  for (let r = 8; r >= 1; r--) for (let f = 0; f < 8; f++) { const sq = FILES[f] + r, mk = o.marks && o.marks[sq]; h += `<i class="${(f + r) % 2 ? 'd' : ''}">${mk ? `<b style="background:${mk}"></b>` : ''}${b[sq] ? `<img src="${PSVG[b[sq]]}" alt="">` : ''}</i>`; }
  const pt = s => [s.charCodeAt(0) - 96.5, 8.5 - +s[1]];
  const ar = (o.arrows || []).map(([a, c, col]) => { const [x1, y1] = pt(a), [x2, y2] = pt(c); return `<line x1="${x1}" y1="${y1}" x2="${x2}" y2="${y2}" stroke="${col}" stroke-width=".16" stroke-linecap="round"/><circle cx="${x2}" cy="${y2}" r=".22" fill="${col}"/>`; }).join('');
  return `<div class="mini">${h}${ar ? `<svg viewBox="0 0 8 8" aria-hidden="true">${ar}</svg>` : ''}</div>`;
}

/* ---------- prefs, themes, board switching ---------- */
const THEMES = { forest: { l: '#D9CBB0', d: '#2C5446', l3: 0xD9CBB0, d3: 0x23463A, name: 'Forest' }, walnut: { l: '#E6CFA8', d: '#7B5536', l3: 0xE4CDA6, d3: 0x5E3D26, name: 'Walnut' }, slate: { l: '#CFD5DD', d: '#3F4C5E', l3: 0xCDD3DB, d3: 0x344052, name: 'Slate' } };
function applyTheme(k) { PREF.theme = k; const t = THEMES[k], st = document.documentElement.style; st.setProperty('--l2', t.l); st.setProperty('--d2', t.d); M.light.color.set(t.l3); M.dark.color.set(t.d3); }
function setBoard(m) {
  if (m === PREF.board) return;
  if (G.held) return toast('Decide on the held move first');
  PREF.board = m; BV.forEach(v => v.setMode(m));
  $$('[data-board]').forEach(b => b.classList.toggle('on', b.dataset.board === m));
  $('#aViewT').textContent = m === '3d' ? '2D' : '3D';
}
function avatar(name, hue) {
  const c = document.createElement('canvas'); c.width = c.height = 160; const x = c.getContext('2d'), g = x.createLinearGradient(0, 0, 160, 160);
  g.addColorStop(0, `hsl(${hue} 45% 34%)`); g.addColorStop(1, `hsl(${hue + 40} 50% 13%)`); x.fillStyle = g; x.fillRect(0, 0, 160, 160);
  x.fillStyle = 'rgba(255,255,255,.92)'; x.font = '700 62px Manrope, sans-serif'; x.textAlign = 'center'; x.textBaseline = 'middle'; x.fillText(name.slice(0, 2).toUpperCase(), 80, 84);
  return c.toDataURL();
}
const HUM = {};
const rng = seed => () => { seed |= 0; seed = seed + 0x6D2B79F5 | 0; let t = Math.imul(seed ^ seed >>> 15, 1 | seed); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; };
const LV = ['Subtle', 'Guided', 'Direct'];

/* ---------- navigation ---------- */
let cur = null, homeStage, galStage, onbStage, game, rev, rv, prev3dUrl;
const TABS = { home: 'home', gallery: 'play', online: 'play', coachtab: 'coach', history: 'games' };
const inits = { onb: initOnb, home: initHome, gallery: initGallery, online: initOnline, match: initGame, review: initReview, coachtab: initCoach, skill: () => renderSkill(1), revisit: initRevisit, progress: initProgress, history: initHistory, prefs: initPrefs };
const shows = {};
function initOnce(id) { if (inits[id]) { const f = inits[id]; inits[id] = null; f(); } }
function go(id) {
  if (!document.getElementById(id)) return;
  if (id === 'match' && !G.started) { initOnce('match'); newGame(); }
  initOnce(id);
  $$('.scr').forEach(s => s.classList.toggle('on', s.id === id)); cur = id;
  $('#dock').classList.toggle('hide', !TABS[id]); $$('#dock button').forEach(b => b.classList.toggle('on', b.dataset.tab === TABS[id]));
  $$('#jump button').forEach(b => b.classList.toggle('on', b.dataset.go === id));
  BV.forEach(v => v.fit()); views.forEach(v => v.fit && v.fit());
  const pg = $('#' + id + ' .page'); if (pg) pg.scrollTop = 0;
  shows[id] && shows[id]();
}
document.addEventListener('click', e => {
  const tg = e.target.closest('.tg');
  if (tg) { const on = tg.getAttribute('aria-checked') !== 'true'; tg.setAttribute('aria-checked', on); if (tg.id === 'tNew') document.body.classList.toggle('newp', on); if (tg.id === 'tOff') { document.body.classList.toggle('offline', on); toast(on ? 'Offline: AI games, replays and saved coaching still work' : 'Back online'); } return; }
  if (e.target.closest('[data-close]') || e.target.id === 'sh') return $('#sh').classList.remove('on');
  const t = e.target.closest('[data-go],[data-sheet],[data-board],[data-pre],[data-done],[data-skill]'); if (!t) return;
  if (t.dataset.board) return setBoard(t.dataset.board);
  if (t.dataset.pre) return openPre(+t.dataset.pre);
  if (t.dataset.sheet) return openSheet(t.dataset.sheet);
  if (t.dataset.skill) return openSkill(+t.dataset.skill);
  if (t.dataset.done) { if (!G.started) { initOnce('match'); newGame(); } return endGame('loss', 'resignation', true); }
  go(t.dataset.go);
});

/* ---------- onboarding ---------- */
let step = 0, obBoard, signIn = false;
const EXP = [['ivP', 'Just learning', 'I know how the pieces move', 650], ['ivN', 'Casual player', 'Games with friends and family', 900], ['ivB', 'I play online', 'I have a rating somewhere', 0], ['ivR', 'Club or tournament', 'Rated over-the-board games', 1450]];
function initOnb() {
  onbStage = new Stage($('#glOnb'), { dist: 9.4, look: 1.1 }); onbStage.set({ p: 'K', mat: 'ivory', acc: '#E6C27A' }, true); onbStage.active = () => cur === 'onb' && (step === 0 || step === 5);
  $('#exp').innerHTML = EXP.map((x, i) => `<button class="opt glass" data-i="${i}"><img src="${portraits[x[0]]}" alt=""><span><b>${x[1]}</b><small>${x[2]}</small></span><span class="ck"></span></button>`).join('');
  const est = () => { const i = +($('#exp .on') || { dataset: { i: -1 } }).dataset.i; if (i < 0) return $('#estT').textContent = ''; let v = EXP[i][3]; if (i === 2) { const r = parseInt($('#ratI').value); v = r > 300 && r < 3000 ? Math.round(r * .95 / 10) * 10 : 1150; } $('#estT').innerHTML = `We’ll start you around <b class="num" style="color:var(--txt)">${v}</b>. It adjusts after every game.`; };
  $('#exp').onclick = e => { const b = e.target.closest('.opt'); if (!b) return; $$('#exp .opt').forEach(x => x.classList.toggle('on', x === b)); $('#ratF').style.display = b.dataset.i === '2' ? '' : 'none'; est(); };
  $('#ratI').oninput = est;
  obBoard = new Board2D($('#obBoard'), { static: true, pad: 0 });
  seg('obLvl', 1, v => { PRE.level = +v; obDemo(+v); });
  $('#onb').addEventListener('click', e => { const b = e.target.closest('[data-n]'); if (!b) return; if (b.dataset.signin) setSignIn(true); goStep(+b.dataset.n); });
  $('#aSw').onclick = () => setSignIn(!signIn);
  $('#gSign').onclick = () => { toast('Signed in with Google'); $('#verT').style.display = 'none'; goStep(5); };
  $('#aGo').onclick = () => {
    const em = $('#aE').value.trim(), pw = $('#aP').value; $('#aE').classList.toggle('bad', !/^\S+@\S+\.\S+$/.test(em)); $('#aP').classList.toggle('bad', pw.length < 8);
    if (!/^\S+@\S+\.\S+$/.test(em)) return $('#aErr').textContent = 'Enter a valid email address';
    if (pw.length < 8) return $('#aErr').textContent = 'Use at least 8 characters';
    $('#aErr').textContent = ''; $('#verT').style.display = signIn ? 'none' : ''; toast(signIn ? 'Welcome back' : 'Account created'); goStep(5);
  };
}
function setSignIn(on) { signIn = on; $('#acT').textContent = on ? 'Welcome back' : 'Create your account'; $('#acL').textContent = on ? 'Sign in to pick up where you left off.' : 'Your games, rating and coach, on every device.'; $('#aGo').textContent = on ? 'Sign in' : 'Create account'; $('#aSw').textContent = on ? 'New here? Create an account' : 'Have an account? Sign in'; $('#aFg').style.display = on ? '' : 'none'; $('#aP').autocomplete = on ? 'current-password' : 'new-password'; }
function goStep(n) {
  step = n; $$('#onb .step').forEach(s => s.classList.toggle('on', +s.dataset.s === n)); $$('#oprog i').forEach((p, i) => p.classList.toggle('on', i <= n));
  $('#glOnb').style.opacity = n === 0 || n === 5 ? 1 : 0;
  if (n === 2) { obBoard.fit(); obBoard.setPosition(parseFen(START)); obBoard.clear(); obBoard.mark('d7', 'last'); obBoard.mark('d6', 'last'); setTimeout(() => { obBoard.hoverOver('f3', 'd4'); obDemo(PRE.level); }, 350); }
  if (n === 3) { $('#prev2d').innerHTML = mini(START); $('#prev3d').src = prev3dUrl || (prev3dUrl = make3dPreview()); }
  if (n === 5) { onbStage.set(OPP[0]); $('#onbSpot').style.setProperty('--sp', OPP[0].sp); }
  if (n === 0) { onbStage.set({ p: 'K', mat: 'ivory', acc: '#E6C27A' }); $('#onbSpot').style.setProperty('--sp', 'rgba(230,194,122,.18)'); }
}
function obDemo(v) {
  obBoard.clear(['att', 'def', 'held']); obBoard.clearFx(); obBoard.mark('d4', 'held');
  $('#obBub').innerHTML = ['Take another look at <b>d4</b> before you let go.', 'How many Black pieces attack <b>d4</b>, and how many of yours defend it?', '<b>Nd4</b> loses the knight: three pieces attack d4 and only the c3 pawn defends it.'][v];
  if (v === 2) { ['e5', 'c5', 'c6'].forEach((s, i) => { obBoard.beam(s, 'd4', 0xFF7D5C, i * 150); obBoard.mark(s, 'att'); }); obBoard.beam('c3', 'd4', 0x5CF2C0, 450); obBoard.mark('c3', 'def'); }
}
function make3dPreview() {
  const d = document.createElement('div'); d.style.cssText = 'position:fixed;left:-3000px;top:0;width:480px;height:480px'; document.body.appendChild(d);
  const b = new Board3D(d, { elev: .95, top: 16, bot: 16, fov: 28, keep: true }); b.fit(); b.setPosition(parseFen(START)); b.r.render(b.sc, b.cam);
  const url = b.r.domElement.toDataURL('image/jpeg', .86); views.splice(views.indexOf(b), 1); b.r.dispose(); b.r.forceContextLoss(); d.remove(); return url;
}

/* ---------- home ---------- */
function initHome() {
  homeStage = new Stage($('#glHome'), { dist: 9.2, look: 1.1 }); homeStage.set(OPP[3], true); homeStage.active = () => cur === 'home';
  const vals = [0,.1,.2,.1,.3,.4,.5,.4,.6,.8,.9,1.1,1.2,1,1.3,1.5,1.6,1.8,1.4,1.5,1.3,1.2,-.8,-1.2,-1.5,-1.9,-2.3,-2.6,-3,-3.4,-3.9,-4.3,-4.8,-5];
  $('#miniRib').setAttribute('d', vals.map((v, i) => (i ? 'L' : 'M') + (i / 33 * 118 + 1).toFixed(1) + ' ' + (11 - v * 1.8).toFixed(1)).join(''));
  $('#homeGo').onclick = () => G.started && !G.over ? go('match') : openPre(3);
}
shows.home = () => { const live = G.started && !G.over; $('#homeGo span').textContent = live ? 'Resume match' : 'Enter match'; $('#homeTag').innerHTML = live ? `<i></i>Match in progress · ${G.turn === 'w' ? 'your move' : 'their move'}` : '<i></i>Next challenge'; };

/* ---------- gallery ---------- */
let gi = 3;
function initGallery() {
  galStage = new Stage($('#glGal'), { dist: 10.4, look: 1.05, fov: 25 }); galStage.active = () => cur === 'gallery';
  $('#roster').innerHTML = OPP.map((o, i) => `<button data-i="${i}" style="--acc:${o.acc}" aria-label="${o.name}"><img src="${portraits[o.id]}" alt=""><span>${o.elo}</span></button>`).join('');
  $('#roster').addEventListener('click', e => { const b = e.target.closest('button'); if (b) showOpp(+b.dataset.i); });
  $('#prev').onclick = () => showOpp((gi + 4) % 5); $('#next').onclick = () => showOpp((gi + 1) % 5);
  $('#oGo').onclick = () => openPre(gi);
  showOpp(gi, true);
}
function showOpp(i, instant) {
  gi = i; const o = OPP[i], fn = o.name.split(' ')[0];
  galStage.set(o, instant); $('#galSpot').style.setProperty('--sp', o.sp); $('#gallery').style.setProperty('--acc', o.acc);
  $$('#roster button').forEach((b, k) => b.classList.toggle('on', k === i));
  $('#oName').textContent = o.name; $('#oStyle').textContent = o.style; $('#oStyle').style.color = o.acc; $('#oElo').textContent = o.elo; $('#oDesc').textContent = o.desc;
  $('#oMeters').innerHTML = ['Attack', 'Tactics', 'Solidity', 'Patience'].map((l, k) => `<div class="mt">${l}<div>${Array.from({ length: 10 }, (_, j) => `<i class="${j < o.st[k] ? 'f' : ''}"></i>`).join('')}</div></div>`).join('');
  $('#oRec').innerHTML = [['Wins', o.rec[0]], ['Losses', o.rec[1]], ['Draws', o.rec[2]]].map(([l, v]) => `<div><b class="num">${v}</b><small>${l}</small></div>`).join('');
  $('#oNoticeImg').src = portraits[o.id]; $('#oNoticeK').textContent = `What ${fn} has noticed`; $('#oNotice').textContent = o.note; $('#oGo').textContent = `Challenge ${fn}`;
}

/* ---------- pre-game sheet ---------- */
const PRE = { i: 3, mode: 'coached', level: 1, clock: '15+10', side: 'w' };
function seg(id, val, fn) {
  const set = v => $$('#' + id + ' button').forEach(b => b.classList.toggle('on', b.dataset.v == v)); set(val);
  $('#' + id).onclick = e => { const b = e.target.closest('button'); if (!b) return; set(b.dataset.v); fn(b.dataset.v); }; return set;
}
function openPre(i) {
  PRE.i = i; const o = OPP[i];
  if (cur === 'onb') { PRE.mode = 'coached'; PRE.clock = 'Untimed'; }
  $('#preImg').src = portraits[o.id]; $('#preName').textContent = o.name; $('#preSub').textContent = o.style; $('#preElo').innerHTML = `<span class="num">${o.elo}</span> calibrated`;
  seg('pMode', PRE.mode, v => { PRE.mode = v; modeNote(); }); seg('pCoach', PRE.level, v => PRE.level = +v); seg('pClock', PRE.clock, v => PRE.clock = v);
  seg('pSide', PRE.side, v => { PRE.side = v; if (v !== 'w') toast('The prototype always gives you White'); });
  modeNote(); $('#pre').classList.add('on');
}
function modeNote() { $('#pModeT').textContent = PRE.mode === 'rated' ? 'The coach waits for the review. No takebacks. Changes your AI rating.' : 'Coach on, takebacks allowed. Doesn’t change your rating.'; $('#pCoachF').classList.toggle('off', PRE.mode === 'rated'); $('#pCoach').classList.toggle('dis', PRE.mode === 'rated'); }
$('#pre').addEventListener('click', e => { if (e.target.id === 'pre') $('#pre').classList.remove('on'); });
$('#preGo').onclick = () => { $('#pre').classList.remove('on'); gi = PRE.i; startMatch({ opp: OPP[PRE.i], rated: PRE.mode === 'rated', level: PRE.level, clock: PRE.clock }); };
function startMatch(cfg) {
  initOnce('match');
  const v = $('#vs'), h = cfg.human;
  $('#vsOpp').src = h ? h.img : portraits[cfg.opp.id]; $('#vsName').textContent = h ? h.name : cfg.opp.name; $('#vsElo').textContent = h ? `${h.elo} · online` : `${cfg.opp.elo} · ${cfg.opp.style}`;
  $('#vsMeElo').textContent = h ? '1120 online' : '1184';
  $('#vsTerms').textContent = [h ? (cfg.rated ? 'Rated online' : 'Casual online') : cfg.rated ? 'Rated' : 'Coached · ' + LV[cfg.level], cfg.clock === 'Untimed' ? 'Untimed' : cfg.clock.replace('+', ' + '), 'You play White'].join(' · ');
  v.classList.add('on'); requestAnimationFrame(() => requestAnimationFrame(() => v.classList.add('go')));
  setTimeout(() => { newGame(cfg); go('match'); game.intro(); v.classList.remove('on', 'go'); }, RM ? 300 : 1900);
}

/* ---------- match ---------- */
const START = 'r1bq1rk1/ppp2ppp/2np1n2/2b1p3/2B1P3/2PP1N2/PP3PPP/RNBQ1RK1';
const G = { started: false };
let MATCH = { opp: OPP[3], rated: false, level: 1, clock: '15+10' };
const first = () => MATCH.human ? MATCH.human.name : MATCH.opp.name.split(' ')[0];
function newGame(cfg = MATCH) {
  MATCH = cfg;
  Object.assign(G, { started: true, over: false, paused: false, b: parseFen(START), hist: [], sel: null, legal: [], held: null, busy: false, turn: 'w', last: ['d7', 'd6'], moves: ['1.e4','e5','2.Nf3','Nc6','3.Bc4','Bc5','4.c3','Nf6','5.d3','O-O','6.O-O','d6'], n: 7, stats: { held: 0, back: 0, risky: 0 }, level: cfg.level ?? 1, rated: !!(cfg.rated || cfg.human), online: !!cfg.human });
  const secs = { '10+5': 600, '15+10': 900, '30+0': 1800 }[cfg.clock] || 0; G.timed = !!secs; G.clk = { w: Math.max(0, secs - 68), b: Math.max(0, secs - 39) };
  game.clear(); game.clearFx(); game.setPosition(G.b); lastMarks(); renderMoves(); paintClocks(); coachDown(); game.wispHome(); $('#net').classList.remove('on');
  $('#pOpp').src = cfg.human ? cfg.human.img : portraits[cfg.opp.id]; $('#oppName').textContent = cfg.human ? cfg.human.name : cfg.opp.name; oppSub();
  $('#meElo').textContent = G.online ? '1120' : '1184';
  $('#lvlT').textContent = G.online ? (cfg.rated ? 'Online · rated' : 'Online · casual') : G.rated ? 'Rated · coach after' : 'Coached · ' + LV[G.level];
  $('#lvl .orb').style.filter = G.rated ? 'grayscale(1) brightness(.6)' : '';
  $('#aBack').classList.toggle('off', G.rated); $('#aHint').classList.toggle('off', G.rated);
  $$('#match .clock').forEach(c => c.style.display = G.timed ? '' : 'none');
}
function oppSub() { $('#oppSub').innerHTML = MATCH.human ? `<span class="dotg" style="display:inline-block;margin-right:6px;vertical-align:1px"></span>Online · <span class="num">${MATCH.human.elo}</span>` : `<span class="num">${MATCH.opp.elo}</span> · ${MATCH.opp.style}`; }
function initGame() {
  game = new BoardView($('#glGame'), { elev: .84, top: 156, bot: 166, wisp: true, fov: 28, wide: 2.1, pad: 12 }, () => cur === 'match');
  game.onSquare = onSquare; game.onSwitch = () => { if (!G.started) return; game.setPosition(G.b); lastMarks(); game.wispHome(); };
  $('#lvl').onclick = () => {
    if (G.rated) return toast(G.online ? 'Coaching is off against people. It returns in the review.' : 'Rated game: the coach waits for the review');
    G.level = (G.level + 1) % 3; $('#lvlT').textContent = 'Coached · ' + LV[G.level]; toast(['Subtle: a nudge, only for blunders', 'Guided: questions that make you look', 'Direct: clear explanations and better moves'][G.level]); if (G.held) coachHeld();
  };
  $('#aBack').onclick = () => G.rated ? toast('No takebacks in rated games') : takeback();
  $('#aHint').onclick = () => G.rated ? toast('Hints are off in rated games') : hint();
  $('#aView').onclick = () => setBoard(PREF.board === '3d' ? '2d' : '3d');
  $('#aMore').onclick = () => toast('Full move list opens here');
  $('#moreBtn').onclick = () => $('#more').classList.add('on');
  $('#more').onclick = e => {
    const b = e.target.closest('[data-m]'); if (e.target.id !== 'more' && !b) return; $('#more').classList.remove('on'); if (!b) return;
    if (b.dataset.m === 'draw') toast(`${first()} declined the draw`);
    if (b.dataset.m === 'flip') game.flip();
    if (b.dataset.m === 'resign') endGame('loss', 'resignation');
  };
  setInterval(() => { if (cur !== 'match' || !G.started || G.over || G.held || !G.timed || G.paused) return; G.clk[G.turn] = Math.max(0, G.clk[G.turn] - 1); paintClocks(); }, 1000);
}
const fmt = s => Math.floor(s / 60) + ':' + String(s % 60).padStart(2, '0');
function paintClocks() { $('#clkW').textContent = fmt(G.clk.w); $('#clkB').textContent = fmt(G.clk.b); $('#clkW').classList.toggle('on', G.turn === 'w'); $('#clkB').classList.toggle('on', G.turn === 'b'); }
function renderMoves(pending) { const it = G.moves.slice(-8).map((m, i, a) => `<span class="${i === a.length - 1 && !pending ? 'l' : ''}">${m}</span>`); if (pending) it.push(`<span class="h">${pending}</span>`); $('#mv').innerHTML = it.join(''); }
function lastMarks() { game.clear(['last']); if (G.last) G.last.forEach(s => game.mark(s, 'last')); }
function deselect() { if (G.sel) game.settle(G.sel); G.sel = null; G.legal = []; game.clear(['sel', 'dot']); }
function onSquare(sq) {
  if (G.busy || G.held || G.turn !== 'w' || G.over || G.paused) return;
  const m = G.legal.find(x => x.to === sq);
  if (G.sel && m) { G.sel = null; G.legal = []; game.clear(['sel', 'dot']); return tryMove(m); }
  if (G.b[sq] && G.b[sq][0] === 'w' && sq !== G.sel) {
    deselect(); G.sel = sq; G.legal = gen(G.b, 'w').filter(x => x.from === sq && !(x.cap && x.cap[1] === 'K'));
    game.liftTo(sq, TOP + .22); game.mark(sq, 'sel'); G.legal.forEach(x => game.dot(x.to, !!x.cap));
  } else deselect();
}
function tryMove(m) {
  game.settle(m.from); G.busy = true;
  setTimeout(() => {
    if (!G.rated) {
      const after = apply(G.b, m), mine = -nega(after, 'b', 2, -1e9, 1e9), best = bestMove(G.b, 'w', 3).v;
      if (best - mine >= [3, 1.8, 1.4][G.level]) {
        const rep = bestMove(after, 'b', 2).m, victim = rep && rep.cap ? rep.to : m.to;
        G.held = { m, victim, att: attackersOf(after, victim, 'b'), def: defendersOf(after, victim, 'w'), piece: after[victim], after, shown: false };
        G.stats.held++; G.busy = false; renderMoves(`${G.n}.${san(m)}?`);
        game.hoverOver(m.from, m.to); game.mark(m.to, 'held'); game.wispTo(m.to); coachHeld(); return;
      }
    }
    G.busy = false; commit(m);
  }, 30);
}
function coachUp(k, s, html, btns) {
  $('#cK').textContent = k; $('#cS').textContent = s; $('#cT').innerHTML = html;
  $('#cR').innerHTML = btns.map(([cls, txt, id]) => `<button class="${cls}" data-c="${id}">${txt}</button>`).join('');
  $('#coach').classList.add('up'); $('#act').classList.add('low'); $('#meCap').classList.add('low');
}
function coachDown() { $('#coach').classList.remove('up'); $('#act').classList.remove('low'); $('#meCap').classList.remove('low'); $('#lab').classList.remove('on'); }
$('#cR').addEventListener('click', e => { const b = e.target.closest('[data-c]'); if (!b) return; ({ re: reconsider, show: showMe, any: playAnyway, ok: () => { coachDown(); game.wispHome(); game.clear(['hint']); game.clearFx(); }, tb: () => { coachDown(); takeback(); }, reveal: revealHint })[b.dataset.c](); });
function coachHeld() {
  const h = G.held, nm = NAMES[h.piece[1]], A = h.att.length, D = h.def.length, list = h.att.map(s => `${NAMES[h.after[s][1]]} on ${s}`);
  if (G.level === 0) coachUp('Coach', 'Subtle', `Take another look at <b>${h.victim}</b> before you let go.`, [['btn-em', 'Reconsider', 're'], ['btn-txt', 'Play anyway', 'any']]);
  if (G.level === 1) coachUp('Coach', 'Move held · Guided', h.shown ? `<span class="c">${A} attacker${A > 1 ? 's' : ''}</span> (${list.join(', ')}) and <span class="g">${D} defender${D === 1 ? '' : 's'}</span>. Your ${nm} would be lost.` : `Before you let go: how many Black pieces attack <b>${h.victim}</b>, and how many of yours defend it?`, h.shown ? [['btn-em', 'Reconsider', 're'], ['btn-txt', 'Play anyway', 'any']] : [['btn-em', 'Reconsider', 're'], ['btn-line', 'Show me', 'show'], ['btn-txt', 'Play anyway', 'any']]);
  if (G.level === 2) { coachUp('Coach', 'Move held · Direct', `${san(h.m)} loses your ${nm}: <span class="c">${list.join(', ')}</span> attack ${h.victim}, and only <span class="g">${D}</span> of your pieces defend${D === 1 ? 's' : ''} it.`, [['btn-em', 'Reconsider', 're'], ['btn-txt', 'Play anyway', 'any']]); if (!h.shown) showMe(); }
}
function showMe() {
  const h = G.held; h.shown = true; game.clearFx();
  h.att.forEach((s, i) => { game.beam(s, h.victim, 0xFF7D5C, i * 180); game.mark(s, 'att'); });
  h.def.forEach((s, i) => { game.beam(s, h.victim, 0x5CF2C0, 300 + i * 180); game.mark(s, 'def'); });
  setTimeout(() => { if (!G.held) return; const [x, y] = game.project(h.victim, 1.7); const l = $('#lab'); l.style.left = x + 'px'; l.style.top = y + 'px'; l.innerHTML = `<span class="c">${h.att.length} attack</span> · <span class="g">${h.def.length} defend${h.def.length === 1 ? 's' : ''}</span>`; l.classList.add('on'); }, 700);
  if (G.level === 1) coachHeld();
}
function reconsider() {
  G.held = null; G.stats.back++; game.clear(['held', 'att', 'def']); game.clearFx(); $('#lab').classList.remove('on');
  game.dropHover(true, () => {}); game.wispHome(); renderMoves();
  const und = [['b1', 'N'], ['g1', 'N'], ['c1', 'B'], ['f1', 'B']].filter(([s, t]) => G.b[s] === 'w' + t);
  coachUp('Coach', 'Good call', und.length ? `Your ${und.map(([s, t]) => `${NAMES[t]} on ${s}`).join(' and ')} ${und.length > 1 ? 'are' : 'is'} still at home. Which one wants to join the game?` : 'Look for a move that keeps every piece protected.', [['btn-line', 'Got it', 'ok']]);
  und.forEach(([s]) => game.mark(s, 'hint'));
}
function playAnyway() {
  const h = G.held; G.held = null; G.stats.risky++; game.clear(['held', 'att', 'def']); game.clearFx(); $('#lab').classList.remove('on'); coachDown(); game.wispHome();
  G.busy = true; game.dropHover(false, () => { G.busy = false; finishMove(h.m, true); });
}
function commit(m) { G.busy = true; game.move(m.from, m.to, () => { G.busy = false; finishMove(m); }); }
function finishMove(m, risky) {
  G.hist.push({ b: G.b, last: G.last, moves: G.moves.slice(), n: G.n });
  G.b = apply(G.b, m); G.last = [m.from, m.to]; lastMarks(); game.clear(['hint']);
  G.moves.push(`${G.n}.${san(m)}`); renderMoves(); G.turn = 'b'; paintClocks();
  if (!Object.values(G.b).includes('bK')) return endGame('win', 'checkmate');
  $('#oppCap').classList.add('think'); $('#oppSub').textContent = 'thinking…';
  setTimeout(() => {
    if (G.over) return;
    const r = bestMove(G.b, 'b', 3, .12).m; $('#oppCap').classList.remove('think'); oppSub(); if (!r) return;
    game.move(r.from, r.to, () => {
      G.b = apply(G.b, r); G.last = [r.from, r.to]; lastMarks(); G.moves.push(san(r)); G.n++; renderMoves(); G.turn = 'w'; paintClocks();
      if (!Object.values(G.b).includes('wK')) return endGame('loss', 'checkmate');
      if (risky && r.cap && !G.rated) coachUp('Coach', 'That cost you', `${first()} took your ${NAMES[r.cap[1]]}. Takebacks are on in coached games. Try that position again?`, [['btn-em', 'Take back', 'tb'], ['btn-txt', 'Play on', 'ok']]);
    });
  }, G.online ? 1400 + Math.random() * 1600 : 900 + Math.random() * 700);
}
function takeback() {
  if (G.busy || G.held || !G.hist.length) return toast(G.hist.length ? 'Wait for your opponent' : 'Nothing to take back yet');
  const s = G.hist.pop(); Object.assign(G, { b: s.b, last: s.last, moves: s.moves, n: s.n, turn: 'w' });
  deselect(); game.setPosition(G.b); lastMarks(); renderMoves(); paintClocks(); game.clearFx(); toast('Position restored');
}
function hint() {
  if (G.busy || G.held || G.turn !== 'w') return;
  const m = bestMove(G.b, 'w', 3).m; if (!m) return; G.hintMove = m;
  game.clear(['hint']); game.mark(m.from, 'hint'); game.wispTo(m.from);
  coachUp('Coach', 'Hint', G.level === 2 ? `Look at your <b>${NAMES[m.piece[1]]} on ${m.from}</b>. It has a strong move.` : `Your <b>${NAMES[m.piece[1]]}</b> could do more. Where would it be happiest?`, [['btn-line', 'Show the move', 'reveal'], ['btn-txt', 'I’ll find it', 'ok']]);
}
function revealHint() { const m = G.hintMove; game.beam(m.from, m.to, 0x5CF2C0); game.mark(m.to, 'hint'); coachUp('Coach', 'Hint', `<b>${san(m)}</b>. ${m.cap ? 'It wins material.' : 'It improves your least active piece.'}`, [['btn-line', 'Got it', 'ok']]); }

/* ---------- game over ---------- */
const QUOTES = {
  marco: ['You defended well early. Next time I’m coming for your king sooner.', 'You held off my attack. I’ll remember that.'],
  ada: ['Patience wins. You almost had it.', 'You found a way through. Well played.'],
  elena: ['Your bishops never got going. Watch those pawn chains.', 'Clean plan. I didn’t see it coming.'],
  tomasz: ['Loose pieces. You know they’re my favourite.', 'No loose pieces today. Impressive.'],
  iris: ['Unusual, wasn’t it? Come back for another.', 'You weren’t fooled. I like that.']
};
let REV_FRESH = false;
function endGame(res, how, quick) {
  G.over = true; coachDown();
  const h = MATCH.human, o = MATCH.opp, oppImg = h ? h.img : portraits[o.id], acc = h ? '#8FB0FF' : o.acc;
  $('#done').style.setProperty('--acc', acc); $('#doneSpot').style.setProperty('--sp', `color-mix(in srgb, ${acc} 24%, transparent)`);
  $('#dP').innerHTML = res === 'win' ? `<img class="l" src="${oppImg}" alt=""><img class="w" src="${portraits.dana}" alt="">` : `<img class="l" src="${portraits.dana}" alt=""><img class="w" src="${oppImg}" alt="">`;
  $('#dT').textContent = res === 'win' ? 'You won' : `${first()} wins`;
  $('#dS').textContent = `by ${how} · move ${G.n} · ${G.online ? (MATCH.rated ? 'online, rated' : 'online, casual') : G.rated ? 'rated' : 'coached, unrated'}`;
  const dr = res === 'win' ? 9 : -7;
  $('#dR').style.display = G.rated ? '' : 'none';
  $('#dR').innerHTML = `<span class="num" style="color:${dr > 0 ? 'var(--em)' : 'var(--coral)'}">${dr > 0 ? '+' : '−'}${Math.abs(dr)}</span><span>${G.online ? 'online rating' : 'AI rating'}</span><span class="num muted">${(G.online ? 1120 : 1184) + dr}</span>`;
  $('#dQ').style.display = h ? 'none' : ''; if (!h) { $('#dQi').src = oppImg; $('#dQt').textContent = '“' + QUOTES[o.id][res === 'win' ? 1 : 0] + '”'; }
  const s = G.stats;
  $('#dC').innerHTML = G.rated ? `${G.online ? 'You played a person, so' : 'Rated game, so'} I stayed quiet. Your review is ready, with 3 moments worth a look.` : s.back ? `You reconsidered ${s.back} held move${s.back > 1 ? 's' : ''}. Checking what’s attacked before you let go is exactly the habit we’re building.` : s.risky ? 'You played through a held move. The review shows what it cost, and what you could have played instead.' : 'No held moves this game. The review shows where it was decided.';
  $('#dX').innerHTML = [['Moves', G.n], ['Held moves', s.held], ['Key moments', 3]].map(([l, v]) => `<div><b class="num">${v}</b><small>${l}</small></div>`).join('');
  $('#dNew').dataset.go = h ? 'online' : 'gallery';
  setTimeout(() => go('done'), quick ? 0 : 700);
}
$('#dRev').onclick = () => { REV_FRESH = true; go('review'); };
$('#dRe').onclick = () => startMatch(MATCH);

/* ---------- review ---------- */
const MOM = [
  { n: 1, mv: 7, kind: 'Good habit · move 7', col: '#5CF2C0', fen: START, played: ['b1', 'd2'], pl: 'You played Nbd2', better: null,
    t: 'You developed your last knight instead of moving a piece twice. That’s the opening habit we’ve been working on.', long: 'Every piece that joins the game early is one more defender and one more attacker later. Nbd2 also prepares Nf1–g3, a common regrouping in this structure.' },
  { n: 2, mv: 18, kind: 'Missed chance · move 18', col: '#E6C27A', fen: 'r4rk1/pp3ppp/2qpb3/3Np3/4P3/1B6/PPP2PPP/R2Q1RK1', played: ['c2', 'c4'], pl: 'You played c4', better: ['d5', 'e7'], bl: 'Better · Ne7+', fork: ['g8', 'c6'],
    t: 'c4 protects your knight, which is sensible. But a check was available, and checks come first.', tb: 'Ne7+ attacks the king and the queen at once, a <button class="chip" data-sheet="fork">fork</button>. Once the king steps aside, Nxc6 wins the queen.', long: 'Before any quiet move, run through checks, captures and threats, in that order. Here the first check you look at wins the game: the king must move, and the queen on c6 has no defender.' },
  { n: 3, mv: 23, kind: 'Turning point · move 23', col: '#FF7D5C', fen: 'r4rk1/pp3ppp/2qp4/4p3/2P1P3/PB6/1P3PPP/R2Q1RK1', played: ['d1', 'g4'], pl: 'You played Qg4', better: ['d1', 'd3'], bl: 'Better · Qd3', guard: 'b3',
    t: 'Qg4 eyes the king, but it took the queen’s protection away from your bishop on b3. Tomasz answered Qb6.', tb: 'Qd3 keeps the bishop protected along the third rank and still watches the kingside.', long: 'When a piece leaves its post, ask what it was guarding. On d1 the queen quietly defended b3 through c2. Once it left, b3 became the loose piece Tomasz was looking for.' }
];
const ADV = [0,.1,.2,.1,.3,.4,.5,.4,.6,.8,.9,1.1,1.2,1,1.3,1.5,1.6,1.8,1.4,1.5,1.3,1.2,-.8,-1.2,-1.5,-1.9,-2.3,-2.6,-3,-3.4,-3.9,-4.3,-4.8,-5];
let mi = 1, view = 'better', revTimer, longOn = false;
function initReview() {
  rev = new BoardView($('#glRev'), { elev: 1.0, top: 4, bot: 4, fov: 28, pad: 40 }, () => cur === 'review');
  rev.onSwitch = () => showMoment(mi);
  $('#rvView').onclick = () => setBoard(PREF.board === '3d' ? '2d' : '3d');
  const W = 358, H = 100, cy = 54, sc = 8, x = i => (i / 33) * (W - 8) + 4, y = v => cy - v * sc;
  const line = ADV.map((v, i) => `${i ? 'L' : 'M'}${x(i).toFixed(1)} ${y(v).toFixed(1)}`).join('');
  $('#rib').innerHTML = `<svg viewBox="0 0 ${W} ${H}" preserveAspectRatio="none" aria-hidden="true">
    <defs><linearGradient id="ga" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#E6C27A" stop-opacity=".45"/><stop offset=".5" stop-color="#E6C27A" stop-opacity="0"/><stop offset=".5" stop-color="#FF7D5C" stop-opacity="0"/><stop offset="1" stop-color="#FF7D5C" stop-opacity=".45"/></linearGradient>
    <clipPath id="up"><rect x="0" y="0" width="${W}" height="${cy}"/></clipPath><clipPath id="dn"><rect x="0" y="${cy}" width="${W}" height="${H}"/></clipPath><filter id="gl"><feGaussianBlur stdDeviation="2.5"/></filter></defs>
    <line x1="0" x2="${W}" y1="${cy}" y2="${cy}" stroke="rgba(255,255,255,.12)" stroke-dasharray="2 4"/>
    <path d="${line}L${x(33)} ${cy}L${x(0)} ${cy}Z" fill="url(#ga)" style="stroke-dasharray:none;animation:none"/>
    <path d="${line}" fill="none" stroke="#E6C27A" stroke-width="5" opacity=".35" filter="url(#gl)" clip-path="url(#up)"/><path d="${line}" fill="none" stroke="#FF7D5C" stroke-width="5" opacity=".35" filter="url(#gl)" clip-path="url(#dn)"/>
    <path d="${line}" fill="none" stroke="#F7E7C4" stroke-width="1.8" clip-path="url(#up)"/><path d="${line}" fill="none" stroke="#FFB39E" stroke-width="1.8" clip-path="url(#dn)"/>
    <line id="scrub" x1="0" x2="0" y1="0" y2="${H}" stroke="rgba(255,255,255,.5)"/></svg><span class="ax" style="top:24px">You better</span><span class="ax" style="bottom:2px">Tomasz better</span>` +
    MOM.map((m, i) => `<button class="pin" data-i="${i}" style="left:${(x(m.mv - 1) / W * 100).toFixed(1)}%;top:${Math.max(0, y(ADV[m.mv - 1]) - 40)}px;background:${m.col};color:${m.col}" aria-label="Moment ${m.n}"><span style="color:#0b0b0b">${m.n}</span></button>`).join('');
  $('#rib').addEventListener('click', e => { const b = e.target.closest('.pin'); if (b) showMoment(+b.dataset.i); });
  $('#sPlayed').onclick = () => { view = 'played'; showMoment(mi); }; $('#sBetter').onclick = () => { view = 'better'; showMoment(mi); };
  $('#mNext').onclick = () => { const n = (mi + 1) % 3; view = MOM[n].better ? 'better' : 'played'; showMoment(n); };
  $('#mSave').onclick = () => toast('Saved to Think it through');
  $('#mMore').onclick = () => { longOn = !longOn; showText(); };
  showMoment(1);
}
function showText() { const m = MOM[mi]; $('#mT').innerHTML = (view === 'better' && m.better ? m.tb : m.t) + (longOn ? `<span style="display:block;margin-top:8px;color:var(--mut)">${m.long}</span>` : ''); $('#mMore').textContent = longOn ? 'Less' : 'Explain more'; }
function showMoment(i) {
  mi = i; const m = MOM[i]; if (!m.better) view = 'played'; longOn = false;
  $$('.rib .pin').forEach((p, k) => p.classList.toggle('on', k === i));
  const sx = (m.mv - 1) / 33 * 350 + 4; $('#scrub').setAttribute('x1', sx); $('#scrub').setAttribute('x2', sx);
  $('#mK').textContent = m.kind; $('#mK').style.color = m.col; $('#mN').textContent = `${i + 1} of 3`;
  $('#sPlayed').textContent = m.pl; $('#sBetter').textContent = m.bl || 'Engine agrees';
  $('#sPlayed').classList.toggle('on', view === 'played'); $('#sBetter').classList.toggle('on', view === 'better'); $('#sBetter').disabled = !m.better; $('#sBetter').style.opacity = m.better ? 1 : .45;
  showText(); $('#mNext').textContent = i < 2 ? `Next · move ${MOM[i + 1].mv}` : 'Back to first';
  clearTimeout(revTimer); rev.clear(); rev.clearFx(); rev.setPosition(parseFen(m.fen));
  const mv = view === 'better' ? m.better : m.played, col = view === 'better' || i === 0 ? 0x5CF2C0 : 0xFF7D5C;
  revTimer = setTimeout(() => {
    rev.beam(mv[0], mv[1], col);
    revTimer = setTimeout(() => rev.move(mv[0], mv[1], () => {
      rev.mark(mv[0], 'last'); rev.mark(mv[1], 'last');
      if (view === 'better' && m.fork) m.fork.forEach((s, k) => { rev.beam(mv[1], s, 0xFF7D5C, 150 + k * 220); rev.mark(s, 'att'); });
      if (view === 'better' && m.guard) { rev.beam(mv[1], m.guard, 0x5CF2C0, 150); rev.mark(m.guard, 'def'); }
      if (view === 'played' && m.guard) rev.mark(m.guard, 'att');
    }), 650);
  }, 350);
}
shows.review = () => {
  if (!REV_FRESH) return; REV_FRESH = false;
  const r = $('#review'); r.classList.add('anl'); clearTimeout(revTimer); rev.clear(); rev.clearFx(); rev.setPosition(parseFen(MOM[1].fen));
  $('#mK').textContent = 'Analysing on your phone'; $('#mK').style.color = 'var(--em)'; $('#mN').textContent = ''; let k = 0;
  const iv = setInterval(() => { k += 2; $('#mT').innerHTML = `Finding the moments that decided the game… <span class="num">${Math.min(34, k)}/34 moves</span><span style="display:block;margin-top:6px;color:var(--dim);font-size:12.5px">Prototype note: the replay shows a sample game.</span>`; if (k >= 34) { clearInterval(iv); r.classList.remove('anl'); showMoment(1); } }, 60);
};

/* ---------- coach tab ---------- */
const RV_FEN = 'r4rk1/pp3ppp/1q1p4/4p3/2P1P1Q1/PB6/1P3PPP/R4RK1';
const HELD_FEN = apply(parseFen(START), { from: 'f3', to: 'd4', piece: 'wN' });
const MOMS = [
  { fen: RV_FEN, cap: 'vs Tomasz · move 24 · the bishop on b3 was left loose', marks: { b3: 'rgba(255,125,92,.65)', b6: 'rgba(230,194,122,.55)' } },
  { fen: MOM[1].fen, cap: 'vs Tomasz · move 18 · a knight fork you missed', arrows: [['d5', 'e7', '#2FC293']] },
  { fen: HELD_FEN, cap: 'vs Marco · move 7 · Nd4 would have hung the knight', marks: { d4: 'rgba(255,125,92,.65)' } }
];
const SKILLS = [
  { k: 'Tactics', v: 58, d: 'Spotting forks, pins and loose pieces, for you and against you.', pat: 'You find two-move tactics well. Knight forks are the blind spot: you missed 3 in your last 5 games.', tr: [3,2,3,2,2,3,1,2,2,1,2,1], unit: 'missed tactics per game' },
  { k: 'Piece safety', v: 38, focus: 1, d: 'Keeping every piece protected or out of reach. The most common way games are lost between 1000 and 1300.', pat: 'You often move a defender away and leave the piece behind it loose, mostly in the middlegame after move 15.', tr: [3,3,2,3,2,2,3,2,1,2,1,1], unit: 'loose pieces per game' },
  { k: 'Opening', v: 52, d: 'Developing pieces, fighting for the centre, castling on time.', pat: 'You move a developed piece twice in 5 of 8 games while a knight or bishop sits at home.', tr: [2,2,3,2,2,1,2,2,1,2,1,1], unit: 'opening slips per game' },
  { k: 'King safety', v: 47, d: 'Castling in time and keeping the pawns in front of your king.', pat: 'You castle after move 12 in 5 of 6 games. Aggressive opponents have started to notice.', tr: [2,1,2,2,1,2,2,1,1,2,1,1], unit: 'king scares per game' },
  { k: 'Calculation', v: 55, d: 'Seeing two or three moves ahead before you commit.', pat: 'Your short calculations are accurate. You stop one move early when the opponent has a forcing reply.', tr: [2,2,2,1,2,2,1,1,2,1,1,1], unit: 'miscalculations per game' },
  { k: 'Positional', v: 63, d: 'Good squares, open files and pawn structure.', pat: 'A strength: you put rooks on open files and rarely create weak pawns.', tr: [1,1,2,1,1,1,0,1,1,0,1,0], unit: 'positional errors per game' },
  { k: 'Endgame', v: 44, d: 'Converting advantages and holding worse positions with few pieces left.', pat: 'You reach endgames in 1 of 4 games, and often hurry the king’s activation.', tr: [1,2,1,2,1,1,2,1,1,1,1,1], unit: 'endgame errors per game' },
  { k: 'Time use', v: 70, d: 'Spending time where the position needs it.', pat: 'A strength: you rarely fall into time trouble and slow down at sharp moments.', tr: [1,1,1,0,1,0,1,0,0,1,0,0], unit: 'time scrambles per game' }
];
function initCoach() {
  const W = 326, H = 300, cx = W / 2, cy = H / 2, R0 = 98, n = SKILLS.length, pt = (i, r) => [cx + Math.sin(i / n * 2 * Math.PI) * r, cy - Math.cos(i / n * 2 * Math.PI) * r];
  const col = v => v >= 60 ? '#E6C27A' : v < 45 ? '#FF7D5C' : '#F4EFE6';
  let s = `<svg viewBox="0 0 ${W} ${H}" aria-hidden="true"><defs><filter id="rg"><feGaussianBlur stdDeviation="3"/></filter><radialGradient id="rf"><stop offset="0" stop-color="#E6C27A" stop-opacity=".04"/><stop offset="1" stop-color="#E6C27A" stop-opacity=".22"/></radialGradient></defs>`;
  [.25, .5, .75, 1].forEach(k => s += `<polygon points="${SKILLS.map((_, i) => pt(i, R0 * k).join(',')).join(' ')}" fill="none" stroke="rgba(255,255,255,${k === 1 ? .13 : .06})"/>`);
  SKILLS.forEach((_, i) => { const [x, y] = pt(i, R0); s += `<line x1="${cx}" y1="${cy}" x2="${x}" y2="${y}" stroke="rgba(255,255,255,.06)"/>`; });
  const poly = SKILLS.map((k, i) => pt(i, R0 * k.v / 100).join(',')).join(' ');
  s += `<polygon points="${poly}" fill="url(#rf)" stroke="#E6C27A" stroke-width="1.5"/><polygon points="${poly}" fill="none" stroke="#E6C27A" stroke-width="5" opacity=".28" filter="url(#rg)"/>`;
  SKILLS.forEach((k, i) => { const [x, y] = pt(i, R0 * k.v / 100); s += `<circle cx="${x}" cy="${y}" r="10" fill="${col(k.v)}" opacity=".3" filter="url(#rg)"/><circle cx="${x}" cy="${y}" r="4.5" fill="${col(k.v)}"/>`; });
  s += '</svg>' + SKILLS.map((k, i) => { const [x, y] = pt(i, R0 + 30); return `<button style="left:${x}px;top:${y}px" class="${k.v >= 60 ? 's' : k.v < 45 ? 'w' : ''}" data-skill="${i}">${k.k} <span class="num">${k.v}</span></button>`; }).join('');
  $('#radar').innerHTML = s;
  const INS = [
    { k: 'Opening · 5 of 8 games', t: 'You move a developed piece twice in the opening while a knight or bishop is still at home.', s: 2, c: '#E6C27A' },
    { k: 'Tactics · 3 missed forks', t: 'You’ve missed 3 forks in your last 5 games. All three were knight checks.', s: 0, c: '#FF9B85' },
    { k: 'Piece safety · improving', t: 'Good news: you blunder less. 1.8 per game a month ago, 0.9 now.', s: 1, c: '#5CF2C0' }
  ];
  $('#insights').innerHTML = INS.map(x => `<button class="ins glass" data-skill="${x.s}"><span class="kk" style="color:${x.c}">${x.k}</span><p>${x.t}</p><span class="ft"><span class="muted" style="font-weight:600">From your last 8 games</span><span style="color:var(--gold)">See the moments</span></span></button>`).join('');
  const r = rng(5); let v = 1146; const pts = []; for (let i = 0; i < 30; i++) { v += (1184 - v) / (30 - i) + (r() - .5) * 8; pts.push(v); }
  $('#ctSpark').setAttribute('d', pts.map((p, i) => `${i ? 'L' : 'M'}${(i / 29 * 138 + 1).toFixed(1)} ${(36 - (p - 1135) / 55 * 32).toFixed(1)}`).join(''));
}
function openSkill(i) { go('skill'); renderSkill(i); }
function ring(v, col) { const C = 2 * Math.PI * 40; return `<svg viewBox="0 0 96 96" width="96" height="96"><circle cx="48" cy="48" r="40" fill="none" stroke="rgba(255,255,255,.08)" stroke-width="8"/><circle cx="48" cy="48" r="40" fill="none" stroke="${col}" stroke-width="8" stroke-linecap="round" stroke-dasharray="${C * v / 100} ${C}" transform="rotate(-90 48 48)" style="filter:drop-shadow(0 0 6px ${col})"/><text x="48" y="56" text-anchor="middle" fill="#F4EFE6" font-family="JetBrains Mono" font-size="22" font-weight="600">${v}</text></svg>`; }
function renderSkill(i) {
  const s = SKILLS[i], col = s.v >= 60 ? '#E6C27A' : s.v < 45 ? '#FF7D5C' : '#F4EFE6', max = Math.max(...s.tr, 1);
  $('#skillP').innerHTML = `
    <div><span class="kk" style="color:${col}">${s.v >= 60 ? 'Strength' : s.v < 45 ? 'Working on' : 'Steady'}</span><h1 class="serif" style="margin:4px 0 0;font-size:46px;line-height:1">${s.k}</h1></div>
    <div class="gc glass"><div class="row2"><div style="flex:none">${ring(s.v, col)}</div><p style="margin:0;font-size:14px;line-height:1.5;color:#D3D0C8">${s.d}</p></div></div>
    <div class="sec"><h3>Last 12 games<small>${s.unit}, lower is better</small></h3><div class="gc glass"><div class="bars">${s.tr.map((v, k) => `<i class="${k === 11 ? 'now' : ''}" style="height:${Math.max(4, v / max * 100)}%${s.v >= 60 ? ';background:rgba(230,194,122,' + (k === 11 ? 1 : .45) + ');box-shadow:none' : ''}"></i>`).join('')}</div><div class="row2 muted" style="font-size:11.5px;justify-content:space-between"><span style="flex:none">6 weeks ago</span><span style="flex:none">Latest</span></div></div></div>
    <div class="sec"><h3>Your pattern</h3><div class="gc" style="background:linear-gradient(180deg,rgba(14,34,28,.72),rgba(10,16,18,.72));border:1px solid rgba(92,242,192,.22)"><span class="kk"><span class="orb" style="width:14px;height:14px"></span><span style="color:#BFF5E3">Coach</span></span><p style="margin:0;font-size:15px;line-height:1.5">${s.pat}</p></div></div>
    <div class="sec"><h3>Moments from your games</h3><div class="moms">${MOMS.map(m => `<button class="glass" data-go="revisit">${mini(m.fen, m)}<small>${m.cap}</small></button>`).join('')}</div></div>
    <button class="btn-gold" data-go="revisit" style="flex:none">Think it through · ${s.focus ? 4 : 2} positions</button>`;
}

/* ---------- think it through ---------- */
const R = {};
function initRevisit() {
  rv = new BoardView($('#glRv'), { elev: .92, top: 124, bot: 252, fov: 28, wide: 2.0, pad: 24 }, () => cur === 'revisit');
  rv.onSquare = rvTap; rv.onSwitch = rvDraw;
  $('#rvV2').onclick = () => setBoard(PREF.board === '3d' ? '2d' : '3d');
  $('#rvB').onclick = e => { const b = e.target.closest('[data-r]'); if (b) ({ check: rvCheck, play: rvPlay, again: rvStart, done: () => go('coachtab'), next: () => { toast('Position 2 of 4 uses the same four steps'); rvStart(); } })[b.dataset.r](); };
  rvStart();
}
function rvStart() { Object.assign(R, { b: parseFen(RV_FEN), step: 0, found: [], cands: [], sel: null, legal: [], res: null, busy: false }); rvDraw(); rvPanel(); }
function rvDraw() { rv.setPosition(R.b); rv.clear(); rv.clearFx(); rv.mark('c6', 'last'); rv.mark('b6', 'last'); R.found.forEach(s => rv.mark(s, 'att')); if (R.step === 1) R.cands.forEach(m => rv.beam(m.from, m.to, 0xE6C27A)); }
function rvPanel() {
  $$('#rvSteps span').forEach((s, i) => s.className = i === R.step ? 'on' : i < R.step ? 'did' : '');
  $('#rvK').textContent = ['Step 1 · Scan', 'Step 2 · Candidates', 'Step 3 · Check', 'Step 4 · Commit'][R.step];
  let t = '', c = '', b = '';
  if (R.step === 0) t = 'Tomasz just played <b>…Qb6</b>. Before you choose a move: which of your pieces can the queen take for free? Tap it.';
  if (R.step === 1) { t = 'Now pick up to two moves you’re considering. Tap a piece, then its square. Nothing is played yet.'; c = R.cands.map(m => `<div class="cand"><b>${san(m)}</b><span class="muted">candidate</span></div>`).join(''); b = `<button class="btn-em" data-r="check" ${R.cands.length ? '' : 'disabled style="opacity:.4"'}>Check ${R.cands.length > 1 ? 'both' : 'it'}</button>`; }
  if (R.step === 2) { t = R.res.summary; c = R.res.rows.map(r => `<div class="cand ${r.ok ? 'ok' : 'no'}"><b>${san(r.m)}</b><span>${r.ok ? '<span style="color:var(--em);font-weight:700">Holds up</span>' : `<span style="color:#FFB39E;font-weight:700">After …${san(r.rep)}</span> ${r.rep && r.rep.cap ? `you lose the ${NAMES[r.rep.cap[1]]}` : 'you’re worse'}`}</span></div>`).join(''); b = `<button class="btn-em" data-r="play">Play ${san(R.res.pick)}</button><button class="btn-txt" data-r="again" style="flex:none">Start over</button>`; }
  if (R.step === 3) { t = 'Habit check: you scanned the threat, compared candidates and checked the reply before moving. That routine is what stops loose pieces.'; c = '<div class="cand ok"><span style="color:var(--em);font-weight:800">✓ Scan · ✓ Candidates · ✓ Check</span></div>'; b = '<button class="btn-em" data-r="next">Next position</button><button class="btn-txt" data-r="done" style="flex:none">Done</button>'; }
  $('#rvTx').innerHTML = t; $('#rvC').innerHTML = c; $('#rvB').innerHTML = b;
}
function rvTap(sq) {
  if (R.busy) return;
  if (R.step === 0) {
    const p = R.b[sq]; if (!p || p[0] !== 'w') return toast('Tap one of your own pieces');
    const att = attackersOf(R.b, sq, 'b'), def = defendersOf(R.b, sq, 'w');
    if (att.length && !def.length) {
      R.found.push(sq); rv.mark(sq, 'att'); att.forEach((a, i) => rv.beam(a, sq, 0xFF7D5C, i * 150));
      $('#rvTx').innerHTML = `Yes. Your <b>${NAMES[p[1]]} on ${sq}</b> is attacked and nothing defends it. That’s a loose piece.`;
      R.busy = true; setTimeout(() => { R.busy = false; R.step = 1; rv.clearFx(); rvPanel(); }, 1700);
    } else if (att.length) { toast(`${sq} is attacked, but defended ${def.length} time${def.length > 1 ? 's' : ''}`); rv.mark(sq, 'def'); setTimeout(() => rv.clear(['def']), 1200); }
    else toast(`Nothing attacks ${sq}. Follow the queen’s lines from b6.`);
    return;
  }
  if (R.step !== 1) return;
  const m = R.legal.find(x => x.to === sq);
  if (R.sel && m) { rv.settle(R.sel); R.sel = null; R.legal = []; rv.clear(['sel', 'dot']); if (R.cands.length >= 2) R.cands.shift(); R.cands.push(m); rv.clearFx(); R.cands.forEach(c => rv.beam(c.from, c.to, 0xE6C27A)); rvPanel(); return; }
  if (R.b[sq] && R.b[sq][0] === 'w') { if (R.sel) rv.settle(R.sel); rv.clear(['sel', 'dot']); R.sel = sq; R.legal = gen(R.b, 'w').filter(x => x.from === sq && !(x.cap && x.cap[1] === 'K')); rv.liftTo(sq, TOP + .22); rv.mark(sq, 'sel'); R.legal.forEach(x => rv.dot(x.to, !!x.cap)); }
}
function rvCheck() {
  const best = bestMove(R.b, 'w', 3);
  const rows = R.cands.map(m => { const after = apply(R.b, m), v = -nega(after, 'b', 2, -1e9, 1e9), rep = bestMove(after, 'b', 2).m; return { m, ok: best.v - v < .7, rep }; });
  const okRow = rows.find(r => r.ok);
  R.res = { rows, pick: okRow ? okRow.m : best.m, summary: okRow ? `<b>${san(okRow.m)}</b> holds up. ${rows.length > 1 && rows.some(r => !r.ok) ? 'The other candidate runs into a reply you can see on the board.' : 'Nothing is left loose.'}` : `Both run into a reply. One move keeps everything safe: <b style="color:var(--em)">${san(best.m)}</b>.` };
  rv.clearFx(); rv.clear(['sel', 'dot']);
  rows.forEach((r, i) => { rv.beam(r.m.from, r.m.to, r.ok ? 0x5CF2C0 : 0xFF7D5C, i * 260); if (!r.ok && r.rep) rv.beam(r.rep.from, r.rep.to, 0xFF7D5C, 520 + i * 260); });
  if (!okRow) rv.beam(best.m.from, best.m.to, 0x5CF2C0, 900);
  R.step = 2; rvPanel();
}
function rvPlay() { const m = R.res.pick; R.busy = true; rv.clearFx(); rv.move(m.from, m.to, () => { R.b = apply(R.b, m); R.busy = false; R.step = 3; rv.clear(); rv.mark(m.from, 'last'); rv.mark(m.to, 'last'); rvPanel(); }); }

/* ---------- progress ---------- */
function initProgress() {
  const r = rng(11), ai = [], ol = []; let v = 1102, w = 1078;
  for (let i = 0; i < 90; i++) { v += (1184 - v) / (90 - i) + (r() - .5) * 14; ai.push(v); w += (1120 - w) / (90 - i) + (r() - .5) * 18; ol.push(w); }
  ai[89] = 1184; ol[89] = 1120;
  const P = { k: 'ai', d: 90 };
  const worst = OPP.map(o => ({ o, s: (o.rec[0] + o.rec[2] / 2) / Math.max(1, o.rec[0] + o.rec[1] + o.rec[2]) })).filter(x => x.o.rec.reduce((a, b) => a + b) > 1).sort((a, b) => a.s - b.s)[0];
  $('#progP').innerHTML = `
    <div><h1 class="serif" style="margin:0;font-size:44px;line-height:1">Progress</h1><p class="muted" style="margin:6px 0 0;font-size:14px">Every number here answers a question about your chess.</p></div>
    <div class="sec"><h3>Am I getting stronger?</h3><div class="gc glass">
      <div class="sg" id="prK"><button data-v="ai" class="on">AI practice</button><button data-v="ol">Online rapid</button></div>
      <div class="row2" style="align-items:baseline"><span style="flex:none"><span class="num" style="font-size:36px" id="prV"></span> <b id="prD"></b></span><span class="muted" style="font-size:12.5px;text-align:right" id="prN"></span></div>
      <div class="chart" id="prC"></div>
      <div class="sg" id="prR"><button data-v="30">30 days</button><button data-v="90" class="on">90 days</button></div>
      <p class="muted" style="margin:0;font-size:12.5px">AI and online ratings are kept separate. Coached games don’t count.</p>
    </div></div>
    <div class="sec"><h3>Who do I struggle against?<small>Your score by opponent style</small></h3><div class="gc glass">
      ${OPP.map(o => { const [W, L, D] = o.rec, t = W + L + D || 1; return `<div class="srow"><img src="${portraits[o.id]}" alt=""><div><b>${o.style}</b><small>${o.name} · ${W + L + D} games</small><div class="stack"><i style="flex:${W};background:var(--em)"></i><i style="flex:${D};background:#6b6e78"></i><i style="flex:${L};background:var(--coral)"></i></div></div><span class="num" style="text-align:right;font-size:15px">${Math.round((W + D / 2) / t * 100)}%</span></div>`; }).join('')}
      <p style="margin:0;font-size:14px;line-height:1.45"><span class="orb" style="display:inline-block;width:12px;height:12px;vertical-align:-1px;margin-right:6px"></span>${worst.o.style.replace('The ', '')}s are your hardest match-up: you score ${Math.round(worst.s * 100)}% against ${worst.o.name.split(' ')[0]}.</p>
    </div></div>
    <div class="sec"><h3>Am I blundering less?</h3><div class="gc glass">
      <div class="row2" style="align-items:flex-end"><span style="flex:none"><span class="num" style="font-size:36px">0.9</span><small class="muted" style="display:block;font-size:12.5px">blunders per game this week</small></span><span style="flex:none;color:var(--em);font-weight:800;text-align:right">down from 1.8</span></div>
      <div class="bars" style="height:70px">${[2.1, 1.9, 1.8, 1.6, 1.4, 1.2, 1.0, .9].map((x, i) => `<i style="height:${x / 2.1 * 100}%;background:${i === 7 ? 'var(--em)' : 'rgba(92,242,192,.32)'};${i === 7 ? 'box-shadow:0 0 14px rgba(92,242,192,.5)' : ''}"></i>`).join('')}</div>
      <div class="row2 muted" style="font-size:11.5px;justify-content:space-between"><span style="flex:none">8 weeks ago</span><span style="flex:none">This week</span></div>
    </div></div>
    <div class="sec"><h3>Where are my games decided?</h3><div class="gc glass" style="gap:14px">
      ${[['Opening', 'Solid. You rarely lose here.', 74, 'var(--em)'], ['Middlegame', 'Where most points slip away', 36, 'var(--coral)'], ['Endgame', 'Reached in 1 of 4 games', 52, 'var(--gold)']].map(([a, b, p, c]) => `<div class="phase"><span><b style="font-size:13.5px">${a}</b></span><span><div><i style="width:${p}%;background:${c}"></i></div><small class="muted" style="display:block;font-size:12px;margin-top:4px">${b}</small></span></div>`).join('')}
    </div></div>`;
  const draw = () => {
    const s = (P.k === 'ai' ? ai : ol).slice(-P.d), W = 326, H = 170, lo = Math.min(...s) - 8, hi = Math.max(...s) + 8, X = i => i / (s.length - 1) * W, Y = v => H - 18 - (v - lo) / (hi - lo) * (H - 30);
    const d = s.map((v, i) => `${i ? 'L' : 'M'}${X(i).toFixed(1)} ${Y(v).toFixed(1)}`).join('');
    $('#prC').innerHTML = `<svg viewBox="0 0 ${W} ${H}" preserveAspectRatio="none" aria-label="Rating chart"><defs><linearGradient id="pa" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#E6C27A" stop-opacity=".35"/><stop offset="1" stop-color="#E6C27A" stop-opacity="0"/></linearGradient><filter id="pg"><feGaussianBlur stdDeviation="3"/></filter></defs>
      ${[0, .5, 1].map(k => `<line x1="0" x2="${W}" y1="${12 + k * (H - 30)}" y2="${12 + k * (H - 30)}" stroke="rgba(255,255,255,.06)"/>`).join('')}
      <path d="${d}L${W} ${H}L0 ${H}Z" fill="url(#pa)"/><path d="${d}" fill="none" stroke="#E6C27A" stroke-width="5" opacity=".35" filter="url(#pg)"/><path d="${d}" fill="none" stroke="#F7E1B0" stroke-width="2"/>
      <circle cx="${W}" cy="${Y(s[s.length - 1])}" r="5" fill="#F7E1B0" style="filter:drop-shadow(0 0 6px #E6C27A)"/>
      <text x="2" y="24" fill="#858895" font-size="10.5" font-family="JetBrains Mono">${Math.round(hi - 8)}</text><text x="2" y="${H - 22}" fill="#858895" font-size="10.5" font-family="JetBrains Mono">${Math.round(lo + 8)}</text></svg>`;
    const dv = Math.round(s[s.length - 1] - s[0]); $('#prV').textContent = Math.round(s[s.length - 1]); $('#prD').textContent = (dv >= 0 ? '+' : '−') + Math.abs(dv); $('#prD').style.color = dv >= 0 ? 'var(--em)' : 'var(--coral)'; $('#prN').textContent = `${P.k === 'ai' ? 'AI practice' : 'Online rapid'} · last ${P.d} days`;
  };
  seg('prK', 'ai', v => { P.k = v; draw(); }); seg('prR', 90, v => { P.d = +v; draw(); }); draw();
}

/* ---------- history ---------- */
const GAMES = [
  { o: 'tomasz', r: 'L', when: 'Today', mv: 34, kind: 'AI · coached' }, { h: 'kofi', r: 'W', when: 'Yesterday', mv: 29, kind: 'Online · casual' },
  { o: 'elena', r: 'W', when: '2 days ago', mv: 41, kind: 'AI · rated', dl: '+12' }, { o: 'ada', r: 'D', when: '4 days ago', mv: 58, kind: 'AI · coached' },
  { h: 'lena', r: 'L', when: '5 days ago', mv: 27, kind: 'Online · rated', dl: '−9' }, { o: 'marco', r: 'W', when: '1 week ago', mv: 38, kind: 'AI · coached' },
  { o: 'elena', r: 'W', when: '1 week ago', mv: 45, kind: 'AI · rated', dl: '+11' }, { o: 'iris', r: 'L', when: '2 weeks ago', mv: 36, kind: 'AI · rated', dl: '−8' }
];
function initHistory() {
  const C = 2 * Math.PI * 36;
  $('#hRing').innerHTML = `<circle cx="43" cy="43" r="36" fill="none" stroke="rgba(255,255,255,.08)" stroke-width="8"/><circle cx="43" cy="43" r="36" fill="none" stroke="#5CF2C0" stroke-width="8" stroke-linecap="round" stroke-dasharray="${C * .57} ${C}" transform="rotate(-90 43 43)" style="filter:drop-shadow(0 0 6px rgba(92,242,192,.6))"/><text x="43" y="48" text-anchor="middle" fill="#F4EFE6" font-family="JetBrains Mono" font-size="17" font-weight="600">57%</text>`;
  const F = [['all', 'All'], ['W', 'Wins'], ['L', 'Losses'], ['D', 'Draws'], ['ai', 'vs AI'], ['on', 'Online'], ['rated', 'Rated']];
  $('#hChips').innerHTML = F.map(([k, l], i) => `<button data-f="${k}" class="${i ? '' : 'on'}">${l}</button>`).join('');
  const rib = (g, i) => { const r = rng(i + 3), end = g.r === 'W' ? 3 : g.r === 'L' ? -3 : 0; let v = 0; const p = []; for (let k = 0; k < 20; k++) { v += (end - v) / (20 - k) + (r() - .5) * 1.4; p.push(v); } return p.map((y, k) => `${k ? 'L' : 'M'}${(k / 19 * 68 + 1).toFixed(1)} ${(11 - y * 2.6).toFixed(1)}`).join(''); };
  const draw = f => {
    $('#hList').innerHTML = GAMES.map((g, i) => ({ g, i })).filter(({ g }) => f === 'all' || g.r === f || (f === 'ai' && g.o) || (f === 'on' && g.h) || (f === 'rated' && /rated/.test(g.kind))).map(({ g, i }) => {
      const o = g.o && OPP.find(x => x.id === g.o), nm = o ? o.name : HUM[g.h].name, img = o ? portraits[o.id] : HUM[g.h].img;
      return `<button class="hrow glass" data-go="review"><img src="${img}" alt=""><span><b>${nm}</b><small>${g.when} · ${g.mv} moves · ${g.kind}${g.dl ? ` · <span class="num" style="color:${g.dl[0] === '+' ? 'var(--em)' : 'var(--coral)'}">${g.dl}</span>` : ''}</small></span><span style="display:flex;align-items:center;gap:8px"><svg width="70" height="22" viewBox="0 0 70 22" aria-hidden="true"><path d="${rib(g, i)}" fill="none" stroke="${g.r === 'W' ? '#5CF2C0' : g.r === 'L' ? '#FF7D5C' : '#A9ABB6'}" stroke-width="1.8"/></svg><span class="res ${g.r}">${g.r}</span></span></button>`;
    }).join('') || '<p class="muted" style="text-align:center">No games match this filter.</p>';
  };
  $('#hChips').onclick = e => { const b = e.target.closest('button'); if (!b) return; $$('#hChips button').forEach(x => x.classList.toggle('on', x === b)); draw(b.dataset.f); };
  draw('all');
}

/* ---------- settings ---------- */
function initPrefs() {
  const p3 = prev3dUrl || (prev3dUrl = make3dPreview());
  const it = (t, s, r) => `<div class="it"><span class="tx"><b>${t}</b>${s ? `<small>${s}</small>` : ''}</span>${r}</div>`;
  const tg = on => `<button class="tg" role="switch" aria-checked="${on}" aria-label="Toggle"></button>`, chev = v => `<span class="val">${v} ›</span>`;
  const stat = (l, v) => `<div class="gc" style="flex:1;padding:10px 12px;gap:2px;background:rgba(255,255,255,.035);border:1px solid var(--line)"><small class="muted" style="font-size:11.5px;font-weight:700">${l}</small><b class="num" style="font-size:20px">${v}</b></div>`;
  $('#prefsP').innerHTML = `
    <div class="gc glass"><div class="prof"><img src="${portraits.dana}" alt=""><div style="flex:1"><b style="font:400 32px/1 'Instrument Serif',serif">Dana</b><small class="muted" style="display:flex;align-items:center;gap:6px;font-size:13px;margin-top:6px">dana@example.com <span class="pill g" style="height:20px">Verified</span></small></div></div>
      <div class="row2">${stat('AI rating', 1184)}${stat('Online rapid', 1120)}${stat('Games', 23)}</div></div>
    <div class="sec"><h3>Board</h3><div class="grp glass">
      <div class="it col"><span class="tx"><b>Board view</b><small>You can also switch from any board.</small></span><div class="bchoice" style="margin-top:10px"><button class="glass ${PREF.board === '3d' ? 'on' : ''}" data-board="3d"><img src="${p3}" alt=""><b>3D stage</b></button><button class="glass ${PREF.board === '2d' ? 'on' : ''}" data-board="2d">${mini(START)}<b>2D classic</b></button></div></div>
      <div class="it col"><span class="tx"><b>Board colours</b></span><div class="sw" style="margin-top:10px">${Object.entries(THEMES).map(([k, t]) => `<button data-theme="${k}" class="${PREF.theme === k ? 'on' : ''}"><span><i style="background:${t.l}"></i><i style="background:${t.d}"></i><i style="background:${t.d}"></i><i style="background:${t.l}"></i></span>${t.name}</button>`).join('')}</div></div>
      ${it('Coordinates', '', tg(true))}${it('Show legal moves', '', tg(true))}${it('Confirm moves', 'Tap twice before a move is played', tg(false))}
    </div></div>
    <div class="sec"><h3>Coaching</h3><div class="grp glass">
      <div class="it col"><span class="tx"><b>Default coach</b><small>For coached games. Rated and online games stay quiet.</small></span><div class="sg em" id="prefLvl" style="margin-top:10px"><button data-v="0">Subtle</button><button data-v="1">Guided</button><button data-v="2">Direct</button></div></div>
      ${it('Think it through at critical moments', 'Offered 2–4 times a game', tg(true))}
      ${it('Richer explanations', 'Uses online AI. Off keeps coaching short and on your phone.', tg(true))}
    </div></div>
    <div class="sec"><h3>Offline</h3><div class="grp glass">
      ${it('Offline opponents', 'All 5 AI opponents and on-device analysis', '<button class="btn-line" id="dlBtn" style="height:38px;padding:0 12px;font-size:13px">Get · 42 MB</button>')}
      ${it('Keep playing when the connection drops', 'AI games continue on your phone', tg(true))}
    </div></div>
    <div class="sec"><h3>Games</h3><div class="grp glass">${it('Default clock', '', chev('15 + 10'))}${it('Default game', '', chev('Coached'))}${it('Move sounds', '', tg(true))}${it('Haptics', '', tg(true))}</div></div>
    <div class="sec"><h3>Notifications</h3><div class="grp glass">${it('Challenges', 'When someone challenges you', tg(true))}${it('Your move', 'In online games', tg(true))}${it('Weekly coach summary', 'One message a week, never more', tg(true))}</div></div>
    <div class="sec"><h3>Account and privacy</h3><div class="grp glass">${it('Export my games', 'All games as PGN', chev(''))}<button class="it" data-sheet="cal"><span class="tx"><b>What ratings mean</b></span><span class="val">›</span></button>${it('Sign out', '', chev(''))}<button class="it" data-sheet="delete"><span class="tx"><b style="color:#FFB39E">Delete account</b><small>Removes games, ratings and coach history</small></span></button></div></div>
    <p class="muted" style="text-align:center;font-size:12px;margin:0">ChessMind prototype v0.3</p>`;
  seg('prefLvl', PRE.level, v => { PRE.level = +v; toast('Default coach: ' + LV[v]); });
  $('#prefsP').addEventListener('click', e => { const t = e.target.closest('[data-theme]'); if (!t) return; applyTheme(t.dataset.theme); $$('[data-theme]').forEach(b => b.classList.toggle('on', b === t)); toast(THEMES[t.dataset.theme].name + ' board'); });
  $('#dlBtn').onclick = () => { const b = $('#dlBtn'); if (b.disabled) return; b.disabled = true; let k = 0; const iv = setInterval(() => { k += 7; b.textContent = Math.min(100, k) + '%'; if (k >= 100) { clearInterval(iv); b.textContent = 'Ready ✓'; } }, 90); };
}

/* ---------- sheets ---------- */
const SHEETS = {
  cal: () => { const pos = e => ((e - 1000) / 400 * 100).toFixed(1) + '%'; return `<h2 class="serif" style="margin:0;font-size:34px;line-height:1.05">What a rating means here</h2>
    <p style="margin:0;line-height:1.55;color:#D3D0C8">Each AI opponent plays like a typical person at its rating. We test them against real games and keep testing. Opponents learn from experience, but an advertised rating only changes after it has been re-tested, and we tell you when it does.</p>
    <div class="gc glass"><div style="position:relative;height:92px">${OPP.map(o => `<img src="${portraits[o.id]}" alt="${o.name}" style="position:absolute;top:0;left:${pos(o.elo)};width:34px;height:34px;border-radius:10px;transform:translateX(-50%);box-shadow:0 0 0 1px ${o.acc}">`).join('')}
      <div style="position:absolute;left:0;right:0;top:48px;height:4px;border-radius:2px;background:linear-gradient(90deg,#4FD1A1,#E6C27A,#FF7D5C)"></div>
      <span style="position:absolute;top:40px;left:${pos(1184)};width:2px;height:20px;background:#fff;box-shadow:0 0 8px #fff"></span><span class="num" style="position:absolute;top:64px;left:${pos(1184)};transform:translateX(-50%);font-size:11.5px;font-weight:700">You 1184</span>
      <span class="num muted" style="position:absolute;top:64px;left:0;font-size:11px">1000</span><span class="num muted" style="position:absolute;top:64px;right:0;font-size:11px">1400</span></div></div>
    <p class="muted" style="margin:0;font-size:13.5px">Your AI rating (1184) and online rating (1120) are separate, and coached games change neither.</p><button class="btn-gold" data-close>Got it</button>`; },
  fork: () => `<span class="kk" style="color:var(--em)">Concept</span><h2 class="serif" style="margin:-6px 0 0;font-size:40px">Fork</h2>
    <div style="width:220px;align-self:center">${mini(apply(parseFen(MOM[1].fen), { from: 'd5', to: 'e7', piece: 'wN' }), { arrows: [['e7', 'g8', '#FF7D5C'], ['e7', 'c6', '#FF7D5C']], marks: { e7: 'rgba(92,242,192,.55)', g8: 'rgba(255,125,92,.5)', c6: 'rgba(255,125,92,.5)' } })}</div>
    <p style="margin:0;line-height:1.55">One piece attacks two targets at once. Your opponent can only save one. Knights are the classic forkers because their jumps are easy to miss.</p>
    <p class="muted" style="margin:0;font-size:13.5px">In your games: 3 forks missed this month, all with knights.</p><div class="row2"><button class="btn-line" data-close>Close</button><button class="btn-em" data-go="revisit" data-close>Practise forks</button></div>`,
  reset: () => `<h2 class="serif" style="margin:0;font-size:34px">Reset your password</h2><p class="muted" style="margin:0">We’ll email you a link. It expires in an hour.</p><div class="fld"><label for="rsE">Email</label><input class="inp" id="rsE" type="email" autocomplete="email" placeholder="you@example.com"></div><button class="btn-gold" onclick="document.getElementById('sh').classList.remove('on')">Send reset link</button>`,
  delete: () => `<h2 class="serif" style="margin:0;font-size:34px">Delete your account?</h2><p style="margin:0;line-height:1.55;color:#D3D0C8">This permanently deletes your games, ratings, coach history and what opponents have learned about you. It can’t be undone.</p><div class="row2"><button class="btn-line" data-close>Export my games first</button><button class="btn-gold" style="height:46px;background:linear-gradient(180deg,#FF9B85,#E2603F);box-shadow:0 4px 0 #7A2A18;color:#2A0A04" data-close>Delete</button></div>`
};
function openSheet(k) { $('#shB').innerHTML = '<i class="handle"></i>' + SHEETS[k](); $('#sh').classList.add('on'); }

/* ---------- online ---------- */
const OL = { mode: 'rated', tc: '15+10' };
let srT = [];
function initOnline() {
  $('#kofiImg').src = HUM.kofi.img;
  seg('olMode', 'rated', v => OL.mode = v);
  $('#olTc').onclick = e => { const b = e.target.closest('button'); if (!b) return; $$('#olTc button').forEach(x => x.classList.toggle('on', x === b)); OL.tc = b.dataset.v; };
  $('#olFind').onclick = () => {
    $('#search').classList.add('on'); $('#srT').textContent = 'Finding an opponent'; $('#srS').textContent = `${OL.mode === 'rated' ? 'Rated' : 'Casual'} · ${OL.tc} · near 1120`; let s = 0; $('#srTime').textContent = '0:00';
    srT.push(setInterval(() => { s++; $('#srTime').textContent = fmt(s); if (s === 2) $('#srS').textContent = `${OL.mode === 'rated' ? 'Rated' : 'Casual'} · ${OL.tc} · widening to ±150`; }, 1000));
    srT.push(setTimeout(() => { $('#srT').textContent = 'Opponent found'; $('#srS').textContent = 'lena.k · 1134 · connected'; }, 3600));
    srT.push(setTimeout(() => { srX(); startMatch({ human: HUM.lena, rated: OL.mode === 'rated', clock: OL.tc, level: 1, opp: OPP[3] }); }, 4600));
  };
  const srX = () => { srT.forEach(t => { clearInterval(t); clearTimeout(t); }); srT = []; $('#search').classList.remove('on'); };
  $('#srX').onclick = srX;
  $('#chYes').onclick = () => startMatch({ human: HUM.kofi, rated: false, clock: '15+10', level: 1, opp: OPP[3] });
  $('#chNo').onclick = () => { $('#chal').style.display = 'none'; toast('Challenge declined'); };
  $('#chFriend').onclick = () => toast('Opens username search and an invite link');
}
$('#tDisc').onclick = () => {
  if (cur !== 'match' || !G.online || G.over) return toast('Start an online match first: Play → Online');
  G.paused = true; const n = $('#net'); let s = 45;
  n.innerHTML = `<span class="orb" style="width:12px;height:12px;background:radial-gradient(circle at 35% 30%,#fff,#FF7D5C 40%,#7a2a18);box-shadow:0 0 12px #FF7D5C"></span><span>${MATCH.human.name} lost connection · clocks paused · <span class="num" id="netS">0:45</span></span>`; n.classList.add('on');
  $('#oppSub').innerHTML = '<span class="dotg" style="display:inline-block;margin-right:6px;background:var(--coral);box-shadow:0 0 8px var(--coral)"></span>Reconnecting…';
  const iv = setInterval(() => { s--; const e = $('#netS'); if (e) e.textContent = fmt(s); }, 1000);
  setTimeout(() => { clearInterval(iv); n.innerHTML = `<span class="dotg"></span><span>${MATCH.human.name} is back · clocks running</span>`; oppSub(); G.paused = false; setTimeout(() => n.classList.remove('on'), 1800); }, 4200);
};

/* ---------- boot ---------- */
function fitPhone() { const p = $('#phone'); if (innerWidth <= 820) { p.style.transform = ''; return; } p.style.transform = `scale(${Math.min(1, (innerHeight - 40) / 844)})`; }
addEventListener('resize', fitPhone); fitPhone();
makePortraits();
HUM.kofi = { name: 'kofi_plays', elo: 1140, img: avatar('kofi', 25) }; HUM.lena = { name: 'lena.k', elo: 1134, img: avatar('lena', 210) };
$$('.pDana').forEach(i => i.src = portraits.dana); $$('.pAda').forEach(i => i.src = portraits.ada);
applyTheme('forest');
let lt = performance.now();
function loop(now) {
  const dt = Math.min(.05, (now - lt) / 1000), t = now / 1000; lt = now;
  for (let i = tweens.length - 1; i >= 0; i--) { const w = tweens[i], p = Math.min(1, (now - w.t0) / w.ms); if (p < 0) continue; w.fn(p, p); if (p >= 1) { tweens.splice(i, 1); w.done && w.done(); } }
  views.forEach(v => { if (v.active && v.active()) v.frame(dt, t); });
  requestAnimationFrame(loop);
}
requestAnimationFrame(loop);
const hs = location.hash.slice(1); go(inits.hasOwnProperty(hs) ? hs : 'onb');
setTimeout(() => $('#boot').classList.add('off'), 150);
window.CM = { go, tap: sq => game && game.onSquare && game.onSquare(sq), rvTap: sq => rvTap(sq), setBoard, openPre, startMatch, endGame, goStep, G, R };

}
