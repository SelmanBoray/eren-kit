package dev.eren.ajanda.gozlem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * Saat ileri sıçraması, hangi yoldan fark edilirse edilsin (saatlik iş, dinleyicinin yoklaması, olay yazımı, şarj
 * alıcısı, ajanda gözlemcisi), hiçbir kaynağın geçmişini ve gözlem dönemlerini silmez.
 *
 * Senaryo gözden geçirmedeki gibi: on bir günlük geçmiş (beş kaynak), sonra saat yanlışlıkla üç yıl ileri alınır.
 * Sıçramayı ilk gören saatlik iş değilse (dinleyici dakikada bir yoklar; şarj ve ajanda olayları anında gelir) o yol
 * kendi imlecini yanlış saate çekiyordu: sonraki toplama sıçramayı göremiyor ve bütün defterleri "400 günden eski" diye
 * siliyordu. Gözlem dönemleri de her yolda ham saatle budanıyordu (403 günden büyük sıçramada eski dönemlerin hepsi
 * düşüyor, satırları dursa da o günler ekrandan kayboluyordu).
 */
class SaatSicramasiTest {
    private val depo = BellekGozlemDeposu()
    private val kayit = GozlemKayitlari(depo)
    private val gun0: LocalDate = LocalDate.of(2026, 3, 1)
    private val saat = SabitSaat(t(0, "08:00"))
    private val kullanim = SahteKullanim()
    private val adim = SahteAdim(okuma = AdimOkumasi(0, 3_600_000, 1))
    private val sarj = SahteSarj()
    private val ajanda = SahteAjanda()
    private val medya = SahteMedya(bagli = null)
    private val bildirim = BildirimTest.SahteBildirim()
    private val kaynaklar = GozlemKaynaklari(kullanim, adim, sarj, ajanda, medya, bildirim)
    private val motor = GozlemMotoru(depo, kaynaklar, saat)

    private fun t(g: Int, s: String): ZonedDateTime = ZonedDateTime.of(gun0.plusDays(g.toLong()), LocalTime.parse(s), IST)

    private fun ms(g: Int, s: String): Long = t(g, s).toInstant().toEpochMilli()

    /** Sıçramadan önceki hâl: defterlerin satırları, kaynakların gözlem dönemleri ve günlerin sayıları. */
    private class Gecmis(
        val satirlar: Map<Defter, List<HamSatir>>,
        val donemler: Map<Kaynak, List<Aralik>>,
        val gunler: List<List<Int?>>,
    )

    private val gecmisSonu = ms(SON_GUN, "23:59")

    private fun gunSayilari(m: GozlemMotoru): List<List<Int?>> =
        (0 until SON_GUN).map { g -> m.gun(gun0.plusDays(g.toLong())).ozet.let { listOf(it.ekranDk, it.medyaDk, it.adim, it.bitenIs) } }

    /**
     * On bir gün: dinleyici her sabah yeniden bağlanır (her gün ayrı kapsam dönemi) ve kırk dakika müzik çalar; her gün
     * yarım saat telefon kullanımı, adım okuması, şarj örneği; dördüncü gün bir iş biter. Son gün dinleyici bağlı kalır.
     */
    private fun gecmisiKur(): Gecmis {
        val is0 = isi("a1", gun = gun0.plusDays(3))
        ajanda.tum = listOf(is0)
        // Bildirim sayıları varsayılan kapalıdır: senaryo onu da açar (defterleri ve dönemleri de korunmalı).
        motor.kaynagiAc(Kaynak.BILDIRIM, true)
        for (g in 0..SON_GUN) {
            val bagli = ms(g, "09:00")
            medya.bagli = bagli
            saat.simdi = t(g, "09:00")
            motor.medyaOlaylari(emptyList(), bagli)
            saat.simdi = t(g, "10:00")
            motor.medyaOlaylari(
                listOf(
                    MedyaOlayi(ms(g, "09:10"), MedyaOlayTuru.BASLADI, "g$g", "ornek.muzik", "Parça $g", "Kıyı"),
                    MedyaOlayi(ms(g, "09:50"), MedyaOlayTuru.BITTI, "g$g"),
                ),
                bagli,
            )
            bildirim.bagli = bagli
            motor.bildirimler(listOf(BildirimAni(ms(g, "09:30"), "ornek.mesaj", "msg", "ornek-kisayol", "Örnek Grup")), bagli)
            val gun = gun0.plusDays(g.toLong())
            kullanim.olaylar.addAll(oturum("${gun}T10:00", "${gun}T10:30", "ornek.video"))
            adim.okuma = AdimOkumasi(1_000L * (g + 1), 3_600_000L + g * GozlemToplayici.GUN_MS, 1)
            if (g == 3) ajanda.tum = listOf(is0.copy(durum = IsDurumu.TAMAM, guncellemeMs = ms(3, "10:40")))
            saat.simdi = t(g, "11:00")
            motor.topla()
            // Akşam bir toplama daha: şarj örnekleri arası on iki saati aşmasın (aşarsa her örnek sıfır uzunlukta dönemdir).
            saat.simdi = t(g, "20:00")
            motor.topla()
        }
        // PC'den gelen defterler de (K4): sıçrayan saat onları da (adlar dahil) silmemeli.
        PcDefteri(depo).yaz(
            listOf(
                PcDilimi(ms(1, "09:00"), ms(1, "09:15"), "firefox.exe", "Firefox", "video", baslik = "ad"),
                HesapSayaci(HesapKaynagi.STEAM, "570", "oyun", ms(2, "09:00"), 10, ms(1, "09:00")),
            ),
        )
        val satirlar = Defter.entries.associateWith { depo.oku(it, 0, gecmisSonu) }
        for ((d, l) in satirlar) assertTrue("${d.anahtar} defteri boş: senaryo eksik", l.isNotEmpty())
        // PC'nin dönemi yoktur (kayıtları kanal çeker; kapsamı `pc_hal`'den): yalnız telefon kaynakları.
        val donemler = Kaynak.entries.filter { it != Kaynak.PC }.associateWith { kayit.imlec(it).kapsam }
        for ((k, l) in donemler) assertTrue("${k.anahtar} kaynağının dönemi yok: senaryo eksik", l.isNotEmpty())
        assertEquals("her bağlantı ayrı dönemdir", SON_GUN + 1, donemler.getValue(Kaynak.MEDYA).size)
        val gunler = gunSayilari(motor)
        assertTrue(gunler.all { it[0] != null && it[1] == 40 })
        assertEquals(1, gunler[3][3])
        return Gecmis(satirlar, donemler, gunler)
    }

    /** Saat üç yıl ileride. */
    private fun sicra() {
        saat.simdi = t(SON_GUN, "11:30").plusYears(3)
    }

    private fun simdiMs() = saat.simdi.toInstant().toEpochMilli()

    /** Sıçramadan sonra saatlik iş iki kez koşar (saat bir gün yanlış kalır). */
    private fun yanlisSaatleToplaIkiKez(m: GozlemMotoru = motor) {
        m.topla()
        saat.simdi = saat.simdi.plusDays(1)
        m.topla()
    }

    /** Hiçbir defterin geçmiş satırı ve hiçbir kaynağın gözlem dönemi düşmedi. */
    private fun hicbirSeySilinmedi(once: Gecmis) {
        for (d in Defter.entries) {
            val simdi = depo.oku(d, 0, gecmisSonu)
            // Günlük bildirim sayıları güvenilen saatle biten gün için eklenebilir (sıçramadan sonra geçen gerçek gün);
            // hiçbiri silinmez.
            if (d == Defter.BILDIRIM_GUN) assertTrue("${d.anahtar} defterinin geçmişi silindi", simdi.containsAll(once.satirlar.getValue(d)))
            else assertEquals("${d.anahtar} defterinin geçmişi silindi", once.satirlar[d], simdi)
        }
        for (k in once.donemler.keys) {
            val simdi = kayit.imlec(k).kapsam
            val eski = once.donemler.getValue(k)
            for (p in eski.dropLast(1)) assertTrue("${k.anahtar}: $p dönemi düştü (kalan: $simdi)", p in simdi)
            // Süren dönem uzamış olabilir; başı yerinde durmalı.
            val son = eski.last()
            assertTrue("${k.anahtar}: son dönem $son düştü (kalan: $simdi)", simdi.any { it.basMs == son.basMs && it.bitMs >= son.bitMs })
        }
    }

    /** Saat düzeltilir; yeni süreç (önbelleksiz) eski günleri sıçramadan önceki sayılarla gösterir. */
    private fun saatDuzelinceGunlerYerinde(once: Gecmis) {
        medya.bagli = ms(SON_GUN + 1, "10:30")
        saat.simdi = t(SON_GUN + 1, "11:00")
        val yeni = GozlemMotoru(depo, kaynaklar, saat)
        yeni.topla()
        assertNull("saat sıçrama anından geriye döndü: bekleme kalkar", kayit.ayar(GozlemToplayici.BUDAMA_BEKLE))
        hicbirSeySilinmedi(once)
        assertEquals(once.gunler, gunSayilari(yeni))
        assertEquals(SON_GUN + 1, yeni.gecmis().count { it.medyaDk == 40 })
    }

    /** Müzik çalarken tarih yıllar ileri alınır: sıçramayı ilk gören dinleyicinin dakikalık yoklamasıdır. */
    @Test
    fun dinleyiciYoklamasiArayaGirinceGecmisVeDonemlerSilinmez() {
        val once = gecmisiKur()
        sicra()
        motor.medyaOlaylari(emptyList(), medya.bagli!!)
        hicbirSeySilinmedi(once)
        yanlisSaatleToplaIkiKez()
        hicbirSeySilinmedi(once)
        saatDuzelinceGunlerYerinde(once)
    }

    /** Sıçramayı ilk gören bir medya olayının yazımıdır (parça değişti). */
    @Test
    fun medyaOlayiArayaGirinceGecmisVeDonemlerSilinmez() {
        val once = gecmisiKur()
        sicra()
        motor.medyaOlaylari(listOf(MedyaOlayi(simdiMs(), MedyaOlayTuru.BASLADI, "yeni", "ornek.muzik", "Yeni Parça")), medya.bagli!!)
        hicbirSeySilinmedi(once)
        yanlisSaatleToplaIkiKez()
        hicbirSeySilinmedi(once)
        saatDuzelinceGunlerYerinde(once)
    }

    /** Telefon yanlış ileri saatle açılır: yeni süreçte dinleyici saatlik işten önce bağlanır ve yoklar. */
    @Test
    fun yanlisSaatleAcilistaDinleyiciOnceBaglaninceGecmisVeDonemlerSilinmez() {
        val once = gecmisiKur()
        sicra()
        val acilis = GozlemMotoru(depo, kaynaklar, saat)
        medya.bagli = simdiMs()
        acilis.medyaOlaylari(emptyList(), medya.bagli!!)
        hicbirSeySilinmedi(once)
        yanlisSaatleToplaIkiKez(acilis)
        hicbirSeySilinmedi(once)
        saatDuzelinceGunlerYerinde(once)
    }

    /** Sıçramayı ilk gören şarj alıcısıdır. */
    @Test
    fun sarjOlayiArayaGirinceGecmisVeDonemlerSilinmez() {
        val once = gecmisiKur()
        sicra()
        motor.sarjDegisti(true, 80)
        hicbirSeySilinmedi(once)
        yanlisSaatleToplaIkiKez()
        hicbirSeySilinmedi(once)
        saatDuzelinceGunlerYerinde(once)
    }

    /** Sıçramayı ilk gören ajanda gözlemcisidir (bir kayıt değişti). */
    @Test
    fun ajandaDegisimiArayaGirinceGecmisVeDonemlerSilinmez() {
        val once = gecmisiKur()
        sicra()
        motor.ajandaDegisti()
        hicbirSeySilinmedi(once)
        yanlisSaatleToplaIkiKez()
        hicbirSeySilinmedi(once)
        saatDuzelinceGunlerYerinde(once)
    }

    /** Araya hiçbir şey girmese de (sıçramayı saatlik iş görür) gözlem dönemleri ham saatle budanmaz. */
    @Test
    fun saatlikIsSicramayiGorunceDonemlerSilinmez() {
        val once = gecmisiKur()
        sicra()
        yanlisSaatleToplaIkiKez()
        hicbirSeySilinmedi(once)
        saatDuzelinceGunlerYerinde(once)
    }

    private companion object {
        const val SON_GUN = 10
    }
}
