package dev.eren.ajanda.gozlem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Düşmanca inceleme sertleştirmesi (Z10): sürüm düşürme ve saklama sınırları.
 *
 * - Sürüm 2'yi kimlik doğrulanmış bir bağlantıda bir kez konuşmuş PC'ye karşı kimlikten önceki ret (yoldaki biri ya da
 *   geri alınmış servis) sürüm 1'e düşürmez: düşmek sitelerin "servis tanımıyor" diye yanlış söylenmesine ve kayıtların
 *   telefona hiç gelmemesine yol açardı. Kuyruktaki istek kalır.
 * - Telefon saatinden bir günden çok ileride ya da 90 günden eski arama saklanmaz (90 günlük budama ileri tarihli
 *   satırı hiç silmezdi); ileri tarihli ziyaret de saklanmaz. İmleç yine ilerler (bilerek atılan kayıt).
 */
@Suppress("UNCHECKED_CAST")
class PcKanalSurumSertlikTest {
    private val kimlik = SahteKimlik()
    private val servis = SahteGozlemServisi(kimlik.anahtar.public).also { kimlik.pcAcik = it.pcAcikDer }
    private val depo = BellekGozlemDeposu()
    private val simdi = servis.saatMs
    private val GUN = 86_400_000L

    private fun istemci() = PcKanalIstemcisi(depo, kimlik, servis.acici, { simdi }, PcKanalAyarlari(yanitSuresiMs = 2_000))
    private fun gelen() = servis.gelenler.map { KanalJson.oku(it) as Map<String, Any?> }
    private fun hellolar() = gelen().filter { it["type"] == "hello" }.map { it["v"] }

    @Test
    fun surum2GorulmusPcyeKarsiRetSurumDusurmez() {
        servis.pcAcik = true
        servis.siteler = true
        val ist = istemci()
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        assertEquals(true, ist.durum().sitelerDestekli)
        ist.ayarIste(acik = true, siteler = false)

        // Yoldaki biri `hello{v:2}`'ye `protokol_uyumsuz` yollar (ya da servis geri alındı): sürüm 1 denenmez.
        servis.surumler = setOf(1L)
        servis.gelenler.clear()
        assertEquals(CekmeSonucu.Basarisiz(PcKanalHatasi.SERVIS_ESKI), ist.cek())
        assertEquals("tek bağlantı, sürüm 2", listOf(2L), hellolar())
        assertFalse(gelen().any { it["type"] == "ayar" || it["type"] == "iste" })
        assertEquals("kapatma isteği düşmedi", PcAyari(true, null, false), ist.durum().bekleyenAyar)
        assertEquals("servis hâlâ siteleri tanıyor sayılır", true, ist.durum().sitelerDestekli)
        assertTrue(servis.siteler)

        // Ret kalkınca istek gider.
        servis.surumler = setOf(1L, 2L)
        servis.gelenler.clear()
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        assertEquals(false, gelen().single { it["type"] == "ayar" }["siteler"])
        assertFalse(servis.siteler)
    }

    @Test
    fun hicSurum2GormemisPcdeDusmeKaliciDegil() {
        servis.surumler = setOf(1L)
        val ist = istemci()
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        assertEquals(listOf(2L, 1L), hellolar())
        assertEquals(false, ist.durum().sitelerDestekli)
        // Sonraki çekme yine önce sürüm 2'yi dener (servis güncellenmiş olabilir).
        servis.surumler = setOf(1L, 2L)
        servis.gelenler.clear()
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        assertEquals(listOf(2L), hellolar())
        assertEquals(true, ist.durum().sitelerDestekli)
    }

    @Test
    fun ileriYaDaEskiTarihliAramaSaklanmaz() {
        servis.siteler = true
        val gecerli = PcAramasi(simdi - 3_600_000L, "google", "gecerli sorgu")
        servis.yaz(PcAramasi(simdi + 2 * GUN, "google", "ileri tarihli sorgu"))
        servis.yaz(PcAramasi(simdi - 91 * GUN, "google", "eski sorgu"))
        servis.yaz(gecerli)
        servis.yaz(PcZiyareti(simdi + 2 * GUN, simdi + 2 * GUN, "ileri.example", 1))
        servis.yaz(PcZiyareti(simdi - 2 * GUN, simdi - 2 * GUN + 10, "dun.example", 1))
        val ist = istemci()
        assertTrue(ist.cek() is CekmeSonucu.Tamam)
        val hepsi = ist.defter.kayitlar(Long.MIN_VALUE / 4, Long.MAX_VALUE / 4)
        assertEquals(listOf(PcZiyareti(simdi - 2 * GUN, simdi - 2 * GUN + 10, "dun.example", 1), gecerli), hepsi)
        val ham = depo.oku(Defter.PC_AD, Long.MIN_VALUE / 4, Long.MAX_VALUE / 4) + depo.oku(Defter.PC, Long.MIN_VALUE / 4, Long.MAX_VALUE / 4)
        assertTrue(ham.none { "ileri" in it.govde || "eski sorgu" in it.govde })
        // Bilerek atılan kayıt da teslim alınmıştır: imleç sonuna kadar ilerler, takılma yok.
        assertEquals(servis.sonSira, PcKanalKaydi.oku(depo).imlec)
    }
}
