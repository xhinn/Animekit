package com.mkvplay.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.mkvplay.app.tg.GalatTelegram
import com.mkvplay.app.tg.KeadaanMasuk
import com.mkvplay.app.tg.KlienTelegram
import kotlinx.coroutines.launch

/**
 * Layar masuk — satu-satunya tempat kata "Telegram" tampil di aplikasi.
 * Penonton masuk dengan akun Telegram-nya sendiri: nomor HP, kode yang
 * dikirim Telegram, dan kata sandi verifikasi dua langkah bila ada.
 * Sesudah masuk, tidak ada lagi tampilan Telegram di mana pun.
 */
@Composable
fun LayarMasuk(
    klien: KlienTelegram,
    keadaan: KeadaanMasuk,
) {
    val scope = rememberCoroutineScope()
    var nomor by remember { mutableStateOf("+62") }
    var kode by remember { mutableStateOf("") }
    var kataSandi by remember { mutableStateOf("") }
    var sibuk by remember { mutableStateOf(false) }
    var galat by remember { mutableStateOf<String?>(null) }

    fun jalankan(aksi: suspend () -> Unit) {
        if (sibuk) return
        sibuk = true
        galat = null
        scope.launch {
            try {
                aksi()
            } catch (e: GalatTelegram) {
                galat = e.pesanRamah()
            } catch (e: Exception) {
                galat = "Gagal: ${e.message}"
            } finally {
                sibuk = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Animekit",
            style = MaterialTheme.typography.headlineLarge,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Masuk dengan akun Telegram kamu untuk mulai menonton. " +
                "Cukup satu kali, sesudah itu langsung bisa menonton.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(24.dp))

        when (keadaan) {
            is KeadaanMasuk.Memuat -> {
                CircularProgressIndicator()
                Spacer(Modifier.height(12.dp))
                Text("Menyiapkan…")
            }

            is KeadaanMasuk.MintaNomor -> {
                OutlinedTextField(
                    value = nomor,
                    onValueChange = { nomor = it },
                    label = { Text("Nomor HP (dengan kode negara)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { jalankan { klien.kirimNomor(nomor.trim()) } },
                    enabled = !sibuk && nomor.trim().length >= 8,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (sibuk) "Mengirim…" else "Kirim kode masuk")
                }
            }

            is KeadaanMasuk.MintaKode -> {
                Text(
                    text = "Kode masuk sudah dikirim ke aplikasi Telegram kamu. " +
                        "Masukkan kodenya di sini.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = kode,
                    onValueChange = { kode = it.filter { c -> c.isDigit() } },
                    label = { Text("Kode masuk") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { jalankan { klien.kirimKode(kode.trim()) } },
                    enabled = !sibuk && kode.trim().length >= 4,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (sibuk) "Memeriksa…" else "Masuk")
                }
                Spacer(Modifier.height(8.dp))
                TextButton(
                    onClick = { jalankan { klien.kirimUlangKode() } },
                    enabled = !sibuk,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (sibuk) "Mengirim…" else "Kode tidak sampai? Kirim ulang kode")
                }
            }

            is KeadaanMasuk.MintaKataSandi -> {
                Text(
                    text = "Akun kamu memakai verifikasi dua langkah. " +
                        "Masukkan kata sandinya.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (keadaan.petunjuk.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Petunjuk: ${keadaan.petunjuk}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = kataSandi,
                    onValueChange = { kataSandi = it },
                    label = { Text("Kata sandi") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { jalankan { klien.kirimKataSandi(kataSandi) } },
                    enabled = !sibuk && kataSandi.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (sibuk) "Memeriksa…" else "Masuk")
                }
            }

            is KeadaanMasuk.Gagal -> {
                Text(
                    text = keadaan.pesan,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            is KeadaanMasuk.Siap -> {
                CircularProgressIndicator()
                Spacer(Modifier.height(12.dp))
                Text("Menyiapkan daftar tontonan…")
            }
        }

        if (galat != null) {
            Spacer(Modifier.height(16.dp))
            Text(
                text = galat!!,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
