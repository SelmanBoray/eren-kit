package dev.eren.ajanda.ekran.sahne.kagit

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.defter
import dev.eren.ajanda.ekran.sahne.tema.kagitHizli
import kotlinx.coroutines.launch

/**
 * Kâğıt yüzlerinin (Kulis ve Ezber) dokunma izi ve metin seçimi. Sahne'nin teması Sahne'nin kendi izini verir
 * (`BasmaIzi`: `yayHizli` yayı, 26 dp köşeli odak çerçevesi); kâğıt yüzleri kaydedildikleri izle kalır: basılınca
 * %3 küçülme `kagitHizli` yayıyla (sönüm 0.85, sertlik 320), odakta 3 dp mürekkep çerçeve, köşesi 4 dp (kare yüzeyde
 * daire), seçim mavi kalemle. Kulis'in kökü (`KulisSahnesi`) ve Ezber sayfası bununla sarılır; Sahne yüzleri sarılmaz.
 */
@Composable
fun KagitEtkilesimi(icerik: @Composable () -> Unit) {
    val defter = Sahne.defter
    val hareket = Sahne.hareket
    val iz = remember(defter, hareket) { KagitBasmaIzi(defter.murekkep, hareket) }
    val secim = remember(defter) { TextSelectionColors(handleColor = defter.murekkep, backgroundColor = defter.maviKalem.copy(alpha = 0.30f)) }
    CompositionLocalProvider(LocalIndication provides iz, LocalTextSelectionColors provides secim, content = icerik)
}

/** Kâğıdın basma izi (bkz. [KagitEtkilesimi]); hareket azaltılmışsa küçülme yerine hafif karartma. */
class KagitBasmaIzi(private val odakRengi: Color, private val hareket: SahneHareket) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        KagitBasmaIziDugumu(interactionSource, odakRengi, hareket)

    override fun equals(other: Any?) =
        other is KagitBasmaIzi && other.odakRengi == odakRengi && other.hareket.azalt == hareket.azalt

    override fun hashCode() = 31 * odakRengi.hashCode() + hareket.azalt.hashCode()
}

private class KagitBasmaIziDugumu(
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
                    launch { basili.animateTo(hedef, hareket.kagitHizli()) }
                }
            }
        }
    }

    // basili.value çizimde okunur; Modifier.Node çizimi anlık durum okumalarını izler.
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
                topLeft = Offset(k / 2f, k / 2f),
                size = Size(size.width - k, size.height - k),
                cornerRadius = CornerRadius(yaricap),
                style = Stroke(width = k),
            )
        }
    }
}
