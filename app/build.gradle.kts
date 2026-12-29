plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.practice.study"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.practice.study"
        minSdk = 29
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    // 扫码确认网页登录：zxing-android-embedded 提供现成的扫码界面与相机权限处理
    implementation(libs.zxing.embedded)
    implementation(libs.zxing.core)
    // 强制下线推送：WebSocket 长连接客户端（纯 Java，无传递依赖）
    implementation(libs.java.websocket)
    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}