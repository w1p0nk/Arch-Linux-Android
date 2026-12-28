plugins {
    id("com.android.application")
}

android {
    namespace = "com.w1p0nk.archlinuxarm64"
    compileSdk = 35

    sourceSets {
        getByName("main") {
            assets.srcDir("src/main/assets")
        }
    }

    androidResources {
        // Keep the runtime archive as a normal APK asset, not a resource.
        noCompress += "gz"
    }

    defaultConfig {
        // Separate package so this test build can coexist with the installed prototype.
        applicationId = "com.w1p0nk.archlinuxarm64.next"
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "0.2.2"
    }
}

dependencies {
    implementation("org.apache.commons:commons-compress:1.27.1")
}
