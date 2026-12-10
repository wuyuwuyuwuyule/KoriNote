# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

-keepclassmembers class org.yangdai.kori.presentation.component.note.markdown.**$* {
    @android.webkit.JavascriptInterface <methods>;
}

-keepclassmembers class org.yangdai.kori.presentation.component.note.richtext.** {
    @android.webkit.JavascriptInterface <methods>;
}

-keepclassmembers class org.yangdai.kori.presentation.component.note.richtext.**$* {
    @android.webkit.JavascriptInterface <methods>;
}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

-keep class * extends androidx.room.RoomDatabase { <init>(); }

# Keep kotlinx.serialization models for WebDAV sync & backup payloads
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keep,includedescriptorclasses class org.yangdai.kori.data.sync.**$$serializer { *; }
-keepclassmembers class org.yangdai.kori.data.sync.** {
    *** Companion;
}
-keepclasseswithmembers class org.yangdai.kori.data.sync.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class org.yangdai.kori.presentation.screen.settings.**$$serializer { *; }
-keepclassmembers class org.yangdai.kori.presentation.screen.settings.** {
    *** Companion;
}
-keepclasseswithmembers class org.yangdai.kori.presentation.screen.settings.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class org.yangdai.kori.data.local.entity.**$$serializer { *; }
-keepclassmembers class org.yangdai.kori.data.local.entity.** {
    *** Companion;
}
-keepclasseswithmembers class org.yangdai.kori.data.local.entity.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# OkHttp optional platform integrations
-dontwarn org.bouncycastle.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn okhttp3.internal.platform.**

# Strip verbose/debug Android Log calls in release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}