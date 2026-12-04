package dev.eren.ajanda.ekran.sahne

import dev.eren.ajanda.cekirdek.Degisim
import dev.eren.ajanda.cekirdek.DuzenlemeTemeli
import dev.eren.ajanda.cekirdek.GunBolumu
import dev.eren.ajanda.cekirdek.KayitDurumu
import dev.eren.ajanda.cekirdek.KayitGovdesi
import dev.eren.ajanda.ekran.CekirdekYuzu
import dev.eren.ajanda.ekran.an
import dev.eren.ajanda.ekran.gun
import dev.eren.ajanda.ekran.kayit
import dev.eren.ajanda.ekran.sahne.bugun.BugunCekirdegi
import dev.eren.ajanda.ekran.sahne.bugun.DILIM
import dev.eren.ajanda.ekran.sahne.bugun.GUN
import dev.eren.ajanda.ekran.sahne.bugun.Hemen
import dev.eren.ajanda.ekran.sahne.bugun.gunSonra
import dev.eren.ajanda.ekran.sahne.spot.IlkSecici
import dev.eren.ajanda.ekran.sahne.spot.SpotDeposu
import dev.eren.ajanda.ekran.sahne.veri.BugunDeposu
import java.time.LocalTime
import java.time.ZonedDateTime

/** Bağlanmış sahnenin testleri için: düzenlemeyi de gözlemciye bildiren sahte çekirdek (Spot'un kabulü Bugün'e insin). */
class BildirenCekirdek(val b: BugunCekirdegi) : CekirdekYuzu by b {
    override fun duzenle(kayitId: String, temel: DuzenlemeTemeli?, govde: KayitGovdesi) {
        b.duzenle(kayitId, temel, govde)
        b.gozlemci?.degisti(Degisim(listOf(kayitId), false, false, false, false, emptyList()))
    }
}

/** Testin anı: 12 Mart 2026'nın [saat]'i (İstanbul). */
fun gununAni(saat: String): ZonedDateTime = ZonedDateTime.of(GUN, LocalTime.parse(saat), DILIM)

/**
 * Uygulamadaki gibi bağlanmış sahne: tek saat, tek (hemen çalışan) iş sırası, tek gözlemci kaydı Bugün'e ve Spot'a.
 * Spot belirlenimli seçer (listenin ilki). [saat] her okunuşta çağrılır (testte değiştirilebilir).
 */
class BagliSahne(val c: BugunCekirdegi = BugunCekirdegi(), val saat: () -> ZonedDateTime) {
    val yuz = BildirenCekirdek(c)
    val spot = SpotDeposu({ yuz }, Hemen, { it() }, saat, IlkSecici, { DILIM.id })
    val depo = BugunDeposu(
        yuz = { yuz },
        saat = saat,
        calistirici = Hemen,
        anaya = { it() },
        baglan = { g -> c.gozlemci = g.ileBirlikte(spot::degisti); { c.gozlemci = null } },
    )

    fun basla(): BagliSahne = also { depo.acilisOynadi = true; depo.basla() }
}

/**
 * Görüntülerin günü (Bugün görüntülerinin "normal" günü, yoğun eşiğinin bir altında: beş açık iş) ve Tarihsizler'de
 * bekleyen iki iş. [aksam]: akşama kadar olanlar bitmiş (perdenin kadrosu), market ve diş açık (yarına emanet).
 */
fun BugunCekirdegi.gunuKur(aksam: Boolean = false) {
    val b = GUN.toString()
    fun d(bitti: Boolean) = if (aksam && bitti) KayitDurumu.TAMAM else KayitDurumu.ACIK
    ekle(
        kayit("toplanti", "Ekip toplantısı", an(b, "09:30"), durum = d(true)),
        kayit("araba", "Arabayı yıkat", an(b, "14:45"), durum = d(true)),
        kayit("dis", "Diş kontrolü", an(b, "17:00")),
        kayit("market", "Market alışverişi", gun(b, bolum = GunBolumu.AKSAM)),
        kayit("kargo", "Kargo teslimi", gun(b, bolum = GunBolumu.OGLEDEN_SONRA), durum = d(true)),
        kayit("kitap", "Kitap iadesi", an(gunSonra(1), "11:00")),
        kayit("bisiklet", "Bisiklet bakımı", gun(gunSonra(4), bolum = GunBolumu.SABAH)),
    )
    tarihsizler()
}

/** Tarihsizler'de bekleyen iki iş (Spot'un adayları; ilki seçilir). */
fun BugunCekirdegi.tarihsizler() {
    val once = gununAni("14:20").minusDays(12).toInstant().toEpochMilli()
    ekle(
        kayit("zil", "Kapı zilini değiştir", olusturma = once),
        kayit("iade", "Kargoyu geri gönder", olusturma = once),
    )
}
