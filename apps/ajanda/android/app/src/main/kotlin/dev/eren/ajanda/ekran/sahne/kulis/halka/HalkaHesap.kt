package dev.eren.ajanda.ekran.sahne.kulis.halka

import androidx.compose.runtime.Immutable
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Halkanın ölçüleri (KULIS.md §5.4 geometri çizelgesi). Değerler 348 dp'lik başvuru tuvalinde merkezden yarıçaptır;
 * tuval küçülünce (dar ekran, büyük yazı) hepsi aynı oranla küçülür.
 */
object HalkaOlcu {
    const val TUVAL = 348f
    const val GRAVUR = 80f

    /** Bilgisayar izi varken gravür (KULIS-KAYNAKLAR.md §7.1: "Yalnız PC varsa 0–66"). */
    const val GRAVUR_PC = 66f

    /** Bilgisayar izi: 72–86 dp (orta yarıçap, kalınlık). Bilinmeyen aralıkta oluk da çizilmez. */
    const val PC_R = 79f
    const val PC_K = 14f

    /** Gravürün yarıçapı: bilgisayar izi varsa küçülür, iz gravüre binmez. */
    fun gravur(pcVar: Boolean): Float = if (pcVar) GRAVUR_PC else GRAVUR
    const val CERCEVE = 3f
    const val UYKU_R = 94f
    const val UYKU_K = 6f
    const val SARJ_K = 2f

    /** Dinleme çizgisi (çalan medya): uyku izi (91–97) ile ekran izi (103–125) arasındaki boşlukta. */
    const val MEDYA_R = 100f
    const val MEDYA_K = 2f

    /** Dinleme çizgisinin kesik deseni: çizgi ve ara (yay boyunca, dp). */
    const val MEDYA_CIZGI = 4f
    const val MEDYA_ARA = 2f

    /**
     * Çalan medyanın bilinmediği aralık (dinleyici bağlı değildi): aynı yarıçapta seyrek noktalar. Nokta çapı çizgi
     * kalınlığıdır; bu, iki noktanın merkezleri arasındaki yay uzunluğudur (dp). Dinleme çizgisinden (sık, koyu kesikler)
     * ve boşluktan (hiçbir şey: gözlendi, çalmadı) biçimiyle ayrılır; renk tek başına anlam taşımaz.
     */
    const val MEDYA_NOKTA_ADIM = 6f
    const val EKRAN_R = 114f
    const val EKRAN_K = 22f
    /** Sürüklenirken altındaki dilim iki yana bu kadar kalınlaşır. */
    const val VURGU_K = 3f
    const val IS_R = 137f
    const val IS_NOKTA = 9f
    /** Üst üste gelen iş noktalarını ayıran kâğıt halkası. */
    const val IS_HALE = 1.5f
    const val PLAN_IC = 131f
    const val PLAN_DIS = 143f
    const val PLAN_K = 2f
    const val SAPMA_K = 2f
    const val ADIM_IC = 147f
    const val ADIM_BOY = 12f
    const val ADIM_K = 3f
    const val ETIKET_R = 168f
    const val SIMDI_IC = 103f
    const val SIMDI_DIS = 131f
    const val SIMDI_K = 3f
    const val TUTAMAK = 12f
    const val DOKUNMA_IC = 88f
    const val DOKUNMA_DIS = 170f
    /** Komşu ekran dilimleri arasındaki kâğıt boşluğu (yay uzunluğu, dp). */
    const val BOSLUK = 2f

    /** Tutamağın yakını (yay boyunca, başvuru dp): bantta buradan başlayan dokunuş beklemeden halkanındır. */
    const val TUTAMAK_YAKINI = 30f

    /** Bantta parmak bu kadar (ms) yerinde durursa dokunuş halkanındır: sonraki her yöndeki sürükleme günü geri sarar. */
    const val TUTMA_MS = 160L

    /** Büyük yazıda (ölçek ≥ 1.5) halka 300 dp'ye iner ve saat etiketleri kalkar (§12). */
    const val BUYUK_YAZI_TUVAL = 300f
    const val BUYUK_YAZI_ESIGI = 1.5f
}

/** Halkanın saf hesapları: açı ve dakika, dilim kuralları, işaretlerin yeri. Compose'a bağlı değil. */
object HalkaHesap {
    /** Çizilen en küçük dilim (derece, ~3 dk) [K]. */
    const val EN_KUCUK_DILIM_DERECE = 0.8f

    /** Bundan kısa ön plan oturumu atılır [K] (dakika: 30 sn). */
    const val EN_KISA_OTURUM_DK = 0.5

    /** Aynı grubun bundan kısa aralı oturumları birleşir [K] (dakika). */
    const val BIRLESME_ARALIGI_DK = 3.0

    /** İş noktasının yakını (okuma, dokunsal): ±2 dk. */
    const val IS_YAKINI_DK = 2.0

    /** Sapma yayı yalnız plandan bu kadar ya da daha çok uzaklaşınca çizilir (dk). */
    const val SAPMA_ESIGI_DK = 10.0

    /** Gün dakikasının açısı: 00:00 tepede (0°), saat yönünde artar; 0..360. */
    fun aci(dk: Double, uzunlukDk: Int): Float = (dk / uzunlukDk * 360.0).toFloat()

    /** Açının (0° tepe, saat yönü) gün dakikası, 0..uzunluk; tam sayıya yuvarlanmaz. */
    fun dakika(aci: Float, uzunlukDk: Int): Double {
        val a = ((aci % 360f) + 360f) % 360f
        return a / 360.0 * uzunlukDk
    }

    /**
     * Ekrandaki noktanın açısı (0° tepe, saat yönü, 0..360). [dx], [dy] merkeze göre; y aşağı doğru artar
     * (ekran düzlemi). Sağ ve sol el arasında fark yoktur: yalnız açıya bakılır.
     */
    fun noktaAcisi(dx: Float, dy: Float): Float {
        val d = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
        return ((d % 360f) + 360f) % 360f
    }

    fun uzaklik(dx: Float, dy: Float): Float = sqrt(dx * dx + dy * dy)

    /** Dokunma bölgesi: merkez gravür mü, sürükleme halkası mı, dışarı mı. Yarıçap tuvalin ölçeğinde (dp oranı). */
    enum class Bolge { MERKEZ, HALKA, DIS }

    fun bolge(uzaklikDp: Float): Bolge = when {
        uzaklikDp < HalkaOlcu.DOKUNMA_IC -> Bolge.MERKEZ
        uzaklikDp <= HalkaOlcu.DOKUNMA_DIS -> Bolge.HALKA
        else -> Bolge.DIS
    }

    /**
     * Bantta (tutamağın dışında) başlayan dokunuşun ilk hareketi kimin (§7.2'den sapma; belgenin §15'te kendi saydığı
     * risk): halka 360–390 dp ekranda neredeyse kenardan kenara olduğu için sayfayı kaydıran başparmak bandın
     * üstünden geçer. Belirgin dikey hareket sayfanındır (kaydırma), yatay hareket halkanın (sayfalayıcı kaymaz).
     */
    enum class IlkHareket { HALKA, SAYFA }

    fun ilkHareket(dx: Float, dy: Float): IlkHareket =
        if (kotlin.math.abs(dy) > kotlin.math.abs(dx)) IlkHareket.SAYFA else IlkHareket.HALKA

    /**
     * Dokunuş tutamağın üstünde mi: bandın içinde, tutamağın açısından yay boyunca en çok [HalkaOlcu.TUTAMAK_YAKINI]
     * uzakta ([uzaklikDp] merkeze uzaklık, başvuru dp). Açılar derece, 0° tepe; 0/360 sınırı sarılır.
     */
    fun tutamakta(dokunusAci: Float, tutamakAci: Float, uzaklikDp: Float): Boolean {
        var fark = kotlin.math.abs(dokunusAci - tutamakAci) % 360f
        if (fark > 180f) fark = 360f - fark
        return Math.toRadians(fark.toDouble()) * uzaklikDp <= HalkaOlcu.TUTAMAK_YAKINI
    }

    /**
     * Dilim kuralları [K]: 30 sn'den kısa oturum atılır; zaman sırasında art arda gelen aynı grubun 3 dk'dan kısa
     * aralı oturumları birleşir. Sonuç zaman sıralı, birbirine binmeyen yaylardır (paketler birleşir).
     */
    fun sadelestir(dilimler: List<HalkaDilimi>): List<EkranYayi> {
        val sirali = dilimler.filter { it.bitDk - it.basDk >= EN_KISA_OTURUM_DK }.sortedBy { it.basDk }
        val sonuc = mutableListOf<EkranYayi>()
        for (d in sirali) {
            val son = sonuc.lastOrNull()
            if (son != null && son.grup == d.grup && d.basDk - son.bitDk < BIRLESME_ARALIGI_DK) {
                sonuc[sonuc.lastIndex] = son.copy(bitDk = maxOf(son.bitDk, d.bitDk), paketler = son.paketler + listOfNotNull(d.paket))
            } else if (son != null && d.basDk < son.bitDk) {
                // Binen dilim (girdide olmamalı): öncekinin bittiği yerden başlar.
                if (d.bitDk > son.bitDk) sonuc += EkranYayi(son.bitDk, d.bitDk, d.grup, setOfNotNull(d.paket))
            } else {
                sonuc += EkranYayi(d.basDk, d.bitDk, d.grup, setOfNotNull(d.paket))
            }
        }
        return sonuc
    }

    /**
     * Yayların çizilecek açıları (derece, 0° tepe): komşu yaylar arasında [boslukDerece] kâğıt boşluğu açılır (yarısı
     * her birinden), her yay en az [EN_KUCUK_DILIM_DERECE] görünür (çok kısa yay ortası korunarak genişler).
     * Komşu: aradaki açı boşluktan dar.
     */
    fun cizimAcilari(yaylar: List<EkranYayi>, uzunlukDk: Int, boslukDerece: Float): List<CizimYayi> {
        val ham = yaylar.map { CizimYayi(aci(it.basDk, uzunlukDk), aci(it.bitDk, uzunlukDk), it.grup, it.paketler) }
        return ham.mapIndexed { i, y ->
            val onceki = ham.getOrNull(i - 1)
            val sonraki = ham.getOrNull(i + 1)
            var bas = y.bas
            var bit = y.bit
            if (onceki != null && bas - onceki.bit < boslukDerece) bas = maxOf(bas, (onceki.bit + bas) / 2f + boslukDerece / 2f)
            if (sonraki != null && sonraki.bas - bit < boslukDerece) bit = minOf(bit, (bit + sonraki.bas) / 2f - boslukDerece / 2f)
            if (bit - bas < EN_KUCUK_DILIM_DERECE) {
                val orta = (y.bas + y.bit) / 2f
                bas = orta - EN_KUCUK_DILIM_DERECE / 2f
                bit = orta + EN_KUCUK_DILIM_DERECE / 2f
            }
            y.copy(bas = bas.coerceAtLeast(0f), bit = bit.coerceAtMost(360f))
        }
    }

    /** Bir yayın kapladığı kesimin açıları; uçlar 0..360'a kırpılır (önceki geceden gelen uyku eksi başlar). */
    fun kirpikAci(bas: Double, bit: Double, uzunlukDk: Int): Pair<Float, Float>? {
        val b = bas.coerceIn(0.0, uzunlukDk.toDouble())
        val s = bit.coerceIn(0.0, uzunlukDk.toDouble())
        return if (s > b) aci(b, uzunlukDk) to aci(s, uzunlukDk) else null
    }

    /** Adım çubuklarının boyu (0..1): saatin adımı / günün en yüksek saati. */
    fun adimOranlari(adimlar: List<HalkaAdimi>): List<Float> {
        val enCok = adimlar.maxOfOrNull { it.adim } ?: 0
        return adimlar.map { if (enCok <= 0) 0f else it.adim.toFloat() / enCok }
    }

    /** Dakikada biten iş var mı (±2 dk). En yakını döner. */
    fun yakindakiIs(isler: List<HalkaIsi>, dk: Double): HalkaIsi? =
        isler.filter { it.bitisDk != null && kotlin.math.abs(it.bitisDk - dk) <= IS_YAKINI_DK }
            .minByOrNull { kotlin.math.abs(it.bitisDk!! - dk) }

    /** Ortadaki gök gravürünün anı (KULIS.md §11 K3–K6): 05–11 sabah, 11–16 öğle, 16–22 akşam, 22–05 gece. */
    fun gokAni(saat: Int): GokAni = when (saat) {
        in 5 until 11 -> GokAni.SABAH
        in 11 until 16 -> GokAni.OGLE
        in 16 until 22 -> GokAni.AKSAM
        else -> GokAni.GECE
    }

    /** Dakikayı en yakın tam dakikaya yuvarlar ve [enAz]..[enCok] arasına kırpar. */
    fun tamDakika(dk: Double, enAz: Int, enCok: Int): Int = dk.roundToInt().coerceIn(enAz, enCok)

    /** Dakikanın içinde bulunduğu çeyrek ve saat sınırları (dokunsal geri bildirim). */
    fun ceyrekSiniri(dk: Int): Boolean = dk % 15 == 0
    fun saatSiniri(dk: Int): Boolean = dk % 60 == 0

    /** [a] ile [b] arasında geçilen sınırın en güçlüsü (uçlar: `(min, max]`). */
    fun gecilenSinir(a: Int, b: Int): Sinir {
        if (a == b) return Sinir.YOK
        val alt = minOf(a, b)
        val ust = maxOf(a, b)
        val ilkCeyrek = (floor(alt / 15.0).toInt() + 1) * 15
        if (ilkCeyrek > ust) return Sinir.YOK
        val ilkSaat = (floor(alt / 60.0).toInt() + 1) * 60
        return if (ilkSaat <= ust) Sinir.SAAT else Sinir.CEYREK
    }

    enum class Sinir { YOK, CEYREK, SAAT }
}

/** Ortadaki gravürün dört anı. */
enum class GokAni { SABAH, OGLE, AKSAM, GECE }

/** Sadeleşmiş ekran yayı (gün dakikası). [paketler] yayın içindeki uygulamalar (kadro vurgusu için). */
@Immutable
data class EkranYayi(val basDk: Double, val bitDk: Double, val grup: HalkaGrubu, val paketler: Set<String>)

/** Çizilecek ekran yayı (derece, 0° tepe). */
@Immutable
data class CizimYayi(val bas: Float, val bit: Float, val grup: HalkaGrubu, val paketler: Set<String>)
