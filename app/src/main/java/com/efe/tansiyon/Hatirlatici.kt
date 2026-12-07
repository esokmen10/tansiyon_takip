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
import java.util.Calendar

/** slot 0 = sabah, slot 1 = akşam */
object Hatirlatici {
    const val KANAL = "tansiyon_hatirlatma"

    data class Ayar(val aktif: Boolean, val saat: Int, val dakika: Int)

    private fun prefs(c: Context) = c.getSharedPreferences("ayarlar", Context.MODE_PRIVATE)

    fun oku(c: Context, slot: Int): Ayar {
        val p = prefs(c)
        val varsayilanSaat = if (slot == 0) 8 else 20
        return Ayar(
            p.getBoolean("aktif$slot", true),
            p.getInt("saat$slot", varsayilanSaat),
            p.getInt("dk$slot", 0)
        )
    }

    fun kaydet(c: Context, slot: Int, a: Ayar) {
        prefs(c).edit()
            .putBoolean("aktif$slot", a.aktif)
            .putInt("saat$slot", a.saat)
            .putInt("dk$slot", a.dakika)
            .apply()
        planla(c, slot)
    }

    fun hepsiniPlanla(c: Context) {
        planla(c, 0)
        planla(c, 1)
    }

    private fun pending(c: Context, slot: Int): PendingIntent {
        val i = Intent(c, ReminderReceiver::class.java).putExtra("slot", slot)
        return PendingIntent.getBroadcast(
            c, 100 + slot, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun tamZamanliIzinVar(c: Context): Boolean {
        val am = c.getSystemService(AlarmManager::class.java)
        return Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
    }

    fun planla(c: Context, slot: Int) {
        val am = c.getSystemService(AlarmManager::class.java)
        val pi = pending(c, slot)
        am.cancel(pi)
        val a = oku(c, slot)
        if (!a.aktif) return

        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, a.saat)
            set(Calendar.MINUTE, a.dakika)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis() + 1000) add(Calendar.DAY_OF_YEAR, 1)
        }
        val t = cal.timeInMillis
        if (tamZamanliIzinVar(c)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi)
        } else {
            am.setWindow(AlarmManager.RTC_WAKEUP, t, 10 * 60 * 1000L, pi)
        }
    }

    fun kanalOlustur(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(KANAL, "Tansiyon hatırlatmaları", NotificationManager.IMPORTANCE_HIGH)
        )
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val slot = intent.getIntExtra("slot", 0)
        Hatirlatici.kanalOlustur(context)

        val ac = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("yeniKayit", true)
        }
        val pi = PendingIntent.getActivity(
            context, 200 + slot, ac,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val baslik = if (slot == 0) "Sabah tansiyon ölçümü" else "Akşam tansiyon ölçümü"
        val bildirim = NotificationCompat.Builder(context, Hatirlatici.KANAL)
            .setSmallIcon(R.drawable.ic_stat_heart)
            .setContentTitle(baslik)
            .setContentText("Tansiyonunu ölçüp kaydetmeyi unutma.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()

        val izinli = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (izinli) NotificationManagerCompat.from(context).notify(300 + slot, bildirim)

        // Ertesi gün için yeniden kur
        Hatirlatici.planla(context, slot)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Hatirlatici.hepsiniPlanla(context)
        IlacHatirlatici.planla(context)
    }
}
