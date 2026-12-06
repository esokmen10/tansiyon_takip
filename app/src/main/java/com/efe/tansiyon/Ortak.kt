package com.efe.tansiyon

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import java.util.Calendar
import java.util.Locale

val TR: Locale = Locale.forLanguageTag("tr")
val KIRMIZI = Color(0xFFC62828)
val MAVI = Color(0xFF1565C0)

/** Profil renkleri (profil.renk bu listenin sırası). */
val PROFIL_RENKLERI = listOf(
    Color(0xFFC62828), Color(0xFF1565C0), Color(0xFF2E7D32),
    Color(0xFF6A1B9A), Color(0xFFEF6C00), Color(0xFF00838F),
    Color(0xFFAD1457), Color(0xFF5D4037)
)

fun profilRengi(i: Int): Color = PROFIL_RENKLERI[i.mod(PROFIL_RENKLERI.size)]

data class Kategori(val ad: String, val kisa: String, val renk: Color) {
    val renkInt: Int get() = renk.toArgb()
}

fun kategori(b: Int, k: Int): Kategori = when {
    b >= 180 || k >= 120 -> Kategori("Çok yüksek – doktoruna danış", "Çok yüksek", Color(0xFF7B1FA2))
    b >= 140 || k >= 90 -> Kategori("Yüksek (Evre 2)", "Evre 2", KIRMIZI)
    b >= 130 || k >= 80 -> Kategori("Yüksek (Evre 1)", "Evre 1", Color(0xFFEF6C00))
    b >= 120 -> Kategori("Yükselmiş", "Yükselmiş", Color(0xFFF9A825))
    b < 90 || k < 60 -> Kategori("Düşük", "Düşük", MAVI)
    else -> Kategori("Normal", "Normal", Color(0xFF2E7D32))
}

fun saat(t: Long): Int = Calendar.getInstance().apply { timeInMillis = t }.get(Calendar.HOUR_OF_DAY)

fun sabahMi(t: Long) = saat(t) < 14

/** Grafik ve rapor için zaman aralıkları. gun = null → tümü. */
enum class Aralik(val ad: String, val gun: Int?) {
    HAFTA("Son 7 gün", 7),
    AY("Son 30 gün", 30),
    UC_AY("Son 3 ay", 90),
    ALTI_AY("Son 6 ay", 180),
    TUMU("Tümü", null);

    fun suz(l: List<Olcum>): List<Olcum> {
        val g = gun ?: return l
        val sinir = System.currentTimeMillis() - g * 24L * 3600 * 1000
        return l.filter { it.zaman >= sinir }
    }
}

/** Seçili profil telefonda hatırlanır. */
object AktifProfil {
    private fun p(c: Context) = c.getSharedPreferences("ayarlar", Context.MODE_PRIVATE)
    fun oku(c: Context): Long = p(c).getLong("aktifProfil", 1L)
    fun yaz(c: Context, id: Long) = p(c).edit().putLong("aktifProfil", id).apply()
}
