package com.cleantube.app.data

class SponsorBlockTracker {
    private var segments: List<SponsorSegmentModel> = emptyList()
    private val skippedIndices = mutableSetOf<Int>()

    fun setSegments(newSegments: List<SponsorSegmentModel>) {
        segments = newSegments.sortedBy { it.startMs }
        skippedIndices.clear()
    }

    fun clear() {
        segments = emptyList()
        skippedIndices.clear()
    }

    /**
     * Returns the target endMs to seek to if [positionMs] is inside an unskipped segment,
     * or null if no skip is needed.
     */
    fun checkSkip(positionMs: Long): SponsorSegmentModel? {
        for (i in segments.indices) {
            if (i in skippedIndices) continue
            val seg = segments[i]
            if (positionMs in seg.startMs until (seg.endMs - 300L)) {
                skippedIndices.add(i)
                return seg
            }
        }
        return null
    }
}
