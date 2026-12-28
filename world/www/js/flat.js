import { PSVG } from './pieces2d.js';
import { THEMES } from './data.js';

const C = self.Chess, L = ' PNBRQK', NS = 'http://www.w3.org/2000/svg', img = p => `url("${PSVG[(p > 0 ? 'w' : 'b') + L[Math.abs(p)]]}")`;
const el = (cls, to) => { const e = document.createElement('div'); e.className = cls; to?.append(e); return e; };
const FULL = [0, 8, 2, 2, 2, 1], WORTH = [0, 1, 3, 3, 5, 9], NAME = ['', 'pawn', 'knight', 'bishop', 'rook', 'queen', 'king'];

/** The 2D board. Mirrors the 3D Board call for call, so a match can switch between them at any move.
 *  Pieces move with CSS transforms, on the compositor, so they stay smooth while the world renders behind. */
export class Flat {
  /** on: { can(s) piece may be picked up, choose(s), pick(s) for a drag, drop(from,to) }; leave it out for a board you only watch. */
  constructor(host, on) {
    this.on = on; this.side = 1; this.men = new Map(); this.e = el('bd', host); this.hl = el('ly', this.e); this.co = el('ly co', this.e); this.dots = el('ly', this.e); this.pcs = el('ly', this.e);
    this.svg = document.createElementNS(NS, 'svg'); this.svg.setAttribute('viewBox', '0 0 8 8'); this.svg.setAttribute('class', 'ly ar'); this.e.append(this.svg); this.cur = null;
    if (on) this.input(); else this.e.setAttribute('aria-hidden', 'true');
  }
  theme(n) { const t = THEMES[n] || THEMES.Forest; this.e.style.setProperty('--sl', t.l2); this.e.style.setProperty('--sd', t.d2); }
  xy(s) { return this.side > 0 ? [s & 7, 7 - (s >> 4)] : [7 - (s & 7), s >> 4]; }
  put(e, s) { const [x, y] = this.xy(s); e.style.transform = `translate(${x * 100}%,${y * 100}%)`; }
  square(ev) { const r = this.e.getBoundingClientRect(), x = Math.floor((ev.clientX - r.left) / r.width * 8), y = Math.floor((ev.clientY - r.top) / r.height * 8); if (x < 0 || y < 0 || x > 7 || y > 7) return null; return this.side > 0 ? (7 - y) * 16 + x : y * 16 + 7 - x; }
  man(p, s) { const e = el('pc', this.pcs); e.p = p; el('im', e).style.backgroundImage = img(p); this.put(e, s); this.men.set(s, e); return e; }
  set(g, side = this.side, drop) {
    this.side = side; this.pcs.replaceChildren(); this.men.clear(); this.mark([]); this.showMoves([]); this.showBeams([]); this.promoOff(); this.badge(); this.held = null; this.dragging = null;
    this.co.innerHTML = [0, 1, 2, 3, 4, 5, 6, 7].map(i => `<i class="${i % 2 ? 'cl' : 'cd'}" style="left:${i * 12.5}%;bottom:0">${'abcdefgh'[side > 0 ? i : 7 - i]}</i><i class="${i % 2 ? 'cd' : 'cl'} cr" style="right:0;top:${i * 12.5}%">${side > 0 ? 8 - i : i + 1}</i>`).join('');
    g.b.forEach((p, s) => { if (s & 0x88 || !p) return; const e = this.man(p, s); if (drop) { const [x, y] = this.xy(s); e.firstChild.style.cssText += `;animation:pcin .42s cubic-bezier(.2,1.3,.4,1) ${(x + (y > 3 ? 7 - y : y) * 2) * 22}ms backwards`; } });
  }
  move(g, mv) {
    const e = this.men.get(mv.from); if (!e) return; const there = e.at === mv.to, cap = mv.flag === 'e' ? mv.to - 16 * g.turn : mv.cap ? mv.to : -1, v = cap >= 0 ? this.men.get(cap) : null; this.men.delete(mv.from); if (v) { this.men.delete(cap); v.classList.add('gone'); v.firstChild.style.transitionDelay = there ? '0s' : '.1s'; setTimeout(() => v.remove(), 380); }
    this.men.set(mv.to, e); this.lower(e); e.at = null; e.classList.add('up'); this.put(e, mv.to); setTimeout(() => e.classList.remove('up'), 260);
    if (mv.flag === 'k' || mv.flag === 'q') { const a = mv.flag === 'k' ? mv.to + 1 : mv.to - 2, b = mv.flag === 'k' ? mv.to - 1 : mv.to + 1, r = this.men.get(a); if (r) { this.men.delete(a); this.men.set(b, r); this.put(r, b); } }
    if (mv.promo) { e.p = g.turn * mv.promo; e.firstChild.style.backgroundImage = img(e.p); this.nudge(mv.to); }
  }
  lower(e) { e.classList.remove('held', 'sel', 'drag'); if (this.held === e) this.held = null; }
  /** The held move: the piece waits, raised, on the square it wants. */
  lift(from, to) { const e = this.men.get(from); if (!e) return; this.held = e; e.at = to; e.classList.add('held'); this.put(e, to); }
  drop() { const e = this.held; if (!e) return; this.lower(e); e.at = null; for (const [s, x] of this.men) if (x === e) this.put(e, s); }
  mark(map) { this.hl.replaceChildren(); for (const [s, c] of map) { const e = el('sq', this.hl); this.put(e, s); e.style.background = c === '#ff5a4d' ? 'radial-gradient(#ff2a1a 15%,#ff5a4dcc 45%,#ff5a4d00 78%)' : c; if (c !== '#ff5a4d') e.style.opacity = .62; } if (this.cur !== null) this.cursor(this.cur); }
  /** A small verdict in the corner of a square: top, ok, slip or bad. */
  badge(s, kind) { this.bdg?.remove(); this.bdg = null; if (s === undefined) return; const [x, y] = this.xy(s); this.bdg = el('sq bg ' + kind, this.e); this.put(this.bdg, s); this.bdg.innerHTML = `<i style="${x > 6 ? 'right:-4%' : 'right:-16%'};top:${y ? '-16%' : '-4%'}">${{ top: '★', ok: '✓', slip: '?!', bad: '?' }[kind]}</i>`; }
  select(s) { for (const e of this.men.values()) e.classList.remove('sel'); this.pick?.remove(); this.pick = null; if (s === null) return; this.men.get(s)?.classList.add('sel'); this.pick = el('sq pk', this.dots.parentNode); this.e.insertBefore(this.pick, this.co); this.put(this.pick, s); }
  showMoves(ms) { this.dots.replaceChildren(); for (const s of new Set(ms.map(m => m.to))) this.put(el('sq dt' + (ms.some(m => m.to === s && m.cap) ? ' cp' : ''), this.dots), s); }
  showBeams(list) {
    this.svg.replaceChildren(); for (const { from, to, col } of list) { const [ax, ay] = this.xy(from), [bx, by] = this.xy(to), dx = bx - ax, dy = by - ay, d = Math.hypot(dx, dy), ux = dx / d, uy = dy / d, x1 = ax + .5 + ux * .34, y1 = ay + .5 + uy * .34, x2 = bx + .5 - ux * .22, y2 = by + .5 - uy * .22, hx = x2 - ux * .34, hy = y2 - uy * .34, q = document.createElementNS(NS, 'path');
      const w = .085, h = .22, P = (x, y, k) => `${(x - uy * k).toFixed(3)} ${(y + ux * k).toFixed(3)}`; q.setAttribute('d', `M${P(x1, y1, w)}L${P(hx, hy, w)}L${P(hx, hy, h)}L${x2.toFixed(3)} ${y2.toFixed(3)}L${P(hx, hy, -h)}L${P(hx, hy, -w)}L${P(x1, y1, -w)}Z`); q.setAttribute('fill', col); this.svg.append(q); }
  }
  fear(set) { for (const [s, e] of this.men) e.classList.toggle('shy', set.has(s)); }
  nudge(s) { this.men.get(s)?.firstChild.animate?.([{ transform: 'scale(1)' }, { transform: 'scale(1.2)' }, { transform: 'scale(.94)' }, { transform: 'scale(1)' }], { duration: 380, easing: 'ease-out' }); }
  topple(side) { for (const e of this.men.values()) if (e.p === side * 6) e.classList.add('dead'); }
  promo(side, to, cb, off) {
    this.promoOff(); const [x, y] = this.xy(to), v = this.veil = el('ly veil', this.e), box = el('prm', v); box.style.left = x * 12.5 + '%'; box.style[y < 4 ? 'top' : 'bottom'] = 0;
    for (const t of y < 4 ? [5, 2, 4, 3] : [3, 4, 2, 5]) { const b = document.createElement('button'); b.setAttribute('aria-label', 'Promote to ' + NAME[t]); b.style.backgroundImage = img(side * t); b.onclick = e => { e.stopPropagation(); this.promoOff(); cb(t); }; box.append(b); }
    v.onclick = () => { this.promoOff(); off(); }; box.querySelector(y < 4 ? 'button' : 'button:last-child').focus({ preventScroll: true });
  }
  promoOff() { this.veil?.remove(); this.veil = null; }
  cursor(s) { this.cur = s; this.curE ??= el('sq cu'); if (this.curE.parentNode !== this.hl) this.hl.append(this.curE); this.put(this.curE, s); const p = this.men.get(s)?.p; this.e.setAttribute('aria-label', `${C.name(s)}, ${p ? (p > 0 ? 'white ' : 'black ') + NAME[Math.abs(p)] : 'empty'}. Arrow keys move, Enter picks.`); }
  input() {
    const E = this.e, on = this.on; E.tabIndex = 0; E.setAttribute('role', 'application'); E.setAttribute('aria-label', 'Chess board. Arrow keys move, Enter picks.');
    E.addEventListener('pointerdown', ev => {
      if (this.veil || ev.button || this.dragging) return; ev.preventDefault(); this.curE?.remove(); this.cur = null; const s = this.square(ev); if (s === null) return; E.setPointerCapture(ev.pointerId);
      const e = this.men.get(s), can = on.can(s); if (can && !this.men.get(s).classList.contains('sel')) { on.choose(s); this.dragging = { id: ev.pointerId, s, e, x: ev.clientX, y: ev.clientY, on: false }; } else this.dragging = { id: ev.pointerId, s, e: can ? e : null, x: ev.clientX, y: ev.clientY, late: true };
    });
    E.addEventListener('pointermove', ev => {
      const d = this.dragging; if (!d || d.id !== ev.pointerId || !d.e) return; if (!d.on) { if (Math.hypot(ev.clientX - d.x, ev.clientY - d.y) < 6 || !on.can(d.s)) return; d.on = true; d.e.classList.add('drag'); if (ev.pointerType === 'touch') d.e.classList.add('fat'); this.over = el('sq ov', this.hl); }
      const r = E.getBoundingClientRect(), c = r.width / 8; d.e.style.transform = `translate(${ev.clientX - r.left - c / 2}px,${ev.clientY - r.top - c / 2}px)`; const s = this.square(ev); this.over.style.display = s === null ? 'none' : ''; if (s !== null) this.put(this.over, s);
    });
    const end = ev => {
      const d = this.dragging; if (!d || d.id !== ev.pointerId) return; this.dragging = null; this.over?.remove(); const s = ev.type === 'pointerup' ? this.square(ev) : null;
      if (d.on) { d.e.classList.remove('drag', 'fat'); if (s === null || s === d.s || !on.drop(d.s, s)) this.put(d.e, d.s); } else if (d.late && s === d.s) on.choose(s);
    };
    E.addEventListener('pointerup', end); E.addEventListener('pointercancel', end); E.addEventListener('contextmenu', e => e.preventDefault());
    E.addEventListener('keydown', ev => {
      const d = { ArrowUp: [0, 1], ArrowDown: [0, -1], ArrowLeft: [-1, 0], ArrowRight: [1, 0] }[ev.key]; if (this.veil) { if (ev.key === 'Escape') this.veil.click(); return; }
      if (d) { ev.preventDefault(); ev.stopPropagation(); if (this.cur === null) return this.cursor(this.side > 0 ? 0x14 : 0x63); const n = this.cur + (d[0] + d[1] * 16) * this.side; if (!(n & 0x88)) this.cursor(n); } else if ((ev.key === 'Enter' || ev.key === ' ') && this.cur !== null && ev.target === E) { ev.preventDefault(); ev.stopPropagation(); on.choose(this.cur); }
    });
    E.addEventListener('blur', () => { this.curE?.remove(); this.cur = null; });
  }
}
/** Pieces `side` has taken, and how far ahead that puts it. */
export function taken(g, side) {
  const n = [0, 0, 0, 0, 0, 0]; let diff = 0; g.b.forEach((p, s) => { if (s & 0x88 || !p) return; const t = Math.abs(p); if (t < 6) { diff += WORTH[t] * Math.sign(p) * side; if (p * side < 0) n[t]++; } });
  return FULL.map((f, t) => Array.from({ length: Math.max(0, f - n[t]) }, () => `<i style='background-image:${img(-side * t || 1)}'></i>`).join('')).slice(1).join('') + (diff > 0 ? `<b>+${diff}</b>` : '');
}
