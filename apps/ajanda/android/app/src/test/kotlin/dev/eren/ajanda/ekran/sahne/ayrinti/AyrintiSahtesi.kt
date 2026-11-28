package dev.eren.ajanda.ekran.sahne.ayrinti

import dev.eren.ajanda.cekirdek.AjandaKaydi
import dev.eren.ajanda.cekirdek.AjandaOrnegi
import dev.eren.ajanda.cekirdek.BaglantiAsamasi
import dev.eren.ajanda.cekirdek.BaglantiDurumu
import dev.eren.ajanda.cekirdek.CalismaKipi
import dev.eren.ajanda.cekirdek.Degisim
import dev.eren.ajanda.cekirdek.GecmisSayfasi
import dev.eren.ajanda.cekirdek.KayitDurumu
import dev.eren.ajanda.cekirdek.KayitGorunumu
import dev.eren.ajanda.cekirdek.OrnekDurumu
import dev.eren.ajanda.ekran.CekirdekYuzu
import dev.eren.ajanda.ekran.SahteYuz
import dev.eren.ajanda.ekran.sahne.bugun.Hemen
import dev.eren.ajanda.ekran.sahne.bugun.SIMDI
import dev.eren.ajanda.ekran.sahne.veri.AyrintiDeposu
import dev.eren.ajanda.ekran.sahne.veri.DepoOrtami
import dev.eren.ajanda.ekran.sahne.veri.TostKanali
import java.time.ZonedDateTime
import java.util.concurrent.Executor

/**
 * Ayrıntı için sahte çekirdek: [SahteYuz]'ün kayıtlarına ek olarak tekrar örneklerinin durumunu tutar (örnekli
 * `durumDegistir` yalnız o günü değiştirir), bağlantı aşaması, kip, bekleyen kayıtlar ve geçmiş sayfası.
 */
class AyrintiCekirdegi(val sahte: SahteYuz = SahteYuz()) : CekirdekYuzu by sahte {
    var asama: BaglantiAsamasi = BaglantiAsamasi.CANLI
    var kipi: CalismaKipi = CalismaKipi.BAGLI
    var gecmisSayfasi: GecmisSayfasi? = null
    val bekleyenler = mutableSetOf<String>()
    val cagrilar get() = sahte.cagrilar

    fun ekle(vararg k: AjandaKaydi) = k.forEach { sahte.kayitlar[it.kayitId] = it }
    fun kaydi(id: String): AjandaKaydi = sahte.kayitlar.getValue(id)

    override fun kayit(kayitId: String): KayitGorunumu? =
        sahte.kayit(kayitId)?.let { it.copy(bekleyen = kayitId in bekleyenler) }

    override fun baglantiAdresi(): String = "ws://100.64.0.1:8765"
    override fun baglantiDurumu(): BaglantiDurumu = BaglantiDurumu(asama, 0, sahte.ret.size, null, null, null)
    override fun kip(): CalismaKipi = kipi

    override fun durumDegistir(kayitId: String, durum: KayitDurumu, ornekTarihi: String?) {
        if (ornekTarihi == null) {
            sahte.durumDegistir(kayitId, durum, null)
            return
        }
        sahte.cagrilar += "durum:$kayitId:$durum:$ornekTarihi"
        val k = kaydi(kayitId)
        val digerleri = k.ornekler.filter { it.tarih != ornekTarihi }
        val yeni = when (durum) {
            KayitDurumu.ACIK -> digerleri
            KayitDurumu.TAMAM -> digerleri + AjandaOrnegi(ornekTarihi, OrnekDurumu.TAMAM)
            KayitDurumu.IPTAL -> digerleri + AjandaOrnegi(ornekTarihi, OrnekDurumu.IPTAL)
        }
        sahte.kayitlar[kayitId] = k.copy(ornekler = yeni)
    }

    override fun gecmis(kayitId: String): GecmisSayfasi? = gecmisSayfasi
}

/** Sahte çekirdekli, hemen çalışan ayrıntı deposu ve tost kanalı (tek iş parçacığı yok: işler çağıran iş parçacığında). */
fun ayrintiDeposu(
    c: CekirdekYuzu,
    saat: () -> ZonedDateTime = { SIMDI },
    calistirici: Executor = Hemen,
    anaya: (() -> Unit) -> Unit = { it() },
): Pair<AyrintiDeposu, TostKanali> {
    val kanal = TostKanali { saat().toInstant().toEpochMilli() }
    val ortam = DepoOrtami({ c }, saat, calistirici, anaya, kanal, { false }, {})
    return AyrintiDeposu(ortam) to kanal
}

/** Gözlemci bildirimi gibi: kardeşin değişikliği alması (Bugün deposu üretimde dağıtır). */
fun AyrintiDeposu.bildir(vararg id: String, gecmis: List<String> = emptyList(), ret: Boolean = false) =
    degistiArkada(Degisim(id.toList(), false, ret, false, false, gecmis))
