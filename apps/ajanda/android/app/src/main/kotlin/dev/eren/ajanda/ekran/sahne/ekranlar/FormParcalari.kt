package dev.eren.ajanda.ekran.sahne.ekranlar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.eren.ajanda.ekran.sahne.bilesen.KagitKose
import dev.eren.ajanda.ekran.sahne.bilesen.elElipsi
import dev.eren.ajanda.ekran.sahne.bilesen.kagitDokusu
import dev.eren.ajanda.ekran.sahne.bilesen.kagitKaymasi
import dev.eren.ajanda.ekran.sahne.bilesen.rememberKalemIzi
import dev.eren.ajanda.ekran.sahne.tema.Yazi
import dev.eren.ajanda.ekran.sahne.tema.yaziStili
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
import android.view.HapticFeedbackConstants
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
 * Formun renkleri (DEFTER.md §6.6): form boş bir fiştir; zemin `kagit`, yazı `murekkep` (renkli levha zemini kalktı).
 * Bütün form parçaları bunları okur.
 */
@Immutable
data class FormRenkleri(
    val zemin: Color,
    val yazi: Color,
)

internal val LocalFormRenkleri = staticCompositionLocalOf { FormRenkleri(Color.White, Color.Black) }

/**
 * Formun seçeneği (DEFTER.md §6.6, §4.2). Dokunma alanı 48 dp.
 *
 * - [secimli] (tekli seçimde [Role.RadioButton], çoklu seçimde [Role.Checkbox]): kâğıt formdaki "birini daire içine
 *   alın" seçeneği: düz yazı (Ysabeau 600 16 sp), seçili olmayan `kursun`; seçili olan `murekkep` 700 ve el çizimi
 *   elipsle daire içine alınmış. Seçim değişince eski elips solar, yenisi kalem iziyle çizilir.
 * - [etiket] (örnek başlıklar): 4 dp köşeli, 1 px `cizgi` kenarlı `kagitKart` etiket.
 * - Ötekiler ("Bitiş ekle", "Başka gün…"): ikincil düğme, 4 dp köşe, 1.5 dp `murekkep` çerçeve, zeminsiz.
 */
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
    etiket: Boolean = false,
) {
    val d = Sahne.defter
    val gorunum = LocalView.current
    // DEFTER.md §7.2: seçenek daire içine alınınca (seçili değilken seçilince) CLOCK_TICK; sistem ayarına uyar.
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
        when {
            secimli -> {
                val iz = rememberKalemIzi(secili)
                val renk by animateColorAsState(if (secili) d.murekkep else d.kursun, Sahne.hareket.solma(SECIM_MS), label = "secenek")
                Metin(
                    yazi,
                    stil = SECENEK_STILI.copy(fontWeight = if (secili) FontWeight.Bold else FontWeight.SemiBold),
                    renk = renk,
                    modifier = Modifier
                        .elElipsi(d.murekkep, iz = iz, tohum = yazi, pay = 0.dp)
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                )
            }
            // 4 dp dikey dış pay: 40 dp etiket 48 dp dokunma alanını aynen doldurur; büyük yazıda etiket 40 dp'yi
            // aşınca alt alta kayan satırlar birbirine değmez (FlowRow'da aralarında 8 dp kalır).
            etiket -> Box(
                Modifier
                    .padding(vertical = 4.dp)
                    .heightIn(min = 40.dp)
                    .clip(KagitKose)
                    .kagitDokusu(d.kagitKart, doku = 0.5f, kayma = kagitKaymasi(yazi))
                    .border(1.dp, d.cizgi, KagitKose)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Metin(yazi, stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight.SemiBold), renk = d.murekkep)
            }
            else -> Box(
                Modifier
                    .padding(vertical = 4.dp)
                    .heightIn(min = 40.dp)
                    .clip(KagitKose)
                    .then(if (secili) Modifier.background(d.murekkep) else Modifier)
                    .border(1.5.dp, d.murekkep, KagitKose)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .defaultMinSize(minWidth = 40.dp),
                contentAlignment = Alignment.Center,
            ) {
                Metin(yazi, stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight.SemiBold), renk = if (secili) d.kagit else d.murekkep)
            }
        }
    }
}

private const val SECIM_MS = 120

/** Daire içine alınan seçeneklerin yazısı: Ysabeau 600 16 sp. */
private val SECENEK_STILI = yaziStili(Yazi.Ysabeau, FontWeight.SemiBold, 16.sp, 1.25.em)

/**
 * Zaman türü seçici ("Saatli / Gün içinde / Tarihsiz"; DEFTER.md §6.6): çerçeveli parçalı seçici yerine yan yana düz
 * yazı seçenekler, seçili olan daire içine alınmış ([FormHapi]). Sığmazsa alt satıra kayar (§10.5). Seçili yoksa
 * ([secili] `null`) hiçbiri daire içinde değildir. TalkBack: radyo grubu.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> ParcaliSecici(
    secenekler: List<Pair<T, String>>,
    secili: T?,
    onSec: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((deger, ad) in secenekler) {
            FormHapi(ad, secili = deger == secili, onClick = { onSec(deger) }, rol = Role.RadioButton)
        }
    }
}

/** Bölüm etiketi ("Ne yapacaksın?", "Hatırlatma"): `etiket` 600, `kursun` (DEFTER.md §6.6). */
@Composable
internal fun FormEtiketi(yazi: String, modifier: Modifier = Modifier) {
    Metin(
        yazi,
        stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight.SemiBold),
        renk = Sahne.defter.kursun,
        modifier = modifier,
    )
}

/**
 * Alanın sorun metni: TalkBack kibarca okur (canlı bölge). Belirgin not ("Kaydetmeden önce saate bak …", hata)
 * `murekkep` 600 ve solunda 3 dp `kirmiziKalem` dikey çizgi (DEFTER.md §6.6, §6.13); renk tek başına anlam taşımaz
 * (çizgi ve kalın yazı). [soluk] bilgi notu: `kursun`, çizgisiz.
 */
@Composable
internal fun FormSorunMetni(mesaj: String?, modifier: Modifier = Modifier, soluk: Boolean = false) {
    if (mesaj == null) return
    val d = Sahne.defter
    Row(
        modifier
            .height(IntrinsicSize.Min)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.Top,
    ) {
        if (!soluk) {
            Box(
                Modifier
                    .padding(top = 2.dp, bottom = 2.dp, end = 10.dp)
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(d.kirmiziKalem),
            )
        }
        Metin(
            mesaj,
            stil = Sahne.yazi.etiket.copy(fontWeight = if (soluk) FontWeight.Medium else FontWeight.SemiBold),
            renk = if (soluk) d.kursun else d.murekkep,
        )
    }
}

/** Büyük düğme ("Ekle"; DEFTER.md §6.6: 58 dp, 4 dp köşe, `murekkep` dolu, `kagit` yazı; ikincil 1.5 dp çerçeve). */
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
            .clip(Sahne.olcu.kose)
            .then(if (dolu) Modifier.background(r.yazi) else Modifier.border(1.5.dp, r.yazi, Sahne.olcu.kose))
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

/** İnce ayraç çizgisi (başlık alanının altı 1.5 dp `murekkep` defter satırı; DEFTER.md §6.6). */
@Composable
internal fun FormCizgi(kalinlik: Dp, modifier: Modifier = Modifier, renk: Color = LocalFormRenkleri.current.yazi) {
    Box(modifier.fillMaxWidth().heightIn(min = kalinlik).background(renk))
}

internal fun lerp(a: Color, b: Color, t: Float): Color = androidx.compose.ui.graphics.lerp(a, b, t)
