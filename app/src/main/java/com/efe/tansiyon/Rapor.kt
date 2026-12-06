package com.efe.tansiyon

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import kotlin.math.roundToInt

/** Doktora götürmek / göndermek için A4 PDF rapor. */
object Rapor {
    private const val W = 595   // A4, 72 dpi
    private const val H = 842
    private const val M = 40f   // kenar boşluğu

    private val CK = android.graphics.Color.rgb(198, 40, 40)   // büyük – kırmızı
    private val CM = android.graphics.Color.rgb(21, 101, 192)  // küçük – mavi
    private val GRI = android.graphics.Color.rgb(120, 120, 120)
    private val ACIK_GRI = android.graphics.Color.rgb(235, 235, 235)

    private fun yazi(boyut: Float, kalin: Boolean = false, renk: Int = android.graphics.Color.BLACK) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = boyut
            color = renk
            typeface = if (kalin) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }

    private fun ort(l: List<Olcum>): String =
        if (l.isEmpty()) "–"
        else "${l.map { it.buyuk }.average().roundToInt()}/${l.map { it.kucuk }.average().roundToInt()}"

    /** PDF'i oluşturur, paylaşma penceresini açar. [olcumler] zaten aralığa göre süzülmüş olmalı. */
    fun paylas(ctx: Context, profil: Profil, olcumler: List<Olcum>, aralikAdi: String) {
        val dosya = olustur(ctx, profil, olcumler, aralikAdi)
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".dosyalar", dosya)
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Tansiyon raporu – ${profil.ad}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(i, "Raporu paylaş"))
    }

    fun olustur(ctx: Context, profil: Profil, olcumler: List<Olcum>, aralikAdi: String): File {
        val liste = olcumler.sortedBy { it.zaman }
        val doc = PdfDocument()
        val tarihF = SimpleDateFormat("dd.MM.yyyy", TR)
        val satirF = SimpleDateFormat("dd.MM.yyyy  HH:mm", TR)

        var sayfaNo = 1
        var sayfa = doc.startPage(PdfDocument.PageInfo.Builder(W, H, sayfaNo).create())
        var c: Canvas = sayfa.canvas
        var y = M

        // ---- Başlık ----
        c.drawText("Tansiyon Raporu", M, y + 18, yazi(22f, kalin = true))
        y += 34
        c.drawText(profil.ad, M, y + 12, yazi(14f, kalin = true))
        y += 20
        val donem = if (liste.isEmpty()) aralikAdi
        else "$aralikAdi  (${tarihF.format(Date(liste.first().zaman))} – ${tarihF.format(Date(liste.last().zaman))})"
        c.drawText("Dönem: $donem", M, y + 10, yazi(10f, renk = GRI))
        y += 14
        c.drawText("Oluşturulma: ${satirF.format(Date())}", M, y + 10, yazi(10f, renk = GRI))
        y += 26

        // ---- Özet ----
        val sabah = liste.filter { sabahMi(it.zaman) }
        val aksam = liste.filter { !sabahMi(it.zaman) }
        val nabizlar = liste.mapNotNull { it.nabiz }
        val ozet = listOf(
            "Ölçüm sayısı" to liste.size.toString(),
            "Genel ortalama" to ort(liste),
            "Sabah ortalaması" to ort(sabah),
            "Akşam ortalaması" to ort(aksam),
            "En yüksek" to (liste.maxByOrNull { it.buyuk }?.let { "${it.buyuk}/${it.kucuk}" } ?: "–"),
            "En düşük" to (liste.minByOrNull { it.buyuk }?.let { "${it.buyuk}/${it.kucuk}" } ?: "–"),
            "Ortalama nabız" to (if (nabizlar.isEmpty()) "–" else nabizlar.average().roundToInt().toString())
        )
        val kutuY = y
        val kutuH = 4 * 18f + 12
        c.drawRect(M, kutuY, W - M, kutuY + kutuH, Paint().apply { color = ACIK_GRI })
        ozet.forEachIndexed { i, (ad, deger) ->
            val sutun = i / 4
            val satir = i % 4
            val x = M + 12 + sutun * ((W - 2 * M) / 2)
            val yy = kutuY + 20 + satir * 18
            c.drawText(ad, x, yy, yazi(10f, renk = GRI))
            c.drawText(deger, x + 110, yy, yazi(11f, kalin = true))
        }
        y = kutuY + kutuH + 22

        // ---- Grafik ----
        if (liste.size >= 2) {
            val gx = M + 28
            val gw = W - M - gx
            val gh = 170f
            val gy = y
            val minV = 40f
            val maxV = (liste.maxOf { it.buyuk }.coerceAtLeast(160) + 10).toFloat()
            fun py(v: Int) = gy + gh * (1f - (v - minV) / (maxV - minV))
            val t0 = liste.first().zaman.toFloat()
            val t1 = liste.last().zaman.toFloat()
            fun px(t: Long) = if (t1 == t0) gx else gx + gw * (t - t0) / (t1 - t0)

            val eksen = Paint().apply { color = GRI; strokeWidth = 0.6f }
            c.drawLine(gx, gy, gx, gy + gh, eksen)
            c.drawLine(gx, gy + gh, gx + gw, gy + gh, eksen)
            val etiket = yazi(8f, renk = GRI)
            for (v in listOf(60, 80, 90, 120, 140, 160)) {
                if (v > maxV) continue
                c.drawText(v.toString(), M, py(v) + 3, etiket)
            }
            val kesik = Paint().apply {
                color = GRI; strokeWidth = 0.8f; style = Paint.Style.STROKE
                pathEffect = DashPathEffect(floatArrayOf(5f, 4f), 0f)
            }
            for (ref in listOf(140, 90)) {
                c.drawPath(Path().apply { moveTo(gx, py(ref)); lineTo(gx + gw, py(ref)) }, kesik)
            }
            fun cizgi(sec: (Olcum) -> Int, renk: Int) {
                val p = Path()
                liste.forEachIndexed { i, o ->
                    if (i == 0) p.moveTo(px(o.zaman), py(sec(o))) else p.lineTo(px(o.zaman), py(sec(o)))
                }
                c.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = renk; strokeWidth = 1.4f; style = Paint.Style.STROKE
                })
                val nokta = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = renk }
                if (liste.size <= 120) liste.forEach { c.drawCircle(px(it.zaman), py(sec(it)), 1.8f, nokta) }
            }
            cizgi({ it.buyuk }, CK)
            cizgi({ it.kucuk }, CM)
            c.drawText(tarihF.format(Date(liste.first().zaman)), gx, gy + gh + 12, etiket)
            val sonT = tarihF.format(Date(liste.last().zaman))
            c.drawText(sonT, gx + gw - etiket.measureText(sonT), gy + gh + 12, etiket)

            val lj = yazi(9f)
            c.drawCircle(gx + 6, gy - 8, 3f, Paint().apply { color = CK })
            c.drawText("Büyük", gx + 12, gy - 5, lj)
            c.drawCircle(gx + 56, gy - 8, 3f, Paint().apply { color = CM })
            c.drawText("Küçük", gx + 62, gy - 5, lj)
            c.drawText("Kesikli çizgiler: 140 ve 90 mmHg", gx + 120, gy - 5, yazi(9f, renk = GRI))
            y = gy + gh + 30
        }

        // ---- Tablo ----
        val kolonlar = floatArrayOf(M, M + 110, M + 150, M + 205, M + 255, M + 360)
        val basliklar = listOf("Tarih / saat", "", "Tansiyon", "Nabız", "Durum", "Not")
        val satirH = 15f
        val baslikP = yazi(9f, kalin = true)
        val satirP = yazi(9f)

        fun tabloBasligi() {
            basliklar.forEachIndexed { i, b -> c.drawText(b, kolonlar[i], y + 10, baslikP) }
            y += 14
            c.drawLine(M, y, W - M, y, Paint().apply { color = GRI; strokeWidth = 0.6f })
            y += 4
        }
        tabloBasligi()

        liste.forEachIndexed { i, o ->
            if (y + satirH > H - M - 14) {
                c.drawText("Sayfa $sayfaNo", W - M - 40, H - M + 6, yazi(8f, renk = GRI))
                doc.finishPage(sayfa)
                sayfaNo++
                sayfa = doc.startPage(PdfDocument.PageInfo.Builder(W, H, sayfaNo).create())
                c = sayfa.canvas
                y = M
                tabloBasligi()
            }
            if (i % 2 == 1) c.drawRect(M, y, W - M, y + satirH, Paint().apply { color = ACIK_GRI })
            val kat = kategori(o.buyuk, o.kucuk)
            val ty = y + 11
            c.drawText(satirF.format(Date(o.zaman)), kolonlar[0], ty, satirP)
            c.drawText(if (sabahMi(o.zaman)) "Sb" else "Ak", kolonlar[1], ty, yazi(8f, renk = GRI))
            c.drawText("${o.buyuk}/${o.kucuk}", kolonlar[2], ty, yazi(9f, kalin = true))
            c.drawText(o.nabiz?.toString() ?: "", kolonlar[3], ty, satirP)
            c.drawText(kat.kisa, kolonlar[4], ty, yazi(9f, renk = kat.renkInt))
            val not = o.aciklama.let { if (it.length > 30) it.take(29) + "…" else it }
            c.drawText(not, kolonlar[5], ty, satirP)
            y += satirH
        }
        if (liste.isEmpty()) c.drawText("Bu dönemde ölçüm yok.", M, y + 12, satirP)

        c.drawText(
            "Sınıflama ev ölçümü için yol göstericidir; tanı ve tedavi için doktorunuza danışın.",
            M, H - M + 6, yazi(8f, renk = GRI)
        )
        c.drawText("Sayfa $sayfaNo", W - M - 40, H - M + 6, yazi(8f, renk = GRI))
        doc.finishPage(sayfa)

        val klasor = File(ctx.cacheDir, "raporlar").apply { mkdirs() }
        klasor.listFiles()?.forEach { it.delete() }
        val guvenliAd = profil.ad.replace(Regex("[^\\p{L}\\p{N}]+"), "_").trim('_').ifEmpty { "profil" }
        val dosya = File(klasor, "Tansiyon_${guvenliAd}_${SimpleDateFormat("yyyyMMdd", TR).format(Date())}.pdf")
        dosya.outputStream().use { doc.writeTo(it) }
        doc.close()
        return dosya
    }
}
