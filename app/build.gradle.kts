import java.util.Properties

plugins {
  alias(libs.plugins.androidApplication)
  alias(libs.plugins.kotlinCompose)
  alias(libs.plugins.kotlinSerialization)
}

// ---------------------------------------------------------------------------
// Signature : lue depuis keystore.properties (en local) ou depuis les variables
// d'environnement (GitHub Actions). Le keystore n'est JAMAIS mis dans Git.
// ---------------------------------------------------------------------------
val keystoreProps =
    Properties().apply {
      val f = rootProject.file("keystore.properties")
      if (f.exists()) f.inputStream().use { load(it) }
    }

fun secret(name: String): String? = keystoreProps.getProperty(name) ?: System.getenv(name)

// Numéro de version : passé par la CI (tag vX.Y.Z), sinon valeur par défaut.
val appVersionCode = (project.findProperty("versionCode") as String?)?.toInt() ?: 1
val appVersionName = (project.findProperty("versionName") as String?) ?: "2.0.0"

android {
  namespace = "com.izicom.promax"
  compileSdk { version = release(37) { minorApiLevel = 2 } }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  defaultConfig {
    applicationId = "com.izicom.promax.tv"
    minSdk = 24
    targetSdk = 37
    versionCode = appVersionCode
    versionName = appVersionName


    // Dépôt GitHub où sont publiées les mises à jour (Releases).
    buildConfigField("String", "GITHUB_REPO", "\"izicom2019/ProxMaxTv\"")
    // Serveur d'activation de l'éditeur (à remplir avec la doc de son API).
    buildConfigField("String", "ACTIVATION_URL", "\"https://VOTRE-SERVEUR/api/activate\"")
  }

  signingConfigs {
    create("release") {
      val path = secret("KEYSTORE_FILE")
      if (path != null) {
        storeFile = rootProject.file(path)
        storePassword = secret("KEYSTORE_PASSWORD")
        keyAlias = secret("KEY_ALIAS")
        keyPassword = secret("KEY_PASSWORD")
      }
    }
  }

  // Deux APK : 32 bits (box Android TV) et 64 bits (téléphones récents comme le S25 Ultra,
  // dont le processeur ne lance plus le code 32 bits). Chacun ~24 Mo au lieu d'un APK de ~45 Mo.
  splits {
    abi {
      isEnable = true
      reset()
      include("armeabi-v7a", "arm64-v8a")
      isUniversalApk = false
    }
  }

  buildTypes {
    release {
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      if (secret("KEYSTORE_FILE") != null) signingConfig = signingConfigs.getByName("release")
    }
  }

  buildFeatures {
    compose = true
    buildConfig = true
  }

  packaging {
    resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    jniLibs { useLegacyPackaging = true }
  }
}

dependencies {
  implementation(libs.core.ktx)
  implementation(platform(libs.compose.bom))
  implementation(libs.compose.ui)
  implementation(libs.compose.foundation)
  implementation(libs.compose.ui.tooling.preview)
  implementation(libs.activity.compose)
  implementation(libs.lifecycle.runtime.compose)
  implementation(libs.lifecycle.viewmodel.compose)
  implementation(libs.tv.material)
  implementation(libs.coil.compose)
  implementation(libs.coil.network.okhttp)

  // Lecture vidéo : ExoPlayer (Media3) + VLC en secours pour les box capricieuses.
  implementation(libs.media3.exoplayer)
  implementation(libs.media3.exoplayer.hls)
  implementation(libs.media3.datasource.okhttp)
  implementation(libs.media3.ui)
  implementation(libs.libvlc)

  implementation(libs.okhttp)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.datastore.preferences)
  // Précompile le code Compose au 1er lancement (APK installé hors Play Store) : moins de saccades
  implementation(libs.profileinstaller)

  debugImplementation(libs.compose.ui.tooling)
}
