package dev.eren.ajanda.ezber.plan

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Zaman ifadesi başkasının sözüdür ve fişte, kayıtta görünür (EZBER.md §4.8): yalnız zaman parçalarını, tek satır ve
 * görünür karakterlerle taşır. Aralığın içine boşluk yerine giren satır ayırıcı, geniş boşluk, emoji ya da yarım
 * vekil karakter ifadeye geçmez. İletiler uydurmadır.
 */
class IfadeTemizligiTest {
    private val ist = ZoneId.of("Europe/Istanbul")
    private val an: Instant = LocalDateTime.of(2026, 12, 3, 14, 0).atZone(ist).toInstant()
    private val t = PlanTaniyici(ist)

    private fun temizMi(s: String) = s.all { c ->
        !Character.isSurrogate(c) && !Character.isISOControl(c) && Character.getType(c) != Character.FORMAT.toInt() &&
            (c == ' ' || !(Character.isWhitespace(c) || Character.isSpaceChar(c)))
    }

    @Test
    fun satirAyiriciVeGenisBoslukGecmez() {
        val i = t.coz("tamam yarın saat 　  3'te görüşürüz", an).ifade
        assertTrue(i, temizMi(i))
        assertEquals("yarın saat 3'te", i)
    }

    @Test
    fun emojiAraligaGirmez() {
        val i = t.coz("tamam yarın saat😈😈😈 3'te görüşürüz", an).ifade
        assertTrue(i, temizMi(i))
        assertTrue(i, i.contains("3'te"))
    }

    @Test
    fun kirpilincaYarimVekilKalmaz() {
        val emoji = "😈".repeat(30)
        val i = t.coz("tamam yarın saat$emoji 3'te görüşürüz", an).ifade
        assertTrue(i, temizMi(i))
        assertTrue(i, i.length <= 40)
    }
}
