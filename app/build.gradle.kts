import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Version comes from version.properties (patch auto-increments on every GitHub build)
val ver = Properties().apply { rootProject.file("version.properties").inputStream().use { load(it) } }
val vMajor = ver.getProperty("major").toInt()
val vMinor = ver.getProperty("minor").toInt()
val vPatch = ver.getProperty("patch").toInt()

android {
    namespace = "com.one3infinite.player"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.one3infinite.player"
        minSdk = 24
        targetSdk = 34
        versionCode = vMajor * 10000 + vMinor * 100 + vPatch
        versionName = "$vMajor.$vMinor.$vPatch"
        ndk { abiFilters.add("arm64-v8a") }
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.media3:media3-exoplayer:1.7.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.7.1")
    implementation("androidx.media3:media3-exoplayer-dash:1.7.1")
    implementation("androidx.media3:media3-ui:1.7.1")
    // FFmpeg software decoders (GPL-3.0): AC3, EAC3, DTS, TrueHD, FLAC, Opus, Vorbis, H.264, HEVC, VP8, VP9, AV1
    implementation("io.github.anilbeesetti:nextlib-media3ext:1.7.1-0.9.0")
    // VLC engine fallback (LGPL-2.1): plays almost any format incl. 4K / 10-bit
    implementation("org.videolan.android:libvlc-all:3.7.6")
}
