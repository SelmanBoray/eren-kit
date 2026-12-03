package dev.eren.ajanda.ekran.sahne.kulis.kocan

import dev.eren.ajanda.ekran.sahne.kulis.KaynakHali
import dev.eren.ajanda.ekran.sahne.kulis.Kocanlar
import dev.eren.ajanda.ekran.sahne.kulis.KulisEsleyici
import dev.eren.ajanda.ekran.sahne.kulis.KulisSayfalari
import dev.eren.ajanda.gozlem.OrnekSenaryo
import dev.eren.ajanda.gozlem.RekorTuru
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Koçanların saf hesabı ve metinleri (KULIS.md §5.5, §10.7, §12). */
class KocanHesapTest {
    private val g = LocalDate.of(2026, 3, 12)

    // ---- motorun sayıları olduğu gibi ------------------------------------------------------------------------------

    /** En uzun ara motorun sayısıdır: koçan, kenar notu ve rekor damgası aynı süreyi söyler. */
    @Test
    fun enUzunAra_motorunSayisi() {
        val s = KocanOrnekleri.sayfalar(OrnekSenaryo.SAKIN_GUN)
        val motorun = s.bugun.gorunum.ozet.enUzunOdakDk!!
        assertTrue("örnek günde uzun ara olmalı: $motorun", motorun >= KocanHesap.ARA_ESIGI_DK)
        val acilis = KocanHesap.kocanlar(s.bugun, s).first { it.tur == KocanTuru.ACILIS }
        assertEquals("en uzun ara ${KocanMetni.sureBolunmez(motorun)}", acilis.fark)
        // Bu ara bugünün rekorudur; damga da aynı dakikayı taşır.
        val rekor = s.bugun.rekorlar.first { it.tur == RekorTuru.EN_UZUN_ODAK }
        assertEquals(motorun, rekor.deger)
        // Motorun sayısı değişirse koçan da değişir; kısaysa dünle karşılaştırmaya düşer.
        fun araIle(dk: Int?) = s.bugun.copy(gorunum = s.bugun.gorunum.copy(ozet = s.bugun.gorunum.ozet.copy(enUzunOdakDk = dk)))
            .let { g -> KocanHesap.kocanlar(g, s).first { it.tur == KocanTuru.ACILIS }.fark }
        assertEquals("en uzun ara ${KocanMetni.sureBolunmez(200)}", araIle(200))
        listOf(araIle(KocanHesap.ARA_ESIGI_DK - 1), araIle(0), araIle(null)).forEach { f ->
            assertTrue("$f", f == null || !f.startsWith("en uzun ara"))
        }
    }

    /** İş koçanı modelin "biten planlı / planlı"sını ve kalanını okur; ham özetten bağımsızdır. */
    @Test
    fun isKocani_modelinPlanliBiteniVeKalani() {
        val s = KocanOrnekleri.sayfalar()
        val dun = s.gunler[s.gunler.lastIndex - 1]
        fun isKocani(k: Kocanlar): KocanModeli {
            // Ham özet bilerek başka şey söyler: koçan onu okumamalı.
            val ham = dun.gorunum.ozet.copy(planliBiten = 99, kalanIs = 99)
            return KocanHesap.kocanlar(dun.copy(kocanlar = k, gorunum = dun.gorunum.copy(ozet = ham)), s).first { it.tur == KocanTuru.IS }
        }
        // 7 planlı işin 5'i bitti, 2'si kaldı; plan dışı 3 iş daha bitti (biten = 8).
        val a = isKocani(dun.kocanlar.copy(biten = 8, planli = 7, planliBiten = 5, kalan = 2))
        assertEquals(5, a.deger)
        assertEquals(7, a.payda)
        assertEquals("2'si yarına kaldı", a.fark)
        // Kalan, planlı eksi biten değildir: iptal edilen iş kalan sayılmaz.
        val b = isKocani(dun.kocanlar.copy(biten = 4, planli = 6, planliBiten = 4, kalan = 1))
        assertEquals("1'i yarına kaldı", b.fark)
        // Planlı iş yoksa payda yok, biten işlerin hepsi.
        val c = isKocani(dun.kocanlar.copy(biten = 3, planli = 0, planliBiten = 0, kalan = 0))
        assertEquals(3, c.deger)
        assertNull(c.payda)
        assertNull(c.fark)
        // Motorun örnek günü: koçanın sayıları modelinkiyle aynı.
        val m = KocanHesap.kocanlar(dun, s).first { it.tur == KocanTuru.IS }
        assertEquals(dun.kocanlar.planliBiten, m.deger)
        assertEquals(dun.kocanlar.planli, m.payda)
    }

    // ---- yaklaşık adım ---------------------------------------------------------------------------------------------

    /**
     * Motorun `adimBelirsiz`'i günün adımının onda birini aşınca (motorun `adimGuvenilir` eşiği: o gün rekora ve içgörüye
     * de girmez) koçan sayıyı kesinmiş gibi yazmaz: yuvarlar, "yaklaşık" der ve dünle kıyaslamaz.
     */
    @Test
    fun adimBelirsizligiBuyukseYaklasik() {
        val s = KocanOrnekleri.sayfalar()
        val dun = s.gunler[s.gunler.lastIndex - 1]
        assertTrue(dun.kapanmis)
        fun adimKocani(adim: Int, belirsiz: Int?, sayfalar: KulisSayfalari = s): KocanModeli {
            val g = dun.gorunum.copy(ozet = dun.gorunum.ozet.copy(adim = adim, adimBelirsiz = belirsiz))
            val gun = KulisEsleyici.gun(g, s.simdi, s.kaynaklar, s.rekorlar, s.hafta)
            return KocanHesap.kocanlar(gun, sayfalar).first { it.tur == KocanTuru.ADIM }
        }
        // Belirsiz pay tam onda bir: sayı hâlâ kesin yazılır.
        val kesin = adimKocani(6483, 648)
        assertEquals(6483, kesin.deger)
        assertEquals("adım", kesin.ad)
        assertTrue(kesin.okunus, kesin.okunus.startsWith("6.483 adım."))
        assertEquals("adım", adimKocani(6483, null).ad)
        // Onda biri aştı: yaklaşık.
        val y = adimKocani(6483, 649)
        assertEquals(6500, y.deger)
        assertEquals("adım, yaklaşık", y.ad)
        assertEquals("bir kısmı komşu günün olabilir", y.fark)
        assertEquals("Yaklaşık 6.500 adım. Bir kısmı komşu günün olabilir.", y.okunus)
        assertTrue(y.yaklasik)
        assertFalse(kesin.yaklasik)
        // Koçanda işaret yok, sözcük var (§5.5).
        listOf(y.ad, y.fark!!).forEach { assertTrue(it, it.none { c -> c in "~≈±+−-" }) }
        // Binin altında onluğa yuvarlanır; yüzün altı olduğu gibi kalır.
        assertEquals(480, adimKocani(483, 100).deger)
        assertEquals(45, adimKocani(45, 20).deger)
        assertEquals("Yaklaşık 45 adım. Bir kısmı komşu günün olabilir.", adimKocani(45, 20).okunus)
        // Süren günde aşılan sınır yalnız dünle olandır.
        val bugun = KulisEsleyici.gun(
            s.bugun.gorunum.copy(ozet = s.bugun.gorunum.ozet.copy(adim = 1200, adimBelirsiz = 900)), s.simdi, s.kaynaklar, s.rekorlar, s.hafta,
        )
        assertFalse(bugun.kapanmis)
        val surenGun = KocanHesap.kocanlar(bugun, s).first { it.tur == KocanTuru.ADIM }
        assertEquals("bir kısmı dünün olabilir", surenGun.fark)
        assertEquals("Yaklaşık 1.200 adım. Bir kısmı dünün olabilir.", surenGun.okunus)
        // Öteki koçanlar etkilenmez.
        val hepsi = KocanHesap.kocanlar(KulisEsleyici.gun(dun.gorunum.copy(ozet = dun.gorunum.ozet.copy(adim = 6483, adimBelirsiz = 649)), s.simdi, s.kaynaklar, s.rekorlar, s.hafta), s)
        assertEquals(listOf(false, false, true, false), hepsi.map { it.yaklasik })
        assertEquals(KocanHesap.kocanlar(dun, s).filter { it.tur != KocanTuru.ADIM }, hepsi.filter { it.tur != KocanTuru.ADIM })
        // Dünün sayısı yaklaşıksa bugünün kesin sayısı onunla kıyaslanmaz.
        val onceki = dun.tarih.minusDays(1)
        fun gecmisle(belirsiz: Int) = s.copy(gecmis = s.gecmis.map { if (it.tarih == onceki) it.copy(adim = 5000, adimBelirsiz = belirsiz) else it })
        assertTrue(s.gecmis.any { it.tarih == onceki && it.tamamlandi })
        assertEquals("dünden 1.500 fazla", adimKocani(6483, 0, gecmisle(500)).fark)
        assertNull(adimKocani(6483, 0, gecmisle(501)).fark)
    }

    // ---- haftalık ortalama ve arka yüz -----------------------------------------------------------------------------

    @Test
    fun haftalikOrtalama_yalnizOncekiYediBitmisGun() {
        val m = (1L..9L).associate { g.minusDays(it) to KocanOrnekleri.ozet(g.minusDays(it), ekran = 100 + it.toInt()) } +
            (g to KocanOrnekleri.ozet(g, tamam = false, ekran = 999))
        // 101..107 → 104; 8. ve 9. gün ile bugün girmez.
        assertEquals(104, KocanHesap.haftalikOrtalama(g, m) { it.ekranDk })
        val az = mapOf(g.minusDays(1) to KocanOrnekleri.ozet(g.minusDays(1), ekran = 50), g.minusDays(2) to KocanOrnekleri.ozet(g.minusDays(2), ekran = 70))
        assertNull(KocanHesap.haftalikOrtalama(g, az) { it.ekranDk })
    }

    @Test
    fun arkaYuz_yediGunVeSurenGunOrtalamayaGirmez() {
        val s = KocanOrnekleri.sayfalar()
        val bugun = s.bugun.copy(tarih = g, kapanmis = false)
        val m = (1L..7L).associate { g.minusDays(it) to KocanOrnekleri.ozet(g.minusDays(it), adim = 1000 * it.toInt()) } +
            (g to KocanOrnekleri.ozet(g, tamam = false, adim = 50_000))
        val a = KocanHesap.gecmis(KocanTuru.ADIM, bugun, m)!!
        assertEquals(listOf(6000, 5000, 4000, 3000, 2000, 1000, 50_000), a.degerler)
        // Ortalama yalnız görünen çubuklardan, bitmişlerden: süren gün girmez, 7. gün (çubukta yok) de girmez.
        assertEquals(3500, a.ortalama)
        assertEquals(6, a.gunSayisi)
        assertEquals("6 günlük ortalama", a.ortalamaSatiri)
        assertEquals("3.500 adım", a.ortalamaDegeri)
        // Kapanmış günde kendisi de girer.
        val k = KocanHesap.gecmis(KocanTuru.ADIM, bugun.copy(kapanmis = true), m + (g to KocanOrnekleri.ozet(g, adim = 8000)))!!
        assertEquals(4143, k.ortalama) // 29.000 / 7 = 4.142,86
        // Bir günden azsa dönmez.
        assertNull(KocanHesap.gecmis(KocanTuru.ADIM, bugun, mapOf(g.minusDays(1) to KocanOrnekleri.ozet(g.minusDays(1), adim = 10))))
    }

    // ---- metinler --------------------------------------------------------------------------------------------------

    @Test
    fun sure_kesinBicim() {
        assertEquals("3 sa 12 dk", KocanMetni.sureKisa(192))
        assertEquals("45 dk", KocanMetni.sureKisa(45))
        assertEquals("2 sa", KocanMetni.sureKisa(120))
        assertEquals("0 dk", KocanMetni.sureKisa(0))
        assertEquals(listOf(true, false), KocanMetni.sureParcalari(192).map { it.birim }.let { listOf(it[1], it[2]) })
    }

    @Test
    fun buyukSayi() {
        fun m(t: KocanTuru, d: Int?, p: Int? = null) = KocanMetni.buyukSayi(t, d, p).joinToString("") { it.metin }
        assertEquals("6.480", m(KocanTuru.ADIM, 6480))
        assertEquals("5/7", m(KocanTuru.IS, 5, 7))
        assertEquals("3", m(KocanTuru.IS, 3))
        assertEquals("—", m(KocanTuru.EKRAN, null))
    }

    @Test
    fun farklar_yargisizVeSurenGunAyri() {
        val k = KocanMetni::sureKisa
        assertEquals("haftalık ortalamadan 40 dk az", KocanMetni.ekranFarki(192, 232, true, k))
        assertEquals("haftalık ortalamadan 1 sa 5 dk fazla", KocanMetni.ekranFarki(297, 232, true, k))
        assertEquals("haftalık ortalama kadar", KocanMetni.ekranFarki(230, 232, true, k))
        assertEquals("haftalık ortalama 3 sa 52 dk", KocanMetni.ekranFarki(60, 232, false, k))
        assertEquals("haftalık ortalamayı 20 dk geçti", KocanMetni.ekranFarki(252, 232, false, k))
        assertEquals("haftalık ortalamadan 40 dakika az", KocanMetni.ekranFarki(192, 232, true, KocanMetni::sureUzun))

        assertEquals("en uzun ara 2 sa 40 dk", KocanMetni.araFarki(160, k))
        assertEquals("dünden 6 az", KocanMetni.acilisDunFarki(40, 46, true))
        assertEquals("dün 46 kez", KocanMetni.acilisDunFarki(12, 46, false))

        assertEquals("dünden 1.200 fazla", KocanMetni.adimFarki(6480, 5290, true))
        assertEquals("dünden 340 az", KocanMetni.adimFarki(5000, 5337, true))
        assertEquals("dün kadar", KocanMetni.adimFarki(5000, 5030, true))
        assertEquals("dün 7.680", KocanMetni.adimFarki(2100, 7680, false))
        assertEquals("dünü 1.200 geçti", KocanMetni.adimFarki(8880, 7680, false))

        assertEquals("2'si yarına kaldı", KocanMetni.isFarki(2, true))
        assertEquals("3'ü sırada", KocanMetni.isFarki(3, false))
        assertNull(KocanMetni.isFarki(0, true))
        listOf(1 to "1'i", 4 to "4'ü", 6 to "6'sı", 9 to "9'u", 10 to "10'u", 40 to "40'ı", 2 to "2'si").forEach { (n, b) ->
            assertEquals(b, KocanMetni.rakamIyelik(n))
        }
        // Hiçbir farkta ok ya da artı/eksi işareti yok (§5.5).
        listOf(
            KocanMetni.ekranFarki(10, 300, true, k), KocanMetni.adimFarki(1, 9000, true), KocanMetni.acilisDunFarki(90, 2, true),
        ).forEach { assertTrue(it, it.none { c -> c in "+−-↑↓→←" }) }
    }

    @Test
    fun okunus_belgedekiGibi() {
        assertEquals(
            "Ekran açık, 3 saat 12 dakika. Haftalık ortalamadan 40 dakika az.",
            KocanMetni.okunus(KocanTuru.EKRAN, 192, null, "haftalık ortalamadan 40 dakika az", null),
        )
        assertEquals("Yedi işin beşi bitti. 2'si yarına kaldı.", KocanMetni.okunus(KocanTuru.IS, 5, 7, "2'si yarına kaldı", null))
        assertEquals("Ekran açık: izin yok.", KocanMetni.okunus(KocanTuru.EKRAN, null, null, null, KaynakHali.IZIN_YOK))
        assertEquals("İki planlı iş; biten yok.", KocanMetni.okunus(KocanTuru.IS, 0, 2, null, null))
        assertEquals("Son yedi gün. 7 günlük ortalama 3 saat 52 dakika.", KocanMetni.arkaOkunus(KocanTuru.EKRAN, 232, 7))
    }

    // ---- motorun örnek günleri -------------------------------------------------------------------------------------

    @Test
    fun doluGun_dortKocanDoluVeDonebilir() {
        val s = KocanOrnekleri.sayfalar()
        val l = KocanHesap.kocanlar(s.bugun, s)
        // Bilgisayar kaynağı yok: dört koçan, bilgisayar koçanı çizilmez.
        assertEquals(KocanTuru.entries - KocanTuru.PC, l.map { it.tur })
        l.forEach {
            assertNotNull("${it.tur} değeri", it.deger)
            assertNull(it.eksik)
        }
        val ekran = l[0]
        assertEquals(s.bugun.kocanlar.ekranDk, ekran.deger)
        assertNotNull(ekran.gecmis)
        assertTrue(ekran.okunus, ekran.okunus.startsWith("Ekran açık, "))
    }

    @Test
    fun izinYok_ekranVeAcilisTireVeKaynagaGider() {
        val s = KocanOrnekleri.sayfalar(OrnekSenaryo.IZIN_YOK)
        val l = KocanHesap.kocanlar(s.bugun, s)
        listOf(l[0], l[1]).forEach {
            assertNull(it.deger)
            assertEquals(KaynakHali.IZIN_YOK, it.eksik)
            assertTrue(it.kaynagaGider)
            assertNull(it.fark)
            assertNull(it.gecmis)
        }
        assertEquals("Ekran açık: izin yok.", l[0].okunus)
    }

    @Test
    fun surenGun_farklarYarimGunuButunGunleKiyaslamaz() {
        val s = KocanOrnekleri.sabah()
        val l = KocanHesap.kocanlar(s.bugun, s)
        val ekran = l[0].fark
        if (ekran != null) assertTrue(ekran, !ekran.endsWith(" az") && !ekran.endsWith(" fazla"))
        val adim = l[2].fark
        if (adim != null) assertTrue(adim, !adim.endsWith(" az") && !adim.endsWith(" fazla"))
        l[3].fark?.let { assertTrue(it, !it.contains("yarına")) }
    }

    @Test
    fun sayac() {
        assertEquals(0, sayacDegeri(192, 0f))
        assertEquals(96, sayacDegeri(192, 0.5f))
        assertEquals(192, sayacDegeri(192, 1f))
        assertEquals(0f, farkSaydamligi(0.5f))
        assertEquals(1f, farkSaydamligi(1f))
    }
}
