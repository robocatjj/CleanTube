package com.cleantube.app.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cleantube.app.BuildConfig
import com.cleantube.app.data.*
import com.cleantube.app.player.PlayerController
import com.cleantube.app.ui.theme.AppThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppScreen {
    HOME, SUBS, WATCH, SEARCH, AUTH, LIBRARY, CHANNEL
}

data class CleanTubeUiState(
    val screen: AppScreen = AppScreen.HOME,
    val prevScreen: AppScreen = AppScreen.HOME,
    val isLoadingHome: Boolean = false,
    val homeError: String? = null,
    val categories: List<String> = listOf("Все"),
    val selectedCategory: String = "Все",
    val videosByCategory: Map<String, List<VideoItem>> = emptyMap(),
    val allHomeVideos: List<VideoItem> = emptyList(),

    val isLoadingSubs: Boolean = false,
    val subscribedChannels: List<ChannelItem> = emptyList(),
    val selectedChannelId: String = "ALL",
    val subscriptionVideos: List<VideoItem> = emptyList(),
    val isLoadingChannelVideos: Boolean = false,
    val channelVideos: List<VideoItem> = emptyList(),

    val viewingChannel: ChannelItem? = null,
    val viewingChannelVideos: List<VideoItem> = emptyList(),
    val isLoadingViewingChannel: Boolean = false,

    val searchQuery: String = "",
    val isSearching: Boolean = false,
    val searchResults: List<VideoItem> = emptyList(),
    val recentSearches: List<String> = emptyList(),

    val historyVideos: List<VideoItem> = emptyList(),

    val currentVideo: VideoItem? = null,
    val playbackData: VideoPlaybackData? = null,
    val isLoadingVideo: Boolean = false,
    val videoError: String? = null,
    val selectedStream: StreamOption? = null,
    val selectedSpeed: Float = 1.0f,
    val isLiked: Boolean = false,
    val isSubscribed: Boolean = false,
    val isFullscreen: Boolean = false,

    val isSignedIn: Boolean = false,
    val accountName: String? = null,
    val accountAvatarUrl: String? = null,
    val tvCode: String? = null,
    val tvAuthLoading: Boolean = false,
    val tvAuthError: String? = null,

    val bgAudioEnabled: Boolean = true,
    val pipEnabled: Boolean = true,
    val hideShorts: Boolean = true,
    val sponsorBlockEnabled: Boolean = true,
    val defaultQuality: String = "1080p",
    val themeMode: AppThemeMode = AppThemeMode.CREAM,
    val sleepTimerMinutes: Int? = null,
    val isLoadingMoreHome: Boolean = false,

    val availableUpdate: AppUpdateInfo? = null,
    val showUpdateDialog: Boolean = false,
    val isCheckingUpdate: Boolean = false,
    val updateDownloadProgress: Float? = null,

    val toastMessage: String? = null
)

class CleanTubeViewModel(application: Application) : AndroidViewModel(application) {
    val settings = SettingsStore(application)
    val repo = YouTubeRepository(settings)
    val playerController = PlayerController(application)

    private val _uiState = MutableStateFlow(
        CleanTubeUiState(
            isSignedIn = repo.isSignedIn(),
            accountName = repo.getAccountName(),
            accountAvatarUrl = repo.getAccountAvatarUrl(),
            recentSearches = settings.getRecentSearches(),
            bgAudioEnabled = settings.bgAudioEnabled,
            pipEnabled = settings.pipEnabled,
            hideShorts = settings.hideShorts,
            sponsorBlockEnabled = settings.sponsorBlockEnabled,
            defaultQuality = settings.defaultQuality,
            themeMode = AppThemeMode.fromKey(settings.themeMode)
        )
    )
    val uiState = _uiState.asStateFlow()

    private var authJob: Job? = null
    private var videoJob: Job? = null
    private var sleepTimerJob: Job? = null

    init {
        playerController.connect()
        repo.observeAccountChanges { signed, name, avatarUrl ->
            _uiState.update { it.copy(isSignedIn = signed, accountName = name, accountAvatarUrl = avatarUrl) }
            if (signed) prewarmSubscribedAvatars()
        }
        loadHome()
        refreshHistory()
        if (repo.isSignedIn()) prewarmSubscribedAvatars()
        checkForUpdates(manual = false)
        viewModelScope.launch {
            playerController.sponsorSkippedEvent.collect { msg ->
                showToast(msg)
            }
        }
        viewModelScope.launch {
            playerController.playerError.collect { err ->
                if (err != null) {
                    _uiState.update { it.copy(videoError = err) }
                }
            }
        }
        viewModelScope.launch {
            var lastSavedSec = -1L
            playerController.positionMs.collect { posMs ->
                val vid = _uiState.value.currentVideo?.id
                val sec = posMs / 5000L
                if (vid != null && posMs > 5_000L && sec != lastSavedSec) {
                    lastSavedSec = sec
                    settings.savePlaybackPosition(vid, posMs)
                }
            }
        }
    }

    private fun prewarmSubscribedAvatars() {
        viewModelScope.launch {
            val channels = runCatching { repo.getSubscribedChannels() }.getOrDefault(emptyList())
            if (channels.isNotEmpty()) {
                _uiState.update { s ->
                    s.copy(
                        allHomeVideos = s.allHomeVideos.map { v ->
                            if (v.channelAvatarUrl.isBlank()) {
                                v.copy(channelAvatarUrl = repo.lookupChannelAvatar(v.channelId, v.channelName))
                            } else v
                        }
                    )
                }
            }
        }
    }

    private fun syncAuthState() {
        _uiState.update {
            it.copy(
                isSignedIn = repo.isSignedIn(),
                accountName = repo.getAccountName(),
                accountAvatarUrl = repo.getAccountAvatarUrl()
            )
        }
    }

    fun showToast(msg: String) {
        _uiState.update { it.copy(toastMessage = msg) }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun navigateTo(screen: AppScreen) {
        syncAuthState()
        _uiState.update { s ->
            val prev = if (s.screen != AppScreen.WATCH) s.screen else s.prevScreen
            s.copy(screen = screen, prevScreen = prev, isFullscreen = false)
        }
        when (screen) {
            AppScreen.SUBS -> loadSubscriptions()
            AppScreen.LIBRARY -> refreshHistory()
            AppScreen.AUTH -> if (!_uiState.value.isSignedIn && (_uiState.value.tvCode == null || _uiState.value.tvAuthError != null)) startTvSignIn()
            else -> Unit
        }
    }

    fun collapseToMini() {
        _uiState.update { s ->
            s.copy(screen = s.prevScreen, isFullscreen = false)
        }
    }

    fun expandFromMini() {
        if (_uiState.value.currentVideo != null) {
            _uiState.update { s ->
                val prev = if (s.screen != AppScreen.WATCH) s.screen else s.prevScreen
                s.copy(screen = AppScreen.WATCH, prevScreen = prev)
            }
        }
    }

    fun closeMiniPlayer() {
        playerController.stop()
        _uiState.update { it.copy(currentVideo = null, playbackData = null) }
    }

    fun loadHome() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingHome = true, homeError = null) }
            runCatching { repo.getHomeFeed(_uiState.value.hideShorts) }
                .onSuccess { res ->
                    syncAuthState()
                    _uiState.update {
                        it.copy(
                            isLoadingHome = false,
                            categories = res.categories,
                            videosByCategory = res.videosByCategory,
                            allHomeVideos = res.allVideos
                        )
                    }
                    enrichMissingAvatars(res.allVideos)
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    _uiState.update {
                        it.copy(isLoadingHome = false, homeError = err.message ?: "Не удалось загрузить ленту")
                    }
                }
        }
    }

    fun selectCategory(cat: String) {
        _uiState.update { it.copy(selectedCategory = cat) }
    }

    fun loadSubscriptions() {
        if (!repo.isSignedIn()) {
            _uiState.update { it.copy(isSignedIn = false) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingSubs = true) }
            val channels = runCatching { repo.getSubscribedChannels() }.getOrDefault(emptyList())
            val vids = runCatching { repo.getSubscriptions(_uiState.value.hideShorts) }.getOrDefault(emptyList())
            _uiState.update {
                it.copy(
                    isLoadingSubs = false,
                    subscribedChannels = channels,
                    subscriptionVideos = vids
                )
            }
        }
    }

    fun selectChannel(channelId: String) {
        _uiState.update { it.copy(selectedChannelId = channelId) }
        if (channelId == "ALL") {
            _uiState.update { it.copy(isLoadingChannelVideos = false, channelVideos = emptyList()) }
            return
        }
        val chName = _uiState.value.subscribedChannels.firstOrNull { it.id == channelId }?.name.orEmpty()
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingChannelVideos = true, channelVideos = emptyList()) }
            val vids = runCatching {
                repo.getChannelVideos(channelId, chName, _uiState.value.hideShorts)
            }.getOrDefault(emptyList())
            _uiState.update { it.copy(isLoadingChannelVideos = false, channelVideos = vids) }
        }
    }

    private fun enrichMissingAvatars(videos: List<VideoItem>) {
        val candidates = videos
            .filter { it.channelAvatarUrl.isBlank() && it.id.isNotBlank() }
            .distinctBy { it.channelName.lowercase().ifBlank { it.id } }
            .take(10)
        if (candidates.isEmpty()) return
        viewModelScope.launch {
            for (v in candidates) {
                val url = runCatching {
                    repo.fetchChannelAvatarForVideo(v.id, v.channelId, v.channelName)
                }.getOrDefault("")
                if (url.isNotBlank()) {
                    _uiState.update { s ->
                        s.copy(
                            allHomeVideos = s.allHomeVideos.map { item ->
                                if (item.channelAvatarUrl.isBlank() &&
                                    ((v.channelId.isNotBlank() && item.channelId == v.channelId) ||
                                        (v.channelName.isNotBlank() && item.channelName.equals(v.channelName, ignoreCase = true)))
                                ) {
                                    item.copy(channelAvatarUrl = url)
                                } else item
                            }
                        )
                    }
                }
            }
        }
    }

    fun updateSearchQuery(q: String) {
        _uiState.update { it.copy(searchQuery = q) }
    }

    fun submitSearch(query: String = _uiState.value.searchQuery) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        settings.addRecentSearch(clean)
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    searchQuery = clean,
                    isSearching = true,
                    recentSearches = settings.getRecentSearches()
                )
            }
            val results = runCatching { repo.search(clean, _uiState.value.hideShorts) }.getOrDefault(emptyList())
            _uiState.update { it.copy(isSearching = false, searchResults = results) }
        }
    }

    fun refreshHistory() {
        viewModelScope.launch {
            val hist = runCatching { repo.getHistory(_uiState.value.hideShorts) }.getOrDefault(emptyList())
            _uiState.update { it.copy(historyVideos = hist) }
        }
    }

    fun openVideo(video: VideoItem) {
        videoJob?.cancel()
        _uiState.update { s ->
            val prev = if (s.screen != AppScreen.WATCH) s.screen else s.prevScreen
            s.copy(
                screen = AppScreen.WATCH,
                prevScreen = prev,
                currentVideo = video,
                isLoadingVideo = true,
                videoError = null,
                playbackData = null
            )
        }
        videoJob = viewModelScope.launch {
            runCatching { repo.loadVideoPlayback(video.id, _uiState.value.sponsorBlockEnabled) }
                .onSuccess { data ->
                    val preferred = StreamSelector.pickPreferredOption(data.streamOptions, _uiState.value.defaultQuality)
                    _uiState.update {
                        val avatar = data.video.channelAvatarUrl
                        it.copy(
                            isLoadingVideo = false,
                            currentVideo = data.video,
                            playbackData = data,
                            selectedStream = preferred,
                            isSubscribed = data.isSubscribed,
                            isLiked = data.isLiked,
                            allHomeVideos = if (avatar.isNotBlank()) {
                                it.allHomeVideos.map { v ->
                                    if (v.channelName.equals(data.video.channelName, ignoreCase = true) && v.channelAvatarUrl.isBlank()) {
                                        v.copy(channelAvatarUrl = avatar)
                                    } else v
                                }
                            } else it.allHomeVideos
                        )
                    }
                    val savedPos = settings.getPlaybackPosition(video.id)
                    val resumeMs = if (savedPos > 10_000L && (data.video.durationSec <= 0 || savedPos < data.video.durationSec * 950L)) savedPos else 0L
                    playerController.playStream(
                        video = data.video,
                        option = preferred,
                        hlsUrl = data.hlsUrl,
                        sponsorSegments = data.sponsorSegments,
                        sponsorBlockEnabled = _uiState.value.sponsorBlockEnabled,
                        userAgent = data.userAgent,
                        seekToMs = resumeMs
                    )
                    refreshHistory()
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    _uiState.update {
                        it.copy(isLoadingVideo = false, videoError = err.message ?: "Ошибка загрузки видео")
                    }
                }
        }
    }

    fun selectStreamQuality(option: StreamOption) {
        val data = _uiState.value.playbackData ?: return
        val pos = playerController.positionMs.value
        _uiState.update { it.copy(selectedStream = option) }
        playerController.playStream(
            video = data.video,
            option = option,
            hlsUrl = data.hlsUrl,
            sponsorSegments = data.sponsorSegments,
            sponsorBlockEnabled = _uiState.value.sponsorBlockEnabled,
            userAgent = data.userAgent,
            seekToMs = pos
        )
        showToast("Качество: ${option.label}")
    }

    fun selectSpeed(speed: Float) {
        _uiState.update { it.copy(selectedSpeed = speed) }
        playerController.setSpeed(speed)
        showToast("Скорость: ${speed}x")
    }

    fun toggleLike() {
        val vid = _uiState.value.currentVideo?.id ?: return
        if (!_uiState.value.isSignedIn) {
            showToast("Войдите по TV-коду, чтобы ставить лайки")
            return
        }
        val next = !_uiState.value.isLiked
        _uiState.update { it.copy(isLiked = next) }
        viewModelScope.launch {
            repo.setLike(vid, next)
        }
    }

    fun setSleepTimer(minutes: Int?) {
        sleepTimerJob?.cancel()
        _uiState.update { it.copy(sleepTimerMinutes = minutes) }
        if (minutes != null) {
            showToast("Таймер сна: $minutes мин")
            sleepTimerJob = viewModelScope.launch {
                delay(minutes * 60_000L)
                playerController.pause()
                _uiState.update { it.copy(sleepTimerMinutes = null) }
                showToast("Таймер сна: воспроизведение остановлено")
            }
        } else {
            showToast("Таймер сна выключен")
        }
    }

    fun setDefaultQuality(quality: String) {
        settings.defaultQuality = quality
        _uiState.update { it.copy(defaultQuality = quality) }
        showToast("Качество по умолчанию: $quality")
    }

    fun setThemeMode(mode: AppThemeMode) {
        settings.themeMode = mode.key
        _uiState.update { it.copy(themeMode = mode) }
        showToast("Тема: ${mode.label}")
    }

    fun clearHistory() {
        repo.clearLocalHistory()
        _uiState.update { it.copy(historyVideos = emptyList(), recentSearches = emptyList()) }
        showToast("История очищена")
    }

    fun loadMoreHome() {
        if (_uiState.value.isLoadingMoreHome || _uiState.value.selectedCategory != "Все") return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMoreHome = true) }
            var added = emptyList<VideoItem>()
            for (attempt in 1..2) {
                val more = runCatching { repo.loadMoreHome(_uiState.value.hideShorts) }.getOrDefault(emptyList())
                if (more.isEmpty()) break
                val existing = _uiState.value.allHomeVideos.mapTo(HashSet()) { it.id }
                val unique = more.filter { existing.add(it.id) }
                if (unique.isNotEmpty()) {
                    added = unique
                    break
                }
            }
            _uiState.update { s ->
                s.copy(
                    isLoadingMoreHome = false,
                    allHomeVideos = if (added.isNotEmpty()) s.allHomeVideos + added else s.allHomeVideos
                )
            }
            if (added.isNotEmpty()) enrichMissingAvatars(added)
        }
    }

    fun openChannel(channelId: String, channelName: String, avatarUrl: String) {
        if (channelId.isBlank()) {
            showToast("Канал недоступен")
            return
        }
        _uiState.update { s ->
            val prev = if (s.screen != AppScreen.WATCH) s.screen else s.prevScreen
            s.copy(
                screen = AppScreen.CHANNEL,
                prevScreen = prev,
                isFullscreen = false,
                viewingChannel = ChannelItem(id = channelId, name = channelName, avatarUrl = avatarUrl),
                viewingChannelVideos = emptyList(),
                isLoadingViewingChannel = true
            )
        }
        viewModelScope.launch {
            runCatching { repo.getChannelVideos(channelId, channelName, _uiState.value.hideShorts) }
                .onSuccess { list ->
                    _uiState.update { it.copy(isLoadingViewingChannel = false, viewingChannelVideos = list) }
                    enrichMissingAvatars(list)
                }
                .onFailure {
                    _uiState.update { it.copy(isLoadingViewingChannel = false) }
                    showToast("Не удалось загрузить видео канала")
                }
        }
    }

    fun toggleSubscribe() {
        if (!_uiState.value.isSignedIn) {
            showToast("Войдите по TV-коду, чтобы подписываться")
            return
        }
        val cid = _uiState.value.currentVideo?.channelId.orEmpty()
        if (cid.isBlank()) return
        val next = !_uiState.value.isSubscribed
        _uiState.update { it.copy(isSubscribed = next) }
        viewModelScope.launch {
            runCatching { repo.setSubscribed(cid, next) }
                .onSuccess {
                    showToast(if (next) "Подписка оформлена" else "Подписка отменена")
                }
                .onFailure {
                    _uiState.update { it.copy(isSubscribed = !next) }
                    showToast("Не удалось изменить подписку")
                }
        }
    }

    fun toggleFullscreen() {
        _uiState.update { it.copy(isFullscreen = !it.isFullscreen) }
    }

    fun startTvSignIn() {
        authJob?.cancel()
        _uiState.update { it.copy(tvAuthLoading = true, tvAuthError = null, tvCode = null) }
        authJob = viewModelScope.launch {
            repo.observeTvSignIn().collect { ev ->
                when (ev) {
                    is TvAuthEvent.CodeReady -> {
                        _uiState.update { it.copy(tvAuthLoading = false, tvCode = ev.userCode) }
                    }
                    is TvAuthEvent.Success -> {
                        _uiState.update {
                            it.copy(
                                tvAuthLoading = false,
                                isSignedIn = true,
                                accountName = repo.getAccountName() ?: "YouTube TV",
                                tvCode = null
                            )
                        }
                        showToast("Аккаунт подключён!")
                        loadHome()
                        loadSubscriptions()
                    }
                    is TvAuthEvent.Error -> {
                        _uiState.update { it.copy(tvAuthLoading = false, tvAuthError = ev.message) }
                    }
                }
            }
        }
    }

    fun signOut() {
        repo.signOut()
        _uiState.update {
            it.copy(isSignedIn = false, accountName = null, subscriptionVideos = emptyList(), subscribedChannels = emptyList())
        }
        showToast("Вы вышли из аккаунта")
    }

    fun setBgAudio(enabled: Boolean) {
        settings.bgAudioEnabled = enabled
        _uiState.update { it.copy(bgAudioEnabled = enabled) }
    }

    fun setPipEnabled(enabled: Boolean) {
        settings.pipEnabled = enabled
        _uiState.update { it.copy(pipEnabled = enabled) }
    }

    fun setHideShorts(enabled: Boolean) {
        settings.hideShorts = enabled
        _uiState.update { it.copy(hideShorts = enabled) }
        loadHome()
    }

    fun setSponsorBlock(enabled: Boolean) {
        settings.sponsorBlockEnabled = enabled
        playerController.setSponsorBlockEnabled(enabled)
        _uiState.update { it.copy(sponsorBlockEnabled = enabled) }
    }

    fun checkForUpdates(manual: Boolean) {
        if (!manual) {
            val elapsed = System.currentTimeMillis() - settings.lastUpdateCheckMs
            if (elapsed < AppUpdater.CHECK_INTERVAL_MS) return
        }
        if (_uiState.value.isCheckingUpdate) return

        viewModelScope.launch {
            if (manual) _uiState.update { it.copy(isCheckingUpdate = true) }
            val result = withContext(Dispatchers.IO) {
                AppUpdater.fetchLatestRelease(BuildConfig.VERSION_NAME)
            }
            if (manual) _uiState.update { it.copy(isCheckingUpdate = false) }

            result.onSuccess { update ->
                settings.lastUpdateCheckMs = System.currentTimeMillis()
                if (update != null) {
                    val shouldShow = manual || settings.dismissedUpdateVersion != update.versionName
                    _uiState.update { it.copy(availableUpdate = update, showUpdateDialog = shouldShow) }
                } else if (manual) {
                    showToast("У вас последняя версия (v${BuildConfig.VERSION_NAME})")
                }
            }.onFailure {
                if (manual) showToast("Не удалось проверить обновления")
            }
        }
    }

    fun dismissUpdateDialog() {
        settings.dismissedUpdateVersion = _uiState.value.availableUpdate?.versionName.orEmpty()
        _uiState.update { it.copy(showUpdateDialog = false) }
    }

    fun startUpdateInstall() {
        val update = _uiState.value.availableUpdate ?: return
        if (_uiState.value.updateDownloadProgress != null) return

        if (update.apkDownloadUrl.isNullOrBlank()) {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(update.htmlUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            getApplication<Application>().startActivity(intent)
            _uiState.update { it.copy(showUpdateDialog = false) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(updateDownloadProgress = 0f) }
            val downloadResult = withContext(Dispatchers.IO) {
                runCatching {
                    AppUpdater.downloadApk(getApplication(), update) { progress ->
                        _uiState.update { it.copy(updateDownloadProgress = progress) }
                    }
                }
            }
            _uiState.update { it.copy(updateDownloadProgress = null) }

            downloadResult.onSuccess { apkFile ->
                val launched = AppUpdater.installApk(getApplication(), apkFile)
                if (launched) {
                    _uiState.update { it.copy(showUpdateDialog = false) }
                } else {
                    showToast("Разрешите установку из этого источника и нажмите «Обновить» снова")
                }
            }.onFailure {
                showToast("Ошибка загрузки обновления")
            }
        }
    }

    override fun onCleared() {
        playerController.release()
        super.onCleared()
    }
}
