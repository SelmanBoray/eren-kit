package dev.eren.ajanda.ekran.sahne.ekranlar

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import kotlin.math.roundToInt

/**
 * Formun renkleri: zemin önerilen takımın `b`'si, yazı `i` (SAHNE.md §3.8). Bütün form parçaları bunları okur; renkler
 * öneri değişince yumuşakça geçer (zemin 450 ms, yazı 300 ms; §5.11).
 */
@Immutable
data class FormRenkleri(
    val zemin: Color,
    val yazi: Color,
    /** Önerilen çizimin takımı (mezura şeridi takımdan boyanır, SAHNE.md §8.4). */
    val takim: dev.eren.ajanda.ekran.sahne.tema.LevhaTakimi? = null,
)

internal val LocalFormRenkleri = staticCompositionLocalOf { FormRenkleri(Color.White, Color.Black) }

/** Hap (SAHNE.md §3.8: 40 dp görünür, 2 dp çerçeve; seçili `i` dolgu / `b` yazı). Dokunma alanı 48 dp. */
@Composable
internal fun FormHapi(
    yazi: String,
    secili: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    rol: Role = Role.Button,
    /** Seçim türü: tekli seçimde [Role.RadioButton] (`selectable`), çoklu seçimde [Role.Checkbox] (`toggleable`). */
    secimli: Boolean = true,
    aciklama: String? = null,
    etkin: Boolean = true,
) {
    val r = LocalFormRenkleri.current
    val hareket = Sahne.hareket
    val dolum by animateFloatAsState(if (secili) 1f else 0f, if (hareket.azalt) snap() else hareket.yayHizli(), label = "hap")
    val zemin = lerp(r.zemin, r.yazi, dolum.coerceIn(0f, 1f))
    val yaziRengi = lerp(r.yazi, r.zemin, dolum.coerceIn(0f, 1f))
    val gorunum = LocalView.current
    // Seçili değilken seçilince hafif dokunsal tık (CLOCK_TICK); sistemin dokunsal geri bildirim ayarına uyar.
    val secerek = {
        if (!secili) gorunum.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        onClick()
    }
    val tiklama = when {
        !secimli -> Modifier.clickable(enabled = etkin, role = rol, onClick = onClick)
        rol == Role.Checkbox -> Modifier.toggleable(value = secili, enabled = etkin, role = rol) { secerek() }
        else -> Modifier.selectable(selected = secili, enabled = etkin, role = rol, onClick = secerek)
    }
    Box(
        modifier
            .heightIn(min = Sahne.olcu.dokunma)
            .then(tiklama)
            .then(if (aciklama != null) Modifier.semantics { contentDescription = aciklama } else Modifier)
            .graphicsLayer { alpha = if (etkin) 1f else 0.45f },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .heightIn(min = 40.dp)
                .graphicsLayer { val s = 1f + 0.04f * (dolum - dolum.coerceIn(0f, 1f)); scaleX = s; scaleY = s }
                .clip(Sahne.olcu.hap)
                .background(zemin)
                .border(2.dp, r.yazi, Sahne.olcu.hap)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .defaultMinSize(minWidth = 40.dp),
            contentAlignment = Alignment.Center,
        ) {
            Metin(yazi, stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight.SemiBold), renk = yaziRengi)
        }
    }
}

/**
 * Parçalı seçici (zaman türü; SAHNE.md §3.8): 2 dp çerçeve, 3 dp iç pay, 42 dp parçalar; seçili parçanın altında `i`
 * renkli dolgu kayar (leke yayı, §5.11). Seçili yoksa ([secili] `null`) dolgu görünmez. TalkBack: radyo grubu.
 */
@Composable
internal fun <T> ParcaliSecici(
    secenekler: List<Pair<T, String>>,
    secili: T?,
    onSec: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val r = LocalFormRenkleri.current
    val hareket = Sahne.hareket
    val i = secenekler.indexOfFirst { it.first == secili }
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .border(2.dp, r.yazi, Sahne.olcu.hap)
            .padding(3.dp)
            .selectableGroup(),
    ) {
        val parca = maxWidth / secenekler.size
        val x by animateDpAsState(parca * i.coerceAtLeast(0), hareket.yay(), label = "dolgu")
        val gorunur by animateFloatAsState(if (i >= 0) 1f else 0f, hareket.solma(), label = "dolguGorunur")
        Box(
            Modifier
                .offset { IntOffset(x.roundToPx(), 0) }
                .width(parca)
                .heightIn(min = 42.dp)
                .graphicsLayer { alpha = gorunur }
                .clip(Sahne.olcu.hap)
                .background(r.yazi),
        )
        Row(Modifier.fillMaxWidth()) {
            secenekler.forEachIndexed { j, (deger, ad) ->
                val sec = j == i
                val yazi by animateColorAsState(if (sec) r.zemin else r.yazi, hareket.solma(220), label = "parcaYazi")
                Box(
                    Modifier
                        .width(parca)
                        .heightIn(min = maxOf(42.dp, Sahne.olcu.dokunma - 6.dp))
                        .clip(Sahne.olcu.hap)
                        .selectable(selected = sec, role = Role.RadioButton) { onSec(deger) },
                    contentAlignment = Alignment.Center,
                ) {
                    Metin(
                        ad,
                        stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
                        renk = yazi,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

/** Bölüm etiketi ("Ne yapacaksın?", "Hatırlatma"): `etiket` 600, %85 (SAHNE.md §3.8). */
@Composable
internal fun FormEtiketi(yazi: String, modifier: Modifier = Modifier) {
    Metin(
        yazi,
        stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight.SemiBold),
        renk = LocalFormRenkleri.current.yazi.copy(alpha = 0.85f),
        modifier = modifier,
    )
}

/**
 * Alanın sorun metni: TalkBack kibarca okur (canlı bölge). Levha takımında kırmızı her zeminde okunmadığı için renk
 * değil, kalın yazı ve önündeki işaret ayırır ("Renk tek başına anlam taşımaz", §10.3).
 */
@Composable
internal fun FormSorunMetni(mesaj: String?, modifier: Modifier = Modifier, soluk: Boolean = false) {
    if (mesaj == null) return
    val r = LocalFormRenkleri.current
    Row(modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.Top) {
        if (!soluk) {
            Box(
                Modifier
                    .padding(top = 3.dp, end = 8.dp)
                    .width(14.dp)
                    .heightIn(min = 14.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(r.yazi),
                contentAlignment = Alignment.Center,
            ) {
                Metin("!", stil = Sahne.yazi.kucuk.copy(fontWeight = FontWeight.Bold), renk = r.zemin)
            }
        }
        Metin(
            mesaj,
            stil = Sahne.yazi.etiket.copy(fontWeight = if (soluk) FontWeight.Medium else FontWeight.SemiBold),
            renk = if (soluk) r.yazi.copy(alpha = 0.7f) else r.yazi,
        )
    }
}

/** Büyük düğme ("Ekle"; SAHNE.md §3.8: 58 dp, tam yuvarlak, `i` zemin, `b` yazı, 700 19 sp). */
@Composable
internal fun FormBuyukDugme(
    yazi: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    etkin: Boolean = true,
    mesgul: Boolean = false,
    dolu: Boolean = true,
) {
    val r = LocalFormRenkleri.current
    val hareket = Sahne.hareket
    val solgun by animateFloatAsState(if (etkin && !mesgul) 1f else 0.55f, hareket.solma(), label = "dugme")
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = if (dolu) 58.dp else Sahne.olcu.dokunma)
            .clip(Sahne.olcu.hap)
            .then(if (dolu) Modifier.background(r.yazi) else Modifier)
            .clickable(enabled = etkin && !mesgul, role = Role.Button, onClick = onClick)
            .graphicsLayer { alpha = solgun },
        contentAlignment = Alignment.Center,
    ) {
        Metin(
            yazi,
            stil = if (dolu) Sahne.yazi.dugmeBuyuk.copy(fontSize = Sahne.yazi.kartBaslik.fontSize) else Sahne.yazi.etiket.copy(fontWeight = FontWeight.SemiBold),
            renk = if (dolu) r.zemin else r.yazi,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
    }
}

/**
 * Boş başlıkla "Ekle": alan sallanır (0, −8, +7, 0 dp; 300 ms; SAHNE.md §5.11). [tetik] her artışında bir kez oynar;
 * hareket azaltılmışsa hiç oynamaz (odak ve sorun metni yeter, §6).
 */
internal fun Modifier.sallanma(tetik: Int): Modifier = composed {
    val hareket = Sahne.hareket
    val x = remember { Animatable(0f) }
    val yogunluk = LocalDensity.current
    LaunchedEffect(tetik) {
        if (tetik > 0 && hareket.uzamsal) {
            x.snapTo(0f)
            x.animateTo(0f, keyframes {
                durationMillis = 300
                0f at 0
                -8f at 75
                7f at 150
                -3f at 225
                0f at 300
            })
        }
    }
    offset { IntOffset((x.value * yogunluk.density).roundToInt(), 0) }
}

/**
 * Satırların açılış kademesi (SAHNE.md §5.11): 30 dp aşağıdan ve saydamdan, yayla; gecikme `180 + i × 50` ms. [oyna]
 * yanlışsa (döndürmeden dönüş, hareket azaltılmış) son hâlinde başlar.
 */
internal fun Modifier.kademeliGiris(sira: Int, oyna: Boolean): Modifier = composed {
    val hareket = Sahne.hareket
    val canli = oyna && hareket.uzamsal
    val ilerleme = remember { Animatable(if (canli) 0f else 1f) }
    val yogunluk = LocalDensity.current
    LaunchedEffect(Unit) {
        if (ilerleme.value < 1f) {
            kotlinx.coroutines.delay(hareket.kademe(sira, adimMs = 50, ilkMs = 180).toLong())
            ilerleme.animateTo(1f, hareket.yay())
        }
    }
    graphicsLayer {
        val p = ilerleme.value
        translationY = (1f - p) * 30f * yogunluk.density
        alpha = p.coerceIn(0f, 1f)
    }
}

/** İnce ayraç çizgisi (başlık alanının altı 3 dp; SAHNE.md §3.8). */
@Composable
internal fun FormCizgi(kalinlik: Dp, modifier: Modifier = Modifier, renk: Color = LocalFormRenkleri.current.yazi) {
    Box(modifier.fillMaxWidth().heightIn(min = kalinlik).background(renk))
}

internal fun lerp(a: Color, b: Color, t: Float): Color = androidx.compose.ui.graphics.lerp(a, b, t)
