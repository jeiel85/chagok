package com.jeiel85.chagok.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.jeiel85.chagok.core.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

val INK = Color(0xFF2B3140)
val PANEL = Color(0xFFFFFBF0)
val BLUE = Color(0xFF4A58B0)
val RED = Color(0xFFD9472F)
val GOLD = Color(0xFFE9A93A)
private val CLOTH = Color(0xFFEDE5D2)
private val CLOTH_LOW = Color(0xFFDDD2B8)
private val PAPER = Color(0xFFFFFDF8)
private val CREAM = Color(0xFFFEF6E4)

val SUIT = listOf("스페이드", "하트", "클럽", "다이아")
val RANK = listOf("A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K")
/** A card in words. */
fun named(card: Int) = "${SUIT[suit(card)]} ${RANK[rank(card)]}"

/** A card is 5 wide to 7 high. Between cards there is a gap of this part of a card's width; on a pile, a face-down card shows this part of its height and a face-up one that. */
const val GAP = .12f
const val SHOWS_DOWN = .15f
const val SHOWS_UP = .3f

class Art(val back: ImageBitmap, val court: List<ImageBitmap>)

/** What is written on the cards, measured once for a width of card: the thirteen ranks in the two colours. */
class Marks(measurer: TextMeasurer, density: Density, wide: Float) {
    private val style = TextStyle(fontSize = with(density) { (wide * .34f).toSp() }, fontWeight = FontWeight.Black)
    val black = RANK.map { measurer.measure(it, style.copy(color = INK)) }
    val red = RANK.map { measurer.measure(it, style.copy(color = RED)) }
}

/**
 * How the table lies between two sides (`from`, `to`), under what is written at the top (`top`) and over what is at the bottom (`bottom`).
 * Upright: the four homes, a free place, the waste and the stock in a row, and the seven piles under them.
 * On its side (`wide`): the stock over the waste at the left, the seven piles, and the four homes one under the other at the right.
 */
class Lay(val from: Float, val to: Float, val top: Float, val bottom: Float, val wide: Boolean) {
    /** A card's width and height, and the gap between cards. */
    val cw: Float; val ch: Float; val gap: Float
    private val left: Float; private val first: Float
    init {
        val high = bottom - top; val across = to - from; val columns = if (wide) 9 else 7
        cw = if (wide) minOf(high / (4 + 5 * GAP * 5 / 7) * 5 / 7, across / (columns + (columns + 1) * GAP)) else minOf(across / (columns + (columns + 1) * GAP), high / (4.4f * 7 / 5))
        ch = cw * 7 / 5; gap = cw * GAP; left = from + (across - columns * cw - (columns - 1) * gap) / 2; first = top + gap
    }
    private fun column(i: Int) = left + i * (cw + gap)
    val stock get() = if (wide) Offset(column(0), first) else Offset(column(6), first)
    val waste get() = if (wide) Offset(column(0), first + ch + gap) else Offset(column(5), first)
    fun home(suit: Int) = if (wide) Offset(column(8), first + suit * (ch + gap)) else Offset(column(suit), first)
    /** Where a pile's first card lies. */
    fun pile(p: Int) = if (wide) Offset(column(p + 1), first) else Offset(column(p), first + ch + gap * 2)
    /** How much of a card shows under the next one on a pile of so many face-down and face-up cards: as much as is usual, or less if the pile would not fit over the bottom. */
    fun shows(down: Int, up: Int, face: Boolean): Float {
        val room = bottom - gap - pile(0).y - ch; val want = (down * SHOWS_DOWN + (up - 1).coerceAtLeast(0) * SHOWS_UP) * ch
        return (if (face) SHOWS_UP else SHOWS_DOWN) * ch * if (want > room && want > 0f) (room / want).coerceAtLeast(.2f) else 1f
    }
    /** Where the card `k` of a pile lies (counted from its bottom). */
    fun at(t: Table, p: Int, k: Int): Offset {
        val d = t.down[p]; val up = t.piles[p].size - d; val o = pile(p)
        return Offset(o.x, o.y + minOf(k, d) * shows(d, up, false) + (k - d).coerceAtLeast(0) * shows(d, up, true))
    }
    fun rect(o: Offset) = Rect(o.x, o.y, o.x + cw, o.y + ch)

    /** What lies under a point and can be touched: the stock, the waste's top card, a home's top card, or a face-up card of a pile with the run on it. Null if nothing. */
    fun under(t: Table, p: Offset): Held? {
        val pad = gap / 2
        fun inside(o: Offset) = p.x >= o.x - pad && p.x <= o.x + cw + pad && p.y >= o.y && p.y <= o.y + ch
        if (inside(stock)) return Held(STOCK, 0, -1, IntArray(0), 0f, 0f)
        if (t.waste.isNotEmpty() && inside(waste)) return Held(WASTE, 0, -1, intArrayOf(t.waste[t.waste.size - 1]), p.x - waste.x, p.y - waste.y)
        for (k in 0 until SUITS) if (t.home[k] > 0 && inside(home(k))) return Held(HOME, 0, k, intArrayOf(k * RANKS + t.home[k] - 1), p.x - home(k).x, p.y - home(k).y)
        for (s in 0 until PILES) {
            val pile = t.piles[s]
            // (From the top card down: the first that holds the point is the one that is seen there.)
            for (k in pile.size - 1 downTo t.down[s]) { val o = at(t, s, k); if (inside(o)) return Held(s, k, -1, IntArray(pile.size - k) { pile[k + it] }, p.x - o.x, p.y - o.y) }
        }
        return null
    }

    /** The move that letting held cards go asks for: onto the pile (or home) that the first of them covers most of, if they may go there and it covers a quarter of a card at least. Null if nowhere. */
    fun onto(t: Table, h: Held): Move? {
        val x = h.x - h.grabX; val y = h.y - h.grabY; var best: Move? = null; var most = cw * .25f
        fun over(o: Offset, low: Float) = if (y + ch < o.y - gap || y > low) 0f else (minOf(x + cw, o.x + cw) - maxOf(x, o.x)).coerceAtLeast(0f)
        for (d in 0 until PILES) { if (d == h.from) continue; val m = Move(h.from, d, h.cards.size, h.suit); val w = over(pile(d), bottom); if (w > most && t.may(m)) { most = w; best = m } }
        if (h.cards.size == 1 && h.from != HOME) { val m = Move(h.from, HOME); if (t.may(m)) for (k in 0 until SUITS) { val w = over(home(k), home(k).y + ch + gap); if (w > most) { most = w; best = m } } }
        return best
    }
}

/** Where every card lies on a table laid out some way: its top left corner, and whether it shows its face. */
class Spots(t: Table, lay: Lay) {
    val x = FloatArray(CARDS); val y = FloatArray(CARDS); val up = BooleanArray(CARDS)
    init {
        for (c in t.stock) { x[c] = lay.stock.x; y[c] = lay.stock.y }
        for (c in t.waste) { x[c] = lay.waste.x; y[c] = lay.waste.y; up[c] = true }
        for (k in 0 until SUITS) { val o = lay.home(k); for (r in 0 until t.home[k]) { val c = k * RANKS + r; x[c] = o.x; y[c] = o.y; up[c] = true } }
        for (p in 0 until PILES) for (k in t.piles[p].indices) { val c = t.piles[p][k]; val o = lay.at(t, p, k); x[c] = o.x; y[c] = o.y; up[c] = k >= t.down[p] }
    }
}

/** How long a card is on its way to where it now lies, how long it takes to turn over, how long a hint is shown and how long cards that cannot go anywhere shake, in seconds. */
const val FLY = .17f
const val TURN = .2f
const val HINT = 1.8f
const val SHAKE = .3f

/** A card that is on its way: where it came from, when it left, and whether it showed its face there. */
class Fly(val card: Int, val x: Float, val y: Float, val born: Float, val up: Boolean)

/** Cards under a finger: where they were taken from (a pile and the card's place in it, the waste, a home of a suit, or the stock: no cards then), where on the first card the finger is, and where the finger is now. */
class Held(val from: Int, val index: Int, val suit: Int, val cards: IntArray, val grabX: Float, val grabY: Float) { var x = 0f; var y = 0f; var moved = false }

/** What is seen besides the table itself: the time, cards on their way, cards under a finger, a move pointed out (and since when), cards that shake (and since when). */
class Look(val clock: Float, val flies: List<Fly> = emptyList(), val held: Held? = null, val tip: Move? = null, val tipAt: Float = -9f, val shaken: IntArray? = null, val shookAt: Float = -9f)

/** A suit's mark, `s` high, about a middle. */
fun DrawScope.pip(suit: Int, c: Offset, s: Float, color: Color = if (suit and 1 == 1) RED else INK) {
    val p = Path()
    when (suit) {
        1 -> { p.moveTo(c.x, c.y + .46f * s); p.cubicTo(c.x - .68f * s, c.y - .04f * s, c.x - .3f * s, c.y - .58f * s, c.x, c.y - .2f * s); p.cubicTo(c.x + .3f * s, c.y - .58f * s, c.x + .68f * s, c.y - .04f * s, c.x, c.y + .46f * s) }
        3 -> { p.moveTo(c.x, c.y - .5f * s); p.lineTo(c.x + .37f * s, c.y); p.lineTo(c.x, c.y + .5f * s); p.lineTo(c.x - .37f * s, c.y); p.close() }
        0 -> {
            p.moveTo(c.x, c.y - .5f * s); p.cubicTo(c.x + .72f * s, c.y + .02f * s, c.x + .3f * s, c.y + .5f * s, c.x, c.y + .16f * s); p.cubicTo(c.x - .3f * s, c.y + .5f * s, c.x - .72f * s, c.y + .02f * s, c.x, c.y - .5f * s)
            p.moveTo(c.x, c.y + .08f * s); p.lineTo(c.x + .17f * s, c.y + .5f * s); p.lineTo(c.x - .17f * s, c.y + .5f * s); p.close()
        }
        else -> {
            for ((dx, dy) in listOf(0f to -.25f, -.25f to .06f, .25f to .06f)) drawCircle(color, .215f * s, Offset(c.x + dx * s, c.y + dy * s))
            p.moveTo(c.x, c.y - .02f * s); p.lineTo(c.x + .15f * s, c.y + .5f * s); p.lineTo(c.x - .15f * s, c.y + .5f * s); p.close()
        }
    }
    drawPath(p, color)
}

private fun DrawScope.picture(im: ImageBitmap, r: Rect) =
    drawImage(im, IntOffset.Zero, IntSize(im.width, im.height), IntOffset(r.left.toInt(), r.top.toInt()), IntSize(r.width.toInt().coerceAtLeast(1), r.height.toInt().coerceAtLeast(1)))

/**
 * A card with its top left corner at a place. `face`: 1 lying face up, 0 face down, and between the two while it is being turned (it is drawn narrower, then, as if seen from the side).
 * Its rank and suit are written at the top, where they show when another card lies on it; a jack, a queen and a king have their picture, the others their suit, large.
 */
fun DrawScope.card(art: Art, marks: Marks, card: Int, at: Offset, lay: Lay, face: Float = 1f, raised: Boolean = false) {
    val w = lay.cw; val h = lay.ch; val round = CornerRadius(w * .1f); val seen = abs(face * 2 - 1).coerceAtLeast(.04f)
    scale(seen, 1f, Offset(at.x + w / 2, at.y + h / 2)) {
        drawRoundRect(Color(0x33000000), Offset(at.x, at.y + w * (if (raised) .09f else .025f)), Size(w, h), round)
        if (face < .5f) {
            drawRoundRect(PAPER, at, Size(w, h), round)
            val inner = Rect(at.x + w * .06f, at.y + w * .06f, at.x + w * .94f, at.y + h - w * .06f)
            clipPath(Path().apply { addRoundRect(RoundRect(inner, CornerRadius(w * .06f))) }) { picture(art.back, inner) }
            return@scale
        }
        drawRoundRect(PAPER, at, Size(w, h), round); drawRoundRect(INK.copy(alpha = .22f), at, Size(w, h), round, style = Stroke(w * .018f))
        val k = suit(card); val r = rank(card); val text: TextLayoutResult = (if (red(card)) marks.red else marks.black)[r]
        // (The rank is written tight against the top: its letters' own top space is cut away.)
        val line = h * SHOWS_UP; drawText(text, topLeft = Offset(at.x + w * .09f, at.y + line / 2 - text.size.height / 2f))
        pip(k, Offset(at.x + w * .76f, at.y + line / 2), w * .3f)
        if (r >= 10) {
            val side = w * .8f; val box = Rect(at.x + (w - side) / 2, at.y + h - side - w * .1f, at.x + (w + side) / 2, at.y + h - w * .1f)
            clipPath(Path().apply { addRoundRect(RoundRect(box, CornerRadius(w * .08f))) }) { drawRect(CREAM, box.topLeft, box.size); picture(art.court[r - 10], box) }
            drawRoundRect((if (red(card)) RED else INK).copy(alpha = .35f), box.topLeft, box.size, CornerRadius(w * .08f), style = Stroke(w * .02f))
        } else pip(k, Offset(at.x + w / 2, at.y + line + (h - line) / 2 - w * .02f), w * .52f)
    }
}

/** An empty place for cards: a hollow, with a suit's mark in a home, and in the stock's place an arrow round when the waste can be turned over. */
fun DrawScope.place(at: Offset, lay: Lay, suit: Int = -1, round: Boolean = false) {
    val w = lay.cw; val h = lay.ch
    drawRoundRect(INK.copy(alpha = .07f), at, Size(w, h), CornerRadius(w * .1f)); drawRoundRect(INK.copy(alpha = .2f), at, Size(w, h), CornerRadius(w * .1f), style = Stroke(w * .02f))
    val c = Offset(at.x + w / 2, at.y + h / 2)
    if (suit >= 0) pip(suit, c, w * .44f, INK.copy(alpha = .16f))
    if (round) {
        val r = w * .2f; val ink = INK.copy(alpha = .4f)
        drawArc(ink, 30f, 280f, false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), style = Stroke(w * .05f, cap = StrokeCap.Round))
        val tip = Path(); tip.moveTo(c.x + r * 1.25f, c.y + r * .1f); tip.lineTo(c.x + r * .45f, c.y + r * .2f); tip.lineTo(c.x + r * .95f, c.y + r * .85f); tip.close(); drawPath(tip, ink)
    }
}

/** A ring about cards, to point them out. */
fun DrawScope.ring(r: Rect, lay: Lay, strength: Float) =
    drawRoundRect(GOLD.copy(alpha = strength.coerceIn(0f, 1f)), Offset(r.left - lay.cw * .03f, r.top - lay.cw * .03f), Size(r.width + lay.cw * .06f, r.height + lay.cw * .06f), CornerRadius(lay.cw * .12f), style = Stroke(lay.cw * .07f))

/** The table with all that is on it. */
fun DrawScope.table(art: Art, marks: Marks, t: Table, lay: Lay, look: Look) {
    cloth()
    val s = Spots(t, lay); val now = look.clock
    val fly = arrayOfNulls<Fly>(CARDS); for (f in look.flies) fly[f.card] = f
    val held = look.held?.takeIf { it.moved }
    val later = ArrayList<Int>()
    val since = now - look.shookAt; val sway = if (look.shaken != null && since < SHAKE) sin(since * 48f) * lay.cw * .05f * (1f - since / SHAKE) else 0f
    /** How much of its face a card shows: it turns over as it goes, if it lay the other way up where it came from. */
    fun face(c: Int): Float { val f = fly[c]; if (f == null || f.up == s.up[c]) return if (s.up[c]) 1f else 0f; val k = ((now - f.born) / TURN).coerceIn(0f, 1f); return if (s.up[c]) k else 1f - k }
    /** A card where it lies, unless it is under a finger, or still on its way (those are drawn last, over the others). */
    fun lies(c: Int) {
        if (held != null && c in held.cards) return
        val f = fly[c]; if (f != null && now - f.born < FLY && (f.x != s.x[c] || f.y != s.y[c])) { later += c; return }
        card(art, marks, c, Offset(s.x[c] + if (look.shaken != null && c in look.shaken) sway else 0f, s.y[c]), lay, face(c))
    }
    place(lay.stock, lay, round = t.stock.isEmpty() && t.waste.isNotEmpty()); place(lay.waste, lay)
    // (The stock is drawn as the cards it is thick: one that peeks out under the top one for every eight. Of the waste and the homes the card under the top one is drawn too: it is seen when the top one is lifted.)
    val n = t.stock.size
    for (i in minOf(3, (n + 7) / 8) - 1 downTo 1) card(art, marks, 0, Offset(lay.stock.x, lay.stock.y + i * lay.cw * .035f), lay, 0f)
    if (n > 1) card(art, marks, 0, lay.stock, lay, 0f)
    if (n > 0) lies(t.stock[n - 1])
    for (i in maxOf(0, t.waste.size - 2) until t.waste.size) lies(t.waste[i])
    for (k in 0 until SUITS) { place(lay.home(k), lay, suit = k); for (r in maxOf(0, t.home[k] - 2) until t.home[k]) lies(k * RANKS + r) }
    for (p in 0 until PILES) { place(lay.pile(p), lay); for (c in t.piles[p]) lies(c) }
    // A move pointed out: a ring about the cards to move, and a fainter one about where they go.
    val m = look.tip
    if (m != null && now - look.tipAt < HINT && t.may(m)) {
        val k = (now - look.tipAt) / HINT; val strength = sin(k * PI.toFloat()).coerceAtLeast(0f) * (.75f + .25f * sin(k * 6 * PI.toFloat()))
        val first = when (m.from) { STOCK -> -1; WASTE -> t.waste[t.waste.size - 1]; HOME -> m.suit * RANKS + t.home[m.suit] - 1; else -> t.piles[m.from].let { it[it.size - m.count] } }
        ring(when (m.from) {
            STOCK -> lay.rect(lay.stock); WASTE -> lay.rect(lay.waste); HOME -> lay.rect(lay.home(m.suit))
            else -> { val p = t.piles[m.from]; val a = lay.at(t, m.from, p.size - m.count); val b = lay.at(t, m.from, p.size - 1); Rect(a.x, a.y, a.x + lay.cw, b.y + lay.ch) }
        }, lay, strength)
        if (first >= 0) ring(lay.rect(if (m.to == HOME) lay.home(suit(first)) else t.piles[m.to].let { q -> if (q.isEmpty()) lay.pile(m.to) else lay.at(t, m.to, q.size - 1) }), lay, strength * .6f)
    }
    for (c in later) {
        val f = fly[c]!!; val k = ((now - f.born) / FLY).coerceIn(0f, 1f); val e = 1f - (1f - k) * (1f - k) * (1f - k)
        card(art, marks, c, Offset(f.x + (s.x[c] - f.x) * e, f.y + (s.y[c] - f.y) * e), lay, face(c), raised = true)
    }
    if (held != null) for ((i, c) in held.cards.withIndex()) card(art, marks, c, Offset(held.x - held.grabX, held.y - held.grabY + i * lay.ch * SHOWS_UP), lay, 1f, raised = true)
}

/** The cloth the cards lie on. */
fun DrawScope.cloth() {
    drawRect(Brush.verticalGradient(listOf(CLOTH, CLOTH_LOW), 0f, size.height))
    val step = size.minDimension / 9f; var d = -size.height
    clipRect { while (d < size.width + size.height) { drawLine(Color.White.copy(alpha = .16f), Offset(d, 0f), Offset(d + size.height, size.height), step * .04f); drawLine(INK.copy(alpha = .025f), Offset(d + size.height, 0f), Offset(d, size.height), step * .04f); d += step } }
}
