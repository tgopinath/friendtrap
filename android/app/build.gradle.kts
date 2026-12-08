plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// With app/google-services.json the app talks to your real Firebase project.
// Without it the app runs against the local Firebase Emulator Suite (project demo-friendtrap).
val hasFirebaseConfig = file("google-services.json").exists()
if (hasFirebaseConfig) {
    apply(plugin = "com.google.gms.google-services")
    apply(plugin = "com.google.firebase.crashlytics")
}

fun prop(name: String, default: String = ""): String = (findProperty(name) as String?)?.takeIf { it.isNotBlank() } ?: default

val linkHost = prop("friendtrap.linkHost", "demo-friendtrap.web.app")
// Emulator host as seen from the device: 10.0.2.2 is the host machine from the Android emulator.
val emulatorHost = prop("friendtrap.emulatorHost", "10.0.2.2")

android {
    namespace = "com.gopinath.friendtrap"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.gopinath.friendtrap"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("boolean", "USE_EMULATORS", (!hasFirebaseConfig).toString())
        buildConfigField("String", "EMULATOR_HOST", "\"$emulatorHost\"")
        buildConfigField("String", "LINK_HOST", "\"$linkHost\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${prop("friendtrap.googleWebClientId")}\"")
        buildConfigField("String", "SUPPORT_EMAIL", "\"${prop("friendtrap.supportEmail", "support@friendtrap.app")}\"")
        buildConfigField("String", "PREMIUM_MONTHLY_ID", "\"friendtrap_premium_monthly\"")
        buildConfigField("String", "PREMIUM_YEARLY_ID", "\"friendtrap_premium_yearly\"")
        manifestPlaceholders["linkHost"] = linkHost
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            // Google's published AdMob test ids.
            manifestPlaceholders["admobAppId"] = "ca-app-pub-3940256099942544~3347511713"
            buildConfigField("String", "ADMOB_BANNER_ID", "\"ca-app-pub-3940256099942544/9214589741\"")
            buildConfigField("String", "ADMOB_INTERSTITIAL_ID", "\"ca-app-pub-3940256099942544/1033173712\"")
            buildConfigField("String", "ADMOB_REWARDED_ID", "\"ca-app-pub-3940256099942544/5224354917\"")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            manifestPlaceholders["admobAppId"] = prop("friendtrap.admobAppId", "ca-app-pub-3940256099942544~3347511713")
            buildConfigField("String", "ADMOB_BANNER_ID", "\"${prop("friendtrap.admobBannerId")}\"")
            buildConfigField("String", "ADMOB_INTERSTITIAL_ID", "\"${prop("friendtrap.admobInterstitialId")}\"")
            buildConfigField("String", "ADMOB_REWARDED_ID", "\"${prop("friendtrap.admobRewardedId")}\"")
            val store = prop("release.storeFile")
            if (store.isNotBlank()) {
                signingConfig = signingConfigs.create("release") {
                    storeFile = file(store)
                    storePassword = prop("release.storePassword")
                    keyAlias = prop("release.keyAlias")
                    keyPassword = prop("release.keyPassword")
                }
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions { unitTests.isReturnDefaultValues = true }
    packaging.resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
}

dependencies {
    implementation(project(":core:domain"))
    implementation(project(":core:designsystem"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)

    val composeBom = platform(libs.compose.bom)
    implementation(composeBom)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.functions)
    implementation(libs.firebase.storage)
    implementation(libs.firebase.messaging)
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.appcheck.playintegrity)
    debugImplementation(libs.firebase.appcheck.debug)
    // Crashlytics needs the Gradle plugin's build id, so it is only added with a real Firebase config.
    if (hasFirebaseConfig) implementation(libs.firebase.crashlytics)

    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.googleid)
    implementation(libs.billing.ktx)
    implementation(libs.play.services.ads)
    implementation(libs.ump)
    implementation(libs.zxing.core)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(composeBom)
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
}
