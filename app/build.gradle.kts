plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.ghwidget.app"
    compileSdk {
        version = release(36)
    }

    defaultConfig {
        applicationId = "com.ghwidget.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 21
        versionName = "2.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // 개인용: 별도 키스토어 없이 debug 키로 서명해 바로 설치 가능하게 함
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
    androidResources {
        // 휴대폰 설정에서 이 앱만 언어를 고를 수 있게 (Android 13+). 기본 리소스(values)는 영어
        generateLocaleConfig = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

composeCompiler {
    // 날짜 같은 java.time 값을 '바뀌지 않는 값'으로 알려, 같은 값이면 화면을 다시 그리지 않게
    stabilityConfigurationFiles.add(project.layout.projectDirectory.file("compose-stability.conf"))
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.browser)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
