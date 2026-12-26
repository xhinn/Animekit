# Animekit — R8 perkecil APK, aturan keep jalur reflection.
# JEBAKAN TERBUKTI: R8 membuang kelas HLS Media3 yang dimuat lewat
# reflection (DefaultMediaSourceFactory) -> aplikasi keluar saat putar.
# Seluruh Media3 dipertahankan; yang menyusut adalah ikon Material
# extended + Compose + pustaka lain yang tak terpakai.
-keep class androidx.media3.** { *; }
-keep interface androidx.media3.** { *; }
-dontwarn androidx.media3.**

# WorkManager membuat Worker lewat reflection dari nama kelas
# tersimpan di DB; nama + konstruktor wajib stabil antar-update.
# (Aturan lama menunjuk kelas yang tidak ada; Worker nyata
# adalah com.animekit.app.CekEpisode.)
-keep class com.animekit.app.CekEpisode { *; }
-keep class * extends androidx.work.ListenableWorker { <init>(android.content.Context, androidx.work.WorkerParameters); }

# Nama exception credentials dicocokkan lewat endsWith nama kelas;
# enum status unduhan disimpan sebagai name/valueOf.
-keepnames class androidx.credentials.exceptions.** { *; }
-keepclassmembers enum com.animekit.app.data.StatusUnduhan { *; }

# OkHttp/Coil/coroutines membawa consumer rules sendiri; jaga tanda
# tangan generik yang dibaca reflection.
-keepattributes Signature, InnerClasses, EnclosingMethod
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn org.checkerframework.**

# JEBAKAN TERBUKTI 2026-12-23: crash delegate state null di pemutar
# sesudah pemutar membesar. Kelas aplikasi tidak lagi -keep di
# release, tetapi optimasi badan metode tetap dimatikan;
# penyusutan + pengaburan nama tetap jalan.
-dontoptimize
