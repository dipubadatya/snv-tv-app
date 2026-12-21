-keep class com.snv.ottplayer.domain.model.** { *; }
-keep class com.snv.ottplayer.ott.model.** { *; }
-keep class com.snv.ottplayer.data.remote.** { *; }
-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*

-keepclassmembers class * {
    @kotlinx.serialization.Serializable <init>(...);
}
-keep,includedescriptorclasses class com.snv.ottplayer.**$$serializer { *; }
-keepclassmembers class com.snv.ottplayer.** {
    *** Companion;
}

-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

-keep class androidx.core.content.FileProvider { *; }
-keepclassmembers class androidx.core.content.FileProvider { *; }

-keepclassmembers class com.snv.ottplayer.ott.resolver.** {
    @android.webkit.JavascriptInterface <methods>;
}

-dontwarn javax.naming.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**
