# Internal test builds: optimised like release, but keep names so crash reports from testers are readable.
-dontobfuscate
# Filament calls back into its Java classes from native code; its own rules cover this, kept here as a safety net.
-keep class com.google.android.filament.** { *; }
