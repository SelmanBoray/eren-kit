package dev.eren.ajanda.ekran.sahne.perde

import dev.eren.ajanda.ekran.sahne.veri.BugunKaydi
import dev.eren.ajanda.ekran.sahne.veri.BugunModeli
import dev.eren.ajanda.ekran.sahne.veri.GunGrubu
import dev.eren.ajanda.ekran.sahne.veri.Gorunus
import dev.eren.ajanda.ekran.sahne.veri.LevhaHali
import dev.eren.ajanda.ekran.sahne.veri.komsuRenkleriAyir
import java.time.LocalDate
import java.time.LocalTime

/** Perde testlerinin uydurma, nötr günleri. Gün: 12 Mart 2026 (Perşembe). */
internal val PERDE_GUNU: LocalDate = LocalDate.of(2026, 3, 12)
internal val AKSAM: LocalTime = LocalTime.of(21, 40)

internal fun is_(
    id: String,
    baslik: String,
    cizim: String,
    zaman: String? = null,
    bitti: Boolean = false,
    iptal: Boolean = false,
    tamamlanabilir: Boolean = true,
) = BugunKaydi(
    anahtar = id, kayitId = id, baslik = baslik, zaman = zaman, renk = Gorunus.renkAnahtardan(cizim), cizim = cizim,
    hal = if (bitti || iptal) LevhaHali.BITTI else LevhaHali.ACIK, iptal = iptal, tamamlanabilir = tamamlanabilir,
)

internal fun perdeGunu(
    bitenler: List<BugunKaydi> = emptyList(),
    acikler: List<BugunKaydi> = emptyList(),
    yarin: List<BugunKaydi> = emptyList(),
    kalanlar: List<BugunKaydi> = emptyList(),
): BugunModeli = BugunModeli.yukleniyor(PERDE_GUNU).copy(
    yuklendi = true,
    bitenler = bitenler,
    acikler = acikler,
    kalanlar = kalanlar,
    yaklasanlar = if (yarin.isEmpty()) emptyList() else listOf(
        GunGrubu(PERDE_GUNU.plusDays(1).toString(), Gorunus.gunBasligi(PERDE_GUNU.plusDays(1), PERDE_GUNU), yarin),
    ),
).komsuRenkleriAyir()

internal object Gunler {
    /** Dört iş bitti, ikisi açık, yarın iki iş. */
    val DOLU = perdeGunu(
        bitenler = listOf(
            is_("vitamin", "Vitamin", "ilac", "08:00", bitti = true),
            is_("kahve", "Kahve molası", "kahve", "10:30", bitti = true),
            is_("kargo", "Kargo teslimi", "kargo", "12:00", bitti = true),
            is_("yuruyus", "Akşam yürüyüşü", "spor", "18:00", bitti = true),
        ),
        acikler = listOf(
            is_("market", "Market alışverişi", "market", "Akşam"),
            is_("fatura", "Su faturası", "fatura", "Tüm gün"),
        ),
        yarin = listOf(is_("kitap", "Kitap iadesi", "kitap", "11:00"), is_("toplanti", "Ekip toplantısı", "toplanti", "14:00")),
    )

    /** Üç iş, hepsi bitti; biri iptal (sahneye çıkmaz). */
    val HEPSI = perdeGunu(
        bitenler = listOf(
            is_("bitki", "Çiçekleri sula", "bitki", "Sabah", bitti = true),
            is_("disci", "Diş kontrolü", "dis", "15:00", bitti = true),
            is_("yemek", "Akşam yemeği", "yemek", "19:30", bitti = true),
            is_("iptal", "Toplantı", "toplanti", "16:00", iptal = true),
        ),
        yarin = listOf(is_("araba", "Arabayı yıkat", "araba", "Öğleden sonra")),
    )

    /** Hiçbir şey bitmedi; üç iş açık, bir not (sayılmaz). */
    val SAKIN = perdeGunu(
        acikler = listOf(
            is_("temizlik", "Mutfak temizliği", "temizlik", "Akşam"),
            is_("telefon", "Kuaföre telefon et", "telefon", "Tüm gün"),
            is_("camasir", "Çamaşırları as", "camasir", "20:00"),
            is_("not", "Kapı kodu 4512", "genel", "Tüm gün", tamamlanabilir = false),
        ),
        kalanlar = listOf(is_("eski", "Kargo iadesi", "kargo", "Dün")),
    )

    val BOS = perdeGunu()

    /** Kalabalık gün: on iki iş bitti (biri çok uzun başlıklı), beşi açık, yarın üç iş. */
    val KALABALIK = perdeGunu(
        bitenler = listOf(
            is_("b1", "Sabah koşusu", "spor", "07:00", bitti = true),
            is_("b2", "Vitamin", "ilac", "08:00", bitti = true),
            is_("b3", "Yıllık sağlık kontrolü için randevu formunu doldurup gönder", "doktor", "09:00", bitti = true),
            is_("b4", "Kahve molası", "kahve", "10:30", bitti = true),
            is_("b5", "Kargo teslimi", "kargo", "11:00", bitti = true),
            is_("b6", "Market alışverişi", "market", "12:30", bitti = true),
            is_("b7", "Fatura öde", "fatura", "13:00", bitti = true),
            is_("b8", "Bitkileri sula", "bitki", "14:00", bitti = true),
            is_("b9", "Arabayı yıkat", "araba", "15:00", bitti = true),
            is_("b10", "Mektubu postala", "mektup", "16:00", bitti = true),
            is_("b11", "Musluğu tamir et", "tamir", "17:00", bitti = true),
            is_("b12", "Akşam yemeği", "yemek", "19:00", bitti = true),
        ),
        acikler = listOf(
            is_("a1", "Kitap oku", "kitap", "Gece"),
            is_("a2", "Çamaşırları katla", "camasir", "Akşam"),
            is_("a3", "Telefonu şarja tak", "telefon", "Tüm gün"),
            is_("a4", "Kamp listesi", "kamp", "Tüm gün"),
            is_("a5", "Bilet al", "eglence", "Tüm gün"),
        ),
        yarin = listOf(
            is_("y1", "Ekip toplantısı", "toplanti", "09:30"),
            is_("y2", "Kuaför", "sac", "13:00"),
            is_("y3", "Doğum günü hediyesi", "dogum_gunu", "Tüm gün"),
        ),
    )
}
