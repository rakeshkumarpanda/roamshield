# libphonenumber, its geocoder and carrier data load metadata files by class-relative paths.
-keep class com.google.i18n.phonenumbers.** { *; }
-dontwarn com.google.i18n.phonenumbers.**

# Engine models are serialized to JSON for backups and the spam list.
-keep class com.roamshield.engine.** { *; }

# Entry points declared in the manifest are kept by AGP. WorkManager workers are created by reflection.
-keep class * extends androidx.work.ListenableWorker { <init>(android.content.Context, androidx.work.WorkerParameters); }
