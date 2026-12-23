# Animekit — R8 perkecil APK, aturan keep untuk jalur reflection.
# JEBAKAN TERBUKTI: R8 membuang kelas HLS Media3 yang dimuat lewat
# reflection (DefaultMediaSourceFactory) -> aplikasi keluar saat putar.
# Seluruh Media3 dipertahankan; yang menyusut besar adalah ikon
# Material extended + Compose + pustaka lain yang tak terpakai.
-keep class androidx.media3.** { *; }
-keep interface androidx.media3.** { *; }
-dontwarn androidx.media3.**

-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# WorkManager membuat Worker lewat reflection dari nama kelas tersimpan.
-keep class com.animekit.app.notifikasi.PemeriksaKabarWorker { *; }
-keep class * extends androidx.work.ListenableWorker { <init>(android.content.Context, androidx.work.WorkerParameters); }

# OkHttp/Coil/coroutines membawa consumer rules sendiri; jaga tanda
# tangan generik yang dibaca reflection.
-keepattributes Signature, InnerClasses, EnclosingMethod
-dontwarn okhttp3.**
-dontwarn okio.**

# APK instrumentasi ikut diminify; anotasi errorprone hanya compile-time.
-dontwarn com.google.errorprone.annotations.**
-dontwarn org.checkerframework.**
-keep class com.animekit.app.UjiPutarTest { *; }

# APK uji diminify terpisah dan merujuk nama kelas aplikasi apa adanya;
# nama dipertahankan (penyusutan tetap jalan, pengaburan nama dilepas).
-keepnames class com.animekit.app.** { *; }
-keepnames class kotlin.** { *; }
-keepnames class kotlinx.** { *; }
-keepnames class androidx.** { *; }

# Metode yang hanya dipanggil uji instrumentasi jangan dibuang R8.
-keep class com.animekit.app.** { *; }
-keep class kotlinx.coroutines.** { *; }

# APK uji instrumentasi merujuk metode stdlib Kotlin yang tidak dipakai
# aplikasi (mis. SequencesKt.take di kode diagnostik uji): keepnames saja
# tidak mencegah R8 MEMBUANG metodenya -> NoSuchMethodError saat uji panel
# pengaturan (terbukti logcat 1.0.13). Seluruh stdlib dipertahankan.
-keep class kotlin.** { *; }


# JEBAKAN TERBUKTI 2026-12-23: crash delegate state null di pemutar
# (AK-1223-133450 MutableLongState, AK-1223-134605 MutableState,
# loop posisi subtitle 100 ms tepat saat pemutar mulai) sesudah
# pemutar membesar pola Laftel. Kelas aplikasi sudah -keep, jadi
# yang tersisa adalah optimasi badan metode R8. Matikan optimasi;
# penyusutan + pengaburan nama tetap jalan, ukuran APK nyaris sama.
-dontoptimize
