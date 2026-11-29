package com.efe.tansiyon

import android.Manifest
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val KIRMIZI = Color(0xFFC62828)
private val MAVI = Color(0xFF1565C0)
private val TR = Locale.forLanguageTag("tr")

class MainActivity : ComponentActivity() {
    private val dialogAcik = mutableStateOf(false)
    private val izinIstek =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Hatirlatici.kanalOlustur(this)
        Hatirlatici.hepsiniPlanla(this)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            izinIstek.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (intent?.getBooleanExtra("yeniKayit", false) == true) dialogAcik.value = true
        val db = Db(this)
        setContent { Uygulama(db, dialogAcik) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra("yeniKayit", false)) dialogAcik.value = true
    }
}

// ---------- Yardımcılar ----------

data class Kategori(val ad: String, val renk: Color)

fun kategori(b: Int, k: Int): Kategori = when {
    b >= 180 || k >= 120 -> Kategori("Çok yüksek – doktoruna danış", Color(0xFF7B1FA2))
    b >= 140 || k >= 90 -> Kategori("Yüksek (Evre 2)", KIRMIZI)
    b >= 130 || k >= 80 -> Kategori("Yüksek (Evre 1)", Color(0xFFEF6C00))
    b >= 120 -> Kategori("Yükselmiş", Color(0xFFF9A825))
    b < 90 || k < 60 -> Kategori("Düşük", MAVI)
    else -> Kategori("Normal", Color(0xFF2E7D32))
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

// ---------- Ana ekran ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Uygulama(db: Db, dialogAcik: MutableState<Boolean>) {
    val ctx = LocalContext.current
    var olcumler by remember { mutableStateOf(db.hepsi()) }
    var sekme by remember { mutableIntStateOf(0) }
    val sekmeler = listOf("Kayıtlar", "Grafik", "Hatırlatma")
    val ikonlar = listOf(Icons.Filled.List, Icons.Filled.Favorite, Icons.Filled.Notifications)

    MaterialTheme(colorScheme = lightColorScheme(primary = KIRMIZI)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Tansiyon Takip") },
                    actions = {
                        IconButton(onClick = { paylas(ctx, olcumler) }) {
                            Icon(Icons.Filled.Share, contentDescription = "Paylaş")
                        }
                    }
                )
            },
            bottomBar = {
                NavigationBar {
                    sekmeler.forEachIndexed { i, ad ->
                        NavigationBarItem(
                            selected = sekme == i,
                            onClick = { sekme = i },
                            icon = { Icon(ikonlar[i], contentDescription = null) },
                            label = { Text(ad) }
                        )
                    }
                }
            },
            floatingActionButton = {
                if (sekme == 0) {
                    FloatingActionButton(onClick = { dialogAcik.value = true }) {
                        Icon(Icons.Filled.Add, contentDescription = "Ölçüm ekle")
                    }
                }
            }
        ) { pad ->
            Box(Modifier.padding(pad)) {
                when (sekme) {
                    0 -> KayitListesi(olcumler) { db.sil(it.id); olcumler = db.hepsi() }
                    1 -> GrafikEkrani(olcumler)
                    else -> AyarEkrani()
                }
            }
        }

        if (dialogAcik.value) {
            EkleDialog(onKapat = { dialogAcik.value = false }) { b, k, n, a ->
                db.ekle(System.currentTimeMillis(), b, k, n, a)
                olcumler = db.hepsi()
                dialogAcik.value = false
            }
        }
    }
}

// ---------- Kayıt ekleme ----------

@Composable
fun EkleDialog(onKapat: () -> Unit, onKaydet: (Int, Int, Int?, String) -> Unit) {
    var b by remember { mutableStateOf("") }
    var k by remember { mutableStateOf("") }
    var n by remember { mutableStateOf("") }
    var a by remember { mutableStateOf("") }

    val bi = b.toIntOrNull()
    val ki = k.toIntOrNull()
    val ni = n.toIntOrNull()
    val gecerli = bi != null && ki != null &&
        bi in 60..260 && ki in 30..160 && bi > ki &&
        (n.isBlank() || (ni != null && ni in 30..220))
    val sayiKlavye = KeyboardOptions(keyboardType = KeyboardType.Number)

    AlertDialog(
        onDismissRequest = onKapat,
        title = { Text(if (sabahMi(System.currentTimeMillis())) "Sabah ölçümü" else "Akşam ölçümü") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
            }
        },
        confirmButton = {
            TextButton(onClick = { onKaydet(bi!!, ki!!, ni, a.trim()) }, enabled = gecerli) {
                Text("Kaydet")
            }
        },
        dismissButton = { TextButton(onClick = onKapat) { Text("Vazgeç") } }
    )
}

// ---------- Kayıt listesi ----------

@Composable
fun OzetKarti(liste: List<Olcum>) {
    val sinir = System.currentTimeMillis() - 7L * 24 * 3600 * 1000
    val son7 = liste.filter { it.zaman >= sinir }
    fun ort(l: List<Olcum>) =
        if (l.isEmpty()) "–"
        else "${l.map { it.buyuk }.average().roundToInt()}/${l.map { it.kucuk }.average().roundToInt()}"
    val sabah = son7.filter { sabahMi(it.zaman) }
    val aksam = son7.filter { !sabahMi(it.zaman) }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("Son 7 gün ortalaması", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Row {
                Column(Modifier.weight(1f)) {
                    Text("Sabah", style = MaterialTheme.typography.bodyMedium)
                    Text(ort(sabah), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f)) {
                    Text("Akşam", style = MaterialTheme.typography.bodyMedium)
                    Text(ort(aksam), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                }
            }
            Text("${son7.size} ölçüm", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun KayitListesi(liste: List<Olcum>, onSil: (Olcum) -> Unit) {
    var silinecek by remember { mutableStateOf<Olcum?>(null) }
    val f = remember { SimpleDateFormat("d MMMM yyyy EEEE, HH:mm", TR) }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { OzetKarti(liste) }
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
fun GrafikEkrani(olcumler: List<Olcum>) {
    val veri = olcumler.take(30).reversed()
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Son ${veri.size} ölçüm", style = MaterialTheme.typography.titleMedium)
        if (veri.size < 2) {
            Text("Grafik için en az 2 ölçüm gerekli.")
            return@Column
        }
        Row {
            Lejant(KIRMIZI, "Büyük")
            Spacer(Modifier.width(20.dp))
            Lejant(MAVI, "Küçük")
        }
        Canvas(Modifier.fillMaxWidth().height(320.dp)) {
            val minY = 40f
            val maxY = (veri.maxOf { it.buyuk }.coerceAtLeast(160) + 10).toFloat()
            fun y(v: Int) = size.height * (1f - (v - minY) / (maxY - minY))
            fun x(i: Int) = size.width * i / (veri.size - 1)

            val kesik = PathEffect.dashPathEffect(floatArrayOf(14f, 12f))
            for (ref in listOf(140, 90)) {
                drawLine(Color.Gray, Offset(0f, y(ref)), Offset(size.width, y(ref)), strokeWidth = 2f, pathEffect = kesik)
            }

            fun cizgi(degerler: List<Int>, renk: Color) {
                val p = Path()
                degerler.forEachIndexed { i, v ->
                    if (i == 0) p.moveTo(x(i), y(v)) else p.lineTo(x(i), y(v))
                }
                drawPath(p, renk, style = Stroke(width = 5f))
                degerler.forEachIndexed { i, v -> drawCircle(renk, 7f, Offset(x(i), y(v))) }
            }
            cizgi(veri.map { it.buyuk }, KIRMIZI)
            cizgi(veri.map { it.kucuk }, MAVI)
        }
        Text(
            "Kesikli çizgiler 140 ve 90 mmHg sınırlarını gösterir.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

// ---------- Hatırlatma ayarları ----------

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
fun AyarEkrani() {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HatirlatmaSatiri(0, "Sabah hatırlatması")
        HatirlatmaSatiri(1, "Akşam hatırlatması")
        Text(
            "Saate dokunarak değiştirebilirsin. Bildirime dokununca ölçüm ekleme ekranı açılır.",
            style = MaterialTheme.typography.bodyMedium
        )
        if (Build.VERSION.SDK_INT >= 31 && !Hatirlatici.tamZamanliIzinVar(ctx)) {
            Text(
                "Bildirimlerin tam saatinde gelmesi için \"Alarmlar ve hatırlatıcılar\" iznini aç.",
                color = KIRMIZI
            )
            Button(onClick = {
                ctx.startActivity(
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + ctx.packageName))
                )
            }) { Text("İzni aç") }
        }
        Button(onClick = {
            ctx.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
            )
        }) { Text("Bildirim ayarlarını aç") }
    }
}
