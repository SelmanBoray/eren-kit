package dev.eren.ajanda.ekran.sahne.kulis.plan

import dev.eren.ajanda.ekran.sahne.kulis.plan.PlanOrnekleri.GUN
import dev.eren.ajanda.ekran.sahne.kulis.plan.PlanOrnekleri.acik
import dev.eren.ajanda.ekran.sahne.kulis.plan.PlanOrnekleri.bitti
import dev.eren.ajanda.ekran.sahne.kulis.plan.PlanOrnekleri.d
import dev.eren.ajanda.ekran.sahne.kulis.plan.PlanOrnekleri.iptal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** Plan ve gerçeğin saf hesapları (KULIS.md §5.6). */
class PlanHesapTest {
    @Test
    fun olcekPlaninAltmisDakikaOncesindenYuzYirmiSonrasina() {
        assertEquals(0f, PlanHesap.konum(-60), 1e-6f)
        assertEquals(1f / 3f, PlanHesap.konum(0), 1e-6f)
        assertEquals(1f / 3f + 40f / 180f, PlanHesap.konum(40), 1e-6f)
        assertEquals(1f, PlanHesap.konum(120), 1e-6f)
        // Ölçek dışı kenara yapışır.
        assertEquals(1f, PlanHesap.konum(190), 1e-6f)
        assertEquals(0f, PlanHesap.konum(-80), 1e-6f)
        assertEquals(1f / 3f, PlanHesap.PLAN_KONUMU, 1e-6f)
        assertEquals(0, PlanHesap.olcekDisi(120))
        assertEquals(1, PlanHesap.olcekDisi(121))
        assertEquals(0, PlanHesap.olcekDisi(-60))
        assertEquals(-1, PlanHesap.olcekDisi(-61))
    }

    @Test
    fun onDakikaSapmaSiniri() {
        assertEquals(PlanSonucu.ZAMANINDA, PlanHesap.bitisSonucu(9))
        assertEquals(PlanSonucu.GEC, PlanHesap.bitisSonucu(10))
        assertEquals(PlanSonucu.ZAMANINDA, PlanHesap.bitisSonucu(-9))
        assertEquals(PlanSonucu.ERKEN, PlanHesap.bitisSonucu(-10))
        assertEquals(PlanSonucu.ZAMANINDA, PlanHesap.bitisSonucu(0))
    }

    @Test
    fun altidanFazlaysaIlkBes() {
        assertEquals(6, PlanHesap.gosterilen(6, acik = false))
        assertEquals(5, PlanHesap.gosterilen(7, acik = false))
        assertEquals(8, PlanHesap.gosterilen(8, acik = true))
        assertEquals(0, PlanHesap.gosterilen(0, acik = false))
    }

    @Test
    fun doluGunSaateGoreSiniflanir() {
        val k = PlanOrnekleri.dolu().kalemler
        assertEquals(listOf("Su faturası", "Market alışverişi", "Kargo teslimi", "Rapor taslağı", "Kitap iadesi", "Akşam yürüyüşü"), k.map { it.baslik })
        assertEquals(
            listOf(PlanSonucu.ZAMANINDA, PlanSonucu.ERKEN, PlanSonucu.GEC, PlanSonucu.ACIK_KALDI, PlanSonucu.TASINDI, PlanSonucu.GEC),
            k.map { it.sonuc },
        )
        assertEquals(listOf(6, -22, 40, null, null, 12), k.map { it.farkDk })
        assertEquals(1, k[2].ertelemeSayisi)
        assertEquals(GUN.plusDays(2), k[4].yeniGun)
        assertEquals(false, k[5].bitisKesin)
        // Saatsiz iş satır olmaz, dipnotta sayılır.
        assertEquals(1, PlanOrnekleri.dolu().saatsiz)
    }

    @Test
    fun surenGundeAcikVeSirada() {
        val k = PlanOrnekleri.suruyor().kalemler.associate { it.baslik to it.sonuc }
        assertEquals(PlanSonucu.ACIK, k["Kargo teslimi"])
        assertEquals(PlanSonucu.SIRADA, k["Rapor taslağı"])
        assertEquals(PlanSonucu.SIRADA, k["Akşam yürüyüşü"])
        // Saati tam şimdi olan iş sırada değil, açık.
        val tam = PlanHesap.defter(GUN, true, true, d("14:00"), listOf(acik("a", "A", "14:00"))).kalemler.single()
        assertEquals(PlanSonucu.ACIK, tam.sonuc)
    }

    @Test
    fun iptalSaatsizSayilmazTasinanTekrarlanmaz() {
        val defter = PlanHesap.defter(
            GUN, false, false, null,
            listOf(iptal("i", "İptal", "10:00"), acik("s", "Saatsiz", null), bitti("b", "Biten", "12:00", "12:00")),
            tasinanlar = listOf(
                Tasinan("b", "Biten", d("09:00"), GUN.plusDays(1)), // aynı kimlik bugünün satırında: tekrar edilmez
                Tasinan("x", "Aynı güne", d("08:00"), GUN), // aynı güne alınmış: taşınmış sayılmaz
                Tasinan("y", "Yarına", d("07:00"), GUN.plusDays(1)),
            ),
        )
        assertEquals(listOf("Yarına", "İptal", "Biten"), defter.kalemler.map { it.baslik })
        assertEquals(PlanSonucu.IPTAL, defter.kalemler[1].sonuc)
        assertEquals(1, defter.saatsiz)
    }

    @Test
    fun duvarSaatiModeldenOnceGelir() {
        // Model 14:40'ı yaz saati gününde geçen süreyle 13:40 (820) diye taşıyabilir; duvar saati 880 doğru.
        val s = bitti("1", "Kargo", "14:00", "13:40").copy(farkDk = 40)
        val k = PlanHesap.defter(GUN, false, false, null, listOf(s), bitisDuvar = mapOf("1" to d("14:40"))).kalemler.single()
        assertEquals(d("14:40"), k.bitisDk)
        assertEquals(40, k.farkDk)
        assertEquals(PlanSonucu.GEC, k.sonuc)
    }

    @Test
    fun farkYoksaBitistenHesaplanir() {
        val s = bitti("1", "A", "14:00", "14:20").copy(farkDk = null)
        assertEquals(20, PlanHesap.defter(GUN, false, false, null, listOf(s)).kalemler.single().farkDk)
        val bilinmez = s.copy(bitisDk = null)
        val k = PlanHesap.defter(GUN, false, false, null, listOf(bilinmez)).kalemler.single()
        assertEquals(PlanSonucu.BITTI, k.sonuc)
        assertNull(k.farkDk)
    }

    @Test
    fun duvarDakikasiYazSaatindeVeGunAsiminda() {
        val berlin = ZoneId.of("Europe/Berlin")
        val gun = LocalDate.of(2026, 3, 29) // 02:00 → 03:00
        val an = ZonedDateTime.of(gun, java.time.LocalTime.of(14, 40), berlin).toInstant().toEpochMilli()
        assertEquals(14 * 60 + 40, PlanHesap.duvarDakikasi(an, gun, berlin))
        val ertesi = ZonedDateTime.of(gun.plusDays(1), java.time.LocalTime.of(0, 50), berlin).toInstant().toEpochMilli()
        assertEquals(1440 + 50, PlanHesap.duvarDakikasi(ertesi, gun, berlin))
        val onceki = ZonedDateTime.of(gun.minusDays(1), java.time.LocalTime.of(23, 50), berlin).toInstant().toEpochMilli()
        assertEquals(-10, PlanHesap.duvarDakikasi(onceki, gun, berlin))
    }

    @Test
    fun gurultuSabitVeSinirli() {
        val a = (0 until 200).map { gurultu(1234, it) }
        assertEquals(a, (0 until 200).map { gurultu(1234, it) })
        a.forEach { org.junit.Assert.assertTrue(it in -1f..1f) }
        org.junit.Assert.assertTrue(a.toSet().size > 150)
    }
}
