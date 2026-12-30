# Keep kotlinx.serialization classes
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.kinetix.app.ai.**$$serializer { *; }
-keep,includedescriptorclasses class com.kinetix.app.agent.**$$serializer { *; }
-keepclasseswithmembers class com.kinetix.app.** { kotlinx.serialization.KSerializer serializer(...); }

# MediaPipe
-keep class com.google.mediapipe.** { *; }
