import * as THREE from 'three';
import { mergeVertices } from 'three/addons/utils/BufferGeometryUtils.js';
import { U, MAT, Builder, toy, piece, pieceGeo, clamp, mix, smooth, rng, calm } from './kit.js';
import { CELL, HALF, OPP, PLACES, SKILLS, COL, sqName } from './data.js';

export const SIZE = 300, RES = 512, LAKE = { x: 0, z: 6, r: 22 }, SCELL = 1.3;
export const zones = [...PLACES, ...OPP];
export const colliders = [], platforms = [], lamps = [], spinners = [], npcs = {};

// ---- height field: one function used by the mesh, the shaders (baked) and the physics ----
const hash = (x, y) => { let h = Math.imul(x, 374761393) + Math.imul(y, 668265263) | 0; h = Math.imul(h ^ h >>> 13, 1274126177); return ((h ^ h >>> 16) >>> 0) / 4294967296; };
const noise = (x, y) => { const i = Math.floor(x), j = Math.floor(y), u = smooth(0, 1, x - i), v = smooth(0, 1, y - j); return mix(mix(hash(i, j), hash(i + 1, j), u), mix(hash(i, j + 1), hash(i + 1, j + 1), u), v); };
const fbm = (x, y) => noise(x, y) * .6 + noise(x * 2.1 + 9, y * 2.1) * .28 + noise(x * 4.3, y * 4.3 + 5) * .12;
const PEAKS = [{ x: -84, z: -88, r: 32, h: 40 }, { x: -50, z: -98, r: 22, h: 24 }, { x: -99, z: -52, r: 20, h: 22 }];
export const VOLCANO = { x: 88, z: -92, r: 36, h: 32, crater: 8 };
export function height(x, z) {
  const qx = Math.abs(x) - HALF + 30, qz = Math.abs(z) - HALF + 30;
  const d = Math.hypot(Math.max(qx, 0), Math.max(qz, 0)) + Math.min(Math.max(qx, qz), 0) - 30 + (noise(x * .05 + 3, z * .05) - .5) * 14;
  let h = mix(-9, 2.6 + (fbm(x * .028, z * .028) - .38) * 9, smooth(9, -9, d));
  const ld = Math.hypot(x - LAKE.x, z - LAKE.z) + (noise(x * .2, z * .2) - .5) * 2;
  h = mix(h, Math.min(h, 2.4), smooth(36, 28, ld)); h = mix(h, -4, smooth(27, 17, ld));
  for (const p of zones) if (p.h !== null) { const r = Math.hypot(x - p.x, z - p.z); if (r < p.r + 12) h = mix(h, p.h, smooth(p.r + 12, p.r, r)); }
  for (const p of PEAKS) { const r = Math.hypot(x - p.x, z - p.z); if (r < p.r) h += p.h * (1 - r / p.r) ** 1.5 * (.75 + .5 * noise(x * .15, z * .15)); }
  const v = Math.hypot(x - VOLCANO.x, z - VOLCANO.z);
  if (v < VOLCANO.r) { const k = 1 - v / VOLCANO.r; h += Math.min(VOLCANO.h * k ** 1.35 + (noise(x * .3, z * .3) - .5) * 2, 21) - (v < VOLCANO.crater ? smooth(VOLCANO.crater, 3, v) * 5 : 0); }
  return h;
}
/** Highest thing to stand on at (x, z) for feet at height y. */
export function ground(x, z, y = 1e3) {
  let h = height(x, z), on = null;
  for (const p of platforms) {
    const dx = x - p.x, dz = z - p.z;
    if ((p.r ? dx * dx + dz * dz < p.r * p.r : Math.abs(dx) < p.w && Math.abs(dz) < p.d) && p.top > h && p.top < y + .75) { h = p.top; on = p; }
  }
  return { h, on };
}

const PATHS = [['plaza', [0, 34]], ['plaza', [-30, 60], 'grove'], ['plaza', [14, 72], 'workshop'], ['plaza', [36, 54], 'harbour'], ['harbour', [82, 24], 'tomasz'], ['tomasz', [78, -30], 'marco'], ['marco', [30, -44], 'iris'], ['grove', [-76, 22], 'elena'], ['elena', [-74, -32], 'ada'], ['ada', [-30, -44], 'iris'], [[0, -22], 'iris'], ['iris', [4, -70], 'gate'], ['grove', [-36, 30], [-30, 10], 'elena'], ['harbour', [34, 34], [32, 4], 'tomasz']];
const at = p => Array.isArray(p) ? p : (z => [z.x, z.z])(zones.find(z => z.id === p));
export const pathCurves = PATHS.map(p => new THREE.CatmullRomCurve3(p.map(at).map(([x, z]) => new THREE.Vector3(x, 0, z))));

/** Bakes height and ground colour (alpha = path) into textures that terrain, grass and water share. */
function bake() {
  const c = document.createElement('canvas'); c.width = c.height = RES; const x = c.getContext('2d', { willReadFrequently: true }), k = RES / SIZE;
  x.fillStyle = '#000'; x.fillRect(0, 0, RES, RES); x.translate(RES / 2, RES / 2); x.scale(k, k); x.strokeStyle = '#fff'; x.lineWidth = 4.6; x.lineCap = x.lineJoin = 'round';
  for (const p of pathCurves) { x.beginPath(); p.getPoints(40).forEach((v, i) => i ? x.lineTo(v.x, v.z) : x.moveTo(v.x, v.z)); x.stroke(); }
  x.fillStyle = '#fff'; for (const z of zones) if (z.h !== null) { x.beginPath(); x.arc(z.x, z.z, z.id === 'grove' ? 9.5 : z.r * .62, 0, 7); x.fill(); }
  const path = x.getImageData(0, 0, RES, RES).data, col = new Uint8Array(RES * RES * 4), hgt = new Uint16Array(RES * RES);
  const base = new THREE.Color('#86d65a'), tmp = new THREE.Color(), tints = zones.filter(z => z.tint).map(z => ({ ...z, c: new THREE.Color(z.tint[0]) })), lava = new THREE.Color('#6b4a55'), rgb = {};
  for (let j = 0; j < RES; j++) for (let i = 0; i < RES; i++) {
    const wx = ((i + .5) / RES - .5) * SIZE, wz = ((j + .5) / RES - .5) * SIZE, n = j * RES + i;
    hgt[n] = THREE.DataUtils.toHalfFloat(height(wx, wz));
    tmp.copy(base); const warp = (noise(wx * .08, wz * .08) - .5) * 16;
    for (const z of tints) { const r = Math.hypot(wx - z.x, wz - z.z) + warp, f = smooth(z.r + 24, z.r + 4, r); if (f > 0) tmp.lerp(z.c, f); }
    const v = Math.hypot(wx - VOLCANO.x, wz - VOLCANO.z); tmp.lerp(lava, smooth(36, 24, v));
    tmp.multiplyScalar(.94 + noise(wx * .5, wz * .5) * .12); tmp.getRGB(rgb, THREE.SRGBColorSpace);
    col.set([clamp(rgb.r) * 255, clamp(rgb.g) * 255, clamp(rgb.b) * 255, path[n * 4]], n * 4);
  }
  const ht = new THREE.DataTexture(hgt, RES, RES, THREE.RedFormat, THREE.HalfFloatType), ct = new THREE.DataTexture(col, RES, RES, THREE.RGBAFormat);
  ct.colorSpace = THREE.SRGBColorSpace;
  for (const t of [ht, ct]) { t.magFilter = t.minFilter = THREE.LinearFilter; t.needsUpdate = true; }
  U.hgt = { value: ht }; U.col = { value: ct };
}

const CHECK = `
  float checker(vec2 w){ vec2 c=floor((w+${HALF}.)/${CELL}.); return mod(c.x+c.y,2.); }
  float inBoard(vec2 w){ return step(max(abs(w.x),abs(w.y)),${HALF}.); }
  float n21(vec2 p){ p=fract(p*vec2(123.34,456.21)); p+=dot(p,p+45.32); return fract(p.x*p.y); }
  float vn(vec2 p){ vec2 i=floor(p),f=fract(p); f=f*f*(3.-2.*f); return mix(mix(n21(i),n21(i+vec2(1,0)),f.x),mix(n21(i+vec2(0,1)),n21(i+vec2(1,1)),f.x),f.y); }`;

function terrain(q) {
  const seg = q > 1 ? 320 : 200, g = new THREE.PlaneGeometry(SIZE - 1, SIZE - 1, seg, seg).rotateX(-Math.PI / 2), p = g.attributes.position;
  for (let i = 0; i < p.count; i++) p.setY(i, height(p.getX(i), p.getZ(i)));
  g.computeVertexNormals();
  const m = new THREE.MeshStandardMaterial({ roughness: .92 });
  m.onBeforeCompile = s => {
    s.uniforms.uCol = U.col;
    s.vertexShader = s.vertexShader.replace('#include <common>', '#include <common>\nvarying vec3 vW; varying vec3 vN;').replace('#include <begin_vertex>', '#include <begin_vertex>\nvW=position; vN=normal;');
    s.fragmentShader = s.fragmentShader.replace('#include <common>', `#include <common>\nvarying vec3 vW; varying vec3 vN; uniform sampler2D uCol; ${CHECK}`)
      .replace('#include <color_fragment>', `
        vec2 w=vW.xz; vec4 cm=texture2D(uCol,w/${SIZE}.+.5); float nz=vn(w*.9)*.6+vn(w*3.)*.4;
        vec3 g=cm.rgb; float ck=checker(w), ib=inBoard(w);
        g=mix(g, mix(g*vec3(.50,.68,.66), g*vec3(.98,.97,.88), ck), ib);
        vec2 f=abs(fract((w+${HALF}.)/${CELL}.)-.5)*${CELL}.; float e=${CELL / 2}.-max(f.x,f.y);
        g=mix(g, g*.72, ib*smoothstep(.34,.18,e)); g*=.93+nz*.14;
        float pa=smoothstep(.38,.6,cm.a+(nz-.5)*.12);
        vec2 t=w/1.7; float pc=mod(floor(t.x)+floor(t.y),2.); vec2 tf=abs(fract(t)-.5); float gr=smoothstep(.44,.49,max(tf.x,tf.y));
        vec3 pave=mix(vec3(.90,.70,.42),vec3(.50,.29,.15),pc)*(.94+n21(floor(t))*.12); pave*=1.-gr*.22; g=mix(g*(1.-.25*smoothstep(.2,.45,cm.a)*(1.-pa)),pave,pa);
        g=mix(vec3(1.,.69,.30)*(.94+nz*.1), g, smoothstep(.95,1.5,vW.y+(nz-.5)*.5)); g*=mix(.68,1.,smoothstep(-.3,.45,vW.y));
        float st=smoothstep(.80,.68,vN.y+(nz-.5)*.12); float band=.86+.14*step(.5,fract(vW.y*.32+nz*.25));
        vec3 rock=mix(vec3(.36,.25,.30),vec3(.16,.06,.08),smoothstep(30.,10.,distance(w,vec2(${VOLCANO.x}.,${VOLCANO.z}.))))*band; g=mix(g,rock,st);
        g=mix(g,vec3(.95,.98,1.),smoothstep(9.,13.,vW.y+nz*3.)*smoothstep(.45,.75,vN.y)*step(w.x,-20.));
        diffuseColor.rgb=g;`);
  };
  const mesh = new THREE.Mesh(g, m); mesh.receiveShadow = true; return mesh;
}

function grass(q) {
  const n = [9000, 26000, 62000][q], R = [20, 27, 34][q], g = new THREE.InstancedBufferGeometry(), r = rng(4);
  g.setAttribute('position', new THREE.BufferAttribute(new Float32Array([-1, 0, 0, 1, 0, 0, -.7, .5, 0, .7, .5, 0, 0, 1, 0]), 3)); g.setAttribute('normal', new THREE.BufferAttribute(new Float32Array(15).fill(0).map((_, i) => i % 3 === 1 ? 1 : 0), 3)); g.setIndex([0, 1, 2, 2, 1, 3, 2, 3, 4]);
  const off = new Float32Array(n * 4); for (let i = 0; i < n; i++) off.set([r() * R * 2, r() * R * 2, r(), r()], i * 4);
  g.setAttribute('off', new THREE.InstancedBufferAttribute(off, 4)); g.instanceCount = n;
  const m = new THREE.MeshLambertMaterial({ side: THREE.DoubleSide });
  m.onBeforeCompile = s => {
    Object.assign(s.uniforms, { uCol: U.col, uH: U.hgt, uTime: U.time, uP: U.player });
    s.vertexShader = s.vertexShader.replace('#include <common>', `#include <common>\nattribute vec4 off; uniform sampler2D uCol,uH; uniform float uTime; uniform vec3 uP; varying vec3 vG; varying float vT; ${CHECK}`)
      .replace('#include <begin_vertex>', `
        vec2 w=uP.xz+mod(off.xy-uP.xz,vec2(${2 * R}.))-${R}.; vec2 uv=w/${SIZE}.+.5; vec4 cm=texture2D(uCol,uv); float h=texture2D(uH,uv).r;
        float sl=length(vec2(texture2D(uH,uv+vec2(.004,0.)).r-h,texture2D(uH,uv+vec2(0.,.004)).r-h))/1.2;
        float k=step(cm.a,.22+off.w*.2)*smoothstep(1.35,2.,h)*step(sl,.8)*step(h,12.)*(1.-smoothstep(${R}.*.7,${R}.,distance(w,uP.xz)));
        float H=(.28+.42*off.z)*k*(.75+.5*vn(w*.25)); float a=off.w*6.283; vec2 dir=vec2(cos(a),sin(a));
        vec3 transformed=vec3(w.x,h-.04,w.y); transformed.xz+=dir*position.x*.075*step(.05,k); transformed.y+=position.y*H;
        float gust=sin(uTime*1.6+w.x*.22+w.y*.16)*.5+sin(uTime*2.7+w.x*.6)*.2; vec2 bend=vec2(.55,.3)*gust*.45+(off.zw-.5)*.5;
        vec2 away=w-uP.xz; float pd=length(away); bend+=normalize(away+.001)*smoothstep(1.3,.2,pd)*1.6*step(abs(uP.y-h),1.2);
        transformed.xz+=bend*position.y*position.y*H; vT=position.y; vG=cm.rgb*mix(mix(vec3(.50,.68,.66),vec3(.98,.97,.88),checker(w)),vec3(1.),1.-inBoard(w));`);
    s.fragmentShader = s.fragmentShader.replace('#include <common>', '#include <common>\nvarying vec3 vG; varying float vT;').replace('#include <color_fragment>', 'diffuseColor.rgb=vG*mix(.78,1.3,vT)+vec3(.05,.05,0.)*vT;').replace('#include <normal_fragment_begin>', '#include <normal_fragment_begin>\nnormal=normalize(vNormal);');
  };
  const mesh = new THREE.Mesh(g, m); mesh.frustumCulled = false; mesh.receiveShadow = q > 0; return mesh;
}

export const W = { deep: { value: new THREE.Color() }, shal: { value: new THREE.Color() }, hor: { value: new THREE.Color() }, top: { value: new THREE.Color() }, sunc: { value: new THREE.Color() }, night: { value: 0 }, fog: { value: .003 } };
function water() {
  const m = new THREE.ShaderMaterial({ uniforms: { uH: U.hgt, uTime: U.time, sun: U.sun, uP: U.player, ...W },
    vertexShader: 'varying vec3 vW; void main(){ vec4 w=modelMatrix*vec4(position,1.); vW=w.xyz; gl_Position=projectionMatrix*viewMatrix*w; }',
    fragmentShader: `varying vec3 vW; uniform sampler2D uH; uniform float uTime,night,fog; uniform vec3 deep,shal,hor,top,sunc,sun,uP; ${CHECK}
      vec2 h2(vec2 p){ return fract(sin(vec2(dot(p,vec2(127.1,311.7)),dot(p,vec2(269.5,183.3))))*43758.5); }
      float cell(vec2 p){ vec2 i=floor(p),f=fract(p); float a=9.,b=9.; for(int y=-1;y<=1;y++)for(int x=-1;x<=1;x++){ vec2 g=vec2(x,y),o=h2(i+g); o=.5+.4*sin(uTime*.7+6.28*o); float d=length(g+o-f); if(d<a){b=a;a=d;} else if(d<b)b=d; } return b-a; }
      void main(){ vec2 w=vW.xz; vec2 uv=w/${SIZE}.+.5; float inb=step(max(abs(w.x),abs(w.y)),${SIZE / 2 - 2}.); float d=mix(9.,-texture2D(uH,uv).r,inb);
        float dist=distance(cameraPosition,vW); vec3 v=normalize(cameraPosition-vW);
        float nx=vn(w*.35+uTime*.35)-vn(w*.35+vec2(.7,0.)+uTime*.35), nz=vn(w*.35-uTime*.3)-vn(w*.35+vec2(0.,.7)-uTime*.3); float near=exp(-dist*.012);
        vec3 n=normalize(vec3(nx*.5*near,1.,nz*.5*near));
        vec3 c=mix(shal,deep,smoothstep(.2,6.,d)); float ck=checker(w); c*=mix(1.,mix(.93,1.05,ck),smoothstep(9.,8.9,d)*0.+1.);
        float web=cell(w*.42)*.6+cell(w*.23+3.)*.4; c+=sunc*.20*smoothstep(.12,.0,web)*near*smoothstep(7.,1.,d);
        float fr=pow(1.-max(dot(n,v),0.),4.); c=mix(c,mix(hor,top,.35),fr*.75);
        float wob=vn(w*1.1+uTime*.25)*.5; float ring=sin((d+wob*.6)*7.-uTime*1.7);
        float foam=smoothstep(.42,.28,d+wob*.5)+smoothstep(.55,.75,ring)*smoothstep(1.7,.4,d+wob)*.75;
        float pr=distance(w,uP.xz); foam+=step(uP.y,.35)*smoothstep(.75,.95,sin(pr*4.-uTime*7.))*smoothstep(3.2,.6,pr);
        c=mix(c,mix(vec3(1.),vec3(.45,.6,.8),night*.6),clamp(foam,0.,1.)*.9*inb);
        vec3 r=reflect(-v,normalize(n+vec3(nx,0.,nz)*.6)); c+=sunc*pow(max(dot(r,sun),0.),180.)*2.2;
        c=mix(hor,c,exp(-fog*fog*dist*dist)); gl_FragColor=vec4(c,mix(.72,.97,smoothstep(.0,2.2,d)));
        #include <tonemapping_fragment>
        #include <colorspace_fragment>
      }`, transparent: true });
  const mesh = new THREE.Mesh(new THREE.CircleGeometry(900, 48).rotateX(-Math.PI / 2), m); mesh.renderOrder = 1; return mesh;
}

export function skyDome() {
  const m = new THREE.ShaderMaterial({ side: THREE.BackSide, depthWrite: false, uniforms: { ...W, sun: U.sun, uTime: U.time },
    vertexShader: 'varying vec3 d; void main(){ d=position; vec4 p=projectionMatrix*mat4(mat3(modelViewMatrix))*vec4(position,1.); gl_Position=p.xyww; }',
    fragmentShader: `varying vec3 d; uniform vec3 hor,top,sunc,sun; uniform float night,uTime; ${CHECK}
      void main(){ vec3 v=normalize(d); float h=max(v.y,0.); vec3 c=mix(hor,top,pow(smoothstep(0.,.75,h),.62)); float s=max(dot(v,sun),0.);
        c+=sunc*(pow(s,900.)*3.+pow(s,24.)*.28+pow(s,5.)*.12); vec2 sp=v.xz/(v.y+.35)*46.; vec2 id=floor(sp); float r=n21(id); float tw=.6+.4*sin(uTime*2.+r*90.);
        c+=night*step(.965,r)*smoothstep(.22,.02,length(fract(sp)-.5))*tw*smoothstep(.05,.3,v.y)*1.4; gl_FragColor=vec4(c,1.);
        #include <tonemapping_fragment>
        #include <colorspace_fragment>
      }` });
  const s = new THREE.Mesh(new THREE.SphereGeometry(500, 32, 20), m); s.frustumCulled = false; s.renderOrder = -10; return s;
}

export const MOODS = {
  Day: { sun: [.55, .72, .42], sc: '#fff0cf', si: 2.75, top: '#2f8df0', hor: '#c4ecff', hs: '#bfe4ff', hg: '#b5a57a', hi: 1.35, deep: '#1277c4', shal: '#4fe0d8', night: 0, exp: 1 },
  Sunset: { sun: [-.72, .28, .42], sc: '#ffb066', si: 3.2, top: '#5a7fe0', hor: '#ffd0a6', hs: '#ffd3c4', hg: '#a5788c', hi: 1.25, deep: '#2f66b8', shal: '#69cfd0', night: .06, exp: 1.02 },
  Night: { sun: [.4, .62, -.4], sc: '#a9c4ff', si: 1.35, top: '#121b52', hor: '#3f5ba8', hs: '#8aa2ff', hg: '#3f3a66', hi: 1.15, deep: '#10265f', shal: '#2f7fb0', night: 1, exp: 1.08 },
};

const canopy = (() => { const g0 = new THREE.IcosahedronGeometry(1, 3); g0.deleteAttribute('uv'); g0.deleteAttribute('normal'); const g = mergeVertices(g0, 1e-3), p = g.attributes.position, v = new THREE.Vector3(); for (let i = 0; i < p.count; i++) { v.fromBufferAttribute(p, i); const k = 1 + (noise(v.x * 3 + 9, v.y * 3 + v.z * 2.4) - .5) * .42; p.setXYZ(i, v.x * k, v.y * k * .9, v.z * k); } g.computeVertexNormals(); return g; })();
/** Canopy puffs shaded from a dark underside to a bright crown. */
function shade(g) { const p = g.attributes.position, c = g.attributes.color; g.computeBoundingBox(); const { min, max } = g.boundingBox; for (let i = 0; i < p.count; i++) { const k = .74 + .42 * (p.getY(i) - min.y) / (max.y - min.y); c.setXYZ(i, c.getX(i) * k, c.getY(i) * k, c.getZ(i) * k); } return g; }
export function treeGeo(kind) {
  const b = new Builder(), puff = (r, c, x, y, z) => b.add(canopy.clone(), c, x, y, z, x * 9, 0, 0, r);
  if (kind === 'pine') { b.cyl(.16, .24, 1.2, '#7a5140', 0, .6, 0, 10); [[1.35, 1.7, 1.6], [1.08, 1.5, 2.5], [.75, 1.4, 3.4]].forEach(([r, h, y], i) => { b.cone(r, h, '#2f9a80', 0, y, 0, 14); b.cone(r * .74, h * .6, '#f4ffff', 0, y + h * .24, 0, 14); }); return b.done(); }
  if (kind === 'palm') { for (let i = 0; i < 6; i++) b.cyl(.15, .19, .75, i % 2 ? '#c58f5f' : '#b07c4e', i * i * .035, .35 + i * .66, 0, 8, 0, 0, -.06 * i); for (let i = 0; i < 8; i++) { const a = i / 8 * 6.283; for (let k = 0; k < 3; k++) b.add(new THREE.SphereGeometry(.5, 8, 6), k % 2 ? '#4cc46a' : '#3bb05f', .9 + Math.cos(a) * (.45 + k * .62), 4.25 - k * k * .22, Math.sin(a) * (.45 + k * .62), -a, 0, -.25 - k * .3, [1, .12, .42]); } b.sph(.17, '#7a4a30', 1.1, 3.95, .15, 1, 1).sph(.17, '#7a4a30', .75, 3.95, -.12, 1, 1); return b.done(); }
  if (kind === 'shroom') { const g = new THREE.LatheGeometry([[.34, 0], [.24, .6], [.2, 1.5], [.26, 2.2]].map(p => new THREE.Vector2(...p)), 16); b.add(g, '#fff0f8'); b.add(new THREE.SphereGeometry(1.35, 24, 12, 0, 6.3, 0, 1.6), '#ff7fc0', 0, 2.05, 0, 0, 0, 0, [1, .78, 1]); b.cyl(1.3, .5, .3, '#ffd9ee', 0, 1.95, 0, 24); for (let i = 0; i < 9; i++) { const a = i * 2.4, r = .35 + (i % 3) * .34; b.sph(.17, '#ffffff', Math.cos(a) * r, 2.05 + Math.sqrt(Math.max(0, 1 - (r / 1.35) ** 2)) * 1.04, Math.sin(a) * r, [1, .5, 1], 1); } return b.done(); }
  if (kind === 'crystal') { for (let i = 0; i < 6; i++) { const a = i * 1.05, h = i ? 1 + (i % 3) * .5 : 2.6; b.add(new THREE.CylinderGeometry(0, .3, h * .35, 6), i % 2 ? '#8ff0ff' : '#c9a6ff', Math.cos(a) * (i ? .55 : 0), h * 1.17, Math.sin(a) * (i ? .55 : 0)); b.cyl(.3, .22, h, i % 2 ? '#6fd8ff' : '#b088ff', Math.cos(a) * (i ? .55 : 0), h * .5, Math.sin(a) * (i ? .55 : 0), 6); } return b.done(); }
  if (kind === 'spike') { for (let i = 0; i < 5; i++) { const a = i * 1.3; b.cone(.45 - i * .04, 2.4 - i * .35, i % 2 ? '#5c3a48' : '#75485a', Math.cos(a) * .6 * Math.min(1, i), 1 - i * .1, Math.sin(a) * .6 * Math.min(1, i), 6, Math.sin(a) * .25, -Math.cos(a) * .25); } return b.done(); }
  if (kind === 'hay') { b.add(new THREE.CylinderGeometry(.75, .75, 1.1, 20), '#f3c64f', 0, .72, 0, 0, 0, Math.PI / 2); b.torus(.76, .05, '#c98a2c', .25, .72, 0, 0, Math.PI / 2).torus(.76, .05, '#c98a2c', -.25, .72, 0, 0, Math.PI / 2); return b.done(); }
  if (kind === 'poplar') { b.cyl(.12, .2, 1, '#8a5a3c', 0, .5, 0, 8); b.add(canopy.clone(), '#f6b93b', 0, 2.5, 0, 0, 0, 0, [.75, 2.1, .75]); return shade(b.done()); }
  const c = { round: ['#58c24a', '#6fd455', '#8be35f'], blossom: ['#ff9cc4', '#ffb5d3', '#ffd0e4'], blue: ['#7f9dff', '#a0b8ff', '#c3d3ff'], coach: ['#2cc79a', '#3fe0ae', '#79f0c6'] }[kind];
  b.cyl(.17, .3, 1.7, '#8a5a44', 0, .85, 0, 10).cyl(.08, .13, .9, '#8a5a44', .35, 1.5, 0, 8, 0, 0, -.8);
  puff(1.05, c[0], .1, 2.25, 0); puff(.8, c[1], -.72, 2.05, .25); puff(.78, c[1], .75, 2.2, -.2); puff(.72, c[2], .15, 2.95, .2); puff(.6, c[0], 0, 2, -.75); puff(.55, c[2], .4, 2.35, .7);
  return shade(b.done());
}

const free = (x, z, pad = 0) => { if (Math.hypot(x, z - 80) < 13) return false; for (const p of zones) if (p.h !== null && Math.hypot(x - p.x, z - p.z) < p.r + pad) return false; if (Math.hypot(x - LAKE.x, z - LAKE.z) < 29) return false; for (const c of pathCurves) for (let i = 0; i <= 24; i++) { const v = c.pts[i]; if (Math.abs(v.x - x) < 4.5 && Math.abs(v.z - z) < 4.5) return false; } return true; };

export function buildWorld(scene, q) {
  for (const c of pathCurves) c.pts = c.getPoints(24);
  bake(); const r = rng(11), dummy = new THREE.Object3D();
  scene.add(terrain(q), grass(q), water());
  const plant = (kind, list, mat = MAT.leaf, solid = .45) => {
    if (list.length > 12) { const cells = {}; for (const t of list) (cells[[Math.floor((t[0] + 34) / 68), Math.floor((t[1] + 34) / 68)]] ||= []).push(t); const parts = Object.values(cells); if (parts.length > 1) return parts.forEach(p => plant(kind, p, mat, solid)); } // one mesh per neighbourhood, so what's off screen is skipped
    if (!list.length) return; const m = new THREE.InstancedMesh(treeGeo(kind), mat, list.length); m.castShadow = m.receiveShadow = true;
    list.forEach(([x, z, s, y], i) => { dummy.position.set(x, (y ?? height(x, z)) - .08, z); dummy.rotation.set(0, r() * 6.3, 0); dummy.scale.set(s, s * (.9 + r() * .25), s); dummy.updateMatrix(); m.setMatrixAt(i, dummy.matrix); if (solid) colliders.push({ x, z, r: solid * s, can: kind === 'hay' ? 0 : 1.45 * s, y, h: 4.4 * s }); });
    m.computeBoundingSphere(); scene.add(m);
  };
  // Scatter: each opponent's land grows its own things.
  const S = { round: [], pine: [], blossom: [], blue: [], poplar: [], hay: [], shroom: [], crystal: [], spike: [], palm: [], coach: [] };
  const kindAt = (x, z) => { let best = null, bd = 46; for (const o of zones) if (o.tint) { const d = Math.hypot(x - o.x, z - o.z) - o.r; if (d < bd && d < 19) { bd = d; best = o.id; } } return { ada: ['pine'], elena: ['blossom', 'blue'], tomasz: ['poplar', 'poplar', 'hay'], marco: ['spike'], iris: ['shroom', 'shroom', 'crystal'], grove: ['coach', 'round'], harbour: ['palm'], gate: ['blossom'] }[best] || ['round', 'round', 'blossom', 'poplar']; };
  for (let i = 0; i < 1500; i++) {
    const x = (r() - .5) * 200, z = (r() - .5) * 200, h = height(x, z);
    if (h < 1.1 || h > 13 || !free(x, z, 1)) continue;
    if (Math.abs(height(x + 1, z) - h) + Math.abs(height(x, z + 1) - h) > 1.1) continue;
    if (Object.values(S).some(l => l.some(t => Math.hypot(t[0] - x, t[1] - z) < 3.6))) continue;
    const ks = h < 1.9 ? ['palm'] : kindAt(x, z); if (noise(x * .06 + 40, z * .06) < .36 && h > 1.9) continue;
    S[ks[r() * ks.length | 0]].push([x, z, .85 + r() * .75]);
  }
  for (const k in S) plant(k, S[k], ['shroom', 'hay', 'pine'].includes(k) ? MAT.toy : k === 'crystal' ? toy({ rough: .12, rim: 1.2, emissive: 0x5a3aa0, glow: .5 }) : k === 'spike' ? MAT.rock : MAT.leaf, k === 'shroom' ? .3 : .45);

  // Flowers and pebbles
  const petal = new Builder(); for (let i = 0; i < 5; i++) petal.sph(.09, '#ffffff', Math.cos(i * 1.257) * .1, .42, Math.sin(i * 1.257) * .1, [1, .4, 1], .6); petal.sph(.06, '#ffc233', 0, .45, 0, 1, .6).cyl(.015, .015, .42, '#4aa84a', 0, .21, 0, 5);
  const nF = [250, 500, 800][q], fl = new THREE.InstancedMesh(petal.done(), MAT.leaf, nF), pal = ['#ffffff', '#ffd1e3', '#ffe27a', '#ff9f8a', '#c8b6ff', '#a9d4ff'].map(c => new THREE.Color(c));
  for (let i = 0, t = 0; i < nF && t < 30000; t++) { const cx = (r() - .5) * 184, cz = (r() - .5) * 184; const h = height(cx, cz); if (h < 1.9 || h > 9 || !free(cx, cz, -4) || noise(cx * .12, cz * .12) < .5) continue; dummy.position.set(cx, h, cz); dummy.rotation.set(0, r() * 6, 0); dummy.scale.setScalar(.8 + r() * .8); dummy.updateMatrix(); fl.setMatrixAt(i, dummy.matrix); fl.setColorAt(i, pal[Math.floor(noise(cx * .05 + 7, cz * .05) * 9.99) % 6]); i++; }
  fl.frustumCulled = false; scene.add(fl);
  const rk = new THREE.InstancedMesh(new Builder().add(new THREE.DodecahedronGeometry(1, 1), '#a89aa8', 0, .3, 0, 0, 0, 0, [1, .7, 1]).done(), MAT.rock, 90); rk.castShadow = rk.receiveShadow = true;
  for (let i = 0, t = 0; i < 90 && t < 4000; t++) { const x = (r() - .5) * 215, z = (r() - .5) * 215, h = height(x, z); if (h < -1.6 || h > 9 || !free(x, z, 0)) continue; const s = .4 + r() ** 2 * 2; dummy.position.set(x, h, z); dummy.rotation.set(r(), r() * 6, 0); dummy.scale.setScalar(s); dummy.updateMatrix(); rk.setMatrixAt(i++, dummy.matrix); if (s > .7) colliders.push({ x, z, r: s * .9 }); }
  rk.frustumCulled = false; scene.add(rk);

  // Clouds, balloons and the colossi on the horizon
  const cb = new Builder(); [[0, 0, 0, 5], [5, -.6, 1, 4], [-5, -.8, 0, 3.8], [2.4, 2.3, -1, 3.6], [-2.4, 1.9, 1.2, 3.3], [9, -1.6, 0, 2.6], [-8.6, -1.7, .5, 2.4]].forEach(([x, y, z, s]) => cb.sph(s, '#ffffff', x, y, z, [1.15, .8, 1], 2));
  const cm = new THREE.InstancedMesh(cb.done(), new THREE.MeshStandardMaterial({ roughness: 1, emissive: 0xbfd4ee, emissiveIntensity: .32, fog: true }), 34); cm.frustumCulled = false;
  const cl = Array.from({ length: 34 }, (_, i) => { const a = i / 34 * 6.283 + r(), d = i < 8 ? 70 + r() * 70 : 170 + r() * 230; return { x: Math.cos(a) * d, z: Math.sin(a) * d, y: i < 8 ? 52 + r() * 16 : 34 + r() * 60, s: i < 8 ? .8 + r() * .6 : 1.6 + r() * 2 }; });
  scene.add(cm); spinners.push(t => { cl.forEach((c, i) => { dummy.position.set((c.x + t * 1.2 + 450) % 900 - 450, c.y, c.z); dummy.rotation.set(0, i, 0); dummy.scale.setScalar(c.s); dummy.updateMatrix(); cm.setMatrixAt(i, dummy.matrix); }); cm.instanceMatrix.needsUpdate = true; });
  for (const [t, x, z, s, c, ry] of [[6, -190, -260, 120, '#fff3df', .5], [5, 215, -235, 105, '#8a6fd0', -.6], [2, -290, 60, 100, '#8a6fd0', 1.4], [4, 290, 90, 92, '#fff3df', -1.4]]) { const m = new THREE.Mesh(pieceGeo(t, c, { face: true, seg: 40 }), MAT.toy); m.position.set(x, -14, z); m.scale.setScalar(s); m.rotation.y = ry; scene.add(m); }
  for (const [x, y, z, c, c2] of [[-34, 34, 24, '#ff5a4d', '#fff6e2'], [46, 40, 26, '#4a8dff', '#fff6e2'], [-20, 42, -76, '#ffc233', '#ff7fa8']]) {
    const b = new Builder(); for (let i = 0; i < 12; i++) b.add(new THREE.SphereGeometry(3.4, 6, 24, i / 12 * Math.PI * 2, Math.PI / 6), i % 2 ? c : c2, 0, 0, 0, 0, 0, 0, [1, 1.16, 1]);
    b.cyl(1.2, .8, 1.3, c, 0, -3.7, 0).box(1.3, 1, 1.3, '#b9793f', 0, -5.6, 0, 0, .2).cyl(.03, .03, 2, '#5a3b2b', .55, -4.6, .55, 5).cyl(.03, .03, 2, '#5a3b2b', -.55, -4.6, -.55, 5).cyl(.03, .03, 2, '#5a3b2b', -.55, -4.6, .55, 5).cyl(.03, .03, 2, '#5a3b2b', .55, -4.6, -.55, 5);
    const m = b.mesh(); m.position.set(x, y, z); scene.add(m); spinners.push(t => { m.position.y = y + Math.sin(t * .4 + x) * 1.6; m.position.x = x + Math.sin(t * .11 + z) * 9; m.rotation.y = t * .06; });
  }
  buildPlaces(scene, plant, r); buildArenas(scene, plant, r);
  // Lamps along the paths
  const spots = []; for (const c of pathCurves) { const L = c.getLength(), n = Math.floor(L / 13); for (let i = 1; i < n; i++) { const p = c.getPointAt(i / n), t = c.getTangentAt(i / n), s = i % 2 ? 1 : -1, x = p.x - t.z * 3.4 * s, z = p.z + t.x * 3.4 * s; if (height(x, z) > 1.6 && zones.every(o => o.h === null || Math.hypot(o.x - x, o.z - z) > o.r * .7) && spots.every(o => Math.hypot(o[0] - x, o[1] - z) > 7)) spots.push([x, z]); } }
  const post = new Builder().geo(pieceGeo(1, '#5b4a86', { face: false, seg: 16 }), 0, 0, 0, 0, .9).cyl(.07, .1, 2.3, '#5b4a86', 0, 1.3, 0, 8).torus(.2, .05, '#ffc233', 0, 2.4, 0).cone(.36, .3, '#5b4a86', 0, 3.05, 0, 12).done();
  const pm = new THREE.InstancedMesh(post, MAT.toy, spots.length), bm = new THREE.InstancedMesh(new THREE.SphereGeometry(.27, 14, 10), new THREE.MeshStandardMaterial({ color: '#fff2c4', emissive: '#ffb84a', emissiveIntensity: 1 }), spots.length); pm.castShadow = true;
  spots.forEach(([x, z], i) => { dummy.position.set(x, height(x, z), z); dummy.rotation.set(0, 0, 0); dummy.scale.setScalar(1); dummy.updateMatrix(); pm.setMatrixAt(i, dummy.matrix); dummy.position.y += 2.68; dummy.updateMatrix(); bm.setMatrixAt(i, dummy.matrix); colliders.push({ x, z, r: .3 }); });
  pm.frustumCulled = bm.frustumCulled = false; scene.add(pm, bm); lamps.push(bm.material);
}

const put = (scene, m, x, z, y, ry = 0, s = 1) => { m.position.set(x, y ?? height(x, z), z); m.rotation.y = ry; m.scale.setScalar(s); scene.add(m); return m; };
const flag = (b, x, y, z, c, h = 4) => b.cyl(.07, .09, h, '#fff6e2', x, y + h / 2, z, 8).sph(.14, '#ffc233', x, y + h + .1, z, 1, 1);
function banner(scene, x, y, z, c, w = 1.6, h = .95) {
  const g = new THREE.PlaneGeometry(w, h, 10, 4); g.translate(w / 2, 0, 0); const m = new THREE.MeshStandardMaterial({ color: c, side: THREE.DoubleSide, roughness: .8 });
  m.onBeforeCompile = s => { s.uniforms.uTime = U.time; s.vertexShader = s.vertexShader.replace('#include <common>', '#include <common>\nuniform float uTime;').replace('#include <begin_vertex>', '#include <begin_vertex>\ntransformed.z+=sin(uTime*5.-position.x*4.)*.14*position.x; transformed.y-=position.x*.06;'); };
  const f = new THREE.Mesh(g, m); f.position.set(x, y, z); f.castShadow = true; scene.add(f);
}
const arch = (b, x, y, z, ry, w, h, c, c2) => { const u = Math.cos(ry), v = -Math.sin(ry); for (const s of [-1, 1]) { b.box(.8, h, .8, c, x + u * s * w / 2, y + h / 2, z + v * s * w / 2, ry, .15); b.box(1.1, .4, 1.1, c2, x + u * s * w / 2, y + h, z + v * s * w / 2, ry, .1); colliders.push({ x: x + u * s * w / 2, z: z + v * s * w / 2, r: .6 }); } b.add(new THREE.TorusGeometry(w / 2, .38, 10, 24, Math.PI), c, x, y + h + .1, z, ry); };

function buildPlaces(scene, plant, r) {
  const P = id => PLACES.find(p => p.id === id);
  { // Crossroads: a fountain under a golden queen, what every pawn wants to become
    const { x, z, h } = P('plaza'), b = new Builder();
    b.cyl(3.5, 3.8, .7, '#f3e3c7', 0, .35, 0, 48).torus(3.35, .24, '#fff6e2', 0, .74, 0).cyl(1.2, 1.5, 1.7, '#f3e3c7', 0, .9, 0, 32).torus(1.2, .16, '#ffc233', 0, 1.75, 0);
    for (let i = 0; i < 5; i++) { const a = -Math.PI / 2 + (i - 2) * .5, fx = Math.cos(a) * 11.6, fz = Math.sin(a) * 11.6; flag(b, fx, 0, fz, 0, 4.4); }
    for (const a of [.55, 2.6]) { const bx = Math.cos(a) * 8, bz = Math.sin(a) * 8; b.box(2.4, .22, .8, '#c98a5a', bx, .62, bz, -a + Math.PI / 2, .08).box(.2, .6, .7, '#5b4a86', bx - .8 * Math.sin(a), .3, bz + .8 * Math.cos(a), -a, .05).box(.2, .6, .7, '#5b4a86', bx + .8 * Math.sin(a), .3, bz - .8 * Math.cos(a), -a, .05); }
    put(scene, b.mesh(), x, z, h); OPP.forEach((o, i) => { const a = -Math.PI / 2 + (i - (OPP.length - 1) / 2) * .36; banner(scene, x + Math.cos(a) * 11.6, h + 3.8, z + Math.sin(a) * 11.6, o.col); });
    const qn = put(scene, new THREE.Mesh(pieceGeo(5, '#ffcf52', { seg: 48 }), MAT.gold), x, z, h + 1.7, 0, 3.1); qn.castShadow = true;
    const w = new THREE.Mesh(new THREE.CircleGeometry(3.3, 40).rotateX(-Math.PI / 2), new THREE.MeshStandardMaterial({ color: '#4fd8e8', roughness: .1, emissive: '#1a8fb0', emissiveIntensity: .35 })); put(scene, w, x, z, h + .66);
    colliders.push({ x, z, r: 3.8, top: h + 1 }); world.fountain = new THREE.Vector3(x, h + 1.8, z);
    for (const [px, pz, t] of [[-10.5, 6, 1], [10.5, 6, 1], [-12, -3, 3], [12, -3, 3]]) { const m = put(scene, new THREE.Mesh(pieceGeo(t, '#4fb84f', { face: false }), MAT.leaf), x + px, z + pz, h + .5, 0, 2.6), pot = new Builder().cyl(1.15, .9, .7, '#ff8f5a', 0, .35, 0, 24).torus(1.12, .13, '#ffb48c', 0, .66, 0).mesh(); m.castShadow = true; put(scene, pot, x + px, z + pz, h); colliders.push({ x: x + px, z: z + pz, r: 1.2 }); }
  }
  { // Coach's Grove: think board, a floating orb in a stone ring, and the eight skill trees
    const { x, z, h } = P('grove'), b = new Builder();
    b.add(new THREE.TorusGeometry(3.3, .5, 8, 14), '#e9dcc6', 0, 3.5, 0).box(3.4, 1, 2.2, '#d8c9b4', 0, .4, 0, 0, .25); for (let i = 0; i < 10; i++) b.sph(.16, '#1fd6a0', Math.cos(i * .628) * 3.3, 3.5 + Math.sin(i * .628) * 3.3, .48, 1, 1);
    put(scene, b.mesh(MAT.toy), x, z - 12, h); colliders.push({ x, z: z - 12, r: 2.2 });
    const orb = put(scene, new THREE.Mesh(new THREE.SphereGeometry(1.35, 40, 28), new THREE.MeshStandardMaterial({ color: '#2fe8b0', roughness: .12, emissive: '#0fbf88', emissiveIntensity: .75 })), x, z - 12, h + 3.5); spinners.push(t => orb.position.y = h + 3.6 + Math.sin(t * 1.1) * .25);
    world.skillTrees = SKILLS.map((s, i) => { const a = Math.PI * (.92 + (i + (i > 3 ? 1 : 0)) / 8 * 1.16), tx = x + Math.cos(a) * 14.5, tz = z + Math.sin(a) * 13.5, sc = .55 + s.v / 62, m = new THREE.Mesh(treeGeo(s.v < 45 ? 'blossom' : 'coach'), MAT.leaf); m.castShadow = m.receiveShadow = true; put(scene, m, tx, tz, h, i, sc);
      const pot = new Builder().cyl(1.1, 1.3, .35, '#e9dcc6', 0, .1, 0, 20).torus(1.1, .1, s.v < 45 ? '#ff9f8a' : '#1fd6a0', 0, .28, 0).mesh(); put(scene, pot, tx, tz, h); colliders.push({ x: tx, z: tz, r: .7 }); return { m, x: tx, z: tz, y: h, s: sc, i }; });
  }
  { // Harbour: pier, rook lighthouse, bell and boats
    const { x, z, h } = P('harbour'), b = new Builder();
    for (let i = 0; i < 23; i++) b.box(1, .22, 4.4, i % 2 ? '#d99a63' : '#c98850', 12.3 + i * 1.1, h + .15 - .02 * (i % 3), 0, (r() - .5) * .03, .05); for (let i = 0; i < 6; i++) for (const s of [-2.1, 2.1]) b.cyl(.2, .22, 5.4, '#8a5a3c', 14 + i * 4.4, h - 2, s, 10).sph(.24, '#fff6e2', 14 + i * 4.4, h + .75, s, [1, .6, 1], 1);
    put(scene, b.mesh(), x, z, 0); platforms.push({ x: x + 24.4, z, w: 12.7, d: 2.3, top: h + .25 });
    const l = new Builder(); for (let i = 0; i < 5; i++) l.cyl(1.9 - i * .17, 2.07 - i * .17, 2, i % 2 ? '#ff5a4d' : '#fff6e2', 0, 1 + i * 2, 0, 32); l.cyl(1.9, 1.3, .8, '#fff6e2', 0, 10.3, 0, 32); for (let i = 0; i < 8; i++) l.box(.8, .8, .45, '#fff6e2', Math.sin(i * .785) * 1.65, 11, Math.cos(i * .785) * 1.65, i * .785, .06); l.cyl(.8, .8, 1.3, '#5b4a86', 0, 11.2, 0, 8).cone(1.25, 1.3, '#ff5a4d', 0, 13.4, 0, 24).box(1.1, 1.9, .3, '#5b4a86', 0, 1, 2, 0, .1);
    put(scene, l.mesh(), x + 10, z + 11, height(x + 10, z + 11) - .4, -.6); colliders.push({ x: x + 10, z: z + 11, r: 2.4 });
    const bulb = new THREE.Mesh(new THREE.SphereGeometry(.72, 20, 14), new THREE.MeshStandardMaterial({ color: '#fff2c4', emissive: '#ffc457', emissiveIntensity: 1.6 })); put(scene, bulb, x + 10, z + 11, height(x + 10, z + 11) + 11.9); lamps.push(bulb.material);
    const bell = new Builder().box(.35, 3, .35, '#8a5a3c', -1.1, 1.5, 0).box(.35, 3, .35, '#8a5a3c', 1.1, 1.5, 0).box(3, .35, .5, '#8a5a3c', 0, 3.05, 0).add(new THREE.LatheGeometry([[0, .95], [.28, .92], [.42, .6], [.5, .2], [.72, 0], [.6, 0]].map(p => new THREE.Vector2(...p)), 28), '#ffc233', 0, 1.7, 0).sph(.16, '#5b4a86', 0, 1.65, 0, 1, 1).mesh(); put(scene, bell, x - 1, z - 8, h); colliders.push({ x: x - 1, z: z - 8, r: 1.3 }); world.bell = bell;
    const boat = (c, c2) => { const s = new THREE.Shape([[-2.6, 0], [-2, -.1], [2, -.1], [3.1, .1], [2.3, -1.1], [-1.9, -1.1]].map(p => new THREE.Vector2(...p))); const k = new Builder().add(new THREE.ExtrudeGeometry(s, { depth: 1.5, bevelSize: .25, bevelThickness: .3, bevelSegments: 3 }), c, 0, 1, -.75).cyl(.09, .12, 5, '#8a5a3c', .2, 3.2, 0, 8); const sail = new THREE.Shape([[0, 0], [2.4, .2], [0, 3.7]].map(p => new THREE.Vector2(...p))); k.add(new THREE.ExtrudeGeometry(sail, { depth: .06, bevelEnabled: false }), c2, .4, 1.7, 0).add(new THREE.ExtrudeGeometry(sail, { depth: .06, bevelEnabled: false }), c2, .02, 1.7, .06, Math.PI, 0, 0, [.7, .85, 1]); return k.mesh(); };
    [[36, -7, '#ff5a4d', '#fff6e2'], [26, 8, '#4a8dff', '#ffe08a']].forEach(([dx, dz, c, c2], i) => { const m = put(scene, boat(c, c2), x + dx, z + dz, 0, i + .4, 1.2); spinners.push(t => { m.position.y = Math.sin(t * 1.1 + i * 2) * .18; m.rotation.z = Math.sin(t * .9 + i) * .06; }); if (!i) world.boat = m; });
  }
  { // Workshop: a cottage with a rook's tower
    const { x, z, h } = P('workshop'), b = new Builder(); b.box(5.6, 3.2, 4.2, '#fff0d6', 0, 1.6, 0, 0, .2); for (const s of [-1, 1]) b.box(6.4, .35, 3.4, '#ff7fa8', 0, 4.05, s * 1.35, 0, .1, s * .72); b.box(1.2, 2.1, .2, '#8a5a3c', -.9, 1.05, 2.12, 0, .08).sph(.09, '#ffc233', -.5, 1.05, 2.25, 1, 1).box(1.3, 1.1, .16, '#8fe3ff', 1.4, 1.8, 2.12, 0, .06).box(1.6, .2, .4, '#c98a5a', 1.4, 1.15, 2.3, 0, .05);
    b.cyl(1.25, 1.4, 5.2, '#f3e3c7', 3.3, 2.6, -.6, 24).cyl(1.6, 1.2, .6, '#f3e3c7', 3.3, 5.4, -.6, 24); for (let i = 0; i < 6; i++) b.box(.62, .6, .4, '#f3e3c7', 3.3 + Math.sin(i * 1.047) * 1.35, 5.95, -.6 + Math.cos(i * 1.047) * 1.35, i * 1.047, .06); b.box(1.5, .16, 1, '#c98a5a', -3.9, 1, 2.4, .3, .05).box(.14, 1, .14, '#8a5a3c', -4.4, .5, 2.2).box(.14, 1, .14, '#8a5a3c', -3.4, .5, 2.6); ['#ff5a4d', '#ffc233', '#4a8dff'].forEach((c, i) => b.cyl(.14, .14, .28, c, -4.3 + i * .38, 1.22, 2.2 + i * .1, 12));
    put(scene, b.mesh(), x + 1, z + 4, h, Math.PI - .25); colliders.push({ x: x + 1, z: z + 4, r: 3.5 }, { x: x - 2.3, z: z + 4, r: 2 });
  }
  { // Promotion Gate: five lamps, one for each rival you beat
    const { x, z, h } = P('gate'), b = new Builder(), c = '#fff3d6';
    for (let i = 0; i < 4; i++) { b.box(13 - i * 1.6, .5, 8 - i * 1.4, i % 2 ? '#ffe3a0' : c, 0, .25 + i * .5, 0, 0, .1); platforms.push({ x, z: z - 2, w: 6.5 - i * .8, d: 4 - i * .7, top: h + .5 + i * .5 }); }
    for (const s of [-1, 1]) { b.cyl(.75, .85, 7, c, s * 3.5, 5.2, -.3, 24).torus(.85, .2, '#ffc233', s * 3.5, 2.3, -.3).torus(.8, .2, '#ffc233', s * 3.5, 8.6, -.3).geo(pieceGeo(1, '#ffcf52', { seg: 24 }), s * 3.5, 8.7, -.3, 0, 1.9); }
    b.add(new THREE.TorusGeometry(3.5, .55, 12, 32, Math.PI), c, 0, 8.2, -.3).geo(pieceGeo(5, '#ffcf52', { seg: 40 }), 0, 11.7, -.3, 0, 2.6);
    put(scene, b.mesh(), x, z - 2, h); colliders.push({ x: x - 3.5, z: z - 2.3, r: 1 }, { x: x + 3.5, z: z - 2.3, r: 1 });
    const veil = new THREE.Mesh(new THREE.PlaneGeometry(6, 8.6), new THREE.ShaderMaterial({ transparent: true, side: THREE.DoubleSide, depthWrite: false, uniforms: { uTime: U.time, k: { value: 0 } }, vertexShader: 'varying vec2 u; void main(){u=uv;gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}', fragmentShader: 'varying vec2 u; uniform float uTime,k; void main(){ vec2 p=u; float s=sin(p.x*16.+uTime*1.4)*.5+sin(p.x*37.-uTime*2.1+p.y*5.)*.5; float a=(.22+.2*s)*(1.-p.y*.45)*smoothstep(0.,.08,p.x)*smoothstep(1.,.92,p.x)*smoothstep(1.,.75,p.y); gl_FragColor=vec4(mix(vec3(1.,.86,.5),vec3(1.,.97,.8),s*.5+.5),a*(.7+k)); \n#include <colorspace_fragment>\n}' })); put(scene, veil, x, z - 2.3, h + 6); world.veil = veil.material.uniforms.k;
    world.gateLamps = OPP.map((o, i) => { const a = Math.PI * (.12 + i * .76 / (OPP.length - 1)), m = new THREE.Mesh(new THREE.SphereGeometry(.42, 20, 14), new THREE.MeshStandardMaterial({ color: '#7c7596', emissive: o.col, emissiveIntensity: 0, roughness: .25 })); return put(scene, m, x - Math.cos(a) * 3.5, z - 1.7, h + 8.2 + Math.sin(a) * 3.5); });
  }
  { // Stepping stones to Memory Lane
    const b = new Builder(); for (const [sx, sz] of [[0, 32.5], [.5, 30.4], [-.4, 28.3], [.3, 26.1], [0, 23.9], [0, -20.5], [-.4, -18.3], [.4, -16.1], [-.2, -13.9], [.1, -11.8]]) { b.cyl(1.05, .85, 2.4, '#e9dcc6', sx, -.55, sz, 18); platforms.push({ x: sx, z: sz, r: 1.1, top: .65 }); } scene.add(b.mesh());
    const raft = new Builder(); for (let i = 0; i < 12; i++) raft.cyl(.62, .62, 13.6, i % 2 ? '#c98850' : '#b97a45', -6.05 + i * 1.1, .1, 0, 14, 0, Math.PI / 2); put(scene, raft.mesh(), LAKE.x, LAKE.z, 0); platforms.push({ x: LAKE.x, z: LAKE.z, w: 6.6, d: 6.8, top: .72 });
  }
}

function buildArenas(scene, plant, r) {
  const ring = (o, n, rad, f, from = -.32, to = 3.46) => { for (let i = 0; i < n; i++) { const a = Math.PI + mix(from, to, i / (n - 1)); f(o.x + Math.cos(a) * rad, o.z + Math.sin(a) * rad, a, i); } };
  for (const o of OPP) {
    const { x, z, h } = o, b = new Builder();
    b.cyl(9.2, 9.6, .5, '#d9bf98', 0, .2, 0, 64).torus(9.2, .16, o.col, 0, .45, 0); platforms.push({ x, z, r: 9.3, top: h + .45 });
    put(scene, b.mesh(), x, z, h);
    const n = npcs[o.id] = { o, g: new THREE.Group(), t: Math.random() * 9, hop: 0, mood: 0 }, m = piece(o.piece, o.col, { mood: o.id === 'marco' ? 1 : o.id === 'ada' || o.id === 'elena' ? 2 : 0, seg: 48, trim: '#ffcf52' });
    n.body = m; n.g.add(m); n.g.position.set(x, h + .45, z - 7.7); n.home = n.g.position.clone(); n.g.scale.setScalar(3.3); scene.add(n.g); colliders.push({ x, z: z - 7.7, r: 1.35 });
    const acc = new Builder();
    if (o.id === 'pip') acc.torus(.19, .045, '#ffc233', 0, .46, 0).sph(.07, '#ffffff', .12, .92, .08, 1, 1).sph(.035, '#ffc233', .12, .94, .15, 1, 1);
    if (o.id === 'bea') acc.torus(.2, .05, '#ff7a2e', 0, .31, 0).cyl(.16, .18, .04, '#8a5a2b', 0, 1.02, 0).cyl(.09, .11, .1, '#8a5a2b', 0, 1.08, 0);
    if (o.id === 'ada') acc.torus(.24, .055, '#ff6b5c', 0, .27, 0).box(.1, .24, .05, '#ff6b5c', .16, .2, .2, .5, .02).box(.62, .08, .62, '#f4ffff', 0, .74, 0, 0, .04);
    if (o.id === 'elena') acc.add(new THREE.TorusGeometry(.055, .009, 8, 20), '#ffcf52', .07, .62, .19).torus(.2, .035, '#ffffff', 0, .47, 0).sph(.05, '#ff9cc4', .1, .82, .06, 1, 1).sph(.05, '#ffd0e4', .02, .84, .09, 1, 1);
    if (o.id === 'tomasz') acc.torus(.17, .05, '#e5484d', 0, .31, 0).add(new THREE.CylinderGeometry(.24, .26, .03, 24), '#e8c16a', 0, .86, -.02, 0, -.12).cyl(.12, .14, .12, '#e8c16a', 0, .92, -.02).torus(.135, .02, '#e5484d', 0, .885, -.02);
    if (o.id === 'marco') { for (let i = 0; i < 7; i++) acc.cone(.045, .2, i % 2 ? '#ffb02e' : '#ff7a2e', Math.sin(i * .9) * .13, 1, Math.cos(i * .9) * .13, 8); acc.torus(.2, .045, '#3a1a33', 0, .56, 0); }
    if (o.id === 'iris') acc.torus(.33, .022, '#8ff0ff', 0, .95, 0, Math.PI / 2 - .3).sph(.055, '#ffe27a', .33, .95, 0, 1, 1).sph(.04, '#ff7fc0', -.28, 1.03, .14, 1, 1);
    const am = acc.mesh(MAT.shiny); n.g.add(am);
  }
  const O = id => OPP.find(o => o.id === id);
  // The two gentle rivals: a ring of flowers behind Pip, and Bea's flags on the hill.
  { const o = O('pip'), b = new Builder(); for (let i = 0; i < 16; i++) { const a = Math.PI * (.95 + i * .0737), x = o.x + Math.cos(a) * 8.6, z = o.z + Math.sin(a) * 8.6; b.cyl(.07, .09, 1.1, '#3f9a3a', x, o.h + .55, z).sph(.42, i % 2 ? '#ffffff' : '#ff9fc0', x, o.h + 1.2, z, 1, 1).sph(.17, '#ffc233', x, o.h + 1.5, z, 1, 1); } put(scene, b.mesh(), 0, 0, 0); }
  { const o = O('bea'), b = new Builder(); for (const [dx, dz] of [[-8, -4], [-4, -8], [4, -8], [8, -4]]) b.cyl(.12, .16, 4.2, '#8a5a2b', o.x + dx, o.h + 2.1, o.z + dz).box(1.5, .8, .08, o.col, o.x + dx + .8, o.h + 3.8, o.z + dz).sph(.22, '#ffc233', o.x + dx, o.h + 4.3, o.z + dz, 1, 1); put(scene, b.mesh(), 0, 0, 0); }
  { const o = O('ada'), b = new Builder(), c = '#d3e4ea', c2 = '#b4cdd8'; // a ring of towers and walls, open to the south
    ring(o, 6, 14.5, (x, z, a, i) => { const h = i === 2 || i === 3 ? 9.5 : 6.5; b.cyl(1.7, 1.9, h, c, x, o.h + h / 2 - .5, z, 24).cyl(2.15, 1.7, .8, c, x, o.h + h - .3, z, 24); for (let k = 0; k < 7; k++) b.box(.85, .8, .5, c, x + Math.sin(k * .897) * 1.85, o.h + h + .4, z + Math.cos(k * .897) * 1.85, k * .897, .06); b.cone(1.7, 2.4, i % 2 ? '#2fbf8f' : '#279c86', x, o.h + h + 1.4, z, 24).cone(.9, 1.15, '#ffffff', x, o.h + h + 2.1, z, 24); colliders.push({ x, z, r: 2.1 }); });
    ring(o, 6, 14.5, (x, z, a, i) => { if (i === 5) return; const a2 = a + 3.78 / 10, L = 9.2; const wx = o.x + Math.cos(a2) * 13.7, wz = o.z + Math.sin(a2) * 13.7; b.box(1.1, 4.4, L, c2, wx, o.h + 1.7, wz, -a2, .12); for (let k = -2; k < 3; k++) b.box(1.2, .8, .9, c, wx - Math.sin(a2) * k * 1.8, o.h + 4.2, wz + Math.cos(a2) * k * 1.8, -a2, .06); for (let k = -2; k < 3; k++) colliders.push({ x: wx - Math.sin(a2) * k * 1.8, z: wz + Math.cos(a2) * k * 1.8, r: 1 }); });
    scene.add(b.mesh()); banner(scene, o.x - 5, o.h + 11.8, o.z - 14.4, o.col, 2.2, 1.2); }
  { const o = O('elena'), b = new Builder(), hedge = []; // stepped hedges and white arches
    ring(o, 7, 13.4, (x, z, a, i) => { if (i % 2) { arch(b, x, o.h, z, -a + Math.PI / 2, 3.4, 2.6, '#fff6e2', '#a9c2ee'); } else { hedge.push([x, z]); b.box(2, 1.6, 4.4, '#4db46a', x, o.h + .7, z, -a, .5).box(1.5, .8, 3.6, '#66cc79', x, o.h + 1.7, z, -a, .38); const s = i % 4 ? 3 : 1; b.geo(pieceGeo(s, '#3fa862', { face: false, seg: 20 }), x, o.h + 1.9, z, 0, 2.2); colliders.push({ x, z, r: 1.7 }); } });
    scene.add(b.mesh()); plant('blossom', [[o.x - 11, o.z - 11, 1.5], [o.x + 11, o.z - 11, 1.4]]); plant('blue', [[o.x, o.z - 15, 1.8]]); }
  { const o = O('tomasz'), b = new Builder(); // windmill, barn fence and hay
    b.cyl(1.7, 2.7, 7.4, '#fff0d6', o.x - 9.5, o.h + 3.6, o.z - 10.5, 8).cone(2.3, 2.2, '#e5484d', o.x - 9.5, o.h + 8.4, o.z - 10.5, 8).box(1.2, 2, .2, '#8a5a3c', o.x - 9.2, o.h + 1, o.z - 7.85, .1); colliders.push({ x: o.x - 9.5, z: o.z - 10.5, r: 2.9 });
    b.box(6, 3.6, 4.6, '#d9534a', o.x + 9.5, o.h + 1.8, o.z - 10.5, -.35, .12); for (const s of [-1, 1]) b.box(6.7, .3, 3.4, '#6b3a3a', o.x + 9.5 + Math.sin(-.35) * s * 1.35, o.h + 4.4, o.z - 10.5 + Math.cos(-.35) * s * 1.35, -.35, .08, s * .62); b.box(2, 2.4, .2, '#fff0d6', o.x + 8.75, o.h + 1.2, o.z - 8.3, -.35, .06); colliders.push({ x: o.x + 9.5, z: o.z - 10.5, r: 3.6 });
    ring(o, 15, 12.6, (x, z, a, i) => { if (i > 3 && i < 11) return; b.box(.3, 1.4, .3, '#fff6e2', x, o.h + .6, z, -a, .06).box(.14, .2, 3.4, '#fff6e2', o.x + Math.cos(a + .13) * 12.5, o.h + .95, o.z + Math.sin(a + .13) * 12.5, -a - .13, .05); colliders.push({ x, z, r: .4 }); });
    scene.add(b.mesh()); const v = new Builder(); for (let i = 0; i < 4; i++) { const a = i * Math.PI / 2; v.add(new THREE.BoxGeometry(.2, 4.6, .16), '#8a5a3c', Math.sin(a) * 2.3, Math.cos(a) * 2.3, 0, 0, 0, -a).add(new THREE.BoxGeometry(1.1, 3.5, .07), '#fff6e2', Math.sin(a) * 2.8 + Math.cos(a) * .55, Math.cos(a) * 2.8 - Math.sin(a) * .55, 0, 0, 0, -a); } v.sph(.34, '#ffc233', 0, 0, .1, 1, 1); const vm = put(scene, v.mesh(), o.x - 9.3, o.z - 8.1, o.h + 7.4, .1); spinners.push(t => { vm.rotation.z = -t * .7; });
    plant('hay', [[o.x + 11.5, o.z - 4, 1.2], [o.x + 12.5, o.z - 1.8, 1], [o.x - 11.8, o.z - 3.4, 1.1]], MAT.toy, .9); }
  { const o = O('marco'), b = new Builder(), lava = new THREE.MeshStandardMaterial({ color: '#ff7a2e', emissive: '#ff4a12', emissiveIntensity: 1.5, roughness: .5 }); lamps.lava = lava; // broken ring, braziers, lava pools
    ring(o, 7, 13.6, (x, z, a, i) => { const h = [3, 6.5, 5, 8, 4.4, 7, 3.2][i]; b.cyl(.85, 1.05, h, '#6b4353', x, o.h + h / 2 - .3, z, 7).box(2.3, .55, 2.3, '#8a566a', x, o.h + h - .1, z, -a, .08); colliders.push({ x, z, r: 1.2 }); if (i % 2) { b.cyl(.75, .35, .6, '#3a1a33', x, o.h + h + .4, z, 10); world.fires.push(new THREE.Vector3(x, o.h + h + .8, z)); } });
    scene.add(b.mesh(MAT.rock)); plant('spike', [[o.x - 9, o.z - 14, 1.5], [o.x + 15.5, o.z - 7, 1.6], [o.x + 14, o.z + 5, 1.1], [o.x - 15, o.z - 5, 1.3]], MAT.rock);
    for (const [dx, dz, s] of [[9.5, -9.8, 1.5], [-10, -9.6, 1.2]]) { put(scene, new THREE.Mesh(new THREE.CircleGeometry(s, 24).rotateX(-Math.PI / 2), lava), o.x + dx, o.z + dz, o.h + .12); put(scene, new Builder().torus(s, .25, '#5c3a48', 0, 0, 0).mesh(MAT.rock), o.x + dx, o.z + dz, o.h + .08); }
    const pool = put(scene, new THREE.Mesh(new THREE.CircleGeometry(VOLCANO.crater + 1, 32).rotateX(-Math.PI / 2), lava), VOLCANO.x, VOLCANO.z, height(VOLCANO.x, VOLCANO.z) + 3); world.fires.push(new THREE.Vector3(VOLCANO.x, pool.position.y, VOLCANO.z)); platforms.push({ x: VOLCANO.x, z: VOLCANO.z, r: VOLCANO.crater, top: pool.position.y, lava: true }); }
  { const o = O('iris'), b = new Builder(); // giant mushrooms (bouncy) and floating stones
    const caps = [[-12, -8, 2.4], [12, -7, 2.1], [-13.5, 2, 1.7], [13, 3, 1.5], [-5, -14, 1.9]]; plant('shroom', caps.map(([dx, dz, s]) => [o.x + dx, o.z + dz, s, o.h]), MAT.toy, .2); for (const [dx, dz, s] of caps) platforms.push({ x: o.x + dx, z: o.z + dz, r: 1.25 * s, top: o.h + 2.95 * s, bounce: 17 });
    for (const [px, pz, s] of [[-14, 52, 1], [30, 40, .9], [-40, 0, 1], [42, -22, 1]]) { const y = height(px, pz); plant('shroom', [[px, pz, s, y - 1.2 * s]], MAT.toy, 0); platforms.push({ x: px, z: pz, r: 1.3 * s, top: y + 1.75 * s, bounce: 17, step: 2.2 }); }
    plant('crystal', [[o.x + 6.5, o.z - 13.5, 1.3], [o.x - 9, o.z - 12.5, 1], [o.x + 14.5, o.z - 2, .9]], toy({ rough: .12, rim: 1.2, emissive: 0x5a3aa0, glow: .5 }));
    for (let i = 0; i < 5; i++) { const g = new Builder().box(1.6, .5, 1.6, i % 2 ? '#fff6e2' : '#8f6fd6', 0, 0, 0, 0, .14).cone(.75, 1, '#8a78a8', 0, -.7, 0, 6, Math.PI).mesh(), a = Math.PI * (1.12 + i * .19), fx = o.x + Math.cos(a) * 11, fz = o.z + Math.sin(a) * 11; put(scene, g, fx, fz, 0, i); spinners.push(t => { g.position.y = o.h + 5 + i * .7 + Math.sin(t * .8 + i) * .5; g.rotation.y = t * .2 + i; }); } }
}

export const world = { fires: [], fountain: null };
export function updateWorld(t) { if (!calm || t < 1) for (const f of spinners) f(t); }
export { sqName, COL };
