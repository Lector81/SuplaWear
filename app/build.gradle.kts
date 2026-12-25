plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "pl.lector.suplawear"
    compileSdk = 35
    defaultConfig {
        applicationId = "pl.lector.suplawear"
        minSdk = 30                 // Wear OS 3: Galaxy Watch4 i nowsze
        targetSdk = 34
        versionCode = 10
        versionName = "0.4.3"
        if (project.hasProperty("stara")) { versionCode = 1; versionName = "0.0.1" }     // do testu aktualizacji z GitHuba
        ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86_64") }   // zegarki Samsunga sa 32-bitowe, x86_64 = emulator
        externalNativeBuild { cmake { arguments += "-DANDROID_STL=c++_static" } }
    }
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt") } }
    signingConfigs {
        // Staly klucz (plik poza repozytorium) pozwala instalowac nowe wersje bez odinstalowywania starej
        System.getenv("KLUCZ_PLIK")?.let { p ->
            create("staly") { storeFile = file(p); storeType = "pkcs12"; storePassword = "suplawear"; keyAlias = "suplawear"; keyPassword = "suplawear" }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("staly") ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
}

dependencies {
    val wear = "1.4.1"
    implementation("androidx.wear.compose:compose-material:$wear")
    implementation("androidx.wear.compose:compose-foundation:$wear")
    implementation("androidx.wear.compose:compose-navigation:$wear")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.wear:wear-input:1.2.0-alpha02")
    implementation("androidx.wear.tiles:tiles:1.4.1")
    implementation("androidx.wear.protolayout:protolayout:1.2.1")
    implementation("androidx.concurrent:concurrent-futures:1.2.0")
    testImplementation("junit:junit:4.13.2")
}
