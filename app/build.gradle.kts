plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("kapt")
    id("org.jetbrains.kotlin.plugin.compose")
}
if (file("google-services.json").isFile) {
    apply(plugin = "com.google.gms.google-services")
}
val releaseSigning = listOf("LIFEOS_STORE_FILE","LIFEOS_STORE_PASSWORD","LIFEOS_KEY_ALIAS","LIFEOS_KEY_PASSWORD").all{!System.getenv(it).isNullOrBlank()}
android {
    signingConfigs {
        if(releaseSigning)create("production"){
            storeFile=file(System.getenv("LIFEOS_STORE_FILE"))
            storePassword=System.getenv("LIFEOS_STORE_PASSWORD")
            keyAlias=System.getenv("LIFEOS_KEY_ALIAS")
            keyPassword=System.getenv("LIFEOS_KEY_PASSWORD")
        }
    }
    buildTypes {
        getByName("release"){
            if(releaseSigning)signingConfig=signingConfigs.getByName("production")
            isMinifyEnabled=false
        }
    }
    namespace = "com.lifeos.app"
    compileSdk = 35
    defaultConfig { applicationId = "com.lifeos.app"; minSdk = 29; targetSdk = 35; versionCode = 36; versionName = "0.36.0"; testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner" }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
    implementation(project(":core"))
    implementation(platform("com.google.firebase:firebase-bom:33.16.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    kapt("androidx.room:room-compiler:2.6.1")
    implementation("net.zetetic:sqlcipher-android:4.6.1")
    implementation("androidx.sqlite:sqlite:2.4.0")
}
kapt { arguments { arg("room.schemaLocation", "$projectDir/schemas") } }
