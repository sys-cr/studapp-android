# Keep line numbers for crash reporting
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ── Java management classes not available on Android (Ktor debug detector) ──
-dontwarn java.lang.management.ManagementFactory
-dontwarn java.lang.management.RuntimeMXBean

# ── Error-prone annotations (transitive from tink) ──────────────────────────
# These are compile-time only; safe to suppress at runtime.
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**

# ── Room ─────────────────────────────────────────────────────────────────────
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao class * { *; }

# Ktor, kotlinx.coroutines and kotlinx.serialization ship their own R8 rules
# (the serialization rules cover our @Serializable classes). AppAuth and Koin
# need none: neither instantiates app or library classes reflectively.

# ── Logging ──────────────────────────────────────────────────────────────────
# Verbose and debug logs never reach a release build.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}

# ── Tesseract4Android ────────────────────────────────────────────────────────
# The native library calls back into this class; its members must keep their
# names. The AAR brings no rules of its own.
-keep class com.googlecode.tesseract.android.** { *; }
-keep class com.googlecode.leptonica.android.** { *; }

# ── JLaTeXMath ───────────────────────────────────────────────────────────────
# Looks up its commands, symbols and predefined formulas by reflection. The AAR
# brings no rules of its own.
-keep class org.scilab.forge.jlatexmath.** { *; }
-keep class ru.noties.jlatexmath.** { *; }
