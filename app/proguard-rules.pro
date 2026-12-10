# Aturan R8/ProGuard MkvPlay TG — dipakai buildType release (APK uji kecil).

# --- libmpv (JNI) -----------------------------------------------------------
-keep class dev.jdtech.mpv.** { *; }
-keepclassmembers class dev.jdtech.mpv.** {
    native <methods>;
}

# --- TDLib (JNI) ------------------------------------------------------------
# Client/TdApi dipanggil dari kode asli (libtdjni.so) lewat JNI dan
# TdApi.* dibuat/dibaca lewat refleksi nama kelas di sisi asli. Seluruh
# paket wajib utuh: nama kelas, bidang, konstruktor, metode native.
-keep class org.drinkless.tdlib.** { *; }
-keepclassmembers class org.drinkless.tdlib.** {
    native <methods>;
}

-keepattributes *Annotation*, InnerClasses, EnclosingMethod
