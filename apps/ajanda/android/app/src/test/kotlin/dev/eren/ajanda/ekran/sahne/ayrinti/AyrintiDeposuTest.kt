package dev.eren.ajanda.ekran.sahne.ayrinti

import dev.eren.ajanda.cekirdek.BaglantiAsamasi
import dev.eren.ajanda.cekirdek.GecmisSatiri
import dev.eren.ajanda.cekirdek.GecmisSayfasi
import dev.eren.ajanda.cekirdek.AjandaYazar
import dev.eren.ajanda.cekirdek.IslemTuru
import dev.eren.ajanda.cekirdek.KayitDurumu
import dev.eren.ajanda.cekirdek.KaynakYolu
import dev.eren.ajanda.cekirdek.KuyrukRetNedeni
import dev.eren.ajanda.cekirdek.OrnekDurumu
import dev.eren.ajanda.cekirdek.RetGirdisi
import dev.eren.ajanda.cekirdek.Tekrar
import dev.eren.ajanda.cekirdek.TekrarSikligi
import dev.eren.ajanda.cekirdek.TurKokeni
import dev.eren.ajanda.ekran.GeriAlma
import dev.eren.ajanda.ekran.an
import dev.eren.ajanda.ekran.gun
import dev.eren.ajanda.ekran.kayit
import dev.eren.ajanda.ekran.sahne.bugun.GUN
import dev.eren.ajanda.ekran.sahne.bugun.SIMDI
import dev.eren.ajanda.ekran.sahne.bugun.gunSonra
import dev.eren.ajanda.ekran.sahne.veri.AyrintiDeposu
import dev.eren.ajanda.ekran.sahne.veri.AyrintiEylemi
import dev.eren.ajanda.ekran.sahne.veri.AyrintiKurucu
import dev.eren.ajanda.ekran.sahne.veri.KayitKurucu
import dev.eren.ajanda.ekran.sahne.veri.LevhaHali
import dev.eren.ajanda.ekran.sahne.veri.TostKanali
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ayrıntı deposunun eylemleri ve geri alma: tamamla / yeniden aç, iptal, sil, geri yükle, taslakta onayla ve vazgeç,
 * ret girdisini atma, geçmiş isteme, gözlemciyle yenilenme. Geri alma tostun kendi geri alıcısıyla (üretimdeki
 * yol), G3 (bayat geri alma başkasının değişikliğini ezmez) ve G2 (seri ayrıntıdan kapatılamaz).
 */
class AyrintiDeposuTest {

    private fun TostKanali.geriAl() {
        val t = tost.value!!
        assertNotNull("tost geri alınabilir olmalı: ${t.mesaj}", t.geriAlma)
        tostSuresi(t.no) { 4200 }
        tostuGeriAl(t) { error("tostun kendi geri alıcısı olmalı") }
    }

    private fun kur(c: AyrintiCekirdegi, id: String, ornek: java.time.LocalDate? = null): Pair<AyrintiDeposu, TostKanali> =
        ayrintiDeposu(c).also { (d, _) ->
            d.ac(id, ornek)
            d.goruldu()
        }

    @Test
    fun tamamlaYenidenAcVeGeriAl() {
        val c = AyrintiCekirdegi()
        c.ekle(kayit("k", "Kahve molası", an(GUN.toString(), "15:30")))
        val (d, kanal) = kur(c, "k")
        var bitti = false
        d.tamamla(d.model.value.kayit!!, true) { bitti = true }
        assertTrue(bitti)
        assertEquals(KayitDurumu.TAMAM, c.kaydi("k").durum)
        assertEquals("Bitti: Kahve molası", kanal.tost.value!!.mesaj)
        assertEquals(LevhaHali.BITTI, d.model.value.hal)
        assertTrue(AyrintiEylemi.YENIDEN_AC in d.model.value.eylemler)

        kanal.geriAl()
        assertEquals(KayitDurumu.ACIK, c.kaydi("k").durum)
        assertEquals(LevhaHali.ACIK, d.model.value.hal)

        d.tamamla(d.model.value.kayit!!, true)
        d.tamamla(d.model.value.kayit!!, false)
        assertEquals(KayitDurumu.ACIK, c.kaydi("k").durum)
        assertEquals("Yeniden açıldı: Kahve molası", kanal.tost.value!!.mesaj)
    }

    @Test
    fun iptalGeriAlinir() {
        val c = AyrintiCekirdegi()
        c.ekle(kayit("t", "Toplantı", an(GUN.toString(), "16:00")))
        val (d, kanal) = kur(c, "t")
        d.iptal(d.model.value.kayit!!)
        assertEquals(KayitDurumu.IPTAL, c.kaydi("t").durum)
        assertEquals("İptal edildi: Toplantı", kanal.tost.value!!.mesaj)
        assertEquals("İptal edildi", d.model.value.durumYazisi)
        kanal.geriAl()
        assertEquals(KayitDurumu.ACIK, c.kaydi("t").durum)
    }

    /** G3: iptalden sonra kayıt başka yerden (PC) tamamlandıysa geri alma onu ezmez. */
    @Test
    fun bayatGeriAlmaUygulanmaz() {
        val c = AyrintiCekirdegi()
        c.ekle(kayit("t", "Toplantı", an(GUN.toString(), "16:00")))
        val (d, kanal) = kur(c, "t")
        d.iptal(d.model.value.kayit!!)
        c.ekle(c.kaydi("t").copy(durum = KayitDurumu.TAMAM))
        kanal.geriAl()
        assertEquals(KayitDurumu.TAMAM, c.kaydi("t").durum)
        assertEquals(KayitKurucu.DEGISTI_UYARISI, kanal.tost.value!!.mesaj)
    }

    @Test
    fun silVeGeriYukle() {
        val c = AyrintiCekirdegi()
        c.ekle(kayit("s", "Kargo teslimi", gun(GUN.toString())))
        val (d, kanal) = kur(c, "s")
        d.sil(d.model.value.kayit!!)
        assertTrue(c.kaydi("s").silindi)
        assertEquals("“Kargo teslimi” silindi", kanal.tost.value!!.mesaj)
        assertEquals(GeriAlma.GeriYukle("s"), kanal.tost.value!!.geriAlma)
        assertEquals(setOf(AyrintiEylemi.GERI_YUKLE), d.model.value.eylemler)
        kanal.geriAl()
        assertFalse(c.kaydi("s").silindi)

        // Silinmiş açılan kayıt ayrıntıdan geri yüklenir; tostla yeniden silinir.
        c.ekle(c.kaydi("s").copy(silindi = true))
        d.ac("s", null)
        d.geriYukle("s", "Kargo teslimi")
        assertFalse(c.kaydi("s").silindi)
        kanal.geriAl()
        assertTrue(c.kaydi("s").silindi)
    }

    @Test
    fun taslakOnaylaVeVazgec() {
        val c = AyrintiCekirdegi()
        c.ekle(
            kayit("o", "Eczane", gun(GUN.toString()), taslak = true, yol = KaynakYolu.SOHBET_ARACI, kokeni = TurKokeni.SENTETIK),
            kayit("v", "Kira", gun(gunSonra(3)), taslak = true, yol = KaynakYolu.SOHBET_ARACI),
        )
        val (d, kanal) = kur(c, "o")
        d.onayla("o")
        assertFalse(c.kaydi("o").taslak)
        assertEquals(LevhaHali.ACIK, d.model.value.hal)
        assertTrue(AyrintiEylemi.TAMAMLA in d.model.value.eylemler)

        d.ac("v", null)
        d.vazgec("v")
        assertTrue(c.kaydi("v").silindi)
        assertEquals("Öneriden vazgeçildi", kanal.tost.value!!.mesaj)
        kanal.geriAl()
        assertFalse(c.kaydi("v").silindi)
    }

    /** G2: örneksiz seri tamamlanmaz ve iptal edilmez (zorlansa da çekirdek değişmez); örnekte yalnız o gün. */
    @Test
    fun g2SeriKapanmazOrnekYalnizKendiGunu() {
        val c = AyrintiCekirdegi()
        c.ekle(kayit("d", "Ders", an(gunSonra(-2), "22:00", sure = 240)).copy(tekrar = Tekrar(TekrarSikligi.GUNLUK, 1, null, null, null)))
        val (d, kanal) = kur(c, "d")
        val seri = d.model.value.kayit!!
        c.sahte.sifirla()
        d.tamamla(seri, true)
        d.iptal(seri)
        assertTrue(c.cagrilar.none { it.startsWith("durum:") })
        assertEquals(KayitDurumu.ACIK, c.kaydi("d").durum)
        assertTrue(kanal.tost.value!!.hata)

        // Bugünün örneği: yalnız bugün kapanır; dünkü örnek ve seri açık.
        d.ac("d", GUN)
        d.tamamla(d.model.value.kayit!!, true)
        assertTrue("durum:d:TAMAM:$GUN" in c.cagrilar)
        assertEquals(KayitDurumu.ACIK, c.kaydi("d").durum)
        assertEquals(listOf(GUN.toString() to OrnekDurumu.TAMAM), c.kaydi("d").ornekler.map { it.tarih to it.durum })
        assertEquals(LevhaHali.BITTI, d.model.value.hal)
        assertEquals("Bitti: Ders", kanal.tost.value!!.mesaj)
        d.ac("d", GUN.minusDays(1))
        assertEquals(LevhaHali.ACIK, d.model.value.hal)
        d.iptal(d.model.value.kayit!!)
        assertTrue(kanal.tost.value!!.mesaj.startsWith("İptal edildi: Ders ("))
        kanal.geriAl()
        assertEquals(listOf(GUN.toString()), c.kaydi("d").ornekler.map { it.tarih })
    }

    @Test
    fun gecmisBagliykenIstenir() {
        val c = AyrintiCekirdegi()
        c.ekle(kayit("g", "Fatura", gun(GUN.toString())))
        c.asama = BaglantiAsamasi.KOPUK
        val (d, _) = kur(c, "g")
        assertFalse(d.model.value.gecmis.istendi)
        d.gecmisIste()
        assertEquals(AyrintiKurucu.GECMIS_UYARISI, d.model.value.gecmis.kullanilamaz)
        assertTrue(c.cagrilar.none { it.startsWith("gecmisIste") })

        c.asama = BaglantiAsamasi.CANLI
        c.gecmisSayfasi = GecmisSayfasi("g", emptyList(), devami = false, yukleniyor = true, hata = null)
        d.gecmisIste()
        assertTrue("gecmisIste:g" in c.cagrilar)
        assertTrue(d.model.value.gecmis.yukleniyor)

        // Yanıt gözlemciyle gelir.
        val yazar = AjandaYazar(KaynakYolu.ELLE, TurKokeni.INSAN, "d", null, null)
        val ms = SIMDI.toInstant().toEpochMilli()
        c.gecmisSayfasi = GecmisSayfasi(
            "g",
            listOf(GecmisSatiri(3, ms - 60_000 * 3, IslemTuru.GUNCELLE, yazar, null, listOf("baslik"), "{}", "{}")),
            devami = true, yukleniyor = false, hata = null,
        )
        d.bildir(gecmis = listOf("g"))
        val g = d.model.value.gecmis
        assertEquals(listOf("3 dk önce · Elle · başlık değişti"), g.satirlar)
        assertTrue(g.devami)
        assertEquals(3L, g.sonRev)
        assertNull(g.kullanilamaz)
    }

    @Test
    fun retGirdisiAtilir() {
        val c = AyrintiCekirdegi()
        c.ekle(kayit("r", "Fatura", gun(GUN.toString())))
        c.sahte.ret += RetGirdisi("i1", "r", IslemTuru.DURUM, KuyrukRetNedeni.IC_HATA, null, 0)
        val (d, kanal) = kur(c, "r")
        assertEquals(1, d.model.value.retler.size)
        d.retAt("i1")
        assertTrue(c.sahte.ret.isEmpty())
        assertTrue(d.model.value.retler.isEmpty())
        assertEquals("Gönderilemeyen değişiklik atıldı", kanal.tost.value!!.mesaj)
        assertNull("atma geri alınamaz", kanal.tost.value!!.geriAlma)
    }

    /** Gözlemci: kayıt başka yerden değişince açık ayrıntı yenilenir; görünmeyen ayrıntı okumaz. */
    @Test
    fun gozlemciyleYenilenir() {
        val c = AyrintiCekirdegi()
        c.ekle(kayit("k", "Kahve", an(GUN.toString(), "15:30")))
        val (d, _) = kur(c, "k")
        c.ekle(c.kaydi("k").copy(baslik = "Kahve ve kek", aciklama = "Pastaneden"))
        d.bildir("k")
        assertEquals("Kahve ve kek", d.model.value.baslik)
        assertEquals("Pastaneden", d.model.value.not)

        d.gizlendi()
        c.sahte.sifirla()
        d.bildir("k")
        assertTrue(c.cagrilar.none { it.startsWith("kayit:") })
        // Kimliği başka ayrıntının modeli, açılan ayrıntıya karışmaz.
        d.ac("baska", null)
        assertEquals("baska", d.model.value.kayitId)
    }

    /**
     * c: depo tektir. A kapanırken B açılır, A ekrandan B'den sonra çıkar: A'nın gidişi B'yi görünmez yapmaz (B gözlemciden
     * yenilenir); son açılışın kapanışı gizler.
     */
    @Test
    fun oncekiAyrintininKapanisiSonrakiniGizlemez() {
        val c = AyrintiCekirdegi()
        c.ekle(kayit("a", "Kahve", an(GUN.toString(), "15:30")), kayit("b", "Market", an(GUN.toString(), "18:00")))
        val (d, _) = ayrintiDeposu(c)
        val a = d.ac("a", null)
        d.goruldu()
        val b = d.ac("b", null)
        d.goruldu()
        d.kapandi(a)
        c.ekle(c.kaydi("b").copy(baslik = "Market ve fırın"))
        d.bildir("b")
        assertEquals("b" to "Market ve fırın", d.model.value.kayitId to d.model.value.baslik)

        d.kapandi(b)
        c.sahte.sifirla()
        d.bildir("b")
        assertTrue("son açılış kapanınca gizlenir", c.cagrilar.none { it.startsWith("kayit:") })
    }
}
