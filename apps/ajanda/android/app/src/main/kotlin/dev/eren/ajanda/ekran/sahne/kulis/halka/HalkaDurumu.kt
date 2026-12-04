package dev.eren.ajanda.ekran.sahne.kulis.halka

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.eren.ajanda.ekran.sahne.tema.kagitHizli
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Gün halkasının durumu: tutamağın yeri, boşta mı, dışarıdan atlama istekleri. [rememberKulisHalkaDurumu] ile kurulur
 * ve [KulisHalkasi]'na verilir; hikâyedeki bir saate dokununca `durum.atla(LocalTime.of(9, 12))`.
 *
 * Kurallar (KULIS.md §7.2, §8.4, §8.9, §9):
 * - Bantta başlayan dokunuş: tutamağın üstündeyse hemen halkanındır; başka yerdeyse ilk hareket karar verir (belirgin
 *   dikey hareket sayfayı kaydırır, yatay hareket ya da kısa bir tutuş halkayı sürükler; `KulisHalkasi`'ndaki dokunma).
 * - Sürüklerken tutamak parmağı doğrudan izler; bırakınca [BIRAKMA_BEKLEMESI_MS] o dakikada kalır, sonra `oturma`
 *   yayıyla dinlenme yerine (bugünde şimdi, geçmiş günde son veri) döner. Bu sürede yeniden dokunmak sayacı sıfırlar.
 * - [atla]: tutamak hedefe kısa yoldan (gece yarısını geçmeden) `oturma` ile döner, okuma 120 ms solmayla değişir,
 *   varışta o dakikada iş varsa `Confirm`; sonra [ATLAMA_BEKLEMESI_MS] bekler ve döner. Bugünde şimdiden sonrası
 *   şimdiye kırpılır.
 * - TalkBack ve klavye ile seçilen an kendiliğinden geri dönmez ("Şimdiye dön" eylemiyle döner).
 * - Bugünde tutamak boştayken şimdi dakika dakika ilerler (`yumusak` 600).
 * - "Hareketi azalt": dönüş ve atlama anlık; sürükleme değişmez; dokunsal kalır.
 */
@Stable
class KulisHalkaDurumu internal constructor() {
    /** Tutamağın dakikası (kesirli; animasyonla). */
    internal val konum = Animatable(0f)
    internal var kuruldu = false

    internal var surukleniyor by mutableStateOf(false)
    internal var surukleDk by mutableIntStateOf(0)

    /** Atlama sürerken okumanın gösterdiği hedef (animasyonun ara dakikaları okunmaz). */
    internal var okumaHedefi by mutableStateOf<Int?>(null)
    internal val okumaSaydam = Animatable(1f)

    /** Tutamak dinlenme yerinde (şimdi ya da son veri). */
    var bosta by mutableStateOf(true)
        internal set

    /** Son bildirilen an ([KulisHalkasi]'nın `anDegisti`'siyle aynı). */
    var an by mutableStateOf<HalkaAni?>(null)
        internal set

    // giriş süpürmesi ve izin dolması (0..1)
    internal val supurme = Animatable(1f)
    internal val ekranSupurme = Animatable(1f)
    internal val tutamakGorunur = Animatable(1f)

    internal var sevincGosteriliyor by mutableStateOf(false)
    internal var sevincGunu: LocalDate? = null

    // bağlam: her çizimde [baglan] günceller
    internal lateinit var gun: HalkaGunu
    internal var hareket: SahneHareket = SahneHareket.Tam
    internal var titresim: HalkaTitresimi = HalkaTitresimi { }
    internal lateinit var kapsam: CoroutineScope
    internal var getir: suspend () -> Unit = {}

    private var surucu: HalkaSurucu? = null
    private var bekleme: Job? = null
    private var hareketIsi: Job? = null

    /** Okumanın ve TalkBack'in dakikası. */
    internal val gosterilenDk: Int
        get() = okumaHedefi ?: if (surukleniyor) surukleDk else konum.value.roundToInt().coerceIn(0, gun.ustDk)

    /** Çizimin (tutamağın) kesirli dakikası. */
    internal val cizimDk: Float get() = if (surukleniyor) surukleDk.toFloat() else konum.value

    internal fun baglan(g: HalkaGunu, h: SahneHareket, t: HalkaTitresimi, k: CoroutineScope, getir: suspend () -> Unit) {
        val onceki = if (this::gun.isInitialized) gun else null
        gun = g
        hareket = h
        titresim = t
        kapsam = k
        this.getir = getir
        surucu?.ustDk = g.ustDk
        if (!kuruldu) return
        if (onceki != null && onceki.tarih != g.tarih) {
            // Başka gün: hemen yerine (gün değişiminde süpürme yok, §8.8).
            bekleme?.cancel(); hareketIsi?.cancel()
            okumaHedefi = null
            k.launch { konum.snapTo(g.dinlenmeDk.toFloat()) }
            bosta = true
        }
    }

    /** İlk çizim: tutamak dinlenme yerine; [supur] doğruysa izler süpürülür (§8.2). */
    internal fun kur(supur: Boolean) {
        if (kuruldu) return
        kuruldu = true
        kapsam.launch { konum.snapTo(gun.dinlenmeDk.toFloat()) }
        if (supur && hareket.uzamsal) {
            kapsam.launch {
                supurme.snapTo(0f); ekranSupurme.snapTo(0f); tutamakGorunur.snapTo(0f)
                delay(SUPURME_GECIKMESI_MS)
                launch { ekranSupurme.animateTo(1f, tween(HALKA_CIZ_MS, easing = SahneHareket.YUMUSAK)) }
                supurme.animateTo(1f, tween(HALKA_CIZ_MS, easing = SahneHareket.YUMUSAK))
                tutamakGorunur.animateTo(1f, hareket.kagitHizli())
            }
        }
    }

    /** İzin verilince ekran izi süpürülür (§8.3). */
    internal fun doldur() {
        if (!hareket.uzamsal) return
        kapsam.launch {
            ekranSupurme.snapTo(0f)
            ekranSupurme.animateTo(1f, tween(HALKA_CIZ_MS, easing = SahneHareket.YUMUSAK))
        }
    }

    /** Bugünde şimdi ilerledi: tutamak boştaysa yeni dakikaya kayar (§8.9). */
    internal fun dinlenmeDegisti() {
        if (!kuruldu || !bosta || surukleniyor || okumaHedefi != null) return
        val hedef = gun.dinlenmeDk.toFloat()
        if (konum.targetValue == hedef && konum.value == hedef) return
        hareketIsi?.cancel()
        hareketIsi = kapsam.launch { konum.animateTo(hedef, hareket.yumusak(600)) }
    }

    // ---- sürükleme --------------------------------------------------------------------------------------------

    /** Tutamağın şimdiki açısı (derece, 0° tepe): dokunuşun tutamağa düşüp düşmediği buna göre. */
    internal val tutamakAcisi: Float get() = HalkaHesap.aci(cizimDk.toDouble(), gun.uzunlukDk)

    internal fun dokunmaBasladi(aci: Float, zamanMs: Long) {
        bekleme?.cancel(); hareketIsi?.cancel()
        okumaHedefi = null
        val s = HalkaSurucu(gun.uzunlukDk, gun.ustDk, gun.isler.mapNotNull { it.bitisDk })
        s.sevincVerildi = sevincGunu == gun.tarih
        surucu = s
        val olaylar = s.basla(aci, zamanMs)
        surukleDk = s.deger
        surukleniyor = true
        bosta = false
        titret(olaylar)
    }

    internal fun suruklendi(aci: Float, zamanMs: Long) {
        val s = surucu ?: return
        val olaylar = s.surukle(aci, zamanMs)
        surukleDk = s.deger
        if (HalkaDokunusu.SEVINC in olaylar) sevinc()
        titret(olaylar)
    }

    internal fun birakildi() {
        val s = surucu ?: return
        surucu = null
        titret(s.birak())
        val son = s.deger.toFloat()
        bekleme?.cancel()
        bekleme = kapsam.launch {
            konum.snapTo(son)
            surukleniyor = false
            delay(BIRAKMA_BEKLEMESI_MS)
            dinlenmeyeDon()
        }
    }

    internal fun merkezeDokunuldu() = simdiyeDon()

    private fun sevinc() {
        sevincGunu = gun.tarih
        sevincGosteriliyor = true
        kapsam.launch {
            delay(SEVINC_MS)
            sevincGosteriliyor = false
        }
    }

    /** Aynı olaydan yalnız en anlamlısı titrer (40 ms kuralı ikinciyi zaten yutardı). */
    private fun titret(olaylar: List<HalkaDokunusu>) {
        val oncelik = listOf(
            HalkaDokunusu.SEVINC, HalkaDokunusu.IS, HalkaDokunusu.UC, HalkaDokunusu.BASLA,
            HalkaDokunusu.BITIS, HalkaDokunusu.SAAT, HalkaDokunusu.CEYREK,
        )
        oncelik.firstOrNull { it in olaylar }?.let { titresim.titret(it) }
    }

    private suspend fun dinlenmeyeDon() {
        okumaHedefi = null
        konum.animateTo(gun.dinlenmeDk.toFloat(), hareket.oturma())
        bosta = true
    }

    // ---- dışarıdan --------------------------------------------------------------------------------------------

    /**
     * Halkayı bu saate döndürür (hikâyedeki "09:12", plan satırı, Gün dökümü satırı). Halka görünmüyorsa önce
     * görünür kılınır. Bugünde şimdiden sonrası şimdiye kırpılır.
     */
    fun atla(saat: LocalTime) {
        if (!this::gun.isInitialized) return
        atlaDk(gun.dakika(saat))
    }

    internal fun atlaDk(dk: Int) {
        if (!this::gun.isInitialized || !this::kapsam.isInitialized) return
        val hedef = dk.coerceIn(0, gun.ustDk)
        bekleme?.cancel(); hareketIsi?.cancel()
        bosta = false
        okumaHedefi = hedef
        bekleme = kapsam.launch {
            launch {
                okumaSaydam.snapTo(0f)
                okumaSaydam.animateTo(1f, tween(if (hareket.azalt) 0 else OKUMA_SOLMA_MS))
            }
            getir()
            konum.animateTo(hedef.toFloat(), hareket.oturma())
            okumaHedefi = null
            if (HalkaHesap.yakindakiIs(gun.isler, hedef.toDouble()) != null) titresim.titret(HalkaDokunusu.IS)
            delay(ATLAMA_BEKLEMESI_MS)
            dinlenmeyeDon()
        }
    }

    /** Tutamak dinlenme yerine (bugünde şimdi, geçmiş günde son veri) döner. */
    fun simdiyeDon() {
        if (!this::gun.isInitialized || !this::kapsam.isInitialized) return
        bekleme?.cancel(); hareketIsi?.cancel()
        okumaHedefi = null
        bekleme = kapsam.launch { dinlenmeyeDon() }
    }

    /** TalkBack ve klavye: anında o dakikaya; kendiliğinden geri dönmez. */
    internal fun erisimleGit(dk: Int) {
        if (!this::kapsam.isInitialized) return
        bekleme?.cancel(); hareketIsi?.cancel()
        okumaHedefi = null
        bosta = false
        val hedef = dk.coerceIn(0, gun.ustDk)
        kapsam.launch { konum.snapTo(hedef.toFloat()) }
        if (HalkaHesap.yakindakiIs(gun.isler, hedef.toDouble()) != null) titresim.titret(HalkaDokunusu.IS)
    }

    companion object {
        const val BIRAKMA_BEKLEMESI_MS = 2_500L
        const val ATLAMA_BEKLEMESI_MS = 6_000L
        const val SUPURME_GECIKMESI_MS = 420L
        const val HALKA_CIZ_MS = 900
        const val OKUMA_SOLMA_MS = 120
        const val SEVINC_MS = 2_600L
    }
}

@Composable
fun rememberKulisHalkaDurumu(): KulisHalkaDurumu = remember { KulisHalkaDurumu() }
