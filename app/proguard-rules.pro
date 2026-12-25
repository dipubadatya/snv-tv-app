# =========================================================================
# SNV TV - Production R8 / ProGuard Rules (Media3, Room, Compose, OkHttp)
# =========================================================================

-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*, SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile

# App Models, Remote Config & Serialization (includes Live TV, OTT, Reminders, Progress)
-keep class com.snv.ottplayer.domain.model.** { *; }
-keep class com.snv.ottplayer.ott.model.** { *; }
-keep class com.snv.ottplayer.data.remote.** { *; }
-keep class com.snv.ottplayer.data.local.** { *; }
-keep class com.snv.ottplayer.presentation.player.SnvReminder { *; }
-keep class com.snv.ottplayer.presentation.player.SnvReminder$$serializer { *; }

-keepclassmembers class * {
    @kotlinx.serialization.Serializable <init>(...);
}
-keep,includedescriptorclasses class com.snv.ottplayer.**$$serializer { *; }
-keepclassmembers class com.snv.ottplayer.** {
    *** Companion;
}
-keepnames class kotlinx.serialization.internal.**
-keepclassmembers class kotlinx.serialization.internal.** { *; }

# Keep @Keep & JS Bridge for Nuvio Scraper WebView Runtime
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}
-keepclassmembers class com.snv.ottplayer.ott.resolver.** {
    @android.webkit.JavascriptInterface <methods>;
    public <methods>;
}

# AndroidX Media3 / ExoPlayer (HLS, DASH, SmoothStreaming, RTSP, Extractors, OkHttp)
-keep class androidx.media3.** { *; }
-keep interface androidx.media3.** { *; }
-dontwarn androidx.media3.**

# Room Database & SQLite
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class com.snv.ottplayer.** { *; }
-keep @androidx.room.Dao interface com.snv.ottplayer.** { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase {
    <init>(...);
}
-dontwarn androidx.room.**

# OkHttp, Okio, XZ & Coil Image Loader
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class org.tukaani.xz.** { *; }
-dontwarn org.tukaani.xz.**
-keep class coil.** { *; }
-keep class com.snv.ottplayer.ott.ui.OttSoftBackdropBlurTransformation { *; }

# Jetpack Compose & AndroidX TV
-keep class androidx.tv.material3.** { *; }
-keep class androidx.compose.runtime.** { *; }

# OTA APK FileProvider & Core Android Components
-keep class androidx.core.content.FileProvider { *; }
-keepclassmembers class androidx.core.content.FileProvider { *; }
-keep class com.snv.ottplayer.OttApplication { *; }
-keep class com.snv.ottplayer.AppContainer { *; }

# Optional Platform / TLS Stack Warnings Suppression
-dontwarn javax.naming.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn java.lang.invoke.**
