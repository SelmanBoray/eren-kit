package dev.eren.ajanda.ekran.sahne.ayrinti

import dev.eren.ajanda.cekirdek.AjandaBaglanti
import dev.eren.ajanda.cekirdek.AjandaEki
import dev.eren.ajanda.cekirdek.AjandaOrnegi
import dev.eren.ajanda.cekirdek.AjandaVaris
import dev.eren.ajanda.cekirdek.AjandaVarisPenceresi
import dev.eren.ajanda.cekirdek.AjandaZamani
import dev.eren.ajanda.cekirdek.GunBolumu
import dev.eren.ajanda.cekirdek.HaftaGunu
import dev.eren.ajanda.cekirdek.Hatirlatma
import dev.eren.ajanda.cekirdek.IslemTuru
import dev.eren.ajanda.cekirdek.KayitDurumu
import dev.eren.ajanda.cekirdek.KayitTuru
import dev.eren.ajanda.cekirdek.KaynakYolu
import dev.eren.ajanda.cekirdek.KuyrukRetNedeni
import dev.eren.ajanda.cekirdek.OrnekDurumu
import dev.eren.ajanda.cekirdek.RetGirdisi
import dev.eren.ajanda.cekirdek.Tekrar
import dev.eren.ajanda.cekirdek.TekrarSikligi
import dev.eren.ajanda.cekirdek.TurKokeni
import dev.eren.ajanda.cekirdek.V3Alanlari
import dev.eren.ajanda.ekran.an
import dev.eren.ajanda.ekran.gun
import dev.eren.ajanda.ekran.kayit
import dev.eren.ajanda.ekran.sahne.bugun.GUN
import dev.eren.ajanda.ekran.sahne.bugun.SIMDI
import dev.eren.ajanda.ekran.sahne.bugun.gunSonra
import dev.eren.ajanda.ekran.sahne.tema.LevhaRengi
import dev.eren.ajanda.ekran.sahne.veri.AyrintiDuzeni
import dev.eren.ajanda.ekran.sahne.veri.AyrintiDurumu
import dev.eren.ajanda.ekran.sahne.veri.AyrintiEylemi
import dev.eren.ajanda.ekran.sahne.veri.AyrintiEylemi.DUZENLE
import dev.eren.ajanda.ekran.sahne.veri.AyrintiEylemi.GERI_YUKLE
import dev.eren.ajanda.ekran.sahne.veri.AyrintiEylemi.IPTAL
import dev.eren.ajanda.ekran.sahne.veri.AyrintiEylemi.ONAYLA
import dev.eren.ajanda.ekran.sahne.veri.AyrintiEylemi.SIL
import dev.eren.ajanda.ekran.sahne.veri.AyrintiEylemi.TAMAMLA
import dev.eren.ajanda.ekran.sahne.veri.AyrintiEylemi.VAZGEC
import dev.eren.ajanda.ekran.sahne.veri.AyrintiEylemi.YENIDEN_AC
import dev.eren.ajanda.ekran.sahne.veri.AyrintiKurucu
import dev.eren.ajanda.ekran.sahne.veri.AyrintiModeli
import dev.eren.ajanda.ekran.sahne.veri.AyrintiOzeti
import dev.eren.ajanda.ekran.sahne.veri.BaglantiTuru
import dev.eren.ajanda.ekran.sahne.veri.Gorunus
import dev.eren.ajanda.ekran.sahne.veri.LevhaHali
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Ayrıntı modelinin kurulması: v3 alanlarıyla ve onlarsız, zaman ve tekrar metni, durum ve eylemler (taslak,
 * tamamlanmış, iptal, silinmiş, not), G2 (seri ayrıntıdan kapatılamaz; açılan örnek hedeflenir), ret girdisi,
 * kaynak ve sekmeli düzen kararı. Sabit an: 12 Mart 2026 14:20 (İstanbul).
 */
class AyrintiModeliTest {

    private fun model(c: AyrintiCekirdegi, id: String, ornek: LocalDate? = null, onizleme: AyrintiOzeti? = null): AyrintiModeli {
        val (d, _) = ayrintiDeposu(c)
        d.ac(id, ornek, onizleme)
        return d.model.value
    }

    private fun ek(id: String, kapak: Boolean = false) =
        AjandaEki(ekId = id, mime = "image/jpeg", bayt = 1000, genislik = 1600, yukseklik = 1200, ozet = "o_$id", kapak = kapak, olusturmaMs = 1_000)

    private val gunluk = Tekrar(TekrarSikligi.GUNLUK, 1, null, null, null)

    @Test
    fun v3SizKayit() {
        val c = AyrintiCekirdegi()
        c.ekle(
            kayit("v", "Vardiya", an(GUN.toString(), "13:00", sure = 480), aciklama = "Girişte çizelgeyi imzala.")
                .copy(hatirlatmalar = listOf(Hatirlatma.Once(60))),
        )
        val m = model(c, "v")
        assertEquals(AyrintiDurumu.HAZIR, m.durum)
        assertEquals("Vardiya", m.baslik)
        assertEquals("Bugün, 13:00–21:00", m.zaman)
        assertEquals("Bugün, 13:00–21:00", m.zamanSatiri)
        assertEquals("Girişte çizelgeyi imzala.", m.not)
        assertEquals(listOf("1 saat önce"), m.hatirlatmalar)
        assertTrue(m.fotograflar.isEmpty() && m.baglantilar.isEmpty() && m.varis.isEmpty())
        assertNull(m.bolge)
        assertFalse(m.ertelenen)
        assertNull(m.durumYazisi)
        assertEquals(setOf(TAMAMLA, IPTAL, DUZENLE, SIL), m.eylemler)
        assertEquals("Elle eklendi", m.ekleyen!!.metin)
        val cizim = Gorunus.cizim(null, "Vardiya")
        assertEquals(cizim, m.kayit!!.cizim)
        assertEquals(Gorunus.renkAnahtardan(cizim), m.kayit!!.renk)
    }

    @Test
    fun v3AlanlariYalnizOkunur() {
        val c = AyrintiCekirdegi()
        c.ekle(
            kayit("a", "Arabayı yıkat", an(GUN.toString(), "16:00")).copy(
                v3 = V3Alanlari(
                    simge = "araba",
                    bolge = "Oto yıkama",
                    varis = AjandaVaris(AjandaVarisPenceresi("09:00", "18:00"), cikista = true),
                    baglantilar = listOf(
                        AjandaBaglanti("https://maps.google.com/?q=oto", "Oto yıkama yeri"),
                        AjandaBaglanti("https://ornek.com/fiyat.pdf", null),
                        AjandaBaglanti("https://www.ornek.com/kampanya", "Kampanya"),
                        AjandaBaglanti("javascript:alert(1)", "Garip"),
                        AjandaBaglanti("geo:41.0,29.0", "Konum"),
                    ),
                    ekler = listOf(ek("e1"), ek("e2", kapak = true)),
                ),
            ),
        )
        c.sahte.ertelenenler += "a"
        val m = model(c, "a")
        assertEquals("araba", m.kayit!!.cizim)
        assertEquals("Oto yıkama", m.bolge)
        assertEquals(listOf("Varınca", "Çıkınca"), m.varis)
        assertEquals("09:00–18:00 arası", m.varisPenceresi)
        assertEquals(listOf("Fotoğraf 1 / 2", "Fotoğraf 2 / 2"), m.fotograflar.map { it.aciklama })
        assertEquals("e2", m.kapakEki!!.ekId)
        assertEquals(4f / 3f, m.fotograflar[0].oran!!, 0.001f)
        assertEquals(
            listOf(BaglantiTuru.HARITA, BaglantiTuru.BELGE, BaglantiTuru.SAYFA, BaglantiTuru.SAYFA, BaglantiTuru.HARITA),
            m.baglantilar.map { it.tur },
        )
        assertEquals("ornek.com", m.baglantilar[1].ad) // başlıksız: alan adı
        assertEquals("Harita · maps.google.com", m.baglantilar[0].altSatir)
        assertFalse("bilinmeyen şema açılmaz", m.baglantilar[3].acilabilir)
        assertTrue(m.baglantilar[4].acilabilir)
        assertTrue(m.ertelenen)
        // Bölge yalnız adıyla: zaman satırına "@" girmez (bölge kartı ayrı), konum hiç yok.
        assertEquals("Bugün, 16:00", m.zaman)
    }

    @Test
    fun levhaninRengiCizimAyniysaKorunur() {
        val c = AyrintiCekirdegi()
        c.ekle(kayit("k", "Kahve molası", an(GUN.toString(), "15:30")))
        val ilk = model(c, "k")
        // Komşu kuralı levhayı başka takıma kaydırmış olsun.
        val levha = ilk.kayit!!.copy(renk = LevhaRengi.GECE)
        assertEquals(LevhaRengi.GECE, model(c, "k", onizleme = AyrintiOzeti(levha, "Bugün")).kayit!!.renk)
        // Simge bu arada değiştiyse renk yeni çizimden.
        assertEquals(ilk.kayit!!.renk, model(c, "k", onizleme = AyrintiOzeti(levha.copy(cizim = "araba"), "Bugün")).kayit!!.renk)
    }

    @Test
    fun onizlemeOkunanaDekIlkKare() {
        val c = AyrintiCekirdegi()
        c.ekle(kayit("k", "Kahve molası", an(GUN.toString(), "15:30")))
        val levha = model(c, "k").kayit!!.copy(zaman = "15:30 @ Kafe · 2 fotoğraf · eşitlenecek")
        val o = AyrintiModeli.onizlemeden("k", null, AyrintiOzeti(levha, "Bugün"))
        assertEquals(AyrintiDurumu.OKUNUYOR, o.durum)
        assertEquals("Bugün, 15:30", o.zaman)
        assertTrue("okunmadan eylem yok", o.eylemler.isEmpty())
    }

    @Test
    fun taslak() {
        val c = AyrintiCekirdegi()
        c.ekle(kayit("t", "Eczaneden ilaç al", gun(GUN.toString(), bolum = GunBolumu.OGLE), taslak = true, yol = KaynakYolu.SOHBET_ARACI, alinti = "yarın ilaç almayı unutma"))
        val m = model(c, "t")
        assertEquals(setOf(ONAYLA, VAZGEC, DUZENLE), m.eylemler)
        assertEquals(LevhaHali.TASLAK, m.hal)
        assertEquals("Bugün, öğle, asistan önerdi", m.zamanSatiri)
        assertEquals("Asistan önerisi", m.durumYazisi)
        assertNull(m.seriUyarisi)
        assertTrue(m.ekleyen!!.otomatik)
        assertEquals("yarın ilaç almayı unutma", m.ekleyen!!.alinti)
    }

    @Test
    fun tamamlanmisIptalSilinmisNot() {
        val c = AyrintiCekirdegi()
        c.ekle(
            kayit("b", "Vitamin", an(GUN.toString(), "08:00"), durum = KayitDurumu.TAMAM),
            kayit("i", "Toplantı", an(GUN.toString(), "10:00"), durum = KayitDurumu.IPTAL),
            kayit("s", "Eski iş", gun(GUN.toString()), silindi = true),
            kayit("n", "Kapı kodu", null, tur = KayitTuru.NOT, aciklama = "4712"),
        )
        model(c, "b").let {
            assertEquals(setOf(YENIDEN_AC, DUZENLE, SIL), it.eylemler)
            assertEquals("Tamamlandı", it.durumYazisi)
            assertTrue(it.bitti && !it.iptal)
        }
        model(c, "i").let {
            assertEquals("İptal edildi", it.durumYazisi)
            assertTrue(it.iptal)
            assertTrue(YENIDEN_AC in it.eylemler)
        }
        model(c, "s").let {
            assertEquals(setOf(GERI_YUKLE), it.eylemler)
            assertEquals("Silindi", it.durumYazisi)
        }
        model(c, "n").let {
            assertEquals("not tamamlanmaz", setOf(DUZENLE, SIL), it.eylemler)
            assertEquals("Tarihsiz", it.zaman)
            assertNull(it.seriUyarisi)
        }
        assertEquals(AyrintiDurumu.BULUNAMADI, model(c, "yok").durum)
    }

    /** G2: seri ayrıntıdan kapatılamaz; açılan örnek hedeflenir, gün etiketi o örneğin günüdür. */
    @Test
    fun g2SeriVeOrnek() {
        val c = AyrintiCekirdegi()
        c.ekle(kayit("d", "Ders", an(gunSonra(-3), "22:00", sure = 240)).copy(tekrar = gunluk))
        val seri = model(c, "d")
        assertFalse(TAMAMLA in seri.eylemler || IPTAL in seri.eylemler || YENIDEN_AC in seri.eylemler)
        assertEquals(setOf(DUZENLE, SIL), seri.eylemler)
        assertFalse(seri.kayit!!.tamamlanabilir)
        assertEquals(AyrintiKurucu.SERI_UYARISI, seri.seriUyarisi)
        assertEquals("Her gün", seri.tekrar)
        assertEquals("22:00–02:00 · her gün", seri.zamanSatiri)

        val yarin = GUN.plusDays(1)
        val ornek = model(c, "d", ornek = yarin)
        assertEquals(yarin.toString(), ornek.kayit!!.ornekTarihi)
        assertEquals(yarin.toString(), ornek.ornekTarihi)
        assertEquals("Yarın, 22:00–02:00", ornek.zaman)
        assertEquals("Yarın, 22:00–02:00 · her gün", ornek.zamanSatiri)
        assertEquals(setOf(TAMAMLA, IPTAL, DUZENLE, SIL), ornek.eylemler)
        assertNull(ornek.seriUyarisi)

        // O örnek kapalıysa yalnız o gün "Bitti, geri al"; komşu gün açık kalır.
        c.ekle(c.kaydi("d").copy(ornekler = listOf(AjandaOrnegi(yarin.toString(), OrnekDurumu.TAMAM))))
        assertEquals(LevhaHali.BITTI, model(c, "d", ornek = yarin).hal)
        assertEquals(LevhaHali.ACIK, model(c, "d", ornek = GUN).hal)
        assertEquals("Bugün, 22:00–02:00", model(c, "d", ornek = GUN).zaman)

        // Tekrarsız kayıtta örnek tarihi yok sayılır.
        c.ekle(kayit("x", "Tek sefer", an(GUN.toString(), "09:00")))
        val tek = model(c, "x", ornek = GUN)
        assertNull(tek.kayit!!.ornekTarihi)
        assertTrue(TAMAMLA in tek.eylemler)
    }

    @Test
    fun retGirdisiVeKaynak() {
        val c = AyrintiCekirdegi()
        c.ekle(kayit("r", "Fatura", gun(GUN.toString()), yol = KaynakYolu.PC_ARACI, kokeni = TurKokeni.INSAN, alinti = "faturayı yarın öde"))
        c.sahte.ret += RetGirdisi("i1", "r", IslemTuru.GUNCELLE, KuyrukRetNedeni.KAYIT_SILINMIS, null, SIMDI.toInstant().toEpochMilli() - 5 * 60_000)
        c.sahte.ret += RetGirdisi("i2", "baska", IslemTuru.EKLE, KuyrukRetNedeni.IC_HATA, null, 0)
        c.bekleyenler += "r"
        val m = model(c, "r")
        assertEquals(1, m.retler.size)
        val r = m.retler.single()
        assertEquals("Düzenleme Eren servisine gönderilemedi", r.baslik)
        assertEquals("Kayıt Eren servisinde silinmiş; önce geri yüklenmeli.", r.neden)
        assertEquals("5 dk önce", r.zaman)
        assertFalse(r.duzeltilebilir)
        assertEquals("Bilgisayardaki oturum, isteğiniz üzerine ekledi", m.ekleyen!!.metin)
        assertEquals("faturayı yarın öde", m.ekleyen!!.alinti)

        // Atılmış ertelenen değişiklik: gövdesi olsa da düzeltilmez, nedeni ayrı.
        c.sahte.ret.clear()
        val govde = dev.eren.ajanda.cekirdek.KayitGovdesi(KayitTuru.GOREV, "Fatura", null, null, emptyList(), null)
        c.sahte.ret += RetGirdisi("i3", "r", IslemTuru.GUNCELLE, KuyrukRetNedeni.GECERSIZ_ISLEM, govde, 0, ertelenenAtildi = true)
        c.sahte.ret += RetGirdisi("i4", "r", IslemTuru.GUNCELLE, KuyrukRetNedeni.GECERSIZ_ISLEM, govde, 0)
        val r2 = model(c, "r").retler.associateBy { it.islemId }
        assertFalse(r2.getValue("i3").duzeltilebilir)
        assertEquals(AyrintiKurucu.ERTELENEN_ATILDI, r2.getValue("i3").neden)
        assertTrue(r2.getValue("i4").duzeltilebilir)
        assertEquals("Eren servisine gönderiliyor", m.bekleyen)
    }

    @Test
    fun zamanVeTekrarMetni() {
        fun z(zaman: AjandaZamani?, ornek: String? = null) =
            AyrintiKurucu.zamanMetni(kayit("z", zaman = zaman), ornek, SIMDI)
        assertEquals("Yarın, akşam", z(gun(gunSonra(1), bolum = GunBolumu.AKSAM)))
        assertEquals("Bugün, tüm gün", z(gun(GUN.toString())))
        assertEquals("Dün, 09:00", z(an(gunSonra(-1), "09:00")))
        assertEquals("Pazartesi, 16 Mart, 11:00", z(an(gunSonra(4), "11:00")))
        assertEquals("“haftaya bir ara”", z(AjandaZamani.Belirsiz("haftaya bir ara")))
        assertEquals("Tarihsiz", z(null))
        assertEquals("12 Mar – 15 Mar", z(AjandaZamani.Donem(GUN.toString(), gunSonra(3), "Europe/Istanbul", null)))

        assertEquals("Her hafta (Pzt, Per)", AyrintiKurucu.tekrarMetni(Tekrar(TekrarSikligi.HAFTALIK, 1, listOf(HaftaGunu.PZT, HaftaGunu.PER), null, null), GUN))
        assertEquals("2 günde bir · 10 kez", AyrintiKurucu.tekrarMetni(Tekrar(TekrarSikligi.GUNLUK, 2, null, null, 10), GUN))
        assertEquals("Her ay · bitiş 31 Ara", AyrintiKurucu.tekrarMetni(Tekrar(TekrarSikligi.AYLIK, 1, null, "2026-12-31", null), GUN))
    }

    /** Sekmeli düzen yalnız gerçekten uzun ve çok bölümlü kayıtta (§8.5 [Ö]). */
    @Test
    fun sekmeliKarar() {
        val c = AyrintiCekirdegi()
        c.ekle(
            kayit("az", "Az", an(GUN.toString(), "10:00")).copy(
                hatirlatmalar = listOf(Hatirlatma.Once(60)),
                v3 = V3Alanlari(ekler = listOf(ek("e1"))),
            ),
            kayit("cok", "Çok", an(GUN.toString(), "10:00"), aciklama = "Uzun not. ".repeat(120)).copy(
                hatirlatmalar = listOf(Hatirlatma.Once(60), Hatirlatma.Once(15)),
                v3 = V3Alanlari(
                    ekler = listOf(ek("e1"), ek("e2"), ek("e3")),
                    baglantilar = (1..6).map { AjandaBaglanti("https://ornek.com/$it", "Belge $it") },
                ),
            ),
            kayit("tek", "Tek bölüm", an(GUN.toString(), "10:00"), aciklama = "Uzun not. ".repeat(300)),
        )
        val genislik = 328f
        val boy = 780f
        assertFalse("1 fotoğraf + 1 hatırlatma bir ekrana sığar", AyrintiDuzeni.sekmeli(model(c, "az"), genislik, boy, 1f))
        assertTrue(AyrintiDuzeni.sekmeli(model(c, "cok"), genislik, boy, 1f))
        assertFalse("tek bölüm sekmelenmez", AyrintiDuzeni.sekmeli(model(c, "tek"), genislik, boy, 1f))
        // Büyük yazıda aynı içerik daha uzun: eşik daha erken geçilir.
        assertTrue(AyrintiDuzeni.icerikBoyu(model(c, "cok"), genislik, 2f) > AyrintiDuzeni.icerikBoyu(model(c, "cok"), genislik, 1f))
    }
}
