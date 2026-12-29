# ==============================================================================
# ProGuard / R8 Rules for الكامل-مختصر (Offline-First Encrypted Vault)
# ==============================================================================

# 1. Room Database, Entities, DAOs, and generated _Impl classes
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep class com.example.data.local.entity.** { *; }
-keep class com.example.data.local.dao.** { *; }
-keep class com.example.data.local.AppDatabase { *; }
-keep class com.example.data.local.AppDatabase_Impl { *; }

# Keep Room SQLite / SupportSQLite reflection hooks
-keep class androidx.sqlite.db.** { *; }
-keep class androidx.room.** { *; }

# 2. Local Encryption, Password Backup Engine & Android Keystore (AES/GCM/NoPadding)
-keep class com.example.security.** { *; }
-keep class com.example.backup.** { *; }
-keep class com.example.data.preferences.** { *; }
-keep class javax.crypto.** { *; }
-keep class java.security.** { *; }
-keep class android.security.keystore.** { *; }

# 3. AndroidX Browser (Custom Tabs), Biometric & DataStore Preferences
-keep class androidx.browser.customtabs.** { *; }
-keep class androidx.biometric.** { *; }
-keep class androidx.datastore.preferences.** { *; }

# 4. Kotlin Metadata, Coroutines & Flow
-keepattributes Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# 5. Strip verbose logging in Release builds to protect sensitive vault state
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
}

# 6. Repackage obfuscated classes cleanly & preserve minimal crash mapping
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
