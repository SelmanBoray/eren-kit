package dev.eren.ajanda.ekran.sahne.kulis

import dev.eren.ajanda.gozlem.GozlemMotoru
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekMedya
import dev.eren.ajanda.gozlem.OrnekSenaryo
import dev.eren.ajanda.gozlem.PcDefteri
import dev.eren.ajanda.gozlem.PcDilimi
import dev.eren.ajanda.gozlem.PcHalTuru
import dev.eren.ajanda.gozlem.PcHali
import dev.eren.ajanda.gozlem.PcKanalKaydi
import dev.eren.ajanda.gozlem.UzakKayit
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * Bilgisayarlı Kulis günleri (K5): motorun uydurma dolu günü (saat Perşembe 21:30) ve telefondaki bilgisayar defterine
 * yazılmış uydurma kayıtlar. Gerçek kullanım verisi değildir; uygulama adları uydurmadır.
 */
internal object PcGunOrnekleri {
    enum class Tur {
        /** Bugün sabahtan akşama bilinen: çalışma, öğle kilidi, akşam video, sonra kapalı. */
        DOLU,

        /** Gözlem dün başladı; bugün yalnız 16:00–19:00 biliniyor, öncesi ve sonrası bilinmiyor. */
        BILINMIYOR,

        /** [DOLU] ile aynı kayıtlar, ama bilgisayarın saati telefonla 8 dakika ayrı. */
        SAAT_UYUSMUYOR,
    }

    private val simdi: ZonedDateTime = OrnekGozlem.VARSAYILAN_SIMDI
    val bugun: LocalDate = simdi.toLocalDate()

    private fun ms(g: LocalDate, s: Int, d: Int = 0): Long = ZonedDateTime.of(g, LocalTime.of(s, d), simdi.zone).toInstant().toEpochMilli()

    private fun dun(): List<UzakKayit> {
        val g = bugun.minusDays(1)
        return listOf(
            PcHali(ms(g, 10), ms(g, 18), PcHalTuru.IZLENDI),
            PcDilimi(ms(g, 10, 5), ms(g, 12, 40), "editor.exe", "Editör", "uretkenlik"),
            PcDilimi(ms(g, 14), ms(g, 16, 20), "tablo.exe", "Tablo", "uretkenlik"),
        )
    }

    private fun doluBugun(): List<UzakKayit> {
        val g = bugun
        return listOf(
            PcHali(ms(g, 9, 30), ms(g, 12, 30), PcHalTuru.IZLENDI),
            PcHali(ms(g, 12, 30), ms(g, 13, 30), PcHalTuru.KILITLI),
            PcHali(ms(g, 13, 30), ms(g, 19), PcHalTuru.IZLENDI),
            PcHali(ms(g, 19), ms(g, 21, 30), PcHalTuru.KAPALI),
            PcDilimi(ms(g, 9, 40), ms(g, 11, 50), "editor.exe", "Editör", "uretkenlik"),
            PcDilimi(ms(g, 11, 50), ms(g, 12, 20), "tarayici.exe", "Tarayıcı", "tarayici"),
            PcDilimi(ms(g, 13, 35), ms(g, 16, 30), "editor.exe", "Editör", "uretkenlik"),
            PcDilimi(ms(g, 16, 30), ms(g, 17, 10), "sohbet.exe", "Masaüstü Sohbet", "sosyal"),
            PcDilimi(ms(g, 17, 15), ms(g, 18, 5), "oynatici.exe", "Oynatıcı", "video"),
        )
    }

    private fun yarimBugun(): List<UzakKayit> {
        val g = bugun
        return listOf(
            PcHali(ms(g, 16), ms(g, 19), PcHalTuru.IZLENDI),
            PcDilimi(ms(g, 16, 10), ms(g, 18, 30), "editor.exe", "Editör", "uretkenlik"),
        )
    }

    /** [medya] dolu verilirse Repertuvar da dolar (bilgisayarlı gün ve çalan medya birlikte). */
    fun motor(tur: Tur, medya: OrnekMedya = OrnekMedya.YOK): GozlemMotoru {
        val m = OrnekGozlem.motor(OrnekSenaryo.DOLU, simdi, medya)
        PcDefteri(m.depo).yaz(dun() + if (tur == Tur.BILINMIYOR) yarimBugun() else doluBugun())
        val fark = if (tur == Tur.SAAT_UYUSMUYOR) 8 * 60_000L else 2_000L
        m.depo.tabloYaz(PcKanalKaydi.TABLO, PcKanalKaydi.oku(m.depo).copy(pcAcik = true, saatFarkiMs = fark, sonBasariMs = 1).tablo())
        return m
    }

    fun hal(tur: Tur, medya: OrnekMedya = OrnekMedya.YOK): KulisHali = KulisEsleyici.yukle(MotorKulisKaynagi(motor(tur, medya), toplasin = false))

    fun sayfalar(tur: Tur): KulisSayfalari = (hal(tur) as KulisHali.Hazir).sayfalar
}
