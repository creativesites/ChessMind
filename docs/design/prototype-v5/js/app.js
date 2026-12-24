// ChessMind prototype v5: the match. Keeps the app's match flow (held moves, hints, takebacks, Think it through,
// clocks, draw, resign, 2D/3D) with a choice of coach, captured pieces and score, a step-by-step review, and versions:
// play differently from any move and keep every line.
/* global Chess, Coach, Sound, Stage3D, Owl, Board2D, Engine, Voices, Pieces */
(function () {
  'use strict';
  const C = Chess, K = Coach;
  const $ = (id) => document.getElementById(id);
  const app = $('app');
  const wait = (ms) => new Promise((r) => setTimeout(r, ms));

  const ICONS = {
    down: '<path d="m6 9 6 6 6-6"/>', back: '<path d="m15 6-6 6 6 6"/>', next: '<path d="m9 6 6 6-6 6"/>',
    first: '<path d="M18 6l-6 6 6 6M7 6v12"/>', last: '<path d="m6 6 6 6-6 6M17 6v12"/>',
    more: '<circle cx="5" cy="12" r="1.4" fill="currentColor"/><circle cx="12" cy="12" r="1.4" fill="currentColor"/><circle cx="19" cy="12" r="1.4" fill="currentColor"/>',
    sliders: '<path d="M4 7h9m4 0h3M4 17h3m4 0h9"/><circle cx="15" cy="7" r="2.2"/><circle cx="9" cy="17" r="2.2"/>',
    takeback: '<path d="M9 7 4 12l5 5M4 12h10a6 6 0 0 1 6 6"/>',
    hint: '<path d="M9 18h6M10 21h4M12 3a6 6 0 0 0-3.6 10.8c.6.5 1 1.2 1.1 2.2h5c.1-1 .5-1.7 1.1-2.2A6 6 0 0 0 12 3Z"/>',
    layers: '<path d="m12 4 9 5-9 5-9-5 9-5Zm-9 10 9 5 9-5"/>', moves: '<path d="M8 7h12M8 12h12M8 17h12M4 7h.01M4 12h.01M4 17h.01"/>',
    flip: '<path d="M7 4v13m0 0-3-3m3 3 3-3M17 20V7m0 0-3 3m3-3 3 3"/>', close: '<path d="M6 6l12 12M18 6 6 18"/>',
    draw: '<path d="M5 9h14M5 15h14"/>', resign: '<path d="M6 21V4m0 0h11l-2.5 4L17 12H6"/>',
    spark: '<path d="M12 3v5m0 8v5M3 12h5m8 0h5M6 6l3 3m6 6 3 3m0-12-3 3m-6 6-3 3"/>', home: '<path d="m4 11 8-7 8 7v9h-5v-6H9v6H4Z"/>',
    play: '<path d="M8 5.5v13l11-6.5Z"/>', pause: '<path d="M9 5v14M15 5v14"/>',
    branch: '<circle cx="6" cy="5" r="2"/><circle cx="6" cy="19" r="2"/><circle cx="18" cy="8" r="2"/><path d="M6 7v10M18 10c0 4-6 3-11.2 6"/>',
    trash: '<path d="M5 7h14M10 7V5h4v2m-7 0 1 12h8l1-12"/>'
  };
  const icon = (n) => `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${ICONS[n]}</svg>`;
  const paintIcons = (el) => el.querySelectorAll('[data-icon]').forEach((b) => { if (!b.firstChild) b.innerHTML = icon(b.dataset.icon); });
  const esc = (s) => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
  // Coach markup to HTML.
  const rich = (s) => esc(s).replace(/\*\*(.+?)\*\*/g, '<b>$1</b>').replace(/\[c\](.+?)\[\/c\]/g, '<em class="c">$1</em>').replace(/\[g\](.+?)\[\/g\]/g, '<em class="g">$1</em>');
  const bare = (s) => String(s).replace(/\*\*|\[\/?[cg]\]/g, '');

  const OPPONENTS = [
    { id: 'ada', name: 'Ada Lindqvist', rating: 1100, style: 'The Defender', accent: '#4fd1a1', depth: 2, temp: 55, bias: 'solid', quote: { win: 'You found a way through. I did not think you would be that patient.', loss: 'You came at me before you were ready. I was waiting.', draw: 'Neither of us blinked.' } },
    { id: 'elena', name: 'Elena Voss', rating: 1150, style: 'The Strategist', accent: '#a9c2ee', depth: 3, temp: 45, bias: 'solid', quote: { win: 'Your structure was better than mine. Well played.', loss: 'Small squares, small gains. They add up.', draw: 'A fair balance. Let’s test it again.' } },
    { id: 'tomasz', name: 'Tomasz Král', rating: 1200, style: 'The Tactician', accent: '#e6c27a', depth: 3, temp: 32, bias: 'tactic', quote: { win: 'No loose pieces. Annoying. Well done.', loss: 'There is always a fork somewhere.', draw: 'So many traps, and we both stepped around them.' } },
    { id: 'marco', name: 'Marco Reyes', rating: 1250, style: 'The Aggressor', accent: '#ff7d5c', depth: 3, temp: 30, bias: 'attack', quote: { win: 'You held off my attack. I’ll remember that.', loss: 'Your king looked lonely.', draw: 'We’ll settle this next time.' } },
    { id: 'iris', name: 'Iris Okafor', rating: 1300, style: 'The Creative', accent: '#c3b4ff', depth: 4, temp: 28, bias: 'creative', quote: { win: 'You stayed calm in strange positions. That is rare.', loss: 'Unfamiliar ground suits me.', draw: 'That was a lovely mess.' } }
  ];
  const oppById = (id) => OPPONENTS.find((o) => o.id === id) || OPPONENTS[3];
  const first = (o) => o.name.split(' ')[0];
  const TC = [['Untimed', 0, 0], ['10+5', 10, 5], ['15+10', 15, 10], ['30+0', 30, 0]];
  const LEVELS = [['subtle', 'Subtle'], ['guided', 'Guided'], ['direct', 'Direct']];
  const THEME_LIST = [['sage', 'Sage'], ['graphite', 'Graphite'], ['walnut', 'Walnut'], ['ocean', 'Ocean']];
  const MOTION = { natural: 1, relaxed: 1.3, fast: 0.45, off: 0 };

  const store = {
    get(k) { try { return JSON.parse(localStorage.getItem(k)); } catch (e) { return null; } },
    set(k, v) { try { localStorage.setItem(k, JSON.stringify(v)); } catch (e) { /* private mode */ } }
  };
  const reducedMotion = matchMedia('(prefers-reduced-motion: reduce)').matches;
  const prefs = Object.assign({
    view3d: true, coach: 'sage', appearance: 'auto', theme: 'sage', pieces: 'classic', coords: true, legal: true, confirm: false, sound: true, haptics: true,
    motion: reducedMotion ? 'off' : 'natural', voice: false, talk: 'moments', evalbar: false
  }, store.get('cm5.prefs') || {});
  const coach = () => Voices.byId(prefs.coach);

  // ---- Engine --------------------------------------------------------------------------------------------------------

  let worker = null, jobId = 0;
  const jobs = new Map();
  try {
    worker = new Worker('js/engine.worker.js');
    worker.onmessage = (e) => { const j = jobs.get(e.data.id); if (j) { jobs.delete(e.data.id); j.done(e.data.result); } };
    worker.onerror = () => { worker = null; for (const [id, j] of jobs) { jobs.delete(id); runHere(j.pos, j.opts).then(j.done); } };
  } catch (e) { worker = null; }
  const runHere = (pos, opts) => wait(30).then(() => Engine.analyse(pos, opts));
  function analyse(pos, opts) {
    if (!worker) return runHere(pos, opts);
    return new Promise((done) => {
      const id = ++jobId;
      jobs.set(id, { done, pos, opts });
      worker.postMessage({ id, fen: pos.fen(), history: pos.history, opts });
    });
  }

  // ---- State ---------------------------------------------------------------------------------------------------------

  let G = null;      // the game
  let token = 0;     // changes whenever the position is rewritten, so late engine answers are dropped
  let stage = null, board2d = null, owl = null;
  let selected = -1, review = null, sheetOpen = null;
  // A match is one opponent and one or more versions of the game: the original and every "what if" played from it.
  let match = null;
  const plyCache = new Map(); // version id -> its plies, so verdicts survive switching
  const portraits = {};       // coach id -> picture

  // The coach's words for a situation; `fallback` is the plain wording.
  const line = (key, vars, fallback, seed) => Voices.line(prefs.coach, key, vars, fallback, seed == null ? G.plies.length : seed);
  const noteText = (ply) => {
    const n = ply.note;
    if (!n) return '';
    return n.key ? line(n.key, n.vars, n.text, ply.idx) : n.text;
  };

  function newGame(o) {
    token++;
    const side = o.side === 'random' ? (Math.random() < 0.5 ? 1 : -1) : o.side === 'black' ? -1 : 1;
    const tc = TC[o.tc != null ? o.tc : 2];
    G = {
      opp: oppById(o.opp), level: o.level || 'guided', tc: o.tc != null ? o.tc : 2, side, orientation: side,
      pos: C.Position.fromFen(C.START), plies: [], clock: tc[1] ? { w: tc[1] * 60000, b: tc[1] * 60000 } : null,
      stats: { hints: 0, takebacks: 0, held: 0, reconsidered: 0, anyway: 0, thinks: 0 },
      phase: 'playing', outcome: null, panel: null, notes: [], overlay: { marks: [], arrows: [], callout: null },
      thinking: false, held: null, think: null, hint: null, confirming: null, checking: null, prefetch: null, lines: null,
      lastHoldPly: null, risky: null, thinkOffers: 0, lastThinkPly: -100, lastDrawPly: -100, lastTalkPly: -10
    };
    for (const u of o.moves || []) {
      const m = C.fromUci(G.pos, u);
      if (!m) break;
      const ply = record(m);
      const known = o.plies && o.plies[ply.idx];
      if (known && known.uci === ply.uci) Object.assign(ply, { note: known.note, cls: known.cls, cp: known.cp, badge: known.badge });
    }
    if (o.outcome) G.outcome = o.outcome;
    Object.assign(G.stats, o.stats || {});
    if (o.clock && G.clock) G.clock = { ...o.clock };
    selected = -1;
    if (review) leaveReview();
    app.dataset.mode = 'play';
    closeSheet();
    if (stage) stage.setFlipped(side < 0, 'player');
    if (board2d) board2d.setFlipped(side < 0);
    showBoard(null);
  }

  function record(m) {
    const before = G.pos.clone();
    const san = C.san(G.pos.clone(), m);
    const captured = m.flag === 3 ? C.PAWN : Math.abs(G.pos.b[m.to]);
    G.pos.make(m);
    const ply = { m, san, idx: G.plies.length, uci: C.uci(m), side: before.side, before, captured, cls: null, note: null, cp: null };
    G.plies.push(ply);
    return ply;
  }

  const ucis = () => G.plies.map((p) => p.uci);
  const started = () => G.plies.length > 0;
  const myTurn = () => G && G.phase === 'playing' && !G.outcome && G.pos.side === G.side && !G.thinking && !G.checking && !G.held;
  const coachBusy = () => !!(G.held || G.think || G.checking);
  const canMove = () => myTurn() && (!G.think || (G.think.step === 'candidates' && G.think.picks.length < 2));

  const curVersion = () => match && match.versions.find((v) => v.id === match.current);
  function newMatch(o) {
    match = { versions: [{ id: 1, parent: null, from: 0, was: null, moves: [], san: [] }], current: 1 };
    plyCache.clear();
    newGame(o);
  }
  // Writes the game on the board back into its version.
  function snapshot() {
    const v = curVersion();
    if (!v || !G) return;
    const last = G.plies[G.plies.length - 1];
    Object.assign(v, { moves: ucis(), san: G.plies.map((p) => p.san), outcome: G.outcome, stats: { ...G.stats }, clock: G.clock && { ...G.clock }, tc: G.tc, cp: last ? last.cp : null });
    plyCache.set(v.id, G.plies.slice());
  }
  function save() {
    if (!G || !match || (!started() && match.versions.length === 1)) return;
    snapshot();
    store.set('cm5.match', { opp: G.opp.id, level: G.level, side: G.side < 0 ? 'black' : 'white', versions: match.versions, current: match.current });
  }

  // ---- Board ---------------------------------------------------------------------------------------------------------

  const viewPos = () => (review ? review.positions[review.idx] : G.pos);
  const lastPly = () => (review ? G.plies[review.idx - 1] : G.plies[G.plies.length - 1]) || null;

  function showBoard(move) {
    const pos = viewPos();
    const motion = MOTION[prefs.motion];
    if (stage) stage.setBoard(pos.b, move, motion);
    if (board2d) board2d.setBoard(pos.b.slice(), move, motion);
    draw();
  }

  // In review you may still move your own pieces: doing so starts a new version from that position.
  const boardPos = () => (review ? review.positions[review.idx] : G.pos);
  const interactive = () => (review ? boardPos().side === G.side && !boardPos().status() : canMove());
  const legalFrom = (sq) => (sq < 0 ? [] : boardPos().legal().filter((m) => m.from === sq));
  const targets = () => legalFrom(selected).map((m) => ({ square: m.to, capture: !!boardPos().b[m.to] || m.flag === 3 }));

  // Redraws highlights on whichever board is up.
  function draw() {
    if (!G) return;
    const pos = viewPos(), last = lastPly();
    const check = pos.inCheck() ? (pos.side > 0 ? pos.kw : pos.kb) : -1;
    let o = review ? review.overlay : G.overlay;
    let marks = o.marks.slice(), arrows = o.arrows.slice();
    if (!review && G.hint) {
      marks.push({ square: G.hint.move.from, kind: 'support' });
      if (G.hint.shown) arrows.push({ from: G.hint.move.from, to: G.hint.move.to, kind: 'support' });
    }
    const pend = review ? null : (G.held && G.held.hold.move) || G.checking || G.confirming;
    const legal = prefs.legal && interactive() ? targets() : [];
    // The newest verdict stays on the board: the reply's if it earns one, otherwise yours while your piece is still there.
    let badge = null;
    const prior = !review && G.plies[G.plies.length - 2];
    const judged = last && last.badge ? last : prior && prior.badge && prior.side === G.side && last && last.m.to !== prior.m.to ? prior : null;
    if (!pend && judged && judged.cls) badge = { square: judged.m.to, cls: K.CLASSES[judged.cls] };
    const lastMove = last ? last.m : null;
    if (stage) {
      stage.setLast(lastMove);
      stage.setGhost(pend || null);
      stage.setSelection(selected, legal, check);
      const key = JSON.stringify([marks, arrows, lastMove, review && review.idx]);
      if (key !== stage.drawKey) { stage.drawKey = key; stage.setMarks(marks, arrows); }
      stage.setBadge(badge ? badge.square : null, badge && badge.cls);
    }
    if (board2d) board2d.update({ last: lastMove, selected, legal, check, marks, arrows, badge, ghost: pend, callout: o.callout });
  }

  // The 3D callout follows its square as the camera turns.
  function afterFrame() {
    const el = $('callout3d');
    const o = G && (review ? review.overlay : G.overlay);
    const c = o && o.callout;
    if (!c || !prefs.view3d) { el.hidden = true; return; }
    const p = stage.project(c.square, 1.5), z = $('zone').getBoundingClientRect(), a = app.getBoundingClientRect();
    el.hidden = false;
    el.style.left = p.x - (z.left - a.left) + 'px';
    el.style.top = p.y - (z.top - a.top) + 'px';
    const html = `<b class="c">${c.attack} attack</b><b class="g">${c.defend} defend${c.defend === 1 ? 's' : ''}</b>`;
    if (el.innerHTML !== html) el.innerHTML = html;
  }

  const boardEvents = {
    isTarget: (sq) => !!G && interactive() && selected >= 0 && legalFrom(selected).some((m) => m.to === sq),
    canDrag: (sq) => !!G && interactive() && boardPos().b[sq] * G.side > 0,
    dragStart: (sq) => { Sound.unlock(); stopPlaying(); selected = sq; draw(); },
    drop: (from, to) => attempt(from, to),
    viewChanged: () => setCamPressed(null),
    afterFrame,
    tap(sq) {
      Sound.unlock();
      if (!G || sq < 0) return;
      if (!review && G.think && G.think.step === 'scan' && !G.think.solved) return scanTap(sq);
      if (!interactive()) return;
      if (boardPos().b[sq] * G.side > 0) { stopPlaying(); selected = selected === sq ? -1 : sq; Sound.buzz(8); draw(); return; }
      if (selected >= 0) {
        if (legalFrom(selected).some((m) => m.to === sq)) attempt(selected, sq);
        else { selected = -1; draw(); }
      }
    }
  };

  function attempt(from, to) {
    const options = legalFrom(from).filter((m) => m.to === to);
    if (!options.length) return;
    selected = -1;
    if (options.length > 1) return choosePromotion(options);
    chose(options[0]);
  }
  function chose(move) {
    if (!review) return playerMove(move);
    const k = review.idx;
    // The move that was actually played just steps forward; any other starts a new version.
    if (G.plies[k] && G.plies[k].uci === C.uci(move)) return goReview(k + 1);
    branch(k, move);
  }

  // ---- The player's move -------------------------------------------------------------------------------------------

  async function playerMove(move) {
    if (!myTurn()) return;
    if (G.think) return pickCandidate(move);
    if (prefs.confirm && !(G.confirming && C.uci(G.confirming) === C.uci(move))) {
      G.confirming = move;
      renderAll();
      return;
    }
    G.confirming = null;
    G.hint = null;
    const t = token;
    if (!G.prefetch) prefetch();
    if (!G.lines) { G.checking = move; renderAll(); }
    const lines = (await G.prefetch).lines;
    if (t !== token || G.outcome) return;
    G.checking = null;
    const hold = K.assessHold(G.pos, move, lines, G.level);
    const fresh = G.lastHoldPly == null || G.plies.length - G.lastHoldPly >= 4;
    if (hold && (fresh || hold.reason === 'mate' || hold.loss > 450)) return holdMove(hold);
    commit(move, lines);
  }

  function holdMove(hold) {
    G.lastHoldPly = G.plies.length;
    G.stats.held++;
    G.held = { hold, shown: G.level === 'direct' };
    owl && owl.setMood('concerned');
    Sound.play('hoot');
    Sound.buzz([20, 40, 20]);
    heldPanel();
    save();
  }

  function heldPanel() {
    const { hold, shown } = G.held;
    G.overlay = shown ? K.holdDrawing(G.pos, hold) : { marks: [], arrows: [], callout: null };
    const actions = [{ label: 'Reconsider', kind: 'primary', fn: reconsider }];
    if (G.level === 'guided' && !shown) actions.push({ label: 'Show me', fn: () => { G.held.shown = true; heldPanel(); } });
    actions.push({ label: 'Play anyway', kind: 'quiet', fn: playAnyway });
    let text = K.heldPanel(G.pos, hold, G.level, shown);
    const vars = { square: hold.victim != null ? C.sqName(hold.victim) : '' };
    if (G.level === 'subtle') text = line('heldSubtle', vars, text);
    else if (!shown) text = line(hold.reason === 'piece' ? 'held1' : hold.reason === 'mate' ? 'heldMate' : 'heldOther', vars, text);
    else text = line('showPrefix', {}, '') + text;
    say({ tag: 'Held move', tone: 'alarm', mood: 'concerned', text, actions });
  }

  function reconsider() {
    const h = G.held.hold;
    G.stats.reconsidered++;
    G.held = null;
    G.overlay = { marks: [], arrows: [], callout: null };
    say({ tag: 'Good call', passive: true, priority: 2, mood: 'happy', text: line('goodCall', {}, K.goodCall(G.pos, h, G.plies.length)), actions: [{ label: 'Got it', fn: dismiss }] });
    save();
  }

  function playAnyway() {
    const h = G.held.hold;
    G.stats.anyway++;
    G.held = null;
    G.risky = h;
    G.overlay = { marks: [], arrows: [], callout: null };
    G.panel = null;
    commit(h.move, G.lines);
  }

  // ---- Committing a move, for either side ----------------------------------------------------------------------------

  async function commit(move, lines, extra) {
    const t = token;
    const mine = G.pos.side === G.side;
    const beforePos = G.pos.clone();
    const prev = G.plies[G.plies.length - 1];
    const note = K.comment({
      pos: beforePos, move, san: C.san(beforePos.clone(), move), who: mine ? 'you' : 'them', names: { opp: first(G.opp) },
      lines, ucis: ucis().concat(C.uci(move)), prevMoves: G.plies.map((p) => p.m), prevCls: prev && prev.cls, level: G.level
    });
    const ply = record(move);
    ply.note = note;
    ply.cls = note.classification.cls;
    ply.cp = (note.classification.mine.cp) * ply.side;
    ply.badge = false;
    G.lines = null; G.prefetch = null; G.confirming = null; G.hint = null;
    if (mine) movedOn();
    G.overlay = { marks: [], arrows: [], callout: null };
    selected = -1;
    showBoard(move);
    moveSound(move, ply);
    renderAll();
    save();
    await wait(300 * MOTION[prefs.motion] + 60);
    if (t !== token) return;
    ply.badge = shouldBadge(ply, mine);
    draw();
    renderStrip();
    if (checkEnd()) { speakNote(ply, mine, true); return; }
    const spoke = speakNote(ply, mine, false);
    if (extra) extra();
    if (mine) botMove(spoke); else onPlayersTurn();
  }

  function moveSound(move, ply) {
    Sound.play(G.pos.inCheck() ? 'check' : move.promo ? 'promote' : move.flag === 4 ? 'castle' : ply.captured ? 'capture' : 'move');
    Sound.buzz(ply.captured ? 18 : 10);
  }

  const shouldBadge = (ply, mine) => mine
    ? ['brilliant', 'great', 'best', 'excellent', 'book', 'inaccuracy', 'mistake', 'miss', 'blunder'].includes(ply.cls)
    : ['brilliant', 'great', 'mistake', 'miss', 'blunder'].includes(ply.cls);

  // Sage speaks about particular moves; how many is the player's choice.
  function speakNote(ply, mine, ending) {
    const n = ply.note;
    if (!n.text) return false;
    const gap = G.plies.length - G.lastTalkPly;
    const floor = prefs.talk === 'every' ? 0 : prefs.talk === 'key' ? 2 : 1;
    if (!ending && prefs.talk !== 'every') {
      if (n.priority < floor) return false;
      if (n.priority === 1 && gap < 3) return false;
      if (G.level === 'subtle' && n.priority < 2) return false;
    }
    G.lastTalkPly = G.plies.length;
    G.notes.push(ply);
    const sound = ply.cls === 'brilliant' ? 'brilliant' : n.priority >= 3 && mine && ['blunder', 'mistake'].includes(ply.cls) ? 'oops' : 'hoot';
    showNote(ply, mine, false, sound);
    return n.priority >= 3 ? 2 : 1;
  }

  // Where "play from here" would pick up for a move: before your own move, after your opponent's.
  const branchPoint = (ply) => (ply.side === G.side ? ply.idx : ply.idx + 1);
  const canBranch = (ply) => G.plies.includes(ply) && (branchPoint(ply) < G.plies.length || !!G.outcome);
  const branchLabel = (ply) => (ply.side === G.side ? 'Play differently' : 'Play from here');

  function showNote(ply, mine, asked, sound) {
    const n = ply.note;
    const num = Math.floor((ply.before.full)) + (ply.side > 0 ? '. ' : '… ');
    const actions = [];
    if (n.arrows.length || n.marks.length) actions.push({ label: 'Show me', fn: () => { G.overlay = { marks: n.marks, arrows: n.arrows, callout: null }; draw(); } });
    if (!asked && mine && !G.outcome && n.bestMove && G.level !== 'subtle' && G.plies[G.plies.length - 1] === ply) {
      actions.push({ label: 'Try again', kind: 'primary', fn: takeBack });
    }
    if (asked && canBranch(ply)) actions.push({ label: branchLabel(ply), kind: 'primary', fn: () => branch(branchPoint(ply)) });
    if (n.more) actions.push({ label: 'Why?', fn: () => { G.panel.more = n.more; if (n.bestMove && G.plies.includes(ply)) { G.overlay = { marks: [], arrows: n.arrows, callout: null }; } draw(); renderCoach(true); } });
    say({
      tag: num + ply.san, cls: n.cls === 'good' && !mine ? null : n.cls, mood: n.mood, text: noteText(ply), actions,
      // In Direct coaching the arrows are drawn straight away.
      auto: G.level === 'direct' || n.cls === 'threat', ply, asked, sound,
      passive: true, priority: n.priority, marks: n.marks, arrows: n.arrows
    });
  }

  // How long a message needs on screen to be read: slower than you'd think, with time to look at the board too.
  const readingTime = (text) => Math.max(5000, Math.min(14000, 2500 + bare(text).split(/\s+/).length * 380));
  const unread = (panel) => (panel && panel.passive ? Math.max(0, panel.until - Date.now()) : 0);

  // A message the coach volunteers (passive) never cuts off one you are still reading: it waits its turn.
  // Anything that needs a decision, or that you asked for, shows at once.
  function say(panel) {
    if (panel.passive && !panel.asked && unread(G.panel) > 0) {
      if (!G.next || (panel.priority || 0) >= (G.next.priority || 0)) G.next = panel;
      return settle();
    }
    G.next = null;
    present(panel);
  }
  function present(panel) {
    clearTimeout(G.timer);
    panel.until = Date.now() + readingTime(panel.text);
    G.panel = panel;
    if (panel.auto) { G.overlay = { marks: panel.marks, arrows: panel.arrows, callout: null }; draw(); }
    renderAll();
    renderCoach(false);
    speak(panel.text);
    if (panel.sound) Sound.play(panel.sound);
  }
  // Once the message on screen has been read: show the one waiting, or go quiet if you have already moved on.
  function settle() {
    clearTimeout(G.timer);
    if (!G.next && !(G.panel && G.panel.moved)) return;
    const game = G;
    G.timer = setTimeout(() => {
      if (game !== G || review) return;
      const next = G.next;
      G.next = null;
      if (next) return present(next);
      if (G.panel && G.panel.moved) quiet();
    }, unread(G.panel));
  }
  function quiet() {
    G.panel = null;
    G.overlay = { marks: [], arrows: [], callout: null };
    owl && owl.setMood('calm');
    renderAll();
  }
  // You've made your move: a message you've had time to read goes; one you haven't stays until you have.
  function movedOn() {
    const p = G.panel;
    if (!p) return;
    if (!p.passive || unread(p) <= 0) { G.panel = null; return; }
    p.moved = true;
    settle();
  }

  function speak(text) {
    const words = bare(text).split(/\s+/).length;
    owl && owl.say(Math.min(3800, 250 + words * 120), G && G.panel && G.panel.mood);
    if (prefs.voice && window.speechSynthesis) {
      try {
        speechSynthesis.cancel();
        const u = new SpeechSynthesisUtterance(bare(text).replace(/[★✓]/g, ''));
        Object.assign(u, coach().speech);
        speechSynthesis.speak(u);
      } catch (e) { /* voice is optional */ }
    }
  }

  function dismiss() {
    if (G.held) return;
    if (G.think) return stopThinking();
    G.hint = null;
    quiet();
    // Closing a message brings up the one that was waiting, if any.
    const next = G.next;
    G.next = null;
    if (next) present(next);
  }

  // ---- The opponent ------------------------------------------------------------------------------------------------

  function choose(lines, pos, opp) {
    const best = lines[0].cp;
    if (lines[0].mate > 0 && lines[0].mate <= 2) return lines[0].move;
    const scored = lines.filter((l) => best - l.cp < 220).map((l) => {
      let s = l.cp;
      const m = l.move, t = Math.abs(pos.b[m.from]);
      const enemyKing = pos.side > 0 ? pos.kb : pos.kw;
      const dist = Math.max(Math.abs((m.to & 7) - (enemyKing & 7)), Math.abs((m.to >> 3) - (enemyKing >> 3)));
      if (opp.bias === 'attack' && dist <= 3) s += 22;
      if (opp.bias === 'tactic' && pos.b[m.to]) s += 14;
      if (opp.bias === 'solid' && !pos.b[m.to] && t === C.PAWN) s += 8;
      if (opp.bias === 'creative' && t !== C.PAWN) s += Math.random() * 30;
      if (m.flag === 4) s += 35;
      return { m, s: s + (Math.random() - 0.5) * opp.temp * 2 };
    });
    scored.sort((a, b) => b.s - a.s);
    return scored[0].m;
  }

  async function botMove(coachSpoke) {
    const t = token;
    G.thinking = true;
    renderAll();
    const startedAt = performance.now();
    const res = await analyse(G.pos, { depth: G.opp.depth, movetime: 900 });
    if (t !== token || !res.lines.length) return;
    // A repetition or 50-move draw is claimed when the bot isn't better.
    if ((G.pos.repetitions() >= 3 || G.pos.half >= 100) && res.lines[0].cp <= 0) { G.thinking = false; return finish(0, G.pos.half >= 100 ? 'the fifty-move rule' : 'repetition'); }
    const move = choose(res.lines, G.pos, G.opp);
    // Give the player time to read what the coach just said.
    const pause = (coachSpoke === 2 ? 3200 : coachSpoke ? 2100 : 650) + Math.random() * 500;
    await wait(Math.max(0, pause - (performance.now() - startedAt)));
    if (t !== token || G.outcome) return;
    G.thinking = false;
    const beforeRisk = G.pos.clone();
    commit(move, res.lines, () => {
      const risky = G.risky;
      if (!risky) return;
      G.risky = null;
      const taken = beforeRisk.b[move.to] * G.side > 0 ? Math.abs(beforeRisk.b[move.to]) : 0;
      const punished = (risky.reason === 'piece' && taken && move.to === risky.victim) || (risky.reply && C.uci(risky.reply) === C.uci(move));
      if (!punished) return;
      const head = risky.reason === 'piece' && taken ? `${first(G.opp)} took your ${C.NAMES[taken]}.` : `${first(G.opp)} found **…${G.plies[G.plies.length - 1].san}**.`;
      say({ tag: 'That cost you', tone: 'alarm', mood: 'concerned', text: line('thatCost', { what: head }, `${head} Takebacks are on in coached games. Try that position again?`), actions: [{ label: 'Take back', kind: 'primary', fn: takeBack }, { label: 'Play on', kind: 'quiet', fn: dismiss }] });
    });
  }

  // ---- Your turn: prefetch and Think it through --------------------------------------------------------------------

  function prefetch() {
    const t = token, n = G.plies.length;
    const p = analyse(G.pos, { depth: 4, movetime: 1100, window: 600 });
    G.prefetch = p;
    p.then((r) => { if (t === token && G.plies.length === n) G.lines = r.lines; });
    return p;
  }

  async function onPlayersTurn() {
    if (!G || G.outcome || G.pos.side !== G.side) return;
    renderAll();
    const t = token, n = G.plies.length;
    const res = await prefetch();
    if (t !== token || G.plies.length !== n || !myTurn() || G.think) return;
    if (G.level === 'subtle' || G.thinkOffers >= 3 || G.plies.length - G.lastThinkPly < 10 || G.plies.length < 5) return;
    const l = res.lines;
    const critical = l.length > 1 && l[0].cp - l[1].cp >= 150 && l[0].cp > -250 && l[0].cp < 700 && !(G.pos.b[l[0].move.to] && !G.pos.attacked(l[0].move.to, -G.side));
    if (!critical || (G.panel && G.panel.tone === 'alarm')) return;
    G.thinkOffers++;
    G.lastThinkPly = G.plies.length;
    offerThink();
  }

  function offerThink() {
    say({ tag: 'Think it through', mood: 'thinking', text: line('thinkOffer', {}, 'This is an important moment. Think it through with me?'), actions: [{ label: 'Think it through', kind: 'primary', fn: startThink }, { label: 'Not now', kind: 'quiet', fn: dismiss }] });
  }

  async function startThink() {
    if (!myTurn() || G.think) return;
    const t = token;
    const lines = (await G.prefetch).lines;
    // What would the opponent do with a free move? That is the threat to scan for.
    const flipped = G.pos.clone();
    flipped.side = -flipped.side; flipped.ep = -1; flipped.rehash();
    let threat = null;
    if (!G.pos.inCheck()) {
      const loose = K.hanging(G.pos, G.side)[0];
      if (loose) threat = { target: loose.square, piece: Math.abs(loose.piece) };
    }
    if (t !== token) return;
    G.think = { step: 'scan', threat, solved: !threat, picks: [], best: lines[0], lines, okPick: null };
    G.hint = null;
    scanPanel();
  }

  function scanPanel(extra) {
    const th = G.think.threat;
    const actions = [{ label: 'Next: candidates', kind: 'primary', fn: toCandidates }, { label: 'Skip this', kind: 'quiet', fn: stopThinking }];
    if (th && !G.think.solved) actions.shift();
    const text = extra || (th ? '**Scan.** What is your opponent threatening? Tap the piece of yours that’s in danger.' : '**Scan.** Nothing of yours is loose right now. So what could you improve?');
    say({ tag: 'Think it through', step: 0, mood: 'thinking', text, actions });
  }

  function scanTap(sq) {
    const th = G.think.threat;
    if (sq === th.target) {
      G.think.solved = true;
      G.overlay = { marks: [{ square: sq, kind: 'threat' }], arrows: G.pos.attackers(sq, -G.side).map((from) => ({ from, to: sq, kind: 'threat' })), callout: null };
      Sound.play('hoot');
      scanPanel(`Yes. Your ${C.NAMES[th.piece]} on ${C.sqName(sq)} is [c]attacked[/c] and needs help.`);
      owl && owl.setMood('happy');
    } else {
      const v = G.pos.b[sq];
      toast(v * G.side > 0 ? `Your ${C.NAMES[Math.abs(v)]} on ${C.sqName(sq)} is fine. Keep looking.` : 'Tap one of your own pieces.');
    }
  }

  function toCandidates() {
    Object.assign(G.think, { step: 'candidates', picks: [], okPick: null });
    G.overlay = { marks: [], arrows: [], callout: null };
    candidatesPanel();
  }

  function candidatesPanel() {
    const picks = G.think.picks;
    const names = picks.map((m) => '**' + C.san(G.pos.clone(), m) + '**');
    const text = !picks.length ? '**Candidates.** Play up to two moves you’re considering. They won’t be made yet.'
      : picks.length === 1 ? `**Candidates.** ${names[0]} is one. Try another, or check it.` : `**Candidates.** ${names.join(' and ')}. Now check them.`;
    const actions = [];
    if (picks.length) actions.push({ label: picks.length === 1 ? 'Check it' : 'Check both', kind: 'primary', fn: checkCandidates }, { label: 'Start over', fn: toCandidates });
    actions.push({ label: 'Skip this', kind: 'quiet', fn: stopThinking });
    say({ tag: 'Think it through', step: 1, mood: 'thinking', text, actions });
  }

  function pickCandidate(m) {
    const t = G.think;
    if (t.step !== 'candidates' || t.picks.length >= 2 || t.picks.some((p) => C.uci(p) === C.uci(m))) return;
    t.picks.push(m);
    G.overlay = { marks: [], arrows: t.picks.map((p) => ({ from: p.from, to: p.to, kind: 'gold' })), callout: null };
    candidatesPanel();
  }

  function checkCandidates() {
    const t = G.think;
    t.step = 'check';
    const rows = t.picks.map((m) => {
      const line = t.lines.find((l) => C.uci(l.move) === C.uci(m));
      const loss = t.best.cp - line.cp;
      const book = K.theory(ucis().concat(C.uci(m))) && loss <= 160;
      const ok = book || loss <= 100;
      let verdict = book ? 'Main line theory' : 'Holds up';
      if (!ok) {
        const hold = K.assessHold(G.pos, m, t.lines, 'direct');
        const after = G.pos.clone(); after.make(m);
        const reply = hold && hold.reply ? '…' + C.san(after.clone(), hold.reply) : null;
        verdict = hold && hold.reason === 'piece' ? `${reply ? 'After ' + reply + ' you' : 'You'} lose the ${C.NAMES[Math.abs(hold.piece)]}`
          : hold && hold.reason === 'mate' ? 'It allows mate' : reply ? `${reply} is a strong answer` : 'There is something better';
      }
      return { san: C.san(G.pos.clone(), m), ok, verdict, loss, m };
    });
    const good = rows.filter((r) => r.ok).sort((a, b) => a.loss - b.loss)[0];
    t.okPick = good ? good.m : null;
    G.overlay = { marks: [], arrows: rows.map((r) => ({ from: r.m.from, to: r.m.to, kind: r.ok ? 'support' : 'threat' })), callout: null };
    const actions = [];
    if (good) actions.push({ label: `Play ${good.san}`, kind: 'primary', fn: playPick });
    actions.push({ label: 'Start over', fn: toCandidates }, { label: 'Skip this', kind: 'quiet', fn: stopThinking });
    say({ tag: 'Think it through', step: 2, mood: good ? 'happy' : 'concerned', rows, text: good ? '**Check.** ' + (rows.filter((r) => r.ok).length > 1 ? 'Both hold up.' : 'One of them holds up.') : '**Check.** Neither holds up yet. Look again.', actions });
  }

  function playPick() {
    const t = G.think;
    G.think = null;
    G.stats.thinks++;
    G.overlay = { marks: [], arrows: [], callout: null };
    say({ tag: 'Habit', passive: true, priority: 2, step: 3, mood: 'proud', text: line('habit', {}, 'You scanned, compared and checked before moving. [g]That’s the habit.[/g]'), actions: [{ label: 'Got it', fn: dismiss }] });
    commit(t.okPick, t.lines);
  }

  function stopThinking() {
    G.think = null;
    G.panel = null;
    G.overlay = { marks: [], arrows: [], callout: null };
    owl && owl.setMood('calm');
    renderAll();
  }

  // ---- Help --------------------------------------------------------------------------------------------------------

  async function hint() {
    if (G.held) return toast('Decide on the held move first.');
    if (G.think) return toast('You’re already thinking it through.');
    if (!myTurn()) return toast('Wait for your opponent.');
    if (G.hint) return revealHint();
    const t = token;
    const res = await (G.prefetch || prefetch());
    if (t !== token || !myTurn() || !res.lines.length) return;
    const move = res.lines[0].move;
    G.stats.hints++;
    G.hint = { move, shown: false };
    G.overlay = { marks: [], arrows: [], callout: null };
    const name = C.NAMES[Math.abs(G.pos.b[move.from])];
    say({
      tag: 'Hint', cls: 'idea', mood: 'thinking',
      text: line(G.level === 'direct' ? 'hintDirect' : 'hintAsk', { piece: name, square: C.sqName(move.from) }, G.level === 'direct' ? `Look at your ${name} on ${C.sqName(move.from)}. It has a strong move.` : `Your ${name} could do more. Where would it be happiest?`),
      actions: [{ label: 'Show the move', kind: 'primary', fn: revealHint }, { label: 'I’ll find it', kind: 'quiet', fn: dismiss }]
    });
    save();
  }

  function revealHint() {
    if (!G.hint || !myTurn()) return;
    G.hint.shown = true;
    const m = G.hint.move, pos = G.pos.clone();
    const san = C.san(pos.clone(), m);
    const captured = m.flag === 3 ? C.PAWN : Math.abs(pos.b[m.to]);
    pos.make(m);
    const why = pos.inCheck() && !pos.legal().length ? 'It’s checkmate.' : captured ? `It takes the ${C.NAMES[captured]}.` : pos.inCheck() ? 'It gives check.' : m.promo ? 'It promotes.' : m.flag === 4 ? 'It brings your king to safety.' : 'It improves your position.';
    say({ tag: 'Hint', cls: 'idea', mood: 'happy', text: `**${san}**. ${why}`, actions: [{ label: 'Got it', fn: () => { G.panel = null; renderAll(); } }] });
  }

  function takeBack() {
    if (G.confirming) { G.confirming = null; }
    if (G.outcome) return;
    if (G.held) return toast('Decide on the held move first.');
    if (G.think) return toast('Finish thinking it through first, or skip it.');
    if (!G.plies.length) return toast('Nothing to take back yet.');
    let n = G.thinking ? 1 : G.pos.side === G.side ? 2 : 1;
    // Right after your own move, the reply hasn't landed yet.
    n = Math.min(n, G.plies.length);
    if (!G.plies.slice(-n).some((p) => p.side === G.side)) return toast('Nothing of yours to take back yet.');
    token++;
    G.thinking = false; G.checking = null; G.risky = null; G.hint = null; G.prefetch = null; G.lines = null;
    const removed = G.plies.splice(G.plies.length - n, n);
    G.pos = removed[0].before.clone();
    G.notes = G.notes.filter((p) => G.plies.includes(p));
    G.panel = null; G.overlay = { marks: [], arrows: [], callout: null };
    G.stats.takebacks++;
    G.lastHoldPly = null;
    selected = -1;
    owl && owl.setMood('calm');
    showBoard(null);
    renderAll();
    save();
    toast('Position restored.');
    if (G.pos.side !== G.side) botMove(false); else onPlayersTurn();
  }

  // ---- Endings -----------------------------------------------------------------------------------------------------

  function checkEnd() {
    const s = G.pos.status();
    if (!s) return false;
    if (s === 'checkmate') finish(-G.pos.side, 'checkmate');
    else finish(0, { stalemate: 'stalemate', material: 'insufficient material', fivefold: 'fivefold repetition', seventyfive: 'the 75-move rule' }[s]);
    return true;
  }

  async function finish(winner, how) {
    if (G.outcome) return;
    token++;
    G.outcome = { winner, how, result: winner === 0 ? 'draw' : winner === G.side ? 'win' : 'loss' };
    G.thinking = false; G.held = null; G.think = null; G.checking = null; G.confirming = null; G.hint = null;
    selected = -1;
    save();
    draw();
    renderAll();
    const t = token;
    if (how === 'checkmate' && stage) stage.topple(winner > 0 ? G.pos.kb : G.pos.kw);
    else Sound.play('end');
    owl && owl.setMood(G.outcome.result === 'win' ? 'excited' : 'concerned');
    await wait(how === 'checkmate' ? 2200 : 900);
    if (t === token && G.outcome) gameOver();
  }

  // ---- Clock -------------------------------------------------------------------------------------------------------

  let lastTick = performance.now();
  setInterval(() => {
    const now = performance.now(), dt = now - lastTick;
    lastTick = now;
    if (!G || !G.clock || G.outcome || G.phase !== 'playing' || review || sheetOpen === 'home') return;
    // Each side's first move is free, and coach time is free.
    if (G.plies.length < 2 || coachBusy()) return;
    const key = G.pos.side > 0 ? 'w' : 'b';
    G.clock[key] = Math.max(0, G.clock[key] - dt);
    renderClocks();
    if (G.clock[key] === 0) finish(-G.pos.side, 'time');
  }, 100);

  const clockText = (ms) => {
    if (ms < 10000) return `0:0${Math.floor(ms / 1000)}.${Math.floor((ms % 1000) / 100)}`;
    const s = Math.ceil(ms / 1000);
    return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`;
  };

  // ---- Rendering ---------------------------------------------------------------------------------------------------

  const WORTH = [0, 1, 3, 3, 5, 9, 0];
  // What `side` has captured so far, and by how much it leads on material.
  function material(side) {
    const pos = viewPos();
    const got = G.plies.slice(0, review ? review.idx : G.plies.length).filter((p) => p.side === side && p.captured).map((p) => p.captured).sort();
    let taken = '';
    for (let t = 1; t <= 5; t++) {
      const n = got.filter((x) => x === t).length;
      if (n) taken += `<span class="grp">${`<img alt="${n} ${C.NAMES[t]}" src="${Pieces.src(-side * t)}"${side > 0 ? ' data-black' : ''}>`.repeat(n)}</span>`;
    }
    let lead = 0;
    for (let s = 0; s < 64; s++) lead += Math.sign(pos.b[s]) * side * WORTH[Math.abs(pos.b[s])];
    return taken + (lead > 0 ? `<b class="adv">+${lead}</b>` : '');
  }

  function plate(el, mine) {
    const side = mine ? G.side : -G.side;
    const o = G.opp;
    const name = mine ? 'You' : o.name;
    const sub = mine ? '1180' : G.thinking && !G.outcome ? '<span class="dots">Thinking</span>' : String(o.rating);
    const active = !G.outcome && !review && G.pos.side === side;
    el.classList.toggle('active', active);
    el.innerHTML = `<span class="face"><img alt="" src="img/portrait_${mine ? 'dana' : o.id}.webp"></span>` +
      `<span class="who"><span class="n">${name}<small>${sub}</small></span><span class="taken">${material(side)}</span></span>` +
      (G.clock && !review ? `<span class="clock" data-side="${side}">${clockText(G.clock[side > 0 ? 'w' : 'b'])}</span>` : '');
  }
  function renderClocks() {
    for (const c of app.querySelectorAll('.clock')) {
      const ms = G.clock[+c.dataset.side > 0 ? 'w' : 'b'];
      c.textContent = clockText(ms);
      c.classList.toggle('low', ms < 30000);
    }
  }

  const glyph = (p) => (p.badge && p.cls ? `<i style="--k:${K.CLASSES[p.cls].color}">${K.CLASSES[p.cls].glyph}</i>` : '');

  function renderStrip() {
    const el = $('strip');
    const cells = G.plies.map((p, i) => `<button type="button" data-ply="${i + 1}" class="mv${review && review.idx === i + 1 ? ' on' : ''}">${i % 2 === 0 ? `<u>${Math.floor(i / 2) + 1}.</u>` : ''}${p.san}${glyph(p)}</button>`);
    const held = G.held && !review ? `<span class="mv held">${C.san(G.pos.clone(), G.held.hold.move)}?</span>` : '';
    el.innerHTML = cells.join('') + held || '<span class="mv empty">Your moves appear here</span>';
    const on = el.querySelector('.on') || el.lastElementChild;
    if (on) el.scrollLeft = on.offsetLeft - el.clientWidth + on.offsetWidth + 16;
    if (getComputedStyle(el).flexWrap === 'wrap') el.scrollTop = review && on ? on.offsetTop - el.offsetTop - 30 : el.scrollHeight;
  }

  let coachKey = '';
  function renderCoach(keepAnim) {
    if (review) return renderReviewCoach();
    const b = $('bubble');
    let p = G.panel;
    if (G.confirming) {
      p = { tag: 'Confirm', text: `Play **${C.san(G.pos.clone(), G.confirming)}**?`, actions: [{ label: `Play ${C.san(G.pos.clone(), G.confirming)}`, kind: 'primary', fn: () => playerMove(G.confirming) }, { label: 'Cancel', kind: 'quiet', fn: () => { G.confirming = null; renderAll(); } }] };
    }
    b.hidden = !p;
    if (!p) { coachKey = ''; b.dataset.text = ''; if (!G.moodHeld) owl && owl.setMood(G.thinking ? 'thinking' : 'calm'); return; }
    const key = JSON.stringify([prefs.coach, p.tag, p.text, p.cls, p.step, p.more, p.actions.map((a) => a.label), p.rows && p.rows.map((r) => r.san)]);
    if (key === coachKey && !keepAnim) return;
    const sameText = b.dataset.text === p.text;
    coachKey = key;
    b.dataset.text = p.text;
    paintBubble(p, sameText);
  }

  function paintBubble(p, sameText) {
    const b = $('bubble');
    const cls = p.cls && K.CLASSES[p.cls];
    b.className = 'bubble' + (p.tone === 'alarm' ? ' alarm' : '');
    const chip = cls ? `<span class="chip" style="--k:${cls.color}"><i>${cls.glyph}</i>${cls.label}</span>` : `<span class="name">${coach().name}<small>${coach().style} coach</small></span>`;
    const steps = p.step != null ? `<div class="steps">${['Scan', 'Candidates', 'Check', 'Commit'].map((s, i) => `<span class="${i === p.step ? 'on' : i < p.step ? 'done' : ''}">${i < p.step ? '✓ ' : ''}${s}</span>`).join('')}</div>` : '';
    let w = 0;
    const words = sameText ? rich(p.text) : rich(p.text).replace(/(<[^>]+>)|([^\s<]+)/g, (m, tag, word) => tag || `<span class="w" style="animation-delay:${Math.min(w++ * 38, 1200)}ms">${word}</span>`);
    b.innerHTML = `<div class="bh">${chip}<span class="tag">${esc(p.tag || '')}</span>${p.passive ? `<button type="button" class="x" aria-label="Close">${icon('close')}</button>` : ''}</div>${steps}<p>${words}</p>` +
      (p.rows ? p.rows.map((r) => `<div class="cand ${r.ok ? 'ok' : 'no'}"><b>${r.san}</b><span>${r.ok ? '✓' : '✕'} ${esc(r.verdict)}</span></div>`).join('') : '') +
      (p.more ? `<p class="more">${rich(p.more)}</p>` : '') +
      (p.actions.some((a) => !(p.passive && a.fn === dismiss && a.label === 'Got it')) ? '<div class="acts"></div>' : '');
    const x = b.querySelector('.x');
    if (x) x.onclick = dismiss;
    const acts = b.querySelector('.acts');
    for (const a of p.actions) {
      // The close button does this already.
      if (a.fn === dismiss && a.label === 'Got it' && p.passive) continue;
      if (a.label === 'Why?' && p.more) continue;
      const el = document.createElement('button');
      el.type = 'button';
      el.className = 'btn ' + (a.kind || '');
      el.textContent = a.label;
      el.onclick = () => { Sound.unlock(); a.fn(); };
      acts.appendChild(el);
    }
  }

  function renderActions() {
    const nav = $('actions');
    const items = review
      ? [['back', 'Back', () => goReview(review.idx - 1)], [review.playing ? 'pause' : 'play', review.playing ? 'Pause' : 'Play', togglePlay], ['next', 'Next', () => goReview(review.idx + 1)],
        ['spark', 'Key', nextKey], ['branch', 'Try here', playHere], ['close', 'Done', endReview]]
      : G.outcome
        ? [['spark', 'Review', startReview], ['takeback', 'Rematch', rematch], ['branch', 'Versions', versionsSheet], ['home', 'Home', home], ['moves', 'Moves', movesSheet]]
        : [['takeback', 'Takeback', takeBack], ['hint', 'Hint', hint], ['layers', prefs.view3d ? '2D' : '3D', toggleView], ['moves', 'Moves', movesSheet]];
    const key = items.map((i) => i[1]).join();
    if (nav.dataset.key === key) { [...nav.children].forEach((b, i) => { b.onclick = items[i][2]; }); return; }
    nav.dataset.key = key;
    nav.innerHTML = '';
    for (const [ic, label, fn] of items) {
      const b = document.createElement('button');
      b.type = 'button';
      b.innerHTML = icon(ic) + `<span>${label}</span>`;
      if (label === '2D' || label === '3D') b.setAttribute('aria-label', `Switch to the ${label} board`);
      b.onclick = fn;
      nav.appendChild(b);
    }
  }

  function renderEval() {
    const bar = $('evalbar');
    bar.hidden = !(prefs.evalbar || review);
    if (bar.hidden) return;
    const cp = review ? review.cp[review.idx] : (G.plies.length ? G.plies[G.plies.length - 1].cp : 20);
    const w = K.wp(cp);
    bar.classList.toggle('flip', G.orientation < 0);
    bar.querySelector('i').style.height = w * 100 + '%';
    bar.querySelector('span').textContent = Math.abs(cp) > 90000 ? 'M' : (Math.abs(cp) / 100).toFixed(1);
  }

  function renderAll() {
    if (!G) return;
    const number = match.versions.findIndex((v) => v.id === match.current) + 1;
    $('title1').innerHTML = (match.versions.length > 1 ? `<b>Version ${number}</b>` : '') + (review ? 'Game review' : `${coach().name} · ${LEVELS.find((l) => l[0] === G.level)[1]}`);
    $('title2').textContent = K.opening(ucis().slice(0, 12)) || lastBook() || (G.plies.length ? `Move ${Math.floor(G.plies.length / 2) + 1}` : 'New game');
    plate($('plateOpp'), false);
    plate($('plateMe'), true);
    renderStrip();
    renderActions();
    renderCoach(false);
    renderEval();
    draw();
    requestAnimationFrame(measure);
  }
  function lastBook() {
    for (let n = Math.min(G.plies.length, 12); n > 1; n--) { const o = K.opening(ucis().slice(0, n)); if (o) return o; }
    return null;
  }

  // Tells the 3D camera which part of the screen is free for the board.
  function measure() {
    const z = $('zone').getBoundingClientRect(), a = app.getBoundingClientRect();
    if (stage) stage.setSafeArea({ top: z.top - a.top, bottom: a.bottom - z.bottom + (a.width >= 1000 ? 80 : 54), left: z.left - a.left + ($('evalbar').hidden ? 2 : 22), right: a.right - z.right + 2 });
    const s = Math.max(120, Math.floor(Math.min(z.width - ($('evalbar').hidden ? 0 : 40), z.height - 4)));
    $('stage2d').style.width = $('stage2d').style.height = s + 'px';
  }

  function applyPrefs() {
    store.set('cm5.prefs', prefs);
    applyAppearance();
    if (owl) owl.setLook(coach().look);
    Sound.on = prefs.sound; Sound.haptics = prefs.haptics;
    const three = prefs.view3d && !!stage;
    app.dataset.view = three ? '3d' : '2d';
    if (stage) {
      if (stage.themeName !== prefs.theme) stage.setTheme(prefs.theme);
      if (stage.setName !== prefs.pieces) stage.setPieceSet(prefs.pieces);
      stage.setCoordinates(prefs.coords);
    }
    board2d.setTheme(prefs.theme);
    board2d.setCoordinates(prefs.coords);
    if (!prefs.voice && window.speechSynthesis) speechSynthesis.cancel();
  }

  const systemLight = matchMedia('(prefers-color-scheme: light)');
  function applyAppearance() {
    const light = prefs.appearance === 'light' || (prefs.appearance === 'auto' && systemLight.matches);
    document.documentElement.dataset.theme = light ? 'light' : 'dark';
    if (stage) stage.setSurround(light ? 'light' : 'dark');
  }

  function toggleView() {
    if (!stage) return toast('The 3D stage can’t run on this device, so you’re on the 2D board.');
    prefs.view3d = !prefs.view3d;
    applyPrefs();
    $('actions').dataset.key = '';
    renderAll();
  }

  function setCamPressed(name) {
    for (const b of $('cams').querySelectorAll('[data-cam]')) if (b.dataset.cam !== 'flip') b.setAttribute('aria-pressed', String(b.dataset.cam === name));
  }

  function flip() {
    G.orientation = -G.orientation;
    if (stage) stage.setFlipped(G.orientation < 0, 'player');
    board2d.setFlipped(G.orientation < 0);
    setCamPressed('player');
    renderAll();
  }

  let toastTimer = 0;
  function toast(text) {
    const t = $('toast');
    t.textContent = text;
    t.hidden = false;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => { t.hidden = true; }, 2400);
  }

  // ---- Sheets ------------------------------------------------------------------------------------------------------

  function sheet(name, html, { full = false, dismissable = true } = {}) {
    closeSheet();
    sheetOpen = name;
    const layer = $('layer');
    layer.innerHTML = full ? `<div class="screen ${name}" role="dialog" aria-modal="true">${html}</div>` : `<div class="scrim"></div><div class="sheet ${name}" role="dialog" aria-modal="true">${html}</div>`;
    paintIcons(layer);
    const sc = layer.querySelector('.scrim');
    if (sc && dismissable) sc.onclick = closeSheet;
    return layer.lastElementChild;
  }
  function closeSheet() { sheetOpen = null; $('layer').innerHTML = ''; }
  const on = (root, sel, fn) => root.querySelectorAll(sel).forEach((el) => { el.onclick = () => { Sound.unlock(); fn(el); }; });

  const row = (act, ic, label, sub) => `<button type="button" class="row" data-do="${act}">${icon(ic)}<span>${label}${sub ? `<small>${sub}</small>` : ''}</span></button>`;

  function menu() {
    const claim = myTurn() && (G.pos.repetitions() >= 3 || G.pos.half >= 100);
    const game = (G.outcome ? '' : (claim ? row('claim', 'draw', 'Claim a draw') : '') + row('draw', 'draw', 'Offer a draw') + row('resign', 'resign', 'Resign')) +
      (G.plies.length > 1 && !review ? row('review', 'play', 'Review this game', 'Step through it move by move') : '') +
      (match.versions.length > 1 ? row('versions', 'branch', 'Versions', `${match.versions.length} lines saved`) : '') +
      row('flip', 'flip', 'Flip board') + row('new', 'home', 'New game', 'Choose an opponent and a coach');
    const s = sheet('menu', `<h2>Game</h2><div class="group">${game}</div>
      <h3>Try a moment</h3>
      <div class="group">${row('m1', 'spark', 'A brilliant move', 'You’re White. Find the sacrifice.')}${row('m2', 'spark', 'A held move', 'Try moving your f3 knight to d4.')}${row('m3', 'spark', 'Think it through', 'Scan, compare, check, commit.')}</div>
      <button type="button" class="btn big quiet" data-do="close">Close</button>`);
    const acts = {
      close: closeSheet, flip: () => { closeSheet(); flip(); }, new: home, versions: versionsSheet,
      review: () => { closeSheet(); startReview(); },
      draw: () => { closeSheet(); offerDraw(); }, claim: () => { closeSheet(); finish(0, 'repetition'); },
      resign: confirmResign, m1: () => moment('brilliant'), m2: () => moment('held'), m3: () => moment('think')
    };
    on(s, '[data-do]', (el) => acts[el.dataset.do]());
  }

  async function offerDraw() {
    if (!myTurn()) return toast('Offer it on your turn.');
    if (G.plies.length - G.lastDrawPly < 20) return toast(`${first(G.opp)} declined. Play on a little first.`);
    G.lastDrawPly = G.plies.length;
    const t = token;
    const res = await (G.prefetch || prefetch());
    if (t !== token) return;
    const mine = res.lines[0] ? res.lines[0].cp : 0;
    if (mine >= 150 || (Math.abs(mine) <= 25 && G.plies.length >= 60)) finish(0, 'agreement');
    else toast(`${first(G.opp)} declined the draw.`);
  }

  function confirmResign() {
    const s = sheet('confirm', `<h2>Resign this game?</h2><p>${first(G.opp)} wins and the game is saved to your history.</p>
      <button type="button" class="btn big primary" data-do="yes">Resign</button><button type="button" class="btn big quiet" data-do="no">Keep playing</button>`);
    on(s, '[data-do]', (el) => { closeSheet(); if (el.dataset.do === 'yes') finish(-G.side, 'resignation'); });
  }

  function choosePromotion(options) {
    const s = sheet('promo', `<h2>Promote to</h2><div class="promos">${[5, 4, 3, 2].map((t) => `<button type="button" data-p="${t}" aria-label="${C.NAMES[t]}"><img alt="" src="${Pieces.src(G.side * t)}"></button>`).join('')}</div>`);
    on(s, '[data-p]', (el) => { closeSheet(); chose(options.find((m) => m.promo === +el.dataset.p)); });
    draw();
  }

  function movesSheet() {
    const rows = [];
    for (let i = 0; i < G.plies.length; i += 2) {
      const cell = (j) => (G.plies[j] ? `<button type="button" data-ply="${j + 1}">${G.plies[j].san}${glyph(G.plies[j])}</button>` : '<span></span>');
      rows.push(`<div class="mr"><u>${i / 2 + 1}.</u>${cell(i)}${cell(i + 1)}</div>`);
    }
    const s = sheet('moves', `<h2>Moves</h2><div class="mlist">${rows.join('') || '<p>No moves yet.</p>'}</div>
      <p class="mnote" id="mnote">Tap a move to read ${coach().name}’s note, or to play differently from there.</p>
      <button type="button" class="btn big primary" id="mbranch" hidden></button>
      ${G.plies.length > 1 ? '<button type="button" class="btn big" data-do="review">Review this game</button>' : ''}
      <button type="button" class="btn big quiet" data-do="close">Close</button>`);
    on(s, '[data-do]', (el) => { closeSheet(); if (el.dataset.do === 'review') startReview(); });
    on(s, '[data-ply]', (el) => {
      const p = G.plies[+el.dataset.ply - 1];
      s.querySelectorAll('[data-ply]').forEach((b) => b.classList.toggle('on', b === el));
      $('mnote').innerHTML = `<b>${p.san}</b> · ${K.CLASSES[p.cls] ? K.CLASSES[p.cls].label : 'Not judged yet'}<br>${rich(noteText(p) || 'A quiet move.')}`;
      const b = $('mbranch');
      b.hidden = !canBranch(p);
      b.textContent = `${branchLabel(p)} · move ${Math.floor(p.idx / 2) + 1}`;
      b.onclick = () => { closeSheet(); branch(branchPoint(p)); };
    });
  }

  const coachCards = () => `<div class="coaches">${Voices.COACHES.map((c) => `<button type="button" class="ocard" data-coach="${c.id}" aria-pressed="${prefs.coach === c.id}">${portraits[c.id] ? `<img alt="" src="${portraits[c.id]}">` : ''}<b>${c.name}</b><small>${c.style}</small></button>`).join('')}</div>
    <p class="sample" data-sample>${coachSample(prefs.coach)}</p>`;
  const coachSample = (id) => `${Voices.byId(id).blurb} “${esc(bare(Voices.line(id, 'hello', {}, '')))}”`;
  function bindCoaches(s) {
    on(s, '[data-coach]', (el) => {
      prefs.coach = el.dataset.coach;
      s.querySelectorAll('[data-coach]').forEach((b) => b.setAttribute('aria-pressed', String(b === el)));
      s.querySelector('[data-sample]').innerHTML = coachSample(prefs.coach);
      applyPrefs();
      coachKey = '';
      const open = G.panel;
      if (open && open.ply) showNote(open.ply, open.ply.side === G.side, open.asked);
      else if (open && open.tag === 'Hello') G.panel = null;
      renderAll();
      speak(Voices.line(prefs.coach, 'hello', {}, ''));
    });
  }

  const seg = (name, options, value) => `<div class="seg" data-seg="${name}">${options.map(([v, l]) => `<button type="button" data-v="${v}" aria-pressed="${String(v) === String(value)}">${l}</button>`).join('')}</div>`;
  const sw = (name, label, sub, value) => `<button type="button" class="sw" data-sw="${name}" role="switch" aria-checked="${value}"><span>${label}${sub ? `<small>${sub}</small>` : ''}</span><i></i></button>`;

  function lookSheet() {
    const s = sheet('look', `<h2>Board and coach</h2>
      <h3>Coach</h3>${coachCards()}
      <h3>Appearance</h3>${seg('appearance', [['auto', 'Auto'], ['light', 'Light'], ['dark', 'Dark']], prefs.appearance)}
      <h3>Board</h3>${seg('view3d', [['1', '3D stage'], ['0', '2D classic']], prefs.view3d ? '1' : '0')}
      <div class="themes" data-seg="theme">${THEME_LIST.map(([v, l]) => `<button type="button" data-v="${v}" aria-pressed="${prefs.theme === v}"><i class="sw-${v}"></i>${l}</button>`).join('')}</div>
      <h3>3D pieces</h3>${seg('pieces', [['classic', 'Ivory & obsidian'], ['wood', 'Boxwood & rosewood']], prefs.pieces)}
      <h3>How much ${coach().name} says</h3>${seg('talk', [['key', 'Key moves'], ['moments', 'Moments'], ['every', 'Every move']], prefs.talk)}
      <h3>Guidance</h3>${seg('level', LEVELS, G.level)}
      <h3>Motion</h3>${seg('motion', [['natural', 'Natural'], ['relaxed', 'Relaxed'], ['fast', 'Fast'], ['off', 'Off']], prefs.motion)}
      ${sw('voice', 'Coach speaks aloud', 'Uses your device’s voice', prefs.voice)}${sw('evalbar', 'Evaluation bar', 'Who stands better, live', prefs.evalbar)}
      ${sw('legal', 'Show legal moves', '', prefs.legal)}${sw('coords', 'Coordinates', '', prefs.coords)}${sw('confirm', 'Confirm moves', '', prefs.confirm)}
      ${sw('sound', 'Sounds', '', prefs.sound)}${sw('haptics', 'Haptics', '', prefs.haptics)}
      <button type="button" class="btn big quiet" data-do="close">Done</button>`);
    on(s, '[data-do]', closeSheet);
    bindCoaches(s);
    on(s, '[data-v]', (el) => {
      const group = el.parentElement.dataset.seg;
      el.parentElement.querySelectorAll('button').forEach((b) => b.setAttribute('aria-pressed', String(b === el)));
      if (group === 'level') { G.level = el.dataset.v; save(); }
      else if (group === 'view3d') { if (!stage && el.dataset.v === '1') return toast('The 3D stage can’t run on this device.'); prefs.view3d = el.dataset.v === '1'; }
      else prefs[group] = el.dataset.v;
      applyPrefs(); $('actions').dataset.key = ''; renderAll();
    });
    on(s, '[data-sw]', (el) => {
      const k = el.dataset.sw;
      prefs[k] = !prefs[k];
      el.setAttribute('aria-checked', String(prefs[k]));
      applyPrefs(); renderAll();
      if (k === 'voice' && prefs.voice) speak('Hello. I’ll read my notes aloud.');
    });
  }

  // ---- Home, versus, game over ------------------------------------------------------------------------------------

  const pick = Object.assign({ opp: 'marco', level: 'guided', tc: 2, side: 'white' }, store.get('cm5.pick') || {});

  function home() {
    stopPlaying();
    const saved = store.get('cm5.match');
    const s = sheet('home', `<div class="hwrap"><h1>Play</h1>
      <h3>Opponent</h3><div class="opps">${OPPONENTS.map((o) => `<button type="button" class="ocard" data-o="${o.id}" aria-pressed="${pick.opp === o.id}"><img alt="" src="img/portrait_${o.id}.webp"><b>${first(o)}</b><small>${o.rating}</small><small>${o.style.replace('The ', '')}</small></button>`).join('')}</div>
      <h3>Coach</h3>${coachCards()}
      <h3>Guidance</h3>${seg('level', LEVELS, pick.level)}
      <h3>Clock</h3>${seg('tc', TC.map((t, i) => [i, t[0]]), pick.tc)}
      <h3>Play as</h3>${seg('side', [['white', 'White'], ['random', 'Random'], ['black', 'Black']], pick.side)}
      <button type="button" class="btn big primary" data-do="play">Play</button>
      ${saved ? '<button type="button" class="btn big" data-do="resume">Open your last game</button>' : ''}
      ${G && started() ? '<button type="button" class="btn big quiet" data-do="back">Back to the board</button>' : ''}</div>`, { full: true });
    bindCoaches(s);
    on(s, '[data-o]', (el) => { pick.opp = el.dataset.o; s.querySelectorAll('[data-o]').forEach((b) => b.setAttribute('aria-pressed', String(b === el))); });
    on(s, '[data-v]', (el) => {
      const g = el.parentElement.dataset.seg;
      pick[g] = g === 'tc' ? +el.dataset.v : el.dataset.v;
      el.parentElement.querySelectorAll('button').forEach((b) => b.setAttribute('aria-pressed', String(b === el)));
    });
    on(s, '[data-do]', (el) => {
      if (el.dataset.do === 'play') { store.set('cm5.pick', pick); begin(pick); }
      else if (el.dataset.do === 'resume') resume(saved);
      else closeSheet();
    });
  }

  async function begin(o) {
    newMatch(o);
    G.phase = 'versus';
    renderAll();
    const t = token;
    sheet('versus', `<div class="vs-p me"><img alt="" src="img/portrait_dana.webp"><h2>You</h2><small>1180</small></div>
      <div class="vs-word">versus</div>
      <div class="vs-p them"><img alt="" src="img/portrait_${G.opp.id}.webp"><h2>${G.opp.name}</h2><small>${G.opp.rating} · ${G.opp.style}</small></div>
      <p>${coach().name} is coaching · ${LEVELS.find((l) => l[0] === G.level)[1]} · ${TC[G.tc][0]} · You play ${G.side > 0 ? 'White' : 'Black'}</p>`, { full: true });
    await wait(1900);
    if (t !== token) return;
    closeSheet();
    G.phase = 'playing';
    greet();
    if (G.pos.side !== G.side) botMove(false); else onPlayersTurn();
  }

  function greet() {
    say({
      tag: 'Hello', passive: true, asked: true, mood: 'happy', text: line('hello', {}, ''),
      actions: [{ label: 'Show me one', fn: () => moment('brilliant') }, { label: 'Got it', kind: 'quiet', fn: dismiss }]
    });
  }

  function resume(saved) {
    closeSheet();
    match = { versions: saved.versions, current: saved.current };
    plyCache.clear();
    openVersion(saved);
    say({ tag: '', passive: true, asked: true, mood: 'happy', text: line('welcome', { them: first(G.opp) }, ''), actions: [{ label: 'Got it', fn: dismiss }] });
    takeTurn();
  }

  // Puts the current version on the board.
  function openVersion(meta, plies) {
    const v = curVersion();
    newGame({ opp: meta.opp, level: meta.level, side: meta.side, tc: v.tc != null ? v.tc : 0, moves: v.moves, plies: plies || plyCache.get(v.id), stats: v.stats, clock: v.clock, outcome: v.outcome });
    renderAll();
  }
  const meta = () => ({ opp: G.opp.id, level: G.level, side: G.side < 0 ? 'black' : 'white' });
  function takeTurn() {
    if (G.outcome || checkEnd()) return;
    if (G.pos.side !== G.side) botMove(false); else onPlayersTurn();
  }

  // ---- Versions ------------------------------------------------------------------------------------------------------

  // A "what if" that was opened and never moved in isn't worth keeping.
  function prune(v) {
    if (!v || v.parent == null || v.moves.length > v.from) return;
    match.versions = match.versions.filter((x) => x !== v);
    match.versions.forEach((x) => { if (x.parent === v.id) x.parent = v.parent; });
    plyCache.delete(v.id);
  }

  // Starts a new version from after `k` plies of the current line, optionally with your new move.
  async function branch(k, move) {
    if (G.held) return toast('Decide on the held move first.');
    stopPlaying();
    const pos = G.plies[k] ? G.plies[k].before : G.pos;
    if (pos.status()) return toast('The game is over in this position. Go back a move.');
    snapshot();
    const base = curVersion();
    const plies = G.plies.slice(0, k);
    const v = {
      id: Math.max(...match.versions.map((x) => x.id)) + 1, parent: base.id, from: k, was: base.san[k] || null,
      moves: base.moves.slice(0, k), san: base.san.slice(0, k), tc: 0, stats: { ...base.stats }, clock: null, outcome: null, cp: null
    };
    const settings = meta();
    match.versions.push(v);
    match.current = v.id;
    prune(base);
    closeSheet();
    openVersion(settings, plies);
    const t = token;
    save();
    say({ tag: 'New version', passive: true, asked: true, mood: 'happy', text: line('branch', {}, ''), actions: [{ label: 'Got it', fn: dismiss }] });
    toast(base.tc ? 'New version saved. The clock is off while you explore.' : 'New version saved.');
    if (!move) return takeTurn();
    G.checking = move;
    renderAll();
    const res = await prefetch();
    if (t !== token) return;
    G.checking = null;
    commit(move, res.lines);
  }

  function switchTo(id) {
    closeSheet();
    if (id === match.current) return;
    stopPlaying();
    snapshot();
    const settings = meta(), leaving = curVersion();
    match.current = id;
    prune(leaving);
    openVersion(settings);
    save();
    say({ tag: versionLabel(curVersion()), passive: true, asked: true, mood: 'calm', text: line(G.outcome ? 'over' : 'idle', {}, ''), actions: [{ label: 'Got it', fn: dismiss }] });
    takeTurn();
  }

  function removeVersion(id) {
    const v = match.versions.find((x) => x.id === id);
    if (!v || id === match.current) return;
    match.versions = match.versions.filter((x) => x !== v);
    match.versions.forEach((x) => { if (x.parent === id) x.parent = v.parent; });
    plyCache.delete(id);
    save();
  }

  function versionLabel(v) {
    if (v.parent == null) return 'Original game';
    const no = `${Math.floor(v.from / 2) + 1}${v.from % 2 ? '…' : '.'}`;
    const now = v.san[v.from];
    return now && v.was && now !== v.was ? `${no} ${now} instead of ${v.was}` : `From move ${Math.floor(v.from / 2) + 1}`;
  }
  function versionStatus(v) {
    const moves = `${Math.ceil(v.moves.length / 2)} moves`;
    if (v.outcome) return `${{ win: 'You won', loss: 'You lost', draw: 'Draw' }[v.outcome.result]} · ${moves}`;
    const lead = v.cp == null ? 0 : (v.cp * G.side) / 100;
    const who = Math.abs(lead) < 0.5 ? 'even' : Math.abs(lead) > 900 ? (lead > 0 ? 'you’re mating' : 'you’re getting mated') : `${lead > 0 ? 'you' : first(G.opp)} +${Math.abs(lead).toFixed(1)}`;
    return `In progress · ${moves} · ${who}`;
  }

  function versionsSheet() {
    stopPlaying();
    snapshot();
    const items = match.versions.map((v, i) => `<div class="ver${v.id === match.current ? ' now' : ''}">
        <button type="button" data-ver="${v.id}"><b>Version ${i + 1}</b><span>${esc(versionLabel(v))}</span><small>${esc(versionStatus(v))}</small></button>
        ${v.id === match.current ? '' : `<button type="button" class="del" data-del="${v.id}" aria-label="Delete version ${i + 1}">${icon('trash')}</button>`}</div>`).join('');
    const s = sheet('versions', `<h2>Versions</h2><p>Play differently from any move. Every line you try is kept here.</p><div class="vers">${items}</div>
      <button type="button" class="btn big quiet" data-do="close">Done</button>`);
    on(s, '[data-do]', closeSheet);
    on(s, '[data-ver]', (el) => switchTo(+el.dataset.ver));
    on(s, '[data-del]', (el) => { removeVersion(+el.dataset.del); versionsSheet(); renderAll(); });
  }

  const MOMENTS = {
    brilliant: { moves: 'e2e4 e7e5 g1f3 d7d6 f1c4 c8g4 b1c3 g7g6', text: 'Black’s bishop pins your knight to your queen. [g]Or does it?[/g] There’s a brilliant move here.' },
    held: { moves: 'e2e4 e7e5 g1f3 b8c6 f1c4 f8c5 c2c3 g8f6 d2d3 d7d6 e1g1 e8g8', text: 'Try moving your knight from f3 to d4, and watch what I do before it lands.' },
    think: { moves: 'e2e4 e7e5 g1f3 b8c6 f1b5 a7a6', text: 'Black just played …a6. This is an important moment. Think it through with me?' }
  };
  function moment(name) {
    closeSheet();
    const m = MOMENTS[name];
    newMatch({ opp: pick.opp, level: name === 'think' ? 'guided' : G.level, tc: 0, side: 'white', moves: m.moves.split(' ') });
    G.lastThinkPly = 100;
    renderAll();
    const actions = name === 'think' ? [{ label: 'Think it through', kind: 'primary', fn: startThink }, { label: 'Not now', kind: 'quiet', fn: dismiss }] : [{ label: 'Got it', fn: dismiss }];
    say({ tag: 'Try this', passive: true, asked: true, cls: 'chance', mood: 'thinking', text: m.text, actions });
    onPlayersTurn();
  }

  function rematch() { begin({ opp: G.opp.id, level: G.level, tc: G.tc, side: G.side < 0 ? 'black' : 'white' }); }

  function lesson() {
    const s = G.stats;
    const bad = G.plies.find((p) => p.side === G.side && (p.cls === 'blunder' || p.cls === 'mistake'));
    if (s.anyway) return 'When I hold a move, take the second look. It costs a few seconds and saves pieces.';
    if (s.reconsidered) return 'You reconsidered when it mattered. Ask “what attacks this square?” before every move and you won’t need me to.';
    if (s.thinks) return 'Scan, compare, check, commit. You did it once; make it the routine at every sharp moment.';
    if (bad) return `Move ${bad.before.full}, ${bad.san}, was the turning point. Check what your opponent can capture before you let go.`;
    return 'You kept your pieces protected. Next, aim to finish developing within the first ten moves.';
  }

  const accuracy = (side) => {
    const list = G.plies.filter((p) => p.side === side && p.note);
    if (!list.length) return null;
    const sum = list.reduce((a, p) => a + Math.max(0, Math.min(100, 103.17 * Math.exp(-0.04354 * p.note.classification.loss * 100) - 3.17)), 0);
    return Math.round(sum / list.length);
  };

  function gameOver() {
    const o = G.outcome, opp = G.opp;
    const title = o.result === 'win' ? 'You won' : o.result === 'loss' ? `${first(opp)} wins` : 'Draw';
    const acc = accuracy(G.side);
    const s = sheet('over', `<div class="hwrap">
      <div class="pair ${o.result}"><img class="a" alt="" src="img/portrait_dana.webp"><img class="b" alt="" src="img/portrait_${opp.id}.webp"></div>
      <h1>${title}</h1><p class="lead">by ${o.how} · move ${Math.ceil(G.plies.length / 2)} · coached, unrated</p>
      <blockquote><img alt="" src="img/portrait_${opp.id}.webp">“${opp.quote[o.result]}”</blockquote>
      <div class="card"><h3>One thing from this game</h3><p>${esc(lesson())}</p></div>
      <div class="stats"><div><b>${acc == null ? '–' : acc}</b><span>Accuracy</span></div><div><b>${Math.ceil(G.plies.length / 2)}</b><span>Moves</span></div><div><b>${G.stats.held}</b><span>Held moves</span></div><div><b>${G.stats.hints}</b><span>Hints</span></div></div>
      <button type="button" class="btn big primary" data-do="review">Review the game</button>
      <div class="two"><button type="button" class="btn big" data-do="rematch">Rematch</button><button type="button" class="btn big" data-do="new">New opponent</button></div>
      <button type="button" class="btn big quiet" data-do="board">Back to the board</button></div>`, { full: true });
    on(s, '[data-do]', (el) => ({ review: startReview, rematch, new: home, board: closeSheet }[el.dataset.do])());
  }

  // ---- Review ------------------------------------------------------------------------------------------------------

  function startReview() {
    if (G.plies.length < 2) return toast('This game is too short to review.');
    if (G.held) return toast('Decide on the held move first.');
    if (G.checking) return toast('One moment.');
    closeSheet();
    if (G.think) stopThinking();
    // The opponent waits while you look back.
    if (G.thinking) { token++; G.thinking = false; }
    G.confirming = null; G.hint = null;
    selected = -1;
    const positions = [...G.plies.map((p) => p.before), G.pos];
    const cp = [20, ...G.plies.map((p) => (p.cp == null ? 20 : p.cp))];
    review = { idx: 0, positions, cp, playing: false, timer: 0, overlay: { marks: [], arrows: [], callout: null } };
    // Moves restored from a saved game were never judged; judge them as the review opens.
    judgeMissing();
    app.dataset.mode = 'review';
    $('actions').dataset.key = '';
    showBoard(null);
    goReview(0);
  }

  async function judgeMissing() {
    const r = review;
    for (let i = 0; i < G.plies.length; i++) {
      const p = G.plies[i];
      if (p.note) continue;
      const res = await analyse(p.before, { depth: 3, movetime: 500 });
      if (review !== r) return;
      p.note = K.comment({ pos: p.before, move: p.m, san: p.san, who: p.side === G.side ? 'you' : 'them', names: { opp: first(G.opp) }, lines: res.lines, ucis: ucis().slice(0, i + 1), prevMoves: G.plies.slice(0, i).map((x) => x.m), prevCls: i ? G.plies[i - 1].cls : null, level: G.level });
      p.cls = p.note.classification.cls;
      p.cp = p.note.classification.mine.cp * p.side;
      r.cp[i + 1] = p.cp;
      p.badge = shouldBadge(p, p.side === G.side);
      renderGraph();
      if (r.idx === 0 || r.idx === i + 1) renderReview();
    }
  }

  function goReview(i, auto) {
    if (!review) return;
    if (!auto) stopPlaying();
    selected = -1;
    const n = Math.max(0, Math.min(G.plies.length, i));
    const step = n === review.idx + 1;
    review.idx = n;
    const p = G.plies[n - 1];
    review.overlay = { marks: [], arrows: [], callout: null };
    if (p && p.note && p.note.bestMove) review.overlay.arrows = [{ from: p.note.bestMove.from, to: p.note.bestMove.to, kind: 'support' }];
    showBoard(step ? p.m : null);
    if (step) moveSoundReview(p);
    renderReview();
  }
  const moveSoundReview = (p) => Sound.play(p.captured ? 'capture' : p.m.flag === 4 ? 'castle' : 'move');

  function nextKey() {
    const key = ['brilliant', 'great', 'mistake', 'miss', 'blunder', 'inaccuracy'];
    for (let k = 1; k <= G.plies.length; k++) {
      const i = (review.idx + k - 1) % G.plies.length;
      const p = G.plies[i];
      if (key.includes(p.cls) || (p.note && p.note.priority >= 2)) return goReview(i + 1);
    }
    toast('No key moments in this one. A steady game.');
  }

  function stopPlaying() {
    if (!review || !review.playing) return;
    review.playing = false;
    clearTimeout(review.timer);
    renderActions();
  }
  // Plays the game through one move at a time, leaving time to read each note.
  function togglePlay() {
    if (review.playing) return stopPlaying();
    if (review.idx >= G.plies.length) goReview(0, true);
    review.playing = true;
    renderActions();
    const step = () => {
      if (!review || !review.playing) return;
      goReview(review.idx + 1, true);
      if (review.idx >= G.plies.length) return stopPlaying();
      const words = $('bubble').textContent.split(/\s+/).length;
      review.timer = setTimeout(step, Math.max(3500, Math.min(12000, words * 420)));
    };
    review.timer = setTimeout(step, 500);
  }
  // Leaves the review and carries on playing from the position on screen.
  function playHere() {
    const k = review.idx;
    if (k === G.plies.length && !G.outcome) return endReview();
    if (review.positions[k].status()) return toast('The game is over in this position. Go back a move.');
    branch(k);
  }

  function renderReview() {
    renderAll();
    renderGraph();
  }

  function renderReviewCoach() {
    const i = review.idx, p = G.plies[i - 1];
    let panel;
    if (!p) {
      const count = (side, cls) => G.plies.filter((x) => x.side === side && x.cls === cls).length;
      const cells = ['brilliant', 'great', 'best', 'inaccuracy', 'mistake', 'blunder'].map((c) => `<span style="--k:${K.CLASSES[c].color}"><b>${count(G.side, c)}</b><i>${K.CLASSES[c].glyph}</i>${K.CLASSES[c].label.replace(' move', '')}<b>${count(-G.side, c)}</b></span>`).join('');
      panel = { tag: 'Game report', text: line('report', { you: accuracy(G.side) ?? '–', their: accuracy(-G.side) ?? '–', them: first(G.opp) }, ''), actions: [{ label: 'Step by step', kind: 'primary', fn: () => goReview(1) }, { label: 'Key moments', fn: nextKey }], mood: 'happy' };
      paintBubble(panel, false);
      $('bubble').querySelector('p').insertAdjacentHTML('afterend', `<div class="tally">${cells}</div>`);
    } else {
      const n = p.note;
      const mine = p.side === G.side;
      panel = {
        tag: `${p.before.full}${p.side > 0 ? '.' : '…'} ${p.san}`, cls: !n ? p.cls : n.cls === 'good' && !mine ? null : n.cls, mood: n ? n.mood : 'calm',
        text: !n ? 'Looking at this one…' : noteText(p) || `${mine ? 'You play' : first(G.opp) + ' plays'} **${p.san}**.`,
        more: n && ['inaccuracy', 'mistake', 'blunder', 'miss', 'brilliant', 'great'].includes(p.cls) ? n.more : '', actions: []
      };
      // Offer a second try wherever you were the one to move.
      if (mine && !p.before.status()) panel.actions.push({ label: 'Try a different move', fn: () => { goReview(p.idx); toast('Move a piece to try another line.'); } });
      paintBubble(panel, false);
    }
    owl && owl.say(Math.min(2600, 300 + bare(panel.text).split(/\s+/).length * 100), panel.mood);
  }

  function renderGraph() {
    const g = $('graph');
    g.hidden = !review;
    if (!review) return;
    const n = review.cp.length, W = 1000, H = 100;
    const x = (i) => (i / Math.max(1, n - 1)) * W, y = (cp) => H - K.wp(cp) * H;
    const path = review.cp.map((c, i) => `${i ? 'L' : 'M'}${x(i).toFixed(1)} ${y(c).toFixed(1)}`).join('');
    const dots = G.plies.map((p, i) => (['brilliant', 'great', 'mistake', 'miss', 'blunder'].includes(p.cls) ? `<i style="left:${x(i + 1) / 10}%;top:${y(review.cp[i + 1])}%;background:${K.CLASSES[p.cls].color}"></i>` : '')).join('');
    g.innerHTML = `<svg viewBox="0 0 ${W} ${H}" preserveAspectRatio="none" role="img" aria-label="Who stood better through the game"><path d="${path}L${W} ${H}L0 ${H}Z" fill="#f1f1ee"/><path d="M0 ${H / 2}H${W}" stroke="rgba(128,128,134,.7)" stroke-width="1" vector-effect="non-scaling-stroke"/></svg>${dots}<u style="left:${x(review.idx) / 10}%"></u>`;
    g.onclick = (e) => { const r = g.getBoundingClientRect(); goReview(Math.round(((e.clientX - r.left) / r.width) * (n - 1))); };
  }

  function leaveReview() {
    clearTimeout(review.timer);
    review = null;
    app.dataset.mode = 'play';
    $('actions').dataset.key = '';
    $('graph').hidden = true;
    coachKey = '';
    $('bubble').dataset.text = '';
  }
  function endReview() {
    selected = -1;
    leaveReview();
    showBoard(null);
    renderAll();
    if (!G.outcome) takeTurn();
  }

  // ---- Wiring ------------------------------------------------------------------------------------------------------

  function init() {
    paintIcons(app);
    board2d = new Board2D($('stage2d'), boardEvents);
    try { stage = new Stage3D($('stage3d'), boardEvents); } catch (e) { stage = null; prefs.view3d = false; $('stage3d').innerHTML = ''; }
    try {
      owl = new Owl(coach().look);
      for (const c of Voices.COACHES) portraits[c.id] = owl.portrait(c.look);
      owl.mount($('owlSlot'));
    } catch (e) { owl = null; $('owlSlot').textContent = '🦉'; }
    systemLight.addEventListener('change', applyAppearance);

    app.addEventListener('click', (e) => {
      const act = e.target.closest('[data-act]');
      if (act) {
        Sound.unlock();
        const a = act.dataset.act;
        if (a === 'menu') menu();
        else if (a === 'look') lookSheet();
        else if (a === 'title') { if (match.versions.length > 1) versionsSheet(); else lookSheet(); }
        else if (a === 'leave') { save(); home(); }
        else if (a === 'owl') { if (review) return; if (G.panel) { owl && owl.say(1200); speak(G.panel.text); } else if (G.notes.length) showNote(G.notes[G.notes.length - 1], G.notes[G.notes.length - 1].side === G.side, true); else if (myTurn()) hint(); else owl && owl.say(600, 'happy'); }
      }
      const cam = e.target.closest('[data-cam]');
      if (cam && stage) {
        Sound.unlock();
        if (cam.dataset.cam === 'flip') flip(); else { stage.setPreset(cam.dataset.cam); setCamPressed(cam.dataset.cam); }
      }
    });
    $('strip').addEventListener('click', (e) => {
      const b = e.target.closest('[data-ply]');
      if (!b) return;
      if (review) return goReview(+b.dataset.ply);
      const p = G.plies[+b.dataset.ply - 1];
      if (G.held || G.think) return;
      if (p.note) showNote(p, p.side === G.side, true);
      else if (canBranch(p)) say({ tag: p.san, passive: true, asked: true, mood: 'calm', text: `**${p.san}**. Want to see what happens if this goes another way?`, actions: [{ label: branchLabel(p), kind: 'primary', fn: () => branch(branchPoint(p)) }, { label: 'Keep playing', kind: 'quiet', fn: dismiss }] });
    });
    addEventListener('keydown', (e) => {
      if (e.key === 'Escape') closeSheet();
      if (!review) return;
      if (e.key === 'ArrowRight') goReview(review.idx + 1);
      if (e.key === 'ArrowLeft') goReview(review.idx - 1);
      if (e.key === ' ' && e.target === document.body) { e.preventDefault(); togglePlay(); }
    });
    new ResizeObserver(() => measure()).observe($('zone'));
    addEventListener('resize', measure);

    const saved = store.get('cm5.match');
    if (saved && saved.versions) {
      match = { versions: saved.versions, current: saved.current };
      applyPrefs();
      resume(saved);
    } else {
      newMatch({ opp: pick.opp, level: pick.level, tc: pick.tc, side: 'white' });
      applyPrefs();
      renderAll();
      greet();
      onPlayersTurn();
    }
  }

  init();
})();
