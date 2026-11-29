package dev.eren.ajanda.ekran.sahne.kulis.rekor

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import java.time.LocalDate

/**
 * Hangi taze rekorun damgası vuruldu (§5.9: "ilk görüşte damgalanır; sonraki açılışlarda durağan"). Uygulama kapanıp
 * açılsa da aynı rekor ikinci kez damgalanmaz; rekor yeniden kırılınca anahtarı değişir ([RekorHesap.anahtar]).
 */
interface DamgaDefteri {
    fun vurulduMu(anahtar: String): Boolean

    fun isle(anahtar: String)

    /** Bütün damgaları unutur (Kulis geçmişi silinince: yeni geçmişin rekorları yeniden damgalanır). */
    fun sifirla() {}
}

/** Bellekte tutan defter (testler, önizleme). */
class BellekDamgaDefteri : DamgaDefteri {
    private val vurulanlar = HashSet<String>()

    override fun vurulduMu(anahtar: String) = anahtar in vurulanlar

    override fun isle(anahtar: String) {
        vurulanlar += anahtar
    }

    override fun sifirla() = vurulanlar.clear()
}

/**
 * Cihazda kalan defter (`SharedPreferences`, yalnız bu uygulamanın; eşitlemeye gitmez). Defter büyümesin diye en çok
 * [EN_COK] anahtar tutulur; taşarsa tarihi en eski olanlar silinir (eski rekorun damgası zaten bir daha taze olmaz).
 *
 * Defter kendi belleğinde kopya tutmaz: her soru tercihlerden okunur (`SharedPreferences` zaten bellekten yanıtlar).
 * Süreç boyunca yaşayan ayrı bir kopya dosya silinince eskiyor ve sonraki [isle]'de silinmiş damgaları geri yazıyordu.
 */
internal class TercihDamgaDefteri(private val tercih: SharedPreferences) : DamgaDefteri {
    private fun hepsi(): Set<String> = tercih.getStringSet(ANAHTAR, null)?.toSet() ?: emptySet()

    override fun vurulduMu(anahtar: String) = anahtar in hepsi()

    override fun isle(anahtar: String) = synchronized(KILIT) {
        tercih.edit().putStringSet(ANAHTAR, HashSet(budanmis(hepsi() + anahtar))).apply()
    }

    override fun sifirla() {
        sil(tercih)
    }

    companion object {
        const val DOSYA = "kulis_damgalar"
        const val ANAHTAR = "vurulanlar"
        const val EN_COK = 48

        /** Oku-ekle-yaz ile silme iç içe geçmesin (silme gözlemin iş parçacığından gelir). */
        private val KILIT = Any()

        /** Cihazdaki defter. Durum tercihlerdedir; süreç boyunca saklanan ortak bir nesne yoktur. */
        fun al(context: Context): TercihDamgaDefteri =
            TercihDamgaDefteri(context.applicationContext.getSharedPreferences(DOSYA, Context.MODE_PRIVATE))

        /**
         * Cihazdaki defteri boşaltır (Kulis geçmişi silinince). Yazı diske inene dek bekler; inmezse `false`. Açık
         * defterler ([al]) aynı tercihleri okuduğu için hemen boş görür.
         */
        fun sifirla(context: Context): Boolean = sil(context.applicationContext.getSharedPreferences(DOSYA, Context.MODE_PRIVATE))

        private fun sil(tercih: SharedPreferences): Boolean = synchronized(KILIT) { tercih.edit().clear().commit() }

        /** Anahtarın tarihi (`rekor|TUR|2026-11-12|14210`); okunamazsa en eski sayılır. */
        internal fun tarih(anahtar: String): LocalDate =
            anahtar.split('|').getOrNull(2)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.MIN

        internal fun budanmis(s: Set<String>): Set<String> =
            if (s.size <= EN_COK) s else s.sortedByDescending { tarih(it) }.take(EN_COK).toSet()
    }
}

/** Testlerin defteri vermesi için; `null`: cihazdaki defter ([TercihDamgaDefteri]). */
val LocalDamgaDefteri = staticCompositionLocalOf<DamgaDefteri?> { null }

@Composable
internal fun rememberDamgaDefteri(): DamgaDefteri {
    val yerel = LocalDamgaDefteri.current
    val context = LocalContext.current
    return remember(yerel, context) { yerel ?: TercihDamgaDefteri.al(context) }
}
