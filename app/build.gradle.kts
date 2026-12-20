import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.security.MessageDigest

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

android {
  namespace = "com.example"
  compileSdk { version = release(37) { minorApiLevel = 0 } }

  defaultConfig {
    applicationId = "com.aistudio.ironman.jxrtkp"
    minSdk = 24
    targetSdk = 37
    val autoVersionCode = providers.gradleProperty("releaseVersionCode")
      .orElse(providers.environmentVariable("RELEASE_VERSION_CODE"))
      .map { it.trim().toIntOrNull() ?: 1 }
      .orElse(1)
      .get()
    val autoVersionName = providers.gradleProperty("releaseVersionName")
      .orElse(providers.environmentVariable("RELEASE_VERSION_NAME"))
      .map { it.trim().ifEmpty { "1.0.0" } }
      .orElse("1.0.0")
      .get()
    versionCode = autoVersionCode
    versionName = autoVersionName

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  // implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  // implementation(libs.coil.compose)
  implementation(libs.converter.moshi)
  implementation(libs.firebase.ai)
  // Uncomment to use Firestore:
  implementation(libs.firebase.firestore)

  // Firebase Auth and Google Sign-In via Credential Manager:
  implementation(libs.firebase.auth)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  implementation(libs.firebase.appcheck.recaptcha)
  implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.logging.interceptor)
  implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  "ksp"(libs.moshi.kotlin.codegen)
}

val packagedVersionName = providers.gradleProperty("releaseVersionName")
  .orElse(providers.environmentVariable("RELEASE_VERSION_NAME"))
  .map { it.trim().ifEmpty { "1.0.0" } }
  .orElse("1.0.0")
val packagedVersionCode = providers.gradleProperty("releaseVersionCode")
  .orElse(providers.environmentVariable("RELEASE_VERSION_CODE"))
  .map { it.trim().toIntOrNull() ?: 1 }
  .orElse(1)

tasks.register("packageGithubRelease") {
  group = "publishing"
  description = "Builds signed release APK and AAB with SHA-256 checksums for GitHub Releases."
  dependsOn("assembleRelease", "bundleRelease")

  val buildDirProvider = layout.buildDirectory
  val verNameProvider = packagedVersionName
  val verCodeProvider = packagedVersionCode

  doLast {
    val verName = verNameProvider.get()
    val verCode = verCodeProvider.get()
    val rootOut = buildDirProvider.get().asFile
    val distDir = rootOut.resolve("outputs/github-release").apply { mkdirs() }
    distDir.listFiles()?.forEach { it.delete() }

    val apkFiles = rootOut.resolve("outputs/apk/release")
      .walkTopDown()
      .filter { it.isFile && it.extension == "apk" }
      .toList()
    val apkFile = apkFiles.firstOrNull { it.name == "app-release.apk" }
      ?: apkFiles.firstOrNull()
      ?: error("No release APK found under outputs/apk/release")

    val aabFiles = rootOut.resolve("outputs/bundle/release")
      .walkTopDown()
      .filter { it.isFile && it.extension == "aab" }
      .toList()
    val aabFile = aabFiles.firstOrNull { it.name == "app-release.aab" }
      ?: aabFiles.firstOrNull()
      ?: error("No release AAB found under outputs/bundle/release")

    val tag = "v$verName"
    val outApk = distDir.resolve("ironman-$tag-release.apk")
    val outAab = distDir.resolve("ironman-$tag-release.aab")
    apkFile.copyTo(outApk, overwrite = true)
    aabFile.copyTo(outAab, overwrite = true)

    val digest = MessageDigest.getInstance("SHA-256")
    val checksumLines = listOf(outApk, outAab).map { artifact ->
      val hash = digest.digest(artifact.readBytes()).joinToString("") { b -> "%02x".format(b) }
      "$hash  ${artifact.name}"
    }
    distDir.resolve("checksums-sha256.txt").writeText(checksumLines.joinToString("\n") + "\n")
    distDir.resolve("release-meta.txt").writeText(
      "TAG=$tag\nVERSION_NAME=$verName\nVERSION_CODE=$verCode\nAPK=${outApk.name}\nAAB=${outAab.name}\n"
    )
    println("Packaged signed GitHub release $tag (code $verCode) in ${distDir.absolutePath}")
  }
}
