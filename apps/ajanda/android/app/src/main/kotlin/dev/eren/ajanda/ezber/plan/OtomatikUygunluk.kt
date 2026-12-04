package dev.eren.ajanda.ezber.plan

/**
 * Bir planın kendiliğinden eklemeye uygun olup olmadığının **tek** yeri (EZBER.md §4.3, §4.4; Z7). Hem ekleme motoru
 * hem ölçüm kapısının sayacı buna bakar: kapı, kendiliğinden eklenecek olanın isabetini ölçer.
 *
 * Uygun: tanıyıcı kesin saydı (§4.3 yol A, B ya da C), tek ve açık an var, birebir konuşma, gerekçeleri
 * [DISLANAN_GEREKCELER]'den birini taşımıyor. Öteki her plan en çok fiştir.
 *
 * Bu teslimde dışarıda kalanlar, bilerek:
 * - **Bildirilen olay** ([Gerekce.BILDIRIM], "yarın 9da iş var"): karşı tarafın kullanıcıya söylediği olay.
 * - **Grup** ([Gerekce.GRUP] ya da grup konuşması): grupta "tamam" herkesin geleceği anlamına gelmez (§11 soru 6).
 * Kullanıcı bu türlerin de bir gün kendiliğinden eklenmesini bekliyor; genişletmek onun kararıdır ve yalnız burada
 * değişir (`OtomatikUygunlukTest` bugünkü sınırı sabitler).
 */
object OtomatikUygunluk {
    /** Bu gerekçelerden birini taşıyan plan kendiliğinden eklenmez (fiş olur). */
    val DISLANAN_GEREKCELER: Set<Gerekce> = setOf(Gerekce.BILDIRIM, Gerekce.GRUP)

    /** Grup konuşmasından gelen plan kendiliğinden eklenebilir mi (§11 soru 6; bu teslimde hayır). */
    const val GRUP_EKLENIR = false

    fun uygun(kesin: Boolean, grup: Boolean, gerekceler: Set<Gerekce>, secenekSayisi: Int): Boolean =
        kesin && secenekSayisi == 1 && (GRUP_EKLENIR || !grup) && gerekceler.none { it in DISLANAN_GEREKCELER }

    /** Tanıyıcının bulgusu: kesin sınıf ve bir onay yolu (A, B, C) şart. */
    fun uygun(b: PlanBulgusu): Boolean =
        uygun(b.sinif == PlanSinifi.KESIN && b.yol != null, b.konusma.grup, b.gerekceler, b.secenekler.size)
}
