package com.cleantube.app.data

import android.util.Log
import com.cleantube.app.BuildConfig
import com.liskovsoft.mediaserviceinterfaces.ServiceManager
import com.liskovsoft.mediaserviceinterfaces.data.MediaFormat
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager
import io.reactivex.disposables.Disposable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

class YouTubeRepository(private val settings: SettingsStore) {
    private val service: ServiceManager by lazy { YouTubeServiceManager.instance() }

    private val continuableHomeGroups = ArrayDeque<MediaGroup>()
    private val rawItemsCache = ConcurrentHashMap<String, MediaItem>()
    private val rawChannelsCache = ConcurrentHashMap<String, MediaItem>()
    private val channelAvatarCache = ConcurrentHashMap<String, String>(settings.getAllChannelAvatars())

    private fun normalizeUrl(url: String?): String {
        val raw = url?.trim().orEmpty()
        return if (raw.startsWith("//")) "https:$raw" else raw
    }

    private fun cacheChannelAvatar(channelId: String?, channelName: String?, url: String?) {
        val cleanUrl = normalizeUrl(url)
        if (cleanUrl.isBlank()) return
        if (!channelId.isNullOrBlank()) {
            channelAvatarCache[channelId] = cleanUrl
            settings.saveChannelAvatar(channelId, cleanUrl)
        }
        if (!channelName.isNullOrBlank()) {
            val key = channelName.trim().lowercase()
            channelAvatarCache[key] = cleanUrl
            settings.saveChannelAvatar(key, cleanUrl)
        }
    }

    fun lookupChannelAvatar(channelId: String?, channelName: String?): String {
        if (!channelId.isNullOrBlank()) {
            channelAvatarCache[channelId]?.let { if (it.isNotBlank()) return it }
        }
        if (!channelName.isNullOrBlank()) {
            channelAvatarCache[channelName.trim().lowercase()]?.let { if (it.isNotBlank()) return it }
        }
        return ""
    }

    fun isSignedIn(): Boolean = runCatching { service.signInService.isSigned }.getOrDefault(false)

    fun getAccountName(): String? = runCatching {
        service.signInService.selectedAccount?.name
    }.getOrNull()

    fun getAccountAvatarUrl(): String? = runCatching {
        normalizeUrl(service.signInService.selectedAccount?.avatarImageUrl).ifBlank { null }
    }.getOrNull()

    fun observeAccountChanges(onChanged: (Boolean, String?, String?) -> Unit) {
        runCatching {
            service.signInService.addOnAccountChange { account ->
                onChanged(account != null, account?.name, normalizeUrl(account?.avatarImageUrl).ifBlank { null })
            }
        }
    }

    fun signOut() {
        runCatching {
            val allAccounts = service.signInService.accounts?.toList().orEmpty()
            allAccounts.forEach { acc ->
                service.signInService.removeAccount(acc)
            }
        }
    }

    fun observeTvSignIn(): Flow<TvAuthEvent> = callbackFlow {
        var disp: Disposable? = null
        try {
            disp = service.signInService.signInObserve().subscribe(
                { code ->
                    if (!code.isNullOrBlank()) {
                        trySend(TvAuthEvent.CodeReady(code.trim()))
                    }
                },
                { _ ->
                    trySend(TvAuthEvent.Error("Не удалось получить код активации. Проверьте сеть и попробуйте снова."))
                    close()
                },
                {
                    trySend(TvAuthEvent.Success)
                    close()
                }
            )
        } catch (t: Throwable) {
            trySend(TvAuthEvent.Error(t.message ?: "Не удалось запросить код"))
            close()
        }
        awaitClose { disp?.dispose() }
    }

    suspend fun getHomeFeed(hideShorts: Boolean): HomeFeedResult = withContext(Dispatchers.IO) {
        var lastError: Throwable? = null
        val groups = try {
            service.contentService.home.orEmpty()
        } catch (t: Throwable) {
            if (BuildConfig.DEBUG) Log.e("CleanTubeRepo", "getHomeFeed home failed", t)
            lastError = t
            emptyList()
        }
        val categories = mutableListOf("Все")
        val byCat = linkedMapOf<String, MutableList<VideoItem>>()
        val catSeen = HashMap<String, HashSet<String>>()
        val all = mutableListOf<VideoItem>()
        val seenIds = HashSet<String>()

        fun addItems(catName: String, items: List<MediaItem>?) {
            val catSet = catSeen.getOrPut(catName) { HashSet() }
            items?.forEach { m ->
                val item = mapMediaItem(m) ?: return@forEach
                if (hideShorts && item.isShorts) return@forEach
                if (catSet.add(item.id)) {
                    byCat.getOrPut(catName) { mutableListOf() }.add(item)
                }
                if (seenIds.add(item.id)) {
                    all.add(item)
                }
            }
        }

        synchronized(continuableHomeGroups) {
            continuableHomeGroups.clear()
        }
        groups.forEach { g ->
            val title = g.title?.trim().orEmpty().ifEmpty { "Рекомендации" }
            if (title.contains("Shorts", ignoreCase = true) && hideShorts) return@forEach
            if (!categories.contains(title)) categories.add(title)
            addItems(title, g.mediaItems)
            if (!g.mediaItems.isNullOrEmpty()) {
                synchronized(continuableHomeGroups) {
                    continuableHomeGroups.addLast(g)
                }
            }
        }

        if (all.isEmpty()) {
            val rec = try {
                service.contentService.recommended
            } catch (t: Throwable) {
                if (BuildConfig.DEBUG) Log.e("CleanTubeRepo", "getHomeFeed recommended failed", t)
                lastError = t
                null
            }
            addItems("Рекомендации", rec?.mediaItems)
            if (all.isNotEmpty() && !categories.contains("Рекомендации")) {
                categories.add("Рекомендации")
            }
        }

        if (all.isEmpty()) {
            val trending = try {
                service.contentService.trendingObserve.blockingFirst(emptyList())
            } catch (t: Throwable) {
                if (BuildConfig.DEBUG) Log.e("CleanTubeRepo", "getHomeFeed trending failed", t)
                lastError = t
                emptyList()
            }
            trending.forEach { g ->
                val title = g.title?.trim().orEmpty().ifEmpty { "В тренде" }
                if (!categories.contains(title)) categories.add(title)
                addItems(title, g.mediaItems)
            }
        }

        if (all.isEmpty()) {
            val searchFallback = try {
                service.contentService.getSearch("documentary 4k").orEmpty()
            } catch (t: Throwable) {
                if (BuildConfig.DEBUG) Log.e("CleanTubeRepo", "getHomeFeed search fallback failed", t)
                lastError = t
                emptyList()
            }
            searchFallback.forEach { g ->
                addItems("Рекомендации", g.mediaItems)
            }
            if (all.isNotEmpty() && !categories.contains("Рекомендации")) {
                categories.add("Рекомендации")
            }
        }

        if (all.isEmpty() && lastError != null) {
            throw lastError
        }

        HomeFeedResult(
            categories = categories.take(8),
            videosByCategory = byCat,
            allVideos = all
        )
    }

    suspend fun loadMoreHome(hideShorts: Boolean): List<VideoItem> = withContext(Dispatchers.IO) {
        while (true) {
            val group = synchronized(continuableHomeGroups) {
                if (continuableHomeGroups.isEmpty()) null else continuableHomeGroups.removeFirst()
            } ?: return@withContext emptyList()

            val next = runCatching { service.contentService.continueGroup(group) }.getOrNull()
            if (next != null) {
                val items = mapGroupItems(next, hideShorts)
                if (!next.mediaItems.isNullOrEmpty()) {
                    synchronized(continuableHomeGroups) {
                        continuableHomeGroups.addFirst(next)
                    }
                }
                if (items.isNotEmpty()) {
                    if (BuildConfig.DEBUG) {
                        Log.d("CleanTubeRepo", "loadMoreHome: loaded=${items.size} queue=${continuableHomeGroups.size}")
                    }
                    return@withContext items
                }
            }
        }
        @Suppress("UNREACHABLE_CODE")
        emptyList()
    }

    fun clearLocalHistory() {
        settings.clearHistoryAndSearches()
    }

    suspend fun getSubscriptions(hideShorts: Boolean): List<VideoItem> = withContext(Dispatchers.IO) {
        if (!isSignedIn()) return@withContext emptyList()
        val group = runCatching { service.contentService.subscriptions }.getOrNull()
        mapGroupItems(group, hideShorts).distinctBy { it.id }
    }

    suspend fun getSubscribedChannels(): List<ChannelItem> = withContext(Dispatchers.IO) {
        if (!isSignedIn()) return@withContext emptyList()
        val group = runCatching { service.contentService.subscribedChannels }.getOrNull()
        group?.mediaItems?.mapIndexedNotNull { idx, m ->
            val name = m.title?.trim().orEmpty()
            val id = m.channelId?.trim().orEmpty().ifEmpty { "ch_${idx}_${name.hashCode()}" }
            val avatar = normalizeUrl(m.cardImageUrl)
            rawChannelsCache[id] = m
            cacheChannelAvatar(id, name, avatar)
            if (name.isEmpty()) null else ChannelItem(id = id, name = name, avatarUrl = avatar)
        }.orEmpty().distinctBy { it.id }
    }

    suspend fun getChannelVideos(channelId: String, channelName: String, hideShorts: Boolean): List<VideoItem> = withContext(Dispatchers.IO) {
        val fromGroup = rawChannelsCache[channelId]?.let { chItem ->
            runCatching { service.contentService.getGroup(chItem) }.getOrNull()
        }?.let { mapGroupItems(it, hideShorts) }.orEmpty()
        if (fromGroup.isNotEmpty()) return@withContext fromGroup.distinctBy { it.id }

        if (channelName.isNotBlank()) {
            val groups = runCatching { service.contentService.getSearch(channelName) }.getOrNull().orEmpty()
            val items = groups.flatMap { mapGroupItems(it, hideShorts) }
                .filter { it.channelId == channelId || it.channelName.equals(channelName, ignoreCase = true) }
                .distinctBy { it.id }
            if (items.isNotEmpty()) return@withContext items
        }
        emptyList()
    }

    suspend fun fetchChannelAvatarForVideo(videoId: String, channelId: String, channelName: String): String = withContext(Dispatchers.IO) {
        val cached = lookupChannelAvatar(channelId, channelName)
        if (cached.isNotBlank()) return@withContext cached
        val meta = runCatching { service.mediaItemService.getMetadata(videoId) }.getOrNull() ?: return@withContext ""
        val url = normalizeUrl(meta.authorImageUrl)
        if (url.isNotBlank()) {
            cacheChannelAvatar(
                channelId.ifBlank { meta.channelId },
                channelName.ifBlank { meta.author },
                url
            )
        }
        url
    }

    suspend fun search(query: String, hideShorts: Boolean): List<VideoItem> = withContext(Dispatchers.IO) {
        val groups = runCatching { service.contentService.getSearch(query) }.getOrNull().orEmpty()
        val seen = HashSet<String>()
        val result = mutableListOf<VideoItem>()
        groups.forEach { g ->
            mapGroupItems(g, hideShorts).forEach { v ->
                if (seen.add(v.id)) result.add(v)
            }
        }
        result
    }

    suspend fun getHistory(hideShorts: Boolean): List<VideoItem> = withContext(Dispatchers.IO) {
        val remote = if (isSignedIn()) {
            val g = runCatching { service.contentService.history }.getOrNull()
            mapGroupItems(g, hideShorts)
        } else emptyList()

        val local = settings.getLocalHistory().filter { !hideShorts || !it.isShorts }
        val seen = HashSet<String>()
        (local + remote).filter { seen.add(it.id) }
    }

    suspend fun loadVideoPlayback(videoId: String, loadSponsorBlock: Boolean): VideoPlaybackData = withContext(Dispatchers.IO) {
        coroutineScope {
            val fmtDeferred = async {
                service.mediaItemService.getFormatInfo(videoId)
                    ?: throw IllegalStateException("Не удалось получить потоки видео")
            }
            val metaDeferred = async {
                runCatching { service.mediaItemService.getMetadata(videoId) }.getOrNull()
            }
            val sbDeferred = async {
                if (loadSponsorBlock) {
                    runCatching {
                        service.mediaItemService.getSponsorSegments(videoId)
                            ?.map { seg ->
                                SponsorSegmentModel(
                                    startMs = seg.startMs,
                                    endMs = seg.endMs,
                                    category = seg.category ?: "sponsor"
                                )
                            }.orEmpty()
                    }.getOrDefault(emptyList())
                } else emptyList()
            }

            var formatInfo = fmtDeferred.await()
            val metadata = metaDeferred.await()
            val sponsorSegments = sbDeferred.await()

            fun hasDirectAdaptiveHd(info: MediaItemFormatInfo?): Boolean {
                if (info == null || info.isUnplayable) return false
                val formats = info.adaptiveFormats.orEmpty()
                val hasHdVideo = formats.any { !it.url.isNullOrBlank() && it.height >= 720 }
                val hasAudio = formats.any { !it.url.isNullOrBlank() && it.mimeType?.startsWith("audio/", true) == true }
                return hasHdVideo && hasAudio
            }

            if (!formatInfo.isLive && !hasDirectAdaptiveHd(formatInfo)) {
                for (attempt in 1..5) {
                    runCatching {
                        service.invalidateFormatCache()
                        service.switchNextClientNow()
                    }
                    val candidate = runCatching { service.mediaItemService.getFormatInfo(videoId) }.getOrNull()
                    if (hasDirectAdaptiveHd(candidate)) {
                        formatInfo = candidate!!
                        break
                    }
                }
            }

        val rawFormats = mutableListOf<RawFormat>()
        fun collect(list: List<MediaFormat>?, isProgressive: Boolean) {
            list?.forEach { f ->
                val url = f.url ?: return@forEach
                val mime = f.mimeType ?: ""
                val isAudioOnly = mime.startsWith("audio/", ignoreCase = true)
                val isVideo = mime.startsWith("video/", ignoreCase = true) || f.height > 0
                rawFormats.add(
                    RawFormat(
                        url = url,
                        mimeType = mime,
                        height = f.height,
                        fps = f.fps?.toIntOrNull() ?: 30,
                        bitrate = f.bitrate?.toIntOrNull() ?: 0,
                        hasVideo = if (isProgressive) !isAudioOnly else isVideo,
                        hasAudio = if (isProgressive) true else isAudioOnly
                    )
                )
            }
        }
        collect(formatInfo.adaptiveFormats, isProgressive = false)
        collect(formatInfo.urlFormats, isProgressive = true)

        val streamOptions = StreamSelector.selectStreamOptions(rawFormats)
        val userAgent = runCatching { formatInfo.clientInfo?.userAgent }.getOrNull()
        if (BuildConfig.DEBUG) {
            Log.d(
                "CleanTubeRepo",
                "loadVideoPlayback($videoId): client=${formatInfo.clientInfo?.clientName} unplayable=${formatInfo.isUnplayable} reason=${formatInfo.playabilityReason} adaptive=${formatInfo.adaptiveFormats?.size} url=${formatInfo.urlFormats?.size} hls=${!formatInfo.hlsManifestUrl.isNullOrBlank()} labels=${streamOptions.map { it.label }}"
            )
        }
        if (streamOptions.isEmpty() && formatInfo.hlsManifestUrl.isNullOrBlank()) {
            val reason = formatInfo.playabilityReason.orEmpty()
            val msg = if (reason.contains("LOGIN_REQUIRED", ignoreCase = true)) {
                "YouTube требует вход в аккаунт (LOGIN_REQUIRED — часто на VPN IP). Войдите по TV-коду."
            } else {
                reason.ifBlank { "Потоки видео недоступны" }
            }
            throw IllegalStateException(msg)
        }

        val related = metadata?.suggestions
            ?.flatMap { it.mediaItems.orEmpty() }
            ?.mapNotNull { mapMediaItem(it) }
            ?.filter { !settings.hideShorts || !it.isShorts }
            ?.distinctBy { it.id }
            ?.take(12)
            .orEmpty()

        val lengthSec = formatInfo.lengthSeconds?.toIntOrNull() ?: 0
        val rawAuthor = formatInfo.author ?: metadata?.author ?: ""
        val cleanChannel = rawAuthor.substringBefore("•").trim()
        val rawDate = metadata?.publishedDate?.toString() ?: ""
        val cleanDate = rawDate.removePrefix("Дата публикации:").trim()
        val authorAvatar = normalizeUrl(metadata?.authorImageUrl)
        val cid = formatInfo.channelId ?: metadata?.channelId ?: ""
        cacheChannelAvatar(cid, cleanChannel, authorAvatar)
        val videoItem = VideoItem(
            id = videoId,
            title = formatInfo.title ?: metadata?.title ?: "Видео",
            channelName = cleanChannel,
            channelId = cid,
            thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
            durationText = formatDuration(lengthSec),
            durationSec = lengthSec,
            viewsText = formatInfo.viewCount ?: metadata?.viewCount ?: "",
            dateText = cleanDate,
            isLive = formatInfo.isLive,
            isShorts = false,
            channelAvatarUrl = authorAvatar.ifBlank { lookupChannelAvatar(cid, cleanChannel) }
        )

        settings.addToLocalHistory(videoItem)

        VideoPlaybackData(
            video = videoItem,
            description = formatInfo.description ?: metadata?.description ?: "",
            isSubscribed = metadata?.isSubscribed ?: false,
            isLiked = metadata?.likeStatus == MediaItemMetadata.LIKE_STATUS_LIKE,
            relatedVideos = related,
            hlsUrl = formatInfo.hlsManifestUrl,
            streamOptions = streamOptions,
            sponsorSegments = sponsorSegments,
            userAgent = userAgent,
            subscriberCount = metadata?.subscriberCount.orEmpty()
        )
        }
    }

    suspend fun setLike(videoId: String, like: Boolean): Boolean = withContext(Dispatchers.IO) {
        if (!isSignedIn()) return@withContext false
        val item = rawItemsCache[videoId] ?: return@withContext false
        runCatching {
            if (like) service.mediaItemService.setLike(item)
            else service.mediaItemService.removeLike(item)
            true
        }.getOrDefault(false)
    }

    suspend fun setSubscribed(channelId: String, subscribe: Boolean) = withContext(Dispatchers.IO) {
        if (channelId.isBlank() || !isSignedIn()) return@withContext
        runCatching {
            if (subscribe) service.mediaItemService.subscribe(channelId)
            else service.mediaItemService.unsubscribe(channelId)
        }
    }

    private fun mapGroupItems(group: MediaGroup?, hideShorts: Boolean): List<VideoItem> {
        return group?.mediaItems?.mapNotNull { mapMediaItem(it) }
            ?.filter { !hideShorts || !it.isShorts }
            .orEmpty()
    }

    private fun mapMediaItem(m: MediaItem): VideoItem? {
        val vid = m.videoId?.trim().orEmpty()
        if (vid.isEmpty()) return null
        rawItemsCache[vid] = m
        val title = m.title?.trim().orEmpty().ifEmpty { return null }
        val durationSec = (m.durationMs / 1000L).toInt()
        val isShorts = m.isShorts || StreamSelector.isShorts(title, durationSec, null)
        val rawThumb = m.cardImageUrl ?: m.backgroundImageUrl
        val thumb = when {
            rawThumb.isNullOrBlank() -> "https://i.ytimg.com/vi/$vid/hqdefault.jpg"
            rawThumb.startsWith("//") -> "https:$rawThumb"
            else -> rawThumb
        }
        val rawSecond = m.secondTitle?.toString()?.trim().orEmpty()
        val normalizedSecond = rawSecond
            .replace('\u00A0', ' ')
            .replace(Regex("\\s*[•·]\\s*|\\s{2,}"), " · ")
            .trim()
        val rawAuthor = m.author?.trim().orEmpty()
        var cleanChannel = rawAuthor.substringBefore("•").substringBefore("·").trim()
        var viewsText = normalizedSecond
        if (cleanChannel.isNotBlank() && viewsText.startsWith(cleanChannel, ignoreCase = true)) {
            viewsText = viewsText.substring(cleanChannel.length).trimStart(' ', '·', '•', '-', '|')
        } else if (cleanChannel.isBlank() && viewsText.isNotBlank()) {
            val parts = viewsText.split(" · ", limit = 2)
            cleanChannel = parts.firstOrNull()?.trim().orEmpty()
            viewsText = if (parts.size > 1) parts[1].trim() else ""
        }
        var dateText = m.productionDate ?: ""
        if (dateText.isNotBlank() && viewsText.contains(dateText, ignoreCase = true)) {
            dateText = ""
        }
        val cid = m.channelId?.trim().orEmpty()
        return VideoItem(
            id = vid,
            title = title,
            channelName = cleanChannel,
            channelId = cid,
            thumbnailUrl = thumb,
            durationText = if (m.isLive) "LIVE" else formatDuration(durationSec),
            durationSec = durationSec,
            viewsText = viewsText,
            dateText = dateText,
            isLive = m.isLive,
            isShorts = isShorts,
            channelAvatarUrl = lookupChannelAvatar(cid, cleanChannel)
        )
    }

    private fun formatDuration(sec: Int): String {
        if (sec <= 0) return ""
        val h = sec / 3600
        val m = (sec % 3600) / 60
        val s = sec % 60
        return if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%d:%02d", m, s)
    }
}
