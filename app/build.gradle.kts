import java.util.Properties

plugins {
    id("com.android.application") // AGP 9: Kotlin 지원 내장
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

// google-services.json이 있을 때만 Firebase 설정을 적용한다. 없어도 빌드는 되고, AI 분석만 '분석 대기'로 남는다.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

android {
    namespace = "com.chatplan"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.chatplan"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        // AI Studio 키(local.properties의 GEMINI_API_KEY). 있으면 Firebase 대신 이 키로 Gemini를 부른다. git에는 안 올라간다.
        val localProps = Properties().apply {
            rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
        }
        buildConfigField("String", "GEMINI_API_KEY", "\"${localProps.getProperty("GEMINI_API_KEY", "").trim()}\"")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.06.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core:1.7.8")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.navigation:navigation-compose:2.10.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")

    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
    implementation("androidx.datastore:datastore-preferences:1.3.0")

    implementation(platform("com.google.firebase:firebase-bom:35.3.0"))
    implementation("com.google.firebase:firebase-ai")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
