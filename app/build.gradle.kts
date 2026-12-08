import java.security.KeyStore
import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.shaurma.vpn"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.shaurma.vpn"
        minSdk = 24
        targetSdk = 34
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "1.0"

        // Адрес сервера в сборку попадает только зашифрованным (расшифровка — Sx.kt); в открытом виде его в коде нет
        val apiUrl = System.getenv("API_URL")?.takeIf { it.isNotBlank() } ?: "http://78.154.103.10:13666"
        val xk = "s7!Hw#2qZk".toByteArray()
        fun xorHex(s: String) = s.toByteArray().mapIndexed { i, b -> "%02x".format((b.toInt() xor xk[i % xk.size].toInt()) and 0xFF) }.joinToString("")
        buildConfigField("String", "API_ENC", "\"${xorHex(apiUrl)}\"")

        // Отпечаток ключа подписи зашивается в сборку, чтобы на старте проверить: apk собран и подписан именно нами,
        // а не кем-то, кто разобрал и пересобрал приложение из открытых исходников под своим ключом.
        val ks = KeyStore.getInstance("JKS")
        file("shaurma.jks").inputStream().use { ks.load(it, "shaurma123".toCharArray()) }
        val cert = ks.getCertificate("shaurma")
        val sigHash = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
            .joinToString("") { b -> "%02x".format(b) }
        buildConfigField("String", "SIG_ENC", "\"${xorHex(sigHash)}\"")
        buildConfigField("String", "BOT_ENC", "\"${xorHex("https://t.me/ShawarmaVPNbot")}\"")

        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    // Постоянный ключ подписи: каждая новая сборка ставится поверх старой без удаления приложения
    signingConfigs {
        create("shaurma") {
            storeFile = file("shaurma.jks")
            storePassword = "shaurma123"
            keyAlias = "shaurma"
            keyPassword = "shaurma123"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("shaurma")
        }
    }

    buildFeatures {
        buildConfig = true
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true // ядро Xray лежит как libxray.so и должно извлекаться на диск
        }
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
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}
