# Add project specific ProGuard rules here.
# Sufi Assist Play Protect & Accessibility Node Safety Rules
# Keep AccessibilityService, TileService, and Room Entities intact with zero obfuscation or reflection issues.

-dontobfuscate
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep AccessibilityService & Quick Settings TileService
-keep public class * extends android.accessibilityservice.AccessibilityService { *; }
-keep public class * extends android.service.quicksettings.TileService { *; }

# Keep Android AccessibilityNodeInfo & event classes intact
-keep class android.view.accessibility.** { *; }

# Keep Room Database entities and DAOs
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao class * { *; }

# Keep Sufi Assist domain and service classes readable for Play Protect static inspection
-keep class com.example.** { *; }
