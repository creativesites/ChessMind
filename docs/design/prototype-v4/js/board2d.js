// ChessMind prototype v4: the 2D board, with tap or drag, marks, arrows, badges and a held-move ghost.
(function (root) {
  'use strict';
  const FILES = 'abcdefgh';
  const KIND = { threat: '#ff6a4a', support: '#3fe3ae', gold: '#f0c66a' };
  const THEMES = {
    forest: ['#e3d9bd', '#3f6b56'], walnut: ['#e8d1aa', '#8a5f3d'], slate: ['#d3d9e2', '#54647a'], midnight: ['#bcc6d8', '#35456a'], marble: ['#dcd8d0', '#77736d']
  };
  const src = (v) => `img/piece_${v > 0 ? 'w' : 'b'}${'pnbrqk'[Math.abs(v) - 1]}.png`;

  class Board2D {
    constructor(host, events) {
      this.events = events;
      this.flipped = false;
      this.el = document.createElement('div');
      this.el.className = 'b2d';
      this.el.innerHTML = '<div class="b2d-grid"></div><div class="b2d-pieces"></div><svg class="b2d-draw" viewBox="0 0 800 800" aria-hidden="true"></svg><div class="b2d-top"></div>';
      host.appendChild(this.el);
      [this.grid, this.layer, this.svg, this.top] = this.el.children;
      this.cells = [];
      for (let i = 0; i < 64; i++) {
        const c = document.createElement('button');
        c.type = 'button';
        c.className = 'sq';
        c.tabIndex = -1;
        this.grid.appendChild(c);
        this.cells.push(c);
      }
      this.pieces = new Map();
      this.board = new Int8Array(64);
      this.layout();
      this.bind();
      this.setTheme('forest');
    }

    setTheme(t) { this.el.style.setProperty('--lt', THEMES[t][0]); this.el.style.setProperty('--dk', THEMES[t][1]); }
    setCoordinates(on) { this.el.classList.toggle('nocoords', !on); }
    xy(sq) { const f = sq & 7, r = sq >> 3; return this.flipped ? [7 - f, r] : [f, 7 - r]; }
    squareAt(cx, cy) { return this.flipped ? (7 - cx) + 8 * cy : cx + 8 * (7 - cy); }

    layout() {
      this.cells.forEach((c, i) => {
        const cx = i % 8, cy = Math.floor(i / 8), sq = this.squareAt(cx, cy), f = sq & 7, r = sq >> 3;
        c.dataset.sq = sq;
        c.className = 'sq ' + ((f + r) % 2 === 0 ? 'dk' : 'lt');
        c.innerHTML = (cx === 0 ? `<i class="co cr">${r + 1}</i>` : '') + (cy === 7 ? `<i class="co cf">${FILES[f]}</i>` : '');
        c.setAttribute('aria-label', FILES[f] + (r + 1));
      });
    }

    setFlipped(f) {
      if (f === this.flipped) return;
      this.flipped = f;
      this.layout();
      for (const [sq, p] of this.pieces) this.put(p, sq);
      this.redraw();
    }

    put(p, sq) { const [x, y] = this.xy(sq); p.style.transform = `translate(${x * 100}%, ${y * 100}%)`; }

    setBoard(board, move, motion = 1) {
      const old = this.pieces, next = new Map(), moving = [];
      if (move && motion > 0) {
        const m = old.get(move.from);
        if (m) { moving.push([m, move.to]); old.delete(move.from); }
        if (move.flag === 4) {
          const rf = move.to > move.from ? move.from + 3 : move.from - 4, rt = move.to > move.from ? move.from + 1 : move.from - 1;
          const r = old.get(rf);
          if (r) { moving.push([r, rt]); old.delete(rf); }
        }
      }
      const taken = new Set(moving.map((m) => m[1]));
      for (let s = 0; s < 64; s++) {
        const v = board[s];
        if (!v || taken.has(s)) continue;
        let p = old.get(s);
        if (p && +p.dataset.v === v) old.delete(s);
        else { p = document.createElement('img'); p.alt = ''; p.draggable = false; p.src = src(v); p.dataset.v = v; this.layer.appendChild(p); }
        p.style.transitionDuration = '0ms';
        this.put(p, s);
        next.set(s, p);
      }
      for (const [p, to] of moving) {
        p.style.transitionDuration = `${240 * motion}ms`;
        this.put(p, to);
        next.set(to, p);
        if (+p.dataset.v !== board[to]) { p.src = src(board[to]); p.dataset.v = board[to]; }
      }
      for (const p of old.values()) { p.classList.add('gone'); setTimeout(() => p.remove(), 260); }
      this.pieces = next;
      this.board = board;
    }

    update(o) {
      this.o = o;
      this.redraw();
    }

    redraw() {
      const o = this.o;
      if (!o) return;
      for (const c of this.cells) {
        const s = +c.dataset.sq;
        c.classList.toggle('last', !!o.last && (o.last.from === s || o.last.to === s));
        c.classList.toggle('sel', o.selected === s);
        c.classList.toggle('check', o.check === s);
        const l = o.legal.find((m) => m.square === s);
        c.classList.toggle('dot', !!l && !l.capture);
        c.classList.toggle('ring', !!l && l.capture);
        const mk = o.marks.find((m) => m.square === s);
        c.style.setProperty('--mk', mk ? KIND[mk.kind] : 'transparent');
        c.classList.toggle('mk', !!mk);
      }
      // Held or unconfirmed move: the piece hovers over the target, its origin fades.
      for (const [sq, p] of this.pieces) {
        const held = o.ghost && o.ghost.from === sq;
        p.style.transitionDuration = '180ms';
        p.classList.toggle('held', !!held);
        this.put(p, held ? o.ghost.to : sq);
      }
      const centre = (sq) => { const [x, y] = this.xy(sq); return [x * 100 + 50, y * 100 + 50]; };
      let svg = '';
      for (const a of o.arrows) {
        const [x1, y1] = centre(a.from), [x2, y2] = centre(a.to);
        const d = Math.hypot(x2 - x1, y2 - y1), ux = (x2 - x1) / d, uy = (y2 - y1) / d;
        const bx = x2 - ux * 38, by = y2 - uy * 38, c = KIND[a.kind];
        svg += `<g class="arrow"><path d="M${x1 + ux * 22} ${y1 + uy * 22}L${bx} ${by}" stroke="${c}" stroke-width="15" stroke-linecap="round"/>` +
          `<path d="M${x2 - ux * 6} ${y2 - uy * 6}L${bx - uy * 24} ${by + ux * 24}L${bx + uy * 24} ${by - ux * 24}Z" fill="${c}"/></g>`;
      }
      this.svg.innerHTML = svg;
      let top = '';
      if (o.badge) {
        const [x, y] = this.xy(o.badge.square);
        top += `<span class="badge2d" style="left:${(x + 0.82) * 12.5}%;top:${(y + 0.16) * 12.5}%;background:${o.badge.cls.color}">${o.badge.cls.glyph}</span>`;
      }
      if (o.callout) {
        const [x, y] = this.xy(o.callout.square);
        top += `<span class="callout" style="left:${(x + 0.5) * 12.5}%;top:${y * 12.5}%"><b class="c">${o.callout.attack} attack</b><b class="g">${o.callout.defend} defend${o.callout.defend === 1 ? 's' : ''}</b></span>`;
      }
      if (top !== this.topHtml) { this.top.innerHTML = top; this.topHtml = top; }
    }

    bind() {
      let drag = null;
      const at = (e) => {
        const r = this.el.getBoundingClientRect();
        const cx = Math.floor(((e.clientX - r.left) / r.width) * 8), cy = Math.floor(((e.clientY - r.top) / r.height) * 8);
        return cx >= 0 && cx < 8 && cy >= 0 && cy < 8 ? this.squareAt(cx, cy) : -1;
      };
      this.el.addEventListener('pointerdown', (e) => {
        const sq = at(e);
        if (sq < 0) return;
        e.preventDefault();
        this.el.setPointerCapture(e.pointerId);
        drag = { sq, x: e.clientX, y: e.clientY, on: false, p: this.pieces.get(sq) };
      });
      this.el.addEventListener('pointermove', (e) => {
        if (!drag) return;
        if (!drag.on && Math.hypot(e.clientX - drag.x, e.clientY - drag.y) > 8 && drag.p && this.events.canDrag(drag.sq)) {
          drag.on = true;
          this.events.dragStart(drag.sq);
          drag.p.classList.add('dragging');
          drag.p.style.transitionDuration = '0ms';
        }
        if (drag.on) {
          const r = this.el.getBoundingClientRect(), s = r.width / 8;
          drag.p.style.transform = `translate(${((e.clientX - r.left - s / 2) / s) * 100}%, ${((e.clientY - r.top - s * 0.8) / s) * 100}%)`;
        }
      });
      const up = (e) => {
        if (!drag) return;
        const d = drag;
        drag = null;
        if (d.on) {
          d.p.classList.remove('dragging');
          const to = e.type === 'pointerup' ? at(e) : -1;
          if (to >= 0 && this.events.isTarget(to)) this.events.drop(d.sq, to);
          else { d.p.style.transitionDuration = '160ms'; this.put(d.p, d.sq); }
        } else if (e.type === 'pointerup') this.events.tap(d.sq);
      };
      this.el.addEventListener('pointerup', up);
      this.el.addEventListener('pointercancel', up);
      // Keyboard: a focused square is tapped with Enter or Space (click with no pointer).
      this.grid.addEventListener('click', (e) => { if (e.detail === 0) { const c = e.target.closest('.sq'); if (c) this.events.tap(+c.dataset.sq); } });
    }
  }

  root.Board2D = Board2D;
})(window);
