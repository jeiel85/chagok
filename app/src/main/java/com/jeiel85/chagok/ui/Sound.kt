package com.jeiel85.chagok.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.util.Log
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** What the game asks to hear. The screen knows only this, so that it can be drawn where nothing can sound (the previews). */
interface Sounds {
    /** A new deal is laid out. */
    fun deal()
    /** A card is turned from the stock. */
    fun turn()
    /** The waste is turned over to be the stock again. */
    fun over()
    /** A card (or a run) is laid on a pile. */
    fun lay()
    /** A card goes home: the higher its rank (0 to 12), the higher the note. */
    fun home(rank: Int)
    /** A move is taken back. */
    fun back()
    /** A card that was touched has nowhere to go. */
    fun no()
    /** A hint is shown. */
    fun hint()
    /** All the cards are home. */
    fun win()
}

/** Small sounds made here instead of shipped as files. */
class Sound(context: Context) : Sounds {
    var on = true
    private val pool = SoundPool.Builder().setMaxStreams(8).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
    ).build()
    private val dir = context.cacheDir
    @Volatile private var riffle: Int? = null
    @Volatile private var flick: Int? = null
    @Volatile private var sweep: Int? = null
    @Volatile private var tap: Int? = null
    @Volatile private var ding: Int? = null
    @Volatile private var slip: Int? = null
    @Volatile private var thud: Int? = null
    @Volatile private var blip: Int? = null
    @Volatile private var tune: Int? = null

    init {
        // Making the waves takes a moment on a slow phone, so the game starts without waiting for them.
        thread(name = "sound", priority = Thread.MIN_PRIORITY) {
            /** A hiss that is the same every time: a number between -1 and 1 for each sample. */
            fun hiss(t: Double) = (sin((t * RATE).toInt() * 12.9898) * 43758.5453).let { it - Math.floor(it) } * 2 - 1
            /** A soft struck note. */
            fun note(t: Double, at: Double, pitch: Double, dies: Double) = if (t < at) 0.0 else (t - at).let { d -> (sin(2 * PI * pitch * d) + .3 * sin(4 * PI * pitch * d)) * exp(-dies * d) * (d / .004).coerceAtMost(1.0) }
            /** A card drawn over cloth: a short hiss that swells and dies. */
            fun slide(t: Double, at: Double, long: Double) = if (t < at || t > at + long) 0.0 else ((t - at) / long).let { k -> hiss(t) * sin(PI * k) * (1 - k * .5) }
            // A deal: a run of cards laid down one after the other.
            riffle = load("riffle-v1", .62) { t -> (0 until 9).sumOf { k -> slide(t, k * .06, .07) * .16 + (if (t > k * .06 + .05) sin(2 * PI * 180 * (t - k * .06 - .05)) * exp(-90 * (t - k * .06 - .05)) * .1 else 0.0) } }
            flick = load("flick-v1", .13) { t -> slide(t, 0.0, .07) * .2 + (if (t > .06) sin(2 * PI * 210 * (t - .06)) * exp(-70 * (t - .06)) * .22 else 0.0) }
            sweep = load("sweep-v1", .34) { t -> slide(t, 0.0, .28) * .2 + (if (t > .27) sin(2 * PI * 160 * (t - .27)) * exp(-60 * (t - .27)) * .25 else 0.0) }
            tap = load("tap-v1", .12) { t -> (sin(2 * PI * 190 * t) * exp(-48 * t) * .4 + hiss(t) * exp(-150 * t) * .1) * (t / .002).coerceAtMost(1.0) }
            ding = load("ding-v1", .5) { t -> note(t, 0.0, 523.25, 9.0) * .22 + note(t, 0.0, 1046.5, 14.0) * .06 }
            slip = load("slip-v1", .2) { t -> slide(t, 0.0, .16) * .18 }
            thud = load("thud-v1", .22) { t -> (sin(2 * PI * 120 * t) * exp(-30 * t) + (if (t > .09) sin(2 * PI * 105 * (t - .09)) * exp(-34 * (t - .09)) else 0.0)) * .3 * (t / .003).coerceAtMost(1.0) }
            blip = load("blip-v1", .3) { t -> note(t, 0.0, 880.0, 16.0) * .14 + note(t, .08, 1174.7, 14.0) * .14 }
            tune = load("tune-v1", 1.5) { t -> (note(t, 0.0, 523.25, 6.0) + note(t, .12, 659.25, 6.0) + note(t, .24, 783.99, 6.0) + note(t, .36, 1046.5, 4.0) + note(t, .62, 783.99, 5.0) + note(t, .74, 1046.5, 3.0)) * .15 }
        }
    }

    override fun deal() = play(riffle, .5f)
    override fun turn() = play(flick, .5f)
    override fun over() = play(sweep, .5f)
    override fun lay() = play(tap, .5f)
    /** (One note, played faster for a higher card: an ace a fifth under the king's.) */
    override fun home(rank: Int) { val id = ding ?: return; if (on) pool.play(id, .55f, .55f, 1, 0, 1f + rank.coerceIn(0, 12) * .04f) }
    override fun back() = play(slip, .5f)
    override fun no() = play(thud, .5f)
    override fun hint() = play(blip, .5f)
    override fun win() = play(tune, .6f)
    fun release() = pool.release()

    private fun play(id: Int?, volume: Float) { if (on && id != null) pool.play(id, volume, volume, 1, 0, 1f) }

    private fun load(name: String, seconds: Double, wave: (Double) -> Double): Int? = try {
        val file = File(dir, "$name.wav"); val n = (RATE * seconds).toInt()
        // Written once and kept; a half-written file from a killed app never gets the final name.
        if (!file.exists()) {
            val part = File.createTempFile(name, ".part", dir)
            DataOutputStream(part.outputStream().buffered()).use { o ->
                fun le(v: Int, bytes: Int) = repeat(bytes) { o.write(v shr (8 * it)) }
                o.writeBytes("RIFF"); le(36 + n * 2, 4); o.writeBytes("WAVEfmt "); le(16, 4); le(1, 2); le(1, 2); le(RATE, 4); le(RATE * 2, 4); le(2, 2); le(16, 2); o.writeBytes("data"); le(n * 2, 4)
                for (i in 0 until n) le((wave(i / RATE.toDouble()).coerceIn(-1.0, 1.0) * ((n - i) / 1500.0).coerceAtMost(1.0) * 32000).toInt(), 2)
            }
            if (!part.renameTo(file)) throw IOException("cannot rename $part")
        }
        pool.load(file.path, 1)
    } catch (e: IOException) { Log.w("Chagok", "no sound: $name could not be written", e); null }

    private companion object { const val RATE = 22050 }
}
