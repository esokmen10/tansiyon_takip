package com.efe.tansiyon

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * İlaç bildirimleri. Tüm ilaçların saatleri tek listede toplanır; her farklı saat için
 * tek bildirim gider (aynı saatteki ilaçlar aynı bildirimde listelenir).
 * Her seferinde yalnızca sıradaki saat kurulur; bildirim gelince bir sonraki kurulur.
 * Telefon yeniden başlarsa BootReceiver tekrar kurar.
 */
object IlacHatirlatici {
    const val KANAL = "ilac_hatirlatma"
    const val EXTRA_TARIH = "tarih"
    const val EXTRA_DAKIKA = "dakika"
    const val EXTRA_ERTELEME = "erteleme"
    const val AKSIYON_ALDIM = "com.efe.tansiyon.ILAC_ALDIM"
    const val AKSIYON_ERTELE = "com.efe.tansiyon.ILAC_ERTELE"
    const val ERTELEME_DK = 10

    fun kanalOlustur(c: Context) {
        c.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(KANAL, "İlaç hatırlatmaları", NotificationManager.IMPORTANCE_HIGH)
        )
    }

    fun bildirimId(dakika: Int) = 1000 + dakika

    private const val BAYRAK = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    private fun anaPending(c: Context, tarih: String = "", dakika: Int = -1): PendingIntent {
        val i = Intent(c, IlacReceiver::class.java)
            .putExtra(EXTRA_TARIH, tarih)
            .putExtra(EXTRA_DAKIKA, dakika)
        return PendingIntent.getBroadcast(c, 500, i, BAYRAK)
    }

    private fun millis(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun kur(c: Context, zaman: Long, pi: PendingIntent) {
        val am = c.getSystemService(AlarmManager::class.java)
        if (Hatirlatici.tamZamanliIzinVar(c)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, zaman, pi)
        } else {
            am.setWindow(AlarmManager.RTC_WAKEUP, zaman, 10 * 60 * 1000L, pi)
        }
    }

    /** Sıradaki ilaç saatini kurar. İlaç eklenince/değişince/silinince çağrılır. */
    fun planla(c: Context) {
        c.getSystemService(AlarmManager::class.java).cancel(anaPending(c))
        val ilaclar = Db(c).ilaclar()
        val simdi = LocalDateTime.now()
        for (gun in 0L..7L) {  // haftalık ilaçlar için bir hafta ileriye bak
            val tarih = LocalDate.now().plusDays(gun)
            val ts = tarih.toString()
            val dakikalar = ilaclar.filter { it.gununde(ts) }.flatMap { it.saatler }.distinct().sorted()
            for (dk in dakikalar) {
                val zaman = tarih.atTime(dk / 60, dk % 60)
                if (zaman.isAfter(simdi)) {
                    kur(c, millis(zaman), anaPending(c, ts, dk))
                    return
                }
            }
        }
    }

    fun slotIlaclari(c: Context, tarih: String, dakika: Int): Pair<List<Ilac>, Set<Long>> {
        val db = Db(c)
        val ilaclar = db.ilaclar().filter { it.gununde(tarih) && dakika in it.saatler }
        val alinan = db.dozlar(tarih, tarih).filter { it.dakika == dakika }.map { it.ilacId }.toSet()
        return ilaclar to alinan
    }

    fun bildir(c: Context, tarih: String, dakika: Int) {
        val (ilaclar, alinan) = slotIlaclari(c, tarih, dakika)
        val bekleyen = ilaclar.filter { it.id !in alinan }
        if (bekleyen.isEmpty()) return
        kanalOlustur(c)

        fun aksiyon(eylem: String, kod: Int): PendingIntent {
            val i = Intent(c, IlacAksiyonReceiver::class.java)
                .setAction(eylem)
                .putExtra(EXTRA_TARIH, tarih)
                .putExtra(EXTRA_DAKIKA, dakika)
            return PendingIntent.getBroadcast(c, kod + dakika, i, BAYRAK)
        }

        val ac = Intent(c, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("sekme", "bugun")
        }
        val acPi = PendingIntent.getActivity(c, 7000 + dakika, ac, BAYRAK)

        val satirlar = bekleyen.map { "• ${it.ad} – ${it.adet} adet" }
        val baslik = if (bekleyen.size == 1) "İlaç zamanı · ${dkMetin(dakika)}"
        else "${bekleyen.size} ilaç zamanı · ${dkMetin(dakika)}"

        val bildirim = NotificationCompat.Builder(c, KANAL)
            .setSmallIcon(R.drawable.ic_stat_heart)
            .setContentTitle(baslik)
            .setContentText(bekleyen.joinToString(", ") { it.ad })
            .setStyle(NotificationCompat.BigTextStyle().bigText(satirlar.joinToString("\n")))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(acPi)
            .setAutoCancel(true)
            .addAction(0, "Aldım", aksiyon(AKSIYON_ALDIM, 3000))
            .addAction(0, "$ERTELEME_DK dk ertele", aksiyon(AKSIYON_ERTELE, 5000))
            .build()

        val izinli = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (izinli) NotificationManagerCompat.from(c).notify(bildirimId(dakika), bildirim)
    }

    fun slotuAlindiIsaretle(c: Context, tarih: String, dakika: Int, zaman: Long = System.currentTimeMillis()) {
        val db = Db(c)
        slotIlaclari(c, tarih, dakika).first.forEach { db.dozAlindi(it.id, tarih, dakika, zaman) }
        NotificationManagerCompat.from(c).cancel(bildirimId(dakika))
    }

    /** Uygulama içinden tek ilaç işaretlenince, o saatteki hepsi alındıysa bildirimi kaldırır. */
    fun slotTamamsaBildirimiKaldir(c: Context, tarih: String, dakika: Int) {
        val (ilaclar, alinan) = slotIlaclari(c, tarih, dakika)
        if (ilaclar.all { it.id in alinan }) NotificationManagerCompat.from(c).cancel(bildirimId(dakika))
    }

    fun ertele(c: Context, tarih: String, dakika: Int) {
        val i = Intent(c, IlacReceiver::class.java)
            .putExtra(EXTRA_TARIH, tarih)
            .putExtra(EXTRA_DAKIKA, dakika)
            .putExtra(EXTRA_ERTELEME, true)
        val pi = PendingIntent.getBroadcast(c, 10000 + dakika, i, BAYRAK)
        kur(c, System.currentTimeMillis() + ERTELEME_DK * 60_000L, pi)
        NotificationManagerCompat.from(c).cancel(bildirimId(dakika))
    }
}

class IlacReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val tarih = intent.getStringExtra(IlacHatirlatici.EXTRA_TARIH).orEmpty()
        val dakika = intent.getIntExtra(IlacHatirlatici.EXTRA_DAKIKA, -1)
        if (tarih.isNotEmpty() && dakika >= 0) IlacHatirlatici.bildir(context, tarih, dakika)
        if (!intent.getBooleanExtra(IlacHatirlatici.EXTRA_ERTELEME, false)) {
            IlacHatirlatici.planla(context)
        }
    }
}

class IlacAksiyonReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val tarih = intent.getStringExtra(IlacHatirlatici.EXTRA_TARIH) ?: return
        val dakika = intent.getIntExtra(IlacHatirlatici.EXTRA_DAKIKA, -1)
        if (dakika < 0) return
        when (intent.action) {
            IlacHatirlatici.AKSIYON_ALDIM -> IlacHatirlatici.slotuAlindiIsaretle(context, tarih, dakika)
            IlacHatirlatici.AKSIYON_ERTELE -> IlacHatirlatici.ertele(context, tarih, dakika)
        }
    }
}
