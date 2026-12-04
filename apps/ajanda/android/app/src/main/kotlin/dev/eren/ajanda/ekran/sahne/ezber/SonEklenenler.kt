package dev.eren.ajanda.ekran.sahne.ezber

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.bilesen.TostDurumu
import dev.eren.ajanda.ekran.sahne.kagit.MetinBaglantisi
import dev.eren.ajanda.ekran.sahne.kagit.NotKagidi
import dev.eren.ajanda.ekran.sahne.kagit.defterSatiri
import dev.eren.ajanda.ekran.sahne.kulis.KulisBolumBasligi
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.KulisAnahtari
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.defter
import dev.eren.ajanda.ekran.sahne.veri.KokenNotu
import dev.eren.ajanda.gozlem.EklenenPlan
import dev.eren.ajanda.gozlem.GeriAlmaDurumu
import dev.eren.ajanda.gozlem.GeriAlmaSonucu
import dev.eren.ajanda.gozlem.Gozlem
import dev.eren.ajanda.gozlem.MesajPlanDefteri
import dev.eren.ajanda.gozlem.OtomatikDurumu
import dev.eren.ajanda.gozlem.OtomatikEkleme
import dev.eren.ajanda.gozlem.OtomatikHal
import dev.eren.ajanda.gozlem.OtomatikMetni
import dev.eren.ajanda.gozlem.TurkceMetin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import kotlin.coroutines.CoroutineContext

/*
 * Kendiliğinden eklemenin ekranı (EZBER.md §4.4, §4.6, §8.2.3, §8.2.7, §8.4; Z7): Ezber sayfasında "Son eklenenler"
 * (son 14 günün kendiliğinden eklenen planları, satır başına "Geri al", altında ölçüm satırı, kapı açılınca bir kezlik
 * duyuru) ve "Ezberin ayarları"nda "Otomatik ekleme" anahtarı (dört kip ve cümleleri). Geri alma kullanıcı kaydı
 * değiştirdiyse önce sorar. Motor `gozlem/KendiligindenEkleme.kt`; burada yalnız ekran.
 */

/** "Son eklenenler"in bir satırı: plan ve uygulamanın görünen adı (bilinmiyorsa `null`). */
@Immutable
data class SonEklenen(val plan: EklenenPlan, val uygulama: String?)

/** Otomatik eklemenin ekrana açılan kapısı. Yöntemler eşzamanlıdır (dosya ve çekirdek): okuma bağlamında çağrılır. */
interface OtomatikKapisi {
    /** Kip, ölçüm ve tek seferlik duyuru; "Mesajlardaki planlar" kapalıysa `null` (bölüm de anahtar da yok). */
    fun durum(): OtomatikDurumu?

    /** Son [OtomatikEklemeMetni.SON_GUN] günün kendiliğinden eklenenleri, en yeni önce. */
    fun eklenenler(): List<SonEklenen>
    fun geriAl(kayitId: String, zorla: Boolean): GeriAlmaSonucu
    fun sec(acik: Boolean)
    fun duyuruyuGor()
}

/** Uygulamanın kapısı: [OtomatikEkleme] ve uygulama adları. */
class AndroidOtomatikKapisi(context: Context) : OtomatikKapisi {
    private val u = context.applicationContext

    override fun durum(): OtomatikDurumu? =
        if (MesajPlanDefteri(Gozlem.motor(u).depo).acikMi()) OtomatikEkleme.durum(u) else null

    override fun eklenenler(): List<SonEklenen> {
        val pm = u.packageManager
        val adlar = HashMap<String, String?>()
        return OtomatikEklemeMetni.son(OtomatikEkleme.eklenenler(u), System.currentTimeMillis()).map { p ->
            val ad = if (p.paket in adlar) {
                adlar[p.paket]
            } else {
                runCatching { pm.getApplicationLabel(pm.getApplicationInfo(p.paket, 0)).let { StringBuilder(it).toString() } }.getOrNull()
                    .also { adlar[p.paket] = it }
            }
            SonEklenen(p, ad)
        }
    }

    override fun geriAl(kayitId: String, zorla: Boolean) = OtomatikEkleme.geriAl(u, kayitId, zorla)
    override fun sec(acik: Boolean) = OtomatikEkleme.sec(u, acik)
    override fun duyuruyuGor() = OtomatikEkleme.duyuruyuGor(u)
}

object OtomatikEklemeMetni {
    const val BOLUM = "Son eklenenler"
    const val ANAHTAR = "Otomatik ekleme"
    const val GERI_AL = "Geri al"
    const val GERI_ALINDI = "geri alındı"
    const val TAMAM = "Tamam"
    const val ACIK = "açık"
    const val KAPALI = "kapalı"

    /** "Son eklenenler" bu kadar günü gösterir (EZBER.md §8.2.3). */
    const val SON_GUN = 14

    const val OLCULUYOR_CUMLESI = "Kesin planları şimdilik önce sana soruyorum; önerdiklerimi neredeyse hep olduğu gibi " +
        "onaylarsan kendim eklemeye başlarım. Açarsan beklemeden eklerim."
    const val ACIK_CUMLESI = "Kesin planları kendim ekliyorum; her seferinde haber veririm, tek dokunuşla geri alırsın."
    const val YENIDEN_AC = "Açarsan yeniden eklerim."
    const val KAPATILDI_CUMLESI = "Kapattın; kesin planları da önce sana soruyorum."

    private val GUNLER = listOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz")

    fun son(l: List<EklenenPlan>, simdiMs: Long): List<EklenenPlan> =
        l.filter { simdiMs - it.eklenmeMs < SON_GUN * 86_400_000L }

    /** Anahtarın altındaki cümle: kip (dört hâl) ve açıkken eski servis (EZBER.md §4.4, §4.7). */
    fun durumCumlesi(d: OtomatikDurumu): String = when (d.hal) {
        OtomatikHal.OLCULUYOR -> OLCULUYOR_CUMLESI
        OtomatikHal.ACIK -> if (d.servisGuncelDegil) OtomatikMetni.SERVIS_ESKI + "." else ACIK_CUMLESI
        OtomatikHal.DURDU -> OtomatikMetni.DURDU + " " + YENIDEN_AC
        OtomatikHal.KAPATILDI -> KAPATILDI_CUMLESI
    }

    /**
     * Bölümün altındaki ölçüm satırı (EZBER.md §8.4): ölçülürken "Otomatik ekleme ölçülüyor: 20 plandan 12'si." (karar
     * yoksa yok), açıkken "Otomatik ekleme açık · son 30 günde {n} plan, {k}'si geri alındı". Durmuş ya da kapalı kipte
     * satır yok (anahtarın cümlesi söyler).
     */
    fun olcumSatiri(d: OtomatikDurumu): String? = when (d.hal) {
        OtomatikHal.OLCULUYOR -> PlanFisMetni.olcum(d.olcum)
        OtomatikHal.ACIK -> OtomatikMetni.acikSatiri(d.son30GunEklenen, d.son30GunGeriAlinan)
        OtomatikHal.DURDU, OtomatikHal.KAPATILDI -> null
    }

    /** Duyuru anahtarın cümlesinde zaten söyleniyorsa (kendini durdurma) ayrıca not olmaz. */
    fun gorunurDuyuru(duyuru: String?, d: OtomatikDurumu?): String? =
        duyuru?.takeIf { d == null || !durumCumlesi(d).contains(it) }

    /** "Cmt 20:00". */
    fun zaman(p: EklenenPlan): String = "${GUNLER[p.an.dayOfWeek.value - 1]} ${TurkceMetin.saat(p.an.toLocalTime())}"

    /** Köken: "{uygulama} · {konuşma} · {iletinin saati}". */
    fun koken(s: SonEklenen): String {
        val saat = TurkceMetin.saat(Instant.ofEpochMilli(s.plan.iletiAniMs).atZone(s.plan.dilim).toLocalTime())
        return listOfNotNull(s.uygulama, s.plan.konusmaAdi, saat).joinToString(" · ")
    }

    /** TalkBack: "{başlık}, {zaman}, bildirimden: {köken}" ve geri alındıysa ", geri alındı". */
    fun erisim(s: SonEklenen): String =
        "${s.plan.baslik}, ${zaman(s.plan)}, ${KokenNotu.NOT}: ${koken(s)}" + if (s.plan.geriAlindi) ", $GERI_ALINDI" else ""
}

/**
 * Bölümün ve anahtarın durumu ve eylemleri. Eylemler sırayla, [baglam]'da; sonuç ana iş parçacığında. Tek seferlik
 * duyuru okununca yerinde tutulur ve motora "gösterildi" denir: sayfa kapanıp açılınca bir daha çıkmaz.
 */
@Stable
class OtomatikDenetleyici(
    private val kapi: OtomatikKapisi,
    private val baglam: CoroutineContext,
    private val kapsam: CoroutineScope,
    private val tost: TostDurumu,
) {
    var durum by mutableStateOf<OtomatikDurumu?>(null)
        private set
    var eklenenler by mutableStateOf<List<SonEklenen>>(emptyList())
        private set
    var duyuru by mutableStateOf<String?>(null)
        private set

    /** "Bu planı değiştirmiştin" sorusu açık: hangi satır için. */
    var soru by mutableStateOf<SonEklenen?>(null)
        private set

    /** Bir geri alma ya da anahtar değişikliği sürüyor (bağlantılar ve anahtar kilitli). */
    var mesgul by mutableStateOf(false)
        private set
    private val sira = Mutex()

    /** İlk okuma (sayfa açılınca); bitince döner (çağıran ardından fişleri okur: eski servis retleri fişe dönmüş olabilir). */
    suspend fun yukle() = sira.withLock { oku() }

    /** Arkadan yeniden okur (fiş "Ekle"si ölçümü ilerletti). */
    fun tazele() {
        kapsam.launch { sira.withLock { oku() } }
    }

    fun sec(acik: Boolean) {
        if (mesgul) return
        kapsam.launch {
            sira.withLock {
                mesgul = true
                runCatching { withContext(baglam) { kapi.sec(acik) } }
                // Kullanıcı seçti: bekleyen duyuru motorda da düştü.
                duyuru = null
                oku()
                mesgul = false
            }
        }
    }

    /** "Geri al". [zorla]: soru onaylandı (kullanıcı kaydı değiştirmişti). */
    fun geriAl(s: SonEklenen, zorla: Boolean = false) {
        if (mesgul || s.plan.geriAlindi) return
        kapsam.launch {
            sira.withLock {
                mesgul = true
                val r = runCatching { withContext(baglam) { kapi.geriAl(s.plan.kayitId, zorla) } }
                oku()
                mesgul = false
                val sonuc = r.getOrNull()
                when (sonuc?.durum) {
                    null -> tost.goster(KokenNotu.GERI_ALINAMADI, hata = true)
                    GeriAlmaDurumu.GERI_ALINDI ->
                        tost.goster(if (sonuc.kendiniDurdurdu) OtomatikMetni.DURDU else KokenNotu.geriAlindi(sonuc.baslik ?: s.plan.baslik))
                    GeriAlmaDurumu.DEGISTIRILMIS -> soru = s
                    GeriAlmaDurumu.ZATEN_YOK, GeriAlmaDurumu.BIZIM_DEGIL -> tost.goster(KokenNotu.ZATEN_YOK)
                }
            }
        }
    }

    /** Sorunun yanıtı: "Kaldır" zorla geri alır, "Vazgeç" hiçbir şey yapmaz. */
    fun soruyuYanitla(kaldir: Boolean) {
        val s = soru ?: return
        soru = null
        if (kaldir) geriAl(s, zorla = true)
    }

    fun duyuruyuKapat() {
        duyuru = null
    }

    private suspend fun oku() {
        val o = runCatching { withContext(baglam) { kapi.durum() to kapi.eklenenler() } }.getOrNull() ?: return
        durum = o.first
        eklenenler = if (o.first == null) emptyList() else o.second
        val yeni = o.first?.duyuru ?: return
        duyuru = yeni
        runCatching { withContext(baglam) { kapi.duyuruyuGor() } }
    }
}

const val SON_EKLENEN_ETIKETI = "son_eklenen"
const val OTOMATIK_OLCUM_ETIKETI = "otomatik_olcum"
const val OTOMATIK_ANAHTARI = "otomatik_anahtari"
const val OTOMATIK_DUYURU = "otomatik_duyuru"
fun sonEklenenEtiketi(kayitId: String) = "son_eklenen:$kayitId"
fun geriAlEtiketi(kayitId: String) = "son_eklenen_geri_al:$kayitId"

/** Bölümün çizecek bir şeyi var mı (satır, ölçüm satırı ya da duyuru); yoksa sayfa yuvayı vermez. */
fun sonEklenenlerGorunur(eklenenler: List<SonEklenen>, durum: OtomatikDurumu?, duyuru: String?): Boolean =
    durum != null && (eklenenler.isNotEmpty() || OtomatikEklemeMetni.olcumSatiri(durum) != null ||
        OtomatikEklemeMetni.gorunurDuyuru(duyuru, durum) != null)

@Composable
fun SonEklenenlerBolumu(d: OtomatikDenetleyici) {
    SonEklenenlerCizimi(d.eklenenler, d.durum, d.duyuru, d.mesgul, { d.geriAl(it) }, d::duyuruyuKapat)
}

/**
 * "Son eklenenler" (EZBER.md §8.4): duyuru notu (varsa), başlık ve çizgili sayfa satırları (solda mavi kalem gün ve
 * saat, ortada başlık ve köken, sağda "Geri al"; geri alınmış satır kurşun, üstü kalemle çizili, sağda Kalam "geri
 * alındı"), altta ölçüm satırı. Çizecek bir şey yoksa hiçbir şey.
 */
@Composable
fun SonEklenenlerCizimi(
    eklenenler: List<SonEklenen>,
    durum: OtomatikDurumu?,
    duyuru: String?,
    mesgul: Boolean,
    onGeriAl: (SonEklenen) -> Unit,
    onDuyuruKapat: () -> Unit,
) {
    if (durum == null) return
    val olcum = OtomatikEklemeMetni.olcumSatiri(durum)
    val not = OtomatikEklemeMetni.gorunurDuyuru(duyuru, durum)
    if (eklenenler.isEmpty() && olcum == null && not == null) return
    val r = Sahne.defter
    val y = Sahne.kulisYazi
    Column(Modifier.fillMaxWidth()) {
        if (not != null) {
            NotKagidi(Modifier.testTag(OTOMATIK_DUYURU), egim = -1f) {
                Metin(not, stil = y.elNotu, renk = r.murekkep)
                Spacer(Modifier.height(8.dp))
                MetinBaglantisi(OtomatikEklemeMetni.TAMAM, onClick = onDuyuruKapat)
            }
            Spacer(Modifier.height(20.dp))
        }
        if (eklenenler.isNotEmpty()) {
            KulisBolumBasligi(OtomatikEklemeMetni.BOLUM)
            eklenenler.forEach { s -> SonEklenenSatiri(s, mesgul, onGeriAl) }
        }
        if (olcum != null) {
            Spacer(Modifier.height(10.dp))
            Metin(olcum, Modifier.testTag(OTOMATIK_OLCUM_ETIKETI), stil = y.kucuk, renk = r.kursun)
        }
    }
}

/**
 * Satır: dar ekranda ve olağan yazıda üç sütun; yazı ölçeği ≥ 1.5'te sütunlar alt alta iner (gün ve saat, başlık, köken,
 * sonra "Geri al" ya da "geri alındı"): başlık kesilmesin.
 */
@Composable
private fun SonEklenenSatiri(s: SonEklenen, mesgul: Boolean, onGeriAl: (SonEklenen) -> Unit) {
    val r = Sahne.defter
    val y = Sahne.kulisYazi
    val geri = s.plan.geriAlindi
    val buyuk = LocalDensity.current.fontScale >= 1.5f
    val zaman = @Composable { m: Modifier ->
        Metin(OtomatikEklemeMetni.zaman(s.plan), m, stil = y.govde, renk = if (geri) r.kursun else r.maviKalem, satirSiniri = 1)
    }
    val yazi = @Composable { m: Modifier ->
        Column(m) {
            Metin(
                s.plan.baslik,
                if (geri) Modifier.elUstuCizgisi(r.murekkep.copy(alpha = 0.7f)) else Modifier,
                stil = y.govde,
                renk = if (geri) r.kursun else r.murekkep,
                // Üstü çizili satır tek satır: çizgi metnin ortasından geçsin.
                satirSiniri = if (geri) 1 else 3,
            )
            Spacer(Modifier.height(2.dp))
            Metin(OtomatikEklemeMetni.koken(s), stil = y.kucuk, renk = r.kursun, satirSiniri = 3)
        }
    }
    val sag = @Composable { m: Modifier ->
        if (geri) {
            Metin(
                OtomatikEklemeMetni.GERI_ALINDI,
                m.padding(top = 2.dp).graphicsLayer { rotationZ = -3f }.clearAndSetSemantics {},
                stil = y.elNotuKucuk,
                renk = r.kursun,
                satirSiniri = 1,
            )
        } else {
            MetinBaglantisi(
                OtomatikEklemeMetni.GERI_AL,
                onClick = { onGeriAl(s) },
                etkin = !mesgul,
                modifier = m
                    .semantics { contentDescription = "${OtomatikEklemeMetni.GERI_AL}: ${s.plan.baslik}" }
                    .testTag(geriAlEtiketi(s.plan.kayitId)),
            )
        }
    }
    val kok = Modifier
        .fillMaxWidth()
        .defterSatiri(0.dp)
        .heightIn(min = Sahne.olcu.dokunma)
        .padding(vertical = 10.dp)
        .testTag(sonEklenenEtiketi(s.plan.kayitId))
    val okunus = Modifier.semantics(mergeDescendants = true) { contentDescription = OtomatikEklemeMetni.erisim(s) }
    if (buyuk) {
        Column(kok) {
            Column(okunus.fillMaxWidth()) {
                zaman(Modifier)
                yazi(Modifier.fillMaxWidth())
            }
            sag(Modifier.padding(top = 4.dp))
        }
    } else {
        Row(kok, verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(okunus.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                zaman(Modifier.widthIn(min = 76.dp))
                yazi(Modifier.weight(1f))
            }
            sag(Modifier)
        }
    }
}

/** Kalemle üstü çizgi: metnin ortasından, hafif eğik, yuvarlak uçlu (DEFTER.md "üstü çizgi"; `murekkep`). */
private fun Modifier.elUstuCizgisi(renk: Color): Modifier = drawWithContent {
    drawContent()
    val k = 1.5.dp.toPx()
    val orta = size.height * 0.54f
    drawLine(renk, Offset(-2.dp.toPx(), orta + 0.8.dp.toPx()), Offset(size.width + 2.dp.toPx(), orta - 0.8.dp.toPx()), strokeWidth = k, cap = StrokeCap.Round)
}

@Composable
fun OtomatikAnahtarSatiri(d: OtomatikDenetleyici) {
    OtomatikAnahtarCizimi(d.durum, d.mesgul, d::sec)
}

/**
 * "Ezberin ayarları"nda "Otomatik ekleme" (EZBER.md §8.2.7): anahtarlı satır ve altında kipin cümlesi. Anahtar yalnız
 * kip açıkken açıktır; ölçülürken açmak kapıyı atlar, durmuşken açmak yeniden açar, açıkken kapatmak kapatır. Durum
 * yoksa ("Mesajlardaki planlar" kapalı) hiçbir şey.
 */
@Composable
fun OtomatikAnahtarCizimi(durum: OtomatikDurumu?, mesgul: Boolean, onSec: (Boolean) -> Unit) {
    if (durum == null) return
    val r = Sahne.defter
    val y = Sahne.kulisYazi
    val acik = durum.hal == OtomatikHal.ACIK
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = Sahne.olcu.dokunma)
                .toggleable(value = acik, enabled = !mesgul, role = Role.Switch) { onSec(it) }
                .semantics { stateDescription = if (acik) OtomatikEklemeMetni.ACIK else OtomatikEklemeMetni.KAPALI }
                .testTag(OTOMATIK_ANAHTARI)
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Metin(OtomatikEklemeMetni.ANAHTAR, Modifier.weight(1f), stil = y.govde, renk = r.murekkep)
            Spacer(Modifier.width(12.dp))
            KulisAnahtari(acik)
        }
        Metin(OtomatikEklemeMetni.durumCumlesi(durum), stil = y.kucuk, renk = r.kursun)
    }
}

/** "Bu planı değiştirmiştin. Yine de kaldırayım mı?" (EZBER.md §4.6 adım 4): "Vazgeç" / "Kaldır". */
@Composable
internal fun OtomatikSoruPenceresi(d: OtomatikDenetleyici) {
    val s = d.soru ?: return
    OnayPenceresi(
        baslik = KokenNotu.SORU_BASLIK,
        dugme = KokenNotu.KALDIR,
        mesgul = d.mesgul,
        onOnay = { d.soruyuYanitla(true) },
        onVazgec = { d.soruyuYanitla(false) },
    ) {
        Metin(OtomatikMetni.DEGISTIRMISTIN, stil = Sahne.kulisYazi.govde, renk = Sahne.defter.murekkep)
        Spacer(Modifier.height(8.dp))
        Metin(s.plan.baslik + " · " + OtomatikEklemeMetni.zaman(s.plan), stil = Sahne.kulisYazi.kucuk, renk = Sahne.defter.kursun)
    }
}
