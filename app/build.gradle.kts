import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.google.services)
}

android {
    namespace = "com.example.guardian_plus_mobile_app"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        // Registered in the guardian-plus Firebase project; it cannot change without registering a new app
        applicationId = "com.healthify.guardianplus"
        minSdk = 24
        targetSdk = 37
        versionCode = 2
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Deployed Guardian+ platform. To try a backend running on your machine, set api.base.url in your
        // own (git-ignored) local.properties: http://10.0.2.2:8080/api/v1/ on the emulator (its alias for the
        // host machine, reachable thanks to the debug-only ACCESS_LOCAL_NETWORK permission), or
        // http://127.0.0.1:8080/api/v1/ plus adb reverse tcp:8080 tcp:8080 on a physical phone over USB
        val localProperties = Properties().apply {
            rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
        }
        val apiBaseUrl = localProperties.getProperty(
            "api.base.url",
            "https://guardian-plus-api.chilecentral.cloudapp.azure.com/api/v1/"
        )
        buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")

        // Web OAuth client of the Google Cloud project: the audience of the Google ID token the platform verifies.
        // It is not a secret; google.web.client.id in local.properties overrides it for another project
        val googleWebClientId = localProperties.getProperty(
            "google.web.client.id",
            "556610755211-sjdc401n0439d2psvngt2d7bqenmg97g.apps.googleusercontent.com"
        )
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")

        // Stripe publishable key (pk_test_... or pk_live_...). It is not a secret, but each developer sets
        // stripe.publishable.key in local.properties so test and live keys never get mixed up in the repository
        val stripePublishableKey = localProperties.getProperty("stripe.publishable.key", "")
        buildConfigField("String", "STRIPE_PUBLISHABLE_KEY", "\"$stripePublishableKey\"")
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
        // Enables java.time (Instant, Duration) on API levels below 26
        isCoreLibraryDesugaringEnabled = true
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    installation {
        // Grant runtime permissions on install, e.g. the debug-only ACCESS_LOCAL_NETWORK (src/debug)
        installOptions += "-g"
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    // Osmdroid
    implementation(libs.osmdroid.android)

    // Navigation
    implementation(libs.androidx.navigation.compose)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.android.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    // Retrofit
    implementation(libs.retrofit)
    implementation(libs.converter.gson)

    // Google Sign-In through Credential Manager
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)

    // Firebase Cloud Messaging (push notifications)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)

    // Stripe PaymentSheet
    implementation(libs.stripe.android)

    coreLibraryDesugaring(libs.desugar.jdk.libs)

    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.material.icons.core)
}

// >> GIT_ALL_IN_ONE:preBuildStartApi
tasks.named("preBuild") { dependsOn(rootProject.tasks.named("startApi")) }
// << GIT_ALL_IN_ONE:preBuildStartApi
