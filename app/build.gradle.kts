plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.aya.youtube"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.aya.youtube"
        minSdk = 23
        targetSdk = 35
        versionCode = 4
        versionName = "1.3"
    }
    buildFeatures { buildConfig = true }
    defaultConfig {
        buildConfigField("String", "YOUTUBE_API_KEY", "\"${providers.gradleProperty("YOUTUBE_API_KEY").orElse("").get()}\"")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
}