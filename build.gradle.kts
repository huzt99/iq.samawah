plugins {
    id("com.android.application") version "8.7.3"
    id("org.jetbrains.kotlin.android") version "2.0.21"
    id("com.google.gms.google-services") version "4.4.2"
}
android {
    namespace = "iq.samawah.dawam"
    compileSdk = 35
    defaultConfig { applicationId = "iq.samawah.dawam"; minSdk = 26; targetSdk = 35; versionCode = 2; versionName = "2.0" }
    sourceSets["main"].manifest.srcFile("AndroidManifest.xml")
    sourceSets["main"].java.setSrcDirs(listOf("src"))
    signingConfigs { create("release") {
        storeFile = file("release.keystore"); storeType = "pkcs12"
        storePassword = System.getenv("KEY_PASS"); keyAlias = "dawam"; keyPassword = System.getenv("KEY_PASS")
    } }
    buildTypes { getByName("release") { signingConfig = signingConfigs.getByName("release") } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
}
