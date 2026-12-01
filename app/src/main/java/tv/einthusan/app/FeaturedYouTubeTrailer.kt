package tv.einthusan.app

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView

private class TrailerPlaybackBridge(private val onError: (Int) -> Unit) {
    @JavascriptInterface
    fun onPlayerError(errorCode: Int) {
        Log.e("EinthusanTrailer", "YouTube IFrame player error: $errorCode")
        Handler(Looper.getMainLooper()).post { onError(errorCode) }
    }

    @JavascriptInterface
    fun onAutoplayBlocked() {
        Log.w("EinthusanTrailer", "YouTube blocked automatic preview playback")
    }
}

/**
 * Official YouTube IFrame Player embed for a TMDB-selected video ID.
 * The WebView is created only while the featured hero is focused and is destroyed
 * by Compose when the hero loses focus. Preview starts muted because TV WebViews
 * commonly restrict autoplay with audio; the user can still open the trailer in YouTube.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun FeaturedYouTubeTrailer(
    videoId: String,
    onPlaybackError: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val webView = remember(videoId) {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowContentAccess = false
            settings.allowFileAccess = false
            isFocusable = false
            isFocusableInTouchMode = false
            webChromeClient = WebChromeClient()
            webViewClient = WebViewClient()
            addJavascriptInterface(TrailerPlaybackBridge(onPlaybackError), "EinthusanTrailer")
            val html = """
                <!doctype html>
                <html><head><meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1">
                <style>html,body,#player{margin:0;width:100%;height:100%;overflow:hidden;background:#000}</style>
                </head><body><div id="player"></div>
                <script>
                  var player;
                  function onYouTubeIframeAPIReady() {
                    player = new YT.Player('player', {
                      width: '100%', height: '100%', videoId: '$videoId',
                      playerVars: {autoplay:1, mute:1, controls:0, playsinline:1, rel:0, fs:0, modestbranding:1, origin:'https://www.youtube.com'},
                      events: {
                        onReady: function(event) {
                          event.target.mute();
                          event.target.playVideo();
                        },
                        onError: function(event) {
                          if (window.EinthusanTrailer) window.EinthusanTrailer.onPlayerError(event.data);
                        },
                        onAutoplayBlocked: function() {
                          if (window.EinthusanTrailer) window.EinthusanTrailer.onAutoplayBlocked();
                        }
                      }
                    });
                  }
                  var tag=document.createElement('script');
                  tag.src='https://www.youtube.com/iframe_api';
                  document.head.appendChild(tag);
                </script></body></html>
            """.trimIndent()
            loadDataWithBaseURL("https://www.youtube.com", html, "text/html", "UTF-8", null)
        }
    }
    DisposableEffect(webView) {
        onDispose {
            webView.stopLoading()
            webView.loadUrl("about:blank")
            webView.removeJavascriptInterface("EinthusanTrailer")
            webView.destroy()
        }
    }
    AndroidView(factory = { webView }, update = { }, modifier = modifier)
}
