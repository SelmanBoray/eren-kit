package dev.eren.ajanda.ekran.sahne.kulis.afis

import androidx.compose.ui.geometry.Rect
import dev.eren.ajanda.gozlem.Hafta
import dev.eren.ajanda.gozlem.HaftaAdi
import dev.eren.ajanda.gozlem.HaftaGorunumu
import dev.eren.ajanda.gozlem.Rekor
import dev.eren.ajanda.gozlem.RekorTuru
import dev.eren.ajanda.gozlem.Seri
import dev.eren.ajanda.gozlem.SeriTuru
import dev.eren.ajanda.gozlem.UygulamaSuresi
import dev.eren.ajanda.gozlem.UygulamaTuru
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Afişin saf hesapları (KULIS.md §5.10, §8.7). */
class AfisHesapTest {
    private val pzt = LocalDate.of(2026, 11, 23)

    @Test
    fun rollerBirlesirSayilirVeUceIner() {
        val r = AfisHesap.roller(
            listOf("Market alışverişi", "market  alışverişi ", "Spor salonu", "Kargo teslimi", "Market alışverişi", "Spor salonu", "Çamaşır", "Ders tekrarı", "  "),
        )
        assertEquals(listOf("Market alışverişi", "Spor salonu", "Çamaşır"), r.map { it.ad })
        assertEquals("3 kez", r[0].deger)
        assertEquals("Market alışverişi, 3 kez", r[0].okunus)
        assertNull(r[2].deger)
    }

    @Test
    fun rollerTurkceAlfabeyleSiralanir() {
        // Eşit sayıda: Ç, C'den sonra, D'den önce gelir.
        val r = AfisHesap.roller(listOf("Ders", "Çay", "Cam"))
        assertEquals(listOf("Cam", "Çay", "Ders"), r.map { it.ad })
    }

    @Test
    fun kadroToplanirAnaEkranSayilmaz() {
        fun u(p: String, ad: String, dk: Int, t: UygulamaTuru = UygulamaTuru.SOSYAL) = UygulamaSuresi(p, ad, t, dk)
        val k = AfisHesap.kadro(
            listOf(
                u("a", "Instagram", 120), u("b", "YouTube", 90, UygulamaTuru.VIDEO), u("a", "Instagram", 260),
                u("l", "Ana ekran", 900, UygulamaTuru.ANA_EKRAN), u("c", "Kitap", 50, UygulamaTuru.OKUMA),
                u("d", "Harita", 40, UygulamaTuru.HARITA), u("e", "Not", 10, UygulamaTuru.URETKENLIK),
            ),
        )
        assertEquals(listOf("Instagram", "YouTube", "Kitap", "Harita"), k.map { it.ad })
        assertEquals("6 sa 20 dk", k[0].deger)
        assertEquals("Instagram, 6 saat 20 dakika", k[0].okunus)
    }

    private fun hafta(gunler: List<dev.eren.ajanda.gozlem.GunOzeti> = emptyList(), hareketli: LocalDate? = null, verimli: LocalDate? = null) =
        HaftaGorunumu(pzt, pzt.plusDays(6), gunler, Hafta.sayilar(gunler), null, HaftaAdi("x", "X", "y"), verimli, hareketli)

    @Test
    fun olgulardaRekorOnceSeriSonraEnFazlaIki() {
        val rekor = Rekor(RekorTuru.EN_COK_ADIM, 14_210, pzt.plusDays(3), "", 40, true)
        val seri = Seri(SeriTuru.IS, 14, 14, true, pzt.plusDays(6))
        val kisa = Seri(SeriTuru.ADIM, 2, 5, false, null)
        val o = AfisHesap.olgular(listOf(rekor), listOf(kisa, seri), hafta())
        assertEquals(2, o.size)
        assertEquals("En çok adım", o[0].ad)
        assertEquals("perşembe, 14.210", o[0].deger)
        assertTrue(o[0].rekor)
        assertTrue(o[0].okunus.startsWith("Rekor."))
        assertEquals("Bitirme serisi: 14 gün", "${o[1].ad}${o[1].ayrac}${o[1].deger}")
        assertFalse(o[1].rekor)
    }

    @Test
    fun enCokAdimYalnizGuvenilirSayiyla() {
        val sali = pzt.plusDays(1)
        fun gunler(belirsiz: Int) = listOf(dev.eren.ajanda.gozlem.ozet(sali, adim = 20_000).copy(adimBelirsiz = belirsiz))
        val kesin = AfisHesap.olgular(emptyList(), emptyList(), hafta(gunler(0), hareketli = sali))
        assertEquals("salı, 20.000", kesin.single().deger)
        // 20.000 adımın 15.000'i komşu günlerin olabilir: afişe yazılmaz.
        assertTrue(AfisHesap.olgular(emptyList(), emptyList(), hafta(gunler(15_000), hareketli = sali)).isEmpty())
    }

    @Test
    fun rekorDegerleriBirimiyle() {
        assertEquals("14.210", AfisHesap.rekorDegeri(RekorTuru.EN_COK_ADIM, 14_210))
        assertEquals("9 iş", AfisHesap.rekorDegeri(RekorTuru.EN_COK_BITEN, 9))
        assertEquals("2 sa 40 dk", AfisHesap.rekorDegeri(RekorTuru.EN_UZUN_ODAK, 160))
        assertEquals("09:40", AfisHesap.rekorDegeri(RekorTuru.EN_GEC_ILK_EL_ALMA, 9 * 60 + 40))
    }

    @Test
    fun tarihAraligiVeOkunusu() {
        assertEquals("23–29 Kasım", AfisHesap.tarihAraligi(pzt, pzt.plusDays(6)))
        assertEquals("23 ile 29 Kasım arası", AfisHesap.tarihOkunusu(pzt, pzt.plusDays(6)))
        val p = LocalDate.of(2026, 11, 30)
        assertEquals("30 Kasım – 6 Aralık", AfisHesap.tarihAraligi(p, p.plusDays(6)))
        assertEquals("30 Kasım ile 6 Aralık arası", AfisHesap.tarihOkunusu(p, p.plusDays(6)))
    }

    @Test
    fun kenarNotu() {
        assertEquals("7 gün, 31 iş", AfisHesap.kenarNotu(7, 31))
        assertEquals("3 gün", AfisHesap.kenarNotu(3, 0))
    }

    @Test
    fun ornekHaftaninIcerigi() {
        val i = AfisHesap.icerik(AfisOrnekleri.sayfalar())!!
        println("afis: $i")
        assertEquals("Ertelenenlerin Dönüşü", i.ad)
        assertEquals("Bekleyenler sonunda sahneye çıktı.", i.altSatir)
        assertEquals("9–15 Mart", i.tarih)
        assertTrue(i.rekorHaftasi)
        assertTrue(i.roller.size in 1..3)
        assertTrue(i.kadro.size in 1..4)
        assertTrue(i.olgular.first().rekor)
        assertTrue(i.olgular.size <= 2)
    }

    /** Ad ve alt satır motorun hafta adıdır; afiş ikisini de olduğu gibi gösterir, kendi metnini eklemez. */
    @Test
    fun motorunAdiVeAltSatiriOlduguGibi() {
        val s = AfisOrnekleri.motordan()
        val i = AfisHesap.icerik(s)!!
        assertEquals("Mart'ın 2. Haftası", i.ad)
        assertEquals(s.hafta.ad.ad, i.ad)
        assertEquals(s.hafta.ad.neden, i.altSatir)
        assertEquals("Haftanın afişi. Bu haftanın oyunu: Mart'ın 2. Haftası. 9 ile 15 Mart arası.", AfisHesap.kartOkunusu(i))
        // §10.8'in adları da motorun verdiği alt satırla: tek kaynak.
        for (ad in listOf(AfisOrnekleri.ERTELENENLER, AfisOrnekleri.ILK_PERDE, HaftaAdi("dakik", "Dakik Kumpanya", "Perde her gün vaktinde açıldı."))) {
            val a = AfisHesap.icerik(AfisOrnekleri.sayfalar(ad = ad))!!
            assertEquals(ad.ad, a.ad)
            assertEquals(ad.neden, a.altSatir)
        }
        assertEquals("İlk Perde" to "Kulis seni tanımaya başladı.", AfisOrnekleri.ILK_PERDE.let { it.ad to it.neden })
        // Motor alt satır vermezse afişte alt satır yok (boşluk bırakılmaz).
        assertNull(AfisHesap.icerik(AfisOrnekleri.sayfalar(ad = HaftaAdi("x", "Adsız Hafta", "  ")))!!.altSatir)
    }

    @Test
    fun azVeriVeAfissiz() {
        val i = AfisHesap.icerik(AfisOrnekleri.azVeri())!!
        assertEquals(listOf("Kargo teslimi"), i.roller.map { it.ad })
        assertEquals(1, i.kadro.size)
        assertTrue(i.olgular.isEmpty())
        assertFalse(i.rekorHaftasi)
        assertEquals("1 gün, 1 iş", i.kenarNotu)
        assertNull(AfisHesap.icerik(AfisOrnekleri.afissiz()))
    }

    @Test
    fun genislikEkrandanVeYukseklikten() {
        assertEquals(328f, AfisOlcu.genislik(360f, 780f), 0.01f)
        assertEquals(288f, AfisOlcu.genislik(320f, 640f), 0.01f)
        // Yatay telefon: 2:3 afiş yükseklikten sınırlanır.
        assertEquals(220f, AfisOlcu.genislik(780f, 360f), 0.01f)
        assertEquals(AfisOlcu.EN_GENIS_DP, AfisOlcu.genislik(900f, 1400f), 0.01f)
    }

    @Test
    fun gravurEsner() {
        assertEquals(328f * 0.56f, AfisOlcu.gravurYuksekligi(328f, 400f), 0.01f)
        assertEquals(328f * 0.40f, AfisOlcu.gravurYuksekligi(328f, 20f), 0.01f)
        assertEquals(150f, AfisOlcu.gravurYuksekligi(328f, 150f), 0.01f)
    }

    @Test
    fun ucusKarttanYerine() {
        val kart = Rect(20f, 600f, 132f, 768f) // 112 × 168
        val afis = Rect(16f, 100f, 344f, 592f) // 328 × 492
        val bas = AfisOlcu.ucus(kart, afis, 0f)
        assertEquals(112f / 328f, bas.olcek, 0.001f)
        assertEquals(kart.center.x - afis.center.x, bas.dx, 0.001f)
        assertEquals(kart.center.y - afis.center.y, bas.dy, 0.001f)
        assertEquals(0f, bas.aci, 0.001f)
        val son = AfisOlcu.ucus(kart, afis, 1f)
        assertEquals(1f, son.olcek, 0.001f)
        assertEquals(0f, son.dx, 0.001f)
        assertEquals(0f, son.aci, 0.001f)
        assertEquals(AfisOlcu.UCUS_ACISI, AfisOlcu.ucus(kart, afis, 0.5f).aci, 0.001f)
    }

    @Test
    fun ucusKartinEgikDurusundanBaslar() {
        val kart = Rect(20f, 600f, 112f, 748f)
        val afis = Rect(16f, 100f, 344f, 592f)
        assertEquals(AfisOlcu.KUCUK_EGIM, AfisOlcu.ucus(kart, afis, 0f, AfisOlcu.KUCUK_EGIM).aci, 0.001f)
        assertEquals(0f, AfisOlcu.ucus(kart, afis, 1f, AfisOlcu.KUCUK_EGIM).aci, 0.001f)
    }

    /** Sahte ölçü: her harf boy × 0.6 px; satır sayısı sözcükleri sırayla dizerek. */
    private fun boy(ad: String, gen: Int, tekSatir: Int?, satir: Int = 2): Int {
        val sozcukler = ad.split(' ')
        fun g(s: String, b: Int) = (s.length * b * 0.6f).toInt()
        fun satirlar(b: Int): Int {
            var n = 1
            var w = 0
            for (s in sozcukler) {
                val sw = g(s, b)
                if (w > 0 && w + g(" ", b) + sw > gen) { n++; w = sw } else w += (if (w > 0) g(" ", b) else 0) + sw
            }
            return n
        }
        return AfisOlcu.baslikBoyu(44, 24, tekSatir, satir, gen, { g(ad, it) }, { b -> sozcukler.maxOf { g(it, b) } }, ::satirlar)
    }

    @Test
    fun baslikBoyuSozcukBolmez() {
        // "Dengeli hafta" 13 harf: 36 sp'de tek satıra sığar (13 × 36 × 0.6 = 280).
        assertEquals(36, boy("Dengeli hafta", 280, tekSatir = 34))
        // Tek satır denenmezse 44 sp iki satır.
        assertEquals(44, boy("Dengeli hafta", 280, tekSatir = null))
        // "Ertelenenlerin" 14 harf × 0.6 × b ≤ 280 → b ≤ 33: sözcük bölünmesin diye 33 sp.
        assertEquals(33, boy("Ertelenenlerin Dönüşü", 280, tekSatir = 34))
        // Hiç sığmıyorsa en küçük boy.
        assertEquals(24, boy("Çokuzunbirsözcükbirdahaçokuzun", 100, tekSatir = 34))
    }

    @Test
    fun kademeYukaridanAsagi() {
        assertEquals(0f, AfisOlcu.satir(AfisOlcu.KADEME_BASI_MS, 0), 0.001f)
        assertEquals(1f, AfisOlcu.satir(AfisOlcu.KADEME_BASI_MS + AfisOlcu.SATIR_MS, 0), 0.001f)
        // 50 ms kademe: aynı anda üstteki satır alttakinden önde.
        val t = AfisOlcu.KADEME_BASI_MS + 120f
        assertTrue(AfisOlcu.satir(t, 0) > AfisOlcu.satir(t, 1))
        assertEquals(0f, AfisOlcu.satir(t, 3), 0.001f)
        // El yazısı satırlardan, damga yazıdan sonra; hepsi toplamda biter.
        assertTrue(AfisOlcu.YAZI_BASI > AfisOlcu.satirBasi(AfisOlcu.SATIR_SAYISI - 1))
        assertTrue(AfisOlcu.DAMGA_BASI > AfisOlcu.YAZI_BASI)
        assertEquals(1f, AfisOlcu.yazi(AfisOlcu.TOPLAM), 0.001f)
        assertEquals(1f, AfisOlcu.damga(AfisOlcu.TOPLAM), 0.001f)
        assertEquals(1f, AfisOlcu.satir(Float.MAX_VALUE, 5), 0.001f)
    }
}
