import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.security.MessageDigest

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
  alias(libs.plugins.kotlin.serialization)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.aistudio.kobaltpos.k8m2xq"
    minSdk = 24
    targetSdk = 36
    versionCode = 57
    versionName = "V 0.4.29"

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
  implementation(libs.androidx.camera.camera2)
  implementation(libs.androidx.camera.core)
  implementation(libs.androidx.camera.lifecycle)
  implementation(libs.androidx.camera.view)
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
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.work.runtime.ktx)
  implementation(libs.coil.compose)
  implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  // implementation(libs.firebase.appcheck.recaptcha)
  // implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.logging.interceptor)
  implementation(libs.lottie.compose)
  implementation(libs.mlkit.barcode.scanning)
  implementation(libs.moshi.kotlin)
  implementation(libs.zxing.core)
  implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  implementation(libs.retrofit)
  implementation(libs.androidx.media3.exoplayer)
  implementation(libs.androidx.media3.ui)
  implementation(libs.androidx.media3.common)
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

val trackedProjectRootDir = rootProject.projectDir
val appGradleBuildFile = project.file("build.gradle.kts")
val versionHashStampFile = rootProject.file(".gradle/kobaltpos_semver_stamp.txt")
val bumpTypeProp = providers.gradleProperty("bumpType").orElse("")
val bumpMinorFlag = providers.gradleProperty("bumpMinor").map { it.equals("true", ignoreCase = true) }.orElse(false)
val bumpMajorFlag = providers.gradleProperty("bumpMajor").map { it.equals("true", ignoreCase = true) }.orElse(false)
val explicitAutoIncrement = gradle.startParameter.taskNames.any { it.contains("autoIncrementVersion") }

tasks.register("autoIncrementVersion") {
  group = "versioning"
  description = "Detects changes in any project file, increments versionCode by +1 and bumps SemVer versionName (V X.Y.Z) directly in app/build.gradle.kts."
  val rootScanDir = trackedProjectRootDir
  val buildFile = appGradleBuildFile
  val stampFile = versionHashStampFile
  val bumpTypeProvider = bumpTypeProp
  val isBumpMinor = bumpMinorFlag
  val isBumpMajor = bumpMajorFlag
  val forceBump = explicitAutoIncrement

  doLast {
    val ignoredTopDirs = setOf("build", "node_modules", "wrapper")
    val ignoredFiles = setOf("local.properties", "version.properties", "debug.keystore", "gradlew", "gradlew.bat")
    val ignoredExtensions = setOf("apk", "aab", "ap_", "dex")
    val versionCodeLineRegex = Regex("""(versionCode\s*=\s*)(\d+)""")
    val versionNameLineRegex = Regex("""(versionName\s*=\s*")([^"]+)(")""")

    val digest = MessageDigest.getInstance("SHA-256")
    if (rootScanDir.exists()) {
      rootScanDir.walkTopDown()
        .onEnter { dir ->
          val name = dir.name
          if (dir != rootScanDir && (name.startsWith(".") || name in ignoredTopDirs)) {
            return@onEnter false
          }
          true
        }
        .filter { file ->
          file.isFile &&
            !file.name.startsWith(".") &&
            file.name !in ignoredFiles &&
            file.extension.lowercase() !in ignoredExtensions
        }
        .sortedBy { it.relativeTo(rootScanDir).path }
        .forEach { file ->
          val relPath = file.relativeTo(rootScanDir).path
          digest.update(relPath.toByteArray(Charsets.UTF_8))
          if (file.canonicalPath == buildFile.canonicalPath) {
            val normalizedGradle = file.readText(Charsets.UTF_8)
              .replace(versionCodeLineRegex, "$1__VERSION_CODE__")
              .replace(versionNameLineRegex, "$1__VERSION_NAME__$3")
            digest.update(normalizedGradle.toByteArray(Charsets.UTF_8))
          } else {
            digest.update(file.readBytes())
          }
        }
    }

    val currentHash = digest.digest().joinToString("") { "%02x".format(it) }
    val previousHash = if (stampFile.exists()) stampFile.readText(Charsets.UTF_8).trim() else ""

    if (previousHash.isEmpty() && !forceBump) {
      stampFile.parentFile?.mkdirs()
      stampFile.writeText(currentHash, Charsets.UTF_8)
      logger.lifecycle("kobaltPOS SemVer initialized from ${buildFile.name}.")
      return@doLast
    }

    if (currentHash != previousHash || forceBump) {
      val content = buildFile.readText(Charsets.UTF_8)
      val currentCode = versionCodeLineRegex.find(content)?.groupValues?.get(2)?.toIntOrNull() ?: 20
      val currentName = versionNameLineRegex.find(content)?.groupValues?.get(2)?.trim() ?: "V 0.0.20"
      val semVerMatch = Regex("""V?\s*(\d+)\.(\d+)\.(\d+)""").find(currentName)
      val major = semVerMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0
      val minor = semVerMatch?.groupValues?.get(2)?.toIntOrNull() ?: 0
      val patch = semVerMatch?.groupValues?.get(3)?.toIntOrNull() ?: 20

      val requestedType = bumpTypeProvider.get().trim().lowercase()
      val (nextMajor, nextMinor, nextPatch) = when {
        requestedType == "major" || isBumpMajor.get() -> Triple(major + 1, 0, 0)
        requestedType == "minor" || isBumpMinor.get() -> Triple(major, minor + 1, 0)
        else -> Triple(major, minor, patch + 1)
      }
      val nextCode = currentCode + 1
      val nextName = "V $nextMajor.$nextMinor.$nextPatch"

      val updatedContent = content
        .replaceFirst(versionCodeLineRegex, "$1$nextCode")
        .replaceFirst(versionNameLineRegex, "$1$nextName$3")
      buildFile.writeText(updatedContent, Charsets.UTF_8)

      stampFile.parentFile?.mkdirs()
      stampFile.writeText(currentHash, Charsets.UTF_8)
      logger.lifecycle("kobaltPOS version bumped in build.gradle.kts: $currentCode ($currentName) -> $nextCode ($nextName)")
    } else {
      logger.lifecycle("kobaltPOS files unchanged; version remains unchanged.")
    }
  }
}

tasks.matching { it.name == "preBuild" }.configureEach {
  dependsOn("autoIncrementVersion")
}
