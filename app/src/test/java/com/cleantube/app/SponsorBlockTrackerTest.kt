package com.cleantube.app

import com.cleantube.app.data.SponsorBlockTracker
import com.cleantube.app.data.SponsorSegmentModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SponsorBlockTrackerTest {
    @Test
    fun `skips sponsor segment once and allows manual seek back`() {
        val tracker = SponsorBlockTracker()
        tracker.setSegments(
            listOf(
                SponsorSegmentModel(startMs = 10_000L, endMs = 25_000L, category = "sponsor"),
                SponsorSegmentModel(startMs = 50_000L, endMs = 60_000L, category = "intro")
            )
        )

        assertNull(tracker.checkSkip(5_000L))

        val firstSkip = tracker.checkSkip(12_000L)
        assertEquals(25_000L, firstSkip?.endMs)
        assertEquals("sponsor", firstSkip?.category)

        // Seeking back into the same segment should not re-trigger
        assertNull(tracker.checkSkip(15_000L))

        val secondSkip = tracker.checkSkip(52_000L)
        assertEquals(60_000L, secondSkip?.endMs)
        assertEquals("intro", secondSkip?.category)
    }
}
