# Project-specific R8 rules (release builds: minify + resource shrinking, section 8).
#
# Most libraries bring their own consumer rules, verified with a release build in section 8:
# - Room (entities, DAOs, generated *_Impl classes), Hilt / Dagger (generated components,
#   @HiltWorker factories), WorkManager (workers created by class name), DataStore, Biometric,
#   Navigation (type-safe routes) and Compose.
# - kotlinx-serialization ships R8 rules that keep the generated serializers of @Serializable
#   classes: navigation routes and the backup format (manifest.json / data.json, D42).
# Only what those rules can't know about is listed here.

# Readable stack traces from the local crash log (no crash reporting, D1). The mapping file
# app/build/outputs/mapping/release/mapping.txt must be kept with each release to decode them.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# SQLCipher (section 6): native code calls back into these classes by name.
-keep class net.zetetic.database.** { *; }

# Enums stored by name (Room converters, DataStore settings, backup JSON): the default
# proguard-android-optimize.txt keeps values()/valueOf(); the stored strings come from the
# constants' original names, which R8 keeps in Enum.name().

# Verbose / debug logging is not needed in release builds.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
