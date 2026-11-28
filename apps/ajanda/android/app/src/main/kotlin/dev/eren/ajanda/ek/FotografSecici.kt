package dev.eren.ajanda.ek

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable

/**
 * Sistem fotoğraf seçicisini açan tutamak. [ac] çağrılınca en çok [kalan] fotoğraf seçtirilir; [kalan] 0 ise
 * hiçbir şey olmaz ([acilabilir] yanlış: "Fotoğraf ekle" kutusu gizlenmeli ya da pasif olmalı).
 */
@Stable
class FotografSecici internal constructor(val kalan: Int, private val baslat: () -> Unit) {
    val acilabilir: Boolean get() = kalan > 0
    fun ac() = baslat()
}

/**
 * Android'in fotoğraf seçicisi (androidx.activity `PickVisualMedia` / `PickMultipleVisualMedia`, yalnız
 * görsel). Depolama izni istemez; seçilen her `Uri` için geçici okuma izni gelir: sonucu hemen
 * [EkDeposu.hazirla]'ya (arka planda) ver.
 *
 * Seçici, cihaza göre:
 * - Android 13+ ve Android 11–12'de (SDK uzantısı 2+): sistemin Photo Picker'ı (`MediaStore.ACTION_PICK_IMAGES`);
 *   en çok sayı seçicide uygulanır.
 * - Daha eski cihazlarda, Play Hizmetleri'nin geri taşınmış seçicisi kuruluysa o
 *   (`androidx.activity.result.contract.action.PICK_IMAGES`); en çok sayı yine uygulanır.
 * - Hiçbiri yoksa `ACTION_OPEN_DOCUMENT` (yalnız görseller, çoklu seçim): sistemin dosya seçicisi; sayı sınırı
 *   uygulanamaz, fazlası burada kesilir (ilk [kalan] tanesi alınır).
 *
 * Sonuçta yinelenen `Uri` yoktur; vazgeçilirse `sonuc` boş listeyle çağrılır.
 *
 * @param kalan bu kayda daha eklenebilecek fotoğraf sayısı (`EK_ADET` − mevcut). Seçici açıldığı andaki
 *   değer geçerlidir (yapılandırma değişikliğinden sağ çıkar).
 */
@Composable
fun rememberFotografSecici(kalan: Int, sonuc: (List<Uri>) -> Unit): FotografSecici {
    val guncelSonuc by rememberUpdatedState(sonuc)
    // Açıldığı andaki sınır: dönüşte seçim buna göre kesilir.
    val acikkenKalan = rememberSaveable { mutableIntStateOf(0) }

    val tekli = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        guncelSonuc(secimiSinirla(listOfNotNull(uri), acikkenKalan.intValue))
    }
    val coklu = rememberLauncherForActivityResult(PickMultipleVisualMedia(EkSinirlari.EK_ADET)) { uriler ->
        guncelSonuc(secimiSinirla(uriler, acikkenKalan.intValue))
    }

    val sinir = kalan.coerceIn(0, EkSinirlari.EK_ADET)
    return remember(sinir, tekli, coklu) {
        FotografSecici(sinir) {
            if (sinir <= 0) return@FotografSecici
            acikkenKalan.intValue = sinir
            try {
                // PickMultipleVisualMedia en az 2 ister; tek yer kaldıysa tekli seçici.
                if (sinir == 1) {
                    tekli.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                } else {
                    coklu.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly, sinir))
                }
            } catch (_: ActivityNotFoundException) {
                // Ne fotoğraf seçicisi ne belge seçicisi var (çok nadir; kısıtlı/kurumsal cihaz).
                guncelSonuc(emptyList())
            }
        }
    }
}

/** Yinelenenleri atar, sırayı korur, en çok [azami] tane bırakır. */
internal fun secimiSinirla(uriler: List<Uri>, azami: Int): List<Uri> =
    if (azami <= 0) emptyList() else uriler.distinct().take(azami)
