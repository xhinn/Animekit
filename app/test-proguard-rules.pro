# Aturan hanya APK uji instrumentasi: uji merujuk nama kelas
# aplikasi/stdlib apa adanya dan memanggil metode yang tidak
# dipakai aplikasi. Blanket keep ini TIDAK berlaku release;
# di release ia menahan penyusutan seluruh aplikasi+stdlib.
-keep class com.animekit.app.UjiPutarTest { *; }
-keepnames class com.animekit.app.** { *; }
-keepnames class kotlin.** { *; }
-keepnames class kotlinx.** { *; }
-keepnames class androidx.** { *; }
-keep class com.animekit.app.** { *; }
-keep class kotlinx.coroutines.** { *; }
-keep class kotlin.** { *; }
