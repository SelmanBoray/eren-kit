package dev.eren.ajanda.gozlem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "Kulis geçmişini sil"den (ve kaynağı yeniden açmaktan) sonra, o andan önceye ait hiçbir medya olayı ya da adı diske
 * düşmez. Dinleyici olayı ana iş parçacığında damgalar, yazım gözlemin tek arka iş parçacığında sırayla yürür: silme işi
 * kuyrukta beklerken değişen parçanın olayı silmeden **sonra** yazılır ama damgası silmeden **öncedir**.
 */
class MedyaSilmeYarisiTest {
    private val depo = BellekGozlemDeposu()
    private val kayit = GozlemKayitlari(depo)
    private val saat = SabitSaat(zaman("2026-03-12T11:00"))
    private val medya = SahteMedya(bagli = an("2026-03-12T08:00"))
    private val motor = GozlemMotoru(depo, GozlemKaynaklari(medya = medya), saat)
    private val hepsi = Long.MAX_VALUE / 4

    private fun bagli() = medya.bagli!!

    @Test
    fun silmeKuyruktaBeklerkenDegisenParcaSilmedenSonraDiskeYazilmaz() {
        motor.medyaOlaylari(listOf(MedyaOlayi(an("2026-03-12T11:00"), MedyaOlayTuru.BASLADI, "p1", "ornek.muzik", "Gece Treni", "Kıyı")), bagli())
        // 12:29:50: parça değişti. Olay damgalandı ve kuyruğa girdi; önünde kullanıcının silme işi var.
        val kuyruktaki = listOf(
            MedyaOlayi(an("2026-03-12T12:29:50"), MedyaOlayTuru.BITTI, "p1"),
            MedyaOlayi(an("2026-03-12T12:29:50"), MedyaOlayTuru.BASLADI, "p2", "ornek.muzik", "Uzak Liman", "Kıyı", 240_000),
        )
        val silme = an("2026-03-12T12:30")
        saat.simdi = zaman("2026-03-12T12:30")
        Kaynak.entries.forEach { motor.kaynagiSil(it) }
        saat.simdi = zaman("2026-03-12T12:30:01")
        motor.medyaOlaylari(kuyruktaki, bagli())
        // Aynı parçanın uzunluğu biraz sonra geldi (silmeden sonraki damgayla, silmeden önce başlamış oturuma).
        saat.simdi = zaman("2026-03-12T12:30:05")
        motor.medyaOlaylari(listOf(MedyaOlayi(an("2026-03-12T12:30:05"), MedyaOlayTuru.AD, "p2", null, "Uzak Liman", "Kıyı", 250_000)), bagli())

        assertTrue("silme anından önceki damgayla olay yazıldı", kayit.medya(0, hepsi).isEmpty())
        assertTrue("silme anından önce başlayan parçanın adı yazıldı", kayit.medyaAdlari(0, hepsi).isEmpty())
        assertTrue(depo.oku(Defter.MEDYA, 0, hepsi).isEmpty() && depo.oku(Defter.MEDYA_AD, 0, hepsi).isEmpty())
        assertTrue("silinen parçanın uygulaması tabloya geri yazıldı", kayit.medyaUygulamalari().isEmpty())

        // Dinleyici süren parçayı baştan gösterir (motorun silmeden sonra istediği eşleme): yalnız silme anından sonrası yazılır.
        saat.simdi = zaman("2026-03-12T12:30:06")
        motor.medyaOlaylari(
            listOf(
                MedyaOlayi(an("2026-03-12T12:30:06"), MedyaOlayTuru.BITTI, "p2"),
                MedyaOlayi(an("2026-03-12T12:30:06"), MedyaOlayTuru.BASLADI, "p3", "ornek.muzik", "Uzak Liman", "Kıyı", 250_000),
            ),
            bagli(),
        )
        saat.simdi = zaman("2026-03-12T12:40")
        motor.medyaOlaylari(listOf(MedyaOlayi(an("2026-03-12T12:40"), MedyaOlayTuru.BITTI, "p3")), bagli())
        assertEquals(listOf("p3" to MedyaOlayTuru.BASLADI, "p3" to MedyaOlayTuru.BITTI), kayit.medya(0, hepsi).map { it.oturum to it.tur })
        assertEquals(listOf("p3"), kayit.medyaAdlari(0, hepsi).map { it.oturum })
        assertTrue(depo.oku(Defter.MEDYA, 0, silme).isEmpty() && depo.oku(Defter.MEDYA_AD, 0, silme).isEmpty())
        val o = motor.gun().halka.medya.single()
        assertEquals(Aralik(an("2026-03-12T12:30:06"), an("2026-03-12T12:40")), Aralik(o.basMs, o.bitMs))
    }

    /** Aynı yarış kaynağı yeniden açarken: kapalıyken damgalanan olay, açma işinden sonra yazılmaz. */
    @Test
    fun acmaKuyruktaBeklerkenKapaliykenDamgalananOlayYazilmaz() {
        saat.simdi = zaman("2026-03-12T10:00")
        motor.kaynagiAc(Kaynak.MEDYA, false)
        val kuyruktaki = listOf(MedyaOlayi(an("2026-03-12T11:59:50"), MedyaOlayTuru.BASLADI, "k1", "ornek.video", "Kapalıyken Başlayan"))
        saat.simdi = zaman("2026-03-12T12:00")
        motor.kaynagiAc(Kaynak.MEDYA, true)
        saat.simdi = zaman("2026-03-12T12:00:01")
        motor.medyaOlaylari(kuyruktaki, bagli())
        assertTrue("kapalıyken damgalanan olay yazıldı", kayit.medya(0, hepsi).isEmpty())
        assertTrue(kayit.medyaAdlari(0, hepsi).isEmpty())
        // Açılış anından sonraki damga yazılır.
        saat.simdi = zaman("2026-03-12T12:00:02")
        motor.medyaOlaylari(listOf(MedyaOlayi(an("2026-03-12T12:00:02"), MedyaOlayTuru.BASLADI, "k2", "ornek.video", "Kapalıyken Başlayan")), bagli())
        assertEquals(listOf("k2"), kayit.medya(0, hepsi).map { it.oturum })
        assertEquals(listOf("k2"), kayit.medyaAdlari(0, hepsi).map { it.oturum })
    }
}
