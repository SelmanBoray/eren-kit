package dev.eren.ajanda.ekran.sahne.perde

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/** Perde özetinin saf kuralları: ne sayılır, hangi söz söylenir, sahne nasıl dizilir, eğriler. */
class PerdeOzetiTest {
    private fun ozet(g: dev.eren.ajanda.ekran.sahne.veri.BugunModeli, saat: LocalTime = AKSAM) = PerdeOzeti.kur(g, saat)

    @Test
    fun doluGun() {
        val o = ozet(Gunler.DOLU)
        assertEquals(PerdeTuru.DOLU, o.tur)
        assertEquals("Bugün 4 iş bitti.", o.baslik)
        assertEquals("2 iş yarına emanet; acelesi yok.", o.alt)
        assertEquals(listOf("Vitamin", "Kahve molası", "Kargo teslimi", "Akşam yürüyüşü"), o.oyuncular.map { it.baslik })
        assertEquals("Market alışverişi ve Su faturası", o.emanetMetni)
        assertEquals("Kitap iadesi · 11:00 ve 1 iş daha", o.yarinMetni)
        assertEquals(Dizilis(4, 0, 0), o.dizilis)
        assertTrue(o.alkislanir)
        assertEquals("Perşembe, 12 Mart", o.tarih)
    }

    @Test
    fun hepsiBittiIptalSahneyeCikmaz() {
        val o = ozet(Gunler.HEPSI)
        assertEquals(PerdeTuru.HEPSI_BITTI, o.tur)
        assertEquals("Bugün 3 iş bitti.", o.baslik)
        assertEquals("Yarına bir şey kalmadı. Alkış senin.", o.alt)
        assertFalse(o.oyuncular.any { it.anahtar == "iptal" })
        assertNull(o.emanetMetni)
        assertEquals("Arabayı yıkat · Öğleden sonra", o.yarinMetni)
    }

    /** Hiçbiri bitmedi: sayı söylenmez, suçlama yok; not ve önceki günlerden kalanlar emanete girmez. */
    @Test
    fun sakinGunSuclamaz() {
        val o = ozet(Gunler.SAKIN)
        assertEquals(PerdeTuru.SAKIN, o.tur)
        assertEquals("Bugün sahne sakindi.", o.baslik)
        assertFalse(o.baslik.contains("0"))
        assertEquals(3, o.emanetler.size)
        assertFalse(o.emanetler.any { it.anahtar == "not" || it.anahtar == "eski" })
        assertFalse(o.alkislanir)
        assertEquals(Dizilis(0, 0, 0), o.dizilis)
        assertEquals("Sahne boş; ortada tek bir lamba yanıyor.", o.sahneOkunusu)
    }

    @Test
    fun bosGun() {
        val o = ozet(Gunler.BOS)
        assertEquals(PerdeTuru.BOS, o.tur)
        assertEquals("Bugün sahne boştu.", o.baslik)
        assertEquals("Dinlenmek de oyunun parçası.", o.alt)
        assertNull(o.emanetMetni)
        assertNull(o.yarinMetni)
        assertEquals("Bugün sahne boştu. Dinlenmek de oyunun parçası.", o.okunus)
    }

    @Test
    fun kalabalikGunSiniriAsmaz() {
        val o = ozet(Gunler.KALABALIK)
        assertEquals(12, o.oyuncular.size)
        assertEquals(Dizilis(4, 3, 5), o.dizilis)
        assertEquals(7, o.sahnedekiler.size)
        assertEquals(PerdeOzeti.KADRO_SINIRI - 1, o.kadro.size)
        assertEquals(7, o.kadroFazlasi)
        assertEquals("Kitap oku, Çamaşırları katla, Telefonu şarja tak ve 2 iş daha", o.emanetMetni)
        // TalkBack okunuşu sahnede görünmeyenleri de sayar.
        assertTrue(o.sahneOkunusu.contains("Akşam yemeği"))
        assertTrue(o.sahneOkunusu.contains("Yıllık sağlık kontrolü için randevu formunu doldurup gönder"))
    }

    /** Başlık kullanıcı verisidir: olduğu gibi taşınır (kırpılmaz, küçültülmez). */
    @Test
    fun baslikOlduguGibi() {
        val g = perdeGunu(bitenler = listOf(is_("x", "  İLAÇ  al!! ", "ilac", bitti = true)))
        assertEquals("  İLAÇ  al!! ", ozet(g).oyuncular.single().baslik)
    }

    @Test
    fun adListesi() {
        assertEquals("", PerdeOzeti.adListesi(emptyList()))
        assertEquals("A", PerdeOzeti.adListesi(listOf("A")))
        assertEquals("A ve B", PerdeOzeti.adListesi(listOf("A", "B")))
        assertEquals("A, B ve C", PerdeOzeti.adListesi(listOf("A", "B", "C")))
        assertEquals("A, B, C ve 2 iş daha", PerdeOzeti.adListesi(listOf("A", "B", "C", "D", "E")))
    }

    @Test
    fun kapanisSozuSaateGore() {
        assertEquals("Günün kalanı senin.", PerdeOzeti.kapanisSozu(LocalTime.of(14, 0)))
        assertEquals("İyi akşamlar.", PerdeOzeti.kapanisSozu(LocalTime.of(17, 0)))
        assertEquals("İyi akşamlar.", PerdeOzeti.kapanisSozu(LocalTime.of(20, 59)))
        assertEquals("İyi geceler.", PerdeOzeti.kapanisSozu(LocalTime.of(21, 0)))
        assertEquals("İyi geceler.", PerdeOzeti.kapanisSozu(LocalTime.of(0, 30)))
        assertEquals("İyi geceler.", PerdeOzeti.kapanisSozu(LocalTime.of(4, 59)))
    }

    /** Fon haftanın gravürüdür: afişle aynı kural, renkli haftada komşu gri; hafta içinde değişmez, hep gri. */
    @Test
    fun fonHaftaninGriGravuru() {
        // 12 Mart 2026: ISO 11. hafta, afiş G5 (renkli) -> G4.
        assertEquals(4, ozet(Gunler.DOLU).fonNo)
        val pazartesi = LocalDate.of(2026, 3, 9)
        assertEquals(setOf(4), (0L..6L).map { PerdeOzeti.haftaninGravuru(pazartesi.plusDays(it)) }.toSet())
        // Ardışık yedi hafta: afiş 5, 6, 7, 1, 2, 3, 4 -> fon 4, 7, 7, 2, 2, 3, 4.
        assertEquals(listOf(4, 7, 7, 2, 2, 3, 4), (0L..6L).map { PerdeOzeti.haftaninGravuru(pazartesi.plusWeeks(it)) })
        val yil = (0L..370L).map { PerdeOzeti.haftaninGravuru(LocalDate.of(2026, 1, 1).plusDays(it)) }.toSet()
        assertEquals(PerdeOzeti.GRI_GRAVURLER.toSet(), yil)
    }

    @Test
    fun perdeVaktiAksamda() {
        assertFalse(perdeVakti(LocalTime.of(18, 59)))
        assertTrue(perdeVakti(LocalTime.of(19, 0)))
        assertTrue(perdeVakti(LocalTime.of(23, 59)))
        assertFalse(perdeVakti(LocalTime.of(0, 10)))
        assertTrue(perdeAcilabilir(Gunler.DOLU, LocalTime.of(20, 0)))
        assertFalse(perdeAcilabilir(Gunler.DOLU.copy(yuklendi = false), LocalTime.of(20, 0)))
        assertFalse(perdeAcilabilir(Gunler.DOLU.copy(gunOkunamadi = true), LocalTime.of(20, 0)))
    }

    @Test
    fun dizilis() {
        assertEquals(Dizilis(0, 0, 0), Dizilis.kur(0))
        assertEquals(Dizilis(1, 0, 0), Dizilis.kur(1))
        assertEquals(Dizilis(4, 0, 0), Dizilis.kur(4))
        assertEquals(Dizilis(3, 2, 0), Dizilis.kur(5))
        assertEquals(Dizilis(3, 3, 0), Dizilis.kur(6))
        assertEquals(Dizilis(4, 3, 0), Dizilis.kur(7))
        assertEquals(Dizilis(4, 3, 1), Dizilis.kur(8))
        assertEquals(Dizilis(4, 3, 93), Dizilis.kur(100))
    }

    /** Oyuncular yan perdelerin içinde ve saçağın altında kalır; üst üste binmez (aynı sırada). */
    @Test
    fun yerlesimSahneyeSigar() {
        for ((g, h) in listOf(360f to 359f, 320f to 261f, 411f to 420f, 600f to 300f)) {
            for (n in 1..12) {
                val d = Dizilis.kur(n)
                val y = SahneOlcusu.kur(g, h, 34f, d)
                val hepsi = y.yerler + listOfNotNull(y.fazla)
                assertEquals(d.on + d.arka, y.yerler.size)
                for (p in hepsi) {
                    val kenar = SahneOlcusu.KENAR
                    assertTrue("$g×$h n=$n $p sol", p.x >= kenar)
                    assertTrue("$g×$h n=$n $p sağ", p.sag <= g - kenar)
                    assertTrue("$g×$h n=$n $p üst", p.ust >= 34f + 20f)
                    assertTrue("$g×$h n=$n $p alt", p.alt <= h)
                    assertTrue("$g×$h n=$n $p boy", p.g > 20f)
                }
                for (sira in listOf(false, true)) {
                    val s = hepsi.filter { it.arka == sira }.sortedBy { it.x }
                    for ((a, b) in s.zipWithNext()) assertTrue("$g×$h n=$n çakışma", a.sag <= b.x + 0.01f)
                }
                // Selam dalgası soldan sağa: her oyuncunun ayrı sırası var.
                assertEquals(y.yerler.indices.toSet(), y.yerler.map { it.dalga }.toSet())
            }
        }
    }

    @Test
    fun egriler() {
        assertEquals(0f, girisEgrisi(0f), 1e-4f)
        assertEquals(1f, girisEgrisi(1f), 1e-4f)
        assertTrue("aşar", (1..99).maxOf { girisEgrisi(it / 100f) } > 1.03f)
        assertEquals(0f, selamEgrisi(0f), 0f)
        assertEquals(0f, selamEgrisi(1f), 0f)
        assertEquals(1f, selamEgrisi(0.4f), 1e-4f)
        assertTrue("doğrulurken hafif geri", (50..99).minOf { selamEgrisi(it / 100f) } < -0.05f)
        assertTrue((0..100).all { selamEgrisi(it / 100f) in -0.1f..1f })
        assertEquals(0f, ziplama(0f), 1e-4f)
        assertEquals(1f, ziplama(1f), 1e-4f)
    }

    @Test
    fun zamanCizelgesi() {
        assertEquals(0f, PerdeZamani.girisSuresi(0), 0f)
        assertEquals(PerdeZamani.GIRIS_MS + 3f * PerdeZamani.GIRIS_KADEME_MS, PerdeZamani.girisSuresi(4), 0f)
        // Saat sonundayken herkes yerinde ve dik.
        val son = PerdeZamani.selamSuresi(7)
        for (i in 0 until 7) {
            assertEquals(1f, PerdeZamani.giris(i, PerdeZamani.girisSuresi(7)), 0f)
            assertEquals(0f, selamEgrisi(PerdeZamani.selam(i, son)), 0f)
        }
    }
}
