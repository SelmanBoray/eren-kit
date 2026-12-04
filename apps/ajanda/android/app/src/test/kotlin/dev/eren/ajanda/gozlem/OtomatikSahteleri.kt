package dev.eren.ajanda.gozlem

import dev.eren.ajanda.alarm.EklemeIcerigi
import dev.eren.ajanda.alarm.PlanBildiricisi
import dev.eren.ajanda.cekirdek.AjandaKaydi
import dev.eren.ajanda.cekirdek.BildirimKipi
import dev.eren.ajanda.cekirdek.Hatirlatma
import dev.eren.ajanda.cekirdek.KayitGovdesi
import dev.eren.ajanda.cekirdek.KaynakYolu
import dev.eren.ajanda.cekirdek.RetGirdisi
import dev.eren.ajanda.cekirdek.TurKokeni
import dev.eren.ajanda.ekran.kayit
import java.time.LocalDate

/** Kendiliğinden eklemenin sahte çekirdeği: her çağrı [cagrilar]'a yazılır (ne yapıldığı sayılarak sınanır). */
class SahteOtomatikCekirdek(var kip: BildirimKipi = BildirimKipi.EKLE, var yerel: Boolean = true) : OtomatikCekirdek {
    val kayitlar = linkedMapOf<String, AjandaKaydi>()
    val govdeler = linkedMapOf<String, KayitGovdesi>()
    val ret = mutableListOf<RetGirdisi>()
    val cagrilar = mutableListOf<String>()
    var esVar = false
    var ekleHatasi: Exception? = null

    /** O günün ajandası; `null` okunamadı. */
    var gunler: (LocalDate) -> List<AjandaIsi>? = { emptyList() }
    private var sayac = 0

    override fun bildirimKipi(): BildirimKipi = kip.also { cagrilar += "kip" }
    override fun yerelMi(): Boolean = yerel
    override fun bildirimEsiVar(govde: KayitGovdesi): Boolean = esVar.also { cagrilar += "esi" }
    override fun bildirimdenEkle(govde: KayitGovdesi): String {
        cagrilar += "ekle"
        ekleHatasi?.let { throw it }
        val id = "k_oto${++sayac}"
        govdeler[id] = govde
        kayitlar[id] = kayit(id, govde.baslik, govde.zaman, govde.tur, yol = KaynakYolu.BILDIRIM, kokeni = TurKokeni.SENTETIK, aciklama = govde.aciklama)
            .copy(elleAlanlar = emptyList(), hatirlatmalar = govde.hatirlatmalar)
        return id
    }

    override fun kayit(kayitId: String): AjandaKaydi? = kayitlar[kayitId]
    override fun geriAlmaSil(kayitId: String) {
        cagrilar += "sil:$kayitId"
        kayitlar[kayitId] = kayitlar.getValue(kayitId).copy(silindi = true)
    }

    override fun retListesi(): List<RetGirdisi> = ret.toList()
    override fun retAt(islemId: String) {
        cagrilar += "retAt:$islemId"
        ret.removeAll { it.islemId == islemId }
    }

    override fun govdeyiHazirla(govde: KayitGovdesi) = govde
    override fun varsayilanHatirlatmalar(): List<Hatirlatma> = listOf(Hatirlatma.Once(60))
    override fun gun(tarih: LocalDate): List<AjandaIsi>? = gunler(tarih)

    /** Kayıtlara dokunan çağrılar (ekle dışında): özellik kendiliğinden bunları yapmamalı. */
    fun yazanlar() = cagrilar.filter { it.startsWith("sil:") }
}

/** Sahte bildirici: gösterilen satırlar, kaldırılanlar, bilgiler ve sorular. */
class SahteBildirici : PlanBildiricisi {
    val satirlar = linkedMapOf<String, String>()
    val kaldirilan = mutableListOf<String>()
    val bilgiler = mutableListOf<EklemeIcerigi.Bilgi>()
    val sorular = mutableListOf<List<String>>()
    var soruKapandi = 0

    override fun planEklendi(kayitId: String, satir: String): Boolean {
        satirlar[kayitId] = satir
        return true
    }

    override fun planSatirlariniKaldir(kayitIdler: List<String>, bilgi: EklemeIcerigi.Bilgi?) {
        kaldirilan += kayitIdler
        kayitIdler.forEach { satirlar.remove(it) }
        if (bilgi != null) bilgiler += bilgi
    }

    override fun degistirilmisSor(kayitIdler: List<String>, basliklar: List<String>) {
        sorular += kayitIdler
    }

    override fun soruyuKapat() {
        soruKapandi++
    }
}
