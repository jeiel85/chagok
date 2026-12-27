package com.jeiel85.chagok.ui

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import com.jeiel85.chagok.R
import com.jeiel85.chagok.core.*
import java.util.Locale

class MainActivity : ComponentActivity() {
    private lateinit var sound: Sound
    private lateinit var best: Best
    private val kept by lazy { getSharedPreferences("play", Context.MODE_PRIVATE) }
    private var resumed = false
    private var focused = false
    /** Whether the game is in front: resumed, and its window the one that is touched (not under the notification shade or a system dialog). */
    private var awake by mutableStateOf(false)
    /** In a build that can be debugged, what happens on the table is also written to the log (tag "chagok"), for tools/play.py: the table is a picture. */
    private val tell: ((String) -> Unit)? by lazy { if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) { words: String -> Log.d("chagok", words); Unit } else null }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sound = Sound(this)
        best = Best(kept.getString("best", "").orEmpty())
        // (Dark marks over the pale cloth.)
        enableEdgeToEdge(SystemBarStyle.light(0, 0), SystemBarStyle.light(0, 0))
        // The game that was put aside comes back; without one, a deal of the list is laid out.
        // (A debug build can be started on a deal of its own, for tools/play.py: --ei deal N, counted from 1.)
        val asked = if (tell != null) intent.getIntExtra("deal", 0) else 0
        val start = if (asked in 1..DEALS.size) Kept.fresh(asked - 1) else Kept.read(kept.getString("game", "").orEmpty()) ?: Kept.fresh(Math.floorMod(System.nanoTime(), DEALS.size.toLong()).toInt())
        setContent {
            var on by remember { mutableStateOf(kept.getBoolean("sound", true)) }
            sound.on = on
            MaterialTheme(lightColorScheme(primary = BLUE, onPrimary = Color.White, surface = PANEL, onSurface = INK)) {
                Board(
                    best, sound, on, setSound = { on = !on; kept.edit { putBoolean("sound", on) } }, save = { kept.edit { putString("best", best.log) } },
                    keep = { game -> kept.edit { if (game == null) remove("game") else putString("game", game) } }, start = start, awake = awake, tell = tell,
                )
            }
        }
    }
    override fun onResume() { super.onResume(); resumed = true; awake = focused }
    override fun onPause() { resumed = false; awake = false; super.onPause() }
    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); focused = hasFocus; awake = resumed && focused }
    override fun onDestroy() { sound.release(); super.onDestroy() }
}

private const val RULES = "카드를 누르면 갈 수 있는 곳으로 가요. 끌어서 원하는 곳에 놓아도 돼요.\n\n" +
    "아래 일곱 줄에는 빨강과 검정을 번갈아, 숫자가 하나씩 작아지게 쌓아요. 이어진 카드는 한꺼번에 옮길 수 있고, 빈 줄에는 K만 놓을 수 있어요.\n\n" +
    "네 칸에는 무늬별로 A부터 K까지 차례로 올려요. 쉰두 장을 모두 올리면 끝나요.\n\n" +
    "뒤집힌 카드 묶음을 누르면 한 장씩 넘어가요. 다 넘기면 처음부터 다시 넘길 수 있어요.\n\n" +
    "여기 나오는 판은 모두 끝까지 풀 수 있는 판이에요."
/** How long after the last card went home the end panel comes, and how long apart the cards go home when the game is finished off, in seconds. */
private const val END = .8f
private const val STEP = .07f

/** A card as the log has it: its rank and its suit, "Ah" the ace of hearts, "Tc" the ten of clubs. */
private fun code(card: Int) = "" + "A23456789TJQK"[rank(card)] + "shcd"[suit(card)]
private fun minutes(seconds: Int) = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
private fun spoken(seconds: Int) = if (seconds >= 60) "${seconds / 60}분 ${seconds % 60}초" else "${seconds}초"

/** The table in words, for one who cannot see it. */
private fun told(t: Table): String {
    val homes = (0 until SUITS).joinToString(", ") { k -> SUIT[k] + " " + if (t.home[k] == 0) "없음" else RANK[t.home[k] - 1] }
    val piles = (0 until PILES).joinToString(", ") { p -> "${p + 1}번 줄 " + (t.piles[p].lastOrNull()?.let { named(it) + if (t.down[p] > 0) ", 뒤집힌 카드 ${t.down[p]}장" else "" } ?: "비어 있음") }
    return "카드 놀이판. 남은 묶음 ${t.stock.size}장, 넘긴 카드 ${t.waste.lastOrNull()?.let { named(it) } ?: "없음"}. 올린 카드: $homes. $piles"
}

/**
 * The whole screen: the deal's number, the moves and the time on top, the table, and under it (on a screen lying on its side: beside them at the top) taking back, a hint and a new game.
 * `start` is the game to begin with and `awake` whether the screen is in front. `open`, `tip`, `holding`, `ended`, `record` and `frozen` are for drawing it as a picture:
 * a panel that is open ("rules", "new" or none), a move pointed out, cards under a finger, the end panel up, what the game beat (see Best.note), and nothing moving by itself.
 * `keep` is given the game as it is to be put aside after every move (null once it is won), `save` is called when the best changed.
 * `tell`, if given, is told what happens as it happens (see MainActivity.tell):
 * "spots 148.0 207.2 stock=912.0,172.0 waste=… home=…;…;…;… piles=18.0:412.0,443.1;…" (a card's width and height, then top left corners: of each pile its x and the y of each of its cards, or of its place if it is empty),
 * "state 12 10 000 KsQh… 7h 1,0,2,0 0:Ks/1:7d8c/…" (moves made, moves that can be taken back, whether it is won, open, stuck; the stock and the waste, top card last, or "-"; the cards home of each suit; each pile's face-down count and cards),
 * both after every change; "deal 3 5" (the deal's number and the number it is mixed for), "move aCc", "undo", "no" (a touched card has nowhere to go), "back" (cards let go where they cannot lie),
 * "hint aAH" or "hint none", "finish", "won 131 245" (moves, seconds).
 */
@Composable
fun Board(best: Best, sound: Sounds, soundOn: Boolean, setSound: () -> Unit, save: () -> Unit, keep: (String?) -> Unit, start: Kept, awake: Boolean = true, open: String = "", tip: Move? = null,
          holding: Held? = null, ended: Boolean = false, record: Int = 0, frozen: Boolean = false, tell: ((String) -> Unit)? = null) {
    var index by remember { mutableIntStateOf(start.index) }
    var game by remember { mutableStateOf(start.table) }
    var beat by remember { mutableIntStateOf(0) }
    // What moves, read only where things are drawn: the time in seconds (it stands still while nothing moves), and the cards under a finger.
    var clock by remember { mutableFloatStateOf(10f) }
    var drag by remember { mutableStateOf(holding, neverEqualPolicy()) }
    val flies = remember { ArrayList<Fly>() }
    val tips = remember { arrayOf(tip) }
    val shaken = remember { arrayOfNulls<IntArray>(1) }
    // When the game was won, when a hint was asked for, when cards were shaken.
    val marks = remember { floatArrayOf(-9f, if (tip != null) 10f - HINT / 2 else -9f, -9f) }
    // The seconds played: counted here, and shown as a whole number.
    val time = remember { floatArrayOf(start.seconds.toFloat()) }
    var secs by remember { mutableIntStateOf(start.seconds) }
    var shown by remember { mutableStateOf(ended) }
    var fresh by remember { mutableIntStateOf(record) }
    var finishing by remember { mutableStateOf(false) }
    var sheet by rememberSaveable { mutableStateOf(open) }
    val back = ImageBitmap.imageResource(R.drawable.back); val court = listOf(R.drawable.jack, R.drawable.queen, R.drawable.king).map { ImageBitmap.imageResource(it) }
    val art = remember(back, court) { Art(back, court) }
    val measurer = rememberTextMeasurer(); val density = LocalDensity.current

    // (The table is not something Compose watches: whatever changes it counts `beat` up, and it is read here, after it.)
    val g = beat.let { game }
    // (What is said of the game is taken out here, as values: a description that only held the table itself would be taken for unchanged.)
    val moves = g.moves; val depth = g.depth; val won = g.won; val ready = g.open && !won; val stuck = !ready && remember(moves, depth, g) { g.stuck }; val words = told(g)
    val still = sheet != "" || !awake || frozen

    fun persist() = keep(if (game.won) null else Kept(index, game, time[0].toInt()).log)
    // (Put aside, the game is written down with its time, and no card stays under a finger.)
    LaunchedEffect(awake, sheet) { if (!awake || sheet != "") drag = null; if (!awake && !frozen) persist() }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = constraints.maxWidth > constraints.maxHeight * 1.15f
        val bar = with(density) { 56.dp.toPx() }; val foot = with(density) { 64.dp.toPx() }; val edge = with(density) { 4.dp.toPx() }
        val insets = WindowInsets.safeDrawing; val direction = androidx.compose.ui.platform.LocalLayoutDirection.current
        val lay = remember(constraints.maxWidth, constraints.maxHeight, insets.getTop(density), insets.getBottom(density), insets.getLeft(density, direction), insets.getRight(density, direction), wide) {
            Lay(
                insets.getLeft(density, direction) + edge, constraints.maxWidth - insets.getRight(density, direction) - edge,
                insets.getTop(density) + bar, constraints.maxHeight - insets.getBottom(density) - if (wide) edge else foot, wide,
            )
        }
        val marksOn = remember(lay.cw, density) { Marks(measurer, density, lay.cw) }

        if (tell != null) LaunchedEffect(beat, game, lay) {
            val q = game; val s = Spots(q, lay)
            fun at(o: Offset) = String.format(Locale.US, "%.1f,%.1f", o.x, o.y)
            tell(String.format(Locale.US, "spots %.1f %.1f stock=%s waste=%s home=%s piles=%s", lay.cw, lay.ch, at(lay.stock), at(lay.waste), (0 until SUITS).joinToString(";") { at(lay.home(it)) },
                (0 until PILES).joinToString(";") { p -> String.format(Locale.US, "%.1f:", lay.pile(p).x) + if (q.piles[p].isEmpty()) String.format(Locale.US, "%.1f", lay.pile(p).y) else q.piles[p].joinToString(",") { String.format(Locale.US, "%.1f", s.y[it]) } }))
            tell("state ${q.moves} ${q.depth} ${if (q.won) 1 else 0}${if (q.open) 1 else 0}${if (q.stuck) 1 else 0} ${q.stock.joinToString("") { code(it) }.ifEmpty { "-" }} ${q.waste.joinToString("") { code(it) }.ifEmpty { "-" }} " +
                "${q.home.joinToString(",")} ${(0 until PILES).joinToString("/") { p -> "${q.down[p]}:" + q.piles[p].joinToString("") { code(it) } }}")
        }

        /** After the table changed: the cards that lie elsewhere now (or the other way up) are on their way there from where they lay, or from under the finger that let them go. */
        fun settle(before: Spots, from: Held?) {
            val after = Spots(game, lay); val step = lay.ch * SHOWS_UP; var n = 0
            for (c in 0 until CARDS) if (before.x[c] != after.x[c] || before.y[c] != after.y[c]) n++
            flies.removeAll { clock - it.born >= FLY + TURN }
            // (The waste turned over to be the stock again is not seen to fly: it lies there at once.)
            if (n > RANKS) { flies.clear(); return }
            for (c in 0 until CARDS) {
                val i = from?.cards?.indexOf(c) ?: -1
                if (i >= 0) { flies.removeAll { it.card == c }; flies += Fly(c, from!!.x - from.grabX, from.y - from.grabY + i * step, clock, true) }
                else if (before.x[c] != after.x[c] || before.y[c] != after.y[c] || before.up[c] != after.up[c]) { flies.removeAll { it.card == c }; flies += Fly(c, before.x[c], before.y[c], clock, before.up[c]) }
            }
        }
        /** After anything that changed the table. */
        fun changed() {
            tips[0] = null; marks[1] = -9f; shaken[0] = null; beat++
            val q = game
            if (q.won && marks[0] < 0f) { marks[0] = clock; finishing = false; fresh = best.note(q.moves, time[0].toInt()); save(); sound.win(); tell?.invoke("won ${q.moves} ${time[0].toInt()}") }
            persist()
        }
        /** Makes a move, if it may be made: with cards a finger let go, they go on from there. */
        fun act(m: Move, from: Held? = null): Boolean {
            val q = game; if (!q.may(m)) return false
            val before = Spots(q, lay); val over = m.from == STOCK && q.stock.isEmpty()
            q.play(m); settle(before, from)
            when { m.from == STOCK -> if (over) sound.over() else sound.turn(); m.to == HOME -> sound.home(q.home.max() - 1); else -> sound.lay() }
            tell?.invoke("move ${m.code}"); changed()
            return true
        }
        fun undo() {
            val q = game; if (q.won || finishing || q.depth == 0) return
            val before = Spots(q, lay); q.undo(); settle(before, null); sound.back(); tell?.invoke("undo"); changed()
        }
        fun help() {
            val m = game.hint(); tell?.invoke("hint ${m?.code ?: "none"}")
            if (m == null) sound.no() else { tips[0] = m; marks[1] = clock; sound.hint(); beat++ }
        }
        fun deal(i: Int) {
            index = i; game = Table(DEALS[i]); flies.clear(); tips[0] = null; shaken[0] = null; marks.fill(-9f); time[0] = 0f; secs = 0; shown = false; fresh = 0; finishing = false; drag = null; sheet = ""
            sound.deal(); tell?.invoke("deal ${i + 1} ${DEALS[i]}"); beat++; persist()
        }
        /** Another deal of the list than this one. */
        fun another() { val i = Math.floorMod(System.nanoTime(), DEALS.size.toLong()).toInt(); deal(if (i == index) (i + 1) % DEALS.size else i) }
        /** The next card home, once the game cannot be lost any more: cards are turned from the stock until one can go. */
        fun onward() {
            val q = game; var m = q.onward() ?: return; var n = 0
            while (m.from == STOCK && n++ < 2 * CARDS) { if (!q.play(m)) return; tell?.invoke("move ${m.code}"); m = q.onward() ?: return }
            act(m)
        }

        LaunchedEffect(still, game) {
            if (still) return@LaunchedEffect
            var last = 0L; var owed = 0f
            while (true) {
                val frame = withFrameNanos { it }; val passed = if (last == 0L) 0f else ((frame - last) / 1e9f).coerceAtMost(.05f); last = frame
                val q = game
                // The time runs from the first move until the last card is home.
                if (q.moves > 0 && !q.won) { time[0] += passed; val s = time[0].toInt(); if (s != secs) secs = s }
                if (finishing && !q.won) { owed += passed; if (owed >= STEP) { owed = 0f; onward() } }
                if (q.won && !shown && clock - marks[0] >= END) shown = true
                if (flies.isNotEmpty() && flies.all { clock - it.born >= FLY + TURN }) flies.clear()
                // (The picture is drawn anew only while something in it moves.)
                if (flies.isNotEmpty() || clock - marks[1] < HINT || clock - marks[2] < SHAKE || finishing || (q.won && !shown)) clock += passed
            }
        }

        /** What a finger that comes down takes hold of. (Nothing while a panel is up, the game is won or is being finished off.) */
        val grab by rememberUpdatedState { p: Offset -> if (sheet != "" || game.won || finishing) null else lay.under(game, p) }
        /** Cards go with the finger once it moves. */
        val carry by rememberUpdatedState { h: Held, p: Offset -> if (h.cards.isNotEmpty()) { h.moved = true; h.x = p.x; h.y = p.y; drag = h } }
        /** The finger lifts (at a place, or taken away: null). Not moved, it was a touch: a card goes where it can, the stock turns a card. Moved, the cards go where they were let go, or back. */
        val drop by rememberUpdatedState { h: Held, p: Offset? ->
            drag = null
            if (p != null && !h.moved) when (h.from) {
                STOCK -> act(Move.DRAW)
                HOME -> Unit
                else -> { val m = game.wish(h.from, h.index); if (m == null || !act(m)) { shaken[0] = h.cards; marks[2] = clock; sound.no(); tell?.invoke("no"); beat++ } }
            } else if (h.moved) {
                val m = if (p != null) lay.onto(game, h) else null
                if (m == null || !act(m, h)) {
                    val step = lay.ch * SHOWS_UP
                    for ((i, c) in h.cards.withIndex()) { flies.removeAll { it.card == c }; flies += Fly(c, h.x - h.grabX, h.y - h.grabY + i * step, clock, true) }
                    tell?.invoke("back"); beat++
                }
            }
        }

        BackHandler(sheet != "") { sheet = "" }

        Canvas(
            Modifier.fillMaxSize()
                .semantics {
                    contentDescription = words
                    customActions = listOf(
                        CustomAccessibilityAction("카드 한 장 넘기기") { act(Move.DRAW) },
                        CustomAccessibilityAction("도움이 찾은 대로 옮기기") { game.hint()?.let { act(it) } ?: false },
                    )
                }
                .pointerInput(Unit) {
                    val slop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val first = awaitFirstDown(requireUnconsumed = false); val h = grab(first.position) ?: return@awaitEachGesture
                        first.consume()
                        while (true) {
                            val c = awaitPointerEvent().changes.firstOrNull { it.id == first.id }
                            if (c == null) { drop(h, null); break }
                            // (A touch that is taken away, by the system for a gesture of its own, comes as a lifting that was already used up: that is no letting go.)
                            if (!c.pressed) { drop(h, if (c.isConsumed) null else c.position); break }
                            if (h.moved || (c.position - first.position).getDistance() > slop) carry(h, c.position)
                            c.consume()
                        }
                    }
                },
        ) { beat; table(art, marksOn, game, lay, Look(clock, flies, drag, tips[0], marks[1], shaken[0], marks[2])) }

        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Chip("${index + 1}번 판", "${index + 1}번 판")
                Chip("${moves}번", "옮긴 횟수 ${moves}번", Modifier.padding(start = 6.dp))
                // (The time is not for reading out: it would be said anew every second.)
                Chip(minutes(secs), "", Modifier.padding(start = 6.dp))
                Spacer(Modifier.weight(1f))
                if (wide) Actions(depth > 0 && !won && !finishing, !won && !finishing, Modifier, { undo() }, { help() }, { if (won || moves == 0) another() else sheet = "new" })
                Round(Icons.AutoMirrored.Outlined.HelpOutline, "놀이 방법") { sheet = "rules" }
                Round(if (soundOn) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff, if (soundOn) "소리 끄기" else "소리 켜기", setSound)
            }
            Column(Modifier.align(Alignment.BottomCenter), horizontalAlignment = Alignment.CenterHorizontally) {
                // Once no card lies face down, the rest can be sent home at a touch.
                if (ready && !finishing && sheet == "") Button({ finishing = true; tell?.invoke("finish") }, Modifier.padding(bottom = 8.dp).heightIn(min = 52.dp)) { Text("남은 카드 모두 올리기", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                if (stuck && sheet == "") Text(
                    "이대로는 더 풀리지 않아요 · 되돌리거나 새 판을 해 보세요",
                    Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp).clip(RoundedCornerShape(14.dp)).background(PANEL.copy(alpha = .96f)).padding(horizontal = 14.dp, vertical = 9.dp),
                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = INK, textAlign = TextAlign.Center,
                )
                if (!wide) Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Actions(depth > 0 && !won && !finishing, !won && !finishing, Modifier.weight(1f), { undo() }, { help() }, { if (won || moves == 0) another() else sheet = "new" })
                }
            }
        }

        if (won && shown && sheet == "") Panel("모두 올렸어요", null) {
            Text("${index + 1}번 판 · ${moves}번 옮김 · ${spoken(secs)}", fontSize = 15.sp, color = INK, textAlign = TextAlign.Center)
            Beat("가장 적게 옮긴 판 ${best.least}번", fresh and 1 != 0)
            Beat("가장 빨리 끝낸 판 ${spoken(best.fast)}", fresh and 2 != 0)
            Text("끝낸 판 ${best.wins}", Modifier.padding(top = 6.dp), fontSize = 14.sp, color = INK.copy(alpha = .75f))
            Button({ another() }, Modifier.padding(top = 16.dp).heightIn(min = 52.dp).widthIn(min = 180.dp)) { Text("새 판", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
        }
        if (sheet == "new") Panel("새 판", { sheet = "" }) {
            Text("지금 판은 지워져요.", fontSize = 15.sp, color = INK)
            Button({ another() }, Modifier.padding(top = 14.dp).heightIn(min = 52.dp).widthIn(min = 200.dp)) { Text("새 판 시작", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            OutlinedButton({ deal(index) }, Modifier.padding(top = 8.dp).heightIn(min = 52.dp).widthIn(min = 200.dp)) { Text("이 판 처음부터", fontSize = 16.sp, color = INK) }
            TextButton({ sheet = "" }, Modifier.padding(top = 4.dp).heightIn(min = 48.dp)) { Text("닫기", fontSize = 15.sp, color = INK) }
        }
        if (sheet == "rules") Panel("놀이 방법", { sheet = "" }) {
            Text(RULES, fontSize = 15.sp, lineHeight = 22.sp, color = INK)
            TextButton({ sheet = "" }, Modifier.padding(top = 6.dp).heightIn(min = 48.dp)) { Text("닫기", fontSize = 15.sp, color = INK) }
        }
    }
}

/** A few words at the top, on a pale ground. `says` is what is read out for them (nothing if empty). */
@Composable
private fun Chip(text: String, says: String, modifier: Modifier = Modifier) = Text(
    text, modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xCCFFFFFF)).padding(horizontal = 9.dp, vertical = 6.dp).clearAndSetSemantics { if (says != "") contentDescription = says },
    fontSize = 15.sp, fontWeight = FontWeight.Bold, color = INK, maxLines = 1, softWrap = false,
)

/** Taking a move back, a hint, a new game. */
@Composable
private fun RowScope.Actions(canUndo: Boolean, canHint: Boolean, each: Modifier, undo: () -> Unit, hint: () -> Unit, new: () -> Unit) {
    Act(Icons.AutoMirrored.Outlined.Undo, "되돌리기", canUndo, each, undo)
    Act(Icons.Outlined.Lightbulb, "도움", canHint, each, hint)
    Act(Icons.Outlined.Style, "새 판", true, each, new)
}

@Composable
private fun Act(icon: ImageVector, label: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) = FilledTonalButton(
    onClick, modifier.padding(horizontal = 3.dp).heightIn(min = 48.dp), enabled = enabled, contentPadding = PaddingValues(horizontal = 10.dp),
    colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xE6FFFFFF), contentColor = INK, disabledContainerColor = Color(0x80FFFFFF), disabledContentColor = INK.copy(alpha = .4f)),
) {
    Icon(icon, null, Modifier.size(20.dp)); Text(label, Modifier.padding(start = 6.dp), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
}

/** A line of the end panel, marked if this game set it. */
@Composable
private fun Beat(text: String, new: Boolean) = Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = INK)
    if (new) Text("새 기록", Modifier.padding(start = 8.dp).clip(RoundedCornerShape(8.dp)).background(RED).padding(horizontal = 8.dp, vertical = 2.dp), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
}

@Composable
private fun Round(icon: ImageVector, says: String, onClick: () -> Unit) = IconButton(onClick, Modifier.size(48.dp)) { Icon(icon, says, tint = INK) }

/** A panel over the table. A touch beside it closes it, if it can be closed. */
@Composable
private fun Panel(title: String, close: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) = Box(
    Modifier.fillMaxSize().background(Color(0x992B3140)).then(if (close != null) Modifier.pointerInput(close) { detectTapGestures { close() } } else Modifier.pointerInput(Unit) { detectTapGestures { } }).safeDrawingPadding().padding(24.dp),
    contentAlignment = Alignment.Center,
) {
    Column(
        Modifier.widthIn(max = 320.dp).clip(RoundedCornerShape(24.dp)).background(PANEL).pointerInput(Unit) { detectTapGestures { } }.semantics { paneTitle = title }.verticalScroll(rememberScrollState()).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, Modifier.padding(bottom = 12.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = INK, textAlign = TextAlign.Center)
        content()
    }
}
