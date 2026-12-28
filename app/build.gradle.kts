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
        versionCode = 7
        versionName = "0.2.5"
    }
}

dependencies {
    implementation("org.apache.commons:commons-compress:1.27.1")
}
