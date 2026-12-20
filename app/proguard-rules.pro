# Keep Firestore @Keep models, @DocumentId, @ServerTimestamp, and Room entities under R8/ProGuard
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeInvisibleAnnotations
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
    @com.google.firebase.firestore.DocumentId *;
    @com.google.firebase.firestore.ServerTimestamp *;
    @com.google.firebase.firestore.PropertyName *;
}

# Sync & Room domain models
-keep class com.example.sync.** { *; }
-keep class com.example.data.** { *; }
-keep class com.example.ai.** { *; }
-keep class com.example.ide.** { *; }

# Moshi reflection & generated adapters
-keepclassmembers class * {
    @com.squareup.moshi.Json *;
    @com.squareup.moshi.FromJson *;
    @com.squareup.moshi.ToJson *;
}

# Preserve line numbers for readable stack traces in release crash reports
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Suppress benign warnings from optional Retrofit / OkHttp platform classes
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-dontwarn javax.annotation.**
