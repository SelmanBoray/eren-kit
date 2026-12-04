package dev.eren.ajanda.gozlem

import dev.eren.ajanda.ezber.EzberGirdisi
import dev.eren.ajanda.ezber.EzberGozlem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Arama sorgusu ve alan adı başka özelliğe sızmaz (EZBER.md §3.4, §11): okuyarak değil, işaret metniyle sınanır.
 * Aynı PC günü bir kez siteler ve aramalarla, bir kez onlarsız çekilir; gözlem motorunun bütün çıktıları (Kulis,
 * gün, geçmiş, içgörüler) ikisinde aynıdır ve hiçbirinin metninde işaret yoktur. Ezber'in girdisinde işaretler yalnız
 * kendi yollarındadır: sorgu yalnız `EzberGunu.aramalar`'da sözcük olarak (`ilgi.arama`), alan yalnız
 * `EzberGunu.siteler`'de (`ilgi.site`); bu iki alan ve onların kapsamı (PC: "siteler okunuyordu") çıkarılınca iki
 * girdi aynıdır ve sorgu girdinin metnine hiç düşmez. Diskte işaretli sorgu yalnız `pc-ad` defterinde, işaretli alan
 * yalnız `pc` defterinde durur; telefonun yolladığı hiçbir çerçevede ikisi de yoktur. Silince diskte ikisi de kalmaz.
 * (Ezber maddesinden sonrası: `EzberAramaSizintiTest`.)
 */
class PcAramaSizintiTest {
    @get:Rule
    val klasor = TemporaryFolder()

    private val SORGU_ISARETI = "qzxsorguisareti"
    private val ALAN_ISARETI = "qzxalanisareti"
    private val saat = SabitSaat(zaman("2026-03-12T21:00"))

    private fun ms(s: Int, d: Int = 0) = an("2026-03-12T%02d:%02d".format(s, d))

    private class Kurulum(val kok: File, val depo: DosyaGozlemDeposu, val servis: SahteGozlemServisi, val istemci: PcKanalIstemcisi)

    private fun kur(ad: String, siteler: Boolean): Kurulum {
        val kimlik = SahteKimlik()
        val servis = SahteGozlemServisi(kimlik.anahtar.public).also { kimlik.pcAcik = it.pcAcikDer }
        servis.saatMs = saat.simdi.toInstant().toEpochMilli()
        servis.pcAcik = true
        servis.siteler = siteler
        servis.yaz(PcHali(ms(8, 30), ms(18), PcHalTuru.IZLENDI))
        servis.yaz(PcDilimi(ms(9), ms(12), "editor.exe", "Editör", "uretkenlik"))
        servis.yaz(PcDilimi(ms(13), ms(14), "tarayici.exe", "Tarayıcı", "tarayici"))
        if (siteler) {
            servis.yaz(PcZiyareti(ms(13, 5), ms(13, 40), "$ALAN_ISARETI.example", 7))
            servis.yaz(PcAramasi(ms(13, 10), "google", "kek $SORGU_ISARETI tarifi"))
            servis.yaz(PcAramasi(ms(13, 20), "zz_motor", SORGU_ISARETI))
        }
        val kok = File(klasor.root, ad)
        val depo = DosyaGozlemDeposu(File(kok, "gozlem"))
        val ist = PcKanalIstemcisi(depo, kimlik, servis.acici, { servis.saatMs }, PcKanalAyarlari(yanitSuresiMs = 2_000))
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        return Kurulum(kok, depo, servis, ist)
    }

    private fun motor(depo: GozlemDeposu): GozlemMotoru {
        val kullanim = SahteKullanim()
        kullanim.olaylar.addAll(oturum("2026-03-12T07:05", "2026-03-12T07:25", "ornek.sohbet"))
        val ajanda = SahteAjanda()
        return GozlemMotoru(depo, GozlemKaynaklari(kullanim, SahteAdim(okuma = AdimOkumasi(1000, 3 * 3_600_000L, 5)), SahteSarj(), ajanda), saat)
            .also { it.topla() }
    }

    private fun ciktilar(m: GozlemMotoru): List<Any?> =
        listOf(m.kulis(), m.gun(GUN), m.gun(GUN.minusDays(1)), m.gecmis(), m.icgoruler(), m.gunSonuclari(), m.neYapiyordu(zaman("2026-03-12T13:15")))

    private fun isaretVar(s: String) = SORGU_ISARETI in s || ALAN_ISARETI in s

    @Test
    fun sorguVeAlanBaskaHicbirYereGitmez() {
        val ile = kur("ile", siteler = true)
        val siz = kur("siz", siteler = false)
        assertEquals("veri gerçekten geldi", 3, ile.istemci.defter.kayitlar(0, Long.MAX_VALUE / 4).count { it is PcAramasi || it is PcZiyareti })

        val mIle = motor(ile.depo)
        val mSiz = motor(siz.depo)
        assertTrue("PC hesaba giriyor (sınama boş değil)", mIle.pcCalisiyor())
        val a = ciktilar(mIle)
        assertEquals(ciktilar(mSiz), a)
        for (c in a) assertFalse(c.toString(), isaretVar(c.toString()))
        val ezberIle = EzberGozlem.girdi(mIle)
        val ezberSiz = EzberGozlem.girdi(mSiz)
        fun sade(g: EzberGirdisi) = g.copy(gunler = g.gunler.map { it.copy(kapsam = it.kapsam - Kaynak.PC, siteler = emptyMap(), aramalar = null) })
        assertEquals(sade(ezberSiz), sade(ezberIle))
        assertFalse(isaretVar(sade(ezberIle).toString()))
        assertFalse("sorgu girdinin metnine düşmez", SORGU_ISARETI in ezberIle.toString())
        // İşaretler gerçekten kendi yollarına ulaştı (sınama boş değil): sorgu sözcük olarak, alan site olarak.
        assertTrue(ezberIle.gunler.any { g -> g.aramalar?.sozcukler?.get(SORGU_ISARETI) == 2 })
        assertTrue(ezberIle.gunler.any { "$ALAN_ISARETI.example" in it.siteler })
        // Siteler okunmayan kurulumda PC kapsamı da yok: bilgisayar kullanımı Ezber'e bir şey öğretmez.
        assertTrue(ezberSiz.gunler.none { Kaynak.PC in it.kapsam || it.aramalar != null || it.siteler.isNotEmpty() })

        // Telefonun yolladığı hiçbir çerçeve.
        for (m in ile.servis.gelenler) assertFalse(m, isaretVar(m))

        // Disk: sorgu yalnız `pc-ad`, alan yalnız `pc` defterinde; tablolar, imleçler, önbellek temiz.
        val dosyalar = ile.kok.walkTopDown().filter { it.isFile }.toList()
        assertTrue(dosyalar.isNotEmpty())
        for (f in dosyalar) {
            val metin = f.readText(Charsets.UTF_8)
            val defter = f.parentFile?.name
            if (SORGU_ISARETI in metin) assertEquals(f.path, "pc-ad", defter)
            if (ALAN_ISARETI in metin) assertEquals(f.path, "pc", defter)
        }
        assertTrue(dosyalar.any { SORGU_ISARETI in it.readText(Charsets.UTF_8) })

        // "PC verisini sil": diskte iz kalmaz.
        ile.istemci.sil(SilKapsami.PC)
        for (f in ile.kok.walkTopDown().filter { it.isFile }) assertFalse(f.path, isaretVar(f.readText(Charsets.UTF_8)))
        assertFalse(ile.istemci.defter.adVar())
    }
}
