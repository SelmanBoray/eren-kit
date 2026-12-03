package dev.eren.ajanda.ezber

import dev.eren.ajanda.gozlem.BellekGozlemDeposu
import dev.eren.ajanda.gozlem.GozlemDeposu
import dev.eren.ajanda.gozlem.Kaynak
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** Ezber testlerinin sentetik verisi (gerçek ad yok). 5 Ocak 2026 Pazartesidir. */
val PZT: LocalDate = LocalDate.of(2026, 1, 5)
val DILIM: ZoneId = ZoneId.of("Europe/Istanbul")
val TAM: Map<Kaynak, Double> = Kaynak.entries.associateWith { 1.0 }

fun ezberGunu(
    tarih: LocalDate,
    tamamlandi: Boolean = true,
    kapsam: Map<Kaynak, Double> = TAM,
    ilkDokunus: Int? = null,
    uyku: EzberUyku? = null,
    isler: List<EzberIsi> = emptyList(),
    medya: List<EzberMedya> = emptyList(),
    olcumler: Map<String, Double> = emptyMap(),
    medyaAdsizDk: Int? = 0,
) = EzberGunu(tarih, tamamlandi, kapsam, ilkDokunus, uyku, isler, medya, olcumler, medyaAdsizDk)

/** [n] gün, [bas]'tan; her gün [f] ile. */
fun ezberGunleri(n: Int, bas: LocalDate = PZT, f: (LocalDate, Int) -> EzberGunu = { t, _ -> ezberGunu(t) }): List<EzberGunu> =
    (0 until n).map { f(bas.plusDays(it.toLong()), it) }

/** Üreticiyi son günün değerlendirmesiyle (unutma yok) çalıştırır. */
fun EzberUretici.son(gunler: List<EzberGunu>, asOf: LocalDate = gunler.last().tarih): List<Tutan> = uret(gunler, asOf) { null }

/**
 * Sahte depoyla kurulmuş motor: [gunler] bütün senaryodur; motor yalnız saatin gününe dekini görür, saatin günü
 * bitmemiştir.
 */
class EzberKurgusu(
    var gunler: List<EzberGunu> = emptyList(),
    var simdi: ZonedDateTime = PZT.atTime(21, 0).atZone(DILIM),
    val depo: GozlemDeposu = BellekGozlemDeposu(),
    var hamVeri: EzberHamVerisi = EzberHamVerisi.YOK,
    ureticiler: List<EzberUretici> = EzberUreticileri.VARSAYILAN,
) {
    var kaynakBasi: Map<Kaynak, LocalDate>? = null
    val bugun: LocalDate get() = simdi.toLocalDate()

    private fun gorunen(): List<EzberGunu> = gunler.filter { !it.tarih.isAfter(bugun) }.map { if (it.tarih == bugun) it.copy(tamamlandi = false) else it }

    private fun basi(): Map<Kaynak, LocalDate> = kaynakBasi ?: gunler.firstOrNull()?.let { g -> Kaynak.entries.associateWith { g.tarih } }.orEmpty()

    val motor = EzberMotoru(
        depo = depo,
        girdi = { EzberGirdisi(bugun, gorunen(), basi()) },
        kaynakBasi = { basi() },
        saat = { simdi },
        hamVeri = object : EzberHamVerisi {
            override fun nesneVerisi(tur: MaddeTuru, nesne: String?, sil: Boolean) = hamVeri.nesneVerisi(tur, nesne, sil)
            override fun kanitiSiler(tur: MaddeTuru) = hamVeri.kanitiSiler(tur)
        },
        ureticiler = ureticiler,
    )

    /** Saati [gun] gününün 21:00'ine alır. */
    fun gun(gun: LocalDate) {
        simdi = gun.atTime(21, 0).atZone(DILIM)
    }

    fun madde(anahtar: String): Madde? = motor.durum().let { d -> (d.maddeler + d.eskiler).firstOrNull { it.anahtar == anahtar } }
}
