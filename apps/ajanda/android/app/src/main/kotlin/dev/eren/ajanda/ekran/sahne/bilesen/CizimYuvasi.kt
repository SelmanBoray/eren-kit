package dev.eren.ajanda.ekran.sahne.bilesen

import dev.eren.ajanda.ekran.sahne.cizim.GravurPlakasi
import dev.eren.ajanda.ekran.sahne.cizim.GravurTakimi

/**
 * Çizim anahtarından **gravür** yuvası (DEFTER.md §8): kartın plakası, satır pulu, kalan kartı ve taslak satırı
 * bunu alır. [GravurPlakasi] durumu ([PlakaDurumu.boyama], [PlakaDurumu.soluk], [PlakaDurumu.pul], iki ton) kendisi
 * okur. Bilinmeyen ya da gravürü olmayan anahtar `genel` çizer.
 */
fun gravurYuvasi(anahtar: String?): PlakaYuvasi {
    val a = GravurTakimi.gravurAnahtari(anahtar)
    return { d -> GravurPlakasi(a, d) }
}

private val GRAVUR_YUVALARI = HashMap<String, PlakaYuvasi>()

/** Aynı anahtar için aynı nesne (yeniden çizimde yuva değişmiş sayılmasın). */
fun gravurYuvasiOnbellekli(anahtar: String?): PlakaYuvasi =
    GravurTakimi.gravurAnahtari(anahtar).let { a -> synchronized(GRAVUR_YUVALARI) { GRAVUR_YUVALARI.getOrPut(a) { gravurYuvasi(a) } } }
