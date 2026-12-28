# Keep kotlinx.serialization models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.jehutyx.apps.xpidermetal.**$$serializer { *; }
-keepclassmembers class com.jehutyx.apps.xpidermetal.** {
    *** Companion;
}
-keepclasseswithmembers class com.jehutyx.apps.xpidermetal.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# jaudiotagger builds ID3 frame bodies and data types with Class.forName("...FrameBody" + id)
-keep class org.jaudiotagger.** { *; }
# Desktop-only artwork code; on Android it is bypassed by TagOptionSingleton.isAndroid
-dontwarn java.awt.**
-dontwarn javax.imageio.**
-dontwarn javax.swing.**

# ONNX Runtime's native code looks up these classes and members by name (JNI)
-keep class ai.onnxruntime.** { *; }

# JSch finds its ciphers, signatures and key exchanges by the class names in its configuration
-keep class com.jcraft.jsch.** { *; }
# Optional parts of JSch for desktop systems
-dontwarn com.sun.jna.**
-dontwarn org.apache.logging.log4j.**
-dontwarn org.ietf.jgss.**
-dontwarn org.newsclub.net.unix.**
-dontwarn org.slf4j.**

# The library of yt-dlp reads its files with commons-compress, which finds its kinds of fields by class
-keep class com.yausername.** { *; }
-keep class org.apache.commons.compress.archivers.zip.** { *; }
-dontwarn org.apache.commons.compress.**
-dontwarn org.tukaani.xz.**
-dontwarn java.beans.**

# The library of the lights of the phones of Nothing talks to their system
-keep class com.nothing.** { *; }
