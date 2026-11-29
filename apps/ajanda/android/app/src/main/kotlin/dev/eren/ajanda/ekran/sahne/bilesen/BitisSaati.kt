package dev.eren.ajanda.ekran.sahne.bilesen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaGunu
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaIsi
import dev.eren.ajanda.ekran.sahne.veri.BugunKaydi
import dev.eren.ajanda.ekran.sahne.veri.LevhaHali
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.Locale
import kotlin.coroutines.CoroutineContext
import kotlin.math.floor

/**
 * Biten işlerin **güvenilir** bitiş saatleri (KULIS.md §14.4: biten hap'ında el yazısıyla "14:28").
 *
 * Çekirdek işin tamamlanma anını tutmaz; Bugün modeli de taşımaz (kaydın `guncellemeMs`'i son değişimdir: bitişten
 * sonraki bir düzenlemede ya da tekrarın örneğinde bitiş anı değildir). Anı bilen tek yer Kulis'in gözlem motorudur ve
 * o da her bitişi bilmez. Buraya yalnız motorun **gördüğü** bitişler girer:
 * - bugün bitmiş ([HalkaGunu.tarih] bugün; dün bitirilmiş bugünün işi saatsiz kalır: yalın bir saat bugünü ima eder),
 * - anı bilinen ([HalkaIsi.bitisDk] dolu; geç fark edilen tekrar örneği ansızdır),
 * - anı kesin ([HalkaIsi.kesin]; kaydın son değişiminden kestirilen an tahmindir, yazılmaz).
 *
 * Ötekiler haritada yoktur: hap saatsiz çizilir. Saat uydurulmaz. Gözlem verisi çekirdeğe ve Bugün modeline girmez;
 * ekranın üstüne burada bindirilir ([LocalBitisSaatleri]).
 *
 * Anahtar [BugunKaydi.paylasimKimligi] ile motorun kimliği aynı biçimdedir (`kimlik`, tekrarın örneğinde
 * `kimlik@örnek`).
 */
@Immutable
data class BitisSaatleri(val saatler: Map<String, String>) {
    /** [k]'nin hap'ına yazılacak saat ("14:28"); bitmemiş, iptal edilmiş ya da saati bilinmeyen iş için `null`. */
    fun bul(k: BugunKaydi): String? = if (k.hal == LevhaHali.BITTI && !k.iptal) saatler[k.paylasimKimligi] else null

    companion object {
        val Yok = BitisSaatleri(emptyMap())

        /** [halka] [bugun]'ün halkasıysa, içindeki kesin bitişlerin duvar saatleri; değilse [Yok]. */
        fun halkadan(halka: HalkaGunu?, bugun: LocalDate): BitisSaatleri {
            if (halka == null || halka.tarih != bugun) return Yok
            val m = LinkedHashMap<String, String>()
            for (i in halka.isler) {
                val dk = i.bitisDk ?: continue
                if (!i.bitti || !i.kesin || dk < 0.0 || dk >= halka.uzunlukDk) continue
                val s = halka.saat(floor(dk).toInt())
                m[i.kimlik] = String.format(Locale.ROOT, "%02d:%02d", s.hour, s.minute)
            }
            return if (m.isEmpty()) Yok else BitisSaatleri(m)
        }
    }
}

/** Ekrandaki biten hap'larının okuduğu saatler ([dev.eren.ajanda.ekran.sahne.SahneKok] verir). Varsayılan: hiç saat yok. */
val LocalBitisSaatleri = compositionLocalOf { BitisSaatleri.Yok }

/** [k]'nin biten hap'ına yazılacak saat; yoksa `null` (hap saatsiz kalır). Çağrı yerinde `saat = bitisSaati(k)`. */
@Composable
@ReadOnlyComposable
fun bitisSaati(k: BugunKaydi): String? = LocalBitisSaatleri.current.bul(k)

/**
 * Bugünün bitiş saatleri.
 *
 * - Taban: Bugün koçanının zaten okuduğu mini halka ([halka]; öne gelince ve on dakikada bir yenilenir). Ek okuma yok.
 * - Yeni biten iş: ekrandaki biten listelerinden birine ([bitenler]; her biri bir sekmenin listesi, henüz okunmadıysa
 *   ya da ekranda değilse `null`) yeni bir anahtar girince halka [oku] ile bir kez daha okunur ki saat hap'ın
 *   yanına on dakika sonra değil, hemen düşsün. Motor bitişi kendi iş parçacığında yazar: okuma kısa bir beklemeden
 *   sonra yapılır, yeni anahtarların saati gelmediyse bir kez daha denenir ([BEKLEMELER_MS]). Sonra bırakılır (bitiş
 *   kesin görülmemiş olabilir: saatsiz kalır).
 * - Bir listenin ilk gelişi (açılış, sekmeye geçiş) okuma başlatmaz; tabanla yetinilir. Taban hiç yoksa (mini halka
 *   yalnız Bugün üstteyken okunur; sahne başka sekmede kurulmuş olabilir) ve ekranda biten iş varsa bir kez okunur.
 * - En son okunan bütün resim geçerlidir: mini halka yenilenince ek okumanın sonucu bırakılır.
 *
 * [oku] `null`: Kulis bağlı değil; hep [BitisSaatleri.Yok]. [oku] dosya okur, [arkaPlan]'da çağrılır; atarsa eldeki kalır.
 */
@Composable
fun rememberBitisSaatleri(
    oku: (() -> HalkaGunu?)?,
    bugun: LocalDate,
    halka: HalkaGunu?,
    bitenler: List<Set<String>?>,
    arkaPlan: CoroutineContext = Dispatchers.Default,
): BitisSaatleri {
    if (oku == null) return BitisSaatleri.Yok
    // Mini halka dakikada bir kopyalanır ("şimdi" ucu yürür); iş listesi aynı nesne kalır: taban ancak veri okununca değişir.
    val isler: List<HalkaIsi>? = halka?.takeIf { it.tarih == bugun }?.isler
    val taban = remember(isler, bugun) { BitisSaatleri.halkadan(halka, bugun) }
    var ek by remember(oku, bugun) { mutableStateOf<EkOkuma?>(null) }
    val islerSon by rememberUpdatedState(isler)
    val bitenlerSon by rememberUpdatedState(bitenler)
    LaunchedEffect(oku, bugun) {
        var onceki: List<Set<String>?> = emptyList()
        snapshotFlow { bitenlerSon }.collectLatest { simdiki ->
            val yeni = HashSet<String>()
            simdiki.forEachIndexed { i, liste ->
                val eski = onceki.getOrNull(i)
                if (liste != null && eski != null) yeni += liste - eski
            }
            onceki = simdiki
            // Taban hiç gelmediyse (koçan ekranda değilken kurulan sahne) ekranda biten varken bir kez okunur.
            fun tabansiz() = islerSon == null && ek == null && simdiki.any { !it.isNullOrEmpty() }
            if (yeni.isEmpty() && !tabansiz()) return@collectLatest
            for (bekleme in BEKLEMELER_MS) {
                delay(bekleme)
                if (yeni.isEmpty() && !tabansiz()) break
                val okunan = withContext(arkaPlan) {
                    try {
                        BitisSaatleri.halkadan(oku(), bugun)
                    } catch (e: Exception) {
                        null
                    }
                } ?: continue
                ek = EkOkuma(islerSon, okunan)
                if (okunan.saatler.keys.containsAll(yeni)) break
            }
        }
    }
    return ek?.takeIf { it.taban === isler }?.saatler ?: taban
}

/** Ek okumanın sonucu ve okunduğu sıradaki taban (mini halkanın iş listesi): taban yenilenince geçersizdir. */
private class EkOkuma(val taban: List<HalkaIsi>?, val saatler: BitisSaatleri)

/** Yeni biten iş görülünce halkanın yeniden okunacağı beklemeler (ilki motorun yazmasına pay, ikincisi son deneme). */
internal val BEKLEMELER_MS = longArrayOf(600L, 3_000L)
