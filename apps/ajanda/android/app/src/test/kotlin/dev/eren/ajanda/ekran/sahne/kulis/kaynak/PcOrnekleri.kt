package dev.eren.ajanda.ekran.sahne.kulis.kaynak

import dev.eren.ajanda.gozlem.PcKanalOzeti

/** Bilgisayar satırının örnek hâlleri (§4.3 tablosu); saat [KaynakOrnekleri.SIMDI]. Veriler uydurmadır. */
internal object PcOrnekleri {
    private val o = KaynakOrnekleri

    /** 25 dakika önce (bugün 21:05). */
    val YAKIN: Long = o.SIMDI.minusMinutes(25).toInstant().toEpochMilli()

    /** Dün 18:40. */
    val DUN: Long = o.SIMDI.minusDays(1).withHour(18).withMinute(40).toInstant().toEpochMilli()

    val eslesmedi = PcDurumu(PcKanalOzeti.ESLESMEDI, acik = false)
    val servisEski = PcDurumu(PcKanalOzeti.SERVIS_ESKI, acik = false)
    val kapali = PcDurumu(PcKanalOzeti.KAPALI, acik = false)
    val acmaBekliyor = PcDurumu(PcKanalOzeti.HENUZ_YOK, acik = true, ayarBekliyor = true)
    val henuzYok = PcDurumu(PcKanalOzeti.HENUZ_YOK, acik = true)
    val ulasilamadi = PcDurumu(PcKanalOzeti.ULASILAMADI, acik = true, sonVeriMs = DUN)
    val hata = PcDurumu(PcKanalOzeti.HATA, acik = true, sonVeriMs = YAKIN)
    val durmus = PcDurumu(PcKanalOzeti.DURMUS, acik = true, sonVeriMs = DUN)
    val calisiyor = PcDurumu(PcKanalOzeti.CALISIYOR, acik = true, sonVeriMs = YAKIN)
    val basliksiz = calisiyor.copy(basliklar = false)
    val saatUyusmuyor = calisiyor.copy(saatUyusmuyor = true)
    val silmeBekliyor = kapali.copy(silmeBekliyor = true)
}

/**
 * Bilgisayar kaynağı olan sahte kapı: telefon kaynakları [ic]'ten; bilgisayarın hâli [pc], istekler sayılır,
 * dinleyiciler elle tetiklenir ([haberVer]).
 */
internal class SahtePcKapisi(
    var pc: PcDurumu?,
    val ic: SahteKaynakKapisi = SahteKaynakKapisi(),
    var eslestirmeAcilir: Boolean = false,
) : KaynakKapisi by ic {
    val pcIstekleri = mutableListOf<Pair<Boolean, Boolean?>>()
    var pcOkuma = 0
    var eslestirme = 0
    val dinleyiciler = mutableListOf<(Boolean) -> Unit>()

    override suspend fun pcDurumu(): PcDurumu? {
        pcOkuma++
        return pc
    }

    override suspend fun pcAyarla(acik: Boolean, basliklar: Boolean?) {
        pcIstekleri += acik to basliklar
        pc = pc?.let { PcSatiri.degistir(it, acik, basliklar) }
    }

    override fun eslestirmeyiAc(): Boolean {
        eslestirme++
        return eslestirmeAcilir
    }

    override fun pcDinle(dinle: (yeniVeri: Boolean) -> Unit): () -> Unit {
        dinleyiciler += dinle
        return { dinleyiciler -= dinle }
    }

    fun haberVer(yeni: Boolean) = dinleyiciler.toList().forEach { it(yeni) }
}
