import java.io.File

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
}

val modelRoot = rootProject.file("models")
val requiredModels = listOf(
  "whisper/base-encoder.int8.onnx",
  "whisper/base-decoder.int8.onnx",
  "whisper/base-tokens.txt",
  "mt/m2m/model.bin",
  "mt/m2m/config.json",
  "mt/m2m/shared_vocabulary.json",
  "mt/m2m/sentencepiece.bpe.model",
) + listOf(
  "opus-mt-en-ln",
  "opus-mt-ln-en",
  "opus-mt-en-kg",
  "opus-mt-kg-en",
  "opus-mt-en-lua",
  "opus-mt-lua-en",
).flatMap { pair ->
  listOf(
    "mt/$pair/model.bin",
    "mt/$pair/config.json",
    "mt/$pair/shared_vocabulary.json",
    "mt/$pair/source.spm",
    "mt/$pair/target.spm",
  )
}

android {
  namespace = "com.livetranslator.app"
  compileSdk = 36
  ndkVersion = "27.2.12479018"
  defaultConfig {
    applicationId = "com.livetranslator.app"
    minSdk = 26
    targetSdk = 36
    versionCode = 11
    versionName = "2.1.2"
    ndk {
      abiFilters += "arm64-v8a"
    }
    externalNativeBuild {
      cmake {
        arguments += listOf("-DANDROID_STL=c++_shared")
      }
    }
  }

  signingConfigs {
    create("release") {
      val keystore = rootProject.file("keystore/livetranslator.jks")
      if (keystore.exists()) {
        storeFile = keystore
        storePassword = "livetranslator"
        keyAlias = "livetranslator"
        keyPassword = "livetranslator"
      }
    }
  }

  buildTypes {
    release {
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      val releaseSigning = signingConfigs.getByName("release")
      signingConfig = if (releaseSigning.storeFile?.exists() == true) {
        releaseSigning
      } else {
        signingConfigs.getByName("debug")
      }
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

  externalNativeBuild {
    cmake {
      path = file("src/main/cpp/CMakeLists.txt")
    }
  }

  sourceSets {
    getByName("main") {
      assets.directories.add(modelRoot.absolutePath)
    }
  }

  androidResources {
    // Keep model weights uncompressed so the first launch can copy them as stored bytes.
    // AAPT otherwise unpacks .gz assets and drops the extension the Jasmine installer opens.
    noCompress += listOf("onnx", "gz", "bin", "spm", "model")
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
    jniLibs {
      excludes += listOf(
        "**/armeabi/**",
        "**/armeabi-v7a/**",
        "**/x86/**",
        "**/x86_64/**",
      )
      pickFirsts += listOf("**/libc++_shared.so")
      // Compressed native libraries keep the download smaller. Android extracts them at install.
      useLegacyPackaging = true
    }
  }

  testOptions {
    unitTests.isReturnDefaultValues = true
  }
}

// AGP unpacks every .gz asset and drops the extension. The Jasmine installer
// opens jp/lex.gz and han/{zh,yue}.dat.gz and checks those exact bytes.
fun registerKitGzipRestore(variant: String) {
  val mergeName = "merge${variant}Assets"
  val assetRoot = layout.projectDirectory.dir("src/main/assets").asFile
  val mergedDir = layout.buildDirectory.dir("intermediates/assets/${variant.lowercase()}/$mergeName")
  val dictionaries = listOf("jp/lex.gz", "han/zh.dat.gz", "han/yue.dat.gz")
  // Restore the .gz names before compression records the merged asset paths.
  tasks.configureEach {
    if (name == mergeName) {
      doLast {
        val root = mergedDir.get().asFile
        for (relative in dictionaries) {
          val source = File(assetRoot, relative)
          if (!source.isFile) error("Missing Jasmine dictionary $relative")
          val target = File(root, relative)
          target.parentFile?.mkdirs()
          source.copyTo(target, overwrite = true)
          File(root, relative.removeSuffix(".gz")).delete()
        }
      }
    }
  }
}

registerKitGzipRestore("Debug")
registerKitGzipRestore("Release")

kotlin {
  jvmToolchain(17)
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)

  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.lifecycle.service)
  implementation(libs.androidx.activity.compose)
  implementation(libs.kotlinx.coroutines.android)

  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  debugImplementation(libs.androidx.compose.ui.tooling)

  implementation(libs.onnxruntime.android)
  implementation(files("libs/sherpa-onnx-static-link-onnxruntime-2.0.4.aar"))

  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation("org.json:json:20240303")
}
