import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "ch.findino.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "ch.findino.app"
        minSdk = 29
        targetSdk = 36
        // CI sets the run number, which is also the release tag "test-<number>"; the updater compares it.
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = System.getenv("GITHUB_RUN_NUMBER")?.let { "test-$it" } ?: "1.0"
        testInstrumentationRunner = "ch.findino.app.Spieltest"
    }

    // A debug key kept in the repository, so that APKs built on any machine or in CI
    // carry the same signature and can be installed over each other.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }

        // The upload key for Google Play. It is never committed: its location and passwords
        // come from keystore.properties in the project root (see keystore.properties.example)
        // or from the FINDINO_UPLOAD_* environment variables (for CI).
        val keystoreProps = Properties().apply {
            val f = rootProject.file("keystore.properties")
            if (f.exists()) f.inputStream().use { load(it) }
        }
        fun setting(key: String, env: String): String? =
            keystoreProps.getProperty(key) ?: System.getenv(env)
        val uploadStore = setting("storeFile", "FINDINO_UPLOAD_STORE_FILE")
        if (uploadStore != null) {
            create("upload") {
                storeFile = rootProject.file(uploadStore)
                storePassword = setting("storePassword", "FINDINO_UPLOAD_STORE_PASSWORD")
                keyAlias = setting("keyAlias", "FINDINO_UPLOAD_KEY_ALIAS")
                keyPassword = setting("keyPassword", "FINDINO_UPLOAD_KEY_PASSWORD")
            }
        }
    }

    // BuildConfig.DEBUG switches the updater on in test versions only.
    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.findByName("upload")
        }
    }

    // The painted pictures are JPEGs and the voice clips MP3s: kept uncompressed so they can be opened directly.
    androidResources {
        noCompress += listOf("jpg", "webp", "mp3")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}
