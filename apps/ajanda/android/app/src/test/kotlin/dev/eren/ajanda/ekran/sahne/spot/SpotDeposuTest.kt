package dev.eren.ajanda.ekran.sahne.spot

import dev.eren.ajanda.cekirdek.AjandaZamani
import dev.eren.ajanda.cekirdek.Degisim
import dev.eren.ajanda.cekirdek.DuzenlemeTemeli
import dev.eren.ajanda.cekirdek.Hatirlatma
import dev.eren.ajanda.cekirdek.KayitDurumu
import dev.eren.ajanda.cekirdek.KayitGovdesi
import dev.eren.ajanda.cekirdek.KayitTuru
import dev.eren.ajanda.cekirdek.Sekme
import dev.eren.ajanda.cekirdek.TakvimOgesi
import dev.eren.ajanda.ekran.CekirdekYuzu
import dev.eren.ajanda.ekran.SahteYuz
import dev.eren.ajanda.ekran.gor
import dev.eren.ajanda.ekran.gun
import dev.eren.ajanda.ekran.kayit
import dev.eren.ajanda.ekran.sahne.bugun.GUN
import dev.eren.ajanda.ekran.sahne.bugun.Hemen
import dev.eren.ajanda.ekran.sahne.bugun.SIMDI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executor
import kotlin.random.Random

/** Düzenleme çağrılarını gövdesiyle kaydeden sahte (temel ve gövde denetlensin). */
class DuzenlemeKaydi(val ic: SahteYuz) : CekirdekYuzu by ic {
    val duzenlemeler = mutableListOf<Triple<String, DuzenlemeTemeli?, KayitGovdesi>>()

    override fun duzenle(kayitId: String, temel: DuzenlemeTemeli?, govde: KayitGovdesi) {
        duzenlemeler += Triple(kayitId, temel, govde)
        ic.duzenle(kayitId, temel, govde)
    }
}

/** Her seferinde listenin ilkini seçen belirlenimci seçici. */
object IlkSecici : SpotSecici {
    override fun sec(adaylar: List<SpotAdayi>): SpotAdayi = adaylar.first()
}

/** Spot'un deposu sahte çekirdekle: seçim, geçme, kabul, geri alma, boş an, seçimden sonra değişen ya da silinen kayıt. */
class SpotDeposuTest {
    private val c = SahteYuz()
    private val yuz = DuzenlemeKaydi(c)
    private val dilim = "Europe/Istanbul"

    private fun depo(secici: SpotSecici = IlkSecici, calistirici: Executor = Hemen) =
        SpotDeposu({ yuz }, calistirici, { it() }, { SIMDI }, secici, { dilim })

    private fun gunOnce(n: Long) = SIMDI.minusDays(n).toInstant().toEpochMilli()

    private fun ekle(id: String, baslik: String = "İş $id", gunOnce: Long = 3, zaman: AjandaZamani? = null) {
        c.kayitlar[id] = kayit(id, baslik, zaman, olusturma = gunOnce(gunOnce))
    }

    private val SpotDeposu.m get() = model.value
    private val SpotDeposu.isik get() = model.value as SpotModeli.Isikta
    private fun degisim(vararg idler: String) = Degisim(idler.toList(), false, false, false, false, emptyList())
    private fun yazmalar() = c.cagrilar.filter { it.startsWith("duzenle") || it.startsWith("ekle") || it.startsWith("durum") }

    @Test
    fun bosYigindaIsikYanmaz() {
        c.kayitlar["not"] = kayit("not", "Kitap fikri", tur = KayitTuru.NOT)
        c.kayitlar["oneri"] = kayit("oneri", "Öneri", taslak = true)
        c.kayitlar["tarihli"] = kayit("tarihli", "Tarihli", gun(GUN.plusDays(2).toString()))
        c.kayitlar["biten"] = kayit("biten", "Biten", durum = KayitDurumu.TAMAM)
        val d = depo()
        d.uyandir()
        assertEquals(SpotModeli.Gizli(SpotModeli.Neden.BOS_YIGIN), d.m)
        d.uyandir(zorla = true)
        assertEquals(SpotModeli.Gizli(SpotModeli.Neden.BOS_YIGIN), d.m)
        assertTrue(yazmalar().isEmpty())
    }

    @Test
    fun tekIslikYigindaGecmekIsigiDinlendirir() {
        ekle("zil", "Kapı zilini değiştir")
        val d = depo()
        d.uyandir()
        val m = d.isik
        assertEquals("zil", m.aday.kayitId)
        assertFalse(m.baskasiVar)
        assertTrue(m.sonOneri)
        assertEquals("Şimdi şunu yapsan?", m.soru)
        assertEquals(SpotMetinleri.SIMDI_DEGIL, m.gecmeMetni)
        d.gec()
        assertEquals(SpotModeli.Dinleniyor(SpotMetinleri.BASKA_YOK), d.m)
        assertTrue(yazmalar().isEmpty())
        // Dinlenen ışık kendiliğinden yeniden yanmaz; "Bir tur daha" yakar.
        d.uyandir()
        assertTrue(d.m is SpotModeli.Dinleniyor)
        d.birTurDaha()
        assertEquals("zil", d.isik.aday.kayitId)
    }

    @Test
    fun gecmekBaskasinaDonerHakBitinceDinlenir() {
        for (i in 1..6) ekle("k$i")
        val d = depo()
        d.uyandir()
        val gorulen = mutableListOf(d.isik.aday.kayitId)
        assertEquals(SpotMetinleri.BASKASI, d.isik.gecmeMetni)
        assertEquals(3, d.isik.kalanPas)
        repeat(3) {
            d.gec()
            gorulen += d.isik.aday.kayitId
        }
        // Geçilen iş bu turda yeniden çıkmaz.
        assertEquals(gorulen.distinct(), gorulen)
        assertEquals(4, gorulen.size)
        val son = d.isik
        assertEquals(0, son.kalanPas)
        assertTrue(son.sonOneri)
        assertEquals("Son ışık: bu olsun mu?", son.soru)
        assertEquals(SpotMetinleri.SIMDI_DEGIL, son.gecmeMetni)
        d.gec()
        assertEquals(SpotModeli.Dinleniyor(SpotMetinleri.HAK_BITTI), d.m)
        assertTrue(yazmalar().isEmpty())
    }

    @Test
    fun ikinciVeUcuncuSoruOyunbaz() {
        for (i in 1..5) ekle("k$i")
        val d = depo()
        d.uyandir()
        d.gec()
        assertEquals("Peki, buna ne dersin?", d.isik.soru)
        d.gec()
        assertEquals("Ya bu?", d.isik.soru)
    }

    @Test
    fun kabulIsiYalnizZamaniniDegistirerekBugunAlir() {
        c.kayitlar["usta"] = kayit("usta", "Ustayı ara", AjandaZamani.Belirsiz("haftaya bir ara"), aciklama = "Kombi sesi", olusturma = gunOnce(12))
            .copy(hatirlatmalar = listOf(Hatirlatma.Once(60)))
        ekle("zil")
        val d = depo()
        d.uyandir()
        assertEquals("usta", d.isik.aday.kayitId)
        assertEquals("“haftaya bir ara”", d.isik.aday.alt)
        assertEquals(12, d.isik.aday.bekledigiGun)
        d.bugunAl()

        val a = d.m as SpotModeli.Alindi
        assertEquals("usta", a.aday.kayitId)
        assertEquals(1, a.kalanYigin)
        assertTrue(a.geriAlinabilir)
        assertEquals("“Ustayı ara” bugüne alındı.", a.metin)
        // Tek yazma: düzenleme yolu, formun temeliyle.
        assertEquals(listOf("duzenle:usta:temelli"), yazmalar())
        val (id, temel, govde) = yuz.duzenlemeler.single()
        assertEquals("usta", id)
        assertEquals(AjandaZamani.Belirsiz("haftaya bir ara"), temel!!.govde.zaman)
        assertEquals(AjandaZamani.Gun(GUN.toString(), null, dilim, null), govde.zaman)
        // Zaman dışında her şey temelle aynı: yalnız zaman gider.
        assertEquals(temel.govde.copy(zaman = govde.zaman), govde)
        assertEquals(listOf(Hatirlatma.Once(60)), govde.hatirlatmalar)
        assertEquals(AjandaZamani.Gun(GUN.toString(), null, dilim, null), c.kayitlar.getValue("usta").zaman)
    }

    @Test
    fun sonIsAlininaYiginBomBos() {
        ekle("tek", "Formu imzala")
        val d = depo()
        d.uyandir()
        d.bugunAl()
        val a = d.m as SpotModeli.Alindi
        assertEquals(0, a.kalanYigin)
        assertTrue(a.metin.endsWith("Yığın bomboş; alkışlar senin."))
    }

    @Test
    fun geriAlmaEskiSozuGeriGetirir() {
        ekle("usta", "Ustayı ara", zaman = AjandaZamani.Belirsiz("haftaya bir ara"))
        ekle("zil")
        val d = depo()
        d.uyandir()
        d.bugunAl()
        d.geriAl()
        assertEquals(AjandaZamani.Belirsiz("haftaya bir ara"), c.kayitlar.getValue("usta").zaman)
        val m = d.isik
        assertEquals("usta", m.aday.kayitId)
        assertEquals(SpotMetinleri.GERI_ALINDI, m.not)
        assertEquals(2, yuz.duzenlemeler.size)
        // Geri almanın temeli bugünkü hâl, gövdesi eski söz.
        val (_, temel, govde) = yuz.duzenlemeler[1]
        assertEquals(AjandaZamani.Gun(GUN.toString(), null, dilim, null), temel!!.govde.zaman)
        assertEquals(AjandaZamani.Belirsiz("haftaya bir ara"), govde.zaman)
    }

    @Test
    fun kayitBuAradaDegistiyseGeriAlinmaz() {
        ekle("zil")
        val d = depo()
        d.uyandir()
        d.bugunAl()
        // Eren servisinden başka bir gün geldi.
        val yarin = gun(GUN.plusDays(1).toString())
        c.kayitlar["zil"] = c.kayitlar.getValue("zil").copy(zaman = yarin)
        d.geriAl()
        val a = d.m as SpotModeli.Alindi
        assertFalse(a.geriAlinabilir)
        assertEquals(SpotMetinleri.GERI_ALINAMADI, a.not)
        assertEquals(yarin, c.kayitlar.getValue("zil").zaman)
        assertEquals(1, yuz.duzenlemeler.size)
    }

    @Test
    fun secimdenSonraSilinenKayitYazilmazIsikDonerHakHarcanmaz() {
        ekle("a")
        ekle("b")
        val d = depo()
        d.uyandir()
        assertEquals("a", d.isik.aday.kayitId)
        c.kayitlar["a"] = c.kayitlar.getValue("a").copy(silindi = true)
        d.bugunAl()
        assertTrue(yazmalar().isEmpty())
        val m = d.isik
        assertEquals("b", m.aday.kayitId)
        assertEquals("Önceki iş bu arada silinmiş.", m.not)
        assertEquals(3, m.kalanPas)
    }

    @Test
    fun tekKayitSecimdenSonraSilinirseIsikDinlenir() {
        ekle("a")
        val d = depo()
        d.uyandir()
        c.kayitlar.remove("a")
        d.bugunAl()
        assertTrue(yazmalar().isEmpty())
        assertEquals(SpotModeli.Dinleniyor("Önceki iş bu arada silinmiş. " + SpotMetinleri.BASKA_YOK), d.m)
    }

    @Test
    fun secimdenSonraDegisenKayitYazilmazYeniHaliGosterilir() {
        ekle("a", "Kargoyu gönder")
        ekle("b")
        val d = depo()
        d.uyandir()
        c.kayitlar["a"] = c.kayitlar.getValue("a").copy(baslik = "Kargoyu geri gönder")
        d.bugunAl()
        assertTrue(yazmalar().isEmpty())
        val m = d.isik
        assertEquals("Kargoyu geri gönder", m.aday.baslik)
        assertEquals(SpotMetinleri.DEGISTI, m.not)
        assertFalse(m.isleniyor)
        // Kullanıcı yeni hâli gördükten sonra kabul yazar.
        d.bugunAl()
        assertEquals(listOf("duzenle:a:temelli"), yazmalar())
        assertEquals("Kargoyu geri gönder", yuz.duzenlemeler.single().third.baslik)
    }

    @Test
    fun yalnizRevizyonuIlerleyenKayitAyniSayilir() {
        ekle("a")
        val d = depo()
        d.uyandir()
        c.kayitlar["a"] = c.kayitlar.getValue("a").copy(revizyon = 7)
        d.bugunAl()
        assertTrue(d.m is SpotModeli.Alindi)
        assertEquals(7L, yuz.duzenlemeler.single().second!!.revizyon)
    }

    @Test
    fun degisimBildirimiBitenYaDaTarihAlanIsiIsiktanIndirir() {
        ekle("a")
        ekle("b")
        ekle("c")
        val d = depo()
        d.uyandir()
        c.kayitlar["a"] = c.kayitlar.getValue("a").copy(durum = KayitDurumu.TAMAM)
        d.degisti(degisim("a"))
        assertEquals("b", d.isik.aday.kayitId)
        assertEquals("Önceki iş bu arada bitmiş.", d.isik.not)

        c.kayitlar["b"] = c.kayitlar.getValue("b").copy(zaman = gun(GUN.plusDays(3).toString()))
        d.degisti(degisim("b"))
        assertEquals("c", d.isik.aday.kayitId)
        assertEquals("Önceki işe bu arada bir tarih verilmiş.", d.isik.not)
        assertEquals(3, d.isik.kalanPas)

        // Işıktaki kaydı ilgilendirmeyen bildirim okunmaz.
        c.sifirla()
        d.degisti(degisim("baska"))
        assertTrue(c.cagrilar.isEmpty())
        assertTrue(yazmalar().isEmpty())
    }

    @Test
    fun degisimBildirimiBaslikDegisinceYeniHaliGosterir() {
        ekle("a", "Eski ad")
        val d = depo()
        d.uyandir()
        c.kayitlar["a"] = c.kayitlar.getValue("a").copy(baslik = "Yeni ad")
        d.degisti(degisim("a"))
        assertEquals("Yeni ad", d.isik.aday.baslik)
        d.bugunAl()
        assertTrue(d.m is SpotModeli.Alindi)
    }

    @Test
    fun doluAndaKendiliginenYanmazCagrilincaYanar() {
        ekle("a")
        val bugun = GUN.toString()
        // 14:20'de, 14:30'da başlayan iş: on dakika var.
        c.takvimGunleri[bugun] = listOf(TakvimOgesi(gor(kayit("t", "Toplantı")), null, KayitDurumu.ACIK, bugun, bugun, "14:30", null))
        val d = depo()
        d.uyandir()
        assertEquals(SpotModeli.Gizli(SpotModeli.Neden.DOLU_AN), d.m)
        d.uyandir(zorla = true)
        assertEquals(BosAn.Dolu, d.isik.bosAn)
        assertNull(SpotMetinleri.bosAn(d.isik.bosAn))
    }

    @Test
    fun bosAnMetniSiradakiIseKalaniSoyler() {
        ekle("a")
        val bugun = GUN.toString()
        c.takvimGunleri[bugun] = listOf(TakvimOgesi(gor(kayit("t", "Toplantı")), null, KayitDurumu.ACIK, bugun, bugun, "15:10", null))
        val d = depo()
        d.uyandir()
        assertEquals(BosAn.Var(50), d.isik.bosAn)
        assertEquals("Boş bir anın var: sıradaki işine 50 dakika var.", SpotMetinleri.bosAn(d.isik.bosAn))
    }

    @Test
    fun kapatilanIsikKendiliginenYanmaz() {
        ekle("a")
        val d = depo()
        d.uyandir()
        d.kapat()
        assertEquals(SpotModeli.Gizli(SpotModeli.Neden.KAPATILDI), d.m)
        d.uyandir()
        assertEquals(SpotModeli.Gizli(SpotModeli.Neden.KAPATILDI), d.m)
        d.uyandir(zorla = true)
        assertEquals("a", d.isik.aday.kayitId)
    }

    @Test
    fun yazilirkenIkinciDokunusYokSayilirGecGelenSonucUygulanmaz() {
        ekle("a")
        ekle("b")
        val bekleyen = ArrayDeque<Runnable>()
        val d = depo(calistirici = { bekleyen.addLast(it) })
        d.uyandir()
        bekleyen.removeFirst().run()
        d.bugunAl()
        assertTrue(d.isik.isleniyor)
        d.bugunAl()
        d.gec()
        assertEquals(1, bekleyen.size)
        // Kullanıcı yazma sürerken kapattı: yazma yine de oldu; sonucu görünür ve geri alınabilir (yutulmaz).
        d.kapat()
        bekleyen.removeFirst().run()
        assertEquals(listOf("duzenle:a:temelli"), yazmalar())
        assertEquals(AjandaZamani.Gun(GUN.toString(), null, dilim, null), c.kayitlar.getValue("a").zaman)
        val a = d.m as SpotModeli.Alindi
        assertEquals("a", a.aday.kayitId)
        assertTrue(a.geriAlinabilir)
        d.geriAl()
        bekleyen.removeFirst().run()
        assertNull(c.kayitlar.getValue("a").zaman)
        // Sonucu gördükten sonra kapatmak kapatır.
        d.kapat()
        assertEquals(SpotModeli.Gizli(SpotModeli.Neden.KAPATILDI), d.m)
    }

    @Test
    fun gecerkenKapatilirsaGecGelenSonucUygulanmaz() {
        ekle("a")
        ekle("b")
        val bekleyen = ArrayDeque<Runnable>()
        val d = depo(calistirici = { bekleyen.addLast(it) })
        d.uyandir()
        bekleyen.removeFirst().run()
        d.gec()
        assertTrue(d.isik.isleniyor)
        // Geçme yazmaz: kapatma hemen olur, geç gelen sonuç ekranı değiştirmez.
        d.kapat()
        assertEquals(SpotModeli.Gizli(SpotModeli.Neden.KAPATILDI), d.m)
        bekleyen.removeFirst().run()
        assertEquals(SpotModeli.Gizli(SpotModeli.Neden.KAPATILDI), d.m)
        assertTrue(yazmalar().isEmpty())
    }

    @Test
    fun geriAlirkenKapatilirsaSonucuGorunur() {
        ekle("a")
        val bekleyen = ArrayDeque<Runnable>()
        val d = depo(calistirici = { bekleyen.addLast(it) })
        d.uyandir()
        bekleyen.removeFirst().run()
        d.bugunAl()
        bekleyen.removeFirst().run()
        d.geriAl()
        d.kapat()
        bekleyen.removeFirst().run()
        assertNull(c.kayitlar.getValue("a").zaman)
        // Geri alma yazıldı: "geri alındı" görünür (iş yeniden ışıkta).
        assertEquals(SpotMetinleri.GERI_ALINDI, d.isik.not)
    }

    @Test
    fun kabulYazilmadanKapatilirsaIsikKapanir() {
        ekle("a")
        ekle("b")
        val bekleyen = ArrayDeque<Runnable>()
        val d = depo(calistirici = { bekleyen.addLast(it) })
        d.uyandir()
        bekleyen.removeFirst().run()
        d.bugunAl()
        d.kapat()
        // Bu arada kayıt silindi: yazılmadı, kapatma uygulanır (ışık başka işe dönmez).
        c.kayitlar.remove("a")
        bekleyen.removeFirst().run()
        assertTrue(yazmalar().isEmpty())
        assertEquals(SpotModeli.Gizli(SpotModeli.Neden.KAPATILDI), d.m)
        assertTrue(bekleyen.isEmpty())
    }

    @Test
    fun gunDegisinceDunkuDurumKalmaz() {
        ekle("a")
        ekle("b")
        var an = SIMDI
        val d = SpotDeposu({ yuz }, Hemen, { it() }, { an }, IlkSecici, { dilim })
        d.uyandir()
        d.bugunAl()
        assertTrue(d.m is SpotModeli.Alindi)
        // Ertesi gün dünkü kabul "bugüne alındı" diye sunulmaz, geri alınamaz; ışık bugün yeniden yanar.
        an = SIMDI.plusDays(1)
        d.uyandir()
        assertEquals("b", d.isik.aday.kayitId)
        assertEquals(0, d.isik.tur)

        // Dinlenen ışık ertesi gün dinlenmez.
        d.gec()
        assertTrue(d.m is SpotModeli.Dinleniyor)
        an = SIMDI.plusDays(2)
        d.uyandir()
        assertEquals("b", d.isik.aday.kayitId)

        // Kapatılan ışık ertesi gün yine kendiliğinden yanabilir.
        d.kapat()
        an = SIMDI.plusDays(3)
        d.uyandir()
        assertEquals("b", d.isik.aday.kayitId)
        assertEquals(listOf("duzenle:a:temelli"), yazmalar())
    }

    @Test
    fun kabulleBaslayanOturumEldeKalirKapatincaBiter() {
        ekle("a")
        ekle("b")
        ekle("c")
        val d = depo()
        d.uyandir()
        // Kendiliğinden öneri ve geçme kullanıcının elinde sayılmaz.
        assertFalse(d.m.sabit)
        d.gec()
        assertEquals("b", d.isik.aday.kayitId)
        assertFalse(d.m.sabit)

        d.bugunAl()
        assertTrue(d.m is SpotModeli.Alindi && d.m.sabit)
        // Geri almanın onayı (iş yeniden ışıkta) elde kalır.
        d.geriAl()
        assertEquals("b", d.isik.aday.kayitId)
        assertEquals(SpotMetinleri.GERI_ALINDI, d.isik.not)
        assertTrue(d.isik.sabit)
        // Oradan sürdürülen tur da: başkası, dinlenme, bir tur daha.
        d.gec()
        assertEquals("c", d.isik.aday.kayitId)
        assertTrue(d.isik.sabit)
        d.gec()
        assertEquals(SpotModeli.Dinleniyor(SpotMetinleri.BASKA_YOK, sabit = true), d.m)
        d.birTurDaha()
        assertEquals("a", d.isik.aday.kayitId)
        assertTrue(d.isik.sabit)

        // Kapatınca biter: yeniden çağrılan ışık yeni oturumdur.
        d.kapat()
        assertFalse(d.m.sabit)
        d.uyandir(zorla = true)
        assertEquals("a", d.isik.aday.kayitId)
        assertFalse(d.isik.sabit)
    }

    @Test
    fun eldeKalanKartGunDegisinceBiter() {
        ekle("a")
        ekle("b")
        var an = SIMDI
        val d = SpotDeposu({ yuz }, Hemen, { it() }, { an }, IlkSecici, { dilim })
        d.uyandir()
        d.bugunAl()
        d.geriAl()
        assertTrue(d.isik.sabit)
        an = SIMDI.plusDays(1)
        d.gunuDenetle()
        assertEquals(SpotModeli.Gizli(SpotModeli.Neden.UYANMADI), d.m)
        d.uyandir()
        assertFalse(d.isik.sabit)
    }

    @Test
    fun geriAlmadanSonrakiOkumaHataAtsaDaGeriAlmaYazilmisSayilir() {
        ekle("a")
        ekle("b")
        // Geri almanın yazması geçer, ardından gelen her okuma hata atar.
        var okumaBozuk = false
        val kirilgan = object : CekirdekYuzu by yuz {
            override fun kayit(kayitId: String) =
                if (okumaBozuk) throw dev.eren.ajanda.cekirdek.CekirdekHatasi.KayitYok(kayitId) else yuz.kayit(kayitId)

            override fun liste(sekme: Sekme, kapalilarDahil: Boolean) =
                if (okumaBozuk) throw dev.eren.ajanda.cekirdek.CekirdekHatasi.KayitYok("liste") else yuz.liste(sekme, kapalilarDahil)

            override fun duzenle(kayitId: String, temel: DuzenlemeTemeli?, govde: KayitGovdesi) {
                yuz.duzenle(kayitId, temel, govde)
                if (yuz.duzenlemeler.size == 2) okumaBozuk = true
            }
        }
        val bekleyen = ArrayDeque<Runnable>()
        val d = SpotDeposu({ kirilgan }, { bekleyen.addLast(it) }, { it() }, { SIMDI }, IlkSecici, { dilim })
        d.uyandir()
        bekleyen.removeFirst().run()
        d.bugunAl()
        bekleyen.removeFirst().run()
        assertTrue(d.m is SpotModeli.Alindi)

        // Yazma sürerken kapatılsa da: yazıldı, onayı görünür (kapanıp yutulmaz, "alındı" diye de kalmaz).
        d.geriAl()
        d.kapat()
        bekleyen.removeFirst().run()
        assertEquals(2, yuz.duzenlemeler.size)
        assertNull(c.kayitlar.getValue("a").zaman)
        assertEquals(SpotModeli.Dinleniyor(SpotMetinleri.GERI_ALINDI, sabit = true), d.m)
        // Onayı gördükten sonra kapatmak kapatır.
        d.kapat()
        assertEquals(SpotModeli.Gizli(SpotModeli.Neden.KAPATILDI), d.m)
    }

    @Test
    fun yazmaHatasiNotOlurIsikYerindeKalir() {
        ekle("a")
        val bozuk = object : CekirdekYuzu by yuz {
            override fun duzenle(kayitId: String, temel: DuzenlemeTemeli?, govde: KayitGovdesi): Unit =
                throw dev.eren.ajanda.cekirdek.CekirdekHatasi.KayitYok(kayitId)
        }
        val d = SpotDeposu({ bozuk }, Hemen, { it() }, { SIMDI }, IlkSecici, { dilim })
        d.uyandir()
        d.bugunAl()
        val m = d.isik
        assertEquals("a", m.aday.kayitId)
        assertTrue(m.notHata)
        assertFalse(m.isleniyor)
        assertTrue(m.not!!.isNotBlank())
    }

    @Test
    fun agirlikliSeciciTohumlaTekrarlanirEskiyiKayirir() {
        val bugun = GUN
        val z = java.time.ZoneId.of(dilim)
        val eski = SpotAdayi.kayittan(kayit("eski", "Eski", olusturma = gunOnce(100)), bugun, z)
        val yeni = SpotAdayi.kayittan(kayit("yeni", "Yeni", olusturma = gunOnce(0)), bugun, z)
        assertEquals(100, eski.bekledigiGun)
        assertEquals(0, yeni.bekledigiGun)
        val liste = listOf(yeni, eski)
        fun dizi(tohum: Int) = AgirlikliSecici(Random(tohum)).let { s -> List(20) { s.sec(liste).kayitId } }
        assertEquals(dizi(7), dizi(7))
        val s = AgirlikliSecici(Random(42))
        val sayim = List(4000) { s.sec(liste).kayitId }.groupingBy { it }.eachCount()
        // Ağırlık 11'e 1: eski iş çok daha sık, yeni iş yine de çıkar.
        assertTrue(sayim.getValue("eski") > 6 * sayim.getValue("yeni"))
        assertTrue(sayim.getValue("yeni") > 100)
    }
}

/** Boş an hesabı ve metinler (saf). */
class SpotSafTest {
    private val gun = "2026-03-12"
    private val bugun = java.time.LocalDate.parse(gun)
    private fun t(s: String) = java.time.LocalTime.parse(s)
    private fun oge(saat: String?, bitis: String? = null, durum: KayitDurumu = KayitDurumu.ACIK, ilk: String = gun, son: String = ilk) =
        TakvimOgesi(gor(kayit("o$saat", "Öğe")), null, durum, ilk, son, saat, bitis)

    @Test
    fun bosAn() {
        assertEquals(BosAn.Var(null), BosAnHesabi.hesapla(emptyList(), bugun, t("10:00")))
        // Süren iş.
        assertEquals(BosAn.Dolu, BosAnHesabi.hesapla(listOf(oge("09:30", "10:30")), bugun, t("10:00")))
        // Geçmiş, süresiz iş boşluğu kapatmaz; saatsiz ve kapalı öğe sayılmaz.
        assertEquals(BosAn.Var(null), BosAnHesabi.hesapla(listOf(oge("09:00"), oge(null), oge("11:00", durum = KayitDurumu.TAMAM)), bugun, t("10:00")))
        // En yakın sıradaki.
        assertEquals(BosAn.Var(90), BosAnHesabi.hesapla(listOf(oge("13:00"), oge("11:30")), bugun, t("10:00")))
        // Eşiğin altı.
        assertEquals(BosAn.Dolu, BosAnHesabi.hesapla(listOf(oge("10:15")), bugun, t("10:00")))
        // Dün başlayan çok günlü öğe bugünü kapatmaz.
        assertEquals(BosAn.Var(null), BosAnHesabi.hesapla(listOf(oge("20:00", "12:00", ilk = "2026-03-11", son = gun)), bugun, t("10:00")))
        // Bugün başlayıp yarın biten saatli öğe başladıysa sürer.
        assertEquals(BosAn.Dolu, BosAnHesabi.hesapla(listOf(oge("09:00", "08:00", son = "2026-03-13")), bugun, t("23:00")))
    }

    @Test
    fun metinler() {
        assertEquals("Bugün eklendi", SpotMetinleri.bekleme(0))
        assertEquals("Dünden beri sırada", SpotMetinleri.bekleme(1))
        assertEquals("12 gündür sırasını bekliyor", SpotMetinleri.bekleme(12))
        assertEquals("3 haftadır sırasını bekliyor", SpotMetinleri.bekleme(21))
        assertEquals("4 aydır sırasını bekliyor", SpotMetinleri.bekleme(125))
        assertEquals("50 dakika", SpotMetinleri.sure(50))
        assertEquals("2 saat", SpotMetinleri.sure(121))
        assertEquals("1 saat 20 dakika", SpotMetinleri.sure(79))
        assertEquals("Bugün başka saatli işin yok.", SpotMetinleri.bosAn(BosAn.Var(null)))
        assertEquals("2 geçme hakkı kaldı", SpotMetinleri.hak(2))
        assertEquals("geçme hakkı kalmadı", SpotMetinleri.hak(0))
    }

    @Test
    fun uygunlukKurali() {
        assertTrue(SpotKurali.uygunMu(kayit("a")))
        assertTrue(SpotKurali.uygunMu(kayit("a", zaman = AjandaZamani.Belirsiz("bir ara"))))
        assertFalse(SpotKurali.uygunMu(kayit("a", tur = KayitTuru.NOT)))
        assertFalse(SpotKurali.uygunMu(kayit("a", taslak = true)))
        assertFalse(SpotKurali.uygunMu(kayit("a", zaman = gun("2026-03-14"))))
        assertFalse(SpotKurali.uygunMu(kayit("a", durum = KayitDurumu.IPTAL)))
        assertFalse(SpotKurali.uygunMu(kayit("a", silindi = true)))
        val g = SpotKurali.govde(kayit("a"))
        assertEquals(SpotKurali.Durum.GITTI, SpotKurali.durum(null, g))
        assertEquals(SpotKurali.Durum.UYGUN, SpotKurali.durum(kayit("a"), g))
        assertEquals(SpotKurali.Durum.DEGISTI, SpotKurali.durum(kayit("a", baslik = "Başka"), g))
        assertEquals(SpotKurali.Durum.UYGUN_DEGIL, SpotKurali.durum(kayit("a", taslak = true), g))
    }
}
