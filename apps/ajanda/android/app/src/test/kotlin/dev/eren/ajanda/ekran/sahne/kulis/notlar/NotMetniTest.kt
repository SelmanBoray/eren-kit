package dev.eren.ajanda.ekran.sahne.kulis.notlar

import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.ADIM
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.AKSAM
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.GECE
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.HAFTA_SONU
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.HEPSI
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.ILK
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.KAPANIS
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.ODAK
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.SAPMA
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.UYKU
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.UZUN
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.VERIMLI
import dev.eren.ajanda.gozlem.IcgoruBirimi
import dev.eren.ajanda.gozlem.IcgoruCubugu
import dev.eren.ajanda.gozlem.IcgoruKarsilastirmasi
import dev.eren.ajanda.gozlem.Icgoruler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Notun çerçeve metinleri, çubukları ve TalkBack okuması (§5.8, §10.3, §12). Notlar motorun gerçek çıktısıdır
 * ([NotOrnekleri]): bölüm motorun karşılaştırmasını ve sayılı söyleyişini okur, kendi etiket tablosu yoktur.
 */
class NotMetniTest {
    @Test
    fun alt_satir() {
        assertEquals("18 güne bakarak. Bir ilişki, sebep değil.", NotMetni.alt(18))
        assertEquals("Yedi güne bakarak. Bir ilişki, sebep değil.", NotMetni.alt(7))
    }

    /** Örnekler motorun bütün türlerini kapsar: motor yeni bir tür eklerse burası kırılır ve örnek eklenir. */
    @Test
    fun ornekler_motorun_butun_turleri() {
        val motorun = Icgoruler.hesapla(emptyList()).adaylar.map { it.anahtar }
        assertEquals(motorun, HEPSI.map { it.anahtar })
        assertEquals(10, HEPSI.size)
    }

    @Test
    fun cumlede_sayi_yok_sayilar_cubukta() {
        assertEquals("Telefonu geç açtığın günlerde daha çok iş bitiyor.", ILK.metin)
        val k = NotMetni.karsilastirma(ILK)!!
        // Motorun karşılaştırması olduğu gibi: yeniden kurulmaz.
        assertSame(ILK.karsilastirma, k)
        assertEquals("Geç açılan günler", k.ust.etiket)
        assertEquals("Erken açılan günler", k.alt.etiket)
        assertTrue(k.ust.yazi, Regex("5(,\\d)? iş").matches(k.ust.yazi))
        assertTrue(k.alt.yazi, Regex("1(,\\d)? iş").matches(k.alt.yazi))
        assertEquals(1f, NotMetni.oran(k, k.ust))
        assertEquals((k.alt.deger / k.ust.deger).toFloat(), NotMetni.oran(k, k.alt), 1e-5f)
    }

    @Test
    fun yedi_karsilastirma_notunda_cubuk_ve_etiket() {
        val beklenen = mapOf(
            ILK to ("Geç açılan günler" to "Erken açılan günler"),
            UYKU to ("Uzun uykulu günler" to "Kısa uykulu günler"),
            ODAK to ("Uzun aralı günler" to "Kısa aralı günler"),
            GECE to ("Erken gecelerin ertesi" to "Geç gecelerin ertesi"),
            ADIM to ("Hareketli günler" to "Sakin günler"),
            AKSAM to ("Hareketli günler" to "Sakin günler"),
            HAFTA_SONU to ("Hafta sonu" to "Hafta içi"),
        )
        for ((not, etiketler) in beklenen) {
            val k = NotMetni.karsilastirma(not)
            assertNotNull(not.anahtar, k)
            assertEquals(not.anahtar, etiketler, k!!.ust.etiket to k.alt.etiket)
            // Yazı birimiyle: iş ya da süre.
            val birim = if (k.birim == IcgoruBirimi.IS) Regex("\\d+(,\\d)? iş") else Regex("(\\d+ sa)?( ?\\d+ dk)?")
            listOf(k.ust, k.alt).forEach { assertTrue("${not.anahtar}: ${it.yazi}", it.yazi.isNotBlank() && birim.matches(it.yazi)) }
            // İki çubuktan büyüğü tam boy, öteki ondan kısa ama görünür.
            val oranlar = listOf(NotMetni.oran(k, k.ust), NotMetni.oran(k, k.alt))
            assertEquals(not.anahtar, 1f, oranlar.max())
            assertTrue(not.anahtar, oranlar.min() > 0f && oranlar.min() < 1f)
        }
    }

    @Test
    fun cumlenin_andigi_grup_ustte_kucuk_olsa_da() {
        // "Yürüdüğün günlerde akşam ekranı … daha kısa.": üstteki (yürünen günler) kısa çubuk.
        val k = NotMetni.karsilastirma(AKSAM)!!
        assertTrue(AKSAM.metin, AKSAM.metin.startsWith("Yürüdüğün günlerde akşam ekranı ") && AKSAM.metin.endsWith(" daha kısa."))
        assertTrue(k.ust.deger < k.alt.deger)
        assertEquals(1f, NotMetni.oran(k, k.alt))
        assertEquals((k.ust.deger / k.alt.deger).toFloat(), NotMetni.oran(k, k.ust), 1e-5f)
        // İş daha çok olan grup üstte: gece erken bırakılan günlerin ertesi.
        val g = NotMetni.karsilastirma(GECE)!!
        assertEquals("Telefonu gece erken bıraktığın günlerin ertesinde daha çok iş bitiyor.", GECE.metin)
        assertEquals(1f, NotMetni.oran(g, g.ust))
    }

    @Test
    fun betimleme_notlarinda_cubuk_yok() {
        for (not in listOf(VERIMLI, SAPMA, KAPANIS, UZUN)) assertNull(not.anahtar, NotMetni.karsilastirma(not))
    }

    @Test
    fun cizilemeyen_degerde_cubuk_yok() {
        fun k(ust: Double, alt: Double) = NotOrnekleri.elle(
            "x", "X.",
            karsilastirma = IcgoruKarsilastirmasi(IcgoruCubugu("A", ust, "a"), IcgoruCubugu("B", alt, "b"), IcgoruBirimi.IS),
        )
        assertNull(NotMetni.karsilastirma(k(Double.NaN, 1.0)))
        assertNull(NotMetni.karsilastirma(k(1.0, Double.POSITIVE_INFINITY)))
        assertNull(NotMetni.karsilastirma(k(2.0, -1.0)))
        val sifir = NotMetni.karsilastirma(k(0.0, 0.0))!!
        assertEquals(0f, NotMetni.oran(sifir, sifir.ust))
        assertEquals(0f, NotMetni.oran(sifir, sifir.alt))
    }

    @Test
    fun talkback_cumle_sayilar_alt_satir() {
        // Süre birimleri sözcükle; cümle ve alt satır olduğu gibi.
        assertEquals(
            "Hafta sonları ekran daha uzun açık kalıyor. Hafta sonu ortalama 5 saat 1 dakika; hafta içi 3 saat 1 dakika. " +
                "42 güne bakarak. Bir ilişki, sebep değil.",
            NotMetni.okunus(HAFTA_SONU),
        )
        val ilk = NotMetni.okunus(ILK)
        assertTrue(ilk, ilk.startsWith("Telefonu geç açtığın günlerde daha çok iş bitiyor. Geç açılan günler ortalama 5"))
        assertTrue(ilk, ilk.contains(" iş; erken açılan günler 1") && ilk.endsWith(" iş. 30 güne bakarak. Bir ilişki, sebep değil."))
    }

    @Test
    fun talkback_on_turun_hepsinde_sayilari_okur() {
        for (not in HEPSI) {
            val o = NotMetni.okunus(not)
            val ayrinti = not.ayrinti
            assertNotNull(not.anahtar, ayrinti)
            assertEquals(not.anahtar, "${not.metin} ${NotMetni.sesli(ayrinti!!)} ${NotMetni.alt(not.gunSayisi)}", o)
            // Kısaltma kalmaz; çubuk varsa iki etiketi de okur.
            assertFalse(o, Regex("\\d (sa|dk)(?![\\p{L}\\d])").containsMatchIn(o))
            NotMetni.karsilastirma(not)?.let { k ->
                assertTrue(o, o.contains(k.ust.etiket) && o.contains(k.alt.etiket, ignoreCase = true))
            }
        }
        assertTrue(NotMetni.okunus(VERIMLI), Regex(".*\\. \\d+ bitişin \\d+'\\p{L}+ \\d\\d:00–\\d\\d:00 arasında\\. 20 güne bakarak\\..*").matches(NotMetni.okunus(VERIMLI)))
        assertTrue(NotMetni.okunus(SAPMA), NotMetni.okunus(SAPMA).contains("Öğleden sonraki işler ortalama 36 dakika geç, sabahkiler tam vaktinde bitiyor."))
        assertTrue(NotMetni.okunus(KAPANIS), NotMetni.okunus(KAPANIS).startsWith("Işıkları genelde 23:15 civarı söndürüyorsun. Günlerin yarısında telefon 23:1"))
    }

    @Test
    fun talkback_soyleyis_yoksa_cubuklarin_yazisi() {
        val k = IcgoruKarsilastirmasi(IcgoruCubugu("Hafta sonu", 250.0, "4 sa 10 dk"), IcgoruCubugu("Hafta içi", 155.0, "2 sa 35 dk"), IcgoruBirimi.SURE)
        assertEquals(
            "Not. Hafta sonu 4 saat 10 dakika; hafta içi 2 saat 35 dakika. 18 güne bakarak. Bir ilişki, sebep değil.",
            NotMetni.okunus(NotOrnekleri.elle("x", "Not.", karsilastirma = k)),
        )
        // Ne çubuk ne söyleyiş: cümle ve alt satır.
        assertEquals("Not. 18 güne bakarak. Bir ilişki, sebep değil.", NotMetni.okunus(NotOrnekleri.elle("x", "Not. ")))
    }

    @Test
    fun sesli_yalniz_rakamdan_sonraki_birimi_acar() {
        assertEquals("4 saat 56 dakika", NotMetni.sesli("4 sa 56 dk"))
        assertEquals("Hafta içi 45 dakika.", NotMetni.sesli("Hafta içi 45 dk."))
        assertEquals("7 saat; 3 saat", NotMetni.sesli("7 sa; 3 sa"))
        assertEquals("2 saat 5 dakika", NotMetni.sesli("2 sa 5 dk"))
        // Sözcük başındaki "sa"/"dk" ve zaten açık birimler değişmez.
        assertEquals("3 sabah, 2 saat 10 dakika, 4,8 iş", NotMetni.sesli("3 sabah, 2 saat 10 dakika, 4,8 iş"))
        assertEquals("sa dk", NotMetni.sesli("sa dk"))
    }

    @Test
    fun gizli_notlar_bellekte() {
        val g = GizliNotlar.bellekte()
        g.gizle("a"); g.gizle("a"); g.gizle("b")
        assertEquals(setOf("a", "b"), g.anahtarlar)
        g.geriAl("a")
        assertEquals(setOf("b"), g.anahtarlar)
    }

    /** Depo dışarıdan boşaltıldıysa (geçmiş silindi) bellekteki eski küme geri yazılmaz. */
    @Test
    fun gizli_notlar_eski_bellegi_geri_yazmaz() {
        var depo = setOf("eski_a", "eski_b")
        val g = GizliNotlar({ depo }, { depo = it })
        assertEquals(setOf("eski_a", "eski_b"), g.anahtarlar)
        depo = emptySet() // dinleyici haber vermeden silindi
        g.gizle("yeni")
        assertEquals(setOf("yeni"), depo)
        assertEquals(setOf("yeni"), g.anahtarlar)
        depo = emptySet()
        g.geriAl("eski_a")
        assertEquals(emptySet<String>(), depo)
        assertEquals(emptySet<String>(), g.anahtarlar)
        depo = setOf("baska")
        g.tazele()
        assertEquals(setOf("baska"), g.anahtarlar)
    }
}
