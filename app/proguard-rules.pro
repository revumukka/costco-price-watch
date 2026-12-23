# Costco Price Watch R8 rules.
# Most libraries (Room, Hilt, WorkManager, ML Kit, kotlinx.serialization, OkHttp, Glance) ship
# their own consumer rules. The rules below cover app-specific reflection.

# JavaScript bridge methods (legacy fallback) must keep their names.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Type-safe navigation routes are serialized by name.
-keep @kotlinx.serialization.Serializable class com.revanthmukka.costcopricewatch.ui.** { *; }

# Room entities/projections are read by generated code; keep field names stable for schema export.
-keep class com.revanthmukka.costcopricewatch.data.db.** { *; }

# jsoup optional re2j dependency is not used.
-dontwarn com.google.re2j.**

# Keep line numbers for readable crash traces.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
