package com.cleantube.app.data

data class VideoItem(
    val id: String,
    val title: String,
    val channelName: String,
    val channelId: String = "",
    val thumbnailUrl: String = "",
    val durationText: String = "",
    val durationSec: Int = 0,
    val viewsText: String = "",
    val dateText: String = "",
    val isLive: Boolean = false,
    val isShorts: Boolean = false,
    val channelAvatarUrl: String = ""
)

data class ChannelItem(
    val id: String,
    val name: String,
    val avatarUrl: String = ""
)

data class StreamOption(
    val label: String,
    val height: Int,
    val videoUrl: String?,
    val audioUrl: String?,
    val isAudioOnly: Boolean,
    val mimeType: String = ""
)

data class SponsorSegmentModel(
    val startMs: Long,
    val endMs: Long,
    val category: String
)

data class VideoPlaybackData(
    val video: VideoItem,
    val description: String,
    val isSubscribed: Boolean,
    val isLiked: Boolean,
    val relatedVideos: List<VideoItem>,
    val hlsUrl: String?,
    val streamOptions: List<StreamOption>,
    val sponsorSegments: List<SponsorSegmentModel>,
    val userAgent: String? = null,
    val subscriberCount: String = ""
)

data class HomeFeedResult(
    val categories: List<String>,
    val videosByCategory: Map<String, List<VideoItem>>,
    val allVideos: List<VideoItem>
)

sealed class TvAuthEvent {
    data class CodeReady(val userCode: String, val verificationUrl: String = "https://www.youtube.com/activate") : TvAuthEvent()
    data object Success : TvAuthEvent()
    data class Error(val message: String) : TvAuthEvent()
}
