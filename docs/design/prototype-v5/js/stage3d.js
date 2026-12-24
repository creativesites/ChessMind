// ChessMind prototype v5: the 3D stage (three.js r147). Square (file, rank) sits at x = file - 3.5, z = 3.5 - rank.
/* global THREE, Chess */
(function (root) {
  'use strict';
  if (!root.THREE) return;

  const THEMES = {
    sage: { light: '#c4c6b4', dark: '#56684e', grain: 'stone' },
    graphite: { light: '#bdbdc0', dark: '#4c4f57', grain: 'stone' },
    walnut: { light: '#c3a27c', dark: '#5a3d28', grain: 'wood' },
    ocean: { light: '#bac6d0', dark: '#4a6279', grain: 'stone' }
  };
  // The board's surround follows the app's appearance.
  const SURROUND = {
    dark: { frame: '#161618', trim: '#3a3a3f', coords: 'rgba(235,235,240,0.62)', pool: 0.9 },
    light: { frame: '#d6d6da', trim: '#f7f7f9', coords: 'rgba(40,40,45,0.72)', pool: 0.22 }
  };
  const PIECE_SETS = {
    classic: { label: 'Ivory & obsidian', white: '#e4d3ae', black: '#1a1b21', wRough: 0.3, bRough: 0.2, metal: 0.12 },
    wood: { label: 'Boxwood & rosewood', white: '#dcae6c', black: '#431f13', wRough: 0.42, bRough: 0.34, metal: 0 }
  };
  const PRESETS = {
    player: { az: 0, el: 0.92, zoom: 1 },
    top: { az: 0, el: 1.555, zoom: 1 },
    cinema: { az: -0.62, el: 0.56, zoom: 1.08 },
    side: { az: -Math.PI / 2, el: 0.72, zoom: 1.02 }
  };
  const KIND = { threat: '#e0685a', support: '#4fb893', gold: '#d9b660' };

  const sqX = (s) => (s & 7) - 3.5;
  const sqZ = (s) => 3.5 - (s >> 3);
  const ease = (t) => (t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2);
  const easeOut = (t) => 1 - Math.pow(1 - t, 3);
  const back = (t) => 1 + 2.7 * Math.pow(t - 1, 3) + 1.7 * Math.pow(t - 1, 2);

  // ---- Geometry ---------------------------------------------------------------------------------------------------

  function merge(geos) {
    let nv = 0, ni = 0;
    const list = geos.map((g) => (g.index ? g : indexed(g)));
    for (const g of list) { nv += g.attributes.position.count; ni += g.index.count; }
    const pos = new Float32Array(nv * 3), nor = new Float32Array(nv * 3), idx = new Uint32Array(ni);
    let v = 0, i = 0;
    for (const g of list) {
      pos.set(g.attributes.position.array, v * 3);
      nor.set(g.attributes.normal.array, v * 3);
      const a = g.index.array;
      for (let k = 0; k < a.length; k++) idx[i + k] = a[k] + v;
      v += g.attributes.position.count; i += a.length;
      g.dispose();
    }
    const out = new THREE.BufferGeometry();
    out.setAttribute('position', new THREE.BufferAttribute(pos, 3));
    out.setAttribute('normal', new THREE.BufferAttribute(nor, 3));
    out.setIndex(new THREE.BufferAttribute(idx, 1));
    return out;
  }
  function indexed(g) {
    const n = g.attributes.position.count;
    const idx = new Uint32Array(n);
    for (let i = 0; i < n; i++) idx[i] = i;
    g.setIndex(new THREE.BufferAttribute(idx, 1));
    return g;
  }
  // Welds vertices that share a position, so extrusions shade smoothly.
  function weld(g) {
    const p = g.attributes.position, map = new Map(), pos = [], idx = [];
    const n = g.index ? g.index.count : p.count;
    for (let k = 0; k < n; k++) {
      const i = g.index ? g.index.array[k] : k;
      const x = p.getX(i), y = p.getY(i), z = p.getZ(i);
      const key = `${Math.round(x * 2000)},${Math.round(y * 2000)},${Math.round(z * 2000)}`;
      let j = map.get(key);
      if (j === undefined) { j = pos.length / 3; map.set(key, j); pos.push(x, y, z); }
      idx.push(j);
    }
    const out = new THREE.BufferGeometry();
    out.setAttribute('position', new THREE.Float32BufferAttribute(pos, 3));
    out.setIndex(idx);
    out.computeVertexNormals();
    return out;
  }

  // A lathe from runs of [radius, height] points; each run is smoothed, and runs meet at a crisp edge.
  function turned(runs) {
    return merge(runs.map((run) => {
      let pts = run.map(([x, y]) => new THREE.Vector2(x, y));
      if (pts.length > 2) pts = new THREE.SplineCurve(pts).getPoints(pts.length * 6).map((p) => new THREE.Vector2(Math.max(0, p.x), p.y));
      return new THREE.LatheGeometry(pts, 48);
    }));
  }

  const baseRuns = (r) => [
    [[0.001, 0], [r, 0]],
    [[r, 0], [r + 0.012, 0.035], [r, 0.07]],
    [[r, 0.07], [r - 0.035, 0.075]],
    [[r - 0.035, 0.075], [r - 0.012, 0.115], [r - 0.06, 0.145]],
    [[r - 0.06, 0.145], [r - 0.095, 0.155]]
  ];
  const collar = (y, r) => [
    [[0.05, y - 0.035], [r - 0.03, y - 0.03]],
    [[r - 0.03, y - 0.03], [r, y], [r - 0.03, y + 0.03]],
    [[r - 0.03, y + 0.03], [0.05, y + 0.036]]
  ];
  const ring = (r, t, y) => { const g = new THREE.TorusGeometry(r, t, 10, 48); g.rotateX(Math.PI / 2); g.translate(0, y, 0); return g; };
  const ball = (r, y, x = 0, z = 0) => { const g = new THREE.SphereGeometry(r, 24, 18); g.translate(x, y, z); return g; };

  function knightParts() {
    const s = new THREE.Shape();
    s.moveTo(-0.225, 0.16);
    s.lineTo(0.22, 0.16);
    s.bezierCurveTo(0.25, 0.34, 0.12, 0.42, 0.075, 0.54);
    s.bezierCurveTo(0.14, 0.585, 0.2, 0.555, 0.27, 0.515);
    s.bezierCurveTo(0.34, 0.47, 0.41, 0.5, 0.415, 0.575);
    s.bezierCurveTo(0.425, 0.65, 0.385, 0.675, 0.31, 0.72);
    s.bezierCurveTo(0.22, 0.775, 0.17, 0.87, 0.105, 0.925);
    s.lineTo(0.09, 1.065);
    s.bezierCurveTo(0.04, 1.045, 0.0, 0.99, -0.02, 0.945);
    s.bezierCurveTo(-0.2, 0.93, -0.3, 0.75, -0.285, 0.55);
    s.bezierCurveTo(-0.275, 0.38, -0.2, 0.3, -0.225, 0.16);
    const head = new THREE.ExtrudeGeometry(s, { depth: 0.13, bevelThickness: 0.065, bevelSize: 0.035, bevelOffset: -0.02, bevelSegments: 8, curveSegments: 20 });
    head.translate(0, 0, -0.065);
    const p = head.attributes.position;
    for (let i = 0; i < p.count; i++) {
      const x = p.getX(i), y = p.getY(i);
      let k = 1.08;
      if (x > 0.12) k *= 1 - Math.min(0.34, (x - 0.12) * 1.25);
      if (y > 0.84) k *= 1 - Math.min(0.5, (y - 0.84) * 2.4);
      if (y < 0.5 && x <= 0.12) k *= 1 + (0.5 - y) * 0.45;
      p.setZ(i, p.getZ(i) * k);
    }
    const smooth = weld(head);
    head.dispose();
    const mane = [];
    const crest = new THREE.CubicBezierCurve(new THREE.Vector2(-0.02, 0.95), new THREE.Vector2(-0.2, 0.93), new THREE.Vector2(-0.3, 0.75), new THREE.Vector2(-0.285, 0.55));
    for (let i = 0; i < 6; i++) {
      const t = 0.08 + i * 0.165, pt = crest.getPoint(t), tan = crest.getTangent(t);
      const g = new THREE.SphereGeometry(0.05, 14, 10);
      g.scale(1.25, 0.55, 0.85);
      g.rotateZ(Math.atan2(tan.y, tan.x));
      g.translate(pt.x + 0.012, pt.y, 0);
      mane.push(g);
    }
    const eyes = [ball(0.026, 0.8, 0.145, 0.098), ball(0.026, 0.8, 0.145, -0.098)];
    const nostrils = [ball(0.018, 0.59, 0.37, 0.07), ball(0.018, 0.59, 0.37, -0.07)];
    return { body: [turned([...baseRuns(0.34), [[0.245, 0.155], [0.235, 0.19], [0.001, 0.19]]]), smooth, ...mane], accent: [ring(0.245, 0.016, 0.175), ...eyes], dark: nostrils };
  }

  function pieceParts(type) {
    const C = root.Chess;
    if (type === C.PAWN) {
      return {
        body: [turned([...baseRuns(0.3), [[0.2, 0.155], [0.13, 0.22], [0.095, 0.32], [0.082, 0.42]], ...collar(0.45, 0.175), [[0.09, 0.485], [0.001, 0.5]]]), ball(0.145, 0.6)],
        accent: [ring(0.095, 0.013, 0.49)]
      };
    }
    if (type === C.ROOK) {
      const merlons = [];
      for (let i = 0; i < 6; i++) {
        const a0 = (i / 6) * Math.PI * 2 + 0.12, a1 = a0 + 0.68;
        const sh = new THREE.Shape();
        sh.absarc(0, 0, 0.255, a0, a1, false);
        sh.absarc(0, 0, 0.165, a1, a0, true);
        const g = new THREE.ExtrudeGeometry(sh, { depth: 0.09, bevelThickness: 0.015, bevelSize: 0.012, bevelSegments: 2, curveSegments: 8 });
        g.rotateX(-Math.PI / 2);
        g.translate(0, 0.745, 0);
        merlons.push(g);
      }
      return {
        body: [turned([...baseRuns(0.34), [[0.245, 0.155], [0.19, 0.24], [0.17, 0.4], [0.165, 0.56]], [[0.165, 0.56], [0.245, 0.6]], [[0.245, 0.6], [0.265, 0.62], [0.265, 0.75]], [[0.265, 0.75], [0.17, 0.75]], [[0.17, 0.75], [0.165, 0.71], [0.001, 0.71]]]), ...merlons],
        accent: [ring(0.175, 0.015, 0.555)]
      };
    }
    if (type === C.BISHOP) {
      const slit = new THREE.TorusGeometry(0.148, 0.014, 8, 40);
      slit.rotateX(Math.PI / 2); slit.rotateZ(0.6); slit.translate(0, 0.84, 0);
      return {
        body: [turned([...baseRuns(0.33), [[0.235, 0.155], [0.14, 0.26], [0.095, 0.44], [0.085, 0.6]], ...collar(0.63, 0.19), [[0.09, 0.665], [0.14, 0.72], [0.168, 0.8], [0.14, 0.9], [0.08, 0.99], [0.035, 1.03], [0.001, 1.04]]]), ball(0.048, 1.075)],
        accent: [ring(0.105, 0.014, 0.675), slit]
      };
    }
    if (type === C.QUEEN) {
      const beads = [];
      for (let i = 0; i < 10; i++) { const a = (i / 10) * Math.PI * 2; beads.push(ball(0.034, 1.135, Math.cos(a) * 0.215, Math.sin(a) * 0.215)); }
      return {
        body: [turned([...baseRuns(0.37), [[0.275, 0.155], [0.17, 0.27], [0.11, 0.5], [0.095, 0.73]], ...collar(0.765, 0.215), [[0.1, 0.8], [0.12, 0.88], [0.17, 1.0], [0.235, 1.11]], [[0.235, 1.11], [0.18, 1.1]], [[0.18, 1.1], [0.11, 1.15], [0.001, 1.17]]]), ball(0.068, 1.23)],
        accent: [...beads, ring(0.118, 0.016, 0.82), ring(0.26, 0.012, 0.165)]
      };
    }
    if (type === C.KING) {
      const v = new THREE.BoxGeometry(0.062, 0.24, 0.062); v.translate(0, 1.43, 0);
      const h = new THREE.BoxGeometry(0.175, 0.062, 0.062); h.translate(0, 1.455, 0);
      return {
        body: [turned([...baseRuns(0.38), [[0.285, 0.155], [0.175, 0.28], [0.12, 0.52], [0.105, 0.8]], ...collar(0.835, 0.225), [[0.11, 0.875], [0.13, 0.96], [0.19, 1.1], [0.235, 1.2]], [[0.235, 1.2], [0.19, 1.215]], [[0.19, 1.215], [0.12, 1.27], [0.05, 1.3], [0.001, 1.305]]])],
        accent: [v, h, ring(0.128, 0.017, 0.895), ring(0.27, 0.012, 0.165)]
      };
    }
    return knightParts();
  }

  // ---- Textures ------------------------------------------------------------------------------------------------------

  function canvas(w, h) { const c = document.createElement('canvas'); c.width = w; c.height = h; return [c, c.getContext('2d')]; }
  let rseed = 7;
  const rand = () => { rseed = (rseed * 16807) % 2147483647; return rseed / 2147483647; };

  function grain(g, x, y, s, kind, dark) {
    g.save();
    g.beginPath(); g.rect(x, y, s, s); g.clip();
    if (kind === 'wood') {
      for (let i = 0; i < 46; i++) {
        const yy = y + rand() * s;
        g.strokeStyle = rand() < 0.5 ? `rgba(0,0,0,${0.02 + rand() * 0.06})` : `rgba(255,235,200,${0.01 + rand() * (dark ? 0.03 : 0.07)})`;
        g.lineWidth = 0.6 + rand() * 2.2;
        g.beginPath(); g.moveTo(x - 4, yy);
        g.bezierCurveTo(x + s * 0.3, yy + (rand() - 0.5) * 10, x + s * 0.65, yy + (rand() - 0.5) * 10, x + s + 4, yy + (rand() - 0.5) * 6);
        g.stroke();
      }
    } else {
      for (let i = 0; i < 160; i++) {
        g.fillStyle = rand() < 0.5 ? `rgba(0,0,0,${rand() * 0.06})` : `rgba(255,255,255,${rand() * (dark ? 0.03 : 0.05)})`;
        g.fillRect(x + rand() * s, y + rand() * s, 1 + rand() * 2, 1 + rand() * 2);
      }
      const veins = 0;
      for (let i = 0; i < veins; i++) {
        let px = x + rand() * s, py = y;
        g.strokeStyle = `rgba(255,250,240,${(dark ? 0.08 : 0.2) + rand() * 0.14})`;
        g.lineWidth = 0.5 + rand() * 1.4;
        g.beginPath(); g.moveTo(px, py);
        while (py < y + s) { px += (rand() - 0.42) * 20; py += 4 + rand() * 12; g.lineTo(px, py); }
        g.stroke();
      }
    }
    const sheen = g.createLinearGradient(x, y, x + s, y + s);
    sheen.addColorStop(0, 'rgba(255,255,255,0.07)'); sheen.addColorStop(0.5, 'rgba(255,255,255,0)'); sheen.addColorStop(1, 'rgba(0,0,0,0.1)');
    g.fillStyle = sheen; g.fillRect(x, y, s, s);
    g.strokeStyle = 'rgba(0,0,0,0.1)'; g.lineWidth = 1; g.strokeRect(x + 0.5, y + 0.5, s - 1, s - 1);
    g.restore();
  }

  function squaresTexture(theme) {
    const S = 128, [c, g] = canvas(S * 8, S * 8);
    rseed = 11;
    for (let r = 0; r < 8; r++) for (let f = 0; f < 8; f++) {
      const dark = (f + r) % 2 === 0;
      const x = f * S, y = (7 - r) * S;
      g.fillStyle = dark ? theme.dark : theme.light;
      g.fillRect(x, y, S, S);
      grain(g, x, y, S, theme.grain, dark);
    }
    const t = new THREE.CanvasTexture(c);
    t.encoding = THREE.sRGBEncoding; t.anisotropy = 8;
    return t;
  }

  function coordsTexture(flipped, color) {
    const S = 1024, W = 9.2, [c, g] = canvas(S, S), u = S / W;
    g.font = `600 ${u * 0.22}px -apple-system, BlinkMacSystemFont, Inter, system-ui, sans-serif`;
    g.textAlign = 'center'; g.textBaseline = 'middle';
    g.fillStyle = color;
    const put = (txt, x, z, rot) => { g.save(); g.translate((x + W / 2) * u, (z + W / 2) * u); g.rotate(rot); g.fillText(txt, 0, 0); g.restore(); };
    for (let i = 0; i < 8; i++) {
      const rot = flipped ? Math.PI : 0;
      put('abcdefgh'[i], i - 3.5, 4.33, rot); put('abcdefgh'[i], i - 3.5, -4.33, rot);
      put(String(i + 1), -4.33, 3.5 - i, rot); put(String(i + 1), 4.33, 3.5 - i, rot);
    }
    const t = new THREE.CanvasTexture(c);
    t.anisotropy = 8; t.encoding = THREE.sRGBEncoding;
    return t;
  }

  function radial(stops) {
    const [c, g] = canvas(128, 128);
    const gr = g.createRadialGradient(64, 64, 0, 64, 64, 64);
    stops.forEach(([o, col]) => gr.addColorStop(o, col));
    g.fillStyle = gr; g.fillRect(0, 0, 128, 128);
    return new THREE.CanvasTexture(c);
  }
  function squareGlow() {
    const [c, g] = canvas(128, 128);
    g.fillStyle = 'rgba(255,255,255,0.34)'; g.fillRect(4, 4, 120, 120);
    g.strokeStyle = 'rgba(255,255,255,1)'; g.lineWidth = 7; g.strokeRect(6, 6, 116, 116);
    return new THREE.CanvasTexture(c);
  }
  function badgeTexture(color, glyph) {
    const [c, g] = canvas(160, 160);
    g.shadowColor = 'rgba(0,0,0,0.5)'; g.shadowBlur = 14; g.shadowOffsetY = 6;
    g.beginPath(); g.arc(80, 76, 60, 0, Math.PI * 2); g.fillStyle = color; g.fill();
    g.shadowColor = 'transparent';
    g.lineWidth = 6; g.strokeStyle = 'rgba(255,255,255,0.9)'; g.stroke();
    g.fillStyle = '#fff'; g.textAlign = 'center'; g.textBaseline = 'middle';
    g.font = `700 ${glyph.length > 1 ? 62 : 72}px -apple-system, BlinkMacSystemFont, Inter, system-ui, sans-serif`;
    g.fillText(glyph, 80, 81);
    const t = new THREE.CanvasTexture(c);
    t.encoding = THREE.sRGBEncoding;
    return t;
  }

  function environment(renderer) {
    const scene = new THREE.Scene();
    scene.add(new THREE.Mesh(new THREE.SphereGeometry(20, 32, 16), new THREE.MeshBasicMaterial({ color: 0x1b1d28, side: THREE.BackSide })));
    const panel = (w, h, color, k, x, y, z) => {
      const m = new THREE.Mesh(new THREE.PlaneGeometry(w, h), new THREE.MeshBasicMaterial({ color: new THREE.Color(color).multiplyScalar(k), side: THREE.DoubleSide }));
      m.position.set(x, y, z); m.lookAt(0, 0, 0); scene.add(m);
    };
    panel(12, 8, 0xfffaf2, 2.0, 0, 12, 3);
    panel(2, 14, 0xffeeda, 2.0, -12, 3, 4);
    panel(2, 14, 0xdce8ff, 1.5, 12, 4, -3);
    panel(10, 2, 0xffffff, 0.8, 0, 3, -13);
    panel(6, 3, 0xffffff, 0.8, 4, 2, 12);
    const pm = new THREE.PMREMGenerator(renderer);
    const tex = pm.fromScene(scene, 0.05).texture;
    pm.dispose();
    return tex;
  }

  // ---- The stage ------------------------------------------------------------------------------------------------------

  class Stage3D {
    constructor(host, events) {
      this.host = host;
      this.events = events;
      const renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true, powerPreference: 'high-performance' });
      renderer.setPixelRatio(Math.min(2, root.devicePixelRatio || 1));
      renderer.outputEncoding = THREE.sRGBEncoding;
      renderer.toneMapping = THREE.ACESFilmicToneMapping;
      renderer.toneMappingExposure = 0.96;
      renderer.shadowMap.enabled = true;
      renderer.shadowMap.type = THREE.PCFSoftShadowMap;
      this.renderer = renderer;
      host.appendChild(renderer.domElement);
      renderer.domElement.style.touchAction = 'none';
      renderer.domElement.setAttribute('aria-label', '3D chess board. Tap a piece, then a square. Drag empty space to turn the board.');

      this.scene = new THREE.Scene();
      this.scene.environment = environment(renderer);
      this.camera = new THREE.PerspectiveCamera(30, 1, 0.5, 120);

      this.scene.add(new THREE.HemisphereLight(0xdfe6ff, 0x140f0a, 0.28));
      const key = new THREE.DirectionalLight(0xfff0d8, 1.25);
      key.position.set(-4.5, 10, 5);
      key.castShadow = true;
      key.shadow.mapSize.set(2048, 2048);
      Object.assign(key.shadow.camera, { left: -6, right: 6, top: 6, bottom: -6, near: 2, far: 24 });
      key.shadow.bias = -0.0005; key.shadow.normalBias = 0.02; key.shadow.radius = 4;
      this.scene.add(key);
      const rim = new THREE.DirectionalLight(0xe4ecff, 0.45);
      rim.position.set(6, 5, -7);
      this.scene.add(rim);

      this.tweens = [];
      this.geo = {};
      this.pieces = new Map(); // square -> group
      this.textures = {
        shadow: radial([[0, 'rgba(0,0,0,0.6)'], [0.55, 'rgba(0,0,0,0.32)'], [1, 'rgba(0,0,0,0)']]),
        glow: radial([[0, 'rgba(255,255,255,0.95)'], [0.5, 'rgba(255,255,255,0.35)'], [1, 'rgba(255,255,255,0)']]),
        square: squareGlow()
      };
      this.themeName = 'sage';
      this.surround = 'dark';
      this.setName = 'classic';
      this.buildBoard();
      this.buildMaterials();
      this.layers = { last: new THREE.Group(), hi: new THREE.Group(), legal: new THREE.Group(), marks: new THREE.Group(), arrows: new THREE.Group(), badge: new THREE.Group(), ghost: new THREE.Group(), fx: new THREE.Group() };
      Object.values(this.layers).forEach((g) => this.scene.add(g));
      this.pieceRoot = new THREE.Group();
      this.scene.add(this.pieceRoot);

      this.view = { az: 0, el: 1.25, zoom: 0.8 };
      this.goal = { ...PRESETS.player };
      this.flipped = false;
      this.safe = { top: 0, bottom: 0, left: 0, right: 0 };
      this.distance = 20;
      this.movable = 0;
      this.clock = 0;
      this.pulse = [];
      this.bindPointer();
      this.ro = new ResizeObserver(() => this.resize());
      this.ro.observe(host);
      this.resize();
      this.last = performance.now();
      this.running = true;
      const loop = (now) => {
        if (!this.running) return;
        this.raf = requestAnimationFrame(loop);
        this.frame(now);
      };
      this.raf = requestAnimationFrame(loop);
    }

    buildMaterials() {
      const set = PIECE_SETS[this.setName];
      const phys = (color, roughness, extra) => new THREE.MeshPhysicalMaterial({ color: new THREE.Color(color).convertSRGBToLinear(), roughness, clearcoat: 1, clearcoatRoughness: 0.12, ...extra });
      if (!this.mat) {
        this.mat = {
          w: phys('#eee2c9', 0.3), b: phys('#1a1b21', 0.2),
          wa: phys('#c8c3b6', 0.3, { metalness: 0.9 }), ba: phys('#8c8d95', 0.3, { metalness: 0.9 }),
          dark: phys('#15110d', 0.6)
        };
      }
      this.mat.w.color.set(set.white).convertSRGBToLinear(); this.mat.w.roughness = set.wRough; this.mat.w.envMapIntensity = 0.55;
      this.mat.wa.color.set(set === PIECE_SETS.wood ? '#d9ae5c' : '#c8c3b6').convertSRGBToLinear();
      this.mat.ba.color.set(set === PIECE_SETS.wood ? '#c9a15a' : '#8c8d95').convertSRGBToLinear();
      this.mat.b.color.set(set.black).convertSRGBToLinear(); this.mat.b.roughness = set.bRough; this.mat.b.metalness = set.metal; this.mat.b.envMapIntensity = 1.5;
    }

    buildBoard() {
      const g = new THREE.Group();
      const rounded = (half, r) => {
        const s = new THREE.Shape();
        s.moveTo(-half + r, -half); s.lineTo(half - r, -half); s.quadraticCurveTo(half, -half, half, -half + r);
        s.lineTo(half, half - r); s.quadraticCurveTo(half, half, half - r, half); s.lineTo(-half + r, half);
        s.quadraticCurveTo(-half, half, -half, half - r); s.lineTo(-half, -half + r); s.quadraticCurveTo(-half, -half, -half + r, -half);
        return s;
      };
      const slab = (half, r, depth, bevel, y, mat) => {
        const geo = new THREE.ExtrudeGeometry(rounded(half - bevel, r), { depth, bevelThickness: bevel, bevelSize: bevel, bevelSegments: 4, curveSegments: 10 });
        geo.rotateX(-Math.PI / 2);
        const m = new THREE.Mesh(geo, mat);
        m.position.y = y - depth - bevel;
        m.receiveShadow = true; m.castShadow = true;
        g.add(m);
        return m;
      };
      this.frameMat = new THREE.MeshPhysicalMaterial({ color: 0x0c0907, roughness: 0.34, clearcoat: 1, clearcoatRoughness: 0.16 });
      const trim = (this.trimMat = new THREE.MeshStandardMaterial({ metalness: 0.7, roughness: 0.42 }));
      slab(4.62, 0.34, 0.34, 0.07, -0.004, this.frameMat);
      slab(4.66, 0.37, 0.03, 0.012, -0.38, trim);
      slab(4.64, 0.36, 0.12, 0.04, -0.43, this.frameMat);
      const strip = (w, d, x, z) => { const m = new THREE.Mesh(new THREE.BoxGeometry(w, 0.01, d), trim); m.position.set(x, 0, z); g.add(m); };
      strip(8.08, 0.018, 0, 4.03); strip(8.08, 0.018, 0, -4.03); strip(0.018, 8.08, 4.03, 0); strip(0.018, 8.08, -4.03, 0);
      this.squareMat = new THREE.MeshPhysicalMaterial({ roughness: 0.5, clearcoat: 0.2, clearcoatRoughness: 0.34, envMapIntensity: 0.3 });
      const top = new THREE.Mesh(new THREE.PlaneGeometry(8, 8), this.squareMat);
      top.rotation.x = -Math.PI / 2; top.position.y = 0.002; top.receiveShadow = true;
      g.add(top);
      this.coords = new THREE.Mesh(new THREE.PlaneGeometry(9.2, 9.2), new THREE.MeshBasicMaterial({ map: coordsTexture(false, SURROUND.dark.coords), transparent: true, depthWrite: false, toneMapped: false }));
      this.coords.rotation.x = -Math.PI / 2; this.coords.position.y = 0.003;
      g.add(this.coords);
      // The table: a soft pool of shadow and light under the board.
      const pool = new THREE.Mesh(new THREE.PlaneGeometry(22, 22), new THREE.MeshBasicMaterial({ map: radial([[0, 'rgba(0,0,0,0.85)'], [0.45, 'rgba(0,0,0,0.6)'], [1, 'rgba(0,0,0,0)']]), transparent: true, depthWrite: false }));
      pool.rotation.x = -Math.PI / 2; pool.position.y = -0.62;
      g.add(pool);
      this.pool = pool;
      this.scene.add(g);
      this.setTheme(this.themeName);
      this.setSurround(this.surround || 'dark');
    }

    setSurround(name) {
      this.surround = name;
      const s = SURROUND[name];
      this.frameMat.color.set(s.frame).convertSRGBToLinear();
      this.trimMat.color.set(s.trim).convertSRGBToLinear();
      this.pool.material.opacity = s.pool;
      this.paintCoords();
    }
    paintCoords() {
      this.coords.material.map.dispose();
      this.coords.material.map = coordsTexture(!!this.flipped, SURROUND[this.surround].coords);
      this.coords.material.needsUpdate = true;
    }

    setTheme(name) {
      this.themeName = name;
      if (this.squareMat.map) this.squareMat.map.dispose();
      this.squareMat.map = squaresTexture(THEMES[name]);
      this.squareMat.needsUpdate = true;
    }
    setPieceSet(name) { this.setName = name; this.buildMaterials(); }
    setCoordinates(on) { this.coords.visible = on; }

    geometry(type) {
      if (!this.geo[type]) {
        const p = pieceParts(type);
        this.geo[type] = { body: merge(p.body), accent: p.accent ? merge(p.accent) : null, dark: p.dark ? merge(p.dark) : null };
      }
      return this.geo[type];
    }

    makePiece(v, ghost) {
      const type = Math.abs(v), white = v > 0;
      const geo = this.geometry(type);
      const group = new THREE.Group();
      const inner = new THREE.Group();
      const add = (g, mat) => {
        if (!g) return;
        let m = mat;
        if (ghost) { m = mat.clone(); m.transparent = true; m.opacity = 0.28; m.depthWrite = false; }
        const mesh = new THREE.Mesh(g, m);
        mesh.castShadow = !ghost; mesh.receiveShadow = !ghost;
        inner.add(mesh);
      };
      add(geo.body, white ? this.mat.w : this.mat.b);
      add(geo.accent, white ? this.mat.wa : this.mat.ba);
      add(geo.dark, this.mat.dark);
      if (type === root.Chess.KNIGHT) inner.rotation.y = white ? Math.PI - 0.5 : Math.PI + 0.5;
      group.add(inner);
      group.userData = { v, inner };
      if (!ghost) {
        const sh = new THREE.Mesh(new THREE.PlaneGeometry(0.98, 0.98), new THREE.MeshBasicMaterial({ map: this.textures.shadow, transparent: true, depthWrite: false }));
        sh.rotation.x = -Math.PI / 2; sh.position.y = 0.006;
        group.add(sh);
        group.userData.shadow = sh;
      }
      return group;
    }

    place(group, sq) { group.position.set(sqX(sq), 0, sqZ(sq)); group.userData.square = sq; }

    tween(ms, fn, done, delay = 0) {
      const t = { t: -delay, ms: Math.max(1, ms), fn, done };
      this.tweens.push(t);
      return t;
    }

    // Shows `board` (64 ints). With `move`, the travelling piece animates from its square.
    setBoard(board, move, motion = 1) {
      const old = this.pieces;
      const next = new Map();
      const travel = [];
      if (move && motion > 0) {
        const mover = old.get(move.from);
        if (mover && board[move.to]) { travel.push([mover, move.from, move.to]); old.delete(move.from); }
        if (move.flag === 4) {
          const rf = move.to > move.from ? move.from + 3 : move.from - 4, rt = move.to > move.from ? move.from + 1 : move.from - 1;
          const rook = old.get(rf);
          if (rook) { travel.push([rook, rf, rt]); old.delete(rf); }
        }
      }
      const moving = new Set(travel.map((t) => t[2]));
      for (let s = 0; s < 64; s++) {
        const v = board[s];
        if (!v || moving.has(s)) continue;
        const have = old.get(s);
        if (have && have.userData.v === v) { this.place(have, s); have.rotation.set(0, 0, 0); have.userData.inner.rotation.z = 0; have.userData.inner.position.y = 0; next.set(s, have); old.delete(s); continue; }
        const g = this.makePiece(v);
        this.place(g, s);
        this.pieceRoot.add(g);
        next.set(s, g);
      }
      for (const [mover, from, to] of travel) {
        const victimSq = move.flag === 3 && from === move.from ? to - 8 * Math.sign(mover.userData.v) : to;
        const victim = old.get(victimSq);
        if (victim) { old.delete(victimSq); this.capture(victim, 260 * motion); }
        const knight = Math.abs(mover.userData.v) === root.Chess.KNIGHT;
        const x0 = mover.position.x, z0 = mover.position.z, y0 = mover.position.y, x1 = sqX(to), z1 = sqZ(to);
        const dist = Math.hypot(x1 - x0, z1 - z0);
        const height = knight || from !== move.from ? 1.15 : 0.22 + dist * 0.06;
        next.set(to, mover);
        mover.userData.square = to;
        const promoted = board[to] !== mover.userData.v;
        this.tween((230 + Math.min(dist, 6) * 38) * motion, (k) => {
          const e = ease(k);
          mover.position.set(x0 + (x1 - x0) * e, y0 * (1 - e) + Math.sin(Math.PI * e) * height, z0 + (z1 - z0) * e);
        }, () => {
          this.place(mover, to);
          if (promoted && this.pieces.get(to) === mover) {
            const g = this.makePiece(board[to]); this.place(g, to);
            this.pieceRoot.remove(mover); this.pieceRoot.add(g); this.pieces.set(to, g);
            this.burst(to, '#e9e6da', 22);
          }
          const inner = mover.userData.inner;
          this.tween(170, (k) => { const s = Math.sin(Math.PI * k) * 0.05; inner.scale.set(1 + s, 1 - s * 1.4, 1 + s); });
        });
      }
      for (const g of old.values()) this.pieceRoot.remove(g);
      this.pieces = next;
    }

    capture(group, delay) {
      const x = group.position.x, z = group.position.z;
      const dir = x >= 0 ? 1 : -1;
      this.tween(420, (k) => {
        const e = easeOut(k);
        group.position.set(x + dir * e * 0.7, Math.sin(Math.PI * e) * 0.9 - e * 0.2, z);
        group.rotation.z = -dir * e * 1.3;
        group.scale.setScalar(1 - e * 0.95);
      }, () => this.pieceRoot.remove(group), delay);
      this.tween(1, () => {}, () => this.burst((Math.round(x + 3.5)) + 8 * Math.round(3.5 - z), '#e9e6da', 12), delay);
    }

    burst(sq, color, n) {
      const mat = new THREE.MeshBasicMaterial({ color, transparent: true, toneMapped: false });
      const geo = new THREE.OctahedronGeometry(0.045);
      const parts = [];
      for (let i = 0; i < n; i++) {
        const m = new THREE.Mesh(geo, mat);
        const a = Math.random() * Math.PI * 2, sp = 0.3 + Math.random() * 0.7;
        parts.push({ m, vx: Math.cos(a) * sp, vz: Math.sin(a) * sp, vy: 0.8 + Math.random() * 1.5 });
        this.layers.fx.add(m);
      }
      this.tween(800, (k) => {
        for (const p of parts) {
          p.m.position.set(sqX(sq) + p.vx * k, 0.3 + p.vy * k - 2.4 * k * k, sqZ(sq) + p.vz * k);
          p.m.rotation.x = k * 8; p.m.rotation.y = k * 6;
          p.m.scale.setScalar(1 - k);
        }
        mat.opacity = 1 - k * k;
      }, () => { parts.forEach((p) => this.layers.fx.remove(p.m)); mat.dispose(); geo.dispose(); });
    }

    topple(sq) {
      const g = this.pieces.get(sq);
      if (!g) return;
      this.tween(900, (k) => {
        const e = k < 0.75 ? Math.pow(k / 0.75, 2) : 1 - Math.sin(Math.PI * (k - 0.75) / 0.25) * 0.05;
        g.userData.inner.rotation.z = e * 1.42;
        g.userData.inner.position.y = e * 0.16;
      }, null, 350);
    }

    flat(tex, color, opacity, size, sq, y) {
      const m = new THREE.Mesh(new THREE.PlaneGeometry(size, size), new THREE.MeshBasicMaterial({ map: tex, color, transparent: true, opacity, depthWrite: false, toneMapped: false }));
      m.rotation.x = -Math.PI / 2;
      m.position.set(sqX(sq), y, sqZ(sq));
      return m;
    }

    clear(group) {
      while (group.children.length) {
        const c = group.children.pop();
        c.traverse((o) => { if (o.material && !Object.values(this.mat).includes(o.material)) o.material.dispose(); });
      }
    }

    setLast(move) {
      this.clear(this.layers.last);
      if (!move) return;
      this.layers.last.add(this.flat(this.textures.square, '#d9cf6a', 0.4, 1, move.from, 0.01));
      this.layers.last.add(this.flat(this.textures.square, '#d9cf6a', 0.62, 1, move.to, 0.011));
    }

    setSelection(sq, legal, check) {
      this.clear(this.layers.hi);
      this.clear(this.layers.legal);
      this.pulse = [];
      for (const [s, g] of this.pieces) {
        const want = s === sq ? 0.28 : 0;
        if (Math.abs((g.userData.lift || 0) - want) > 0.01) {
          const from = g.position.y;
          g.userData.lift = want;
          this.tween(150, (k) => { g.position.y = from + (want - from) * easeOut(k); });
        }
      }
      if (check >= 0) {
        const m = this.flat(this.textures.glow, '#e0473a', 0.95, 1.7, check, 0.016);
        this.layers.hi.add(m);
        this.pulse.push((t) => { m.material.opacity = 0.65 + Math.sin(t * 5) * 0.3; });
      }
      if (sq >= 0) {
        this.layers.hi.add(this.flat(this.textures.square, '#f1ea9a', 0.95, 1, sq, 0.018));
        legal.forEach((l, i) => {
          let m;
          if (l.capture) {
            m = new THREE.Mesh(new THREE.RingGeometry(0.4, 0.49, 40), new THREE.MeshBasicMaterial({ color: '#f4f1d0', transparent: true, opacity: 0.95, depthWrite: false, toneMapped: false }));
          } else {
            m = new THREE.Mesh(new THREE.CircleGeometry(0.15, 28), new THREE.MeshBasicMaterial({ color: '#f4f1d0', transparent: true, opacity: 0.85, depthWrite: false, toneMapped: false }));
          }
          m.rotation.x = -Math.PI / 2;
          m.position.set(sqX(l.square), 0.022, sqZ(l.square));
          m.scale.setScalar(0.01);
          this.layers.legal.add(m);
          this.tween(220, (k) => m.scale.setScalar(Math.max(0.01, back(k))), null, i * 8);
        });
      }
    }

    setMarks(marks, arrows) {
      this.clear(this.layers.marks);
      this.clear(this.layers.arrows);
      this.markPulse = [];
      for (const mk of marks) {
        const m = this.flat(this.textures.square, KIND[mk.kind], 0.9, 1, mk.square, 0.02);
        this.layers.marks.add(m);
        this.markPulse.push((t) => { m.material.opacity = 0.68 + Math.sin(t * 4) * 0.22; });
      }
      arrows.forEach((a, i) => this.arrow(a, i));
    }

    arrow({ from, to, kind }, i) {
      const a = new THREE.Vector3(sqX(from), 0.12, sqZ(from)), b = new THREE.Vector3(sqX(to), 0.12, sqZ(to));
      const dist = a.distanceTo(b);
      const mid = a.clone().add(b).multiplyScalar(0.5); mid.y = 1.9 + dist * 0.24;
      const curve = new THREE.QuadraticBezierCurve3(a, mid, b);
      const mat = new THREE.MeshBasicMaterial({ color: KIND[kind], transparent: true, opacity: 0.9, depthTest: false, toneMapped: false });
      const end = 1 - Math.min(0.2, 0.34 / dist);
      const path = new THREE.CatmullRomCurve3(Array.from({ length: 24 }, (_, k) => curve.getPoint((k / 23) * end)));
      const tube = new THREE.Mesh(new THREE.TubeGeometry(path, 48, 0.052, 10), mat);
      const total = tube.geometry.index.count;
      tube.geometry.setDrawRange(0, 0);
      const head = new THREE.Mesh(new THREE.ConeGeometry(0.17, 0.36, 24), mat);
      head.position.copy(curve.getPoint(end + (1 - end) * 0.4));
      head.quaternion.setFromUnitVectors(new THREE.Vector3(0, 1, 0), curve.getTangent(end + (1 - end) * 0.4).normalize());
      head.visible = false;
      tube.renderOrder = head.renderOrder = 8;
      this.layers.arrows.add(tube, head);
      this.tween(360, (k) => tube.geometry.setDrawRange(0, Math.floor((total * easeOut(k)) / 3) * 3), () => { head.visible = true; }, i * 90);
    }

    setGhost(move) {
      this.clear(this.layers.ghost);
      if (this.hover) {
        const g = this.pieces.get(this.hover.from);
        if (g && !move) { this.place(g, this.hover.from); }
        this.hover = null;
      }
      if (!move) return;
      const g = this.pieces.get(move.from);
      if (!g) return;
      this.hover = move;
      const ghost = this.makePiece(g.userData.v, true);
      this.place(ghost, move.from);
      this.layers.ghost.add(ghost);
      const x0 = g.position.x, z0 = g.position.z, y0 = g.position.y;
      const x1 = sqX(move.to), z1 = sqZ(move.to);
      const lift = this.pieces.has(move.to) ? 1.15 : 0.34;
      this.tween(300, (k) => { const e = ease(k); g.position.set(x0 + (x1 - x0) * e, y0 + (lift - y0) * e + Math.sin(Math.PI * e) * 0.4, z0 + (z1 - z0) * e); });
    }

    setBadge(sq, cls) {
      const key = sq == null ? '' : sq + cls.color + cls.glyph;
      if (key === this.badgeKey) return;
      this.badgeKey = key;
      this.clear(this.layers.badge);
      if (sq == null) return;
      const s = new THREE.Sprite(new THREE.SpriteMaterial({ map: badgeTexture(cls.color, cls.glyph), depthTest: false, toneMapped: false }));
      const g = this.pieces.get(sq);
      const h = g ? [0, 0.95, 1.3, 1.35, 1.1, 1.5, 1.75][Math.abs(g.userData.v)] : 0.9;
      s.position.set(sqX(sq) + 0.34, h, sqZ(sq));
      s.scale.setScalar(0.01);
      s.renderOrder = 10;
      this.layers.badge.add(s);
      this.tween(420, (k) => s.scale.setScalar(Math.max(0.01, back(k) * 0.66)), null, 120);
    }

    // ---- Camera -----------------------------------------------------------------------------------------------------

    setPreset(name) {
      const p = PRESETS[name];
      this.goal = { az: p.az + (this.flipped ? Math.PI : 0), el: p.el, zoom: p.zoom };
      // Turn the short way round.
      while (this.goal.az - this.view.az > Math.PI) this.view.az += Math.PI * 2;
      while (this.view.az - this.goal.az > Math.PI) this.view.az -= Math.PI * 2;
    }
    setFlipped(f, preset) {
      const changed = f !== this.flipped;
      this.flipped = f;
      if (changed) this.paintCoords();
      this.setPreset(preset || 'player');
    }
    setSafeArea(safe) { if (!this.safeGoal) this.safe = { ...safe }; this.safeGoal = safe; }
    orbit(daz, del) {
      this.goal.az += daz;
      this.goal.el = Math.min(1.555, Math.max(0.3, this.goal.el + del));
    }
    zoomBy(f) { this.goal.zoom = Math.min(1.9, Math.max(0.75, this.goal.zoom * f)); }

    resize() {
      const w = Math.max(1, this.host.clientWidth), h = Math.max(1, this.host.clientHeight);
      this.w = w; this.h = h;
      this.renderer.setSize(w, h, false);
      this.renderer.domElement.style.width = w + 'px';
      this.renderer.domElement.style.height = h + 'px';
    }

    // Fits the board into the part of the screen the interface leaves free.
    frameCamera() {
      const { az, zoom } = this.view;
      let { el } = this.view;
      const s = this.safe;
      const fw = Math.max(80, this.w - s.left - s.right), fh = Math.max(80, this.h - s.top - s.bottom);
      const tall = Math.min(1, Math.max(0, (fh / fw - 0.72) / 0.4));
      if (el > 0.7 && el < 1.4) el += 0.13 * tall;
      const cam = this.camera;
      cam.aspect = this.w / this.h;
      cam.fov = 30 - 8 * tall;
      const dir = new THREE.Vector3(Math.sin(az) * Math.cos(el), Math.sin(el), Math.cos(az) * Math.cos(el));
      const fwd = dir.clone().negate();
      const right = new THREE.Vector3(Math.cos(az), 0, -Math.sin(az));
      const up = new THREE.Vector3().crossVectors(right, fwd);
      const tanY = Math.tan((cam.fov * Math.PI) / 360);
      const tanX = tanY * cam.aspect;
      const kx = (fw / this.w) * tanX, ky = (fh / this.h) * tanY;
      const flatness = Math.min(1, Math.max(0, (el - 0.4) / 1.1));
      let need = 0, lo = Infinity, hi = -Infinity;
      const pts = [];
      const edge = 4.5 - 0.22 * tall;
      for (const x of [-edge, edge]) for (const z of [-edge, edge]) pts.push(new THREE.Vector3(x, -0.2, z));
      for (const x of [-3.5, 3.5]) for (const z of [-3.5, 3.5]) pts.push(new THREE.Vector3(x, 1.55 - flatness * 0.7, z));
      for (const p of pts) { const v = p.dot(up); lo = Math.min(lo, v); hi = Math.max(hi, v); }
      const centre = (lo + hi) / 2;
      const target = up.clone().multiplyScalar(centre);
      for (const p of pts) {
        const d = p.clone().sub(target);
        need = Math.max(need, Math.abs(d.dot(right)) / kx - d.dot(fwd), Math.abs(d.dot(up)) / ky - d.dot(fwd));
      }
      this.distance = need / zoom;
      cam.position.copy(target).addScaledVector(dir, this.distance);
      cam.up.copy(up);
      cam.lookAt(target);
      const cx = s.left + fw / 2, cy = s.top + fh / 2;
      cam.setViewOffset(this.w, this.h, this.w / 2 - cx, this.h / 2 - cy, this.w, this.h);
      cam.updateProjectionMatrix();
    }

    project(sq, y = 0.9) {
      const v = new THREE.Vector3(sqX(sq), y, sqZ(sq)).project(this.camera);
      return { x: ((v.x + 1) / 2) * this.w, y: ((1 - v.y) / 2) * this.h };
    }

    ray(e) {
      const r = this.renderer.domElement.getBoundingClientRect();
      const nd = new THREE.Vector2(((e.clientX - r.left) / r.width) * 2 - 1, -((e.clientY - r.top) / r.height) * 2 + 1);
      const rc = new THREE.Raycaster();
      rc.setFromCamera(nd, this.camera);
      return rc;
    }
    planeSquare(rc, y = 0) {
      const hit = new THREE.Vector3();
      if (!rc.ray.intersectPlane(new THREE.Plane(new THREE.Vector3(0, 1, 0), -y), hit)) return -1;
      const f = Math.floor(hit.x + 4), r = Math.floor(4 - hit.z);
      return f >= 0 && f < 8 && r >= 0 && r < 8 ? f + 8 * r : -1;
    }
    // The square meant by a tap: a legal destination wins over a tall piece standing in front of it, and so does a
    // movable piece behind it when only the crown of the front piece overlaps the tapped square.
    pick(e) {
      const rc = this.ray(e);
      const plane = this.planeSquare(rc);
      if (plane >= 0 && this.events.isTarget(plane)) return plane;
      const hits = rc.intersectObjects(this.pieceRoot.children, true).filter((h) => h.object.geometry.type !== 'PlaneGeometry');
      if (hits.length) {
        let o = hits[0].object;
        while (o.parent !== this.pieceRoot) o = o.parent;
        const sq = o.userData.square;
        if (sq !== plane && plane >= 0 && this.pieces.has(plane) && this.events.canDrag(plane)) {
          const top = new THREE.Box3().setFromObject(o).max.y;
          if (hits[0].point.y > top * 0.6) return plane;
        }
        return sq;
      }
      return plane;
    }

    bindPointer() {
      const el = this.renderer.domElement;
      const pointers = new Map();
      let mode = null, start = null, drag = null, pinch = null;
      el.addEventListener('pointerdown', (e) => {
        el.setPointerCapture(e.pointerId);
        pointers.set(e.pointerId, { x: e.clientX, y: e.clientY });
        if (pointers.size === 2) {
          const [a, b] = [...pointers.values()];
          pinch = { d: Math.hypot(a.x - b.x, a.y - b.y), a: Math.atan2(b.y - a.y, b.x - a.x) };
          if (drag) { this.place(drag.group, drag.from); drag = null; }
          mode = 'pinch';
          return;
        }
        const sq = this.pick(e);
        start = { x: e.clientX, y: e.clientY, sq, lx: e.clientX, ly: e.clientY };
        mode = 'tap';
      });
      el.addEventListener('pointermove', (e) => {
        if (!pointers.has(e.pointerId)) return;
        pointers.set(e.pointerId, { x: e.clientX, y: e.clientY });
        if (mode === 'pinch' && pointers.size === 2) {
          const [a, b] = [...pointers.values()];
          const d = Math.hypot(a.x - b.x, a.y - b.y), ang = Math.atan2(b.y - a.y, b.x - a.x);
          this.zoomBy(d / pinch.d);
          let da = ang - pinch.a;
          if (da > Math.PI) da -= Math.PI * 2; else if (da < -Math.PI) da += Math.PI * 2;
          this.orbit(da, 0);
          pinch = { d, a: ang };
          this.events.viewChanged();
          return;
        }
        if (!start) return;
        const moved = Math.hypot(e.clientX - start.x, e.clientY - start.y);
        if (mode === 'tap' && moved > 9) {
          if (start.sq >= 0 && this.events.canDrag(start.sq)) {
            mode = 'drag';
            this.events.dragStart(start.sq);
            drag = { group: this.pieces.get(start.sq), from: start.sq };
          } else mode = 'orbit';
        }
        if (mode === 'orbit') {
          this.orbit(-(e.clientX - start.lx) * 0.008, (e.clientY - start.ly) * 0.006);
          this.events.viewChanged();
        } else if (mode === 'drag' && drag && drag.group) {
          const rc = this.ray(e), hit = new THREE.Vector3();
          if (rc.ray.intersectPlane(new THREE.Plane(new THREE.Vector3(0, 1, 0), -0.5), hit)) {
            drag.group.position.set(Math.max(-4, Math.min(4, hit.x)), 0.5, Math.max(-4, Math.min(4, hit.z)));
          }
        }
        start.lx = e.clientX; start.ly = e.clientY;
      });
      const up = (e) => {
        if (!pointers.has(e.pointerId)) return;
        pointers.delete(e.pointerId);
        if (mode === 'pinch') { if (!pointers.size) mode = null; return; }
        if (mode === 'tap' && start && e.type === 'pointerup') this.events.tap(start.sq);
        if (mode === 'drag' && drag && drag.group) {
          const to = e.type === 'pointerup' ? this.planeSquare(this.ray(e), 0.5) : -1;
          const { group, from } = drag;
          if (to >= 0 && this.events.isTarget(to)) {
            this.events.drop(from, to);
          } else {
            const x = group.position.x, y = group.position.y, z = group.position.z;
            this.tween(180, (k) => group.position.set(x + (sqX(from) - x) * ease(k), y + (0.28 - y) * ease(k), z + (sqZ(from) - z) * ease(k)));
          }
          drag = null;
        }
        mode = null; start = null;
      };
      el.addEventListener('pointerup', up);
      el.addEventListener('pointercancel', up);
      el.addEventListener('wheel', (e) => { e.preventDefault(); this.zoomBy(e.deltaY < 0 ? 1.08 : 0.93); }, { passive: false });
    }

    frame(now) {
      const dt = Math.min(50, now - this.last);
      this.last = now;
      this.clock += dt / 1000;
      if (document.hidden) return;
      const k = 1 - Math.pow(0.0035, dt / 1000);
      this.view.az += (this.goal.az - this.view.az) * k;
      this.view.el += (this.goal.el - this.view.el) * k;
      this.view.zoom += (this.goal.zoom - this.view.zoom) * k;
      const list = this.tweens;
      this.tweens = [];
      for (const t of list) {
        t.t += dt;
        if (t.t < 0) { this.tweens.push(t); continue; }
        const p = Math.min(1, t.t / t.ms);
        t.fn(p);
        if (p < 1) this.tweens.push(t); else if (t.done) t.done();
      }
      for (const f of this.pulse) f(this.clock);
      for (const f of this.markPulse || []) f(this.clock);
      if (this.safeGoal) for (const key of ['top', 'bottom', 'left', 'right']) this.safe[key] += (this.safeGoal[key] - this.safe[key]) * k;
      this.frameCamera();
      this.renderer.render(this.scene, this.camera);
      if (this.events.afterFrame) this.events.afterFrame();
    }
  }

  Stage3D.THEMES = THEMES;
  Stage3D.PIECE_SETS = PIECE_SETS;
  root.Stage3D = Stage3D;
})(window);
