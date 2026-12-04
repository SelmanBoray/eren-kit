package dev.eren.ajanda.ekran.sahne.veri

import dev.eren.ajanda.cekirdek.AjandaKaydi
import dev.eren.ajanda.cekirdek.AjandaKaynagi
import dev.eren.ajanda.cekirdek.KayitDurumu
import dev.eren.ajanda.cekirdek.KaynakYolu
import dev.eren.ajanda.gozlem.GeriAlmaSonucu
import dev.eren.ajanda.gozlem.OtomatikMetni

/*
 * Kendiliğinden eklenen planın kartta ve Ayrıntı'da tanınması (EZBER.md §4.6 adım 3, Z7). Karar kaydın kendisinden
 * verilir (kaynak yolu, `elle_alanlar`, `olusturma_ms`): kart başına dosya ya da defter okunmaz, liste yavaşlamaz ve
 * "Kulis geçmişini sil" eklenenler defterini silse de kayıt kökenini söylemeyi sürdürür.
 */

object KokenNotu {
    /** Kartın Kalam notu ve Ayrıntı'daki okunuşu. */
    const val NOT = OtomatikMetni.KOKEN

    /** Not, kayıt doğduktan bu kadar sonra düşer (Köken satırı kalır). */
    const val OMUR_MS = 7 * 86_400_000L

    /** TalkBack: kartın okunuşuna eklenen parça. */
    const val OKUNUS = "bildirimden eklendi"

    /** Ayrıntı'daki satırın başlığı ve metinleri. */
    const val BASLIK = "Köken"
    const val METIN = "Bir mesaj bildiriminden kendiliğinden ekledim."
    const val GERI_AL = "Geri al"
    const val SORU_BASLIK = "Plan kaldırılsın mı?"
    const val KALDIR = "Kaldır"
    const val ZATEN_YOK = "Bu plan zaten kaldırılmış."
    const val GERI_ALINAMADI = "Geri alınamadı; yeniden dene."

    fun geriAlindi(baslik: String?): String = if (baslik.isNullOrBlank()) "Geri aldım." else "Geri aldım: ${kisa(baslik)}"

    private fun kisa(s: String) = s.trim().let { if (it.length > 40) it.take(39) + "…" else it }

    /**
     * Kayıt bu özelliğin yolundan mı doğdu: `bildirim` yolu ya da eski servise inerken `arka_plan`'a düşürülmüş hâli
     * (oturum `bildirim`; motorun [dev.eren.ajanda.gozlem.KendiligindenEkleyici.geriAl] kuralıyla aynı).
     */
    fun bildirimden(k: AjandaKaynagi): Boolean =
        k.yol == KaynakYolu.BILDIRIM || (k.yol == KaynakYolu.ARKA_PLAN && k.oturumId == "bildirim")

    /**
     * Kartta "bildirimden" notu var mı: kendiliğinden eklenmiş, açık, onaylı ve silinmemiş kayıt; kullanıcı hiç
     * düzenlememiş (`elle_alanlar` boş) ve doğalı 7 gün olmamış. "geçti" gibi durum notu kartta onu örter (kart başına tek
     * not; çizen bileşen bakar).
     */
    fun kartta(k: AjandaKaydi, simdiMs: Long): Boolean =
        bildirimden(k.kaynak) && !k.taslak && !k.silindi && k.durum == KayitDurumu.ACIK &&
            k.elleAlanlar.isEmpty() && simdiMs - k.olusturmaMs < OMUR_MS
}

/**
 * Ayrıntı'daki Köken satırının "Geri al"ı ([dev.eren.ajanda.gozlem.OtomatikEkleme.geriAl]). Eşzamanlı; arka iş
 * parçacığında çağrılır.
 */
fun interface KokenGeriAlma {
    fun geriAl(kayitId: String, zorla: Boolean): GeriAlmaSonucu
}
