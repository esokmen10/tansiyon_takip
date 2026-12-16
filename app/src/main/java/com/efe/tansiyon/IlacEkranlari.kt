package com.efe.tansiyon

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Date

val GUN_KISA = listOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz")
val GUN_UZUN = listOf("Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi", "Pazar")

fun siklikMetni(ilac: Ilac): String {
    val gunde = if (ilac.saatler.size == 1) "Günde 1 defa" else "Günde ${ilac.saatler.size} defa"
    if (ilac.herGun) return "Her gün · $gunde"
    val g = ilac.gunler.sorted()
    return if (g.size == 1) "Haftada 1 · ${GUN_UZUN[g[0] - 1]}"
    else "Haftada ${g.size} · " + g.joinToString(", ") { GUN_KISA[it - 1] }
}

private fun durumMetni(d: Doz, durum: DozDurum): Pair<String, Color> = when (durum) {
    DozDurum.ALINDI -> "Alındı " + SimpleDateFormat("HH:mm", TR).format(Date(d.alinmaZamani!!)) to YESIL
    DozDurum.BEKLIYOR -> "Bekliyor" to GRI
    DozDurum.ZAMANI_GELDI -> "Zamanı geldi" to TURUNCU
    DozDurum.KACIRILDI -> "Alınmadı" to KIRMIZI
}

// ---------- Bugün ----------

@Composable
private fun GunSecici(gun: LocalDate, bugun: LocalDate, onGun: (LocalDate) -> Unit) {
    val ctx = LocalContext.current
    val fark = java.time.temporal.ChronoUnit.DAYS.between(gun, bugun)
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onGun(gun.minusDays(1)) }) {
                Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = "Önceki gün")
            }
            Column(
                Modifier.weight(1f).clickable {
                    DatePickerDialog(ctx, { _, y, m, d -> onGun(LocalDate.of(y, m + 1, d)) },
                        gun.year, gun.monthValue - 1, gun.dayOfMonth).apply {
                        datePicker.maxDate = System.currentTimeMillis()
                    }.show()
                }.padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    when (fark) { 0L -> "Bugün"; 1L -> "Dün"; else -> "$fark gün önce" },
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold
                )
                Text(
                    gun.format(DateTimeFormatter.ofPattern("d MMMM yyyy EEEE", TR)),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            IconButton(onClick = { onGun(gun.plusDays(1)) }, enabled = gun.isBefore(bugun)) {
                Icon(Icons.Filled.KeyboardArrowRight, contentDescription = "Sonraki gün")
            }
        }
        if (gun != bugun) {
            TextButton(onClick = { onGun(bugun) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Bugüne dön")
            }
        }
    }
}

@Composable
fun BugunEkrani(
    ilaclar: List<Ilac>,
    kayitlar: List<DozKaydi>,
    simdi: LocalDateTime,
    gun: LocalDate,
    onGun: (LocalDate) -> Unit,
    onDegistir: (Doz) -> Unit,
    onSlotAlindi: (Int) -> Unit,
    onIlacEkle: () -> Unit
) {
    val bugun = simdi.toLocalDate()
    val bugunMu = gun == bugun
    // Geçmiş günde tüm saatler geçmiş sayılır
    val bakis = if (bugunMu) simdi else gun.atTime(23, 59)
    val dozlar = IlacPlani.gunDozlari(ilaclar, kayitlar, gun)
    val alinan = dozlar.count { it.alindi }
    val eksikler = dozlar.filter { IlacPlani.durum(it, bakis) == DozDurum.KACIRILDI }
    val sirada = dozlar.filter { !it.alindi && IlacPlani.durum(it, bakis) != DozDurum.KACIRILDI }
        .groupBy { it.dakika }.entries.firstOrNull()
    val gruplar = dozlar.groupBy { it.dakika }.toList()
    val aktifVar = ilaclar.any { it.bitis == null }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { GunSecici(gun, bugun, onGun) }

        if (dozlar.isEmpty()) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        if (bugunMu) "Bugün için ilaç yok" else "Bu gün için ilaç yok",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (aktifVar) "Bu gün içilecek ilaç yok. Haftalık ilaçlar kendi günlerinde görünür."
                        else "İlaçlarını ekle; saati gelince bildirim gelsin, burada da hangilerini aldığını gör.",
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(16.dp))
                    if (!aktifVar) Button(onClick = onIlacEkle) { Text("İlaç ekle") }
                }
            }
            if (bugunMu) item { HaftaNotu(ilaclar, kayitlar, simdi, gun, onGun) }
            return@LazyColumn
        }

        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "$alinan / ${dozlar.size} doz alındı",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { alinan.toFloat() / dozlar.size },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        when {
                            alinan == dozlar.size && bugunMu -> "Bugünkü tüm ilaçlarını aldın. 👏"
                            alinan == dozlar.size -> "Bu günün tüm ilaçları alınmış. ✓"
                            !bugunMu -> "Geçmiş gün: aldığın ilaçları aşağıdan işaretleyerek düzeltebilirsin."
                            sirada != null -> "Sıradaki: ${dkMetin(sirada.key)} – " +
                                sirada.value.joinToString(", ") { it.ilac.ad }
                            else -> "Bugün için bekleyen ilaç kalmadı."
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        if (eksikler.isNotEmpty()) {
            item {
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = KIRMIZI.copy(alpha = 0.12f))
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "Eksikler: ${eksikler.size} doz alınmadı",
                            color = KIRMIZI, fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(4.dp))
                        eksikler.forEach {
                            Text("${dkMetin(it.dakika)} · ${it.ilac.ad} (${it.ilac.adet} adet)")
                        }
                        Text(
                            "Aldıysan aşağıdan tek tek işaretleyebilirsin.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (!bugunMu) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = {
                                eksikler.map { it.dakika }.distinct().forEach(onSlotAlindi)
                            }) { Text("Hepsini aldım olarak düzelt") }
                        }
                    }
                }
            }
        }

        item { HaftaNotu(ilaclar, kayitlar, simdi, gun, onGun) }

        items(gruplar, key = { it.first }) { (dk, liste) ->
            SlotKarti(dk, liste, bakis, onDegistir, onSlotAlindi)
        }
    }
}

@Composable
private fun SlotKarti(
    dk: Int,
    liste: List<Doz>,
    simdi: LocalDateTime,
    onDegistir: (Doz) -> Unit,
    onSlotAlindi: (Int) -> Unit
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    dkMetin(dk),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (liste.size > 1 && liste.any { !it.alindi }) {
                    TextButton(onClick = { onSlotAlindi(dk) }) { Text("Hepsini aldım") }
                }
            }
            liste.forEach { d ->
                val durum = IlacPlani.durum(d, simdi)
                val (metin, renk) = durumMetni(d, durum)
                Row(
                    Modifier.fillMaxWidth().clickable { onDegistir(d) }.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = d.alindi, onCheckedChange = { onDegistir(d) })
                    Column(Modifier.weight(1f)) {
                        Text(d.ilac.ad, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${d.ilac.adet} adet" +
                                if (d.ilac.aciklama.isNotBlank()) " · ${d.ilac.aciklama}" else "",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Text(metin, color = renk, style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(8.dp))
                }
            }
        }
    }
}

// ---------- Haftalık not ----------

@Composable
fun HaftaNotu(
    ilaclar: List<Ilac>,
    kayitlar: List<DozKaydi>,
    simdi: LocalDateTime,
    seciliGun: LocalDate? = null,
    onGunSec: ((LocalDate) -> Unit)? = null
) {
    val hafta = IlacPlani.haftalik(ilaclar, kayitlar, simdi)
    if (hafta.all { it.toplam == 0 }) return
    val kacanGun = hafta.count { it.kacirilan > 0 }
    val kacanDoz = hafta.sumOf { it.kacirilan }

    // Önceki 7 gün (karşılaştırma için): o haftanın son günü tamamen geçmiş sayılır.
    val oncekiSon = simdi.toLocalDate().minusDays(7).atTime(23, 59)
    val onceki = IlacPlani.haftalik(ilaclar, kayitlar, oncekiSon)
    val oncekiVar = onceki.any { it.beklenen > 0 }
    val oncekiDoz = onceki.sumOf { it.kacirilan }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("Bu hafta (son 7 gün)", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                hafta.forEach { g ->
                    val renk = when {
                        g.kacirilan > 0 -> KIRMIZI
                        g.toplam == 0 -> null
                        g.alinan >= g.toplam -> YESIL
                        g.beklenen == 0 && g.alinan == 0 -> null
                        else -> YESIL.copy(alpha = 0.5f)
                    }
                    Column(
                        Modifier
                            .then(if (onGunSec != null) Modifier.clickable { onGunSec(g.tarih) } else Modifier)
                            .then(
                                if (g.tarih == seciliGun)
                                    Modifier.border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small)
                                else Modifier
                            )
                            .padding(3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier.size(28.dp)
                                .then(
                                    if (renk != null) Modifier.background(renk, CircleShape)
                                    else Modifier.border(2.dp, GRI, CircleShape)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                if (g.kacirilan > 0) "${g.kacirilan}" else if (renk == YESIL) "✓" else "",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        Text(
                            g.tarih.dayOfWeek.getDisplayName(TextStyle.SHORT, TR),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                if (kacanGun == 0) "Son 7 günde hiç ilaç kaçırmadın. Böyle devam! 👍"
                else "Son 7 günde $kacanGun gün ilaç kaçırdın (toplam $kacanDoz doz).",
                color = if (kacanGun == 0) YESIL else KIRMIZI,
                fontWeight = FontWeight.SemiBold
            )
            if (oncekiVar) {
                Text(
                    when {
                        kacanDoz < oncekiDoz -> "Önceki haftaya göre daha iyi: $oncekiDoz → $kacanDoz kaçırılan doz."
                        kacanDoz > oncekiDoz -> "Önceki haftaya göre daha fazla kaçırdın: $oncekiDoz → $kacanDoz doz."
                        else -> "Önceki haftayla aynı: $kacanDoz kaçırılan doz."
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (onGunSec != null) {
                Text(
                    "Bir güne dokunarak o günü açabilir, aldığın ama işaretlemediğin ilaçları düzeltebilirsin.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Text(
                "Saatinden ${IlacPlani.TOLERANS_DK} dakika sonra hâlâ alınmamış doz \"kaçırıldı\" sayılır.",
                style = MaterialTheme.typography.bodySmall,
                color = GRI
            )
        }
    }
}

// ---------- İlaçlarım ----------

@Composable
fun IlaclarEkrani(
    ilaclar: List<Ilac>,
    kayitlar: List<DozKaydi>,
    simdi: LocalDateTime,
    onGunSec: (LocalDate) -> Unit,
    onDuzenle: (Ilac) -> Unit,
    onSil: (Ilac) -> Unit
) {
    val aktif = ilaclar.filter { it.bitis == null }
    var silinecek by remember { mutableStateOf<Ilac?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { HaftaNotu(ilaclar, kayitlar, simdi, null, onGunSec) }

        if (aktif.isEmpty()) {
            item {
                Text(
                    "Henüz ilaç eklemedin. Sağ alttaki + ile ilacını, kaç tane alacağını ve saatlerini ekle.",
                    Modifier.padding(top = 24.dp)
                )
            }
        } else {
            item {
                Text(
                    "Aynı saatteki ilaçlar için tek bildirim gelir.",
                    style = MaterialTheme.typography.bodySmall, color = GRI
                )
            }
        }

        items(aktif, key = { it.id }) { ilac ->
            val kacan = IlacPlani.ilacKacirma(ilac, kayitlar, simdi)
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(ilac.ad, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(siklikMetni(ilac), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${ilac.adet} adet · ${ilac.saatler.joinToString(", ") { dkMetin(it) }}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (ilac.aciklama.isNotBlank()) {
                            Text(ilac.aciklama, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(
                            if (kacan == 0) "Son 7 gün: eksiksiz" else "Son 7 gün: $kacan doz kaçırıldı",
                            color = if (kacan == 0) YESIL else KIRMIZI,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    IconButton(onClick = { onDuzenle(ilac) }) {
                        Icon(Icons.Filled.Edit, contentDescription = "Düzenle")
                    }
                    IconButton(onClick = { silinecek = ilac }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Sil")
                    }
                }
            }
        }
    }

    silinecek?.let { ilac ->
        AlertDialog(
            onDismissRequest = { silinecek = null },
            title = { Text("${ilac.ad} silinsin mi?") },
            text = { Text("Bundan sonra bu ilaç için bildirim gelmez. Geçmiş kayıtlar haftalık özette kalır.") },
            confirmButton = { TextButton(onClick = { onSil(ilac); silinecek = null }) { Text("Sil") } },
            dismissButton = { TextButton(onClick = { silinecek = null }) { Text("Vazgeç") } }
        )
    }
}

@Composable
fun IlacDialog(
    ilac: Ilac?,
    onKapat: () -> Unit,
    onKaydet: (String, String, List<Int>, String, Set<Int>) -> Unit
) {
    val ctx = LocalContext.current
    var ad by remember { mutableStateOf(ilac?.ad ?: "") }
    var adet by remember { mutableStateOf(ilac?.adet ?: "1") }
    var aciklama by remember { mutableStateOf(ilac?.aciklama ?: "") }
    val saatler = remember { mutableStateListOf<Int>().apply { addAll(ilac?.saatler ?: emptyList()) } }
    var herGun by remember { mutableStateOf(ilac?.herGun ?: true) }
    val gunler = remember {
        mutableStateListOf<Int>().apply { if (ilac != null && !ilac.herGun) addAll(ilac.gunler) }
    }

    val gecerli = ad.isNotBlank() && adet.isNotBlank() && saatler.isNotEmpty() && (herGun || gunler.isNotEmpty())

    AlertDialog(
        onDismissRequest = onKapat,
        title = { Text(if (ilac == null) "İlaç ekle" else "İlacı düzenle") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = ad, onValueChange = { ad = it.take(40) },
                    label = { Text("İlaç adı") },
                    placeholder = { Text("örn. B12 vitamini") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = adet, onValueChange = { adet = it.take(8) },
                    label = { Text("Her seferde kaç tane") },
                    placeholder = { Text("örn. 1 veya 1/2") },
                    singleLine = true
                )
                Text("Ne sıklıkla?", style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { herGun = true }) {
                    RadioButton(selected = herGun, onClick = { herGun = true })
                    Text("Her gün")
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { herGun = false }) {
                    RadioButton(selected = !herGun, onClick = { herGun = false })
                    Text("Haftanın belirli günleri")
                }
                if (!herGun) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        (1..7).forEach { g ->
                            val secili = g in gunler
                            Box(
                                Modifier.size(36.dp)
                                    .then(
                                        if (secili) Modifier.background(MaterialTheme.colorScheme.primary, CircleShape)
                                        else Modifier.border(1.dp, GRI, CircleShape)
                                    )
                                    .clickable { if (secili) gunler.remove(g) else gunler.add(g) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    GUN_KISA[g - 1],
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (secili) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    Text(
                        when (gunler.size) {
                            0 -> "Hangi gün(ler) içileceğini seç. Haftada 1 için tek gün seç."
                            1 -> "Haftada 1 defa: her ${GUN_UZUN[gunler.first() - 1]}"
                            else -> "Haftada ${gunler.size} gün: " + gunler.sorted().joinToString(", ") { GUN_KISA[it - 1] }
                        },
                        style = MaterialTheme.typography.bodySmall, color = GRI
                    )
                }
                HorizontalDivider()
                Text(
                    if (saatler.isEmpty()) "Saatler" else "Saatler · o gün ${saatler.size} defa",
                    style = MaterialTheme.typography.titleSmall
                )
                if (saatler.isEmpty()) {
                    Text(
                        "En az bir saat ekle. Günde 2 defa içilecekse 2 saat ekle (örn. 09:00 ve 21:00).",
                        style = MaterialTheme.typography.bodySmall, color = GRI
                    )
                }
                saatler.sorted().forEach { dk ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(dkMetin(dk), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        IconButton(onClick = { saatler.remove(dk) }) {
                            Icon(Icons.Filled.Close, contentDescription = "Saati kaldır")
                        }
                    }
                    HorizontalDivider()
                }
                OutlinedButton(onClick = {
                    val son = saatler.maxOrNull()
                    val varsayilan = if (son == null) 9 * 60 else (son + 12 * 60) % (24 * 60)
                    TimePickerDialog(ctx, { _, h, m ->
                        val d = h * 60 + m
                        if (d !in saatler) saatler.add(d)
                    }, varsayilan / 60, varsayilan % 60, true).show()
                }) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Saat ekle")
                }
                OutlinedTextField(
                    value = aciklama, onValueChange = { aciklama = it.take(60) },
                    label = { Text("Not (isteğe bağlı)") },
                    placeholder = { Text("örn. tok karnına") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onKaydet(ad.trim(), adet.trim(), saatler.toList(), aciklama.trim(),
                        if (herGun) emptySet() else gunler.toSet())
                },
                enabled = gecerli
            ) { Text("Kaydet") }
        },
        dismissButton = { TextButton(onClick = onKapat) { Text("Vazgeç") } }
    )
}
