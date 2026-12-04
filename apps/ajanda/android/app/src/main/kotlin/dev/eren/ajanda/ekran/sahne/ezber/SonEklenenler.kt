package dev.eren.ajanda.ekran.sahne.ezber

import android.content.Context
import androidx.compose.foundation.text.BasicText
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
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.bilesen.TostDurumu
import dev.eren.ajanda.ekran.sahne.kagit.MetinBaglantisi
import dev.eren.ajanda.ekran.sahne.kagit.defterSatiri
import dev.eren.ajanda.ekran.sahne.kulis.KulisBolumBasligi
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.KulisAnahtari
import dev.eren.ajanda.ekran.sahne.tema.LocalSahneMetinStili
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.rakamlariAyir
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
 * (son 14 günün kendiliğinden eklenen planları, satır başına "Geri al", altında açık kipin özet satırı) ve "Ezberin
 * ayarları"nda "Otomatik ekleme" anahtarı (üç kip ve cümleleri; kullanıcı kararı 2026-12-04'ten beri kip baştan açık,
 * ölçüm kapısı yok). Geri alma kullanıcı kaydı değiştirdiyse önce sorar. Motor `gozlem/KendiligindenEkleme.kt`; burada
 * yalnız ekran.
 */

/** "Son eklenenler"in bir satırı: plan ve uygulamanın görünen adı (bilinmiyorsa `null`). */
@Immutable
data class SonEklenen(val plan: EklenenPlan, val uygulama: String?)

/** Otomatik eklemenin ekrana açılan kapısı. Yöntemler eşzamanlıdır (dosya ve çekirdek): okuma bağlamında çağrılır. */
interface OtomatikKapisi {
    /** Kip ve özet; "Mesajlardaki planlar" kapalıysa `null` (bölüm de anahtar da yok). */
    fun durum(): OtomatikDurumu?

    /** Son [OtomatikEklemeMetni.SON_GUN] günün kendiliğinden eklenenleri, en yeni önce. */
    fun eklenenler(): List<SonEklenen>
    fun geriAl(kayitId: String, zorla: Boolean): GeriAlmaSonucu
    fun sec(acik: Boolean)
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
}

object OtomatikEklemeMetni {
    const val BOLUM = "Son eklenenler"
    const val ANAHTAR = "Otomatik ekleme"
    const val GERI_AL = "Geri al"
    const val GERI_ALINDI = "geri alındı"
    const val ACIK = "açık"
    const val KAPALI = "kapalı"

    /** "Son eklenenler" bu kadar günü gösterir (EZBER.md §8.2.3). */
    const val SON_GUN = 14

    const val ACIK_CUMLESI = "Kesin planları kendim ekliyorum; her seferinde haber veririm, tek dokunuşla geri alırsın."
    const val YENIDEN_AC = "Açarsan yeniden eklerim."
    const val KAPATILDI_CUMLESI = "Kapattın; kesin planları da önce sana soruyorum."

    /** Liste boş ama son 30 günde eklenen var (on dört günden eski): başlığın altında. */
    const val BOS_LISTE = "Son iki haftada kendiliğinden eklediğim plan yok."

    private val GUNLER = listOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz")

    fun son(l: List<EklenenPlan>, simdiMs: Long): List<EklenenPlan> =
        l.filter { simdiMs - it.eklenmeMs < SON_GUN * 86_400_000L }

    /** Anahtarın altındaki cümle: kip (üç hâl) ve açıkken eski servis (EZBER.md §4.4, §4.7). */
    fun durumCumlesi(d: OtomatikDurumu): String = when (d.hal) {
        OtomatikHal.ACIK -> if (d.servisGuncelDegil) OtomatikMetni.SERVIS_ESKI + "." else ACIK_CUMLESI
        OtomatikHal.DURDU -> OtomatikMetni.DURDU + " " + YENIDEN_AC
        OtomatikHal.KAPATILDI -> KAPATILDI_CUMLESI
    }

    /**
     * Bölümün altındaki özet satırı (EZBER.md §8.4): açıkken "Otomatik ekleme açık · son 30 günde {n} plan, {k}'si geri
     * alındı". Durmuş ya da kapalı kipte satır yok (anahtarın cümlesi söyler).
     */
    fun ozetSatiri(d: OtomatikDurumu): String? = when (d.hal) {
        OtomatikHal.ACIK -> OtomatikMetni.acikSatiri(d.son30GunEklenen, d.son30GunGeriAlinan)
        OtomatikHal.DURDU, OtomatikHal.KAPATILDI -> null
    }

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
 * Bölümün ve anahtarın durumu ve eylemleri. Eylemler sırayla, [baglam]'da; sonuç ana iş parçacığında. Kendini durdurma
 * geri almanın tostunda ve anahtarın cümlesinde söylenir; ayrı bir duyuru notu yok (ölçüm kapısının "açıldı" duyurusu
 * 2026-12-04'te kapıyla birlikte kalktı).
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
    /** "Bu planı değiştirmiştin" sorusu açık: hangi satır için. */
    var soru by mutableStateOf<SonEklenen?>(null)
        private set

    /** Bir geri alma ya da anahtar değişikliği sürüyor (bağlantılar ve anahtar kilitli). */
    var mesgul by mutableStateOf(false)
        private set
    private val sira = Mutex()

    /** İlk okuma (sayfa açılınca); bitince döner (çağıran ardından fişleri okur: eski servis retleri fişe dönmüş olabilir). */
    suspend fun yukle() = sira.withLock { oku() }

    /** Arkadan yeniden okur (bir fiş eylemi oldu). */
    fun tazele() {
        kapsam.launch { sira.withLock { oku() } }
    }

    fun sec(acik: Boolean) {
        if (mesgul) return
        kapsam.launch {
            sira.withLock {
                mesgul = true
                runCatching { withContext(baglam) { kapi.sec(acik) } }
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

    private suspend fun oku() {
        val o = runCatching { withContext(baglam) { kapi.durum() to kapi.eklenenler() } }.getOrNull() ?: return
        durum = o.first
        eklenenler = if (o.first == null) emptyList() else o.second
    }
}

const val SON_EKLENEN_ETIKETI = "son_eklenen"
const val OTOMATIK_OZET_ETIKETI = "otomatik_ozet"
const val OTOMATIK_ANAHTARI = "otomatik_anahtari"
fun sonEklenenEtiketi(kayitId: String) = "son_eklenen:$kayitId"
fun geriAlEtiketi(kayitId: String) = "son_eklenen_geri_al:$kayitId"

/** Bölümün çizecek bir şeyi var mı (satır ya da özet satırı); yoksa sayfa yuvayı vermez. */
fun sonEklenenlerGorunur(eklenenler: List<SonEklenen>, durum: OtomatikDurumu?): Boolean =
    durum != null && (eklenenler.isNotEmpty() || OtomatikEklemeMetni.ozetSatiri(durum) != null)

@Composable
fun SonEklenenlerBolumu(d: OtomatikDenetleyici) {
    SonEklenenlerCizimi(d.eklenenler, d.durum, d.mesgul) { d.geriAl(it) }
}

/**
 * "Son eklenenler" (EZBER.md §8.4): başlık ve çizgili sayfa satırları (solda mavi kalem gün ve
 * saat, ortada başlık ve köken, sağda "Geri al"; geri alınmış satır kurşun, üstü kalemle çizili, sağda Kalam "geri
 * alındı"), altta özet satırı. Çizecek bir şey yoksa hiçbir şey.
 */
@Composable
fun SonEklenenlerCizimi(
    eklenenler: List<SonEklenen>,
    durum: OtomatikDurumu?,
    mesgul: Boolean,
    onGeriAl: (SonEklenen) -> Unit,
) {
    if (durum == null) return
    val ozet = OtomatikEklemeMetni.ozetSatiri(durum)
    if (eklenenler.isEmpty() && ozet == null) return
    val r = Sahne.defter
    val y = Sahne.kulisYazi
    Column(Modifier.fillMaxWidth()) {
        // Başlık her zaman: liste boşken de bölüm neyin özeti olduğunu söyler.
        KulisBolumBasligi(OtomatikEklemeMetni.BOLUM)
        if (eklenenler.isNotEmpty()) {
            eklenenler.forEach { s -> SonEklenenSatiri(s, mesgul, onGeriAl) }
        } else if (durum.son30GunEklenen > 0) {
            Metin(OtomatikEklemeMetni.BOS_LISTE, Modifier.padding(top = 4.dp), stil = y.govde, renk = r.kursun)
        }
        if (ozet != null) {
            Spacer(Modifier.height(if (eklenenler.isEmpty() && durum.son30GunEklenen <= 0) 4.dp else 10.dp))
            Metin(ozet, Modifier.testTag(OTOMATIK_OZET_ETIKETI), stil = y.kucuk, renk = r.kursun)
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
            if (geri) {
                // Geri alınan da okunur kalsın (dar ekranda kesilmez): çizgi her satırın ortasından geçer.
                CiziliMetin(s.plan.baslik, stil = y.govde, renk = r.kursun, cizgi = r.murekkep.copy(alpha = 0.7f))
            } else {
                Metin(s.plan.baslik, stil = y.govde, renk = r.murekkep, satirSiniri = 3)
            }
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

/**
 * Kalemle üstü çizili metin: her satırın ortasından, hafif eğik, yuvarlak uçlu (DEFTER.md "üstü çizgi"; `murekkep`).
 * Satır sınırı yok: metin bütünüyle okunur, çizgi satır satır yazının genişliğince geçer.
 */
@Composable
private fun CiziliMetin(metin: String, stil: TextStyle, renk: Color, cizgi: Color) {
    val son = LocalSahneMetinStili.current.merge(stil).copy(color = renk)
    val metinA = remember(metin, son.fontFamily) { rakamlariAyir(metin, son) }
    var yerlesim by remember { mutableStateOf<TextLayoutResult?>(null) }
    BasicText(
        text = metinA,
        modifier = Modifier.drawWithContent {
            drawContent()
            val l = yerlesim ?: return@drawWithContent
            val k = 1.5.dp.toPx()
            for (i in 0 until l.lineCount) {
                val sol = l.getLineLeft(i)
                val sag = l.getLineRight(i)
                if (sag <= sol) continue
                val orta = l.getLineTop(i) + (l.getLineBottom(i) - l.getLineTop(i)) * 0.54f
                drawLine(cizgi, Offset(sol - 2.dp.toPx(), orta + 0.8.dp.toPx()), Offset(sag + 2.dp.toPx(), orta - 0.8.dp.toPx()), strokeWidth = k, cap = StrokeCap.Round)
            }
        },
        style = son,
        softWrap = true,
        onTextLayout = { yerlesim = it },
    )
}

@Composable
fun OtomatikAnahtarSatiri(d: OtomatikDenetleyici) {
    OtomatikAnahtarCizimi(d.durum, d.mesgul, d::sec)
}

/**
 * "Ezberin ayarları"nda "Otomatik ekleme" (EZBER.md §8.2.7): anahtarlı satır ve altında kipin cümlesi. Anahtar yalnız
 * kip açıkken açıktır (baştan açık); durmuşken ya da kapalıyken açmak yeniden açar, açıkken kapatmak kapatır. Durum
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
