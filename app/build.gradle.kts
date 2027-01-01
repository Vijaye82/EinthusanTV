import java.awt.Color as AwtColor
import java.awt.image.BufferedImage
import javax.imageio.ImageIO

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "tv.einthusan.app"
    compileSdk = 35

    defaultConfig {
        val catalogBaseUrl = providers.gradleProperty("einthusanCatalogBaseUrl").orNull ?: "https://einthusantv-k9mh.onrender.com"
        // GitHub Actions may define ARTWORK_SERVICE_BASE_URL as an empty repository
        // variable. Treat blank values as unset so the deployed artwork API default is
        // still embedded in preview APKs instead of silently disabling featured artwork.
        val artworkServiceBaseUrl = providers.gradleProperty("artworkServiceBaseUrl").orNull
            ?.takeIf { it.isNotBlank() }
            ?: providers.environmentVariable("ARTWORK_SERVICE_BASE_URL").orNull
                ?.takeIf { it.isNotBlank() }
            ?: "https://einthusantv-live-artwork.onrender.com"
        buildConfigField("String", "EINTHUSAN_CATALOG_BASE_URL", "\"$catalogBaseUrl\"")
        val crashReportUrl = providers.gradleProperty("einthusanCrashReportUrl").orNull
            ?.takeIf { it.isNotBlank() }
            ?: providers.environmentVariable("EINTHUSAN_CRASH_REPORT_URL").orNull
                ?.takeIf { it.isNotBlank() }
            ?: "https://einthusantv-crashreporter.onrender.com/crash-report"
        buildConfigField("String", "ARTWORK_SERVICE_BASE_URL", "\"$artworkServiceBaseUrl\"")
        buildConfigField("String", "CRASH_REPORT_URL", "\"$crashReportUrl\"")
        val diagnosticZipUrl = providers.gradleProperty("einthusanDiagnosticZipUrl").orNull
            ?.takeIf { it.isNotBlank() }
            ?: providers.environmentVariable("EINTHUSAN_DIAGNOSTIC_ZIP_URL").orNull
                ?.takeIf { it.isNotBlank() }
            ?: "https://einthusantv-crashreporter.onrender.com/crash-report-zip"
        buildConfigField("String", "DIAGNOSTIC_ZIP_URL", "\"$diagnosticZipUrl\"")
        applicationId = "tv.einthusan.app"
        manifestPlaceholders["launcherIcon"] = "@mipmap/einthusantv_launcher"
        manifestPlaceholders["launcherRoundIcon"] = "@mipmap/einthusantv_launcher"
        minSdk = 23
        // Keep the established Android TV target for compatibility with older Fire TV
        // and Google TV devices. This app is distributed as a sideloaded APK, not via Play.
        targetSdk = 28
        val buildNumber = providers.gradleProperty("versionCode").orNull?.toIntOrNull() ?: 1
        versionCode = buildNumber
        versionName = "0.1.$buildNumber"
    }

    signingConfigs {
        create("release") {
            val keystorePath = System.getenv("ANDROID_KEYSTORE_PATH")
            if (!keystorePath.isNullOrBlank()) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.getByName("release")
        }
    }

    lint {
        // Work around an upstream AndroidX lifecycle lint detector binary incompatibility
        // with the Kotlin analysis API used by this project. This detector crashes lint
        // itself; it does not indicate an application source error.
        disable += "NullSafeMutableLiveData"
        // The legacy target SDK is intentional for sideloaded Android TV compatibility;
        // Google Play's target-API policy does not apply to this distribution channel.
        disable += "ExpiredTargetSdkVersion"
    }

    buildFeatures { compose = true; buildConfig = true }

    compileOptions {
        // Backport newer Java library APIs (including java.time) for Fire OS 7 / API 25.
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.security:security-crypto:1.1.0-alpha07")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
    implementation("io.coil-kt:coil-compose:2.7.0")
    // Older Fire OS runtimes lack ThreadLocal.withInitial; use a compatible Jsoup release.
    // Keep the parser compatible with older Fire OS runtimes (no ThreadLocal.withInitial API call).
    implementation("org.jsoup:jsoup:1.14.3")
    // Isolated experiment for the Home-screen YouTube trailer shelf.
    implementation("com.pierfrancescosoffritti.androidyoutubeplayer:core:13.1.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
}


// Materialise the approved artwork stored in res/raw as Android drawable resources.
val generatedBrandRes = layout.buildDirectory.dir("generated/res/brand")
android.sourceSets.getByName("main").res.srcDir(generatedBrandRes)

val generateBrandResources by tasks.registering(Copy::class) {
    from("src/main/res/raw/einthusantv_app_icon_source.png") {
        into("drawable-nodpi")
        rename { "einthusantv_current_app_icon_foreground.png" }
    }
    from("src/main/res/raw/einthusantv_brand_banner_source.png") {
        into("drawable-nodpi")
        rename { "einthusantv_brand_banner.png" }
    }
    from("src/main/res/raw/einthusantv_brand_banner_source.png") {
        into("drawable-nodpi")
        rename { "einthusantv_tv_banner.png" }
    }
    into(generatedBrandRes)
    doLast {
        // Fire OS launchers are more reliable with a concrete raster mipmap than
        // a layered XML drawable. Bake the approved artwork over its brand-dark
        // background so the launcher never has to interpret drawable layer lists.
        val source = file("src/main/res/raw/einthusantv_app_icon_source.png")
        val artwork = ImageIO.read(source) ?: error("Unable to read launcher icon source: $source")
        // Remove transparent padding from the approved logo artwork before
        // placing it in the launcher tile. Fire TV renders app icons inside a
        // relatively conservative safe area, so retain a small outer margin
        // while making the actual logo occupy most of the available tile.
        var left = artwork.width
        var top = artwork.height
        var right = -1
        var bottom = -1
        for (y in 0 until artwork.height) {
            for (x in 0 until artwork.width) {
                if ((artwork.getRGB(x, y) ushr 24) > 8) {
                    if (x < left) left = x
                    if (x > right) right = x
                    if (y < top) top = y
                    if (y > bottom) bottom = y
                }
            }
        }
        if (right < left || bottom < top) {
            left = 0
            top = 0
            right = artwork.width - 1
            bottom = artwork.height - 1
        }
        val raster = BufferedImage(artwork.width, artwork.height, BufferedImage.TYPE_INT_ARGB)
        val graphics = raster.createGraphics()
        graphics.color = AwtColor(9, 6, 21, 255)
        graphics.fillRect(0, 0, raster.width, raster.height)
        val safeInset = (minOf(raster.width, raster.height) * 0.04).toInt()
        val targetWidth = raster.width - safeInset * 2
        val targetHeight = raster.height - safeInset * 2
        graphics.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        graphics.setRenderingHint(java.awt.RenderingHints.KEY_RENDERING, java.awt.RenderingHints.VALUE_RENDER_QUALITY)
        graphics.drawImage(
            artwork,
            safeInset, safeInset, safeInset + targetWidth, safeInset + targetHeight,
            left, top, right + 1, bottom + 1,
            null
        )
        graphics.dispose()
        val output = File(generatedBrandRes.get().asFile, "mipmap-nodpi/einthusantv_launcher.png")
        output.parentFile.mkdirs()
        check(ImageIO.write(raster, "png", output)) { "Unable to write raster launcher icon" }

    }
}
tasks.named("preBuild").configure { dependsOn(generateBrandResources) }
