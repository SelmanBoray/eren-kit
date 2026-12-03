package dev.eren.ajanda.ekran.sahne.ekranlar

import androidx.compose.animation.core.animate
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.bilesen.YirtikKenar
import dev.eren.ajanda.ekran.sahne.bilesen.kagitDokusu
import dev.eren.ajanda.ekran.sahne.kulis.KulisMetin
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import kotlinx.coroutines.CoroutineScope

/** Çekilen kâğıdın test etiketi. */
const val KULIS_CEKME_KAGIDI = "kulis_cekme_kagidi"

/**
 * "Çek, kulise geç" (KULIS.md §4 G3, §14 dokunuş 6): Bugün listesi en üstteyken aşağı çekilince ekranın üstünden yırtık
 * kenarlı Kulis kâğıdı iner, üstünde Kalam "Bırak, kulise geç". Eşik 96 dp; eşiği geçerken `GestureThresholdActivate`
 * haptiği. Eşik üstünde bırakınca Kulis açılır; altında bırakınca kâğıt `kagitHizli` ile geri çekilir. Liste en üstte
 * değilken çekme listenin kendi kaydırmasıdır (yalnız listenin tüketmediği aşağı kayma kâğıda gider). "Hareketi azalt"ta
 * kâğıt parmağı izler, bırakınca hemen geri kalkar (§9).
 *
 * Erişilebilirlik: hareket kısayoldur; aynı yer Bugün başındaki koçandır (G2).
 */
@Stable
class KulisCekmesi internal constructor(
    private val kapsam: CoroutineScope,
    private val esikPx: Float,
    private val enCokPx: Float,
) {
    /** Kâğıdın indiği boy (px). */
    internal var cekis by mutableFloatStateOf(0f)
        private set
    internal var hareket: SahneHareket = SahneHareket.Tam
    internal var titresim: HapticFeedback? = null
    internal var onKulis: () -> Unit = {}

    /** Eşik geçildi mi (kâğıttaki söz buna göre koyulaşır). */
    var esikte by mutableStateOf(false)
        private set

    private fun cek(yeni: Float) {
        val d = yeni.coerceIn(0f, enCokPx)
        val onceki = esikte
        esikte = d >= esikPx
        if (esikte && !onceki) titresim?.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
        cekis = d
    }

    internal val baglanti = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            // Kâğıt inikken yukarı kaydırma önce kâğıdı toplar.
            if (source != NestedScrollSource.UserInput || available.y >= 0f || cekis <= 0f) return Offset.Zero
            val tuket = maxOf(available.y, -cekis)
            cek(cekis + tuket)
            return Offset(0f, tuket)
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
            // Direnç: kâğıt parmağın yarısı kadar iner.
            cek(cekis + available.y * 0.5f)
            return Offset(0f, available.y)
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (cekis <= 0f) return Velocity.Zero
            val ac = cekis >= esikPx
            esikte = false
            if (ac) onKulis()
            if (hareket.uzamsal) animate(cekis, 0f, animationSpec = hareket.kagitHizli()) { v, _ -> cekis = v } else cekis = 0f
            return available
        }
    }
}

/** [onKulis] `null`: çekme yok (Kulis bağlı değil). */
@Composable
fun rememberKulisCekmesi(onKulis: (() -> Unit)?): KulisCekmesi? {
    if (onKulis == null) return null
    val kapsam = rememberCoroutineScope()
    val d = LocalDensity.current
    val c = remember(kapsam, d) { with(d) { KulisCekmesi(kapsam, ESIK.toPx(), EN_COK.toPx()) } }
    val son by rememberUpdatedState(onKulis)
    c.hareket = Sahne.hareket
    c.titresim = LocalHapticFeedback.current
    c.onKulis = { son() }
    return c
}

fun Modifier.kulisCekmesi(c: KulisCekmesi?): Modifier = if (c == null) this else nestedScroll(c.baglanti)

/**
 * İnen kâğıt: üstten [KulisCekmesi.cekis] kadar, altı yırtık kenar; sözü eşiğe yaklaştıkça belirir (Kalam; eşikte
 * `murekkep`, öncesinde `kursun`). Kart kâğıdı (`kagitKart`, doku 0.5) ve yırtık kenarın altında gölgesi: sayfanın
 * üstüne inen ayrı bir yaprak olarak sayfadan ayrılır. Ortak belirteçler (`Sahne.defter`, `bilesen/Kagit.kt`). Dekoratif.
 */
@Composable
fun BoxScope.KulisCekmeKagidi(c: KulisCekmesi?) {
    if (c == null) return
    val r = Sahne.defter
    val y = Sahne.kulisYazi
    val kenar = 40.dp
    Box(
        Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .clearAndSetSemantics { }
            .layout { m, k ->
                val boy = c.cekis.toInt()
                if (boy <= 0) return@layout layout(k.maxWidth, 0) {}
                val p = m.measure(k.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                layout(p.width, boy) { p.place(0, boy - p.height) }
            }
            .testTag(KULIS_CEKME_KAGIDI),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(EN_COK + kenar).kagitDokusu(zemin = r.kagitKart, doku = 0.5f), contentAlignment = Alignment.BottomCenter) {
                Metin(
                    KulisMetin.BIRAK_KULISE_GEC,
                    Modifier
                        .padding(bottom = 10.dp, start = 24.dp, end = 24.dp)
                        .graphicsLayer {
                            val p = (c.cekis / (ESIK.toPx())).coerceIn(0f, 1f)
                            alpha = p * p
                            rotationZ = -2f * p
                        },
                    stil = y.elNotu.copy(textAlign = TextAlign.Center),
                    renk = if (c.esikte) r.murekkep else r.kursun,
                    satirSiniri = 1,
                )
            }
            // Yırtık kenar aşağı bakar (görselin dişleri yukarıda; ters çevrilir). Altında aynı kenarın gölgesi 1.5 dp
            // aşağıda (Suflörün notlarının emsali): kart kâğıdı sayfadan kenarıyla da ayrılsın.
            Box(Modifier.fillMaxWidth().height(kenar).graphicsLayer { scaleY = -1f }) {
                YirtikKenar(Modifier.fillMaxWidth().height(kenar).offset(y = (-1.5).dp), zemin = r.golge.copy(alpha = r.golge.alpha * 0.6f), doku = 0f)
                YirtikKenar(Modifier.fillMaxWidth().height(kenar), zemin = r.kagitKart, doku = 0.5f)
            }
        }
    }
}

private val ESIK = 96.dp
private val EN_COK = 168.dp

