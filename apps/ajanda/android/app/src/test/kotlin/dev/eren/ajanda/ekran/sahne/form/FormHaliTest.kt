package dev.eren.ajanda.ekran.sahne.form

import dev.eren.ajanda.cekirdek.AjandaBaglanti
import dev.eren.ajanda.cekirdek.AjandaEki
import dev.eren.ajanda.cekirdek.AjandaZamani
import dev.eren.ajanda.cekirdek.GunBolumu
import dev.eren.ajanda.cekirdek.HaftaGunu
import dev.eren.ajanda.cekirdek.Hatirlatma
import dev.eren.ajanda.cekirdek.KayitTuru
import dev.eren.ajanda.cekirdek.Tekrar
import dev.eren.ajanda.cekirdek.TekrarSikligi
import dev.eren.ajanda.cekirdek.V3Alanlari
import dev.eren.ajanda.ekran.FormAlani
import dev.eren.ajanda.ekran.KayitFormu
import dev.eren.ajanda.ekran.an
import dev.eren.ajanda.ekran.kayit
import dev.eren.ajanda.ekran.sahne.veri.BaglantiDenetimi
import dev.eren.ajanda.ekran.sahne.veri.FormBaglantisi
import dev.eren.ajanda.ekran.sahne.veri.FormDenetimi
import dev.eren.ajanda.ekran.sahne.veri.FormEki
import dev.eren.ajanda.ekran.sahne.veri.FormHali
import dev.eren.ajanda.ekran.sahne.veri.FormHaliKaydi
import dev.eren.ajanda.ekran.sahne.veri.FormKapisi
import dev.eren.ajanda.ekran.sahne.veri.FormMetinleri
import dev.eren.ajanda.ekran.sahne.veri.FormV3
import dev.eren.ajanda.ekran.sahne.veri.TekrarSecimi
import dev.eren.ajanda.ekran.sahne.veri.V3Eylemi
import dev.eren.ajanda.ekran.sahne.veri.ZamanTuru
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/** Formun saf mantığı: eski formun kuralları, aralık, tekrar, öneri, kapı ve kaydın geri gelmesi (Android'siz). */
class FormHaliTest {
    private val gun = LocalDate.of(2026, 3, 12)
    private val dilim = "Europe/Istanbul"
    private fun yeni() = FormHali.yeni(gun, gun, dilim, listOf(Hatirlatma.Once(60)), true)

    /** [gun] bugünken ileri bir günle açılan yeni kayıt (Takvim'de güne uzun basma ya da seçili güne artı). */
    private fun ileri(gunSonra: Long = 5) = FormHali.yeni(gun.plusDays(gunSonra), gun, dilim, listOf(Hatirlatma.Once(60)), true)

    // ----------------------------------------------------------------------------------------------
    // Eski formun doğrulama kuralları
    // ----------------------------------------------------------------------------------------------

    @Test
    fun eskiFormunDogrulamaKurallariAynen() {
        assertEquals(listOf(FormAlani.BASLIK to "Başlık boş olamaz."), FormDenetimi.denetle(yeni()).map { it.alan to it.mesaj })
        assertEquals("Başlık boş olamaz.", FormDenetimi.denetle(yeni().baslikVer("   ")).single().mesaj)
        val uzun = yeni().baslikVer("a".repeat(201))
        assertEquals("Başlık çok uzun: en çok 200 karakter olabilir, şu an 201.", FormDenetimi.denetle(uzun).single().mesaj)
        assertEquals("190 / 200", FormDenetimi.sayac(yeni().baslikVer("a".repeat(190))))
        assertNull(FormDenetimi.sayac(yeni().baslikVer("a".repeat(150))))
        val not = yeni().baslikVer("x").aciklamaVer("n".repeat(4001))
        assertEquals(FormAlani.ACIKLAMA, FormDenetimi.denetle(not).single().alan)
        var h = yeni().baslikVer("x")
        for (dk in listOf(0, 5, 10, 15, 20, 30, 45, 120)) h = h.hatirlatmaDegistir(Hatirlatma.Once(dk))
        assertEquals(9, h.form.hatirlatmalar.size)
        assertEquals("En çok 8 hatırlatma seçilebilir.", FormDenetimi.denetle(h).single().mesaj)
        // Tekrarlı kayıt tarihsiz olamaz.
        val tekrarli = yeni().baslikVer("x").tekrarVer(TekrarSecimi.HER_HAFTA).zamanTuruVer(ZamanTuru.TARIHSIZ, gun, LocalTime.NOON)
        assertEquals(FormAlani.TEKRAR to "Bu kayıt tekrar ediyor; bir gün seçilmeli.", FormDenetimi.denetle(tekrarli).single().let { it.alan to it.mesaj })
        // Sorun alanı düzeltilince yalnız onun sorunu kalkar.
        val iki = FormDenetimi.denetle(yeni().aciklamaVer("n".repeat(4001)))
        assertEquals(listOf(FormAlani.ACIKLAMA), FormDenetimi.temizle(iki, FormAlani.BASLIK).map { it.alan })
    }

    // ----------------------------------------------------------------------------------------------
    // Yeni kayıt: bugün saatsiz, ileri gün önerilen saatle (SAHNE.md §3.8)
    // ----------------------------------------------------------------------------------------------

    @Test
    fun yeniKayitBugunSaatsizIleriGunOnerilenSaatleAcilir() {
        // Bugün: eskisi gibi saatsiz "gün içinde", varsayılan hatırlatmayla.
        val b = yeni()
        assertEquals(gun, b.form.tarih)
        assertNull(b.form.saat)
        assertEquals(ZamanTuru.GUN_ICINDE, b.zamanTuru)
        assertFalse(b.saatOneri)
        assertEquals(listOf(Hatirlatma.Once(60)), b.form.hatirlatmalar)
        assertEquals(AjandaZamani.Gun(gun.toString(), null, dilim, null), b.govde().zaman)
        // İleri gün: saatli, önerilen saat günün başı (bugünün saatinden türemez), öneri olduğu bilinir.
        val h = ileri()
        assertEquals(gun.plusDays(5), h.form.tarih)
        assertEquals(LocalTime.of(9, 0), FormHali.ILERI_GUN_SAATI)
        assertEquals(FormHali.ILERI_GUN_SAATI, h.form.saat)
        assertEquals(ZamanTuru.SAATLI, h.zamanTuru)
        assertTrue(h.saatOneri)
        assertEquals(listOf(Hatirlatma.Once(60)), h.form.hatirlatmalar)
        assertEquals(AjandaZamani.An(gun.plusDays(5).toString(), "09:00", null, dilim, null), h.govde().zaman)
        // Yarın da ileri gündür; geçmiş bir gün (Takvim'de eski güne uzun basma) bugün gibi saatsiz.
        assertEquals(ZamanTuru.SAATLI, ileri(1).zamanTuru)
        val gecmis = ileri(-3)
        assertEquals(ZamanTuru.GUN_ICINDE, gecmis.zamanTuru)
        assertNull(gecmis.form.saat)
    }

    @Test
    fun ileriGundeTekDokunuslaGunIcineDonulurVeKayitSaatsizOlur() {
        val h = ileri().zamanTuruVer(ZamanTuru.GUN_ICINDE, gun, LocalTime.of(14, 45))
        assertEquals(ZamanTuru.GUN_ICINDE, h.zamanTuru)
        assertFalse(h.saatOneri)
        assertEquals(AjandaZamani.Gun(gun.plusDays(5).toString(), null, dilim, null), h.govde().zaman)
        // Bilerek saatsize dönüldü: gün değişse de saat geri gelmez.
        val baskaGun = h.tarihVer(gun.plusDays(9), gun)
        assertEquals(AjandaZamani.Gun(gun.plusDays(9).toString(), null, dilim, null), baskaGun.govde().zaman)
        // Yeniden "Saatli": gün ileri olduğu için bugünün saati (14:45) değil günün başı önerilir; artık kullanıcının seçimi.
        val yine = baskaGun.zamanTuruVer(ZamanTuru.SAATLI, gun, LocalTime.of(14, 45))
        assertEquals(LocalTime.of(9, 0), yine.form.saat)
        assertFalse(yine.saatOneri)
    }

    @Test
    fun formdaGunDegisinceDokunulmamisTurGuneUyar() {
        // Bugün -> ileri gün: mezura önerilen saatle açılır.
        val yarin = yeni().tarihVer(gun.plusDays(1), gun)
        assertEquals(ZamanTuru.SAATLI, yarin.zamanTuru)
        assertEquals(LocalTime.of(9, 0), yarin.form.saat)
        assertTrue(yarin.saatOneri)
        // İleri gün -> başka ileri gün: öneri durur.
        val sonra = yarin.tarihVer(gun.plusDays(20), gun)
        assertEquals(AjandaZamani.An(gun.plusDays(20).toString(), "09:00", null, dilim, null), sonra.govde().zaman)
        assertTrue(sonra.saatOneri)
        // İleri gün -> bugün: öneri kalkar, form bugünkü hâline (saatsiz) döner; yeniden ileri gün yine önerir.
        val bugune = sonra.tarihVer(gun, gun)
        assertEquals(yeni(), bugune)
        assertTrue(bugune.tarihVer(gun.plusDays(2), gun).saatOneri)
        // Geçmiş gün bugün gibi.
        assertNull(yarin.tarihVer(gun.minusDays(1), gun).form.saat)
    }

    /** Mezuraya dokunup saati değiştirmemek (ibrenin altındaki çentik, "09:00"ı olduğu gibi onaylama) öneriyi sahiplenmektir. */
    @Test
    fun saatiDegistirmedenDokunmakOneriyiSahiplenir() {
        val oneri = ileri()
        assertTrue(oneri.saatOneri)
        val benim = oneri.saatiSahiplen()
        assertFalse(benim.zamanOtomatik)
        assertFalse(benim.saatOneri)
        assertNull(FormMetinleri.saatOnerisi(benim))
        assertEquals("Ekle", FormMetinleri.ekle(benim))
        // Kayda dokunmaz: gövde aynı, yalnız "öneri" işareti kalktı.
        assertEquals(oneri.govde(), benim.govde())
        assertEquals(oneri.copy(zamanOtomatik = false), benim)
        // Artık kullanıcının: gün değişince (bugün dahil) saat durur.
        assertEquals(LocalTime.of(9, 0), benim.tarihVer(gun, gun).form.saat)
        // Öneri yokken hiçbir şey yapmaz (aynı nesne): saatsiz yeni form, sahiplenilmiş saat, düzenleme.
        assertSame(benim, benim.saatiSahiplen())
        val bugun = yeni()
        assertSame(bugun, bugun.saatiSahiplen())
        assertTrue(bugun.zamanOtomatik)
        val duzenleme = FormHali(KayitFormu.yeni(KayitTuru.GOREV, gun.plusDays(5), dilim, emptyList()).saatVer(LocalTime.of(9, 0)))
        assertSame(duzenleme, duzenleme.saatiSahiplen())
    }

    @Test
    fun kullanicininZamanSecimiGunDegisinceEzilmez() {
        // Saati kendisi ayarladı: ileri günden bugüne ve başka güne geçince saat durur.
        val ayarli = ileri().saatVer(LocalTime.of(14, 30))
        assertFalse(ayarli.saatOneri)
        assertEquals(AjandaZamani.An(gun.toString(), "14:30", null, dilim, null), ayarli.tarihVer(gun, gun).govde().zaman)
        assertEquals(LocalTime.of(14, 30), ayarli.tarihVer(gun, gun).tarihVer(gun.plusDays(2), gun).form.saat)
        // Önerilen saati "Saatli"ye dokunarak onayladı ya da bitiş ekledi: saat artık onun.
        val onayli = ileri().zamanTuruVer(ZamanTuru.SAATLI, gun, LocalTime.of(14, 45))
        assertFalse(onayli.saatOneri)
        assertEquals(LocalTime.of(9, 0), onayli.tarihVer(gun, gun).form.saat)
        val bitisli = ileri().bitisVer(LocalTime.of(10, 30))
        assertFalse(bitisli.saatOneri)
        assertEquals(AjandaZamani.An(gun.toString(), "09:00", 90, dilim, null), bitisli.tarihVer(gun, gun).govde().zaman)
        // Bugünde "Saatli"yi kendisi seçti (öneri şimdiden): ileri güne geçince saat 09:00'a çekilmez.
        val bugunSaatli = yeni().zamanTuruVer(ZamanTuru.SAATLI, gun, LocalTime.of(14, 45))
        assertEquals(LocalTime.of(14, 45), bugunSaatli.tarihVer(gun.plusDays(1), gun).form.saat)
        // Bugünde gün bölümü seçti ya da "Gün içinde"ye kendisi dokundu: ileri güne geçince saat açılmaz, bölüm durur.
        val aksam = yeni().bolumVer(GunBolumu.AKSAM).tarihVer(gun.plusDays(1), gun)
        assertEquals(AjandaZamani.Gun(gun.plusDays(1).toString(), GunBolumu.AKSAM, dilim, null), aksam.govde().zaman)
        val gunIci = yeni().zamanTuruVer(ZamanTuru.GUN_ICINDE, gun, LocalTime.of(14, 45)).tarihVer(gun.plusDays(1), gun)
        assertEquals(ZamanTuru.GUN_ICINDE, gunIci.zamanTuru)
    }

    @Test
    fun tarihsizdenDonusKullanicininSecimidir() {
        // Tarihsiz yalnız dokunarak seçilir; oradan dönülen tür de öyle: sonra seçilen ileri gün türü değiştirmez.
        val tarihsiz = ileri().zamanTuruVer(ZamanTuru.TARIHSIZ, gun, LocalTime.of(14, 45))
        assertNull(tarihsiz.govde().zaman)
        assertFalse(tarihsiz.saatOneri)
        val gunIci = tarihsiz.zamanTuruVer(ZamanTuru.GUN_ICINDE, gun, LocalTime.of(14, 45))
        assertEquals(AjandaZamani.Gun(gun.toString(), null, dilim, null), gunIci.govde().zaman)
        assertEquals(ZamanTuru.GUN_ICINDE, gunIci.tarihVer(gun.plusDays(3), gun).zamanTuru)
        // Tarihsizden saatliye: gün bugün olur, öneri şimdiden türer (bugün için anlamlı olan o).
        val saatli = tarihsiz.zamanTuruVer(ZamanTuru.SAATLI, gun, LocalTime.of(14, 45))
        assertEquals(AjandaZamani.An(gun.toString(), "14:45", null, dilim, null), saatli.govde().zaman)
        assertFalse(saatli.saatOneri)
    }

    @Test
    fun duzenlemedeVeRetDuzeltmedeZamanKendiligindenDegismez() {
        // Saatsiz ileri tarihli eski kayıt: saatsiz açılır, dokunulmadıkça gövdesi temelin aynısı.
        val ileriGun = gun.plusDays(4).toString()
        val h = FormHali.kayittan(kayit("k1", "Fatura", AjandaZamani.Gun(ileriGun, null, dilim, null)), dilim)
        assertFalse(h.zamanOtomatik)
        assertFalse(h.saatOneri)
        assertEquals(ZamanTuru.GUN_ICINDE, h.zamanTuru)
        assertEquals(h.temel!!.govde, h.govde())
        // Gün değiştirilince de saat açılmaz (bugüne, ileri güne).
        assertEquals(AjandaZamani.Gun(gun.plusDays(6).toString(), null, dilim, null), h.tarihVer(gun.plusDays(6), gun).govde().zaman)
        assertEquals(AjandaZamani.Gun(gun.toString(), null, dilim, null), h.tarihVer(gun, gun).govde().zaman)
        // Saatli kayıt bugüne taşınınca saati düşmez.
        val saatli = FormHali.kayittan(kayit("k2", "Diş", an(ileriGun, "17:00")), dilim)
        assertEquals(LocalTime.of(17, 0), saatli.tarihVer(gun, gun).form.saat)
        // Ret düzeltme de var olan gövdedir.
        val ret = FormHali.retten(h.govde(), dilim, true, "Ekleme", "PC kaydı reddetti")
        assertFalse(ret.zamanOtomatik)
        assertNull(ret.tarihVer(gun.plusDays(2), gun).form.saat)
    }

    @Test
    fun onerilenSaatDondurmedeOneriKalirVeEkranSoyler() {
        val h = ileri().baslikVer("Dişçi")
        // Döndürme ve süreç ölümü: öneri öneri olarak geri gelir (sonra seçilen bugün yine saatsize döndürür).
        val geri = FormHaliKaydi.duzden(FormHaliKaydi.duz(h))
        assertEquals(h, geri)
        assertTrue(geri!!.saatOneri)
        assertNull(geri.tarihVer(gun, gun).form.saat)
        val elle = h.saatVer(LocalTime.of(16, 0))
        assertEquals(elle, FormHaliKaydi.oku(FormHaliKaydi.yaz(elle)))
        // Düğme önerilen saati söyler; kullanıcı saati sahiplenince ya da saat yokken düz "Ekle".
        assertEquals("Ekle · 09:00", FormMetinleri.ekle(h))
        assertEquals("Ekle", FormMetinleri.ekle(elle))
        assertEquals("Ekle", FormMetinleri.ekle(yeni()))
        // Not: saatin öneri olduğu ve iki çıkış; "Bitti"den sonra nedeni de.
        assertEquals("Önerilen saat. Kaydırarak değiştir; saati yoksa “Gün içinde”yi seç.", FormMetinleri.saatOnerisi(h))
        assertEquals(
            "Kaydetmeden önce saate bak: 09:00 yalnızca öneri. Kaydırarak değiştir; saati yoksa “Gün içinde”yi seç.",
            FormMetinleri.saatOnerisi(h, vurgulu = true),
        )
        assertNull(FormMetinleri.saatOnerisi(elle))
        assertNull(FormMetinleri.saatOnerisi(yeni()))
    }

    // ----------------------------------------------------------------------------------------------
    // Zaman: tür, aralık, gün bölümü
    // ----------------------------------------------------------------------------------------------

    @Test
    fun zamanTuruGecisleri() {
        val saatli = yeni().zamanTuruVer(ZamanTuru.SAATLI, gun, LocalTime.of(13, 0))
        assertEquals(ZamanTuru.SAATLI, saatli.zamanTuru)
        assertEquals(AjandaZamani.An(gun.toString(), "13:00", null, dilim, null), saatli.govde().zaman)
        val tarihsiz = saatli.zamanTuruVer(ZamanTuru.TARIHSIZ, gun, LocalTime.NOON)
        assertNull(tarihsiz.govde().zaman)
        // Tarihsizden saatliye: gün bugün, saat önerilen.
        val geri = tarihsiz.zamanTuruVer(ZamanTuru.SAATLI, gun.plusDays(1), LocalTime.of(9, 15))
        assertEquals(AjandaZamani.An(gun.plusDays(1).toString(), "09:15", null, dilim, null), geri.govde().zaman)
        // Gün bölümü yalnız gün içinde; saat seçilince kalkar.
        val aksam = yeni().bolumVer(GunBolumu.AKSAM)
        assertEquals(GunBolumu.AKSAM, (aksam.govde().zaman as AjandaZamani.Gun).gunBolumu)
        assertNull(aksam.saatVer(LocalTime.of(20, 0)).form.gunBolumu)
        // Aynı türe yeniden dokunmak hiçbir şeyi değiştirmez (kullanıcının sözü düşmez).
        assertSame(aksam, aksam.zamanTuruVer(ZamanTuru.GUN_ICINDE, gun, LocalTime.NOON))
    }

    @Test
    fun aralikBitisSaatiyleSureOlur() {
        val h = yeni().zamanTuruVer(ZamanTuru.SAATLI, gun, LocalTime.of(13, 0)).bitisVer(LocalTime.of(14, 30))
        assertEquals(90, h.sureDk)
        assertEquals(LocalTime.of(14, 30), h.bitis)
        assertEquals(90, (h.govde().zaman as AjandaZamani.An).sureDk)
        assertEquals("13:00–14:30", FormMetinleri.aralik(h))
        // Başlangıç kayınca süre korunur, bitiş kayar.
        val kaydi = h.saatVer(LocalTime.of(15, 0))
        assertEquals(LocalTime.of(16, 30), kaydi.bitis)
        // Gece yarısını aşan bitiş ertesi güne düşer.
        val gece = h.saatVer(LocalTime.of(23, 0)).bitisVer(LocalTime.of(1, 0))
        assertEquals(120, gece.sureDk)
        assertTrue(gece.bitisErtesiGun)
        assertEquals("23:00–01:00 (ertesi gün)", FormMetinleri.aralik(gece))
        // Gün içine geçişte süre kalkar; kaldırınca süre yok.
        assertNull(h.zamanTuruVer(ZamanTuru.GUN_ICINDE, gun, LocalTime.NOON).sureDk)
        assertNull((h.bitisVer(null).govde().zaman as AjandaZamani.An).sureDk)
        // Başlangıçla aynı bitiş süre vermez.
        assertNull(h.bitisVer(LocalTime.of(13, 0)).sureDk)
    }

    @Test
    fun birGunuAsanSureDokunulmadanKorunur() {
        val k = kayit("k1", "Kamp", an("2026-03-20", "10:00", sure = 2 * 1440 + 60))
        val h = FormHali.kayittan(k, dilim)
        assertNull(h.bitis)
        assertEquals(2 * 1440 + 60, (h.govde().zaman as AjandaZamani.An).sureDk)
        assertEquals("10:00, 49 sa", FormMetinleri.aralik(h))
    }

    @Test
    fun onerilenBaslangicCetveldekiGibi() {
        assertEquals(LocalTime.of(14, 45), FormHali.varsayilanSaat(LocalTime.of(14, 20)))
        assertEquals(LocalTime.of(14, 30), FormHali.varsayilanSaat(LocalTime.of(14, 10)))
        assertEquals(LocalTime.of(23, 45), FormHali.varsayilanSaat(LocalTime.of(23, 50)))
    }

    // ----------------------------------------------------------------------------------------------
    // Tekrar
    // ----------------------------------------------------------------------------------------------

    @Test
    fun tekrarSecenekleriVeOzelBicimKorunur() {
        val h = yeni().baslikVer("İmza").tekrarVer(TekrarSecimi.HAFTA_ICI)
        assertEquals(Tekrar(TekrarSikligi.HAFTALIK, 1, listOf(HaftaGunu.PZT, HaftaGunu.SAL, HaftaGunu.CAR, HaftaGunu.PER, HaftaGunu.CUM), null, null), h.govde().tekrar)
        assertEquals(TekrarSecimi.HAFTA_ICI, h.tekrarSecimi)
        assertNull(h.tekrarVer(TekrarSecimi.YOK).govde().tekrar)
        val ozel = Tekrar(TekrarSikligi.HAFTALIK, 2, listOf(HaftaGunu.PZT, HaftaGunu.CAR), null, 10)
        val k = FormHali.kayittan(kayit("k", "Ders", AjandaZamani.Gun("2026-03-16", null, dilim, null)).copy(tekrar = ozel), dilim)
        assertEquals(TekrarSecimi.OZEL, k.tekrarSecimi)
        assertEquals("Her 2 haftada Pzt, Çar · 10 kez", FormMetinleri.tekrar(k))
        // Özel seçilemez; dokunulmadıkça gövdede aynen kalır.
        assertSame(k, k.tekrarVer(TekrarSecimi.OZEL))
        assertEquals(ozel, k.govde().tekrar)
    }

    // ----------------------------------------------------------------------------------------------
    // Düzenleme temeli
    // ----------------------------------------------------------------------------------------------

    @Test
    fun duzenlemeTemeliFormunAcildigiHal() {
        val k = kayit("k1", "Diş kontrolü", an("2026-03-12", "17:00", sure = 45, ifade = "perşembe beşte")).copy(
            revizyon = 7,
            hatirlatmalar = listOf(Hatirlatma.Once(60)),
            aciklama = "Kartı unutma",
        )
        val h = FormHali.kayittan(k, dilim)
        assertEquals(7L, h.temel!!.revizyon)
        // Dokunulmamış form: gövde temelin aynısı (çekirdek hiçbir şey göndermez); söz ve süre korunur.
        assertEquals(h.temel!!.govde, h.govde())
        assertEquals(AjandaZamani.An("2026-03-12", "17:00", 45, dilim, "perşembe beşte"), h.govde().zaman)
        assertEquals("Söylenen: “perşembe beşte”", FormMetinleri.soylenen(h))
        // Başlık değişir, temel kalır; zaman değişince söz düşer.
        val b = h.baslikVer("Diş çekimi")
        assertEquals(h.temel, b.temel)
        assertNotEquals(b.temel!!.govde, b.govde())
        assertNull((h.saatVer(LocalTime.of(18, 0)).govde().zaman as AjandaZamani.An).ifade)
        // Özgün dönem dokunulmadıkça korunur; tür seçili görünmez.
        val donem = FormHali.kayittan(kayit("d", "Tatil", AjandaZamani.Donem("2026-07-01", "2026-07-10", dilim, null)), dilim)
        assertNull(donem.zamanTuru)
        assertEquals(AjandaZamani.Donem("2026-07-01", "2026-07-10", dilim, null), donem.govde().zaman)
    }

    // ----------------------------------------------------------------------------------------------
    // Çizim önerisi ve elle seçim
    // ----------------------------------------------------------------------------------------------

    @Test
    fun baslikYazilincaOneriGelirElleSecimEzer() {
        val h = yeni().baslikVer("Dişçiye git")
        // Öneri yazma durunca güncellenir (ekran 150 ms bekler).
        assertEquals("genel", h.cizim)
        val o = h.oneriyiGuncelle()
        assertEquals("dis", o.cizim)
        assertSame(o, o.oneriyiGuncelle())
        // Elle seçim öneriyi ezer: başlık değişse de çizim kalır.
        val elle = o.cizimSec("kitap")
        assertEquals("kitap", elle.baslikVer("Market alışverişi").oneriyiGuncelle().cizim)
        assertEquals("market", elle.baslikVer("Market alışverişi").oneriyiGuncelle().cizimSec(null).cizim)
        // Kaydın kendi simgesi (asistan) öneriden önce gelir; elle seçim ondan da önce.
        val k = FormHali.kayittan(kayit("k", "Market").copy(v3 = V3Alanlari(simge = "kahve")), dilim)
        assertEquals("kahve", k.cizim)
        assertEquals("spor", k.cizimSec("spor").cizim)
        // Takımda olmayan simge genel çizer (listelerle aynı kural).
        assertEquals("genel", FormHali.kayittan(kayit("k", "Market").copy(v3 = V3Alanlari(simge = "uzay_gemisi")), dilim).cizim)
    }

    // ----------------------------------------------------------------------------------------------
    // Kapı: çekirdeğe yalnız v2
    // ----------------------------------------------------------------------------------------------

    @Test
    fun kapiKapaliVeCekirdegeYalnizV2Gider() {
        assertFalse("v3 yazma yolu bağlanmadan bayrak açılmaz", FormKapisi.V3_YAZMA_ACIK)
        assertFalse(FormKapisi.V3_YOLU_BAGLI)
        val h = yeni().baslikVer("Market").cizimSec("market").v3Degistir {
            it.copy(bolge = "Migros").baglantiEkle(FormBaglantisi("https://ornek.com/liste", "Liste"))
                .ekEkle(FormEki("e_1", bayt = 10, ozet = "a".repeat(64), olusturmaMs = 1)).kapakYap("e_1")
        }
        val giden = FormKapisi.cekirdegeGiden(h)
        // v3'süz formla aynı gövde: v3 alanları çekirdeğe giden hiçbir yerde yok.
        assertEquals(yeni().baslikVer("Market").govde(), giden)
        assertEquals("Market", giden.baslik)
    }

    // ----------------------------------------------------------------------------------------------
    // Döndürme ve süreç ölümü: durumun düz kaydı
    // ----------------------------------------------------------------------------------------------

    @Test
    fun butunDurumKaydedilipGeriGelir() {
        val k = kayit("k9", "Okul toplantısı", an("2026-03-14", "18:00", sure = 90)).copy(
            revizyon = 3,
            aciklama = "Veli",
            tekrar = Tekrar(TekrarSikligi.AYLIK, 1, null, "2026-12-31", null),
            hatirlatmalar = listOf(Hatirlatma.Once(1440), Hatirlatma.Mutlak("2026-03-13", "20:00", dilim)),
            taslak = true,
            v3 = V3Alanlari(
                simge = "okul",
                bolge = "Okul",
                baglantilar = listOf(AjandaBaglanti("https://okul.example/veli", null)),
                ekler = listOf(AjandaEki("e_a", "image/jpeg", 1234, 800, 600, "b".repeat(64), true, 99)),
            ),
        )
        val h = FormHali.kayittan(k, dilim)
            .baslikVer("Okul toplantısı (değişti)")
            .bitisVer(LocalTime.of(20, 0))
            .cizimSec("toplanti")
            .v3Eylem(V3Eylemi.BaglantiEkle(FormBaglantisi("http://[::1]:8080/a?b#c", "Yerel")))
            .v3Eylem(V3Eylemi.BaglantiDuzenle("http://[::1]:8080/a?b#c", FormBaglantisi("http://[::1]:8080/a?b#c", null)))
            .v3Eylem(V3Eylemi.FotografEkle(FormEki("e_b", bayt = 5, ozet = "d".repeat(64), olusturmaMs = 3)))
            .v3Eylem(V3Eylemi.KapakYap("e_b"))
            .v3Eylem(V3Eylemi.FotografCikar("e_a"))
            .v3Eylem(V3Eylemi.KapakYap(null))
            .v3Eylem(V3Eylemi.BaglantiCikar("https://okul.example/veli"))
            .copy(dilimTanindi = false)
        assertEquals(7, h.v3.eylemler.size)
        assertNull(h.v3.kapak)
        val geri = FormHaliKaydi.oku(FormHaliKaydi.yaz(h))
        assertEquals(h, geri)
        assertEquals(h, FormHaliKaydi.duzden(FormHaliKaydi.duz(h)))
        // Ret düzeltmesi ve meta da.
        val r = FormHali.retten(h.govde(), dilim, true, "Ekleme", "PC kaydı reddetti").aciklamaVer("x\ny")
        assertEquals(r, FormHaliKaydi.oku(FormHaliKaydi.yaz(r)))
        // Bozuk kayıt: null (ekran baştan yükler).
        assertNull(FormHaliKaydi.oku(mapOf("tur" to "YOK")))
        assertNull(FormHaliKaydi.duzden(listOf("tek")))
    }

    // ----------------------------------------------------------------------------------------------
    // v3 alanlarının kuralları
    // ----------------------------------------------------------------------------------------------

    @Test
    fun v3SinirlariVeKapak() {
        var v = FormV3()
        for (i in 1..10) v = v.uygula(V3Eylemi.FotografEkle(FormEki("e_$i", bayt = 1, ozet = "c".repeat(64), olusturmaMs = 0)))
        assertEquals(8, v.ekler.size)
        // Sınırı aşan ekleme etkisiz ve eylem olarak yazılmaz.
        assertEquals(8, v.eylemler.size)
        v = v.uygula(v.kapakEylemi("e_3"))
        assertEquals("e_3", v.kapak)
        assertEquals(V3Eylemi.KapakYap(null), v.kapakEylemi("e_3"))
        assertNull(v.uygula(v.kapakEylemi("e_3")).kapak)
        assertNull(v.uygula(V3Eylemi.FotografCikar("e_3")).kapak)
        assertEquals(v, v.uygula(V3Eylemi.KapakYap("yok")))
        var b = FormV3()
        for (i in 1..12) b = b.uygula(V3Eylemi.BaglantiEkle(FormBaglantisi("https://a$i.com")))
        assertEquals(10, b.baglantilar.size)
        assertEquals(b, b.uygula(V3Eylemi.BaglantiEkle(FormBaglantisi("https://a1.com"))))
    }

    /**
     * Fotoğraf ve bağlantı listeleri tek parça yazılmaz: form öğe eylemlerini sırasıyla tutar (eşzamanlı düzenlemede öteki
     * tarafın eklediği düşmesin). v3 yolu bağlanınca her eylem ayrı çağrıdır.
     */
    @Test
    fun fotografVeBaglantiOgeEylemleriOlarakTutulur() {
        val ek = FormEki("e_1", bayt = 1, ozet = "c".repeat(64), olusturmaMs = 0)
        val a = FormBaglantisi("https://a.com", "A")
        val v = FormV3()
            .uygula(V3Eylemi.FotografEkle(ek))
            .uygula(V3Eylemi.KapakYap("e_1"))
            .uygula(V3Eylemi.BaglantiEkle(a))
            .uygula(V3Eylemi.BaglantiDuzenle("https://a.com", FormBaglantisi("https://b.com", "B")))
            .uygula(V3Eylemi.BaglantiCikar("https://yok.com"))
        assertEquals(
            listOf(
                V3Eylemi.FotografEkle(ek),
                V3Eylemi.KapakYap("e_1"),
                V3Eylemi.BaglantiEkle(a),
                V3Eylemi.BaglantiDuzenle("https://a.com", FormBaglantisi("https://b.com", "B")),
            ),
            v.eylemler,
        )
        assertEquals(listOf(FormBaglantisi("https://b.com", "B")), v.baglantilar)
        // Düzenleme başka öğenin adresine çakışamaz.
        val iki = v.uygula(V3Eylemi.BaglantiEkle(FormBaglantisi("https://c.com")))
        assertEquals(iki, iki.uygula(V3Eylemi.BaglantiDuzenle("https://c.com", FormBaglantisi("https://b.com"))))
        // Kayıttan gelen listeler eylem değildir: form açılınca eylem yok.
        val k = FormHali.kayittan(kayit("k", "Kamp").copy(v3 = V3Alanlari(baglantilar = listOf(AjandaBaglanti("https://a.com", null)))), dilim)
        assertTrue(k.v3.eylemler.isEmpty())
        assertEquals(listOf(V3Eylemi.BaglantiCikar("https://a.com")), k.v3Eylem(V3Eylemi.BaglantiCikar("https://a.com")).v3.eylemler)
    }

    @Test
    fun baglantiAdresiSozlesmeKuraliyla() {
        assertEquals("https://ornek.com/a", BaglantiDenetimi.duzelt("  ornek.com/a "))
        assertEquals("https://Ornek.com", BaglantiDenetimi.duzelt("HTTPS://Ornek.com"))
        assertEquals("ornek.com", BaglantiDenetimi.alanAdi("https://Ornek.COM/yol?x=1#p"))
        assertEquals("[::1]", BaglantiDenetimi.alanAdi("http://[::1]:8080/"))
        assertEquals("192.168.1.2", BaglantiDenetimi.alanAdi("http://192.168.1.2"))
        for (kotu in listOf(
            "ftp://a.com", "https://", "https://a b.com", "https://-a.com", "https://a_.com", "https://u@a.com",
            "https://a.com:0", "https://a.com:080", "https://a.com:70000", "https://ğ.com", "https://a.com/{x}", "HTTPS://a.com",
        )) {
            assertFalse(kotu, BaglantiDenetimi.gecerliMi(kotu))
        }
    }

    @Test
    fun hatirlatmaVarIzinAniIcin() {
        assertTrue(yeni().baslikVer("x").hatirlatmaVar)
        assertFalse(yeni().baslikVer("x").zamanTuruVer(ZamanTuru.TARIHSIZ, gun, LocalTime.NOON).hatirlatmaVar)
        assertFalse(yeni().baslikVer("x").hatirlatmaDegistir(Hatirlatma.Once(60)).hatirlatmaVar)
        assertEquals(KayitTuru.NOT, yeni().turVer(KayitTuru.NOT).govde().tur)
        assertEquals(KayitFormu.BASLIK_SINIRI, 200)
    }
}
