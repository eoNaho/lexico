plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
val releasePath = System.getenv("LEXICO_KEYSTORE_PATH")
val releaseStorePassword = System.getenv("LEXICO_STORE_PASSWORD")
val releaseKeyAlias = System.getenv("LEXICO_KEY_ALIAS")
val releaseKeyPassword = System.getenv("LEXICO_KEY_PASSWORD")
val releaseReady = listOf(releasePath, releaseStorePassword, releaseKeyAlias, releaseKeyPassword).all { !it.isNullOrBlank() }

android {
    namespace = "com.lexico.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.lexico.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 5
        versionName = "0.5-local"
    }
    if (releaseReady) {
        signingConfigs {
            create("lexicoRelease") {
                storeFile = file(releasePath!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                storeType = "PKCS12"
            }
        }
        buildTypes.getByName("release") {
            signingConfig = signingConfigs.getByName("lexicoRelease")
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { jvmToolchain(17) }
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
