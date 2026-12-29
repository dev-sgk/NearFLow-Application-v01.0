plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.nascraft.nerzo"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.nascraft.nerzo"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "NERZO_API_URL", "\"https://nearflow-application-v01-0.onrender.com\"")
        buildConfigField("String", "NERZO_API_HOST", "\"nearflow-application-v01-0.onrender.com\"")
        // Primary & backup SHA-256 SPKI pins for production TLS 1.3 pinning (replace with live cert pins before release)
        buildConfigField("String", "NERZO_CERT_PIN_PRIMARY", "\"sha256/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=\"")
        buildConfigField("String", "NERZO_CERT_PIN_BACKUP", "\"sha256/BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB=\"")
        buildConfigField("String", "RAZORPAY_MERCHANT_ID", "\"nerzo_merchant_live\"")
        buildConfigField("String", "API_HMAC_SIGNING_SECRET", "\"nerzo-api-hmac-signing-secret-256\"")
    }

    buildTypes {
        debug {
            val debugApiUrl = (findProperty("nerzoDebugApiUrl") as String?)
                ?: System.getenv("NERZO_DEBUG_API_URL")
                ?: "https://nearflow-application-v01-0.onrender.com"
            buildConfigField("String", "NERZO_API_URL", "\"$debugApiUrl\"")
            buildConfigField("String", "API_HMAC_SIGNING_SECRET", "\"nerzo-api-hmac-signing-secret-256\"")
        }
        release {
            buildConfigField("String", "NERZO_API_URL", "\"https://nearflow-application-v01-0.onrender.com\"")
            buildConfigField(
                "String",
                "API_HMAC_SIGNING_SECRET",
                "\"${System.getenv("NERZO_RELEASE_HMAC_SECRET").orEmpty()}\""
            )
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.security.crypto)
    implementation(libs.androidx.biometric)
    implementation(libs.sqlcipher.android)
    implementation(libs.androidx.sqlite.ktx)
    implementation(libs.razorpay.checkout)

    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
