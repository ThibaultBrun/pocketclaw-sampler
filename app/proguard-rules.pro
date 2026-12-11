# Keep JNI entry points
-keepclasseswithmembernames class * { native <methods>; }
-keep class com.pocketclaw.sampler.audio.NativeAudio { *; }

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class **$$serializer { *; }
-keepclasseswithmembers class * { @kotlinx.serialization.Serializable <methods>; }
