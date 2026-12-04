package dev.eren.ajanda.turne

enum class AdimSonucu(val kod: String) {
    UYGULANDI("uygulandi"),
    YOK_SAYILDI("yok_sayildi"),
    GONDEREN_TANIMSIZ("gonderen_tanimsiz"),
}

/**
 * Gönderen başına alıcı durumu (§8). Görünümlerin kendisi değil sıraları tutulur: telefon görünüm almaz; iPad
 * tarafı içeriği bu sıraların yanında saklar.
 */
class GonderenDurumu(
    var durum: Durum,
    /** Yalnız [Durum.BEKLIYOR]'da: katılanın beklediği tanışma. */
    var tid: String?,
    var taban: Long,
    var dizinSira: Long = 0,
    val dizinYuvalari: MutableMap<String, Long> = mutableMapOf(),
    val sonSira: MutableMap<String, Long> = mutableMapOf(),
    val gorunumler: MutableMap<String, Long> = mutableMapOf(),
    var semalarSira: Long = 0,
    var semalar: List<String> = emptyList(),
) {
    enum class Durum(val kod: String) { BEKLIYOR("bekliyor"), BAGLI("bagli") }

    override fun toString() = "GonderenDurumu(${durum.kod}, taban=$taban)"
}

/**
 * Alıcı durum makinesi (§8): §6.7'den geçmiş içerikler sırayla uygulanır. Saf ve bellek içi; kalıcılık (durum +
 * işlenmiş `zarf_id` tek işlemde) çağıranındır.
 */
class AliciDurumu(val gonderenler: MutableMap<String, GonderenDurumu> = mutableMapOf()) {

    fun uygula(gonderen: String, ic: Icerik): AdimSonucu {
        val sira = ic.sira
        val g = gonderenler[gonderen]
        if (g == null) {
            if (ic !is Icerik.Tanisma) return AdimSonucu.GONDEREN_TANIMSIZ
            gonderenler[gonderen] = yeniBagli(sira, sira, ic.semalar)
            return AdimSonucu.UYGULANDI
        }
        if (g.durum == GonderenDurumu.Durum.BEKLIYOR) {
            if (ic !is Icerik.TanismaTamam || ic.tid != g.tid) return AdimSonucu.YOK_SAYILDI
            gonderenler[gonderen] = yeniBagli(sira, 0, emptyList())
            return AdimSonucu.UYGULANDI
        }
        if (sira <= g.taban) return AdimSonucu.YOK_SAYILDI
        return when (ic) {
            is Icerik.Gorunum -> {
                val y = ic.yuvaAdi
                if (sira <= (g.sonSira[y] ?: 0)) return AdimSonucu.YOK_SAYILDI
                if (sira < g.dizinSira) {
                    val surum = g.dizinYuvalari[y]
                    if (surum == null || sira < surum) return AdimSonucu.YOK_SAYILDI
                }
                g.gorunumler[y] = sira
                g.sonSira[y] = sira
                AdimSonucu.UYGULANDI
            }
            is Icerik.GorunumSil -> {
                val yuvalar = ic.yuvalar
                if (yuvalar != null) {
                    for (y in yuvalar) {
                        if (sira > (g.sonSira[y] ?: 0)) {
                            g.gorunumler.remove(y)
                            g.sonSira[y] = sira
                        }
                    }
                    AdimSonucu.UYGULANDI
                } else {
                    dizinUygula(g, sira, emptyMap())
                }
            }
            is Icerik.Dizin -> dizinUygula(g, sira, ic.yuvalar.toMap())
            is Icerik.Ayrilma -> {
                gonderenler.remove(gonderen)
                AdimSonucu.UYGULANDI
            }
            is Icerik.Tanisma -> {
                gonderenler[gonderen] = yeniBagli(sira, sira, ic.semalar)
                AdimSonucu.UYGULANDI
            }
            is Icerik.Yetenek -> {
                if (sira <= g.semalarSira) return AdimSonucu.YOK_SAYILDI
                g.semalarSira = sira
                g.semalar = ic.semalar
                AdimSonucu.UYGULANDI
            }
            is Icerik.TazeleIste -> AdimSonucu.UYGULANDI
            is Icerik.TanismaTamam, is Icerik.Bilinmeyen -> AdimSonucu.YOK_SAYILDI
        }
    }

    private fun dizinUygula(g: GonderenDurumu, sira: Long, yuvalar: Map<String, Long>): AdimSonucu {
        if (sira < g.dizinSira) return AdimSonucu.YOK_SAYILDI
        g.dizinSira = sira
        g.dizinYuvalari.clear()
        g.dizinYuvalari.putAll(yuvalar)
        for (y in g.sonSira.keys.toList()) {
            val surum = yuvalar[y]
            if (surum == null) {
                if (g.sonSira[y]!! < sira) {
                    g.gorunumler.remove(y)
                    g.sonSira[y] = sira
                }
            } else {
                val saklanan = g.gorunumler[y]
                // Güncel sürüm ulaşmamış: eskisi gösterilmez (son_sira değişmez; geç gelen güncel sürüm saklanır).
                if (saklanan != null && saklanan < surum) g.gorunumler.remove(y)
            }
        }
        return AdimSonucu.UYGULANDI
    }

    private fun yeniBagli(taban: Long, semalarSira: Long, semalar: List<String>) =
        GonderenDurumu(GonderenDurumu.Durum.BAGLI, null, taban, semalarSira = semalarSira, semalar = semalar)

    /** Katılan rolü (iPad): QR onaylanınca tanıtanı `bekliyor` yazar. */
    fun bekliyorYaz(tanitan: String, tid: String) {
        require(Kodlama.hex16Mi(tid))
        gonderenler[tanitan] = GonderenDurumu(GonderenDurumu.Durum.BEKLIYOR, tid, 0)
    }

    override fun toString() = "AliciDurumu(${gonderenler.size} gönderen)"
}
