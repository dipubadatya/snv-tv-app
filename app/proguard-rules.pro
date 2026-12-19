-keep class com.snv.ottplayer.domain.model.** { *; }
-keep class com.snv.ottplayer.data.remote.** { *; }
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <init>(...);
}
-keep,includedescriptorclasses class com.snv.ottplayer.data.remote.**$$serializer { *; }
-keepclassmembers class com.snv.ottplayer.data.remote.** {
    *** Companion;
}
-keep class androidx.core.content.FileProvider { *; }
-keepclassmembers class androidx.core.content.FileProvider { *; }
-dontwarn org.videolan.libvlc.**
