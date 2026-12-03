package dev.eren.ajanda.ekran.sahne.bilesen

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.CompositionLocalProvider
import dev.eren.ajanda.ekran.sahne.tema.BasmaIzi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.positionInRoot
import dev.eren.ajanda.ekran.sahne.tema.kagit
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.gezinme.Hedef
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.Simge
import dev.eren.ajanda.ekran.sahne.tema.Simgeler
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Alt çubuk (DEFTER.md §6.11; davranış SAHNE.md §3.5): defterin **cilt şeridi**. Ekranın altında ortalı `cilt`
 * (= `murekkep`) şerit, 4 dp köşe, `golge3`, 64 dp (6 dp yan, 8 dp üst/alt pay + 48 dp öğe). Sekmeler `ciltYazi`
 * simge ve yazı; seçili olmayanlar %72. Seçili sekmenin içeriğinin altında 2 dp el çizimi alt çizgi ([elAltCizgisi],
 * `ciltYazi`) `kagit()` yayıyla sekmeden sekmeye kayar. Sağda **kâğıt etiket** "+" (56 × 48, `kagit` + doku, 4 dp, içinde
 * 24 dp `maviKalem` artı, çizgi 2.4 dp): artı = plana ekle.
 *
 * Üç sekme yazılarıyla 360 dp'ye sığmaz: yalnız seçili sekme yazısını gösterir, ötekiler simgedir (seçim değişince
 * yazı açılır). Yazı ölçeği 1.3 ve üstündeyse hiçbir sekme yazı göstermez ve seçili sekme yalnız alt çizgiyle belirir
 * (SAHNE.md §10.2). TalkBack her sekmeyi adıyla, `Role.Tab` ve seçili durumuyla okur.
 *
 * Konum ve sistem çubuğu payı çağıranın işi (bkz. `SahneKok`).
 */
@Composable
fun SahneCubugu(
    secili: Hedef.Sekme,
    onSekme: (Hedef.Sekme) -> Unit,
    onYeni: () -> Unit,
    modifier: Modifier = Modifier,
    artiEtkilesimi: MutableInteractionSource? = null,
) {
    val d = Sahne.defter
    val olcu = Sahne.olcu
    val hareket = Sahne.hareket
    val yaziYok = LocalDensity.current.fontScale >= 1.3f
    // Sekme içeriklerinin (simge + yazı) kökteki yatay yeri ve genişliği (px); alt çizgi bunlara kayar.
    val yerler = remember { mutableStateMapOf<Hedef.Sekme, Pair<Float, Int>>() }
    val kutuX = remember { mutableFloatStateOf(0f) }
    val cizgiX = remember { Animatable(0f) }
    val cizgiG = remember { Animatable(0f) }
    val hedefYer = yerler[secili]
    LaunchedEffect(hedefYer) {
        val (x, g) = hedefYer ?: return@LaunchedEffect
        if (cizgiG.value == 0f) {
            cizgiX.snapTo(x); cizgiG.snapTo(g.toFloat())
        } else {
            launch { cizgiX.animateTo(x, hareket.kagit()) }
            launch { cizgiG.animateTo(g.toFloat(), hareket.kagit()) }
        }
    }
    Box(
        modifier
            .kagitGolgesi(olcu.golge3, olcu.kose)
            .clip(olcu.kose)
            .background(d.cilt)
            .onPlaced { kutuX.floatValue = it.positionInRoot().x }
            .padding(horizontal = 6.dp, vertical = 8.dp),
    ) {
        if (cizgiG.value > 0f) {
            val yog = LocalDensity.current
            Box(
                Modifier
                    .offset { IntOffset((cizgiX.value - kutuX.floatValue - with(yog) { 6.dp.toPx() }).roundToInt(), with(yog) { 38.dp.roundToPx() }) }
                    .width(with(yog) { cizgiG.value.toDp() })
                    .height(6.dp)
                    .elAltCizgisi(d.ciltYazi, tohum = "cubuk"),
            )
        }
        // Odak çerçevesi cilt üstünde temanın mürekkebiyle görünmez (cilt = mürekkep): sekmelerde `ciltYazi`.
        val sekmeIzi = remember(d, hareket) { BasmaIzi(d.ciltYazi, hareket) }
        CompositionLocalProvider(LocalIndication provides sekmeIzi) { Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Genişlik sınırlıyken önce "+" ve seçili olmayan sekmeler ölçülür (her biri en az 48 dp); seçili
            // sekmenin yazısı kalan yere sığarsa görünür, sığmazsa yalnız simge kalır. Hiçbir dokunma hedefi 48 dp'nin altına inmez.
            Row(Modifier.selectableGroup().weight(1f, fill = false), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (s in Hedef.Sekme.entries) {
                    val sec = s == secili
                    Row(
                        Modifier
                            .then(if (sec) Modifier.weight(1f, fill = false) else Modifier)
                            .height(48.dp)
                            .widthIn(min = 48.dp)
                            .clip(olcu.kose)
                            .selectable(selected = sec, role = Role.Tab, onClick = { onSekme(s) })
                            .semantics { contentDescription = s.ad }
                            .animateContentSize(hareket.kagit())
                            .padding(horizontal = if (sec && !yaziYok) 18.dp else 14.dp)
                            .alpha(if (sec) 1f else 0.72f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        // Yazı sığarsa tam görünür, sığmazsa hiç görünmez (yarım "Tari…" yerine yalnız simge).
                        Layout(
                            modifier = Modifier.onPlaced { yerler[s] = it.positionInRoot().x to it.size.width },
                            content = {
                                Simge(s.simge(), aciklama = null, modifier = Modifier.requiredSize(20.dp), renk = d.ciltYazi)
                                if (sec && !yaziYok) {
                                    Metin(
                                        s.ad,
                                        stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight.SemiBold),
                                        renk = d.ciltYazi,
                                        satirSiniri = 1,
                                        modifier = Modifier.clearAndSetSemantics {},
                                    )
                                }
                            },
                        ) { olculer, c ->
                            val ikon = olculer[0].measure(Constraints())
                            val yazi = olculer.getOrNull(1)?.measure(Constraints(maxHeight = c.maxHeight))
                            val bosluk = 8.dp.roundToPx()
                            val sigar = yazi != null && ikon.width + bosluk + yazi.width <= c.maxWidth
                            val g = if (sigar) ikon.width + bosluk + yazi!!.width else ikon.width
                            val y = maxOf(ikon.height, if (sigar) yazi!!.height else 0)
                            layout(g, y) {
                                ikon.place(0, (y - ikon.height) / 2)
                                if (sigar) yazi!!.place(ikon.width + bosluk, (y - yazi.height) / 2)
                            }
                        }
                    }
                }
            }
            ArtiEtiketi(onYeni, artiEtkilesimi)
        } }
    }
}

/** Artı: kâğıt etiket (56 × 48, `kagit` + doku, 4 dp), içinde `maviKalem` "+" (24 dp, çizgi 2.4 dp). */
@Composable
private fun ArtiEtiketi(onYeni: () -> Unit, etkilesim: MutableInteractionSource?) {
    val d = Sahne.defter
    // Kâğıt etiket üstünde odak çerçevesi artının kalemiyle (mavi/kâğıt 6.16 / 7.57).
    val hareket = Sahne.hareket
    val iz = remember(d, hareket) { BasmaIzi(d.maviKalem, hareket) }
    Box(
        Modifier
            .requiredSize(width = 56.dp, height = 48.dp)
            .clip(Sahne.olcu.kose)
            .kagitDokusu(zemin = d.kagit)
            .clickable(interactionSource = etkilesim, indication = iz, role = Role.Button, onClick = onYeni)
            .semantics { contentDescription = "Yeni kayıt" },
        contentAlignment = Alignment.Center,
    ) {
        val mavi = d.maviKalem
        Canvas(Modifier.size(24.dp)) {
            val k = 2.4.dp.toPx()
            val u = 4.dp.toPx()
            val o = size.width / 2f
            drawLine(mavi, Offset(o, u), Offset(o, size.height - u), strokeWidth = k, cap = StrokeCap.Round)
            drawLine(mavi, Offset(u, o), Offset(size.width - u, o), strokeWidth = k, cap = StrokeCap.Round)
        }
    }
}

fun Hedef.Sekme.simge() = when (this) {
    Hedef.Sekme.BUGUN -> Simgeler.Gun
    Hedef.Sekme.TAKVIM -> Simgeler.Takvim
    Hedef.Sekme.TARIHSIZ -> Simgeler.Tarihsiz
}
