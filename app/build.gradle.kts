import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Firebase config stays out of Git. Apply the plugin only on machines that have it.
if (file("google-services.json").isFile) {
    apply(plugin = "com.google.gms.google-services")
}

// Google Maps key stays out of Git. Put MAPS_API_KEY=... in local.properties (or an env var).
val mapsApiKey: String = Properties().apply {
    rootProject.file("local.properties").takeIf { it.isFile }?.inputStream()?.use(::load)
}.getProperty("MAPS_API_KEY")?.trim().orEmpty()
    .ifBlank { System.getenv("MAPS_API_KEY")?.trim().orEmpty() }

android {
    namespace = "com.framemate.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.framemate.app"
        // Android 10 이상: MediaStore 저장에 별도 저장소 권한이 필요 없음
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "0.1"

        manifestPlaceholders["MAPS_API_KEY"] = mapsApiKey
        buildConfigField("boolean", "HAS_MAPS_API_KEY", mapsApiKey.isNotBlank().toString())
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    testOptions { unitTests.isIncludeAndroidResources = true }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val cameraxVersion = "1.4.1"

    // Firebase SDK versions are managed together through the Firebase BoM.
    implementation(platform("com.google.firebase:firebase-bom:34.1.0"))
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-auth")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    // Jetpack Compose
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // 화면 이동 (홈 · 학습 · 리포트 · 내 기록)
    implementation("androidx.navigation:navigation-compose:2.8.5")

    // CameraX
    implementation("androidx.camera:camera-core:$cameraxVersion")
    implementation("androidx.camera:camera-camera2:$cameraxVersion")
    implementation("androidx.camera:camera-lifecycle:$cameraxVersion")
    implementation("androidx.camera:camera-view:$cameraxVersion")

    // Google 지도 (여행지 탭)
    implementation("com.google.maps.android:maps-compose:6.4.1")

    implementation("com.google.mlkit:pose-detection:18.0.0-beta5")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")

    // 이미지 표시 (참고 사진 / 촬영 결과)
    implementation("io.coil-kt:coil-compose:2.7.0")

    testImplementation("junit:junit:4.13.2")
}
