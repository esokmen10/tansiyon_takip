@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.efe.tansiyon

import android.Manifest
import android.app.DatePickerDialog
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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import android.widget.Toast
import kotlin.math.roundToInt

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

fun metinPaylas(ctx: Context, profil: Profil, liste: List<Olcum>) {
    val f = SimpleDateFormat("dd.MM.yyyy HH:mm", TR)
    val metin = buildString {
        appendLine("Tansiyon ölçümleri – ${profil.ad}")
        appendLine("Tarih;Büyük;Küçük;Nabız;Not")
        liste.sortedBy { it.zaman }.forEach {
            appendLine("${f.format(Date(it.zaman))};${it.buyuk};${it.kucuk};${it.nabiz ?: ""};${it.aciklama}")
        }
    }
    val i = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Tansiyon ölçümleri – ${profil.ad}")
        putExtra(Intent.EXTRA_TEXT, metin)
    }
    ctx.startActivity(Intent.createChooser(i, "Ölçümleri paylaş"))
}

// ---------- Ana ekran ----------

@Composable
fun Uygulama(db: Db, dialogAcik: MutableState<Boolean>) {
    val ctx = LocalContext.current
    var profiller by remember { mutableStateOf(db.profiller()) }
    var aktifId by remember {
        val kayitli = AktifProfil.oku(ctx)
        mutableLongStateOf(if (profiller.any { it.id == kayitli }) kayitli else profiller.first().id)
    }
    val aktif = profiller.firstOrNull { it.id == aktifId } ?: profiller.first()
    var olcumler by remember(aktif.id) { mutableStateOf(db.hepsi(aktif.id)) }
    fun yenile() { olcumler = db.hepsi(aktif.id) }

    var sekme by remember { mutableIntStateOf(0) }
    var duzenlenen by remember { mutableStateOf<Olcum?>(null) }
    var profilMenu by remember { mutableStateOf(false) }
    var profilYonet by remember { mutableStateOf(false) }
    var raporDialog by remember { mutableStateOf(false) }
    var iceAktar by remember { mutableStateOf(false) }

    fun profilSec(id: Long) {
        aktifId = id
        AktifProfil.yaz(ctx, id)
    }

    val sekmeler = listOf("Kayıtlar", "Grafik", "Hatırlatma")
    val ikonlar = listOf(Icons.Filled.List, Icons.Filled.Favorite, Icons.Filled.Notifications)

    MaterialTheme(colorScheme = lightColorScheme(primary = KIRMIZI)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Box {
                            Row(
                                Modifier.clickable { profilMenu = true }.padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(Modifier.size(12.dp).background(profilRengi(aktif.renk), CircleShape))
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text("Tansiyon Takip", style = MaterialTheme.typography.labelMedium)
                                    Text(aktif.ad, style = MaterialTheme.typography.titleLarge)
                                }
                                Icon(Icons.Filled.ArrowDropDown, contentDescription = "Profil değiştir")
                            }
                            DropdownMenu(expanded = profilMenu, onDismissRequest = { profilMenu = false }) {
                                profiller.forEach { p ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                p.ad,
                                                fontWeight = if (p.id == aktif.id) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        leadingIcon = {
                                            Box(Modifier.size(12.dp).background(profilRengi(p.renk), CircleShape))
                                        },
                                        onClick = { profilSec(p.id); profilMenu = false }
                                    )
                                }
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Profilleri yönet") },
                                    leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                                    onClick = { profilMenu = false; profilYonet = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("Metinden içe aktar") },
                                    leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                                    onClick = { profilMenu = false; iceAktar = true }
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { raporDialog = true }) {
                            Icon(Icons.Filled.Share, contentDescription = "Rapor / paylaş")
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
                    0 -> KayitListesi(
                        olcumler,
                        onDuzenle = { duzenlenen = it },
                        onSil = { db.sil(it.id); yenile() }
                    )
                    1 -> GrafikEkrani(olcumler)
                    else -> AyarEkrani()
                }
            }
        }

        if (dialogAcik.value || duzenlenen != null) {
            val mevcut = duzenlenen
            OlcumDialog(
                mevcut = mevcut,
                profiller = profiller,
                varsayilanProfil = aktif.id,
                onKapat = { dialogAcik.value = false; duzenlenen = null }
            ) { pid, zaman, b, k, n, a ->
                if (mevcut == null) db.ekle(pid, zaman, b, k, n, a)
                else db.guncelle(mevcut.id, pid, zaman, b, k, n, a)
                if (pid != aktif.id) profilSec(pid) else yenile()
                dialogAcik.value = false
                duzenlenen = null
            }
        }

        if (profilYonet) {
            ProfilYonetDialog(
                db = db,
                profiller = profiller,
                onDegisti = {
                    profiller = db.profiller()
                    if (profiller.none { it.id == aktifId }) profilSec(profiller.first().id)
                    yenile()
                },
                onKapat = { profilYonet = false }
            )
        }

        if (iceAktar) {
            IceAktarDialog(
                profilAdi = aktif.ad,
                onKapat = { iceAktar = false }
            ) { metin ->
                val (eklenen, atlanan) = iceAktarMetin(db, aktif.id, metin)
                yenile()
                iceAktar = false
                Toast.makeText(
                    ctx,
                    "$eklenen ölçüm eklendi" + if (atlanan > 0) ", $atlanan satır atlandı" else "",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        if (raporDialog) {
            RaporDialog(
                onKapat = { raporDialog = false },
                onPdf = { aralik ->
                    Rapor.paylas(ctx, aktif, aralik.suz(olcumler), aralik.ad)
                    raporDialog = false
                },
                onMetin = { aralik ->
                    metinPaylas(ctx, aktif, aralik.suz(olcumler))
                    raporDialog = false
                }
            )
        }
    }
}

// ---------- Ölçüm ekleme / düzenleme ----------

@Composable
fun OlcumDialog(
    mevcut: Olcum?,
    profiller: List<Profil>,
    varsayilanProfil: Long,
    onKapat: () -> Unit,
    onKaydet: (profilId: Long, zaman: Long, Int, Int, Int?, String) -> Unit
) {
    val ctx = LocalContext.current
    var b by remember { mutableStateOf(mevcut?.buyuk?.toString() ?: "") }
    var k by remember { mutableStateOf(mevcut?.kucuk?.toString() ?: "") }
    var n by remember { mutableStateOf(mevcut?.nabiz?.toString() ?: "") }
    var a by remember { mutableStateOf(mevcut?.aciklama ?: "") }
    var zaman by remember { mutableLongStateOf(mevcut?.zaman ?: System.currentTimeMillis()) }
    var profilId by remember { mutableLongStateOf(mevcut?.profilId ?: varsayilanProfil) }

    val bi = b.toIntOrNull()
    val ki = k.toIntOrNull()
    val ni = n.toIntOrNull()
    val gecerli = bi != null && ki != null &&
        bi in 60..260 && ki in 30..160 && bi > ki &&
        (n.isBlank() || (ni != null && ni in 30..220)) &&
        zaman <= System.currentTimeMillis() + 60_000
    val sayiKlavye = KeyboardOptions(keyboardType = KeyboardType.Number)
    val tarihF = remember { SimpleDateFormat("d MMM yyyy", TR) }
    val saatF = remember { SimpleDateFormat("HH:mm", TR) }

    AlertDialog(
        onDismissRequest = onKapat,
        title = {
            Text(
                when {
                    mevcut != null -> "Ölçümü düzenle"
                    sabahMi(zaman) -> "Sabah ölçümü"
                    else -> "Akşam ölçümü"
                }
            )
        },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (profiller.size > 1) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        profiller.forEach { p ->
                            FilterChip(
                                selected = p.id == profilId,
                                onClick = { profilId = p.id },
                                label = { Text(p.ad) },
                                leadingIcon = {
                                    Box(Modifier.size(10.dp).background(profilRengi(p.renk), CircleShape))
                                }
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val c = Calendar.getInstance().apply { timeInMillis = zaman }
                        DatePickerDialog(ctx, { _, y, m, d ->
                            zaman = Calendar.getInstance().apply {
                                timeInMillis = zaman; set(y, m, d)
                            }.timeInMillis
                        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).apply {
                            datePicker.maxDate = System.currentTimeMillis()
                        }.show()
                    }) {
                        Icon(Icons.Filled.DateRange, contentDescription = null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tarihF.format(Date(zaman)))
                    }
                    OutlinedButton(onClick = {
                        val c = Calendar.getInstance().apply { timeInMillis = zaman }
                        TimePickerDialog(ctx, { _, h, m ->
                            zaman = Calendar.getInstance().apply {
                                timeInMillis = zaman
                                set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m)
                            }.timeInMillis
                        }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), true).show()
                    }) { Text(saatF.format(Date(zaman))) }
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
                if (zaman > System.currentTimeMillis() + 60_000) {
                    Text("İleri bir saat seçilemez.", color = KIRMIZI, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onKaydet(profilId, zaman, bi!!, ki!!, ni, a.trim()) }, enabled = gecerli) {
                Text("Kaydet")
            }
        },
        dismissButton = { TextButton(onClick = onKapat) { Text("Vazgeç") } }
    )
}

// ---------- Kayıt listesi ----------

@Composable
fun OzetKarti(liste: List<Olcum>) {
    val son7 = Aralik.HAFTA.suz(liste)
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
fun KayitListesi(liste: List<Olcum>, onDuzenle: (Olcum) -> Unit, onSil: (Olcum) -> Unit) {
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
                    "Bu profilde henüz ölçüm yok. Sağ alttaki + ile ilk ölçümü ekle.",
                    Modifier.padding(top = 24.dp)
                )
            }
        }
        items(liste, key = { it.id }) { o ->
            val kat = kategori(o.buyuk, o.kucuk)
            Card(Modifier.fillMaxWidth().clickable { onDuzenle(o) }) {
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
    var aralik by remember { mutableStateOf(Aralik.AY) }
    val veri = aralik.suz(olcumler).sortedBy { it.zaman }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Aralik.entries.forEach { a ->
                FilterChip(selected = a == aralik, onClick = { aralik = a }, label = { Text(a.ad) })
            }
        }
        Text("${veri.size} ölçüm", style = MaterialTheme.typography.titleMedium)
        if (veri.size < 2) {
            Text("Grafik için bu aralıkta en az 2 ölçüm gerekli.")
            return@Column
        }
        Row {
            Lejant(KIRMIZI, "Büyük")
            Spacer(Modifier.width(20.dp))
            Lejant(MAVI, "Küçük")
        }
        Canvas(Modifier.fillMaxWidth().height(300.dp)) {
            val minY = 40f
            val maxY = (veri.maxOf { it.buyuk }.coerceAtLeast(160) + 10).toFloat()
            fun y(v: Int) = size.height * (1f - (v - minY) / (maxY - minY))
            fun x(i: Int) = size.width * i / (veri.size - 1)

            val kesik = PathEffect.dashPathEffect(floatArrayOf(14f, 12f))
            for (ref in listOf(140, 90)) {
                drawLine(Color.Gray, Offset(0f, y(ref)), Offset(size.width, y(ref)), strokeWidth = 2f, pathEffect = kesik)
            }
            val nokta = if (veri.size > 60) 0f else 7f
            fun cizgi(degerler: List<Int>, renk: Color) {
                val p = Path()
                degerler.forEachIndexed { i, v ->
                    if (i == 0) p.moveTo(x(i), y(v)) else p.lineTo(x(i), y(v))
                }
                drawPath(p, renk, style = Stroke(width = 5f))
                if (nokta > 0f) degerler.forEachIndexed { i, v -> drawCircle(renk, nokta, Offset(x(i), y(v))) }
            }
            cizgi(veri.map { it.buyuk }, KIRMIZI)
            cizgi(veri.map { it.kucuk }, MAVI)
        }
        Text("Kesikli çizgiler 140 ve 90 mmHg sınırlarını gösterir.", style = MaterialTheme.typography.bodySmall)

        // Aralık özeti
        val sabah = veri.filter { sabahMi(it.zaman) }
        val aksam = veri.filter { !sabahMi(it.zaman) }
        fun ort(l: List<Olcum>) =
            if (l.isEmpty()) "–"
            else "${l.map { it.buyuk }.average().roundToInt()}/${l.map { it.kucuk }.average().roundToInt()}"
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("${aralik.ad} özeti", style = MaterialTheme.typography.titleMedium)
                Text("Ortalama: ${ort(veri)}   ·   Sabah: ${ort(sabah)}   ·   Akşam: ${ort(aksam)}")
                val enY = veri.maxBy { it.buyuk }
                val enD = veri.minBy { it.buyuk }
                Text("En yüksek: ${enY.buyuk}/${enY.kucuk}   ·   En düşük: ${enD.buyuk}/${enD.kucuk}")
                val yuksek = veri.count { it.buyuk >= 140 || it.kucuk >= 90 }
                Text("140/90 ve üstü: $yuksek ölçüm (%${yuksek * 100 / veri.size})")
            }
        }
    }
}

// ---------- Rapor ----------

@Composable
fun RaporDialog(onKapat: () -> Unit, onPdf: (Aralik) -> Unit, onMetin: (Aralik) -> Unit) {
    var aralik by remember { mutableStateOf(Aralik.AY) }
    AlertDialog(
        onDismissRequest = onKapat,
        title = { Text("Rapor / paylaş") },
        text = {
            Column {
                Text("Seçili profilin ölçümleri paylaşılır.", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                Aralik.entries.filter { it != Aralik.HAFTA }.forEach { a ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = a == aralik, onClick = { aralik = a }),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = a == aralik, onClick = { aralik = a })
                        Text(a.ad)
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { onPdf(aralik) }) { Text("PDF rapor") } },
        dismissButton = { TextButton(onClick = { onMetin(aralik) }) { Text("Metin olarak") } }
    )
}

// ---------- İçe aktarma ----------

/**
 * "Paylaş → Metin" çıktısını (Tarih;Büyük;Küçük;Nabız;Not) geri okur.
 * Aynı dakikadaki aynı ölçüm zaten varsa tekrar eklenmez. Dönen: (eklenen, atlanan satır)
 */
fun iceAktarMetin(db: Db, profilId: Long, metin: String): Pair<Int, Int> {
    val f = SimpleDateFormat("dd.MM.yyyy HH:mm", TR).apply { isLenient = false }
    val mevcut = db.hepsi(profilId).map { Triple(it.zaman / 60_000, it.buyuk, it.kucuk) }.toMutableSet()
    var eklenen = 0
    var atlanan = 0
    metin.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { satir ->
        val p = satir.split(";")
        val zaman = p.getOrNull(0)?.let { runCatching { f.parse(it.trim())?.time }.getOrNull() }
        val b = p.getOrNull(1)?.trim()?.toIntOrNull()
        val k = p.getOrNull(2)?.trim()?.toIntOrNull()
        if (zaman == null || b == null || k == null || b !in 60..260 || k !in 30..160) {
            // başlık satırları sessizce atlanır
            if (!satir.startsWith("Tarih") && !satir.startsWith("Tansiyon")) atlanan++
            return@forEach
        }
        val anahtar = Triple(zaman / 60_000, b, k)
        if (anahtar in mevcut) return@forEach
        val n = p.getOrNull(3)?.trim()?.toIntOrNull()
        val not = p.drop(4).joinToString(";").trim().take(100)
        db.ekle(profilId, zaman, b, k, n, not)
        mevcut += anahtar
        eklenen++
    }
    return eklenen to atlanan
}

@Composable
fun IceAktarDialog(profilAdi: String, onKapat: () -> Unit, onAktar: (String) -> Unit) {
    val pano = LocalClipboardManager.current
    var metin by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onKapat,
        title = { Text("Metinden içe aktar") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Uygulamanın \"Metin olarak\" paylaştığı ölçüm listesini buraya yapıştır. " +
                        "Ölçümler \"$profilAdi\" profiline eklenir.",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedButton(onClick = { pano.getText()?.text?.let { metin = it } }) {
                    Text("Panodan yapıştır")
                }
                OutlinedTextField(
                    value = metin, onValueChange = { metin = it },
                    label = { Text("Ölçüm listesi") },
                    modifier = Modifier.fillMaxWidth().height(180.dp)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onAktar(metin) }, enabled = metin.isNotBlank()) { Text("İçe aktar") }
        },
        dismissButton = { TextButton(onClick = onKapat) { Text("Vazgeç") } }
    )
}

// ---------- Profiller ----------

@Composable
fun ProfilYonetDialog(db: Db, profiller: List<Profil>, onDegisti: () -> Unit, onKapat: () -> Unit) {
    var duzenlenen by remember { mutableStateOf<Profil?>(null) }
    var yeni by remember { mutableStateOf(false) }
    var silinecek by remember { mutableStateOf<Profil?>(null) }

    AlertDialog(
        onDismissRequest = onKapat,
        title = { Text("Profiller") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                profiller.forEach { p ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(14.dp).background(profilRengi(p.renk), CircleShape))
                        Spacer(Modifier.width(10.dp))
                        Text(p.ad, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        IconButton(onClick = { duzenlenen = p }) {
                            Icon(Icons.Filled.Edit, contentDescription = "Düzenle")
                        }
                        IconButton(onClick = { silinecek = p }, enabled = profiller.size > 1) {
                            Icon(Icons.Filled.Delete, contentDescription = "Sil")
                        }
                    }
                }
                TextButton(onClick = { yeni = true }) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Yeni profil")
                }
            }
        },
        confirmButton = { TextButton(onClick = onKapat) { Text("Tamam") } }
    )

    if (yeni || duzenlenen != null) {
        val p = duzenlenen
        ProfilDuzenleDialog(
            baslik = if (p == null) "Yeni profil" else "Profili düzenle",
            ilkAd = p?.ad ?: "",
            ilkRenk = p?.renk ?: (profiller.size % PROFIL_RENKLERI.size),
            onKapat = { yeni = false; duzenlenen = null }
        ) { ad, renk ->
            if (p == null) db.profilEkle(ad, renk) else db.profilGuncelle(p.id, ad, renk)
            yeni = false; duzenlenen = null
            onDegisti()
        }
    }

    silinecek?.let { p ->
        val sayi = remember(p.id) { db.olcumSayisi(p.id) }
        AlertDialog(
            onDismissRequest = { silinecek = null },
            title = { Text("\"${p.ad}\" silinsin mi?") },
            text = { Text("Bu profile ait $sayi ölçüm de kalıcı olarak silinecek. Geri alınamaz.") },
            confirmButton = {
                TextButton(onClick = { db.profilSil(p.id); silinecek = null; onDegisti() }) {
                    Text("Sil", color = KIRMIZI)
                }
            },
            dismissButton = { TextButton(onClick = { silinecek = null }) { Text("Vazgeç") } }
        )
    }
}

@Composable
fun ProfilDuzenleDialog(
    baslik: String,
    ilkAd: String,
    ilkRenk: Int,
    onKapat: () -> Unit,
    onKaydet: (String, Int) -> Unit
) {
    var ad by remember { mutableStateOf(ilkAd) }
    var renk by remember { mutableIntStateOf(ilkRenk) }
    AlertDialog(
        onDismissRequest = onKapat,
        title = { Text(baslik) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = ad, onValueChange = { ad = it.take(30) },
                    label = { Text("Ad") }, placeholder = { Text("örn. Annem") }, singleLine = true
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PROFIL_RENKLERI.forEachIndexed { i, c ->
                        Box(
                            Modifier.size(32.dp)
                                .background(c, CircleShape)
                                .then(
                                    if (i == renk) Modifier.border(3.dp, Color.Black, CircleShape) else Modifier
                                )
                                .clickable { renk = i }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onKaydet(ad.trim(), renk) }, enabled = ad.isNotBlank()) { Text("Kaydet") }
        },
        dismissButton = { TextButton(onClick = onKapat) { Text("Vazgeç") } }
    )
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
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HatirlatmaSatiri(0, "Sabah hatırlatması")
        HatirlatmaSatiri(1, "Akşam hatırlatması")
        Text(
            "Saate dokunarak değiştirebilirsin. Bildirime dokununca ölçüm ekleme ekranı açılır; " +
                "kimin ölçümü olduğunu orada seçebilirsin.",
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
