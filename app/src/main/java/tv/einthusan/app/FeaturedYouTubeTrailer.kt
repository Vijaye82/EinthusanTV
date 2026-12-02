package tv.einthusan.app

import android.annotation.SuppressLint
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Muted YouTube embed preview for the featured film. Uses YouTube's own embed page
 * rather than constructing an IFrame API player inside loadDataWithBaseURL; this
 * gives WebView a normal HTTPS navigation and lets YouTube render its own player UI.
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
            setBackgroundColor(android.graphics.Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowContentAccess = false
            settings.allowFileAccess = false
            isFocusable = false
            isFocusableInTouchMode = false
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(message: android.webkit.ConsoleMessage): Boolean {
                    Log.d("EinthusanTrailer", "YouTube: ${message.message()} line=${message.lineNumber()}")
                    return true
                }
            }
            webViewClient = object : WebViewClient() {
                override fun onReceivedError(
                    view: WebView,
                    request: android.webkit.WebResourceRequest,
                    error: android.webkit.WebResourceError
                ) {
                    super.onReceivedError(view, request, error)
                    if (request.isForMainFrame) {
                        Log.e("EinthusanTrailer", "YouTube embed navigation failed: ${error.errorCode} ${error.description}")
                        onPlaybackError(error.errorCode)
                    }
                }

                override fun onReceivedHttpError(
                    view: WebView,
                    request: android.webkit.WebResourceRequest,
                    errorResponse: android.webkit.WebResourceResponse
                ) {
                    super.onReceivedHttpError(view, request, errorResponse)
                    if (request.isForMainFrame) {
                        Log.e("EinthusanTrailer", "YouTube embed HTTP error: ${errorResponse.statusCode}")
                        onPlaybackError(errorResponse.statusCode)
                    }
                }

                override fun onPageFinished(view: WebView, url: String) {
                    super.onPageFinished(view, url)
                    Log.d("EinthusanTrailer", "YouTube embed page finished: $url")
                }
            }
            val embedUrl = "https://www.youtube.com/embed/$videoId?autoplay=1&mute=1&controls=1&playsinline=1&rel=0&modestbranding=1"
            loadUrl(embedUrl)
        }
    }
    DisposableEffect(webView) {
        onDispose {
            webView.stopLoading()
            webView.loadUrl("about:blank")
            webView.destroy()
        }
    }
    AndroidView(factory = { webView }, update = { }, modifier = modifier)
}
