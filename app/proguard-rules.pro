# ==============================================================================
# TOOLZ ULTIMATE STABILITY R8 CONFIGURATION
# Focus: 100% Reliability, Polymorphic Serialization Fix, Gemini & Media3 Safety
# ==============================================================================

# ------------------------------------------------------------------------------
# 1. CORE R8 SETTINGS & GENERAL STABILITY
# ------------------------------------------------------------------------------

# Preserve essential attributes for reflection, stack traces, and generics
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod,Exceptions,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,RuntimeVisibleTypeAnnotations
-renamesourcefileattribute SourceFile
-keepnames class * implements java.io.Serializable

# Ignore missing JVM-only classes not present on Android
-dontwarn java.beans.**
-dontwarn javax.annotation.**
-dontwarn javax.script.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn org.checkerframework.**
-dontwarn com.google.errorprone.annotations.**

# ------------------------------------------------------------------------------
# 2. KOTLINX SERIALIZATION (CRITICAL FOR STABILITY)
# ------------------------------------------------------------------------------

# Keep all serializable classes and their generated code
-keep @kotlinx.serialization.Serializable class * { *; }
-keepclassmembers class * {
    *** Companion;
    *** $serializer;
}

# Keep the KSerializer implementations and common serialization classes
-keep class * implements kotlinx.serialization.KSerializer { *; }
-keep class * extends kotlinx.serialization.KSerializer { *; }
-keep class kotlinx.serialization.** { *; }
-keep interface kotlinx.serialization.** { *; }
-dontwarn kotlinx.serialization.**

# Fix for "Cannot serialize abstract class" - Keep all polymorphic info
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
    @kotlinx.serialization.Transient <fields>;
}

# ------------------------------------------------------------------------------
# 3. ML KIT & NATIVE RUNTIMES
# ------------------------------------------------------------------------------

# Native runtimes (ORT) & JNI
# ------------------------------------------------------------------------------
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# ------------------------------------------------------------------------------
# 4. DAGGER HILT & VIEWMODELS
# ------------------------------------------------------------------------------

# Keep Hilt EntryPoints, Modules, and InstallIn
-keep @dagger.hilt.EntryPoint class *
-keep @dagger.hilt.InstallIn class *
-keep @dagger.Module class *

# Keep all ViewModels and their constructors
-keep @dagger.hilt.android.lifecycle.HiltViewModel class *
-keep class * extends androidx.lifecycle.ViewModel {
    <init>(...);
    *;
}

# Keep all injected fields and constructors
-keepclassmembers class * {
    @javax.inject.Inject *;
}

# ------------------------------------------------------------------------------
# 5. ROOM DATABASE, SQLCIPHER & RETROFIT
# ------------------------------------------------------------------------------

# Keep all Room components
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao class *
-keep @androidx.room.Database class *
-keep class * extends androidx.room.RoomDatabase {
    <init>(...);
    *;
}

# SQLCipher
-keep class net.sqlcipher.** { *; }
-dontwarn net.sqlcipher.**
-keep class androidx.sqlite.db.SupportSQLite* { *; }

# Retrofit & OkHttp
-keepclassmembers,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-keep class retrofit2.** { *; }
-dontwarn retrofit2.**
-keep class okhttp3.** { *; }
-dontwarn okhttp3.**

# Moshi
-keep class com.squareup.moshi.** { *; }
-keep @com.squareup.moshi.JsonClass class *
-keepclassmembers class * {
    @com.squareup.moshi.Json *;
}

# ------------------------------------------------------------------------------
# 6. MEDIA3 & CAMERA X
# ------------------------------------------------------------------------------

-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

-keep class androidx.camera.** { *; }
-dontwarn androidx.camera.**

# ------------------------------------------------------------------------------
# 7. COIL 3 (USES KOTLINX SERIALIZATION)
# ------------------------------------------------------------------------------

-keep class coil3.** { *; }
-dontwarn coil3.**

# ------------------------------------------------------------------------------
# 8. OTHER LIBRARIES (FFMPEG, SHIZUKU, NEWPIPE, ETC.)
# ------------------------------------------------------------------------------

# FFmpeg & YouTube-DL
-keep class com.arthenica.ffmpegkit.** { *; }
# Actual package of io.github.junkfood02.youtubedl-android. The previous
# com.yaedd/com.junkfood entries were typos, so R8 renamed YoutubeDL and its
# getInstance() method, breaking the reflective init in ToolzApplication.
-keep class com.yausername.youtubedl_android.** { *; }
-keep interface com.yausername.youtubedl_android.DownloadProgressCallback { *; }

# Shizuku API
-keep class dev.rikka.shizuku.** { *; }
-keep class rikka.shizuku.** { *; }
-dontwarn dev.rikka.shizuku.**
-dontwarn rikka.shizuku.**

# NewPipe Extractor
-keep class com.github.TeamNewPipe.Extractor.** { *; }
-dontwarn com.github.TeamNewPipe.Extractor.**

# Exp4j, Jsoup, Commonmark, SVG, ZXing
-keep class net.objecthunter.exp4j.** { *; }
-keep class org.jsoup.** { *; }
-keep class org.commonmark.** { *; }
-keep class com.caverock.androidsvg.** { *; }
-keep class com.google.zxing.** { *; }

# ONNX Runtime — native code calls back into Java constructors (e.g. NodeInfo),
# which R8 cannot see. ORT 1.29 consumer rules don't cover them (fatal abort in
# release). Keep the whole package, same as Shizuku above.
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# PdfBox-Android — JPX (JPEG2000) decoder is an optional dependency that
# JPXFilter references reflectively; absent on Android, guarded by catch at
# runtime. Tell R8 not to fail the release build on it.
-dontwarn com.gemalto.jp2.**
-dontwarn com.tom_roush.pdfbox.**
-keep class com.tom_roush.pdfbox.** { *; }

# apksig (Web-to-App on-device v1/v2/v3 APK signing)
# Asn1DerEncoder uses reflection on @Asn1Class / @Asn1Field models in internal.pkcs7 & internal.x509.
-keep @com.android.apksig.internal.asn1.Asn1Class class * { *; }
-keep class com.android.apksig.internal.pkcs7.** { *; }
-keep class com.android.apksig.internal.x509.** { *; }
-keep class com.android.apksig.internal.asn1.** { *; }
-keepclassmembers class * {
    @com.android.apksig.internal.asn1.Asn1Field *;
}

# ------------------------------------------------------------------------------
# 9. PROJECT-SPECIFIC DATA & UI (SAFETY OVERRIDE)
# ------------------------------------------------------------------------------

# Keep all project code to guarantee 100% runtime stability
-keep class com.frerox.toolz.** { *; }

# Keep Parcelable and BuildConfig
-keep class * implements android.os.Parcelable {
    public static final android.os.Parcelable$Creator *;
}
-keepclassmembers class com.frerox.toolz.BuildConfig {
    public static final java.lang.String *;
}
