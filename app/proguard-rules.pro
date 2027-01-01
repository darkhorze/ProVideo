# Keep Room, Serialization, Retrofit, Hilt, Media3, LibVLC rules clean
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-keepattributes SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile

# Kotlinx Serialization
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclassmembers class <1>$* {
    kotlinx.serialization.KSerializer serializer(...);
}

# LibVLC JNI callbacks (added ahead of Milestone 3)
-keep class org.videolan.libvlc.** { *; }
-dontwarn org.videolan.libvlc.**

# Media3
-dontwarn androidx.media3.**
