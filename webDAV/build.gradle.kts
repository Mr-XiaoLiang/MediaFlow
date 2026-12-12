plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.lollipop.webdav"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        minSdk = 26
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    // OkHttp 由版本目录统一管理，与主程序保持同一版本（5.5.0）。
    // 以 api 暴露：对外 API（OkHttpSardine 构造函数 / Sardine#get 等）含 okhttp3 类型。
    api(libs.okhttp)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlin.test.junit)
}
