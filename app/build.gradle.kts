import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use(::load)
    }
}

val configuredApiBaseUrl = providers.gradleProperty("ironAnchorApiBaseUrl").orElse("").get()
val escapedApiBaseUrl = configuredApiBaseUrl.replace("\\", "\\\\").replace("\"", "\\\"")
val releaseApiBaseUrl = "https://iron-anchor-api.vercel.app"
val configuredGoogleWebClientId = providers.gradleProperty("googleWebClientId")
    .orElse(localProps.getProperty("googleWebClientId") ?: "")
    .get()
val escapedGoogleWebClientId = configuredGoogleWebClientId.replace("\\", "\\\\").replace("\"", "\\\"")
val configuredSupabaseUrl = providers.gradleProperty("supabaseUrl")
    .orElse(localProps.getProperty("supabaseUrl") ?: "https://shratujcskhkkxjtskrh.supabase.co")
    .get()
val escapedSupabaseUrl = configuredSupabaseUrl.replace("\\", "\\\\").replace("\"", "\\\"")
val configuredSupabaseKey = providers.gradleProperty("supabasePublishableKey")
    .orElse(localProps.getProperty("supabasePublishableKey") ?: "")
    .get()
val escapedSupabaseKey = configuredSupabaseKey.replace("\\", "\\\\").replace("\"", "\\\"")
val configuredResetRedirectUrl = providers.gradleProperty("passwordResetRedirectUrl")
    .orElse(localProps.getProperty("passwordResetRedirectUrl") ?: "https://iron-anchor-web.vercel.app/reset-password")
    .get()
val escapedResetRedirectUrl = configuredResetRedirectUrl.replace("\\", "\\\\").replace("\"", "\\\"")
val configuredConfirmRedirectUrl = providers.gradleProperty("emailConfirmRedirectUrl")
    .orElse(localProps.getProperty("emailConfirmRedirectUrl") ?: "https://iron-anchor-web.vercel.app/confirm-email")
    .get()
val escapedConfirmRedirectUrl = configuredConfirmRedirectUrl.replace("\\", "\\\\").replace("\"", "\\\"")
val releaseStorePassword = providers.gradleProperty("RELEASE_STORE_PASSWORD").orNull
val releaseKeyPassword = providers.gradleProperty("RELEASE_KEY_PASSWORD").orNull

android {
    namespace = "com.ironanchor.landsome"
    compileSdk {
        version = release(36)
    }

    defaultConfig {
        applicationId = "com.ironanchor.landsome"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "API_BASE_URL", "\"\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$escapedGoogleWebClientId\"")
        buildConfigField("String", "SUPABASE_URL", "\"$escapedSupabaseUrl\"")
        buildConfigField("String", "SUPABASE_PUBLISHABLE_KEY", "\"$escapedSupabaseKey\"")
        buildConfigField("String", "PASSWORD_RESET_REDIRECT_URL", "\"$escapedResetRedirectUrl\"")
        buildConfigField("String", "EMAIL_CONFIRM_REDIRECT_URL", "\"$escapedConfirmRedirectUrl\"")
    }
    buildFeatures {
        buildConfig = true
        compose = true
    }
    signingConfigs {
        create("release") {
            storeFile = rootProject.file("android/app/release-key.p12")
            storePassword = releaseStorePassword
            keyAlias = "release"
            keyPassword = releaseKeyPassword
        }
    }
    buildTypes {
        debug {
            buildConfigField(
                "String",
                "API_BASE_URL",
                "\"$escapedApiBaseUrl\""
            )
        }
        release {
            signingConfig = signingConfigs.getByName("release")
            buildConfigField(
                "String",
                "API_BASE_URL",
                "\"$releaseApiBaseUrl\""
            )
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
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
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.osmdroid.android)
    implementation(libs.coil.compose)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.google.identity.googleid)
    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
