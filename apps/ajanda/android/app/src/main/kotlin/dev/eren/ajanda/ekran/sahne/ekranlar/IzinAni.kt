package dev.eren.ajanda.ekran.sahne.ekranlar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.eren.ajanda.alarm.IzinKarari
import dev.eren.ajanda.ekran.sahne.bilesen.BirincilDugme
import dev.eren.ajanda.ekran.sahne.bilesen.IkincilDugme
import dev.eren.ajanda.ekran.sahne.bilesen.NotKagidi
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne

/**
 * İzin anının ayara yönlendiren açıklaması (AYARLAR.md §7; `IzinPlani`'nın [IzinKarari.AyaraYonlendir] kararı): başlık
 * [karar]'ın `baslik`'ı, gövde `aciklama`'sı; düğmeler "Vazgeç" ve `dugme` ([onAyar]: etkinlik ayar ekranını
 * `HatirlatmaDurumu.cozumNiyeti` ile açar). Metinler planındır (kullanıcı metni Sahne'de yazılmaz). Dışına dokunmak ve
 * geri [onVazgec]'tir. Görünüş [IzinNotu].
 */
@Composable
fun IzinPenceresi(karar: IzinKarari.AyaraYonlendir, onAyar: () -> Unit, onVazgec: () -> Unit) {
    Dialog(onDismissRequest = onVazgec) {
        IzinNotu(karar, onAyar, onVazgec, Modifier.padding(horizontal = 8.dp, vertical = 12.dp))
    }
}

/**
 * İzin anının notu (DEFTER.md §6.14): masaya bırakılmış [NotKagidi] (yırtık üst kenar, −1.5°, Kulis izin notu gibi);
 * başlık Besley `kartBaslik` `murekkep` (`heading`), açıklama Kalam fısıltısı (`elNotu`, Kulis izin notunun rolü)
 * `murekkep`, kayar (büyük yazı); altta sağa yaslı ikincil "Vazgeç" ve birincil [IzinKarari.AyaraYonlendir.dugme].
 * Pencere adı başlıktır (`paneTitle`).
 */
@Composable
internal fun IzinNotu(
    karar: IzinKarari.AyaraYonlendir,
    onAyar: () -> Unit,
    onVazgec: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val d = Sahne.defter
    NotKagidi(
        modifier.widthIn(max = 440.dp).semantics { paneTitle = karar.baslik },
        egim = IZIN_NOTU_EGIMI,
    ) {
        Metin(karar.baslik, stil = Sahne.yazi.kartBaslik, renk = d.murekkep, modifier = Modifier.semantics { heading() })
        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(top = 8.dp, bottom = 14.dp),
        ) {
            Metin(karar.aciklama, stil = Sahne.kulisYazi.elNotu, renk = d.murekkep)
        }
        Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IkincilDugme("Vazgeç", onClick = onVazgec, renk = d.murekkep, boy = 40.dp)
            BirincilDugme(karar.dugme, onClick = onAyar, boy = 40.dp)
        }
    }
}

/** İzin notunun eğimi (derece; DEFTER.md §4.3 "izin notu −1.5°"). */
internal const val IZIN_NOTU_EGIMI = -1.5f
