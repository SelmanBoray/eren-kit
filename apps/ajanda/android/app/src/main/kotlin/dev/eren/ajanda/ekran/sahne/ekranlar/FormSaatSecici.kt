package dev.eren.ajanda.ekran.sahne.ekranlar

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.eren.ajanda.ekran.sahne.bilesen.MezuraSaatSecici
import java.time.LocalTime

/**
 * Formun saat seçicisi: mezura (SAHNE.md §8.4; `bilesen/Mezura.kt`), şerit önerilen takımdan boyanır. Ürün kararı:
 * 00:00–23:45, 5 dakika adım, sistem saat seçicisi yok (yazarak seçmek mezuranın okumasından). [dokunuldu]: kullanıcı
 * mezuraya dokundu, saat değişmese de (mezuranın `kullaniciDokundu`'su).
 */
@Composable
internal fun FormSaati(
    deger: LocalTime?,
    degisti: (LocalTime) -> Unit,
    modifier: Modifier = Modifier,
    etiket: String = "Saat",
    dokunuldu: () -> Unit = {},
    /** Saat dokunulmamış bir öneri: okuma ve ibre kurşunla, yanında "öneri" notu (DEFTER.md §6.6). */
    oneri: Boolean = false,
) = MezuraSaatSecici(deger, degisti, modifier, etiket, kullaniciDokundu = dokunuldu, oneri = oneri)
