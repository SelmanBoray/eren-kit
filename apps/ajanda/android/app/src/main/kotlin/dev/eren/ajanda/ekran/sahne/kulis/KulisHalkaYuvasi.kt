package dev.eren.ajanda.ekran.sahne.kulis

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import dev.eren.ajanda.ekran.sahne.kulis.kadro.LocalKadroVurgusu
import dev.eren.ajanda.ekran.sahne.kulis.kadro.kadroSecimi
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaEsleyici
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaGunu
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaRenkleri
import dev.eren.ajanda.ekran.sahne.kulis.halka.KulisHalkasi
import dev.eren.ajanda.ekran.sahne.kulis.halka.rememberKulisHalkaDurumu
import dev.eren.ajanda.ekran.sahne.tema.KulisRenkleri
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.kulisRenk
import kotlinx.coroutines.delay
import java.time.LocalTime

/**
 * Halka yuvası (KULIS.md §5.4): iskeletin bağlamını gün halkasına çevirir.
 *
 * - Girdi: günün ham görünümü ([KulisGunu.gorunum]) → [HalkaEsleyici.esle]; bugünse "şimdi" dakikada bir ilerler
 *   (§8.9; veri yeniden okunmaz, yalnız tutamak ve şimdi ucu yürür).
 * - Hikâyeden ya da plan satırından gelen atlama ([KulisYuvaBaglami.atlama], duvar saati dakikası) halkayı o saate
 *   döndürür (§8.4); sayfayı halkaya iskelet kaydırmıştır.
 * - Giriş süpürmesi yalnız Kulis'in açıldığı sayfada ve oturumun ilk açılışında ([KulisYuvaBaglami.girisOynasin]);
 *   gün değiştirmede ve "hareketi azalt"ta halka hemen tam çizilir (§8.8, §9).
 * - İpucu ilk üç oturumda ([LocalKulisIpucu], [KulisAcilisi.ipucu]); telefon kullanımı izni yokken gösterilmez.
 * - İzin yokken not halkanın kendisinindir (izin gelince düşer, §8.3); "İzin ver" kaynaklara götürür.
 * - Renkler Kulis temasından ([kulisHalkaRenkleri]).
 */
@Composable
internal fun GunHalkasiYuvasi(baglam: KulisYuvaBaglami) {
    val gorunum = baglam.gun.gorunum
    val temel = remember(gorunum) { HalkaEsleyici.esle(gorunum) }
    val gun = ilerleyenGun(temel, gorunum.halka.simdiMs)
    val durum = rememberKulisHalkaDurumu()
    LaunchedEffect(baglam.atlama) {
        val a = baglam.atlama ?: return@LaunchedEffect
        val dk = a.dakika.coerceIn(0, 24 * 60 - 1)
        durum.atla(LocalTime.of(dk / 60, dk % 60))
    }
    // Kadrodan seçilen uygulama (§5.7): yalnız onun dilimleri tam renkte, okuma onun özeti. Halkada bir dokunuş
    // (sürükleme değil) seçimi bırakır; halkanın kendi dokunuşları (merkez, döküm) yine çalışır.
    val secim = kadroSecimi(baglam)
    val vurgu = LocalKadroVurgusu.current
    val tarih = baglam.gun.tarih
    KulisHalkasi(
        gun = gun,
        modifier = Modifier.pointerInput(vurgu, tarih) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                if (waitForUpOrCancellation() != null) vurgu.birak(tarih)
            }
        },
        durum = durum,
        renk = kulisHalkaRenkleri(),
        // İzin yokken halka boştur ve alt yarısında izin notu durur: "parmağını gezdir" ipucu o gün için söylenmez.
        ipucu = LocalKulisIpucu.current && gun.ekranIzni,
        supur = baglam.girisOynasin,
        vurguluPaket = secim?.paket,
        izinVer = baglam.kaynaklaraGit,
        vurguOkumasi = secim?.okuma,
    )
}

/**
 * Bugünün halkasında "şimdi"yi duvar saatinin dakika sınırlarında ilerletir (görünüm okunduğu andan beri geçen süre
 * kadar; günün sonunda durur). Geçmiş günde [temel] olduğu gibi döner.
 */
@Composable
private fun ilerleyenGun(temel: HalkaGunu, okunanMs: Long): HalkaGunu {
    val gecenMs by produceState(0L, temel, okunanMs) {
        value = 0L
        if (temel.simdiDk == null) return@produceState
        var gecen = DAKIKA_MS - Math.floorMod(okunanMs, DAKIKA_MS)
        delay(gecen)
        while (true) {
            value = gecen
            delay(DAKIKA_MS)
            gecen += DAKIKA_MS
        }
    }
    return remember(temel, gecenMs) {
        val simdi = temel.simdiDk
        if (simdi == null || gecenMs == 0L) temel
        else temel.copy(simdiDk = (simdi + gecenMs / DAKIKA_MS.toDouble()).coerceAtMost(temel.uzunlukDk.toDouble()))
    }
}

private const val DAKIKA_MS = 60_000L

/** Halkanın renkleri Kulis belirteçlerinden (§3.1, §3.3): tema tek kaynak, halka kendi kopyasını taşımaz. */
@Composable
@ReadOnlyComposable
internal fun kulisHalkaRenkleri(): HalkaRenkleri = Sahne.kulisRenk.halkaya()

internal fun KulisRenkleri.halkaya(): HalkaRenkleri = HalkaRenkleri(
    koyu = koyu,
    kagit = kagit,
    kagitKart = kagitKart,
    murekkep = murekkep,
    kursun = kursun,
    maviKalem = maviKalem,
    kirmiziKalem = kirmiziKalem,
    // Oluk halkaya özgüdür (§5.4): halkanın kendi değeri (koyu temada belgedekinden açık); plan çizgileri Kulis'inkini alır.
    oluk = (if (koyu) HalkaRenkleri.Koyu else HalkaRenkleri.Acik).oluk,
    uyku = uyku,
    sosyal = sosyal,
    izle = izle,
    oku = oku,
    diger = diger,
    gravurKoyu = KulisRenkleri.GravurKoyu,
    gravurAcik = KulisRenkleri.GravurAcik,
    kartParlakligi = gravurParlakligi,
)
