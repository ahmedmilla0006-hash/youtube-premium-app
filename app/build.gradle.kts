plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.ypremium.app"
    compileSdk = 35
    val buildNumber = providers.environmentVariable("GITHUB_RUN_NUMBER").orElse("7").get().toInt()
    defaultConfig {
        applicationId = "com.ypremium.app"
        minSdk = 23
        targetSdk = 35
        versionCode = buildNumber
        versionName = "1.4.$buildNumber"
    }
    buildFeatures { buildConfig = true }
    defaultConfig {
        buildConfigField("String", "YOUTUBE_API_KEY", "\"${providers.gradleProperty("YOUTUBE_API_KEY").orElse("").get()}\"")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    signingConfigs {
        create("stable") {
            val keyPath = System.getenv("ANDROID_KEYSTORE_PATH")
                ?: error("ANDROID_KEYSTORE_PATH is required for a stable APK signature")
            val signingPassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                ?: error("ANDROID_KEYSTORE_PASSWORD GitHub Secret is required")
            storeFile = file(keyPath)
            storePassword = signingPassword
            keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                ?: error("ANDROID_KEY_ALIAS GitHub Secret is required")
            keyPassword = signingPassword
        }
    }
    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("stable")
        }
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.gms:play-services-auth:21.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
    implementation("androidx.media3:media3-session:1.5.1")

    // Isolated YouTube extraction experiment; existing player/UI remain unchanged.
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.27.1")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.5")
}
