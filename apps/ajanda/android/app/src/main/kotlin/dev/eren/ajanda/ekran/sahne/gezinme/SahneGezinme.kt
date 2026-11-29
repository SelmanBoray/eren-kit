package dev.eren.ajanda.ekran.sahne.gezinme

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.kagit
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/** Paylaşılan öğe alanı ([SharedTransitionLayout]); gezinme dışında (önizleme, tek ekran testi) `null`. */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalPaylasimAlani = staticCompositionLocalOf<SharedTransitionScope?> { null }

/** İçinde bulunulan hedefin giriş/çıkış kapsamı; gezinme dışında `null`. */
val LocalHedefKapsami = compositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * Levha ile ayrıntı kapağını bağlar: ikisi de aynı [kayitId] ile bunu çağırırsa, ayrıntı açılırken levha
 * yerinden büyüyerek kapağa dönüşür, kapanırken geri küçülür (geri hareketiyle parmağı izleyerek).
 * Gezinme dışında ya da hareket azaltılmışken etkisizdir.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.paylasilanLevha(kayitId: String, sekil: Shape): Modifier {
    val alan = LocalPaylasimAlani.current ?: return this
    val kapsam = LocalHedefKapsami.current ?: return this
    if (!Sahne.hareket.uzamsal) return this
    return with(alan) {
        this@paylasilanLevha.sharedBounds(
            sharedContentState = rememberSharedContentState(levhaAnahtari(kayitId)),
            animatedVisibilityScope = kapsam,
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
            clipInOverlayDuringTransition = OverlayClip(sekil),
        )
    }
}

/**
 * Hedefleri çizer ve aralarındaki geçişi yönetir.
 * - Sekmeler arası: içerik sekme yönünde hafifçe kayarak yer değiştirir.
 * - Katman (ayrıntı, form, ayarlar): alttan yükselerek açılır; ayrıntıda kapak levhadan büyür.
 * - Geri hareketi (Android 14+ öngörülü geri): katmanın kapanışı parmağı izler; bırakınca tamamlanır,
 *   vazgeçince geri yerine oturur.
 * - Hareket azaltılmışsa yalnız kısa solma.
 *
 * Her hedefin `rememberSaveable` durumu (kaydırma konumu gibi) hedef anahtarıyla saklanır; sekmelerinki
 * sekme değişse de kalır, kapanan katmanınki silinir.
 *
 * [katmanUstu]: hedeflerin üstünde, aynı geçişe bağlı çizilen parça (alt çubuk). Sekmedeyken görünür.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SahneGezinme(
    gezgin: Gezgin,
    modifier: Modifier = Modifier,
    katmanUstu: @Composable BoxScope.(Transition<Hedef>) -> Unit = {},
    hedef: @Composable (Hedef) -> Unit,
) {
    val hareket = Sahne.hareket
    val durum = remember { SeekableTransitionState(gezgin.ust) }
    val gecis = rememberTransition(durum, label = "sahne")
    var parmakta by remember { mutableStateOf(false) }
    val kapsam = rememberCoroutineScope()

    LaunchedEffect(gezgin.ust) {
        // Yalnız hedefe değil şimdiki hâle de bakılır: yarıda bırakılmış bir arama (seekTo) hedefi zaten
        // gezgin.ust'e çekmiş olabilir; o durumda da geçiş sona götürülmeli.
        if (!parmakta && (durum.targetState != gezgin.ust || durum.currentState != gezgin.ust)) durum.animateTo(gezgin.ust)
    }

    // Katman açıkken: öngörülü geri, kapanışı parmağa bağlar.
    PredictiveBackHandler(enabled = gezgin.derinlik > 1) { olaylar ->
        val alttaki = gezgin.alttaki()
        if (alttaki == null) {
            // `enabled` henüz yeniden çizimle güncellenmedi (ör. "Kapat" ile geri aynı karede). Akış
            // toplanmadan dönülürse activity-compose IllegalStateException fırlatır; olaylar boşa toplanır.
            olaylar.collect {}
            return@PredictiveBackHandler
        }
        parmakta = true
        try {
            olaylar.collect { e -> durum.seekTo(e.progress, targetState = alttaki) }
            gezgin.geri()
            durum.animateTo(alttaki)
        } catch (e: CancellationException) {
            // Vazgeçmede activity-compose 1.13 bu görevi de iptal eder: buradan askıya alınan her çağrı
            // hemen atar. Yerine oturma ayrı bir eşyordamda; hedef gezgin.ust (vazgeçmede katmanın kendisi,
            // kapanış animasyonu yarıda kesildiyse alttaki).
            kapsam.launch { durum.animateTo(gezgin.ust) }
            throw e
        } finally {
            parmakta = false
        }
    }
    // Kökte, Bugün dışındaki sekmede: geri Bugün'e döner. Bugün'de işlenmez, etkinlik kapanır.
    BackHandler(enabled = gezgin.derinlik == 1 && gezgin.geriGidilebilir()) { gezgin.geri() }

    val saklama = rememberSaveableStateHolder()
    val acikAnahtarlar = gezgin.anahtarlar().toSet()
    LaunchedEffect(acikAnahtarlar) {
        gezgin.kapananlar().forEach(saklama::removeState)
    }

    SharedTransitionLayout(modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalPaylasimAlani provides this) {
            Box(Modifier.fillMaxSize()) {
                gecis.AnimatedContent(
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = { gecisBicimi(gezgin, hareket) },
                    contentKey = { it.anahtar },
                ) { h ->
                    // Yeni kayıt artı düğmesinden büyüyen daireyle açılır, kapanırken ona küçülür (SAHNE.md §5.11);
                    // daire geçişin kendisine bağlı olduğu için öngörülü geride parmağı izler.
                    val daire = if (h is Hedef.Duzenle && hareket.uzamsal) {
                        transition.animateFloat(
                            transitionSpec = {
                                if (targetState == EnterExitState.Visible) hareket.acilis() else hareket.kapanisDaire()
                            },
                            label = "daire",
                        ) { if (it == EnterExitState.Visible) 1f else 0f }
                    } else {
                        null
                    }
                    val kapsam = this
                    val icerik: @Composable () -> Unit = {
                        CompositionLocalProvider(LocalHedefKapsami provides kapsam) {
                            saklama.SaveableStateProvider(h.anahtar) { hedef(h) }
                        }
                    }
                    // Çıkmakta olan hedef dokunuş almaz (kapanış hareketi sürerken eski ekranın "Kapat"ına ya da
                    // "Vazgeç"ine ikinci kez basılıp alttaki de kapanmasın): üstüne konan boş kalkan dokunuşları yutar.
                    // Kutu ölçüleri olduğu gibi geçirir (içerik yine sabit boyu alır).
                    val cikiyor = transition.targetState == EnterExitState.PostExit
                    Box(Modifier.fillMaxSize(), propagateMinConstraints = true) {
                        if (daire == null) {
                            icerik()
                        } else {
                            // Yarıçap katman bloğunda okunur: her karede yalnız kırpma yenilenir, yeniden oluşturma yok.
                            Box(Modifier.fillMaxSize().graphicsLayer { shape = DaireselSekil(daire.value); clip = true }) { icerik() }
                        }
                        if (cikiyor) DokunusKalkani()
                    }
                }
                katmanUstu(gecis)
            }
        }
    }
}

/** Altındakine dokunuş geçirmeyen boş katman (çıkan hedefin üstünde). Anlamı yoktur; TalkBack görmez. */
@Composable
private fun DokunusKalkani() {
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
            }
        },
    )
}

private fun AnimatedContentTransitionScope<Hedef>.gecisBicimi(gezgin: Gezgin, hareket: SahneHareket): ContentTransform {
    val once = initialState
    val sonra = targetState
    if (!hareket.uzamsal) {
        return (fadeIn(hareket.solma()) togetherWith fadeOut(hareket.solma())).using(SizeTransform(clip = false))
    }
    // Sekmeden sekmeye: sekme sırası yönünde kısa kayma.
    if (once is Hedef.Sekme && sonra is Hedef.Sekme) {
        val ileri = sonra.ordinal > once.ordinal
        val yon = if (ileri) 1 else -1
        return (
            fadeIn(hareket.solma(220)) + slideInHorizontally(hareket.yay()) { yon * it / 7 }
            ) togetherWith (
            fadeOut(hareket.solma(160)) + slideOutHorizontally(hareket.oturma()) { -yon * it / 10 }
            )
    }
    val geri = gezgin.geriMi(once, sonra)
    // Kulis (KULIS.md §8.2): kâğıdın kayması, eğikliği ve karartma Kulis'in kendisinde (geçişe bağlı); burada yalnız
    // açan ekran 0,94'e çekilir ve Kulis kapanana dek altta kalır.
    if (!geri && sonra is Hedef.Kulis) {
        return (EnterTransition.None togetherWith (scaleOut(hareket.kagit(), targetScale = 0.94f) + ExitTransition.KeepUntilTransitionsFinished))
            .apply { targetContentZIndex = 1f }
    }
    if (geri && once is Hedef.Kulis) {
        return (scaleIn(hareket.kapanis(), initialScale = 0.94f) togetherWith ExitTransition.KeepUntilTransitionsFinished)
            .apply { targetContentZIndex = -1f }
    }
    // Yeni kayıt: kendi dairesi açar ve kapatır (yukarıda); alttaki yerinde solar, geri dönüşte yerine oturur.
    if (!geri && sonra is Hedef.Duzenle) {
        return (EnterTransition.None togetherWith (fadeOut(hareket.solma(420)) + scaleOut(hareket.oturma(), targetScale = 0.97f)))
            .apply { targetContentZIndex = 1f }
    }
    if (geri && once is Hedef.Duzenle) {
        return ((fadeIn(hareket.solma(180)) + scaleIn(hareket.oturma(), initialScale = 0.97f)) togetherWith ExitTransition.KeepUntilTransitionsFinished)
            .apply { targetContentZIndex = -1f }
    }
    return if (!geri) {
        // Katman açılıyor: yeni olan üstte, alttan yükselir; alttaki biraz geri çekilir.
        (
            fadeIn(hareket.solma(200)) + slideInVertically(hareket.yay()) { it / 9 } + scaleIn(hareket.yay(), initialScale = 0.96f)
            ) togetherWith (
            fadeOut(hareket.solma(260)) + scaleOut(hareket.oturma(), targetScale = 0.97f)
            )
    } else {
        // Katman kapanıyor: üstteki aşağı iner ve solar; alttaki yerine oturur.
        (
            fadeIn(hareket.solma(180)) + scaleIn(hareket.oturma(), initialScale = 0.97f)
            ) togetherWith (
            fadeOut(hareket.solma(200)) + slideOutVertically(hareket.oturma()) { it / 8 } + scaleOut(hareket.oturma(), targetScale = 0.96f)
            )
    }.apply { targetContentZIndex = if (geri) -1f else 1f }
}

/**
 * Dairesel açılış biçimi: merkez alt çubuğun artı düğmesi (altta ortada), yarıçap [oran] × merkezden en uzak köşeye
 * uzaklık. 1'de bütün ekranı kaplar, 0'da hiç görünmez.
 */
internal data class DaireselSekil(private val oran: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val o = oran.coerceIn(0f, 1f)
        if (o >= 0.999f) return Outline.Rectangle(Rect(Offset.Zero, size))
        val merkez = Offset(size.width / 2f, size.height - with(density) { ARTI_ALTTAN.toPx() })
        val enUzak = maxOf(merkez.getDistance(), (merkez - Offset(size.width, 0f)).getDistance())
        val r = enUzak * o
        return Outline.Generic(Path().apply { addOval(Rect(merkez, r)) })
    }

    private companion object {
        /** Artı düğmesinin merkezinin ekranın altına uzaklığı (çubuk 60 dp + 14 dp pay; gezinme çubuğu yaklaşık). */
        val ARTI_ALTTAN = 64.dp
    }
}
