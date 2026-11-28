package dev.eren.ajanda.ekran.sahne.form

import dev.eren.ajanda.cekirdek.DuzenlemeTemeli
import dev.eren.ajanda.cekirdek.KayitGovdesi
import dev.eren.ajanda.ekran.CekirdekYuzu
import dev.eren.ajanda.ekran.SahteYuz
import dev.eren.ajanda.ekran.sahne.bugun.Hemen
import dev.eren.ajanda.ekran.sahne.bugun.SIMDI
import dev.eren.ajanda.ekran.sahne.veri.FormDeposu
import dev.eren.ajanda.ekran.sahne.veri.GeciciEkHatti
import dev.eren.ajanda.ekran.sahne.veri.TostKanali

/** Çekirdeğe gidenleri tutan sahte yüz: kapı testleri çekirdeğe tam olarak ne gittiğine bakar. */
class FormCekirdegi(val sahte: SahteYuz = SahteYuz()) : CekirdekYuzu by sahte {
    val eklenenler = mutableListOf<KayitGovdesi>()
    val duzenlenenler = mutableListOf<Triple<String, DuzenlemeTemeli?, KayitGovdesi>>()
    val cagrilar get() = sahte.cagrilar

    override fun ekle(govde: KayitGovdesi): String {
        eklenenler += govde
        return sahte.ekle(govde)
    }

    override fun duzenle(kayitId: String, temel: DuzenlemeTemeli?, govde: KayitGovdesi) {
        duzenlenenler += Triple(kayitId, temel, govde)
        sahte.duzenle(kayitId, temel, govde)
    }
}

/** Hemen çalışan form deposu (testte arka iş parçacığı yok), sabit saat ve İstanbul dilimi. */
fun sahteFormDeposu(c: CekirdekYuzu, tost: TostKanali? = TostKanali(), ek: GeciciEkHatti = GeciciEkHatti { 1L }): FormDeposu = FormDeposu(
    yuz = { c },
    calistirici = Hemen,
    anaya = { it() },
    tost = tost,
    ekHatti = ek,
    saat = { SIMDI },
    cihazDilimi = { "Europe/Istanbul" },
)
