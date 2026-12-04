package dev.eren.ajanda.alarm

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/**
 * Kendiliğinden eklenen planların bildirim yüzü (EZBER.md §4.6 adım 2, 4). Üretimde [Bildirimler]; testte sahtesi.
 * Bildirim kanalı "Eklenen planlar"; birden çok ekleme tek bildirimde toplanır.
 */
interface PlanBildiricisi {
    /** "Plana ekledim" bildirimine bir satır ekler (ekranda yoksa kurar). Döner: gösterildi mi. */
    fun planEklendi(kayitId: String, satir: String): Boolean

    /**
     * Satırları ekrandaki "Plana ekledim" bildiriminden kaldırır (hiç kalmazsa bildirim kalkar; kullanıcı kapattıysa
     * yeniden çıkmaz). [bilgi] verilirse ayrı, kısa bir bilgi bildirimi kalır ("Geri aldım" ya da kendini durdurma).
     */
    fun planSatirlariniKaldir(kayitIdler: List<String>, bilgi: EklemeIcerigi.Bilgi?)

    /** Kullanıcının değiştirdiği planlar: kaldırmadan önce sorar ("Kaldır" / "Vazgeç"). */
    fun degistirilmisSor(kayitIdler: List<String>, basliklar: List<String>)

    fun soruyuKapat()
}

/** Bildirimlerin metni (saf; `BildirimIcerigi` gibi). */
object EklemeIcerigi {
    const val KANAL = "Eklenen planlar"
    const val KANAL_ACIKLAMA = "Mesajlardan kendiliğinden eklenen planları haber verir; tek dokunuşla geri alırsın."
    const val BASLIK = "Plana ekledim"
    const val GERI_AL = "Geri al"
    const val TUMUNU_GERI_AL = "Tümünü geri al"
    const val AC = "Aç"
    const val KALDIR = "Kaldır"
    const val VAZGEC = "Vazgeç"
    const val SORU_BASLIGI = "Planı değiştirmiştin"
    const val SORU = "Bu planı değiştirmiştin. Yine de kaldırayım mı?"
    const val SORU_COGUL = "Bu planları değiştirmiştin. Yine de kaldırayım mı?"
    const val GERI_ALINDI = "Geri aldım"
    const val DURDU_BASLIGI = "Otomatik ekleme durdu"

    /** Bildirimde en çok bu kadar satır görünür (fazlası "+n plan daha"). */
    const val GORUNEN_EN_COK = 5

    data class Satir(val kayitId: String, val metin: String)

    /**
     * Bildirimin görünüşü. [geriAlEtiketi]: tek planda "Geri al", çokta "Tümünü geri al" (hepsini geri alır; tek tek geri
     * almak için "Aç"). [acilacakKayit]: "Aç" ve dokunuş tek planda o kaydı açar, çokta uygulamayı.
     * [gizliMetin]: kilit ekranında görünen, ad taşımayan metin.
     */
    data class Gorunum(
        val baslik: String,
        val metin: String,
        val satirlar: List<String>,
        val tasan: Int,
        val geriAlEtiketi: String,
        val acilacakKayit: String?,
        val gizliMetin: String,
    )

    /** Kısa bilgi bildirimi; [sureli] doğruysa birkaç saniye sonra kendiliğinden kalkar. */
    data class Bilgi(val baslik: String, val metin: String, val sureli: Boolean)

    private val GUNLER = listOf("Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi", "Pazar")
    private val AYLAR = listOf("Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran", "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık")

    /**
     * "Cumartesi 20:00 · Ayşe ile yemek" (§4.6). Bir haftadan uzaktaki (ya da geçmişteki) planda gün adının önüne tarih
     * girer: "14 Mart Cumartesi 20:00 · ...".
     */
    fun satir(an: LocalDateTime, baslik: String, bugun: LocalDate): String {
        val g = an.toLocalDate()
        val gun = GUNLER[g.dayOfWeek.value - 1]
        val fark = ChronoUnit.DAYS.between(bugun, g)
        val tarih = if (fark in 0..6) gun else "${g.dayOfMonth} ${AYLAR[g.monthValue - 1]} $gun"
        return "$tarih ${String.format(java.util.Locale.ROOT, "%02d:%02d", an.hour, an.minute)} · $baslik"
    }

    /** Ekrandakine yeni satırı ekler (aynı kayıt bir kez; yenisi sonda). */
    fun birlestir(eski: List<Satir>, yeni: Satir): List<Satir> = eski.filter { it.kayitId != yeni.kayitId } + yeni

    fun gorunum(satirlar: List<Satir>): Gorunum {
        require(satirlar.isNotEmpty())
        val n = satirlar.size
        return if (n == 1) {
            Gorunum(BASLIK, satirlar[0].metin, listOf(satirlar[0].metin), 0, GERI_AL, satirlar[0].kayitId, "1 plan")
        } else {
            val gorunen = satirlar.takeLast(GORUNEN_EN_COK).reversed().map { it.metin }
            Gorunum(BASLIK, "$n plan · ${satirlar.last().metin}", gorunen, n - gorunen.size, TUMUNU_GERI_AL, null, "$n plan")
        }
    }

    fun tasan(n: Int) = "+$n plan daha"

    /** Geri alma onayı: "{başlık} ajandadan kalktı; Silinenler'den geri getirebilirsin." */
    fun geriAlindi(basliklar: List<String>): Bilgi {
        val ne = basliklar.singleOrNull() ?: "${basliklar.size.coerceAtLeast(1)} plan"
        return Bilgi(GERI_ALINDI, "$ne ajandadan kalktı; Silinenler'den geri getirebilirsin.", sureli = true)
    }

    /** Kendini durdurma (§4.4): cümle kalır, kendiliğinden kalkmaz. */
    fun durdu(cumle: String) = Bilgi(DURDU_BASLIGI, cumle, sureli = false)

    fun soru(basliklar: List<String>): Bilgi {
        val soru = if (basliklar.size > 1) SORU_COGUL else SORU
        val ne = basliklar.joinToString(", ")
        return Bilgi(SORU_BASLIGI, if (ne.isEmpty()) soru else "$ne. $soru", sureli = false)
    }
}
