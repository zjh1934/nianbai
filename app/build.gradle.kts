plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// 固定包名：首次发版后不可改（换包名 = 全新 App，不能覆盖安装）。
val appId = "io.github.zjh1934.nianbai"
val appVersion = rootProject.file("version.txt").readText().trim()
    .ifBlank { error("version.txt 为空") }

// 固定签名：CI 从 GitHub Secret 解码同一把 keystore 注入环境变量。
// 不写死密码、不把私钥放进仓库；缺任一项都不建 signingConfig（本地会落到
// 默认 debug 签名），由 CI 的「签名证书固定校验」拿 apksigner 实查拦住，
// 随机 debug 签名的包会让用户每次升级都卸载重装。
val ksFile = System.getenv("NIANBAI_KEYSTORE")?.let { rootProject.file(it) }
val storePass = System.getenv("NIANBAI_STORE_PASSWORD")
val keyPass = System.getenv("NIANBAI_KEY_PASSWORD")
val signAlias = System.getenv("NIANBAI_KEY_ALIAS")
val signReady = ksFile?.exists() == true && !storePass.isNullOrBlank() &&
    !keyPass.isNullOrBlank() && !signAlias.isNullOrBlank()

android {
    namespace = appId
    compileSdk = 35
    defaultConfig {
        applicationId = appId
        minSdk = 26
        targetSdk = 35
        versionCode = 28
        versionName = appVersion
        ndk { abiFilters += listOf("arm64-v8a") }
    }
    signingConfigs {
        if (signReady) create("nianbai") {
            storeFile = ksFile!!
            storePassword = storePass
            keyAlias = signAlias
            keyPassword = keyPass
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = false
        }
    }
    buildTypes {
        debug {
            isMinifyEnabled = false
            if (signReady) signingConfig = signingConfigs.getByName("nianbai")
        }
        release {
            isMinifyEnabled = false
            if (signReady) signingConfig = signingConfigs.getByName("nianbai")
        }
    }
    // JNI 桥（极薄转发上游 qt_* C ABI）由 Gradle 增量编译；
    // libqwen.so 由 scripts/build_native.sh 从仓内 vendor 的上游源码交叉编译。
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}
dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.kotlinx.coroutines.android)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
    testImplementation("junit:junit:4.13.2")
}
