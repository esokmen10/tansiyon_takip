package com.efe.tansiyon

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

class GuncellemeDurumu {
    var yeni by mutableStateOf<YeniSurum?>(null)
    var denetleniyor by mutableStateOf(false)
    var ilerleme by mutableStateOf<Float?>(null)
    var mesaj by mutableStateOf<String?>(null)
    var guncelMi by mutableStateOf(false)

    fun denetle(c: Context, kapsam: CoroutineScope) {
        denetleniyor = true
        mesaj = null
        guncelMi = false
        kapsam.launch {
            try {
                yeni = withContext(Dispatchers.IO) { Guncelleme.kontrolEt(c) }
                guncelMi = yeni == null
            } catch (e: Exception) {
                mesaj = "Denetlenemedi: internet bağlantını kontrol et."
            } finally {
                denetleniyor = false
            }
        }
    }

    fun indirVeKur(c: Context, kapsam: CoroutineScope) {
        val s = yeni ?: return
        if (!Guncelleme.kurulumIzniVar(c)) {
            mesaj = "Android, uygulamanın kendini güncellemesi için bir kerelik izin istiyor. " +
                "Açılan ekranda \"Bu kaynaktan izin ver\"i aç, geri dön ve tekrar \"Güncelle\"ye dokun."
            Guncelleme.kurulumIzniEkrani(c)
            return
        }
        mesaj = null
        ilerleme = 0f
        kapsam.launch {
            try {
                val apk = withContext(Dispatchers.IO) { Guncelleme.indir(c, s) { ilerleme = it } }
                ilerleme = null
                mesaj = "Kurulum ekranında \"Güncelle\"ye dokun. Verilerin silinmez."
                Guncelleme.kur(c, apk)
            } catch (e: IOException) {
                ilerleme = null
                mesaj = "İndirilemedi: ${e.message ?: "internet bağlantını kontrol et"}"
            } catch (e: Exception) {
                ilerleme = null
                mesaj = "Güncelleme başlatılamadı: ${e.message}"
            }
        }
    }
}

@Composable
private fun YeniSurumAyrintisi(d: GuncellemeDurumu, s: YeniSurum) {
    Text(s.ad, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    if (s.boyut > 0) {
        Text(String.format(TR, "%.1f MB", s.boyut / 1_048_576f), style = MaterialTheme.typography.bodySmall)
    }
    if (s.notlar.isNotBlank()) {
        Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
            Text(s.notlar, style = MaterialTheme.typography.bodyMedium)
        }
    }
    d.ilerleme?.let {
        Text("İndiriliyor… %${(it * 100).toInt()}")
        LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth())
    }
}

/** Ayarlar > Güncellemeler sayfası. */
@Composable
fun GuncellemeAyarlari() {
    val ctx = LocalContext.current
    val kapsam = rememberCoroutineScope()
    val d = remember { GuncellemeDurumu() }
    LaunchedEffect(Unit) { d.denetle(ctx, kapsam) }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Yüklü sürüm", style = MaterialTheme.typography.bodySmall)
            Text(
                "Sağlık Takip ${surumAdi(ctx)}",
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold
            )
        }
    }

    when {
        d.denetleniyor -> {
            Text("Yeni sürüm denetleniyor…")
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        d.yeni != null -> Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Yeni sürüm var! 🎉", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                YeniSurumAyrintisi(d, d.yeni!!)
                Button(
                    onClick = { d.indirVeKur(ctx, kapsam) },
                    enabled = d.ilerleme == null,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("İndir ve güncelle") }
            }
        }
        d.guncelMi -> Text("En güncel sürümü kullanıyorsun. ✓", color = YESIL, fontWeight = FontWeight.SemiBold)
    }
    d.mesaj?.let { Text(it, color = TURUNCU) }

    OutlinedButton(
        onClick = { d.denetle(ctx, kapsam) },
        enabled = !d.denetleniyor && d.ilerleme == null,
        modifier = Modifier.fillMaxWidth()
    ) { Text("Güncellemeleri denetle") }

    Text(
        "Uygulama açılırken de birkaç saatte bir yeni sürüm olup olmadığına bakar ve varsa sorar. " +
            "Güncelleme verilerini silmez; neler değiştiğini Sürüm notları bölümünde görebilirsin.",
        style = MaterialTheme.typography.bodySmall
    )
}

/** Açılışta otomatik denetim; yeni sürüm varsa sorar. */
@Composable
fun AcilisGuncellemeDenetimi() {
    val ctx = LocalContext.current
    val kapsam = rememberCoroutineScope()
    val d = remember { GuncellemeDurumu() }
    var goster by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!Guncelleme.kontrolZamani(ctx)) return@LaunchedEffect
        try {
            val s = withContext(Dispatchers.IO) { Guncelleme.kontrolEt(ctx) }
            if (s != null && !Guncelleme.ertelendi(ctx, s.kod)) {
                d.yeni = s
                goster = true
            }
        } catch (_: Exception) {
            // internet yoksa sessizce geç
        }
    }

    val s = d.yeni
    if (goster && s != null) {
        AlertDialog(
            onDismissRequest = { if (d.ilerleme == null) goster = false },
            title = { Text("Yeni sürüm hazır") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    YeniSurumAyrintisi(d, s)
                    d.mesaj?.let { Text(it, color = TURUNCU, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                TextButton(onClick = { d.indirVeKur(ctx, kapsam) }, enabled = d.ilerleme == null) {
                    Text("Güncelle")
                }
            },
            dismissButton = {
                TextButton(onClick = { Guncelleme.ertele(ctx, s.kod); goster = false }, enabled = d.ilerleme == null) {
                    Text("Sonra")
                }
            }
        )
    }
}
