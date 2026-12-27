package com.jeiel85.chagok.core

/** A card is a number from 0 to 51: its suit is card / 13 (spades, hearts, clubs, diamonds: the odd ones are red), its rank card % 13 (0 the ace, 12 the king). */
const val PILES = 7
const val SUITS = 4
const val RANKS = 13
const val CARDS = 52
/** So many orders of the open cards are looked at before the search for a way is given up. */
private const val MANY = 6000
fun suit(card: Int) = card / RANKS
fun rank(card: Int) = card % RANKS
fun red(card: Int) = suit(card) and 1 == 1

/** Where cards lie besides the seven piles (0 to 6): the waste (the cards turned from the stock), the four homes the suits are built up on, and the stock. */
const val WASTE = 7
const val HOME = 8
const val STOCK = 9

/**
 * A move: `count` cards from a place to a place.
 * From the stock it is a card turned onto the waste, or, the stock being empty, the waste turned over to be the stock again. From the homes, `suit` says which home.
 * Written down in three letters: "D.." (the stock), "W.c" and "W.H" (the waste's top card to the third pile, or home), "aCc" (three cards from the first pile to the third),
 * "aAH" (the first pile's top card home), "H2c" (the top card of the third home back to the third pile).
 */
class Move(val from: Int, val to: Int, val count: Int = 1, val suit: Int = -1) {
    val code: String get() = when (from) {
        STOCK -> "D.."
        WASTE -> "W." + place(to)
        HOME -> "H" + ('0' + suit) + place(to)
        else -> "" + ('a' + from) + ('A' + count - 1) + place(to)
    }
    private fun place(p: Int) = if (p == HOME) 'H' else 'a' + p
    override fun equals(other: Any?) = other is Move && other.code == code
    override fun hashCode() = code.hashCode()
    override fun toString() = code

    companion object {
        val DRAW = Move(STOCK, WASTE)
        /** The move three letters stand for, or null if they stand for none. */
        fun read(code: String): Move? {
            if (code.length != 3) return null
            val to = when (code[2]) { 'H' -> HOME; in 'a'..'g' -> code[2] - 'a'; else -> -1 }
            return when (code[0]) {
                'D' -> if (code == "D..") DRAW else null
                'W' -> if (code[1] == '.' && to >= 0) Move(WASTE, to) else null
                'H' -> if (code[1] in '0'..'3' && to in 0 until PILES) Move(HOME, to, 1, code[1] - '0') else null
                in 'a'..'g' -> if (code[1] in 'A'..'M' && to >= 0 && to != code[0] - 'a' && (to != HOME || code[1] == 'A')) Move(code[0] - 'a', to, code[1] - 'A' + 1) else null
                else -> null
            }
        }
    }
}

/** A pack of cards mixed for a number: always the same for the same number, here and anywhere (the numbers of the deals that can be won are kept in a list). */
fun mixed(seed: Int): IntArray {
    var x = seed * -1640531527 + 1013904223; if (x == 0) x = 88172645
    val pack = IntArray(CARDS) { it }
    for (i in CARDS - 1 downTo 1) {
        x = x xor (x shl 13); x = x xor (x ushr 17); x = x xor (x shl 5)
        val j = ((x ushr 1) % (i + 1)); val t = pack[i]; pack[i] = pack[j]; pack[j] = t
    }
    return pack
}

/**
 * A game of patience: seven piles (the first of one card, the last of seven, the top card of each face up), the rest in the stock.
 * Cards are turned from the stock one at a time, as often as one likes. On the piles cards are built downward, red on black and black on red, and a run of them is moved as one;
 * only a king (with its run) goes to an empty pile. Each suit is built up at home from its ace to its king. The game is won when all are home.
 */
class Table(val seed: Int) {
    /** The stock and the waste, the top card last. */
    val stock = ArrayList<Int>()
    val waste = ArrayList<Int>()
    /** How many cards of each suit are home (so the next one wanted has that rank). */
    val home = IntArray(SUITS)
    /** The piles, the top card last, and how many cards of each (from the bottom) are face down. */
    val piles = Array(PILES) { ArrayList<Int>() }
    val down = IntArray(PILES)
    /** The moves made and not taken back, each with whether it turned a card up (or, from the stock, whether it turned the waste over) and the card it took home (-1 if none). */
    private val made = ArrayList<Move>()
    private val flags = ArrayList<Boolean>()
    private val homed = ArrayList<Int>()
    /** How many moves were made in all, those that were taken back included. */
    var moves = 0; private set

    init {
        val pack = mixed(seed); var i = 0
        for (p in 0 until PILES) { for (k in 0..p) piles[p] += pack[i++]; down[p] = p }
        while (i < CARDS) stock += pack[i++]
    }

    val won get() = home.all { it == RANKS }
    /** Whether every card of the piles is face up: from then on the game cannot be lost. */
    val open get() = down.all { it == 0 }
    /** How many moves can be taken back. */
    val depth get() = made.size
    /** The moves made and not taken back, written down one after the other. */
    val line: String get() = made.joinToString("") { it.code }

    /** Whether a card may be laid on a pile: on a card of the other colour one higher, or, a king, on an empty pile. */
    fun fits(card: Int, pile: Int): Boolean {
        val p = piles[pile]; if (p.isEmpty()) return rank(card) == RANKS - 1
        val top = p[p.size - 1]; return red(card) != red(top) && rank(card) + 1 == rank(top)
    }
    /** Whether a card is the next one its home wants. */
    fun homes(card: Int) = home[suit(card)] == rank(card)
    /** Whether a card can go home without ever being missed on the piles: nothing that could still want to lie on it is left (an ace and a two always). */
    fun safe(card: Int): Boolean { val r = rank(card); val other = if (red(card)) 0 else 1; return homes(card) && (r <= 1 || (home[other] >= r && home[other + 2] >= r)) }

    /** Whether a move may be made now. */
    fun may(m: Move): Boolean = when (m.from) {
        STOCK -> m.to == WASTE && (stock.isNotEmpty() || waste.isNotEmpty())
        WASTE -> waste.isNotEmpty() && waste[waste.size - 1].let { c -> if (m.to == HOME) homes(c) else m.to in 0 until PILES && fits(c, m.to) }
        HOME -> m.suit in 0 until SUITS && home[m.suit] > 0 && m.to in 0 until PILES && fits(m.suit * RANKS + home[m.suit] - 1, m.to)
        in 0 until PILES -> piles[m.from].let { p ->
            m.count >= 1 && m.count <= p.size - down[m.from] && m.to != m.from &&
                if (m.to == HOME) m.count == 1 && homes(p[p.size - 1]) else m.to in 0 until PILES && fits(p[p.size - m.count], m.to)
        }
        else -> false
    }

    /** Makes a move, if it may be made. A card that comes to lie on top of a pile face down is turned up. */
    fun play(m: Move): Boolean {
        if (!may(m)) return false
        var flag = false; var card = -1
        when (m.from) {
            // (The waste turned over: the card that was turned first is the first to be turned again.)
            STOCK -> if (stock.isEmpty()) { while (waste.isNotEmpty()) stock += waste.removeAt(waste.size - 1); flag = true } else waste += stock.removeAt(stock.size - 1)
            WASTE -> { val c = waste.removeAt(waste.size - 1); if (m.to == HOME) { home[suit(c)]++; card = c } else piles[m.to] += c }
            HOME -> { home[m.suit]--; piles[m.to] += m.suit * RANKS + home[m.suit] }
            else -> {
                val p = piles[m.from]
                if (m.to == HOME) { val c = p.removeAt(p.size - 1); home[suit(c)]++; card = c }
                else { val at = p.size - m.count; for (k in 0 until m.count) piles[m.to] += p[at + k]; repeat(m.count) { p.removeAt(p.size - 1) } }
                if (p.isNotEmpty() && down[m.from] == p.size) { down[m.from]--; flag = true }
            }
        }
        made += m; flags += flag; homed += card; moves++
        return true
    }

    /** Takes the last move back. False if there is none. */
    fun undo(): Boolean {
        if (made.isEmpty()) return false
        val i = made.size - 1; val m = made.removeAt(i); val flag = flags.removeAt(i); val card = homed.removeAt(i)
        when (m.from) {
            STOCK -> if (flag) { while (stock.isNotEmpty()) waste += stock.removeAt(stock.size - 1) } else stock += waste.removeAt(waste.size - 1)
            WASTE -> if (m.to == HOME) { home[suit(card)]--; waste += card } else waste += piles[m.to].let { it.removeAt(it.size - 1) }
            HOME -> { val p = piles[m.to]; p.removeAt(p.size - 1); home[m.suit]++ }
            else -> {
                val p = piles[m.from]; if (flag) down[m.from]++
                if (m.to == HOME) { home[suit(card)]--; p += card }
                else { val q = piles[m.to]; val at = q.size - m.count; for (k in 0 until m.count) p += q[at + k]; repeat(m.count) { q.removeAt(q.size - 1) } }
            }
        }
        return true
    }

    /** Where a card (with the run on it) would best go: a pile with cards before an empty one, the leftmost of them. -1 if nowhere. A king that lies at the bottom of its pile stays. */
    private fun seat(card: Int, from: Int, bottom: Boolean): Int {
        for (d in 0 until PILES) if (d != from && piles[d].isNotEmpty() && fits(card, d)) return d
        if (rank(card) == RANKS - 1 && !bottom) for (d in 0 until PILES) if (d != from && piles[d].isEmpty()) return d
        return -1
    }

    /** What a touch on a card asks for: the waste's top card, or the card `index` of a pile (counted from its bottom) with the run on it. Home if it can go there, else onto a pile. Null if there is nowhere to go. */
    fun wish(from: Int, index: Int = 0): Move? {
        if (from == WASTE) { val c = waste.lastOrNull() ?: return null; if (homes(c)) return Move(WASTE, HOME); val d = seat(c, WASTE, false); return if (d >= 0) Move(WASTE, d) else null }
        if (from !in 0 until PILES) return null
        val p = piles[from]; if (index < down[from] || index >= p.size) return null
        val count = p.size - index
        if (count == 1 && homes(p[index])) return Move(from, HOME)
        val d = seat(p[index], from, index == 0); return if (d >= 0) Move(from, d, count) else null
    }

    /** Whether a king lies somewhere it could leave for an empty pile to some purpose: in the stock or the waste, or on a pile with cards under it. */
    private fun kingWaits(): Boolean {
        if (stock.any { rank(it) == RANKS - 1 } || waste.any { rank(it) == RANKS - 1 }) return true
        for (p in piles) for (k in 1 until p.size) if (rank(p[k]) == RANKS - 1) return true
        return false
    }

    /**
     * A move worth making, the first of: a card that can go home without being missed; a run moved so that a card is turned up; a pile emptied for a king that waits (if none is empty yet);
     * the waste's top card onto a pile or home; a pile's top card home; the upper part of a run moved so that the card under it can go home;
     * a card turned from the stock, if any card of the stock or the waste has somewhere to go. If there is none of these, the first step of a longer way (see `way`).
     * Null if there is no way either: the game is stuck (or, very rarely, the way is too long to find).
     */
    fun hint(): Move? {
        planned()?.let { return it }
        easy()?.let { return it }
        val w = way(); lost = w == null; if (w.isNullOrEmpty()) return null
        plan = w; planMoves = moves; planDepth = made.size; return w[0]
    }

    /** A way that was found and is being followed: what is left of it holds as long as nothing else was done since. */
    private var plan: List<Move> = emptyList(); private var planMoves = 0; private var planDepth = 0; private var lost = false
    private fun planned(): Move? {
        val i = moves - planMoves; if (i !in plan.indices || made.size - planDepth != i) return null
        for (k in 0 until i) if (made[planDepth + k] != plan[k]) return null
        return plan[i].takeIf { may(it) }
    }

    private fun easy(): Move? {
        val top = waste.lastOrNull()
        if (top != null && safe(top)) return Move(WASTE, HOME)
        for (s in 0 until PILES) { val p = piles[s]; if (p.isNotEmpty() && safe(p[p.size - 1])) return Move(s, HOME) }
        for (s in 0 until PILES) { val p = piles[s]; if (down[s] > 0) { val d = seat(p[down[s]], s, false); if (d >= 0) return Move(s, d, p.size - down[s]) } }
        if (piles.none { it.isEmpty() } && kingWaits()) for (s in 0 until PILES) { val p = piles[s]; if (p.isNotEmpty() && down[s] == 0 && rank(p[0]) != RANKS - 1) { val d = seat(p[0], s, true); if (d >= 0) return Move(s, d, p.size) } }
        if (top != null) { val d = seat(top, WASTE, false); if (d >= 0) return Move(WASTE, d); if (homes(top)) return Move(WASTE, HOME) }
        for (s in 0 until PILES) { val p = piles[s]; if (p.isNotEmpty() && homes(p[p.size - 1])) return Move(s, HOME) }
        for (s in 0 until PILES) { val p = piles[s]; for (k in down[s] + 1 until p.size) if (homes(p[k - 1])) { val d = seat(p[k], s, false); if (d >= 0) return Move(s, d, p.size - k) } }
        fun goes(c: Int) = homes(c) || seat(c, WASTE, false) >= 0
        if (stock.any { goes(it) } || waste.any { goes(it) }) return Move.DRAW
        return null
    }

    /**
     * The shortest way to get on when nothing gets on at once. Two things cannot be taken back in the course of a game: a card turned up, and a card of the stock laid down.
     * So every order of the cards that lie face up is looked at that can be reached without either, cards brought down from home again included, until one of the two can be done.
     * Null if it never can: then the game cannot be won from here, whatever is tried. Empty if there are too many orders to say.
     */
    private fun way(): List<Move>? {
        class At(val p: Array<IntArray>, val h: IntArray, val back: At?, val move: Move?)
        val rest = waste + stock; val first = At(Array(PILES) { piles[it].toIntArray() }, home.clone(), null, null)
        fun key(a: At) = buildString { for (h in a.h) append('a' + h); for (q in a.p) { for (c in q) append('0' + c); append('|') } }
        fun lies(a: At, card: Int, pile: Int): Boolean { val q = a.p[pile]; return if (q.isEmpty()) rank(card) == RANKS - 1 else red(card) != red(q[q.size - 1]) && rank(card) + 1 == rank(q[q.size - 1]) }
        fun path(a: At): List<Move> { val out = ArrayList<Move>(); var x: At? = a; while (x?.move != null) { out += x.move!!; x = x.back }; out.reverse(); return out }
        val seen = hashSetOf(key(first)); val queue = ArrayDeque<At>(); queue += first
        while (queue.isNotEmpty()) {
            val a = queue.removeFirst()
            for (c in rest) {
                val to = if (a.h[suit(c)] == rank(c)) HOME else (0 until PILES).firstOrNull { lies(a, c, it) } ?: continue
                return path(a) + List(turns(c)) { Move.DRAW } + Move(WASTE, to)
            }
            for (s in 0 until PILES) {
                val q = a.p[s]; val n = q.size
                for (k in down[s] until n) for (d in 0 until PILES) if (d != s && lies(a, q[k], d) && !(k == 0 && a.p[d].isEmpty())) {
                    val m = Move(s, d, n - k); if (k == down[s] && k > 0) return path(a) + m
                    val p = a.p.clone(); p[s] = q.copyOf(k); p[d] = a.p[d] + q.copyOfRange(k, n); val b = At(p, a.h, a, m); if (seen.add(key(b))) queue += b
                }
                if (n > 0 && a.h[suit(q[n - 1])] == rank(q[n - 1])) {
                    val m = Move(s, HOME); if (n - 1 == down[s] && n > 1) return path(a) + m
                    val p = a.p.clone(); p[s] = q.copyOf(n - 1); val h = a.h.clone(); h[suit(q[n - 1])]++; val b = At(p, h, a, m); if (seen.add(key(b))) queue += b
                }
            }
            for (u in 0 until SUITS) if (a.h[u] > 0) { val c = u * RANKS + a.h[u] - 1; for (d in 0 until PILES) if (lies(a, c, d)) {
                val p = a.p.clone(); p[d] = a.p[d] + c; val h = a.h.clone(); h[u]--; val b = At(p, h, a, Move(HOME, d, 1, u)); if (seen.add(key(b))) queue += b
            } }
            if (seen.size > MANY) return emptyList()
        }
        return null
    }
    /** How many times the stock has to be turned until a card of it or of the waste lies on top of the waste. */
    private fun turns(card: Int): Int {
        if (waste.lastOrNull() == card) return 0
        val i = stock.indexOf(card); if (i >= 0) return stock.size - i
        return stock.size + 1 + waste.indexOf(card) + 1
    }

    /** Whether the game can no longer be won: no card can be turned up any more and none of the stock laid down, in whatever order. */
    val stuck get() = !won && hint() == null && lost

    /**
     * Once every card of the piles lies face up, the move that goes on toward the end: a top card home if one can go, else a card turned from the stock.
     * (From then on this always ends with every card home: the lowest card not yet home is on top of its pile, as the piles are runs, or comes up in the stock.)
     * Null if the game is won, or not open yet.
     */
    fun onward(): Move? {
        if (!open || won) return null
        val top = waste.lastOrNull(); if (top != null && homes(top)) return Move(WASTE, HOME)
        for (s in 0 until PILES) { val p = piles[s]; if (p.isNotEmpty() && homes(p[p.size - 1])) return Move(s, HOME) }
        return Move.DRAW
    }

    companion object {
        /** The game of a deal after the moves written in `line`, or null if they cannot be made. `moves` is how many were made in all, those taken back included (if more than are written). */
        fun after(seed: Int, line: String, moves: Int = 0): Table? {
            if (line.length % 3 != 0) return null
            val t = Table(seed)
            for (i in line.indices step 3) { val m = Move.read(line.substring(i, i + 3)) ?: return null; if (!t.play(m)) return null }
            if (moves > t.moves) t.moves = moves
            return t
        }
    }
}

/**
 * A game put aside: which deal of the list it is, the table as it lies, and the seconds played.
 * Written down as "1;<deal>;<seconds>;<moves made in all>;<the moves not taken back, three letters each>".
 */
class Kept(val index: Int, val table: Table, val seconds: Int) {
    val log get() = "1;$index;$seconds;${table.moves};${table.line}"

    companion object {
        /** What was written down, or null if it cannot be read (or is a game that was won: there is nothing to go on with). */
        fun read(saved: String): Kept? {
            val p = saved.split(";"); if (p.size != 5 || p[0] != "1") return null
            val index = p[1].toIntOrNull() ?: return null; val seconds = p[2].toIntOrNull() ?: return null; val moves = p[3].toIntOrNull() ?: return null
            if (index !in DEALS.indices || seconds !in 0..359_999 || moves !in p[4].length / 3..99_999) return null
            val t = Table.after(DEALS[index], p[4], moves) ?: return null
            return if (t.won) null else Kept(index, t, seconds)
        }
        /** A new game of a deal of the list. */
        fun fresh(index: Int) = Kept(index, Table(DEALS[index]), 0)
    }
}

/** What is remembered between games: the games won, the fewest moves a won game took and the shortest time in seconds (0 while none was won). */
class Best(saved: String = "") {
    var wins = 0; private set
    var least = 0; private set
    var fast = 0; private set

    init {
        val p = saved.split(";"); val v = p.drop(1).map { it.toIntOrNull() }
        if (p.size == 4 && p[0] == "1" && v.all { it != null && it >= 0 } && v[0]!! <= 999_999 && v[1]!! <= 99_999 && v[2]!! <= 9_999_999 && (v[0]!! > 0) == (v[1]!! > 0) && (v[0]!! > 0) == (v[2]!! > 0)) {
            wins = v[0]!!; least = v[1]!!; fast = v[2]!!
        }
    }

    /** A game was won in so many moves and seconds. Says which of the two beat what there was (1 for the moves, 2 for the time, added up); nothing is beaten by a first win. */
    fun note(moves: Int, seconds: Int): Int {
        val beat = (if (wins > 0 && moves < least) 1 else 0) + (if (wins > 0 && seconds < fast) 2 else 0)
        least = if (wins == 0) moves else minOf(least, moves); fast = if (wins == 0) maxOf(1, seconds) else minOf(fast, maxOf(1, seconds)); wins++
        return beat
    }

    val log get() = "1;$wins;$least;$fast"
}
