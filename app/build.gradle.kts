plugins {
    id("com.android.application")
}

android {
    namespace = "com.w1p0nk.archlinuxarm64"
    compileSdk = 35

    defaultConfig {
        // Separate package so this test build can coexist with the installed prototype.
        applicationId = "com.w1p0nk.archlinuxarm64.next"
        minSdk = 26
        targetSdk = 35
        versionCode = 15
        versionName = "0.3.0"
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
    implementation("org.java-websocket:Java-WebSocket:1.5.6")
    implementation("org.nanohttpd:nanohttpd:2.3.1")
}
