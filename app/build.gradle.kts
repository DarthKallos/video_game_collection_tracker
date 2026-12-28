plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.example.cartfolio"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.cartfolio"
        minSdk = 26
        targetSdk = 35
        // The release workflow passes these in. Other builds use the number in version.txt.
        versionCode = (project.findProperty("versionCode") as String?)?.toInt() ?: 1
        versionName = (project.findProperty("versionName") as String?) 
            ?: rootProject.file("version.txt").readText().trim()

        // The GitHub repository ("owner/name") the app checks for new releases.
        // Set it in gradle.properties (cartfolio.githubRepo=...); the release workflow sets it automatically.
        val repo = (project.findProperty("cartfolio.githubRepo") as String?) ?: ""
        buildConfigField("String", "GITHUB_REPO", "\"$repo\"")
    }

    // Release signing comes from environment variables so no keys live in the repo.
    // Every release must be signed with the same key or Android will refuse to update.
    val keystorePath = System.getenv("CARTFOLIO_KEYSTORE")
    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("CARTFOLIO_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("CARTFOLIO_KEY_ALIAS")
                keyPassword = System.getenv("CARTFOLIO_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            if (keystorePath != null) signingConfig = signingConfigs.getByName("release")
            // Strip unused code and resources to keep the download small
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
        buildConfig = true
    }
}

dependencies {
    // Compose
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // AndroidX
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")

    // Local database
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // Game pictures
    implementation("io.coil-kt:coil-compose:2.7.0")

    // On-device box reading (text + barcode). These use the models shared through
    // Google Play services instead of bundling them, which keeps the APK much smaller.
    implementation("com.google.android.gms:play-services-mlkit-text-recognition:19.0.1")
    implementation("com.google.android.gms:play-services-mlkit-barcode-scanning:18.3.1")
    // Live barcode scanner screen (provided by Google Play services; no camera permission needed)
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")

    // Drag-to-reorder for the custom sort
    implementation("sh.calvin.reorderable:reorderable:2.4.3")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
