package com.animekit.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.animekit.app.R
import com.animekit.app.data.MasukEmail
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Masuk/Daftar lewat email di latar hitam polos. */
@Composable
internal fun LayarMasukEmail(onKembali: () -> Unit, onBerhasil: () -> Unit) {
    val ctx = LocalContext.current
    val lingkup = rememberCoroutineScope()
    var daftar by rememberSaveable { mutableStateOf(false) }
    var email by rememberSaveable { mutableStateOf("") }
    var nama by rememberSaveable { mutableStateOf("") }
    var sandi by remember { mutableStateOf("") }
    var terlihat by remember { mutableStateOf(false) }
    var sibuk by remember { mutableStateOf(false) }
    var selesaiDaftar by rememberSaveable { mutableStateOf(false) }
    var pesan by remember { mutableStateOf<Int?>(null) }
    fun selesai() {
        tahanMasuk = false
        onBerhasil()
    }
    // Sesudah akun dibuat, kembali sama dengan Lanjut.
    BackHandler {
        when {
            selesaiDaftar -> selesai()
            !sibuk -> onKembali()
        }
    }

    fun jalankan(aturUlang: Boolean = false) {
        if (sibuk) return
        val alamat = email.trim()
        pesan = when {
            !android.util.Patterns.EMAIL_ADDRESS.matcher(alamat).matches() ->
                R.string.email_tidak_valid
            !aturUlang && sandi.isEmpty() -> R.string.sandi_kosong
            !aturUlang && daftar && nama.isBlank() -> R.string.isian_nama
            !aturUlang && daftar && sandi.length < 6 -> R.string.sandi_pendek
            else -> null
        }
        if (pesan != null) return
        sibuk = true
        lingkup.launch {
            try {
                if (aturUlang) {
                    MasukEmail.aturUlang(ctx, alamat)
                    pesan = R.string.tautan_terkirim
                } else if (daftar) {
                    tahanMasuk = true
                    try {
                        MasukEmail.daftar(ctx, alamat, sandi, nama)
                        selesaiDaftar = true
                    } catch (e: Exception) {
                        tahanMasuk = false
                        throw e
                    }
                } else {
                    MasukEmail.masuk(ctx, alamat, sandi)
                    onBerhasil()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                pesan = MasukEmail.pesanGalat(e)
            } finally {
                sibuk = false
            }
        }
    }

    Column(Modifier.fillMaxSize().background(Hitam).statusBarsPadding()) {
      // Kepala sama dengan halaman lain; formulir di tengah sisa layar.
      KepalaHalaman(stringResource(if (daftar) R.string.buat_akun else R.string.masuk))
      Box(Modifier.weight(1f).fillMaxWidth()) {
        // Di tengah layar; bisa digulir saat keyboard terbuka.
        Column(Modifier.align(Alignment.Center).fillMaxWidth()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            if (daftar) {
                Isian(nama, { nama = it; pesan = null },
                    stringResource(R.string.isian_nama),
                    Icons.Outlined.Person,
                    KeyboardOptions(imeAction = ImeAction.Next),
                    jenisIsi = ContentType.PersonFullName)
                Spacer(Modifier.height(12.dp))
            }
            Isian(email, { email = it; pesan = null },
                stringResource(R.string.isian_email), Icons.Outlined.Email,
                KeyboardOptions(keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next),
                jenisIsi = ContentType.EmailAddress)
            Spacer(Modifier.height(12.dp))
            Isian(sandi, { sandi = it; pesan = null },
                stringResource(R.string.isian_sandi), Icons.Outlined.Lock,
                KeyboardOptions(keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done),
                selesai = { jalankan() },
                jenisIsi = if (daftar) ContentType.NewPassword
                    else ContentType.Password,
                ubahan = if (terlihat) VisualTransformation.None
                    else PasswordVisualTransformation()) {
                Box(Modifier.size(44.dp).clip(CircleShape)
                    .clickable { terlihat = !terlihat }, Alignment.Center) {
                    Icon(if (terlihat) Icons.Outlined.VisibilityOff
                        else Icons.Outlined.Visibility,
                        stringResource(R.string.lihat_sandi),
                        tint = TintaLembut, modifier = Modifier.size(20.dp))
                }
            }
            if (!daftar) Text(stringResource(R.string.lupa_sandi),
                color = TintaLembut, fontSize = 12.sp,
                modifier = Modifier.align(Alignment.End)
                    .clickable(enabled = !sibuk) { jalankan(aturUlang = true) }
                    .padding(8.dp))
            pesan?.let {
                Text(stringResource(it), color = Putih, fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp))
            }
            Spacer(Modifier.height(16.dp))
            if (selesaiDaftar) {
                Text(stringResource(R.string.verifikasi_terkirim),
                    color = Putih, fontSize = 13.sp,
                    textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                TombolMasuk(stringResource(R.string.lanjut),
                    Kuning, Hitam, { selesai() })
            } else TombolMasuk(stringResource(when {
                daftar -> R.string.daftar_akun
                else -> R.string.masuk
            }), Kuning, Hitam, { jalankan() }, sibuk = sibuk)
            Spacer(Modifier.height(12.dp))
            // Pertanyaan abu-abu, kata aksi sesudah tanda tanya putih tebal.
            val ajakan = stringResource(
                if (daftar) R.string.sudah_punya_akun
                else R.string.belum_punya_akun)
            val batas = ajakan.indexOfLast { it in "?？؟" } + 1
            Text(androidx.compose.ui.text.buildAnnotatedString {
                append(ajakan)
                addStyle(androidx.compose.ui.text.SpanStyle(color = Putih,
                    fontWeight = FontWeight.Bold), batas, ajakan.length)
            },
                color = TintaLembut, fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.clickable(enabled = !sibuk && !selesaiDaftar) {
                    daftar = !daftar; pesan = null }.padding(8.dp))
        }
      }
    }
}

@Composable
private fun Isian(
    nilai: String, onUbah: (String) -> Unit, petunjuk: String,
    ikon: ImageVector, papanKetik: KeyboardOptions,
    selesai: (() -> Unit)? = null,
    jenisIsi: ContentType? = null,
    ubahan: VisualTransformation = VisualTransformation.None,
    akhiran: @Composable () -> Unit = {},
) {
    Row(Modifier.fillMaxWidth().height(44.dp).clip(CircleShape)
        .background(Color(0xFF2E2E2E)).padding(start = 20.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(ikon, null, tint = TintaLembut, modifier = Modifier.size(20.dp))
        BasicTextField(nilai, onUbah,
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp)
                .then(if (jenisIsi != null) Modifier.semantics {
                    contentType = jenisIsi } else Modifier),
            singleLine = true, textStyle = TextStyle(Putih, 14.sp),
            cursorBrush = SolidColor(Putih), keyboardOptions = papanKetik,
            keyboardActions = if (selesai == null) KeyboardActions.Default
                else KeyboardActions(onDone = { selesai() }),
            visualTransformation = ubahan,
            decorationBox = { isi ->
                Box {
                    if (nilai.isEmpty()) Text(petunjuk, color = TintaLembut,
                        fontSize = 14.sp)
                    isi()
                }
            })
        akhiran()
    }
}
