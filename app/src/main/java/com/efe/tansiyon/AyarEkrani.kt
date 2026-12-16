package com.efe.tansiyon

import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private enum class AyarSayfasi { ANA, GORUNUM, HATIRLATMA, DRIVE, GUNCELLEME, SURUMLER, HAKKINDA }

fun surumAdi(c: Context): String =
    try { c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: "?" } catch (e: Exception) { "?" }

@Composable
fun AyarEkrani(tema: TemaSecimi, onVeriDegisti: () -> Unit) {
    var sayfa by rememberSaveable { mutableStateOf(AyarSayfasi.ANA) }
    BackHandler(enabled = sayfa != AyarSayfasi.ANA) { sayfa = AyarSayfasi.ANA }

    if (sayfa == AyarSayfasi.ANA) {
        AnaAyarlar(tema) { sayfa = it }
        return
    }
    val baslik = when (sayfa) {
        AyarSayfasi.GORUNUM -> "Görünüm"
        AyarSayfasi.HATIRLATMA -> "Hatırlatmalar ve izinler"
        AyarSayfasi.DRIVE -> "Google Drive"
        AyarSayfasi.GUNCELLEME -> "Güncellemeler"
        AyarSayfasi.SURUMLER -> "Sürüm notları"
        else -> "Hakkında"
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { sayfa = AyarSayfasi.ANA }) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Geri")
            }
            Text(baslik, style = MaterialTheme.typography.titleLarge)
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (sayfa) {
                AyarSayfasi.GORUNUM -> GorunumAyarlari(tema)
                AyarSayfasi.HATIRLATMA -> HatirlatmaAyarlari()
                AyarSayfasi.DRIVE -> DriveAyarlari(onVeriDegisti)
                AyarSayfasi.GUNCELLEME -> GuncellemeAyarlari()
                AyarSayfasi.SURUMLER -> SurumNotlari()
                else -> Hakkinda()
            }
        }
    }
}

@Composable
private fun AnaAyarlar(tema: TemaSecimi, onAc: (AyarSayfasi) -> Unit) {
    val ctx = LocalContext.current
    val modAdi = listOf("Sistem", "Gündüz", "Gece")[tema.mod]
    val renkAdi = RENK_TEMALARI.getOrNull(tema.renk)?.ad ?: "Duvar kâğıdı"
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AyarSatiri(Icons.Filled.Star, "Görünüm", "$modAdi · $renkAdi tema") { onAc(AyarSayfasi.GORUNUM) }
        AyarSatiri(Icons.Filled.Notifications, "Hatırlatmalar ve izinler", "Tansiyon hatırlatmaları, bildirim izinleri") {
            onAc(AyarSayfasi.HATIRLATMA)
        }
        AyarSatiri(
            Icons.Filled.AccountCircle, "Google Drive",
            if (DriveYedek.bagli(ctx)) "Bağlı · ${DriveYedek.klasorYolu(ctx)}" else "Bağlı değil · yedekleme ve geri yükleme"
        ) { onAc(AyarSayfasi.DRIVE) }
        AyarSatiri(Icons.Filled.Refresh, "Güncellemeler", "Sürüm ${surumAdi(ctx)} · yeni sürümü denetle ve kur") {
            onAc(AyarSayfasi.GUNCELLEME)
        }
        AyarSatiri(Icons.Filled.Info, "Sürüm notları", "Sürüm ${surumAdi(ctx)} · yenilikler") { onAc(AyarSayfasi.SURUMLER) }
        AyarSatiri(Icons.Filled.Warning, "Hakkında", "Sağlık Takip nedir, nasıl kullanılır") { onAc(AyarSayfasi.HAKKINDA) }
    }
}

@Composable
private fun AyarSatiri(ikon: ImageVector, baslik: String, alt: String, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(ikon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(baslik, style = MaterialTheme.typography.titleMedium)
                Text(alt, style = MaterialTheme.typography.bodySmall)
            }
            Icon(Icons.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

// ---------- Görünüm ----------

@Composable
private fun GorunumAyarlari(tema: TemaSecimi) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Text("Gece / gündüz", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp, 8.dp))
            listOf(
                TemaAyar.SISTEM to "Telefonun ayarını kullan",
                TemaAyar.GUNDUZ to "Gündüz (açık)",
                TemaAyar.GECE to "Gece (koyu)"
            ).forEach { (deger, ad) ->
                Row(
                    Modifier.fillMaxWidth().clickable { tema.onMod(deger) }.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = tema.mod == deger, onClick = { tema.onMod(deger) })
                    Text(ad)
                }
            }
        }
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("Renk teması", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            val secenekler = RENK_TEMALARI.mapIndexed { i, r -> Triple(i, r.ad, r.acik) } +
                if (Build.VERSION.SDK_INT >= 31) listOf(Triple(DUVAR_KAGIDI_RENGI, "Duvar kâğıdı", Color.Unspecified)) else emptyList()
            secenekler.chunked(4).forEach { satir ->
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                    satir.forEach { (i, ad, renk) ->
                        Column(
                            Modifier.weight(1f).clickable { tema.onRenk(i) },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            val secili = tema.renk == i
                            Box(
                                Modifier.size(44.dp)
                                    .background(
                                        if (renk == Color.Unspecified) MaterialTheme.colorScheme.primaryContainer else renk,
                                        CircleShape
                                    )
                                    .then(
                                        if (secili) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                        else Modifier
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (secili) Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White)
                            }
                            Text(ad, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    repeat(4 - satir.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (Build.VERSION.SDK_INT >= 31) {
                Text(
                    "\"Duvar kâğıdı\" seçilince renkler telefonunun arka planından alınır.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

// ---------- Hatırlatmalar ----------

@Composable
fun HatirlatmaSatiri(slot: Int, ad: String) {
    val ctx = LocalContext.current
    var ayar by remember { mutableStateOf(Hatirlatici.oku(ctx, slot)) }
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(ad, style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = {
                    TimePickerDialog(ctx, { _, h, m ->
                        ayar = ayar.copy(saat = h, dakika = m)
                        Hatirlatici.kaydet(ctx, slot, ayar)
                    }, ayar.saat, ayar.dakika, true).show()
                }) {
                    Text(
                        String.format(TR, "%02d:%02d", ayar.saat, ayar.dakika),
                        style = MaterialTheme.typography.headlineMedium
                    )
                }
            }
            Switch(checked = ayar.aktif, onCheckedChange = {
                ayar = ayar.copy(aktif = it)
                Hatirlatici.kaydet(ctx, slot, ayar)
            })
        }
    }
}

@Composable
private fun HatirlatmaAyarlari() {
    val ctx = LocalContext.current
    Text("Tansiyon ölçüm hatırlatmaları", style = MaterialTheme.typography.titleMedium)
    HatirlatmaSatiri(0, "Sabah hatırlatması")
    HatirlatmaSatiri(1, "Akşam hatırlatması")
    Text(
        "İlaç bildirimleri, İlaçlarım sekmesinde girdiğin saatlere göre otomatik kurulur.",
        style = MaterialTheme.typography.bodyMedium
    )
    HorizontalDivider()
    Text("İzinler", style = MaterialTheme.typography.titleMedium)
    if (Build.VERSION.SDK_INT >= 31 && !Hatirlatici.tamZamanliIzinVar(ctx)) {
        Text(
            "Bildirimlerin tam saatinde gelmesi için \"Alarmlar ve hatırlatıcılar\" iznini aç.",
            color = KIRMIZI
        )
        Button(onClick = {
            ctx.startActivity(
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + ctx.packageName))
            )
        }) { Text("Tam saat iznini aç") }
    }
    OutlinedButton(onClick = {
        ctx.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
        )
    }) { Text("Bildirim ayarlarını aç") }
    Text(
        "Bazı telefonlar (Xiaomi, Samsung, Huawei, Oppo) pil tasarrufu için bildirimleri geciktirebilir. " +
            "Aşağıdan Sağlık Takip'i bul ve \"Kısıtlama yok / Optimize etme\" olarak ayarla.",
        style = MaterialTheme.typography.bodySmall
    )
    OutlinedButton(onClick = {
        try {
            ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        } catch (e: Exception) {
            ctx.startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }) { Text("Pil optimizasyonu ayarları") }
}

// ---------- Sürüm notları ----------

private data class SurumNotu(val surum: String, val tarih: String, val baslik: String, val maddeler: List<String>)

private val SURUM_NOTLARI = listOf(
    SurumNotu(
        "2.3", "Aralık 2026", "Geçmiş günleri düzeltme",
        listOf(
            "Bugün ekranının üstündeki oklarla ya da tarihe dokunarak önceki günlere gidebiliyorsun. Aldığın ama işaretlemeyi unuttuğun ilaçları orada \"alındı\" yapabiliyorsun.",
            "Haftalık özetteki günlere dokununca o gün açılıyor; kırmızı günleri doğrudan düzeltebiliyorsun.",
            "Geçmiş bir günde \"Hepsini aldım olarak düzelt\" butonu o günün tüm eksiklerini bir kerede kapatıyor.",
            "Düzelttiğin günler haftalık \"kaçırdın\" sayısından hemen düşüyor ve Drive yedeğine de yansıyor."
        )
    ),
    SurumNotu(
        "2.2", "Aralık 2026", "Haftalık ilaçlar",
        listOf(
            "İlaç eklerken sıklık seçebiliyorsun: \"Her gün\" ya da \"Haftanın belirli günleri\". Haftada 1 içilen ilaç için tek gün seçmen yeterli (örn. her Pazar).",
            "Günde kaç defa içileceği eklediğin saat sayısıyla belirleniyor; listede \"Her gün · Günde 2 defa\" ya da \"Haftada 1 · Pazar\" diye görünüyor.",
            "Haftalık ilaçlar sadece kendi günlerinde bildirim gönderiyor, Bugün ekranında ve haftalık özette yalnızca o gün sayılıyor."
        )
    ),
    SurumNotu(
        "2.1", "Aralık 2026", "Google Drive yedekleme",
        listOf(
            "Google hesabını bağlayıp Drive'ında yedeğin duracağı klasörü kendin seçiyorsun; istersen oradan yeni klasör de açabiliyorsun.",
            "İlaç, doz, tansiyon ölçümü ekleyip sildiğinde veriler birkaç saniye içinde otomatik olarak Drive'a yedekleniyor. İnternet yoksa bağlantı gelince yedekleniyor.",
            "Uygulamayı silsen ya da telefon değiştirsen bile aynı hesap ve klasörle her şeyi geri yükleyebiliyorsun.",
            "Uygulama içinden güncelleme: yeni sürüm çıkınca uygulama açılırken haber veriyor; \"Güncelle\"ye dokunman yeterli, bir yerlere girip indirmen gerekmiyor (Ayarlar > Güncellemeler).",
            "Uygulama artık her güncellemede aynı imzayla geliyor; yeni sürümler eskisinin üstüne, verilerin silinmeden kuruluyor."
        )
    ),
    SurumNotu(
        "2.0", "Aralık 2026", "Tansiyon Takip artık Sağlık Takip",
        listOf(
            "İlaç modülü: ilacını, kaç tane alacağını ve saatlerini kendin ekliyorsun. Saati gelince bildirim geliyor.",
            "Aynı saatteki ilaçlar tek bildirimde toplanıyor; böylece telefonun art arda çalmıyor.",
            "Bildirimdeki \"Aldım\" ile tek dokunuşta işaretliyor, \"10 dk ertele\" ile biraz sonra yeniden hatırlatma alıyorsun.",
            "Bugün sekmesi: bugün hangi ilaçları aldığını, hangilerinin beklediğini ve eksikleri tek ekranda görüyorsun.",
            "Haftalık not: son 7 günde kaç gün ilaç kaçırdığını ve önceki haftaya göre durumunu gösteriyor.",
            "Tansiyon özeti: 1 gün, 1 hafta, 1 ay, 1 yıl ve tüm zamanların ortalaması.",
            "Değişimler: düne, geçen haftaya ve geçen aya göre tansiyonunun ne kadar düştüğünü ya da yükseldiğini söylüyor.",
            "Grafik artık seçtiğin döneme göre çiziliyor ve nabzı da gösteriyor.",
            "Ölçüm eklerken tarih ve saati seçebiliyorsun; unuttuğun bir ölçümü sonradan girebilirsin.",
            "Gece / gündüz modu ve 6 renk teması (Android 12+ telefonlarda duvar kâğıdı renkleri).",
            "Telefon yeniden başlasa da ilaç ve tansiyon hatırlatmaları kendiliğinden yeniden kuruluyor."
        )
    ),
    SurumNotu(
        "1.0", "İlk sürüm", "Tansiyon Takip",
        listOf(
            "Büyük/küçük tansiyon, nabız ve not ile ölçüm kaydı.",
            "Her ölçümün renkli kategorisi (Normal, Yükselmiş, Evre 1, Evre 2...).",
            "Sabah ve akşam ölçüm hatırlatması.",
            "Son 30 ölçümün grafiği ve ölçümleri doktorla paylaşma."
        )
    )
)

@Composable
private fun SurumNotlari() {
    Text(
        "Her güncellemede neyin değiştiğini ve sana ne kazandırdığını burada bulabilirsin.",
        style = MaterialTheme.typography.bodyMedium
    )
    SURUM_NOTLARI.forEach { n ->
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Sürüm ${n.surum}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(n.tarih, style = MaterialTheme.typography.bodySmall)
                }
                Text(n.baslik, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                n.maddeler.forEach { Text("• $it") }
            }
        }
    }
}

// ---------- Hakkında ----------

@Composable
private fun Hakkinda() {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(72.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text("♥", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.displaySmall)
        }
        Spacer(Modifier.height(8.dp))
        Text("Sağlık Takip", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Sürüm ${surumAdi(ctx)}", style = MaterialTheme.typography.bodyMedium)
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Sağlığın, küçük ama düzenli adımlarla korunur. Sağlık Takip de tam bunun için var: " +
                    "ilacını zamanında almanı hatırlatan, tansiyonunu gün gün kaydeden ve gidişatı sade bir dille anlatan " +
                    "bir cep defteri."
            )
            Text(
                "Aynı saatteki ilaçlarını tek bildirimde toplar, aldıklarını ve eksiklerini her gün önüne koyar. " +
                    "Tansiyon ölçümlerinin ortalamasını çıkarır, düne ve geçen haftaya göre ne değiştiğini söyler. " +
                    "Doktoruna gittiğinde ölçümlerini tek dokunuşla paylaşabilirsin."
            )
            Text(
                "Verilerin sende kalır: telefonunda saklanır, istersen yalnızca kendi Google Drive'ına yedeklenir. " +
                    "Reklam yok, takip yok."
            )
        }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Önemli not", fontWeight = FontWeight.SemiBold, color = TURUNCU)
            Text(
                "Sağlık Takip bir hatırlatma ve kayıt aracıdır; tıbbi tavsiye vermez, teşhis koymaz. " +
                    "İlaç dozlarını ve tedavini her zaman doktorunla birlikte belirle. Tansiyonun çok yüksek ya da " +
                    "çok düşükse veya kendini iyi hissetmiyorsan doktoruna başvur; acil durumda 112'yi ara."
            )
        }
    }
    Text(
        "Efe tarafından, ailesi ve sevdikleri için geliştirildi. 💙",
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
    )
}
