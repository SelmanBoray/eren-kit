package dev.eren.ajanda.ekran.sahne

import androidx.compose.ui.text.TextStyle
import dev.eren.ajanda.ekran.sahne.tema.KulisYazi
import dev.eren.ajanda.ekran.sahne.tema.SahneYazi
import dev.eren.ajanda.ekran.sahne.tema.Yazi
import dev.eren.ajanda.ekran.sahne.tema.rakamlariAyir
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Yazı takımının belgeye bağlı kuralları (KULIS.md §2.3, §2.4, §15). */
class SahneYaziTest {
    private fun stiller(): List<Pair<String, TextStyle>> {
        val s = SahneYazi.Varsayilan
        val k = KulisYazi.Varsayilan
        return listOf(
            "ayBasligi" to s.ayBasligi, "gunBasligi" to s.gunBasligi, "ayrintiBasligi" to s.ayrintiBasligi,
            "yeniGiris" to s.yeniGiris, "levhaBuyuk" to s.levhaBuyuk, "takvimGun" to s.takvimGun,
            "levhaGenis" to s.levhaGenis, "levhaKare" to s.levhaKare, "kartBaslik" to s.kartBaslik,
            "dugmeBuyuk" to s.dugmeBuyuk, "gunNo" to s.gunNo, "satirAd" to s.satirAd, "govdeBuyuk" to s.govdeBuyuk,
            "zaman" to s.zaman, "govde" to s.govde, "etiket" to s.etiket, "levhaAlt" to s.levhaAlt,
            "kucuk" to s.kucuk, "mezuraOkuma" to s.mezuraOkuma,
            "k.kulisGun" to k.kulisGun, "k.kulisBolum" to k.kulisBolum, "k.hikaye" to k.hikaye,
            "k.hikayeVurgu" to k.hikayeVurgu, "k.okumaSaat" to k.okumaSaat, "k.okumaSatiri" to k.okumaSatiri,
            "k.kocanSayi" to k.kocanSayi, "k.kocanAd" to k.kocanAd, "k.satirAd" to k.satirAd, "k.deger" to k.deger,
            "k.govde" to k.govde, "k.kucuk" to k.kucuk, "k.elNotu" to k.elNotu, "k.elNotuKucuk" to k.elNotuKucuk,
            "k.damga" to k.damga, "k.afisUst" to k.afisUst, "k.afisBaslik" to k.afisBaslik, "k.afisRol" to k.afisRol,
            "k.dugme" to k.dugme,
        )
    }

    @Test
    fun butunStillerTurkceVeTakimdan() {
        for ((ad, st) in stiller()) {
            assertEquals(ad, "tr", st.localeList?.first()?.language)
            assertTrue(ad, st.fontFamily === Yazi.Besley || st.fontFamily === Yazi.Ysabeau || st.fontFamily === Yazi.Kalam)
        }
    }

    @Test
    fun besleyIleTnumYok() {
        for ((ad, st) in stiller()) {
            if (st.fontFamily === Yazi.Besley) assertTrue(ad, st.fontFeatureSettings?.contains("tnum") != true)
        }
    }

    @Test
    fun mezuraOkumasiYsabeauTnum() {
        val m = SahneYazi.Varsayilan.mezuraOkuma
        assertTrue(m.fontFamily === Yazi.Ysabeau)
        assertEquals("tnum", m.fontFeatureSettings)
    }

    @Test
    fun besleyBasliktaRakamlarYsabeauya() {
        val a = rakamlariAyir("29 Kasım, 14:30'da", SahneYazi.Varsayilan.takvimGun)
        assertEquals("29 Kasım, 14:30'da", a.text)
        val parcalar = a.spanStyles.map { a.text.substring(it.start, it.end) to it.item.fontFamily }
        assertEquals(listOf("29" to Yazi.Ysabeau, "14:30" to Yazi.Ysabeau), parcalar)
    }

    @Test
    fun ysabeauStildeDokunulmaz() {
        assertTrue(rakamlariAyir("14:30", SahneYazi.Varsayilan.zaman).spanStyles.isEmpty())
        assertTrue(rakamlariAyir("Kasım", SahneYazi.Varsayilan.takvimGun).spanStyles.isEmpty())
        assertNotEquals(Yazi.Besley, Yazi.Ysabeau)
    }
}
