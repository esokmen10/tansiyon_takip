package com.efe.tansiyon

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class YeniSurum(
    val kod: Int,          // versionCode (etiket: v3)
    val ad: String,        // "Sağlık Takip 2.1"
    val notlar: String,
    val apkAdresi: String,
    val boyut: Long
)

/**
 * Güncellemeler GitHub Releases'tan gelir (repo herkese açık, anahtar gerekmez).
 * Her release'in etiketi "v<versionCode>", içinde tek bir .apk dosyası vardır.
 */
object Guncelleme {
    private const val REPO = "esokmen10/tansiyon_takip"
    private const val SON_SURUM = "https://api.github.com/repos/$REPO/releases/latest"
    private const val KONTROL_ARALIGI = 6 * 3600 * 1000L

    private fun p(c: Context) = c.getSharedPreferences("guncelleme", Context.MODE_PRIVATE)

    fun mevcutKod(c: Context): Int {
        val pi = c.packageManager.getPackageInfo(c.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode.toInt() else @Suppress("DEPRECATION") pi.versionCode
    }

    /** Açılışta otomatik kontrol zamanı geldi mi (6 saatte bir). */
    fun kontrolZamani(c: Context) =
        System.currentTimeMillis() - p(c).getLong("sonKontrol", 0) > KONTROL_ARALIGI

    /** Kullanıcı "sonra" dediyse aynı sürüm için açılışta tekrar sormayalım. */
    fun ertelendi(c: Context, kod: Int) = p(c).getInt("ertelenen", 0) == kod
    fun ertele(c: Context, kod: Int) = p(c).edit().putInt("ertelenen", kod).apply()

    /** İnternetten son sürümü okur. Daha yeni sürüm yoksa null. (Ana iş parçacığında çağırma.) */
    fun kontrolEt(c: Context): YeniSurum? {
        val con = URL(SON_SURUM).openConnection() as HttpURLConnection
        val metin = try {
            con.connectTimeout = 15_000
            con.readTimeout = 20_000
            con.setRequestProperty("Accept", "application/vnd.github+json")
            when (val kod = con.responseCode) {
                404 -> return null.also { p(c).edit().putLong("sonKontrol", System.currentTimeMillis()).apply() }
                in 400..599 -> throw IOException("GitHub yanıt vermedi ($kod)")
            }
            con.inputStream.bufferedReader().use { it.readText() }
        } finally {
            con.disconnect()
        }
        p(c).edit().putLong("sonKontrol", System.currentTimeMillis()).apply()

        val j = JSONObject(metin)
        val kod = j.optString("tag_name").removePrefix("v").toIntOrNull() ?: return null
        if (kod <= mevcutKod(c)) return null
        val varliklar = j.optJSONArray("assets") ?: return null
        for (i in 0 until varliklar.length()) {
            val a = varliklar.getJSONObject(i)
            if (a.optString("name").endsWith(".apk")) {
                return YeniSurum(
                    kod = kod,
                    ad = j.optString("name").ifBlank { "Sürüm $kod" },
                    notlar = j.optString("body").trim(),
                    apkAdresi = a.getString("browser_download_url"),
                    boyut = a.optLong("size")
                )
            }
        }
        return null
    }

    private fun apkDosyasi(c: Context) = File(File(c.cacheDir, "guncelleme").apply { mkdirs() }, "SaglikTakip.apk")

    /** APK'yı indirir; ilerleme 0..1 arası bildirilir. (Ana iş parçacığında çağırma.) */
    fun indir(c: Context, s: YeniSurum, ilerleme: (Float) -> Unit): File {
        val hedef = apkDosyasi(c)
        var adres = s.apkAdresi
        var con: HttpURLConnection
        var yonlendirme = 0
        while (true) {
            con = URL(adres).openConnection() as HttpURLConnection
            con.instanceFollowRedirects = false
            con.connectTimeout = 15_000
            con.readTimeout = 30_000
            val kod = con.responseCode
            if (kod in 300..399 && yonlendirme < 5) {
                adres = con.getHeaderField("Location") ?: throw IOException("İndirme adresi bulunamadı")
                con.disconnect()
                yonlendirme++
                continue
            }
            if (kod >= 400) throw IOException("İndirilemedi ($kod)")
            break
        }
        try {
            val toplam = con.contentLengthLong.takeIf { it > 0 } ?: s.boyut
            var inen = 0L
            con.inputStream.use { giris ->
                hedef.outputStream().use { cikis ->
                    val tampon = ByteArray(64 * 1024)
                    while (true) {
                        val n = giris.read(tampon)
                        if (n < 0) break
                        cikis.write(tampon, 0, n)
                        inen += n
                        if (toplam > 0) ilerleme((inen.toFloat() / toplam).coerceIn(0f, 1f))
                    }
                }
            }
        } finally {
            con.disconnect()
        }
        return hedef
    }

    /** Android 8+ "bilinmeyen uygulamaları yükle" izni var mı. */
    fun kurulumIzniVar(c: Context) =
        Build.VERSION.SDK_INT < 26 || c.packageManager.canRequestPackageInstalls()

    fun kurulumIzniEkrani(c: Context) {
        c.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** Android'in kurulum ekranını açar; kullanıcı "Güncelle"ye dokununca kurulur. */
    fun kur(c: Context, apk: File) {
        val uri = FileProvider.getUriForFile(c, "${c.packageName}.dosyalar", apk)
        c.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
