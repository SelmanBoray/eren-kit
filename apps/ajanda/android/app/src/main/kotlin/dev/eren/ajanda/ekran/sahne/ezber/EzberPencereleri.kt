package dev.eren.ajanda.ekran.sahne.ezber

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.eren.ajanda.ekran.sahne.kagit.kagitDokusu
import dev.eren.ajanda.ekran.sahne.kagit.KagitKart
import dev.eren.ajanda.ekran.sahne.kagit.KagitKose
import dev.eren.ajanda.ekran.sahne.kagit.MetinBaglantisi
import dev.eren.ajanda.ekran.sahne.kulis.KulisDugmesi
import dev.eren.ajanda.ekran.sahne.tema.defter
import dev.eren.ajanda.ekran.sahne.tema.kagit
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ezber.Isaret
import kotlinx.coroutines.launch

const val EZBER_PENCERESI = "ezber_penceresi"
const val ONAY_DUGMESI = "ezber_onay_dugmesi"
const val VAZGEC_DUGMESI = "ezber_vazgec_dugmesi"
const val AD_ALANI_ETIKETI = "ezber_ad_alani"

/** Açık pencereyi çizer (yoksa hiçbir şey). */
@Composable
internal fun EzberPenceresiniCiz(d: EzberDenetleyici) {
    when (val p = d.pencere) {
        null -> Unit
        is EzberPenceresi.UnutOnayi -> OnayPenceresi(
            baslik = EzberMetni.UNUT_BASLIK,
            dugme = EzberMetni.UNUT,
            mesgul = d.mesgul,
            onOnay = d::unutOnayla,
            onVazgec = d::pencereyiKapat,
        ) {
            // Silinecek olanı motorun sayılı cümlesi söyler (EZBER.md §2.5).
            Metin(p.ozet.metin, stil = Sahne.kulisYazi.govde, renk = Sahne.defter.murekkep)
            Metin(EzberMetni.GERI_ALINMAZ, stil = Sahne.kulisYazi.govde, renk = Sahne.defter.murekkep)
            Spacer(Modifier.size(8.dp))
            // Hassas maddede (arama sözcüğü) pencere sözcüksüz cümleyi gösterir: onay penceresi sözcüğü açmaz.
            Metin(p.madde.ortuluCumle ?: p.madde.cumle, stil = Sahne.kulisYazi.kucuk, renk = Sahne.defter.kursun)
        }
        EzberPenceresi.SilOnayi -> OnayPenceresi(
            baslik = EzberMetni.SIL_BASLIK,
            dugme = EzberMetni.SIL,
            mesgul = d.mesgul,
            onOnay = d::silOnayla,
            onVazgec = d::pencereyiKapat,
        ) {
            Metin(EzberMetni.SIL_METNI, stil = Sahne.kulisYazi.govde, renk = Sahne.defter.murekkep)
            Metin(EzberMetni.GERI_ALINMAZ, stil = Sahne.kulisYazi.govde, renk = Sahne.defter.murekkep)
            Spacer(Modifier.size(8.dp))
            Metin(EzberMetni.SIL_KALANLAR, stil = Sahne.kulisYazi.kucuk, renk = Sahne.defter.kursun)
        }
        is EzberPenceresi.Duzelt -> DuzeltPenceresi(
            ilk = p.madde.nesneAdi.orEmpty(),
            duzeltilmis = p.madde.isaret == Isaret.DUZELTILDI,
            onKaydet = { d.duzelt(p.madde, it) },
            onEskiAd = { d.duzelt(p.madde, null) },
            onVazgec = d::pencereyiKapat,
        )
    }
}

/**
 * Geri dönüşsüz eylemin onayı (Kulis'in "geçmişi sil" onayıyla aynı dil): kâğıt kart hafif eğik düşer ve oturur
 * (`kagit`; azaltta yerinde), başlık, gövde, "Vazgeç" önce (odak sırası), onay düğmesi kırmızı kalem zeminde. Silme
 * sürerken düğmeler kilitli, dışarı dokunmak kapatmaz. Dar ekranda ve büyük yazıda düğmeler alt alta iner.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OnayPenceresi(
    baslik: String,
    dugme: String,
    mesgul: Boolean,
    onOnay: () -> Unit,
    onVazgec: () -> Unit,
    govde: @Composable ColumnScope.() -> Unit,
) {
    val r = Sahne.defter
    PencereZemini(onVazgec = { if (!mesgul) onVazgec() }, baslik = baslik) {
        Column(Modifier.padding(20.dp)) {
            Metin(baslik, Modifier.semantics { heading() }, stil = Sahne.kulisYazi.kulisBolum, renk = r.murekkep)
            Spacer(Modifier.size(10.dp))
            govde()
            Spacer(Modifier.size(20.dp))
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KulisDugmesi(EzberMetni.VAZGEC, { if (!mesgul) onVazgec() }, Modifier.testTag(VAZGEC_DUGMESI), birincil = false)
                Box(
                    Modifier
                        .heightIn(min = 48.dp)
                        .widthIn(min = 72.dp)
                        .clip(KagitKose)
                        .background(r.kirmiziKalem.copy(alpha = if (mesgul) 0.5f else 1f))
                        .clickable(role = Role.Button, enabled = !mesgul, onClick = onOnay)
                        .padding(horizontal = 18.dp)
                        .testTag(ONAY_DUGMESI),
                    contentAlignment = Alignment.Center,
                ) {
                    Metin(dugme, stil = Sahne.kulisYazi.dugme, renk = r.kagit, satirSiniri = 1)
                }
            }
        }
    }
}

/**
 * "Düzelt" (EZBER.md §2.5): yalnız ad taşıyan maddelerde. Tek satırlık ad alanı (eski ad seçili gelir), altında "Verdiğin
 * ad bu telefonda kalır."; "Kaydet" boş adda etkisiz. Daha önce düzeltildiyse "Eski adına dön" motorun adına döner.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DuzeltPenceresi(
    ilk: String,
    duzeltilmis: Boolean,
    onKaydet: (String) -> Unit,
    onEskiAd: () -> Unit,
    onVazgec: () -> Unit,
) {
    val r = Sahne.defter
    var ad by rememberSaveable { mutableStateOf(ilk) }
    val odak = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { odak.requestFocus() } }
    val gecerli = ad.isNotBlank() && ad.trim() != ilk
    PencereZemini(onVazgec = onVazgec, baslik = EzberMetni.DUZELT_BASLIK) {
        Column(Modifier.padding(20.dp)) {
            Metin(EzberMetni.DUZELT_BASLIK, Modifier.semantics { heading() }, stil = Sahne.kulisYazi.kulisBolum, renk = r.murekkep)
            Spacer(Modifier.size(12.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(KagitKose)
                    .kagitDokusu(r.kagit, doku = 0.5f)
                    .border(1.dp, r.cizgi, KagitKose)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                BasicTextField(
                    value = ad,
                    onValueChange = { ad = it.replace('\n', ' ') },
                    singleLine = true,
                    textStyle = Sahne.yazi.govdeBuyuk.copy(color = r.murekkep),
                    cursorBrush = SolidColor(r.murekkep),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (gecerli) onKaydet(ad) }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(odak)
                        .semantics { contentDescription = EzberMetni.AD_ALANI }
                        .testTag(AD_ALANI_ETIKETI),
                )
            }
            Spacer(Modifier.size(6.dp))
            Metin(EzberMetni.AD_TELEFONDA, stil = Sahne.kulisYazi.kucuk, renk = r.kursun)
            if (duzeltilmis) MetinBaglantisi(EzberMetni.ESKI_ADINA_DON, onClick = onEskiAd)
            Spacer(Modifier.size(16.dp))
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KulisDugmesi(EzberMetni.VAZGEC, onVazgec, Modifier.testTag(VAZGEC_DUGMESI), birincil = false)
                KulisDugmesi(
                    EzberMetni.KAYDET,
                    { if (gecerli) onKaydet(ad) },
                    Modifier.testTag(ONAY_DUGMESI).graphicsLayer { alpha = if (gecerli) 1f else 0.38f },
                )
            }
        }
    }
}

/** Pencerenin zemini: ortada eğik düşüp oturan kâğıt kart; dışına dokunmak [onVazgec]. */
@Composable
private fun PencereZemini(onVazgec: () -> Unit, baslik: String, icerik: @Composable () -> Unit) {
    val h = Sahne.hareket
    Dialog(onDismissRequest = onVazgec, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val g = remember { Animatable(if (h.azalt) 1f else 0f) }
        LaunchedEffect(Unit) { if (!h.azalt) launch { g.animateTo(1f, h.kagit()) } }
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(onVazgec) { detectTapGestures { onVazgec() } }
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            KagitKart(
                Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val v = g.value
                        alpha = v.coerceIn(0f, 1f)
                        translationY = (1f - v) * 24.dp.toPx()
                        rotationZ = (1f - v) * -1.5f
                    }
                    .pointerInput(Unit) { detectTapGestures { } }
                    .semantics { paneTitle = baslik }
                    .testTag(EZBER_PENCERESI),
            ) { icerik() }
        }
    }
}
