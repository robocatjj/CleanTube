package com.cleantube.app.data

data class RawFormat(
    val url: String,
    val mimeType: String,
    val height: Int,
    val fps: Int,
    val bitrate: Int,
    val hasVideo: Boolean,
    val hasAudio: Boolean
)

private data class QualityTier(val targetHeight: Int, val minHeight: Int, val maxHeight: Int)

object StreamSelector {
    private val qualityTiers = listOf(
        QualityTier(2160, 1800, 2200),
        QualityTier(1440, 1200, 1799),
        QualityTier(1080, 900, 1199),
        QualityTier(720, 600, 899),
        QualityTier(480, 420, 599),
        QualityTier(360, 280, 419)
    )

    fun isShorts(title: String, durationSec: Int, url: String? = null): Boolean {
        if (url != null && url.contains("/shorts/", ignoreCase = true)) return true
        if (title.contains("#shorts", ignoreCase = true)) return true
        return durationSec in 1..60
    }

    fun codecRank(mimeType: String): Int = when {
        mimeType.contains("avc1", ignoreCase = true) -> 3
        mimeType.contains("vp9", ignoreCase = true) || mimeType.contains("vp09", ignoreCase = true) -> 2
        mimeType.contains("av01", ignoreCase = true) -> 1
        else -> 0
    }

    fun selectStreamOptions(formats: List<RawFormat>): List<StreamOption> {
        val valid = formats.filter { it.url.isNotBlank() }
        val audioOnly = valid
            .filter { it.hasAudio && !it.hasVideo }
            .sortedWith(compareByDescending<RawFormat> { it.mimeType.contains("mp4a", ignoreCase = true) }
                .thenByDescending { it.bitrate })
            .firstOrNull()

        val adaptiveVideos = valid.filter { it.hasVideo && !it.hasAudio && it.height > 0 }
        val progressiveVideos = valid.filter { it.hasVideo && it.hasAudio && it.height > 0 }

        val options = mutableListOf<StreamOption>()
        val usedUrls = HashSet<String>()

        for (tier in qualityTiers) {
            val targetH = tier.targetHeight
            val tierCandidates = adaptiveVideos.filter { it.height in tier.minHeight..tier.maxHeight && it.url !in usedUrls }
            val nonAv1 = tierCandidates.filter { codecRank(it.mimeType) != 1 }
            val pool = nonAv1.ifEmpty { tierCandidates }
            val adaptiveMatch = pool
                .sortedWith(
                    compareByDescending<RawFormat> { it.height }
                        .thenByDescending { codecRank(it.mimeType) }
                        .thenByDescending { it.fps }
                        .thenByDescending { it.bitrate }
                )
                .firstOrNull()

            if (adaptiveMatch != null && audioOnly != null) {
                usedUrls.add(adaptiveMatch.url)
                val baseLabel = if (targetH == 2160) "4K" else "${targetH}p"
                val label = if (adaptiveMatch.fps >= 50) "${baseLabel}${adaptiveMatch.fps}" else baseLabel
                options.add(
                    StreamOption(
                        label = label,
                        height = adaptiveMatch.height,
                        videoUrl = adaptiveMatch.url,
                        audioUrl = audioOnly.url,
                        isAudioOnly = false,
                        mimeType = adaptiveMatch.mimeType
                    )
                )
                continue
            }

            val progMatch = progressiveVideos
                .filter { it.height in tier.minHeight..tier.maxHeight && it.url !in usedUrls }
                .maxByOrNull { it.bitrate }

            if (progMatch != null) {
                usedUrls.add(progMatch.url)
                options.add(
                    StreamOption(
                        label = "${targetH}p",
                        height = progMatch.height,
                        videoUrl = progMatch.url,
                        audioUrl = null,
                        isAudioOnly = false,
                        mimeType = progMatch.mimeType
                    )
                )
            }
        }

        // Fallback if no standard tier matched
        if (options.isEmpty()) {
            val bestProg = progressiveVideos.maxByOrNull { it.height }
            if (bestProg != null) {
                options.add(
                    StreamOption(
                        label = "${bestProg.height}p",
                        height = bestProg.height,
                        videoUrl = bestProg.url,
                        audioUrl = null,
                        isAudioOnly = false,
                        mimeType = bestProg.mimeType
                    )
                )
            } else {
                val nonAv1Fallback = adaptiveVideos.filter { codecRank(it.mimeType) != 1 }
                val bestAdaptive = (nonAv1Fallback.ifEmpty { adaptiveVideos })
                    .sortedWith(
                        compareByDescending<RawFormat> { it.height }
                            .thenByDescending { codecRank(it.mimeType) }
                            .thenByDescending { it.bitrate }
                    )
                    .firstOrNull()
                if (bestAdaptive != null && audioOnly != null) {
                    options.add(
                        StreamOption(
                            label = "${bestAdaptive.height}p",
                            height = bestAdaptive.height,
                            videoUrl = bestAdaptive.url,
                            audioUrl = audioOnly.url,
                            isAudioOnly = false,
                            mimeType = bestAdaptive.mimeType
                        )
                    )
                }
            }
        }

        if (audioOnly != null) {
            options.add(
                StreamOption(
                    label = "Только аудио",
                    height = 0,
                    videoUrl = null,
                    audioUrl = audioOnly.url,
                    isAudioOnly = true,
                    mimeType = audioOnly.mimeType
                )
            )
        }

        return options
    }

    fun pickPreferredOption(options: List<StreamOption>, preferredLabel: String): StreamOption? {
        if (options.isEmpty()) return null
        return options.firstOrNull { it.label.startsWith(preferredLabel.removeSuffix("60")) }
            ?: options.firstOrNull { !it.isAudioOnly }
            ?: options.first()
    }
}
