plugins { id("com.android.application"); id("org.jetbrains.kotlin.android"); id("org.jetbrains.kotlin.plugin.compose") }
android {
 namespace = "io.github.clovercmd.clovtweak"
 compileSdk = 36
 defaultConfig { applicationId = "io.github.clovercmd.clovtweak"; minSdk = 26; targetSdk = 35; versionCode = 1; versionName = "1.0.0" }
 buildTypes { release { isMinifyEnabled = false } }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
 kotlinOptions { jvmTarget = "17" }
 buildFeatures { compose = true; aidl = true; buildConfig = true }
 packaging { resources.excludes += listOf("/META-INF/{AL2.0,LGPL2.1}", "META-INF/LICENSE.md", "META-INF/LICENSE.txt", "META-INF/NOTICE.md", "META-INF/NOTICE.txt") }
}
dependencies {
 val bom = platform("androidx.compose:compose-bom:2024.09.03")
 implementation(bom)
 implementation("androidx.activity:activity-compose:1.9.2")
 implementation("androidx.compose.material3:material3")
 implementation("androidx.compose.material:material-icons-extended")
 implementation("androidx.compose.ui:ui")
 implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
 implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
 implementation("dev.rikka.shizuku:api:13.1.5")
 implementation("dev.rikka.shizuku:provider:13.1.5")
 implementation("com.flyfishxu:kadb:2.2.0")
 testImplementation("junit:junit:4.13.2")
}
