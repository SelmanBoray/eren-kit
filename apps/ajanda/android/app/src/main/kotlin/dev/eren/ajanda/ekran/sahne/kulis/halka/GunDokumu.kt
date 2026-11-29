package dev.eren.ajanda.ekran.sahne.kulis.halka

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne

/**
 * Gün dökümü (§5.4, §12): halkanın tam metin karşılığı, zaman sırasıyla bloklar ("09:12–09:40 Ekran açık, Sosyal ve
 * mesaj, 28 dk", "11:05 İş bitti: {iş}, plan 11:00", "00:40–07:55 Tahmini uyku"). Her satır 52 dp, `kagitKart` zemin,
 * saat `deger`; TalkBack'te her satır tek düğüm. [satirSecildi] verilirse anı bilinen satır dokunulabilir (halkada
 * gösterir). Kaydırmaz; çağıran kaydırır ([GunDokumuPenceresi] aynı satırları tembel listeyle çizer).
 */
@Composable
fun GunDokumu(
    gun: HalkaGunu,
    modifier: Modifier = Modifier,
    renk: HalkaRenkleri = halkaRenkleri(),
    satirSecildi: ((DokumSatiri) -> Unit)? = null,
) {
    val satirlar = remember(gun) { HalkaMetni.dokum(gun) }
    val buyukYazi = LocalDensity.current.fontScale >= 1.3f
    Column(modifier.testTag(GUN_DOKUMU), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (satirlar.isEmpty()) {
            Metin(HalkaMetni.BOS_DOKUM, stil = Sahne.kulisYazi.govde, renk = renk.kursun)
        }
        satirlar.forEach { s -> DokumSatiriGorunumu(s, buyukYazi, renk, satirSecildi) }
    }
}

@Composable
private fun DokumSatiriGorunumu(s: DokumSatiri, buyukYazi: Boolean, renk: HalkaRenkleri, secildi: ((DokumSatiri) -> Unit)?) {
    val y = Sahne.kulisYazi
    val dokunulur = secildi != null && s.dk != null
    val kip = Modifier
        .fillMaxWidth()
        .heightIn(min = 52.dp)
        .clip(RoundedCornerShape(4.dp))
        .background(renk.kagitKart)
        .then(if (dokunulur) Modifier.clickable { secildi?.invoke(s) } else Modifier)
        .clearAndSetSemantics {
            contentDescription = s.erisim
            if (dokunulur) {
                role = Role.Button
                onClick(label = "Halkada göster") { secildi?.invoke(s); true }
            }
        }
        .padding(horizontal = 12.dp, vertical = 8.dp)
    val saatRengi = renk.murekkep
    if (buyukYazi) {
        Column(kip, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Metin(s.saat, stil = y.deger, renk = saatRengi, satirSiniri = 1)
            Metin(s.metin, stil = y.govde, renk = renk.murekkep)
        }
    } else {
        Row(kip, verticalAlignment = Alignment.CenterVertically) {
            Metin(s.saat, stil = y.deger, renk = saatRengi, satirSiniri = 1, modifier = Modifier.widthIn(min = 104.dp))
            Spacer(Modifier.width(10.dp))
            Metin(s.metin, stil = y.govde, renk = renk.murekkep, modifier = Modifier.weight(1f))
        }
    }
}

/**
 * Gün dökümü alt sayfası: ekranın altından açılır, `kagit` zemin, başlık "Gün dökümü" ve "Kapat". Satıra dokununca
 * [satirSecildi] (genelde halkayı o ana döndürüp sayfayı kapatır). Dışarı dokunmak ve geri tuşu kapatır.
 */
@Composable
fun GunDokumuPenceresi(
    gun: HalkaGunu,
    kapat: () -> Unit,
    renk: HalkaRenkleri = halkaRenkleri(),
    satirSecildi: ((DokumSatiri) -> Unit)? = null,
) {
    val y = Sahne.kulisYazi
    val ekranYuksekligi = LocalConfiguration.current.screenHeightDp.dp
    Dialog(onDismissRequest = kapat, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(kapat) { detectTapGestures { kapat() } },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = ekranYuksekligi * 0.85f)
                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                    .background(renk.kagit)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .navigationBarsPadding()
                    .testTag(GUN_DOKUMU_PENCERESI),
            ) {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Metin(HalkaMetni.DOKUM_BASLIGI, stil = y.kulisBolum, renk = renk.murekkep, modifier = Modifier.weight(1f).semantics { heading() })
                    Box(
                        Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(role = Role.Button, onClick = kapat)
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Metin("Kapat", stil = y.dugme.copy(textDecoration = TextDecoration.Underline), renk = renk.murekkep)
                    }
                }
                // Tembel liste: yoğun bir günün yüzlerce satırı pencere açılırken tek karede kurulmaz.
                val satirlar = remember(gun) { HalkaMetni.dokum(gun) }
                val buyukYazi = LocalDensity.current.fontScale >= 1.3f
                LazyColumn(
                    Modifier.testTag(GUN_DOKUMU),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (satirlar.isEmpty()) {
                        item { Metin(HalkaMetni.BOS_DOKUM, stil = Sahne.kulisYazi.govde, renk = renk.kursun) }
                    }
                    items(satirlar.size) { i -> DokumSatiriGorunumu(satirlar[i], buyukYazi, renk, satirSecildi) }
                }
            }
        }
    }
}

const val GUN_DOKUMU = "gun_dokumu"
const val GUN_DOKUMU_PENCERESI = "gun_dokumu_penceresi"
