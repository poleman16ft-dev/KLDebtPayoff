import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.klventures.debtpayoff"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.klventures.debtpayoff"
        minSdk = 26
        targetSdk = 36
        versionCode = 8
        versionName = "1.1.6"
        // AdMob ids for KL Debt Payoff (KL Ventures AdMob account). Test ids: app ca-app-pub-3940256099942544~3347511713, banner ca-app-pub-3940256099942544/9214589741
        manifestPlaceholders["admobAppId"] = "ca-app-pub-6145060231218214~1974977826"
        buildConfigField("String", "BANNER_AD_UNIT_ID", "\"ca-app-pub-6145060231218214/9153474742\"")
    }

    // Upload-key settings live in keystore/keystore.properties (git-ignored: storeFile, storePassword, keyAlias, keyPassword).
    // Without that file the release build is simply unsigned.
    val keystoreProps = Properties().apply {
        val f = rootProject.file("keystore/keystore.properties")
        if (f.exists()) f.inputStream().use { load(it) }
    }
    signingConfigs {
        if (keystoreProps.containsKey("storeFile")) {
            create("release") {
                storeFile = rootProject.file("keystore/" + keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("com.google.android.gms:play-services-ads:23.6.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("org.json:json:20240303")
}

// Google Play forbids self-updating apps, so the Play bundle drops the install permissions.
if (gradle.startParameter.taskNames.any { it.substringAfterLast(':').startsWith("bundle", ignoreCase = true) }) {
    android.sourceSets.getByName("release").manifest.srcFile("play-manifest.xml")
}
