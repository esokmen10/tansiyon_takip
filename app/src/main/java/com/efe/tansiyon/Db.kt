package com.efe.tansiyon

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class Olcum(
    val id: Long,
    val zaman: Long,
    val buyuk: Int,
    val kucuk: Int,
    val nabiz: Int?,
    val aciklama: String
)

class Db(context: Context) : SQLiteOpenHelper(context, "tansiyon.db", null, 1) {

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
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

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
}
