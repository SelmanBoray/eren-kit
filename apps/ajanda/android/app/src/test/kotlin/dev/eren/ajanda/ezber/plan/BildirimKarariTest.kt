package dev.eren.ajanda.ezber.plan

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Bildirilen olay (EZBER.md §4.2 "bildirim", §4.3): karşı taraf kullanıcıya gün ve saatli bir olay bildirir ("yarın 9da
 * iş var"). Başlık "{Olay} ({konuşma} yazdı)" (grupta "{Olay} ({grup} grubunda)"). Birebirde an tek ve açıksa kesin
 * (kullanıcı kararı 2026-12-04: kendiliğinden eklenir; onay yolu yok, gerekçe yalnız BILDIRIM); parçasız saatin olağan
 * okuması yoksa ([OlaganSaat]) fiş, 7-11'de iki seçenek. Grupta en çok fiş. Uydurma iletiler; referans perşembe
 * 3 Aralık 2026 14:00.
 */
class BildirimKarariTest {
    private val ist = ZoneId.of("Europe/Istanbul")
    private val t0: Instant = LocalDateTime.of(2026, 12, 3, 14, 0).atZone(ist).toInstant()
    private val deniz = Konusma("k1", "Deniz", grup = false)
    private val ekip = Konusma("g1", "Kurgu Ekip", grup = true)

    private fun an(g: Int, s: Int, d: Int = 0) = LocalDateTime.of(2026, 12, g, s, d)
    private fun isle(metin: String, kim: GonderenTuru = GonderenTuru.KARSI, konusma: Konusma = deniz, t: PlanTakipcisi = PlanTakipcisi()) =
        t.isle(konusma, Ileti(metin, t0, kim))

    private fun fis(metin: String): PlanBulgusu {
        val b = isle(metin).single()
        assertEquals(metin, PlanSinifi.FIS, b.sinif)
        assertTrue(metin, Gerekce.BILDIRIM in b.gerekceler)
        assertNull(metin, b.yol)
        assertFalse(metin, OtomatikUygunluk.uygun(b))
        return b
    }

    /** Birebir kesin bildirim: tek an, gerekçe yalnız BILDIRIM, onay yolu yok, kendiliğinden eklemeye uygun. */
    private fun kesin(metin: String, an: LocalDateTime): PlanBulgusu {
        val b = isle(metin).single()
        assertEquals(metin, PlanSinifi.KESIN, b.sinif)
        assertEquals(metin, setOf(Gerekce.BILDIRIM), b.gerekceler)
        assertNull(metin, b.yol)
        assertEquals(metin, listOf(an), b.secenekler)
        assertTrue(metin, OtomatikUygunluk.uygun(b))
        return b
    }

    @Test
    fun kullanicininIletisiVeYakinBicimleri() {
        for (m in listOf("yarın 9da iş var", "yarın 9'da iş var", "yarin 9da is var", "YARIN 9DA İŞ VAR", "yarın saat 9da iş var",
            "Yarın saat 9'da iş var.", "yarın 9'da işin var", "yarın 9da iş var haberin olsun", "yarın 9da işin var, erken yat")) {
            val b = kesin(m, an(4, 9))
            assertEquals(m, "İş (Deniz yazdı)", b.baslik)
            assertEquals(m, Etkinlik.IS, b.etkinlik)
        }
        assertEquals("yarın 9da", kesin("yarın 9da iş var", an(4, 9)).ifade)
        assertEquals("yarın saat 9'da", kesin("Yarın saat 9'da iş var.", an(4, 9)).ifade.lowercase())
        kesin("yarın sabah 9da iş var", an(4, 9))
        // Gün parçası söylenmişse saat tektir: olağan olmasa da söylenen eklenir.
        kesin("yarın akşam 9'da iş var", an(4, 21))
        kesin("yarın 21:00'de iş var", an(4, 21))
    }

    @Test
    fun digerOlaylar() {
        fun kesinMi(m: String, baslik: String, an: LocalDateTime) = assertEquals(m, baslik, kesin(m, an).baslik)
        fun fisMi(m: String, baslik: String, secenekler: List<LocalDateTime>) {
            val b = fis(m)
            assertEquals(m, baslik, b.baslik)
            assertEquals(m, secenekler, b.secenekler)
            assertEquals(m, setOf(Gerekce.BILDIRIM, Gerekce.BELIRSIZ_SAAT), b.gerekceler)
        }
        kesinMi("yarın sabah 8'de nöbetin var", "Nöbet (Deniz yazdı)", an(4, 8))
        kesinMi("salı 3'te doktor randevun var", "Randevu (Deniz yazdı)", an(8, 15))
        kesinMi("pazartesi 14:00'te toplantı olacak", "Toplantı (Deniz yazdı)", an(7, 14))
        kesinMi("cumartesi 10'da sınav var", "Sınav (Deniz yazdı)", an(5, 10))
        kesinMi("çarşamba 16:00'da dişçi randevun var", "Randevu (Deniz yazdı)", an(9, 16))
        // Olağan okuması olmayan parçasız saat: fiş (kabul örneği "9da görüşme var" iki seçenekli fiş).
        fisMi("yarın 9da görüşme var", "Görüşme (Deniz yazdı)", listOf(an(4, 9), an(4, 21)))
        fisMi("yarın 10'da iş görüşmen var", "Görüşme (Deniz yazdı)", listOf(an(4, 10), an(4, 22)))
        fisMi("yarın 9da toplantınız var", "Toplantı (Deniz yazdı)", listOf(an(4, 9), an(4, 21)))
        fisMi("bugün 6da antrenman var", "Antrenman (Deniz yazdı)", listOf(an(3, 18)))
        fisMi("yarın 8de nöbetin var", "Nöbet (Deniz yazdı)", listOf(an(4, 8), an(4, 20)))
    }

    /**
     * Olağan saat aralıklarının iki yanı tanıyıcının içinden ([OlaganSaat]; aralıkların kendisi `OlaganSaatTest`'te):
     * aralığa tek okuması düşen parçasız saat kesin, düşmeyen fiş.
     */
    @Test
    fun olaganSaatSinirlari() {
        // iş, mesai 07-16
        kesin("yarın 7de iş var", an(4, 7)); fis("yarın 6da iş var")
        kesin("yarın 4te işin var", an(4, 16)); fis("yarın 5te iş var")
        kesin("yarın 11de mesain var", an(4, 11)); kesin("yarın 1de mesai var", an(4, 13))
        // sınav 08-17
        kesin("yarın 8de sınav var", an(4, 8)); fis("yarın 7de sınav var")
        kesin("yarın 5te sınavın var", an(4, 17)); fis("yarın 6da sınav var")
        // ders, doktor, dişçi, randevu 09-17
        kesin("yarın 9da ders var", an(4, 9)); fis("yarın 8de ders var")
        kesin("yarın 5te ders var", an(4, 17)); fis("yarın 6da ders var")
        kesin("yarın 9da doktorun var", an(4, 9)); fis("yarın 8de doktorun var")
        kesin("yarın 5te dişçin var", an(4, 17)); fis("yarın 7de dişçin var")
        kesin("yarın 9da randevun var", an(4, 9)); fis("yarın 8de randevun var")
        // toplantı, görüşme, sunum, prova, kurs, antrenman, etüt 13-17 (yalnız öğleden sonra 1-5)
        kesin("yarın 1de toplantı var", an(4, 13)); fis("yarın 11de toplantı var")
        kesin("yarın 5te toplantı var", an(4, 17)); fis("yarın 6da toplantı var")
        kesin("yarın 3te görüşmen var", an(4, 15)); kesin("yarın 2de sunumun var", an(4, 14))
        kesin("yarın 4te provan var", an(4, 16)); kesin("yarın 3te kursun var", an(4, 15))
        kesin("yarın 5te antrenman var", an(4, 17)); kesin("yarın 1de etüdün var", an(4, 13))
        fis("yarın 10da kurs var"); fis("yarın 9da etüt var"); fis("yarın 11de sunum var")
        // vardiya, nöbet: aralık yok, her parçasız saat fiş; açık saat kesin.
        fis("yarın 7de vardiyan var"); fis("yarın 3te vardiya var"); fis("yarın 9da nöbetin var")
        kesin("yarın 15:00'te vardiyan var", an(4, 15)); kesin("yarın gece 11de nöbetin var", an(4, 23))
    }

    /**
     * Olağan okuma geçmişte kaldıysa olay geçmiştir: ne kesin ne fiş. Gece yarısından sonra (00-05) "yarın" hangi gün
     * belli değil: açık saat de olsa kendiliğinden eklenmez (gece yarısı kuşkusu: en çok fiş).
     */
    @Test
    fun gecmisOlaganOkumaVeGeceYarisi() {
        assertEquals(emptyList<PlanBulgusu>(), isle("bugün 9da iş var"))
        assertEquals(emptyList<PlanBulgusu>(), isle("bugün 11de ders var"))
        kesin("bugün 4te iş var", an(3, 16))
        val gece = LocalDateTime.of(2026, 12, 4, 0, 40).atZone(ist).toInstant()
        for (m in listOf("yarın 15:00'te iş var", "yarın 9da iş var")) {
            val l = PlanTakipcisi().isle(deniz, Ileti(m, gece, GonderenTuru.KARSI))
            assertTrue("$m: $l", l.all { it.sinif == PlanSinifi.FIS && Gerekce.GECE_YARISI in it.gerekceler })
            assertTrue(m, l.none(OtomatikUygunluk::uygun))
        }
    }

    @Test
    fun fisDogmayanlar() {
        val yok = listOf(
            "yarın 9da maç var", "saat 5'te tren var", "akşam 8'de dizinin yeni bölümü var", "yarın 9'da işim var",
            "dün 9'da iş vardı", "9'da iş var mı", "yarın 9da iş var mı?", "patron yarın 9da iş var dedi",
            "yarın 9da iş var hahaha şaka", "Doğrulama kodunuz 4821. Yarın 9'da randevunuz var", "yarın 9da işi var",
            "yarın 9da iş yok", "yarın 9da iş var gelemem", "yarın 9da toplantım var", "belki yarın 9da iş var",
            "her pazartesi 9da toplantı var", "yarın 9da elektrik kesintisi var", "benim yarın 9da iş var",
            "yarın 9da çıkıyorum akşam toplantı var", "yarın 9da sınav var değil mi", "yarın 9 ile 11 arası sınav var",
            "yarın iş var", "9da iş var", "yarın 9da kardeşimin sınavı var", "yarın 9da iş var dedin ya",
        )
        for (m in yok) assertEquals(m, emptyList<PlanBulgusu>(), isle(m))
        assertEquals("kullanıcının kendi iletisi", emptyList<PlanBulgusu>(), isle("yarın 9da iş var", GonderenTuru.BEN))
        assertEquals("gönderen bilinmiyor", emptyList<PlanBulgusu>(), isle("yarın 9da iş var", GonderenTuru.BILINMIYOR))
    }

    /**
     * Grup (kullanıcı kararı): bütün gruba söylenen olay fiş olur, başlıkta yalnız grubun adı; gerekçe GRUP da taşır.
     * Bir üyeye adıyla ya da tekil "sen"le söylenen, alt topluluğa ya da başkasına ait olay fiş olmaz.
     */
    @Test
    fun grupBildirimi() {
        fun grupFisi(m: String, t: PlanTakipcisi = PlanTakipcisi()): PlanBulgusu {
            val b = isle(m, konusma = ekip, t = t).single()
            assertEquals(m, PlanSinifi.FIS, b.sinif)
            assertTrue(m, Gerekce.BILDIRIM in b.gerekceler && Gerekce.GRUP in b.gerekceler)
            assertNull(m, b.yol)
            return b
        }
        val ornek = grupFisi("yarın 10'da toplantı var")
        assertEquals("Toplantı (Kurgu Ekip grubunda)", ornek.baslik)
        assertEquals(listOf(an(4, 10), an(4, 22)), ornek.secenekler)
        assertEquals(setOf(Gerekce.BILDIRIM, Gerekce.GRUP, Gerekce.BELIRSIZ_SAAT), ornek.gerekceler)
        assertEquals("yarın 10'da", ornek.ifade)
        assertEquals(listOf(an(4, 9)), grupFisi("yarın sabah 9da toplantı var").secenekler)
        for (m in listOf("Arkadaşlar yarın 10'da toplantı var", "Hatırlatma: yarın 15:00'te toplantı var",
            "yarın 10da toplantınız var", "cuma 11de sunum var arkadaşlar", "yarın 10'da ofiste toplantı var",
            "Merhaba arkadaşlar, cuma 16:00'da toplantı var haberiniz olsun", "salı 13:30'da sınav var unutmayın")) {
            grupFisi(m)
        }
        assertEquals("Nöbet (Kurgu Ekip grubunda)", grupFisi("herkese duyuru, cumartesi sabah 8'de nöbet var").baslik)

        val yok = listOf(
            "Ayşe yarın 9'da nöbetin var", "yarın 9da nöbetin var", "@Can yarın 10'da sunumun var",
            "satış ekibi yarın 10da toplantınız var", "Elif ile Burak, cuma 11'de sunumunuz var", "yarın 10'da toplantım var",
            "yarın 10'da Deniz'in sınavı var", "yarın 10da toplantı var, ben gelemem", "yarın 10da toplantı var ama ben yokum",
            "yarın 9'da iş var haberin olsun", "yarın 9da maç var", "her pazartesi 10da toplantı var", "yarın toplantı var",
            "yarın 10'da toplantı var mı", "Ali yarın 10da toplantı var dedi", "yarın 10'da haftalık toplantı var",
        )
        for (m in yok) assertEquals(m, emptyList<PlanBulgusu>(), isle(m, konusma = ekip))
        assertEquals("kullanıcının kendi iletisi", emptyList<PlanBulgusu>(), isle("yarın 10'da toplantı var", GonderenTuru.BEN, ekip))
        assertEquals("gönderen bilinmiyor", emptyList<PlanBulgusu>(), isle("yarın 10'da toplantı var", GonderenTuru.BILINMIYOR, ekip))
        // Birebirde tekil ikinci kişi ve sade olmayan ileti bildirim sayılmayı sürdürür (birebirde kesin).
        assertEquals("Nöbet (Deniz yazdı)", kesin("yarın sabah 8'de nöbetin var", an(4, 8)).baslik)
        assertEquals("İş (Deniz yazdı)", kesin("yarın 9da işin var, erken yat", an(4, 9)).baslik)
        // Grupta olağan okuma da kesinleştirmez: "yarın 9da iş var" grupta iki seçenekli fiş.
        assertEquals(listOf(an(4, 9), an(4, 21)), grupFisi("arkadaşlar yarın 9da iş var").secenekler)
        assertFalse(OtomatikUygunluk.uygun(grupFisi("yarın sabah 10'da toplantı var")))
    }

    /** Grupta kesinlik açılsa bile (§11 soru 6) bildirim kesinleşmez; ardından gelen onaylar bir şey doğurmaz. */
    @Test
    fun grupBildirimiKesinlesmez() {
        val t = PlanTakipcisi(grupKesinOlabilir = true)
        assertEquals(PlanSinifi.FIS, isle("yarın sabah 10'da toplantı var", konusma = ekip, t = t).single().sinif)
        assertTrue(t.bekleyenTeklifler(t0).isEmpty())
        assertEquals(emptyList<PlanBulgusu>(), t.isle(ekip, Ileti("tamam", t0.plusSeconds(60), GonderenTuru.KARSI)))
        assertEquals(emptyList<PlanBulgusu>(), t.isle(ekip, Ileti("tamam görüşürüz", t0.plusSeconds(120), GonderenTuru.BEN)))
    }

    /** Başlığa giren ad tek satır, denetim ve yön karakterlerinden arınmış ve sınırlı. */
    @Test
    fun basliktakiAdTemiz() {
        val kirli = Konusma("g2", "Kurgu‮ Ekip\n​Grubu" + "x".repeat(80), grup = true)
        val b = isle("yarın sabah 10'da toplantı var", konusma = kirli).single()
        val ad = b.baslik.removePrefix("Toplantı (").removeSuffix(" grubunda)")
        assertEquals("Kurgu Ekip Grubu" + "x".repeat(Sozluk.AD_EN_UZUN - 16), ad)
        assertTrue(b.baslik.none { Character.getType(it) == Character.FORMAT.toInt() || Character.isISOControl(it) })
    }

    /**
     * Bildirim teklif değildir: birebirde kesin çıksa da bekleyen teklif doğmaz, ardından gelen "tamam" bir şey
     * doğurmaz; aynı bildirim yinelenince ikinci kez çıkmaz. Fiş kalan bildirimi de "tamam" kesinleştiremez.
     */
    @Test
    fun teklifDegildir() {
        val t = PlanTakipcisi()
        assertEquals(PlanSinifi.KESIN, isle("yarın sabah 9da iş var", t = t).single().sinif)
        assertTrue(t.bekleyenTeklifler(t0).isEmpty())
        assertEquals(emptyList<PlanBulgusu>(), t.isle(deniz, Ileti("tamam", t0.plusSeconds(60), GonderenTuru.BEN)))
        assertEquals(emptyList<PlanBulgusu>(), t.isle(deniz, Ileti("tamam", t0.plusSeconds(120), GonderenTuru.KARSI)))
        assertEquals(emptyList<PlanBulgusu>(), t.isle(deniz, Ileti("yarın 9da iş var", t0.plusSeconds(180), GonderenTuru.KARSI)))

        val t2 = PlanTakipcisi()
        assertEquals(PlanSinifi.FIS, isle("yarın 9da görüşme var", t = t2).single().sinif)
        assertTrue(t2.bekleyenTeklifler(t0).isEmpty())
        assertEquals(emptyList<PlanBulgusu>(), t2.isle(deniz, Ileti("tamam", t0.plusSeconds(60), GonderenTuru.BEN)))
    }

    /**
     * Bekleyen teklife cevap: kullanıcı "yarın 3te kahve içelim mi?" diye sordu, karşı taraf "yarın 3te iş var" dedi.
     * Bağlamda bir özürdür: kesinleşmez, kendiliğinden eklenmez; en çok fiş (TEKLIFE_CEVAP). Teklif bekler durumda kalır.
     * Teklif yokken aynı ileti yine kesindir.
     */
    @Test
    fun bekleyenTeklifeCevapKesinlesmez() {
        for ((teklif, cevap) in listOf(
            "yarın 3te kahve içelim mi?" to "yarın 3te iş var",
            "yarın akşam 7de buluşalım mı" to "yarın 18:00'de toplantı var",
            "yarın 3te kahve içelim mi?" to "yarın 9da iş var",
        )) {
            val t = PlanTakipcisi()
            assertEquals(teklif, PlanSinifi.FIS, t.isle(deniz, Ileti(teklif, t0, GonderenTuru.BEN)).single().sinif)
            val l = t.isle(deniz, Ileti(cevap, t0.plusSeconds(120), GonderenTuru.KARSI))
            assertTrue("$cevap: $l", l.isNotEmpty() && l.all { it.sinif == PlanSinifi.FIS && Gerekce.TEKLIFE_CEVAP in it.gerekceler })
            assertTrue(cevap, l.none(OtomatikUygunluk::uygun))
            assertEquals(teklif, 1, t.bekleyenTeklifler(t0.plusSeconds(120)).size)
        }
        // Teklif başka bir konuşmadaysa cevap sayılmaz.
        val t = PlanTakipcisi()
        t.isle(Konusma("k2", "Ece", grup = false), Ileti("yarın 3te kahve içelim mi?", t0, GonderenTuru.BEN))
        assertEquals(PlanSinifi.KESIN, t.isle(deniz, Ileti("yarın 9da iş var", t0.plusSeconds(120), GonderenTuru.KARSI)).single().sinif)
    }

    /**
     * Saatsiz teklife cevap: kullanıcı "yarın kahve içelim mi?" ya da "yarın akşam görüşelim mi?" diye sordu (saat yok,
     * bekleyen teklif doğmaz), karşı taraf "yarın 9da iş var" dedi. Bu da bir özürdür: kesinleşmez, en çok fiş
     * (TEKLIFE_CEVAP). Teklif yokken, başka konuşmadaysa ya da 24 saatten eskiyse aynı ileti yine kesindir.
     */
    @Test
    fun saatsizTeklifeCevapKesinlesmez() {
        for ((teklif, cevap) in listOf(
            "yarın kahve içelim mi?" to "yarın 9da iş var",
            "yarın akşam görüşelim mi?" to "yarın 9da iş var",
            "yarın kahve içelim mi?" to "yarın sabah 10'da toplantı var",
        )) {
            val t = PlanTakipcisi()
            t.isle(deniz, Ileti(teklif, t0, GonderenTuru.BEN))
            assertTrue("saatsiz teklif bekleyen teklif doğurmaz", t.bekleyenTeklifler(t0).isEmpty())
            val kayit = t.saatsizTeklifler(t0)
            assertEquals(teklif, listOf(""), kayit.map { it.ifade })
            val l = t.isle(deniz, Ileti(cevap, t0.plusSeconds(120), GonderenTuru.KARSI))
            assertTrue("$teklif / $cevap: $l", l.isNotEmpty() && l.all { it.sinif == PlanSinifi.FIS && Gerekce.TEKLIFE_CEVAP in it.gerekceler })
            assertTrue(cevap, l.none(OtomatikUygunluk::uygun))
            // Saklanıp geri yüklenen bağlam (süreç yeniden başladı) da aynı sonucu verir.
            val geri = PlanTakipcisi(baslangic = kayit).isle(deniz, Ileti(cevap, t0.plusSeconds(120), GonderenTuru.KARSI))
            assertTrue("$teklif / $cevap (geri yüklenen): $geri", geri.isNotEmpty() && geri.all { it.sinif == PlanSinifi.FIS })
        }
        // Teklif yokken kabul örneği kendiliğinden eklenir: yarın 09:00.
        val yok = PlanTakipcisi()
        assertEquals(listOf(an(4, 9)), yok.isle(deniz, Ileti("yarın 9da iş var", t0, GonderenTuru.KARSI)).single { it.sinif == PlanSinifi.KESIN }.secenekler)
        // Teklif başka bir konuşmadaysa cevap sayılmaz.
        val baska = PlanTakipcisi()
        baska.isle(Konusma("k2", "Ece", grup = false), Ileti("yarın kahve içelim mi?", t0, GonderenTuru.BEN))
        assertEquals(PlanSinifi.KESIN, baska.isle(deniz, Ileti("yarın 9da iş var", t0.plusSeconds(120), GonderenTuru.KARSI)).single().sinif)
        // Teklifin üstünden 24 saatten çok geçtiyse cevap sayılmaz.
        val eski = PlanTakipcisi()
        eski.isle(deniz, Ileti("bugün kahve içelim mi?", t0.minusSeconds(25 * 3600L), GonderenTuru.BEN))
        assertEquals(PlanSinifi.KESIN, eski.isle(deniz, Ileti("yarın 9da iş var", t0, GonderenTuru.KARSI)).single().sinif)
    }

    /**
     * Olağan aralık bir başlangıç saati aralığıdır (§4.3): son saatin ötesindeki dakikalı okuma dışarıdadır (16:30 iş
     * aralığı 07-16'nın dışında), ilk saatin öncesi de. Kuşkuda fiş.
     */
    @Test
    fun olaganSaatDakikalari() {
        kesin("yarın 7.30da iş var", an(4, 7, 30)); kesin("yarın 3.45te iş var", an(4, 15, 45))
        fis("yarın 4.30da iş var"); fis("yarın 6.30da iş var")
        kesin("yarın 1.30da toplantı var", an(4, 13, 30)); kesin("yarın 4.30da toplantı var", an(4, 16, 30))
        fis("yarın 5.30da toplantı var"); fis("yarın 11.30da toplantı var")
        kesin("yarın 9.30da ders var", an(4, 9, 30)); fis("yarın 8.30da ders var"); fis("yarın 5.30da ders var")
        kesin("yarın 8.15te sınav var", an(4, 8, 15)); fis("yarın 5.15te sınav var")
    }

    /** Ortak plan yolu değişmez: bildirim biçimli ama davet, ya da sözlüğe yeni giren sözcük etkinlik sayılmaz. */
    @Test
    fun ortakPlanDegismez() {
        val davet = isle("yarın 3te toplantı var gelir misin").single()
        assertEquals("Deniz ile toplantı", davet.baslik)
        assertTrue(Gerekce.BILDIRIM !in davet.gerekceler)
        assertEquals("Deniz ile kahve", isle("yarın 3te iş çıkışı kahve içelim mi").single().baslik)
        assertNull(Sozluk.etkinlik("yarin 5te is cikisi"))
        assertNull(Sozluk.etkinlik("cumartesi sinav var"))
    }
}
