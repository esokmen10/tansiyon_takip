package com.efe.tansiyon

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class DriveHatasi(val kod: Int, mesaj: String) : Exception(mesaj)

data class DriveKlasor(val id: String, val ad: String)

data class YedekBilgisi(val dosyaId: String, val degisiklik: String, val olcum: Int, val ilac: Int)

/**
 * Kullanıcının kendi Google Drive'ında, kendi seçtiği klasöre JSON yedek.
 * Veri her değiştiğinde (kısa bir gecikmeyle) WorkManager ile otomatik yedeklenir.
 */
object DriveYedek {
    const val DOSYA_ADI = "saglik_takip_yedek.json"
    private const val KAPSAM = "https://www.googleapis.com/auth/drive"
    private const val API = "https://www.googleapis.com/drive/v3"
    private const val YUKLE = "https://www.googleapis.com/upload/drive/v3"
    private const val KLASOR_TURU = "application/vnd.google-apps.folder"
    private const val IS_ADI = "drive_yedek"

    // ---------- Ayarlar ----------

    private fun p(c: Context) = c.getSharedPreferences("drive", Context.MODE_PRIVATE)

    fun bagli(c: Context) = p(c).getString("klasorId", null) != null
    fun eposta(c: Context) = p(c).getString("eposta", null)
    fun klasorYolu(c: Context) = p(c).getString("klasorYolu", null)
    fun klasorId(c: Context) = p(c).getString("klasorId", null)
    fun sonYedek(c: Context) = p(c).getLong("sonYedek", 0L)
    fun hata(c: Context) = p(c).getString("hata", null)

    fun baglantiKaydet(c: Context, eposta: String, klasor: DriveKlasor, yol: String) {
        p(c).edit()
            .putString("eposta", eposta)
            .putString("klasorId", klasor.id)
            .putString("klasorYolu", yol)
            .remove("hata")
            .apply()
    }

    fun baglantiyiKes(c: Context) {
        WorkManager.getInstance(c).cancelUniqueWork(IS_ADI)
        p(c).edit().clear().apply()
    }

    fun hataYaz(c: Context, mesaj: String?) {
        p(c).edit().apply { if (mesaj == null) remove("hata") else putString("hata", mesaj) }.apply()
    }

    // ---------- Yetki ----------

    fun yetkiIstegi(): AuthorizationRequest =
        AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(KAPSAM))).build()

    /** Arka planda, ekran göstermeden token. Kullanıcının yeniden onayı gerekiyorsa null. */
    fun sessizToken(c: Context): String? {
        val r = Tasks.await(Identity.getAuthorizationClient(c).authorize(yetkiIstegi()), 30, TimeUnit.SECONDS)
        return if (r.hasResolution()) null else r.accessToken
    }

    // ---------- Otomatik yedek ----------

    /** Veri değişince çağrılır; art arda değişikliklerde tek yedek alınsın diye 20 sn bekler. */
    fun degisti(c: Context) {
        if (!bagli(c)) return
        val is_ = OneTimeWorkRequestBuilder<YedekWorker>()
            .setInitialDelay(20, TimeUnit.SECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(c).enqueueUniqueWork(IS_ADI, ExistingWorkPolicy.REPLACE, is_)
    }

    // ---------- HTTP ----------

    private fun cagir(
        token: String, yontem: String, adres: String,
        govde: ByteArray? = null, icerikTuru: String? = null
    ): String {
        val con = URL(adres).openConnection() as HttpURLConnection
        try {
            con.connectTimeout = 20_000
            con.readTimeout = 30_000
            if (yontem == "PATCH") {
                con.requestMethod = "POST"
                con.setRequestProperty("X-HTTP-Method-Override", "PATCH")
            } else {
                con.requestMethod = yontem
            }
            con.setRequestProperty("Authorization", "Bearer $token")
            if (govde != null) {
                con.doOutput = true
                con.setRequestProperty("Content-Type", icerikTuru ?: "application/json; charset=UTF-8")
                con.outputStream.use { it.write(govde) }
            }
            val kod = con.responseCode
            if (kod >= 400) {
                val hata = con.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val mesaj = try {
                    JSONObject(hata).getJSONObject("error").optString("message", hata)
                } catch (e: Exception) { hata }
                throw DriveHatasi(kod, "Drive hatası ($kod): $mesaj")
            }
            return con.inputStream.bufferedReader().use { it.readText() }
        } finally {
            con.disconnect()
        }
    }

    private fun q(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun tirnak(s: String) = s.replace("\\", "\\\\").replace("'", "\\'")

    // ---------- Drive işlemleri ----------

    fun hesapEpostasi(token: String): String {
        val j = JSONObject(cagir(token, "GET", "$API/about?fields=user(emailAddress)"))
        return j.getJSONObject("user").optString("emailAddress", "?")
    }

    fun klasorler(token: String, ustId: String): List<DriveKlasor> {
        val sorgu = "'${tirnak(ustId)}' in parents and mimeType='$KLASOR_TURU' and trashed=false"
        val j = JSONObject(
            cagir(token, "GET", "$API/files?q=${q(sorgu)}&fields=${q("files(id,name)")}&orderBy=name&pageSize=500")
        )
        val dizi = j.getJSONArray("files")
        return (0 until dizi.length()).map {
            val o = dizi.getJSONObject(it)
            DriveKlasor(o.getString("id"), o.getString("name"))
        }
    }

    fun klasorOlustur(token: String, ustId: String, ad: String): DriveKlasor {
        val meta = JSONObject()
            .put("name", ad)
            .put("mimeType", KLASOR_TURU)
            .put("parents", org.json.JSONArray().put(ustId))
        val j = JSONObject(cagir(token, "POST", "$API/files?fields=id,name", meta.toString().toByteArray()))
        return DriveKlasor(j.getString("id"), j.getString("name"))
    }

    private fun yedekDosyasi(token: String, klasorId: String): Pair<String, String>? {
        val sorgu = "name='$DOSYA_ADI' and '${tirnak(klasorId)}' in parents and trashed=false"
        val j = JSONObject(
            cagir(token, "GET", "$API/files?q=${q(sorgu)}&fields=${q("files(id,modifiedTime)")}&orderBy=modifiedTime desc")
        )
        val dizi = j.getJSONArray("files")
        if (dizi.length() == 0) return null
        val o = dizi.getJSONObject(0)
        return o.getString("id") to o.optString("modifiedTime")
    }

    fun yedekBilgisi(token: String, klasorId: String): YedekBilgisi? {
        val (id, zaman) = yedekDosyasi(token, klasorId) ?: return null
        val j = JSONObject(cagir(token, "GET", "$API/files/$id?alt=media"))
        return YedekBilgisi(
            id, zaman,
            j.optJSONArray("olcumler")?.length() ?: 0,
            j.optJSONArray("ilaclar")?.length() ?: 0
        )
    }

    /** Telefondaki verileri seçili klasördeki yedek dosyasına yazar (yoksa oluşturur). */
    fun yedekle(c: Context, token: String) {
        val klasorId = klasorId(c) ?: throw IllegalStateException("Yedek klasörü seçilmedi")
        val veri = Db(c).disaAktar(c).toString().toByteArray()
        val sinir = "saglik${System.currentTimeMillis()}"
        val mevcut = yedekDosyasi(token, klasorId)
        val meta = if (mevcut == null) {
            JSONObject().put("name", DOSYA_ADI).put("parents", org.json.JSONArray().put(klasorId))
        } else JSONObject()
        val govde = buildString {
            append("--$sinir\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n")
            append(meta.toString())
            append("\r\n--$sinir\r\nContent-Type: application/json\r\n\r\n")
        }.toByteArray() + veri + "\r\n--$sinir--".toByteArray()
        val tur = "multipart/related; boundary=$sinir"
        if (mevcut == null) {
            cagir(token, "POST", "$YUKLE/files?uploadType=multipart&fields=id", govde, tur)
        } else {
            cagir(token, "PATCH", "$YUKLE/files/${mevcut.first}?uploadType=multipart&fields=id", govde, tur)
        }
        p(c).edit().putLong("sonYedek", System.currentTimeMillis()).remove("hata").apply()
    }

    /** Seçili klasördeki yedeği telefona geri yükler (telefondaki verilerin yerine geçer). */
    fun geriYukle(c: Context, token: String) {
        val klasorId = klasorId(c) ?: throw IllegalStateException("Yedek klasörü seçilmedi")
        val (id, _) = yedekDosyasi(token, klasorId) ?: throw IOException("Bu klasörde yedek bulunamadı")
        val j = JSONObject(cagir(token, "GET", "$API/files/$id?alt=media"))
        Db(c).iceAktar(c, j)
        Hatirlatici.hepsiniPlanla(c)
        IlacHatirlatici.planla(c)
        p(c).edit().putLong("sonYedek", System.currentTimeMillis()).remove("hata").apply()
    }
}

class YedekWorker(c: Context, p: WorkerParameters) : Worker(c, p) {
    override fun doWork(): Result {
        val c = applicationContext
        if (!DriveYedek.bagli(c)) return Result.success()
        return try {
            val token = DriveYedek.sessizToken(c)
            if (token == null) {
                DriveYedek.hataYaz(c, "Google bağlantısının yenilenmesi gerekiyor. Ayarlar > Google Drive'dan \"Şimdi yedekle\"ye dokun.")
                return Result.failure()
            }
            DriveYedek.yedekle(c, token)
            Result.success()
        } catch (e: IOException) {
            if (runAttemptCount < 5) Result.retry()
            else { DriveYedek.hataYaz(c, "Yedeklenemedi: internet bağlantısı yok."); Result.failure() }
        } catch (e: Exception) {
            DriveYedek.hataYaz(c, "Yedeklenemedi: ${e.message}")
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}
