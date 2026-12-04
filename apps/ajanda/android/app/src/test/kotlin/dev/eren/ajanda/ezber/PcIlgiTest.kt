package dev.eren.ajanda.ezber

import dev.eren.ajanda.gozlem.BellekGozlemDeposu
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.PcAramasi
import dev.eren.ajanda.gozlem.PcDefteri
import dev.eren.ajanda.gozlem.PcZiyareti
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** `ilgi.site` ve `ilgi.arama` (EZBER.md §2.2, §3.4): eşikler, takma adlar, bilinmeyen gün, ömür, silme, "Yanlış". */
class PcIlgiTest {
    private fun sozcukler(s: String) = AramaSozcukleri.sozcukler(s)

    // ---- takma adlar -----------------------------------------------------------------------------------------------

    @Test
    fun sozcukTurkceKucukHarfNfcVeEkBudanmaz() {
        assertEquals(setOf("tarif"), sozcukler("TARİF?"))
        assertEquals(setOf("tarif"), sozcukler("Tarif"))
        assertEquals(setOf("kek", "tarifi"), sozcukler("kek tarifi nasıl yapılır").minus("yapılır"))
        assertEquals(setOf("ılık", "süt"), sozcukler("ILIK süt"))
        assertEquals(setOf("tarif"), sozcukler("‮tarif​ 2026 ve 12 a"))
        assertEquals(setOf("tarif"), sozcukler("tarif tarif TARİF"))
        assertEquals(emptySet<String>(), sozcukler("the how ve 7"))
    }

    @Test
    fun alanTakmaAdlari() {
        assertEquals("example.com", AramaSozcukleri.alan("WWW.Example.COM."))
        assertEquals("ornek.test", AramaSozcukleri.alan(" ornek.test‮"))
    }

    // ---- ilgi.site -------------------------------------------------------------------------------------------------

    private fun siteGunleri(acilan: Int, kapsam: (Int) -> Double = { 1.0 }) = ezberGunleri(28) { t, i ->
        ezberGunu(t, kapsam = TAM + (Kaynak.PC to kapsam(i))).copy(siteler = if (i < acilan) mapOf("example.com" to 2L) else mapOf("ornek.test" to 1L))
    }

    @Test
    fun siteEsigi() {
        assertTrue(IlgiSiteUretici.son(siteGunleri(9)).none { it.anahtar == IlgiSiteUretici.anahtar("example.com") })
        val t = IlgiSiteUretici.son(siteGunleri(10)).single { it.anahtar == IlgiSiteUretici.anahtar("example.com") }
        assertEquals(Kaynak.PC, t.kaynak)
        assertEquals("“example.com” son dört haftada 10 gün açıldı.", IlgiSiteUretici.cumle(t, false))
        assertEquals(10, t.dayanak.tutan)
        // Bir gün tam gözlenmediyse "en az".
        val kismi = IlgiSiteUretici.son(siteGunleri(12) { if (it == 20) 0.5 else 1.0 }).single { it.anahtar == IlgiSiteUretici.anahtar("example.com") }
        assertEquals("“example.com” son dört haftada en az 12 gün açıldı.", IlgiSiteUretici.cumle(kismi, false))
    }

    @Test
    fun sitelerOkunmayanGunSayilmaz() {
        // Siteler 9 gün okundu (geri kalanında PC kapsamı yok, kayıt yok): 10 güne ulaşamaz, "açılmadı" da denmez.
        val g = ezberGunleri(29) { t, i ->
            if (i < 20) ezberGunu(t, kapsam = TAM - Kaynak.PC) else ezberGunu(t).copy(siteler = mapOf("example.com" to 1L))
        }
        assertTrue(IlgiSiteUretici.son(g).isEmpty())
    }

    // ---- ilgi.arama ------------------------------------------------------------------------------------------------

    private fun aramaGunleri(f: (Int) -> Map<String, Int>, bilinmeyen: Set<Int> = emptySet()) = ezberGunleri(15) { t, i ->
        ezberGunu(t).copy(aramalar = if (i in bilinmeyen) null else EzberAramalari(f(i).values.sum(), f(i)))
    }

    @Test
    fun aramaEsigi() {
        val a = IlgiAramaUretici.anahtar("tarif")
        // 4 arama, 3 gün: yok. 5 arama, 2 gün: yok. 5 arama, 3 gün: var.
        assertTrue(IlgiAramaUretici.son(aramaGunleri({ if (it in setOf(1, 2, 3)) mapOf("tarif" to (if (it == 1) 2 else 1)) else emptyMap() })).none { it.anahtar == a })
        assertTrue(IlgiAramaUretici.son(aramaGunleri({ if (it in setOf(1, 2)) mapOf("tarif" to (if (it == 1) 3 else 2)) else emptyMap() })).none { it.anahtar == a })
        val t = IlgiAramaUretici.son(aramaGunleri({ if (it in setOf(1, 2, 3)) mapOf("tarif" to (if (it == 1) 3 else 1)) else emptyMap() })).single { it.anahtar == a }
        assertEquals(MaddeTuru.ILGI_ARAMA, t.tur)
        assertEquals(Kaynak.PC, t.kaynak)
        assertEquals("Son iki haftada aramalarında en sık geçen sözcük “tarif”: 5 arama, 3 gün.", IlgiAramaUretici.cumle(t, false))
        val ortulu = IlgiAramaUretici.ortuluCumle(t, false, t.dayanak.sonGun)
        assertEquals("Son iki haftada aramalarında en sık geçen sözcük: 5 arama, 3 gün.", ortulu)
        assertFalse("tarif" in ortulu)
    }

    @Test
    fun bilinmeyenGunEnSikDedirtmez() {
        val a = IlgiAramaUretici.anahtar("tarif")
        val f = { i: Int -> if (i in setOf(1, 2, 3)) mapOf("tarif" to 2) else emptyMap() }
        val t = IlgiAramaUretici.son(aramaGunleri(f, bilinmeyen = setOf(8))).single { it.anahtar == a }
        assertEquals("Son iki haftada “tarif” sözcüğü en az 6 aramanda geçti, 3 ayrı günde.", IlgiAramaUretici.cumle(t, false))
        assertEquals("Son iki haftada bir sözcük en az 6 aramanda geçti, 3 ayrı günde.", IlgiAramaUretici.ortuluCumle(t, false, t.dayanak.sonGun))
        // Eşitlikte "en sık" yok.
        val esit = IlgiAramaUretici.son(aramaGunleri({ if (it in setOf(1, 2, 3)) mapOf("tarif" to 2, "kek" to 2) else emptyMap() }))
        assertTrue(esit.all { it.degerler["enCok"] == "0" })
        assertEquals(2, esit.size)
    }

    // ---- girdi -----------------------------------------------------------------------------------------------------

    @Test
    fun girdiAraligiKenarlarVeAramaOmru() {
        val gunler = ezberGunleri(10) { t, _ -> ezberGunu(t, kapsam = TAM - Kaynak.PC) }
        val pc = gunler.associate { it.tarih to 1.0 }
        val d = { i: Int -> PZT.plusDays(i.toLong()) }
        val siteler = listOf(PcSiteKaydi(d(2), "WWW.Example.com", 2), PcSiteKaydi(d(2), "example.com", 1), PcSiteKaydi(d(6), "ornek.test", 1))
        val aramalar = listOf(PcAramaKaydi(d(3), "kek tarifi"), PcAramaKaydi(d(5), "Kek"))
        val g = PcIlgiGirdisi.ekle(gunler, siteler, aramalar, pc, acik = false, bugun = d(9), aramaBasi = d(4))
        assertNull(g[1].kapsam[Kaynak.PC])
        assertEquals(PcIlgiGirdisi.KENAR_KAPSAM, g[2].kapsam[Kaynak.PC]!!, 0.0)
        assertEquals(1.0, g[5].kapsam[Kaynak.PC]!!, 0.0)
        // Aralığın içinde ama hiç kaydı yok: okunduğu bilinmez (anahtar arada kapanmış olabilir); bakılır, tam sayılmaz.
        assertEquals(PcIlgiGirdisi.KENAR_KAPSAM, g[4].kapsam[Kaynak.PC]!!, 0.0)
        assertEquals(PcIlgiGirdisi.KENAR_KAPSAM, g[6].kapsam[Kaynak.PC]!!, 0.0)
        assertNull("anahtar kapalı: son kayıttan sonrası bilinmiyor", g[7].kapsam[Kaynak.PC])
        assertEquals(mapOf("example.com" to 3L), g[2].siteler)
        assertNull("saklama süresinden eski arama günü bilinmiyor", g[3].aramalar)
        assertEquals(EzberAramalari(0, emptyMap()), g[4].aramalar)
        assertEquals(EzberAramalari(1, mapOf("kek" to 1)), g[5].aramalar)
        assertFalse("kek" in g[5].aramalar.toString())
        // Kayıt yoksa girdi aynen döner.
        assertTrue(PcIlgiGirdisi.ekle(gunler, emptyList(), emptyList(), pc, true, d(9), d(0)) === gunler)
    }

    // ---- motor: ortak koşul, ömür, "Yanlış", silme -----------------------------------------------------------------

    private fun kurgu(n: Int = 40): EzberKurgusu {
        val k = EzberKurgusu(gunler = ezberGunleri(n) { t, i -> pcGunu(t, i, ilkDokunus = 450) })
        k.gun(PZT.plusDays(n - 1L))
        k.motor.hesapla()
        return k
    }

    private val TARIF = IlgiAramaUretici.anahtar("tarif")
    private val SITE = IlgiSiteUretici.anahtar("example.com")

    @Test
    fun ortakKosulOnDortGun() {
        val az = EzberKurgusu(gunler = ezberGunleri(14) { t, i -> pcGunu(t, i) })
        az.gun(PZT.plusDays(13)) // 13 biten gün
        az.motor.hesapla()
        assertNull(az.madde(SITE))
        assertNull(az.madde(TARIF))
        val k = kurgu()
        val m = k.madde(TARIF)!!
        assertNotNull(k.madde(SITE))
        assertEquals("tarif", m.cumle.substringAfter("“").substringBefore("”"))
        assertFalse("tarif" in m.ortuluCumle!!)
        assertFalse("tarif" in m.satirKimligi)
        assertFalse("tarif" in m.toString())
    }

    @Test
    fun hassasMaddeOmruDolunca() {
        val k = kurgu()
        assertNotNull(k.madde(TARIF))
        val basGun = k.madde(TARIF)!!.dayanak.basGun
        k.gun(basGun.plusDays(EzberHesabi.HASSAS_OMUR_GUN - 1))
        assertNotNull("son gün", k.madde(TARIF))
        k.gun(basGun.plusDays(EzberHesabi.HASSAS_OMUR_GUN))
        assertNull(k.madde(TARIF))
        assertNotNull("site 400 gün kalır", k.madde(SITE))
    }

    @Test
    fun yanlisHassasMaddeyiDiskenSilerGeriAlDondurur() {
        val k = kurgu()
        k.motor.yanlis(TARIF)
        assertNull(k.madde(TARIF))
        assertFalse(TARIF in k.depo.tablo(EzberMotoru.SON))
        assertFalse(TARIF in k.depo.tablo(EzberMotoru.ILK))
        k.motor.hesapla()
        assertFalse("hesap yeniden yazmaz", TARIF in k.depo.tablo(EzberMotoru.SON))
        k.motor.isaretiKaldir(TARIF)
        assertNotNull(k.madde(TARIF))
        // Yeniden "Yanlış": işaret dayanağın son gününden 90 gün sonra düşer.
        val son = k.madde(TARIF)!!.dayanak.sonGun
        k.motor.yanlis(TARIF)
        k.gun(son.plusDays(EzberHesabi.HASSAS_OMUR_GUN))
        k.gunler = emptyList()
        k.motor.hesapla()
        assertTrue(k.depo.tablo(EzberMotoru.ISARET).isEmpty())
    }

    @Test
    fun pcSilinincePcMaddeleriVeAramaYanlislariGider() {
        val k = kurgu()
        k.motor.yanlis(TARIF)
        k.motor.yanlis(SITE)
        k.motor.dogru(IlgiAramaUretici.anahtar("kek"))
        val ekran = k.motor.durum().maddeler.first { it.kaynak == Kaynak.EKRAN }.anahtar
        k.motor.yanlis(ekran)
        assertEquals(4, k.depo.tablo(EzberMotoru.ISARET).size)
        k.motor.kaynakSilindi(Kaynak.PC)
        assertTrue(k.motor.durum().maddeler.none { it.kaynak == Kaynak.PC })
        assertTrue(k.depo.tablo(EzberMotoru.SON).keys.none { it.startsWith("ilgi.") })
        // Kalan: sitenin ve ekranın "Yanlış"ı (tercih; sözcük taşımaz).
        assertEquals(setOf(EzberMotoru.ozet(SITE), EzberMotoru.ozet(ekran)), k.depo.tablo(EzberMotoru.ISARET).keys)
    }

    @Test
    fun unutSozcuguTasiyanAramalariVeSitenınKayitlariniSiler() {
        val depo = BellekGozlemDeposu()
        val an = PZT.atStartOfDay(DILIM).toInstant().toEpochMilli()
        PcDefteri(depo).yaz(
            listOf(
                PcAramasi(an, "google", "kek TARİFİ"), PcAramasi(an + 1, "google", "kek tarif"), PcAramasi(an + 2, "google", "Tarif?"),
                PcZiyareti(an, an + 60_000, "example.com", 4), PcZiyareti(an + 5, an + 60_000, "ornek.test", 1),
            ),
        )
        assertEquals(2, EzberGozlem.pcNesnesi(depo, MaddeTuru.ILGI_ARAMA, "tarif", sil = false))
        assertEquals(2, EzberGozlem.pcNesnesi(depo, MaddeTuru.ILGI_ARAMA, "tarif", sil = true))
        assertEquals(0, EzberGozlem.pcNesnesi(depo, MaddeTuru.ILGI_ARAMA, "tarif", sil = false))
        assertEquals(1, EzberGozlem.pcNesnesi(depo, MaddeTuru.ILGI_ARAMA, "tarifi", sil = false))
        assertEquals(1, EzberGozlem.pcNesnesi(depo, MaddeTuru.ILGI_SITE, "example.com", sil = true))
        val (siteler, aramalar) = EzberGozlem.pcKayitlari(depo, PZT.minusDays(1), DILIM)
        assertEquals(listOf("ornek.test"), siteler.map { it.alan })
        assertEquals(listOf("kek TARİFİ"), aramalar.map { it.sorgu })
        assertEquals(LocalDate.of(2026, 1, 5), aramalar.single().tarih)
    }
}
