package dev.eren.ajanda.ekran.sahne.form

import dev.eren.ajanda.cekirdek.AjandaBaglanti
import dev.eren.ajanda.cekirdek.AjandaZamani
import dev.eren.ajanda.cekirdek.CekirdekHatasi
import dev.eren.ajanda.cekirdek.Hatirlatma
import dev.eren.ajanda.cekirdek.IslemTuru
import dev.eren.ajanda.cekirdek.KayitGovdesi
import dev.eren.ajanda.cekirdek.KayitTuru
import dev.eren.ajanda.cekirdek.KuyrukRetNedeni
import dev.eren.ajanda.cekirdek.RetGirdisi
import dev.eren.ajanda.cekirdek.V3Alanlari
import dev.eren.ajanda.ek.EkHatasi
import dev.eren.ajanda.ekran.FormAlani
import dev.eren.ajanda.ekran.FormSorunu
import dev.eren.ajanda.ekran.GeriAlma
import dev.eren.ajanda.ekran.an
import dev.eren.ajanda.ekran.kayit
import dev.eren.ajanda.ekran.sahne.bugun.GUN
import dev.eren.ajanda.ekran.sahne.bugun.Hemen
import dev.eren.ajanda.ekran.sahne.bugun.SIMDI
import dev.eren.ajanda.ekran.sahne.veri.FormDeposu
import dev.eren.ajanda.ekran.sahne.veri.FormEkHatti
import dev.eren.ajanda.ekran.sahne.veri.FormEki
import dev.eren.ajanda.ekran.sahne.veri.GeriAlmaBeklentisi
import dev.eren.ajanda.ekran.sahne.veri.KayitKurucu
import dev.eren.ajanda.ekran.sahne.veri.FormBaglantisi
import dev.eren.ajanda.ekran.sahne.veri.FormHali
import dev.eren.ajanda.ekran.sahne.veri.FormIstegi
import dev.eren.ajanda.ekran.sahne.veri.FormSonucu
import dev.eren.ajanda.ekran.sahne.veri.FormYuklemesi
import dev.eren.ajanda.ekran.sahne.veri.GeciciEkHatti
import dev.eren.ajanda.ekran.sahne.veri.TostKanali
import dev.eren.ajanda.ekran.sahne.veri.ZamanTuru
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

/** Formun çekirdek işleri sahte çekirdekle: yükleme yolları, kaydetme, kapı, sorunlar, tost ve geri alma. */
class FormDeposuTest {
    private val c = FormCekirdegi()
    private val tost = TostKanali()
    private val depo = sahteFormDeposu(c, tost)

    private fun yukle(i: FormIstegi): FormYuklemesi {
        var y: FormYuklemesi? = null
        depo.yukle(i) { y = it }
        return y!!
    }

    private fun kaydet(i: FormIstegi, h: FormHali, onayla: Boolean = false): FormSonucu {
        var s: FormSonucu? = null
        depo.kaydet(i, h, onayla) { s = it }
        return s!!
    }

    @Test
    fun tarihliAcilisOGuneVarsayilanHatirlatmayla() {
        // İleri güne açılan yeni kayıt saatli ve önerilen saatle gelir (bugün: depo saati).
        val h = (yukle(FormIstegi(tarih = GUN.plusDays(5))) as FormYuklemesi.Hazir).hali
        assertEquals(GUN.plusDays(5), h.form.tarih)
        assertEquals(ZamanTuru.SAATLI, h.zamanTuru)
        assertEquals(LocalTime.of(9, 0), h.form.saat)
        assertTrue(h.saatOneri)
        assertEquals(listOf(Hatirlatma.Once(60)), h.form.hatirlatmalar)
        assertEquals("Europe/Istanbul", h.form.dilim)
        // Tarihsiz istek bugüne açılır (depo saati), eskisi gibi saatsiz; bugünün kendisi istenince de.
        val b = (yukle(FormIstegi()) as FormYuklemesi.Hazir).hali
        assertEquals(GUN, b.form.tarih)
        assertEquals(ZamanTuru.GUN_ICINDE, b.zamanTuru)
        assertEquals(ZamanTuru.GUN_ICINDE, (yukle(FormIstegi(tarih = GUN)) as FormYuklemesi.Hazir).hali.zamanTuru)
    }

    @Test
    fun onerilenSaatleKaydedilenKayitSaatliGunIcineDonulenSaatsiz() {
        val istek = FormIstegi(tarih = GUN.plusDays(5))
        val h = (yukle(istek) as FormYuklemesi.Hazir).hali.baslikVer("Veli toplantısı")
        val s = kaydet(istek, h) as FormSonucu.Kaydedildi
        assertEquals(GUN.plusDays(5), s.tarih)
        assertTrue(s.hatirlatmaVar)
        assertEquals(AjandaZamani.An(GUN.plusDays(5).toString(), "09:00", null, "Europe/Istanbul", null), c.eklenenler.single().zaman)
        // Tek dokunuşla "Gün içinde": kayıt saatsiz.
        kaydet(istek, h.zamanTuruVer(ZamanTuru.GUN_ICINDE, GUN, LocalTime.NOON))
        assertEquals(AjandaZamani.Gun(GUN.plusDays(5).toString(), null, "Europe/Istanbul", null), c.eklenenler.last().zaman)
    }

    @Test
    fun duzenlemeYuklemesiSaatsizIleriKaydiSaatsizBirakir() {
        val zaman = AjandaZamani.Gun(GUN.plusDays(5).toString(), null, "Europe/Istanbul", null)
        c.sahte.kayitlar["k1"] = kayit("k1", "Fatura", zaman).copy(revizyon = 2)
        val h = (yukle(FormIstegi(kayitId = "k1")) as FormYuklemesi.Hazir).hali
        assertEquals(ZamanTuru.GUN_ICINDE, h.zamanTuru)
        assertFalse(h.saatOneri)
        kaydet(FormIstegi(kayitId = "k1"), h.baslikVer("Faturayı öde"))
        assertEquals(zaman, c.duzenlenenler.single().third.zaman)
    }

    @Test
    fun yeniKayitEklenirTostuGeriAlinmaKaydiSiler() {
        val h = (yukle(FormIstegi()) as FormYuklemesi.Hazir).hali.baslikVer("Kargoyu al")
        val s = kaydet(FormIstegi(), h) as FormSonucu.Kaydedildi
        assertEquals(GUN, s.tarih)
        assertTrue(s.hatirlatmaVar)
        assertEquals("“Kargoyu al” eklendi", s.mesaj)
        val t = tost.tost.value!!
        assertEquals(s.mesaj, t.mesaj)
        assertEquals(GeriAlma.Sil(s.kayitId), t.geriAlma)
        tost.tostSuresi(t.no) { 4000 }
        tost.tostuGeriAl(t) { error("tostun kendi geri alıcısı olmalı") }
        assertTrue(c.sahte.kayitlar.getValue(s.kayitId).silindi)
        assertEquals("Geri alındı", tost.tost.value!!.mesaj)
        // Tarihsiz kayıt kendi tostuyla.
        val ts = kaydet(FormIstegi(), h.zamanTuruVer(ZamanTuru.TARIHSIZ, GUN, LocalTime.NOON)) as FormSonucu.Kaydedildi
        assertNull(ts.tarih)
        assertEquals("Tarihi olmayanlara eklendi", ts.mesaj)
        assertFalse(ts.hatirlatmaVar)
    }

    @Test
    fun kapiCekirdegeYalnizV2GovdesiGider() {
        val h = (yukle(FormIstegi()) as FormYuklemesi.Hazir).hali.baslikVer("Market").cizimSec("market")
            .v3Degistir { it.copy(bolge = "Migros").baglantiEkle(FormBaglantisi("https://ornek.com")) }
        kaydet(FormIstegi(), h)
        val giden: KayitGovdesi = c.eklenenler.single()
        assertEquals(h.govde(), giden)
        assertEquals(KayitGovdesi(KayitTuru.GOREV, "Market", null, AjandaZamani.Gun(GUN.toString(), null, "Europe/Istanbul", null), listOf(Hatirlatma.Once(60)), null), giden)
        // Düzenlemede de: kaydın kendi v3 alanları çekirdekte olduğu gibi kalır (v2 düzenlemesi dokunmaz).
        val v3 = V3Alanlari(simge = "kahve", bolge = "Ofis", baglantilar = listOf(AjandaBaglanti("https://a.com", null)))
        c.sahte.kayitlar["k1"] = kayit("k1", "Kahve").copy(v3 = v3)
        val d = (yukle(FormIstegi(kayitId = "k1")) as FormYuklemesi.Hazir).hali
        assertEquals("Ofis", d.v3.bolge)
        assertEquals("kahve", d.cizim)
        kaydet(FormIstegi(kayitId = "k1"), d.baslikVer("Kahve molası").v3Degistir { it.copy(bolge = "Ev") })
        assertEquals("Kahve molası", c.duzenlenenler.single().third.baslik)
        assertEquals(v3, c.sahte.kayitlar.getValue("k1").v3)
    }

    @Test
    fun duzenlemeTemelleGider() {
        c.sahte.kayitlar["k1"] = kayit("k1", "Diş", an(GUN.toString(), "17:00", sure = 30)).copy(revizyon = 4)
        val h = (yukle(FormIstegi(kayitId = "k1")) as FormYuklemesi.Hazir).hali
        val s = kaydet(FormIstegi(kayitId = "k1"), h.baslikVer("Diş kontrolü").bitisVer(LocalTime.of(18, 0))) as FormSonucu.Kaydedildi
        assertEquals("Kaydedildi", s.mesaj)
        assertEquals("k1", s.kayitId)
        val (id, temel, govde) = c.duzenlenenler.single()
        assertEquals("k1", id)
        assertEquals(4L, temel!!.revizyon)
        assertEquals(h.govde(), temel.govde)
        assertEquals(60, (govde.zaman as AjandaZamani.An).sureDk)
        // Düzenlemenin tostunda geri alma yok (eski formla aynı).
        assertNull(tost.tost.value!!.geriAlma)
        // Kayıt yoksa form açılmaz.
        assertEquals(
            FormYuklemesi.Bulunamadi("Kayıt bulunamadı; silinmiş ya da henüz eşitlenmemiş olabilir."),
            yukle(FormIstegi(kayitId = "yok")),
        )
    }

    @Test
    fun taslakKaydedilipOnaylanir() {
        c.sahte.kayitlar["t1"] = kayit("t1", "Öneri", an(GUN.toString(), "10:00"), taslak = true)
        val h = (yukle(FormIstegi(kayitId = "t1")) as FormYuklemesi.Hazir).hali
        assertTrue(h.meta.taslak)
        val s = kaydet(FormIstegi(kayitId = "t1"), h, onayla = true) as FormSonucu.Kaydedildi
        assertEquals("Onaylandı; hatırlatmaları kuruldu", s.mesaj)
        assertTrue("onayla:t1" in c.cagrilar)
    }

    @Test
    fun retListesindenDuzeltme() {
        val g = KayitGovdesi(KayitTuru.GOREV, "Faturayı öde", null, null, emptyList(), null)
        c.sahte.ret += RetGirdisi("i1", "k_eski", IslemTuru.EKLE, KuyrukRetNedeni.TUTARSIZ_KAYIT, g, 5)
        val h = (yukle(FormIstegi(retIslemId = "i1")) as FormYuklemesi.Hazir).hali
        assertEquals("Faturayı öde", h.form.baslik)
        assertEquals("Ekleme", h.meta.retIslem)
        val s = kaydet(FormIstegi(retIslemId = "i1"), h.baslikVer("Faturayı öde (düzeltildi)")) as FormSonucu.Kaydedildi
        assertEquals("Düzeltildi ve yeniden gönderilecek", s.mesaj)
        // R1: düzeltme tek çağrıdır (çekirdek `ret_duzelt`: gövde yazılır, işlemin v3 kısmı korunur, girdi çıkar).
        assertTrue(c.cagrilar.toString(), "retDuzelt:i1" in c.cagrilar)
        assertFalse("eski ekle + retAt yolu yok", "retAt:i1" in c.cagrilar)
        assertTrue(c.sahte.ret.isEmpty())
        assertTrue(yukle(FormIstegi(retIslemId = "i1")) is FormYuklemesi.Bulunamadi)
    }

    @Test
    fun cekirdekSorunuAlaninaCevrilir() {
        c.sahte.ekleHatasi = CekirdekHatasi.GecersizGirdi("baslik", "görünmez karakter")
        val h = (yukle(FormIstegi()) as FormYuklemesi.Hazir).hali.baslikVer("X")
        val s = kaydet(FormIstegi(), h) as FormSonucu.Sorunlu
        assertEquals(FormAlani.BASLIK, s.sorun.alan)
        assertEquals("Başlık görünmeyen bir karakter içeriyor; o kısmı silip yeniden yazın.", s.sorun.mesaj)
        assertTrue(s.dilimTanindi)
        c.sahte.ekleHatasi = CekirdekHatasi.GecersizGirdi("zaman.saat_dilimi", "IANA dilim biçimi değil")
        val d = kaydet(FormIstegi(), h) as FormSonucu.Sorunlu
        assertEquals(FormAlani.DILIM, d.sorun.alan)
        assertFalse(d.dilimTanindi)
        assertNull("sorunda tost yok", tost.tost.value)
    }

    @Test
    fun fotograflarEkHattindanGecerSilinenlerSilinir() {
        val ek = GeciciEkHatti { 7L }
        val d = sahteFormDeposu(c, tost, ek)
        var gelen = emptyList<dev.eren.ajanda.ekran.sahne.veri.FormEki>()
        d.fotograflariHazirla(listOf("content://a/1", "content://a/2")) { l, sorun -> gelen = l; assertNull(sorun) }
        assertEquals(2, gelen.size)
        assertEquals(64, gelen[0].ozet.length)
        d.ekleriSil(gelen.map { it.ekId })
        assertEquals(gelen.map { it.ekId }.toSet(), ek.silinenler)
    }

    /** g: atılmış ertelenen değişikliğin ret formu açılmaz (gövdesi yalnız başlık içindir; çekirdek de reddeder). */
    @Test
    fun atilmisErtelenenRetFormuAcilmaz() {
        val g = KayitGovdesi(KayitTuru.GOREV, "Kargo", null, null, emptyList(), null)
        c.sahte.ret += RetGirdisi("i9", "k1", IslemTuru.GUNCELLE, KuyrukRetNedeni.TESLIM_EDILEMEDI, g, 5, ertelenenAtildi = true)
        assertEquals(FormYuklemesi.Bulunamadi(FormDeposu.ERTELENEN_DUZELTILEMEZ), yukle(FormIstegi(retIslemId = "i9")))
    }

    /**
     * h: yeni kaydın "Geri al"ı kaydı yalnız eklendiği gibi duruyorsa siler. 30 sn içinde düzenlendiyse (revizyon değişti)
     * silmez: "Kayıt bu arada değişti; geri alınmadı."
     */
    @Test
    fun yeniKaydinGeriAlinmasiDuzenlendiyseSilmez() {
        val h = (yukle(FormIstegi()) as FormYuklemesi.Hazir).hali.baslikVer("Kargoyu al")
        val s = kaydet(FormIstegi(), h) as FormSonucu.Kaydedildi
        val t = tost.tost.value!!
        assertEquals(GeriAlma.Sil(s.kayitId), t.geriAlma)
        // Bu arada düzenlendi (form, PC): revizyon ilerledi.
        val k = c.sahte.kayitlar.getValue(s.kayitId)
        c.sahte.kayitlar[s.kayitId] = k.copy(baslik = "Kargoyu al ve aç", revizyon = k.revizyon + 1)
        tost.tostSuresi(t.no) { 4000 }
        tost.tostuGeriAl(t) { error("tostun kendi geri alıcısı olmalı") }
        assertFalse(c.sahte.kayitlar.getValue(s.kayitId).silindi)
        assertEquals("Kayıt bu arada değişti; geri alınmadı.", tost.tost.value!!.mesaj)
    }

    /** h: Bugün deposunun geri alması (üretimdeki yol) beklentiyle çağrılır; yalnız `geriAl` verilmişse önce denetlenir. */
    @Test
    fun yeniKaydinGeriAlmasiBeklentiyleGider() {
        val gelen = mutableListOf<Pair<GeriAlma, GeriAlmaBeklentisi?>>()
        val d = FormDeposu(
            { c }, Hemen, { it() }, tost, saat = { SIMDI }, cihazDilimi = { "Europe/Istanbul" },
            denetimliGeriAl = { g, b -> gelen += g to b },
        )
        var s: FormSonucu? = null
        d.yukle(FormIstegi()) { y -> d.kaydet(FormIstegi(), (y as FormYuklemesi.Hazir).hali.baslikVer("Market")) { s = it } }
        val id = (s as FormSonucu.Kaydedildi).kayitId
        val t = tost.tost.value!!
        tost.tostSuresi(t.no) { 4000 }
        tost.tostuGeriAl(t) { error("tostun kendi geri alıcısı olmalı") }
        val k = c.sahte.kayitlar.getValue(id)
        assertEquals(listOf(GeriAlma.Sil(id) to GeriAlmaBeklentisi(id, null, k.durum, k.revizyon)), gelen)

        // Yalnız denetimsiz geri alıcı verilmişse: değişmiş kayıtta ona hiç gidilmez.
        val bugune = mutableListOf<GeriAlma>()
        val e = FormDeposu({ c }, Hemen, { it() }, tost, geriAl = { bugune += it }, saat = { SIMDI }, cihazDilimi = { "Europe/Istanbul" })
        var s2: FormSonucu? = null
        e.yukle(FormIstegi()) { y -> e.kaydet(FormIstegi(), (y as FormYuklemesi.Hazir).hali.baslikVer("Fırın")) { s2 = it } }
        val id2 = (s2 as FormSonucu.Kaydedildi).kayitId
        val t2 = tost.tost.value!!
        c.sahte.kayitlar[id2] = c.sahte.kayitlar.getValue(id2).let { it.copy(revizyon = it.revizyon + 1) }
        tost.tostSuresi(t2.no) { 4000 }
        tost.tostuGeriAl(t2) { error("tostun kendi geri alıcısı olmalı") }
        assertTrue(bugune.isEmpty())
        assertEquals(KayitKurucu.DEGISTI_UYARISI, tost.tost.value!!.mesaj)
    }

    /**
     * e: fotoğraf hazırlama ve ek silme çekirdeğin sırasında değil, kendi iş parçacığında: çekirdeğin kuyruğu hiç
     * boşalmasa da fotoğraf hazırlanır. j: hazırlanamayanın nedeni ek hattının kullanıcı metnidir.
     */
    @Test
    fun fotograflarKendiIsParcaciginda() {
        val cekirdekSirasi = ArrayDeque<Runnable>()
        val gecici = GeciciEkHatti { 3L }
        val hat = object : FormEkHatti {
            override fun hazirla(uri: String): FormEki = when {
                uri.endsWith("buyuk") -> throw EkHatasi.CokBuyuk("40 MB")
                uri.endsWith("dolu") -> throw EkHatasi.Yazilamadi()
                uri.endsWith("bozuk") -> throw IllegalStateException("beklenmeyen")
                else -> gecici.hazirla(uri)
            }

            override fun sil(ekId: String) = gecici.sil(ekId)
        }
        val ekIsi = ArrayDeque<Runnable>()
        val d = FormDeposu(
            { c }, { cekirdekSirasi.addLast(it) }, { it() }, tost, ekHatti = hat, saat = { SIMDI },
            cihazDilimi = { "Europe/Istanbul" }, ekCalistirici = { ekIsi.addLast(it) },
        )
        var gelen: Pair<List<FormEki>, FormSorunu?>? = null
        d.fotograflariHazirla(listOf("content://a/1", "content://a/buyuk")) { l, sorun -> gelen = l to sorun }
        assertTrue("çekirdeğin sırasına girmez", cekirdekSirasi.isEmpty())
        assertEquals(1, ekIsi.size)
        ekIsi.removeFirst().run()
        assertEquals(1, gelen!!.first.size)
        assertEquals("Fotoğraf çok büyük.", gelen!!.second!!.mesaj)
        d.ekleriSil(gelen!!.first.map { it.ekId })
        assertTrue(cekirdekSirasi.isEmpty())
        ekIsi.removeFirst().run()
        assertEquals(gelen!!.first.map { it.ekId }.toSet(), gecici.silinenler)

        // Birden çok hata: sayı ve ilkinin metni; ek hattının dışındaki hata genel metinle.
        d.fotograflariHazirla(listOf("content://a/dolu", "content://a/bozuk")) { l, sorun -> gelen = l to sorun }
        ekIsi.removeFirst().run()
        assertEquals("2 fotoğraf eklenemedi. Fotoğraf kaydedilemedi. Depolama dolu olabilir.", gelen!!.second!!.mesaj)
        d.fotograflariHazirla(listOf("content://a/bozuk")) { l, sorun -> gelen = l to sorun }
        ekIsi.removeFirst().run()
        assertEquals("Bir fotoğraf açılamadı.", gelen!!.second!!.mesaj)
    }
}

