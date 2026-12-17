plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.ymsafesch"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.ymsafesch"
        minSdk = 26          // java.time 사용
        targetSdk = 34
        versionCode = 1
        setProperty("archivesBaseName", "YmSafeSch")
        versionName = "1.0"
    }
    // 고정 서명 키: GitHub에서 다시 빌드해도 서명이 같아서 지우지 않고 업데이트할 수 있음
    signingConfigs {
        create("fixed") {
            storeFile = file("ymsafesch.keystore")
            storePassword = "android"
            keyAlias = "ymsafesch"
            keyPassword = "android"
        }
    }
    buildTypes {
        debug { signingConfig = signingConfigs.getByName("fixed") }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("fixed")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.core:core-ktx:1.13.1")
}
