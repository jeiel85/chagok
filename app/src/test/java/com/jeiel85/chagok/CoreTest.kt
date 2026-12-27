package com.jeiel85.chagok

import com.jeiel85.chagok.core.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class CoreTest {
    private fun card(suit: Int, rank: Int) = suit * RANKS + rank - 1   // rank as on the card: 1 the ace, 13 the king
    private val S = 0; private val H = 1; private val C = 2; private val D = 3
    /** A table with nothing on it, to lay cards on by hand. */
    private fun bare() = Table(1).also { t -> t.stock.clear(); t.waste.clear(); for (p in 0 until PILES) { t.piles[p].clear(); t.down[p] = 0 } }
    private fun same(a: Table, b: Table) = a.stock == b.stock && a.waste == b.waste && a.home.contentEquals(b.home) && a.down.contentEquals(b.down) && (0 until PILES).all { a.piles[it] == b.piles[it] }
    /** Every move that may be made now. */
    private fun all(t: Table): List<Move> {
        val out = ArrayList<Move>(); val to = (0 until PILES) + HOME
        if (t.may(Move.DRAW)) out += Move.DRAW
        for (d in to) if (t.may(Move(WASTE, d))) out += Move(WASTE, d)
        for (s in 0 until PILES) for (n in 1..RANKS) for (d in to) if (t.may(Move(s, d, n))) out += Move(s, d, n)
        for (k in 0 until SUITS) for (d in 0 until PILES) if (t.may(Move(HOME, d, 1, k))) out += Move(HOME, d, 1, k)
        return out
    }

    @Test fun `a deal lays out all fifty-two cards, and the same number always the same deal`() {
        val t = Table(5); val seen = HashSet<Int>()
        for (p in 0 until PILES) { assertEquals(p + 1, t.piles[p].size); assertEquals("all but the top card face down", p, t.down[p]); seen += t.piles[p] }
        assertEquals(24, t.stock.size); assertTrue(t.waste.isEmpty()); seen += t.stock; assertEquals(CARDS, seen.size); assertTrue(seen.all { it in 0 until CARDS })
        assertTrue(same(t, Table(5))); assertFalse(same(t, Table(6))); assertFalse(t.won); assertFalse(t.open)
        // (The list of deals that can be won holds numbers: a number must go on meaning the same deal.)
        assertEquals(listOf(0, 14, 50, 5, 8, 3, 42, 20), mixed(1).take(8)); assertEquals(mixed(1).toList(), mixed(1).toList()); assertEquals(CARDS, mixed(123456789).toSet().size); assertEquals(CARDS, mixed(0).toSet().size)
    }

    @Test fun `cards are turned from the stock one at a time, and the waste is turned over as often as one likes`() {
        val t = Table(3); val order = t.stock.reversed()
        for (i in 0 until 24) { assertTrue(t.play(Move.DRAW)); assertEquals(order[i], t.waste.last()); assertEquals(23 - i, t.stock.size) }
        val before = t.waste.toList(); assertTrue("the stock being empty, the waste is turned over", t.play(Move.DRAW)); assertTrue(t.waste.isEmpty()); assertEquals(24, t.stock.size)
        for (i in 0 until 24) { t.play(Move.DRAW); assertEquals("the cards come again in the order they came", order[i], t.waste.last()) }
        assertEquals(before, t.waste); assertEquals(49, t.moves)
        val bare = bare(); assertFalse("with no card in the stock or the waste there is nothing to turn", bare.play(Move.DRAW))
    }

    @Test fun `on the piles cards go down in rank and change colour, and only a king goes to an empty pile`() {
        val t = bare(); t.piles[0] += card(S, 8); t.piles[1] += card(H, 7); t.piles[2] += card(D, 7); t.piles[3] += card(C, 7); t.piles[4] += card(H, 6); t.piles[5] += card(S, 13)
        assertTrue(t.fits(card(H, 7), 0)); assertTrue(t.fits(card(D, 7), 0)); assertFalse("the same colour", t.fits(card(C, 7), 0)); assertFalse("two lower", t.fits(card(H, 6), 0)); assertFalse("higher", t.fits(card(H, 9), 0))
        assertFalse("only a king on an empty pile", t.fits(card(H, 7), 6)); assertTrue(t.fits(card(S, 13), 6)); assertTrue(t.fits(card(D, 13), 6))
        assertFalse(t.play(Move(3, 0))); assertFalse(t.play(Move(4, 0))); assertFalse(t.play(Move(1, 6))); assertFalse("onto itself", t.play(Move(1, 1)))
        assertTrue(t.play(Move(1, 0))); assertEquals(listOf(card(S, 8), card(H, 7)), t.piles[0]); assertTrue(t.piles[1].isEmpty())
        assertTrue("a king to an empty pile", t.play(Move(5, 1))); assertEquals(listOf(card(S, 13)), t.piles[1])
        assertFalse("there is no eighth pile", t.may(Move(0, 7))); assertFalse(t.may(Move(0, STOCK))); assertFalse(t.may(Move(9, 0)))
    }

    @Test fun `a run is moved as one, and the card left on top is turned up`() {
        val t = bare(); t.piles[0] += listOf(card(D, 2), card(C, 9), card(S, 6), card(H, 5), card(C, 4)); t.down[0] = 2; t.piles[1] += card(D, 7); t.piles[2] += card(C, 6)
        assertFalse("a card that lies face down is not moved", t.may(Move(0, 1, 4))); assertFalse("nor more cards than the pile has", t.may(Move(0, 1, 6)))
        assertFalse("the run's lowest card must fit", t.play(Move(0, 1, 2))); assertTrue("part of a run", t.may(Move(0, 2, 2)))
        assertTrue(t.play(Move(0, 1, 3))); assertEquals(listOf(card(D, 7), card(S, 6), card(H, 5), card(C, 4)), t.piles[1]); assertEquals(listOf(card(D, 2), card(C, 9)), t.piles[0]); assertEquals("the nine is turned up", 1, t.down[0])
        assertTrue(t.undo()); assertEquals(2, t.down[0]); assertEquals(5, t.piles[0].size); assertEquals(listOf(card(D, 7)), t.piles[1])
        assertTrue(t.play(Move(0, 2, 2))); assertEquals("nothing is turned while a face-up card is on top", 2, t.down[0]); assertEquals(listOf(card(D, 2), card(C, 9), card(S, 6)), t.piles[0])
        assertEquals("a move taken back is still a move that was made", 2, t.moves); assertEquals(1, t.depth)
    }

    @Test fun `each suit is built up at home from its ace, one card at a time, and a card can come back`() {
        val t = bare(); t.piles[0] += listOf(card(H, 3), card(S, 2), card(H, 1)); t.piles[1] += card(S, 1); t.piles[2] += card(H, 2); t.piles[3] += card(D, 3); t.waste += card(C, 1)
        assertFalse("a two before its ace", t.play(Move(2, HOME))); assertFalse("two cards at once", t.may(Move(0, HOME, 2)))
        assertTrue(t.play(Move(0, HOME))); assertTrue(t.play(Move(2, HOME))); assertTrue(t.play(Move(WASTE, HOME))); assertTrue(t.play(Move(1, HOME))); assertTrue(t.play(Move(0, HOME)))
        assertArrayEquals(intArrayOf(2, 2, 1, 0), t.home); assertTrue(t.waste.isEmpty()); assertEquals(listOf(card(H, 3)), t.piles[0])
        assertFalse("the two of spades does not go to an empty pile", t.may(Move(HOME, 1, 1, S))); assertFalse("nor the two of hearts onto the three of hearts", t.may(Move(HOME, 0, 1, H)))
        assertTrue("but the two of spades onto the three of diamonds", t.play(Move(HOME, 3, 1, S)))
        assertEquals(listOf(card(D, 3), card(S, 2)), t.piles[3]); assertArrayEquals(intArrayOf(1, 2, 1, 0), t.home); assertFalse("an empty home gives nothing", t.may(Move(HOME, 0, 1, D)))
        repeat(6) { assertTrue(t.undo()) }; assertFalse(t.undo())
        assertArrayEquals(IntArray(4), t.home); assertEquals(listOf(card(H, 3), card(S, 2), card(H, 1)), t.piles[0]); assertEquals(listOf(card(C, 1)), t.waste); assertEquals(listOf(card(H, 2)), t.piles[2])
    }

    @Test fun `every move can be taken back, all the way to the deal`() {
        for (seed in 1..12) {
            val t = Table(seed); val chance = Random(seed); var n = 0
            while (n < 400 && !t.won) { val can = all(t); if (can.isEmpty()) break; assertTrue(t.play(can[chance.nextInt(can.size)])); n++ }
            // The cards are still the fifty-two, each once, and the face-down ones are under the face-up ones.
            val seen = ArrayList<Int>(); seen += t.stock; seen += t.waste; for (p in t.piles) seen += p; for (k in 0 until SUITS) for (r in 0 until t.home[k]) seen += k * RANKS + r
            assertEquals(CARDS, seen.size); assertEquals(CARDS, seen.toSet().size)
            for (p in 0 until PILES) { assertTrue(t.down[p] in 0..t.piles[p].size); assertTrue("a pile with cards shows its top card", t.piles[p].isEmpty() || t.down[p] < t.piles[p].size) }
            // What is written down gives the same game again.
            val again = Table.after(seed, t.line); assertTrue(again != null && same(t, again)); assertEquals(n, t.depth); assertEquals(n * 3, t.line.length)
            while (t.undo()) Unit
            assertTrue("seed $seed: taken back to the deal", same(t, Table(seed))); assertEquals(0, t.depth); assertEquals(n, t.moves)
        }
    }

    @Test fun `the piles' face-up cards always lie in a run`() {
        for (seed in 1..8) {
            val t = Table(seed); val chance = Random(seed * 7)
            repeat(300) {
                val can = all(t); if (can.isEmpty() || t.won) return@repeat
                t.play(can[chance.nextInt(can.size)])
                for (p in 0 until PILES) for (k in t.down[p] + 1 until t.piles[p].size) { val a = t.piles[p][k - 1]; val b = t.piles[p][k]; assertTrue(red(a) != red(b) && rank(a) == rank(b) + 1) }
            }
        }
    }

    @Test fun `a touch on a card sends it home if it can go, else to the leftmost pile that takes it`() {
        val t = bare(); t.piles[0] += listOf(card(D, 9), card(S, 8)); t.down[0] = 1; t.piles[1] += card(H, 9); t.piles[2] += card(D, 9); t.piles[3] += card(H, 1); t.piles[4] += listOf(card(C, 5), card(S, 13), card(H, 12)); t.down[4] = 1
        t.piles[5] += card(C, 13); t.waste += card(S, 8)
        assertEquals("an ace goes home", Move(3, HOME), t.wish(3, 0))
        assertEquals("the leftmost pile that takes it", Move(0, 1), t.wish(0, 1)); assertEquals(Move(WASTE, 1), t.wish(WASTE))
        assertNull("a card that lies face down", t.wish(0, 0)); assertNull("no such card", t.wish(0, 2)); assertNull("nowhere to go", t.wish(1, 0))
        assertEquals("a king with its run to the empty pile", Move(4, 6, 2), t.wish(4, 1)); assertNull("a king at the bottom of its pile stays", t.wish(5, 0))
        assertEquals("the upper part of a run: the queen onto the black king", Move(4, 5, 1), t.wish(4, 2))
        t.waste.clear(); assertNull(t.wish(WASTE)); assertNull(t.wish(HOME)); assertNull(t.wish(STOCK))
        // Home comes before a pile.
        val u = bare(); u.home[H] = 1; u.piles[0] += card(H, 2); u.piles[1] += card(S, 3); assertEquals(Move(0, HOME), u.wish(0, 0))
    }

    @Test fun `a card is safe to send home when nothing left could want to lie on it`() {
        val t = bare(); t.piles[0] += card(H, 1); t.piles[1] += card(S, 2); t.piles[2] += card(H, 3)
        assertTrue(t.safe(card(H, 1))); assertFalse("not the next one wanted", t.safe(card(S, 2))); t.home[S] = 1; assertTrue("a two always", t.safe(card(S, 2)))
        t.home[H] = 2; assertFalse("a black two is still out", t.safe(card(H, 3))); t.home[S] = 2; assertFalse(t.safe(card(H, 3))); t.home[C] = 2; assertTrue(t.safe(card(H, 3)))
    }

    @Test fun `a hint is a move that may be made, the most useful first, and none means the game is stuck`() {
        val t = bare(); t.piles[0] += listOf(card(C, 4), card(H, 9)); t.down[0] = 1; t.piles[1] += card(S, 10); t.piles[2] += card(D, 1); t.waste += card(S, 9); t.stock += card(H, 5)
        assertEquals("first a card that is safe at home", Move(2, HOME), t.hint()); t.play(t.hint()!!)
        assertEquals("then a move that turns a card up", Move(0, 1, 1), t.hint()); t.play(t.hint()!!)
        assertEquals(0, t.down[0]); assertEquals("then a card from the stock that has somewhere to go: the five on the six there is not, so nothing", null, t.hint()); assertTrue(t.stuck)
        t.piles[3] += card(S, 6); assertEquals("a card of the stock has somewhere to go: turn it", Move.DRAW, t.hint()); assertFalse(t.stuck)
        t.play(Move.DRAW); assertEquals(Move(WASTE, 3), t.hint())
        // A pile is emptied only when a king waits for the place.
        val u = bare(); u.piles[0] += card(H, 5); u.piles[1] += card(S, 6); assertNull(u.hint()); assertTrue(u.stuck)
        u.piles[2] += listOf(card(D, 2), card(C, 13)); u.down[2] = 1; assertEquals("the king's own move comes first: it turns a card up", Move(2, 3, 1), u.hint())
        u.piles[2].clear(); u.down[2] = 0; u.waste += card(C, 13); assertEquals("the king in the waste waits for an empty pile, and there is one already", Move(WASTE, 2), u.hint())
        for (p in 2 until PILES) u.piles[p] += card(D, 13); u.piles[2].clear(); u.piles[2] += listOf(card(D, 12)); assertEquals("no pile is free: the five on the six frees one for the king", Move(0, 1, 1), u.hint())
        // The upper part of a run is moved off a card that can go home.
        val v = bare(); v.home[S] = 2; v.piles[0] += listOf(card(S, 3), card(H, 2)); v.piles[1] += card(C, 3); v.home[D] = 0
        assertEquals(Move(0, 1, 1), v.hint())
        // Every hint of a game played by hints may be made, and such a game ends won or stuck.
        for (seed in 1..20) { val g = Table(seed); var n = 0; while (n++ < 3000) { val m = g.hint() ?: break; assertTrue("seed $seed: ${m.code}", g.play(m)) }; assertTrue(g.won || g.stuck) }
        assertFalse("a won game is not stuck", Table.after(DEALS[0], Solver(Table(DEALS[0]), LOOK).also { it.solve() }.t.line)!!.stuck)
    }

    @Test fun `a longer way is found when nothing gets on at once, and is followed to its end`() {
        // The black four in the stock fits only on the red five, which has to be brought down from home onto the black six first.
        val t = bare(); t.home[H] = 5; t.piles[0] += card(S, 6); t.stock += listOf(card(C, 9), card(S, 4), card(C, 11))
        for (m in listOf(Move(HOME, 0, 1, H), Move.DRAW, Move.DRAW, Move(WASTE, 0))) { assertFalse(t.stuck); assertEquals(m, t.hint()); assertTrue(t.play(m)) }
        assertTrue("the nine and the jack go nowhere", t.stuck)
        // The way is dropped when something else is done meanwhile, and found again.
        val u = bare(); u.home[H] = 5; u.piles[0] += card(S, 6); u.stock += listOf(card(C, 9), card(S, 4)); u.play(u.hint()!!); u.undo(); assertEquals(Move(HOME, 0, 1, H), u.hint())
        u.play(Move.DRAW); assertEquals(Move(HOME, 0, 1, H), u.hint()); u.play(u.hint()!!); assertEquals("the four is on top already", Move(WASTE, 0), u.hint())
    }

    @Test fun `a game that is said to be stuck stays so, whatever is done`() {
        var stuck = 0; var ways = 0
        for (seed in 1..150) {
            val g = Table(seed); var n = 0
            while (n++ < 5000) { val m = g.hint() ?: break; if (m.from == HOME) ways++; assertTrue("seed $seed: ${m.code}", g.play(m)) }
            assertTrue("seed $seed: a game played by hints comes to an end", n < 5000); if (g.won || !g.stuck) continue
            stuck++; val faceDown = g.down.sum(); val rest = g.stock.size + g.waste.size; val dice = kotlin.random.Random(seed)
            val all = (0 until PILES).flatMap { s -> (0 until PILES).filter { it != s }.flatMap { d -> (1..RANKS).map { Move(s, d, it) } } + Move(s, HOME) } + (0 until PILES).flatMap { d -> listOf(Move(WASTE, d)) + (0 until SUITS).map { Move(HOME, d, 1, it) } } + Move(WASTE, HOME) + Move.DRAW
            repeat(1500) { val m = all.filter { g.may(it) }.random(dice); g.play(m); assertEquals("seed $seed: after ${m.code} a card was turned up", faceDown, g.down.sum()); assertEquals("seed $seed: ${m.code} laid a card of the stock down", rest, g.stock.size + g.waste.size) }
        }
        assertTrue("$stuck stuck games were looked at", stuck > 20); assertTrue("some games needed a card brought down from home: $ways", ways > 0)
    }

    @Test fun `what is written down is read back, and nothing else is`() {
        for (m in listOf(Move.DRAW, Move(WASTE, 0), Move(WASTE, HOME), Move(0, 6, 13), Move(6, 0, 1), Move(3, HOME), Move(HOME, 4, 1, 2))) { val r = Move.read(m.code); assertNotNull(m.code, r); assertEquals(m.code, r!!.code); assertEquals(m.from, r.from); assertEquals(m.to, r.to); assertEquals(m.count, r.count); assertEquals(m.suit, r.suit) }
        for (bad in listOf("", "D", "D.a", "W.h", "W.W", "WxH", "aBH", "aAa", "aNb", "hAa", "H4a", "H2H", "a1b", "D...", "..."))  assertNull(bad, Move.read(bad))
        assertNull("a move that may not be made", Table.after(1, "W.a")); assertNull(Table.after(1, "D.")); assertNotNull(Table.after(1, "")); assertNotNull(Table.after(1, "D..D.."))
        assertNull("a line with rubbish in it", Table.after(1, "D..xxx"))
    }

    @Test fun `a listed deal is won by the moves the solver finds, and a won game says so`() {
        val s = Solver(Table(DEALS[0]), LOOK); assertTrue(s.solve()); val t = Table.after(DEALS[0], s.t.line)!!
        assertTrue(t.won); assertTrue(t.open); assertArrayEquals(intArrayOf(13, 13, 13, 13), t.home); assertTrue(t.piles.all { it.isEmpty() } && t.stock.isEmpty() && t.waste.isEmpty()); assertNull(t.hint())
        assertTrue(DEALS.size >= 200); assertFalse(Table(DEALS[0]).won)
    }

    @Test fun `once no card lies face down the rest goes home by itself`() {
        for (i in 0 until 12) {
            val line = Solver(Table(DEALS[i]), LOOK).also { assertTrue(it.solve()) }.t.line; val t = Table(DEALS[i]); var at = 0
            assertNull("not before every card is face up", t.onward())
            while (!t.open) { assertTrue(t.play(Move.read(line.substring(at, at + 3))!!)); at += 3 }
            var n = 0; while (true) { val m = t.onward() ?: break; assertTrue("deal ${DEALS[i]}: ${m.code}", t.play(m)); assertTrue(m.from == STOCK || m.to == HOME); assertTrue(++n < 400) }
            assertTrue("deal ${DEALS[i]}", t.won); assertNull(t.onward())
        }
    }

    @Test fun `a game put aside comes back as it was, and what cannot be read is no game`() {
        val t = Table(DEALS[3]); repeat(25) { t.play(t.hint()!!) }; repeat(4) { t.undo() }; t.play(t.hint()!!)
        assertEquals(26, t.moves); assertEquals(22, t.depth)
        val log = Kept(3, t, 77).log; assertEquals("1;3;77;26;${t.line}", log)
        val k = Kept.read(log)!!; assertEquals(3, k.index); assertEquals(77, k.seconds); assertTrue(same(t, k.table)); assertEquals("moves taken back are counted too", 26, k.table.moves); assertEquals(22, k.table.depth)
        assertEquals(log, Kept(k.index, k.table, k.seconds).log); assertTrue("and can be taken back from there", k.table.undo())
        val fresh = Kept.fresh(5); assertTrue(same(fresh.table, Table(DEALS[5]))); assertEquals("1;5;0;0;", fresh.log); assertNotNull(Kept.read(fresh.log))
        for (bad in listOf("", "1;3;77;26", "2;3;77;26;${t.line}", "1;${DEALS.size};0;0;", "1;-1;0;0;", "1;3;-1;26;${t.line}", "1;3;77;5;${t.line}", "1;3;77;26;${t.line}x", "1;3;77;26;W.a", "1;3;a;26;${t.line}", "1;3;77;100000;", "1;3;360000;0;"))
            assertNull(bad, Kept.read(bad))
        val won = Solver(Table(DEALS[0]), LOOK).also { it.solve() }.t; assertNull("a game that was won is not gone on with", Kept.read(Kept(0, won, 200).log))
    }

    @Test fun `the best is the fewest moves and the shortest time of the games won`() {
        val b = Best(); assertEquals("1;0;0;0", b.log); assertEquals("a first win beats nothing", 0, b.note(140, 300)); assertEquals("1;1;140;300", b.log)
        assertEquals(0, b.note(150, 400)); assertEquals(1, b.note(120, 350)); assertEquals(2, b.note(130, 200)); assertEquals(3, b.note(100, 100)); assertEquals("1;5;100;100", b.log)
        assertEquals(b.log, Best(b.log).log); assertEquals("a win in no time counts a second", "1;1;90;1", Best().also { it.note(90, 0) }.log)
        for (bad in listOf("", "2;1;1;1", "1;1;0;5", "1;0;5;5", "1;-1;5;5", "1;1;5", "1;a;b;c", "1;1;5;0", "1;9999999;5;5")) assertEquals(bad, "1;0;0;0", Best(bad).log)
    }
}
