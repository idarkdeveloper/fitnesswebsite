plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("io.github.takahirom.roborazzi")
}

// The Mizan Android app (Kotlin + Jetpack Compose).
val mzVersionCode = (project.findProperty("mzVersionCode") as String?)?.toIntOrNull() ?: 1
val ksFile = System.getenv("PF_KEYSTORE_FILE")
val ksPass = System.getenv("PF_KEYSTORE_PASSWORD")

android {
    namespace = "io.github.idarkdeveloper.mizan"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.idarkdeveloper.mizan"
        minSdk = 26
        targetSdk = 36
        versionCode = mzVersionCode
        versionName = "0.1.$mzVersionCode"
    }
    signingConfigs {
        if (ksFile != null && ksPass != null) create("release") {
            storeFile = file(ksFile); storePassword = ksPass; keyAlias = "pulsefit"; keyPassword = ksPass
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_21; targetCompatibility = JavaVersion.VERSION_21 }
    kotlin { jvmToolchain(21) }
    buildFeatures { compose = true }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { test ->
                // Screenshot tests render the screens on the build machine (no phone needed).
                test.systemProperty("robolectric.graphicsMode", "NATIVE")
                // Robolectric downloads its Android files while the tests run. Maven Central refuses some of those requests,
                // so use Google's mirror of it unless told otherwise.
                test.systemProperty("robolectric.dependency.repo.url", System.getenv("ROBOLECTRIC_REPO") ?: "https://maven-central.storage-download.googleapis.com/maven2")
                System.getenv("ROBOLECTRIC_PROXY_PORT")?.let { test.systemProperty("robolectric.dependency.proxy.host", "127.0.0.1"); test.systemProperty("robolectric.dependency.proxy.port", it) }
            }
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.09.00"))
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.health.connect:connect-client:1.1.0")
    // Barcodes: Google's own scanner screen (no camera permission here); Play services installs its module.
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
    // "Share to Mizan": reading a scale report's text on the phone (the model comes from Play services, so the download stays small).
    implementation("com.google.android.gms:play-services-mlkit-text-recognition:19.0.1")

    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.50.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.50.0")
}

// The exercise photos are the web app's own files (../img). They are copied in at build time, not duplicated in git.
val webImages = tasks.register<Copy>("webImages") {
    from("../../img") { include("*.webp") }
    into(layout.buildDirectory.dir("webAssets/img"))
}
// Mizan's own demo clips (../video), the same way.
val webClips = tasks.register<Copy>("webClips") {
    from("../../video") { include("*.mp4") }
    into(layout.buildDirectory.dir("webAssets/video"))
}
android.sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("webAssets"))
tasks.named("preBuild") { dependsOn(webImages, webClips) }

// A failing test prints its whole message, so a failure seen only on GitHub can be understood from its log.
tasks.withType<Test>().configureEach {
    testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
