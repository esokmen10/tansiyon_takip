package com.efe.tansiyon

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

data class Olcum(
    val id: Long,
    val zaman: Long,
    val buyuk: Int,
    val kucuk: Int,
    val nabiz: Int?,
    val aciklama: String
)

/**
 * saatler: günün dakikası olarak (08:30 -> 510).
 * baslangic / bitis: "yyyy-MM-dd". bitis doluysa ilaç o günden itibaren kullanılmıyor.
 */
data class Ilac(
    val id: Long,
    val ad: String,
    val adet: String,
    val saatler: List<Int>,
    val baslangic: String,
    val bitis: String?,
    val aciklama: String,
    /** Haftanın günleri (1 = Pazartesi … 7 = Pazar). Boşsa her gün. */
    val gunler: Set<Int> = emptySet()
) {
    val herGun get() = gunler.isEmpty() || gunler.size == 7

    fun gununde(tarih: String): Boolean {
        if (baslangic > tarih || (bitis != null && tarih >= bitis)) return false
        if (herGun) return true
        return LocalDate.parse(tarih).dayOfWeek.value in gunler
    }
}

data class DozKaydi(
    val ilacId: Long,
    val tarih: String,
    val dakika: Int,
    val zaman: Long
)

class Db(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "tansiyon.db", null, 3) {

    private val uygulama = context.applicationContext

    /** Her yazmadan sonra: Drive bağlıysa otomatik yedeği tetikler. */
    private fun degisti() = DriveYedek.degisti(uygulama)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE olcum (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "zaman INTEGER NOT NULL, " +
                "buyuk INTEGER NOT NULL, " +
                "kucuk INTEGER NOT NULL, " +
                "nabiz INTEGER, " +
                "aciklama TEXT NOT NULL DEFAULT '')"
        )
        ilacTablolari(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) ilacTablolari(db)
        else if (oldVersion < 3) db.execSQL("ALTER TABLE ilac ADD COLUMN gunler TEXT NOT NULL DEFAULT ''")
    }

    private fun ilacTablolari(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE ilac (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "ad TEXT NOT NULL, " +
                "adet TEXT NOT NULL DEFAULT '1', " +
                "saatler TEXT NOT NULL, " +
                "baslangic TEXT NOT NULL, " +
                "bitis TEXT, " +
                "aciklama TEXT NOT NULL DEFAULT '', " +
                "gunler TEXT NOT NULL DEFAULT '')"
        )
        db.execSQL(
            "CREATE TABLE doz (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "ilac_id INTEGER NOT NULL, " +
                "tarih TEXT NOT NULL, " +
                "dakika INTEGER NOT NULL, " +
                "zaman INTEGER NOT NULL, " +
                "UNIQUE(ilac_id, tarih, dakika))"
        )
    }

    // ---------- Tansiyon ----------

    fun ekle(zaman: Long, buyuk: Int, kucuk: Int, nabiz: Int?, aciklama: String): Long {
        val v = ContentValues().apply {
            put("zaman", zaman)
            put("buyuk", buyuk)
            put("kucuk", kucuk)
            if (nabiz != null) put("nabiz", nabiz) else putNull("nabiz")
            put("aciklama", aciklama)
        }
        val id = writableDatabase.insert("olcum", null, v)
        degisti()
        return id
    }

    fun sil(id: Long) {
        writableDatabase.delete("olcum", "id=?", arrayOf(id.toString()))
        degisti()
    }

    fun hepsi(): List<Olcum> {
        val liste = mutableListOf<Olcum>()
        readableDatabase.rawQuery(
            "SELECT id, zaman, buyuk, kucuk, nabiz, aciklama FROM olcum ORDER BY zaman DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                liste += Olcum(
                    id = c.getLong(0),
                    zaman = c.getLong(1),
                    buyuk = c.getInt(2),
                    kucuk = c.getInt(3),
                    nabiz = if (c.isNull(4)) null else c.getInt(4),
                    aciklama = c.getString(5) ?: ""
                )
            }
        }
        return liste
    }

    // ---------- İlaçlar ----------

    fun ilaclar(): List<Ilac> {
        val liste = mutableListOf<Ilac>()
        readableDatabase.rawQuery(
            "SELECT id, ad, adet, saatler, baslangic, bitis, aciklama, gunler FROM ilac ORDER BY ad COLLATE NOCASE",
            null
        ).use { c ->
            while (c.moveToNext()) {
                liste += Ilac(
                    id = c.getLong(0),
                    ad = c.getString(1),
                    adet = c.getString(2),
                    saatler = c.getString(3).split(',').mapNotNull { it.trim().toIntOrNull() }.distinct().sorted(),
                    baslangic = c.getString(4),
                    bitis = if (c.isNull(5)) null else c.getString(5),
                    aciklama = c.getString(6) ?: "",
                    gunler = gunlerOku(c.getString(7))
                )
            }
        }
        return liste
    }

    private fun gunlerOku(s: String?): Set<Int> =
        s.orEmpty().split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..7 }.toSet()

    fun ilacKaydet(id: Long?, ad: String, adet: String, saatler: List<Int>, aciklama: String, gunler: Set<Int>) {
        val v = ContentValues().apply {
            put("gunler", if (gunler.size == 7) "" else gunler.sorted().joinToString(","))
            put("ad", ad)
            put("adet", adet)
            put("saatler", saatler.distinct().sorted().joinToString(","))
            put("aciklama", aciklama)
        }
        if (id == null) {
            v.put("baslangic", LocalDate.now().toString())
            writableDatabase.insert("ilac", null, v)
        } else {
            writableDatabase.update("ilac", v, "id=?", arrayOf(id.toString()))
        }
        degisti()
    }

    /** Geçmiş kayıtlar korunur; ilaç bugünden itibaren listeden ve hatırlatmalardan çıkar. */
    fun ilacSil(ilac: Ilac) {
        val bugun = LocalDate.now().toString()
        if (ilac.baslangic >= bugun) {
            writableDatabase.delete("ilac", "id=?", arrayOf(ilac.id.toString()))
            writableDatabase.delete("doz", "ilac_id=?", arrayOf(ilac.id.toString()))
        } else {
            val v = ContentValues().apply { put("bitis", bugun) }
            writableDatabase.update("ilac", v, "id=?", arrayOf(ilac.id.toString()))
        }
        degisti()
    }

    fun dozAlindi(ilacId: Long, tarih: String, dakika: Int, zaman: Long = System.currentTimeMillis()) {
        val v = ContentValues().apply {
            put("ilac_id", ilacId)
            put("tarih", tarih)
            put("dakika", dakika)
            put("zaman", zaman)
        }
        writableDatabase.insertWithOnConflict("doz", null, v, SQLiteDatabase.CONFLICT_IGNORE)
        degisti()
    }

    fun dozGeriAl(ilacId: Long, tarih: String, dakika: Int) {
        writableDatabase.delete(
            "doz", "ilac_id=? AND tarih=? AND dakika=?",
            arrayOf(ilacId.toString(), tarih, dakika.toString())
        )
        degisti()
    }

    /** basTarih ve sonTarih dahil. */
    fun dozlar(basTarih: String, sonTarih: String): List<DozKaydi> {
        val liste = mutableListOf<DozKaydi>()
        readableDatabase.rawQuery(
            "SELECT ilac_id, tarih, dakika, zaman FROM doz WHERE tarih >= ? AND tarih <= ?",
            arrayOf(basTarih, sonTarih)
        ).use { c ->
            while (c.moveToNext()) {
                liste += DozKaydi(c.getLong(0), c.getString(1), c.getInt(2), c.getLong(3))
            }
        }
        return liste
    }

    // ---------- Yedek (Drive) ----------

    private val AYAR_ANAHTARLARI = listOf("aktif0", "saat0", "dk0", "aktif1", "saat1", "dk1", "temaModu", "temaRengi")

    fun disaAktar(c: Context): JSONObject {
        val j = JSONObject()
        j.put("format", 1)
        j.put("uygulama", "Sağlık Takip")
        j.put("olusturma", System.currentTimeMillis())
        j.put("olcumler", JSONArray().apply {
            hepsi().forEach {
                put(JSONObject()
                    .put("zaman", it.zaman).put("buyuk", it.buyuk).put("kucuk", it.kucuk)
                    .put("nabiz", it.nabiz ?: JSONObject.NULL).put("aciklama", it.aciklama))
            }
        })
        j.put("ilaclar", JSONArray().apply {
            ilaclar().forEach {
                put(JSONObject()
                    .put("id", it.id).put("ad", it.ad).put("adet", it.adet)
                    .put("saatler", it.saatler.joinToString(","))
                    .put("baslangic", it.baslangic).put("bitis", it.bitis ?: JSONObject.NULL)
                    .put("aciklama", it.aciklama)
                    .put("gunler", it.gunler.sorted().joinToString(",")))
            }
        })
        j.put("dozlar", JSONArray().apply {
            readableDatabase.rawQuery("SELECT ilac_id, tarih, dakika, zaman FROM doz", null).use { cr ->
                while (cr.moveToNext()) {
                    put(JSONObject().put("ilac_id", cr.getLong(0)).put("tarih", cr.getString(1))
                        .put("dakika", cr.getInt(2)).put("zaman", cr.getLong(3)))
                }
            }
        })
        val prefs = c.getSharedPreferences("ayarlar", Context.MODE_PRIVATE).all
        j.put("ayarlar", JSONObject().apply {
            AYAR_ANAHTARLARI.forEach { k -> prefs[k]?.let { put(k, it) } }
        })
        return j
    }

    /** Telefondaki tüm kayıtları silip yedektekileri yazar. */
    fun iceAktar(c: Context, j: JSONObject) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("olcum", null, null)
            db.delete("ilac", null, null)
            db.delete("doz", null, null)
            j.optJSONArray("olcumler")?.let { a ->
                for (i in 0 until a.length()) {
                    val o = a.getJSONObject(i)
                    db.insert("olcum", null, ContentValues().apply {
                        put("zaman", o.getLong("zaman")); put("buyuk", o.getInt("buyuk")); put("kucuk", o.getInt("kucuk"))
                        if (o.isNull("nabiz")) putNull("nabiz") else put("nabiz", o.getInt("nabiz"))
                        put("aciklama", o.optString("aciklama", ""))
                    })
                }
            }
            j.optJSONArray("ilaclar")?.let { a ->
                for (i in 0 until a.length()) {
                    val o = a.getJSONObject(i)
                    db.insert("ilac", null, ContentValues().apply {
                        put("id", o.getLong("id")); put("ad", o.getString("ad")); put("adet", o.optString("adet", "1"))
                        put("saatler", o.getString("saatler")); put("baslangic", o.getString("baslangic"))
                        if (o.isNull("bitis")) putNull("bitis") else put("bitis", o.getString("bitis"))
                        put("aciklama", o.optString("aciklama", ""))
                        put("gunler", o.optString("gunler", ""))
                    })
                }
            }
            j.optJSONArray("dozlar")?.let { a ->
                for (i in 0 until a.length()) {
                    val o = a.getJSONObject(i)
                    db.insertWithOnConflict("doz", null, ContentValues().apply {
                        put("ilac_id", o.getLong("ilac_id")); put("tarih", o.getString("tarih"))
                        put("dakika", o.getInt("dakika")); put("zaman", o.getLong("zaman"))
                    }, SQLiteDatabase.CONFLICT_IGNORE)
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        j.optJSONObject("ayarlar")?.let { a ->
            val e = c.getSharedPreferences("ayarlar", Context.MODE_PRIVATE).edit()
            AYAR_ANAHTARLARI.forEach { k ->
                if (a.has(k)) when (val v = a.get(k)) {
                    is Boolean -> e.putBoolean(k, v)
                    is Int -> e.putInt(k, v)
                    is Long -> e.putInt(k, v.toInt())
                    is Number -> e.putInt(k, v.toInt())
                }
            }
            e.apply()
        }
    }
}
