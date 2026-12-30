import java.net.URI
import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.androidx.baselineprofile)
}

android {
    namespace = "com.jehutyx.apps.xpidermetal"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.jehutyx.apps.xpidermetal"
        minSdk = 29
        targetSdk = 35
        versionCode = 208
        versionName = "1.0.118"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }

        // Shown in the list of components of the About screen
        mapOf(
            "KOTLIN" to libs.versions.kotlin,
            "COROUTINES" to libs.versions.coroutines,
            "SERIALIZATION" to libs.versions.serialization,
            "COMPOSE_BOM" to libs.versions.composeBom,
            "MEDIA3" to libs.versions.media3,
            "ROOM" to libs.versions.room,
            "HILT" to libs.versions.hilt,
            "COIL" to libs.versions.coil,
            "OKHTTP" to libs.versions.okhttp,
            "JSOUP" to libs.versions.jsoup,
            "JAUDIOTAGGER" to libs.versions.jaudiotagger,
            "ONNXRUNTIME" to libs.versions.onnxruntime,
            "JSCH" to libs.versions.jsch,
            "LIBARCHIVE" to libs.versions.libarchive,
            "BOUNCYCASTLE" to libs.versions.bouncycastle,
            "YOUTUBEDL" to libs.versions.youtubedlAndroid
        ).forEach { (name, version) ->
            buildConfigField("String", "VERSION_$name", "\"${version.get()}\"")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    // One release APK per ABI: the native ONNX Runtime is most of the download.
    // App bundles already split by ABI and don't support this block.
    splits {
        abi {
            isEnable = gradle.startParameter.taskNames.any { it.contains("assembleRelease", ignoreCase = true) }
            reset()
            // No phone has x86, and an emulator can use the debug APK
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        // yt-dlp runs its own Python, and Android only lets run programs that are unpacked with the app
        jniLibs.useLegacyPackaging = true
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/versions/*/OSGI-INF/MANIFEST.MF"
        }
    }
}

// The splits don't take them out of the universal APK
androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        variant.packaging.jniLibs.excludes.addAll("lib/x86/**", "lib/x86_64/**")
    }
}

android.sourceSets["androidTest"].assets.srcDir("$projectDir/schemas")

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// Its license doesn't let the repository include it, so it is downloaded from Nothing the first time, always the same file
val glyphSdk = layout.projectDirectory.file("libs/glyph-matrix-sdk-2.0.aar").asFile
val downloadGlyphSdk by tasks.registering {
    val file = glyphSdk
    val url = "https://raw.githubusercontent.com/Nothing-Developer-Programme/GlyphMatrix-Developer-Kit/" +
        "999b1143a6bff0dd79db11d21b92c15c56a346b1/glyph-matrix-sdk-2.0.aar"
    val sha256 = "be00ee9cd7115f6b11984c6e31fe98e298fb726940d1555063610685ef3bbf29"
    outputs.file(file)
    onlyIf { !file.exists() }
    doLast {
        val bytes = URI(url).toURL().openStream().use { it.readBytes() }
        val found = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        check(found == sha256) { "The Glyph Matrix SDK is not the expected file: $found" }
        file.parentFile.mkdirs()
        file.writeBytes(bytes)
    }
}

dependencies {
    // The lights of the Nothing Phone (3)
    implementation(files(glyphSdk).builtBy(downloadGlyphSdk))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.service)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.datasource.okhttp)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.media3.common)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.palette.ktx)
    implementation(libs.coil.compose)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.guava)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.okhttp)
    implementation(libs.jsoup)
    implementation(libs.jaudiotagger)
    implementation(libs.onnxruntime.android)
    implementation(libs.jsch)
    // JSch needs it for Ed25519, the usual kind of SSH key, and for the newer key exchanges
    implementation(libs.bouncycastle)
    // yt-dlp with its Python. GPL 3.0
    implementation(libs.youtubedl.android)
    // Reads ZIP, RAR and 7z without the code of unRAR, whose license doesn't go with the GPL
    implementation(libs.libarchive)
    // On the phone, without sending the text anywhere
    implementation(libs.mlkit.translate)
    implementation(libs.mlkit.language.id)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)

    debugImplementation(libs.androidx.ui.tooling)

    // What to compile when it is installed, see the baselineprofile module
    implementation(libs.androidx.profileinstaller)
    baselineProfile(project(":baselineprofile"))
}
