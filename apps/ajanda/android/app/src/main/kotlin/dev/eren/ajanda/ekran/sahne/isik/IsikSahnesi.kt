package dev.eren.ajanda.ekran.sahne.isik

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import dev.eren.ajanda.ekran.sahne.tema.LevhaRengi
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import kotlinx.coroutines.delay
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** İçinde bulunulan sahnenin ışığı ([IsikSahnesi] verir). Varsayılan [Isik.Notr]: gölgeler çizilmez. */
val LocalIsik = staticCompositionLocalOf { Isik.Notr }

/** Işığın açılışta yanma payı (0..1); gölgeler gökle birlikte belirir. */
internal val LocalIsikYanmasi = staticCompositionLocalOf<State<Float>> { mutableFloatStateOf(1f) }

/**
 * Sahnenin ışığı: içeriğin arkasına, zeminin üstüne günün göğünü düşer. Üstten aşağı solan bir gök yıkaması,
 * ışık kaynağı tarafında (sabah sol, akşam sağ) yumuşak bir parıltı, gece birkaç yıldız. İçindeki levhalar
 * [isikGolgesi] ile güneşin karşısına gölge düşürür. Zemin rengini kendisi boyamaz (zemin `SahneKok`'tadır),
 * yalnız üstüne ince bir ışık katar; yazılar ölçülmüş kontrastın altına düşmez ([IsikPaleti.kontrastlaSinirla]).
 *
 * Bugün ekranının kök `Box`'ının yerine geçecek biçimde kuruldu: [icerik] `BoxScope`'tadır.
 * - [isik] [Isik.Notr] ise hiçbir şey çizmez: kök bir `Box(modifier)`tır, ekran bugünkü hâlinin aynısıdır.
 *   Işık açılıp kapansa da ağaç aynı kalır (içerik yeniden kurulmaz, kaydırma yeri korunur).
 * - [acilis]: ilk çizimde ışık yavaşça yanar (900 ms). Hareket azaltılmışsa hemen son hâlindedir.
 * - TalkBack: hiçbir anlam düğümü eklemez; süstür. Anın sözlü karşılığı [GunSeridi]'ndedir.
 */
@Composable
fun IsikSahnesi(
    isik: Isik,
    modifier: Modifier = Modifier,
    acilis: Boolean = false,
    icerik: @Composable BoxScope.() -> Unit,
) {
    val renkler = Sahne.renk
    val hareket = Sahne.hareket
    val yanma = remember { Animatable(if (acilis && hareket.uzamsal) 0f else 1f) }
    LaunchedEffect(hareket.azalt) {
        if (hareket.azalt) yanma.snapTo(1f) else if (yanma.value < 1f) yanma.animateTo(1f, tween(YANMA_MS, easing = SahneHareket.YUMUSAK))
    }
    val yikama = remember(isik, renkler) { IsikPaleti.yikama(isik, renkler) }
    val parilti = remember(isik, renkler) { IsikPaleti.parilti(isik, renkler) }
    val yildiz = remember(isik, renkler) { IsikPaleti.yildiz(isik, renkler) }
    val kaynakX = isik.kaynakX
    Box(
        if (isik.notr) modifier else modifier.drawBehind {
            val y = yanma.value
            if (y <= 0f) return@drawBehind
            val w = size.width
            // Gök yıkaması: tepede tam, ekranın %62'sinde biter; yumuşak düşüş için ara durak.
            val boy = size.height * 0.62f
            drawRect(
                Brush.verticalGradient(
                    0f to yikama.copy(alpha = yikama.alpha * y),
                    0.45f to yikama.copy(alpha = yikama.alpha * y * 0.5f),
                    1f to yikama.copy(alpha = 0f),
                    startY = 0f, endY = boy,
                ),
                size = Size(w, boy),
            )
            // Kaynağın parıltısı: ekranın üst kenarının biraz üstünden, kaynağın tarafında.
            val merkez = Offset(w * kaynakX, -w * 0.12f)
            val r = w * 1.05f
            drawCircle(
                Brush.radialGradient(
                    0f to parilti.copy(alpha = parilti.alpha * y),
                    0.55f to parilti.copy(alpha = parilti.alpha * y * 0.35f),
                    1f to parilti.copy(alpha = 0f),
                    center = merkez, radius = r,
                ),
                radius = r, center = merkez,
            )
            if (yildiz.alpha > 0f) {
                val dp = 1.dp.toPx()
                for ((x, yy, b) in YILDIZLAR) {
                    drawCircle(yildiz.copy(alpha = yildiz.alpha * y), radius = b * dp, center = Offset(x * w, yy * dp))
                }
            }
        },
    ) {
        CompositionLocalProvider(LocalIsik provides isik, LocalIsikYanmasi provides yanma.asState()) {
            icerik()
        }
    }
}

/**
 * Levhanın ışık gölgesi: içinde bulunulan [IsikSahnesi]'nin güneşinin karşısına, levhanın kendi renginden.
 * Levhanın `modifier`'ına verilir (levhanın kendi kırpmasından önce olmalı). Nötr ışıkta [this]'i aynen döner.
 */
@Composable
fun Modifier.isikGolgesi(renk: LevhaRengi, sekil: Shape = Sahne.olcu.levha): Modifier {
    val isik = LocalIsik.current
    if (isik.notr) return this
    val koyu = Sahne.renk.koyu
    val g = remember(isik, renk, koyu) { IsikPaleti.golge(isik, renk.takim(koyu), koyu) } ?: return this
    val yanma = LocalIsikYanmasi.current
    return this.dropShadow(sekil) {
        radius = g.yaricap.toPx()
        spread = g.yayilma.toPx()
        offset = Offset(g.dx.toPx(), g.dy.toPx())
        color = g.renk
        alpha = g.alfa * yanma.value
    }
}

/** [an]'ın ışığı, an değişene dek hatırlanır. */
@Composable
fun rememberGunIsigi(an: ZonedDateTime, konum: Konum = Konum.TURKIYE_ORTASI): Isik =
    remember(an, konum) { gunIsigi(an, konum) }

/**
 * Dakikada bir ilerleyen an: [saat] dışarıdan verilir (uygulamada sistem saati, testte sabit an). Yalnız ekran
 * görünürken (yaşam döngüsü STARTED) sayar; öne gelince hemen tazelenir. Dönen an dakikaya kırpılmıştır.
 */
@Composable
fun rememberDakikaAni(saat: () -> ZonedDateTime): ZonedDateTime {
    val guncelSaat by rememberUpdatedState(saat)
    var an by remember { mutableStateOf(saat().truncatedTo(ChronoUnit.MINUTES)) }
    val yasam by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val gorunur = yasam.isAtLeast(Lifecycle.State.STARTED)
    LaunchedEffect(gorunur) {
        if (!gorunur) return@LaunchedEffect
        while (true) {
            val simdi = guncelSaat()
            an = simdi.truncatedTo(ChronoUnit.MINUTES)
            val kalanMs = 60_000L - (simdi.second * 1_000L + simdi.nano / 1_000_000L)
            delay(kalanMs.coerceIn(1_000L, 60_000L))
        }
    }
    return an
}

private const val YANMA_MS = 900

/**
 * Gece yıldızları: (genişlik payı, tepeden dp, yarıçap dp). Sabit dizilim; her gece aynı gök. Başlığın
 * yazılarına karışıp nokta gibi okunmasınlar diye yalnız en üst şeritte (durum çubuğu hizası) ve sayfa
 * kenar payında (yazının hiç girmediği 16 dp'lik yan boşluklar).
 */
private val YILDIZLAR: List<Triple<Float, Float, Float>> = listOf(
    Triple(0.08f, 8f, 1.1f), Triple(0.21f, 16f, 0.9f), Triple(0.33f, 6f, 1.2f), Triple(0.47f, 14f, 0.8f),
    Triple(0.58f, 5f, 1.1f), Triple(0.71f, 18f, 0.9f), Triple(0.84f, 9f, 1.0f), Triple(0.975f, 40f, 1.1f),
    Triple(0.022f, 72f, 0.9f), Triple(0.978f, 118f, 0.8f), Triple(0.02f, 168f, 0.8f), Triple(0.975f, 214f, 1.0f),
)
