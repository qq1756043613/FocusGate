plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
}

android {
  namespace = "com.focusgate.app"
  compileSdk = 36
  defaultConfig {
    applicationId = "com.focusgate.app"
    minSdk = 26
    targetSdk = 35
    versionCode = 8
    versionName = "1.4.2"
    ndk {
      abiFilters += listOf("arm64-v8a", "armeabi-v7a")
    }
  }

  androidResources {
    localeFilters += listOf("zh", "zh-rCN", "en")
  }

  val releaseStorePath = System.getenv("FOCUSGATE_KEYSTORE_PATH")
  val releaseStorePassword = System.getenv("FOCUSGATE_KEYSTORE_PASSWORD")
  val releaseKeyAlias = System.getenv("FOCUSGATE_KEY_ALIAS")
  val releaseKeyPassword = System.getenv("FOCUSGATE_KEY_PASSWORD")
  val hasReleaseSigning = !releaseStorePath.isNullOrBlank() &&
    !releaseStorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank() &&
    file(releaseStorePath).exists()

  signingConfigs {
    if (hasReleaseSigning) {
      create("release") {
        storeFile = file(releaseStorePath!!)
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
      signingConfig = if (hasReleaseSigning) {
        signingConfigs.getByName("release")
      } else {
        signingConfigs.getByName("debug")
      }
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures {
    compose = true
    aidl = false
    buildConfig = false
    shaders = false
  }

  packaging {
    resources {
      excludes += listOf(
        "/META-INF/{AL2.0,LGPL2.1}",
        "/META-INF/*.version",
        "/META-INF/CHANGES",
        "/META-INF/README.md",
        "DebugProbesKt.bin",
        "kotlin-tooling-metadata.json"
      )
    }
  }
}

kotlin {
  jvmToolchain(17)
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)

  // Core Android dependencies
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)

  // Arch Components
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)

  // Compose (lean subset)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.material3)

  // Local unit tests
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
}
