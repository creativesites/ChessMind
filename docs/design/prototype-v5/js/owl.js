// ChessMind prototype v5: the coach. A procedurally modelled owl with expressions, blinks, gaze and speech. Each
// personality is a `look`: feather colours, eyes, eyewear and a lean in its expressions.
/* global THREE */
(function (root) {
  'use strict';
  if (!root.THREE) return;

  const MOODS = {
    calm: { top: 0.16, bot: 0.04, browY: 0, browT: 0, tilt: 0, pitch: 0, pupil: 1, tuft: 0, wing: 0, gx: 0, gy: 0 },
    happy: { top: 0.1, bot: 0.42, browY: 0.05, browT: -0.08, tilt: 0.08, pitch: -0.04, pupil: 1.08, tuft: 0.2, wing: 0.18, gx: 0, gy: 0 },
    proud: { top: 0.34, bot: 0.3, browY: 0.04, browT: -0.04, tilt: -0.05, pitch: -0.14, pupil: 1, tuft: 0.3, wing: 0.32, gx: 0, gy: 0 },
    excited: { top: 0, bot: 0.06, browY: 0.13, browT: -0.14, tilt: 0, pitch: -0.08, pupil: 1.2, tuft: 1, wing: 1, gx: 0, gy: 0 },
    thinking: { top: 0.26, bot: 0.14, browY: 0.02, browT: 0.05, tilt: 0.2, pitch: -0.05, pupil: 0.95, tuft: 0.1, wing: 0, gx: 0.6, gy: 0.55, skew: 0.11 },
    concerned: { top: 0.3, bot: 0.05, browY: 0.02, browT: 0.3, tilt: -0.13, pitch: 0.12, pupil: 0.92, tuft: -0.4, wing: 0, gx: 0, gy: -0.25 },
    surprised: { top: 0, bot: 0, browY: 0.19, browT: -0.02, tilt: 0.04, pitch: -0.1, pupil: 0.72, tuft: 0.9, wing: 0.45, gx: 0, gy: 0 }
  };

  class Owl {
    constructor(look) {
      const renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true });
      renderer.setPixelRatio(Math.min(2, root.devicePixelRatio || 1));
      renderer.outputEncoding = THREE.sRGBEncoding;
      renderer.toneMapping = THREE.ACESFilmicToneMapping;
      renderer.toneMappingExposure = 1.05;
      this.renderer = renderer;
      this.el = renderer.domElement;
      this.el.className = 'owl-canvas';
      this.el.setAttribute('role', 'img');
      this.el.setAttribute('aria-label', 'Your coach, an owl');
      this.scene = new THREE.Scene();
      this.camera = new THREE.PerspectiveCamera(24, 1, 0.1, 60);
      this.camera.position.set(0, 0.85, 10);
      this.camera.lookAt(0, 0.45, 0);
      this.scene.add(new THREE.HemisphereLight(0xdfeaff, 0x18120c, 0.62));
      const key = new THREE.DirectionalLight(0xffedd2, 1.25); key.position.set(-3, 4, 5); this.scene.add(key);
      const rim = new THREE.DirectionalLight(0xdde6ff, 0.8); rim.position.set(4, 2.5, -3.5); this.scene.add(rim);
      const rim2 = new THREE.DirectionalLight(0x9bb8ff, 0.4); rim2.position.set(-4, 0, -3); this.scene.add(rim2);
      this.look = look;
      this.build();
      this.mood = 'calm';
      this.cur = { ...MOODS.calm, skew: 0 };
      this.talkUntil = 0;
      this.blinkAt = 1.5;
      this.gaze = { x: 0, y: 0 };
      this.t = 0;
      this.last = performance.now();
      this.reduced = root.matchMedia && root.matchMedia('(prefers-reduced-motion: reduce)').matches;
      addEventListener('pointermove', (e) => {
        const r = this.el.getBoundingClientRect();
        if (!r.width) return;
        this.gaze.x = Math.max(-1, Math.min(1, (e.clientX - r.left - r.width / 2) / 260));
        this.gaze.y = Math.max(-1, Math.min(1, -(e.clientY - r.top - r.height / 2) / 260));
      }, { passive: true });
      const loop = (now) => { requestAnimationFrame(loop); this.frame(now); };
      requestAnimationFrame(loop);
    }

    mount(host) {
      if (this.el.parentNode !== host) host.appendChild(this.el);
      this.host = host;
      this.w = 0;
    }

    // Rebuilds the model for another coach.
    setLook(look) {
      if (look === this.look) return;
      this.look = look;
      this.scene.remove(this.model);
      this.model.traverse((o) => { if (o.geometry) o.geometry.dispose(); if (o.material) o.material.dispose(); });
      this.build();
    }

    // A still head-and-shoulders picture of a coach, for the picker.
    portrait(look, size = 160) {
      const keep = this.look, kept = { ...this.cur };
      this.setLook(look);
      this.pose(MOODS.calm);
      this.renderer.setSize(size, size, false);
      this.camera.aspect = 1;
      this.camera.position.set(0, 1.0, 7.4);
      this.camera.lookAt(0, 0.85, 0);
      this.camera.updateProjectionMatrix();
      this.renderer.render(this.scene, this.camera);
      const url = this.el.toDataURL('image/png');
      this.camera.position.set(0, 0.85, 10);
      this.camera.lookAt(0, 0.45, 0);
      this.setLook(keep);
      this.cur = kept;
      this.w = 0; // the next frame restores the live size
      return url;
    }

    // Puts lids, brows and head in a mood at once, with eyes open.
    pose(mood) {
      const bias = this.look.bias, cur = { ...mood, skew: mood.skew || 0 };
      for (const k of Object.keys(bias)) cur[k] = (cur[k] || 0) + bias[k];
      this.rig.position.y = 0;
      this.head.rotation.set(0, 0, 0);
      this.eyes.forEach((e, i) => {
        e.ball.position.set(0, 0, 0);
        e.pupil.scale.set(cur.pupil, cur.pupil, 0.34);
        e.upper.pivot.rotation.x = -1.35 + Math.min(1, cur.top) * 2.45;
        e.lower.pivot.rotation.x = 1.45 - Math.min(0.7, cur.bot) * 1.7;
        e.upper.pivot.rotation.z = -(i ? 1 : -1) * cur.browT * 0.9;
      });
      for (const b of this.brows) { b.g.position.y = 0.9 + cur.browY + (b.side > 0 ? cur.skew : -cur.skew * 0.3); b.g.rotation.z = -b.side * cur.browT; }
      for (const tf of this.tufts) tf.g.rotation.z = -tf.side * 0.42;
      for (const wg of this.wings) wg.pivot.rotation.set(0, 0, 0);
      this.jaw.rotation.x = 0;
    }

    build() {
      const look = this.look;
      const col = (c) => new THREE.Color(c).convertSRGBToLinear();
      const soft = (c, extra) => new THREE.MeshStandardMaterial({ color: col(c), roughness: 0.78, ...extra });
      const glossy = (c, extra) => new THREE.MeshPhysicalMaterial({ color: col(c), roughness: 0.18, clearcoat: 1, clearcoatRoughness: 0.05, ...extra });
      const wire = new THREE.MeshStandardMaterial({ color: col('#b9bcc2'), roughness: 0.28, metalness: 0.85, emissive: col('#1c1d20') });
      const graphite = new THREE.MeshStandardMaterial({ color: col('#6c6e75'), roughness: 0.36, metalness: 0.8 });
      const M = {
        plume: soft(look.plume), plumeDark: soft(look.plumeDark), cream: soft(look.cream), creamShade: soft(look.creamShade),
        beak: new THREE.MeshPhysicalMaterial({ color: col('#e2a94a'), roughness: 0.32, clearcoat: 1 }),
        white: glossy('#fbf4e4'), iris: glossy(look.iris, { emissive: col(look.iris).multiplyScalar(0.12) }), irisRim: glossy(new THREE.Color(look.iris).multiplyScalar(0.62).getStyle()), pupil: glossy('#0b0806'),
        spark: new THREE.MeshBasicMaterial({ color: 0xffffff }), wire,
        lid: soft(look.creamShade)
      };
      const sphere = (r, mat, sx = 1, sy = 1, sz = 1, x = 0, y = 0, z = 0, parent) => {
        const m = new THREE.Mesh(new THREE.SphereGeometry(r, 40, 30), mat);
        m.scale.set(sx, sy, sz); m.position.set(x, y, z);
        parent.add(m);
        return m;
      };

      this.model = new THREE.Group();
      this.scene.add(this.model);
      this.rig = new THREE.Group();
      this.model.add(this.rig);
      const body = (this.body = new THREE.Group());
      this.rig.add(body);
      sphere(1, M.plume, 0.93, 0.98, 0.8, 0, -0.42, 0, body);
      sphere(0.8, M.cream, 0.82, 0.95, 0.6, 0, -0.48, 0.38, body);

      // Feathers: small leaves laid over the surface, tips pointing down.
      const leaf = new THREE.SphereGeometry(1, 10, 8);
      leaf.scale(0.085, 0.14, 0.028);
      const feathers = (parent, centre, radii, count, colours, accept, size) => {
        const mesh = new THREE.InstancedMesh(leaf, soft('#ffffff'), count);
        const o = new THREE.Object3D();
        let n = 0;
        const golden = Math.PI * (3 - Math.sqrt(5));
        const total = Math.round(count * 2.6);
        for (let i = 0; i < total && n < count; i++) {
          const y = 1 - (2 * (i + 0.5)) / total, r = Math.sqrt(1 - y * y), a = golden * i;
          const u = new THREE.Vector3(Math.cos(a) * r, y, Math.sin(a) * r);
          if (!accept(u)) continue;
          const p = new THREE.Vector3(centre.x + u.x * radii.x, centre.y + u.y * radii.y, centre.z + u.z * radii.z);
          const nrm = new THREE.Vector3(u.x / radii.x, u.y / radii.y, u.z / radii.z).normalize();
          const down = new THREE.Vector3(0, -1, 0).addScaledVector(nrm, nrm.y).normalize();
          const up = down.clone().negate();
          const x = new THREE.Vector3().crossVectors(up, nrm).normalize();
          o.quaternion.setFromRotationMatrix(new THREE.Matrix4().makeBasis(x, up, new THREE.Vector3().crossVectors(x, up)));
          o.rotateX(-0.2);
          o.position.copy(p).addScaledVector(nrm, 0.012);
          o.scale.setScalar(size * (0.85 + ((i * 37) % 10) / 32));
          o.updateMatrix();
          mesh.setMatrixAt(n, o.matrix);
          mesh.setColorAt(n, col(colours[(i * 7) % colours.length]));
          n++;
        }
        mesh.count = n;
        parent.add(mesh);
      };
      feathers(body, new THREE.Vector3(0, -0.42, 0), new THREE.Vector3(0.93, 0.98, 0.8), 420, look.flecks, (u) => u.z < 0.55 || Math.abs(u.x) > 0.66, 1.15);
      feathers(body, new THREE.Vector3(0, -0.48, 0.38), new THREE.Vector3(0.66, 0.76, 0.48), 120, [look.cream, look.creamShade, look.cream, look.creamShade], (u) => u.z > 0.35, 0.82);

      const head = (this.head = new THREE.Group());
      head.position.set(0, 0.66, 0);
      this.rig.add(head);
      const hc = new THREE.Vector3(0, 0.46, 0), hr = new THREE.Vector3(1.12, 0.94, 0.92);
      sphere(1, M.plume, hr.x, hr.y, hr.z, hc.x, hc.y, hc.z, head);
      const inFace = (u) => u.z > 0.42 && u.y < 0.62 && u.y > -0.72 && Math.abs(u.x) < 0.83;
      feathers(head, hc, hr, 520, look.flecks, (u) => !inFace(u), 1.0);

      // The face: two cream discs edged in gold-brown, meeting over the beak.
      this.eyes = [];
      this.brows = [];
      for (const side of [-1, 1]) {
        const disc = sphere(0.55, M.cream, 1, 1.04, 0.34, side * 0.43, 0.42, 0.72, head);
        disc.rotation.y = side * 0.34;
        const rimGeo = new THREE.TorusGeometry(0.55, 0.045, 12, 64);
        const rim = new THREE.Mesh(rimGeo, M.creamShade);
        rim.position.set(side * 0.445, 0.42, 0.755); rim.rotation.y = side * 0.34; rim.scale.set(1, 1.04, 1);
        head.add(rim);

        const eye = new THREE.Group();
        eye.position.set(side * 0.4, 0.45, 0.82);
        eye.rotation.y = side * 0.14;
        head.add(eye);
        sphere(0.3, M.white, 1, 1, 0.55, 0, 0, 0, eye);
        const ball = new THREE.Group();
        eye.add(ball);
        sphere(0.215, M.irisRim, 1, 1, 0.34, 0, 0, 0.115, ball);
        sphere(0.19, M.iris, 1, 1, 0.34, 0, 0, 0.128, ball);
        const pupil = sphere(0.115, M.pupil, 1, 1, 0.34, 0, 0, 0.165, ball);
        sphere(0.042, M.spark, 1, 1, 0.4, -0.06, 0.07, 0.215, ball);
        sphere(0.019, M.spark, 1, 1, 0.4, 0.06, -0.055, 0.21, ball);
        // Lids: two shallow domes that slide over the eye.
        const lid = (top) => {
          const geo = new THREE.SphereGeometry(0.325, 36, 18, 0, Math.PI * 2, 0, Math.PI / 2);
          const m = new THREE.Mesh(geo, M.lid);
          if (!top) m.rotation.x = Math.PI;
          const pivot = new THREE.Group();
          pivot.add(m);
          pivot.scale.z = 0.8;
          eye.add(pivot);
          return { pivot, m, top };
        };
        this.eyes.push({ eye, ball, pupil, upper: lid(true), lower: lid(false) });

        const brow = new THREE.Group();
        brow.position.set(side * 0.42, 0.9, 0.86);
        const b1 = sphere(0.3, M.plumeDark, 1.35, 0.3, 0.42, side * 0.04, 0, 0, brow);
        b1.rotation.z = side * 0.1;
        const tip = new THREE.Mesh(new THREE.ConeGeometry(0.085, 0.42, 16), M.plumeDark);
        tip.position.set(side * 0.46, 0.08, -0.02); tip.rotation.z = -side * 1.15;
        brow.add(tip);
        head.add(brow);
        this.brows.push({ g: brow, side });
      }

      // Ear tufts.
      this.tufts = [-1, 1].map((side) => {
        const g = new THREE.Group();
        g.position.set(side * 0.66, 1.12, 0.1);
        [[0, 0.56, 0], [0.12, 0.42, -0.1], [-0.1, 0.36, 0.06]].forEach(([dx, h, dz], i) => {
          const c = new THREE.Mesh(new THREE.ConeGeometry(0.13 - i * 0.02, h, 18), i ? M.plume : M.plumeDark);
          c.position.set(side * dx, h / 2 - 0.05, dz);
          c.rotation.z = -side * (0.18 + i * 0.22);
          g.add(c);
        });
        g.rotation.z = -side * 0.42;
        head.add(g);
        return { g, side };
      });

      // Beak.
      const upper = new THREE.Mesh(new THREE.ConeGeometry(0.15, 0.36, 24), M.beak);
      upper.position.set(0, 0.17, 1.02); upper.rotation.x = Math.PI - 0.42; upper.scale.z = 0.85;
      head.add(upper);
      const jaw = (this.jaw = new THREE.Group());
      jaw.position.set(0, 0.12, 0.92);
      const lower = new THREE.Mesh(new THREE.ConeGeometry(0.095, 0.2, 20), M.beak);
      lower.position.set(0, -0.08, 0.04); lower.rotation.x = Math.PI - 0.25;
      jaw.add(lower);
      head.add(jaw);

      // Eyewear: round or square spectacles, a monocle on a chain, or none.
      if (look.glasses !== 'none') {
        const spec = new THREE.Group();
        const tube = (points, r = 0.014) => new THREE.Mesh(new THREE.TubeGeometry(new THREE.CatmullRomCurve3(points.map((p) => new THREE.Vector3(...p))), 24, r, 8), M.wire);
        const square = look.glasses === 'square';
        for (const side of look.glasses === 'monocle' ? [1] : [-1, 1]) {
          const r = new THREE.Mesh(new THREE.TorusGeometry(square ? 0.4 : 0.35, square ? 0.024 : 0.017, 10, square ? 4 : 72), M.wire);
          r.position.set(side * 0.415, 0.415, 1.1); r.rotation.y = side * 0.16;
          if (square) { r.rotation.z = Math.PI / 4; r.scale.set(1.04, 0.84, 1); }
          spec.add(r);
          if (look.glasses !== 'monocle') spec.add(tube([[side * 0.75, 0.46, 1.05], [side * 1.02, 0.52, 0.66], [side * 1.13, 0.5, 0.2]]));
        }
        if (look.glasses === 'monocle') spec.add(tube([[0.66, 0.16, 1.1], [0.9, -0.3, 0.95], [0.72, -0.62, 0.8]], 0.009));
        else spec.add(tube([[-0.09, 0.47, 1.12], [0, 0.53, 1.19], [0.09, 0.47, 1.12]], 0.015));
        head.add(spec);
      }

      if (look.bow) {
        const cloth = soft(look.bow);
        const tie = new THREE.Group();
        for (const side of [-1, 1]) {
          const wing = new THREE.Mesh(new THREE.ConeGeometry(0.2, 0.42, 24), cloth);
          wing.rotation.z = side * Math.PI / 2; wing.position.x = side * 0.23; wing.scale.z = 0.55;
          tie.add(wing);
        }
        sphere(0.09, cloth, 1, 1.15, 0.8, 0, 0, 0.02, tie);
        tie.position.set(0, 0.27, 0.95);
        this.rig.add(tie);
      }

      // Wings.
      this.wings = [-1, 1].map((side) => {
        const pivot = new THREE.Group();
        pivot.position.set(side * 0.78, 0.12, 0.05);
        const colours = [M.plumeDark, M.plume, M.plumeDark, M.plume, M.plumeDark];
        colours.forEach((mat, i) => {
          const f = new THREE.Mesh(new THREE.SphereGeometry(1, 24, 18), mat);
          f.scale.set(0.16 - i * 0.008, 0.62 - i * 0.055, 0.1);
          f.position.set(side * (0.1 + i * 0.035), -0.55 + i * 0.05, 0.3 - i * 0.14);
          f.rotation.z = side * (0.16 + i * 0.05);
          pivot.add(f);
        });
        sphere(0.3, M.plume, 0.8, 1.15, 0.8, side * 0.04, -0.14, 0.02, pivot);
        this.rig.add(pivot);
        return { pivot, side };
      });

      // A graphite perch and feet.
      const perch = new THREE.Mesh(new THREE.CylinderGeometry(0.08, 0.08, 3.0, 24), graphite);
      perch.rotation.z = Math.PI / 2; perch.position.set(0, -1.5, 0.32);
      this.model.add(perch);
      for (const side of [-1, 1]) for (let i = -1; i <= 1; i++) {
        const toe = new THREE.Mesh(new THREE.TorusGeometry(0.11, 0.045, 10, 24, Math.PI * 1.25), M.beak);
        toe.position.set(side * 0.36 + i * 0.11, -1.47, 0.34);
        toe.rotation.y = Math.PI / 2;
        this.rig.add(toe);
      }
    }

    setMood(mood) {
      if (mood !== this.mood) this.moodAt = this.t;
      this.mood = MOODS[mood] ? mood : 'calm';
    }
    say(ms, mood) {
      if (mood) this.setMood(mood);
      this.talkUntil = this.t + ms / 1000;
      this.gestureAt = this.t;
    }
    hush() { this.talkUntil = 0; }

    frame(now) {
      const dt = Math.min(0.05, (now - this.last) / 1000);
      this.last = now;
      this.t += dt;
      const host = this.host;
      if (!host || !host.clientWidth || document.hidden) return;
      const w = host.clientWidth, h = host.clientHeight;
      if (w !== this.w || h !== this.h) {
        this.w = w; this.h = h;
        this.renderer.setSize(w, h, false);
        this.el.style.width = w + 'px'; this.el.style.height = h + 'px';
        this.camera.aspect = w / h;
        this.camera.updateProjectionMatrix();
      }
      const t = this.t, target = MOODS[this.mood], cur = this.cur;
      const k = 1 - Math.pow(0.001, dt);
      for (const key of Object.keys(cur)) cur[key] += ((target[key] || 0) + (this.look.bias[key] || 0) - cur[key]) * k;
      const still = this.reduced;
      const talking = t < this.talkUntil;
      const since = t - (this.moodAt || 0);
      // Blink.
      let blink = 0;
      if (t > this.blinkAt) {
        const p = (t - this.blinkAt) / 0.16;
        if (p >= 1) this.blinkAt = t + 2.2 + Math.random() * 3.5; else blink = Math.sin(Math.PI * p);
      }
      const breathe = still ? 0 : Math.sin(t * 1.9);
      const hop = !still && this.mood === 'excited' && since < 1.6 ? Math.abs(Math.sin(since * 7.5)) * 0.22 * (1 - since / 1.6) : 0;
      this.rig.position.y = breathe * 0.012 + hop;
      this.body.scale.set(1 + breathe * 0.008, 1 + breathe * 0.012, 1 + breathe * 0.008);
      this.head.position.y = 0.66 + breathe * 0.022;
      const bob = talking && !still ? Math.sin(t * 7) * 0.025 : 0;
      this.head.rotation.z = cur.tilt + (still ? 0 : Math.sin(t * 0.55) * 0.03);
      this.head.rotation.x = cur.pitch + bob;
      this.head.rotation.y = still ? 0 : this.gaze.x * 0.22 + Math.sin(t * 0.37) * 0.06;
      const gx = cur.gx || this.gaze.x, gy = cur.gy || this.gaze.y;
      for (let i = 0; i < 2; i++) {
        const e = this.eyes[i], side = i ? 1 : -1;
        e.ball.position.set(gx * 0.045, gy * 0.04, 0);
        e.pupil.scale.set(cur.pupil, cur.pupil, 0.34);
        // Lids travel from tucked away behind the eye (0) to closed (1).
        const top = Math.min(1, cur.top + blink), bot = Math.min(0.7, cur.bot + blink * 0.3);
        e.upper.pivot.rotation.x = -1.35 + top * 2.45;
        e.lower.pivot.rotation.x = 1.45 - bot * 1.7;
        e.upper.pivot.rotation.z = -side * cur.browT * 0.9;
      }
      for (const b of this.brows) {
        b.g.position.y = 0.9 + cur.browY + (b.side > 0 ? cur.skew : -cur.skew * 0.3);
        b.g.rotation.z = -b.side * cur.browT;
      }
      for (const tf of this.tufts) tf.g.rotation.z = -tf.side * (0.42 - cur.tuft * 0.24);
      const open = talking ? Math.max(0, Math.sin(t * 19) * 0.55 + Math.sin(t * 31) * 0.3) : this.mood === 'surprised' && since < 1 ? 0.6 : 0;
      this.jaw.rotation.x = open * 0.75;
      const gesture = !still && this.gestureAt != null && t - this.gestureAt < 1.1 ? Math.sin(Math.PI * (t - this.gestureAt) / 1.1) : 0;
      for (const wg of this.wings) {
        const flap = this.mood === 'excited' && since < 1.8 && !still ? Math.sin(since * 18) * 0.35 * (1 - since / 1.8) : 0;
        const point = wg.side > 0 ? gesture * 0.75 : gesture * 0.12;
        wg.pivot.rotation.z = wg.side * (cur.wing * 0.55 + flap + point);
        wg.pivot.rotation.x = -point * 0.35;
      }
      this.renderer.render(this.scene, this.camera);
    }
  }

  root.Owl = Owl;
})(window);
