plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.lucid.player"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.lucid.player"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "2.0"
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
    lint {
        abortOnError = false
    }
}

dependencies {
    // MediaSessionCompat + MediaMetadataCompat + PlaybackStateCompat
    implementation("androidx.media:media:1.7.0")
    implementation("com.google.android.gms:play-services-auth:21.3.0")
    implementation("com.caverock:androidsvg-aar:1.4")
}
