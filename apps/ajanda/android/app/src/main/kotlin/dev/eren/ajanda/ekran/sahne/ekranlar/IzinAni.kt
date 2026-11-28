package dev.eren.ajanda.ekran.sahne.ekranlar

import androidx.compose.runtime.Composable
import dev.eren.ajanda.alarm.IzinKarari
import dev.eren.ajanda.ekran.sahne.bilesen.HapDugme
import dev.eren.ajanda.ekran.sahne.bilesen.SahnePenceresi
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne

/**
 * İzin anının ayara yönlendiren açıklaması (AYARLAR.md §7; `IzinPlani`'nın [IzinKarari.AyaraYonlendir] kararı): başlık
 * [karar]'ın `baslik`'ı, gövde `aciklama`'sı; düğmeler "Vazgeç" ve `dugme` ([onAyar]: etkinlik ayar ekranını
 * `HatirlatmaDurumu.cozumNiyeti` ile açar). Metinler planındır (kullanıcı metni Sahne'de yazılmaz). Dışına dokunmak ve
 * geri [onVazgec]'tir. Pencere kuralları [SahnePenceresi]'nin: başlık `heading()`, gövde kayar (büyük yazı), hareket
 * sistemin pencere geçişi.
 */
@Composable
fun IzinPenceresi(karar: IzinKarari.AyaraYonlendir, onAyar: () -> Unit, onVazgec: () -> Unit) {
    SahnePenceresi(
        baslik = karar.baslik,
        onKapat = onVazgec,
        dugmeler = {
            HapDugme("Vazgeç", onClick = onVazgec, dolu = false, onayDugmesi = true)
            HapDugme(karar.dugme, onClick = onAyar, onayDugmesi = true)
        },
    ) {
        Metin(karar.aciklama, stil = Sahne.yazi.govde, renk = Sahne.renk.soluk)
    }
}
