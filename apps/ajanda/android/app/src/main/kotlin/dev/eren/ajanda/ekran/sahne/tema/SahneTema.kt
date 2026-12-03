package dev.eren.ajanda.ekran.sahne.tema

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/**
 * Ölçüler ve biçimler. Kenar payı telefonda 16 dp (prototip `--gl/--gr`); dokunma hedefleri en az 48 dp (SAHNE.md
 * §3.1). Köşe (DEFTER.md §3.3): her yüzey [kose] 4 dp (kart, satır pulu, düğme, tost, pencere, alt çubuk, etiket);
 * yalnız simgeli düğme, tamamlama dairesi ve takvim noktaları tam daire ([daire]). SAHNE.md'nin 26 / 20 / 14 / 34 dp
 * köşeleri ve hap biçimi öldü: eski adlar ([levhaYaricapi], [satirYaricapi], [kapakYaricapi], [levha], [satir],
 * [hap]) çağrı yerleri derlensin diye kalır ve hepsi 4 dp'dir.
 *
 * Gölgeler (DEFTER.md §3.3; renk `Sahne.defter.golge`, bkz. `bilesen/Kagit.kt` `Modifier.kagitGolgesi`):
 * [golge1] iş kartı, koçan, satır pulu; [golge2] büyük kart, Spot kartı; [golge3] alt çubuk, tost; [golge4] pencere.
 * Taslak gölgesizdir.
 */
@Immutable
data class SahneOlculer(
    val kenar: Dp = 16.dp,
    val aralik: Dp = 10.dp,
    val bolumAraligi: Dp = 26.dp,
    /** Tek köşe yarıçapı (DEFTER.md §3.3). */
    val koseYaricapi: Dp = 4.dp,
    val levhaYaricapi: Dp = koseYaricapi,
    val satirYaricapi: Dp = koseYaricapi,
    val kapakYaricapi: Dp = koseYaricapi,
    val dokunma: Dp = 48.dp,
    /**
     * Yuvarlak simge düğmesinin görünür dairesi (SAHNE.md §3.7, §3.8: 46 dp). Dokunma alanı dairenin
     * çevresindeki kutudur ve en az [dokunma] (`YuvarlakDugme`). Tek kaynak: `YUVARLAK_DUGME_GORUNUR` buradan okur.
     */
    val yuvarlakDugme: Dp = 46.dp,
    /** Alt çubuğun (cilt şeridi, DEFTER.md §6.11) yüksekliği: 8 dp + 48 dp öğe + 8 dp. İçerik altına bu kadar ve sistem çubuğu kadar pay bırakır. */
    val cubukYuksekligi: Dp = 64.dp,
    val cubukAltPayi: Dp = 14.dp,
    val golge1: Dp = 2.dp,
    val golge2: Dp = 3.dp,
    val golge3: Dp = 6.dp,
    val golge4: Dp = 8.dp,
) {
    /** Her yüzeyin biçimi: 4 dp köşe. */
    val kose get() = RoundedCornerShape(koseYaricapi)

    /** Tam daire: yalnız simgeli düğme, tamamlama dairesi, takvim noktaları. */
    val daire get() = CircleShape
    val levha get() = RoundedCornerShape(levhaYaricapi)
    val satir get() = RoundedCornerShape(satirYaricapi)

    /** Eski hap biçimi; artık [kose] (hap biçimi kalmadı, DEFTER.md §13.3). */
    val hap get() = kose
}

val LocalSahneRenkleri = staticCompositionLocalOf { SahneRenkleri.Acik }
val LocalSahneYazi = staticCompositionLocalOf { SahneYazi.Varsayilan }
val LocalKulisYazi = staticCompositionLocalOf { KulisYazi.Varsayilan }
val LocalSahneHareket = staticCompositionLocalOf { SahneHareket.Tam }
val LocalSahneOlculer = staticCompositionLocalOf { SahneOlculer() }

/** Varsayılan yazı stili: [Metin] ve [BasicText] bunu taban alır (renk dahil). */
val LocalSahneMetinStili = staticCompositionLocalOf { TextStyle.Default }

/**
 * Temaya erişim: `Sahne.defter.murekkep`, `Sahne.yazi.selam`, `Sahne.hareket.kagit()`, `Sahne.olcu.kose`.
 * [defter] tek renk takımıdır (DEFTER.md §3.1); [renk] eski adların defter değerlerine eşlenmiş hâlidir.
 */
object Sahne {
    /** Defter renkleri; açık/koyu seçimi [LocalSahneRenkleri]'nden (bir alt ağaç açık temaya zorlanırsa bu da açılır). */
    val defter: DefterRenkleri @Composable @ReadOnlyComposable get() = DefterRenkleri.tema(LocalSahneRenkleri.current.koyu)
    val renk: SahneRenkleri @Composable @ReadOnlyComposable get() = LocalSahneRenkleri.current
    val yazi: SahneYazi @Composable @ReadOnlyComposable get() = LocalSahneYazi.current
    val kulisYazi: KulisYazi @Composable @ReadOnlyComposable get() = LocalKulisYazi.current
    val hareket: SahneHareket @Composable @ReadOnlyComposable get() = LocalSahneHareket.current
    val olcu: SahneOlculer @Composable @ReadOnlyComposable get() = LocalSahneOlculer.current

    /** Bir levha renginin bu temadaki takımı (aşama 1'de hepsi aynı kâğıt takımı). */
    @Composable @ReadOnlyComposable
    fun levha(r: LevhaRengi): LevhaTakimi = r.takim(LocalSahneRenkleri.current.koyu)
}

/**
 * Sahne teması. [koyu] varsayılanda sistemden; [hareket] varsayılanda sistemin animasyon ayarından
 * ([sistemHareketi]). Testler ikisini de dışarıdan verebilir.
 *
 * Material kullanılmaz: dokunma izi ([BasmaIzi]: basılınca hafif küçülme, odakta çerçeve), metin seçme
 * renkleri ve yazı tabanı burada kurulur.
 */
@Composable
fun SahneTema(
    koyu: Boolean = isSystemInDarkTheme(),
    hareket: SahneHareket = sistemHareketi(),
    icerik: @Composable () -> Unit,
) {
    val renk = if (koyu) SahneRenkleri.Koyu else SahneRenkleri.Acik
    val yazi = SahneYazi.Varsayilan
    val defter = DefterRenkleri.tema(koyu)
    val iz = remember(defter, hareket) { BasmaIzi(defter.murekkep, hareket) }
    // Seçim mavi kalemle (plan rengi değil, kalem izi: el ile işaretlenmiş yer).
    val secim = remember(defter) { TextSelectionColors(handleColor = defter.murekkep, backgroundColor = defter.maviKalem.copy(alpha = 0.30f)) }
    CompositionLocalProvider(
        LocalSahneRenkleri provides renk,
        LocalSahneYazi provides yazi,
        LocalSahneHareket provides hareket,
        LocalSahneOlculer provides SahneOlculer(),
        LocalSahneMetinStili provides yazi.govde.copy(color = renk.murekkep),
        LocalIndication provides iz,
        LocalTextSelectionColors provides secim,
        content = icerik,
    )
}

/**
 * Temanın yazı tabanıyla metin. [renk] verilmezse içinde bulunduğu yüzeyin yazı rengi ([LocalSahneMetinStili]).
 * [enKucukOran] verilirse metin sığmadığında stilin boyundan bu orana kadar küçülür (tek satırlık geniş
 * Besley başlıklar dar ekranda kesilmesin diye).
 */
@Composable
fun Metin(
    metin: String,
    modifier: Modifier = Modifier,
    stil: TextStyle = LocalSahneMetinStili.current,
    renk: Color = Color.Unspecified,
    satirSiniri: Int = Int.MAX_VALUE,
    enKucukOran: Float? = null,
) {
    val taban = LocalSahneMetinStili.current
    val son = taban.merge(stil).let { if (renk != Color.Unspecified) it.copy(color = renk) else it }
    // Besley'li başlıkta rakamlar Ysabeau Office ile (KULIS.md §2.3, §2.4).
    val metinA = remember(metin, son.fontFamily) { rakamlariAyir(metin, son) }
    val boy = son.fontSize
    val otomatik = if (enKucukOran != null && boy.isSp) {
        TextAutoSize.StepBased(minFontSize = (boy.value * enKucukOran).sp, maxFontSize = boy, stepSize = 0.5.sp)
    } else {
        null
    }
    BasicText(text = metinA, modifier = modifier, style = son, maxLines = satirSiniri, softWrap = true,
        overflow = if (satirSiniri == Int.MAX_VALUE) androidx.compose.ui.text.style.TextOverflow.Clip
        else androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        autoSize = otomatik)
}

/** İçindeki [Metin]'lerin rengini (ve isterse stilini) değiştirir: levha üstünde yazı levha takımının rengini alır. */
@Composable
fun YaziRengi(renk: Color, icerik: @Composable () -> Unit) {
    CompositionLocalProvider(LocalSahneMetinStili provides LocalSahneMetinStili.current.copy(color = renk), content = icerik)
}

/**
 * Dokunma izi. Material dalgası yerine: basılınca içerik %3 küçülür (kâğıt %97'ye iner, DEFTER.md §3.5) ve yayla geri
 * döner (hareket azaltılmışsa küçülme yerine hafif karartma); klavye ya da erişilebilirlik odağında 3 dp mürekkep
 * çerçeve çizilir: köşesi 4 dp, kare olmayan yüzeyde; kare (daire düğme) yüzeyde daire.
 */
class BasmaIzi(private val odakRengi: Color, private val hareket: SahneHareket) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        BasmaIziDugumu(interactionSource, odakRengi, hareket)

    override fun equals(other: Any?) = other is BasmaIzi && other.odakRengi == odakRengi && other.hareket.azalt == hareket.azalt
    override fun hashCode() = 31 * odakRengi.hashCode() + hareket.azalt.hashCode()
}

private class BasmaIziDugumu(
    private val kaynak: InteractionSource,
    private val odakRengi: Color,
    private val hareket: SahneHareket,
) : Modifier.Node(), DrawModifierNode {
    private val basili = Animatable(0f)
    private var odakta = false

    override fun onAttach() {
        coroutineScope.launch {
            val basmalar = mutableListOf<Interaction>()
            kaynak.interactions.collect { e ->
                when (e) {
                    is PressInteraction.Press -> basmalar += e
                    is PressInteraction.Release -> basmalar -= e.press
                    is PressInteraction.Cancel -> basmalar -= e.press
                    is FocusInteraction.Focus -> { odakta = true; invalidateDraw() }
                    is FocusInteraction.Unfocus -> { odakta = false; invalidateDraw() }
                }
                if (e is PressInteraction) {
                    val hedef = if (basmalar.isEmpty()) 0f else 1f
                    launch {
                        basili.animateTo(hedef, hareket.basma())
                    }
                }
            }
        }
    }

    // basili.value çizimde okunur; Modifier.Node çizimi anlık durum okumalarını izler, ayrıca tetiklemeye gerek yok.
    override fun ContentDrawScope.draw() {
        val p = basili.value
        if (hareket.uzamsal) {
            val s = 1f - 0.03f * p
            scale(s) { this@draw.drawContent() }
        } else {
            drawContent()
            if (p > 0f) drawRect(odakRengi.copy(alpha = 0.10f * p))
        }
        if (odakta) {
            val k = 3.dp.toPx()
            val kare = kotlin.math.abs(size.width - size.height) < 0.5f
            val yaricap = if (kare) size.minDimension / 2f else minOf(size.minDimension / 2f, 4.dp.toPx() + k / 2f)
            drawRoundRect(
                color = odakRengi,
                topLeft = androidx.compose.ui.geometry.Offset(k / 2f, k / 2f),
                size = androidx.compose.ui.geometry.Size(size.width - k, size.height - k),
                cornerRadius = CornerRadius(yaricap),
                style = Stroke(width = k),
            )
        }
    }
}
