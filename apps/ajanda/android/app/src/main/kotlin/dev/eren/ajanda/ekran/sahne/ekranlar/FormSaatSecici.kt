package dev.eren.ajanda.ekran.sahne.ekranlar

import android.app.TimePickerDialog
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.EkranMetinleri
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.Simge
import dev.eren.ajanda.ekran.sahne.tema.Simgeler
import java.time.LocalTime
import kotlin.math.roundToInt

/**
 * Formun saat seçicisi: mezura (SAHNE.md §8.4; `bilesen/Mezura.kt`), şerit önerilen takımdan boyanır. Tek bağlama
 * noktası burası: mezura derlenmezse gövde [GeciciSaatSecici] yapılır (aynı sözleşme).
 */
@Composable
internal fun FormSaati(deger: LocalTime?, degisti: (LocalTime) -> Unit, modifier: Modifier = Modifier, etiket: String = "Saat") =
    dev.eren.ajanda.ekran.sahne.bilesen.MezuraSaatSecici(deger, degisti, modifier, etiket, takim = LocalFormRenkleri.current.takim)

/**
 * Geçici saat seçici (mezura gelene dek): büyük okuma, 15'er dakika geri/ileri; okumaya dokununca sistem saat seçicisi
 * (5 dakikalık kayıt için; §8.4'teki kaçış yolu). Erişilebilirlikte kaydırıcı: 00:00–23:45, 15 dk adım, ses tuşlarıyla.
 */
@Composable
internal fun GeciciSaatSecici(deger: LocalTime?, degisti: (LocalTime) -> Unit, modifier: Modifier = Modifier, etiket: String = "Saat") {
    val r = LocalFormRenkleri.current
    val baglam = LocalContext.current
    val titresim = LocalHapticFeedback.current
    val hareket = Sahne.hareket
    val s = deger ?: LocalTime.of(9, 0)
    val okunus = EkranMetinleri.saat(s)
    fun adim(n: Int) {
        val dk = Math.floorMod(s.hour * 60 + s.minute + n * 15, 24 * 60)
        // Çeyreğe oturt: 13:05'ten ileri 13:15, geri 13:00.
        val oturan = if (s.minute % 15 == 0) dk else if (n > 0) (dk / 15) * 15 else ((dk + 14) / 15) * 15
        titresim.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        degisti(LocalTime.of((oturan / 60) % 24, oturan % 60))
    }
    Row(
        modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = etiket
                stateDescription = okunus
                progressBarRangeInfo = ProgressBarRangeInfo((s.hour * 4 + s.minute / 15).toFloat(), 0f..95f, steps = 94)
                setProgress { hedef ->
                    val q = hedef.roundToInt().coerceIn(0, 95)
                    degisti(LocalTime.of(q / 4, (q % 4) * 15))
                    true
                }
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Yuvarlak(Simgeler.Geri, "15 dakika geri") { adim(-1) }
        Box(
            Modifier
                .weight(1f)
                .clip(Sahne.olcu.hap)
                .clickable(role = Role.Button) {
                    TimePickerDialog(baglam, { _, sa, dk -> degisti(LocalTime.of(sa, dk)) }, s.hour, s.minute, true).show()
                },
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = okunus,
                transitionSpec = {
                    val ileri = targetState > initialState
                    if (!hareket.uzamsal) fadeIn(hareket.solma()) togetherWith fadeOut(hareket.solma())
                    else (fadeIn(hareket.solma(160)) + slideInVertically(hareket.yayHizli()) { if (ileri) it / 3 else -it / 3 }) togetherWith
                        (fadeOut(hareket.solma(120)) + slideOutVertically(hareket.yayHizli()) { if (ileri) -it / 3 else it / 3 })
                },
                label = "saat",
            ) { o ->
                Metin(
                    o,
                    stil = Sahne.yazi.ayrintiBasligi.copy(fontFeatureSettings = "tnum"),
                    renk = r.yazi,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
        }
        Yuvarlak(Simgeler.Ileri, "15 dakika ileri") { adim(1) }
    }
}

@Composable
private fun Yuvarlak(simge: androidx.compose.ui.graphics.vector.ImageVector, aciklama: String, onClick: () -> Unit) {
    val r = LocalFormRenkleri.current
    Box(
        Modifier
            .size(Sahne.olcu.dokunma)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(40.dp).border(2.dp, r.yazi, CircleShape), contentAlignment = Alignment.Center) {
            Simge(simge, aciklama = null, modifier = Modifier.size(20.dp), renk = r.yazi)
        }
    }
}
