# Preserve line numbers for crash stack traces in release builds
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep @Keep annotated Firestore models and fields
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @com.google.firebase.firestore.DocumentId <fields>;
    @com.google.firebase.firestore.ServerTimestamp <fields>;
    @com.google.firebase.firestore.PropertyName <fields>;
}

# Keep kobaltPOS data models used for Firestore reflection & Room/Moshi serialization
-keep class com.example.data.model.** { *; }
-keep class com.example.data.local.*Entity { *; }

# Keep kotlinx.serialization generated serializers and @Serializable classes
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keep,includedescriptorclasses class com.example.**$$serializer { *; }
-keepclassmembers class com.example.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Moshi generated adapters and Retrofit remote response DTOs
-keep class com.example.data.remote.*Response { *; }
-keep class com.example.data.remote.*Data { *; }
-keep class com.example.data.remote.*Error { *; }
