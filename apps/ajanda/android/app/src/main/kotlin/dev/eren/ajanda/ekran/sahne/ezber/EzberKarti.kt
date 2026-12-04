package dev.eren.ajanda.ekran.sahne.ezber

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.kagit.KagitKart
import dev.eren.ajanda.ekran.sahne.kagit.KagitKose
import dev.eren.ajanda.ekran.sahne.kulis.Gravur
import dev.eren.ajanda.ekran.sahne.kulis.KulisGorselleri
import dev.eren.ajanda.ekran.sahne.kulis.KulisYuvaBaglami
import dev.eren.ajanda.ekran.sahne.tema.defter
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.Simgeler
import java.time.LocalDate
import kotlinx.coroutines.withContext

const val EZBER_KARTI = "ezber_karti"
const val KART_AC = "Aç"

/**
 * Kulis'teki Ezber kartı (EZBER.md §8.1): Notlar'dan sonra, Rekorlar'dan önce. [LocalEzberKapisi] yoksa hiçbir şey
 * çizmez (bölüm yeri de kaplamaz). Kulis her okunduğunda (açılış, izin, geçmişi silme) kartın özeti motordan yeniden
 * okunur (hesaplamadan). Dokununca Ezber katmanı açılır.
 */
@Composable
fun EzberKarti(baglam: KulisYuvaBaglami) {
    val kapi = LocalEzberKapisi.current ?: return
    LaunchedEffect(kapi, baglam.sayfalar) { runCatching { withContext(kapi.okumaBaglami) { kapi.oku() } } }
    EzberKartCizimi(kapi.kartOzeti, kapi.saat().toLocalDate(), onAc = { baglam.katmanAc(EZBER_KATMANI) })
}

/**
 * Kartın çizimi: `KagitKart`, solda 56 dp suflör kutusu gravürü, sağda `kulisBolum` "Ezber" ve `kucuk` `kursun` alt
 * satır ([EzberMetni.kartSatiri]; özet henüz okunmadıysa yok), en sağda ileri oku. TalkBack tek düğüm: "Ezber, {alt
 * satır}", eylemi "Aç".
 */
@Composable
fun EzberKartCizimi(ozet: EzberKartOzeti?, bugun: LocalDate, onAc: () -> Unit, modifier: Modifier = Modifier) {
    val r = Sahne.defter
    val y = Sahne.kulisYazi
    KagitKart(
        modifier
            .fillMaxWidth()
            .heightIn(min = 80.dp)
            .clickable(role = Role.Button, onClickLabel = KART_AC, onClick = onAc)
            .semantics(mergeDescendants = true) {}
            .testTag(EZBER_KARTI),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Gravur(KulisGorselleri.SUFLER, Modifier.size(56.dp).clip(KagitKose), alignment = BiasAlignment(-0.7f, 0.6f))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Metin(EzberMetni.BASLIK, stil = y.kulisBolum, renk = r.murekkep)
                if (ozet != null) {
                    Spacer(Modifier.height(2.dp))
                    Metin(EzberMetni.kartSatiri(ozet, bugun), stil = y.kucuk, renk = r.kursun)
                }
            }
            Spacer(Modifier.width(8.dp))
            Image(Simgeler.Ileri, contentDescription = null, modifier = Modifier.size(24.dp), colorFilter = ColorFilter.tint(r.kursun))
        }
    }
}
