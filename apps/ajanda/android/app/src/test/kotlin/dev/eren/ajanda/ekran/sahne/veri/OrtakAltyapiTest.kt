package dev.eren.ajanda.ekran.sahne.veri

import dev.eren.ajanda.cekirdek.Degisim
import dev.eren.ajanda.cekirdek.KayitDurumu
import dev.eren.ajanda.ekran.GeriAlma
import dev.eren.ajanda.ekran.an
import dev.eren.ajanda.ekran.gun
import dev.eren.ajanda.ekran.kayit
import dev.eren.ajanda.ekran.sahne.bugun.BugunCekirdegi
import dev.eren.ajanda.ekran.sahne.bugun.GUN
import dev.eren.ajanda.ekran.sahne.bugun.Hemen
import dev.eren.ajanda.ekran.sahne.bugun.SIMDI
import dev.eren.ajanda.ekran.sahne.bugun.sahteDepo
import dev.eren.ajanda.ekran.sahne.tema.LevhaRengi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Üç ekranın ortak altyapısı (gözden geçirme bulguları G3–G5): tostun gerçek saatle üst sınırı, geri almanın
 * önceki durumu çekirdekten alması ve bu arada değişen kaydı ezmemesi, model kurulamasa da işlemin tostunun
 * (geri almasıyla) kalması, okuma hatasında listelerin boşaltılmaması.
 */
class OrtakAltyapiTest {
    private val c = BugunCekirdegi()

    // G3 ------------------------------------------------------------------------------------------

    @Test
    fun tostGercekSaatleUstSinirliGeriAlmaSonraUygulanmaz() {
        var simdi = 1_000_000L
        val k = TostKanali { simdi }
        val alinan = mutableListOf<GeriAlma>()
        k.goster("Bitti: Diş", GeriAlma.Durum("d", KayitDurumu.ACIK)) { alinan += it }
        val t = k.tost.value!!
        assertEquals(4200L, k.tostSuresi(t.no) { 4200L })
        k.tostKalani(t.no, 3000L)
        // Ekran gitti, telefon kilitli kaldı; 31 saniye sonra dönüş: tost yeniden çıkmaz, geri alma da uygulanmaz.
        simdi += 31_000L
        assertNull(k.tostSuresi(t.no) { 4200L })
        k.tostuGeriAl(t) { alinan += it }
        assertTrue(alinan.isEmpty())
    }

    @Test
    fun tostUstSinirIcindeKalanSureyleDonerVeBirKezGeriAlir() {
        var simdi = 0L
        val k = TostKanali { simdi }
        val alinan = mutableListOf<GeriAlma>()
        k.goster("Bitti: Diş", GeriAlma.Durum("d", KayitDurumu.ACIK)) { alinan += it }
        val t = k.tost.value!!
        k.tostSuresi(t.no) { 4200L }
        k.tostKalani(t.no, 2500L)
        simdi += 10_000L
        assertEquals(2500L, k.tostSuresi(t.no) { 4200L })
        k.tostuGeriAl(t) { alinan += it }
        k.tostuGeriAl(t) { alinan += it }
        assertEquals(1, alinan.size)
    }

    /**
     * H3: tost 0. saniyede çıktı; 1. saniyede ayrıntıya geçildi (ekran sayacı durdu, 3,2 sn kaldı), 29.'da dönüldü.
     * Tost üst sınırın ötesine taşmaz (en çok 1 sn); süre geçtikten sonra basılan "Geri al" sessiz kalmaz.
     */
    @Test
    fun gorunenTostunGeriAliSessizKalmaz() {
        var simdi = 0L
        val k = TostKanali { simdi }
        val alinan = mutableListOf<GeriAlma>()
        k.goster("Bitti: Diş", GeriAlma.Durum("d", KayitDurumu.ACIK)) { alinan += it }
        val t = k.tost.value!!
        assertEquals(4200L, k.tostSuresi(t.no) { 4200L })
        simdi = 1_000L
        k.tostKalani(t.no, 3_200L)
        simdi = 29_000L
        val sure = k.tostSuresi(t.no) { 4200L }!!
        assertTrue("tost gerçek saatle üst sınırda kapanır: $sure", simdi + sure <= TostKanali.UST_SINIR_MS)
        // Ekran sayacı gerçek saatin gerisinde kaldı (derin uyku): düğme görünürken basıldı.
        simdi = 30_500L
        k.tostuGeriAl(t) { alinan += it }
        assertTrue(alinan.isEmpty())
        val son = k.tost.value!!
        assertEquals(TostKanali.SURE_GECTI, son.mesaj)
        assertNull(son.geriAlma)
        // Üst sınırdan önce basılan "Geri al" çalışır.
        k.goster("Bitti: Market", GeriAlma.Durum("m", KayitDurumu.ACIK)) { alinan += it }
        val t2 = k.tost.value!!
        k.tostSuresi(t2.no) { 4200L }
        simdi += 2_000L
        k.tostuGeriAl(t2) { alinan += it }
        assertEquals(listOf<GeriAlma>(GeriAlma.Durum("m", KayitDurumu.ACIK)), alinan)
    }

    // H5 ------------------------------------------------------------------------------------------

    @Test
    fun hepsiniOnaylaKismenOlursaNeKadarininOldugunuSoyler() {
        c.ekle(
            kayit("t1", "Eczane", gun(GUN.toString()), taslak = true),
            kayit("t2", "Fırın", gun(GUN.toString()), taslak = true),
            kayit("t3", "Kargo", gun(GUN.toString()), taslak = true),
        )
        val atan = object : dev.eren.ajanda.ekran.CekirdekYuzu by c {
            override fun onayla(kayitId: String) {
                if (kayitId == "t2") throw dev.eren.ajanda.cekirdek.CekirdekHatasi.KayitYok("t2")
                c.onayla(kayitId)
            }
        }
        val s = KayitKurucu.hepsiniOnayla(atan, listOf("t1", "t2", "t3"))
        assertTrue(s.hata)
        assertEquals("2 öneri onaylandı, 1 öneri onaylanamadı: Kayıt artık yok; başka yerden silinmiş olabilir.", s.mesaj)
        assertFalse("onaylanan gerçekten onaylandı", c.sahte.kayitlar.getValue("t3").taslak)
        assertTrue(c.sahte.kayitlar.getValue("t2").taslak)
        // Hiçbiri olmadıysa yalnız neden; hepsi olduysa eski metin.
        assertEquals("Kayıt artık yok; başka yerden silinmiş olabilir.", KayitKurucu.hepsiniOnayla(atan, listOf("t2")).mesaj)
        c.ekle(kayit("t4", "Ek", gun(GUN.toString()), taslak = true), kayit("t5", "Ek 2", gun(GUN.toString()), taslak = true))
        assertEquals("2 öneri onaylandı", KayitKurucu.hepsiniOnayla(atan, listOf("t4", "t5")).mesaj)
        // Bugün'ün denetleyicisi de aynı kuralla söyler.
        c.ekle(kayit("t6", "Ek 3", gun(GUN.toString()), taslak = true))
        val d = BugunDenetleyici(atan) { SIMDI }
        assertEquals("1 öneri onaylandı, 1 öneri onaylanamadı: Kayıt artık yok; başka yerden silinmiş olabilir.", d.hepsiniOnayla(listOf("t6", "t2")).mesaj)
    }

    // H6 ------------------------------------------------------------------------------------------

    /** Çekirdek çağrısı LinkageError atsa da (yerel kitaplık yüklenemedi) kilit açılır, neden söylenir. */
    @Test
    fun linkageErrordaKilitAcilir() {
        c.ekle(kayit("d", "Diş", an(GUN.toString(), "17:00")))
        val atan = object : dev.eren.ajanda.ekran.CekirdekYuzu by c {
            override fun durumDegistir(kayitId: String, durum: KayitDurumu, ornekTarihi: String?) = throw UnsatisfiedLinkError("libajanda yok")
        }
        val k = BugunKaydi("d", "d", "Diş", "17:00", LevhaRengi.KUM, null, LevhaHali.ACIK)
        // Kardeş depo.
        val kanal = TostKanali()
        val ortam = DepoOrtami({ atan }, { SIMDI }, Hemen, { it() }, kanal, { false }, {})
        var bitti = false
        AtanDepo(ortam).tamamla(k, bitince = { bitti = true })
        assertTrue("kardeş depoda kilit açılır", bitti)
        assertEquals(CEKIRDEK_YUKLENEMEDI, kanal.tost.value!!.mesaj)
        // Bugün deposu.
        val bugun = BugunDeposu({ atan }, { SIMDI }, Hemen, { it() })
        bitti = false
        bugun.tamamla(k, bitince = { bitti = true })
        assertTrue("Bugün deposunda kilit açılır", bitti)
        assertEquals(CEKIRDEK_YUKLENEMEDI, bugun.tost.value!!.mesaj)
    }

    /** İş parçacığı işi reddederse (kapanıyor) işlem hiç çalışmaz ama kilit açılır. */
    @Test
    fun reddedilenIsteKilitAcilir() {
        val ret = java.util.concurrent.Executor { throw java.util.concurrent.RejectedExecutionException("kapanıyor") }
        val k = BugunKaydi("d", "d", "Diş", "17:00", LevhaRengi.KUM, null, LevhaHali.ACIK)
        var bitti = 0
        val ortam = DepoOrtami({ c }, { SIMDI }, ret, { it() }, TostKanali(), { false }, {})
        val kardes = AtanDepo(ortam)
        kardes.tamamla(k, bitince = { bitti++ })
        kardes.onayla("d", bitince = { bitti++ })
        val bugun = BugunDeposu({ c }, { SIMDI }, ret, { it() })
        bugun.tamamla(k, bitince = { bitti++ })
        bugun.vazgec("d", bitince = { bitti++ })
        assertEquals(4, bitti)
        assertTrue("çekirdeğe gidilmedi", c.cagrilar.none { it.startsWith("durum:") || it.startsWith("onayla:") || it.startsWith("sil:") })
    }

    // H7 ------------------------------------------------------------------------------------------

    /** Atılan ertelenen değişikliğin ret satırı "Düzelt" sunmaz (çekirdek: form v3 alanını taşımaz), kendi nedenini söyler. */
    @Test
    fun atilanErtelenenRetiDuzeltilemez() {
        val govde = dev.eren.ajanda.cekirdek.KayitGovdesi(dev.eren.ajanda.cekirdek.KayitTuru.GOREV, "Diş", null, null, emptyList(), null)
        c.sahte.ret += dev.eren.ajanda.cekirdek.RetGirdisi(
            "i1", "k1", dev.eren.ajanda.cekirdek.IslemTuru.GUNCELLE, dev.eren.ajanda.cekirdek.KuyrukRetNedeni.TESLIM_EDILEMEDI, govde, 5,
            ertelenenAtildi = true,
        )
        c.sahte.ret += dev.eren.ajanda.cekirdek.RetGirdisi(
            "i2", "k2", dev.eren.ajanda.cekirdek.IslemTuru.EKLE, dev.eren.ajanda.cekirdek.KuyrukRetNedeni.TUTARSIZ_KAYIT, govde, 6,
        )
        val d = BugunDenetleyici(c) { SIMDI }
        d.hepsiniOku()
        val (atilan, olagan) = d.model().durum.retler
        assertFalse(atilan.duzeltilebilir)
        assertEquals(ERTELENEN_ATILDI_NEDENI, atilan.neden)
        assertTrue(atilan.aciklama, atilan.aciklama.endsWith(ERTELENEN_ATILDI_NEDENI))
        assertTrue("öteki retler düzeltilir", olagan.duzeltilebilir)
    }

    @Test
    fun oncekiDurumEkranKopyasindanDegilCekirdektenAlinir() {
        // Telefonda tamamlandı, PC iptal etti; ekranın solmuş kopyası hâlâ "tamamlandı". "Yeniden aç"ın geri
        // alması işi TAMAM'a değil IPTAL'e götürmeli.
        c.ekle(kayit("d", "Diş", an(GUN.toString(), "17:00"), durum = KayitDurumu.IPTAL))
        val kopya = BugunKaydi("d", "d", "Diş", "17:00", LevhaRengi.KUM, null, LevhaHali.BITTI, iptal = false)
        val s = KayitKurucu.tamamla(c, kopya, tamam = false)
        assertEquals(GeriAlma.Durum("d", KayitDurumu.IPTAL, null), s.geriAlma)
    }

    @Test
    fun geriAlmaBuAradaDegisenKaydiEzmez() {
        c.ekle(kayit("d", "Diş", an(GUN.toString(), "17:00")))
        val depo = sahteDepo(c).also { it.basla() }
        depo.tamamla(depo.model.value.acikler.single())
        val tost = depo.tost.value!!
        // PC iptal etti.
        c.sahte.kayitlar["d"] = c.sahte.kayitlar.getValue("d").copy(durum = KayitDurumu.IPTAL)
        c.cagrilar.clear()
        depo.tostuGeriAl(tost)
        assertTrue(c.cagrilar.none { it.startsWith("durum:") })
        assertEquals(KayitKurucu.DEGISTI_UYARISI, depo.tost.value!!.mesaj)
        assertEquals(KayitDurumu.IPTAL, c.sahte.kayitlar.getValue("d").durum)
    }

    // G4 ------------------------------------------------------------------------------------------

    /** Modeli kurulamayan kardeş depo (işlemden sonra kur() atar). */
    private class AtanDepo(ortam: DepoOrtami) : KardesDepo<Int>(ortam, 0) {
        @Volatile var at = false
        override fun hepsiniOku() = Unit
        override fun degisiklik(d: Degisim) = Unit
        override fun kur(): Int = if (at) throw IllegalStateException("model kurulamadı") else 1
    }

    @Test
    fun modelKurulamasaDaIslemTostuGeriAlmasiylaKalir() {
        c.ekle(kayit("d", "Diş", an(GUN.toString(), "17:00")))
        val kanal = TostKanali()
        val ortam = DepoOrtami({ c }, { SIMDI }, Hemen, { it() }, kanal, { false }, {})
        val depo = AtanDepo(ortam)
        depo.goruldu()
        depo.at = true
        var bitti = false
        depo.tamamla(BugunKaydi("d", "d", "Diş", "17:00", LevhaRengi.KUM, null, LevhaHali.ACIK), bitince = { bitti = true })
        assertTrue("kilit açılır", bitti)
        assertEquals(KayitDurumu.TAMAM, c.sahte.kayitlar.getValue("d").durum)
        val t = kanal.tost.value!!
        assertEquals("Bitti: Diş", t.mesaj)
        assertNotNull("geri alma kaybolmaz", t.geriAlma)
        assertFalse(t.hata)
    }

    // G5 ------------------------------------------------------------------------------------------

    @Test
    fun okumaHatasiListeleriBosaltmaz() {
        c.ekle(
            kayit("kitap", "Kitap iadesi", an(GUN.plusDays(1).toString(), "11:00")),
            kayit("eski", "Su faturası", gun(GUN.minusDays(2).toString())),
            kayit("t", "Eczane", gun(GUN.plusDays(3).toString()), taslak = true),
        )
        val d = BugunDenetleyici(c) { SIMDI }
        d.hepsiniOku()
        val once = d.model()
        assertEquals(1, once.kalanlar.size)
        assertEquals(1, once.taslaklar.size)
        assertTrue(once.yaklasanlar.isNotEmpty())
        c.listeHatasi = IllegalStateException("okunamadı")
        d.hepsiniOku()
        val sonra = d.model()
        assertEquals(once.kalanlar.map { it.kayitId }, sonra.kalanlar.map { it.kayitId })
        assertEquals(once.taslaklar.map { it.kayitId }, sonra.taslaklar.map { it.kayitId })
        assertEquals(once.yaklasanlar.map { it.anahtar }, sonra.yaklasanlar.map { it.anahtar })
        assertNotNull(sonra.okumaHatasi)
    }
}
