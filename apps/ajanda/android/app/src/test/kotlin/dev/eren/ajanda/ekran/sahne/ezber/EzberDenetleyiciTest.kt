package dev.eren.ajanda.ekran.sahne.ezber

import dev.eren.ajanda.ekran.sahne.ezber.EzberSayfaOrnekleri.KANAL
import dev.eren.ajanda.ekran.sahne.ezber.EzberSayfaOrnekleri.KONUSMA
import dev.eren.ajanda.ekran.sahne.ezber.EzberSayfaOrnekleri.SPOR
import dev.eren.ajanda.ekran.sahne.ezber.EzberSayfaOrnekleri.YATMA
import dev.eren.ajanda.ezber.EzberDurumu
import dev.eren.ajanda.ezber.EzberKurgusu
import dev.eren.ajanda.ezber.EzberMotoru
import dev.eren.ajanda.ezber.EzberSesi
import dev.eren.ajanda.ezber.Isaret
import dev.eren.ajanda.ezber.Madde
import dev.eren.ajanda.ezber.MaddeGrubu
import dev.eren.ajanda.ezber.MaddeTuru
import dev.eren.ajanda.ezber.PZT
import dev.eren.ajanda.gozlem.BellekGozlemDeposu
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ezber sayfasının denetleyicisi, gerçek motorla (sahte depo, sentetik 60 gün): her kullanıcı eylemi, geri alması ve
 * geri dönüşsüz eylemlerin onayı. Okuma ve hesap eşzamanlı (`Dispatchers.Unconfined`): her çağrı dönünce sonuç
 * [EzberDenetleyici.hal]'dedir.
 */
class EzberDenetleyiciTest {
    private fun kur(k: EzberKurgusu = EzberSayfaOrnekleri.kurgu()): Triple<EzberKurgusu, EzberKapisi, EzberDenetleyici> {
        val kapi = EzberSayfaOrnekleri.kapi(k)
        val d = EzberDenetleyici(kapi, CoroutineScope(Dispatchers.Unconfined))
        d.ac()
        return Triple(k, kapi, d)
    }

    private val EzberDenetleyici.durum: EzberDurumu get() = (hal as EzberSayfaHali.Hazir).durum
    private fun EzberDenetleyici.madde(a: String): Madde? = durum.let { (it.maddeler + it.eskiler).firstOrNull { m -> m.anahtar == a } }

    @Test
    fun acilinceEldekiniOkurBayatsaHesaplarVeBakisiYazar() {
        val k = EzberSayfaOrnekleri.kurgu()
        val once = k.motor.durum().hesapMs
        // Son hesap aynı günün 21:00'i; altı saat sonrası bayat.
        k.simdi = k.simdi.plusHours(7)
        val (_, kapi, d) = kur(k)
        val h = d.hal as EzberSayfaHali.Hazir
        assertFalse(h.hesaplaniyor)
        assertFalse(h.hesapHatasi)
        assertTrue("bayat hesap yenilenir", h.durum.hesapMs!! > once!!)
        assertNotNull(d.madde(SPOR))
        assertEquals(k.simdi.toLocalDate(), kapi.sonBakis())
        assertEquals(0, kapi.kartOzeti!!.yeni)
    }

    @Test
    fun hicHesaplanmadiysaHesaplar() {
        val k = EzberKurgusu(EzberSayfaOrnekleri.senaryo())
        k.gun(PZT.plusDays(59))
        assertNull(k.motor.durum().hesapMs)
        val (_, _, d) = kur(k)
        assertNotNull(d.durum.hesapMs)
        assertNotNull(d.madde(KANAL))
    }

    @Test
    fun dogruIkinciDokunustaKalkar() {
        val (_, _, d) = kur()
        d.dogru(d.madde(KANAL)!!)
        assertEquals(Isaret.DOGRU, d.madde(KANAL)!!.isaret)
        d.dogru(d.madde(KANAL)!!)
        assertEquals(Isaret.YOK, d.madde(KANAL)!!.isaret)
        assertNull("Doğru tost istemez", d.tost.gorunen)
    }

    @Test
    fun yanlisGizlerTostunGeriAliGetirir() {
        val (_, _, d) = kur()
        d.yanlis(d.madde(YATMA)!!)
        assertNull(d.madde(YATMA))
        val t = d.tost.gorunen!!
        assertEquals(EzberSesi.YANLIS_TOSTU, t.mesaj)
        assertEquals(EzberMetni.GERI_AL, t.eylem)
        d.tost.eylem(t.no)
        assertEquals(Isaret.YOK, d.madde(YATMA)!!.isaret)
    }

    @Test
    fun unutOnaysizSilmezOnaylaninceSilerVeMotorunCumlesiniSoyler() {
        val (k, _, d) = kur()
        val m = d.madde(SPOR)!!
        d.unutIste(m)
        val p = d.pencere as EzberPenceresi.UnutOnayi
        assertEquals(k.motor.unutOnizle(SPOR).metin, p.ozet.metin)
        // Vazgeç: hiçbir şey silinmez.
        d.pencereyiKapat()
        assertNull(d.pencere)
        assertNotNull(d.madde(SPOR))
        // Onay: madde gider, pencere kapanır, tost motorun sonucunu söyler (geri al yok: geri dönüşsüz).
        d.unutIste(m)
        d.unutOnayla()
        assertNull(d.pencere)
        assertFalse(d.mesgul)
        assertNull(d.madde(SPOR))
        assertEquals(EzberSesi.unutuldu(0), d.tost.gorunen!!.mesaj)
        assertNull(d.tost.gorunen!!.eylem)
        // Yeniden hesapta da dönmez.
        d.yenidenDene()
        assertNull(d.madde(SPOR))
    }

    @Test
    fun bolumGizlemeGeriAlinirVeGeriGetirilir() {
        val (k, _, d) = kur()
        d.grubuGizle(MaddeGrubu.RITIM)
        assertTrue(d.durum.grup(MaddeGrubu.RITIM).isEmpty())
        assertTrue(MaddeTuru.RITIM_YATMA in d.durum.gizliTurler)
        val t = d.tost.gorunen!!
        assertEquals(EzberMetni.grupGizlendi(MaddeGrubu.RITIM), t.mesaj)
        d.tost.eylem(t.no)
        assertTrue(d.durum.gizliTurler.isEmpty())
        assertNotNull(d.madde(YATMA))

        // Gizliyken hesap olduysa tür üretilmedi: "Geri getir" yeniden hesaplatır.
        d.grubuGizle(MaddeGrubu.RITIM)
        k.motor.hesapla()
        assertTrue(k.motor.durum().grup(MaddeGrubu.RITIM).isEmpty())
        d.gizlileriGeriGetir()
        assertTrue(d.durum.gizliTurler.isEmpty())
        assertNotNull(d.madde(YATMA))
        assertFalse((d.hal as EzberSayfaHali.Hazir).hesaplaniyor)
    }

    @Test
    fun ezberiSilOnayliIsaretleriVeBakisiSilerSonrakiHesaptaYenidenCikar() {
        val (_, kapi, d) = kur()
        d.dogru(d.madde(KANAL)!!)
        d.silIste()
        assertEquals(EzberPenceresi.SilOnayi, d.pencere)
        d.pencereyiKapat()
        assertNotNull(d.madde(KANAL))
        assertNotNull(kapi.sonBakis())

        d.silIste()
        d.silOnayla()
        assertNull(d.pencere)
        assertTrue(d.silindi)
        assertNull(d.durum.hesapMs)
        assertTrue(d.durum.maddeler.isEmpty())
        assertNull(kapi.sonBakis())
        assertEquals(EzberMetni.EZBER_SILINDI, d.tost.gorunen!!.mesaj)

        // Sayfa yeniden açılınca hesaplanır: maddeler işaretsiz döner, silindi notu kalkar.
        d.ac()
        assertFalse(d.silindi)
        assertEquals(Isaret.YOK, d.madde(KANAL)!!.isaret)
    }

    @Test
    fun duzeltAdiDegistirirGeriAlinirVeEskiAdinaDoner() {
        val (_, _, d) = kur(EzberSayfaOrnekleri.kurgu(sonGun = 20, konusma = true))
        val m = d.madde(KONUSMA)!!
        d.duzeltAc(m)
        assertEquals(EzberPenceresi.Duzelt(m), d.pencere)
        d.duzelt(m, "Takma ad")
        assertNull(d.pencere)
        val duz = d.madde(KONUSMA)!!
        assertEquals(Isaret.DUZELTILDI, duz.isaret)
        assertEquals("Takma ad", duz.nesneAdi)
        assertTrue(duz.cumle, duz.cumle.contains("“Takma ad”"))
        val t = d.tost.gorunen!!
        assertEquals(EzberMetni.AD_DEGISTI, t.mesaj)
        d.tost.eylem(t.no)
        assertEquals(Isaret.YOK, d.madde(KONUSMA)!!.isaret)
        assertEquals("Konuşma 1", d.madde(KONUSMA)!!.nesneAdi)

        // İkinci düzeltmenin geri alması kullanıcının önceki adına döner; "Eski adına dön" motorunkine.
        d.duzelt(d.madde(KONUSMA)!!, "Bir")
        d.duzelt(d.madde(KONUSMA)!!, "İki")
        d.tost.eylem(d.tost.gorunen!!.no)
        assertEquals("Bir", d.madde(KONUSMA)!!.nesneAdi)
        d.duzelt(d.madde(KONUSMA)!!, null)
        assertEquals("Konuşma 1", d.madde(KONUSMA)!!.nesneAdi)
    }

    @Test
    fun adTasimayanMaddedeDuzeltPenceresiAcilmaz() {
        val (_, _, d) = kur()
        d.duzeltAc(d.madde(KANAL)!!)
        assertNull(d.pencere)
    }

    @Test
    fun depoOkunamazsaHataYenidenDeneOkur() {
        var bozuk = true
        val depo = object : dev.eren.ajanda.gozlem.GozlemDeposu by BellekGozlemDeposu() {
            override fun tablo(ad: String): Map<String, String> = if (bozuk) error("okunamadı") else emptyMap()
        }
        val k = EzberKurgusu(EzberSayfaOrnekleri.senaryo(20), depo = depo)
        val kapi = EzberSayfaOrnekleri.kapi(k)
        val d = EzberDenetleyici(kapi, CoroutineScope(Dispatchers.Unconfined))
        d.ac()
        assertEquals(EzberSayfaHali.Hata, d.hal)
        bozuk = false
        d.yenidenDene()
        assertTrue(d.hal is EzberSayfaHali.Hazir)
    }

    @Test
    fun kartYeniMaddeleriSonBakistanSonraSayar() {
        val k = EzberSayfaOrnekleri.kurgu(sonGun = 20)
        val kapi = EzberSayfaOrnekleri.kapi(k)
        kapi.oku()
        val ilk = kapi.kartOzeti!!
        assertNull(ilk.sonBakis)
        assertEquals("hiç bakılmadıysa bütün taze maddeler yeni", k.motor.durum().maddeler.count { it.hal == dev.eren.ajanda.ezber.MaddeHali.TAZE }, ilk.yeni)
        kapi.bakildi()
        kapi.oku()
        assertEquals(0, kapi.kartOzeti!!.yeni)
        // Spor dördüncü Perşembeden (gün 24) sonra doğar.
        for (i in 21..26) {
            k.gun(PZT.plusDays(i.toLong()))
            k.motor.gunlukHesap()
        }
        kapi.oku()
        assertEquals(1, kapi.kartOzeti!!.yeni)
        assertEquals("1 yeni madde", EzberMetni.kartSatiri(kapi.kartOzeti!!, k.bugun))
    }

    /** Sayfanın kendi sözleri: yasak söz yok (EZBER.md §2.2), "PC" yok (D6). */
    @Test
    fun sayfaninSozleriYasakSozTasimaz() {
        val bugun = PZT.plusDays(40)
        val dinamik = MaddeGrubu.entries.flatMap { listOf(EzberMetni.gizle(it), EzberMetni.grupGizlendi(it)) } +
            listOf(1, 2, 12).flatMap { listOf(EzberMetni.tumu(it), EzberMetni.eskiler(it), EzberMetni.gizliBolumler(it), EzberMetni.ogreniyor(it)) } +
            listOf(
                EzberKartOzeti(3, 5, null, null, true), EzberKartOzeti(0, 5, bugun, null, true), EzberKartOzeti(0, 5, bugun.minusDays(1), null, true),
                EzberKartOzeti(0, 0, null, 6, true), EzberKartOzeti(0, 0, null, null, false), EzberKartOzeti(0, 2, null, null, true),
            ).map { EzberMetni.kartSatiri(it, bugun) } +
            listOf(EzberMetni.sonHesap(bugun.atTime(8, 12).atZone(dev.eren.ajanda.ezber.DILIM), bugun.atTime(21, 0).atZone(dev.eren.ajanda.ezber.DILIM)))
        for (s in EzberMetni.SABITLER + dinamik) {
            assertNull("yasak söz: $s", EzberSesi.yasakliSozVar(s))
            assertFalse("PC: $s", Regex("(?<![\\p{L}\\p{N}_])PC(?![\\p{L}\\p{N}_])").containsMatchIn(s))
        }
        assertEquals("Son hesap: bugün 08:12", dinamik.last())
        assertTrue(EzberMetni.kartSatiri(EzberKartOzeti(0, 5, bugun.minusDays(1), null, true), bugun) == "Son bakış dün")
        assertEquals(EzberMotoru.YANLIS_GUN, 90L)
    }
}
