# Room Database & Entities
-keep class com.example.data.local.** { *; }
-keepclassmembers class com.example.data.local.** {
    *;
}

# Kotlinx Serialization / JSON Models
-keep class com.example.model.** { *; }
-keepclassmembers class com.example.model.** {
    *;
}

# Google Play Services & OAuth / Drive API
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.android.gms.**

# OkHttp & Retrofit (if any)
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class okhttp3.** { *; }

# ExifInterface
-dontwarn androidx.exifinterface.**
