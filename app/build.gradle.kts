import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.skyla.assistant"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.skyla.assistant"
        minSdk = 26
        targetSdk = 35
        versionCode = 14
        versionName = "1.6.0"
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    signingConfigs {
        val ks = Properties()
        val configuredPath = providers.gradleProperty("skylaSigningProperties").orNull
        val ksFile = rootProject.file(configuredPath ?: "keystore.properties")
        if (configuredPath != null || ksFile.exists()) ksFile.inputStream().use { ks.load(it) }
        if (ks.getProperty("storeFile") != null) {
            create("skyla") {
                val path = ks.getProperty("storeFile")
                // Existing projects use paths relative to :app. External files can be self-contained.
                storeFile = if (configuredPath == null) file(path) else ksFile.parentFile.resolve(path)
                storePassword = ks.getProperty("storePassword")
                keyAlias = ks.getProperty("keyAlias")
                keyPassword = ks.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("skyla")
        }
        debug {
            if (providers.gradleProperty("skylaSeparateTest").orNull == "true") {
                applicationIdSuffix = ".testlab"
            } else {
                signingConfigs.findByName("skyla")?.let { signingConfig = it }
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    androidResources {
        noCompress += listOf("onnx", "txt")
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.12.00")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-service:2.9.4")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    testImplementation("junit:junit:4.13.2")
}
