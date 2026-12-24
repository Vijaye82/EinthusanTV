package tv.einthusan.app

import android.content.Context
import android.media.MediaCodecList
import android.os.Build
import android.webkit.WebView

/**
 * Read-only snapshot of Android's advertised video decoder capabilities.
 * This does not instantiate codecs or alter YouTube/WebView playback.
 */
internal object TrailerCodecDiagnostics {
    fun read(context: Context): String = buildString {
        appendLine("DEVICE / WEBVIEW DECODER CAPABILITIES")
        appendLine("manufacturer=${Build.MANUFACTURER} model=${Build.MODEL}")
        appendLine("device=${Build.DEVICE} product=${Build.PRODUCT}")
        appendLine("androidRelease=${Build.VERSION.RELEASE} sdk=${Build.VERSION.SDK_INT}")
        val webViewPackage = runCatching {
            if (Build.VERSION.SDK_INT >= 26) WebView.getCurrentWebViewPackage()?.let {
                "${it.packageName} version=${it.versionName} code=${it.longVersionCode}"
            } else "API < 26; package version API unavailable"
        }.getOrElse { "unavailable: ${it.javaClass.simpleName}: ${it.message}" }
        appendLine("webView=$webViewPackage")
        appendLine("codecHardwareFlags=${if (Build.VERSION.SDK_INT >= 29) "reported by platform" else "not exposed by this Android API level; names below are not proof of acceleration"}")
        appendLine("videoDecoderList:")
        val mimeTypes = setOf(
            "video/av01",       // AV1
            "video/avc",        // H.264 / AVC
            "video/x-vnd.on2.vp9",
            "video/hevc"
        )
        val codecs = runCatching { MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos }
            .getOrElse {
                appendLine("  enumeration failed: ${it.javaClass.simpleName}: ${it.message}")
                emptyArray()
            }
        var matches = 0
        codecs.filterNot { it.isEncoder }.forEach { info ->
            info.supportedTypes.filter { type -> mimeTypes.any { it.equals(type, ignoreCase = true) } }
                .forEach { type ->
                    matches++
                    val hardware = if (Build.VERSION.SDK_INT >= 29) runCatching { info.isHardwareAccelerated }.getOrNull()?.toString() ?: "unknown" else "not-reported"
                    val software = if (Build.VERSION.SDK_INT >= 29) runCatching { info.isSoftwareOnly }.getOrNull()?.toString() ?: "unknown" else "not-reported"
                    val vendor = if (Build.VERSION.SDK_INT >= 29) runCatching { info.isVendor }.getOrNull()?.toString() ?: "unknown" else "not-reported"
                    val profiles = runCatching {
                        info.getCapabilitiesForType(type).profileLevels
                            .joinToString(",") { level -> "profile=${level.profile}:level=${level.level}" }
                            .ifBlank { "not-reported" }
                    }.getOrDefault("unavailable")
                    appendLine("  mime=$type name=${info.name} hardwareAccelerated=$hardware softwareOnly=$software vendor=$vendor profiles=$profiles")
                }
        }
        if (matches == 0) appendLine("  No matching regular video decoders reported.")
        appendLine("Note: advertised decoder support does not prove which codec YouTube selected or which decoder its WebView actually used during a trailer.")
    }
}
