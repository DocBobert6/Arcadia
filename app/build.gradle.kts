plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "app.arcadia"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.arcadia"
        minSdk = 24
        targetSdk = 36
        versionCode = 15
        versionName = "0.3.3"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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
    buildFeatures {
        compose = true
        // v0.1.6: DiagnosticsCapture reads the app version from
        // BuildConfig (reliable on device and under Robolectric,
        // where PackageManager's versionName can be null). AGP 8
        // does not generate BuildConfig unless asked.
        buildConfig = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.10.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    // No Material 3 dependency: ArcadiaUI (Phase 1.5) is built from
    // BasicText + foundation primitives only, so no M3 colour or
    // typography can leak onto a screen. Do not re-add it for UI.
    // foundation + animation are direct dependencies on purpose:
    // they used to arrive transitively via material3, and removing
    // it silently dropped them from the classpath (CI caught this
    // as unresolved foundation/animation references in 0.1.5).
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.documentfile:documentfile:1.0.1")

    // Startup-path gate (Robolectric): the gate exists because green
    // CI and ordinary APK checks have missed launch deaths before
    // (Rosie S4: manifest named a class that did not exist). The
    // test launches MainActivity and asserts the boot screen renders
    // without crashing — with no native code present, since the core
    // is only ever loaded on game start.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    // Instrumented core-load gate (CoreLoadTest): runs on an arm64
    // device/emulator only — see the test's header for why CI does
    // not run it on x86_64 hosted runners.
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core:1.6.1")
}
