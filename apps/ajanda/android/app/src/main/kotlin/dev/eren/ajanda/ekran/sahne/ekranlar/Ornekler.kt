package dev.eren.ajanda.ekran.sahne.ekranlar

import androidx.compose.runtime.Immutable
import dev.eren.ajanda.ekran.sahne.tema.LevhaRengi

/**
 * Vitrin kaydı: depo verilmeden (iskelet testleri, önizleme) çizilen ekranların uydurma örnekleri. Ekranlar
 * çekirdeğe bağlı çalışır; bunlar yalnız depo `null` iken görünür (Bugün, Takvim, Tarihsizler ve ayrıntı vitrini).
 */
@Immutable
data class OrnekKayit(
    val id: String,
    val baslik: String,
    val zaman: String?,
    val renk: LevhaRengi,
    val taslak: Boolean = false,
    val bitti: Boolean = false,
    val tarihsiz: Boolean = false,
    /** Takvimde hangi güne düştüğü, bugüne göre gün farkı. */
    val gunFarki: Int = 0,
)

object Ornekler {
    val hepsi: List<OrnekKayit> = listOf(
        OrnekKayit("ornek-kahve", "Kahve molası", "15:30", LevhaRengi.HARDAL),
        OrnekKayit("ornek-dis", "Diş kontrolü", "17:00", LevhaRengi.PEMBE),
        OrnekKayit("ornek-market", "Market alışverişi", "Akşam", LevhaRengi.KOBALT),
        OrnekKayit("ornek-kargo", "Kargo teslimi", "Öğleden sonra", LevhaRengi.CAM),
        OrnekKayit("ornek-fatura", "Fatura ödemesi", "yarın, 10:00", LevhaRengi.GECE, taslak = true),
        OrnekKayit("ornek-ilac", "Vitamin", "09:00", LevhaRengi.DOMATES, bitti = true),
        OrnekKayit("ornek-kamp", "Kamp çadırını onar", null, LevhaRengi.KUM, tarihsiz = true),
        OrnekKayit("ornek-imza", "Formu imzala", null, LevhaRengi.GOK, tarihsiz = true),
        OrnekKayit("ornek-zil", "Kapı zilini değiştir", null, LevhaRengi.DOMATES, tarihsiz = true),
        OrnekKayit("ornek-yarin", "Kitap iadesi", "11:00", LevhaRengi.GOK, gunFarki = 1),
        OrnekKayit("ornek-hafta", "Bisiklet bakımı", "Sabah", LevhaRengi.CAM, gunFarki = 4),
        OrnekKayit("ornek-gecen", "Su faturası", "14:00", LevhaRengi.KOBALT, bitti = true, gunFarki = -3),
    )

    val bugun get() = hepsi.filter { !it.tarihsiz && it.gunFarki == 0 }
    val tarihsizler get() = hepsi.filter { it.tarihsiz }

    fun bul(id: String?): OrnekKayit? = hepsi.firstOrNull { it.id == id }
}
