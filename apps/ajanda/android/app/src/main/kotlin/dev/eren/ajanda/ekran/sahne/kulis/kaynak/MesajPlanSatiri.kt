package dev.eren.ajanda.ekran.sahne.kulis.kaynak

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.eren.ajanda.ekran.sahne.kagit.IkincilDugme
import dev.eren.ajanda.ekran.sahne.kagit.MetinBaglantisi
import dev.eren.ajanda.ekran.sahne.kagit.NotKagidi
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.defter
import dev.eren.ajanda.gozlem.Kaynak

/*
 * "Mesajlardaki planlar" kaynak satırı (EZBER.md §3.3, §8.7): bildirim satırının hemen altında, kendi anahtarıyla,
 * varsayılan kapalı. Açmadan önce açık bilgilendirme; kapatmak saklanan her şeyi siler. Satır yalnız kapı
 * [MesajPlanKapisi] ise çizilir (uygulamada `AndroidKaynakKapisi`).
 */

/** Satırın gördüğü. [izin]: bildirim erişimi var; [bekleyen]: Ezber'de bekleyen fiş; okunamadıysa `null`. */
@Immutable
data class MesajPlanDurumu(val izin: Boolean, val acik: Boolean, val bekleyen: Int?)

/** Kaynak kapısının plan yarısı. Yöntemler arka iş parçacığında koşar. */
interface MesajPlanKapisi {
    suspend fun planDurumu(): MesajPlanDurumu?
    suspend fun planAc(acik: Boolean)
}

object MesajPlanMetni {
    const val AD = "Mesajlardaki planlar"
    const val ACIKLAMA =
        "Mesajların telefonda okunur, plan aranır, metin saklanmaz; plan bulursam konuşmanın adıyla Ezber'de öneri olarak gösteririm, sen eklersen ajandana girer."
    const val IZIN_GEREKLI = "Önce bildirim erişimi gerekiyor; izni “Bildirimler” satırından verirsin."
    const val KAPALI = "Kapalı; mesajların okunmuyor."
    const val KAPANINCA = "Kapatınca bekleyen öneriler ve ölçüm silinir; eklediğin kayıtlar kalır."
    const val BILGI =
        "Mesajlaşma bildirimlerini telefonda okuyup plan arayacağım. Metin saklanmaz ve telefondan çıkmaz; bulduğum planı konuşmanın adıyla öneri olarak gösteririm, sen eklersen ajandana girer."
    const val AC = "Aç"
    const val SIMDI_DEGIL = "Şimdi değil"

    fun acik(bekleyen: Int?): String = when {
        bekleyen == null -> "Açık."
        bekleyen == 0 -> "Açık; bekleyen öneri yok."
        else -> "Açık; Ezber'de $bekleyen öneri bekliyor."
    }

    fun satir(d: MesajPlanDurumu): KaynakSatiri = KaynakSatiri(
        kaynak = Kaynak.BILDIRIM,
        ad = AD,
        aciklama = ACIKLAMA,
        denetim = if (d.izin) Denetim.ANAHTAR else Denetim.YOK,
        acik = d.izin && d.acik,
        durum = when {
            !d.izin -> IZIN_GEREKLI
            d.acik -> acik(d.bekleyen) + " " + KAPANINCA
            else -> KAPALI
        },
        geriAlinabilir = false,
        murekkepli = d.izin && d.acik,
    )
}

const val MESAJ_PLAN_SATIRI = "mesaj_plan_satiri"
const val MESAJ_PLAN_BILGISI = "mesaj_plan_bilgisi"

/** Açık bilgilendirme (EZBER.md §8.7): Kalam tek not, "Aç" ve "Şimdi değil". */
@Composable
fun MesajPlanBilgisi(onAc: () -> Unit, onVazgec: () -> Unit) {
    val r = Sahne.defter
    Dialog(onDismissRequest = onVazgec, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp).testTag(MESAJ_PLAN_BILGISI), contentAlignment = Alignment.Center) {
            NotKagidi(egim = -1f) {
                Column {
                    Metin(MesajPlanMetni.BILGI, stil = Sahne.kulisYazi.elNotu, renk = r.murekkep)
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        IkincilDugme(MesajPlanMetni.AC, onClick = onAc, renk = r.murekkep)
                        MetinBaglantisi(MesajPlanMetni.SIMDI_DEGIL, onClick = onVazgec)
                    }
                }
            }
        }
    }
}
