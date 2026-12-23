plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.mathdesign.app"
    compileSdk = 36
    buildToolsVersion = "35.0.0"
    defaultConfig {
        applicationId = "com.mathdesign.app"
        minSdk = 31
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "com.mathdesign.app.SeshatSmokeRunner"
        ndk { abiFilters += setOf("arm64-v8a", "x86_64") }
        externalNativeBuild {
            cmake {
                val boostDir = providers.gradleProperty("boostHeadersDir").orNull
                if (boostDir != null) arguments += "-DBOOST_HEADERS_DIR=" + boostDir
            }
        }
    }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    ndkVersion = "27.2.12479018"
    androidResources { noCompress += "onnx" }
    externalNativeBuild {
        cmake { path = file("src/main/cpp/CMakeLists.txt"); version = "3.22.1" }
    }
    packaging {
        resources.excludes += setOf("META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/INDEX.LIST", "META-INF/versions/9/OSGI-INF/MANIFEST.MF")
        resources.pickFirsts += setOf("**/*.xsd", "**/Messages.properties", "**/LICENSE.txt", "META-INF/*.md")
    }
}

dependencies {
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.20.0")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    implementation("org.matheclipse:matheclipse-core:3.2.0") {
        exclude(group = "com.google.guava", module = "guava")
        exclude(group = "org.apache.logging.log4j", module = "log4j-core")
    }
    implementation("com.google.guava:guava:33.5.0-android")
    runtimeOnly("com.celeral:log4j2-android:1.0.0")
    testImplementation("junit:junit:4.13.2")
}
