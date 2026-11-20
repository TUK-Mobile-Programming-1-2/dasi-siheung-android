# Keep generic signatures, annotations, and nested class metadata required by Retrofit & Kotlinx Serialization.
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod

# Retrofit service interfaces
-keep interface com.dasisiheung.android.core.data.**Api { *; }
-keep interface com.dasisiheung.android.feature.provider.**Api { *; }

# Kotlinx Serialization models & generated serializers in core-data and feature-provider
-keep,includedescriptorclasses class com.dasisiheung.android.core.data.**$$serializer { *; }
-keepclassmembers class com.dasisiheung.android.core.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.dasisiheung.android.core.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.dasisiheung.android.feature.provider.**$$serializer { *; }
-keepclassmembers class com.dasisiheung.android.feature.provider.** {
    *** Companion;
}
-keepclasseswithmembers class com.dasisiheung.android.feature.provider.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Enum reflection used by Retrofit/Serialization/Navigation
-keepclassmembers enum com.dasisiheung.android.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Kakao Map SDK native/JNI bridge
-keep class com.kakao.vectormap.** { *; }
-dontwarn com.kakao.vectormap.**
