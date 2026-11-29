package dev.eren.ajanda.ekran.sahne.kulis.afis

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import dev.eren.ajanda.ekran.sahne.bilesen.YuvarlakDugme
import dev.eren.ajanda.ekran.sahne.kulis.KulisUstBaglami
import dev.eren.ajanda.ekran.sahne.kulis.rekor.rememberDamgaTitresimi
import dev.eren.ajanda.ekran.sahne.tema.KulisRenkleri
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.Simgeler
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** [KulisUstBaglami.acikKatman] anahtarı: `katmanAc(AFIS_KATMANI)`. */
const val AFIS_KATMANI = "afis"
const val AFIS_KATMANI_ETIKETI = "kulis_afis_katmani"
const val AFIS_KAGIDI_ETIKETI = "kulis_afis_kagidi"
const val AFIS_KAYDIRMA_ETIKETI = "kulis_afis_kaydirma"

/**
 * Kart ile katman arasındaki paylaşılan sınır (§8.7). Kart ve katman iskeletin ayrı dallarında olduğu için ortak bir
 * `SharedTransitionLayout` yok; kart dokunulduğu anda küçük resminin yerini bırakır, katman afişi oradan büyütür ve
 * kapanınca oraya geri koyar. Uçuş sürerken kartın küçük resmi gizlenir (iki afiş görünmesin).
 */
internal object AfisGecisi {
    private var kaynakYeri: LayoutCoordinates? = null
    private var sahip by mutableStateOf<Any?>(null)
    var ucusta by mutableStateOf(false)

    fun kalk(kart: Any, yer: LayoutCoordinates?) {
        sahip = kart
        kaynakYeri = yer
    }

    /** Kartın küçük resminin penceredeki yeri; kart artık ekranda değilse `null` (afiş aşağıdan gelir/gider). */
    fun kaynak(): Rect? = kaynakYeri?.takeIf { it.isAttached }?.pencerede()?.takeIf { it.width > 0f && it.height > 0f }

    fun gizli(kart: Any): Boolean = ucusta && sahip === kart

    fun bitir() {
        ucusta = false
        sahip = null
        kaynakYeri = null
    }
}

/**
 * Penceredeki yer, kırpılmadan (`boundsInWindow` atanın sınırına kırpar: yarısı ekran dışındaki kartın küçük resmi
 * kısalır ve uçuş yanlış ölçekten başlardı).
 */
internal fun LayoutCoordinates.pencerede(): Rect = Rect(localToWindow(Offset.Zero), size.toSize())

@Stable
private class AfisKatmanDurumu {
    /** 0: kartın küçük resminde (ya da kaynak yoksa aşağıda, saydam), 1: yerinde. */
    val ucus = Animatable(0f)
    val perde = Animatable(0f)

    /** Açılıştan beri geçen ms (satır kademesi, el yazısı, damga). */
    val zaman = Animatable(0f)
    var surukleme by mutableFloatStateOf(0f)
    var atildi by mutableStateOf(false)
    var kaynak by mutableStateOf<Rect?>(null)
    var hedef by mutableStateOf<Rect?>(null)
}

/**
 * Tam ekran afiş (KULIS.md §5.10, §8.7, §9, §12). Yalnız [KulisUstBaglami.acikKatman] [AFIS_KATMANI] iken ve haftanın
 * afişi varken çizilir; kapanırken kapanış hareketi bitene dek çizer, sonra hiçbir şey.
 *
 * - Zemin mürekkep %92 perde (her temada koyu: koyu temanın mürekkebi açık renktir), `solma` 240.
 * - Afiş kartın küçük resminden yerine büyür (`oturma`; taşınan kâğıt gibi yolun ortasında −1.6° döner); içi oturunca
 *   yukarıdan aşağı 50 ms kademeyle açılır, sonra köşe notu yazılır ve rekor haftasıysa damga iner (`damgaIn`, temasta
 *   `Confirm`). Kapanınca karta geri döner (`kapanis` 380). Kart görünmüyorsa aşağıdan gelir, aşağı gider.
 * - Kapat: sol üst 48 dp; perdeye (afiş dışına) dokunmak ve aşağı çekmek de kapatır (120 dp ya da hızlı atış;
 *   az çekilirse yerine oturur). Geri tuşunu iskelet karşılar ([KulisUstBaglami.katmanKapat]).
 * - Büyük yazıda afiş uzar, katman kayar; aşağı çekme kaydırmanın tepesinde başlar.
 * - "Hareketi azalt": perdesiyle birlikte anında açılır ve kapanır (§9). Damga yerinde, titreşimi kalır.
 * - TalkBack: bölme başlığı "Haftanın afişi", önce Kapat; afiş başlıkla ve bölüm bölüm okunur; "kapat" eylemi.
 */
@Composable
fun AfisKatmani(ust: KulisUstBaglami) {
    val icerik = remember(ust.sayfalar) { AfisHesap.icerik(ust.sayfalar) }
    val acik = icerik != null && ust.acikKatman == AFIS_KATMANI
    val hareket = Sahne.hareket
    val d = remember { AfisKatmanDurumu() }
    var cizili by remember { mutableStateOf(false) }
    val titresim = rememberDamgaTitresimi()
    val kapat by rememberUpdatedState(ust.katmanKapat)
    val rekor = icerik?.rekorHaftasi == true

    LaunchedEffect(acik) {
        if (acik) {
            cizili = true
            d.atildi = false
            d.surukleme = 0f
            d.kaynak = AfisGecisi.kaynak()
            AfisGecisi.ucusta = d.kaynak != null
            coroutineScope {
                launch { d.perde.animateTo(1f, perdeHareketi(hareket)) }
                launch { d.ucus.animateTo(1f, hareket.oturma()) }
                launch {
                    d.zaman.snapTo(0f)
                    d.zaman.animateTo(AfisOlcu.TOPLAM, if (hareket.azalt) snap() else tween(AfisOlcu.TOPLAM.toInt(), easing = LinearEasing))
                }
                if (rekor) {
                    launch {
                        if (hareket.uzamsal) delay(AfisOlcu.DAMGA_TEMASI.toLong())
                        titresim.titret()
                    }
                }
            }
        } else if (cizili) {
            if (d.atildi) {
                d.perde.snapTo(0f)
            } else {
                d.kaynak = AfisGecisi.kaynak()
                coroutineScope {
                    launch { d.perde.animateTo(0f, perdeHareketi(hareket)) }
                    launch { d.ucus.animateTo(0f, hareket.kapanis()) }
                }
            }
            d.ucus.snapTo(0f)
            d.zaman.snapTo(0f)
            d.surukleme = 0f
            d.atildi = false
            cizili = false
            AfisGecisi.bitir()
        }
    }
    DisposableEffect(Unit) { onDispose { AfisGecisi.bitir() } }

    if (icerik == null || !(acik || cizili)) return

    val gen = afisGenisligi()
    val yogunluk = LocalDensity.current
    val koordinatlar = remember { arrayOfNulls<LayoutCoordinates>(2) }
    val esik = with(yogunluk) { AfisOlcu.ATMA_ESIGI_DP.dp.toPx() }
    val hiz = with(yogunluk) { AfisOlcu.ATMA_HIZI_DP.dp.toPx() }
    val inis = with(yogunluk) { 48.dp.toPx() }
    val egimPx = with(yogunluk) { 0.012f / 1.dp.toPx() }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .testTag(AFIS_KATMANI_ETIKETI)
            .onGloballyPositioned { koordinatlar[0] = it }
            .drawBehind {
                val cekilen = (d.surukleme / (size.height * 0.6f)).coerceIn(0f, 1f)
                drawRect(PERDE, alpha = PERDE_SAYDAMLIGI * d.perde.value.coerceIn(0f, 1f) * (1f - cekilen))
            }
            .pointerInput(acik) {
                detectTapGestures { o ->
                    if (!acik) return@detectTapGestures
                    val k = koordinatlar[0]
                    val a = koordinatlar[1]
                    if (k != null && a != null && a.isAttached && k.localBoundingBoxOf(a).contains(o)) return@detectTapGestures
                    kapat()
                }
            }
            .then(
                if (acik) {
                    Modifier.semantics {
                        paneTitle = AfisMetni.HAFTANIN_AFISI
                        isTraversalGroup = true
                        dismiss(AfisMetni.KAPAT) {
                            kapat()
                            true
                        }
                    }
                } else {
                    Modifier.clearAndSetSemantics {}
                },
            ),
    ) {
        val ekranH = constraints.maxHeight.toFloat()
        val baglanti = remember(d, esik, hiz, hareket, ekranH) {
            AtmaBaglantisi(d, esik, hiz, hareket, ekranH) { kapat() }
        }
        val kaydirma = rememberScrollState()
        val gorunurH = maxHeight
        Column(
            Modifier
                .fillMaxSize()
                .testTag(AFIS_KAYDIRMA_ETIKETI)
                .nestedScroll(baglanti)
                .verticalScroll(kaydirma, enabled = acik),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = gorunurH)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(top = 64.dp, bottom = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.onGloballyPositioned {
                        koordinatlar[1] = it
                        d.hedef = it.pencerede()
                    },
                ) {
                    // Azaltılmış kipte kapanırken afiş anında kalkar; yalnız perde solar.
                    if (acik || hareket.uzamsal) {
                        AfisKagidi(
                            icerik,
                            gen,
                            Modifier
                                .testTag(AFIS_KAGIDI_ETIKETI)
                                .graphicsLayer {
                                    val p = if (hareket.azalt) 1f else d.ucus.value
                                    val cek = d.surukleme
                                    val s = d.kaynak
                                    val t = d.hedef
                                    if (s != null && t != null && !d.atildi) {
                                        val u = AfisOlcu.ucus(s, t, p, AfisOlcu.KUCUK_EGIM)
                                        scaleX = u.olcek
                                        scaleY = u.olcek
                                        translationX = u.dx
                                        translationY = u.dy + cek
                                        rotationZ = u.aci + cek * egimPx
                                    } else {
                                        alpha = p.coerceIn(0f, 1f)
                                        val o = 0.96f + 0.04f * p
                                        scaleX = o
                                        scaleY = o
                                        translationY = (1f - p) * inis + cek
                                        rotationZ = cek * egimPx
                                    }
                                },
                            zaman = { if (hareket.azalt) Float.MAX_VALUE else d.zaman.value },
                        )
                    }
                }
            }
        }
        YuvarlakDugme(
            Simgeler.Kapat,
            aciklama = AfisMetni.KAPAT,
            onClick = { if (acik) kapat() },
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(8.dp)
                .graphicsLayer { alpha = d.perde.value.coerceIn(0f, 1f) }
                .semantics { traversalIndex = -1f },
            // Perde renginde koyu daire: afiş kaydırılıp düğmenin altına girince de açık kâğıt üstünde okunur.
            zemin = PERDE.copy(alpha = 0.78f),
            renk = KulisRenkleri.GravurAcik,
            boyut = 48.dp,
        )
    }
}

/**
 * Perdenin solması (§8.7 `solma` 240). "Hareketi azalt"ta afiş anında açıldığı için perde de anında gelir: kısa bir
 * solma bile ilk karelerde afişi perdesiz, Kulis yazılarının üstünde gösteriyordu.
 */
private fun perdeHareketi(h: SahneHareket): AnimationSpec<Float> = if (h.azalt) snap() else h.solma(240)

/** Perde: açık temanın mürekkebi, her temada (koyu temanın mürekkebi tebeşir rengidir; perde karanlık kalmalı). */
private val PERDE = KulisRenkleri.GravurKoyu
private const val PERDE_SAYDAMLIGI = 0.92f

/**
 * Aşağı çekerek kapatma (Sahne §5.7 gibi): kaydırma tepedeyken aşağı sürükleme afişi parmakla indirir, perde açılır;
 * bırakınca eşiği ([AfisOlcu.ATMA_ESIGI_DP]) geçmişse ya da hızla atıldıysa aşağı uçar ve kapanır, değilse yerine
 * oturur (`oturma`). Yukarı sürükleme önce çekilen afişi geri alır.
 */
private class AtmaBaglantisi(
    private val d: AfisKatmanDurumu,
    private val esik: Float,
    private val hiz: Float,
    private val hareket: SahneHareket,
    private val ekranH: Float,
    private val kapat: () -> Unit,
) : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        val s = d.surukleme
        if (s > 0f && available.y < 0f) {
            val yeni = (s + available.y).coerceAtLeast(0f)
            d.surukleme = yeni
            return Offset(0f, yeni - s)
        }
        return Offset.Zero
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput && available.y > 0f) {
            d.surukleme += available.y
            return Offset(0f, available.y)
        }
        return Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        val s = d.surukleme
        if (s <= 0f) return Velocity.Zero
        if (s > esik || available.y > hiz) {
            d.atildi = true
            animate(s, ekranH, animationSpec = hareket.kapanis()) { v, _ -> d.surukleme = v }
            kapat()
        } else {
            animate(s, 0f, animationSpec = hareket.oturma()) { v, _ -> d.surukleme = v }
        }
        return available
    }
}
