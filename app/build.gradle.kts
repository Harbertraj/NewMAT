plugins {
  id("com.android.application"); id("org.jetbrains.kotlin.android")
  id("org.jetbrains.kotlin.plugin.compose"); id("com.google.devtools.ksp")
}
android {
  namespace = "com.mat.shop"; compileSdk = 35
  defaultConfig { applicationId = "com.mat.shop"; minSdk = 26; targetSdk = 35; versionCode = 21; versionName = "1.16.0" }
  signingConfigs {
    val ks = System.getenv("RELEASE_STORE_FILE")
    if (!ks.isNullOrEmpty()) create("release") {
      storeFile = file(ks)
      storePassword = System.getenv("RELEASE_STORE_PASSWORD")
      keyAlias = System.getenv("RELEASE_KEY_ALIAS")
      keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
    }
  }
  buildTypes { getByName("release") { signingConfig = signingConfigs.findByName("release") } }
  compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
  kotlinOptions { jvmTarget = "17" }
  buildFeatures { compose = true }
}
dependencies {
  implementation(platform("androidx.compose:compose-bom:2024.12.01"))
  implementation("androidx.compose.material3:material3")
  implementation("androidx.compose.material:material-icons-core")
  implementation("androidx.activity:activity-compose:1.9.3")
  implementation("androidx.room:room-ktx:2.6.1")
  ksp("androidx.room:room-compiler:2.6.1")
  testImplementation("junit:junit:4.13.2")
}
