package com.efe.tansiyon

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Calendar
import java.util.Date
import kotlin.math.abs
import kotlin.math.roundToInt

private val NABIZ_RENGI = Color(0xFF00897B)
private const val GUN_MS = 24L * 3600 * 1000

// ---------- Yardımcılar ----------

data class Kategori(val ad: String, val renk: Color)

fun kategori(b: Int, k: Int): Kategori = when {
    b >= 180 || k >= 120 -> Kategori("Çok yüksek – doktoruna danış", Color(0xFF7B1FA2))
    b >= 140 || k >= 90 -> Kategori("Yüksek (Evre 2)", KIRMIZI)
    b >= 130 || k >= 80 -> Kategori("Yüksek (Evre 1)", TURUNCU)
    b >= 120 -> Kategori("Yükselmiş", Color(0xFFF9A825))
    b < 90 || k < 60 -> Kategori("Düşük", MAVI)
    else -> Kategori("Normal", YESIL)
}

fun saat(t: Long): Int = Calendar.getInstance().apply { timeInMillis = t }.get(Calendar.HOUR_OF_DAY)

fun sabahMi(t: Long) = saat(t) < 14

fun paylas(ctx: Context, liste: List<Olcum>) {
    val f = SimpleDateFormat("dd.MM.yyyy HH:mm", TR)
    val metin = buildString {
        appendLine("Tarih;Büyük;Küçük;Nabız;Not")
        liste.sortedBy { it.zaman }.forEach {
            appendLine("${f.format(Date(it.zaman))};${it.buyuk};${it.kucuk};${it.nabiz ?: ""};${it.aciklama}")
        }
    }
    val i = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Tansiyon ölçümlerim")
        putExtra(Intent.EXTRA_TEXT, metin)
    }
    ctx.startActivity(Intent.createChooser(i, "Ölçümleri paylaş"))
}

enum class Donem(val ad: String, val gun: Int?) {
    GUN("1 gün", 1), HAFTA("1 hafta", 7), AY("1 ay", 30), YIL("1 yıl", 365), TUMU("Tümü", null);

    fun filtrele(l: List<Olcum>, simdi: Long = System.currentTimeMillis()) =
        if (gun == null) l else l.filter { it.zaman >= simdi - gun * GUN_MS }
}

data class Ort(
    val b: Double, val k: Double, val n: Double?, val adet: Int,
    val bMin: Int, val bMax: Int, val kMin: Int, val kMax: Int
) {
    val metin get() = "${b.roundToInt()}/${k.roundToInt()}"
}

fun ortalama(l: List<Olcum>): Ort? {
    if (l.isEmpty()) return null
    val nabizlar = l.mapNotNull { it.nabiz }
    return Ort(
        l.map { it.buyuk }.average(), l.map { it.kucuk }.average(),
        if (nabizlar.isEmpty()) null else nabizlar.average(), l.size,
        l.minOf { it.buyuk }, l.maxOf { it.buyuk }, l.minOf { it.kucuk }, l.maxOf { it.kucuk }
    )
}

private fun gunBasi(gunOnce: Long): Long =
    LocalDate.now().minusDays(gunOnce).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

private fun aralik(l: List<Olcum>, bas: Long, son: Long) = l.filter { it.zaman in bas until son }

data class Karsilastirma(val baslik: String, val simdiki: Ort?, val onceki: Ort?, val eksikMesaj: String)

fun karsilastirmalar(l: List<Olcum>): List<Karsilastirma> {
    val simdi = System.currentTimeMillis()
    val sonsuz = Long.MAX_VALUE
    return listOf(
        Karsilastirma(
            "Son ölçüm · bir öncekine göre",
            ortalama(listOfNotNull(l.getOrNull(0))), ortalama(listOfNotNull(l.getOrNull(1))),
            "Karşılaştırma için en az 2 ölçüm gerekli."
        ),
        Karsilastirma(
            "Bugün · düne göre",
            ortalama(aralik(l, gunBasi(0), sonsuz)), ortalama(aralik(l, gunBasi(1), gunBasi(0))),
            "Bugün ve dün ölçüm olunca görünür."
        ),
        Karsilastirma(
            "Son 7 gün · önceki 7 güne göre",
            ortalama(aralik(l, simdi - 7 * GUN_MS, sonsuz)),
            ortalama(aralik(l, simdi - 14 * GUN_MS, simdi - 7 * GUN_MS)),
            "İki haftalık ölçüm olunca görünür."
        ),
        Karsilastirma(
            "Son 30 gün · önceki 30 güne göre",
            ortalama(aralik(l, simdi - 30 * GUN_MS, sonsuz)),
            ortalama(aralik(l, simdi - 60 * GUN_MS, simdi - 30 * GUN_MS)),
            "İki aylık ölçüm olunca görünür."
        ),
    )
}

// ---------- Tansiyon ana ekranı ----------

@Composable
fun TansiyonEkrani(olcumler: List<Olcum>, onSil: (Olcum) -> Unit) {
    var altSekme by rememberSaveable { mutableIntStateOf(0) }
    var donem by rememberSaveable { mutableStateOf(Donem.HAFTA) }
    val adlar = listOf("Özet", "Kayıtlar", "Grafik")

    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = altSekme) {
            adlar.forEachIndexed { i, ad ->
                Tab(selected = altSekme == i, onClick = { altSekme = i }, text = { Text(ad) })
            }
        }
        when (altSekme) {
            0 -> OzetEkrani(olcumler, donem) { donem = it }
            1 -> KayitListesi(olcumler, onSil)
            else -> GrafikEkrani(olcumler, donem) { donem = it }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DonemSecici(donem: Donem, onSec: (Donem) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Donem.entries.forEach { d ->
            FilterChip(selected = d == donem, onClick = { onSec(d) }, label = { Text(d.ad) })
        }
    }
}

// ---------- Özet ----------

@Composable
fun OzetEkrani(olcumler: List<Olcum>, donem: Donem, onDonem: (Donem) -> Unit) {
    val secili = donem.filtrele(olcumler)
    val ort = ortalama(secili)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DonemSecici(donem, onDonem)

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    if (donem == Donem.TUMU) "Tüm ölçümlerin ortalaması" else "Son ${donem.ad} ortalaması",
                    style = MaterialTheme.typography.titleMedium
                )
                if (ort == null) {
                    Text("Bu dönemde ölçüm yok.", Modifier.padding(top = 8.dp))
                } else {
                    val kat = kategori(ort.b.roundToInt(), ort.k.roundToInt())
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(ort.metin, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                        Text(" mmHg", Modifier.padding(bottom = 6.dp))
                    }
                    Text(kat.ad, color = kat.renk, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    ort.n?.let { Text("Ortalama nabız: ${it.roundToInt()} atım/dk") }
                    Text("En yüksek: ${ort.bMax}/${ort.kMax} · En düşük: ${ort.bMin}/${ort.kMin}")
                    val sabah = ortalama(secili.filter { sabahMi(it.zaman) })
                    val aksam = ortalama(secili.filter { !sabahMi(it.zaman) })
                    Text("Sabah: ${sabah?.metin ?: "–"} · Akşam: ${aksam?.metin ?: "–"}")
                    Text("${ort.adet} ölçüm", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Değişimler", style = MaterialTheme.typography.titleMedium)
                karsilastirmalar(olcumler).forEachIndexed { i, kr ->
                    if (i > 0) HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    Text(kr.baslik, fontWeight = FontWeight.SemiBold)
                    val s = kr.simdiki
                    val o = kr.onceki
                    if (s == null || o == null) {
                        Text(kr.eksikMesaj, style = MaterialTheme.typography.bodySmall, color = GRI)
                    } else {
                        Text("${o.metin} → ${s.metin}", style = MaterialTheme.typography.bodySmall)
                        DegisimSatiri("Büyük tansiyon", s.b - o.b, "mmHg", renkli = true)
                        DegisimSatiri("Küçük tansiyon", s.k - o.k, "mmHg", renkli = true)
                        if (s.n != null && o.n != null) DegisimSatiri("Nabız", s.n - o.n, "atım/dk", renkli = false)
                    }
                }
            }
        }

        Text(
            "Bu uygulama tıbbi tavsiye vermez; değerlendirme için doktoruna danış.",
            style = MaterialTheme.typography.bodySmall, color = GRI
        )
    }
}

@Composable
fun DegisimSatiri(ad: String, fark: Double, birim: String, renkli: Boolean) {
    val f = fark.roundToInt()
    val (metin, renk) = when {
        f < 0 -> "↓ $ad ${abs(f)} $birim düştü" to (if (renkli) YESIL else MAVI)
        f > 0 -> "↑ $ad $f $birim yükseldi" to (if (renkli) KIRMIZI else MAVI)
        else -> "= $ad değişmedi" to GRI
    }
    Text(metin, color = renk)
}

// ---------- Kayıt ekleme ----------

@Composable
fun EkleDialog(onKapat: () -> Unit, onKaydet: (Long, Int, Int, Int?, String) -> Unit) {
    val ctx = LocalContext.current
    var b by remember { mutableStateOf("") }
    var k by remember { mutableStateOf("") }
    var n by remember { mutableStateOf("") }
    var a by remember { mutableStateOf("") }
    var zaman by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val bi = b.toIntOrNull()
    val ki = k.toIntOrNull()
    val ni = n.toIntOrNull()
    val gecerli = bi != null && ki != null &&
        bi in 60..260 && ki in 30..160 && bi > ki &&
        (n.isBlank() || (ni != null && ni in 30..220)) &&
        zaman <= System.currentTimeMillis() + 5 * 60_000
    val sayiKlavye = KeyboardOptions(keyboardType = KeyboardType.Number)
    val cal = Calendar.getInstance().apply { timeInMillis = zaman }

    AlertDialog(
        onDismissRequest = onKapat,
        title = { Text(if (sabahMi(zaman)) "Sabah ölçümü" else "Akşam ölçümü") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        DatePickerDialog(ctx, { _, y, m, d ->
                            zaman = Calendar.getInstance().apply {
                                timeInMillis = zaman; set(y, m, d)
                            }.timeInMillis
                        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).apply {
                            datePicker.maxDate = System.currentTimeMillis()
                        }.show()
                    }) { Text(SimpleDateFormat("d MMM yyyy", TR).format(Date(zaman))) }
                    OutlinedButton(onClick = {
                        TimePickerDialog(ctx, { _, h, m ->
                            zaman = Calendar.getInstance().apply {
                                timeInMillis = zaman
                                set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m)
                            }.timeInMillis
                        }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true).show()
                    }) { Text(SimpleDateFormat("HH:mm", TR).format(Date(zaman))) }
                }
                OutlinedTextField(
                    value = b, onValueChange = { b = it.filter(Char::isDigit).take(3) },
                    label = { Text("Büyük tansiyon (mmHg)") },
                    placeholder = { Text("örn. 130") },
                    keyboardOptions = sayiKlavye, singleLine = true
                )
                OutlinedTextField(
                    value = k, onValueChange = { k = it.filter(Char::isDigit).take(3) },
                    label = { Text("Küçük tansiyon (mmHg)") },
                    placeholder = { Text("örn. 80") },
                    keyboardOptions = sayiKlavye, singleLine = true
                )
                OutlinedTextField(
                    value = n, onValueChange = { n = it.filter(Char::isDigit).take(3) },
                    label = { Text("Nabız (isteğe bağlı)") },
                    keyboardOptions = sayiKlavye, singleLine = true
                )
                OutlinedTextField(
                    value = a, onValueChange = { a = it.take(100) },
                    label = { Text("Not (isteğe bağlı)") },
                    singleLine = true
                )
                if (bi != null && bi in 5..29) {
                    Text(
                        "Değeri mmHg olarak gir: 13 değil 130.",
                        color = KIRMIZI, style = MaterialTheme.typography.bodySmall
                    )
                }
                if (zaman > System.currentTimeMillis() + 5 * 60_000) {
                    Text("İleri bir saat seçilemez.", color = KIRMIZI, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onKaydet(zaman, bi!!, ki!!, ni, a.trim()) }, enabled = gecerli) {
                Text("Kaydet")
            }
        },
        dismissButton = { TextButton(onClick = onKapat) { Text("Vazgeç") } }
    )
}

// ---------- Kayıt listesi ----------

@Composable
fun KayitListesi(liste: List<Olcum>, onSil: (Olcum) -> Unit) {
    var silinecek by remember { mutableStateOf<Olcum?>(null) }
    val f = remember { SimpleDateFormat("d MMMM yyyy EEEE, HH:mm", TR) }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (liste.isEmpty()) {
            item {
                Text(
                    "Henüz ölçüm yok. Sağ alttaki + ile ilk ölçümünü ekle.",
                    Modifier.padding(top = 24.dp)
                )
            }
        }
        items(liste, key = { it.id }) { o ->
            val kat = kategori(o.buyuk, o.kucuk)
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(14.dp).background(kat.renk, CircleShape))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${o.buyuk}/${o.kucuk}" + (o.nabiz?.let { "   ♥ $it" } ?: ""),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(kat.ad, color = kat.renk, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            (if (sabahMi(o.zaman)) "Sabah · " else "Akşam · ") + f.format(Date(o.zaman)),
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (o.aciklama.isNotBlank()) {
                            Text(o.aciklama, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    IconButton(onClick = { silinecek = o }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Sil")
                    }
                }
            }
        }
    }

    silinecek?.let { o ->
        AlertDialog(
            onDismissRequest = { silinecek = null },
            title = { Text("Ölçüm silinsin mi?") },
            text = { Text("${o.buyuk}/${o.kucuk} – ${f.format(Date(o.zaman))}") },
            confirmButton = { TextButton(onClick = { onSil(o); silinecek = null }) { Text("Sil") } },
            dismissButton = { TextButton(onClick = { silinecek = null }) { Text("Vazgeç") } }
        )
    }
}

// ---------- Grafik ----------

@Composable
fun Lejant(renk: Color, ad: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).background(renk, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(ad, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun GrafikEkrani(olcumler: List<Olcum>, donem: Donem, onDonem: (Donem) -> Unit) {
    val veri = donem.filtrele(olcumler).reversed()
    val nabizVar = veri.count { it.nabiz != null } >= 2
    val eksenRengi = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
    val tarihF = remember { SimpleDateFormat("d MMM", TR) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DonemSecici(donem, onDonem)
        Text("${veri.size} ölçüm", style = MaterialTheme.typography.titleMedium)
        if (veri.size < 2) {
            Text("Grafik için bu dönemde en az 2 ölçüm gerekli.")
            return@Column
        }
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Lejant(KIRMIZI, "Büyük")
            Lejant(MAVI, "Küçük")
            if (nabizVar) Lejant(NABIZ_RENGI, "Nabız")
        }
        Canvas(Modifier.fillMaxWidth().height(320.dp)) {
            val tumDegerler = veri.flatMap { listOfNotNull(it.buyuk, it.kucuk, if (nabizVar) it.nabiz else null) }
            val minY = (minOf(tumDegerler.min(), 60) - 10).toFloat()
            val maxY = (maxOf(tumDegerler.max(), 160) + 10).toFloat()
            fun y(v: Int) = size.height * (1f - (v - minY) / (maxY - minY))
            fun x(i: Int) = size.width * i / (veri.size - 1)

            val kesik = PathEffect.dashPathEffect(floatArrayOf(14f, 12f))
            for (ref in listOf(140, 90)) {
                drawLine(eksenRengi, Offset(0f, y(ref)), Offset(size.width, y(ref)), strokeWidth = 2f, pathEffect = kesik)
            }
            val nokta = if (veri.size > 60) 0f else 7f

            fun cizgi(degerler: List<Pair<Int, Int>>, renk: Color) {
                if (degerler.isEmpty()) return
                val p = Path()
                degerler.forEachIndexed { j, (i, v) ->
                    if (j == 0) p.moveTo(x(i), y(v)) else p.lineTo(x(i), y(v))
                }
                drawPath(p, renk, style = Stroke(width = 5f))
                if (nokta > 0f) degerler.forEach { (i, v) -> drawCircle(renk, nokta, Offset(x(i), y(v))) }
            }
            cizgi(veri.mapIndexed { i, o -> i to o.buyuk }, KIRMIZI)
            cizgi(veri.mapIndexed { i, o -> i to o.kucuk }, MAVI)
            if (nabizVar) cizgi(veri.mapIndexedNotNull { i, o -> o.nabiz?.let { i to it } }, NABIZ_RENGI)
        }
        Row(Modifier.fillMaxWidth()) {
            Text(tarihF.format(Date(veri.first().zaman)), style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.weight(1f))
            Text(tarihF.format(Date(veri.last().zaman)), style = MaterialTheme.typography.bodySmall)
        }
        Text(
            "Kesikli çizgiler 140 ve 90 mmHg sınırlarını gösterir.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}
