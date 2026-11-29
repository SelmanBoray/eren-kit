package dev.eren.ajanda.gozlem

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Gözlem testlerinin ortak sahteleri ve kısa kurucuları (bütün veri uydurmadır). */

val IST: ZoneId = ZoneId.of("Europe/Istanbul")
val BERLIN: ZoneId = ZoneId.of("Europe/Berlin")
val GUN: LocalDate = LocalDate.of(2026, 3, 12)

/** "2026-03-12T08:30" -> an (ms). */
fun an(t: String, dilim: ZoneId = IST): Long = ZonedDateTime.of(LocalDateTime.parse(t), dilim).toInstant().toEpochMilli()

fun zaman(t: String, dilim: ZoneId = IST): ZonedDateTime = ZonedDateTime.of(LocalDateTime.parse(t), dilim)

fun saat(s: String): LocalTime = LocalTime.parse(s)

/** Kilit açmalı bir ekran oturumu: açılış, kilit açma, sırayla öne gelen paketler (eşit aralıkla), kapanış. */
fun oturum(bas: String, bit: String, vararg paketler: String, dilim: ZoneId = IST): List<EkranOlayi> {
    val b = an(bas, dilim)
    val s = an(bit, dilim)
    val l = ArrayList<EkranOlayi>()
    l.add(EkranOlayi(b, EkranOlayTuru.EKRAN_ACILDI))
    if (paketler.isNotEmpty()) l.add(EkranOlayi(b + 1000, EkranOlayTuru.KILIT_ACILDI))
    paketler.forEachIndexed { i, p -> l.add(EkranOlayi(b + 2000 + i * (s - b - 2000) / paketler.size, EkranOlayTuru.UYGULAMA, p)) }
    l.add(EkranOlayi(s, EkranOlayTuru.EKRAN_KAPANDI))
    return l
}

val UYGULAMALAR = mapOf(
    "ornek.sohbet" to UygulamaBilgisi("ornek.sohbet", "Sohbet", UygulamaTuru.MESAJ),
    "ornek.akis" to UygulamaBilgisi("ornek.akis", "Akış", UygulamaTuru.SOSYAL),
    "ornek.video" to UygulamaBilgisi("ornek.video", "Kısa Video", UygulamaTuru.VIDEO),
)

fun isi(
    id: String,
    gun: LocalDate? = GUN,
    saat: String? = null,
    durum: IsDurumu = IsDurumu.ACIK,
    tur: IsTuru = IsTuru.GOREV,
    baslik: String = "İş $id",
    guncelleme: Long = 0,
    ornek: String? = null,
    taslak: Boolean = false,
    tekrarli: Boolean = false,
) = AjandaIsi(id, ornek, baslik, tur, durum, gun, saat?.let(LocalTime::parse), taslak, guncelleme, tekrarli)

/** Gün hesabının girdisi; verilmeyen kaynak çalışmıyor sayılır. */
fun girdi(
    tarih: LocalDate = GUN,
    dilim: ZoneId = IST,
    simdi: Long = an("2026-03-14T12:00", dilim),
    ekran: List<EkranOlayi>? = null,
    ekranKapsam: Aralik? = Aralik(an("2026-03-10T00:00", dilim), simdi),
    adim: List<AdimOrnegi>? = null,
    adimKapsam: Aralik? = Aralik(an("2026-03-10T00:00", dilim), simdi),
    sarj: List<SarjOlayi>? = null,
    ajanda: AjandaVerisi? = null,
) = GunGirdisi(
    tarih = tarih,
    dilim = dilim,
    simdiMs = simdi,
    ekran = ekran?.let { KaynakVerisi(it.sortedBy { o -> o.anMs }, ekranKapsam) },
    uygulamalar = UYGULAMALAR,
    adim = adim?.let { KaynakVerisi(it, adimKapsam) },
    sarj = sarj?.let { KaynakVerisi(it, ekranKapsam) },
    ajanda = ajanda,
)

class SabitSaat(var simdi: ZonedDateTime) : () -> ZonedDateTime {
    override fun invoke(): ZonedDateTime = simdi
}

class SahteKullanim(var izinDurumu: IzinDurumu = IzinDurumu.VAR) : KullanimOkuyucu {
    val olaylar = ArrayList<EkranOlayi>()
    val sorgular = ArrayList<Pair<Long, Long>>()
    override fun izin() = izinDurumu
    override fun olaylar(basMs: Long, bitMs: Long): List<EkranOlayi> {
        sorgular.add(basMs to bitMs)
        return olaylar.filter { it.anMs in basMs..bitMs }
    }
    override fun uygulama(paket: String) = UYGULAMALAR[paket]
}

class SahteAdim(var izinDurumu: IzinDurumu = IzinDurumu.VAR, var okuma: AdimOkumasi? = null) : AdimOkuyucu {
    var okunma = 0
    override fun izin() = izinDurumu
    override fun oku(): AdimOkumasi? {
        okunma++
        return okuma
    }
}

class SahteSarj(var hal: SarjHali? = SarjHali(false, 50)) : SarjOkuyucu {
    override fun oku() = hal
}

class SahteAjanda : AjandaOkuyucu {
    val gunler = HashMap<LocalDate, List<AjandaIsi>>()
    var tum: List<AjandaIsi>? = emptyList()
    override fun gun(tarih: LocalDate) = gunler[tarih].orEmpty()
    override fun tumu() = tum
}

/** Testin gün özeti: verilmeyen alan bilinmiyor (`null`). */
fun ozet(
    tarih: LocalDate,
    tamamlandi: Boolean = true,
    ekranDk: Int? = null,
    adim: Int? = null,
    bitenIs: Int? = null,
    planliIs: Int? = null,
    kalanIs: Int? = null,
    ilkElAlma: String? = null,
    enUzunOdakDk: Int? = null,
    odakDk: Int? = null,
    uykuDk: Int? = null,
    kapsam: Map<Kaynak, Double> = mapOf(Kaynak.EKRAN to 1.0, Kaynak.ADIM to 1.0, Kaynak.AJANDA to 1.0),
    /** Gece yarısından dakika; 1440'ı aşarsa ertesi gün. */
    sonKullanimDk: Int? = null,
    saatliIs: Int? = null,
    vaktindeBiten: Int? = null,
    tarihsizBiten: Int? = null,
    aksamEkranDk: Int? = null,
    bitisDakikalari: List<Int> = emptyList(),
    saatliFarklar: List<SaatliFark> = emptyList(),
) = GunOzeti(
    aksamEkranDk = aksamEkranDk,
    bitisDakikalari = bitisDakikalari,
    saatliFarklar = saatliFarklar,
    saatliIs = saatliIs,
    vaktindeBiten = vaktindeBiten,
    tarihsizBiten = tarihsizBiten,
    tarih = tarih,
    tamamlandi = tamamlandi,
    kapsam = kapsam,
    ekranDk = ekranDk,
    elAlma = null,
    kilitAcma = null,
    ilkElAlma = ilkElAlma?.let { ZonedDateTime.of(tarih, LocalTime.parse(it), IST) },
    sonKullanim = sonKullanimDk?.let { tarih.atStartOfDay(IST).plusMinutes(it.toLong()) },
    enCokUygulamalar = emptyList(),
    turSureleri = emptyList(),
    odakDk = odakDk,
    enUzunOdakDk = enUzunOdakDk,
    odakSayisi = null,
    uyku = uykuDk?.let {
        val bit = ZonedDateTime.of(tarih, LocalTime.of(7, 0), IST).toInstant().toEpochMilli()
        UykuTahmini(bit - it * 60_000L, bit, Guven.ORTA, 0)
    },
    adim = adim,
    sarjDk = null,
    planliIs = planliIs,
    planliBiten = null,
    kalanIs = kalanIs,
    bitenIs = bitenIs,
    zamanindaBiten = null,
    gecBiten = null,
    ortalamaFarkDk = null,
    erteleme = null,
)
