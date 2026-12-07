plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// 固定包名：首次发版前可改，之后不可改（换包名 = 全新 App，不能覆盖安装）。
// 见 docs 立项规格 §1。namespace 与 applicationId 必须同值。
val appId = "io.github.zjh1934.nianbai"

android {
    namespace = appId
    compileSdk = 35

    defaultConfig {
        applicationId = appId
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        ndk { abiFilters += listOf("arm64-v8a") }
    }
}
