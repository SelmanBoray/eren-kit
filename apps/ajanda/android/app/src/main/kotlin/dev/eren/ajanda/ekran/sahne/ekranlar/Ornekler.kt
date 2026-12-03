package dev.eren.ajanda.ekran.sahne.ekranlar

import androidx.compose.runtime.Immutable

/**
 * Vitrin kaydı: depo verilmeden (iskelet testleri, önizleme) çizilen ekranların uydurma örnekleri. Ekranlar
 * çekirdeğe bağlı çalışır; bunlar yalnız depo `null` iken görünür (Bugün, Takvim, Tarihsizler ve ayrıntı vitrini).
 */
@Immutable
data class OrnekKayit(
    val id: String,
    val baslik: String,
    val zaman: String?,
    val taslak: Boolean = false,
    val bitti: Boolean = false,
    val tarihsiz: Boolean = false,
    /** Takvimde hangi güne düştüğü, bugüne göre gün farkı. */
    val gunFarki: Int = 0,
)

object Ornekler {
    val hepsi: List<OrnekKayit> = listOf(
        OrnekKayit("ornek-kahve", "Kahve molası", "15:30"),
        OrnekKayit("ornek-dis", "Diş kontrolü", "17:00"),
        OrnekKayit("ornek-market", "Market alışverişi", "Akşam"),
        OrnekKayit("ornek-kargo", "Kargo teslimi", "Öğleden sonra"),
        OrnekKayit("ornek-fatura", "Fatura ödemesi", "yarın, 10:00", taslak = true),
        OrnekKayit("ornek-ilac", "Vitamin", "09:00", bitti = true),
        OrnekKayit("ornek-kamp", "Kamp çadırını onar", null, tarihsiz = true),
        OrnekKayit("ornek-imza", "Formu imzala", null, tarihsiz = true),
        OrnekKayit("ornek-zil", "Kapı zilini değiştir", null, tarihsiz = true),
        OrnekKayit("ornek-yarin", "Kitap iadesi", "11:00", gunFarki = 1),
        OrnekKayit("ornek-hafta", "Bisiklet bakımı", "Sabah", gunFarki = 4),
        OrnekKayit("ornek-gecen", "Su faturası", "14:00", bitti = true, gunFarki = -3),
    )

    val bugun get() = hepsi.filter { !it.tarihsiz && it.gunFarki == 0 }
    val tarihsizler get() = hepsi.filter { it.tarihsiz }

    fun bul(id: String?): OrnekKayit? = hepsi.firstOrNull { it.id == id }
}
