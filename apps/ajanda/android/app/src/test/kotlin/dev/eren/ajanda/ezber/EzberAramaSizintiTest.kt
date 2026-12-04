package dev.eren.ajanda.ezber

import dev.eren.ajanda.gozlem.DosyaGozlemDeposu
import dev.eren.ajanda.gozlem.Kaynak
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Arama sözcüğü `ilgi.arama` yolundan başka yere gitmez ve her silme yoluyla gider (EZBER.md §3.4, §5.2, §11 soru 4):
 * okuyarak değil, işaret sözcüğüyle sınanır. Ezber'in deposu gerçek dosyalardır.
 * - Sözcük yalnız arama maddesinin cümlesinde ve anahtarında durur; sözcüksüz cümlede, alt satırda, dayanakta, satır
 *   kimliğinde, `toString`'de, öteki maddelerde yoktur.
 * - Diskte yalnız `ezber-son` ve `ezber-ilk` tablolarında durur (türetilmiş; her hesapta baştan yazılır).
 * - "Yanlış", bilgisayar verisinin silinmesi ("Kulis geçmişini sil" de buradan geçer), "Ezberi sil" ve sorguların
 *   90 günlük ömrünün dolması sözcüğü diskten götürür.
 */
class EzberAramaSizintiTest {
    @get:Rule
    val klasor = TemporaryFolder()

    private val ISARET = "qzxsozcukisareti"
    private val anahtar = IlgiAramaUretici.anahtar(ISARET)

    private fun kurgu(): Pair<EzberKurgusu, File> {
        val kok = File(klasor.root, "ezber")
        val k = EzberKurgusu(gunler = ezberGunleri(40) { t, i -> pcGunu(t, i, ilkDokunus = 450, sozcuk = ISARET) }, depo = DosyaGozlemDeposu(kok))
        k.gun(PZT.plusDays(39))
        k.motor.hesapla()
        return k to kok
    }

    private fun isaretliDosyalar(kok: File): List<String> =
        kok.walkTopDown().filter { it.isFile && ISARET in it.readText(Charsets.UTF_8) }.map { it.name }.toList()

    @Test
    fun sozcukYalnizAramaMaddesindeVeHerSilmeyleGider() {
        val (k, kok) = kurgu()
        val d = k.motor.durum()
        val m = d.maddeler.single { it.anahtar == anahtar }
        assertTrue(ISARET in m.cumle)
        for (s in listOf(m.ortuluCumle!!, m.altSatir, m.dayanakMetni, m.satirKimligi, m.toString(), m.cetele.toString())) assertFalse(s, ISARET in s)
        for (o in d.maddeler + d.eskiler) if (o.anahtar != anahtar) assertFalse(o.toString(), ISARET in o.cumle || ISARET in o.anahtar)
        assertFalse(ISARET in d.toString())
        val dosyalar = isaretliDosyalar(kok)
        assertTrue(dosyalar.isNotEmpty())
        assertTrue(dosyalar.toString(), dosyalar.all { it.startsWith(EzberMotoru.SON) || it.startsWith(EzberMotoru.ILK) })

        // "Yanlış": diskten gider; hesap yeniden yazmaz; "Geri al" döndürür.
        k.motor.yanlis(anahtar)
        assertEquals(emptyList<String>(), isaretliDosyalar(kok))
        k.motor.hesapla()
        assertEquals(emptyList<String>(), isaretliDosyalar(kok))
        k.motor.isaretiKaldir(anahtar)
        assertNotNull(k.madde(anahtar))

        // Bilgisayar verisinin silinmesi ("Kulis geçmişini sil" her kaynak için kaynagiSil'den geçer).
        k.motor.yanlis(anahtar)
        k.motor.kaynakSilindi(Kaynak.PC)
        assertEquals(emptyList<String>(), isaretliDosyalar(kok))
        assertTrue(k.depo.tablo(EzberMotoru.ISARET).isEmpty())
    }

    @Test
    fun ezberiSilVeOmurSozcuguGoturur() {
        val (k, kok) = kurgu()
        assertTrue(isaretliDosyalar(kok).isNotEmpty())
        k.motor.ezberiSil()
        assertEquals(emptyList<String>(), isaretliDosyalar(kok))

        // Ömür: 90 gün sonra girdi o günlerin aramalarını bilmez (PcIlgiGirdisi); sonraki hesap sözcüğü yazmaz.
        k.motor.hesapla()
        assertTrue(isaretliDosyalar(kok).isNotEmpty())
        val bugun = PZT.plusDays(39 + EzberHesabi.HASSAS_OMUR_GUN)
        val bas = EzberHesabi.hassasBasi(bugun)
        k.gunler = k.gunler.map { if (it.tarih.isBefore(bas)) it.copy(aramalar = null) else it }
        k.gun(bugun)
        assertNull("hesap beklenmeden gösterilmez", k.madde(anahtar))
        k.motor.hesapla()
        assertEquals(emptyList<String>(), isaretliDosyalar(kok))
    }
}
