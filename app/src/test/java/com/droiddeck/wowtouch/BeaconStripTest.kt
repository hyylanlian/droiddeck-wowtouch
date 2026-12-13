package com.droiddeck.wowtouch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The beacon strip as the overlay reads it: [StripReader] copies the game's bottom-left cells out of its SurfaceView, so the
 * tests feed it pixels the addon would have painted instead of a frame buffer.
 */
class BeaconStripTest {
    private val sync = booleanArrayOf(true, false, true, true)
    private val row = 1
    private val width = 79 * BeaconCodec.CELL_PX

    private fun cells(bits: Int, parityOk: Boolean = true): BooleanArray {
        val c = BooleanArray(BeaconCodec.CELLS)
        sync.copyInto(c)
        for (i in 0 until BeaconCodec.PAYLOAD) c[4 + i] = bits shr i and 1 == 1
        c[BeaconCodec.CELLS - 2] = (Integer.bitCount(bits) % 2 == 1) == parityOk
        c[BeaconCodec.CELLS - 1] = true

        return c
    }

    /** Only the cells' centre pixels matter, so a picture of them: white/black discs over a mid-grey screen, as RGBA or BGRA. */
    private fun pixels(
        cells: BooleanArray,
        width: Int = this.width,
        height: Int = 4,
        bgra: Boolean = false,
        white: Int = 0xFFFFFFFF.toInt(),
        black: Int = 0xFF000000.toInt(),
        background: Int = 0xFF808080.toInt(),
    ): IntArray {
        val out = IntArray(width * height) { background }
        cells.forEachIndexed { i, on ->
            val at = row * width + BeaconCodec.CELL_PX * i + BeaconCodec.CELL_PX / 2
            if (at < out.size) out[at] = if (on) white else black
        }
        if (!bgra) return out
        // The compositor may hand back BGRA: swap red and blue of every painted pixel.
        return out.map { px ->
            val r = px shr 16 and 0xFF
            val b = px and 0xFF
            (px and 0xFF00FF00.toInt()) or (b shl 16) or r
        }.toIntArray()
    }

    @Before fun clear() = StripReader.reset()

    @Test fun readsPayload() {
        val bits = 1 or (1 shl 2) or (1 shl 9) or (45 shl 10) or (1 shl 17)
        assertEquals(bits, StripReader.sample(pixels(cells(bits)), width, row))
        assertEquals(0, StripReader.sample(pixels(cells(0)), width, row))
    }

    @Test fun eachBitLandsInItsCell() {
        for (i in 0 until BeaconCodec.PAYLOAD) assertEquals(1 shl i, StripReader.sample(pixels(cells(1 shl i)), width, row))
    }

    @Test fun whiteIsJudgedByTheSumOfTheChannels() {
        // 129 + 128 + 128 = 385 > 384, so a dithered or 16-bit surface still reads white; anything dimmer is black.
        assertEquals(5, StripReader.sample(pixels(cells(5), white = 0xFF818080.toInt()), width, row))
        assertNull(StripReader.sample(pixels(cells(5), white = 0xFF808080.toInt()), width, row))
        assertNull(StripReader.sample(pixels(cells(5), white = 0xFFFF0000.toInt()), width, row))
        assertNull(StripReader.sample(pixels(cells(5), black = 0xFF818080.toInt()), width, row))
    }

    @Test fun bgraReadsTheSame() {
        val bits = 1 or (1 shl 4) or (1 shl 12)
        assertEquals(bits, StripReader.sample(pixels(cells(bits), bgra = true), width, row))
    }

    @Test fun badSyncParityOrEndIsNoBeacon() {
        assertNull(StripReader.sample(pixels(cells(6, parityOk = false)), width, row))
        assertNull(StripReader.sample(pixels(cells(6).also { it[0] = false }), width, row))
        assertNull(StripReader.sample(pixels(cells(6).also { it[BeaconCodec.CELLS - 1] = false }), width, row))
        assertNull(StripReader.sample(pixels(BooleanArray(0)), width / 4, row))
        assertNull(StripReader.sample(pixels(cells(6)), width - 1, row))
    }

    @Test fun theStripIsFoundOneRowOff() {
        val bits = 1 or (1 shl 3) or (7 shl 10)
        val painted = pixels(cells(bits), height = 8)
        val moved = IntArray(painted.size) { 0xFF000000.toInt() }
        for (x in 0 until width) moved[5 * width + x] = painted[width + x]

        assertEquals(5, StripReader.bestRow(moved, width, 8))
        assertEquals(bits, StripReader.sample(moved, width, 5))
    }

    @Test fun aBlackFrameKeepsTheDefaultRow() {
        assertEquals(1, StripReader.bestRow(IntArray(width * 8) { 0xFF000000.toInt() }, width, 8))
    }

    @Test fun aPictureTooShortIsNoBeacon() {
        assertEquals(StripReader.NONE, StripReader.mask(pixels(cells(6)), 8, row))
        assertEquals(StripReader.NONE, StripReader.mask(IntArray(0), width, row))
    }

    @Test fun debounceNeedsTwoSamplesAndExpiresAfterAStaleBeacon() {
        val a = StripReader.mask(pixels(cells(1)), width, row)
        val b = StripReader.mask(pixels(cells(5)), width, row)
        val junk = StripReader.mask(pixels(cells(1, parityOk = false)), width, row)

        assertFalse(StripReader.step(a, 10))
        assertEquals(10, StripReader.sampleAt)
        assertTrue(StripReader.step(a, 20))
        assertFalse("an unchanged beacon is delivered once", StripReader.step(a, 30))
        assertFalse(StripReader.step(b, 40))
        assertFalse("an invalid frame is skipped", StripReader.step(junk, 50))
        assertEquals(40, StripReader.sampleAt)
        assertTrue(StripReader.step(b, 60))
        assertFalse(StripReader.step(a, 70))
        assertFalse(StripReader.step(b, 80))
    }

    @Test fun expireDeliversNullOnceAfterAStaleBeacon() {
        val a = StripReader.mask(pixels(cells(1)), width, row)
        assertFalse(StripReader.expire(5000))
        StripReader.step(a, 100)
        StripReader.step(a, 116)
        assertFalse(StripReader.expire(1615))
        assertTrue(StripReader.expire(1616))
        assertFalse(StripReader.expire(3000))
        assertFalse(StripReader.step(a, 3016))
        assertTrue(StripReader.step(a, 3032))
    }

    @Test fun v2CellsAreThreeChannelsPerCell() {
        val px = IntArray(width * 4)
        fun paint(cell: Int, color: Int) { px[row * width + BeaconCodec.CELL_PX * cell + BeaconCodec.CELL_PX / 2] = color }
        paint(BeaconV2.FIRST_CELL, 0xFFFF0000.toInt())
        paint(BeaconV2.FIRST_CELL + 1, 0xFF00FF00.toInt())
        paint(BeaconV2.FIRST_CELL + 2, 0xFF0000FF.toInt())
        paint(BeaconV2.FIRST_CELL + 3, 0xFFFFFFFF.toInt())

        val into = IntArray(BeaconV2.CELLS)
        assertTrue("every cell starts empty", StripReader.cells(px, width, row, into))
        assertEquals(4, into[0])
        assertEquals(2, into[1])
        assertEquals(1, into[2])
        assertEquals(7, into[3])
        assertFalse("the same picture again changes nothing", StripReader.cells(px, width, row, into))
    }
}
