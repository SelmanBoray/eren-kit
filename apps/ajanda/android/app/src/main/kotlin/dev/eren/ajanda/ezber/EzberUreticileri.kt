package dev.eren.ajanda.ezber

import dev.eren.ajanda.gozlem.Icgoruler
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.TurkceMetin
import dev.eren.ajanda.gozlem.UygulamaTuru
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Bir değerlendirme gününde eşiği geçen madde (üreticinin çıktısı). Kalıcı değildir; [EzberMotoru] son hesabı bu
 * biçimde saklar ve cümleyi her okumada [EzberUretici.cumle] ile yeniden kurar.
 *
 * @property degerler cümlenin parçaları (yalnız dize; şablonun girdisi). `"ad"` anahtarı adlı nesnedir: kullanıcı
 *   "Düzelt" dediyse motor onu kullanıcının adıyla değiştirir.
 * @property kaynak ortak koşulun (en az [EzberHesabi.EN_AZ_GUN] gözlenen gün) ve silinen veri denetiminin kaynağı.
 */
data class Tutan(
    val anahtar: String,
    val tur: MaddeTuru,
    val kaynak: Kaynak,
    val dayanak: Dayanak,
    val degerler: Map<String, String>,
    val cetele: List<Boolean> = emptyList(),
    val nesneAdi: String? = null,
) {
    /** [MaddeTuru.hassas] türde anahtar ve değerler (arama sözcüğü) yazılmaz: günlüğe ve hata iletisine düşmesin. */
    override fun toString(): String = if (!tur.hassas) {
        "Tutan(anahtar=$anahtar, tur=$tur, kaynak=$kaynak, dayanak=$dayanak, degerler=$degerler, cetele=$cetele, nesneAdi=$nesneAdi)"
    } else {
        "Tutan(anahtar=<${tur.kod}>, tur=$tur, kaynak=$kaynak, dayanak=$dayanak, degerler=<${degerler.size}>)"
    }
}

/**
 * Bir sinyalden madde üreten kural kümesi. Yeni bir sinyal (yer, bildirim, site …) bunu uygular ve
 * [EzberUreticileri.VARSAYILAN]'a eklenir; motorun geri kalanı (yaşam döngüsü, işaretler, unutma, saklama) değişmez.
 *
 * Sözleşme:
 * - [uret] saftır ve belirlenimcidir; [gunler] eskiden yeniye ve hiçbiri [asOf]'tan sonra değildir.
 * - Eşik yalnız gözlenen günlerle hesaplanır ([EzberGunu.gozlendi]); gözlenmeyen gün paydaya girmez.
 * - `ilkGun(anahtar)` `null` değilse o anahtarın hesabına yalnız o gün ve sonrası girer (kullanıcı unuttu: eski kanıt
 *   bir daha kullanılmaz). Motor ayrıca dayanağı o günden önce başlayan her sonucu atar.
 * - [cumle] yalnız [Tutan.degerler] ve [Tutan.dayanak]'tan kurar; [EzberSesi.YASAK] sözleri hiçbir koşulda geçmez.
 *   Adlı nesne (kanal, iş başlığı) [EzberSesi.ad] ile temizlenir ve cümlede “…” içinde durur: ad kullanıcının ya da
 *   gözlemin sözüdür, yasak listesinden muaftır ("Fazla Mesai" adlı bir kanal olabilir); şablonun kendi sözü muaf
 *   değildir. Motor yasak söz taşıyan cümleyi göstermez.
 */
interface EzberUretici {
    val turler: Set<MaddeTuru>

    /** Bugünden geriye her gün bir değerlendirme günüdür (0: yalnız bugün). Maddenin solması ve ilk günü buradan. */
    val geriBakisGun: Int

    /** Bir değerlendirmenin geriye baktığı gün (girdinin [geriBakisGun]'ün de gerisine uzanması gereken kadar). */
    val pencereGun: Int

    fun uret(gunler: List<EzberGunu>, asOf: LocalDate, ilkGun: (String) -> LocalDate?): List<Tutan>

    /** Maddenin cümlesi; [gecmis] doğruysa madde soluyor ya da eski (geçmiş zaman). */
    fun cumle(t: Tutan, gecmis: Boolean): String

    /** [cumle], hesabın günüyle ([bugun]): tarih söyleyen şablon başka yıldaki tarihe yılı ekler. Motor bunu çağırır. */
    fun cumle(t: Tutan, gecmis: Boolean, bugun: LocalDate): String = cumle(t, gecmis)

    /** [MaddeTuru.hassas] türde cümlenin hassas sözü taşımayan hâli ([Madde.ortuluCumle]); öteki türlerde `null`. */
    fun ortuluCumle(t: Tutan, gecmis: Boolean, bugun: LocalDate): String? = null

    /**
     * Aynı anahtarın daha eski bir değerlendirme günündeki sonucu ([eski]) bugünkü cümlenin ([yeni]) olgusunu mu
     * söylüyordu. Değilse "… beri" o güne uzanmaz ve o cümleye verilmiş "Doğru" bugünkünde görünmez. Varsayılan: evet
     * (anahtar olguyu belirler: iş, gün, dilim; kanal). Değeri anahtarda olmayan tür (ritim saati) kendisi karar verir.
     */
    fun ayniSoz(yeni: Tutan, eski: Tutan): Boolean = true
}

object EzberUreticileri {
    /** Var olan kaynaklardan; bilgisayarın siteleri ve aramaları `PcIlgiUreticileri.kt`'de. */
    val VARSAYILAN: List<EzberUretici> =
        listOf(RutinIsUretici, IlgiMedyaUretici, IlgiSiteUretici, IlgiAramaUretici, RitimUretici, DegisimUretici, KonusmaUretici)
}

private val TR = Locale.forLanguageTag("tr")

private fun medyan(l: List<Int>): Double = Icgoruler.medyan(l.map { it.toDouble() })

private fun yuvarla15(x: Double): Int = (x / 15).roundToInt() * 15

/** Yüzde 75 kuralı: "genelde" yalnız bu oranda ve üstünde (EZBER.md §2.2). */
internal fun genelde(tutan: Int, gozlenen: Int): Boolean = gozlenen > 0 && tutan * 4 >= gozlenen * 3

// =================================================================================================================
// rutin.is
// =================================================================================================================

/**
 * `rutin.is` (EZBER.md §2.2): aynı başlıklı iş, aynı hafta gününün aynı gün diliminde biter. Birim gözlenen hafta
 * günüdür: son [PENCERE_HAFTA] haftada o hafta günü ajanda gözlenmişse sayılır. Eşik: en az [EN_AZ_HAFTA] gözlenen
 * hafta, en az [EN_AZ_TUTAN] tutan ve tutanlar gözlenenlerin en az dörtte üçü. Yalnız bitiş anı kesin bilinen işler.
 * 00:00–04:59 arası bitiş önceki günün gecesine yazılır ("Cuma geceleri"). Gece dilimi ertesi sabah biter: bir gün
 * gece dilimi için ancak ertesi gün de bitip gözlendiyse sayılır (gece yarısından sonraki hesap, süren geceyi kaçırma
 * saymasın).
 */
object RutinIsUretici : EzberUretici {
    const val PENCERE_HAFTA = 8
    const val EN_AZ_HAFTA = 4
    const val EN_AZ_TUTAN = 4

    override val turler = setOf(MaddeTuru.RUTIN_IS)
    override val geriBakisGun = EzberHesabi.GERI_BAKIS_GUN
    override val pencereGun = PENCERE_HAFTA * 7

    enum class Dilim(val kod: String, val cogul: String) {
        SABAH("sabah", "sabahları"),
        OGLEDEN_SONRA("ogle", "öğleden sonraları"),
        AKSAM("aksam", "akşamları"),
        GECE("gece", "geceleri"),
        ;

        companion object {
            fun koddan(k: String?): Dilim? = entries.firstOrNull { it.kod == k }
        }
    }

    /** Bitiş dakikasının gün kayması (0 ya da -1) ve dilimi. */
    fun dilim(dk: Int): Pair<Long, Dilim> = when {
        dk < 5 * 60 -> -1L to Dilim.GECE
        dk < 12 * 60 -> 0L to Dilim.SABAH
        dk < 17 * 60 -> 0L to Dilim.OGLEDEN_SONRA
        dk < 22 * 60 -> 0L to Dilim.AKSAM
        else -> 0L to Dilim.GECE
    }

    fun anahtar(norm: String, gun: DayOfWeek, d: Dilim) = "${MaddeTuru.RUTIN_IS.kod}:$norm:${gun.value}:${d.kod}"

    override fun uret(gunler: List<EzberGunu>, asOf: LocalDate, ilkGun: (String) -> LocalDate?): List<Tutan> {
        val bas = asOf.minusDays(pencereGun - 1L)
        val gozlenen = gunler.filter { !it.tarih.isBefore(bas) && it.gozlendi(Kaynak.AJANDA) }.map { it.tarih }.toSortedSet()
        if (gozlenen.isEmpty()) return emptyList()
        val geceBitti = { t: LocalDate -> t.plusDays(1) in gozlenen }
        val olan = HashSet<Triple<LocalDate, Dilim, String>>()
        val adlar = HashMap<String, String>()
        for (g in gunler) {
            if (g.tarih.isBefore(bas) || !g.gozlendi(Kaynak.AJANDA)) continue
            for (i in g.bitenIsler) {
                val norm = EzberSesi.normal(i.baslik)
                if (norm.isEmpty()) continue
                val (kayma, d) = dilim(i.dakika.coerceIn(0, 1439))
                val gun = g.tarih.plusDays(kayma)
                if (gun.isBefore(bas)) continue
                olan.add(Triple(gun, d, norm))
                adlar[norm] = EzberSesi.ad(i.baslik)
            }
        }
        val sonuc = ArrayList<Tutan>()
        for ((hg, d, norm) in olan.map { Triple(it.first.dayOfWeek, it.second, it.third) }.distinct()) {
            val a = anahtar(norm, hg, d)
            val ig = ilkGun(a)
            val gunlerim = gozlenen.filter { it.dayOfWeek == hg && (ig == null || !it.isBefore(ig)) && (d != Dilim.GECE || geceBitti(it)) }
            val cetele = gunlerim.map { Triple(it, d, norm) in olan }
            val tutan = cetele.count { it }
            if (gunlerim.size < EN_AZ_HAFTA || tutan < EN_AZ_TUTAN || !genelde(tutan, gunlerim.size)) continue
            val ad = adlar.getValue(norm)
            sonuc.add(
                Tutan(
                    anahtar = a,
                    tur = MaddeTuru.RUTIN_IS,
                    kaynak = Kaynak.AJANDA,
                    dayanak = Dayanak(gunlerim.size, tutan, DayanakBirimi.HAFTA, gunlerim.first(), gunlerim.last()),
                    degerler = mapOf("ad" to ad, "gun" to hg.value.toString(), "dilim" to d.kod),
                    cetele = cetele,
                    nesneAdi = ad,
                ),
            )
        }
        return sonuc
    }

    /** "Perşembe akşamları genelde “Spor” işini bitiriyorsun." */
    override fun cumle(t: Tutan, gecmis: Boolean): String {
        val gun = t.degerler["gun"]?.toIntOrNull()?.let { DayOfWeek.of(it) } ?: DayOfWeek.MONDAY
        val d = Dilim.koddan(t.degerler["dilim"]) ?: Dilim.AKSAM
        val fiil = if (gecmis) "bitiriyordun" else "bitiriyorsun"
        return "${EzberSesi.gunAdi(gun)} ${d.cogul} genelde “${t.degerler["ad"].orEmpty()}” işini $fiil."
    }
}

// =================================================================================================================
// ilgi.medya
// =================================================================================================================

/**
 * `ilgi.medya` (EZBER.md §2.2): kanal ya da sanatçı; son [PENCERE_GUN] günde en az [EN_AZ_DK] dakika ve en az
 * [EN_AZ_HAFTA] ayrı haftada (pencere dört haftaya bölünür). Yalnız ad saklama açıkken toplanmış adlar; sanatçısı
 * olmayan içerik (yalnız başlık) kanal sayılmaz.
 *
 * "En çok" yalnız veri bunu gösterebildiğinde söylenir: pencerenin biten her günü medya için tam gözlenmiş
 * ([EzberHesabi.TAM_KAPSAM]) ve adsız süresi biliniyor olmalı, adın süresi de öteki her adın süresine **bütün adsız
 * süre eklense de** ondan uzun olmalı (adsız oturumların hepsi tek bir kanal olabilir; "Unut"la adı silinen kanalın
 * oturumları da adsızdır, yerine bir sonraki "en çok" olmaz).
 */
object IlgiMedyaUretici : EzberUretici {
    const val PENCERE_GUN = 28
    const val EN_AZ_DK = 120
    const val EN_AZ_HAFTA = 3

    override val turler = setOf(MaddeTuru.ILGI_MEDYA)
    override val geriBakisGun = EzberHesabi.GERI_BAKIS_GUN
    override val pencereGun = PENCERE_GUN

    fun anahtar(norm: String) = "${MaddeTuru.ILGI_MEDYA.kod}:$norm"

    override fun uret(gunler: List<EzberGunu>, asOf: LocalDate, ilkGun: (String) -> LocalDate?): List<Tutan> {
        val bas = asOf.minusDays(PENCERE_GUN - 1L)
        // Medya kapsamı kısmi günde de çalanlar gerçektir (alt sınır); hiç gözlenmeyen gün yok sayılır.
        val gunlerim = gunler.filter { !it.tarih.isBefore(bas) && it.tamamlandi && (it.kapsam[Kaynak.MEDYA] ?: 0.0) > 0.0 }
        if (gunlerim.isEmpty()) return emptyList()
        fun hafta(t: LocalDate): Int = 3 - (ChronoUnit.DAYS.between(t, asOf) / 7).toInt()
        val kayitlar = gunlerim.flatMap { g -> g.medya.filter { it.dakika > 0 }.map { g.tarih to it } }
            .groupBy { EzberSesi.normal(it.second.ad) }.filterKeys { it.isNotEmpty() }
        val sureler = kayitlar.mapValues { e -> e.value.sumOf { it.second.dakika } }
        val pencere = gunler.filter { !it.tarih.isBefore(bas) }.associateBy { it.tarih }
        val tamPencere = (0 until PENCERE_GUN).all { n ->
            val t = asOf.minusDays(n.toLong())
            val g = pencere[t]
            when {
                g == null -> false
                !g.tamamlandi -> t == asOf // biten günler sayılır; bugünün süreni hiçbir toplama girmez
                else -> (g.kapsam[Kaynak.MEDYA] ?: 0.0) >= EzberHesabi.TAM_KAPSAM && g.medyaAdsizDk != null
            }
        }
        val adsiz = gunlerim.sumOf { it.medyaAdsizDk ?: 0 }
        fun enCokMu(norm: String): Boolean {
            if (!tamPencere) return false
            val bu = sureler[norm] ?: return false
            val oteki = sureler.filterKeys { it != norm }.values.maxOrNull() ?: 0
            return bu > oteki + adsiz
        }
        val sonuc = ArrayList<Tutan>()
        for ((norm, l) in kayitlar) {
            val a = anahtar(norm)
            val ig = ilkGun(a)
            val gecerli = l.filter { ig == null || !it.first.isBefore(ig) }
            val bakilan = gunlerim.filter { ig == null || !it.tarih.isBefore(ig) }
            if (gecerli.isEmpty() || bakilan.isEmpty()) continue
            val dk = gecerli.sumOf { it.second.dakika }
            val haftalar = gecerli.map { hafta(it.first) }.toSet()
            val gozlenenHaftalar = bakilan.map { hafta(it.tarih) }.toSortedSet()
            if (dk < EN_AZ_DK || haftalar.size < EN_AZ_HAFTA) continue
            val ad = EzberSesi.ad(gecerli.last().second.ad)
            val turSure = gecerli.groupBy { it.second.tur }.mapValues { e -> e.value.sumOf { it.second.dakika } }
            val fiil = when (turSure.maxByOrNull { it.value }?.key) {
                UygulamaTuru.VIDEO -> "izle"
                UygulamaTuru.MUZIK -> "dinle"
                else -> "cal"
            }
            sonuc.add(
                Tutan(
                    anahtar = a,
                    tur = MaddeTuru.ILGI_MEDYA,
                    kaynak = Kaynak.MEDYA,
                    dayanak = Dayanak(gozlenenHaftalar.size, haftalar.size, DayanakBirimi.HAFTA, bakilan.first().tarih, asOf),
                    degerler = mapOf(
                        "ad" to ad, "dk" to dk.toString(), "hafta" to haftalar.size.toString(),
                        "fiil" to fiil, "enCok" to if (enCokMu(norm)) "1" else "0",
                    ),
                    cetele = gozlenenHaftalar.map { it in haftalar },
                    nesneAdi = ad,
                ),
            )
        }
        return sonuc
    }

    /**
     * "Son bir ayda en çok “{ad}” izledin: iki saat, üç ayrı haftada." Soluyan maddede pencere tarihle söylenir
     * ("3 Ekim–30 Ekim arasında …"): o dönemin olgusudur; başka yıldaysa yılıyla.
     */
    override fun cumle(t: Tutan, gecmis: Boolean): String = cumle(t, gecmis, t.dayanak.sonGun)

    override fun cumle(t: Tutan, gecmis: Boolean, bugun: LocalDate): String {
        val ad = "“${t.degerler["ad"].orEmpty()}”"
        val sure = TurkceMetin.insanSuresi(t.degerler["dk"]?.toIntOrNull() ?: 0)
        val hafta = TurkceMetin.yaziyla(t.degerler["hafta"]?.toIntOrNull() ?: 0)
        val donem = if (gecmis) "${EzberSesi.tarihAraligi(t.dayanak.sonGun.minusDays(PENCERE_GUN - 1L), t.dayanak.sonGun, bugun)} arasında" else "Son bir ayda"
        val enCok = t.degerler["enCok"] == "1"
        return when (t.degerler["fiil"]) {
            "izle" -> if (enCok) "$donem en çok $ad izledin: $sure, $hafta ayrı haftada." else "$donem $sure $ad izledin, $hafta ayrı haftada."
            "dinle" -> if (enCok) "$donem en çok $ad dinledin: $sure, $hafta ayrı haftada." else "$donem $sure $ad dinledin, $hafta ayrı haftada."
            else -> if (enCok) "$donem en çok $ad çaldı: $sure, $hafta ayrı haftada." else "$donem $ad $sure çaldı, $hafta ayrı haftada."
        }
    }
}

// =================================================================================================================
// ritim.*
// =================================================================================================================

/**
 * `ritim.uyanma`, `ritim.yatma`, `ritim.ilk_dokunus` (EZBER.md §2.2). Son [PENCERE_GUN] günün gözlenen (ekran) günleri.
 *
 * "Genelde {saat} civarı" bir ortancadır ve yüzde 75 kuralına bağlıdır: günlerin en az dörtte üçü, 15 dakikaya
 * yuvarlanmış ortancanın [PAY_DK] dakika içinde olmalı (belge ilk dokunuş için yalnız ortak koşulu yazıyordu; "genelde"
 * sözü bu kuralı istediği için uygulandı). İlk dokunuşta en az [EN_AZ_GUN] gün; uyku ritimlerinde hafta içi ve hafta
 * sonu ayrı, her grupta en az [EN_AZ_GRUP] gün; tutan grup cümleye girer, tutmayan girmez. Uyku tahmininden gelen
 * ritim "(tahmini)" der. Hafta sonu: sabahı Cumartesi ya da Pazar olan gece.
 *
 * Tahmini uyanma ilk dokunuştan çıkar (uykunun sonu telefonun ilk kez eline alındığı andır): tahmini uyanma maddesi
 * varken ilk dokunuş maddesi üretilmez (iki madde aynı olguyu söylemesin). Saat anahtarda değildir: eski bir günün
 * sonucu ancak aynı gruplarda ve her grupta en çok [AYNI_SOZ_DK] dakika farkla aynı cümledir ([ayniSoz]).
 */
object RitimUretici : EzberUretici {
    const val PENCERE_GUN = 28
    const val EN_AZ_GUN = 14
    const val EN_AZ_GRUP = 5
    const val PAY_DK = 60
    const val AYNI_SOZ_DK = 30

    override val turler = setOf(MaddeTuru.RITIM_UYANMA, MaddeTuru.RITIM_YATMA, MaddeTuru.RITIM_ILK_DOKUNUS)
    override val geriBakisGun = EzberHesabi.GERI_BAKIS_GUN
    override val pencereGun = PENCERE_GUN

    private class Grup(val gunler: List<LocalDate>, val tutanlar: List<Boolean>, val saatDk: Int) {
        val tutan: Int get() = tutanlar.count { it }
    }

    /** Yüzde 75 kuralını geçen grup ya da `null`. */
    private fun grup(l: List<Pair<LocalDate, Int>>, enAz: Int): Grup? {
        if (l.size < enAz) return null
        val m = yuvarla15(medyan(l.map { it.second }))
        val tut = l.map { abs(it.second - m) <= PAY_DK }
        if (!genelde(tut.count { it }, l.size)) return null
        return Grup(l.map { it.first }, tut, m)
    }

    private fun haftaSonu(t: LocalDate) = t.dayOfWeek == DayOfWeek.SATURDAY || t.dayOfWeek == DayOfWeek.SUNDAY

    override fun uret(gunler: List<EzberGunu>, asOf: LocalDate, ilkGun: (String) -> LocalDate?): List<Tutan> {
        val bas = asOf.minusDays(PENCERE_GUN - 1L)
        val pencere = gunler.filter { !it.tarih.isBefore(bas) && it.gozlendi(Kaynak.EKRAN) }
        fun suz(tur: MaddeTuru): List<EzberGunu> {
            val ig = ilkGun(tur.kod) ?: return pencere
            return pencere.filter { !it.tarih.isBefore(ig) }
        }
        val sonuc = ArrayList<Tutan>()

        for (tur in listOf(MaddeTuru.RITIM_UYANMA, MaddeTuru.RITIM_YATMA)) {
            val uykular = suz(tur).mapNotNull { g -> g.uyku?.let { g to it } }
            // Yatma dakikası öğleden ölçülür (23:30 ile 00:40 aynı gecededir): önceki günün 12:00'si 0.
            fun dk(u: EzberUyku) = if (tur == MaddeTuru.RITIM_UYANMA) u.uyanmaDk else u.yatmaDk + 720
            val ici = grup(uykular.filter { !haftaSonu(it.first.tarih) }.map { it.first.tarih to dk(it.second) }, EN_AZ_GRUP)
            val sonu = grup(uykular.filter { haftaSonu(it.first.tarih) }.map { it.first.tarih to dk(it.second) }, EN_AZ_GRUP)
            if (ici == null && sonu == null) continue
            val kayma = if (tur == MaddeTuru.RITIM_YATMA) -720 else 0
            val d = HashMap<String, String>()
            ici?.let { d["ici"] = (it.saatDk + kayma).toString() }
            sonu?.let { d["sonu"] = (it.saatDk + kayma).toString() }
            if (uykular.any { !it.second.saglik }) d["tahmini"] = "1"
            sonuc.add(tutan(tur, listOfNotNull(ici, sonu), d))
        }

        if (sonuc.none { it.tur == MaddeTuru.RITIM_UYANMA && it.degerler["tahmini"] == "1" }) {
            grup(suz(MaddeTuru.RITIM_ILK_DOKUNUS).mapNotNull { g -> g.ilkDokunusDk?.let { g.tarih to it } }, EN_AZ_GUN)?.let { g ->
                sonuc.add(tutan(MaddeTuru.RITIM_ILK_DOKUNUS, listOf(g), mapOf("saat" to g.saatDk.toString())))
            }
        }
        return sonuc
    }

    override fun ayniSoz(yeni: Tutan, eski: Tutan): Boolean = listOf("saat", "ici", "sonu").all { a ->
        val y = yeni.degerler[a]?.toIntOrNull()
        val e = eski.degerler[a]?.toIntOrNull()
        if (y == null || e == null) y == e else abs(y - e) <= AYNI_SOZ_DK
    }

    private fun tutan(tur: MaddeTuru, gruplar: List<Grup>, degerler: Map<String, String>): Tutan {
        val gunler = gruplar.flatMap { g -> g.gunler.zip(g.tutanlar) }.sortedBy { it.first }
        return Tutan(
            anahtar = tur.kod,
            tur = tur,
            kaynak = Kaynak.EKRAN,
            dayanak = Dayanak(gunler.size, gunler.count { it.second }, DayanakBirimi.GUN, gunler.first().first, gunler.last().first),
            degerler = degerler,
            cetele = gunler.map { it.second },
        )
    }

    /**
     * "Telefonu genelde 07:30 civarı ilk kez eline alıyorsun." · "Hafta içi genelde 07:30 civarı uyanıyorsun; hafta
     * sonu 09:45 (tahmini)."
     */
    override fun cumle(t: Tutan, gecmis: Boolean): String {
        val ek = if (gecmis) "du" else "sun"
        if (t.tur == MaddeTuru.RITIM_ILK_DOKUNUS) {
            val s = EzberSesi.saatSoz(t.degerler["saat"]?.toIntOrNull() ?: 0)
            return "Telefonu genelde $s civarı ilk kez eline alıyor${if (gecmis) "dun" else "sun"}."
        }
        val fiil = (if (t.tur == MaddeTuru.RITIM_UYANMA) "uyanıyor" else "yatıyor") + if (gecmis) "dun" else ek
        val tahmini = if (t.degerler["tahmini"] == "1") " (tahmini)" else ""
        val ici = t.degerler["ici"]?.toIntOrNull()?.let(EzberSesi::saatSoz)
        val sonu = t.degerler["sonu"]?.toIntOrNull()?.let(EzberSesi::saatSoz)
        return when {
            ici != null && sonu != null -> "Hafta içi genelde $ici civarı $fiil; hafta sonu $sonu$tahmini."
            ici != null -> "Hafta içi genelde $ici civarı $fiil$tahmini."
            else -> "Hafta sonu genelde $sonu civarı $fiil$tahmini."
        }
    }
}

// =================================================================================================================
// degisim
// =================================================================================================================

/**
 * Değişim sinyali: [EzberGunu.olcumler]'deki [anahtar]. [sure] doğruysa dakika ("daha uzun/kısa"), yanlışsa adet
 * ("daha yüksek/düşük"). [enAzMutlak] günlük ortalamalar arasındaki en küçük fark (belgenin "60 dk ya da 10 adet"i;
 * adımda 10 anlamsız olduğundan 1.000).
 */
data class DegisimSinyali(val anahtar: String, val ad: String, val sure: Boolean, val enAzMutlak: Double, val kaynak: Kaynak)

/**
 * `degisim` (EZBER.md §2.2): son [SON_GUN] biten gün ile önceki [ONCEKI_GUN] gün. Kulis içgörülerinin sınaması aynen
 * ([Icgoruler.permutasyonP], sabit tohum), bütün sinyallere birlikte Holm (%5); ek koşul en az %25 (önceki dönemin
 * ortalamasına göre) ve [DegisimSinyali.enAzMutlak]. Her dönemde en az [SON_EN_AZ] / [ONCEKI_EN_AZ] değerli gün; yalnız
 * kaynağın tam gözlendiği günler ([EzberHesabi.TAM_KAPSAM]): %80 gözlenen günün toplamı eksiktir, onunla yapılan
 * karşılaştırma farkı büyütür.
 *
 * Değişim maddesi yalnız bugünün hesabında yaşar ([geriBakisGun] 0): "son iki hafta" bugüne göredir; solup geçmiş
 * zamana dönemez (belgeden ayrılış). Anahtar yönü taşır (`degisim:ekran:azaldi`): azalmaya "Yanlış" demek artışı
 * gizlemez.
 */
object DegisimUretici : EzberUretici {
    const val SON_GUN = 14
    const val ONCEKI_GUN = 28
    const val SON_EN_AZ = 10
    const val ONCEKI_EN_AZ = 20
    const val EN_AZ_GORELI = 0.25
    const val ANLAMLILIK = 0.05

    val SINYALLER: List<DegisimSinyali> = listOf(
        DegisimSinyali("ekran", "günlük ekran süresi", true, 60.0, Kaynak.EKRAN),
        DegisimSinyali("el_alma", "telefonu günlük eline alma sayın", false, 10.0, Kaynak.EKRAN),
        DegisimSinyali("adim", "günlük adım sayın", false, 1000.0, Kaynak.ADIM),
        DegisimSinyali("medya", "günlük medya süresi", true, 60.0, Kaynak.MEDYA),
        DegisimSinyali("uyku", "tahmini uyku süren", true, 60.0, Kaynak.EKRAN),
    ) + UygulamaTuru.entries.filter { it.sayilir && it != UygulamaTuru.DIGER }.map {
        DegisimSinyali("tur.${it.kod}", "günlük ${it.ad.lowercase(TR)} süresi", true, 60.0, Kaynak.EKRAN)
    }

    override val turler = setOf(MaddeTuru.DEGISIM)
    override val geriBakisGun = 0
    override val pencereGun = SON_GUN + ONCEKI_GUN

    fun anahtar(sinyal: String, artti: Boolean) = "${MaddeTuru.DEGISIM.kod}:$sinyal:${if (artti) "artti" else "azaldi"}"

    private class Sinanan(val p: Double, val gecerli: Boolean, val tutan: Tutan)

    override fun uret(gunler: List<EzberGunu>, asOf: LocalDate, ilkGun: (String) -> LocalDate?): List<Tutan> {
        val son = gunler.lastOrNull { it.tamamlandi && !it.tarih.isAfter(asOf) }?.tarih ?: return emptyList()
        val sonBas = son.minusDays(SON_GUN - 1L)
        val oncBas = sonBas.minusDays(ONCEKI_GUN.toLong())
        val sinananlar = ArrayList<Sinanan>()
        for (s in SINYALLER) for (artti in listOf(true, false)) {
            val a = anahtar(s.anahtar, artti)
            val ig = ilkGun(a)
            fun deger(bas: LocalDate, bit: LocalDate) = gunler.filter {
                it.tamamlandi && !it.tarih.isBefore(bas) && !it.tarih.isAfter(bit) && (ig == null || !it.tarih.isBefore(ig)) &&
                    (it.kapsam[s.kaynak] ?: 0.0) >= EzberHesabi.TAM_KAPSAM
            }.mapNotNull { g -> g.olcumler[s.anahtar]?.let { g.tarih to it } }
            val r = deger(sonBas, son)
            val o = deger(oncBas, sonBas.minusDays(1))
            if (r.size < SON_EN_AZ || o.size < ONCEKI_EN_AZ) continue
            val ro = r.map { it.second }.average()
            val oo = o.map { it.second }.average()
            if (oo <= 0.0 || ro == oo || (ro > oo) != artti) continue
            val fark = abs(ro - oo)
            val goreli = fark / oo
            val p = Icgoruler.permutasyonP(r.map { it.second }, o.map { it.second }, a.hashCode())
            val n = r.size + o.size
            val t = Tutan(
                anahtar = a,
                tur = MaddeTuru.DEGISIM,
                kaynak = s.kaynak,
                dayanak = Dayanak(n, n, DayanakBirimi.GUN, o.first().first, r.last().first),
                degerler = mapOf(
                    "ad" to s.ad, "yon" to if (artti) "artti" else "azaldi", "oran" to (goreli * 100).roundToInt().toString(),
                    "sure" to if (s.sure) "1" else "0",
                ),
            )
            sinananlar.add(Sinanan(p, goreli >= EN_AZ_GORELI && fark >= s.enAzMutlak, t))
        }
        // Holm: küçükten büyüğe p, i. sıradaki eşik alfa / (m - i); ilk geçemeyende durulur (Icgoruler ile aynı).
        val m = sinananlar.size
        val sonuc = ArrayList<Tutan>()
        for ((i, s) in sinananlar.sortedBy { it.p }.withIndex()) {
            if (s.p > ANLAMLILIK / (m - i)) break
            if (s.gecerli) sonuc.add(s.tutan)
        }
        return sonuc
    }

    /** "Son iki haftada günlük ekran süresi önceki dört haftadan %32 daha kısa." */
    override fun cumle(t: Tutan, gecmis: Boolean): String {
        val artti = t.degerler["yon"] == "artti"
        val sifat = if (t.degerler["sure"] == "1") (if (artti) "uzun" else "kısa") else (if (artti) "yüksek" else "düşük")
        return "Son iki haftada ${t.degerler["ad"].orEmpty()} önceki dört haftadan %${t.degerler["oran"].orEmpty()} daha $sifat."
    }
}
