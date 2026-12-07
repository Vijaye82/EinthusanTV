package tv.einthusan.app

import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.LifecycleOwner
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView

/**
 * Inline YouTube trailer using the same YouTubePlayerView implementation
 * as the experimental Home shelf. This keeps both preview surfaces on one player
 * stack and reports actual player state rather than inferring playback from WebView time.
 */
@Composable
internal fun FeaturedYouTubeTrailer(
    videoId: String,
    onPlaybackPrepared: () -> Unit,
    onPlaybackReady: () -> Unit,
    onPlaybackError: () -> Unit,
    onPlaybackEnded: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentOnPlaybackPrepared = rememberUpdatedState(onPlaybackPrepared)
    val currentOnPlaybackReady = rememberUpdatedState(onPlaybackReady)
    val currentOnPlaybackError = rememberUpdatedState(onPlaybackError)
    val currentOnPlaybackEnded = rememberUpdatedState(onPlaybackEnded)
    val playerState = remember(videoId) { mutableStateOf<YouTubePlayer?>(null) }
    val readyState = remember(videoId) { mutableStateOf(false) }
    val startHandler = remember(videoId) { Handler(Looper.getMainLooper()) }
    val pendingStart = remember(videoId) { mutableStateOf<Runnable?>(null) }
    val cueReady = remember(videoId) { mutableStateOf(false) }
    val delayElapsed = remember(videoId) { mutableStateOf(false) }
    val startIssued = remember(videoId) { mutableStateOf(false) }
    // Older Fire TV Sticks and the 4K generations get a longer warm-up.
    // Other Android TV devices retain their normal immediate preparation path.
    // Keep the player hidden until both the preparation window and YouTube's CUED
    // state confirm that the trailer is ready to start.
    val fireStickModel = Build.MODEL.trim().uppercase()
    val needsExtendedTrailerWarmup =
        Build.MANUFACTURER.equals("Amazon", ignoreCase = true) &&
            fireStickModel in setOf("AFTMM", "AFTKA", "AFTKM", "AFTKRT", "AFTSSS", "AFTSS", "AFTT", "AFTM")
    val preparationDelayMs = if (needsExtendedTrailerWarmup) 20_000L else 0L

    val playerView = remember(videoId) {
        val options = IFramePlayerOptions.Builder(context)
            .controls(0)
            .autoplay(1)
            .build()

        YouTubePlayerView(context).apply {
            TrailerDiagnostics.record(context, "PLAYER_VIEW created videoId=$videoId")
            enableAutomaticInitialization = false
            isFocusable = false
            isFocusableInTouchMode = false
            initialize(
                object : AbstractYouTubePlayerListener() {
                    override fun onReady(readyPlayer: YouTubePlayer) {
                        TrailerDiagnostics.record(context, "PLAYER onReady videoId=$videoId")
                        playerState.value = readyPlayer
                        readyState.value = true
                        // Prepare the stream before playback on the older AFTMM stick.
                        // YouTube owns buffering; cueVideo and the delay are best-effort.
                        runCatching {
                            readyPlayer.unMute()
                            if (preparationDelayMs > 0L) {
                                TrailerDiagnostics.record(context, "PLAYER Fire TV preparation delay=" + preparationDelayMs + "ms videoId=" + videoId)
                                readyPlayer.cueVideo(videoId, 0f)
                                val start = Runnable {
                                    delayElapsed.value = true
                                    TrailerDiagnostics.record(context, "PLAYER Fire TV delay elapsed videoId=" + videoId)
                                    if (cueReady.value && !startIssued.value) {
                                        startIssued.value = true
                                        currentOnPlaybackPrepared.value()
                                        TrailerDiagnostics.record(context, "PLAYER Fire TV prepared; starting videoId=" + videoId)
                                        readyPlayer.play()
                                    }
                                }
                                pendingStart.value = start
                                startHandler.postDelayed(start, preparationDelayMs)
                            } else {
                                currentOnPlaybackPrepared.value()
                                readyPlayer.loadVideo(videoId, 0f)
                            }
                        }.onFailure {
                            TrailerDiagnostics.record(context, "PLAYER start exception videoId=$videoId message=${it.message}")
                            currentOnPlaybackError.value()
                        }
                    }

                    override fun onStateChange(
                        youTubePlayer: YouTubePlayer,
                        state: com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants.PlayerState
                    ) {
                        TrailerDiagnostics.record(context, "PLAYER state=$state videoId=$videoId")
                        if (preparationDelayMs > 0L && state == com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants.PlayerState.VIDEO_CUED) {
                            cueReady.value = true
                            TrailerDiagnostics.record(context, "PLAYER Fire TV video cued videoId=$videoId")
                            if (delayElapsed.value && !startIssued.value) {
                                startIssued.value = true
                                currentOnPlaybackPrepared.value()
                                TrailerDiagnostics.record(context, "PLAYER legacy 4K prepared; starting videoId=$videoId")
                                youTubePlayer.play()
                            }
                        }
                        when (state) {
                            com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants.PlayerState.PLAYING ->
                                currentOnPlaybackReady.value()
                            com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants.PlayerState.ENDED ->
                                currentOnPlaybackEnded.value()
                            else -> Unit
                        }
                    }

                    override fun onError(
                        youTubePlayer: YouTubePlayer,
                        error: com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants.PlayerError
                    ) {
                        Log.e("EinthusanTrailer", "YouTube player error=$error videoId=$videoId")
                        TrailerDiagnostics.record(context, "PLAYER error=$error videoId=$videoId")
                        currentOnPlaybackError.value()
                    }
                },
                true,
                options
            )
            (context as? LifecycleOwner)?.lifecycle?.addObserver(this)
        }
    }

    DisposableEffect(playerView) {
        onDispose {
            TrailerDiagnostics.record(context, "PLAYER_VIEW disposed videoId=$videoId")
            pendingStart.value?.let(startHandler::removeCallbacks)
            pendingStart.value = null
            playerState.value = null
            readyState.value = false
            (context as? LifecycleOwner)?.lifecycle?.removeObserver(playerView)
            playerView.release()
        }
    }

    AndroidView(
        factory = { playerView },
        update = {
            // The player is initialized once per video ID. Callbacks are kept current
            // through rememberUpdatedState, so recomposition does not restart playback.
        },
        modifier = modifier
    )
}
