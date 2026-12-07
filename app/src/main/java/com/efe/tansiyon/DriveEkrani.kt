package com.efe.tansiyon

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.android.gms.auth.api.identity.Identity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.SimpleDateFormat
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date

fun driveHataMetni(e: Throwable): String = when (e) {
    is DriveHatasi -> if (e.kod == 401 || e.kod == 403) "Google izni geçersiz ya da eksik. \"Bağlan\"a tekrar dokun." else e.message ?: "Drive hatası"
    is IOException -> e.message?.takeIf { it.contains("yedek", true) } ?: "İnternet bağlantısı yok ya da Drive'a ulaşılamadı."
    else -> e.message ?: "Bilinmeyen hata"
}

private fun driveZamani(s: String): String = try {
    OffsetDateTime.parse(s).atZoneSameInstant(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("d MMMM yyyy HH:mm", TR))
} catch (e: Exception) { s }

@Composable
fun DriveAyarlari(onVeriDegisti: () -> Unit) {
    val ctx = LocalContext.current
    val kapsam = rememberCoroutineScope()
    var surum by remember { mutableIntStateOf(0) }
    var mesgul by remember { mutableStateOf<String?>(null) }
    var mesaj by remember { mutableStateOf<String?>(null) }
    var token by remember { mutableStateOf<String?>(null) }
    var eposta by remember { mutableStateOf<String?>(null) }
    var klasorSecici by remember { mutableStateOf(false) }
    var bulunanYedek by remember { mutableStateOf<YedekBilgisi?>(null) }
    var geriYukleOnay by remember { mutableStateOf(false) }
    var kesOnay by remember { mutableStateOf(false) }
    var bekleyen by remember { mutableStateOf<((String) -> Unit)?>(null) }

    // surum değişince ayarlar yeniden okunur
    val bagli = remember(surum) { DriveYedek.bagli(ctx) }
    val hesap = remember(surum) { DriveYedek.eposta(ctx) }
    val yol = remember(surum) { DriveYedek.klasorYolu(ctx) }
    val son = remember(surum) { DriveYedek.sonYedek(ctx) }
    val hata = remember(surum) { DriveYedek.hata(ctx) }

    val yetkiBaslatici = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { sonuc ->
        val islem = bekleyen
        bekleyen = null
        try {
            val r = Identity.getAuthorizationClient(ctx).getAuthorizationResultFromIntent(sonuc.data)
            val t = r.accessToken
            if (t != null && islem != null) islem(t) else mesaj = "Google izni verilmedi."
        } catch (e: Exception) {
            mesaj = "Google izni verilmedi."
        }
    }

    fun tokenAl(islem: (String) -> Unit) {
        mesaj = null
        Identity.getAuthorizationClient(ctx).authorize(DriveYedek.yetkiIstegi())
            .addOnSuccessListener { r ->
                val pi = r.pendingIntent
                if (r.hasResolution() && pi != null) {
                    bekleyen = islem
                    yetkiBaslatici.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                } else {
                    r.accessToken?.let(islem) ?: run { mesaj = "Google'dan izin alınamadı." }
                }
            }
            .addOnFailureListener { mesaj = "Google'a bağlanılamadı: ${it.message}" }
    }

    fun <T> arkaPlanda(etiket: String, is_: () -> T, sonra: (T) -> Unit) {
        mesgul = etiket
        mesaj = null
        kapsam.launch {
            try {
                val sonuc = withContext(Dispatchers.IO) { is_() }
                sonra(sonuc)
            } catch (e: Exception) {
                mesaj = driveHataMetni(e)
            } finally {
                mesgul = null
                surum++
            }
        }
    }

    fun yedekleIslemi(t: String, bitti: String) =
        arkaPlanda("Yedekleniyor…", { DriveYedek.yedekle(ctx, t) }) { mesaj = bitti }

    fun geriYukleIslemi(t: String) =
        arkaPlanda("Geri yükleniyor…", { DriveYedek.geriYukle(ctx, t) }) {
            onVeriDegisti()
            mesaj = "Yedek geri yüklendi. Tema değiştiyse uygulamayı kapatıp aç."
        }

    // ---------- Durum ----------
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).background(if (bagli) YESIL else GRI, CircleShape))
                Spacer(Modifier.width(8.dp))
                Text(if (bagli) "Bağlı" else "Bağlı değil", style = MaterialTheme.typography.titleMedium)
            }
            Text("Hesap: ${hesap ?: "–"}")
            Text("Yedek klasörü: ${yol ?: "seçilmedi"}")
            Text(
                "Son yedek: " + if (son > 0) SimpleDateFormat("d MMMM yyyy HH:mm", TR).format(Date(son)) else "–"
            )
            if (bagli) {
                Text("Dosya: ${DriveYedek.DOSYA_ADI}", style = MaterialTheme.typography.bodySmall)
            }
            hata?.let { Text(it, color = KIRMIZI, style = MaterialTheme.typography.bodySmall) }
        }
    }

    mesgul?.let {
        Text(it)
        LinearProgressIndicator(Modifier.fillMaxWidth())
    }
    mesaj?.let { Text(it, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold) }

    val bos = mesgul == null
    if (!bagli) {
        Button(
            onClick = {
                tokenAl { t ->
                    token = t
                    arkaPlanda("Hesap bilgisi alınıyor…", { DriveYedek.hesapEpostasi(t) }) {
                        eposta = it
                        klasorSecici = true
                    }
                }
            },
            enabled = bos, modifier = Modifier.fillMaxWidth()
        ) { Text("Google hesabını bağla") }
        Text(
            "Google \"Bu uygulama doğrulanmadı\" uyarısı gösterirse \"Gelişmiş\" > \"Sağlık Takip'e git\" ile devam et. " +
                "Uygulama senin kendi Google projen olduğu için bu uyarı normal.",
            style = MaterialTheme.typography.bodySmall
        )
    } else {
        Button(
            onClick = { tokenAl { t -> yedekleIslemi(t, "Yedeklendi.") } },
            enabled = bos, modifier = Modifier.fillMaxWidth()
        ) { Text("Şimdi yedekle") }
        OutlinedButton(
            onClick = { geriYukleOnay = true },
            enabled = bos, modifier = Modifier.fillMaxWidth()
        ) { Text("Drive'dan geri yükle") }
        OutlinedButton(
            onClick = {
                tokenAl { t ->
                    token = t
                    eposta = hesap
                    klasorSecici = true
                }
            },
            enabled = bos, modifier = Modifier.fillMaxWidth()
        ) { Text("Yedek klasörünü değiştir") }
        TextButton(onClick = { kesOnay = true }, enabled = bos) { Text("Bağlantıyı kes", color = KIRMIZI) }
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Nasıl çalışır?", fontWeight = FontWeight.SemiBold)
            Text("• Drive'ında yedeğin duracağı klasörü kendin seçersin (istersen yeni klasör açabilirsin).")
            Text("• İlaçların, aldığın dozlar, tansiyon ölçümlerin ve hatırlatma ayarların bu klasöre otomatik yedeklenir; bir şey ekleyip sildiğinde birkaç saniye içinde.")
            Text("• Uygulamayı silsen ya da telefon değiştirsen bile: yeniden kur, hesabını bağla, aynı klasörü seç, \"Geri yükle\" de.")
            Text("• Veriler yalnızca senin Drive'ında durur; başka hiçbir sunucuya gönderilmez.")
        }
    }

    // ---------- Diyaloglar ----------

    val t = token
    if (klasorSecici && t != null) {
        KlasorSecici(
            token = t,
            onKapat = { klasorSecici = false },
            onSec = { klasor, klasorYolu ->
                klasorSecici = false
                DriveYedek.baglantiKaydet(ctx, eposta ?: hesap ?: "?", klasor, klasorYolu)
                surum++
                arkaPlanda("Klasörde yedek aranıyor…", { DriveYedek.yedekBilgisi(t, klasor.id) }) { b ->
                    if (b != null) bulunanYedek = b
                    else yedekleIslemi(t, "Bağlandı. İlk yedek alındı.")
                }
            }
        )
    }

    bulunanYedek?.let { b ->
        AlertDialog(
            onDismissRequest = { },
            title = { Text("Bu klasörde yedek bulundu") },
            text = {
                Text(
                    "Son değişiklik: ${driveZamani(b.degisiklik)}\n${b.olcum} tansiyon ölçümü, ${b.ilac} ilaç.\n\n" +
                        "Geri yüklersen telefondaki kayıtların yerine bu yedek gelir. " +
                        "\"Telefondakini yedekle\" dersen Drive'daki yedeğin üzerine telefondakiler yazılır."
                )
            },
            confirmButton = {
                TextButton(onClick = { bulunanYedek = null; t?.let { geriYukleIslemi(it) } }) {
                    Text("Geri yükle")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    bulunanYedek = null
                    t?.let { yedekleIslemi(it, "Telefondaki veriler Drive'a yedeklendi.") }
                }) { Text("Telefondakini yedekle") }
            }
        )
    }

    if (geriYukleOnay) {
        AlertDialog(
            onDismissRequest = { geriYukleOnay = false },
            title = { Text("Drive'dan geri yüklensin mi?") },
            text = { Text("Telefondaki tüm ilaç ve tansiyon kayıtlarının yerine Drive'daki yedek gelecek. Bu işlem geri alınamaz.") },
            confirmButton = {
                TextButton(onClick = { geriYukleOnay = false; tokenAl { geriYukleIslemi(it) } }) { Text("Geri yükle") }
            },
            dismissButton = { TextButton(onClick = { geriYukleOnay = false }) { Text("Vazgeç") } }
        )
    }

    if (kesOnay) {
        AlertDialog(
            onDismissRequest = { kesOnay = false },
            title = { Text("Bağlantı kesilsin mi?") },
            text = { Text("Otomatik yedekleme durur. Drive'daki yedek dosyası silinmez, telefondaki kayıtların da yerinde kalır.") },
            confirmButton = {
                TextButton(onClick = {
                    kesOnay = false
                    DriveYedek.baglantiyiKes(ctx)
                    token = null
                    surum++
                }) { Text("Bağlantıyı kes", color = KIRMIZI) }
            },
            dismissButton = { TextButton(onClick = { kesOnay = false }) { Text("Vazgeç") } }
        )
    }
}

@Composable
fun KlasorSecici(token: String, onKapat: () -> Unit, onSec: (DriveKlasor, String) -> Unit) {
    val kapsam = rememberCoroutineScope()
    val yigin = remember { mutableStateListOf(DriveKlasor("root", "Drive'ım")) }
    var liste by remember { mutableStateOf<List<DriveKlasor>>(emptyList()) }
    var yukleniyor by remember { mutableStateOf(true) }
    var hata by remember { mutableStateOf<String?>(null) }
    var yenile by remember { mutableIntStateOf(0) }
    var yeniAd by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(yigin.size, yenile) {
        yukleniyor = true
        hata = null
        try {
            val ust = yigin.last().id
            liste = withContext(Dispatchers.IO) { DriveYedek.klasorler(token, ust) }
        } catch (e: Exception) {
            hata = driveHataMetni(e)
            liste = emptyList()
        }
        yukleniyor = false
    }

    val yol = yigin.joinToString(" / ") { it.ad }

    AlertDialog(
        onDismissRequest = onKapat,
        title = { Text("Yedek klasörünü seç") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(yol, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                if (yigin.size > 1) {
                    TextButton(onClick = { yigin.removeAt(yigin.size - 1) }) { Text("← Üst klasöre dön") }
                }
                HorizontalDivider()
                when {
                    yukleniyor -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 16.dp))
                    hata != null -> Text(hata!!, color = KIRMIZI)
                    liste.isEmpty() -> Text(
                        "Bu klasörde alt klasör yok. Bunu seçebilir ya da yeni klasör açabilirsin.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                    else -> LazyColumn(Modifier.heightIn(max = 300.dp)) {
                        items(liste, key = { it.id }) { k ->
                            Row(
                                Modifier.fillMaxWidth().clickable { yigin.add(k) }.padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("📁  ${k.ad}", modifier = Modifier.weight(1f))
                                Icon(Icons.Filled.KeyboardArrowRight, contentDescription = null)
                            }
                        }
                    }
                }
                HorizontalDivider()
                val ad = yeniAd
                if (ad == null) {
                    TextButton(onClick = { yeniAd = "Sağlık Takip" }) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Burada yeni klasör aç")
                    }
                } else {
                    OutlinedTextField(
                        value = ad, onValueChange = { yeniAd = it.take(60) },
                        label = { Text("Klasör adı") }, singleLine = true
                    )
                    Row {
                        TextButton(onClick = { yeniAd = null }) { Text("Vazgeç") }
                        Spacer(Modifier.weight(1f))
                        TextButton(
                            enabled = ad.isNotBlank() && !yukleniyor,
                            onClick = {
                                val ust = yigin.last().id
                                yukleniyor = true
                                kapsam.launch {
                                    try {
                                        val yeni = withContext(Dispatchers.IO) { DriveYedek.klasorOlustur(token, ust, ad.trim()) }
                                        yeniAd = null
                                        yigin.add(yeni)
                                    } catch (e: Exception) {
                                        hata = driveHataMetni(e)
                                        yukleniyor = false
                                    }
                                }
                            }
                        ) { Text("Oluştur") }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Yedek, seçtiğin klasöre \"${DriveYedek.DOSYA_ADI}\" adıyla kaydedilir.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSec(yigin.last(), yol) }, enabled = !yukleniyor) { Text("Bu klasörü seç") }
        },
        dismissButton = { TextButton(onClick = onKapat) { Text("Vazgeç") } }
    )
}
