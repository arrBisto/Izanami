import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

val sdkRootPath = System.getenv("ANDROID_SDK_ROOT") ?: System.getenv("ANDROID_HOME")
val sdkCmakeDir = sdkRootPath?.let { file("$it/cmake") }
val sdkNdkDir = sdkRootPath?.let { file("$it/ndk") }
val hasNdk = !System.getenv("ANDROID_NDK_HOME").isNullOrBlank() ||
  !System.getenv("ANDROID_NDK_ROOT").isNullOrBlank() ||
  (sdkNdkDir?.isDirectory == true && sdkNdkDir.listFiles()?.any { it.isDirectory } == true)
val hasCmake = sdkCmakeDir?.isDirectory == true && sdkCmakeDir.listFiles()?.any { it.isDirectory } == true
val forceNativeBuild = System.getenv("FORCE_NATIVE_BUILD") == "true"
val hasNdkAndCmake = forceNativeBuild || (hasNdk && hasCmake)
val resolvedCmakeVersion = when {
  sdkCmakeDir?.resolve("3.31.1")?.isDirectory == true -> "3.31.1"
  else -> sdkCmakeDir?.listFiles()
    ?.filter { it.isDirectory && Regex("""\d+\.\d+\.\d+""").matches(it.name) }
    ?.map { it.name }
    ?.maxWithOrNull(compareBy(
      { it.substringBefore('.').toIntOrNull() ?: 0 },
      { it.substringAfter('.').substringBefore('.').toIntOrNull() ?: 0 },
      { it.substringAfterLast('.').toIntOrNull() ?: 0 }
    )) ?: "3.31.1"
}

val resolvedNdkVersion = when {
  sdkNdkDir?.resolve("27.0.12077973")?.isDirectory == true -> "27.0.12077973"
  !System.getenv("ANDROID_NDK_HOME").isNullOrBlank() -> file(System.getenv("ANDROID_NDK_HOME")).name
  !System.getenv("ANDROID_NDK_ROOT").isNullOrBlank() -> file(System.getenv("ANDROID_NDK_ROOT")).name
  else -> sdkNdkDir?.listFiles()
    ?.filter { it.isDirectory && Regex("""\d+\.\d+\.\d+""").matches(it.name) }
    ?.map { it.name }
    ?.maxWithOrNull(compareBy(
      { it.substringBefore('.').toIntOrNull() ?: 0 },
      { it.substringAfter('.').substringBefore('.').toIntOrNull() ?: 0 },
      { it.substringAfterLast('.').toIntOrNull() ?: 0 }
    )) ?: "27.0.12077973"
}
val vulkanGlslcPath = System.getenv("VULKAN_GLSLC_EXECUTABLE")
  ?.takeIf { it.isNotBlank() && file(it).isFile }
  ?: listOfNotNull(
    System.getenv("ANDROID_NDK_HOME")?.let { "$it/shader-tools/linux-x86_64/glslc" },
    System.getenv("ANDROID_NDK_ROOT")?.let { "$it/shader-tools/linux-x86_64/glslc" },
    sdkNdkDir?.resolve("$resolvedNdkVersion/shader-tools/linux-x86_64/glslc")?.path
  ).firstOrNull { file(it).isFile }

android {
  namespace = "com.example"
  compileSdk { version = release(37) { minorApiLevel = 0 } }
  if (hasNdkAndCmake) {
    ndkVersion = resolvedNdkVersion
  }

  defaultConfig {
    applicationId = "com.aistudio.izanami.kxrvmq"
    // Android API 28+ (Android 9.0) is required because ggml-vulkan links Vulkan 1.1 vkGetPhysicalDeviceFeatures2 from libvulkan.so
    minSdk = 28
    targetSdk = 37
    versionCode = 1
    versionName = "1.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    ndk {
      abiFilters += listOf("arm64-v8a")
    }
    buildConfigField("boolean", "HAS_NATIVE_CORE", hasNdkAndCmake.toString())
    if (hasNdkAndCmake) {
      externalNativeBuild {
        cmake {
          targets += listOf("izanami_core")
          // Keep -fno-exceptions/-fno-rtti scoped strictly to izanami_core in CMakeLists.txt so FetchContent deps (llama.cpp, stable-diffusion.cpp) still compile cleanly
          cppFlags += listOf("-std=c++20", "-march=armv8.2-a+dotprod+fp16", "-O3")
          arguments += listOf(
            "-DANDROID_STL=c++_shared",
            "-DGGML_VULKAN=ON",
            "-DGGML_OPENMP=OFF",
            "-DCMAKE_FIND_ROOT_PATH_MODE_PROGRAM=BOTH",
            "-DOPUS_PRESUME_NEON=ON",
            "-DOPUS_MAY_HAVE_NEON=OFF",
            "-DSD_OPUS=OFF",
            "-DSD_WEBM=OFF",
            "-DSD_WEBP=OFF",
            "-DSD_OPENSSL=OFF"
          ) + listOfNotNull(vulkanGlslcPath?.let { "-DVulkan_GLSLC_EXECUTABLE=$it" })
        }
      }
    }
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
  if (hasNdkAndCmake) {
    externalNativeBuild {
      cmake {
        path = file("../CMakeLists.txt")
        version = resolvedCmakeVersion
      }
    }
  }
  packaging {
    jniLibs {
      useLegacyPackaging = true
    }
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
  // implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.work.runtime.ktx)
  // implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  // implementation(libs.coil.compose)
  implementation(libs.converter.moshi)
  implementation(libs.firebase.ai)
  // Uncomment to use Firestore:
  // implementation(libs.firebase.firestore)

  // Uncomment ALL FOUR of the following dependencies together to use Firebase Auth and Google
  // Sign-In via Credential Manager:
  // implementation(libs.firebase.auth)
  // implementation(libs.androidx.credentials)
  // implementation(libs.androidx.credentials.play.services)
  // implementation(libs.googleid)
  implementation(libs.firebase.appcheck.recaptcha)
  implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.logging.interceptor)
  implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  implementation(libs.retrofit)
  implementation(libs.tukaani.xz)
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
