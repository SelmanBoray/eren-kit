package dev.eren.ajanda.ekran.sahne.kulis.afis

import dev.eren.ajanda.ekran.sahne.kulis.KulisMetin

/**
 * Afişin metinleri. Görünenler §10.9 listesinden ([KulisMetin]); yalnız TalkBack'e özgü olanlar ("Afişi aç",
 * damganın okunuşu) burada yeni.
 */
object AfisMetni {
    const val HAFTANIN_AFISI = KulisMetin.HAFTANIN_AFISI
    const val BU_HAFTANIN_OYUNU = KulisMetin.BU_HAFTANIN_OYUNU
    const val SUNAR = KulisMetin.KULIS_TIYATROSU_SUNAR
    const val BASROLLERDE = KulisMetin.BASROLLERDE
    const val KADRODA = KulisMetin.KADRODA
    const val BU_HAFTA = KulisMetin.BU_HAFTA
    const val KAPAT = KulisMetin.KAPAT

    /** Kartın TalkBack eylemi. */
    const val AFISI_AC = "Afişi aç"

    /** Damga: üst yayda "REKOR", altta "haftası". */
    const val DAMGA_UST = "Rekor"
    const val DAMGA_ALT = "haftası"
    const val DAMGA_OKUNUSU = "Rekor haftası damgası."
}
