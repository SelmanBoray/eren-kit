package dev.eren.ajanda.gozlem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * Çalan medya kaynağının gözden geçirme düzeltmeleri (motor tarafı: 200 dönem sınırı, olaysız yoklamaların yazımı,
 * silme sırasında çalan oturum, ad budamasının beklemeye takılması). Her sınama gözden geçirmedeki senaryoyu yeniden
 * üretir ve düzeltmeden önce düşer.
 */
class MedyaDuzeltmeTest {
    private val depo = BellekGozlemDeposu()
    private val kayit = GozlemKayitlari(depo)
    private val saat = SabitSaat(zaman("2026-03-12T12:00"))
    private val medya = SahteMedya(bagli = an("2026-03-12T08:00"))
    private val motor = GozlemMotoru(depo, GozlemKaynaklari(medya = medya), saat)
    private val hepsi = Long.MAX_VALUE / 4

    private fun bagli() = medya.bagli!!

    // ---- 200 dönem sınırı ------------------------------------------------------------------------------------------

    /**
     * Dinleyici her gün yeniden bağlanıyor (süreç gece öldürülüyor): 260 gün sonra 260 kapsam dönemi var. Eski günlerin
     * dinlemesi ekrandan düşmemeli (süre ve uygulama 400 gün saklanır).
     */
    @Test
    fun ikiYuzdenCokBaglantidanSonraEskiGununDinlemesiDurur() {
        val gun0 = LocalDate.of(2025, 6, 1)
        fun t(g: Int, s: String) = ZonedDateTime.of(gun0.plusDays(g.toLong()), LocalTime.parse(s), IST)
        for (g in 0 until 260) {
            medya.bagli = t(g, "09:00").toInstant().toEpochMilli()
            saat.simdi = t(g, "10:00")
            motor.medyaOlaylari(
                listOf(
                    MedyaOlayi(t(g, "09:10").toInstant().toEpochMilli(), MedyaOlayTuru.BASLADI, "g$g", "ornek.muzik", "Parça $g"),
                    MedyaOlayi(t(g, "09:50").toInstant().toEpochMilli(), MedyaOlayTuru.BITTI, "g$g"),
                ),
                bagli(),
            )
            motor.topla()
        }
        assertEquals("her bağlantı ayrı dönemdir", 260, kayit.imlec(Kaynak.MEDYA).kapsam.size)

        val eski = motor.gun(gun0.plusDays(5))
        assertEquals("254 gün önceki dinleme hâlâ görünür", 40, eski.ozet.medyaDk)
        val o = eski.halka.medya.single()
        assertEquals("Müzik", o.kaynakAdi)
        assertEquals(40 * 60_000L, o.sureMs)
        assertTrue(eski.halka.gozlendi(Kaynak.MEDYA, t(5, "09:30").toInstant().toEpochMilli()))
        assertFalse("bağlantının dışı yine bilinmiyor", eski.halka.gozlendi(Kaynak.MEDYA, t(5, "15:00").toInstant().toEpochMilli()))
        // Geçmişin tamamı: hiçbir günün dinlemesi kaybolmadı.
        assertEquals(260, motor.gecmis().count { it.medyaDk == 40 })
    }

    // ---- olaysız yoklamalar ----------------------------------------------------------------------------------------

    /** Oynatma durumunu saniyede birkaç kez yayınlayan uygulama: olay çıkmayan çağrılar depoya yazmamalı. */
    @Test
    fun olaysizYoklamaSikGelinceDiskeYazilmaz() {
        motor.medyaOlaylari(listOf(MedyaOlayi(an("2026-03-12T11:50"), MedyaOlayTuru.BASLADI, "s1", "ornek.video", "Uzun Video")), bagli())
        val surum = depo.surum
        repeat(100) { i ->
            saat.simdi = zaman("2026-03-12T12:00").plusNanos((i + 1) * 200_000_000L)
            motor.medyaOlaylari(emptyList(), bagli())
        }
        assertEquals("olay çıkarmayan sık yoklamalar depoya yazmaz", surum, depo.surum)
        // Dakikalık yoklama yine kapsamı uzatır (süreç ölürse kapsam en çok bir dakika eksik kalır).
        saat.simdi = zaman("2026-03-12T12:01")
        motor.medyaOlaylari(emptyList(), bagli())
        assertEquals(an("2026-03-12T12:01"), kayit.imlec(Kaynak.MEDYA).kapsam.single().bitMs)
    }

    // ---- silme sırasında çalan oturum ------------------------------------------------------------------------------

    /** İki saatlik yayın çalarken "Kulis geçmişini sil": yayının sonradan gelen adı sahipsiz satır olarak yazılmamalı. */
    @Test
    fun gecmisSilinirkenCalanOturumunAdiSonradanYazilmaz() {
        motor.medyaOlaylari(listOf(MedyaOlayi(an("2026-03-12T11:00"), MedyaOlayTuru.BASLADI, "c1", "ornek.video", "Canlı Yayın")), bagli())
        saat.simdi = zaman("2026-03-12T12:30")
        Kaynak.entries.forEach { motor.kaynagiSil(it) }
        // Yayın sürüyor; uygulama kanalı ve uzunluğu sonradan yolluyor (silinen oturumun kimliğiyle).
        saat.simdi = zaman("2026-03-12T12:40")
        motor.medyaOlaylari(listOf(MedyaOlayi(an("2026-03-12T12:40"), MedyaOlayTuru.AD, "c1", null, "Canlı Yayın", "Kanal", 7_200_000)), bagli())
        assertTrue("silinen oturumun adı geri yazılmaz", kayit.medyaAdlari(0, hepsi).isEmpty())
        assertNull(depo.ilkAn(Defter.MEDYA_AD))
    }

    // ---- ad budaması -----------------------------------------------------------------------------------------------

    /**
     * Telefon beş günde bir açılıyor: her toplama öncekinden iki günden uzun sonra gelir (saat sıçraması şüphesi her
     * seferinde yenilenir). Adlar yine de budanmalı; süre ve uygulama kalmalı.
     */
    @Test
    fun telefonSikSikUzunKapaliKalsaDaAdlarBudanir() {
        motor.medyaOlaylari(
            listOf(
                MedyaOlayi(an("2026-03-12T11:30"), MedyaOlayTuru.BASLADI, "e1", "ornek.video", "Eski Başlık", "Eski Kanal"),
                MedyaOlayi(an("2026-03-12T12:00"), MedyaOlayTuru.BITTI, "e1"),
            ),
            bagli(),
        )
        motor.topla()
        assertEquals(listOf("Eski Başlık"), kayit.medyaAdlari(0, hepsi).map { it.baslik })
        val gun0 = saat.simdi
        for (g in 5..130 step 5) {
            saat.simdi = gun0.plusDays(g.toLong())
            motor.topla()
        }
        assertTrue("130 gün sonra ad hâlâ duruyor", kayit.medyaAdlari(0, hepsi).isEmpty())
        assertEquals("süre ve uygulama durur", 1, kayit.medya(0, hepsi).count { it.tur == MedyaOlayTuru.BASLADI })
    }

    private fun eskiOturum() {
        motor.medyaOlaylari(
            listOf(
                MedyaOlayi(an("2026-03-12T11:30"), MedyaOlayTuru.BASLADI, "e1", "ornek.video", "Eski Başlık", "Eski Kanal"),
                MedyaOlayi(an("2026-03-12T12:00"), MedyaOlayTuru.BITTI, "e1"),
            ),
            bagli(),
        )
        motor.topla()
    }

    /** Sıçrama koruması yerinde: yanlışlıkla yıllar ileri alınan saat bir toplamada ne adları ne süreleri siler. */
    @Test
    fun saatYillarcaIleriAlinincaGecmisSilinmez() {
        eskiOturum()
        val gun0 = saat.simdi
        for (g in 1..10) {
            saat.simdi = gun0.plusDays(g.toLong())
            motor.topla()
        }
        // Saat üç yıl ileri alındı; bir gün öyle kaldı.
        saat.simdi = gun0.plusDays(10).plusYears(3)
        motor.topla()
        saat.simdi = saat.simdi.plusDays(1)
        motor.topla()
        assertEquals(listOf("Eski Başlık"), kayit.medyaAdlari(0, hepsi).map { it.baslik })
        assertEquals(2, kayit.medya(0, hepsi).size)
        // Düzeltildi: bekleme kalkar, budama olağan hâline döner (11 günlük kayıt yerinde).
        saat.simdi = gun0.plusDays(11)
        motor.topla()
        assertNull(kayit.ayar(GozlemToplayici.BUDAMA_BEKLE))
        assertNull(kayit.ayar(GozlemToplayici.BUDAMA_GUVENLI))
        assertEquals(listOf("Eski Başlık"), kayit.medyaAdlari(0, hepsi).map { it.baslik })
    }

    /** Tek sıçrama (telefon üç gün kapalı kaldı): ömrü sıçramadan bağımsız dolmuş adlar bir hafta beklemeden silinir. */
    @Test
    fun sicramadanSonraOmruDolmusAdlarBeklemedenBudanir() {
        eskiOturum()
        val gun0 = saat.simdi
        for (g in 1..89) {
            saat.simdi = gun0.plusDays(g.toLong())
            motor.topla()
        }
        assertEquals(1, kayit.medyaAdlari(0, hepsi).size)
        // Üç gün kapalı; açılınca güvenilen saat 89. gündür: ad henüz 90 günü doldurmadı sayılır.
        saat.simdi = gun0.plusDays(92)
        motor.topla()
        assertEquals("sıçramanın kendisi yüzünden silinmez", 1, kayit.medyaAdlari(0, hepsi).size)
        // İki gün sonra güvenilen saat 91. gün: ad gider (eskiden bekleme 99. güne dek sürerdi).
        saat.simdi = gun0.plusDays(93)
        motor.topla()
        saat.simdi = gun0.plusDays(94)
        motor.topla()
        assertTrue(kayit.medyaAdlari(0, hepsi).isEmpty())
    }

    // ---- dönem arşivi ----------------------------------------------------------------------------------------------

    @Test
    fun eskiDonemlerArsivdeDururImlecKucukKalirSilmeIkisiniDeSiler() {
        var im = GozlemKayitlari.Imlec(null, null)
        for (i in 0 until 100) im = im.ilerle(1_000L * i + 500, okunanBas = 1_000L * i, saklamaMs = GozlemToplayici.DONEM_SAKLAMA_MS)
        kayit.imlecYaz(Kaynak.MEDYA, im)
        assertEquals(100, im.donemler!!.size)
        assertEquals("imleç tablosu yalnız en yenileri taşır", GozlemKayitlari.SICAK_DONEM, depo.tablo("medya-imlec").getValue("kapsam").split(',').size)
        assertEquals(100 - GozlemKayitlari.SICAK_DONEM, depo.tablo("medya-donemler").size)
        assertEquals("okurken ikisi birleşir", im, kayit.imlec(Kaynak.MEDYA))

        // Arşive yazılıp imleçten düşmeden süreç öldüyse dönem iki yerde de durur: bir kez sayılır.
        val arsiv = LinkedHashMap(depo.tablo("medya-donemler"))
        val ilkSicak = im.donemler!![100 - GozlemKayitlari.SICAK_DONEM]
        arsiv[ilkSicak.basMs.toString()] = ilkSicak.bitMs.toString()
        depo.tabloYaz("medya-donemler", arsiv)
        assertEquals(im.donemler, kayit.imlec(Kaynak.MEDYA).donemler)

        // İmleç tablosu kaybolsa da (eşitlenmeden yazılır) eski günlerin kapsamı arşivden okunur.
        depo.tabloYaz("medya-imlec", emptyMap())
        assertEquals(im.donemler!!.take(100 - GozlemKayitlari.SICAK_DONEM + 1), kayit.imlec(Kaynak.MEDYA).donemler)

        // Az dönemli kaynakta arşiv tablosu hiç oluşmaz (eski biçimle aynı dosyalar).
        kayit.imlecYaz(Kaynak.EKRAN, GozlemKayitlari.Imlec(null, null).ilerle(5_000))
        assertTrue(depo.tablo("ekran-donemler").isEmpty())

        motor.kaynagiSil(Kaynak.MEDYA)
        assertTrue(depo.tablo("medya-donemler").isEmpty())
        assertTrue(kayit.imlec(Kaynak.MEDYA).kapsam.isEmpty())
    }

    // ---- silme ve yeniden açma: süren oturum -----------------------------------------------------------------------

    /** Dinleyiciyi taklit eden okuyucu: motorun "yeniden eşle" isteğini sayar ve [esle]'ye iletir. */
    private class EsleyenMedya(var bagli: Long?) : MedyaOkuyucu {
        var esle: () -> Unit = {}
        var esleme = 0
        override fun izin() = IzinDurumu.VAR
        override fun bagliBeri(): Long? = bagli
        override fun uygulama(paket: String) = MEDYA_UYGULAMALARI[paket]
        override fun yenidenEsle() {
            esleme++
            esle()
        }
    }

    private fun simdi() = saat.simdi.toInstant().toEpochMilli()

    /** Dinleyicinin çekirdeği ([MedyaAkisi]) gerçek hâliyle; gönderdikleri [m]'ye yazılır. */
    private fun canliAkis(m: GozlemMotoru, okuyucu: EsleyenMedya): MedyaAkisi {
        var sira = 0
        val akis = MedyaAkisi({ "c${++sira}" }) { olaylar -> m.medyaOlaylari(olaylar, okuyucu.bagli!!) }
        okuyucu.esle = { akis.yenidenGoster(simdi()) }
        return akis
    }

    /** İki saatlik yayın çalarken geçmiş silinir: yayının kalanı "gözlendi, bir şey çalmadı" olmamalı. */
    @Test
    fun gecmisSilinirkenCalanIceriginKalaniYenidenYazilir() {
        val okuyucu = EsleyenMedya(an("2026-03-12T08:00"))
        val m = GozlemMotoru(depo, GozlemKaynaklari(medya = okuyucu), saat)
        val akis = canliAkis(m, okuyucu)
        val yayin = Any()
        saat.simdi = zaman("2026-03-12T11:00")
        akis.gor(simdi(), yayin, MedyaAni("ornek.video", caliyor = true, baslik = "Canlı Yayın"))
        saat.simdi = zaman("2026-03-12T12:30")
        Kaynak.entries.forEach { m.kaynagiSil(it) }
        assertEquals("motor dinleyiciden süren oturumları baştan göstermesini ister", 1, okuyucu.esleme)
        // Yayın 13:30'a dek sürer; uygulama kanalı sonradan yollar.
        saat.simdi = zaman("2026-03-12T12:40")
        akis.ad(simdi(), yayin, "Canlı Yayın", "Kanal", null)
        saat.simdi = zaman("2026-03-12T13:30")
        akis.durum(simdi(), yayin, caliyor = false)
        saat.simdi = zaman("2026-03-12T14:00")
        m.topla()

        val o = m.gun().halka.medya.single()
        assertEquals("yayının kalanı silme anından başlar", an("2026-03-12T12:30"), o.basMs)
        assertEquals(an("2026-03-12T13:30"), o.bitMs)
        assertEquals("Canlı Yayın", o.baslik)
        assertEquals("Kanal", o.sanatci)
        // Silinen bir buçuk saat geri gelmedi; silinen oturumun kimliğiyle hiçbir satır yazılmadı.
        assertEquals(listOf(Aralik(an("2026-03-12T12:30"), an("2026-03-12T14:00"))), kayit.imlec(Kaynak.MEDYA).kapsam)
        assertTrue(kayit.medya(0, hepsi).none { it.oturum == "c1" })
        assertTrue(kayit.medyaAdlari(0, hepsi).none { it.oturum == "c1" })
    }

    /** Kapalıyken başlamış ve hâlâ çalan içerik, kaynak yeniden açılınca açılış anından yazılır. */
    @Test
    fun kaynakYenidenAcilincaSurenOturumBastanGosterilir() {
        val okuyucu = EsleyenMedya(an("2026-03-12T08:00"))
        val m = GozlemMotoru(depo, GozlemKaynaklari(medya = okuyucu), saat)
        val akis = canliAkis(m, okuyucu)
        val calar = Any()
        saat.simdi = zaman("2026-03-12T10:00")
        m.kaynagiAc(Kaynak.MEDYA, false)
        assertEquals("kapatırken eşleme istenmez", 0, okuyucu.esleme)
        saat.simdi = zaman("2026-03-12T11:00")
        akis.gor(simdi(), calar, MedyaAni("ornek.muzik", caliyor = true, baslik = "Uzun Karışım"))
        assertTrue("kapalıyken hiçbir şey yazılmaz", kayit.medya(0, hepsi).isEmpty())
        saat.simdi = zaman("2026-03-12T12:00")
        m.kaynagiAc(Kaynak.MEDYA, true)
        assertEquals(1, okuyucu.esleme)
        saat.simdi = zaman("2026-03-12T12:20")
        akis.durum(simdi(), calar, caliyor = false)
        saat.simdi = zaman("2026-03-12T12:30")
        m.topla()
        val o = m.gun().halka.medya.single()
        assertEquals(Aralik(an("2026-03-12T12:00"), an("2026-03-12T12:20")), Aralik(o.basMs, o.bitMs))
        assertEquals("Uzun Karışım", o.baslik)
    }

    // ---- dinleyicinin çekirdeği: olaysız geri çağrı hiçbir şey göndermez -------------------------------------------

    /** Oynatma durumunu saniyede bir yayınlayan uygulama: yalnız "başladı" ve "bitti" gönderilir. */
    @Test
    fun olaysizGeriCagriGonderilmez() {
        val gonderilen = ArrayList<List<MedyaOlayi>>()
        var sira = 0
        val akis = MedyaAkisi({ "o${++sira}" }) { gonderilen.add(it) }
        val video = Any()
        akis.gor(1_000, video, MedyaAni("ornek.video", caliyor = false, baslik = "Ekmek", sanatci = "Mutfak", icerikSureMs = 600_000))
        assertTrue("çalmayan denetleyici gönderim üretmez", gonderilen.isEmpty())
        akis.durum(2_000, video, caliyor = true)
        assertEquals(1, gonderilen.size)
        // Bilinen son meta veriyle başlar: sistemden yeniden sorulmadı.
        assertEquals(listOf(MedyaOlayi(2_000, MedyaOlayTuru.BASLADI, "o1", "ornek.video", "Ekmek", "Mutfak", 600_000)), gonderilen.single())
        assertTrue(akis.calanVar)
        // Bin kez aynı durum ve aynı meta veri (konum ilerliyor, kapak görseli yükleniyor): tek gönderim yok.
        repeat(1_000) { i ->
            akis.durum(3_000L + i, video, caliyor = true)
            akis.ad(3_000L + i, video, "Ekmek", "Mutfak", 600_000)
        }
        assertEquals("olaysız geri çağrı motora hiç gitmez", 1, gonderilen.size)
        // Hali hiç görülmemiş denetleyicinin geri çağrısı da gönderilmez.
        akis.durum(5_000, Any(), caliyor = true)
        assertEquals(1, gonderilen.size)
        // Yoklama ayrı ve açıktır.
        akis.yokla()
        assertEquals(listOf(emptyList<MedyaOlayi>()), gonderilen.drop(1))
        akis.durum(9_000, video, caliyor = false)
        assertEquals(listOf(MedyaOlayi(9_000, MedyaOlayTuru.BITTI, "o1")), gonderilen.last())
        // Koparken hiçbir şey çalmıyor olsa da son yoklama gider.
        akis.kop(9_500)
        assertEquals(emptyList<MedyaOlayi>(), gonderilen.last())
        assertEquals(4, gonderilen.size)
    }

    /**
     * Servis geri çağrılarını bu çekirdeğe devreder; çekirdek Android'i hiç tanımaz (derlenmiş kodunda tek bir Android
     * başvurusu yoktur): servisin dışına taşan mantık bildirim okuyamaz. `MedyaDinleyiciTest` servisin kendisini tarar.
     */
    @Test
    fun dinleyicininCekirdegiAndroidTanimaz() {
        val yukleyici = checkNotNull(MedyaAkisi::class.java.classLoader)
        for (ad in listOf("MedyaAkisi", "MedyaIzleyici", "MedyaIzleyici\$Acik", "MedyaAni", "MedyaOlayi")) {
            val bayt = checkNotNull(yukleyici.getResourceAsStream("dev/eren/ajanda/gozlem/$ad.class")) { "$ad.class bulunamadı" }.use { it.readBytes() }
            val metin = String(bayt, Charsets.ISO_8859_1)
            // (Compose derleyicisinin her sınıfa eklediği `androidx/.../StabilityInferred` notu Android çatısı değildir.)
            assertFalse("$ad Android çatısına başvuruyor", "android/" in metin)
        }
    }

    /** Yalnız değişen yarı bildirilir; öteki yarı izleyicinin aklındaki son hâldir. */
    @Test
    fun izleyiciDurumVeAdiAyriAyriAlir() {
        var sira = 0
        val izleyici = MedyaIzleyici { "o${++sira}" }
        val muzik = Any()
        assertTrue(izleyici.durum(500, muzik, caliyor = true).isEmpty())
        izleyici.gor(1_000, muzik, MedyaAni("ornek.muzik", caliyor = true, baslik = "Gece Treni", sanatci = "Kıyı"))
        // Parça değişti: yalnız meta veri geldi, durum "çalıyor" kaldı.
        assertEquals(
            listOf(MedyaOlayi(5_000, MedyaOlayTuru.BITTI, "o1"), MedyaOlayi(5_000, MedyaOlayTuru.BASLADI, "o2", "ornek.muzik", "Uzak Liman", null, null)),
            izleyici.ad(5_000, muzik, "Uzak Liman", null, null),
        )
        // Duraklatıldı, o sırada parça değişti, sonra sürdürüldü: yeni başlıkla başlar.
        assertEquals(listOf(MedyaOlayi(6_000, MedyaOlayTuru.BITTI, "o2")), izleyici.durum(6_000, muzik, caliyor = false))
        assertTrue(izleyici.ad(6_500, muzik, "Yağmur Sonrası", "Kıyı", 200_000).isEmpty())
        assertEquals(
            listOf(MedyaOlayi(7_000, MedyaOlayTuru.BASLADI, "o3", "ornek.muzik", "Yağmur Sonrası", "Kıyı", 200_000)),
            izleyici.durum(7_000, muzik, caliyor = true),
        )
        // Baştan gösterme: süren oturum biter, aynı içerik yeni kimlikle başlar; çalmayan denetleyici başlamaz.
        val duran = Any()
        izleyici.gor(7_500, duran, MedyaAni("ornek.video", caliyor = false, baslik = "Duran"))
        assertEquals(
            listOf(MedyaOlayi(8_000, MedyaOlayTuru.BITTI, "o3"), MedyaOlayi(8_000, MedyaOlayTuru.BASLADI, "o4", "ornek.muzik", "Yağmur Sonrası", "Kıyı", 200_000)),
            izleyici.yenidenGoster(8_000),
        )
        // Yok olan denetleyici unutulur.
        izleyici.yokOldu(9_000, muzik)
        assertTrue(izleyici.durum(9_500, muzik, caliyor = true).isEmpty())
    }
}