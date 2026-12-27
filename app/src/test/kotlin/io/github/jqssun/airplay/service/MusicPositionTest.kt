package io.github.jqssun.airplay.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MusicPositionTest {
    private fun packed(heard: Long, sender: Long) = (heard shl 32) or (sender and 0xFFFFFFFFL)

    @Test fun placesBothEndsInTheTrack() {
        val start = 1_000_000L
        assertEquals(MusicPosition(61_500, 60_000),
            musicPosition(packed(start + 44_100L * 615 / 10, start + 44_100L * 60), start, 242_000))
    }

    @Test fun survivesTheSampleTimeWrappingAround() {
        val start = 0xFFFFFFFFL - 44_099
        assertEquals(MusicPosition(3_000, 2_000), musicPosition(packed(88_200, 44_100), start, 242_000))
    }

    @Test fun staysInsideTheTrack() {
        assertEquals(MusicPosition(242_000, 241_000), musicPosition(packed(44_100L * 243, 44_100L * 241), 0, 242_000))
    }

    @Test fun ignoresTimesFromAnotherTimeline() {
        assertNull(musicPosition(-1, 0, 242_000))
        assertNull(musicPosition(packed(44_100, 44_100), -1, 242_000))
        assertNull(musicPosition(packed(44_100L * 900, 44_100L * 900), 0, 242_000))
        assertNull(musicPosition(packed(44_100, 44_100), 0, 0))
    }
}
