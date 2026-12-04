package dev.eren.ajanda.ekran.sahne.kulis.kaynak

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Açma bilgisi (EZBER.md §8.7) söylediğini tutmalı: plan durumu okunmadıysa ya da okunamadıysa kip bilinmez, bilgi
 * "eklerim" sözü vermez (öneri der). Bilinen durumda kipi söyler.
 */
class MesajPlanMetniTest {
    @Test
    fun durumBilinmezkenBilgiEklerimDemez() {
        assertEquals(MesajPlanMetni.BILGI_ONERI, MesajPlanMetni.bilgi(MesajPlanMetni.bilgiKendiliginden(null)))
        val acik = MesajPlanDurumu(izin = true, acik = false, bekleyen = null, kendiliginden = true)
        assertEquals(MesajPlanMetni.BILGI, MesajPlanMetni.bilgi(MesajPlanMetni.bilgiKendiliginden(acik)))
        assertEquals(MesajPlanMetni.BILGI_ONERI, MesajPlanMetni.bilgi(MesajPlanMetni.bilgiKendiliginden(acik.copy(kendiliginden = false))))
    }
}
