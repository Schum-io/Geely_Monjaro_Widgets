plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val appVersionName = "1.3.0"

android {
    namespace = "com.geely.geely_monjaro_widgets"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.geely.geely_monjaro_widgets"
        minSdk = 28
        targetSdk = 36
        versionCode = 8
        versionName = appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // CI (workflow Release) подписывает ключом из секретов; локально — Generate Signed APK, как раньше.
        System.getenv("RELEASE_KEYSTORE")?.let { path ->
            create("release") {
                storeFile = file(path)
                storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("RELEASE_KEY_ALIAS")
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

/** Собирает Magisk-модуль экрана пассажира в assets: приложение ставит его само через root. */
abstract class PsdModuleTask : Exec() {
    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty
}

val psdModule = tasks.register<PsdModuleTask>("psdModule") {
    val dir = rootProject.file("psd-widget-overlay")
    inputs.file(dir.resolve("build.sh"))
    inputs.dir(dir.resolve("overlay"))
    inputs.file(dir.resolve("magisk/module.prop"))
    inputs.dir(dir.resolve("magisk/META-INF"))
    environment("ANDROID_HOME", androidComponents.sdkComponents.sdkDirectory.get().asFile.path)
    commandLine("bash", dir.resolve("build.sh").path)
    argumentProviders.add { listOf(outputDir.get().file("psd_module.zip").asFile.path) }
}

// Имя выходного APK: monjaro-widgets-<version>.apk
androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(psdModule, PsdModuleTask::outputDir)
        variant.outputs.forEach { output ->
            (output as? com.android.build.api.variant.impl.VariantOutputImpl)
                ?.outputFileName?.set("monjaro-widgets-$appVersionName.apk")
        }
    }
}

dependencies {
    compileOnly(project(":glycar-api"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}