# Keep OSMDroid map internals and tile sources intact under R8
-keep class org.osmdroid.** { *; }
-dontwarn org.osmdroid.**

# Guard against AGP 9 / R8 package-private IllegalAccessError in kotlin.sequences facades
-keep class kotlin.sequences.** { *; }
