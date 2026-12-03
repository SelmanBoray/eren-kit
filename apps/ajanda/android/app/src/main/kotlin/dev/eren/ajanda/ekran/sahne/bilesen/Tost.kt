package dev.eren.ajanda.ekran.sahne.bilesen

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.AccessibilityManager
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.kagit
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Tostun içeriği. [no] her gösterimde farklı: aynı metin art arda gelse de süre yeniden başlar.
 * [sure]: ekranda kalacağı ms; `null` ise [TostDurumu.sure]. [onKalan]: kalan süre azaldıkça (en çok
 * [TostDurumu.ADIM_MS]'de bir) çağrılır; ekran yeniden kurulunca tost kaldığı yerden sürsün diye.
 */
@Immutable
data class TostIcerigi(
    val no: Long,
    val mesaj: String,
    val eylem: String?,
    val onEylem: () -> Unit,
    val hata: Boolean = false,
    val sure: Long? = null,
    val onKalan: (Long) -> Unit = {},
)

/**
 * Tost durumu (SAHNE.md §5.13): aynı anda bir tost; yenisi eskisinin yerini alır.
 * Eylemli tost 4200 ms, eylemsiz 2200 ms kalır; TalkBack açıkken sistemin önerdiği süre kadar.
 */
@Stable
class TostDurumu {
    var gorunen: TostIcerigi? by mutableStateOf(null)
        private set
    private var sayac = 0L

    fun goster(
        mesaj: String,
        eylem: String? = null,
        hata: Boolean = false,
        sure: Long? = null,
        onKalan: (Long) -> Unit = {},
        onEylem: () -> Unit = {},
    ) {
        gorunen = TostIcerigi(++sayac, mesaj, eylem, onEylem, hata, sure, onKalan)
    }

    /**
     * Tostun eylemi ("Geri al"): yalnız [no]'lu tost hâlâ görünüyorsa ve bir kez. Tost hemen kapanır; sönerken
     * (200 ms) ya da aynı karede gelen ikinci dokunuş bir şey yapmaz.
     */
    fun eylem(no: Long) {
        val t = gorunen ?: return
        if (t.no != no) return
        gorunen = null
        t.onEylem()
    }

    fun kapat(no: Long? = null) {
        if (no == null || gorunen?.no == no) gorunen = null
    }

    companion object {
        const val EYLEMLI_MS = 4200L
        const val EYLEMSIZ_MS = 2200L

        /** Kalan sürenin bildirildiği adım. */
        const val ADIM_MS = 100L

        /** Tostun süresi: eylemliyse 4200, değilse 2200 ms; TalkBack açıksa sistemin önerdiği süre (§5.13). */
        fun sure(eylemli: Boolean, erisim: AccessibilityManager?): Long {
            val sure = if (eylemli) EYLEMLI_MS else EYLEMSIZ_MS
            return erisim?.calculateRecommendedTimeoutMillis(sure, containsIcons = false, containsText = true, containsControls = eylemli) ?: sure
        }
    }
}

/**
 * Tostun çizildiği yer (DEFTER.md §6.12): kâğıt **kenar fişi**: `kagitKart` + doku, 4 dp, `golge3`, −0.5° eğik; metin
 * Ysabeau `murekkep`; eylem ("Geri al") metin bağlantısı. Hata tostunun solunda 3 dp `kirmiziKalem` dikey çizgi (renk
 * dışı kanal: metnin kendisi). Giriş `kagit()` yayıyla 24 dp aşağıdan kayarak ve 220 ms'de belirerek (görünen tostun
 * yerine yenisi gelirse fiş yerinde kalır, kaymaz); çıkış 160 ms
 * solma (hareket azaltılmışsa anında; SAHNE.md §6). Konumu çağıran verir (alt çubuğun 10 dp üstü). TalkBack:
 * kibar canlı bölge.
 */
@Composable
fun TostAlani(durum: TostDurumu, modifier: Modifier = Modifier, eylemEtkilesimi: MutableInteractionSource? = null) {
    val hareket = Sahne.hareket
    val d = Sahne.defter
    val erisim = LocalAccessibilityManager.current
    val yog = LocalDensity.current
    // Ekranda kalan içerik (sönerken de çizilsin).
    var cizilen by remember { mutableStateOf<TostIcerigi?>(null) }
    val gorunurluk = remember { Animatable(0f) }
    val kayma = remember { Animatable(1f) }
    val hedef = durum.gorunen
    LaunchedEffect(hedef) {
        if (hedef != null) {
            // Görünen (ya da sönmekte olan) fişin yerine yenisi gelirse fiş yerinde kalır, yalnız metni değişir: aşağıdan
            // kayma yalnız ekranda tost yokken. Okuma, görünürlük yayı başlamadan.
            val gizliydi = gorunurluk.value <= 0f
            cizilen = hedef
            launch { gorunurluk.animateTo(1f, hareket.yumusak(220)) }
            launch {
                if (!hareket.uzamsal) kayma.snapTo(0f)
                else {
                    if (gizliydi) kayma.snapTo(1f)
                    kayma.animateTo(0f, hareket.kagit())
                }
            }
            // Süre adım adım sayılır (kare saatiyle aynı zaman): ekran giderse kalan süre bilinir.
            var kalan = hedef.sure ?: TostDurumu.sure(hedef.eylem != null, erisim)
            hedef.onKalan(kalan)
            while (kalan > 0) {
                val adim = minOf(kalan, TostDurumu.ADIM_MS)
                delay(adim)
                kalan -= adim
                hedef.onKalan(kalan)
            }
            durum.kapat(hedef.no)
        } else {
            gorunurluk.animateTo(0f, hareket.yumusak(160))
            cizilen = null
        }
    }
    val t = cizilen ?: return
    // Sönen tost (artık görünen değil) dokunulmaz.
    val etkin = durum.gorunen?.no == t.no
    val kose = Sahne.olcu.kose
    Box(modifier, contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .graphicsLayer {
                    alpha = gorunurluk.value.coerceIn(0f, 1f)
                    translationY = kayma.value * with(yog) { 24.dp.toPx() }
                    rotationZ = TOST_EGIMI
                }
                .widthIn(max = 480.dp)
                .heightIn(min = 52.dp)
                .kagitGolgesi(Sahne.olcu.golge3, kose)
                .clip(kose)
                .kagitDokusu(zemin = d.kagitKart, doku = 0.5f, kayma = kagitKaymasi(t.no))
                .then(if (t.hata) Modifier.solKalemCizgisi(d.kirmiziKalem) else Modifier)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .padding(start = 18.dp, end = if (t.eylem != null) 6.dp else 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Metin(
                t.mesaj,
                stil = Sahne.yazi.etiket,
                renk = d.murekkep,
                satirSiniri = 2,
                modifier = Modifier.weight(1f, fill = false).padding(vertical = 12.dp),
            )
            if (t.eylem != null) {
                MetinBaglantisi(t.eylem, onClick = { durum.eylem(t.no) }, etkin = etkin, etkilesim = eylemEtkilesimi, modifier = Modifier.padding(end = 6.dp))
            }
        }
    }
}

/** Tost fişinin eğimi (derece). */
private const val TOST_EGIMI = -0.5f
