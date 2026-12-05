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
    compileSdk = 34
    defaultConfig {
        applicationId = "com.one3infinite.player"
        minSdk = 24
        targetSdk = 34
        versionCode = vMajor * 10000 + vMinor * 100 + vPatch
        versionName = "$vMajor.$vMinor.$vPatch"
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.4.1")
    implementation("androidx.media3:media3-exoplayer-dash:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")
}
