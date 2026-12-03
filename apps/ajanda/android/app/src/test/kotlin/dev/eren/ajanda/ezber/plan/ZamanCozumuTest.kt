package dev.eren.ajanda.ezber.plan

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tarih çözümünün özellik sınamaları: her gün ve birçok saat için gece yarısı, ay ve yıl sonu, artık yıl,
 * 60 günlük ufuk ve yaz saati olmayan Türkiye saati.
 */
class ZamanCozumuTest {
    private val ist = ZoneId.of("Europe/Istanbul")
    private val taniyici = PlanTaniyici(ist)
    private val adlar = listOf("pazartesi", "salı", "çarşamba", "perşembe", "cuma", "cumartesi", "pazar")
    private val aylar = listOf("ocak", "şubat", "mart", "nisan", "mayıs", "haziran", "temmuz", "ağustos", "eylül",
        "ekim", "kasım", "aralık")

    private fun gunler(bas: LocalDate, son: LocalDate) = generateSequence(bas) { it.plusDays(1) }.takeWhile { !it.isAfter(son) }

    private fun kesinMi(metin: String, ref: ZonedDateTime): LocalDateTime? {
        val c = taniyici.coz(metin, ref.toInstant())
        val k = taniyici.karar(c, grup = false)
        return if (k.sinif == PlanSinifi.KESIN) c.secenekler.single() else null
    }

    @Test
    fun yarinHerGunVeSaatteErtesiGundur() {
        for (g in gunler(LocalDate.of(2026, 1, 1), LocalDate.of(2028, 12, 31))) {
            for (s in listOf(LocalTime.of(5, 0), LocalTime.of(9, 30), LocalTime.of(15, 0), LocalTime.of(23, 59))) {
                val ref = ZonedDateTime.of(g, s, ist)
                val an = kesinMi("tamam yarın 15:00'te görüşürüz", ref)
                assertEquals("ref $ref", LocalDateTime.of(g.plusDays(1), LocalTime.of(15, 0)), an)
                val fark = Duration.between(ref.toInstant(), an!!.atZone(ist).toInstant())
                assertTrue(fark > Duration.ZERO && fark <= Duration.ofHours(34))
            }
        }
    }

    @Test
    fun geceYarisindanSonraGoreliGunAsiraKesinDegil() {
        for (g in gunler(LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 31))) {
            for (s in listOf(LocalTime.MIDNIGHT, LocalTime.of(0, 40), LocalTime.of(2, 10), LocalTime.of(4, 59))) {
                val ref = ZonedDateTime.of(g, s, ist)
                for (metin in listOf("tamam yarın 15:00'te görüşürüz", "tamam bugün 15:00'te görüşürüz", "tamam bu akşam 9da görüşürüz")) {
                    assertNull("$metin @ $ref", kesinMi(metin, ref))
                    val c = taniyici.coz(metin, ref.toInstant())
                    assertTrue(Gerekce.GECE_YARISI in c.zamanEngelleri)
                }
                // Açık tarih gece yarısından etkilenmez.
                val hedef = g.plusDays(3)
                val metin = "tamam ${hedef.dayOfMonth} ${aylar[hedef.monthValue - 1]} 15:00'te görüşürüz"
                assertEquals(LocalDateTime.of(hedef, LocalTime.of(15, 0)), kesinMi(metin, ref))
            }
            // 05:00 ve sonrası olağan.
            assertEquals(LocalDateTime.of(g.plusDays(1), LocalTime.of(15, 0)),
                kesinMi("tamam yarın 15:00'te görüşürüz", ZonedDateTime.of(g, LocalTime.of(5, 0), ist)))
        }
    }

    @Test
    fun bugunGecmisSaatDuser() {
        for (g in gunler(LocalDate.of(2026, 12, 25), LocalDate.of(2027, 1, 5))) {
            assertEquals(LocalDateTime.of(g, LocalTime.of(15, 0)),
                kesinMi("tamam bugün 15:00'te görüşürüz", ZonedDateTime.of(g, LocalTime.of(14, 59), ist)))
            val c = taniyici.coz("tamam bugün 15:00'te görüşürüz", ZonedDateTime.of(g, LocalTime.of(15, 0), ist).toInstant())
            assertTrue(c.secenekler.isEmpty())
        }
    }

    @Test
    fun haftaGunuIlkSonrakiGundurAyniGunIkiSecenekli() {
        for (g in gunler(LocalDate.of(2026, 12, 1), LocalDate.of(2027, 3, 31))) {
            val ref = ZonedDateTime.of(g, LocalTime.of(10, 0), ist)
            for ((i, ad) in adlar.withIndex()) {
                val hedef = DayOfWeek.of(i + 1)
                val c = taniyici.coz("tamam $ad 15:00'te görüşürüz", ref.toInstant())
                if (hedef == g.dayOfWeek) {
                    assertTrue(Gerekce.BELIRSIZ_GUN in c.zamanEngelleri)
                    assertEquals(listOf(g, g.plusDays(7)).map { LocalDateTime.of(it, LocalTime.of(15, 0)) }, c.secenekler)
                } else {
                    val t = c.secenekler.single().toLocalDate()
                    assertEquals(hedef, t.dayOfWeek)
                    assertTrue(t.isAfter(g) && !t.isAfter(g.plusDays(6)))
                    assertTrue(c.zamanEngelleri.isEmpty())
                }
            }
        }
    }

    @Test
    fun haftayaYalnizIkiOkumaOrtusunceTekTarih() {
        for (g in gunler(LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 31))) {
            val ref = ZonedDateTime.of(g, LocalTime.of(10, 0), ist)
            for ((i, ad) in adlar.withIndex()) {
                val hedef = i + 1
                val c = taniyici.coz("tamam haftaya $ad 15:00'te görüşürüz", ref.toInstant())
                val gelecekHafta = g.with(DayOfWeek.MONDAY).plusWeeks(1).plusDays(i.toLong())
                if (hedef >= g.dayOfWeek.value) {
                    assertEquals(listOf(LocalDateTime.of(gelecekHafta, LocalTime.of(15, 0))), c.secenekler)
                    assertFalse(Gerekce.BELIRSIZ_GUN in c.zamanEngelleri)
                } else {
                    assertTrue(Gerekce.BELIRSIZ_GUN in c.zamanEngelleri)
                    assertEquals(2, c.secenekler.size)
                }
            }
        }
    }

    @Test
    fun ayAdiylaTarihAltmisGunUfkunaKadar() {
        for (g in gunler(LocalDate.of(2026, 11, 1), LocalDate.of(2027, 2, 28))) {
            val ref = ZonedDateTime.of(g, LocalTime.of(12, 0), ist)
            for (ileri in 1L..62L) {
                val h = g.plusDays(ileri)
                val metin = "tamam ${h.dayOfMonth} ${aylar[h.monthValue - 1]} 12:00'de görüşürüz"
                val an = kesinMi(metin, ref)
                if (ileri <= 60) assertEquals("$metin @ $g", LocalDateTime.of(h, LocalTime.NOON), an) else assertNull(an)
            }
        }
    }

    @Test
    fun yilSonuVeArtikYil() {
        val ref = ZonedDateTime.of(LocalDate.of(2026, 12, 31), LocalTime.of(20, 0), ist)
        assertEquals(LocalDateTime.of(2027, 1, 1, 13, 0), kesinMi("tamam yarın 13:00'te görüşürüz", ref))
        assertEquals(LocalDateTime.of(2027, 1, 2, 14, 0), kesinMi("tamam 2 ocak 14:00'te görüşürüz", ref))
        assertEquals(LocalDateTime.of(2027, 1, 2, 14, 0), kesinMi("tamam 2/1 saat 14:00'te görüşürüz", ref))
        assertEquals(LocalDateTime.of(2027, 1, 2, 14, 0), kesinMi("tamam 02.01.2027 saat 14:00'te görüşürüz", ref))
        // 2028 artık yıl; 2027 değil.
        assertEquals(LocalDateTime.of(2028, 2, 29, 15, 0),
            kesinMi("tamam 29 şubat 15:00'te görüşürüz", ZonedDateTime.of(LocalDate.of(2028, 2, 1), LocalTime.NOON, ist)))
        assertNull(kesinMi("tamam 29 şubat 15:00'te görüşürüz", ZonedDateTime.of(LocalDate.of(2027, 2, 1), LocalTime.NOON, ist)))
        assertEquals(LocalDateTime.of(2028, 3, 1, 15, 0),
            kesinMi("tamam yarın 15:00'te görüşürüz", ZonedDateTime.of(LocalDate.of(2028, 2, 29), LocalTime.NOON, ist)))
        assertEquals(LocalDateTime.of(2027, 3, 1, 15, 0),
            kesinMi("tamam yarın 15:00'te görüşürüz", ZonedDateTime.of(LocalDate.of(2027, 2, 28), LocalTime.NOON, ist)))
        // Geçmiş gün ve ay: gelecek yıla döner, ufuk dışında kalır.
        assertNull(kesinMi("tamam 2 aralık 15:00'te görüşürüz", ZonedDateTime.of(LocalDate.of(2026, 12, 3), LocalTime.NOON, ist)))
    }

    @Test
    fun turkiyeSaatiHerGunUcSaatIleride() {
        for (g in gunler(LocalDate.of(2026, 1, 1), LocalDate.of(2028, 12, 31))) {
            val ref = ZonedDateTime.of(g, LocalTime.of(10, 0), ist)
            val an = kesinMi("tamam yarın 15:00'te görüşürüz", ref)!!
            val anlik = an.atZone(ist).toInstant()
            assertEquals(an.toInstant(ZoneOffset.ofHours(3)), anlik)
        }
    }

    @Test
    fun yazSaatliDilimdeYerelSaatKorunur() {
        val berlin = ZoneId.of("Europe/Berlin")
        val t = PlanTaniyici(berlin)
        // 2027-03-28 02:30 Berlin'de yok (boşluk): java.time kuralı ileri kaydırır, tanıyıcı da aynı anı verir.
        val ref = ZonedDateTime.of(LocalDate.of(2027, 3, 27), LocalTime.of(12, 0), berlin)
        val c = t.coz("tamam yarın 02:30'da görüşürüz", ref.toInstant())
        val sec = c.secenekler.single()
        assertEquals(LocalDateTime.of(2027, 3, 28, 2, 30), sec)
        assertEquals(ZonedDateTime.of(sec, berlin).toInstant(), sec.atZone(berlin).toInstant())
        // Yaz saatine geçişten önce ve sonra yerel 15:00 korunur.
        for (g in gunler(LocalDate.of(2027, 3, 20), LocalDate.of(2027, 4, 5))) {
            val c2 = t.coz("tamam yarın 15:00'te görüşürüz", ZonedDateTime.of(g, LocalTime.NOON, berlin).toInstant())
            assertEquals(LocalTime.of(15, 0), c2.secenekler.single().toLocalTime())
        }
    }

    @Test
    fun saatOkumalari() {
        val ref = ZonedDateTime.of(LocalDate.of(2026, 12, 3), LocalTime.of(14, 0), ist)
        fun saat(metin: String) = taniyici.coz(metin, ref.toInstant()).saatler
        assertEquals(listOf(LocalTime.of(15, 0)), saat("yarın 3'te"))
        assertEquals(listOf(LocalTime.of(15, 0)), saat("yarın 3te"))
        assertEquals(listOf(LocalTime.of(15, 0)), saat("yarın saat üçte"))
        assertEquals(listOf(LocalTime.of(14, 30)), saat("yarın 2 buçukta"))
        assertEquals(listOf(LocalTime.of(17, 30)), saat("yarın beş buçukta"))
        assertEquals(listOf(LocalTime.of(15, 15)), saat("yarın 3ü çeyrek geçe"))
        assertEquals(listOf(LocalTime.of(15, 45)), saat("yarın 4e çeyrek kala"))
        assertEquals(listOf(LocalTime.of(8, 0), LocalTime.of(20, 0)), saat("yarın 8de"))
        assertEquals(listOf(LocalTime.of(20, 0)), saat("yarın akşam 8de"))
        assertEquals(listOf(LocalTime.of(8, 0)), saat("yarın sabah 8de"))
        assertEquals(listOf(LocalTime.of(13, 0)), saat("yarın öğlen 1de"))
        assertEquals(listOf(LocalTime.of(23, 0)), saat("yarın gece 11de"))
        assertEquals(listOf(LocalTime.of(9, 30)), saat("yarın 09:30'da"))
        assertEquals(listOf(LocalTime.of(23, 0)), saat("yarın akşam on birde"))
        assertEquals(listOf(LocalTime.of(12, 0)), saat("yarın 12de"))
        assertEquals(listOf(LocalTime.of(12, 30)), saat("yarın saat yarımda"))
        // Saat olmayanlar
        assertTrue(saat("birde yarın ekmek al").isEmpty())
        assertTrue(saat("kitap onda kalmış").isEmpty())
        assertTrue(saat("ikide bir arama").isEmpty())
        assertTrue(saat("yarın 3 buçuk saat yol var").isEmpty())
        assertTrue(saat("15.12 son gün").isEmpty())
        assertTrue(saat("1500 lira").isEmpty())
        // Çelişki
        val c = taniyici.coz("tamam yarın sabah 15:00'te görüşürüz", ref.toInstant())
        assertTrue(ZamanBayragi.CELISKI in c.bayraklar)
        assertNull(taniyici.karar(c, false).sinif)
    }
}
