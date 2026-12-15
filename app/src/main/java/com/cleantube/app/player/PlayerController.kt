package com.cleantube.app.player

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.cleantube.app.BuildConfig
import com.cleantube.app.data.SponsorBlockTracker
import com.cleantube.app.data.SponsorSegmentModel
import com.cleantube.app.data.StreamOption
import com.cleantube.app.data.VideoItem
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class PlayerController(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var localPlayer: ExoPlayer? = null
    private var listenedPlayer: Player? = null

    private val sponsorTracker = SponsorBlockTracker()
    private var progressJob: Job? = null
    private var currentSpeed: Float = 1.0f

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying = _isPlaying.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs = _durationMs.asStateFlow()

    private val _playerError = MutableStateFlow<String?>(null)
    val playerError = _playerError.asStateFlow()

    private val _sponsorSkippedEvent = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val sponsorSkippedEvent = _sponsorSkippedEvent.asSharedFlow()

    private val _activePlayer = MutableStateFlow<Player?>(null)
    val activePlayer = _activePlayer.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (BuildConfig.DEBUG) Log.d("CleanTubePlayer", "onIsPlayingChanged=$isPlaying")
            _isPlaying.value = isPlaying
            if (isPlaying) startProgressLoop() else stopProgressLoop()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (BuildConfig.DEBUG) Log.d("CleanTubePlayer", "playbackState=$playbackState duration=${listenedPlayer?.duration}")
            _durationMs.value = (listenedPlayer?.duration ?: 0L).coerceAtLeast(0L)
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (BuildConfig.DEBUG) Log.d("CleanTubePlayer", "videoSize=${videoSize.width}x${videoSize.height}")
        }

        override fun onPlayerError(error: PlaybackException) {
            if (BuildConfig.DEBUG) Log.e("CleanTubePlayer", "Player error: ${error.message}", error)
            _playerError.value = "Ошибка воспроизведения (${error.errorCodeName})"
        }
    }

    fun connect() {
        if (controllerFuture != null) return
        runCatching { context.startService(Intent(context, PlaybackService::class.java)) }
        val sessionToken = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener({
            runCatching {
                val controller = future.get()
                mediaController = controller
                if (_activePlayer.value == null || _activePlayer.value === localPlayer) {
                    localPlayer?.let { lp ->
                        lp.stop()
                        lp.release()
                    }
                    localPlayer = null
                    val target = PlaybackService.instance?.exoPlayer ?: controller
                    attachListener(target)
                    _activePlayer.value = target
                }
            }
        }, ContextCompat.getMainExecutor(context))
    }

    @OptIn(UnstableApi::class)
    private fun ensurePlayer(): Player? {
        PlaybackService.instance?.exoPlayer?.let { servicePlayer ->
            localPlayer?.let { lp ->
                lp.stop()
                lp.release()
                localPlayer = null
            }
            if (_activePlayer.value !== servicePlayer) {
                attachListener(servicePlayer)
                _activePlayer.value = servicePlayer
            }
            return servicePlayer
        }
        mediaController?.let { mc ->
            if (_activePlayer.value !== mc) {
                attachListener(mc)
                _activePlayer.value = mc
            }
            return mc
        }
        if (localPlayer == null) {
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build()
            localPlayer = ExoPlayer.Builder(context)
                .setAudioAttributes(audioAttributes, true)
                .setHandleAudioBecomingNoisy(true)
                .build()
                .also {
                    attachListener(it)
                    _activePlayer.value = it
                }
        }
        return localPlayer
    }

    private fun attachListener(player: Player) {
        if (listenedPlayer === player) return
        listenedPlayer?.removeListener(playerListener)
        listenedPlayer = player
        player.addListener(playerListener)
    }

    fun setSponsorBlockEnabled(enabled: Boolean) {
        if (!enabled) sponsorTracker.clear()
    }

    @OptIn(UnstableApi::class)
    fun playStream(
        video: VideoItem,
        option: StreamOption?,
        hlsUrl: String?,
        sponsorSegments: List<SponsorSegmentModel>,
        sponsorBlockEnabled: Boolean,
        userAgent: String? = null,
        seekToMs: Long = 0L
    ) {
        val player = ensurePlayer() ?: return
        _playerError.value = null
        if (sponsorBlockEnabled) sponsorTracker.setSegments(sponsorSegments) else sponsorTracker.clear()

        if (BuildConfig.DEBUG) {
            Log.d("CleanTubePlayer", "playStream: opt=${option?.label} hasV=${!option?.videoUrl.isNullOrBlank()} hasA=${!option?.audioUrl.isNullOrBlank()} hls=${!hlsUrl.isNullOrBlank()} exo=${player is ExoPlayer}")
        }

        val metadata = MediaMetadata.Builder()
            .setTitle(video.title)
            .setArtist(video.channelName)
            .setArtworkUri(Uri.parse(video.thumbnailUrl))
            .build()

        val exo = player as? ExoPlayer
        if (exo != null) {
            val dataSourceFactory = DefaultHttpDataSource.Factory()
                .apply {
                    if (!userAgent.isNullOrBlank()) setUserAgent(userAgent)
                }

            val mediaSource = when {
                !hlsUrl.isNullOrBlank() && (video.isLive || option == null) -> {
                    val item = MediaItem.Builder().setUri(hlsUrl).setMediaMetadata(metadata).build()
                    HlsMediaSource.Factory(dataSourceFactory).createMediaSource(item)
                }
                option != null && option.isAudioOnly && !option.audioUrl.isNullOrBlank() -> {
                    val item = MediaItem.Builder().setUri(option.audioUrl).setMediaMetadata(metadata).build()
                    ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(item)
                }
                option != null && !option.videoUrl.isNullOrBlank() && !option.audioUrl.isNullOrBlank() -> {
                    val vItem = MediaItem.Builder().setUri(option.videoUrl).setMediaMetadata(metadata).build()
                    val aItem = MediaItem.Builder().setUri(option.audioUrl).build()
                    val vSource = ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(vItem)
                    val aSource = ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(aItem)
                    MergingMediaSource(vSource, aSource)
                }
                option != null && !option.videoUrl.isNullOrBlank() -> {
                    val item = MediaItem.Builder().setUri(option.videoUrl).setMediaMetadata(metadata).build()
                    ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(item)
                }
                else -> null
            }

            if (mediaSource != null) {
                exo.setMediaSource(mediaSource, seekToMs)
                exo.setPlaybackSpeed(currentSpeed)
                exo.prepare()
                exo.playWhenReady = true
                return
            }
        }

        val targetUrl = hlsUrl ?: option?.videoUrl ?: option?.audioUrl ?: return
        val item = MediaItem.Builder()
            .setUri(targetUrl)
            .setMediaMetadata(metadata)
            .build()
        player.setMediaItem(item, seekToMs)
        player.setPlaybackSpeed(currentSpeed)
        player.prepare()
        player.playWhenReady = true
    }

    fun togglePlayPause() {
        val p = _activePlayer.value ?: return
        if (p.isPlaying) p.pause() else p.play()
    }

    fun pause() {
        _activePlayer.value?.pause()
    }

    fun seekTo(ms: Long) {
        val p = _activePlayer.value ?: return
        val clamped = ms.coerceIn(0L, p.duration.coerceAtLeast(0L))
        p.seekTo(clamped)
        _positionMs.value = clamped
    }

    fun seekBy(deltaMs: Long) {
        val p = _activePlayer.value ?: return
        seekTo(p.currentPosition + deltaMs)
    }

    fun setSpeed(speed: Float) {
        currentSpeed = speed
        _activePlayer.value?.setPlaybackSpeed(speed)
    }

    fun stop() {
        stopProgressLoop()
        _activePlayer.value?.stop()
        _activePlayer.value?.clearMediaItems()
        _isPlaying.value = false
        _positionMs.value = 0L
        _durationMs.value = 0L
        _playerError.value = null
    }

    private fun startProgressLoop() {
        if (progressJob?.isActive == true) return
        progressJob = scope.launch {
            while (true) {
                val p = _activePlayer.value
                if (p != null) {
                    val pos = p.currentPosition.coerceAtLeast(0L)
                    val dur = p.duration.coerceAtLeast(0L)
                    _positionMs.value = pos
                    _durationMs.value = dur
                    val skipTo = sponsorTracker.checkSkip(pos)
                    if (skipTo != null) {
                        val targetMs = if (dur > 0L) skipTo.endMs.coerceAtMost(dur) else skipTo.endMs
                        p.seekTo(targetMs)
                        _sponsorSkippedEvent.tryEmit("Пропущена интеграция (${skipTo.category})")
                    }
                }
                delay(500L)
            }
        }
    }

    private fun stopProgressLoop() {
        progressJob?.cancel()
        progressJob = null
    }

    fun release() {
        stopProgressLoop()
        listenedPlayer?.removeListener(playerListener)
        listenedPlayer = null
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        localPlayer?.release()
        localPlayer = null
        scope.cancel()
    }
}
