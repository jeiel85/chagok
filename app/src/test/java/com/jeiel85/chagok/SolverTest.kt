package com.jeiel85.chagok

import com.jeiel85.chagok.core.*
import org.junit.Assert.*
import org.junit.Test

const val LOOK = 30_000

class SolverTest {
    /** A sample of the listed deals is played through again, and the moves found are made on a fresh table. */
    @Test fun `the listed deals can be won`() {
        assertEquals("no deal is listed twice", DEALS.size, DEALS.toSet().size)
        for (i in DEALS.indices step maxOf(1, DEALS.size / 12)) {
            val s = Solver(Table(DEALS[i]), LOOK); assertTrue("deal ${i + 1} (${DEALS[i]}) is played through", s.solve())
            val again = Table.after(DEALS[i], s.t.line); assertTrue("the moves found win deal ${i + 1} on a fresh table", again != null && again.won)
        }
    }

    /**
     * How the list in core/Deals.kt was made: `CHAGOK_PICK=300 ./gradlew :app:testDebugUnitTest --tests "*SolverTest*"` writes the first 300 numbers whose deals the solver finishes
     * to app/build/deals.txt, and the moves that win the first of them to app/build/line.txt (for tools/play.py). Without that setting it does nothing.
     */
    @Test fun pick() {
        val want = System.getenv("CHAGOK_PICK")?.toIntOrNull() ?: return
        val found = ArrayList<Int>(); var seed = 0; var tried = 0; var first = ""; val began = System.currentTimeMillis()
        while (found.size < want) {
            seed++; tried++; val s = Solver(Table(seed), LOOK)
            if (!s.solve()) continue
            val again = Table.after(seed, s.t.line); check(again != null && again.won) { "the moves found for $seed do not win it" }
            if (found.isEmpty()) first = s.t.line
            found += seed
        }
        java.io.File("build/deals.txt").writeText(found.chunked(20).joinToString(",\n") { "    " + it.joinToString(", ") } + "\n// $want of the first $tried numbers, ${(System.currentTimeMillis() - began) / 1000} s\n")
        java.io.File("build/line.txt").writeText("${found[0]} $first\n")
    }
}
