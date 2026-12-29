// The island is an 8×8 board: file a–h runs west to east, rank 1–8 south to north. One square is 24 units.
export const CELL = 24, HALF = 96;
export const file = x => 'abcdefgh'[Math.max(0, Math.min(7, Math.floor((x + HALF) / CELL)))];
export const rank = z => Math.max(1, Math.min(8, Math.floor((HALF - z) / CELL) + 1));
export const sqName = (x, z) => file(x) + rank(z);

export const COL = { ink: '#2a1a4a', ivory: '#fff6e2', gold: '#ffc233', coach: '#1fd6a0', danger: '#ff5a4d' };

export const OPP = [
  { id: 'pip', name: 'Pip Sallow', first: 'Pip', rating: 500, title: 'The Beginner', piece: 1, col: '#ff7fae', place: 'Daisy Patch', x: -30, z: 30, h: 2.2, r: 10, tint: ['#b8e986', '#a6dd74'],
    about: 'Learning, like you. Grabs what looks shiny and often forgets what is behind.', traits: [4, 2, 2, 2],
    hi: 'Hi! I’m new too. I only drop my pieces sometimes.', win: 'You got me! Show me how you did that?', loss: 'I won? I actually won!', draw: 'Nobody won. We both learned something.' },
  { id: 'bea', name: 'Bea Marlow', first: 'Bea', rating: 800, title: 'The Explorer', piece: 2, col: '#22b8d0', place: 'Lookout Hill', x: 36, z: 28, h: 3, r: 10, tint: ['#9fe0c4', '#8ad4b6'],
    about: 'Brings pieces out fast and goes looking for checks. Sometimes leaves one behind.', traits: [6, 4, 3, 3],
    hi: 'I’ve been everywhere on this board. Twice.', win: 'Good game. I went exploring a bit too far.', loss: 'Found one! Check your pieces next time.', draw: 'All square. Another go?' },
  { id: 'ada', name: 'Ada Lindqvist', first: 'Ada', rating: 1100, title: 'The Defender', piece: 4, col: '#2fbf8f', place: 'Frostkeep', x: -60, z: -58, h: 7, r: 17, tint: ['#cfe6ea', '#c4e4e6'],
    about: 'Builds fortresses and waits for you to overreach. Patience beats her; hurry and she counterattacks.', traits: [3, 5, 9, 8],
    hi: 'Welcome to my keep. The door is open. The walls are not.', win: 'You found a way through. Well played.', loss: 'Patience wins. You almost had it.', draw: 'Neither of us cracked. I respect that.' },
  { id: 'elena', name: 'Elena Voss', first: 'Elena', rating: 1150, title: 'The Strategist', piece: 3, col: '#6f9bff', place: 'The Long Garden', x: -66, z: -4, h: 4.4, r: 16, tint: ['#84cf92', '#7cc6a2'],
    about: 'Quiet moves and long plans. She squeezes with pawn structure rather than tricks.', traits: [4, 6, 8, 9],
    hi: 'I planted these hedges three summers ago. They are almost ready.', win: 'Clean plan. I didn’t see it coming.', loss: 'Your bishops never got going. Watch those pawn chains.', draw: 'Balanced to the end. Let’s see who plans better next time.' },
  { id: 'tomasz', name: 'Tomasz Král', first: 'Tomasz', rating: 1200, title: 'The Tactician', piece: 2, col: '#f2a81d', place: 'Fork Farm', x: 66, z: 0, h: 3.6, r: 16, tint: ['#f6d56a', '#e6bb48'],
    about: 'Hunts for forks, pins and loose pieces on every single move.', traits: [6, 9, 5, 5],
    hi: 'Leave anything lying around on my farm and I will find it.', win: 'No loose pieces today. Impressive.', loss: 'Loose pieces. You know they’re my favourite.', draw: 'Nothing hanging on either side. Rare.' },
  { id: 'marco', name: 'Marco Reyes', first: 'Marco', rating: 1250, title: 'The Aggressor', piece: 5, col: '#ff4d3d', place: 'Ember Crater', x: 58, z: -58, h: 6, r: 17, tint: ['#f08a5c', '#d56a4a'],
    about: 'Throws pawns at your king early and dares you to defend accurately under pressure.', traits: [9, 7, 3, 4],
    hi: 'You walked all the way up here? Good. Your king can’t walk back.', win: 'You held off my attack. I’ll remember that.', loss: 'You defended well early. Next time I’m coming for your king sooner.', draw: 'A draw? I had you on the ropes. Again.' },
  { id: 'iris', name: 'Iris Okafor', first: 'Iris', rating: 1300, title: 'The Creative', piece: 6, col: '#a873ff', place: 'Oddwood', x: 0, z: -54, h: 4.6, r: 15, tint: ['#c597ea', '#b98fe4'],
    about: 'Unusual but sound ideas that pull you out of familiar patterns.', traits: [7, 7, 6, 6],
    hi: 'You came by the path? How ordinary. We can fix that.', win: 'You weren’t fooled. I like that.', loss: 'Unusual, wasn’t it? Come back for another.', draw: 'A strange game. My favourite kind.' },
];
export const TRAITS = ['Attack', 'Tactics', 'Solidity', 'Patience'];

export const PLACES = [
  { id: 'plaza', name: 'Crossroads', was: 'Home', x: 0, z: 62, h: 3, r: 14, col: '#ffc233' },
  { id: 'grove', name: 'Coach’s Grove', was: 'Coach and skills', x: -58, z: 46, h: 3.8, r: 19, col: '#1fd6a0', tint: ['#74d67c', '#5fc98a'] },
  { id: 'lane', name: 'Memory Lane', was: 'Games and review', x: 0, z: 6, h: null, r: 24, col: '#4ec8f0' },
  { id: 'harbour', name: 'Open Harbour', was: 'Online play', x: 72, z: 50, h: 2.4, r: 13, col: '#ff8f5a', tint: ['#c9e58a', '#a8d276'] },
  { id: 'workshop', name: 'The Workshop', was: 'Settings and looks', x: 31, z: 70, h: 3, r: 8, col: '#ff7fa8' },
  { id: 'gate', name: 'Promotion Gate', was: 'Progress', x: 0, z: -86, h: 8, r: 10, col: '#fff0a8', tint: ['#f3ecd2', '#e3d6ac'] },
];
export const place = id => PLACES.find(p => p.id === id) || OPP.find(p => p.id === id);

// The skill map from the Coach tab. Sample scores for the prototype.
export const SKILLS = [
  { k: 'Tactics', v: 48, d: 'Spotting forks, checks and free pieces, for you and against you.', t: [3, 2, 3, 2, 2, 3, 2, 1, 2, 1, 2, 1], u: 'missed tactics' },
  { k: 'Piece safety', v: 34, d: 'Keeping every piece protected or out of reach. The most common way games are lost between 1000 and 1300.', t: [3, 4, 3, 3, 2, 3, 3, 2, 3, 2, 2, 2], u: 'loose pieces' },
  { k: 'Opening', v: 72, d: 'Developing pieces, fighting for the centre, castling on time.', t: [2, 1, 1, 1, 0, 1, 0, 1, 0, 0, 1, 0], u: 'opening slips' },
  { k: 'King safety', v: 61, d: 'Castling in time and keeping the pawns in front of your king.', t: [1, 2, 1, 1, 1, 0, 1, 1, 0, 1, 0, 1], u: 'king scares' },
  { k: 'Calculation', v: 55, d: 'Seeing two or three moves ahead before you commit.', t: [2, 2, 2, 1, 2, 2, 1, 1, 2, 1, 1, 1], u: 'miscalculations' },
  { k: 'Positional', v: 58, d: 'Good squares, open files and pawn structure.', t: [2, 1, 2, 1, 1, 2, 1, 1, 1, 1, 1, 1], u: 'positional slips' },
  { k: 'Endgame', v: 43, d: 'Converting advantages and holding worse positions with few pieces left.', t: [2, 2, 3, 2, 2, 1, 2, 2, 2, 1, 2, 2], u: 'endgame errors' },
  { k: 'Time use', v: 80, d: 'Spending time where the position needs it.', t: [1, 0, 0, 1, 0, 0, 0, 0, 0, 1, 0, 0], u: 'games lost on time' },
];


// Until you finish a game of your own, Memory Lane replays Morphy's Opera Game (Paris, 1858).
export const OPERA = 'e4 e5 Nf3 d6 d4 Bg4 dxe5 Bxf3 Qxf3 dxe5 Bc4 Nf6 Qb3 Qe7 Nc3 c6 Bg5 b5 Nxb5 cxb5 Bxb5+ Nbd7 O-O-O Rd8 Rxd7 Rxd7 Rd1 Qe6 Bxd7+ Nxd7 Qb8+ Nxb8 Rd8#'.split(' ');

export const THEMES = {
  Forest: { l: '#e6c793', d: '#3c8f62', l2: '#efe8cc', d2: '#74a063', frame: '#3b2a63' }, Walnut: { l: '#e8bd7e', d: '#94512b', l2: '#f0d9b5', d2: '#b58863', frame: '#5a2f22' },
  Lagoon: { l: '#b5dbe3', d: '#2b86ad', l2: '#e3edf0', d2: '#7da7c0', frame: '#234a80' }, Candy: { l: '#f2c3d2', d: '#d9567f', l2: '#fbe9ef', d2: '#de93ac', frame: '#6a2a6b' },
};
export const HATS = [{ id: 'none', name: 'Bare head', cost: 0 }, { id: 'cap', name: 'Party hat', cost: 10 }, { id: 'horse', name: 'Knight ears', cost: 25 }, { id: 'wizard', name: 'Wizard hat', cost: 40 }, { id: 'crown', name: 'Tiny crown', cost: 60 }];
export const SCARVES = ['#ff5a4d', '#ffc233', '#1fd6a0', '#4a8dff', '#b06bff', '#ff7fb5'];

// One lost pawn hides on every file.
export const STRAYS = [[-86, 20, '#8be0d0'], [-58, -32, '#a7c4ff'], [-36, 88, '#ffd1e0'], [-13, -72, '#d9b8ff'], [20, 30, '#ffe08a'], [36, -30, '#ffb38a'], [50, 28, '#c9ee8a'], [84, -26, '#ff9d92']];
export const STRAY_TIPS = ['Before every move, ask: what did their last move attack?', 'Knights love squares no pawn can kick them from.', 'A piece that protects two things protects neither.', 'Castle first. Heroics later.', 'Check, capture, threat. Look at them in that order.', 'Rooks are happiest on open files.', 'When you’re ahead, trade pieces, not pawns.', 'I’m a pawn. I only go forward. Think before you push me!'];
