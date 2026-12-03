package dev.eren.ajanda.ekran.sahne.bilesen

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.cizim.CizimKipi
import dev.eren.ajanda.ekran.sahne.cizim.KayitCizimi
import dev.eren.ajanda.ekran.sahne.cizim.cizimAnahtari
import dev.eren.ajanda.ekran.sahne.tema.Sahne

/**
 * Çizim anahtarından plaka yuvası ([PlakaYuvasi]): aşama 1'in ara hâli, kaydın vektör çizimi **mürekkep kipinde**
 * ([KayitCizimi], DEFTER.md §8.5). Aşama 2'de (G2a) bu dosyanın yerine gravür yuvası (`GravurPlakasi`) gelir; imza
 * (`(String?) -> PlakaYuvasi`) aynı kalırsa çağıran ekranlar ve kart değişmez.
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

/** Soluk plakada mürekkebin kâğıda doğru açılma oranı ("karşıtlık ×0.5", DEFTER.md §5.3). */
private const val SOLUK_ORANI = 0.5f

private val YUVALAR = HashMap<String, PlakaYuvasi>()

/** Aynı anahtar için aynı nesne (yeniden çizimde yuva değişmiş sayılmasın). Anahtar önce kayıttaki karşılığına iner. */
fun cizimYuvasiOnbellekli(anahtar: String?): PlakaYuvasi =
    cizimAnahtari(anahtar).let { a -> YUVALAR.getOrPut(a) { cizimYuvasi(a) } }
