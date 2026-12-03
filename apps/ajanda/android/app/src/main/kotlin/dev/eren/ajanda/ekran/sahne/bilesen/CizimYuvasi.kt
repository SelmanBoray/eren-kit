package dev.eren.ajanda.ekran.sahne.bilesen

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.cizim.CizimKipi
import dev.eren.ajanda.ekran.sahne.cizim.GravurPlakasi
import dev.eren.ajanda.ekran.sahne.cizim.GravurTakimi
import dev.eren.ajanda.ekran.sahne.cizim.KayitCizimi
import dev.eren.ajanda.ekran.sahne.cizim.cizimAnahtari
import dev.eren.ajanda.ekran.sahne.tema.Sahne

/**
 * Çizim anahtarından **vektör** plaka yuvası ([PlakaYuvasi]): kaydın vektör çizimi **mürekkep kipinde** ([KayitCizimi],
 * DEFTER.md §8.5). G2a'dan beri kartlar, pullar ve satırlar [gravurYuvasi] alır; bu yuva yalnız henüz taşınmamış özel
 * yerler içindir (Ayrıntı kapağı: canlı parçalar ve köpük; G2b'de vektör takımla birlikte kalkar).
 *
 * - [PlakaDurumu.boyama] 0: kurşun kipi (taslağın kesikli karakalemi, `kursun`); 1: mürekkep; arası (yalnız Ayrıntı
 *   kapağı doğrudan çağırırsa) iki kipin çapraz solması. Kart geçmeyi kendisi cepheyle yapar.
 * - [PlakaDurumu.soluk]: mürekkep kâğıda doğru yarı yarıya açılır (tamamlanmış, iptal, silinen).
 * - [PlakaDurumu.pul]: 44 dp pul; vektör kendi payını bırakır (gravür kırpılarak doldururdu).
 * - Canlı parçalar ([PlakaDurumu.canli]) yalnız çağıran açtığında oynar; köpük patlaması [PlakaDurumu.patlama].
 *
 * Bilinmeyen ya da boş anahtar `genel` çizer.
 */
fun cizimYuvasi(anahtar: String?): PlakaYuvasi {
    val a = cizimAnahtari(anahtar)
    return { d ->
        val m = d.murekkep.takeIf { it != Color.Unspecified } ?: Sahne.defter.murekkep
        val k = d.kagit.takeIf { it != Color.Unspecified } ?: Sahne.defter.kagit
        KayitCizimi(
            anahtar = a,
            ilerleme = d.boyama,
            takim = d.takim,
            canli = d.canli,
            modifier = Modifier.fillMaxSize().then(if (d.pul) Modifier.padding(4.dp) else Modifier),
            karakalemRengi = Sahne.defter.kursun,
            patlama = d.patlama,
            imzaOynasin = d.imzaOynasin,
            kip = CizimKipi.MUREKKEP,
            murekkep = if (d.soluk) lerp(m, k, SOLUK_ORANI) else m,
            kagit = k,
        )
    }
}

/**
 * Çizim anahtarından **gravür** yuvası (DEFTER.md §8, G2a): kartın plakası, satır pulu, kalan kartı ve taslak satırı
 * bunu alır. [GravurPlakasi] durumu ([PlakaDurumu.boyama], [PlakaDurumu.soluk], [PlakaDurumu.pul], iki ton) kendisi
 * okur; vektöre özgü alanlar (`takim`, `canli`, `patlama`, `imzaOynasin`) yok sayılır (gravür durağandır). Bilinmeyen
 * ya da gravürü olmayan anahtar `genel` çizer.
 */
fun gravurYuvasi(anahtar: String?): PlakaYuvasi {
    val a = GravurTakimi.gravurAnahtari(anahtar)
    return { d -> GravurPlakasi(a, d) }
}

private val GRAVUR_YUVALARI = HashMap<String, PlakaYuvasi>()

/** Aynı anahtar için aynı nesne (yeniden çizimde yuva değişmiş sayılmasın). */
fun gravurYuvasiOnbellekli(anahtar: String?): PlakaYuvasi =
    GravurTakimi.gravurAnahtari(anahtar).let { a -> synchronized(GRAVUR_YUVALARI) { GRAVUR_YUVALARI.getOrPut(a) { gravurYuvasi(a) } } }

/** Soluk plakada mürekkebin kâğıda doğru açılma oranı ("karşıtlık ×0.5", DEFTER.md §5.3). */
private const val SOLUK_ORANI = 0.5f

private val YUVALAR = HashMap<String, PlakaYuvasi>()

/** Aynı anahtar için aynı nesne (yeniden çizimde yuva değişmiş sayılmasın). Anahtar önce kayıttaki karşılığına iner. */
fun cizimYuvasiOnbellekli(anahtar: String?): PlakaYuvasi =
    cizimAnahtari(anahtar).let { a -> YUVALAR.getOrPut(a) { cizimYuvasi(a) } }
