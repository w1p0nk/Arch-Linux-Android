plugins {
    id("com.android.application")
}

android {
    namespace = "com.w1p0nk.archlinuxarm64"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.w1p0nk.archlinuxarm64"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "0.2.0"
    }
}

dependencies {
    implementation("org.apache.commons:commons-compress:1.27.1")
}
