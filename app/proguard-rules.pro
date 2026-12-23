# Kálpe — Production R8 / ProGuard Rules
# =========================================================================

# Preserve line numbers for Crashlytics / Play Console stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes Signature,*Annotation*,EnclosingMethod,InnerClasses

# Keep classes and members annotated with @androidx.annotation.Keep
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

# Firestore & Kálpe Data Models (reflection serialization/deserialization)
-keep class com.kalpe.app.data.model.** { *; }
-keep class com.kalpe.app.data.market.** { *; }
-keep class com.kalpe.app.data.industrial.** { *; }
-keep class com.kalpe.app.data.distribution.** { *; }
-keep class com.kalpe.app.data.pos.** { *; }
-keep class com.kalpe.app.data.storage.** { *; }
-keepclassmembers class com.kalpe.app.data.model.** {
    public <init>(...);
    public <fields>;
    public <methods>;
}
-keepclassmembers class com.kalpe.app.data.market.** {
    public <init>(...);
    public <fields>;
    public <methods>;
}
-keepclassmembers class com.kalpe.app.data.industrial.** {
    public <init>(...);
    public <fields>;
    public <methods>;
}
-keepclassmembers class com.kalpe.app.data.distribution.** {
    public <init>(...);
    public <fields>;
    public <methods>;
}
-keepclassmembers class com.kalpe.app.data.pos.** {
    public <init>(...);
    public <fields>;
    public <methods>;
}

# Firebase Firestore annotations
-keepattributes *Annotation*
-keepclassmembers class * {
    @com.google.firebase.firestore.DocumentId *;
    @com.google.firebase.firestore.ServerTimestamp *;
    @com.google.firebase.firestore.PropertyName *;
    @com.google.firebase.firestore.Exclude *;
}

# WebView JavaScript Interface bridges (Interactive Leaflet Map)
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.kalpe.app.ui.components.** {
    @android.webkit.JavascriptInterface <methods>;
}

# OkHttp3 & Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Kotlin Coroutines & Serialization
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keep,includedescriptorclasses class com.kalpe.app.**$$serializer { *; }
-keepclassmembers class com.kalpe.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.kalpe.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Gson (if transitively used by Firebase / Play Services)
-keep class com.google.gson.** { *; }
-dontwarn com.google.gson.**

# ZXing & ML Kit Barcode Scanning
-dontwarn com.google.zxing.**
-keep class com.google.mlkit.** { *; }

# Jetpack Credential Manager & Google Sign-In
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-dontwarn androidx.credentials.**

# Firebase App Check, Cloud Functions & Kálpe Firebase helpers
-keep class com.google.firebase.appcheck.** { *; }
-keep class com.google.firebase.functions.** { *; }
-keep class com.kalpe.app.data.firebase.** { *; }

