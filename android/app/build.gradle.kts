plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Die Version steht nur in gradle.properties (appVersionName). Der versionCode ergibt sich daraus:
// 1.2.3 -> 10203. So bleibt er bei jeder SemVer-Erhöhung aufsteigend.
val appVersionName: String = providers.gradleProperty("appVersionName").get()
val appVersionCode: Int = appVersionName.substringBefore('-').split('.').map { it.toInt() }.let { parts ->
    require(parts.size == 3 && parts[1] < 100 && parts[2] < 100) { "appVersionName muss Major.Minor.Patch sein: $appVersionName" }
    parts[0] * 10_000 + parts[1] * 100 + parts[2]
}

// Die Signatur kommt aus Umgebungsvariablen (CI-Secrets). Fehlen sie, entsteht eine unsignierte Release-APK.
val releaseKeystore: String? = providers.environmentVariable("ANDROID_KEYSTORE_FILE").orNull?.takeIf { it.isNotBlank() }

android {
    namespace = "io.github.computerhof.kipodcast"
    // 37.1 (Minor-API-Level 1): verlangt von Compose 1.13 (BOM 2026.12.00). Auf ubuntu-latest vorinstalliert.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "io.github.computerhof.kipodcast"
        minSdk = 34
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName
    }

    androidResources {
        localeFilters += listOf("de", "en")
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = providers.environmentVariable("ANDROID_KEYSTORE_PASSWORD").orNull
                keyAlias = providers.environmentVariable("ANDROID_KEY_ALIAS").orNull
                keyPassword = providers.environmentVariable("ANDROID_KEY_PASSWORD").orNull
            }
        }
    }

    buildTypes {
        debug {
            // Eigene Kennung, damit Debug- und Release-App nebeneinander installiert sein können.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    lint {
        lintConfig = file("lint.xml")
        abortOnError = true
        checkReleaseBuilds = true
    }
}

dependencies {
    implementation(project(":core"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)

    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.window)
    implementation(libs.androidx.glance.appwidget)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.guava)

    testImplementation(libs.junit)

    constraints {
        // Media3 bringt Guava 33.3.1 mit; das ist von GHSA-xxph-c9ww-hj94 (CVE-2026-102554) betroffen.
        // Die App deserialisiert keine Java-Objekte, die Lücke ist hier kaum erreichbar – die APK soll die
        // betroffene Version trotzdem nicht enthalten. Entfernen, sobald Media3 selbst >= 33.7.2 verlangt.
        implementation(libs.guava) {
            because("GHSA-xxph-c9ww-hj94: Speicherüberlauf bei der Deserialisierung, behoben in 33.7.2")
        }
    }
}
