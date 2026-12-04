package dev.eren.ajanda.ekran.sahne.kulis.halka

import androidx.compose.runtime.Immutable
import dev.eren.ajanda.gozlem.TurkceMetin
import java.time.LocalTime
import java.util.Locale
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Halkanın bir dakikadaki okuması (KULIS.md §10.5). [saat] "14:32" (`okumaSaat`), [satir] alt satır
 * (`okumaSatiri`), [ek] şarj gibi ikinci satır; [erisim] TalkBack durum metni ("14:32, ekran açık: Gazete, oku ve
 * üret"). [isVar] o dakikada (±2 dk) biten bir iş var.
 */
@Immutable
data class HalkaOkuma(val saat: String, val satir: String, val ek: String?, val isVar: Boolean, val erisim: String)

/** Gün dökümünün bir satırı (halkanın metin karşılığı). [dk] halkada atlanacak gün dakikası; bilinmiyorsa `null`. */
@Immutable
data class DokumSatiri(val dk: Int?, val saat: String, val metin: String, val erisim: String, val tur: DokumTuru)

enum class DokumTuru {
    UYKU, EKRAN, SARJ, ADIM, IS, PLAN, MEDYA,

    /** Çalan medyanın gözlenmediği aralık (bilinmiyor). */
    MEDYA_YOK,

    /** Bilgisayarda öndeki uygulama (KULIS-KAYNAKLAR.md §7.1). */
    PC,

    /** Bilgisayarın bilinmediği aralık ("görünmüyor"; "kapalı" değil). */
    PC_YOK,
}

/** Halka metinleri (saf). Türkçe ek ve sayılar motorun [TurkceMetin]'inden. */
object HalkaMetni {
    const val IPUCU = "Halkada parmağını gezdir; gün geri sarılsın."
    const val IZIN_NOTU = "Telefon kullanımına izin verirsen bu halka dolar."
    const val IZIN_DUGMESI = "İzin ver"
    const val DOKUM_DUGMESI = "Gün dökümünü oku"
    const val DOKUM_BASLIGI = "Gün dökümü"
    const val SEVINC = "Bir günü iki saniyede yaşadın."
    const val HALKA_ADI = "Gün halkası"
    const val EYLEM_SAAT_GERI = "Bir saat geri"
    const val EYLEM_SAAT_ILERI = "Bir saat ileri"
    const val EYLEM_SIMDI = "Şimdiye dön"
    const val BOS_DOKUM = "Bu gün için kayıt yok."

    /**
     * Ekranın gözlenmediği anın okuması (izin varken): kaynak o saatte kapalıydı, kaydı silindi ya da gözlem henüz
     * başlamamıştı. "Ekran kapalı" değildir; bilinmiyor.
     */
    const val KAYIT_YOK = "Bu saat için ekran kaydı yok"

    /**
     * Çalan medyanın gözlenmediği anın ek satırı (kaynak çalışıyorken): dinleyici o saatte bağlı değildi, kaynak kapalıydı
     * ya da gözlem henüz başlamamıştı. "Bir şey çalmıyordu" değildir; bilinmiyor.
     */
    const val MEDYA_BILINMIYOR = "Çalan medya bilinmiyor"

    /** Gün dökümünde aynı şeyin aralık satırı. */
    const val MEDYA_BILINMIYOR_ARALIK = "Çalan medya bu aralıkta bilinmiyor"

    /** Lejantın üçüncü satırı (bilgisayar izi varsa): iç içe izlerin sırası. Ekranda makine "bilgisayar"dır (D6). */
    const val LEJANT_CIHAZLAR = "dıştan içe: telefon, bilgisayar"

    /** Gün dökümünde bilgisayar satırının başı: "Bilgisayar, Editör, Oku ve üret, 1 sa 35 dk". */
    const val BILGISAYAR = "Bilgisayar"

    /** Adım satırı Gün dökümüne bu sayıdan çok adımlı saatler için girer (yürüyüş ölçüsü). */
    const val DOKUM_ADIM_ESIGI = 1_000

    private val TR = Locale.forLanguageTag("tr")

    private fun saat(g: HalkaGunu, dk: Int): String = TurkceMetin.saat(g.saat(dk))
    private fun saat(g: HalkaGunu, dk: Double): String = saat(g, floor(dk).toInt())
    private fun kucukBasla(s: String): String = if (s.isEmpty()) s else s.substring(0, 1).lowercase(TR) + s.substring(1)

    /**
     * Süre insan diliyle (§10.7): "40 dakika", "bir saat kadar", "bir buçuk saate yakın", "3 saat",
     * "3 buçuk saat", "4 saate yakın".
     */
    fun insanSuresi(dk: Int): String {
        if (dk < 60) return "$dk dakika"
        if (dk < 75) return "bir saat kadar"
        if (dk < 105) return "bir buçuk saate yakın"
        val s = dk / 60
        val kalan = dk % 60
        return when {
            kalan < 15 -> "$s saat"
            kalan < 45 -> "$s buçuk saat"
            else -> "${s + 1} saate yakın"
        }
    }

    /** "-dır" eki ("40 dakikadır", "3 saattir", "bir saat kadardır"); "saat" ince ünlü alır. */
    fun dirEki(s: String): String {
        val k = s.lowercase(TR)
        if (k.endsWith("saat")) return "tir"
        val unlu = k.lastOrNull { it in "aıoueiöü" } ?: 'ı'
        val sesli = when (unlu) {
            'a', 'ı' -> 'ı'
            'e', 'i' -> 'i'
            'o', 'u' -> 'u'
            else -> 'ü'
        }
        val sert = k.lastOrNull()?.let { it in "çfhkpsşt" } ?: false
        return (if (sert) "t" else "d") + sesli + "r"
    }

    /** "28 dk", "1 sa 5 dk"; bir dakikadan azsa "1 dk'dan az". Boşluklar bölünmez (satır sonunda "dk" yalnız kalmasın). */
    fun kisaSure(dk: Double): String =
        (if (dk < 1.0) "1 dk'dan az" else TurkceMetin.kisaSure(dk.roundToInt())).replace(' ', BOLUNMEZ)

    /** Bölünmez boşluk. */
    const val BOLUNMEZ = ' '

    private fun uzunSure(dk: Double): String = if (dk < 1.0) "1 dakikadan az" else TurkceMetin.sure(dk.roundToInt())

    /** Dakikanın okuması. Bugünde şimdiden sonrası "henüz gelmedi"; şimdi "Şimdi" ile başlar. */
    fun okuma(g: HalkaGunu, dk: Int): HalkaOkuma {
        val saatMetni = saat(g, dk)
        // Dakikanın ortası; bugünde şimdiyi aşmaz (izler şimdide biter, son dakika yarım kalır).
        val m = g.simdiDk?.let { minOf(dk + 0.5, it - 1e-6) } ?: (dk + 0.5)
        if (g.bugun && dk > g.ustDk) {
            return HalkaOkuma(saatMetni, "Bu an henüz gelmedi", null, false, "$saatMetni, bu an henüz gelmedi")
        }
        val simdi = g.bugun && dk >= g.ustDk
        val sarjda = g.sarj.any { it.icerir(m) }
        // Çalan medya ekran satırını değiştirmez, yanına yazılır (ekran kapalıyken çalan da böyle okunur). İçeriğin adı
        // buraya girmez; yalnız uygulama.
        val calan = g.medya.firstOrNull { m >= it.basDk && m < it.bitDk }
        // Çalan medyanın gözlenmediği an: "bir şey çalmıyordu" değil, bilinmiyor (ekranın KAYIT_YOK'u gibi).
        val medyaBilinmiyor = calan == null && g.medyaBosluklari.any { it.icerir(m) }
        // Bilgisayar o an (motorun cümlesi): telefonda da bir uygulama öndeyse iki cihaz tek satırda (§7.5), değilse ek satıra.
        val pcAni = g.pc?.an(m)
        val telefonUygulamasi = if (g.ekranIzni) g.ekran.firstOrNull { m >= it.basDk && m < it.bitDk }?.uygulama else null
        val ikiCihaz = pcAni?.dilim != null && telefonUygulamasi != null && !pcAni.saatUyusmuyor
        val ek = listOfNotNull(
            if (pcAni != null && !ikiCihaz) pcAni.metin else null,
            if (sarjda) (if (simdi) "Şarjda" else "Şarjdaydı") else null,
            calan?.let { if (simdi) "${it.uygulama} çalıyor" else "${it.uygulama} çalıyordu" },
            if (medyaBilinmiyor) MEDYA_BILINMIYOR else null,
        ).joinToString(" · ").ifEmpty { null }

        // Satır iki biçimde kurulur: cümle başı ve küçük harfle (erişim metninde virgülden sonra).
        var buyuk: String
        var kucuk: String
        var grupEki: String? = null
        val is_ = HalkaHesap.yakindakiIs(g.isler, dk.toDouble())
        val uyku = g.uykular.firstOrNull { it.icerir(m) }
        val ekranAcik = if (g.ekranIzni) g.ekran.firstOrNull { m >= it.basDk && m < it.bitDk } else null
        // Ekranın o an gözlendiği dönem; yoksa (kaynak kapalıydı, silindi, gözlem başlamamıştı) o an bilinmiyor.
        val donem = g.ekranDonemi(m)
        when {
            is_ != null -> {
                val plan = is_.planDk?.let { " (plan ${saat(g, it)})" }.orEmpty()
                buyuk = "${is_.baslik} bitti$plan"
                kucuk = buyuk
            }
            uyku != null -> {
                buyuk = if (simdi) "Büyük olasılıkla uyku vakti" else "Büyük olasılıkla uyuyordun"
                kucuk = kucukBasla(buyuk)
            }
            ekranAcik != null && ikiCihaz -> {
                buyuk = pcAni!!.okumaSatiri(telefonUygulamasi).removeSuffix(".")
                kucuk = kucukBasla(buyuk)
                grupEki = ekranAcik.grup.ad.lowercase(TR)
            }
            ekranAcik != null -> {
                buyuk = ekranAcik.uygulama?.let { "Ekran açık: $it" } ?: "Ekran açık"
                kucuk = kucukBasla(buyuk)
                grupEki = ekranAcik.grup.ad.lowercase(TR)
            }
            donem != null -> {
                // "Ne zamandır kapalı" yalnız bu dönemin içindeki son oturumdan sayılır: dönemin öncesi gözlenmedi,
                // orada ekranın kapalı kaldığı bilinmez. Dönemde henüz oturum yoksa süre söylenmez.
                val onceki = g.ekran.filter { it.bitDk <= m && it.bitDk > donem.basDk }.maxOfOrNull { it.bitDk }
                val sure = onceki?.let { floor(m - it).toInt() } ?: 0
                buyuk = if (sure >= 1) {
                    val s = insanSuresi(sure)
                    "Ekran kapalı, $s${dirEki(s)}"
                } else {
                    "Ekran kapalı"
                }
                kucuk = kucukBasla(buyuk)
            }
            else -> {
                buyuk = if (g.ekranIzni) KAYIT_YOK else "Ekran bilgisi yok"
                kucuk = kucukBasla(buyuk)
            }
        }
        val bilinmiyor = is_ == null && uyku == null && ekranAcik == null && donem == null
        if (simdi) {
            val govde = when {
                bilinmiyor -> ""
                is_ != null -> ": $kucuk"
                else -> " $kucuk"
            }
            buyuk = "Şimdi$govde"
            kucuk = "şimdi$govde"
        }
        val erisim = buildString {
            append(saatMetni).append(", ").append(kucuk)
            grupEki?.let { append(", ").append(it) }
            ek?.let { append(", ").append(kucukBasla(it).replace(" · ", ", ").replace(MEDYA_BILINMIYOR, kucukBasla(MEDYA_BILINMIYOR))) }
        }
        return HalkaOkuma(saatMetni, buyuk, ek, is_ != null, erisim)
    }

    /** Ekranın günde açık kaldığı toplam (dakika); izin yoksa `null`. */
    fun ekranToplami(g: HalkaGunu): Double? = if (!g.ekranIzni) null else g.ekran.sumOf { it.bitDk - it.basDk }

    /** Bu sabah biten (güne giren ilk) uyku. */
    fun sabahUykusu(g: HalkaGunu): HalkaAraligi? = g.uykular.filter { it.bitDk > 0 && it.basDk < g.uzunlukDk }.minByOrNull { it.basDk }

    /**
     * Halkanın TalkBack özeti (§12): "Bugün ekran 3 saat 12 dakika açık; 5 iş bitti; tahmini uyku 00:40–07:55."
     */
    fun ozet(g: HalkaGunu): String {
        val gun = if (g.bugun) "Bugün" else TurkceMetin.gunAdi(g.tarih)
        val parcalar = mutableListOf<String>()
        val ekran = ekranToplami(g)
        parcalar += if (ekran == null) "$gun ekran bilgisi yok" else "$gun ekran ${uzunSure(ekran)} açık"
        g.pc?.let { pc ->
            val dk = pc.toplamDk
            parcalar += when {
                dk >= 1.0 -> "bilgisayarda ${uzunSure(dk)}"
                pc.bilinen.isNotEmpty() -> "bilgisayarda öndeki uygulama yok"
                else -> "bilgisayar bilinmiyor"
            }
        }
        val biten = g.isler.count { it.bitti }
        parcalar += if (biten == 0) "biten iş yok" else "$biten iş bitti"
        sabahUykusu(g)?.let { u ->
            parcalar += "tahmini uyku ${saat(g, u.basDk)}–${saat(g, u.bitDk)}"
        }
        return parcalar.joinToString("; ") + "."
    }

    /**
     * Gün dökümü (§5.4): halkanın zaman sırasıyla metin karşılığı. Ekran blokları halkadaki gibi sadeleşir
     * ([HalkaHesap.sadelestir]); bittiği an bilinmeyen işler en sona.
     */
    fun dokum(g: HalkaGunu): List<DokumSatiri> {
        val satirlar = mutableListOf<Pair<Double, DokumSatiri>>()
        fun aralik(bas: Double, bit: Double) = "${saat(g, bas)}–${saat(g, bit)}"
        fun aralikErisim(bas: Double, bit: Double) =
            "${TurkceMetin.saatten(g.saat(floor(bas).toInt()))} ${TurkceMetin.saate(g.saat(floor(bit).toInt()))}"
        fun dk(x: Double) = floor(x).toInt().coerceIn(0, g.ustDk)

        g.uykular.forEach { u ->
            satirlar += u.basDk to DokumSatiri(dk(u.basDk), aralik(u.basDk, u.bitDk), "Tahmini uyku",
                "${aralikErisim(u.basDk, u.bitDk)}, tahmini uyku", DokumTuru.UYKU)
        }
        if (g.ekranIzni) {
            HalkaHesap.sadelestir(g.ekran).forEach { y ->
                val sure = y.bitDk - y.basDk
                satirlar += y.basDk to DokumSatiri(dk(y.basDk), aralik(y.basDk, y.bitDk),
                    "Ekran açık, ${y.grup.ad}, ${kisaSure(sure)}",
                    "${aralikErisim(y.basDk, y.bitDk)}, ekran açık, ${y.grup.ad}, ${uzunSure(sure)}", DokumTuru.EKRAN)
            }
        }
        g.sarj.forEach { s ->
            satirlar += s.basDk to DokumSatiri(dk(s.basDk), aralik(s.basDk, s.bitDk), "Şarjda",
                "${aralikErisim(s.basDk, s.bitDk)}, şarjda", DokumTuru.SARJ)
        }
        g.medya.forEach { c ->
            val sure = c.bitDk - c.basDk
            satirlar += c.basDk to DokumSatiri(dk(c.basDk), aralik(c.basDk, c.bitDk), "Çalan medya: ${c.uygulama}, ${kisaSure(sure)}",
                "${aralikErisim(c.basDk, c.bitDk)}, çalan medya: ${c.uygulama}, ${uzunSure(sure)}", DokumTuru.MEDYA)
        }
        g.medyaBosluklari.forEach { b ->
            satirlar += b.basDk to DokumSatiri(dk(b.basDk), aralik(b.basDk, b.bitDk), MEDYA_BILINMIYOR_ARALIK,
                "${aralikErisim(b.basDk, b.bitDk)}, ${kucukBasla(MEDYA_BILINMIYOR_ARALIK)}", DokumTuru.MEDYA_YOK)
        }
        g.pc?.let { pc ->
            HalkaHesap.sadelestir(pc.dilimler).forEach { y ->
                val sure = y.bitDk - y.basDk
                val ad = pc.baskinAd(y.basDk, y.bitDk)?.let { "$it, " }.orEmpty()
                satirlar += y.basDk to DokumSatiri(dk(y.basDk), aralik(y.basDk, y.bitDk),
                    "$BILGISAYAR, $ad${y.grup.ad}, ${kisaSure(sure)}",
                    "${aralikErisim(y.basDk, y.bitDk)}, ${BILGISAYAR.lowercase(TR)}, $ad${y.grup.ad}, ${uzunSure(sure)}", DokumTuru.PC)
            }
            pc.bilinmeyen.forEach { b ->
                satirlar += b.basDk to DokumSatiri(dk(b.basDk), aralik(b.basDk, b.bitDk), HalkaPc.BILINMIYOR,
                    "${aralikErisim(b.basDk, b.bitDk)}, ${kucukBasla(HalkaPc.BILINMIYOR)}", DokumTuru.PC_YOK)
            }
        }
        g.adimlar.filter { it.adim >= DOKUM_ADIM_ESIGI }.forEach { a ->
            val n = TurkceMetin.sayi(a.adim)
            satirlar += a.basDk to DokumSatiri(dk(a.basDk), aralik(a.basDk, a.bitDk), "$n${BOLUNMEZ}adım",
                "${aralikErisim(a.basDk, a.bitDk)}, $n adım", DokumTuru.ADIM)
        }
        val sonaKalan = mutableListOf<DokumSatiri>()
        g.isler.forEach { i ->
            val planMetni = i.planDk?.let { ", plan ${saat(g, it)}" }.orEmpty()
            when {
                i.bitti && i.bitisDk != null -> {
                    val tahmin = if (i.kesin) "" else " (saati tahmini)"
                    satirlar += i.bitisDk to DokumSatiri(dk(i.bitisDk), saat(g, i.bitisDk), "İş bitti: ${i.baslik}$planMetni$tahmin",
                        "${saat(g, i.bitisDk)}, iş bitti: ${i.baslik}$planMetni$tahmin", DokumTuru.IS)
                }
                i.bitti -> sonaKalan += DokumSatiri(null, "–", "İş bitti: ${i.baslik} (saati bilinmiyor)",
                    "Saati bilinmiyor, iş bitti: ${i.baslik}", DokumTuru.IS)
                i.planDk != null -> {
                    val gelecek = g.bugun && i.planDk > g.ustDk
                    val durum = if (gelecek) "" else ", bitmedi"
                    satirlar += i.planDk to DokumSatiri(if (gelecek) null else dk(i.planDk), saat(g, i.planDk),
                        "Planlı: ${i.baslik}$durum", "${saat(g, i.planDk)}, planlı: ${i.baslik}$durum", DokumTuru.PLAN)
                }
            }
        }
        return satirlar.sortedWith(compareBy({ it.first }, { it.second.tur.ordinal })).map { it.second } + sonaKalan
    }

    /** Gravür anı için duvar saatinin saati. */
    fun saatBasi(g: HalkaGunu, dk: Int): Int = g.saat(dk).hour

    /** "00", "06", "12", "18" etiketlerinin gün dakikası (yaz saati gününde kayar). */
    fun etiketDakikalari(g: HalkaGunu): List<Pair<String, Int>> =
        listOf(0, 6, 12, 18).map { s -> "%02d".format(Locale.ROOT, s) to (if (s == 0) 0 else g.dakika(LocalTime.of(s, 0))) }
}
