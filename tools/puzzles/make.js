// node make.js <lichess_db_puzzle.csv>  (the first 700,000 rows are plenty)
const fs = require('fs'); global.self = globalThis; require('../../world/www/js/chess.js'); const C = global.Chess;
const rows = fs.readFileSync(process.argv[2] || 'lichess_db_puzzle.csv', 'utf8').split('\n').slice(1).map(l => l.split(',')).filter(r => r.length > 7).map(r => ({ fen: r[1], moves: r[2].split(' '), rating: +r[3], dev: +r[4], pop: +r[5], plays: +r[6], themes: r[7].split(' ') }))
  .filter(r => r.pop >= 92 && r.plays >= 1500 && r.dev < 90 && r.rating <= 1250);
const find = (g, u) => g.moves().find(m => C.name(m.from) + C.name(m.to) === u.slice(0, 4) && (!u[4] || m.promo === ' nbrq'.indexOf(u[4]) + 1));
const men = f => f.split(' ')[0].replace(/[^a-z]/gi, '').length;
function play(r) { const g = new C.Game(r.fen); for (const u of r.moves) { const m = find(g, u); if (!m) return null; g.play(m); } return g; }
const has = (r, t) => r.themes.includes(t);
const used = new Set(), seen = {};
function pick(name, n, ok, lo = 0, hi = 1250) {
  const c = rows.filter(r => !used.has(r) && r.rating >= lo && r.rating <= hi && r.moves.length <= 4 && ok(r)).filter(r => { const g = play(r); if (!g) return false; if ((has(r, 'mateIn1') || has(r, 'mateIn2')) && g.status() !== 'mate') return false; return true; }).sort((a, b) => a.rating - b.rating);
  const out = []; for (let i = 0; i < n && c.length; i++) { const r = c[Math.floor(i * c.length / n)]; if (used.has(r)) continue; used.add(r); out.push([r.fen, r.moves.join(' '), r.rating]); }
  console.log(name, c.length, '->', out.length, out[0]?.[2], out.at(-1)?.[2]); return out;
}
const P = {
  take: pick('take', 40, r => has(r, 'hangingPiece') && !has(r, 'mate'), 0, 1150),
  mate: pick('mate', 40, r => has(r, 'mateIn1'), 0, 1000),
  fork: pick('fork', 40, r => has(r, 'fork') && !has(r, 'mate'), 0, 1150),
  pin: pick('pin', 40, r => (has(r, 'pin') || has(r, 'skewer')) && !has(r, 'mate') && !has(r, 'fork'), 0, 1250),
  end: pick('end', 40, r => has(r, 'endgame') && (has(r, 'mateIn2') || has(r, 'promotion') || has(r, 'rookEndgame') || has(r, 'queenEndgame') || has(r, 'pawnEndgame')) && men(r.fen) <= 12, 0, 1250),
};
// "Keep it safe": positions where exactly one of the mover's pieces can be taken for nothing.
const safe = []; for (const r of rows) { if (safe.length >= 40) break; if (used.has(r)) continue; const g = new C.Game(r.fen), m = find(g, r.moves[0]); if (!m) continue; g.play(m); if (g.status() || g.check?.()) continue; const us = g.turn, hung = []; for (let s = 0; s < 128; s++) { const p = g.b[s]; if (p * us > 0 && Math.abs(p) > 1 && Math.abs(p) < 6 && g.attackers(s, -us).length && !g.attackers(s, us).length) hung.push(C.name(s)); }
  if (hung.length !== 1 || men(g.fen()) > 24) continue; safe.push([g.fen(), hung[0], r.rating]); }
console.log('safe', safe.length, JSON.stringify(safe[0]));
fs.writeFileSync(__dirname + '/../../world/www/js/puzzles.js', '// Beginner positions from the Lichess puzzle database (database.lichess.org, CC0). Made by tools/puzzles/make.js.\n// safe: [fen, square of the piece in danger, rating]. The rest: [fen, moves, rating], where the first move is the rival’s.\nexport const PUZZLES = ' + JSON.stringify({ safe, ...P }).replace(/\],\["/g, '],\n["') + ';\n');
