# Keep rules for PantauID R8 Release
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Kotlinx Serialization
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-keep,includedescriptorclasses class com.pantau.cctv.**$$serializer { *; }
-keepclassmembers class com.pantau.cctv.** {
    *** Companion;
}

# Room Entities & Database
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**
-keep class com.pantau.cctv.data.local.entity.** { *; }

# AndroidX DataStore & Protobuf
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}

# AndroidX WorkManager
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends androidx.work.WorkerFactory
-dontwarn androidx.work.**

# Media3 / ExoPlayer & OkHttp DataSource
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# MapLibre Android SDK
-keep class org.maplibre.** { *; }
-dontwarn org.maplibre.**
-dontwarn com.mapbox.**

# Play Services Location
-keep class com.google.android.gms.location.** { *; }
-dontwarn com.google.android.gms.**

# Coil Image Loader
-dontwarn coil.**
-keepclassmembers class coil.** { *; }
