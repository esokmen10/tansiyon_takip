package com.efe.tansiyon

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class Olcum(
    val id: Long,
    val profilId: Long,
    val zaman: Long,
    val buyuk: Int,
    val kucuk: Int,
    val nabiz: Int?,
    val aciklama: String
)

data class Profil(
    val id: Long,
    val ad: String,
    val renk: Int
)

class Db(context: Context) : SQLiteOpenHelper(context, "tansiyon.db", null, 2) {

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
        surum2(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) surum2(db)
    }

    /** v2: profiller. Eski ölçümlerin hepsi ilk profile ("Ben") aktarılır. */
    private fun surum2(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE profil (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "ad TEXT NOT NULL, " +
                "renk INTEGER NOT NULL DEFAULT 0)"
        )
        db.execSQL("INSERT INTO profil (id, ad, renk) VALUES (1, 'Ben', 0)")
        db.execSQL("ALTER TABLE olcum ADD COLUMN profil_id INTEGER NOT NULL DEFAULT 1")
        db.execSQL("CREATE INDEX olcum_profil_zaman ON olcum (profil_id, zaman)")
    }

    // ---------- Profiller ----------

    fun profiller(): List<Profil> {
        val liste = mutableListOf<Profil>()
        readableDatabase.rawQuery("SELECT id, ad, renk FROM profil ORDER BY id", null).use { c ->
            while (c.moveToNext()) liste += Profil(c.getLong(0), c.getString(1), c.getInt(2))
        }
        return liste
    }

    fun profilEkle(ad: String, renk: Int): Long {
        val v = ContentValues().apply { put("ad", ad); put("renk", renk) }
        return writableDatabase.insert("profil", null, v)
    }

    fun profilGuncelle(id: Long, ad: String, renk: Int) {
        val v = ContentValues().apply { put("ad", ad); put("renk", renk) }
        writableDatabase.update("profil", v, "id=?", arrayOf(id.toString()))
    }

    /** Profili ve ona ait tüm ölçümleri siler. */
    fun profilSil(id: Long) {
        val w = writableDatabase
        w.beginTransaction()
        try {
            w.delete("olcum", "profil_id=?", arrayOf(id.toString()))
            w.delete("profil", "id=?", arrayOf(id.toString()))
            w.setTransactionSuccessful()
        } finally {
            w.endTransaction()
        }
    }

    fun olcumSayisi(profilId: Long): Int =
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM olcum WHERE profil_id=?", arrayOf(profilId.toString())
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }

    // ---------- Ölçümler ----------

    private fun degerler(profilId: Long, zaman: Long, buyuk: Int, kucuk: Int, nabiz: Int?, aciklama: String) =
        ContentValues().apply {
            put("profil_id", profilId)
            put("zaman", zaman)
            put("buyuk", buyuk)
            put("kucuk", kucuk)
            if (nabiz != null) put("nabiz", nabiz) else putNull("nabiz")
            put("aciklama", aciklama)
        }

    fun ekle(profilId: Long, zaman: Long, buyuk: Int, kucuk: Int, nabiz: Int?, aciklama: String): Long =
        writableDatabase.insert("olcum", null, degerler(profilId, zaman, buyuk, kucuk, nabiz, aciklama))

    fun guncelle(id: Long, profilId: Long, zaman: Long, buyuk: Int, kucuk: Int, nabiz: Int?, aciklama: String) {
        writableDatabase.update(
            "olcum", degerler(profilId, zaman, buyuk, kucuk, nabiz, aciklama),
            "id=?", arrayOf(id.toString())
        )
    }

    fun sil(id: Long) {
        writableDatabase.delete("olcum", "id=?", arrayOf(id.toString()))
    }

    /** Bir profilin ölçümleri, en yeni en üstte. */
    fun hepsi(profilId: Long): List<Olcum> {
        val liste = mutableListOf<Olcum>()
        readableDatabase.rawQuery(
            "SELECT id, profil_id, zaman, buyuk, kucuk, nabiz, aciklama FROM olcum " +
                "WHERE profil_id=? ORDER BY zaman DESC",
            arrayOf(profilId.toString())
        ).use { c ->
            while (c.moveToNext()) {
                liste += Olcum(
                    id = c.getLong(0),
                    profilId = c.getLong(1),
                    zaman = c.getLong(2),
                    buyuk = c.getInt(3),
                    kucuk = c.getInt(4),
                    nabiz = if (c.isNull(5)) null else c.getInt(5),
                    aciklama = c.getString(6) ?: ""
                )
            }
        }
        return liste
    }
}
