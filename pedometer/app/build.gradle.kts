import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// 출시용 서명 정보: pedometer/keystore.properties 파일 또는 환경변수(CI)에서 읽습니다.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun signingValue(key: String, env: String): String? =
    keystoreProps.getProperty(key) ?: System.getenv(env)

// AdMob: gradle.properties의 ADMOB_APP_ID / ADMOB_BANNER_ID에 '만보기용' ID를 넣으면 실제 광고가 나옵니다.
// 비어 있으면 앱은 광고 없이 동작합니다 (디버그 빌드는 항상 구글 테스트 광고).
val admobAppId = (findProperty("ADMOB_APP_ID") as String?).orEmpty()
val admobBannerId = (findProperty("ADMOB_BANNER_ID") as String?).orEmpty()
val testAppId = "ca-app-pub-3940256099942544~3347511713"
val testBannerId = "ca-app-pub-3940256099942544/9214589741"

android {
    namespace = "com.kanggun.manbogi"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.kanggun.manbogi"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        // 앱 ID가 없으면 SDK가 앱을 멈추므로 테스트 앱 ID를 대신 넣고, 광고는 띄우지 않습니다.
        manifestPlaceholders["admobAppId"] = admobAppId.ifEmpty { testAppId }
        buildConfigField("String", "ADMOB_BANNER_ID", "\"${if (admobAppId.isEmpty()) "" else admobBannerId}\"")
    }

    signingConfigs {
        val storePath = signingValue("storeFile", "MANBOGI_KEYSTORE_PATH")
        if (storePath != null) {
            create("release") {
                storeFile = file(storePath)
                storePassword = signingValue("storePassword", "MANBOGI_KEYSTORE_PASSWORD")
                keyAlias = signingValue("keyAlias", "MANBOGI_KEY_ALIAS")
                keyPassword = signingValue("keyPassword", "MANBOGI_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            manifestPlaceholders["admobAppId"] = testAppId
            buildConfigField("String", "ADMOB_BANNER_ID", "\"$testBannerId\"")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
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

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.06.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("com.google.android.gms:play-services-ads:24.4.0")
    // 광고 SDK가 끌어오는 오래된 fragment 대신 권한 요청(ActivityResult)과 맞는 버전
    implementation("androidx.fragment:fragment-ktx:1.8.6")
    implementation("com.google.android.ump:user-messaging-platform:3.2.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
