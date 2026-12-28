package app.chessmind.chess.opening

import app.chessmind.chess.Side

internal val openGame = lesson(
    "open-game", "1…e5 against e4", Side.BLACK,
    "Meet 1.e4 in the middle of the board, and learn to face the attacks everyone tries.",
    recognisedAt = "e4 e5",
) {
    they("", "e4", 10, "White takes space in the centre.")
    you("e4", "e5", "White took space in the centre. How do you take your share and open paths for your own pieces?", "Now the centre is shared, and your queen and dark-squared bishop can come out.")
    they("e4 e5", "Nf3", 10, "White attacks your pawn on e5.")
    they("e4 e5", "Qh5", 5, "The early queen. It attacks e5 and looks at f7. Don’t panic, just develop.")
    they("e4 e5", "Bc4", 4, "White looks at f7.")
    they("e4 e5", "f4", 2, "The King’s Gambit: White offers a pawn for a quick attack.")
    you("e4 e5 Nf3", "Nc6", "Your e5 pawn is attacked. Which developing move defends it?", "e5 is defended and a piece is out. Always try to defend by developing.")
    wrong("e4 e5 Nf3", "f6", "This doesn’t really defend e5: White plays Nxe5, and if you take back, Qh5 check is a disaster. It also takes your knight’s best square.")
    wrong("e4 e5 Nf3", "Qf6", "It defends e5, but the queen stands on your knight’s square and will be chased. Use a knight.")
    other("e4 e5 Nf3", "Nf6", "That’s the Petroff: you attack e4 instead of defending. It’s a good opening with its own theory. Here we defend with the other knight.")
    other("e4 e5 Nf3", "d6", "That’s Philidor’s Defence. It holds e5 but shuts in your bishop on f8. The knight does the same job more actively.")

    they("e4 e5 Nf3 Nc6", "Bc4", 8, "The Italian. White looks at f7.")
    they("e4 e5 Nf3 Nc6", "Bb5", 7, "The Ruy Lopez. White puts pressure on the knight that defends e5.")
    they("e4 e5 Nf3 Nc6", "d4", 4, "The Scotch. White opens the centre at once.")
    they("e4 e5 Nf3 Nc6", "Nc3", 2, "White develops quietly.")

    // Italian
    val it = "e4 e5 Nf3 Nc6 Bc4"
    you(it, "Bc5", "White’s bishop looks at f7. Which developing move looks at White’s f2 and stops d4 for now?", "Your bishop takes its best diagonal, and Ng5 is no worry: your queen would just take the knight.")
    other(it, "Nf6", "A good move too, but then you have to know what to do about Ng5. With …Bc5 your queen guards g5.")
    wrong(it, "h6", "It stops Ng5, but it costs a move, and White uses that time to open the centre with d4. Develop instead.")
    they("$it Bc5", "c3", 7, "White wants to play d4 with support.")
    they("$it Bc5", "O-O", 5, "White’s king is safe first.")
    they("$it Bc5", "d3", 4, "White plays it quietly.")
    you("$it Bc5 c3", "Nf6", "White wants d4. Which move develops and makes White think about e4 first?", "You attack e4, so White can’t take the centre for free.")
    you("$it Bc5 O-O", "Nf6", "Which developing move also attacks something?", "The knight comes out and hits e4.")
    you("$it Bc5 d3", "Nf6", "White is quiet. Which piece brings you closer to castling?", "Your kingside is clear, so you can castle whenever you like.")
    they("$it Bc5 d3 Nf6", "O-O", 10, "White castles.")
    they("$it Bc5 O-O Nf6", "d3", 10, "White holds e4.")
    you("$it Bc5 O-O Nf6 d3", "d6", "Which pawn move makes e5 firm and lets your other bishop out?", "e5 is solid, and your light-squared bishop has a path.")
    they("$it Bc5 O-O Nf6 d3 d6", "c3", 10, "White gets d4 ready.")
    they("$it Bc5 c3 Nf6", "d3", 7, "White holds e4 and waits with d4.")
    they("$it Bc5 c3 Nf6", "d4", 5, "White goes for the centre.")
    you("$it Bc5 c3 Nf6 d3", "d6", "Which pawn move makes e5 firm and lets your other bishop out?", "e5 is solid, and your light-squared bishop has a path.")
    they("$it Bc5 c3 Nf6 d3 d6", "O-O", 10, "White castles.")
    you("$it Bc5 c3 Nf6 d3 d6 O-O", "O-O", "White’s king is safe. What about yours?", "Equal and healthy: every piece has a good square and nothing is weak.")
    val open = "$it Bc5 c3 Nf6 d4"
    you(open, "exd4", "White attacks your bishop and e5 at once. What’s the simplest answer?", "You remove the pawn that was pushing you around.")
    wrong(open, "Bd6", "The bishop is safe but it blocks your d-pawn, and White’s centre stays strong. Take on d4 instead.")
    they("$open exd4", "cxd4", 10, "White has two pawns in the centre, and your bishop is attacked.")
    you("$open exd4 cxd4", "Bb4+", "Your bishop is attacked. Where can it go and win time at once?", "Check! White has to respond, so the big centre never gets going.")
    wrong("$open exd4 cxd4", "Bb6", "The bishop is safe, but White gets to roll on with d5 and e5 and chases your knights. Give the check first.")
    they("$open exd4 cxd4 Bb4+", "Bd2", 10, "White blocks and offers a trade.")
    you("$open exd4 cxd4 Bb4+ Bd2", "Bxd2+", "White offers a trade. When the other side has more space, trading helps you. What do you do?", "One pair of pieces less, and White’s centre has one defender less.")
    they("$open exd4 cxd4 Bb4+ Bd2 Bxd2+", "Nbxd2", 10, "White takes back.")
    you("$open exd4 cxd4 Bb4+ Bd2 Bxd2+ Nbxd2", "d5", "White’s two pawns look strong side by side. How do you hit them now?", "The key move. The centre breaks up and White is left with a pawn on d4 that needs looking after.")

    // Ruy Lopez
    val ruy = "e4 e5 Nf3 Nc6 Bb5"
    you(ruy, "a6", "White’s bishop puts pressure on your knight. Which small move asks it what it wants?", "White has to decide: take the knight, or step back and let you gain space later. And taking on e5 doesn’t work for White yet.")
    they("$ruy a6", "Ba4", 7, "The bishop keeps the pressure.")
    they("$ruy a6", "Bxc6", 4, "White gives the bishop for the knight to spoil your pawns.")
    you("$ruy a6 Ba4", "Nf6", "Which developing move attacks e4?", "You develop and hit e4: White has something to think about too.")
    they("$ruy a6 Ba4 Nf6", "O-O", 10, "White castles and leaves e4 for a moment.")
    you("$ruy a6 Ba4 Nf6 O-O", "Be7", "Which calm move gets you ready to castle?", "Your king can castle now, and the e-file is covered.")
    they("$ruy a6 Ba4 Nf6 O-O Be7", "Re1", 10, "White guards e4, so now taking on c6 and then e5 is a real threat.")
    you("$ruy a6 Ba4 Nf6 O-O Be7 Re1", "b5", "Now White threatens to take on c6 and win e5. How do you chase the bishop away for good?", "The threat is gone, and you’ve gained space on the queenside.")
    they("$ruy a6 Ba4 Nf6 O-O Be7 Re1 b5", "Bb3", 10, "The bishop steps back and looks at f7.")
    you("$ruy a6 Ba4 Nf6 O-O Be7 Re1 b5 Bb3", "d6", "Which pawn move makes e5 firm and lets your last bishop out?", "e5 is solid. Castle next and you have the main line of the Ruy Lopez.")
    you("$ruy a6 Bxc6", "dxc6", "Take back. Which pawn opens a path for your bishop and queen?", "Your pieces come out easily. You have the two bishops, which is worth the doubled pawns.")
    they("$ruy a6 Bxc6 dxc6", "O-O", 6, "White castles. Now e5 really is attacked.")
    they("$ruy a6 Bxc6 dxc6", "Nxe5", 5, "White takes the pawn. It isn’t free.")
    you("$ruy a6 Bxc6 dxc6 Nxe5", "Qd4", "White’s knight and the pawn on e4 are both loose. Which queen move attacks them together?", "A fork. You win the pawn back and your queen stands well.")
    you("$ruy a6 Bxc6 dxc6 O-O", "f6", "Your e5 pawn needs a defender. Which pawn does it for good?", "Usually this pawn move is a bad idea, but White’s light-squared bishop is gone, so the diagonal to your king isn’t a problem.")
    they("$ruy a6 Bxc6 dxc6 O-O f6", "d4", 10, "White opens the centre.")
    you("$ruy a6 Bxc6 dxc6 O-O f6 d4", "exd4", "White hits e5 again. What’s the simplest answer?", "You trade the pawn that was under pressure, and the board opens for your bishops.")

    // Scotch
    val scotch = "e4 e5 Nf3 Nc6 d4"
    you(scotch, "exd4", "White attacks e5 a second time. What do you do about it?", "Take. If you let White take on e5 you’d be fighting to get the pawn back.")
    they("$scotch exd4", "Nxd4", 10, "White’s knight stands in the centre.")
    you("$scotch exd4 Nxd4", "Nf6", "Which developing move makes White look after e4?", "You develop with a threat, so White doesn’t get to enjoy the centre.")
    they("$scotch exd4 Nxd4 Nf6", "Nc3", 10, "White defends e4.")
    you("$scotch exd4 Nxd4 Nf6 Nc3", "Bb4", "White’s knight on c3 guards e4. How do you weaken that guard?", "The knight is pinned, so e4 is under threat again.")
    they("$scotch exd4 Nxd4 Nf6 Nc3 Bb4", "Nxc6", 10, "White trades before you can take on e4.")
    you("$scotch exd4 Nxd4 Nf6 Nc3 Bb4 Nxc6", "bxc6", "Take back. Which pawn helps you fight for d5?", "The pawn on c6 supports …d5, and the queens stay on. You also get the b-file.")
    they("$scotch exd4 Nxd4 Nf6 Nc3 Bb4 Nxc6 bxc6", "Bd3", 10, "White guards e4 and gets ready to castle.")
    you("$scotch exd4 Nxd4 Nf6 Nc3 Bb4 Nxc6 bxc6 Bd3", "d5", "You’ve been preparing one move in the centre. Is it time?", "Yes. You take your full share of the centre, and your last bishop is free.")

    // Four Knights
    val four = "e4 e5 Nf3 Nc6 Nc3"
    you(four, "Nf6", "White develops quietly. What’s your most natural answer?", "Every knight is out and the position is balanced.")
    they("$four Nf6", "Bb5", 6, "White puts pressure on your knight, as in the Ruy Lopez.")
    they("$four Nf6", "d4", 5, "White opens the centre.")
    you("$four Nf6 Bb5", "Bb4", "What can you do that White just did?", "The same pressure in the other direction. You’re both one move from castling.")
    they("$four Nf6 Bb5 Bb4", "O-O", 10, "White castles.")
    you("$four Nf6 Bb5 Bb4 O-O", "O-O", "White’s king is safe. What about yours?", "Safe and equal. Next comes …d6 to make e5 firm.")
    you("$four Nf6 d4", "exd4", "White attacks e5. What do you do about it?", "Take. The knight will come to d4, and then you put pressure on e4.")
    they("$four Nf6 d4 exd4", "Nxd4", 10, "White takes back in the centre.")

    // Bishop's Opening
    you("e4 e5 Bc4", "Nf6", "White looks at f7 but hasn’t attacked e5. Which move develops with a threat?", "You attack e4 before White is ready.")
    they("e4 e5 Bc4 Nf6", "d3", 10, "White holds e4.")
    you("e4 e5 Bc4 Nf6 d3", "Nc6", "Which piece guards e5 and joins the game?", "e5 is guarded and both knights are out.")
    they("e4 e5 Bc4 Nf6 d3 Nc6", "Nf3", 10, "White develops: this is an Italian now.")
    you("e4 e5 Bc4 Nf6 d3 Nc6 Nf3", "Bc5", "Where does your bishop have the longest view?", "On c5 it looks at f2. You can castle next.")
    they("e4 e5 Bc4 Nf6 d3 Nc6 Nf3 Bc5", "O-O", 10, "White castles.")

    // Early queen
    you("e4 e5 Qh5", "Nc6", "The queen attacks e5. How do you defend it with a developing move?", "e5 is safe. The queen is out alone, and soon you’ll gain time by chasing it.")
    wrong("e4 e5 Qh5", "g6", "Careful: Qxe5 is check, and it also attacks your rook in the corner. Guard e5 first.")
    wrong("e4 e5 Qh5", "Ke7", "Qxe5 is mate. Guard e5 with a knight instead.")
    they("e4 e5 Qh5 Nc6", "Bc4", 10, "White threatens mate on f7!")
    you("e4 e5 Qh5 Nc6 Bc4", "g6", "White threatens Qxf7, which is mate. How do you stop it and chase the queen?", "The mate is stopped and the queen has to move again.")
    wrong("e4 e5 Qh5 Nc6 Bc4", "Nf6", "It attacks the queen, but White doesn’t care: Qxf7 is mate.")
    they("e4 e5 Qh5 Nc6 Bc4 g6", "Qf3", 10, "White threatens mate on f7 again.")
    you("e4 e5 Qh5 Nc6 Bc4 g6 Qf3", "Nf6", "The threat on f7 is back. Which developing move blocks it?", "Blocked, and you’re ahead in development. White moved the queen twice and you brought out two knights.")
    they("e4 e5 Qh5 Nc6 Bc4 g6 Qf3 Nf6", "Ne2", 10, "White finally develops a knight.")
    you("e4 e5 Qh5 Nc6 Bc4 g6 Qf3 Nf6 Ne2", "Bg7", "Your g-pawn has moved. Which square is made for your bishop?", "Castling comes next. You’ve met the early queen by simply developing.")

    // King's Gambit
    you("e4 e5 f4", "d5", "White offers a pawn to open lines at your king. How can you hit back in the centre instead?", "You answer an attack on the side with a move in the centre, and your pieces get out fast.")
    other("e4 e5 f4", "exf4", "Taking is good too, but then White gets the open game they want. Hitting the centre is easier to play.")
    they("e4 e5 f4 d5", "exd5", 10, "White takes in the centre.")
    you("e4 e5 f4 d5 exd5", "exf4", "Which capture leaves White’s king with less cover?", "White’s f-pawn is gone, and the king on e1 feels it.")
    they("e4 e5 f4 d5 exd5 exf4", "Nf3", 10, "White stops the check on h4.")
    you("e4 e5 f4 d5 exd5 exf4 Nf3", "Nf6", "Which developing move attacks d5?", "You develop and attack the extra pawn. Castle soon and White’s king is the one with worries.")

    achieved = "You have your share of the centre, and your pieces came out with threats."
    plan = "Get castled if you aren’t yet. Then look for …d5: in these positions that push frees everything you have."
    watchFor = "Keep an eye on f7 until you’ve castled. Most quick attacks against 1…e5 are aimed there."
}

internal val caroKann = lesson(
    "caro-kann", "Caro-Kann Defence", Side.BLACK,
    "Solid against 1.e4: you fight for d5 and your bishop gets out before the door closes.",
    recognisedAt = "e4 c6",
) {
    they("", "e4", 10, "White takes space in the centre.")
    you("e4", "c6", "You want a pawn on d5 with another pawn behind it. Which small move prepares that?", "The Caro-Kann. Next comes …d5, and if White takes, you take back with a pawn.")
    they("e4 c6", "d4", 10, "White takes the whole centre, for the moment.")
    they("e4 c6", "Nc3", 4, "White develops first.")
    you("e4 c6 d4", "d5", "White has two pawns in the centre. How do you challenge them?", "This is what …c6 was for: e4 is attacked, and d5 has support.")
    you("e4 c6 Nc3", "d5", "What was …c6 for?", "You take your place in the centre and attack e4.")
    they("e4 c6 Nc3 d5", "Nf3", 6, "White keeps the d-pawn back.")
    they("e4 c6 Nc3 d5", "d4", 5, "White takes the centre.")
    you("e4 c6 Nc3 d5 Nf3", "Bg4", "White’s knight blocks the queen’s path. Which piece can pin it, before you play …e6?", "Your light-squared bishop is out, and the knight on f3 is pinned.")
    they("e4 c6 Nc3 d5 Nf3 Bg4", "h3", 10, "White asks the bishop to decide.")
    you("e4 c6 Nc3 d5 Nf3 Bg4 h3", "Bxf3", "Trade, or step back? If you go to h5, White chases you with g4 and jumps to e5. So?", "A clean trade. Your pawns will stand on light squares, so this is the bishop you miss least.")
    they("e4 c6 Nc3 d5 Nf3 Bg4 h3 Bxf3", "Qxf3", 10, "White takes back with the queen.")
    you("e4 c6 Nc3 d5 Nf3 Bg4 h3 Bxf3 Qxf3", "e6", "Which pawn move makes d5 rock solid and lets your other bishop out?", "Hard to break down. Next: …Nf6 and castle.")

    they("e4 c6 d4 d5", "e5", 7, "The Advance. White takes space, but the centre is closed now.")
    they("e4 c6 d4 d5", "exd5", 6, "The Exchange. White opens the game a little.")
    they("e4 c6 d4 d5", "Nc3", 6, "White defends e4 and keeps the tension.")

    // Advance
    val adv = "e4 c6 d4 d5 e5"
    you(adv, "Bf5", "You’ll soon play …e6. Which piece must get out before that door closes?", "This is the point of the Caro-Kann: the bishop is outside the pawns, unlike in the French.")
    wrong(adv, "e6", "It’s solid, but it shuts in your bishop on c8 for a long time. Bring it out first.")
    other(adv, "c5", "Hitting the centre at once is playable, but the main road gets the bishop out first.")
    they("$adv Bf5", "Nf3", 7, "White develops quietly.")
    they("$adv Bf5", "Bd3", 5, "White offers to trade your good bishop.")
    they("$adv Bf5", "h4", 3, "White wants to trap your bishop with g4 and h5.")
    you("$adv Bf5 Nf3", "e6", "Your bishop is out. Now which pawn move supports d5 and frees the other bishop?", "Your pawns form a strong chain, and both bishops have a path.")
    they("$adv Bf5 Nf3 e6", "Be2", 10, "White gets ready to castle.")
    you("$adv Bf5 Nf3 e6 Be2", "Nd7", "Which knight move helps you hit the centre with …c5 later?", "From d7 the knight supports …c5 and leaves your c-pawn free to move.")
    they("$adv Bf5 Nf3 e6 Be2 Nd7", "O-O", 10, "White castles.")
    you("$adv Bf5 Nf3 e6 Be2 Nd7 O-O", "Ne7", "f6 isn’t available, because a pawn covers it. Where does your other knight go?", "The knight can go on to g6 or c8 and help your centre. Then comes …c5.")
    you("$adv Bf5 Bd3", "Bxd3", "White offers a trade. Look at your pawns on light squares: is this trade good for you?", "Yes. The bishop would have had less and less to do behind your pawns.")
    they("$adv Bf5 Bd3 Bxd3", "Qxd3", 10, "White takes back.")
    you("$adv Bf5 Bd3 Bxd3 Qxd3", "e6", "Which pawn move supports d5 and frees your other bishop?", "Solid. White has space but nothing to attack.")
    they("$adv Bf5 Bd3 Bxd3 Qxd3 e6", "Nf3", 10, "White develops.")
    you("$adv Bf5 Bd3 Bxd3 Qxd3 e6 Nf3", "c5", "White’s pawns are on d4 and e5. Which push hits the front of the chain where it’s attached?", "The move Black always wants here. If d4 falls, e5 becomes weak too.")
    you("$adv Bf5 h4", "h5", "White wants to chase your bishop with g4 and trap it. Which pawn stops that plan?", "g4 no longer works, and your bishop is safe.")
    wrong("$adv Bf5 h4", "e6", "Natural, but g4 chases your bishop: after …Be4 f3 Bg6 h5 it’s trapped.")
    they("$adv Bf5 h4 h5", "c4", 10, "White tries to open the centre.")
    you("$adv Bf5 h4 h5 c4", "e6", "Is it safe to make d5 solid now?", "Yes: the bishop has its squares, and d5 is firmly held.")

    // Exchange
    val ex = "e4 c6 d4 d5 exd5"
    you(ex, "cxd5", "Take back. Which way keeps a pawn in the centre?", "Your d-pawn is backed up and the game is balanced.")
    wrong(ex, "Qxd5", "Your queen comes out early and Nc3 or c4 will chase it. You played …c6 so that a pawn could take back.")
    they("$ex cxd5", "Bd3", 6, "White stops your bishop from going to f5.")
    they("$ex cxd5", "c4", 5, "The Panov Attack: White wants open lines.")
    you("$ex cxd5 Bd3", "Nc6", "Which developing move attacks d4?", "You develop and White has to look after d4.")
    they("$ex cxd5 Bd3 Nc6", "c3", 10, "White guards d4.")
    you("$ex cxd5 Bd3 Nc6 c3", "Nf6", "Which knight move brings you closer to castling?", "Both knights are out, and your bishop can go to g4 before you play …e6.")
    they("$ex cxd5 Bd3 Nc6 c3 Nf6", "Bf4", 10, "White’s bishop takes a good diagonal.")
    you("$ex cxd5 Bd3 Nc6 c3 Nf6 Bf4", "Bg4", "f5 is covered. On which other square is your bishop outside the pawns?", "Out before …e6. It also stops White’s knight from coming to f3 in comfort.")
    you("$ex cxd5 c4", "Nf6", "White hits d5. Which developing move defends it?", "d5 is guarded and a piece is out.")
    they("$ex cxd5 c4 Nf6", "Nc3", 10, "White adds pressure on d5.")
    you("$ex cxd5 c4 Nf6 Nc3", "e6", "d5 is under pressure from two sides. Which pawn makes it solid?", "Here the bishop on c8 can wait: d5 comes first.")
    they("$ex cxd5 c4 Nf6 Nc3 e6", "Nf3", 10, "White develops.")
    you("$ex cxd5 c4 Nf6 Nc3 e6 Nf3", "Be7", "What’s between you and castling?", "You castle next. White will be left with a pawn on d4 that needs constant care.")

    // Classical
    val cl = "e4 c6 d4 d5 Nc3"
    you(cl, "dxe4", "White defended e4. How do you make room for your bishop on f5?", "You take, and White’s knight will land on e4, where your bishop can bother it.")
    they("$cl dxe4", "Nxe4", 10, "White’s knight is in the centre.")
    you("$cl dxe4 Nxe4", "Bf5", "Which piece can come out and attack the knight?", "The bishop is out, with a threat.")
    they("$cl dxe4 Nxe4 Bf5", "Ng3", 10, "White moves the knight and attacks your bishop.")
    you("$cl dxe4 Nxe4 Bf5 Ng3", "Bg6", "Your bishop is attacked. Where does it keep its diagonal?", "It stays on the same diagonal, looking at c2.")
    they("$cl dxe4 Nxe4 Bf5 Ng3 Bg6", "h4", 6, "White wants to trap your bishop with h5.")
    they("$cl dxe4 Nxe4 Bf5 Ng3 Bg6", "Nf3", 5, "White develops.")
    you("$cl dxe4 Nxe4 Bf5 Ng3 Bg6 h4", "h6", "White threatens h5, which would trap your bishop. Which small move makes room?", "Now the bishop has h7 to go to.")
    wrong("$cl dxe4 Nxe4 Bf5 Ng3 Bg6 h4", "e6", "White plays h5 and your bishop has nowhere good to go. Make room for it first.")
    they("$cl dxe4 Nxe4 Bf5 Ng3 Bg6 h4 h6", "Nf3", 10, "White wants to jump to e5.")
    you("$cl dxe4 Nxe4 Bf5 Ng3 Bg6 h4 h6 Nf3", "Nd7", "White’s knight would like to go to e5. Which developing move stops that?", "e5 is covered. Next: …Ngf6, …e6, and your king gets safe.")
    you("$cl dxe4 Nxe4 Bf5 Ng3 Bg6 Nf3", "Nd7", "White’s knight would like to go to e5. Which developing move stops that?", "e5 is covered. Next: …Ngf6, …e6, and your king gets safe.")

    achieved = "Your pawns are solid and your light-squared bishop got out before …e6 or was traded for a good price."
    plan = "Finish developing and castle. Then look for …c5: it’s the move that hits White’s centre and gives your pieces room."
    watchFor = "Watch your light-squared bishop when White pushes the g- and h-pawns. Give it a way back in time."
}

internal val queensGambitDeclined = lesson(
    "qgd", "Queen’s Gambit Declined", Side.BLACK,
    "A firm answer to 1.d4: hold d5, develop, and strike back with …c5.",
    recognisedAt = "d4 d5 c4 e6",
) {
    they("", "d4", 10, "White takes the centre.")
    you("d4", "d5", "White wants to play e4 too. Which move stops that and takes your share?", "Now e4 is covered, and the centre is shared.")
    they("d4 d5", "c4", 10, "The Queen’s Gambit. White offers a side pawn to pull you out of the centre.")
    they("d4 d5", "Nf3", 4, "White develops first.")
    they("d4 d5", "Bf4", 4, "The London System. White wants a fixed set-up.")
    you("d4 d5 c4", "e6", "You don’t have to take the pawn. How do you hold d5 with a pawn and open a path for a bishop?", "d5 is held by a pawn, and your dark-squared bishop is free. If White takes, you take back and stay in the centre.")
    other("d4 d5 c4", "dxc4", "You can take, but don’t try to keep the pawn: White gets the centre and wins it back. Holding d5 is firmer.")
    other("d4 d5 c4", "c6", "That’s the Slav, a good opening too. Here we hold d5 with the e-pawn and develop quickly.")
    other("d4 d5 c4", "Nf6", "White takes on d5, and when you take back with the knight, e4 chases it and White owns the centre. Hold d5 with a pawn.")

    they("d4 d5 c4 e6", "Nc3", 8, "White adds pressure on d5.")
    they("d4 d5 c4 e6", "Nf3", 5, "White develops.")
    you("d4 d5 c4 e6 Nc3", "Nf6", "White adds an attacker to d5. How do you add a defender?", "d5 has enough support, and e4 is covered as well.")
    you("d4 d5 c4 e6 Nf3", "Nf6", "Which developing move covers both d5 and e4?", "The natural square: it guards the centre and brings you closer to castling.")
    they("d4 d5 c4 e6 Nf3 Nf6", "Nc3", 7, "White adds pressure on d5.")
    they("d4 d5 c4 e6 Nf3 Nf6", "g3", 3, "The Catalan: White’s bishop is going to g2.")
    you("d4 d5 c4 e6 Nf3 Nf6 g3", "Be7", "What gets you ready to castle?", "Simple and sound. Your king will be safe before anything opens.")
    they("d4 d5 c4 e6 Nf3 Nf6 g3 Be7", "Bg2", 10, "White’s bishop looks at d5.")
    you("d4 d5 c4 e6 Nf3 Nf6 g3 Be7 Bg2", "O-O", "What does your king want?", "Safe. Next you can think about …dxc4 or …c5.")

    they("d4 d5 c4 e6 Nc3 Nf6", "Bg5", 7, "White pins your knight, so d5 has one defender less.")
    they("d4 d5 c4 e6 Nc3 Nf6", "cxd5", 6, "The Exchange. White fixes the pawns.")
    they("d4 d5 c4 e6 Nc3 Nf6", "Nf3", 5, "White develops.")
    val main = "d4 d5 c4 e6 Nc3 Nf6"
    you("$main Bg5", "Be7", "Your knight is pinned to the queen. Which developing move breaks the pin?", "The pin is gone and you can castle.")
    wrong("$main Bg5", "h6", "White can take your knight and you have to take back with the queen, which then becomes a target. Break the pin with the bishop first.")
    they("$main Bg5 Be7", "e3", 7, "White frees the other bishop.")
    they("$main Bg5 Be7", "Nf3", 5, "White develops.")
    you("$main Bg5 Be7 e3", "O-O", "What does your king want before the centre opens?", "Safe. Now you can think about freeing your game.")
    you("$main Bg5 Be7 Nf3", "O-O", "What does your king want before the centre opens?", "Safe. Now you can think about freeing your game.")
    they("$main Bg5 Be7 Nf3 O-O", "e3", 10, "White frees the other bishop.")
    they("$main Bg5 Be7 e3 O-O", "Nf3", 10, "White develops.")
    you("$main Bg5 Be7 e3 O-O Nf3", "h6", "White’s bishop is on g5. Which small move asks it to decide?", "White has to choose, and your king has an escape square for later.")
    they("$main Bg5 Be7 e3 O-O Nf3 h6", "Bh4", 7, "The bishop keeps looking at f6.")
    they("$main Bg5 Be7 e3 O-O Nf3 h6", "Bxf6", 4, "White gives the bishop for your knight.")
    you("$main Bg5 Be7 e3 O-O Nf3 h6 Bxf6", "Bxf6", "Take back. Which piece does it and looks at d4?", "You have the two bishops, and this one presses on d4.")
    you("$main Bg5 Be7 e3 O-O Nf3 h6 Bh4", "b6", "Your problem piece is the bishop on c8, stuck behind e6. Where could it go instead?", "The bishop gets b7 and a long diagonal. That solves Black’s main problem in this opening.")

    you("$main cxd5", "exd5", "Take back. Which way opens a path for your bishop on c8?", "Your problem bishop is suddenly free. That’s the good side of the Exchange for you.")
    they("$main cxd5 exd5", "Bg5", 10, "White pins your knight.")
    you("$main cxd5 exd5 Bg5", "Be7", "How do you break the pin?", "The pin is gone and you’re ready to castle.")
    they("$main cxd5 exd5 Bg5 Be7", "e3", 10, "White frees the other bishop.")
    you("$main cxd5 exd5 Bg5 Be7 e3", "O-O", "What does your king want?", "Safe. White will often push pawns on the queenside, and you’ll play in the centre and on the kingside.")
    they("$main cxd5 exd5 Bg5 Be7 e3 O-O", "Bd3", 10, "White looks at h7.")
    you("$main cxd5 exd5 Bg5 Be7 e3 O-O Bd3", "Nbd7", "Which piece backs up your other knight?", "If White takes on f6, a knight takes back. Next: …Re8 and …Nf8, a very solid set-up.")

    you("$main Nf3", "Be7", "What gets you ready to castle?", "Simple development. You can castle whatever White does.")
    they("$main Nf3 Be7", "Bg5", 6, "White pins your knight, but your bishop has already dealt with it.")
    they("$main Nf3 Be7", "Bf4", 5, "White’s bishop takes the long diagonal.")
    you("$main Nf3 Be7 Bf4", "O-O", "What does your king want?", "Safe. Now you can hit the centre.")
    they("$main Nf3 Be7 Bf4 O-O", "e3", 10, "White supports d4.")
    you("$main Nf3 Be7 Bf4 O-O e3", "c5", "Your king is safe. Which push hits White’s centre?", "The freeing move. Your pieces get room, and d4 is under pressure.")

    // 2.Nf3
    you("d4 d5 Nf3", "Nf6", "Which developing move covers e4?", "The same good square. You’re ready for whatever White chooses.")
    they("d4 d5 Nf3 Nf6", "c4", 7, "Now it’s a Queen’s Gambit after all.")
    they("d4 d5 Nf3 Nf6", "Bf4", 5, "White goes for the London.")
    you("d4 d5 Nf3 Nf6 c4", "e6", "How do you hold d5 with a pawn?", "d5 is firm, and your dark-squared bishop is free.")
    you("d4 d5 Nf3 Nf6 Bf4", "c5", "White’s bishop left the queenside. Which push hits the centre at once?", "Against the London this is the active answer: d4 is attacked, and your queen can come to b6.")
    they("d4 d5 Nf3 Nf6 Bf4 c5", "e3", 10, "White supports d4.")

    // London
    you("d4 d5 Bf4", "Nf6", "Which developing move covers e4?", "The natural square for the knight. Next you’ll hit the centre.")
    they("d4 d5 Bf4 Nf6", "e3", 7, "White supports d4.")
    they("d4 d5 Bf4 Nf6", "Nf3", 5, "White develops.")
    you("d4 d5 Bf4 Nf6 e3", "c5", "White’s bishop left the queenside. Which push hits the centre?", "The active answer to the London: d4 is attacked, and your queen can come to b6.")
    they("d4 d5 Bf4 Nf6 e3 c5", "Nf3", 5, "White guards d4.")
    they("d4 d5 Bf4 Nf6 e3 c5", "c3", 6, "White builds the London triangle.")
    you("d4 d5 Bf4 Nf6 e3 c5 c3", "Nc6", "Which developing move adds pressure on d4?", "One more piece on d4.")
    you("d4 d5 Bf4 Nf6 e3 c5 Nf3", "Nc6", "Which developing move adds pressure on d4?", "One more piece on d4.")
    they("d4 d5 Bf4 Nf6 e3 c5 Nf3 Nc6", "c3", 10, "White builds the London triangle.")
    they("d4 d5 Bf4 Nf6 e3 c5 c3 Nc6", "Nf3", 10, "White develops.")
    you("d4 d5 Bf4 Nf6 e3 c5 c3 Nc6 Nf3", "Qb6", "White’s bishop no longer guards the queenside. Which queen move hits the pawn it left behind?", "b2 is attacked. White has to spend time on it, and your queen also looks at d4.")

    achieved = "d5 is firmly held, your pieces are developed and your king is safe or about to be."
    plan = "Two jobs from here: find your light-squared bishop a diagonal, and hit White’s centre with …c5 when your pieces support it."
    watchFor = "Watch the c-file. If White trades there and gets a rook on it first, your queenside pawns become targets."
}
