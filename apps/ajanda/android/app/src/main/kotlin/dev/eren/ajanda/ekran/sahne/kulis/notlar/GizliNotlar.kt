package dev.eren.ajanda.ekran.sahne.kulis.notlar

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

/**
 * Kullanıcının "artık göstermeyeceğim" dediği not türleri (KULIS.md §5.8; tür = [dev.eren.ajanda.gozlem.Icgoru.anahtar]).
 * Gün sayfaları arasında ortaktır: bir sayfada gizlenen tür komşu sayfada da kalkar. Kalıcıdır (uygulama tercihleri);
 * her zaman geri getirilebilir (bölümün altındaki "Geri getir", [hepsiniGeriGetir]). Telefondan çıkmaz (yedeğin ve
 * cihazlar arası aktarımın dışında: `res/xml/kulis_veri_kurallari.xml`).
 */
@Stable
class GizliNotlar internal constructor(
    private val oku: () -> Set<String>,
    private val yaz: (Set<String>) -> Unit,
) {
    var anahtarlar: Set<String> by mutableStateOf(oku())
        private set

    /**
     * Yazmadan önce depo yeniden okunur: bu nesnenin belleğindeki küme eskimiş olabilir (komşu sayfa değiştirdi ya da
     * Kulis geçmişi silindi) ve eski kümenin üstüne yazmak silinmiş gizlemeleri geri getirirdi.
     */
    fun gizle(anahtar: String) {
        val guncel = oku()
        if (anahtar !in guncel) yaz(guncel + anahtar)
        anahtarlar = guncel + anahtar
    }

    fun geriAl(anahtar: String) {
        val guncel = oku()
        if (anahtar in guncel) yaz(guncel - anahtar)
        anahtarlar = guncel - anahtar
    }

    /** Gizlenen bütün türleri geri getirir (bölümün altındaki "Geri getir"). */
    fun hepsiniGeriGetir() {
        if (oku().isNotEmpty()) yaz(emptySet())
        anahtarlar = emptySet()
    }

    /** Depo başka bir yerden (komşu sayfa, geçmişi silme) değişti. */
    internal fun tazele() {
        val yeni = oku()
        if (yeni != anahtarlar) anahtarlar = yeni
    }

    companion object {
        const val DOSYA = "kulis_notlar"
        const val ANAHTAR = "gizli_turler"

        /** Bellekte tutulan (test ve önizleme). */
        fun bellekte(ilk: Set<String> = emptySet()): GizliNotlar {
            var depo = ilk
            return GizliNotlar({ depo }, { depo = it })
        }

        internal fun tercihlerden(p: SharedPreferences): GizliNotlar =
            GizliNotlar({ p.getStringSet(ANAHTAR, null)?.toSet() ?: emptySet() }, { p.edit().putStringSet(ANAHTAR, it).apply() })

        /**
         * Bütün gizlemeleri kaldırır (Kulis geçmişi silinince: suflör baştan öğrenir, notlar yeniden gösterilir).
         * Anahtar tek tek silinir: açık sayfaların dinleyicisi anahtarıyla haberdar olur ([rememberGizliNotlar]).
         * Yazı diske inene dek bekler; inmezse `false`.
         */
        fun sifirla(context: Context): Boolean =
            context.applicationContext.getSharedPreferences(DOSYA, Context.MODE_PRIVATE).edit().remove(ANAHTAR).commit()
    }
}

/** Test ve önizleme için deponun yerine geçen; `null` iken uygulama tercihleri kullanılır. */
val LocalGizliNotlar = staticCompositionLocalOf<GizliNotlar?> { null }

/** Bu ekranın gizli not deposu: [LocalGizliNotlar] verilmişse o, yoksa uygulama tercihleri (değişiklikler izlenir). */
@Composable
fun rememberGizliNotlar(): GizliNotlar {
    LocalGizliNotlar.current?.let { return it }
    val baglam = LocalContext.current.applicationContext
    val tercih = remember(baglam) { baglam.getSharedPreferences(GizliNotlar.DOSYA, Context.MODE_PRIVATE) }
    val depo = remember(tercih) { GizliNotlar.tercihlerden(tercih) }
    DisposableEffect(tercih, depo) {
        // Anahtar `null` gelir: dosya `clear()` ile boşaltıldı (Android 11+); o da bir değişikliktir.
        val dinleyici = SharedPreferences.OnSharedPreferenceChangeListener { _, k -> if (k == null || k == GizliNotlar.ANAHTAR) depo.tazele() }
        tercih.registerOnSharedPreferenceChangeListener(dinleyici)
        onDispose { tercih.unregisterOnSharedPreferenceChangeListener(dinleyici) }
    }
    return depo
}
