# Animekit — aturan R8 untuk build RELEASE (ramping, supaya R8 benar-benar
# mengoptimalkan). Aturan khusus uji instrumentasi ada di proguard-uji.pro.

# JEBAKAN TERBUKTI: R8 membuang kelas HLS Media3 yang dimuat lewat
# reflection (DefaultMediaSourceFactory) -> aplikasi keluar saat putar.
# Seluruh Media3 dipertahankan.
-keep class androidx.media3.** { *; }
-keep interface androidx.media3.** { *; }
-dontwarn androidx.media3.**

-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# WorkManager membuat Worker lewat reflection dari nama kelas tersimpan.
# Nama kelas Worker tersimpan di basis data WorkManager dari APK lama;
# jangan diobfuscate, kalau tidak jadwal cek episode lama gagal jalan.
-keep class com.animekit.app.CekEpisode { *; }
-keep class * extends androidx.work.ListenableWorker { <init>(android.content.Context, androidx.work.WorkerParameters); }

# OkHttp/Coil/coroutines membawa consumer rules sendiri; jaga tanda
# tangan generik yang dibaca reflection.
-keepattributes Signature, InnerClasses, EnclosingMethod
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn org.checkerframework.**
