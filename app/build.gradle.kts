plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.smartedit.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.smartedit.app"
        minSdk = 26          // required for MediaCodec async APIs used by Media3 Transformer
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0-mvp"
    }

    buildFeatures {
        compose = true
    }

    // Kotlin 1.9.24 needs the Compose Compiler wired this way (there is no
    // "org.jetbrains.kotlin.plugin.compose" Gradle plugin for Kotlin < 2.0 —
    // that plugin only exists from Kotlin 2.0.0 onward). 1.5.14 is the
    // officially documented Compose Compiler version for Kotlin 1.9.24.
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation(project(":core"))

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.4")
    // collectAsStateWithLifecycle() (used in EditorScreen.kt) lives here —
    // neither of the two lifecycle artifacts above provide it.
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.4")
    implementation("androidx.activity:activity-compose:1.9.1")

    // The base Activity theme in themes.xml ("Theme.Material3.DayNight.*")
    // is defined by this artifact, not by Compose Material3 — Compose
    // Material3 (below) only provides @Composable UI, not XML theme
    // resources. Without this, the manifest's android:theme reference
    // fails to resolve at build time.
    implementation("com.google.android.material:material:1.12.0")

    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")

    // Media3: ExoPlayer for preview playback, Transformer for real audio
    // extraction and final export (both operate on real media, no mocks).
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")
    implementation("androidx.media3:media3-transformer:1.4.1")
    implementation("androidx.media3:media3-common:1.4.1")
    implementation("androidx.media3:media3-effect:1.4.1")

    implementation("androidx.documentfile:documentfile:1.0.1")

    testImplementation("junit:junit:4.13.2")
}
