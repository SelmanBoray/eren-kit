package dev.eren.ajanda.ekran.sahne.kulis.notlar

import dev.eren.ajanda.gozlem.Icgoru
import dev.eren.ajanda.gozlem.IcgoruDurumu
import dev.eren.ajanda.gozlem.IcgoruGucu
import dev.eren.ajanda.gozlem.Ogrenme

/** Suflörün notları testlerinin örnek içgörüleri (metinler motorun şablonlarıyla aynı biçimde). */
object NotOrnekleri {
    fun icgoru(
        anahtar: String,
        metin: String,
        yuksek: Double,
        dusuk: Double,
        gun: Int = 18,
        guc: IcgoruGucu = IcgoruGucu.BELIRGIN,
    ) = Icgoru(
        anahtar = anahtar,
        baslik = anahtar,
        metin = metin,
        dayanak = "$gun güne dayanıyor.",
        gunSayisi = gun,
        yuksekGrup = gun / 2,
        dusukGrup = gun - gun / 2,
        yuksekOrtalama = yuksek,
        dusukOrtalama = dusuk,
        p = 0.01,
        etki = 0.9,
        guc = guc,
    )

    val ILK = icgoru(
        "ilk_el_alma__biten",
        "Telefonu sabah 09:30'dan sonra ilk kez eline aldığın günlerde ortalama 4,8 iş bitiyor; daha erken aldığın günlerde 3,1.",
        4.8, 3.1,
    )
    val HAFTA_SONU = icgoru(
        "hafta_sonu__ekran",
        "Hafta sonları günde ortalama 4 saat 10 dakika ekrandasın; hafta içi 2 saat 35 dakika.",
        250.0, 155.0, gun = 21,
    )
    val ADIM = icgoru(
        "adim__uyku",
        "8.000'den fazla adım attığın günlerin gecesinde ortalama 7 saat 40 dakika uyuyorsun; daha az attığın günlerde 6 saat 50 dakika.",
        460.0, 410.0, gun = 19,
    )
    val GECE = icgoru(
        "gece__ertesi_biten",
        "Telefonu gece 00:40'tan sonra bıraktığında ertesi gün ortalama 2,2 iş bitiyor; daha erken bıraktığında 3,9.",
        2.2, 3.9, gun = 17,
    )

    /** Motorun tanımadığı bir tür (çubuksuz) ve çok uzun bir cümle. */
    val UZUN = icgoru(
        "bilinmeyen__uzun",
        "Öğleden sonra takvimine en az iki toplantı düşen ve akşam yürüyüşe çıktığın günlerde, ertesi sabah telefonu " +
            "ilk kez eline aldığın saat ortalama kırk dakika gecikiyor; bu, son üç haftanın neredeyse her perşembesinde " +
            "aynı biçimde tekrarlandı ve suflörün defterinde artık ayrı bir sayfası var.",
        1.0, 0.0, gun = 23,
    )

    fun durum(vararg notlar: Icgoru) = IcgoruDurumu(null, notlar.toList(), emptyList(), "")

    val OGRENIYOR = IcgoruDurumu(Ogrenme(9, 14), emptyList(), emptyList(), "")
}
