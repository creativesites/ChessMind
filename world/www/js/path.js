// The learning path (Pawn to Champion), the daily three, and the "three moments" review. All three are lists of positions that
// the match board plays one after another; this file decides which positions, and what finishing them is worth.
import { PUZZLES } from './puzzles.js';
import * as T from './teach.js';
import { keep, ask } from './match.js';
import { Sound } from './kit.js';

const C = self.Chess, NEED = 8, DAILY = 3;
export const RANKS = ['Pawn', 'Knight', 'Bishop', 'Rook', 'Queen', 'King', 'Champion'];
/** Each stage: a short lesson on the board, puzzles to solve, then a real game with one thing to prove.
 *  `skill` indexes the skill trees; `hat` is what finishing the stage gives you. */
export const STAGES = [
  { id: 'safe', name: 'Keep your pieces safe', theme: 'safe', skill: 1, hat: 'cap', ask: 'Find the piece that can be taken for free, then save it.',
    cards: [
      { fen: '4k3/8/8/3p4/4N3/8/8/4K3 w - - 0 1', marks: ['d5', 'e4'], text: 'Before every move, ask <b>what their last move attacks</b>. This pawn attacks your knight. Move the knight, or lose it.' },
      { fen: '4k3/8/4p3/3n4/8/8/8/3QK3 w - - 0 1', marks: ['d1', 'd5', 'e6'], text: 'Count before you capture. The knight is <b>defended</b>: take it with your queen and the pawn takes your queen back.' },
    ],
    test: { text: 'Play 15 moves or more and lose at most one piece for nothing.', ok: g => g.moves >= 15 && g.gifts <= 1 } },
  { id: 'take', name: 'Take what’s free', theme: 'take', skill: 0, hat: 'horse', ask: 'Something of theirs can be won. Take it.',
    cards: [
      { fen: '4k3/8/8/4b3/8/5N2/8/4K3 w - - 0 1', marks: ['f3', 'e5'], text: 'Nothing defends this bishop, and your knight attacks it. A free piece: <b>take it</b>.' },
      { fen: '4k3/8/8/3r4/4P3/8/8/4K3 w - - 0 1', marks: ['e4', 'd5'], text: 'Pieces have values: pawn 1, knight 3, bishop 3, rook 5, queen 9. A pawn for a rook is a <b>great trade</b>.' },
    ],
    test: { text: 'Finish a game of 12 moves or more ahead in pieces, or win it.', ok: g => g.r > 0 || g.moves >= 12 && g.material > 0 } },
  { id: 'mate', name: 'Deliver checkmate', theme: 'mate', skill: 3, hat: 'wizard', ask: 'One move ends the game. Find the checkmate.',
    cards: [
      { fen: '6k1/5ppp/8/8/8/8/8/3RK3 w - - 0 1', marks: ['d1', 'd8', 'g8'], text: 'Checkmate is a check with <b>no way out</b>. This king is shut in by its own pawns, so the rook on d8 ends it.' },
      { fen: '7k/8/6K1/8/8/8/8/1Q6 w - - 0 1', marks: ['b1', 'b8', 'g6'], text: 'Three ways out of check: <b>move, block, or capture</b>. When the queen lands on b8, this king has none, because your king guards the squares in front.' },
    ],
    test: { text: 'Win a game by checkmate.', ok: g => g.r > 0 && g.mated } },
  { id: 'fork', name: 'Forks', theme: 'fork', skill: 0, ask: 'Attack two things at once.',
    cards: [
      { fen: 'r3k3/8/8/3N4/8/8/8/4K3 w - - 0 1', marks: ['d5', 'c7', 'e8', 'a8'], text: 'A <b>fork</b> attacks two pieces with one move. From c7 your knight checks the king and hits the rook. The king must move, and the rook falls.' },
      { fen: '4k3/8/8/2n1b3/8/8/3P4/4K3 w - - 0 1', marks: ['d2', 'd4', 'c5', 'e5'], text: 'Even a pawn can fork. On d4 it attacks both pieces, and only one can get away.' },
    ],
    test: { text: 'Beat Bea, or anyone stronger.', ok: g => g.r > 0 && g.rating >= 800 } },
  { id: 'pin', name: 'Pins and skewers', theme: 'pin', skill: 4, hat: 'crown', ask: 'Use the line: pin a piece, or push one aside to take what’s behind.',
    cards: [
      { fen: '4k3/8/2n5/8/8/8/8/4KB2 w - - 0 1', marks: ['f1', 'b5', 'c6', 'e8'], text: 'A <b>pin</b>: from b5 your bishop holds the knight in place, because moving it would expose the king.' },
      { fen: '8/8/8/4k2q/8/8/8/R5K1 w - - 0 1', marks: ['a1', 'a5', 'e5', 'h5'], text: 'A <b>skewer</b> is a pin in reverse. Check the king from a5; when it steps aside, the queen behind it is yours.' },
    ],
    test: { text: 'Beat Ada, or anyone stronger.', ok: g => g.r > 0 && g.rating >= 1100 } },
  { id: 'end', name: 'Win the endgame', theme: 'end', skill: 6, ask: 'Few pieces left. Find the move that wins.',
    cards: [
      { fen: '8/4P3/8/8/8/2k5/8/4K3 w - - 0 1', marks: ['e7', 'e8'], text: 'In the endgame a pawn that reaches the far side becomes a <b>queen</b>. Passed pawns are gold: push them, and use your king to help.' },
      { fen: '4k3/8/4K3/8/8/8/8/7R w - - 0 1', marks: ['e6', 'h1', 'h8'], text: 'The kings face each other, so theirs cannot step forward. A rook check along the last rank is <b>mate</b>.' },
    ],
    test: { text: 'Beat Tomasz, or anyone stronger.', ok: g => g.r > 0 && g.rating >= 1200 } },
];

const day = (back = 0) => { const d = new Date(Date.now() - back * 864e5); return `${d.getFullYear()}-${d.getMonth() + 1}-${d.getDate()}`; };
const id = (theme, i) => `${theme}-${i}`;
/** A puzzle from the set, ready for the board. */
function puzzle(theme, i) {
  const [fen, a, rating] = PUZZLES[theme][i], s = STAGES.find(s => s.theme === theme);
  return theme === 'safe' ? { id: id(theme, i), type: 'safe', theme, fen, sq: a, rating, skill: s.skill, go: s.ask } : { id: id(theme, i), type: 'line', theme, fen, line: a.split(' '), rating, skill: s.skill, go: s.ask };
}

export function makePath(X) {
  const S = X.S, $ = s => document.querySelector(s);
  const st = () => (S.path ??= { solved: {}, missed: {}, cards: {}, tests: {} });
  const solved = theme => PUZZLES[theme].reduce((n, _, i) => n + (st().solved[id(theme, i)] ? 1 : 0), 0);
  const done = s => !!(st().cards[s.id] && solved(s.theme) >= NEED && st().tests[s.id]);
  const rank = () => { const i = STAGES.findIndex(s => !done(s)); return i < 0 ? STAGES.length : i; };
  const current = () => STAGES[Math.min(rank(), STAGES.length - 1)];
  const streak = () => { const d = S.day; return d && (d.last === day() || d.last === day(1)) ? d.streak : 0; };
  const today = () => (S.today?.date === day() ? S.today : (S.today = { date: day(), done: 0 }));

  /** The next puzzles of a theme: the ones you missed first, then new ones, easiest first. */
  function next(theme, n) {
    const all = PUZZLES[theme].map((_, i) => i), open = all.filter(i => !st().solved[id(theme, i)]), missed = open.filter(i => st().missed[id(theme, i)]), fresh = open.filter(i => !st().missed[id(theme, i)]);
    let pick = [...missed.slice(0, Math.ceil(n / 2)), ...fresh, ...missed].slice(0, n); if (pick.length < n) pick = [...pick, ...all.sort(() => Math.random() - .5)].slice(0, n);
    return [...new Set(pick)].map(i => puzzle(theme, i));
  }

  /** Called by the board for every position finished. `clean` means found first time, without being shown. */
  function result(item, clean) {
    const P = st(); if (item.theme) { if (clean) { P.solved[item.id] = 1; delete P.missed[item.id]; X.coins(2); S.grow[item.skill] = (S.grow[item.skill] || 0) + .5; } else P.missed[item.id] = 1; if (!S.drills.length) S.drills.push(0); }
    if (item.type === 'mine') { const p = item.p, days = [1, 3, 7, 21]; let kept = S.prac.find(x => x.fen === p.fen); if (!kept && !clean) { keep(S, { ...p, why: p.why && { text: p.why }, }, p.me); kept = S.prac.find(x => x.fen === p.fen); }
      if (kept) { kept.step = clean ? (kept.step || 0) + 1 : 0; kept.due = Date.now() + (clean ? days[kept.step - 1] || 30 : 0) * 864e5; if (kept.step > 4) S.prac = S.prac.filter(x => x !== kept); } if (clean) { X.coins(3); S.grow[p.skill] = (S.grow[p.skill] || 0) + 1; } }
    X.save(); advance();
  }
  /** Hands out whatever finishing a stage earns, once. */
  function advance() {
    const P = st(), n = rank(); if (n <= (P.rank || 0)) return X.goals(); P.rank = n; const s = STAGES[n - 1];
    if (s.hat && !S.hats.includes(s.hat)) S.hats.push(s.hat); S.grow[s.skill] = (S.grow[s.skill] || 0) + 8; X.save(); X.goals();
    setTimeout(() => { Sound.win(); X.banner(`You’re a ${RANKS[n]} now`, s.hat ? `${s.name} is yours. A new hat waits in the Workshop.` : `${s.name} is yours.`); }, 900);
  }

  /** A real game just finished. Checks the current stage's test. */
  function played(g) {
    const s = current(); if (g.assisted || st().tests[s.id] || !s.test.ok(g)) return null;
    st().tests[s.id] = 1; X.save(); advance(); return `Test passed: <b>${s.name}</b>.`;
  }

  function practise(theme, name) {
    const items = next(theme, 5); X.shut(); X.match.run({ name, items, on: result, done: () => sheet(), doneText: 'Back to the path' });
  }
  function lesson(s) {
    X.shut(); X.match.run({ name: s.name, items: s.cards.map(c => ({ type: 'card', ...c })), on: () => {}, done: () => { st().cards[s.id] = 1; X.save(); advance(); practise(s.theme, s.name); }, doneText: 'Try some puzzles' });
  }

  /** The path itself: every stage, and the three things to do in the one you're on. */
  function sheet() {
    const n = rank(), P = st();
    X.open(`<div class="hero"><h2>Your path</h2><p>You’re a <b>${RANKS[n]}</b>. ${n < STAGES.length ? `Next: ${RANKS[n + 1]}.` : 'Every stage is yours.'}</p></div><div class="stages">${STAGES.map((s, i) => {
      const now = i === n, q = Math.min(NEED, solved(s.theme)), tick = v => v ? '<i class="ok">✓</i>' : '<i></i>';
      return `<section class="stage${now ? ' now' : ''}${done(s) ? ' done' : ''}${i > n ? ' later' : ''}"><h3><span>${i + 1}</span>${s.name}</h3>${now || done(s) ? `<button class="task" data-s="${i}" data-a="learn">${tick(P.cards[s.id])}<span>Lesson<small>Two ideas on the board</small></span></button><button class="task" data-s="${i}" data-a="solve">${tick(q >= NEED)}<span>Puzzles<small>${q} of ${NEED} solved first time</small></span></button><button class="task" data-s="${i}" data-a="test">${tick(P.tests[s.id])}<span>Game<small>${s.test.text}</small></span></button>` : ''}</section>`;
    }).join('')}</div>`, { acc: '#1fa87f' });
    $('#sheetIn .stages').onclick = e => { const b = e.target.closest('[data-a]'); if (!b) return; Sound.tap(); const s = STAGES[b.dataset.s]; if (b.dataset.a === 'learn') lesson(s); else if (b.dataset.a === 'solve') practise(s.theme, s.name); else { X.shut(); X.challenge(s); } };
    if (n > 0) $('#sheetIn .stage.now')?.scrollIntoView({ block: 'nearest' });
  }

  /** Today's three: up to two of your own mistakes that are due, the rest from the stage you're on. */
  function daily() {
    const t = today(), due = S.prac.filter(p => p.due <= Date.now()).slice(0, 2), mine = due.map(p => ({ type: 'mine', p, note: '' }));
    return [...mine, ...next(current().theme, DAILY - mine.length)].slice(0, Math.max(1, DAILY - t.done));
  }
  function todaySheet() {
    const t = today(), n = streak(), due = S.prac.filter(p => p.due <= Date.now()).length, left = Math.max(0, DAILY - t.done);
    X.open(`<div class="hero"><h2>Today</h2><p>${left ? 'Three positions, about five minutes.' : 'Done for today. Come back tomorrow to keep your streak.'}</p></div><div class="res"><span class="big">${n}</span><span>${n === 1 ? 'day' : 'days'} in a row</span></div><div class="dots" aria-label="${t.done} of ${DAILY} done">${Array.from({ length: DAILY }, (_, i) => `<i class="${i < t.done ? 'on' : ''}"></i>`).join('')}</div>${left ? `<p>${due ? `${Math.min(2, due)} from your own games, the rest from <b>${current().name}</b>.` : `From <b>${current().name}</b>. Play a game and your own mistakes join in.`}</p><button class="b gold wideb" id="td">${t.done ? 'Carry on' : 'Start'}</button>` : `<button class="b gold wideb" id="td">Practise more</button>`}<button class="b wideb" id="tp">Your path</button>`, { acc: '#e8842c' });
    $('#td').onclick = () => { if (!left) return practise(current().theme, current().name); X.shut(); X.match.run({ name: 'Today', items: daily(), on: (item, clean) => { tick(); result(item, clean); }, done: () => todaySheet(), doneText: 'Finish' }); };
    $('#tp').onclick = sheet;
  }
  function tick() {
    const t = today(); if (t.done >= DAILY) return; t.done++; if (t.done === DAILY) { S.day = { last: day(), streak: S.day?.last === day(1) ? S.day.streak + 1 : S.day?.last === day() ? S.day.streak : 1 }; X.coins(10); }
  }

  /** The moments of a game worth going back to: your costliest moves, in the order you played them. */
  async function moments({ sans, game, side, n = 3 }) {
    const w = await ask('walk', { sans, game }); if (!w) return [];
    const list = Object.keys(w.bad).map(Number).filter(p => (p % 2 ? -1 : 1) === side).map(p => ({ p, v: T.grade(w.bad[p]) })).filter(x => x.v.k === 'bad' || x.v.k === 'slip').sort((a, b) => b.v.d - a.v.d).slice(0, n).sort((a, b) => a.p - b.p);
    const g = new C.Game(), ms = [], fens = []; for (const s of sans) { fens.push(g.fen()); const m = g.find(s); if (!m) break; ms.push(m); g.play(m); }
    return list.map(({ p }) => {
      const at = new C.Game(fens[p]), no = (p >> 1) + 1, e = T.explain(at, ms[p], w.bad[p], side, ms[p - 1], no, false), skill = T.skillOf(e.why, at, no);
      return { type: 'mine', no, p: { fen: fens[p], me: side, san: e.san, why: e.why ? e.why.text : 'gave something away', skill, step: 0, due: Date.now() }, note: `${e.text}${e.better ? ` Better was ${e.better}.` : ''}`, moves: e.moves, habit: e.habit };
    });
  }
  async function review(last) {
    X.toast('Finding your three moments'); const items = await moments({ sans: last.sans, game: last.game, side: last.side });
    if (!items.length) return X.coach('I looked through that game and no move of yours gave much away. That’s the goal.', [['Nice', () => {}]]);
    X.match.run({ name: 'Your moments', items, on: result, done: () => X.coach(items.at(-1).habit ? `One habit to take with you: <span class="g">${items.at(-1).habit}</span>` : 'Those are saved. They’ll come back until they’re easy.', [['Done', () => {}], ['Walk the whole game', () => X.toLane()]]), doneText: 'Finish' });
  }
  /** After a rated game the coach said nothing, so look for the mistakes now and keep them for practice. */
  async function harvest(last) {
    try { const items = await moments({ sans: last.sans, game: last.game, side: last.side, n: 2 }); for (const it of items) keep(S, { ...it.p, why: { text: it.p.why } }, it.p.me); if (items.length) X.save(); } catch { /* the review can still find them later */ }
  }

  return { sheet, today: todaySheet, played, review, harvest, practise, lesson, rank, streak, todayDone: () => today().done, current };
}
