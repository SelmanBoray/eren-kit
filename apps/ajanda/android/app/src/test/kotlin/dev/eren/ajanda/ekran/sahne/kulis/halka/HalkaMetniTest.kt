package dev.eren.ajanda.ekran.sahne.kulis.halka

import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaOrnekleri.d
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Okuma satırı (§10.5), süre ve ek yardımcıları (§10.7), TalkBack özeti (§12) ve Gün dökümü (§5.4). */
class HalkaMetniTest {
    private val dolu = HalkaOrnekleri.dolu()
    private fun oku(g: HalkaGunu, s: String) = HalkaMetni.okuma(g, d(s).toInt())

    /** Süre ve birim arası bölünmez boşluk. */
    private fun nb(s: String) = s.replace(' ', HalkaMetni.BOLUNMEZ)

    @Test
    fun ekranAcikUygulamaVeGrup() {
        val o = oku(dolu, "09:30")
        assertEquals("09:30", o.saat)
        assertEquals("Ekran açık: Akış", o.satir)
        assertNull(o.ek)
        assertFalse(o.isVar)
        assertEquals("09:30, ekran açık: Akış, sosyal ve mesaj", o.erisim)
        // Kilit ekranına göz atma: uygulama yok.
        assertEquals("Ekran açık", oku(dolu, "10:06").satir)
    }

    @Test
    fun ekranKapaliNezamandir() {
        assertEquals("Ekran kapalı, 40 dakikadır", oku(dolu, "10:47").satir)
        assertEquals("Ekran kapalı, bir saat kadardır", oku(dolu, "16:52").satir)
        assertEquals("Ekran kapalı, 1 dakikadır", oku(dolu, "10:08").satir)
        // Kayıt dönemi dışında "kapalı" denmez.
        val kisa = dolu.copy(ekranKapsamlar = listOf(HalkaAraligi(d("06:00"), 1440.0)), uykular = emptyList())
        assertEquals("Bu saat için ekran kaydı yok", oku(kisa, "05:00").satir)
    }

    /** Kesintili gözlem (§10.5): her dönem kendi içinde okunur; dönemlerin arası bilinmiyor, "kapalı" değil. */
    @Test
    fun kesintiliGozlemdeDonemlerinArasiBilinmiyor() {
        val g = HalkaGunu(
            tarih = HalkaOrnekleri.GUN,
            dilim = HalkaOrnekleri.TR,
            ekranKapsamlar = listOf(HalkaAraligi(0.0, d("10:00")), HalkaAraligi(d("14:00"), 1440.0)),
            ekran = listOf(
                HalkaDilimi(d("09:00"), d("09:30"), HalkaGrubu.SOSYAL, "ornek.akis", "Akış"),
                HalkaDilimi(d("16:00"), d("16:10"), HalkaGrubu.SOSYAL, "ornek.akis", "Akış"),
            ),
        )
        assertEquals("Ekran kapalı, 20 dakikadır", oku(g, "09:50").satir)
        val ara = oku(g, "12:00")
        assertEquals(HalkaMetni.KAYIT_YOK, ara.satir)
        assertEquals("12:00, bu saat için ekran kaydı yok", ara.erisim)
        // İkinci dönemin başı: son oturum 09:30'da bitti ama 10:00–14:00 gözlenmedi; süre o aradan sayılmaz.
        assertEquals("Ekran kapalı", oku(g, "15:00").satir)
        assertEquals("Ekran kapalı, 50 dakikadır", oku(g, "17:00").satir)
        // Dönem sınırları: bitiş dışarıda, başlangıç içeride.
        assertEquals("Ekran kapalı, 29 dakikadır", oku(g, "09:59").satir)
        assertEquals(HalkaMetni.KAYIT_YOK, oku(g, "10:00").satir)
        assertEquals(HalkaMetni.KAYIT_YOK, oku(g, "13:59").satir)
        assertEquals("Ekran kapalı", oku(g, "14:00").satir)
        // Bugün, şimdi gözlenmeyen aradaysa yalnız "Şimdi": durum uydurulmaz.
        assertEquals("Şimdi", HalkaMetni.okuma(g.copy(simdiDk = d("12:00")), d("12:00").toInt()).satir)
        // Telefon kullanımı kaynağı çalışmıyorsa dönemler okunmaz.
        assertEquals("Ekran bilgisi yok", oku(g.copy(ekranIzni = false), "09:50").satir)
        assertNull(g.copy(ekranIzni = false).ekranDonemi(d("09:50")))
    }

    @Test
    fun uykuVeSarj() {
        val o = oku(dolu, "03:00")
        assertEquals("Büyük olasılıkla uyuyordun", o.satir)
        assertEquals("Şarjdaydı", o.ek)
        assertEquals("03:00, büyük olasılıkla uyuyordun, şarjdaydı", o.erisim)
        // Gece yarısını aşan uyku: akşam başlar, günün sonunda da sürer.
        assertEquals("Büyük olasılıkla uyuyordun", oku(dolu, "23:59").satir)
    }

    @Test
    fun isNoktasiOncelikli() {
        val o = oku(dolu, "14:40")
        assertEquals("Kargo teslimi bitti (plan 14:00)", o.satir)
        assertTrue(o.isVar)
        assertEquals("Bitki sulama bitti", oku(dolu, "11:04").satir)
        assertEquals("Kargo teslimi bitti (plan 14:00)", oku(dolu, "14:42").satir)
        assertEquals("Ekran açık: Akış", oku(dolu, "14:43").satir)
    }

    @Test
    fun bugunSimdiVeGelecek() {
        val g = HalkaOrnekleri.bugun("14:32")
        val o = HalkaMetni.okuma(g, 872)
        assertEquals("14:32", o.saat)
        assertEquals("Şimdi ekran açık: Akış", o.satir)
        assertEquals("14:32, şimdi ekran açık: Akış, sosyal ve mesaj", o.erisim)
        assertEquals("Bu an henüz gelmedi", HalkaMetni.okuma(g, 900).satir)
        val sabah = HalkaOrnekleri.bugun("04:00")
        assertEquals("Şimdi büyük olasılıkla uyku vakti", HalkaMetni.okuma(sabah, 240).satir)
        assertEquals("Şarjda", HalkaMetni.okuma(sabah, 240).ek)
    }

    @Test
    fun izinYokken() {
        val g = HalkaOrnekleri.izinYok()
        assertEquals("Ekran bilgisi yok", oku(g, "09:30").satir)
        assertEquals("Su faturası bitti (plan 09:00)", oku(g, "09:20").satir)
    }

    @Test
    fun insanDiliyleSureVeEkler() {
        assertEquals("40 dakika", HalkaMetni.insanSuresi(40))
        assertEquals("bir saat kadar", HalkaMetni.insanSuresi(60))
        assertEquals("bir buçuk saate yakın", HalkaMetni.insanSuresi(90))
        assertEquals("2 saate yakın", HalkaMetni.insanSuresi(105))
        assertEquals("2 saat", HalkaMetni.insanSuresi(125))
        assertEquals("2 buçuk saat", HalkaMetni.insanSuresi(150))
        assertEquals("3 saate yakın", HalkaMetni.insanSuresi(175))
        assertEquals("dır", HalkaMetni.dirEki("40 dakika"))
        assertEquals("tir", HalkaMetni.dirEki("2 saat"))
        assertEquals("tir", HalkaMetni.dirEki("2 buçuk saat"))
        assertEquals("dır", HalkaMetni.dirEki("bir saat kadar"))
        assertEquals("dır", HalkaMetni.dirEki("2 saate yakın"))
        assertEquals("tür", HalkaMetni.dirEki("üç"))
        assertEquals("dir", HalkaMetni.dirEki("iki"))
        assertEquals(nb("1 dk'dan az"), HalkaMetni.kisaSure(0.6))
        assertEquals(nb("1 sa 5 dk"), HalkaMetni.kisaSure(65.0))
    }

    @Test
    fun talkBackOzeti() {
        assertEquals("Perşembe ekran 6 saat 51 dakika açık; 5 iş bitti; tahmini uyku 00:40–07:50.", HalkaMetni.ozet(dolu))
        assertEquals("Bugün ekran 2 saat 28 dakika açık; 3 iş bitti; tahmini uyku 00:40–07:50.", HalkaMetni.ozet(HalkaOrnekleri.bugun("14:32")))
        assertEquals("Perşembe ekran bilgisi yok; 5 iş bitti.", HalkaMetni.ozet(HalkaOrnekleri.izinYok()))
    }

    @Test
    fun gunDokumuZamanSirasiyla() {
        val s = HalkaMetni.dokum(dolu)
        assertEquals(27, s.size)
        assertEquals(listOf("00:40–07:50" to "Tahmini uyku", "00:50–06:30" to "Şarjda", "07:52–08:20" to "Ekran açık, Sosyal ve mesaj, " + nb("28 dk")),
            s.take(3).map { it.saat to it.metin })
        assertEquals("07:52'den 08:20'ye, ekran açık, Sosyal ve mesaj, 28 dakika", s[2].erisim)
        assertTrue(s.any { it.saat == "09:20" && it.metin == "İş bitti: Su faturası, plan 09:00" })
        // Aynı grubun 1 dk aralı iki oturumu tek blok.
        assertTrue(s.any { it.saat == "21:40–22:40" && it.metin == "Ekran açık, Sosyal ve mesaj, " + nb("1 sa") })
        assertTrue(s.any { it.saat == "18:00–19:00" && it.metin == nb("4.210 adım") })
        assertTrue(s.any { it.saat == "16:30" && it.metin == "Planlı: Rapor taslağı, bitmedi" && it.tur == DokumTuru.PLAN })
        assertTrue(s.any { it.metin == "İş bitti: Akşam yürüyüşü, plan 19:30 (saati tahmini)" })
        assertEquals("23:30–06:55" to "Tahmini uyku", s.last().saat to s.last().metin)
        // Sıra bozulmaz.
        val dakikalar = s.mapNotNull { it.dk }
        assertEquals(dakikalar.sorted(), dakikalar)
    }

    @Test
    fun gunDokumuBugunVeBos() {
        val s = HalkaMetni.dokum(HalkaOrnekleri.bugun("14:32"))
        // Şimdiden sonraki plan gelecek: atlanamaz, "bitmedi" denmez.
        val plan = s.single { it.tur == DokumTuru.PLAN && it.metin.contains("Rapor") }
        assertEquals("Planlı: Rapor taslağı", plan.metin)
        assertNull(plan.dk)
        assertTrue(HalkaMetni.dokum(HalkaGunu(HalkaOrnekleri.GUN, HalkaOrnekleri.TR)).isEmpty())
        // Bittiği an bilinmeyen iş sona.
        val g = dolu.copy(isler = dolu.isler + HalkaIsi("7", "Kitap iadesi", bitisDk = null, bitti = true))
        assertEquals("İş bitti: Kitap iadesi (saati bilinmiyor)", HalkaMetni.dokum(g).last().metin)
    }
}
