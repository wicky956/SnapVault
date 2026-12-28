import com.android.build.api.dsl.ApplicationBuildType
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

/** A setting from gradle.properties, which may be empty. */
fun setting(name: String) = providers.gradleProperty("snapvault.$name").getOrElse("").trim()

// Google's own test ads. Real ad units must never be used while testing.
val testAdMobAppId = "ca-app-pub-3940256099942544~3347511713"
val testNativeAdUnit = "ca-app-pub-3940256099942544/2247696110"
val testRewardedAdUnit = "ca-app-pub-3940256099942544/5224354917"

val keystore = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use(::load)
}

android {
    namespace = "app.snapvault"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "app.snapvault"
        minSdk = 29
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        buildConfigField("long", "CLOUD_PROJECT_NUMBER", "${setting("cloudProjectNumber").ifEmpty { "0" }}L")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    signingConfigs {
        if (!keystore.isEmpty) create("release") {
            storeFile = rootProject.file(keystore.getProperty("storeFile"))
            storePassword = keystore.getProperty("storePassword")
            keyAlias = keystore.getProperty("keyAlias")
            keyPassword = keystore.getProperty("keyPassword")
        }
    }

    buildTypes {
        fun adUnits(type: ApplicationBuildType, appId: String, native: String, rewarded: String) = with(type) {
            manifestPlaceholders["admobAppId"] = appId
            buildConfigField("String", "ADMOB_APP_ID", "\"$appId\"")
            buildConfigField("String", "NATIVE_AD_UNIT", "\"$native\"")
            buildConfigField("String", "REWARDED_AD_UNIT", "\"$rewarded\"")
        }
        fun server(type: ApplicationBuildType, name: String) =
            type.buildConfigField("String", "SERVER_URL", "\"${setting(name).trimEnd('/')}\"")
        debug {
            server(this, "testServerUrl")
            versionNameSuffix = "-test"
            adUnits(this, testAdMobAppId, testNativeAdUnit, testRewardedAdUnit)
        }
        release {
            server(this, "serverUrl")
            // Without ad units the release has no ads, but the consent library still needs an app id.
            adUnits(this, setting("admobAppId").ifEmpty { testAdMobAppId }, setting("nativeAdUnit"), setting("rewardedAdUnit"))
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    testOptions.unitTests.isIncludeAndroidResources = true
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(project(":core"))

    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.navigation:navigation-compose:2.10.2")
    implementation("androidx.core:core-ktx:1.20.0")

    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")

    implementation("androidx.work:work-runtime:2.12.0")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("com.google.android.play:integrity:1.7.0")
    implementation("com.android.billingclient:billing-ktx:9.2.1")
    implementation("com.google.android.libraries.ads.mobile.sdk:ads-mobile-sdk:1.7.0")
    implementation("com.google.android.ump:user-messaging-platform:4.0.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("androidx.work:work-testing:2.12.0")
    testImplementation(platform("androidx.compose:compose-bom:2026.12.00"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
