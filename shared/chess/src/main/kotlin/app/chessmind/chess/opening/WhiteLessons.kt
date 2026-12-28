package app.chessmind.chess.opening

import app.chessmind.chess.Side

internal val italian = lesson(
    "italian", "Italian Game", Side.WHITE,
    "Quick development and an eye on f7. The best first opening to learn.",
    recognisedAt = "e4 e5 Nf3 Nc6",
) {
    you("", "e4", "Start by taking space in the centre. Which pawn move also opens a path for your bishop and queen?", "The pawn takes the centre, and your queen and light-squared bishop can both come out.")
    they("e4", "e5", 10, "Black takes an equal share of the centre.")
    you("e4 e5", "Nf3", "Black’s e5 pawn has no defender yet. Which developing move attacks it?", "One move, two jobs: a piece comes out and the pawn on e5 is under attack, so Black has to respond to you.")
    wrong("e4 e5", "Qh5", "The queen comes out alone. It attacks e5, but Black defends with …Nc6 and then gains time by chasing it.")
    other("e4 e5", "Bc4", "The bishop is heading for the right square. Bring the knight out first: it attacks e5, so Black has less choice.")
    they("e4 e5 Nf3", "Nc6", 10, "Black defends e5 with a developing move.")
    you("e4 e5 Nf3 Nc6", "Bc4", "The weakest point in Black’s camp is f7: only the king defends it. Which piece can take aim at it now?", "This is the Italian Game. The bishop looks down the diagonal to f7, and nothing stands between your king and castling.")
    other("e4 e5 Nf3 Nc6", "Bb5", "That’s the Ruy Lopez, a great opening too, but it asks for more theory. The Italian puts the bishop one square shorter, where it looks at f7.")
    other("e4 e5 Nf3 Nc6", "d4", "That’s the Scotch Game: it opens the centre at once. The Italian develops first and opens the centre when you’re ready.")
    wrong("e4 e5 Nf3 Nc6", "Nxe5", "The pawn is defended now: …Nxe5 and you’ve given a knight for a pawn.")

    they("e4 e5 Nf3 Nc6 Bc4", "Bc5", 6, "Black copies you. That bishop looks at your f2.")
    they("e4 e5 Nf3 Nc6 Bc4", "Nf6", 5, "Black develops and attacks your pawn on e4.")
    they("e4 e5 Nf3 Nc6 Bc4", "Be7", 2, "Black keeps it solid, but this bishop doesn’t fight for the centre.")
    they("e4 e5 Nf3 Nc6 Bc4", "d6", 2, "Black props up e5, but shuts in the dark-squared bishop.")

    // 3...Bc5
    you("e4 e5 Nf3 Nc6 Bc4 Bc5", "c3", "You’d like a pawn on d4 one day, but Black’s knight and bishop both cover that square. Which quiet pawn move supports it?", "The pawn on c3 gets ready to back up d4. It also gives your bishop a way back to c2 if it’s chased.")
    wrong("e4 e5 Nf3 Nc6 Bc4 Bc5", "Ng5", "It looks like an attack on f7, but the way is clear for …Qxg5, which simply takes the knight.")
    wrong("e4 e5 Nf3 Nc6 Bc4 Bc5", "Bxf7+", "…Kxf7 and the attack is over: you’ve given a bishop for a pawn, and you have no pieces ready to follow up.")
    other("e4 e5 Nf3 Nc6 Bc4 Bc5", "O-O", "Castling is healthy and you’ll do it soon. First c3, while Black isn’t threatening anything.")
    they("e4 e5 Nf3 Nc6 Bc4 Bc5 c3", "Nf6", 8, "Black develops and attacks e4.")
    they("e4 e5 Nf3 Nc6 Bc4 Bc5 c3", "d6", 3, "Black makes e5 solid first.")
    you("e4 e5 Nf3 Nc6 Bc4 Bc5 c3 Nf6", "d3", "Your pawn on e4 is attacked. How can you hold it and open a path for your other bishop with one move?", "The pawn on e4 is safe and your dark-squared bishop can see out. It’s a slow build-up: the big push to d4 can wait.")
    you("e4 e5 Nf3 Nc6 Bc4 Bc5 c3 d6", "d4", "Black hasn’t attacked e4, so nothing holds you back. What was c3 for?", "Now is the moment. You take the centre and hit the bishop on c5 at the same time.")
    they("e4 e5 Nf3 Nc6 Bc4 Bc5 c3 d6 d4", "exd4", 10, "Black takes, because the bishop is attacked.")
    you("e4 e5 Nf3 Nc6 Bc4 Bc5 c3 d6 d4 exd4", "cxd4", "Take back. Which way gives you two pawns side by side in the centre?", "Two pawns on d4 and e4, and Black’s bishop has to move again. This is what every Italian player hopes for.")
    they("e4 e5 Nf3 Nc6 Bc4 Bc5 c3 d6 d4 exd4 cxd4", "Bb6", 10, "The bishop steps back and keeps looking at d4.")
    you("e4 e5 Nf3 Nc6 Bc4 Bc5 c3 d6 d4 exd4 cxd4 Bb6", "h3", "Your knight on f3 holds d4. How would Black like to bother it, and which small move stops that?", "No …Bg4, so your big centre stays standing. Castle next and bring the other knight to c3.")
    they("e4 e5 Nf3 Nc6 Bc4 Bc5 c3 Nf6 d3", "d6", 8, "Black defends e5 and frees the bishop on c8.")
    they("e4 e5 Nf3 Nc6 Bc4 Bc5 c3 Nf6 d3", "O-O", 4, "Black’s king is safe first.")
    val pianissimo = "e4 e5 Nf3 Nc6 Bc4 Bc5 c3 Nf6 d3"
    you("$pianissimo d6", "O-O", "Your knight and bishop are out. What does your king want before the centre opens?", "Your king is safe and your rook is on its way to the middle. From here you can act in the centre.")
    you("$pianissimo O-O", "O-O", "Black’s king is safe. What about yours?", "Both kings are safe, so the game now turns on the centre.")
    wrong("$pianissimo O-O", "Ng5", "One knight and one bishop aren’t enough: if you take on f7 you give two good pieces for a rook and a pawn, and Black’s are the ones left in play.")
    they("$pianissimo O-O O-O", "d6", 10, "Black defends e5.")
    they("$pianissimo d6 O-O", "O-O", 8, "Both kings are safe.")
    they("$pianissimo d6 O-O", "a6", 4, "Black makes a hole on a7 so the bishop can step back.")
    val both = "$pianissimo d6 O-O O-O"
    you(both, "Re1", "Your rook on f1 has nothing to do there. Where would it support your centre?", "The rook stands behind e4. That frees your pieces from guarding the pawn, and it’s what makes a later d4 strong.")
    you("$pianissimo d6 O-O a6", "Re1", "Black spent a move on the side. Which piece can you bring behind your centre?", "The rook backs up e4, so a later d4 will come with more force.")
    they("$both Re1", "a6", 6, "Black gives the bishop a square to step back to.")
    they("$both Re1", "h6", 4, "Black keeps your bishop and knight out of g5.")
    they("$pianissimo d6 O-O a6 Re1", "O-O", 10, "Black castles too.")
    you("$both Re1 a6", "h3", "Black’s bishop on c8 would like to pin your knight from g4. Which small move takes that square away?", "No pin and no knight jump to g4. Now you can bring your last knight over in peace.")
    you("$both Re1 h6", "Nbd2", "One of your knights is still at home. It’s going on a trip to the kingside: what is its first stop?", "The first step of the Italian tour: Nd2, then f1, then g3, where the knight joins the action near Black’s king.")
    they("$both Re1 a6 h3", "Ba7", 6, "The bishop steps back before you can chase it.")
    they("$both Re1 a6 h3", "h6", 4, "Black prevents Bg5.")
    you("$both Re1 a6 h3 Ba7", "Nbd2", "One of your knights is still at home. It’s going on a trip to the kingside: what is its first stop?", "The first step of the Italian tour: Nd2, then f1, then g3, where the knight joins the action near Black’s king.")
    you("$both Re1 a6 h3 h6", "Nbd2", "One of your knights is still at home. It’s going on a trip to the kingside: what is its first stop?", "The first step of the Italian tour: Nd2, then f1, then g3, where the knight joins the action near Black’s king.")

    // 3...Nf6
    you("e4 e5 Nf3 Nc6 Bc4 Nf6", "d3", "Black attacks e4. Which small pawn move holds it and lets your other bishop out?", "Calm and strong. The pawn on e4 is safe, and Black can’t start anything by taking it.")
    other("e4 e5 Nf3 Nc6 Bc4 Nf6", "Ng5", "The famous attack on f7. It’s playable, but after …d5 the game gets wild and you need to know a lot. The lesson takes the calm road.")
    other("e4 e5 Nf3 Nc6 Bc4 Nf6", "Nc3", "It defends e4, but Black has the trick …Nxe4, then …d5 forks your knight and bishop. d3 avoids all that.")
    they("e4 e5 Nf3 Nc6 Bc4 Nf6 d3", "Bc5", 7, "Now Black’s bishop comes to its best diagonal.")
    they("e4 e5 Nf3 Nc6 Bc4 Nf6 d3", "Be7", 4, "Black gets ready to castle and keeps things quiet.")
    you("e4 e5 Nf3 Nc6 Bc4 Nf6 d3 Bc5", "c3", "You want to play d4 one day. Which pawn move gets it ready?", "The pawn on c3 supports d4 and gives your bishop a square on c2 to go back to.")
    val quiet = "e4 e5 Nf3 Nc6 Bc4 Nf6 d3 Be7"
    you(quiet, "O-O", "Nothing is under attack. What does your king want?", "King safe, rook closer to the centre. Now you can choose your plan.")
    they("$quiet O-O", "O-O", 10, "Black castles too.")
    you("$quiet O-O O-O", "Re1", "Which piece can you bring behind your centre?", "The rook backs up e4, so a later d4 will come with more force.")
    they("$quiet O-O O-O Re1", "d6", 10, "Black makes e5 solid.")
    you("$quiet O-O O-O Re1 d6", "c3", "You want a pawn on d4 with another one behind it. What do you play first?", "Now d4 will be backed up by a pawn, and your bishop has c2 to go back to. The knight comes next: d2, f1, g3.")

    // 3...Be7
    you("e4 e5 Nf3 Nc6 Bc4 Be7", "d4", "Black’s bishop is not on c5, so nothing much stops you in the centre. How do you use that?", "When Black doesn’t fight for d4, take it. You have more space, and your pieces will have more room than theirs.")
    they("e4 e5 Nf3 Nc6 Bc4 Be7 d4", "exd4", 6, "Black gives up the centre pawn.")
    they("e4 e5 Nf3 Nc6 Bc4 Be7 d4", "d6", 5, "Black holds on to e5.")
    you("e4 e5 Nf3 Nc6 Bc4 Be7 d4 exd4", "Nxd4", "Take the pawn back. Which piece does it and lands in the middle of the board?", "Your knight stands in the centre, and you own more space. Next you castle and bring the other knight to c3.")
    you("e4 e5 Nf3 Nc6 Bc4 Be7 d4 d6", "Nc3", "You have the bigger centre. Which piece supports it and joins the game?", "Another piece out, and it guards e4. You’re ahead in development, with more space.")
    they("e4 e5 Nf3 Nc6 Bc4 Be7 d4 d6 Nc3", "Nf6", 10, "Black develops and looks at e4.")
    you("e4 e5 Nf3 Nc6 Bc4 Be7 d4 d6 Nc3 Nf6", "h3", "Black would love to pin your knight with …Bg4, because that knight holds d4. How do you stop it?", "No pin, so your centre stays strong. Castle next.")

    // 3...d6
    you("e4 e5 Nf3 Nc6 Bc4 d6", "d4", "Black shut in a bishop, so nothing presses on your centre. How do you use that?", "When Black doesn’t fight for d4, take it. e5 is attacked, and you’ll have more space.")
    they("e4 e5 Nf3 Nc6 Bc4 d6 d4", "exd4", 10, "Black gives up the centre pawn.")
    you("e4 e5 Nf3 Nc6 Bc4 d6 d4 exd4", "Nxd4", "Take the pawn back. Which piece does it and lands in the middle of the board?", "Your knight stands in the centre, and Black’s pieces have less room than yours.")
    they("e4 e5 Nf3 Nc6 Bc4 d6 d4 exd4 Nxd4", "Nf6", 10, "Black develops and attacks e4.")
    you("e4 e5 Nf3 Nc6 Bc4 d6 d4 exd4 Nxd4 Nf6", "Nc3", "Your e4 pawn is attacked. Which developing move guards it?", "e4 is guarded and your last knight is out. Castle next, then bring a rook to e1.")

    achieved = "Your pieces are out, your bishop looks at f7, and your centre is solid."
    plan = "Castle if you haven’t yet. Then two ideas: bring the queenside knight round to f1 and g3, near Black’s king, and get d4 in with your rook behind e4."
    watchFor = "Watch for …d5. When Black can play it safely, their pieces wake up."
}

internal val london = lesson(
    "london", "London System", Side.WHITE,
    "The same strong set-up against almost anything. Little to memorise.",
    recognisedAt = "d4 d5 Bf4",
) {
    you("", "d4", "The London starts with the pawn that takes the centre and already has a defender. Which one?", "The queen already guards this pawn, so it’s a firm start, and your dark-squared bishop can come out.")
    they("d4", "d5", 10, "Black stops you from taking the whole centre with e4.")
    you("d4 d5", "Bf4", "In the London one bishop comes out early, before your pawns shut it in. Where does it go?", "This is the London move. Later you’ll play e3, and by then this bishop is already outside the pawns.")
    other("d4 d5", "c4", "That’s the Queen’s Gambit, a fine opening with more to learn. The London keeps your set-up the same nearly every game.")
    other("d4 d5", "Nf3", "Nf3 belongs to the London too. We play Bf4 first so the plan is clear.")
    other("d4 d5", "e3", "Watch the order: this shuts your dark-squared bishop in. In the London the bishop comes out first.")
    they("d4 d5 Bf4", "Nf6", 8, "Black develops and keeps an eye on e4.")
    they("d4 d5 Bf4", "c5", 4, "Black hits your centre at once.")
    you("d4 d5 Bf4 Nf6", "e3", "Your bishop is outside. Which pawn move supports d4 and lets the other bishop out?", "Now you have the London triangle in the making: pawns on e3 and d4, soon one on c3.")
    you("d4 d5 Bf4 c5", "e3", "Your d4 pawn is attacked. How do you back it up?", "d4 is held by a pawn. If Black trades, you take back with the e-pawn and get an open file.")
    they("d4 d5 Bf4 c5 e3", "Nc6", 6, "Black adds pressure on d4.")
    they("d4 d5 Bf4 c5 e3", "Nf6", 5, "Black develops.")
    you("d4 d5 Bf4 c5 e3 Nc6", "c3", "Black is adding attackers on d4. Which pawn completes your triangle?", "The triangle c3, d4, e3 is hard to break, and it keeps Black’s pieces out of your half.")
    they("d4 d5 Bf4 c5 e3 Nc6 c3", "Nf6", 10, "Black develops.")

    they("d4 d5 Bf4 Nf6 e3", "e6", 6, "Black shuts in the bishop on c8: that’s the piece Black will worry about.")
    they("d4 d5 Bf4 Nf6 e3", "c5", 5, "Black hits your centre.")
    they("d4 d5 Bf4 Nf6 e3", "Bf5", 3, "Black’s bishop gets out too.")
    you("d4 d5 Bf4 Nf6 e3 e6", "Nf3", "Which knight move adds a guard to d4 and looks at e5, your favourite square in the London?", "The knight eyes e5. A knight there, held by your d-pawn and bishop, is what the London is about.")
    they("d4 d5 Bf4 Nf6 e3 e6 Nf3", "Bd6", 6, "Black offers to trade your best bishop.")
    they("d4 d5 Bf4 Nf6 e3 e6 Nf3", "c5", 5, "Black hits d4.")
    you("d4 d5 Bf4 Nf6 e3 e6 Nf3 Bd6", "Bg3", "Black wants to trade bishops. How do you let that happen only on your terms?", "If Black takes, you take back with the h-pawn and your rook gets an open file. You lose nothing by waiting.")
    other("d4 d5 Bf4 Nf6 e3 e6 Nf3 Bd6", "Bg5", "The bishop moves away from its best diagonal, and Black is comfortable. On g3 it stays on it.")
    other("d4 d5 Bf4 Nf6 e3 e6 Nf3 Bd6", "Bxd6", "Trading isn’t bad, but it helps Black: the queen comes out for free. Let Black do the taking.")
    they("d4 d5 Bf4 Nf6 e3 e6 Nf3 Bd6 Bg3", "O-O", 10, "Black’s king is safe on the kingside. That’s where you’ll aim.")
    you("d4 d5 Bf4 Nf6 e3 e6 Nf3 Bd6 Bg3 O-O", "Bd3", "Black castled. On which square does your other bishop look straight at h7?", "The bishop points at h7. With a knight on e5 this becomes a real attack.")
    they("d4 d5 Bf4 Nf6 e3 e6 Nf3 Bd6 Bg3 O-O Bd3", "c5", 10, "Black hits the centre.")
    val centre = "d4 d5 Bf4 Nf6 e3 e6 Nf3 Bd6 Bg3 O-O Bd3 c5"
    you(centre, "c3", "Your d4 pawn is under pressure. Which pawn completes the triangle?", "The triangle c3, d4, e3 is complete. Black can push against it without getting through.")
    they("$centre c3", "Nc6", 10, "Black develops and looks at d4 and e5.")
    you("$centre c3 Nc6", "Nbd2", "One knight is still at home. Where does it go without blocking your c-pawn?", "Every piece is in place. From d2 it backs up its partner, so Ne5 is coming.")

    val c5 = "d4 d5 Bf4 Nf6 e3 c5"
    you(c5, "c3", "Black hits d4. Which pawn completes your triangle?", "The triangle c3, d4, e3 is hard to break. If Black takes on d4 you take back and stay solid.")
    they("$c5 c3", "Nc6", 10, "Black adds pressure on d4.")
    you("$c5 c3 Nc6", "Nf3", "Which developing move adds another guard to d4?", "d4 is well guarded, and the knight looks at e5.")
    they("$c5 c3 Nc6 Nf3", "e6", 6, "Black opens a path for the other bishop, but shuts in the one on c8.")
    they("$c5 c3 Nc6 Nf3", "Qb6", 4, "Black attacks your b2 pawn: the most common question the London gets.")
    you("$c5 c3 Nc6 Nf3 Qb6", "Qb3", "Your b2 pawn is attacked. How can your queen defend it and challenge Black’s at the same time?", "The queen guards b2 and offers a trade. If Black takes, your a-pawn takes back and your rook gets an open file.")
    you("$c5 c3 Nc6 Nf3 e6", "Nbd2", "Which piece can join without getting in the way of your pawns?", "The knight backs up its partner and gets ready to help with Ne5 or e4.")
    they("$c5 c3 Nc6 Nf3 e6 Nbd2", "Bd6", 10, "Black offers a trade of bishops.")
    you("$c5 c3 Nc6 Nf3 e6 Nbd2 Bd6", "Bg3", "Black offers a trade. How do you keep it on your terms?", "If Black takes, you take back with the h-pawn and your rook gets an open file.")
    they("$c5 c3 Nc6 Nf3 e6 Nbd2 Bd6 Bg3", "O-O", 10, "Black’s king is on the kingside. That’s where you’ll aim.")
    you("$c5 c3 Nc6 Nf3 e6 Nbd2 Bd6 Bg3 O-O", "Bd3", "Where does your last bishop look straight at Black’s king?", "It points at h7, and every piece is in its London place.")
    you("d4 d5 Bf4 Nf6 e3 e6 Nf3 c5", "c3", "Black hits d4. Which pawn completes your triangle?", "The triangle c3, d4, e3 is hard to break. If Black takes on d4 you take back and stay solid.")
    they("d4 d5 Bf4 Nf6 e3 e6 Nf3 c5 c3", "Nc6", 10, "Black adds pressure on d4.")

    you("d4 d5 Bf4 Nf6 e3 Bf5", "Bd3", "Black’s bishop is on its best diagonal. How can you challenge it with a developing move?", "If Black takes, your queen lands on a good square for free, and Black’s active bishop is gone.")
    they("d4 d5 Bf4 Nf6 e3 Bf5 Bd3", "Bxd3", 6, "Black trades.")
    they("d4 d5 Bf4 Nf6 e3 Bf5 Bd3", "e6", 5, "Black lets you decide.")
    you("d4 d5 Bf4 Nf6 e3 Bf5 Bd3 e6", "Bxf5", "You can choose when to trade. What happens to Black’s pawns if you take now?", "Black has to take back with the pawn, which leaves two pawns on the f-file and a weaker one on d5.")
    you("d4 d5 Bf4 Nf6 e3 Bf5 Bd3 Bxd3", "Qxd3", "Take back. Which way brings a new piece into the game?", "Your queen is active, and it covers b5, where it can give an annoying check.")
    they("d4 d5 Bf4 Nf6 e3 Bf5 Bd3 Bxd3 Qxd3", "e6", 10, "Black opens a path for the bishop.")
    you("d4 d5 Bf4 Nf6 e3 Bf5 Bd3 Bxd3 Qxd3 e6", "Nf3", "Which knight move looks at e5?", "The knight eyes e5 and you can castle next. An easy position to play.")

    achieved = "Your London is up: pawns on d4 and e3, the bishop outside them, and a knight looking at e5."
    plan = "Put a knight on e5. It’s hard to chase away there, and with your bishop looking at h7 it turns into an attack. If Black stops that, prepare e4."
    watchFor = "Watch for …Qb6, which hits b2: meet it with Qb3 or defend the pawn before you attack."
}

internal val queensGambit = lesson(
    "queens-gambit", "Queen’s Gambit", Side.WHITE,
    "Offer a side pawn to win the centre. Classical and strong at every level.",
    recognisedAt = "d4 d5 c4",
) {
    you("", "d4", "Which first move takes the centre with a pawn your queen already guards?", "A firm start: the pawn is guarded, and c4 is coming.")
    they("d4", "d5", 10, "Black takes an equal share of the centre.")
    you("d4 d5", "c4", "Black’s d5 pawn holds the centre. Which pawn can you offer from the side to pull it away?", "The Queen’s Gambit. It isn’t a real sacrifice: if Black takes, you’ll win the pawn back and own the centre.")
    other("d4 d5", "Bf4", "That’s the London, a solid set-up. The Queen’s Gambit asks Black a harder question right away.")
    other("d4 d5", "Nf3", "Healthy, but it doesn’t ask Black anything yet. c4 does.")
    wrong("d4 d5", "e4", "Black takes on e4 and you have to work to get the pawn back. c4 offers a pawn too, but one you can win back easily.")
    they("d4 d5 c4", "e6", 6, "Black holds d5 firmly, but shuts in the bishop on c8. That bishop is Black’s problem piece in this opening.")
    they("d4 d5 c4", "dxc4", 4, "Black takes the pawn. Holding on to it is another matter.")
    they("d4 d5 c4", "c6", 4, "The Slav: Black holds d5 and keeps the c8 bishop’s path open.")

    // 2...e6
    you("d4 d5 c4 e6", "Nc3", "Which developing move adds another attacker to d5?", "The knight presses d5 and supports e4 for later.")
    they("d4 d5 c4 e6 Nc3", "Nf6", 10, "Black adds a defender to d5.")
    you("d4 d5 c4 e6 Nc3 Nf6", "Bg5", "The knight on f6 guards d5. How can you make life hard for it?", "The knight is pinned to the queen, so it’s a weaker defender of d5 than it looks. And your bishop is out before you play e3.")
    they("d4 d5 c4 e6 Nc3 Nf6 Bg5", "Be7", 7, "Black breaks the pin.")
    they("d4 d5 c4 e6 Nc3 Nf6 Bg5", "Nbd7", 4, "Black backs up the knight. There’s a trap here.")
    you("d4 d5 c4 e6 Nc3 Nf6 Bg5 Nbd7", "e3", "Black’s d5 pawn looks easy to win, but it’s a trap. Which calm move develops instead?", "Well avoided. If you take twice on d5, Black takes back with the knight, lets you have the queen, and wins yours with …Bb4 check: you end up a piece down.")
    they("d4 d5 c4 e6 Nc3 Nf6 Bg5 Nbd7 e3", "Be7", 10, "Black gets ready to castle.")
    you("d4 d5 c4 e6 Nc3 Nf6 Bg5 Nbd7 e3 Be7", "Nf3", "Which piece is still missing before you can castle?", "One more piece out, and it looks at e5.")
    they("d4 d5 c4 e6 Nc3 Nf6 Bg5 Nbd7 e3 Be7 Nf3", "O-O", 10, "Black’s king is safe.")
    val orthodox = "d4 d5 c4 e6 Nc3 Nf6 Bg5 Be7"
    you(orthodox, "e3", "Your dark-squared bishop is already out. Which pawn move now frees the other one?", "Everything holds together: d4 and c4 are guarded, and your other bishop can come to d3.")
    they("$orthodox e3", "O-O", 10, "Black’s king is safe.")
    you("$orthodox e3 O-O", "Nf3", "Which developing move keeps an eye on e5?", "Development first. From f3 the knight can jump to e5 when the time is right.")
    they("$orthodox e3 O-O Nf3", "Nbd7", 6, "Black brings another piece out, but blocks the c8 bishop for longer.")
    they("$orthodox e3 O-O Nf3", "h6", 5, "Black asks your bishop what it wants.")
    you("$orthodox e3 O-O Nf3 h6", "Bh4", "Your bishop is attacked. How do you keep looking at f6?", "The bishop stays on the diagonal, so Black’s knight still isn’t free.")
    they("$orthodox e3 O-O Nf3 h6 Bh4", "Nbd7", 10, "Black develops.")
    you("$orthodox e3 O-O Nf3 h6 Bh4 Nbd7", "Rc1", "The c-file is likely to open. Which piece should be there when it does?", "The rook gets there first. When pawns are traded on d5 or c4, this file is yours.")
    you("$orthodox e3 O-O Nf3 Nbd7", "Rc1", "The c-file is likely to open. Which piece should be there when it does?", "The rook gets there first. When pawns are traded on d5 or c4, this file is yours.")
    they("$orthodox e3 O-O Nf3 Nbd7 Rc1", "c6", 10, "Black makes d5 rock solid.")
    you("$orthodox e3 O-O Nf3 Nbd7 Rc1 c6", "Bd3", "One bishop is still at home. Where does it look at Black’s king?", "The bishop aims at h7, and you’re ready to castle.")

    // 2...dxc4
    you("d4 d5 c4 dxc4", "e3", "Black took your pawn. Which quiet move opens your bishop’s path to take it back?", "The bishop now attacks c4, and d4 is firm. You’ll get the pawn back with a good game.")
    other("d4 d5 c4 dxc4", "e4", "Also good, and more ambitious: you take the whole centre. e3 is simpler, because d4 stays guarded.")
    other("d4 d5 c4 dxc4", "Qa4+", "It does win the pawn back, but the queen will be chased. Your bishop can do the job and develop at the same time.")
    they("d4 d5 c4 dxc4 e3", "Nf6", 7, "Black develops and doesn’t try to keep the pawn.")
    they("d4 d5 c4 dxc4 e3", "b5", 5, "Black tries to hold on to the pawn. This is a mistake you can use.")
    you("d4 d5 c4 dxc4 e3 b5", "a4", "Black’s pawns lean on b5. How do you hit it straight away?", "The chain is attacked at its base before Black is ready.")
    they("d4 d5 c4 dxc4 e3 b5 a4", "c6", 10, "Black keeps holding on, and that loses material.")
    you("d4 d5 c4 dxc4 e3 b5 a4 c6", "axb5", "What happens when you open the a-file and the long diagonal?", "Now the pawn on b5 is short of help, and a8 is about to be in the open.")
    they("d4 d5 c4 dxc4 e3 b5 a4 c6 axb5", "cxb5", 10, "Black takes back and opens the long diagonal.")
    you("d4 d5 c4 dxc4 e3 b5 a4 c6 axb5 cxb5", "Qf3", "Look along the long diagonal to a8. Which queen move attacks something that can’t get away?", "The rook on a8 is attacked and can’t escape. Black has to give a piece to save it. That’s why Black shouldn’t hold on to the gambit pawn.")
    you("d4 d5 c4 dxc4 e3 Nf6", "Bxc4", "Your pawn is waiting to be collected. Which piece does it?", "The pawn is back, your bishop is active and looks at f7. White has an easy game.")
    they("d4 d5 c4 dxc4 e3 Nf6 Bxc4", "e6", 10, "Black blocks your bishop’s view of f7.")
    you("d4 d5 c4 dxc4 e3 Nf6 Bxc4 e6", "Nf3", "What’s left to do before you castle?", "A natural move that guards d4. You can castle next.")
    they("d4 d5 c4 dxc4 e3 Nf6 Bxc4 e6 Nf3", "c5", 10, "Black hits your centre: the right idea.")
    you("d4 d5 c4 dxc4 e3 Nf6 Bxc4 e6 Nf3 c5", "O-O", "The centre may open soon. What comes first?", "King safe first. Your rook can go to d1 or e1 when the centre opens.")

    // 2...c6
    you("d4 d5 c4 c6", "Nf3", "Which developing move guards d4 and looks at e5?", "Flexible and solid. You can still decide where the other pieces go.")
    they("d4 d5 c4 c6 Nf3", "Nf6", 10, "Black develops and guards d5.")
    you("d4 d5 c4 c6 Nf3 Nf6", "e3", "Black may take on c4 and try to keep the pawn with …b5. Which move guards c4 with your bishop?", "Now …dxc4 is simply met by Bxc4, and you have no trouble getting the pawn back.")
    they("d4 d5 c4 c6 Nf3 Nf6 e3", "Bf5", 6, "Black’s bishop gets outside the pawns: the reason people play the Slav.")
    they("d4 d5 c4 c6 Nf3 Nf6 e3", "e6", 5, "Black is very solid, but the c8 bishop is shut in again.")
    you("d4 d5 c4 c6 Nf3 Nf6 e3 Bf5", "Nc3", "Which piece can still add pressure on d5?", "One more attacker on d5, one more piece out.")
    they("d4 d5 c4 c6 Nf3 Nf6 e3 Bf5 Nc3", "e6", 10, "Black supports d5.")
    you("d4 d5 c4 c6 Nf3 Nf6 e3 Bf5 Nc3 e6", "Nh4", "Black’s best piece is the bishop on f5. Which of your pieces can go after it?", "Knights are happy to trade for a good bishop. If it steps back to g6, you take it and have the two bishops.")
    you("d4 d5 c4 c6 Nf3 Nf6 e3 e6", "Nc3", "Which piece adds pressure on d5?", "The knight presses d5 and gets ready to support e4.")
    they("d4 d5 c4 c6 Nf3 Nf6 e3 e6 Nc3", "Nbd7", 10, "Black develops.")
    you("d4 d5 c4 c6 Nf3 Nf6 e3 e6 Nc3 Nbd7", "Bd3", "Where does your bishop help you play e4 later?", "The bishop looks at h7 and supports e4. Castle next, then open the centre with e4.")

    achieved = "You have a strong centre, active pieces and a clear target on d5."
    plan = "Castle if you haven’t. Then look at two things: the c-file for your rook, and the push e4 to open the centre while your pieces are better placed."
    watchFor = "Watch for …c5 and …e5. Those are the moves that free Black, so know how you’ll answer them."
}
