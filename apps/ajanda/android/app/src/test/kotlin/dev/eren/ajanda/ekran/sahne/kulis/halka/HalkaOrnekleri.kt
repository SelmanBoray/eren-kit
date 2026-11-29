package dev.eren.ajanda.ekran.sahne.kulis.halka

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Halka testlerinin uydurma günleri (gerçek kullanım verisi değildir; uygulama ve iş adları uydurmadır). */
internal object HalkaOrnekleri {
    val TR: ZoneId = ZoneId.of("Europe/Istanbul")
    val GUN: LocalDate = LocalDate.of(2026, 3, 12)

    /** "14:32" → gün dakikası (yaz saati olmayan günde). */
    fun d(s: String): Double = LocalTime.parse(s).toSecondOfDay() / 60.0

    private fun dilim(bas: String, bit: String, g: HalkaGrubu, paket: String?, ad: String?) = HalkaDilimi(d(bas), d(bit), g, paket, ad)

    private val ADIM = intArrayOf(0, 0, 0, 0, 0, 0, 0, 120, 640, 310, 220, 180, 900, 1450, 260, 380, 520, 1800, 4210, 2100, 640, 300, 90, 0)

    /** Kapanmış dolu bir gün: ekran, iki uyku (önceki geceden gelen ve gece yarısını aşan), şarj, işler, adım. */
    fun dolu(): HalkaGunu = HalkaGunu(
        tarih = GUN,
        dilim = TR,
        simdiDk = null,
        ekranIzni = true,
        ekranKapsamlar = listOf(HalkaAraligi(0.0, 1440.0)),
        ekran = listOf(
            dilim("07:52", "08:20", HalkaGrubu.SOSYAL, "ornek.sohbet", "Sohbet"),
            dilim("08:20", "08:35", HalkaGrubu.OKU, "ornek.gazete", "Gazete"),
            dilim("09:12", "09:40", HalkaGrubu.SOSYAL, "ornek.akis", "Akış"),
            dilim("10:05", "10:07", HalkaGrubu.DIGER, null, null),
            dilim("11:30", "11:33", HalkaGrubu.IZLE, "ornek.muzik", "Müzik"),
            dilim("12:40", "13:25", HalkaGrubu.IZLE, "ornek.video", "Kısa Video"),
            dilim("14:05", "15:40", HalkaGrubu.SOSYAL, "ornek.akis", "Akış"),
            dilim("15:40", "15:52", HalkaGrubu.OKU, "ornek.tarayici", "Tarayıcı"),
            dilim("17:10", "17:14", HalkaGrubu.DIGER, "ornek.baslatici", "Ana ekran"),
            dilim("18:30", "19:05", HalkaGrubu.OKU, "dev.eren.ajanda", "Ajanda"),
            dilim("20:15", "21:20", HalkaGrubu.IZLE, "ornek.video", "Kısa Video"),
            dilim("21:40", "22:30", HalkaGrubu.SOSYAL, "ornek.sohbet", "Sohbet"),
            dilim("22:31", "22:40", HalkaGrubu.SOSYAL, "ornek.akis", "Akış"),
            dilim("22:50", "23:10", HalkaGrubu.OKU, "ornek.gazete", "Gazete"),
        ),
        uykular = listOf(HalkaAraligi(d("00:40") - 0.0, d("07:50")), HalkaAraligi(d("23:30"), 1440 + d("06:55"))),
        sarj = listOf(HalkaAraligi(d("00:50"), d("06:30")), HalkaAraligi(d("13:00"), d("13:40"))),
        isler = listOf(
            HalkaIsi("1", "Su faturası", bitisDk = d("09:20"), planDk = d("09:00")),
            HalkaIsi("3", "Bitki sulama", bitisDk = d("11:05")),
            HalkaIsi("4", "Market alışverişi", bitisDk = d("11:12"), planDk = d("11:00")),
            HalkaIsi("2", "Kargo teslimi", bitisDk = d("14:40"), planDk = d("14:00")),
            HalkaIsi("5", "Rapor taslağı", planDk = d("16:30"), bitti = false),
            HalkaIsi("6", "Akşam yürüyüşü", bitisDk = d("19:40"), planDk = d("19:30"), kesin = false),
        ),
        adimlar = (0 until 24).map { h -> HalkaAdimi(h * 60.0, (h + 1) * 60.0, ADIM[h]) },
    )

    /** Aynı günün [simdi]'de kesilmiş hâli (bugün, gün sürüyor). */
    fun bugun(simdi: String = "14:32"): HalkaGunu {
        val s = d(simdi)
        val g = dolu()
        fun kes(a: HalkaAraligi) = if (a.basDk >= s) null else a.copy(bitDk = minOf(a.bitDk, s))
        return g.copy(
            simdiDk = s,
            ekranKapsamlar = listOf(HalkaAraligi(0.0, s)),
            ekran = g.ekran.filter { it.basDk < s }.map { it.copy(bitDk = minOf(it.bitDk, s)) },
            uykular = g.uykular.mapNotNull(::kes),
            sarj = g.sarj.mapNotNull(::kes),
            isler = g.isler.map { if ((it.bitisDk ?: 0.0) > s) it.copy(bitisDk = null, bitti = false) else it },
            adimlar = g.adimlar.mapNotNull { a -> if (a.basDk >= s) null else a },
        )
    }

    /** Telefon kullanımı izni yok: yalnız ajanda ve adım. */
    fun izinYok(): HalkaGunu = dolu().copy(ekranIzni = false, ekranKapsamlar = emptyList(), ekran = emptyList(), uykular = emptyList())
}
