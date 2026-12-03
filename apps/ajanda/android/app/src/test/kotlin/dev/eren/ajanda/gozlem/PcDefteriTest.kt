package dev.eren.ajanda.gozlem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** PC defteri: kimlikle tekilleştirme (dosya deposunda süreçler arası), adların kısa ömrü, silme sınırları. */
class PcDefteriTest {
    @get:Rule
    val klasor = TemporaryFolder()

    private val GUN = 86_400_000L
    private val T0 = 1_790_000_000_000L
    private val adli = PcDilimi(T0, T0 + 60_000, "firefox.exe", "Firefox", "video", site = "YouTube", baslik = "Gizli Video", sanatci = "Kanal")
    private val adsiz = PcDilimi(T0 + 60_000, T0 + 120_000, "code.exe", "Visual Studio Code", "uretkenlik", proje = "p")
    private val hal = PcHali(T0, T0 + 120_000, PcHalTuru.IZLENDI)
    private val commit = PcCommit(T0 + 30_000, "p", "1a2b3c4", ortak = true)
    private val sayac = HesapSayaci(HesapKaynagi.STEAM, "570", "Oyun", T0 + 10_000, 1234, T0 - GUN)

    @Test
    fun dosyaDeposundaKimlikleTekillesirVeAdlarBirlesir() {
        val kok = File(klasor.root, "gozlem")
        val hepsi = listOf(adli, adsiz, hal, commit, sayac)
        assertEquals(5, PcDefteri(DosyaGozlemDeposu(kok)).yaz(hepsi))
        // Yeni süreç (yeni depo nesnesi), aynı kayıtlar yeniden geliyor (kimlik değişimi sonrası baştan çekme).
        val d = PcDefteri(DosyaGozlemDeposu(kok))
        assertEquals(0, d.yaz(hepsi.reversed()))
        assertEquals(listOf(hal, adli, sayac, commit, adsiz).map { it.anahtar() }.toSet(), d.kayitlar(0, Long.MAX_VALUE / 4).map { it.anahtar() }.toSet())
        assertEquals(adli, d.kayitlar(T0, T0 + 1).first { it is PcDilimi })
        assertEquals(T0 - 0, d.ilkAn())
        // Ad 400 günlük defterde durmaz.
        val pcSatirlari = File(kok, "pc").listFiles()!!.joinToString { it.readText() }
        assertTrue("Gizli Video" !in pcSatirlari && "Kanal" !in pcSatirlari)
        assertTrue("Gizli Video" in File(kok, "pc-ad").listFiles()!!.joinToString { it.readText() })
    }

    @Test
    fun adlar90GundeGiderSureVeTurKalir() {
        val depo = BellekGozlemDeposu()
        val d = PcDefteri(depo)
        d.yaz(listOf(adli, adsiz))
        d.adlariBuda(T0 + 91 * GUN)
        val k = d.kayitlar(0, Long.MAX_VALUE / 4)
        assertEquals(listOf(adli.adsiz(), adsiz), k)
        assertNull((k.first() as PcDilimi).baslik)
        assertEquals(UygulamaTuru.VIDEO, (k.first() as PcDilimi).uygulamaTuru)
    }

    @Test
    fun telefonKaynaklarininSilinmesiPcDefterineDokunmaz() {
        val depo = BellekGozlemDeposu()
        val d = PcDefteri(depo)
        d.yaz(listOf(adli, hal, sayac))
        for (k in Kaynak.entries) depo.sil(k)
        assertEquals(3, d.kayitlar(0, Long.MAX_VALUE / 4).size)
        d.sil(SilKapsami.PC)
        assertEquals(listOf(sayac), d.kayitlar(0, Long.MAX_VALUE / 4))
        d.sil(SilKapsami.HEPSI)
        assertTrue(d.kayitlar(0, Long.MAX_VALUE / 4).isEmpty())
    }

    @Test
    fun kanalKaydiTablodanGeriOkunur() {
        val h = PcKanalKaydi(
            cihaz = "aj-1", gunlukId = "0f1e2d3c4b5a6978", imlec = 41, sonDenemeMs = 5, sonBasariMs = 4,
            sonHata = PcKanalHatasi.ULASILAMADI, saatFarkiMs = -7, sonPcSaatiMs = 9, sonVeriMs = 8, pcAcik = true,
            pcBasliklar = false, durmusAdayVeriMs = 1, durmusAdayPcMs = 2, ayar = PcAyari(false, null), ayarNo = 3,
            sil = SilKapsami.HEPSI, silNo = 2, nesil = 6,
        )
        assertEquals(h, PcKanalKaydi.tablodan(h.tablo()))
        assertEquals(PcKanalKaydi(), PcKanalKaydi.tablodan(emptyMap()))
    }
}
