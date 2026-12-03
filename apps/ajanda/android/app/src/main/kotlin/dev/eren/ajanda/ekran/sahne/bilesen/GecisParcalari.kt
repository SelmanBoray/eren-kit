package dev.eren.ajanda.ekran.sahne.bilesen

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import kotlinx.coroutines.launch

/** Geçiş penceresinin giriş hareketi (AYARLAR.md §2.3, §6; SAHNE.md §6): azaltılmış harekette ölçek yok, yalnız solma. */
internal object GecisHareketi {
    const val SOLMA_MS = 200

    /** Pencere içeriğinin başlangıç ölçeği: `YAY` ile 0.96 → 1; hareket azaltılmışsa hiç büyümez. */
    fun ilkOlcek(h: SahneHareket): Float = if (h.uzamsal) 0.96f else 1f
}

/** Testler için: pencere içeriğinin o anki ölçeği ve saydamlığı (hareketin kendisi; okunmaz, TalkBack'e gitmez). */
internal val GecisOlcegi = SemanticsPropertyKey<Float>("GecisOlcegi")
internal var SemanticsPropertyReceiver.gecisOlcegi by GecisOlcegi
internal val GecisSaydamligi = SemanticsPropertyKey<Float>("GecisSaydamligi")
internal var SemanticsPropertyReceiver.gecisSaydamligi by GecisSaydamligi

/** Metin düğmesinin adı (kart ve pencere): kullanıcı metni Kol B'nin, düğme Sahne'nin. */
const val GECIS_TAMAM = "Tamam"

/**
 * Bağlantı geçişinin kartı (AYARLAR.md §6): Bugün'ün başında, durum şeritlerinin üstünde; yüzey zemininde, solda
 * içi boş bilgi noktası, kalın başlık, satırlar ve sağ altta çerçeveli "Tamam". Kart yalnız bilgidir.
 *
 * TalkBack: başlık ve satırlar tek odak (başlık `heading`); "Tamam" ayrı düğme, başlığıyla okunur. Açılışta
 * duyurulmaz (Bugün'ün başındadır).
 *
 * [onCizildi]: kart ilk kez ekranda çizilince bir kez (uygulamanın işareti ondan sonra yazılır).
 */
@Composable
fun GecisKarti(
    baslik: String,
    satirlar: List<String>,
    onTamam: () -> Unit,
    onCizildi: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cizildi by rememberUpdatedState(onCizildi)
    LaunchedEffect(Unit) { cizildi() }
    // DEFTER.md §6.14: geçiş bir "devir biletidir": solda delikli koçan kenarı, gövde kâğıt kart.
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
    KocanKenari(Modifier.width(8.dp).fillMaxHeight())
    KagitKart(Modifier.weight(1f), kayma = kagitKaymasi(baslik), kenar = kartKenari(), sekil = RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 4.dp, top = 14.dp, bottom = 4.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(end = 12.dp)
                .semantics(mergeDescendants = true) {},
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BilgiNoktasi()
                Metin(
                    baslik,
                    stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight.SemiBold),
                    renk = Sahne.renk.murekkep,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
            }
            for (s in satirlar) {
                Metin(s, stil = Sahne.yazi.govde, renk = Sahne.renk.soluk, modifier = Modifier.padding(top = 6.dp, start = 19.dp))
            }
        }
        HapDugme(
            GECIS_TAMAM,
            onClick = onTamam,
            dolu = false,
            onayDugmesi = true,
            modifier = Modifier
                .align(Alignment.End)
                .semantics { contentDescription = "$GECIS_TAMAM: $baslik" },
        )
    }
    }
    }
}

/** İçi boş nokta: bilgi (uyarı değil); rengi soluk yazı rengi. */
@Composable
private fun BilgiNoktasi() {
    Box(
        Modifier
            .size(9.dp)
            .clip(CircleShape)
            .border(2.dp, Sahne.defter.kursun, CircleShape),
    )
}

/**
 * Mutlaka görülmesi gereken geçişin penceresi (`DEPO_DEGISTI`; AYARLAR.md §6): [SahnePenceresi]'nin görünümü
 * (ortada, zemin renginde, büyük yarıçap; başlık, kayan gövde, altta tek dolu "Tamam"), ama dışına dokunmak
 * kapatmaz. Geri tuşu "Tamam" sayılır (pencere görülmüştür).
 *
 * Hareket: içerik `YAY` ile 0.96 → 1 büyüyerek ve solarak gelir; azaltılmış harekette yalnız kısa solma
 * ([GecisHareketi]). [girisOynasin] yanlışsa (döndürmeden sonra; pencere zaten görülmüştü) hareketsiz çizilir.
 *
 * TalkBack: pencerenin adı başlıktır (`paneTitle`), açılınca odak başlığa gider (başlık `heading`), gövde sırayla
 * okunur.
 *
 * [onCizildi]: pencere ilk kez çizilince bir kez (uygulamanın işareti ondan sonra yazılır).
 */
@Composable
fun GecisPenceresi(
    baslik: String,
    satirlar: List<String>,
    girisOynasin: Boolean,
    onTamam: () -> Unit,
    onCizildi: () -> Unit,
) {
    val h = Sahne.hareket
    val cizildi by rememberUpdatedState(onCizildi)
    Dialog(onDismissRequest = onTamam, properties = DialogProperties(dismissOnClickOutside = false)) {
        val olcek = remember { Animatable(if (girisOynasin) GecisHareketi.ilkOlcek(h) else 1f) }
        val alfa = remember { Animatable(if (girisOynasin) 0f else 1f) }
        val odak = remember { FocusRequester() }
        LaunchedEffect(Unit) {
            cizildi()
            // Odak başlığa: TalkBack pencereyi başlığından okumaya başlar.
            runCatching { odak.requestFocus() }
            launch { olcek.animateTo(1f, h.yay()) }
            alfa.animateTo(1f, h.solma(GecisHareketi.SOLMA_MS))
        }
        // Testin okuduğu anlık değerler (giriş ~300 ms; yalnız o sürede yeniden çizilir).
        val olcekSimdi = olcek.value
        val alfaSimdi = alfa.value
        Column(
            Modifier
                .graphicsLayer {
                    scaleX = olcek.value
                    scaleY = olcek.value
                    alpha = alfa.value
                }
                .widthIn(max = 520.dp)
                // Pencere kâğıdı (DEFTER.md §4.3): kagit + doku, 4 dp, golge4.
                .kagitGolgesi(Sahne.olcu.golge4)
                .clip(KagitKose)
                .kagitDokusu()
                .semantics {
                    paneTitle = baslik
                    gecisOlcegi = olcekSimdi
                    gecisSaydamligi = alfaSimdi
                }
                .padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 12.dp),
        ) {
            Metin(
                baslik,
                stil = Sahne.yazi.takvimGun,
                modifier = Modifier
                    .focusRequester(odak)
                    .focusable()
                    .semantics { heading() },
            )
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 10.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (s in satirlar) Metin(s, stil = Sahne.yazi.govde, renk = Sahne.renk.soluk)
            }
            HapDugme(GECIS_TAMAM, onClick = onTamam, onayDugmesi = true, modifier = Modifier.align(Alignment.End))
        }
    }
}
