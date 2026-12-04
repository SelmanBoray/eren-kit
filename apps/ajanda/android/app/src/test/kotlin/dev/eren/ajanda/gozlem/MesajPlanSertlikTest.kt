package dev.eren.ajanda.gozlem

import dev.eren.ajanda.ekran.SahteYuz
import dev.eren.ajanda.ekran.sahne.ezber.PlanFisKaydi
import dev.eren.ajanda.ezber.plan.GonderenTuru
import dev.eren.ajanda.ezber.plan.Ileti
import dev.eren.ajanda.ezber.plan.Konusma
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

/**
 * Bağımsız incelemede bulunan açıkların gerilemesi (EZBER.md §4.8, §6): kapalıyken diske hiçbir şey yazılmaz; fiş
 * yalnız bekliyorken ve bir kez eklenir; eklenen kayıt kullanıcının fişte görmediği bir şey (iletinin kendi zaman
 * sözcükleri) taşımaz. Konuşmalar uydurmadır.
 */
class MesajPlanSertlikTest {
    private val dilim = ZoneId.of("Europe/Istanbul")
    private val simdi = Instant.parse("2026-03-12T15:00:00Z")
    private val ms = simdi.toEpochMilli()
    private val depo = BellekGozlemDeposu()
    private val d = MesajPlanDefteri(depo)
    private val k = Konusma("k_ornek1", "Kurgu Arkadaş", grup = false)

    @After
    fun kapat() = d.ac(false)

    private fun fisDogur() {
        val b = d.baglam(ms, dilim)
        val l = b.takipci.isle(k, Ileti("tamam yarın 15:00'te kahve, görüşürüz", simdi, GonderenTuru.KARSI))
        d.kaydet(b, PlanOkumasi(l.map { PlanAdayi("com.ornek.mesaj", it) }), ms)
    }

    private fun bos() = MesajPlanDefteri.VERI_TABLOLARI.filter { depo.tablo(it).isNotEmpty() }

    /** Anahtar hiç açılmadan (ya da kapandıktan sonra kuyrukta kalan bir bildirimle) bağlam kurulursa tuz diske yazılmaz. */
    @Test
    fun kapaliykenBaglamDiskeYazmaz() {
        d.baglam(ms, dilim)
        assertEquals("anahtar hiç açılmadı", emptyList<String>(), bos())
        d.ac(true)
        fisDogur()
        d.ac(false)
        d.kaydet(d.baglam(ms, dilim), null, ms)
        assertEquals("kapandıktan sonra", emptyList<String>(), bos())
    }

    /** Aynı fişe iki kez "Ekle" (çift dokunuş, sıradaki ikinci iş) ikinci kaydı doğurmaz. */
    @Test
    fun fisIkiKezEklenmez() {
        d.ac(true)
        fisDogur()
        val f = d.fisler(ms).single()
        val yuz = SahteYuz()
        PlanFisKaydi.ekle(f, null, yuz, d, ms)
        try {
            PlanFisKaydi.ekle(f, null, yuz, d, ms)
            fail("bekleyen olmayan fiş eklenmemeli")
        } catch (e: IllegalStateException) {
            // beklenen
        }
        assertEquals(1, yuz.kayitlar.size)
        assertEquals(PlanOlcumu(1, 1), d.olcum())
    }

    /** Ekran eski listeyi tutarken anahtar kapandı ya da geçmiş silindi: "Ekle" silinmiş fişten kayıt doğurmaz. */
    @Test
    fun silinenFistenKayitDogmaz() {
        d.ac(true)
        fisDogur()
        val f = d.fisler(ms).single()
        depo.sil(Kaynak.BILDIRIM)
        val yuz = SahteYuz()
        runCatching { PlanFisKaydi.ekle(f, null, yuz, d, ms) }
        assertTrue(yuz.kayitlar.isEmpty())
        fisDogur()
        d.ac(false)
        runCatching { PlanFisKaydi.ekle(f, null, yuz, d, ms) }
        assertTrue(yuz.kayitlar.isEmpty())
        assertEquals(emptyList<String>(), bos())
    }

    /** Kayıt fişte görünenden fazlasını taşımaz: iletinin zaman sözcükleri ("yarın 15:00'te") kayda girmez. */
    @Test
    fun kayitIletininSozunuTasimaz() {
        d.ac(true)
        fisDogur()
        val f = d.fisler(ms).single()
        assertTrue(f.ifade, f.ifade.contains("yarın"))
        val yuz = SahteYuz()
        PlanFisKaydi.ekle(f, null, yuz, d, ms)
        val kayit = yuz.kayitlar.values.single().toString()
        assertFalse(kayit, kayit.contains("yarın") || kayit.contains("'te"))
        assertTrue(kayit, kayit.contains("Kurgu Arkadaş ile kahve"))
    }

    /** Kapı, defterin yazdığını aynen yansıtır (acikMi sabit `true` olamaz). */
    @Test
    fun kapiDefteriIzler() {
        d.ac(true)
        assertTrue(MesajKapisi.acikMi())
        d.ac(false)
        assertFalse(MesajKapisi.acikMi())
        d.yukle()
        assertFalse(MesajKapisi.acikMi())
    }
}
