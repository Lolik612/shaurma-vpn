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
        val apiEnc = apiUrl.toByteArray().mapIndexed { i, b -> "%02x".format((b.toInt() xor xk[i % xk.size].toInt()) and 0xFF) }.joinToString("")
        buildConfigField("String", "API_ENC", "\"$apiEnc\"")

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
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
}
