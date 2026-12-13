package com.droiddeck.wowtouch

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Choreographer
import android.view.PixelCopy
import android.view.SurfaceView

/**
 * Reads the addon beacon (Beacon.lua) off the game's picture: the strip is painted along the bottom-left edge in cells of
 * [BeaconCodec.CELL_PX] px, and the black view the layer lays over it hides it from the player without touching the picture.
 *
 * The compositor presents the game in a SurfaceView, so [PixelCopy] reads exactly what the game drew and not the app's views.
 * Each debounced change goes to [TouchSession] on the main thread, the same hand-over the desktop app makes from its frames.
 */
object StripReader {
    private const val TAG = "StripReader"
    private const val STALE_MS = 1500L
    private const val STALE_POLL_MS = 500L
    private const val SAME_SAMPLES = 2
    private const val WHITE_SUM = 384
    private const val CHANNEL_ON = 127
    /** The strip's height in pixels (BeaconReader read the same cell row on the desktop). */
    private const val CELL_PX = BeaconCodec.CELL_PX
    /** Frame callback count between copies: ~20 Hz on a 60 Hz picture, which is plenty for a 2-sample debounce. */
    private const val FRAME_STEP = 3
    /** Copies to try before giving up: an HDR or protected surface cannot be copied from. */
    private const val FAILURES_MAX = 3
    /** How often an idle strip explains itself. */
    private const val PROBE_MS = 5_000L
    private val STRIP_PX = (BeaconCodec.CELLS + BeaconV2.CELLS) * CELL_PX
    private const val ROW = 1   // the row BeaconReader sampled: the second of the strip's four
    /**
     * Rows copied per frame. The strip is the bottom four, but a letterbox or a surface one pixel off would put the cells on
     * a different row, so every read picks the row with the most white cells instead of trusting the offset.
     */
    private const val ROWS = 8

    // Never a valid value: cell masks use 31 bits, payloads 25.
    internal const val NONE = -1

    /** uptimeMillis of the last valid sample, changed or not. [TouchSession.beaconAt] only moves on a change. */
    @Volatile var sampleAt = 0L
        private set

    @Volatile private var armed = false
    @Volatile private var pending = NONE
    private var seenRaw = NONE
    private var seenBits = NONE
    private var candidate = NONE
    private var same = 0
    private var emitted = NONE
    private var warned = false
    private var failures = 0
    private var frames = 0
    private var probeAt = 0L
    private var announced = false
    private var sampled = false
    private var copying = false
    private var surfaceView: SurfaceView? = null

    // Strip v2 (BeaconV2): the cells last read, the frame they hold, and the last message handed to main.
    private val stripCells = IntArray(BeaconV2.CELLS) { NONE }
    private var stripFrame: BeaconV2.Frame? = null
    private val assembler = BeaconV2.Assembler()
    private var uiAt = 0L
    private var uiEmitted: BeaconUi? = null
    @Volatile private var pendingUi: BeaconUi? = null

    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val choreographer by lazy { Choreographer.getInstance() }
    private var bitmap: Bitmap? = null

    private val deliver = Runnable {
        if (!armed) return@Runnable
        val bits = pending
        Diag.d(TAG, "bits=${if (bits == NONE) "null" else Integer.toHexString(bits)}")
        TouchSession.onBeacon(if (bits == NONE) null else bits)
    }

    private val deliverUi = Runnable {
        if (!armed) return@Runnable
        val ui = pendingUi
        Diag.d(TAG, "ui=$ui")
        TouchSession.onBeaconUi(ui)
    }

    private val staleCheck: Runnable = Runnable {
        if (!armed) return@Runnable
        val now = SystemClock.uptimeMillis()
        if (expire(now)) deliver.run()
        if (expireUi(now)) deliverUi.run()
        main.postDelayed(staleCheck, STALE_POLL_MS)
    }

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!armed) return
            if (frames++ % FRAME_STEP == 0) copy()
            choreographer.postFrameCallback(this)
        }
    }

    /** Main thread. Starts reading [view]'s picture; a second call replaces the view. */
    fun arm(view: SurfaceView) {
        reset()
        announced = false
        sampled = false
        probeAt = 0L
        surfaceView = view
        armed = true
        failures = 0
        choreographer.removeFrameCallback(frameCallback)
        choreographer.postFrameCallback(frameCallback)
        main.removeCallbacks(staleCheck)
        main.postDelayed(staleCheck, STALE_POLL_MS)
    }

    fun disarm() {
        armed = false
        surfaceView = null
        choreographer.removeFrameCallback(frameCallback)
        main.removeCallbacks(staleCheck)
        main.removeCallbacks(deliver)
        main.removeCallbacks(deliverUi)
    }

    /** One copy of the strip, when the surface has a picture. Failures stop the reader instead of repeating forever. */
    private fun copy() {
        val view = surfaceView ?: return
        val frame = view.holder.surfaceFrame
        if (copying) return
        if (!view.holder.surface.isValid) return idle("surface invalid")
        if (frame.width() < STRIP_PX || frame.height() < ROWS) return idle("frame ${frame.width()}x${frame.height()}")
        val target = bitmap ?: Bitmap.createBitmap(STRIP_PX, ROWS, Bitmap.Config.ARGB_8888).also { bitmap = it }
        val src = Rect(0, frame.height() - ROWS, STRIP_PX, frame.height())
        copying = true
        try {
            PixelCopy.request(view, src, target, { result ->
                copying = false
                if (result == PixelCopy.SUCCESS) {
                    failures = 0
                    if (!announced) {
                        announced = true
                        Diag.i(TAG, "strip copying ${src.width()}x${src.height()} from ${frame.width()}x${frame.height()}")
                    }
                    ingest(target)
                } else {
                    failed("copy result $result")
                }
            }, main)
        } catch (e: Exception) {
            copying = false
            failed("copy threw ${e.javaClass.simpleName}")
        }
    }

    /** Why no copy is running, printed at most every [PROBE_MS] so a surface that never gives a picture is visible. */
    private fun idle(why: String) {
        val now = SystemClock.uptimeMillis()
        if (now - probeAt < PROBE_MS) return
        probeAt = now
        Diag.i(TAG, "strip idle ($why) armed=$armed failures=$failures")
    }

    private fun failed(why: String) {
        if (++failures < FAILURES_MAX) return
        if (!warned) Diag.w(TAG, "beacon strip unreadable ($why); the overlay stays up without the addon's UI state")
        warned = true
        disarm()
    }

    private fun ingest(target: Bitmap) {
        val pixels = IntArray(target.width * target.height)
        target.getPixels(pixels, 0, target.width, 0, 0, target.width, target.height)
        val row = bestRow(pixels, target.width, target.height)
        val mask = mask(pixels, target.width, row)
        if (!sampled) {
            sampled = true
            val counts = (0 until target.height).joinToString(",") { Integer.bitCount(mask(pixels, target.width, it)).toString() }
            Diag.i(TAG, "strip sample row=$row of ${target.height} mask=${Integer.toHexString(mask)} whites=[$counts]")
        }
        val changed = readInto(pixels, target.width, row)
        if (!armed) return

        val now = SystemClock.uptimeMillis()
        if (step(mask, now)) main.post(deliver)
        if (stripStep(changed, now)) main.post(deliverUi)
    }

    /**
     * The v1 cells of one strip row: cell i is white when its three channels sum above [WHITE_SUM], so RGBA and BGRA read
     * the same. Cell i sits at pixel `CELL_PX * i + CELL_PX / 2` of [row] in [pixels]. Pure, unit tested.
     */
    internal fun mask(pixels: IntArray, width: Int, row: Int = ROW): Int {
        val base = row * width
        // A picture narrower than the strip is no beacon at all, not a partly read one.
        if (width < BeaconCodec.CELLS * CELL_PX || base < 0 || base + BeaconCodec.CELLS * CELL_PX > pixels.size) return NONE
        var out = 0
        for (i in 0 until BeaconCodec.CELLS) {
            val px = pixels[base + CELL_PX * i + CELL_PX / 2]
            if (red(px) + green(px) + blue(px) > WHITE_SUM) out = out or (1 shl i)
        }
        return out
    }

    /**
     * The copied row that holds the strip: the one with the most white cells, the lower of equals, so the second of the four
     * rows wins when the picture is framed as expected. A frame of pure black has no row with whites and falls back to [ROW].
     * Pure, unit tested.
     */
    internal fun bestRow(pixels: IntArray, width: Int, rows: Int): Int {
        var best = ROW
        var bestCount = 0
        for (r in 0 until rows) {
            val m = mask(pixels, width, r)
            if (m == NONE) continue
            val count = Integer.bitCount(m)
            if (count > 0 && count >= bestCount) {
                bestCount = count
                best = r
            }
        }
        return best
    }

    /** The v2 cells (red 4, green 2, blue 1) of one strip row, into [into]: true when any of them changed. Pure, unit tested. */
    internal fun cells(pixels: IntArray, width: Int, row: Int = ROW, into: IntArray): Boolean {
        val base = row * width
        val needed = (BeaconV2.FIRST_CELL + BeaconV2.CELLS) * CELL_PX
        if (width < needed || base < 0 || base + needed > pixels.size) return false
        var changed = false
        for (i in 0 until BeaconV2.CELLS) {
            val px = pixels[base + CELL_PX * (BeaconV2.FIRST_CELL + i) + CELL_PX / 2]
            val cell = (if (red(px) > CHANNEL_ON) 4 else 0) or (if (green(px) > CHANNEL_ON) 2 else 0) or
                (if (blue(px) > CHANNEL_ON) 1 else 0)
            if (into[i] != cell) changed = true
            into[i] = cell
        }
        return changed
    }

    /** Reads a strip row into the cells [stripStep] decodes: true when any cell changed. */
    internal fun readInto(pixels: IntArray, width: Int, row: Int = ROW) = cells(pixels, width, row, stripCells)

    /** The v1 payload a strip row holds, or null when it holds no valid beacon. Pure, unit tested. */
    internal fun sample(pixels: IntArray, width: Int, row: Int = ROW): Int? = decode(mask(pixels, width, row))

    // ARGB channels by shift, not android.graphics.Color: the decoding stays pure JVM so the tests need no Android runtime.
    private fun red(px: Int) = px shr 16 and 0xFF
    private fun green(px: Int) = px shr 8 and 0xFF
    private fun blue(px: Int) = px and 0xFF

    /**
     * After the cells of a frame: true when a new whole message differs from the last one handed over; it is then [pendingUi].
     * The checksum stands in for v1's two-sample debounce, so a torn frame is dropped, never delivered.
     */
    @Synchronized
    internal fun stripStep(changed: Boolean, now: Long): Boolean {
        // Decode only when a cell changed; the byte order of the picture (RGBA or BGRA) is whichever one the magic fits.
        if (changed) stripFrame = BeaconV2.decode(stripCells) ?: BeaconV2.decode(stripCells, swapped = true)
        val frame = stripFrame ?: return false

        uiAt = now
        if (!changed) return false
        val ui = assembler.add(frame)?.let(BeaconUi::of) ?: return false
        if (ui == uiEmitted) return false

        uiEmitted = ui
        pendingUi = ui

        return true
    }

    /** True when the last valid v2 frame is older than [STALE_MS] and null must be delivered. */
    @Synchronized
    internal fun expireUi(now: Long): Boolean {
        if (uiEmitted == null || now - uiAt < STALE_MS) return false

        uiEmitted = null
        pendingUi = null
        assembler.reset()

        return true
    }

    /** 31 cell bits -> payload, or null when they hold no valid beacon. */
    internal fun decode(raw: Int): Int? =
        if (raw == NONE) null else BeaconCodec.decode(BooleanArray(BeaconCodec.CELLS) { raw shr it and 1 == 1 })

    /** Debounce: true when a new payload has been held for [SAME_SAMPLES] valid frames and is now [pending]. Invalid frames are skipped. */
    @Synchronized
    internal fun step(raw: Int, now: Long): Boolean {
        // Decode only when the cells change, so a steady beacon costs no allocation.
        if (raw != seenRaw) {
            seenRaw = raw
            seenBits = decode(raw) ?: NONE
        }
        val bits = seenBits
        if (bits == NONE) return false

        sampleAt = now
        if (bits != candidate) {
            candidate = bits
            same = 1
        } else if (same < SAME_SAMPLES) same++
        if (same < SAME_SAMPLES || bits == emitted) return false

        emitted = bits
        pending = bits

        return true
    }

    /** True when the last valid frame is older than [STALE_MS] and null must be delivered. */
    @Synchronized
    internal fun expire(now: Long): Boolean {
        if (emitted == NONE || now - sampleAt < STALE_MS) return false

        emitted = NONE
        candidate = NONE
        same = 0
        pending = NONE

        return true
    }

    @Synchronized
    internal fun reset() {
        seenRaw = NONE
        seenBits = NONE
        candidate = NONE
        same = 0
        emitted = NONE
        pending = NONE
        sampleAt = 0L
        stripCells.fill(NONE)
        stripFrame = null
        assembler.reset()
        uiAt = 0L
        uiEmitted = null
        pendingUi = null
        warned = false
        frames = 0
    }
}
