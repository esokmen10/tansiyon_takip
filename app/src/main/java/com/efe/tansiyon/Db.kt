package com.efe.tansiyon

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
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
    val aciklama: String
) {
    fun gununde(tarih: String) = baslangic <= tarih && (bitis == null || tarih < bitis)
}

data class DozKaydi(
    val ilacId: Long,
    val tarih: String,
    val dakika: Int,
    val zaman: Long
)

class Db(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "tansiyon.db", null, 2) {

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
                "aciklama TEXT NOT NULL DEFAULT '')"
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
        return writableDatabase.insert("olcum", null, v)
    }

    fun sil(id: Long) {
        writableDatabase.delete("olcum", "id=?", arrayOf(id.toString()))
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
            "SELECT id, ad, adet, saatler, baslangic, bitis, aciklama FROM ilac ORDER BY ad COLLATE NOCASE",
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
                    aciklama = c.getString(6) ?: ""
                )
            }
        }
        return liste
    }

    fun ilacKaydet(id: Long?, ad: String, adet: String, saatler: List<Int>, aciklama: String) {
        val v = ContentValues().apply {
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
    }

    fun dozAlindi(ilacId: Long, tarih: String, dakika: Int) {
        val v = ContentValues().apply {
            put("ilac_id", ilacId)
            put("tarih", tarih)
            put("dakika", dakika)
            put("zaman", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("doz", null, v, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun dozGeriAl(ilacId: Long, tarih: String, dakika: Int) {
        writableDatabase.delete(
            "doz", "ilac_id=? AND tarih=? AND dakika=?",
            arrayOf(ilacId.toString(), tarih, dakika.toString())
        )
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
}
