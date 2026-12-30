import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.isFile) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}

fun resolveSigningValue(envKeys: List<String>, propKey: String): String? {
    for (envKey in envKeys) {
        val envVal = System.getenv(envKey)?.trim()
        if (!envVal.isNullOrEmpty()) return envVal
    }
    return keystoreProps.getProperty(propKey)?.trim()?.takeIf { it.isNotEmpty() }
}

val releaseStorePath = resolveSigningValue(listOf("RELEASE_KEYSTORE_PATH", "KEYSTORE_FILE"), "storeFile")
val releaseStorePassword = resolveSigningValue(listOf("RELEASE_KEYSTORE_PASSWORD"), "storePassword")
val releaseKeyAlias = resolveSigningValue(listOf("RELEASE_KEY_ALIAS"), "keyAlias")
val releaseKeyPassword = resolveSigningValue(listOf("RELEASE_KEY_PASSWORD"), "keyPassword")
val releaseStoreFile = releaseStorePath?.let { path ->
    val candidate = File(path)
    if (candidate.isAbsolute) candidate else rootProject.file(path)
}
val hasReleaseSigning = releaseStoreFile != null &&
    releaseStoreFile.isFile &&
    !releaseStorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank()

android {
    namespace = "dev.aether.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.aether.app"
        minSdk = 29
        targetSdk = 36
        versionCode = 40
        versionName = "1.0.39"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        create("benchmark") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            applicationIdSuffix = ".benchmark"
            versionNameSuffix = "-bench"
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

    kotlinOptions {
        jvmTarget = "17"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(project(":core:designsystem"))
    implementation(project(":core:shizuku"))
    implementation(project(":core:storage"))
    implementation(project(":feature:wallpapers"))
    implementation(project(":feature:widgets"))
    implementation(project(":feature:themes"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.profileinstaller)
    testImplementation(libs.junit)
}
