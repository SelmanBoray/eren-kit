package dev.eren.ajanda.gozlem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Mesajlaşma uygulamalarının sesli mesajları çalan medya kaynağına girmez (kullanıcı kararı; gözden geçirme bulgu 4):
 * bu uygulamaların oynatıcısı medya oturumu açar ve başlığa kişi ya da sohbet adını koyar; o adlar "video ve müzik adı"
 * diye saklanmamalı, süresi de dinleme sayılmamalı.
 */
class MedyaElemeTest {
    private val depo = BellekGozlemDeposu()
    private val kayit = GozlemKayitlari(depo)
    private val saat = SabitSaat(zaman("2026-03-12T12:00"))
    private val bagli = an("2026-03-12T08:00")
    private val hepsi = Long.MAX_VALUE / 4

    /** Türleri bilen okuyucu: "ornek.sohbet" mesajlaşma, "ornek.akis" sosyal, "ornek.muzik" müzik. */
    private val okuyucu = object : MedyaOkuyucu {
        override fun izin() = IzinDurumu.VAR
        override fun bagliBeri(): Long? = bagli
        override fun uygulama(paket: String) = UYGULAMALAR[paket] ?: MEDYA_UYGULAMALARI[paket]
    }
    private val motor = GozlemMotoru(depo, GozlemKaynaklari(medya = okuyucu), saat)

    private fun bas(t: String, no: String, paket: String, baslik: String?, sanatci: String? = null) =
        MedyaOlayi(an(t), MedyaOlayTuru.BASLADI, no, paket, baslik, sanatci)

    private fun bit(t: String, no: String) = MedyaOlayi(an(t), MedyaOlayTuru.BITTI, no)

    @Test
    fun mesajlasmaUygulamasininSesliMesajiKaydedilmez() {
        motor.medyaOlaylari(
            listOf(
                // Sesli mesaj: başlıkta kişi adı, sonradan gelen "sanatçı"da sohbet adı.
                bas("2026-03-12T11:00", "m1", "ornek.sohbet", "Ayşe Teyze"),
                MedyaOlayi(an("2026-03-12T11:01"), MedyaOlayTuru.AD, "m1", null, "Ayşe Teyze", "Aile Grubu", 300_000),
                bit("2026-03-12T11:05", "m1"),
                // Öteki türler eskisi gibi: müzik ve sosyal uygulamadaki video.
                bas("2026-03-12T11:10", "p1", "ornek.muzik", "Gece Treni", "Kıyı"),
                bit("2026-03-12T11:40", "p1"),
                bas("2026-03-12T11:45", "a1", "ornek.akis", "Kısa Klip"),
                bit("2026-03-12T11:50", "a1"),
            ),
            bagli,
        )

        // Depoda: ne süresi (olay defteri), ne adı (ad defteri), ne uygulaması (tablo).
        assertEquals(setOf("p1", "a1"), kayit.medya(0, hepsi).map { it.oturum }.toSet())
        assertEquals(setOf("ornek.muzik", "ornek.akis"), kayit.medya(0, hepsi).mapNotNull { it.paket }.toSet())
        assertEquals(setOf("Gece Treni", "Kısa Klip"), kayit.medyaAdlari(0, hepsi).mapNotNull { it.baslik }.toSet())
        for (d in listOf(Defter.MEDYA, Defter.MEDYA_AD)) {
            assertTrue("${d.anahtar} defterinde sohbetten iz var", depo.oku(d, 0, hepsi).none { "Ayşe" in it.govde || "Aile" in it.govde || "sohbet" in it.govde })
        }
        assertFalse("ornek.sohbet" in kayit.medyaUygulamalari())

        // Hesapta: halka, günün dakikası ve kaynak satırının dökümü onu saymaz.
        val g = motor.gun()
        assertEquals(listOf("ornek.muzik", "ornek.akis"), g.halka.medya.map { it.paket })
        assertEquals(30 + 5, g.ozet.medyaDk)
        assertEquals(listOf("Akış", "Müzik"), motor.kaynaklar().first { it.kaynak == Kaynak.MEDYA }.medya!!.uygulamalar.map { it.ad }.sorted())
        // Eleme kapsamı bozmaz: dinleyici o sırada bağlıydı ve gözlüyordu; orada video ya da müzik çalmadı.
        assertTrue(g.halka.gozlendi(Kaynak.MEDYA, an("2026-03-12T11:02")))
        assertEquals(listOf(Aralik(bagli, an("2026-03-12T12:00"))), kayit.imlec(Kaynak.MEDYA).kapsam)
    }

    /** Yalnız sesli mesaj çalan bir yoklama da kapsamı uzatır (dinleyici yaşıyor); yazılacak olay kalmaz. */
    @Test
    fun yalnizSesliMesajGelenCagriKapsamiUzatirOlayYazmaz() {
        saat.simdi = zaman("2026-03-12T11:05")
        motor.medyaOlaylari(listOf(bas("2026-03-12T11:00", "m1", "ornek.sohbet", "Ayşe Teyze"), bit("2026-03-12T11:05", "m1")), bagli)
        assertTrue(kayit.medya(0, hepsi).isEmpty())
        assertTrue(kayit.medyaAdlari(0, hepsi).isEmpty())
        assertEquals(listOf(Aralik(bagli, an("2026-03-12T11:05"))), kayit.imlec(Kaynak.MEDYA).kapsam)
        assertEquals("gözlendi, video ya da müzik çalmadı", 0, motor.gun().ozet.medyaDk)
    }

    /** Daha önce (eleme yokken) yazılmış mesajlaşma kaydı hesapta ve ekranda görünmez. */
    @Test
    fun oncedenYazilmisMesajlasmaKaydiGosterilmez() {
        kayit.medyaYaz(
            listOf(
                bas("2026-03-12T10:00", "e1", "ornek.sohbet", "Eski Kişi", "Eski Sohbet"),
                bit("2026-03-12T10:10", "e1"),
                bas("2026-03-12T10:30", "e2", "ornek.muzik", "Gece Treni"),
                bit("2026-03-12T10:40", "e2"),
            ),
            adlar = true,
        )
        kayit.medyaUygulamaYaz(listOf(UYGULAMALAR.getValue("ornek.sohbet"), MEDYA_UYGULAMALARI.getValue("ornek.muzik")))
        motor.topla()
        val g = motor.gun()
        assertEquals(listOf("Gece Treni"), g.halka.medya.map { it.baslik })
        assertEquals(10, g.ozet.medyaDk)
        assertEquals(listOf("Müzik"), motor.kaynaklar().first { it.kaynak == Kaynak.MEDYA }.medya!!.uygulamalar.map { it.ad })
    }
}
