package com.droiddeck.wowtouch

import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BeaconV2Test {
    private class Case(val seq: Int, val payload: ByteArray, val chunks: List<IntArray>)

    /** The fixture beacon_spec.lua checks the Lua encoder against (written by an independent Python encoder). */
    private val cases by lazy {
        val file = listOf("src/test/lua/beacon_v2_fixture.txt", "app/src/test/lua/beacon_v2_fixture.txt").map(::File).first { it.exists() }
        file.readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map { line ->
            val f = line.split(" ")
            val payload = if (f[1] == "-") ByteArray(0) else f[1].chunked(2).map { it.toInt(16).toByte() }.toByteArray()
            Case(f[0].toInt(), payload, f.drop(2).map { cells -> cells.map { it - '0' }.toIntArray() })
        }
    }

    private fun padded(payload: ByteArray, chunks: Int) = payload.copyOf(chunks * BeaconV2.CHUNK)

    @Before fun clear() = StripReader.reset()

    @Test fun fixtureRoundTrip() {
        assertEquals(5, cases.size)
        for (case in cases) {
            val assembler = BeaconV2.Assembler()
            var message: ByteArray? = null
            case.chunks.forEachIndexed { index, cells ->
                val frame = BeaconV2.decode(cells)
                assertNotNull("seq ${case.seq} chunk $index", frame)
                assertEquals(case.seq, frame!!.seq)
                assertEquals(index, frame.index)
                assertEquals(case.chunks.size, frame.count)
                message = assembler.add(frame)
                assertEquals("complete only on the last chunk", index == case.chunks.lastIndex, message != null)
            }
            assertArrayEquals(padded(case.payload, case.chunks.size), message)
        }
    }

    @Test fun corruptedCellIsRejected() {
        for (case in cases) for (cells in case.chunks) for (i in cells.indices) {
            val bad = cells.copyOf().also { it[i] = (it[i] + 1) % 8 }
            assertNull("seq ${case.seq} cell $i", BeaconV2.decode(bad) ?: BeaconV2.decode(bad, swapped = true))
        }
        assertNull(BeaconV2.decode(IntArray(10)))
    }

    @Test fun assemblerTakesChunksInAnyOrderAndEmitsOnce() {
        val case = cases.first { it.chunks.size == 3 }
        val frames = case.chunks.map { BeaconV2.decode(it)!! }
        val assembler = BeaconV2.Assembler()
        assertNull(assembler.add(frames[2]))
        assertNull(assembler.add(frames[0]))
        assertNull(assembler.add(frames[2]))
        assertArrayEquals(padded(case.payload, 3), assembler.add(frames[1]))
        assertNull("a repeated chunk of a delivered message", assembler.add(frames[0]))
        val other = BeaconV2.decode(cases.first { it.seq == 42 }.chunks[0])!!
        assertNotNull("a new seq starts over", assembler.add(other))
    }

    @Test fun uiPayload() {
        val movie = BeaconUi.of(cases.first { it.seq == 1 }.payload.copyOf(9))
        assertTrue(movie.movie)
        assertNull(movie.edit)
        // seq 42: flags 3, left 0x1234, top 0xabcd, right 0xffff, bottom 0x0001.
        val both = BeaconUi.of(cases.first { it.seq == 42 }.payload)
        assertTrue(both.movie)
        val box = both.edit!!
        assertEquals(0x1234 / 65535f, box.left, 1e-6f)
        assertEquals(0xabcd / 65535f, box.top, 1e-6f)
        assertEquals(1f, box.right, 1e-6f)
        assertEquals(1 / 65535f, box.bottom, 1e-6f)
        assertEquals(BeaconUi(false, null), BeaconUi.of(ByteArray(12)))
    }

    /** v1 cells 0-29 (black/white) then the v2 cells, 4 x 4 px each along the bottom-left edge over a mid-grey screen. */
    private fun pixels(
        v1: Int,
        v2: IntArray,
        width: Int = 400,
        height: Int = 40,
        bgra: Boolean = false,
        on: Int = 255,
        off: Int = 0,
    ): IntArray {
        val v1cells = BooleanArray(BeaconCodec.CELLS)
        booleanArrayOf(true, false, true, true).copyInto(v1cells)
        for (i in 0 until BeaconCodec.PAYLOAD) v1cells[4 + i] = v1 shr i and 1 == 1
        v1cells[BeaconCodec.CELLS - 2] = Integer.bitCount(v1) % 2 == 1
        v1cells[BeaconCodec.CELLS - 1] = true

        val out = IntArray(width * height) { 0xFF808080.toInt() }
        for (y in 0 until height) for (x in 0 until width) {
            val cell = x / BeaconCodec.CELL_PX
            val bottom = y >= height - BeaconCodec.CELL_PX
            val v = when {
                !bottom || cell >= BeaconCodec.CELLS + BeaconV2.CELLS -> -1
                cell < BeaconCodec.CELLS -> if (v1cells[cell]) 7 else 0
                else -> v2[cell - BeaconCodec.CELLS]
            }
            // Pixels alternate a little around the target, as a dithered or 16-bit surface would leave them.
            val jitter = if ((x + y) % 2 == 0) -6 else 6
            fun ch(bit: Int) = if (v < 0) 128 else (if (v and bit != 0) on else off) + jitter
            val r = ch(4).coerceIn(0, 255)
            val g = ch(2).coerceIn(0, 255)
            val b = ch(1).coerceIn(0, 255)
            out[y * width + x] = 0xFF000000.toInt() or ((if (bgra) b else r) shl 16) or (g shl 8) or (if (bgra) r else b)
        }

        return out
    }

    @Test fun readerReadsBothStripsInEveryByteOrder() {
        val case = cases.first { it.seq == 42 }
        for (bgra in listOf(false, true)) {
            val px = pixels(0b101, case.chunks[0], bgra = bgra, on = 248, off = 8)
            val row = 40 - BeaconCodec.CELL_PX + 1
            assertEquals("v1 unchanged next to v2", 0b101, StripReader.sample(px, 400, row))
            val cells = IntArray(BeaconV2.CELLS)
            assertTrue("bgra=$bgra", StripReader.cells(px, 400, row, cells))
            val got = BeaconV2.decode(cells) ?: BeaconV2.decode(cells, swapped = true)
            assertNotNull("bgra=$bgra", got)
            assertArrayEquals(case.payload.copyOf(BeaconV2.CHUNK), got!!.payload)
        }
    }

    @Test fun readerNeedsTheWholeStrip() {
        val cells = cases[0].chunks[0]
        val into = IntArray(BeaconV2.CELLS)
        assertFalse("a picture narrower than the strip", StripReader.cells(pixels(0, cells, width = 300), 300, 37, into))
        assertNull("an old addon: v1 only", BeaconV2.decode(pixels(1, IntArray(BeaconV2.CELLS)).let { px ->
            val read = IntArray(BeaconV2.CELLS)
            StripReader.cells(px, 400, 37, read)
            read
        }))
    }

    @Test fun stripStepDeliversEachMessageOnceThenGoesStale() {
        val (idle, movie) = cases.first { it.seq == 0 } to cases.first { it.seq == 1 }
        fun feed(cells: IntArray, now: Long): Boolean {
            val changed = StripReader.readInto(pixels(0, cells), 400, 37)
            return StripReader.stripStep(changed, now)
        }

        assertTrue(feed(idle.chunks[0], 0))
        assertFalse("same frame again", feed(idle.chunks[0], 16))
        assertTrue(feed(movie.chunks[0], 32))
        val torn = movie.chunks[0].copyOf().also { it[20] = 7 - it[20] }
        assertFalse("a torn frame is dropped", feed(torn, 48))
        assertFalse("the last valid frame was at 32", StripReader.expireUi(32 + 1499))
        assertTrue(StripReader.expireUi(32 + 1500))
        assertFalse("expires once", StripReader.expireUi(32 + 1600))
        assertTrue("the same message is delivered again after it went stale", feed(movie.chunks[0], 2000))
    }
}
