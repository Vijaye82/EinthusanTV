package tv.einthusan.app

import android.annotation.SuppressLint
import android.util.Log
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Muted, inline YouTube preview. A readiness callback lets the hero remove a stalled panel. The IFrame API starts playback without requiring
 * remote-control input and reports both playback errors and the ended event.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun FeaturedYouTubeTrailer(
    videoId: String,
    onPlaybackReady: () -> Unit,
    onPlaybackError: () -> Unit,
    onPlaybackEnded: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentOnPlaybackReady = rememberUpdatedState(onPlaybackReady)
    val currentOnPlaybackError = rememberUpdatedState(onPlaybackError)
    val currentOnPlaybackEnded = rememberUpdatedState(onPlaybackEnded)
    // Keep the WebView stable across Compose recompositions; callbacks stay current.
    val webView = remember(videoId) {
        WebView(context).apply {
            TrailerDiagnostics.record(context, "WEBVIEW created videoId=$videoId")
            setBackgroundColor(android.graphics.Color.BLACK)
            // Keep the Activity/WebView hardware-accelerated, but do not force an extra
            // hardware display layer. On some Fire TV WebView builds that extra layer can
            // leave HTML5 video black while the YouTube IFrame API reports PLAYING.
            // LAYER_TYPE_NONE lets WebView use its normal compositor/video overlay path.
            setLayerType(View.LAYER_TYPE_NONE, null)
            TrailerDiagnostics.record(
                context,
                "WEBVIEW runtime api=${android.os.Build.VERSION.SDK_INT} hardwareAccelerated=$isHardwareAccelerated layerType=$layerType"
            )
            settings.javaScriptEnabled = true
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowContentAccess = false
            settings.allowFileAccess = false
            isFocusable = false
            isFocusableInTouchMode = false
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            addJavascriptInterface(object {
                @JavascriptInterface
                fun ready() {
                    TrailerDiagnostics.record(context, "YOUTUBE media time advanced videoId=$videoId")
                    post { currentOnPlaybackReady.value() }
                }

                @JavascriptInterface
                fun stateChanged(state: Int) {
                    TrailerDiagnostics.record(context, "YOUTUBE player state=$state videoId=$videoId")
                }

                @JavascriptInterface
                fun ended() {
                    post { currentOnPlaybackEnded.value() }
                }

                @JavascriptInterface
                fun diagnostic(message: String) {
                    TrailerDiagnostics.record(context, "YOUTUBE $message")
                }

                @JavascriptInterface
                fun autoplayBlocked() {
                    TrailerDiagnostics.record(context, "YOUTUBE autoplay blocked by browser policy")
                }

                @JavascriptInterface
                fun failed(code: Int) {
                    Log.e("EinthusanTrailer", "YouTube IFrame error=" + code + " videoId=" + videoId)
                    TrailerDiagnostics.record(context, "YOUTUBE IFrame error=$code videoId=$videoId")
                    post { currentOnPlaybackError.value() }
                }
            }, "EinthusanTrailer")
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(message: android.webkit.ConsoleMessage): Boolean {
                    if (message.messageLevel() == android.webkit.ConsoleMessage.MessageLevel.ERROR) {
                        TrailerDiagnostics.record(context, "WEBVIEW console error: ${message.message().take(300)}")
                    }
                    Log.d("EinthusanTrailer", "YouTube: ${message.message()} line=${message.lineNumber()}")
                    return true
                }
            }
            webViewClient = object : WebViewClient() {
                override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                    TrailerDiagnostics.record(context, "WEBVIEW renderer gone didCrash=${detail.didCrash()} priority=${detail.rendererPriorityAtExit()}")
                    currentOnPlaybackError.value()
                    return true
                }

                override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                    TrailerDiagnostics.record(context, "WEBVIEW page started url=${url.take(240)}")
                }

                override fun onPageFinished(view: WebView, url: String) {
                    TrailerDiagnostics.record(context, "WEBVIEW page finished url=${url.take(240)}")
                }

                override fun onReceivedHttpError(view: WebView, request: android.webkit.WebResourceRequest, response: android.webkit.WebResourceResponse) {
                    TrailerDiagnostics.record(context, "WEBVIEW HTTP error status=${response.statusCode} url=${request.url.toString().take(220)}")
                }

                override fun onReceivedError(
                    view: WebView,
                    request: android.webkit.WebResourceRequest,
                    error: android.webkit.WebResourceError
                ) {
                    super.onReceivedError(view, request, error)
                    TrailerDiagnostics.record(context, "WEBVIEW load error code=${error.errorCode} mainFrame=${request.isForMainFrame} description=${error.description} url=${request.url.toString().take(180)}")
                    if (request.isForMainFrame) {
                        Log.e("EinthusanTrailer", "YouTube page failed: ${error.errorCode} ${error.description}")
                        currentOnPlaybackError.value()
                    }
                }
            }

            val html = """
                <!doctype html>
                <html><head>
                <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1">
                <meta name="referrer" content="strict-origin-when-cross-origin">
                </head>
                <body style="margin:0;background:#000;overflow:hidden">
                <div id="player" style="position:absolute;inset:0"></div>
                <script>
                  var player;
                  var progressWatch = null;
                  var lastPlaybackTime = 0;
                  var lastProgressAt = 0;
                  function startPlaybackProgressWatch() {
                    if (progressWatch !== null) clearInterval(progressWatch);
                    lastPlaybackTime = player.getCurrentTime() || 0;
                    lastProgressAt = Date.now();
                    progressWatch = setInterval(function() {
                      if (!player || typeof player.getCurrentTime !== 'function') return;
                      var current = player.getCurrentTime() || 0;
                      if (current > lastPlaybackTime + 0.25) {
                        lastPlaybackTime = current;
                        lastProgressAt = Date.now();
                        EinthusanTrailer.ready();
                      } else if (Date.now() - lastProgressAt > 12000) {
                        clearInterval(progressWatch);
                        progressWatch = null;
                        EinthusanTrailer.failed(0);
                      }
                    }, 2000);
                  }
                  function onYouTubeIframeAPIReady() {
                    player = new YT.Player('player', {
                      width: '100%', height: '100%', videoId: '$videoId',
                      playerVars: {autoplay:1, mute:1, controls:0, disablekb:1, fs:0, modestbranding:1,
                        playsinline:1, rel:0, iv_load_policy:3, enablejsapi:1, origin:'https://tv.einthusan.app'},
                      events: {
                        // Player readiness is not proof that playback began. Keep the
                        // native loading timeout active until YouTube reports PLAYING.
                        onReady: function(e) {
                          var frame = e.target.getIframe();
                          var rect = frame.getBoundingClientRect();
                          frame.setAttribute('allow', 'autoplay; encrypted-media; picture-in-picture');
                          EinthusanTrailer.diagnostic('ready viewport=' + Math.round(rect.width) + 'x' + Math.round(rect.height) + ' playerSize=' + e.target.getSize().width + 'x' + e.target.getSize().height + ' videoLoaded=' + e.target.getVideoLoadedFraction());
                          e.target.mute();
                          e.target.playVideo();
                        },
                        onAutoplayBlocked: function() {
                          EinthusanTrailer.autoplayBlocked();
                        },
                        onStateChange: function(e) {
                          EinthusanTrailer.stateChanged(e.data);
                          if (e.data === YT.PlayerState.PLAYING) {
                            startPlaybackProgressWatch();
                          } else if (e.data === YT.PlayerState.ENDED) {
                            if (progressWatch !== null) clearInterval(progressWatch);
                            progressWatch = null;
                            EinthusanTrailer.ended();
                          } else if (e.data === YT.PlayerState.PAUSED || e.data === YT.PlayerState.CUED) {
                            if (progressWatch !== null) clearInterval(progressWatch);
                            progressWatch = null;
                          }
                        },
                        onError: function(e) {
                          if (progressWatch !== null) clearInterval(progressWatch);
                          progressWatch = null;
                          EinthusanTrailer.failed(e.data);
                        }
                      }
                    });
                  }
                  var tag=document.createElement('script');
                  tag.src='https://www.youtube.com/iframe_api';
                  document.head.appendChild(tag);
                </script></body></html>
            """.trimIndent()
            loadDataWithBaseURL("https://tv.einthusan.app/", html, "text/html", "UTF-8", null)
        }
    }
    DisposableEffect(webView) {
        onDispose {
            webView.stopLoading()
            webView.removeJavascriptInterface("EinthusanTrailer")
            webView.loadUrl("about:blank")
            webView.destroy()
        }
    }
    AndroidView(factory = { webView }, update = { }, modifier = modifier)
}
