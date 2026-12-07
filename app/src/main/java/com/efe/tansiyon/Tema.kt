package com.efe.tansiyon

import android.content.Context
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/** 0 = sistem, 1 = gündüz, 2 = gece */
object TemaAyar {
    const val SISTEM = 0
    const val GUNDUZ = 1
    const val GECE = 2

    private fun p(c: Context) = c.getSharedPreferences("ayarlar", Context.MODE_PRIVATE)
    fun mod(c: Context) = p(c).getInt("temaModu", SISTEM)
    fun renk(c: Context) = p(c).getInt("temaRengi", 0)
    fun modKaydet(c: Context, v: Int) = p(c).edit().putInt("temaModu", v).apply()
    fun renkKaydet(c: Context, v: Int) = p(c).edit().putInt("temaRengi", v).apply()
}

data class RenkTemasi(val ad: String, val acik: Color, val koyu: Color)

val RENK_TEMALARI = listOf(
    RenkTemasi("Kırmızı", Color(0xFFC62828), Color(0xFFFF8A80)),
    RenkTemasi("Mavi", Color(0xFF1565C0), Color(0xFF90CAF9)),
    RenkTemasi("Yeşil", Color(0xFF2E7D32), Color(0xFFA5D6A7)),
    RenkTemasi("Mor", Color(0xFF6A1B9A), Color(0xFFCE93D8)),
    RenkTemasi("Turuncu", Color(0xFFE65100), Color(0xFFFFCC80)),
    RenkTemasi("Lacivert", Color(0xFF283593), Color(0xFF9FA8DA)),
)

/** RENK_TEMALARI.size indeksi = duvar kâğıdından gelen renkler (Android 12+). */
val DUVAR_KAGIDI_RENGI = RENK_TEMALARI.size

@Composable
fun SaglikTemasi(koyu: Boolean, renk: Int, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val sema = if (renk == DUVAR_KAGIDI_RENGI && Build.VERSION.SDK_INT >= 31) {
        if (koyu) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    } else {
        val r = RENK_TEMALARI.getOrElse(renk) { RENK_TEMALARI[0] }
        if (koyu) darkColorScheme(primary = r.koyu, secondary = r.koyu, tertiary = r.koyu)
        else lightColorScheme(primary = r.acik, secondary = r.acik, tertiary = r.acik)
    }
    MaterialTheme(colorScheme = sema, content = content)
}
