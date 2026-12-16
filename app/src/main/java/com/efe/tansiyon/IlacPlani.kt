package com.efe.tansiyon

import java.time.LocalDate
import java.time.LocalDateTime

enum class DozDurum { ALINDI, BEKLIYOR, ZAMANI_GELDI, KACIRILDI }

data class Doz(
    val ilac: Ilac,
    val tarih: LocalDate,
    val dakika: Int,
    val alinmaZamani: Long?
) {
    val alindi get() = alinmaZamani != null
}

data class GunOzeti(
    val tarih: LocalDate,
    val beklenen: Int,   // o gün (bugünse: şu ana kadar) zamanı geçmiş doz sayısı
    val alinan: Int,
    val kacirilan: Int,
    val toplam: Int      // o günün tüm dozları
)

fun dkMetin(dk: Int) = String.format(TR, "%02d:%02d", dk / 60, dk % 60)

object IlacPlani {
    /** Saati geçtikten bu kadar dakika sonra alınmayan doz "alınmadı" sayılır. */
    const val TOLERANS_DK = 60

    fun gunDozlari(ilaclar: List<Ilac>, kayitlar: List<DozKaydi>, tarih: LocalDate): List<Doz> {
        val ts = tarih.toString()
        val gunKayit = kayitlar.filter { it.tarih == ts }
        return ilaclar.filter { it.gununde(ts) }
            .flatMap { ilac ->
                ilac.saatler.map { dk ->
                    Doz(ilac, tarih, dk, gunKayit.firstOrNull { it.ilacId == ilac.id && it.dakika == dk }?.zaman)
                }
            }
            .sortedWith(compareBy<Doz>({ it.dakika }, { it.ilac.ad.lowercase(TR) }))
    }

    /**
     * Geçmiş bir gün sonradan "alındı" diye düzeltilirse alınma zamanı olarak dozun kendi saati yazılır;
     * bugün işaretlenirse şimdiki zaman.
     */
    fun alinmaZamani(tarih: LocalDate, dakika: Int): Long =
        if (tarih == LocalDate.now()) System.currentTimeMillis()
        else tarih.atTime(dakika / 60, dakika % 60).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun durum(d: Doz, simdi: LocalDateTime): DozDurum {
        if (d.alindi) return DozDurum.ALINDI
        val zaman = d.tarih.atTime(d.dakika / 60, d.dakika % 60)
        return when {
            simdi.isBefore(zaman) -> DozDurum.BEKLIYOR
            simdi.isBefore(zaman.plusMinutes(TOLERANS_DK.toLong())) -> DozDurum.ZAMANI_GELDI
            else -> DozDurum.KACIRILDI
        }
    }

    /** simdi'ye göre o günün durumu. Geçmiş günlerin tamamı "zamanı geçmiş" sayılır. */
    fun gunOzeti(ilaclar: List<Ilac>, kayitlar: List<DozKaydi>, tarih: LocalDate, simdi: LocalDateTime): GunOzeti {
        val dozlar = gunDozlari(ilaclar, kayitlar, tarih)
        val ts = tarih.toString()
        var beklenen = 0
        var alinan = 0
        var kacirilan = 0
        // İlaç bazında say: saat sonradan değiştirilmiş olsa bile o gün alınan doz sayısı esas alınır.
        dozlar.groupBy { it.ilac.id }.forEach { (ilacId, liste) ->
            val gecmis = liste.count { durum(it, simdi) == DozDurum.KACIRILDI || it.alindi }
            val alinanSayi = kayitlar.count { it.ilacId == ilacId && it.tarih == ts }.coerceAtMost(liste.size)
            beklenen += gecmis
            alinan += alinanSayi
            kacirilan += (gecmis - alinanSayi).coerceAtLeast(0)
        }
        return GunOzeti(tarih, beklenen, alinan, kacirilan, dozlar.size)
    }

    /** simdi dahil son 7 gün, eskiden yeniye. */
    fun haftalik(ilaclar: List<Ilac>, kayitlar: List<DozKaydi>, simdi: LocalDateTime): List<GunOzeti> {
        val bugun = simdi.toLocalDate()
        return (6 downTo 0).map { gunOzeti(ilaclar, kayitlar, bugun.minusDays(it.toLong()), simdi) }
    }

    fun ilacKacirma(ilac: Ilac, kayitlar: List<DozKaydi>, simdi: LocalDateTime): Int =
        haftalik(listOf(ilac), kayitlar, simdi).sumOf { it.kacirilan }
}
