plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.smartsavings.app"
    compileSdk = 36

    // v1.1.2 was published signed with the local debug keystore. Android only
    // installs an update over an existing app when the signature matches, so we
    // reuse that key by default. Override with -P flags to use a dedicated key.
    val debugKeystore = File(System.getProperty("user.home"), ".android/debug.keystore")
    val releaseKeystore = providers.gradleProperty("releaseStoreFile").orNull
        ?.let { File(it) }
        ?: File(rootProject.projectDir, "release.keystore").takeIf { it.exists() }
        ?: debugKeystore.takeIf { it.exists() }

    signingConfigs {
        if (releaseKeystore != null) {
            create("compat") {
                storeFile = releaseKeystore
                storePassword = providers.gradleProperty("releaseStorePassword").orElse("android").get()
                keyAlias = providers.gradleProperty("releaseKeyAlias").orElse("androiddebugkey").get()
                keyPassword = providers.gradleProperty("releaseKeyPassword").orElse("android").get()
            }
        }
    }

    defaultConfig {
        applicationId = "com.smartsavings.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 15
        versionName = "1.2.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Optional: only needed if you later add a backend that refreshes tokens offline.
        buildConfigField("String", "DRIVE_WEB_CLIENT_ID", "\"${providers.gradleProperty("driveWebClientId").orElse("").get()}\"")
        // Optional public JSON manifest for updates when the GitHub repo is private.
        buildConfigField("String", "UPDATE_MANIFEST_URL", "\"${providers.gradleProperty("updateManifestUrl").orElse("").get()}\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (releaseKeystore != null) signingConfig = signingConfigs.getByName("compat")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.core:core-ktx:1.13.1")

    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.navigation:navigation-compose:2.8.3")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("com.google.mlkit:text-recognition:16.0.1")

    // Google Drive authorization + encrypted local storage + device lock.
    implementation("com.google.android.gms:play-services-auth:21.6.0")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("androidx.biometric:biometric:1.2.0-alpha05")

    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
}
