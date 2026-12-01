import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// CI passes the release key through env vars; a local build reads ~/.android-keys/sada-release.properties
val keyEnv = mapOf(
    "storeFile" to "SADA_KEYSTORE_FILE",
    "storePassword" to "SADA_KEYSTORE_PASSWORD",
    "keyAlias" to "SADA_KEY_ALIAS",
    "keyPassword" to "SADA_KEY_PASSWORD",
)
val envSigning = keyEnv.mapValues { (_, name) -> System.getenv(name) }
val releaseSigning: Map<String, String>? = if (envSigning.values.any { it != null }) {
    // Any of them set means a signed build was asked for, so a missing secret fails instead of falling back
    val missing = keyEnv.filterKeys { envSigning[it].isNullOrBlank() }.values
    if (missing.isNotEmpty()) throw GradleException("Release signing: ${missing.joinToString()} not set or empty")
    val store = file(envSigning.getValue("storeFile")!!)
    if (!store.isFile || store.length() == 0L) throw GradleException("Release signing: keystore $store is missing or empty")
    envSigning.mapValues { it.value!! }
} else {
    file("${System.getProperty("user.home")}/.android-keys/sada-release.properties")
        .takeIf { it.isFile }
        ?.let { source -> Properties().apply { source.inputStream().use(::load) } }
        ?.let { props -> props.stringPropertyNames().associateWith { props.getProperty(it) } }
}

// A tag build publishes the APK, so CI never signs one with the debug key
if (releaseSigning == null && System.getenv("CI") == "true" && System.getenv("GITHUB_REF_TYPE") == "tag") {
    throw GradleException("Release signing: a CI tag build needs ${keyEnv.values.joinToString()}")
}

// Contributors can still build a release without the key; it just can't update an official install
if (releaseSigning == null) {
    gradle.taskGraph.whenReady {
        if (hasTask("${project.path}:packageRelease") || hasTask("${project.path}:signReleaseBundle")) {
            logger.warn(
                "WARNING: this release build is signed with the DEBUG key. Set ${keyEnv.values.joinToString()} " +
                    "or create ~/.android-keys/sada-release.properties to sign it with a release key.",
            )
        }
    }
}

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "app.sada"
    compileSdk = 36
    ndkVersion = "27.0.12077973"

    defaultConfig {
        applicationId = "com.yousefaman.sada"
        minSdk = 33
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0-beta.1"

        ndk {
            abiFilters += "arm64-v8a"
        }
        externalNativeBuild {
            cmake {
                arguments += listOf("-DANDROID_STL=none", "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON")
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    signingConfigs {
        releaseSigning?.let { key ->
            create("release") {
                storeFile = file(key.getValue("storeFile"))
                storePassword = key.getValue("storePassword")
                keyAlias = key.getValue("keyAlias")
                keyPassword = key.getValue("keyPassword")
            }
        }
    }

    buildTypes {
        // With the release key present, debug builds share its signature so they install over a release on the phone
        val signing = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        debug {
            signingConfig = signing
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signing
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        aidl = true
        buildConfig = true
        prefab = true
    }

    packaging {
        // Bouncy Castle certificate path reviewer messages; pairing doesn't use them
        resources.excludes += "org/bouncycastle/x509/CertPathReviewerMessages*.properties"
    }

    lint {
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
    }
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.media3.exoplayer)

    implementation(libs.boringssl)
    implementation(libs.libcxx)
    implementation(libs.hiddenapibypass)
    implementation(libs.bouncycastle.bcpkix)
    compileOnly(project(":conscrypt-stub"))

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
