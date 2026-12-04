plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    // Renders the real Compose screens on the JVM for README screenshots (./gradlew recordPaparazziDebug).
    id("app.cash.paparazzi")
}

// The release key and its password never go in this repo. Without them, release builds fall back to the debug key so anyone can build.
val releaseStoreFile = providers.gradleProperty("foyer.releaseStoreFile").orNull
    ?.let { file(it) }?.takeIf { it.isFile }
val releasePassword: String? = releaseStoreFile?.let {
    System.getenv("FOYER_RELEASE_PASSWORD")?.takeIf { it.isNotEmpty() }
        ?: runCatching {
            providers.exec {
                commandLine("security", "find-generic-password", "-s", "foyer-release-keystore", "-w")
                isIgnoreExitValue = true
            }.standardOutput.asText.get().trim().takeIf { it.isNotEmpty() }
        }.getOrNull()
}

val releaseCertSha256: String = Regex("""RELEASE_CERT_SHA256="\$\{FOYER_RELEASE_CERT_SHA256:-([0-9a-f]{64})\}"""")
    .find(rootProject.file("tools/foyer.sh").readText())?.groupValues?.get(1)
    ?: error("RELEASE_CERT_SHA256 not found in tools/foyer.sh")

android {
    namespace = "io.github.pedrograu.foyer"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.pedrograu.foyer"
        minSdk = 26
        targetSdk = 34
        versionCode = 6
        versionName = "0.3.3"
        buildConfigField("String", "RELEASE_CERT_SHA256", "\"$releaseCertSha256\"")
    }

    signingConfigs {
        if (releaseStoreFile != null && releasePassword != null) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releasePassword
                keyAlias = "foyer"
                keyPassword = releasePassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Debug builds run Compose several times slower, which is very visible on a low-end
            // TV: install this one for real use.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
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
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.tv:tv-material:1.0.0")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt:coil-compose:2.7.0")

    val room = "2.6.1"
    implementation("androidx.room:room-runtime:$room")
    implementation("androidx.room:room-ktx:$room")
    ksp("androidx.room:room-compiler:$room")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
