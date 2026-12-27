package com.jeiel85.chagok.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jeiel85.chagok.core.*

/** The screens as pictures, for looking at them without a device: `android preview render` draws each of these. Nothing sounds and nothing moves by itself in any of them. */
@Composable
private fun Screen(at: () -> Kept, best: String = "", open: String = "", tip: Boolean = false, hold: Boolean = false, ended: Boolean = false, record: Int = 0) {
    val sound = remember { object : Sounds { override fun deal() {}; override fun turn() {}; override fun over() {}; override fun lay() {}; override fun home(rank: Int) {}; override fun back() {}; override fun no() {}; override fun hint() {}; override fun win() {} } }
    MaterialTheme(lightColorScheme(primary = BLUE, onPrimary = Color.White, surface = PANEL, onSurface = INK)) {
        val k = remember { at() }; val t = k.table; val density = LocalDensity.current
        // (Cards under a finger: the longest run that lies face up, lifted off its pile and carried up to the left.)
        val held = remember {
            if (!hold) null else (0 until PILES).maxByOrNull { t.piles[it].size - t.down[it] }!!.let { p ->
                Held(p, t.down[p], -1, IntArray(t.piles[p].size - t.down[p]) { i -> t.piles[p][t.down[p] + i] }, with(density) { 26.dp.toPx() }, with(density) { 10.dp.toPx() }).also { it.moved = true; it.x = with(density) { 150.dp.toPx() }; it.y = with(density) { 470.dp.toPx() } }
            }
        }
        Board(remember { Best(best) }, sound, true, {}, {}, {}, k, open = open, tip = if (tip) t.hint() else null, holding = held, ended = ended, record = record, frozen = true)
    }
}

/** The moves that win the deal mixed for 2, as the solver of the tests found them. */
private const val WON = "cAHeAHgAHD..D..D..D..D..D..D..D..D..D..D..D..D..D..W.HD..D..D..D..D..D..D..D..D..D..D..D..D..D..D..D..D..D..D..W.HdAefAeaAcfAaD..D..D..D..D..D..D..D..D..D..D..D..D..D..D..D..D..W.bD..D..D..D..D..D..D..D..D..D..D..D..D..D..D..D..D..D..D..D..D..W.cD..D..D..D..D..W.aD..D..D..D..D..D..D..D..D..D..D..D..D..D..D..W.bD..D..D..D..D..D..D..D..D..D..W.cD..D..D..D..D..D..D..D..D..D..D..D..W.ceCcD..D..D..D..D..D..D..D..D..D..D..D..D..D..W.aD..D..D..D..D..D..W.ebCeD..D..D..D..D..D..D..D..D..D..W.dcHdeEceAHD..D..D..D..D..D..D..D..D..W.aD..D..D..D..D..W.fgAfgAacFaD..D..D..D..W.gbAgD..D..D..D..D..D..D..D..W.gD..D..D..D..W.bdJbdAcD..D..D..D..D..D..W.gW.cgEcgAeW.eW.egAegAHaAHdAaW.deEdD..W.cfCcfAHaAHbAHaAHcAHbAHcAHbAHW.HaAHcAHcAHD..W.HaAHbAHcAHfAdfAHaAHbAHbAHdAHaAHcAHbAHdAHaAHcAHcAHdAHaAHbAHcAHdAHaAHbAHbAHdAHaAHcAHbAHdAHaAHcAHdAH"
private val TWO = DEALS.indexOf(2)
/** A game played by the hints for so many moves. */
private fun played(index: Int, moves: Int, seconds: Int = 0): Kept { val t = Table(DEALS[index]); var n = 0; while (n++ < moves) t.play(t.hint() ?: break); return Kept(index, t, seconds) }
/** The winning game up to where no card lies face down any more (and so many moves further). */
private fun open(further: Int = 0): Kept { val t = Table(2); var i = 0; while (!t.open && i < WON.length) { t.play(Move.read(WON.substring(i, i + 3))!!); i += 3 }; repeat(further) { t.play(t.onward() ?: return@repeat) }; return Kept(TWO, t, 312) }
/** A game played by the hints until there is none: the first deal of the list on which that happens. */
private fun stuck(): Kept { for (i in DEALS.indices) { val k = played(i, 4000, 431); if (k.table.stuck && !k.table.open) return k }; return played(0, 30) }

@Preview(widthDp = 411, heightDp = 914) @Composable fun First() = Screen({ Kept.fresh(0) })
@Preview(widthDp = 411, heightDp = 914) @Composable fun Middle() = Screen({ played(4, 46, 187) }, best = "1;3;118;254", tip = true)
@Preview(widthDp = 411, heightDp = 914) @Composable fun Holding() = Screen({ played(7, 38, 95) }, hold = true)
@Preview(widthDp = 411, heightDp = 914) @Composable fun Ready() = Screen({ open() }, best = "1;3;118;254")
@Preview(widthDp = 411, heightDp = 914) @Composable fun Stuck() = Screen({ stuck() })
@Preview(widthDp = 411, heightDp = 914) @Composable fun Won() = Screen({ Kept(TWO, Table.after(2, WON)!!, 266) }, best = "1;4;118;266", ended = true, record = 2)
@Preview(widthDp = 411, heightDp = 914) @Composable fun New() = Screen({ played(4, 46, 187) }, open = "new")
@Preview(widthDp = 411, heightDp = 914) @Composable fun Rules() = Screen({ Kept.fresh(0) }, open = "rules")
@Preview(widthDp = 914, heightDp = 411) @Composable fun Wide() = Screen({ played(4, 46, 187) }, tip = true)
@Preview(widthDp = 320, heightDp = 480) @Composable fun Small() = Screen({ played(9, 60, 75) })
@Preview(widthDp = 411, heightDp = 914, fontScale = 1.5f) @Composable fun Large() = Screen({ played(4, 46, 187) })
@Preview(widthDp = 800, heightDp = 1280) @Composable fun Tablet() = Screen({ played(11, 52, 140) })
