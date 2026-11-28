package dev.eren.ajanda.ekran.sahne.mezura

import androidx.compose.animation.core.calculateTargetValue
import androidx.compose.animation.core.exponentialDecay
import dev.eren.ajanda.ekran.sahne.bilesen.MezuraHesap
import dev.eren.ajanda.ekran.sahne.bilesen.MezuraHesap.Uc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

/** Mezuranın saf hesabı: adımlama, yuvarlama, sınırlar, fırlatma, lastik, yazarak giriş, aralık. */
class MezuraHesapTest {
    private fun t(s: String) = LocalTime.parse(s)

    @Test
    fun aralikVeAdimSayisi() {
        assertEquals(0, MezuraHesap.EN_AZ_DK)
        assertEquals(23 * 60 + 45, MezuraHesap.EN_COK_DK)
        assertEquals(5, MezuraHesap.ADIM_DK)
        assertEquals(286, MezuraHesap.ADIM_SAYISI)
    }

    @Test
    fun oturtEnYakinBesDakikaya() {
        assertEquals(600, MezuraHesap.oturt(600f))
        assertEquals(600, MezuraHesap.oturt(602.4f))
        assertEquals(605, MezuraHesap.oturt(602.5f)) // yarıda yukarı
        assertEquals(605, MezuraHesap.oturt(603f))
        assertEquals(605, MezuraHesap.oturt(607.4f))
        assertEquals(610, MezuraHesap.oturt(607.6f))
    }

    @Test
    fun oturtSinirlarda() {
        assertEquals(0, MezuraHesap.oturt(-1f))
        assertEquals(0, MezuraHesap.oturt(-40f))
        assertEquals(0, MezuraHesap.oturt(2.4f))
        assertEquals(1425, MezuraHesap.oturt(1425f))
        assertEquals(1425, MezuraHesap.oturt(1430f)) // 23:50 yok
        assertEquals(1425, MezuraHesap.oturt(1500f))
    }

    @Test
    fun yuvarlaSaatleri() {
        assertEquals(t("10:00"), MezuraHesap.yuvarla(t("10:02")))
        assertEquals(t("10:05"), MezuraHesap.yuvarla(t("10:03")))
        assertEquals(t("10:05"), MezuraHesap.yuvarla(t("10:02:30"))) // saniye de sayılır
        assertEquals(t("00:00"), MezuraHesap.yuvarla(t("00:01")))
        assertEquals(t("23:45"), MezuraHesap.yuvarla(t("23:47")))
        assertEquals(t("23:45"), MezuraHesap.yuvarla(t("23:59:59"))) // gece yarısına taşmaz
    }

    @Test
    fun adimlaVeBicim() {
        assertEquals(605, MezuraHesap.adimla(600, 5))
        assertEquals(540, MezuraHesap.adimla(600, -60))
        assertEquals(0, MezuraHesap.adimla(0, -5))
        assertEquals(1425, MezuraHesap.adimla(1425, 5))
        assertEquals(1425, MezuraHesap.adimla(1400, 60))
        assertEquals("00:00", MezuraHesap.bicim(0))
        assertEquals("09:05", MezuraHesap.bicim(545))
        assertEquals("23:45", MezuraHesap.bicim(1425))
        assertEquals(t("14:30"), MezuraHesap.saat(870))
    }

    @Test
    fun firlatmaHedefiAdimaOturur() {
        // 420 dk/sn hızla 600'den: 600 + 420 / 4.2 = 700.
        assertEquals(700, MezuraHesap.firlatmaHedefi(600f, 420f))
        assertEquals(500, MezuraHesap.firlatmaHedefi(600f, -420f))
        // Yavaş bırakma: momentum adımın yarısından az, en yakın adım.
        assertEquals(600, MezuraHesap.firlatmaHedefi(601f, 3f))
        // Sınırlar.
        assertEquals(1425, MezuraHesap.firlatmaHedefi(1400f, 5000f))
        assertEquals(0, MezuraHesap.firlatmaHedefi(30f, -5000f))
        for (v in listOf(-3000f, -777f, -12f, 0f, 9f, 333f, 2500f)) {
            assertEquals(0, MezuraHesap.firlatmaHedefi(612.3f, v) % 5)
        }
    }

    @Test
    fun firlatmaYavaslamasiHedefeTamVarir() {
        // İlk evre üstel yavaşlama: sürtünme, varış yeri tam hedef adım olacak biçimde seçilir.
        for ((x0, v) in listOf(612.3f to 380f, 600f to -950f, 1300f to 4000f, 20f to -700f, 700f to 47f)) {
            val hedef = MezuraHesap.firlatmaHedefi(x0, v)
            val lambda = MezuraHesap.firlatmaSurtunmesi(x0, v, hedef) ?: continue
            val varis = exponentialDecay<Float>(frictionMultiplier = lambda / MezuraHesap.SURTUNME).calculateTargetValue(x0, v)
            // Float çarpımı yüzünden birkaç yüzde dakika sapabilir; son evrede yay tam adıma oturtur.
            assertEquals("x0=$x0 v=$v", hedef.toFloat(), varis, 0.05f)
        }
        // Hedef ters yöndeyse ya da bir adımdan yakınsa yavaşlama yok, doğrudan yay.
        assertNull(MezuraHesap.firlatmaSurtunmesi(600f, 3f, 600))
        assertNull(MezuraHesap.firlatmaSurtunmesi(1440f, 200f, 1425))
        assertNotNull(MezuraHesap.firlatmaSurtunmesi(600f, 420f, 700))
    }

    @Test
    fun surukleSinirdaLastikGibi() {
        assertEquals(612f, MezuraHesap.surukle(600f, 12f), 0f)
        // 0'ın altına: dirençle (yüzde 35) ve en çok 25 dk.
        assertEquals(-3.5f, MezuraHesap.surukle(0f, -10f), 0.001f)
        assertEquals(-25f, MezuraHesap.surukle(-24f, -100f), 0f)
        assertEquals(1425f + 25f, MezuraHesap.surukle(1440f, 500f), 0f)
        // İçeri dönüş dirençsiz değil ama yön doğru.
        assertTrue(MezuraHesap.surukle(-10f, 5f) > -10f)
    }

    @Test
    fun bosKonumGunduzBolumunde() {
        assertEquals(7 * 60, MezuraHesap.bosKonum(t("02:10"))) // gece: 07:00
        assertEquals(9 * 60 + 25, MezuraHesap.bosKonum(t("09:03"))) // 09:23 → 09:25
        assertEquals(9 * 60 + 20, MezuraHesap.bosKonum(t("09:00")))
        assertEquals(23 * 60, MezuraHesap.bosKonum(t("22:50"))) // en çok 23:00
        assertEquals(23 * 60, MezuraHesap.bosKonum(t("23:50")))
    }

    @Test
    fun yazarakGirisCozulur() {
        assertEquals(t("14:30"), MezuraHesap.cozumle("14:30"))
        assertEquals(t("14:30"), MezuraHesap.cozumle("1430"))
        assertEquals(t("14:30"), MezuraHesap.cozumle("14.30"))
        assertEquals(t("09:30"), MezuraHesap.cozumle("930"))
        assertEquals(t("09:30"), MezuraHesap.cozumle("9 30"))
        assertEquals(t("09:00"), MezuraHesap.cozumle("9"))
        assertEquals(t("14:00"), MezuraHesap.cozumle(" 14 "))
        assertEquals(t("00:00"), MezuraHesap.cozumle("0"))
        assertEquals(t("14:30"), MezuraHesap.cozumle("14:32")) // 5'e yuvarlanır
        assertEquals(t("14:35"), MezuraHesap.cozumle("14:33"))
        assertEquals(t("23:45"), MezuraHesap.cozumle("23:58")) // aralığın sonu
    }

    @Test
    fun gecersizYaziReddedilir() {
        for (s in listOf("", "  ", "25", "2530", "14:75", "1460", "24:00", "abc", "14:3a", "12345", "1:2:3", "123:4")) {
            assertNull("'$s'", MezuraHesap.cozumle(s))
        }
        assertEquals("14:30", MezuraHesap.yaziSuz("14:30"))
        assertEquals("1430", MezuraHesap.yaziSuz("1a4b3c0"))
        assertEquals("12:34", MezuraHesap.yaziSuz("12:345"))
    }

    @Test
    fun aralikSirasiKorunur() {
        // Sıra doğruysa dokunulmaz.
        assertEquals(t("09:00") to t("10:00"), MezuraHesap.aralikDuzelt(t("09:00"), t("10:00"), Uc.BASLANGIC))
        assertEquals(t("09:00") to null, MezuraHesap.aralikDuzelt(t("09:00"), null, Uc.BASLANGIC))
        // Başlangıç bitişi geçti: bitiş bir saat sonraya.
        assertEquals(t("11:00") to t("12:00"), MezuraHesap.aralikDuzelt(t("11:00"), t("10:00"), Uc.BASLANGIC))
        assertEquals(t("10:00") to t("11:00"), MezuraHesap.aralikDuzelt(t("10:00"), t("10:00"), Uc.BASLANGIC))
        assertEquals(t("23:15") to t("23:45"), MezuraHesap.aralikDuzelt(t("23:15"), t("20:00"), Uc.BASLANGIC))
        assertEquals(t("23:45") to null, MezuraHesap.aralikDuzelt(t("23:45"), t("20:00"), Uc.BASLANGIC))
        // Bitiş başlangıcın önüne çekildi: başlangıç bir saat önceye.
        assertEquals(t("07:00") to t("08:00"), MezuraHesap.aralikDuzelt(t("09:00"), t("08:00"), Uc.BITIS))
        assertEquals(t("00:00") to t("00:30"), MezuraHesap.aralikDuzelt(t("09:00"), t("00:30"), Uc.BITIS))
        assertEquals(null to t("00:00"), MezuraHesap.aralikDuzelt(t("09:00"), t("00:00"), Uc.BITIS))
    }

    /** a: 23:45'ten sonraki değer (23:59) ileri ya da yerinde varışta korunur; yarım adımdan fazla geride şeride döner. */
    @Test
    fun ucDisindakiDegerIleriYondeKorunur() {
        val d = 23 * 60 + 59
        assertTrue(MezuraHesap.ucDisiKorunur(d, d + 5f))
        assertTrue(MezuraHesap.ucDisiKorunur(d, d.toFloat()))
        assertTrue(MezuraHesap.ucDisiKorunur(d, d - 2f))
        assertFalse(MezuraHesap.ucDisiKorunur(d, d - 5f))
        assertFalse(MezuraHesap.ucDisiKorunur(d, 600f))
        // Uçta ya da içeride kalan değer ve "saat yok" şeridin olağan kuralındadır.
        assertFalse(MezuraHesap.ucDisiKorunur(MezuraHesap.EN_COK_DK, MezuraHesap.EN_COK_DK + 5f))
        assertFalse(MezuraHesap.ucDisiKorunur(14 * 60 + 32, 14 * 60 + 40f))
        assertFalse(MezuraHesap.ucDisiKorunur(null, 1500f))
    }
}
