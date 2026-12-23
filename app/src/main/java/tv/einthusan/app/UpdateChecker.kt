package tv.einthusan.app

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.border
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private data class AppUpdate(val versionCode: Long, val versionName: String, val apkUrl: String)

@Composable
fun AppUpdateChecker() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var update by remember { mutableStateOf<AppUpdate?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var downloading by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        update = runCatching {
            BackgroundTaskMonitor.track(context, "updates", "automatic_update_check") {
                withContext(Dispatchers.IO) {
                    findLatestUpdate(PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0)))
                }
            }
        }.getOrNull()
    }

    update?.let { available ->
        AlertDialog(
            onDismissRequest = { update = null },
            title = { Text("EinthusanTV update available") },
            text = { Text("Version ${available.versionName} is available. Download and install it? Android keeps app data when the update is signed with the same key as the installed version.") },
            confirmButton = {
                TextButton(enabled = !downloading, onClick = {
                    downloading = true
                    message = null
                    scope.launch {
                        try {
                            val apk = BackgroundTaskMonitor.track(context, "updates", "apk_download") {
                                withContext(Dispatchers.IO) { downloadApk(available.apkUrl, context.cacheDir) }
                            }
                            val prefs = context.getSharedPreferences("app_updates", 0)
                            prefs.edit().putString("pending_apk_path", apk.absolutePath)
                                .putLong("pending_version_code", available.versionCode)
                                .putBoolean("installer_launched", false).apply()
                            launchApkInstaller(context, apk)
                            update = null
                        } catch (error: Exception) {
                            message = "Could not start the update: ${error.message ?: "unknown error"}"
                        } finally {
                            downloading = false
                        }
                    }
                }) { Text(if (downloading) "Downloading…" else "Update") }
            },
            dismissButton = { TextButton(onClick = { update = null }) { Text("Cancel") } }
        )
    }

    message?.let {
        AlertDialog(onDismissRequest = { message = null }, title = { Text("Update unavailable") },
            text = { Text(it) }, confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } })
    }
}

private fun findLatestUpdate(installedVersion: Long): AppUpdate? {
    // The releases collection can omit newer preview tags from its first page.
    // Discover preview versions from Git refs, then fetch the exact release by tag.
    val refsJson = githubGet(
        "https://api.github.com/repos/Vijaye82/EinthusanTV/git/matching-refs/tags/preview-"
    )
    val refs = JSONArray(refsJson)
    var newestVersion = -1L
    var newestTag: String? = null
    val previewTagPattern = Regex("^refs/tags/preview-(\\d+)$")

    for (i in 0 until refs.length()) {
        val ref = refs.optJSONObject(i) ?: continue
        val tagName = ref.optString("ref")
        val versionCode = previewTagPattern.find(tagName)
            ?.groupValues?.get(1)?.toLongOrNull() ?: continue
        if (versionCode > newestVersion) {
            newestVersion = versionCode
            newestTag = "preview-$versionCode"
        }
    }

    if (newestVersion <= installedVersion) return null
    val tag = newestTag ?: return null
    val releaseJson = githubGet(
        "https://api.github.com/repos/Vijaye82/EinthusanTV/releases/tags/$tag"
    )
    val release = org.json.JSONObject(releaseJson)
    if (release.optBoolean("draft", false)) return null

    val assets = release.optJSONArray("assets") ?: return null
    for (assetIndex in 0 until assets.length()) {
        val asset = assets.optJSONObject(assetIndex) ?: continue
        // Keep compatibility with releases made before the universal APK rename.
        val assetName = asset.optString("name")
        if (assetName == "EinthusanTV.apk" || assetName == "EinthusanTV-preview.apk") {
            val apkUrl = asset.optString("browser_download_url")
            if (apkUrl.startsWith("https://github.com/")) {
                return AppUpdate(newestVersion, "0.1.$newestVersion", apkUrl)
            }
        }
    }
    return null
}

private fun githubGet(url: String): String {
    val connection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 12000
        readTimeout = 15000
        setRequestProperty("Accept", "application/vnd.github+json")
        setRequestProperty("User-Agent", "EinthusanTV-Android")
    }
    try {
        val responseCode = connection.responseCode
        if (responseCode !in 200..299) {
            error("GitHub returned HTTP $responseCode")
        }
        return connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}

private fun downloadApk(url: String, cacheDir: File): File {
    val connection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15000
        readTimeout = 30000
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "EinthusanTV-Android")
    }
    try {
        if (connection.responseCode !in 200..299) error("GitHub returned HTTP ${connection.responseCode}")
        val target = File(cacheDir, "einthusantv-update.apk")
        connection.inputStream.use { input -> target.outputStream().use { output -> input.copyTo(output) } }
        if (target.length() < 1024) error("The downloaded APK is incomplete")
        return target
    } finally {
        connection.disconnect()
    }
}

private fun launchApkInstaller(context: android.content.Context, apk: File) {
    require(apk.isFile && apk.length() >= 1024L) { "The downloaded APK is missing or incomplete" }

    if (android.os.Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
        val settings = Intent(
            android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(settings)
        return
    }

    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
    val install = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
        setDataAndType(uri, "application/vnd.android.package-archive")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        clipData = ClipData.newUri(context.contentResolver, "EinthusanTV update APK", uri)
    }

    // Fail clearly and leave installer_launched=false if Fire OS cannot resolve or
    // start the installer. MainActivity can then retry the pending APK on resume.
    check(install.resolveActivity(context.packageManager) != null) {
        "No package installer is available to open the update"
    }
    context.startActivity(install)

    // Only mark the hand-off after startActivity returns successfully.
    context.getSharedPreferences("app_updates", 0).edit()
        .putBoolean("installer_launched", true)
        .apply()
}

fun resumePendingApkInstall(activity: android.app.Activity) {
    val prefs = activity.getSharedPreferences("app_updates", 0)
    val path = prefs.getString("pending_apk_path", null) ?: return
    val apk = File(path)
    if (!apk.exists() || prefs.getBoolean("installer_launched", false)) return
    if (android.os.Build.VERSION.SDK_INT >= 26 && !activity.packageManager.canRequestPackageInstalls()) return
    launchApkInstaller(activity, apk)
}


@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun UpdateSettingsActionButton(
    label: String,
    onClick: () -> Unit,
    focusRequester: FocusRequester,
    enabled: Boolean = true,
    upFocusRequester: FocusRequester? = null,
    blockDownFocus: Boolean = false
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .focusRequester(focusRequester)
            .graphicsLayer {
                val emphasis = if (focused) 1.045f else 1f
                scaleX = emphasis
                scaleY = emphasis
                shadowElevation = if (focused) 18f else 0f
                clip = false
            }
            .border(
                width = if (focused) 3.dp else 1.dp,
                color = if (focused) Color.White else Color(0xFF777777),
                shape = shape
            )
            .onFocusChanged { focused = it.isFocused }
            .then(
                if (upFocusRequester != null || blockDownFocus) {
                    Modifier.focusProperties {
                        if (upFocusRequester != null) up = upFocusRequester
                        if (blockDownFocus) down = FocusRequester.Cancel
                    }
                } else Modifier
            ),
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (focused) Color(0xFFFF303B) else Color(0xFFE50914),
            contentColor = Color.White,
            disabledContainerColor = Color(0xFF484848),
            disabledContentColor = Color.White.copy(alpha = 0.7f)
        )
    ) {
        Text(label, color = Color.White)
    }
}

@Composable
fun AppUpdateSettingsControls(
    focusRequester: FocusRequester,
    homeFocusRequester: FocusRequester
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var available by remember { mutableStateOf<AppUpdate?>(null) }
    var status by remember { mutableStateOf("Last checked automatically when the app started. You can check again at any time.") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val downloadFocusRequester = remember { FocusRequester() }

    LaunchedEffect(available) {
        if (available != null) {
            // The result button is added only after the network check completes.
            // Move TV focus to it once it exists so the remote can select it.
            kotlinx.coroutines.delay(120)
            runCatching { downloadFocusRequester.requestFocus() }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        UpdateSettingsActionButton(
            label = if (checking) "Checking…" else "Check for updates",
            onClick = {
                if (checking || downloading) return@UpdateSettingsActionButton
                checking = true
                available = null
                status = "Checking for updates…"
                errorMessage = null
                scope.launch {
                    try {
                        val installed = PackageInfoCompat.getLongVersionCode(
                            context.packageManager.getPackageInfo(context.packageName, 0)
                        )
                        val latest = withContext(Dispatchers.IO) { findLatestUpdate(installed) }
                        available = latest
                        status = if (latest == null) "You're up to date." else "Version ${latest.versionName} is available."
                    } catch (error: Exception) {
                        status = "Couldn't check for updates."
                        errorMessage = error.message ?: "Please try again later."
                    } finally {
                        checking = false
                    }
                }
            },
            // Keep this focus target enabled during downloads. Disabling a focused
            // Compose TV button can drop focus out of the update controls.
            enabled = true,
            focusRequester = focusRequester,
            upFocusRequester = homeFocusRequester
        )

        Text(status, color = Color.White)
        available?.let { latest ->
            UpdateSettingsActionButton(
                label = if (downloading) "Downloading…" else "Download and install",
                onClick = {
                    if (downloading || checking) return@UpdateSettingsActionButton
                    downloading = true
                    errorMessage = null
                    scope.launch {
                        try {
                            val apk = withContext(Dispatchers.IO) { downloadApk(latest.apkUrl, context.cacheDir) }
                            context.getSharedPreferences("app_updates", 0).edit()
                                .putString("pending_apk_path", apk.absolutePath)
                                .putLong("pending_version_code", latest.versionCode)
                                .putBoolean("installer_launched", false)
                                .apply()
                            launchApkInstaller(context, apk)
                        } catch (error: Exception) {
                            errorMessage = "Could not start the update: ${error.message ?: "unknown error"}"
                        } finally {
                            downloading = false
                        }
                    }
                },
                // Do not disable the focused download control while work is in
                // progress; its label communicates the state without losing focus.
                enabled = true,
                focusRequester = downloadFocusRequester,
                upFocusRequester = focusRequester,
                blockDownFocus = true
            )
        }
        errorMessage?.let { Text(it) }
    }
}
