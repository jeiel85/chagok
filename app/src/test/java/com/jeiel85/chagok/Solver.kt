package com.jeiel85.chagok

import com.jeiel85.chagok.core.*

/**
 * Plays a game through to the end, if it finds a way within so many positions looked at. Used to choose the deals of the game (only those it finishes are listed) and in the tests.
 * It looks for a way, not for the best one, and gives up early: a deal it does not finish may still be one that can be won.
 * Cards are turned from the stock one at a time and as often as one likes, so every card of the stock and the waste can be had at any time: a position is the same wherever the stock stands.
 */
class Solver(val t: Table, private val limit: Int) {
    var looked = 0; private set
    private val seen = HashSet<String>()
    private val text = StringBuilder()
    /** A step: a move, after the stock has been turned until a card (if one is named) lies on top of the waste. */
    private class Step(val card: Int, val move: Move)

    private fun key(): String {
        text.setLength(0)
        for (h in t.home) text.append('a' + h)
        for (p in 0 until PILES) { text.append('0' + t.down[p]); val q = t.piles[p]; for (k in t.down[p] until q.size) text.append((48 + q[k]).toChar()); text.append('|') }
        var bits = 0L; for (c in t.stock) bits = bits or (1L shl c); for (c in t.waste) bits = bits or (1L shl c)
        return text.append(bits).toString()
    }

    /** Where a card with its run could go: every pile with cards it fits, and, a king that has something under it, the first empty pile. */
    private inline fun seats(card: Int, from: Int, bottom: Boolean, visit: (Int) -> Unit) {
        var empty = false
        for (d in 0 until PILES) if (d != from) { if (t.piles[d].isEmpty()) { if (!empty && !bottom && rank(card) == RANKS - 1) { empty = true; visit(d) } } else if (t.fits(card, d)) visit(d) }
    }

    private fun steps(): List<Step> {
        val out = ArrayList<Step>()
        // A card that can go home without being missed: that and nothing else.
        for (s in 0 until PILES) { val p = t.piles[s]; if (p.isNotEmpty() && t.safe(p[p.size - 1])) return listOf(Step(-1, Move(s, HOME))) }
        for (c in t.waste) if (t.safe(c)) return listOf(Step(c, Move(WASTE, HOME)))
        for (c in t.stock) if (t.safe(c)) return listOf(Step(c, Move(WASTE, HOME)))
        // Runs moved so that a card is turned up.
        for (s in 0 until PILES) { val p = t.piles[s]; if (t.down[s] > 0) seats(p[t.down[s]], s, false) { d -> out += Step(-1, Move(s, d, p.size - t.down[s])) } }
        // Whole piles moved onto others, which leaves a pile empty.
        for (s in 0 until PILES) { val p = t.piles[s]; if (p.isNotEmpty() && t.down[s] == 0) seats(p[0], s, true) { d -> out += Step(-1, Move(s, d, p.size)) } }
        // Cards of the stock and the waste onto the piles, and home.
        for (list in arrayOf(t.waste, t.stock)) for (c in list) { seats(c, WASTE, false) { d -> out += Step(c, Move(WASTE, d)) }; if (t.homes(c)) out += Step(c, Move(WASTE, HOME)) }
        // The top cards of the piles home.
        for (s in 0 until PILES) { val p = t.piles[s]; if (p.isNotEmpty() && t.homes(p[p.size - 1])) out += Step(-1, Move(s, HOME)) }
        // The upper part of a run moved so that the card under it can go home.
        for (s in 0 until PILES) { val p = t.piles[s]; for (k in t.down[s] + 1 until p.size) if (t.homes(p[k - 1])) seats(p[k], s, false) { d -> out += Step(-1, Move(s, d, p.size - k)) } }
        return out
    }

    private fun go(): Boolean {
        if (t.won) return true
        if (looked >= limit || !seen.add(key())) return false
        looked++
        for (step in steps()) {
            var turns = 0
            if (step.card >= 0) while (t.waste.lastOrNull() != step.card) { check(t.play(Move.DRAW) && turns++ < 60) { "the solver looked for a card that is not in the stock" } }
            check(t.play(step.move)) { "the solver made a move that may not be made: ${step.move}" }
            if (go()) return true
            repeat(turns + 1) { t.undo() }
            if (looked >= limit) return false
        }
        return false
    }

    /** True if the game was played through: the table then holds the won game, and `t.line` the moves that won it. */
    fun solve(): Boolean = go()
}
