package dev.eren.ajanda.ezber.plan

/**
 * Bir planın kendiliğinden eklemeye uygun olup olmadığının **tek** yeri (EZBER.md §4.3; Z7). Ekleme motoru da fişin
 * "otomatik uygun" bilgisi de buna bakar.
 *
 * Uygun: tanıyıcı kesin saydı, tek ve açık an var, birebir konuşma, gerekçeleri [DISLANAN_GEREKCELER]'den birini
 * taşımıyor. Kesin iki türlüdür: §4.3 onay yolu (A, B ya da C) ya da birebirde karşı tarafın bildirdiği olay
 * ([Gerekce.BILDIRIM], "yarın 9da iş var"; kullanıcı kararı 2026-12-04: "otomatik ekleme olsun"). Öteki her plan en
 * çok fiştir.
 *
 * Dışarıda kalan, bilerek: **grup** ([Gerekce.GRUP] ya da grup konuşması): grupta "tamam" herkesin geleceği anlamına
 * gelmez, gruba söylenen olay da herkesin olayı değildir (§11 soru 6). Genişletmek kullanıcının kararıdır ve yalnız
 * burada değişir (`OtomatikUygunlukTest` bugünkü sınırı sabitler).
 */
object OtomatikUygunluk {
    /** Bu gerekçelerden birini taşıyan plan kendiliğinden eklenmez (fiş olur). */
    val DISLANAN_GEREKCELER: Set<Gerekce> = setOf(Gerekce.GRUP)

    /** Grup konuşmasından gelen plan kendiliğinden eklenebilir mi (§11 soru 6; bu teslimde hayır). */
    const val GRUP_EKLENIR = false

    fun uygun(kesin: Boolean, grup: Boolean, gerekceler: Set<Gerekce>, secenekSayisi: Int): Boolean =
        kesin && secenekSayisi == 1 && (GRUP_EKLENIR || !grup) && gerekceler.none { it in DISLANAN_GEREKCELER }

    /**
     * Tanıyıcının bulgusu: kesin sınıf ve bir onay yolu (A, B, C) ya da bildirilen olay şart. Bildirilen olay ancak
     * gerekçesi yalnız [Gerekce.BILDIRIM] ise (belirsiz saat, gece yarısı gibi bir kuşku taşımıyorsa) uygundur.
     */
    fun uygun(b: PlanBulgusu): Boolean =
        uygun(
            b.sinif == PlanSinifi.KESIN && (b.yol != null || b.gerekceler == setOf(Gerekce.BILDIRIM)),
            b.konusma.grup, b.gerekceler, b.secenekler.size,
        )
}
