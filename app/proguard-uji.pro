# Khusus build debug + APK uji instrumentasi (JANGAN dipakai di release:
# keep-semua mematikan optimasi R8).
-keep class com.animekit.app.UjiPutarTest { *; }

# APK uji diminify terpisah dan merujuk nama kelas aplikasi apa adanya.
-keepnames class com.animekit.app.** { *; }
-keepnames class kotlin.** { *; }
-keepnames class kotlinx.** { *; }
-keepnames class androidx.** { *; }

# Metode yang hanya dipanggil uji instrumentasi jangan dibuang R8.
-keep class com.animekit.app.** { *; }
-keep class kotlinx.coroutines.** { *; }

# APK uji merujuk metode stdlib Kotlin yang tidak dipakai aplikasi
# (NoSuchMethodError terbukti logcat 1.0.13): seluruh stdlib dipertahankan.
-keep class kotlin.** { *; }
