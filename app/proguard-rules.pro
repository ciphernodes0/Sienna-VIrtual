# Sienna Virtual ProGuard Rules

# Keep VirtualEngine and core classes
-keep class com.sienna.virtual.core.VirtualEngine { *; }
-keep class com.sienna.virtual.core.client.** { *; }
-keep class com.sienna.virtual.core.service.** { *; }
-keep class com.sienna.virtual.core.hook.** { *; }
-keep class com.sienna.virtual.core.stub.** { *; }
-keep class com.sienna.virtual.core.vfs.** { *; }

# Keep native hook classes
-keep class com.sienna.virtual.native.hook.** { *; }
-keep class com.sienna.virtual.native.vfs.** { *; }

# Keep model classes for serialization
-keep class com.sienna.virtual.common.model.** { *; }

# Keep reflection-used classes
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

# Keep enum values
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Don't obfuscate annotations
-keepattributes *Annotation*

# Keep native method names
-keepclasseswithmembernames class * {
    native <methods>;
}

# Keep Parcelable implementations
-keep class * implements android.os.Parcelable {
    public static final ** CREATOR;
}

# Keep Serializable implementations
-keep class * implements java.io.Serializable

# Keep Kotlinx serialization
-keep class kotlinx.serialization.** { *; }

# Keep Compose
-keep class androidx.compose.** { *; }

# Keep Material3
-keep class androidx.compose.material3.** { *; }

# Keep Coil
-keep class coil.** { *; }

# Keep Datastore
-keep class androidx.datastore.** { *; }

# Keep OkHttp/Retrofit if used
-keep class okhttp3.** { *; }
-keep class retrofit2.** { *; }

# Suppress warnings for reflection
-dontwarn java.lang.reflect.**
-dontwarn sun.misc.Unsafe
-dontwarn kotlinx.coroutines.**
-dontwarn androidx.compose.**

# Keep line numbers for debugging
-keepattributes SourceFile,LineNumberTable

# Keep virtualization-specific classes from being removed
-keep class com.sienna.virtual.** { *; }