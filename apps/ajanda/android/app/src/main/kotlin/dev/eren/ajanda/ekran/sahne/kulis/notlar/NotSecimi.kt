package dev.eren.ajanda.ekran.sahne.kulis.notlar

import dev.eren.ajanda.gozlem.Icgoru
import java.time.LocalDate
import kotlin.math.abs
import kotlin.random.Random

/**
 * Suflörün notlarının saf hesapları (KULIS.md §5.8, §8.6, §10.3): hangi notların gösterileceği, sırası ve
 * kâğıtların eğikliği. Hepsi belirlenimci: aynı gün ve aynı notlar her açılışta aynı sonucu verir.
 */
object NotSecimi {
    /** Bir günde en çok bu kadar not (§5.8). */
    const val EN_COK = 3

    /** Notun durağan eğikliğinin sınırı (§5.8: ±1.5°). */
    const val EGIM_SINIRI = 1.5f

    /** Düşerken başladığı açının son açıdan uzaklığı (§8.6: son açı ±4°). */
    const val DUSME_ACISI = 4f

    /**
     * Gösterilecek notlar. Motorun sırası (en güçlüden zayıfa) bir halka gibi düşünülür; [tarih]e göre her gün bir
     * adım döner (§10.3 "günde bir döner"), gizlenen türler ([gizli], anahtarla) atlanır, ilk [enCok] tanesi alınır.
     * Seçilenler yine motorun sırasıyla dizilir: en güçlü not hep üstte. Gizlenen bir tür yerini sıradakine bırakır;
     * öteki notların yeri değişmez.
     */
    fun sec(icgoruler: List<Icgoru>, gizli: Set<String>, tarih: LocalDate, enCok: Int = EN_COK): List<Icgoru> {
        val n = icgoruler.size
        if (n == 0 || enCok <= 0) return emptyList()
        val bas = Math.floorMod(tarih.toEpochDay(), n.toLong()).toInt()
        val secilen = (0 until n)
            .map { (bas + it) % n }
            .filter { icgoruler[it].anahtar !in gizli }
            .take(enCok)
            .sorted()
        return secilen.map { icgoruler[it] }
    }

    /**
     * [sira]. notun durağan eğikliği (derece, |e| 0.6…1.5): yön sırayla değişir (üst üste kâğıtlar aynı yana
     * yatmasın), büyüklük notun türü ve günden türeyen sabit tohumla.
     */
    fun egim(anahtar: String, tarih: LocalDate, sira: Int): Float {
        val r = Random(tohum(anahtar, tarih))
        val buyukluk = 0.6f + r.nextFloat() * (EGIM_SINIRI - 0.6f)
        val yon = if (Math.floorMod(sira + tarih.toEpochDay(), 2L) == 0L) -1f else 1f
        return yon * buyukluk
    }

    /** Düşüşün başladığı açı: son açıdan [DUSME_ACISI] kadar, eğikliğin tersi yönünde (kâğıt havada savrulur). */
    fun dusmeBasi(son: Float): Float = son - DUSME_ACISI * (if (son >= 0f) 1f else -1f)

    private fun tohum(anahtar: String, tarih: LocalDate): Int {
        var h = 17
        for (c in anahtar) h = h * 31 + c.code
        return h xor (tarih.toEpochDay() * 2_654_435_761L).toInt()
    }

    /** Sağa kaydırma ne kadar ilerledi (0…1; notun genişliğine göre). */
    fun kaydirmaOrani(ofset: Float, genislik: Float): Float = if (genislik <= 0f) 0f else (ofset / genislik).coerceIn(0f, 1f)

    /**
     * Bırakılan not uçsun mu: genişliğin %35'ini geçtiyse ya da sağa hızlı fırlatıldıysa ([hiz] px/sn, [esikHiz]
     * yoğunluktan bağımsız eşik çağıranın). Sola fırlatma ya da yavaş kısa kaydırma yerine döner.
     */
    fun ucsunMu(ofset: Float, genislik: Float, hiz: Float, esikHiz: Float): Boolean =
        ofset > 0f && (kaydirmaOrani(ofset, genislik) >= 0.35f || (hiz >= esikHiz && abs(ofset) > genislik * 0.08f))
}
