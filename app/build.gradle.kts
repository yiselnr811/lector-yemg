import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

// Variables de firma: entorno (GitHub Actions / Termux) o gradle.properties locales. Nunca en el repo.
fun cfg(name: String): String? =
    System.getenv(name)?.takeIf { it.isNotBlank() } ?: providers.gradleProperty(name).orNull?.takeIf { it.isNotBlank() }

val ksB64 = cfg("KEYSTORE_BASE64")
val ksPass = cfg("KEYSTORE_PASSWORD")
val ksAlias = cfg("KEY_ALIAS")
val ksKeyPass = cfg("KEY_PASSWORD")
val signingReady = listOf(ksB64, ksPass, ksAlias, ksKeyPass).all { it != null }
val keystoreFile = layout.buildDirectory.file("signing/release.jks").get().asFile

if (signingReady) {
    keystoreFile.parentFile.mkdirs()
    keystoreFile.writeBytes(Base64.getMimeDecoder().decode(ksB64!!))
} else if (gradle.startParameter.taskNames.any { it.contains("release", ignoreCase = true) }) {
    throw GradleException(
        "Build release bloqueado: faltan KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS o KEY_PASSWORD. " +
        "No se genera ningún certificado sustituto."
    )
}

android {
    namespace = "com.yemg.lector"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.yemg.lector"   // NO CAMBIAR NUNCA tras la primera publicación
        minSdk = 26
        targetSdk = 35
        versionCode = (cfg("VERSION_CODE") ?: "1").toInt()  // debe crecer en cada actualización
        versionName = cfg("VERSION_NAME") ?: "1.0.0"
        // Reduce el tamaño (OpenCV + Tesseract nativos). Sin x86: no corre en emuladores x86.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }
    androidResources { noCompress += "traineddata" }

    signingConfigs {
        if (signingReady) {
            create("release") {
                storeFile = keystoreFile
                storePassword = ksPass
                keyAlias = ksAlias
                keyPassword = ksKeyPass
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (signingReady) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}

dependencies {
    implementation(project(":license-core"))
    testImplementation("junit:junit:4.13.2")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    implementation("com.google.crypto.tink:tink-android:1.15.0")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.camera:camera-core:1.4.1")
    implementation("androidx.camera:camera-camera2:1.4.1")
    implementation("androidx.camera:camera-lifecycle:1.4.1")
    implementation("androidx.camera:camera-view:1.4.1")
    implementation("com.google.zxing:core:3.5.3")   // lector de QR 100% offline
    implementation("org.opencv:opencv:4.10.0")
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.7.0")
}
