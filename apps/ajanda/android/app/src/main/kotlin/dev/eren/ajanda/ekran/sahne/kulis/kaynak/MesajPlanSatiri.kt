package dev.eren.ajanda.ekran.sahne.kulis.kaynak

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.eren.ajanda.ekran.sahne.kagit.IkincilDugme
import dev.eren.ajanda.ekran.sahne.kagit.KagitKart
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

/**
 * Satırın gördüğü. [izin]: bildirim erişimi var; [bekleyen]: Ezber'de bekleyen fiş; okunamadıysa `null`;
 * [dislanan]: mesajları okunmayan uygulama sayısı; [servisGuncelDegil]: otomatik ekleme açık ama bağlı PC servisi
 * `bildirim` yolunu bilmiyor, planlar fiş olarak sunuluyor (EZBER.md §4.7); [kendiliginden]: bulunan kesin plan
 * kendiliğinden eklenir (otomatik kip açık ve servis güncel; kullanıcı kapattıysa ya da kip kendini durdurduysa
 * `false`, planlar öneri olur). Satırın ve açma bilgisinin cümlesi buna göre söyler.
 */
@Immutable
data class MesajPlanDurumu(
    val izin: Boolean,
    val acik: Boolean,
    val bekleyen: Int?,
    val dislanan: Int = 0,
    val servisGuncelDegil: Boolean = false,
    val kendiliginden: Boolean = true,
)

/** Dışlama listesinin bir satırı. [ad]: uygulamanın görünen adı; bilinmiyorsa `null` (paket adı gösterilir). */
@Immutable
data class PlanUygulamasi(val paket: String, val ad: String?, val dislandi: Boolean)

/** Kaynak kapısının plan yarısı. Yöntemler arka iş parçacığında koşar. */
interface MesajPlanKapisi {
    suspend fun planDurumu(): MesajPlanDurumu?
    suspend fun planAc(acik: Boolean)

    /** Mesaj bildirimi görülen ve dışlanmış uygulamalar, ada göre. */
    suspend fun planUygulamalari(): List<PlanUygulamasi> = emptyList()

    /** [disla]: [paket]'in mesajları okunmaz (bekleyen önerileri kalkar); yanlışsa yeniden okunur. */
    suspend fun planDisla(paket: String, disla: Boolean) {}

    /**
     * Otomatik eklemenin kipi başka bir yerde değişti (Ezber'in anahtarı, üçüncü geri almada kendini durdurma): [dinle]
     * ana iş parçacığında çağrılır, satır yeniden okunur. Döner: dinlemeyi bırakan işlev.
     */
    fun planDinle(dinle: () -> Unit): () -> Unit = {}
}

object MesajPlanMetni {
    const val AD = "Mesajlardaki planlar"
    /** Otomatik ekleme açıkken (EZBER.md §4.4, kullanıcı kararı 2026-12-04). */
    const val ACIKLAMA =
        "Mesajların telefonda okunur, plan aranır, metin saklanmaz; plan bulursam ajandana konuşmanın adıyla eklerim, emin olmadığımı Ezber'de öneri olarak gösteririm."

    /** Otomatik ekleme kapalıyken ya da kendini durdurmuşken: her plan öneridir. */
    const val ACIKLAMA_ONERI =
        "Mesajların telefonda okunur, plan aranır, metin saklanmaz; plan bulursam konuşmanın adıyla Ezber'de öneri olarak gösteririm, sen eklersen ajandana girer."
    const val IZIN_GEREKLI = "Önce bildirim erişimi gerekiyor; izni “Bildirimler” satırından verirsin."
    const val KAPALI = "Kapalı; mesajların okunmuyor."
    const val KAPANINCA = "Kapatınca bekleyen öneriler ve eklenen planların listesi silinir; ajandadaki kayıtlar kalır."

    /** EZBER.md §4.7: eski servis `bildirim` yolunu bilmiyor; kendiliğinden ekleme fiş kipine düştü. */
    const val SERVIS_ESKI = dev.eren.ajanda.gozlem.OtomatikMetni.SERVIS_ESKI + "."
    const val BILGI =
        "Mesajlaşma bildirimlerini telefonda okuyup plan arayacağım. Metin saklanmaz ve telefondan çıkmaz; bulduğum planı ajandana konuşmanın adıyla eklerim ve haber veririm, tek dokunuşla geri alırsın. Emin olmadığımı önce sana sorarım."

    /** Açma bilgisi, otomatik ekleme kapalıyken (kullanıcının seçimi anahtar kapanınca da kalır). */
    const val BILGI_ONERI =
        "Mesajlaşma bildirimlerini telefonda okuyup plan arayacağım. Metin saklanmaz ve telefondan çıkmaz; bulduğum planı konuşmanın adıyla öneri olarak gösteririm, sen eklersen ajandana girer."

    fun aciklama(kendiliginden: Boolean) = if (kendiliginden) ACIKLAMA else ACIKLAMA_ONERI

    fun bilgi(kendiliginden: Boolean) = if (kendiliginden) BILGI else BILGI_ONERI

    /**
     * Açma bilgisi kendiliğinden eklemeyi söylesin mi. [plan] `null`: durum okunmadı ya da okunamadı; kip bilinmez,
     * bilgi "eklerim" sözü vermez (öneri der).
     */
    fun bilgiKendiliginden(plan: MesajPlanDurumu?): Boolean = plan?.kendiliginden == true
    const val AC = "Aç"
    const val SIMDI_DEGIL = "Şimdi değil"

    // ---- dışlanan uygulamalar (EZBER.md §4.1, §8.7) -----------------------------------------------------------------
    const val UYGULAMALAR_BASLIK = "Hangi uygulamaların mesajları okunsun?"
    const val UYGULAMALAR_METNI = "Kapattığın uygulamanın mesajları okunmaz; o uygulamadan bekleyen öneriler kalkar."
    const val UYGULAMA_YOK = "Henüz mesaj bildirimi gelen bir uygulama görülmedi. Liste, sayılan bildirimlerden ve önerilerden dolar."
    const val UYGULAMALAR_OKUNAMADI = "Uygulama listesi okunamadı."
    const val TAMAM = "Tamam"
    const val OKUNUR = "okunur"
    const val OKUNMAZ = "okunmaz"

    /** Satırın altındaki bağlantı: dışlanan yoksa "Uygulamalar", varsa sayısı. */
    fun uygulamaBaglantisi(dislanan: Int): String = if (dislanan <= 0) "Uygulamalar" else "Uygulamalar · $dislanan okunmuyor"

    fun acik(bekleyen: Int?): String = when {
        bekleyen == null -> "Açık."
        bekleyen == 0 -> "Açık; bekleyen öneri yok."
        else -> "Açık; Ezber'de $bekleyen öneri bekliyor."
    }

    fun satir(d: MesajPlanDurumu): KaynakSatiri = KaynakSatiri(
        kaynak = Kaynak.BILDIRIM,
        ad = AD,
        aciklama = aciklama(d.kendiliginden),
        denetim = if (d.izin) Denetim.ANAHTAR else Denetim.YOK,
        acik = d.izin && d.acik,
        durum = when {
            !d.izin -> IZIN_GEREKLI
            d.acik && d.servisGuncelDegil -> acik(d.bekleyen) + " " + SERVIS_ESKI + " " + KAPANINCA
            d.acik -> acik(d.bekleyen) + " " + KAPANINCA
            else -> KAPALI
        },
        geriAlinabilir = false,
        murekkepli = d.izin && d.acik,
    )
}

const val MESAJ_PLAN_SATIRI = "mesaj_plan_satiri"
const val MESAJ_PLAN_BILGISI = "mesaj_plan_bilgisi"
const val MESAJ_PLAN_UYGULAMALARI = "mesaj_plan_uygulamalari"
const val MESAJ_PLAN_UYGULAMA_BAGLANTISI = "mesaj_plan_uygulama_baglantisi"
fun planUygulamaEtiketi(paket: String) = "mesaj_plan_uygulama_$paket"

/**
 * Dışlanan uygulamalar (EZBER.md §8.7 "açılınca dışlanan uygulamalar listesi"): her uygulama bir anahtarlı satır
 * (açık: okunur). [uygulamalar] `null`: okunamadı. Değişiklik hemen kapıya gider; "Tamam" kapatır.
 */
@Composable
fun MesajPlanUygulamalari(
    uygulamalar: List<PlanUygulamasi>?,
    mesgul: Boolean,
    onDisla: (PlanUygulamasi, Boolean) -> Unit,
    onKapat: () -> Unit,
) {
    val r = Sahne.defter
    val y = Sahne.kulisYazi
    Dialog(onDismissRequest = onKapat, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
            KagitKart(
                Modifier
                    .widthIn(max = 400.dp)
                    .fillMaxWidth()
                    .semantics { paneTitle = MesajPlanMetni.UYGULAMALAR_BASLIK }
                    .testTag(MESAJ_PLAN_UYGULAMALARI),
            ) {
                Column(Modifier.padding(20.dp)) {
                    Metin(MesajPlanMetni.UYGULAMALAR_BASLIK, Modifier.semantics { heading() }, stil = y.kulisBolum, renk = r.murekkep)
                    Spacer(Modifier.height(8.dp))
                    Metin(MesajPlanMetni.UYGULAMALAR_METNI, stil = y.govde, renk = r.kursun)
                    Spacer(Modifier.height(8.dp))
                    Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                        when {
                            uygulamalar == null -> Metin(MesajPlanMetni.UYGULAMALAR_OKUNAMADI, stil = y.kucuk, renk = r.kursun)
                            uygulamalar.isEmpty() -> Metin(MesajPlanMetni.UYGULAMA_YOK, stil = y.kucuk, renk = r.kursun)
                            else -> uygulamalar.forEach { a ->
                                val okunur = !a.dislandi
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .toggleable(value = okunur, enabled = !mesgul, role = Role.Switch) { onDisla(a, !it) }
                                        .semantics { stateDescription = if (okunur) MesajPlanMetni.OKUNUR else MesajPlanMetni.OKUNMAZ }
                                        .testTag(planUygulamaEtiketi(a.paket))
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Metin(a.ad ?: a.paket, Modifier.weight(1f), stil = y.govde, renk = if (okunur) r.murekkep else r.kursun)
                                    Spacer(Modifier.width(12.dp))
                                    KulisAnahtari(okunur)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        IkincilDugme(MesajPlanMetni.TAMAM, onClick = onKapat, renk = r.murekkep)
                    }
                }
            }
        }
    }
}

/** Açık bilgilendirme (EZBER.md §8.7): Kalam tek not, "Aç" ve "Şimdi değil". */
@Composable
fun MesajPlanBilgisi(onAc: () -> Unit, onVazgec: () -> Unit, kendiliginden: Boolean = true) {
    val r = Sahne.defter
    Dialog(onDismissRequest = onVazgec, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp).testTag(MESAJ_PLAN_BILGISI), contentAlignment = Alignment.Center) {
            NotKagidi(egim = -1f) {
                Column {
                    Metin(MesajPlanMetni.bilgi(kendiliginden), stil = Sahne.kulisYazi.elNotu, renk = r.murekkep)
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
