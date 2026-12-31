plugins { id("com.android.application"); id("org.jetbrains.kotlin.android"); id("org.jetbrains.kotlin.plugin.compose") }
android {
    namespace = "ir.mardin.vpn"; compileSdk = 35
    buildToolsVersion = "35.0.0"
    defaultConfig { applicationId = "ir.mardin.vpn"; minSdk = 26; targetSdk = 35; ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }; versionCode = 25; versionName = "0.7.7" }
    buildFeatures { compose = true }
    packaging { jniLibs { useLegacyPackaging = true } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    // هسته sing-box: libbox.aar (شامل Hysteria2 و بقیه پروتکل‌ها)
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.aar"))))
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
