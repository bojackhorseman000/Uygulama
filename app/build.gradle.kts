plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.sade.launcher"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.sade.launcher"
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "0.2.2"
    }
    val stableStore = System.getenv("SADE_SIGNING_STORE")
    if (!stableStore.isNullOrBlank()) {
        val stable = signingConfigs.create("stable") {
            storeFile = file(stableStore)
            storePassword = requireNotNull(System.getenv("SADE_SIGNING_PASSWORD"))
            keyAlias = "sade-launcher"
            keyPassword = storePassword
            storeType = "PKCS12"
        }
        buildTypes.getByName("release").signingConfig = stable
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
}
