package tv.einthusan.app

import android.os.Build
import android.os.SystemClock
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.LifecycleOwner
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView

/** Coordinates ownership so only the newest trailer screen can play. */
private object TrailerPlayerCoordinator {
    private var activeOwner: String? = null
    private var activePlayer: YouTubePlayer? = null
    private var resumeAfterDetach = false
    private var activePlaying = false

    @Synchronized
    fun claim(owner: String, context: android.content.Context, screen: String, videoId: String) {
        if (activeOwner == owner) return
        val previousOwner = activeOwner
        val previousPlayer = activePlayer
        runCatching { previousPlayer?.pause() }
        activeOwner = owner
        activePlayer = null
        resumeAfterDetach = false
        activePlaying = false
        TrailerDiagnostics.record(context, "PLAYER_OWNER claim owner=$owner screen=$screen videoId=$videoId previousOwner=$previousOwner previousPlayerPaused=${previousPlayer != null}")
    }

    @Synchronized
    fun owns(owner: String): Boolean = activeOwner == owner

    @Synchronized
    fun attach(owner: String, player: YouTubePlayer): Boolean {
        if (activeOwner != owner) {
            runCatching { player.pause() }
            return false
        }
        activePlayer = player
        return true
    }

    @Synchronized
    fun updatePlaying(owner: String, playing: Boolean) {
        if (activeOwner == owner) activePlaying = playing
    }

    @Synchronized
    fun pauseForDetach(owner: String): Boolean {
        if (activeOwner != owner) return false
        resumeAfterDetach = activePlaying
        activePlaying = false
        if (resumeAfterDetach) runCatching { activePlayer?.pause() }
        return resumeAfterDetach
    }

    @Synchronized
    fun resumeAfterAttach(owner: String) {
        if (activeOwner != owner || !resumeAfterDetach) return
        resumeAfterDetach = false
        runCatching { activePlayer?.play() }
    }

    @Synchronized
    fun release(owner: String) {
        if (activeOwner != owner) return
        runCatching { activePlayer?.pause() }
        activePlayer = null
        activeOwner = null
        resumeAfterDetach = false
        activePlaying = false
    }
}

/**
 * Inline YouTube trailer. On slower Fire TV hardware, start muted behind the
 * caller's cover and reveal it only after playback is advancing with buffer ahead.
 */
@Composable
internal fun FeaturedYouTubeTrailer(
    videoId: String,
    onPlaybackPrepared: () -> Unit,
    onPlaybackReady: () -> Unit,
    onPlaybackError: () -> Unit,
    onPlaybackEnded: () -> Unit,
    onPlaybackProgress: (Float) -> Unit = {},
    restartToken: Int = 0,
    screen: String,
    creationReason: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentOnPlaybackPrepared = rememberUpdatedState(onPlaybackPrepared)
    val currentOnPlaybackReady = rememberUpdatedState(onPlaybackReady)
    val currentOnPlaybackError = rememberUpdatedState(onPlaybackError)
    val currentOnPlaybackEnded = rememberUpdatedState(onPlaybackEnded)
    val currentOnPlaybackProgress = rememberUpdatedState(onPlaybackProgress)

    val model = Build.MODEL.trim().uppercase()
    val isAmazonFireTv = Build.MANUFACTURER.equals("Amazon", ignoreCase = true) &&
        model.startsWith("AFT")
    // Apply the longer warm-up only to legacy Fire TV Stick hardware.
    // 4K Max (AFTKA/AFTKRT) can reveal the trailer sooner once playback is advancing;
    // older sticks retain the more conservative startup buffer.
    val isOlderFireTvStick = isAmazonFireTv &&
        model in setOf("AFTM", "AFTT", "AFTSS", "AFTSSS", "AFTMM")
    val isFireTv4kMax = isAmazonFireTv && model in setOf("AFTKA", "AFTKRT")
    val minimumPlaybackSeconds = when {
        isOlderFireTvStick -> 3f
        isFireTv4kMax -> 0.75f
        else -> 1.5f
    }
    val minimumBufferedAheadSeconds = when {
        isOlderFireTvStick -> 4f
        isFireTv4kMax -> 1f
        else -> 2f
    }

    val playerInstanceId = remember(videoId, restartToken) {
        TrailerDiagnostics.playerViewCreated(context, videoId, screen, creationReason)
    }
    val playerView = remember(videoId, restartToken) {
        TrailerPlayerCoordinator.claim(playerInstanceId, context, screen, videoId)
        val options = IFramePlayerOptions.Builder(context)
            .controls(0)
            .autoplay(1)
            .build()

        YouTubePlayerView(context).apply {
            TrailerDiagnostics.record(
                context,
                "PLAYER_VIEW created instance=$playerInstanceId screen=$screen reason=$creationReason videoId=$videoId restartToken=$restartToken model=$model fireTv=$isAmazonFireTv olderStick=$isOlderFireTvStick"
            )
            enableAutomaticInitialization = false
            isFocusable = false
            isFocusableInTouchMode = false
            initialize(
                object : AbstractYouTubePlayerListener() {
                    private var durationSeconds = 0f
                    private var loadedFraction = 0f
                    private var currentSecond = 0f
                    private var isPlaying = false
                    private var hasRevealed = false
                    private var bufferingStartedAtMs = 0L
                    private var totalBufferingMs = 0L
                    private var bufferingEpisodes = 0
                    private var lastProgressDiagnosticAtMs = 0L
                    private var lastWarmupDiagnosticAtMs = 0L
                    private var lastPlaybackSecond = -1f
                    private val playerStartedAtMs = SystemClock.elapsedRealtime()

                    private fun networkTransport(): String = runCatching {
                        val manager = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                        val capabilities = manager.getNetworkCapabilities(manager.activeNetwork)
                        when {
                            capabilities == null -> "offline-or-unknown"
                            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
                            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
                            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
                            else -> "other"
                        }
                    }.getOrDefault("unknown")

                    private fun logPlaybackSample(reason: String) {
                        val now = SystemClock.elapsedRealtime()
                        val bufferedAhead = if (durationSeconds > 0f) {
                            (durationSeconds * loadedFraction - currentSecond).coerceAtLeast(0f)
                        } else 0f
                        val activeBufferMs = if (bufferingStartedAtMs > 0L) now - bufferingStartedAtMs else 0L
                        TrailerDiagnostics.record(
                            context,
                            "PLAYER_SAMPLE reason=$reason videoId=$videoId statePlaying=$isPlaying second=$currentSecond lastSecond=$lastPlaybackSecond duration=$durationSeconds loadedFraction=$loadedFraction estimatedBufferedAhead=$bufferedAhead bufferEpisodes=$bufferingEpisodes activeBufferMs=$activeBufferMs totalBufferMs=$totalBufferingMs elapsedMs=${now - playerStartedAtMs} network=${networkTransport()} quality=not-exposed-by-embedded-player-api"
                        )
                        TrailerDiagnostics.setPlaybackDiagnosticState(videoId, if (isPlaying) "PLAYING" else "BUFFERING_OR_PAUSED")
                        lastPlaybackSecond = currentSecond
                    }

                    private fun checkPlaybackReadiness(player: YouTubePlayer) {
                        if (!TrailerPlayerCoordinator.owns(playerInstanceId) || hasRevealed || !isPlaying) return

                        // The Fire TV Stick 4K Max can render the video while its
                        // loaded-fraction callback still reports little/no buffer.
                        // Reveal on the first real PLAYING progress event instead of
                        // leaving the "Preparing trailer" cover over visible video.
                        if (isFireTv4kMax) {
                            hasRevealed = true
                            runCatching { player.unMute() }
                            TrailerDiagnostics.record(
                                context,
                                "PLAYER 4K Max playback started; revealing trailer immediately videoId=$videoId second=$currentSecond duration=$durationSeconds loadedFraction=$loadedFraction"
                            )
                            currentOnPlaybackPrepared.value()
                            currentOnPlaybackReady.value()
                            return
                        }

                        if (currentSecond < minimumPlaybackSeconds) return

                        val bufferedAhead = if (durationSeconds > 0f) {
                            (durationSeconds * loadedFraction - currentSecond).coerceAtLeast(0f)
                        } else {
                            0f
                        }
                        val bufferReported = durationSeconds > 0f && loadedFraction > 0f
                        // If an older embedded YouTube runtime omits its loaded-fraction
                        // callback, require extra real playback progress as a safe fallback.
                        val bufferConfirmed = if (bufferReported) {
                            bufferedAhead >= minimumBufferedAheadSeconds
                        } else {
                            currentSecond >= minimumPlaybackSeconds + 3f
                        }
                        // Progress callbacks arrive about once per second. Avoid synchronous
                        // diagnostic file writes on every callback while the buffer warms up.
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastWarmupDiagnosticAtMs >= 5_000L) {
                            lastWarmupDiagnosticAtMs = now
                            TrailerDiagnostics.record(
                                context,
                                "PLAYER warmup screen=$screen videoId=$videoId second=$currentSecond duration=$durationSeconds loaded=$loadedFraction bufferedAhead=$bufferedAhead bufferConfirmed=$bufferConfirmed"
                            )
                        }
                        if (!bufferConfirmed) return

                        hasRevealed = true
                        runCatching { player.unMute() }
                        TrailerDiagnostics.record(
                            context,
                            "PLAYER buffered playback confirmed; revealing trailer videoId=$videoId"
                        )
                        currentOnPlaybackPrepared.value()
                        currentOnPlaybackReady.value()
                    }

                    override fun onReady(readyPlayer: YouTubePlayer) {
                        if (!TrailerPlayerCoordinator.attach(playerInstanceId, readyPlayer)) {
                            TrailerDiagnostics.record(context, "PLAYER_OWNER stale-ready ignored owner=$playerInstanceId screen=$screen videoId=$videoId")
                            return
                        }
                        TrailerDiagnostics.record(
                            context,
                            "PLAYER onReady videoId=$videoId manufacturer=${Build.MANUFACTURER} model=$model olderStick=$isOlderFireTvStick androidSdk=${Build.VERSION.SDK_INT} androidRelease=${Build.VERSION.RELEASE} network=${networkTransport()} quality=not-exposed-by-embedded-player-api"
                        )
                        // Do not wait in VIDEO_CUED: that state does not mean the media
                        // has buffered. Actually start muted playback behind the cover.
                        runCatching {
                            readyPlayer.mute()
                            TrailerDiagnostics.record(
                                context,
                                "PLAYER muted background playback start videoId=$videoId"
                            )
                            readyPlayer.loadVideo(videoId, 0f)
                        }.onFailure {
                            TrailerDiagnostics.record(
                                context,
                                "PLAYER start exception videoId=$videoId message=${it.message}"
                            )
                            currentOnPlaybackError.value()
                        }
                    }

                    override fun onStateChange(
                        youTubePlayer: YouTubePlayer,
                        state: com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants.PlayerState
                    ) {
                        val now = SystemClock.elapsedRealtime()
                        if (state == com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants.PlayerState.BUFFERING) {
                            if (bufferingStartedAtMs == 0L) {
                                bufferingStartedAtMs = now
                                bufferingEpisodes++
                                val bufferedAhead = if (durationSeconds > 0f) {
                                    (durationSeconds * loadedFraction - currentSecond).coerceAtLeast(0f)
                                } else 0f
                                TrailerDiagnostics.record(
                                    context,
                                    "PLAYER_BUFFER_START videoId=$videoId episode=$bufferingEpisodes second=$currentSecond duration=$durationSeconds loadedFraction=$loadedFraction estimatedBufferedAhead=$bufferedAhead network=${networkTransport()}"
                                )
                            }
                        } else if (bufferingStartedAtMs > 0L) {
                            val episodeMs = now - bufferingStartedAtMs
                            totalBufferingMs += episodeMs
                            TrailerDiagnostics.record(
                                context,
                                "PLAYER_BUFFER_END videoId=$videoId episodeMs=$episodeMs totalBufferMs=$totalBufferingMs episodes=$bufferingEpisodes"
                            )
                            bufferingStartedAtMs = 0L
                        }
                        TrailerDiagnostics.setPlaybackDiagnosticState(videoId, state.name)
                        TrailerDiagnostics.record(context, "PLAYER state=$state videoId=$videoId")
                        isPlaying = state ==
                            com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants.PlayerState.PLAYING
                        TrailerPlayerCoordinator.updatePlaying(playerInstanceId, isPlaying)
                        if (state == com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants.PlayerState.BUFFERING ||
                            state == com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants.PlayerState.PLAYING
                        ) logPlaybackSample("state-$state")
                        if (isPlaying) checkPlaybackReadiness(youTubePlayer)
                        when (state) {
                            com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants.PlayerState.ENDED ->
                                currentOnPlaybackEnded.value()
                            else -> Unit
                        }
                    }

                    override fun onCurrentSecond(youTubePlayer: YouTubePlayer, second: Float) {
                        currentSecond = second
                        if (isPlaying) currentOnPlaybackProgress.value(second)
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastProgressDiagnosticAtMs >= 5000L) {
                            lastProgressDiagnosticAtMs = now
                            logPlaybackSample("five-second-progress")
                        }
                        checkPlaybackReadiness(youTubePlayer)
                    }

                    override fun onVideoDuration(youTubePlayer: YouTubePlayer, duration: Float) {
                        durationSeconds = duration
                        checkPlaybackReadiness(youTubePlayer)
                    }

                    override fun onVideoLoadedFraction(youTubePlayer: YouTubePlayer, loaded: Float) {
                        loadedFraction = loaded
                        checkPlaybackReadiness(youTubePlayer)
                    }

                    override fun onError(
                        youTubePlayer: YouTubePlayer,
                        error: com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants.PlayerError
                    ) {
                        Log.e("EinthusanTrailer", "YouTube player error=$error videoId=$videoId")
                        TrailerDiagnostics.record(context, "PLAYER error=$error videoId=$videoId second=$currentSecond duration=$durationSeconds loadedFraction=$loadedFraction bufferEpisodes=$bufferingEpisodes totalBufferMs=$totalBufferingMs network=${networkTransport()}")
                        currentOnPlaybackError.value()
                    }
                },
                true,
                options
            )
            (context as? LifecycleOwner)?.lifecycle?.addObserver(this)
        }
    }

    fun webViewSnapshot(root: android.view.View): String {
        val webViews = mutableListOf<android.webkit.WebView>()
        fun visit(view: android.view.View) {
            if (view is android.webkit.WebView) webViews += view
            if (view is android.view.ViewGroup) {
                for (index in 0 until view.childCount) visit(view.getChildAt(index))
            }
        }
        visit(root)
        return webViews.mapIndexed { index, webView ->
            "webView$index{class=${webView.javaClass.simpleName},attached=${webView.isAttachedToWindow},visible=${webView.visibility},shown=${webView.isShown},size=${webView.width}x${webView.height},hardwareAccelerated=${webView.isHardwareAccelerated},layerType=${webView.layerType}}"
        }.joinToString(";").ifBlank { "none-found-in-player-view" }
    }

    val attachStateListener = remember(playerView, playerInstanceId) {
        object : android.view.View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: android.view.View) {
                TrailerPlayerCoordinator.resumeAfterAttach(playerInstanceId)
                TrailerDiagnostics.record(context, "WEBVIEW_HOST event=attached instance=$playerInstanceId screen=$screen videoId=$videoId hostHardwareAccelerated=${view.isHardwareAccelerated} hostAttached=${view.isAttachedToWindow} hostWindowToken=${view.windowToken != null} hostLayerType=${view.layerType} childSnapshot=${webViewSnapshot(view)}")
                TrailerDiagnostics.recordPerformanceSample(context, videoId, "PLAYER_VIEW_ATTACHED", screen)
            }

            override fun onViewDetachedFromWindow(view: android.view.View) {
                val pausedForDetach = TrailerPlayerCoordinator.pauseForDetach(playerInstanceId)
                TrailerDiagnostics.record(context, "WEBVIEW_HOST event=detached instance=$playerInstanceId screen=$screen videoId=$videoId pausedForDetach=$pausedForDetach hostHardwareAccelerated=${view.isHardwareAccelerated} hostAttached=${view.isAttachedToWindow} hostWindowToken=${view.windowToken != null} hostLayerType=${view.layerType} childSnapshot=${webViewSnapshot(view)}")
                TrailerDiagnostics.recordPerformanceSample(context, videoId, "PLAYER_VIEW_DETACHED", screen)
            }
        }
    }

    androidx.compose.runtime.DisposableEffect(playerView, attachStateListener) {
        playerView.addOnAttachStateChangeListener(attachStateListener)
        onDispose {
            TrailerPlayerCoordinator.release(playerInstanceId)
            TrailerDiagnostics.setPlaybackDiagnosticState("none", "IDLE")
            TrailerDiagnostics.playerViewDisposed(context, playerInstanceId, videoId)
            TrailerDiagnostics.record(context, "WEBVIEW_HOST event=compose-dispose instance=$playerInstanceId screen=$screen videoId=$videoId childSnapshotBeforeRelease=${webViewSnapshot(playerView)}")
            TrailerDiagnostics.recordPerformanceSample(context, videoId, "PLAYER_VIEW_DISPOSING", screen)
            (context as? LifecycleOwner)?.lifecycle?.removeObserver(playerView)
            playerView.removeOnAttachStateChangeListener(attachStateListener)
            val releaseStartedAtMs = SystemClock.elapsedRealtime()
            var releaseSucceeded = false
            try {
                playerView.release()
                releaseSucceeded = true
            } finally {
                val releaseDurationMs = (SystemClock.elapsedRealtime() - releaseStartedAtMs).coerceAtLeast(0L)
                TrailerDiagnostics.record(
                    context,
                    "WEBVIEW_HOST event=release-finished instance=$playerInstanceId screen=$screen videoId=$videoId durationMs=$releaseDurationMs succeeded=$releaseSucceeded remainingChildCount=${(playerView as? android.view.ViewGroup)?.childCount ?: -1} childSnapshotAfterRelease=${webViewSnapshot(playerView)}"
                )
            }
        }
    }

    AndroidView(
        factory = { playerView },
        modifier = modifier.onGloballyPositioned { coordinates ->
            val bounds = coordinates.boundsInWindow()
            val metrics = context.resources.displayMetrics
            val intersectsWindow = coordinates.isAttached &&
                bounds.width > 0f && bounds.height > 0f &&
                bounds.right > 0f && bounds.bottom > 0f &&
                bounds.left < metrics.widthPixels && bounds.top < metrics.heightPixels
            if (intersectsWindow) {
                TrailerPlayerCoordinator.resumeAfterAttach(playerInstanceId)
            } else {
                TrailerPlayerCoordinator.pauseForDetach(playerInstanceId)
            }
        },
        update = {
            // The player is initialized once per video ID; callbacks remain current
            // through rememberUpdatedState and do not restart playback on recomposition.
        }
    )
}
