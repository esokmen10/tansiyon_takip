package com.efe.tansiyon

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.util.Locale

val KIRMIZI = Color(0xFFC62828)
val MAVI = Color(0xFF1565C0)
val YESIL = Color(0xFF2E7D32)
val TURUNCU = Color(0xFFEF6C00)
val GRI = Color(0xFF808080)
val TR: Locale = Locale.forLanguageTag("tr")

class MainActivity : ComponentActivity() {
    private val olcumDialogu = mutableStateOf(false)
    private val sekme = mutableIntStateOf(0)
    private val yenile = mutableIntStateOf(0)
    private val izinIstek =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Hatirlatici.kanalOlustur(this)
        IlacHatirlatici.kanalOlustur(this)
        Hatirlatici.hepsiniPlanla(this)
        IlacHatirlatici.planla(this)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            izinIstek.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        isle(intent)
        val db = Db(this)
        setContent {
            val ctx = LocalContext.current
            var temaModu by remember { mutableIntStateOf(TemaAyar.mod(ctx)) }
            var temaRengi by remember { mutableIntStateOf(TemaAyar.renk(ctx)) }
            val koyu = when (temaModu) {
                TemaAyar.GUNDUZ -> false
                TemaAyar.GECE -> true
                else -> isSystemInDarkTheme()
            }
            DisposableEffect(koyu) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(AColor.TRANSPARENT, AColor.TRANSPARENT) { koyu },
                    navigationBarStyle = SystemBarStyle.auto(AColor.TRANSPARENT, AColor.TRANSPARENT) { koyu }
                )
                onDispose { }
            }
            SaglikTemasi(koyu, temaRengi) {
                Uygulama(
                    db, sekme, olcumDialogu, yenile,
                    tema = TemaSecimi(temaModu, temaRengi,
                        onMod = { temaModu = it; TemaAyar.modKaydet(ctx, it) },
                        onRenk = { temaRengi = it; TemaAyar.renkKaydet(ctx, it) })
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        yenile.intValue++
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        isle(intent)
    }

    private fun isle(i: Intent?) {
        if (i == null) return
        if (i.getBooleanExtra("yeniKayit", false)) {
            sekme.intValue = 2
            olcumDialogu.value = true
        }
        if (i.getStringExtra("sekme") == "bugun") sekme.intValue = 0
    }
}

data class TemaSecimi(
    val mod: Int,
    val renk: Int,
    val onMod: (Int) -> Unit,
    val onRenk: (Int) -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Uygulama(
    db: Db,
    sekme: MutableIntState,
    olcumDialogu: MutableState<Boolean>,
    yenile: MutableIntState,
    tema: TemaSecimi
) {
    val ctx = LocalContext.current
    var surum by remember { mutableIntStateOf(0) }
    var simdi by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            simdi = LocalDateTime.now()
        }
    }
    LaunchedEffect(yenile.intValue) { simdi = LocalDateTime.now() }

    val bugun = simdi.toLocalDate()
    val olcumler = remember(surum, yenile.intValue) { db.hepsi() }
    val ilaclar = remember(surum, yenile.intValue) { db.ilaclar() }
    // Bugün sekmesinde gösterilen gün (geçmiş günler düzeltilebilsin diye)
    var gun by remember { mutableStateOf(bugun) }
    if (gun.isAfter(bugun)) gun = bugun
    val dozlar = remember(surum, yenile.intValue, bugun, gun) {
        val bas = minOf(gun.minusDays(7), bugun.minusDays(13))
        db.dozlar(bas.toString(), bugun.toString())
    }

    var ilacDialogu by remember { mutableStateOf(false) }
    var duzenlenen by remember { mutableStateOf<Ilac?>(null) }

    fun ilacDegisti() {
        surum++
        IlacHatirlatici.planla(ctx)
    }

    AcilisGuncellemeDenetimi()

    val basliklar = listOf("Bugün", "İlaçlarım", "Tansiyon", "Ayarlar")
    val ikonlar = listOf(Icons.Filled.DateRange, Icons.Filled.List, Icons.Filled.Favorite, Icons.Filled.Settings)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(basliklar[sekme.intValue]) },
                actions = {
                    if (sekme.intValue == 2) {
                        IconButton(onClick = { paylas(ctx, olcumler) }) {
                            Icon(Icons.Filled.Share, contentDescription = "Paylaş")
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                basliklar.forEachIndexed { i, ad ->
                    NavigationBarItem(
                        selected = sekme.intValue == i,
                        onClick = {
                            // Bugün sekmesine dokununca hep bugüne dön
                            if (i == 0 && sekme.intValue == 0) gun = bugun
                            sekme.intValue = i
                        },
                        icon = { Icon(ikonlar[i], contentDescription = null) },
                        label = { Text(ad) }
                    )
                }
            }
        },
        floatingActionButton = {
            when (sekme.intValue) {
                1 -> FloatingActionButton(onClick = { duzenlenen = null; ilacDialogu = true }) {
                    Icon(Icons.Filled.Add, contentDescription = "İlaç ekle")
                }
                2 -> FloatingActionButton(onClick = { olcumDialogu.value = true }) {
                    Icon(Icons.Filled.Add, contentDescription = "Ölçüm ekle")
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad)) {
            when (sekme.intValue) {
                0 -> BugunEkrani(
                    ilaclar, dozlar, simdi, gun,
                    onGun = { gun = it },
                    onDegistir = { d ->
                        val ts = d.tarih.toString()
                        if (d.alindi) db.dozGeriAl(d.ilac.id, ts, d.dakika)
                        else db.dozAlindi(d.ilac.id, ts, d.dakika, IlacPlani.alinmaZamani(d.tarih, d.dakika))
                        IlacHatirlatici.slotTamamsaBildirimiKaldir(ctx, ts, d.dakika)
                        surum++
                    },
                    onSlotAlindi = { dk ->
                        IlacHatirlatici.slotuAlindiIsaretle(ctx, gun.toString(), dk, IlacPlani.alinmaZamani(gun, dk))
                        surum++
                    },
                    onIlacEkle = { sekme.intValue = 1; duzenlenen = null; ilacDialogu = true }
                )
                1 -> IlaclarEkrani(
                    ilaclar, dozlar, simdi,
                    onGunSec = { gun = it; sekme.intValue = 0 },
                    onDuzenle = { duzenlenen = it; ilacDialogu = true },
                    onSil = { db.ilacSil(it); ilacDegisti() }
                )
                2 -> TansiyonEkrani(olcumler, onSil = { db.sil(it.id); surum++ })
                else -> AyarEkrani(tema, onVeriDegisti = { surum++; IlacHatirlatici.planla(ctx) })
            }
        }

        if (olcumDialogu.value) {
            EkleDialog(onKapat = { olcumDialogu.value = false }) { zaman, b, k, n, a ->
                db.ekle(zaman, b, k, n, a)
                surum++
                olcumDialogu.value = false
            }
        }

        if (ilacDialogu) {
            IlacDialog(
                ilac = duzenlenen,
                onKapat = { ilacDialogu = false }
            ) { ad, adet, saatler, aciklama, gunler ->
                db.ilacKaydet(duzenlenen?.id, ad, adet, saatler, aciklama, gunler)
                ilacDialogu = false
                ilacDegisti()
            }
        }
    }
}
