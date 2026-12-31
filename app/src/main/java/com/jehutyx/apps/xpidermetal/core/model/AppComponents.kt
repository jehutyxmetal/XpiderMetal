package com.jehutyx.apps.xpidermetal.core.model

import com.jehutyx.apps.xpidermetal.BuildConfig

/** The terms a component is used under. Without an [asset], its author only publishes them at [url]. */
enum class ComponentLicense(val displayName: String, val asset: String?, val url: String) {
    APACHE_2("Apache License 2.0", "licenses/apache-2.0.txt", "https://www.apache.org/licenses/LICENSE-2.0"),
    MIT("MIT License", "licenses/mit.txt", "https://opensource.org/license/mit"),
    LGPL_2_1("GNU LGPL 2.1", "licenses/lgpl-2.1.txt", "https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html"),
    GPL_3("GNU GPL 3.0", "licenses/gpl-3.0.txt", "https://www.gnu.org/licenses/gpl-3.0.html"),
    UNLICENSE("The Unlicense", null, "https://unlicense.org"),
    PSF("Python Software Foundation License", null, "https://docs.python.org/3/license.html"),
    OFL_1_1("SIL Open Font License 1.1", "licenses/ofl-1.1.txt", "https://openfontlicense.org"),
    LIBARCHIVE("BSD 2-Clause", "licenses/libarchive.txt", "https://github.com/libarchive/libarchive/blob/master/COPYING"),
    JSCH("BSD + ISC", "licenses/jsch.txt", "https://github.com/mwiede/jsch"),
    ML_KIT("ML Kit Terms of Service", null, "https://developers.google.com/ml-kit/terms"),
    ANDROID_SDK("Android SDK License", null, "https://developer.android.com/studio/terms")
}

enum class ComponentKind { LIBRARY, FONT, AI_MODEL }

/**
 * Something made by others that the app includes or downloads.
 *
 * @param name null for the rest of AndroidX, whose name is translated
 * @param copyright as its author writes it, since most licenses ask to keep it
 */
data class AppComponent(
    val name: String?,
    val copyright: String,
    val url: String,
    val license: ComponentLicense,
    val version: String? = null,
    val kind: ComponentKind = ComponentKind.LIBRARY
)

/** To be updated along with the dependencies of the app, its fonts and its AI models. */
val AppComponents: List<AppComponent> = listOf(
    AppComponent("Kotlin", "JetBrains s.r.o. and Kotlin contributors", "https://kotlinlang.org", ComponentLicense.APACHE_2, BuildConfig.VERSION_KOTLIN),
    AppComponent("kotlinx.coroutines", "JetBrains s.r.o. and contributors", "https://github.com/Kotlin/kotlinx.coroutines", ComponentLicense.APACHE_2, BuildConfig.VERSION_COROUTINES),
    AppComponent("kotlinx.serialization", "JetBrains s.r.o. and contributors", "https://github.com/Kotlin/kotlinx.serialization", ComponentLicense.APACHE_2, BuildConfig.VERSION_SERIALIZATION),
    AppComponent("Jetpack Compose", "The Android Open Source Project", "https://developer.android.com/compose", ComponentLicense.APACHE_2, BuildConfig.VERSION_COMPOSE_BOM),
    AppComponent("AndroidX Media3", "The Android Open Source Project", "https://github.com/androidx/media", ComponentLicense.APACHE_2, BuildConfig.VERSION_MEDIA3),
    AppComponent("AndroidX Room", "The Android Open Source Project", "https://developer.android.com/jetpack/androidx/releases/room", ComponentLicense.APACHE_2, BuildConfig.VERSION_ROOM),
    AppComponent(null, "The Android Open Source Project", "https://developer.android.com/jetpack/androidx", ComponentLicense.APACHE_2),
    AppComponent("Dagger Hilt", "The Dagger Authors", "https://dagger.dev/hilt", ComponentLicense.APACHE_2, BuildConfig.VERSION_HILT),
    AppComponent("Coil", "Coil Contributors", "https://coil-kt.github.io/coil", ComponentLicense.APACHE_2, BuildConfig.VERSION_COIL),
    AppComponent("Accompanist", "The Android Open Source Project", "https://github.com/google/accompanist", ComponentLicense.APACHE_2),
    AppComponent("OkHttp", "Square, Inc.", "https://square.github.io/okhttp", ComponentLicense.APACHE_2, BuildConfig.VERSION_OKHTTP),
    AppComponent("Okio", "Square, Inc.", "https://square.github.io/okio", ComponentLicense.APACHE_2),
    AppComponent("Guava", "The Guava Authors", "https://github.com/google/guava", ComponentLicense.APACHE_2),
    AppComponent("Firebase Components", "Google LLC", "https://github.com/firebase/firebase-android-sdk", ComponentLicense.APACHE_2),
    AppComponent("jsoup", "Copyright (c) 2009-2024 Jonathan Hedley <https://jsoup.org/>", "https://jsoup.org", ComponentLicense.MIT, BuildConfig.VERSION_JSOUP),
    AppComponent("Jaudiotagger", "Paul Taylor and the Jaudiotagger contributors", "https://bitbucket.org/ijabz/jaudiotagger", ComponentLicense.LGPL_2_1, BuildConfig.VERSION_JAUDIOTAGGER),
    AppComponent("JSch", "Copyright (c) 2002-2015 Atsuhiko Yamanaka, JCraft,Inc.", "https://github.com/mwiede/jsch", ComponentLicense.JSCH, BuildConfig.VERSION_JSCH),
    AppComponent("Bouncy Castle", "Copyright (c) 2000-2026 The Legion of the Bouncy Castle Inc.", "https://www.bouncycastle.org", ComponentLicense.MIT, BuildConfig.VERSION_BOUNCYCASTLE),
    AppComponent("youtubedl-android", "yausername, JunkFood02 and contributors", "https://github.com/yausername/youtubedl-android", ComponentLicense.GPL_3, BuildConfig.VERSION_YOUTUBEDL),
    AppComponent("libarchive-android", "Hai Zhang", "https://github.com/zhanghai/libarchive-android", ComponentLicense.APACHE_2, BuildConfig.VERSION_LIBARCHIVE),
    AppComponent("libarchive", "Copyright (c) 2003-2018 Tim Kientzle and contributors", "https://www.libarchive.org", ComponentLicense.LIBARCHIVE),
    AppComponent("yt-dlp", "The yt-dlp contributors", "https://github.com/yt-dlp/yt-dlp", ComponentLicense.UNLICENSE),
    AppComponent("Python", "Copyright (c) 2001 Python Software Foundation", "https://www.python.org", ComponentLicense.PSF),
    AppComponent("QuickJS", "Copyright (c) 2017-2024 Fabrice Bellard and Charlie Gordon", "https://bellard.org/quickjs", ComponentLicense.MIT),
    AppComponent("Jackson", "FasterXML, LLC", "https://github.com/FasterXML/jackson", ComponentLicense.APACHE_2),
    AppComponent("Apache Commons", "The Apache Software Foundation", "https://commons.apache.org", ComponentLicense.APACHE_2),
    AppComponent("ONNX Runtime", "Copyright (c) Microsoft Corporation", "https://onnxruntime.ai", ComponentLicense.MIT, BuildConfig.VERSION_ONNXRUNTIME),
    AppComponent("Google ML Kit", "Google LLC", "https://developers.google.com/ml-kit", ComponentLicense.ML_KIT),
    AppComponent("Google Play services", "Google LLC", "https://developers.google.com/android", ComponentLicense.ANDROID_SDK),
    AppComponent("Doto", "Copyright 2024-2024 The Doto Project Authors", "https://github.com/oliverlalan/Doto", ComponentLicense.OFL_1_1, kind = ComponentKind.FONT),
    AppComponent("Space Grotesk", "Copyright 2020 The Space Grotesk Project Authors", "https://github.com/floriankarsten/space-grotesk", ComponentLicense.OFL_1_1, kind = ComponentKind.FONT),
    AppComponent("Space Mono", "Copyright 2016 The Space Mono Project Authors", "https://github.com/googlefonts/spacemono", ComponentLicense.OFL_1_1, kind = ComponentKind.FONT),
    AppComponent("Metal Mania", "Copyright (c) 2012 by Open Window", "https://fonts.google.com/specimen/Metal+Mania", ComponentLicense.OFL_1_1, kind = ComponentKind.FONT),
    AppComponent("Cinzel Decorative", "Copyright 2012 Natanael Gama", "https://fonts.google.com/specimen/Cinzel+Decorative", ComponentLicense.OFL_1_1, kind = ComponentKind.FONT),
    AppComponent("Rajdhani", "Copyright (c) 2014 Indian Type Foundry", "https://fonts.google.com/specimen/Rajdhani", ComponentLicense.OFL_1_1, kind = ComponentKind.FONT),
    AppComponent("Silero VAD", "Copyright (c) 2020-present Silero Team", "https://github.com/snakers4/silero-vad", ComponentLicense.MIT, "5.1.2", ComponentKind.AI_MODEL),
    AppComponent("TinyASR", "Telegram Messenger", "https://huggingface.co/TelegramMessenger/TinyASR", ComponentLicense.APACHE_2, kind = ComponentKind.AI_MODEL),
    AppComponent("TinyASR ONNX", "istupakov", "https://huggingface.co/istupakov/tinyasr-onnx", ComponentLicense.GPL_3, kind = ComponentKind.AI_MODEL)
)

/**
 * The paragraphs of a license. They come cut at 80 columns, which on a phone would leave a short
 * line after each long one.
 */
fun licenseParagraphs(text: String): List<String> =
    text.split(Regex("\\n\\s*\\n"))
        .map { paragraph -> paragraph.trim().replace(Regex("\\s+"), " ") }
        .filter { it.isNotEmpty() }
