import java.io.File

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
}

android {
  namespace = "com.livetranslator.app"
  compileSdk = 36
  defaultConfig {
    applicationId = "com.livetranslator.app"
    minSdk = 31
    targetSdk = 36
    versionCode = 6
    versionName = "1.5"
    ndk {
      abiFilters += "arm64-v8a"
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

  androidResources {
    // Keep the model uncompressed, and keep the kit's .gz dictionary names.
    // AAPT otherwise unpacks .gz assets and drops the extension the installer opens.
    noCompress += listOf("onnx", "gz")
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
  implementation(libs.kotlinx.coroutines.play.services)

  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  debugImplementation(libs.androidx.compose.ui.tooling)

  implementation(libs.mlkit.translate)
  implementation(libs.mlkit.language.id)
  implementation(libs.mlkit.text.recognition)
  implementation(libs.onnxruntime.android)

  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation("org.json:json:20240303")
}
