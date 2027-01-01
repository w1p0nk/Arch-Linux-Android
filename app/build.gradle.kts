plugins {
    id("com.android.application")
}

android {
    namespace = "com.w1p0nk.archlinuxarm64"
    buildToolsVersion = "35.0.1"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.w1p0nk.archlinuxarm64"
        minSdk = 26
        targetSdk = 35
        versionCode = 25
        versionName = "0.4.0"
    }
    flavorDimensions += "testMode"
    productFlavors {
        create("production") {
            dimension = "testMode"
        }
        create("bashTest") {
            dimension = "testMode"
            applicationIdSuffix = ".bashtest"
            versionNameSuffix = "-bash-test"
        }
    }

    signingConfigs {
        create("release") {
            storeFile = file("release-key.jks")
            storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("ANDROID_KEY_ALIAS")
            keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
        }
    }
    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.getByName("release")
        }
    }
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
        resources {
            excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
        }
    }
}

dependencies {
    implementation("org.apache.commons:commons-compress:1.27.1")
    implementation("com.termux.termux-app:terminal-view:0.118.0")
    implementation("org.bouncycastle:bcprov-jdk18on:1.80")
    implementation("org.bouncycastle:bcpg-jdk18on:1.80")
    implementation("org.bouncycastle:bcutil-jdk18on:1.80")
    implementation("org.java-websocket:Java-WebSocket:1.5.6")
    implementation("org.nanohttpd:nanohttpd:2.3.1")
}
