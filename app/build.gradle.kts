import java.net.URI

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

val walletIdentityOrigin = providers.gradleProperty("WALLET_IDENTITY_ORIGIN").orNull?.let { value ->
    val uri = URI.create(value.trim())
    require(uri.scheme == "https" && uri.host != null && uri.userInfo == null &&
        uri.path in listOf("", "/") && uri.query == null && uri.fragment == null
    ) { "WALLET_IDENTITY_ORIGIN must be an HTTPS origin." }
    uri.toASCIIString().trimEnd('/')
}

android {
    namespace = "com.kotlin_compose_minimal"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.kotlin_compose_minimal"
        minSdk = 26
        targetSdk = 37
        versionCode = 3
        versionName = "1.1.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            buildConfigField("String", "PROXY_BASE_URL", "\"http://localhost:8787\"")
            val identityOrigin = walletIdentityOrigin ?: "https://pocket-sense-wallet-qa.vercel.app"
            buildConfigField("String", "WALLET_IDENTITY_ORIGIN", "\"$identityOrigin\"")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            val releaseUrl = (project.findProperty("PROXY_RELEASE_URL") as String?) ?: ""
            buildConfigField("String", "PROXY_BASE_URL", "\"$releaseUrl\"")
            val identityOrigin = walletIdentityOrigin.orEmpty()
            buildConfigField("String", "WALLET_IDENTITY_ORIGIN", "\"$identityOrigin\"")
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
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.multimult)
    implementation(libs.seeker.connect)
    implementation(libs.seeker.connect.compose)
    implementation("com.google.mlkit:image-labeling:17.0.9")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("com.google.zxing:core:3.5.3")
    testImplementation(libs.junit)
    testImplementation("org.json:json:20240303")
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
