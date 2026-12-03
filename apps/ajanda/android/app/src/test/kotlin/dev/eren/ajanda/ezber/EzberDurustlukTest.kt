package dev.eren.ajanda.ezber

import dev.eren.ajanda.gozlem.BellekGozlemDeposu
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.UygulamaTuru
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Bağımsız incelemenin bulgularının regresyon testleri. Fikstürler tam kapsamın dışına çıkar: kısmi gözlenen günler,
 * kayan değerler, aylarca süren boşluklar ve yıl sınırı (bütün veriler uydurmadır).
 */
class EzberDurustlukTest {
    private val KANAL = "ilgi.medya:kanal a"
    private val KANAL_B = "ilgi.medya:kanal b"
    private val SPOR = "rutin.is:spor:4:aksam"

    private fun izVar(k: EzberKurgusu, s: String) =
        listOf(EzberMotoru.SON, EzberMotoru.ISARET, EzberMotoru.AD, EzberMotoru.ILK, EzberMotoru.UNUT).any { ad ->
            k.depo.tablo(ad).any { (a, v) -> a.contains(s, ignoreCase = true) || v.contains(s, ignoreCase = true) }
        }

    private fun hesapla(k: EzberKurgusu, gun: LocalDate) {
        k.gun(gun)
        k.motor.hesapla()
    }

    // ---- 1. "… beri" boşluğu ve kayan değeri görür; "Doğru" yalnız onaylanan cümleye ---------------------------

    @Test
    fun ritimKayincaBeriYenidenBaslarDogruYeniCumleyeGecmez() {
        // Uyanma 90 gün 07:00, sonra her hafta 15 dakika kayarak 09:30'a varır ve orada kalır.
        val gunler = ezberGunleri(201) { t, i ->
            val uyanma = if (i < 90) 420 else 420 + 15 * minOf(10, (i - 90) / 7 + 1)
            ezberGunu(t, uyku = EzberUyku(-30, uyanma))
        }
        val k = EzberKurgusu(gunler)
        hesapla(k, PZT.plusDays(30))
        assertTrue(k.madde("ritim.uyanma")!!.cumle.contains("07:00"))
        k.motor.dogru("ritim.uyanma")
        hesapla(k, PZT.plusDays(31))
        assertEquals(Isaret.DOGRU, k.madde("ritim.uyanma")!!.isaret)
        for (g in 60..180 step 30) hesapla(k, PZT.plusDays(g.toLong()))
        hesapla(k, PZT.plusDays(200))
        val m = k.madde("ritim.uyanma")!!
        assertTrue(m.cumle, m.cumle.contains("09:30"))
        assertTrue("${m.ilkGun}", m.ilkGun.isAfter(PZT.plusDays(90)))
        assertEquals("07:00 cümlesine verilen onay 09:30 cümlesinde görünmez", Isaret.YOK, m.isaret)
        assertTrue("onayın cümlesi bitti: işaret düşer", k.depo.tablo(EzberMotoru.ISARET).isEmpty())
    }

    @Test
    fun rutinAylarcaKesilinceBeriYenidenBaslar() {
        // "Spor" Ocak'ta altı Perşembe biter, sonra 24 hafta bitmez, Ağustos'ta yeniden başlar.
        val haftalar = (0..5).toSet() + (30..37).toSet()
        val gunler = ezberGunleri(7 * 38) { t, i ->
            ezberGunu(t, isler = if (t.dayOfWeek == DayOfWeek.THURSDAY && i / 7 in haftalar) listOf(EzberIsi("Spor", 19 * 60)) else emptyList())
        }
        val k = EzberKurgusu(gunler)
        for (g in 40 until 7 * 37 step 20) hesapla(k, PZT.plusDays(g.toLong()))
        hesapla(k, PZT.plusDays(7 * 37 + 4L))
        val m = k.madde(SPOR)!!
        assertEquals(MaddeHali.TAZE, m.hal)
        assertFalse("${m.ilkGun}", m.ilkGun.isBefore(PZT.plusWeeks(30)))
        assertFalse(m.dayanakMetni, m.dayanakMetni.contains("Ocak") || m.dayanakMetni.contains("Şubat"))
    }

    // ---- 2. Yıl ---------------------------------------------------------------------------------------------------

    @Test
    fun yilSiniriTarihteYilYazar() {
        val bas = LocalDate.of(2025, 11, 14)
        val bugun = LocalDate.of(2026, 12, 3)
        val n = (bugun.toEpochDay() - bas.toEpochDay() + 1).toInt()
        val k = EzberKurgusu(ezberGunleri(n, bas) { t, _ -> ezberGunu(t, ilkDokunus = 450) })
        var g = LocalDate.of(2025, 12, 1)
        while (g.isBefore(bugun)) {
            hesapla(k, g)
            g = g.plusDays(30)
        }
        hesapla(k, bugun)
        val m = k.madde("ritim.ilk_dokunus")!!
        assertEquals(LocalDate.of(2025, 11, 27), m.ilkGun)
        assertTrue(m.dayanakMetni, m.dayanakMetni.endsWith("· 27 Kasım 2025'ten beri"))
        assertEquals("3 Kasım'dan", EzberSesi.tarihten(LocalDate.of(2026, 11, 3), bugun))
        assertEquals("15 Aralık 2025–11 Ocak 2026", EzberSesi.tarihAraligi(LocalDate.of(2025, 12, 15), LocalDate.of(2026, 1, 11), bugun))
        assertEquals("3 Ekim–30 Ekim", EzberSesi.tarihAraligi(LocalDate.of(2026, 10, 3), LocalDate.of(2026, 10, 30), bugun))
    }

    // ---- 3. Silinen veri Ezber'de kalmaz ----------------------------------------------------------------------------

    @Test
    fun kaynakSilininceAdlarIzBirakmaz() {
        val k = EzberKurgusu(ezberGunleri(40) { t, _ -> ezberGunu(t, ilkDokunus = 450, medya = listOf(EzberMedya("Kanal A", 20, UygulamaTuru.VIDEO))) })
        hesapla(k, PZT.plusDays(30))
        k.motor.dogru(KANAL)
        k.motor.dogru("ritim.ilk_dokunus")
        assertEquals(Isaret.DOGRU, k.madde(KANAL)!!.isaret)
        val isaretler = k.depo.tablo(EzberMotoru.ISARET)
        assertFalse("işaret tablosu adı düz saklamaz", isaretler.any { (a, v) -> a.contains("kanal", true) || v.contains("kanal", true) })
        // "Kulis geçmişini sil" (burada yalnız medya): gözlem verisi gitti, motor haber verir.
        k.kaynakBasi = Kaynak.entries.filter { it != Kaynak.MEDYA }.associateWith { PZT }
        k.motor.kaynakSilindi(Kaynak.MEDYA)
        assertFalse(izVar(k, "kanal"))
        assertNull(k.madde(KANAL))
        assertEquals(Isaret.DOGRU, k.madde("ritim.ilk_dokunus")!!.isaret)
    }

    @Test
    fun dogruIsaretiMaddeGidinceDuser() {
        val medyali = ezberGunleri(40) { t, _ -> ezberGunu(t, medya = listOf(EzberMedya("Kanal A", 20, UygulamaTuru.VIDEO))) }
        val k = EzberKurgusu(medyali)
        hesapla(k, PZT.plusDays(30))
        k.motor.dogru(KANAL)
        // Adların saklama süresi doldu: oturumlar adsız kaldı.
        k.gunler = medyali.map { it.copy(medya = emptyList(), medyaAdsizDk = 20) }
        hesapla(k, PZT.plusDays(31))
        assertNull(k.madde(KANAL))
        assertTrue(k.depo.tablo(EzberMotoru.ISARET).isEmpty())
        assertFalse(izVar(k, "kanal"))
    }

    /** `EzberGozlem.HamVeri` gibi: adın oturumları adsız kalır (ne zaman çaldığı kalır). */
    private fun adSilen(k: EzberKurgusu) = object : EzberHamVerisi {
        override fun nesneVerisi(tur: MaddeTuru, nesne: String?, sil: Boolean): Int {
            if (tur != MaddeTuru.ILGI_MEDYA || nesne == null) return 0
            val hedef = EzberSesi.normal(nesne)
            val n = k.gunler.sumOf { g -> g.medya.count { EzberSesi.normal(it.ad) == hedef } }
            if (sil) {
                k.gunler = k.gunler.map { g ->
                    val (giden, kalan) = g.medya.partition { EzberSesi.normal(it.ad) == hedef }
                    g.copy(medya = kalan, medyaAdsizDk = (g.medyaAdsizDk ?: 0) + giden.sumOf { it.dakika })
                }
            }
            return n
        }

        override fun kanitiSiler(tur: MaddeTuru) = tur == MaddeTuru.ILGI_MEDYA
    }

    @Test
    fun medyaUnutuOzetBirakmazVeEnCokYerineGecmez() {
        val k = EzberKurgusu(
            ezberGunleri(35) { t, _ ->
                ezberGunu(t, medya = listOf(EzberMedya("Kanal A", 30, UygulamaTuru.VIDEO), EzberMedya("Kanal B", 15, UygulamaTuru.VIDEO)))
            },
        )
        k.hamVeri = adSilen(k)
        hesapla(k, PZT.plusDays(30))
        assertTrue(k.madde(KANAL)!!.cumle.contains("en çok"))
        assertFalse(k.madde(KANAL_B)!!.cumle.contains("en çok"))
        assertTrue(k.motor.unut(KANAL).hamSatir > 0)
        assertTrue("kanıtı silinen maddenin unutma özeti gerekmez", k.depo.tablo(EzberMotoru.UNUT).isEmpty())
        k.motor.hesapla()
        assertNull(k.madde(KANAL))
        val b = k.madde(KANAL_B)!!
        assertFalse(b.cumle, b.cumle.contains("en çok"))
        assertFalse(izVar(k, "kanal a"))
    }

    @Test
    fun unutOzetiKaynaginEskiVerisiGidinceDuser() {
        val gunler = ezberGunleri(60) { t, _ -> ezberGunu(t, ilkDokunus = 450) }
        val k = EzberKurgusu(gunler)
        hesapla(k, PZT.plusDays(29))
        k.motor.unut("ritim.ilk_dokunus")
        assertEquals(1, k.depo.tablo(EzberMotoru.UNUT).size)
        // Ekranın unutmadan önceki verisi silindi: özetin koruyacağı kanıt kalmadı.
        k.gunler = gunler.drop(40)
        k.kaynakBasi = Kaynak.entries.associateWith { PZT.plusDays(40) }
        hesapla(k, PZT.plusDays(59))
        assertTrue(k.depo.tablo(EzberMotoru.UNUT).isEmpty())
    }

    @Test
    fun hesapSurerkenSilinenKaynakYazilmaz() {
        val simdi = PZT.plusDays(29).atTime(21, 0).atZone(DILIM)
        val gunler = ezberGunleri(30) { t, i -> ezberGunu(t, tamamlandi = i < 29, ilkDokunus = 450) }
        var basi = Kaynak.entries.associateWith { PZT }
        var araya: (() -> Unit)? = null
        lateinit var m: EzberMotoru
        m = EzberMotoru(BellekGozlemDeposu(), { araya?.invoke(); EzberGirdisi(simdi.toLocalDate(), gunler, basi) }, { basi }, { simdi })
        assertEquals(1, m.hesapla().maddeler.size)
        araya = {
            basi = basi - Kaynak.EKRAN
            m.kaynakSilindi(Kaynak.EKRAN)
        }
        m.hesapla()
        assertTrue(m.depo.tablo(EzberMotoru.SON).keys.none { it.startsWith("ritim") })
    }

    // ---- 4. Kısmi gözlenen gün değişimi büyütmez ----------------------------------------------------------------

    @Test
    fun kismiGozlenenGunDegisimiBuyutmez() {
        fun gunler(sonDeger: Double, kismi: Int) = ezberGunleri(42) { t, i ->
            when {
                i < 28 -> ezberGunu(t, olcumler = mapOf("ekran" to 300.0 + i % 3))
                i < 28 + kismi -> ezberGunu(t, kapsam = TAM + (Kaynak.EKRAN to 0.8), olcumler = mapOf("ekran" to sonDeger * 0.8 + i % 3))
                else -> ezberGunu(t, olcumler = mapOf("ekran" to sonDeger + i % 3))
            }
        }
        // Gerçek düşüş %10; son iki haftanın 13 günü %80 gözlenmiş: ham toplamla %27 görünürdü.
        assertTrue(DegisimUretici.son(gunler(270.0, 13)).isEmpty())
        assertTrue(DegisimUretici.son(gunler(270.0, 0)).isEmpty())
        // Tam gözlenen günlerde gerçek büyük düşüş yine söylenir.
        assertEquals(listOf("degisim:ekran:azaldi"), DegisimUretici.son(gunler(180.0, 0)).map { it.anahtar })
    }

    // ---- 5. "En çok" ------------------------------------------------------------------------------------------------

    @Test
    fun enCokAdsizVeGozlenmeyenSureyiAsmali() {
        fun g(adsiz: Int?, kapsam: Double = 1.0) = ezberGunleri(28) { t, _ ->
            ezberGunu(t, kapsam = TAM + (Kaynak.MEDYA to kapsam), medya = listOf(EzberMedya("Kanal B", 15, UygulamaTuru.VIDEO)), medyaAdsizDk = adsiz)
        }
        fun enCok(l: List<EzberGunu>) = IlgiMedyaUretici.son(l).single().degerler["enCok"]
        assertEquals("1", enCok(g(5)))
        assertEquals("adsız oturumların hepsi tek bir kanal olabilir", "0", enCok(g(20)))
        assertEquals("adsız süre bilinmiyor", "0", enCok(g(null)))
        assertEquals("gözlenmeyen saatlerde başka bir şey çalmış olabilir", "0", enCok(g(0, 0.9)))
    }

    // ---- 7. Küçükler ------------------------------------------------------------------------------------------------

    @Test
    fun adlarTirnakliVeYasakListesindenMuaf() {
        fun cumle(ad: String): String {
            val t = IlgiMedyaUretici.son(ezberGunleri(28) { t, _ -> ezberGunu(t, medya = listOf(EzberMedya(ad, 20, UygulamaTuru.MUZIK))) }).single()
            return IlgiMedyaUretici.cumle(t, false)
        }
        val c = cumle("Fazla Mesai")
        assertTrue(c, c.contains("“Fazla Mesai”"))
        assertNull(c, EzberSesi.yasakliSozVar(c))
        // Şablonun kendi sözü muaf değildir; ad kapanış tırnağıyla şablona taşamaz.
        assertEquals("fazla", EzberSesi.yasakliSozVar("Son bir ayda fazla “Kanal A” dinledin."))
        val kacak = cumle("x” fazla “y")
        assertEquals(kacak, 2, kacak.count { it == '“' || it == '”' })
        assertNull(kacak, EzberSesi.yasakliSozVar(kacak))
    }

    private object YasakliUretici : EzberUretici {
        override val turler = setOf(MaddeTuru.KONUSMA)
        override val geriBakisGun = 0
        override val pencereGun = 7
        override fun uret(gunler: List<EzberGunu>, asOf: LocalDate, ilkGun: (String) -> LocalDate?) = listOf(
            Tutan("konusma:k", MaddeTuru.KONUSMA, Kaynak.EKRAN, Dayanak(7, 7, DayanakBirimi.GUN, asOf.minusDays(6), asOf), mapOf("ad" to "K")),
        )
        override fun cumle(t: Tutan, gecmis: Boolean) = "Bu hafta fazla bildirim geldi."
    }

    @Test
    fun yasakSozluCumleGosterilmez() {
        val k = EzberKurgusu(ezberGunleri(20), ureticiler = EzberUreticileri.VARSAYILAN + YasakliUretici)
        hesapla(k, PZT.plusDays(19))
        assertNull(k.madde("konusma:k"))
    }

    @Test
    fun isBasligiTekSatirVeKisa() {
        fun rutin(baslik: String) = RutinIsUretici.son(
            ezberGunleri(35) { t, _ -> ezberGunu(t, isler = if (t.dayOfWeek == DayOfWeek.THURSDAY) listOf(EzberIsi(baslik, 19 * 60)) else emptyList()) },
        ).single()
        val t = rutin("Spor\nsalonu")
        assertEquals("Spor salonu", t.nesneAdi)
        assertFalse(RutinIsUretici.cumle(t, false).contains('\n'))
        val u = rutin("a".repeat(200))
        assertTrue(u.nesneAdi!!.length < 100)
        assertTrue(u.nesneAdi!!.endsWith("…"))
    }

    @Test
    fun yokOlanMaddeyiUnutmakSilindiDemez() {
        val k = EzberKurgusu(ezberGunleri(30) { t, _ -> ezberGunu(t, ilkDokunus = 450) })
        hesapla(k, PZT.plusDays(29))
        assertFalse(k.motor.unutOnizle("ilgi.medya:yok").metin.contains("silinecek"))
        val s = k.motor.unut("ilgi.medya:yok")
        assertEquals(0, s.hamSatir)
        assertFalse(s.metin, s.metin.contains("silindi"))
    }

    @Test
    fun geceRutiniBitmemisGeceyiKacirmaSaymaz() {
        // Cuma geceleri 01:00'de (Cumartesi) "Okuma" biter; 4. hafta kaçar. Hesap 7. haftanın Cumartesi gecesi
        // 00:30'unda: o gecenin işi henüz bitmedi ve Cumartesi bitmedi.
        val cumartesi = PZT.plusDays(6 * 7 + 5L)
        val gunler = ezberGunleri(6 * 7 + 6) { t, i ->
            val isli = t.dayOfWeek == DayOfWeek.SATURDAY && i / 7 in setOf(0, 1, 2, 4, 5)
            ezberGunu(t, tamamlandi = t != cumartesi, isler = if (isli) listOf(EzberIsi("Okuma", 60)) else emptyList())
        }
        val t = RutinIsUretici.son(gunler).single()
        assertEquals("rutin.is:okuma:5:gece", t.anahtar)
        assertEquals(Dayanak(6, 5, DayanakBirimi.HAFTA, PZT.plusDays(4), PZT.plusDays(5 * 7 + 4L)), t.dayanak)
    }

    @Test
    fun ilkDokunusTahminiUyanmayiTekrarlamaz() {
        fun turler(saglik: Boolean) = RitimUretici.son(
            ezberGunleri(28) { t, _ -> ezberGunu(t, ilkDokunus = 425, uyku = EzberUyku(-30, 420, saglik)) },
        ).map { it.tur }.toSet()
        assertEquals(setOf(MaddeTuru.RITIM_UYANMA, MaddeTuru.RITIM_YATMA), turler(saglik = false))
        assertEquals(setOf(MaddeTuru.RITIM_UYANMA, MaddeTuru.RITIM_YATMA, MaddeTuru.RITIM_ILK_DOKUNUS), turler(saglik = true))
    }

    @Test
    fun gecmisZamanliMaddeBeriDemez() {
        val k = EzberKurgusu(
            ezberGunleri(70) { t, i -> ezberGunu(t, isler = if (t.dayOfWeek == DayOfWeek.THURSDAY && i < 35) listOf(EzberIsi("Spor", 19 * 60)) else emptyList()) },
        )
        hesapla(k, PZT.plusDays(69))
        val m = k.madde(SPOR)!!
        assertEquals(MaddeHali.SOLUYOR, m.hal)
        assertTrue(m.cumle, m.cumle.endsWith("bitiriyordun."))
        assertFalse(m.dayanakMetni, m.dayanakMetni.contains("beri"))
        assertTrue(m.dayanakMetni, m.dayanakMetni.contains("–"))
        assertNotNull(m.dayanakMetni)
    }
}
