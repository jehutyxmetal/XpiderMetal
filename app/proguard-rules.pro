# Keep kotlinx.serialization models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.xpidermetal.app.**$$serializer { *; }
-keepclassmembers class com.xpidermetal.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.xpidermetal.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}
