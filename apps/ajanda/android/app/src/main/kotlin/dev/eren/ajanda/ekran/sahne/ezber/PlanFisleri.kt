package dev.eren.ajanda.ekran.sahne.ezber

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.CekirdekErisimi
import dev.eren.ajanda.cekirdek.AjandaZamani
import dev.eren.ajanda.cekirdek.KayitGovdesi
import dev.eren.ajanda.cekirdek.KayitTuru
import dev.eren.ajanda.ekran.CekirdekYuzu
import dev.eren.ajanda.ekran.sahne.bilesen.TostDurumu
import dev.eren.ajanda.ekran.sahne.kagit.IkincilDugme
import dev.eren.ajanda.ekran.sahne.kagit.KagitKart
import dev.eren.ajanda.ekran.sahne.kagit.MetinBaglantisi
import dev.eren.ajanda.ekran.sahne.kulis.KulisBolumBasligi
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.defter
import dev.eren.ajanda.ezber.plan.GunBolumu
import dev.eren.ajanda.gozlem.CekirdekAjandaOkuyucu
import dev.eren.ajanda.gozlem.Gozlem
import dev.eren.ajanda.gozlem.MesajPlanDefteri
import dev.eren.ajanda.gozlem.PlanFisi
import dev.eren.ajanda.gozlem.PlanOlcumu
import dev.eren.ajanda.gozlem.TurkceMetin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.coroutines.CoroutineContext

/*
 * Ezber sayfasının plan fişleri (EZBER.md §8.3; Z5 "Bildirimden fiş"). Fiş bir öneridir: "Ekle" kaydı kullanıcının
 * emriyle (`elle`) doğurur, "Değil" fişi kaldırır ve aynı planı 90 gün önermez. Kesin planın kendiliğinden eklenmesi
 * (Z7) motordadır (`gozlem/KendiligindenEkleme.kt`); ekranı "Son eklenenler" ve "Otomatik ekleme" anahtarıdır
 * ([SonEklenenlerBolumu], [OtomatikAnahtarSatiri]). Fiş "Ekle"si ölçüm kapısının sayacını ilerletir; ölçüm satırı
 * otomatik bölüm varken orada çizilir ([PlanFisleriBolumu]'nun `olcumuGoster`'i).
 */

/** Fişlerin motora açılan kapısı. Yöntemler eşzamanlıdır (dosya ve çekirdek): okuma bağlamında çağrılır. */
interface PlanFisKapisi {
    fun fisler(): List<PlanFisi>
    fun olcum(): PlanOlcumu

    /** Kaydı ekler, sonra fişi kaldırır. Ekleme atarsa fiş durur. */
    fun ekle(f: PlanFisi, secim: LocalDateTime?)
    fun degil(f: PlanFisi)
    fun degiliGeriAl(f: PlanFisi)
}

/**
 * Fişten kayıt gövdesi: randevu, şablon başlık, açıklama yok, fişte görünen gün ve saat. Kayıt fişte görünenden
 * fazlasını taşımaz: iletinin zaman ifadesi (başkasının sözü, fişte gösterilmez, "yarın" gibi göreli) kayda girmez.
 */
object PlanFisKaydi {
    fun govde(f: PlanFisi, secim: LocalDateTime?, yuz: CekirdekYuzu): KayitGovdesi {
        val ifade: String? = null
        val zaman = if (f.gunFisi) {
            AjandaZamani.Gun(f.gun!!.toString(), f.gunBolumu?.let(::bolum), f.dilim.id, ifade)
        } else {
            val an = secim ?: f.secenekler.single()
            require(an in f.secenekler) { "seçim fişin seçeneklerinden değil" }
            AjandaZamani.An(an.toLocalDate().toString(), TurkceMetin.saat(an.toLocalTime()), null, f.dilim.id, ifade)
        }
        return yuz.govdeyiHazirla(KayitGovdesi(KayitTuru.RANDEVU, f.baslik, null, zaman, yuz.varsayilanHatirlatmalar(), null))
    }

    private fun bolum(b: GunBolumu) = dev.eren.ajanda.cekirdek.GunBolumu.valueOf(b.name)

    /**
     * Ekler; döner: kaydın kimliği. Yalnız hâlâ bekleyen fiş eklenir ve saklanan hâliyle ([MesajPlanDefteri.bekleyen]):
     * zaten eklenmiş, "Değil" denmiş, silinmiş ya da anahtar kapandıktan sonra ekranda kalmış fiş kayıt doğurmaz
     * ([IllegalStateException]). Fişin kararı (sayaç dahil) kayıt doğduktan sonra yazılır.
     */
    fun ekle(f: PlanFisi, secim: LocalDateTime?, yuz: CekirdekYuzu, defter: MesajPlanDefteri, simdiMs: Long): String {
        val s = defter.bekleyen(f.id, simdiMs) ?: throw IllegalStateException("fiş artık beklemiyor")
        val id = yuz.ekle(govde(s, secim, yuz))
        defter.karar(s.id, kabul = true, degismeden = true, simdiMs = simdiMs)
        return id
    }
}

/** Uygulamanın kapısı: gözlem deposu, süreç başına çekirdek, uygulama adları. */
class AndroidPlanFisKapisi(context: Context) : PlanFisKapisi {
    private val u = context.applicationContext
    private fun defter() = MesajPlanDefteri(Gozlem.motor(u).depo)
    private fun yuz() = CekirdekYuzu.Gercek(CekirdekErisimi.al(u))

    override fun fisler(): List<PlanFisi> {
        val okuyucu = CekirdekAjandaOkuyucu({ yuz() }, { ZoneId.systemDefault() })
        val pm = u.packageManager
        return defter().fisler(System.currentTimeMillis()) { okuyucu.gun(it) }.map { f ->
            f.copy(uygulama = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(f.paket, 0)).let { StringBuilder(it).toString() } }.getOrNull())
        }
    }

    override fun olcum(): PlanOlcumu = defter().olcum()
    override fun ekle(f: PlanFisi, secim: LocalDateTime?) {
        PlanFisKaydi.ekle(f, secim, yuz(), defter(), System.currentTimeMillis())
    }
    override fun degil(f: PlanFisi) {
        defter().karar(f.id, kabul = false, degismeden = false, simdiMs = System.currentTimeMillis())
    }
    override fun degiliGeriAl(f: PlanFisi) = defter().degiliGeriAl(f)
}

object PlanFisMetni {
    const val BOLUM = "Öneriler"
    const val KOKEN = "bildirimden"
    const val EKLE = "Ekle"
    const val DEGIL = "Değil"
    const val SAAT_SEC = "Hangi saat?"
    const val DEGIL_TOSTU = "Bunu bir daha önermeyeceğim."
    const val EKLENDI = "Ajandana eklendi."
    const val EKLENEMEDI = "Eklenemedi; öneri duruyor."
    fun tumu(n: Int) = "Tümü ($n)"

    /** "Otomatik ekleme ölçülüyor: 20 plandan 12'si." Karar verilmiş kesin plan yoksa satır yok (`null`). */
    fun olcum(o: PlanOlcumu): String? =
        if (o.karar <= 0) null else "Otomatik ekleme ölçülüyor: ${o.karar} plandan ${TurkceMetin.iyelik(o.degismeden.toLong())}."

    private val GUNLER = listOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz")
    private val AYLAR = listOf("Oca", "Şub", "Mar", "Nis", "May", "Haz", "Tem", "Ağu", "Eyl", "Eki", "Kas", "Ara")
    private val BOLUMLER = mapOf(
        GunBolumu.SABAH to "sabah", GunBolumu.OGLE to "öğle", GunBolumu.OGLEDEN_SONRA to "öğleden sonra",
        GunBolumu.AKSAM to "akşam", GunBolumu.GECE to "gece",
    )

    fun gun(g: LocalDate) = "${GUNLER[g.dayOfWeek.value - 1]} ${g.dayOfMonth} ${AYLAR[g.monthValue - 1]}"

    /** "Cmt 14 Mar · 15:00"; iki seçenekte yalnız gün; günlü fişte "Cmt 14 Mar · akşam" ya da yalnız gün. */
    fun zaman(f: PlanFisi): String {
        val tek = f.secenekler.singleOrNull()
        return when {
            tek != null -> "${gun(tek.toLocalDate())} · ${TurkceMetin.saat(tek.toLocalTime())}"
            f.gunFisi -> gun(f.gun!!) + (f.gunBolumu?.let { " · " + BOLUMLER.getValue(it) } ?: "")
            else -> gun(f.secenekler.first().toLocalDate())
        }
    }

    /** Dayanak: "{uygulama} · {konuşma} · {iletinin saati}". */
    fun dayanak(f: PlanFisi): String {
        val saat = java.time.Instant.ofEpochMilli(f.iletiAniMs).atZone(f.dilim).toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm"))
        return listOfNotNull(f.uygulama, f.konusmaAdi, saat).joinToString(" · ")
    }

    fun cakisan(f: PlanFisi): String? = f.cakisanSaat?.let { "Ajandanda o gün ${TurkceMetin.saat(it)} için bir ${f.konusmaAdi} kaydı var." }

    /** TalkBack (EZBER.md §8.9): "Öneri, bildirimden: {başlık}, {zaman}." */
    fun erisim(f: PlanFisi) = "Öneri, $KOKEN: ${f.baslik}, ${zaman(f)}."
}

/** Fiş bölümünün durumu ve eylemleri. Eylemler sırayla, okuma bağlamında; sonuç ana iş parçacığında. */
@Stable
class PlanFisDenetleyici(
    private val kapi: PlanFisKapisi,
    private val baglam: CoroutineContext,
    private val kapsam: CoroutineScope,
    private val tost: TostDurumu,
) {
    var fisler by mutableStateOf<List<PlanFisi>>(emptyList())
        private set
    var olcum by mutableStateOf(PlanOlcumu(0, 0))
        private set
    var hepsi by mutableStateOf(false)
    val secimler = mutableStateMapOf<String, LocalDateTime>()

    /** Her eylemden ve okumadan sonra (ana iş parçacığında): "Ekle" ölçümü ilerletir, otomatik bölüm yeniden okur. */
    var degisti: () -> Unit = {}
    private val sira = Mutex()

    fun oku() = is_ {}

    fun sec(f: PlanFisi, an: LocalDateTime) {
        if (an in f.secenekler) secimler[f.id] = an
    }

    fun ekle(f: PlanFisi) {
        val secim = secimler[f.id]
        if (f.secenekler.size > 1 && secim == null) return
        is_(hata = { tost.goster(PlanFisMetni.EKLENEMEDI) }, sonra = { tost.goster(PlanFisMetni.EKLENDI) }) { kapi.ekle(f, secim) }
    }

    fun degil(f: PlanFisi) = is_(sonra = {
        tost.goster(PlanFisMetni.DEGIL_TOSTU, eylem = EzberMetni.GERI_AL) { is_ { kapi.degiliGeriAl(f) } }
    }) { kapi.degil(f) }

    private fun is_(hata: () -> Unit = {}, sonra: () -> Unit = {}, eylem: () -> Unit) {
        kapsam.launch {
            sira.withLock {
                val oldu = runCatching { withContext(baglam) { eylem() } }.isSuccess
                runCatching { withContext(baglam) { kapi.fisler() to kapi.olcum() } }.getOrNull()?.let { (l, o) ->
                    fisler = l
                    olcum = o
                }
                if (oldu) sonra() else hata()
                degisti()
            }
        }
    }
}

/** Görünen en çok fiş (EZBER.md §8.2); fazlası "Tümü". */
const val FIS_EN_COK = 3
const val PLAN_FISI_ETIKETI = "plan_fisi"

/**
 * Bölümün çizecek bir şeyi var mı: fiş ya da ([olcumuGoster] ise) ölçüm satırı. Yoksa sayfa yuvayı hiç vermez (boş
 * bölümün yeri de yok).
 */
fun planFisleriGorunur(fisler: List<PlanFisi>, olcum: PlanOlcumu, olcumuGoster: Boolean = true): Boolean =
    fisler.isNotEmpty() || (olcumuGoster && PlanFisMetni.olcum(olcum) != null)

/**
 * Bölüm: başlık, fişler, "Tümü", ölçüm satırı. Fiş ve ölçüm yoksa hiçbir şey çizmez. [olcumuGoster] yanlışsa ölçüm
 * satırı burada değil "Son eklenenler"in altında çizilir (EZBER.md §8.4; Z7).
 */
@Composable
fun PlanFisleriBolumu(d: PlanFisDenetleyici, olcumuGoster: Boolean = true) {
    PlanFisleriCizimi(d.fisler, if (olcumuGoster) d.olcum else PlanOlcumu(0, 0), d.secimler, d.hepsi, { d.hepsi = true }, d::sec, d::ekle, d::degil)
}

@Composable
fun PlanFisleriCizimi(
    fisler: List<PlanFisi>,
    olcum: PlanOlcumu,
    secimler: Map<String, LocalDateTime>,
    hepsi: Boolean,
    onTumu: () -> Unit,
    onSec: (PlanFisi, LocalDateTime) -> Unit,
    onEkle: (PlanFisi) -> Unit,
    onDegil: (PlanFisi) -> Unit,
) {
    val olcumSatiri = PlanFisMetni.olcum(olcum)
    if (fisler.isEmpty() && olcumSatiri == null) return
    val r = Sahne.defter
    val y = Sahne.kulisYazi
    Column {
        if (fisler.isNotEmpty()) {
            KulisBolumBasligi(PlanFisMetni.BOLUM)
            Spacer(Modifier.height(4.dp))
            val gorunen = if (hepsi) fisler else fisler.take(FIS_EN_COK)
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                gorunen.forEach { f -> PlanFisKarti(f, secimler[f.id], onSec, onEkle, onDegil) }
            }
            if (!hepsi && fisler.size > FIS_EN_COK) MetinBaglantisi(PlanFisMetni.tumu(fisler.size), onClick = onTumu)
        }
        if (olcumSatiri != null) {
            Spacer(Modifier.height(10.dp))
            Metin(olcumSatiri, stil = y.kucuk, renk = r.kursun)
        }
    }
}

/** Aydınger fiş: kesikli kurşun kenar, gölgesiz; Kalam köken notu, başlık kurşun, dayanak küçük. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlanFisKarti(
    f: PlanFisi,
    secim: LocalDateTime?,
    onSec: (PlanFisi, LocalDateTime) -> Unit,
    onEkle: (PlanFisi) -> Unit,
    onDegil: (PlanFisi) -> Unit,
) {
    val r = Sahne.defter
    val y = Sahne.kulisYazi
    val aydinger = if (r.koyu) Color(0xFF2A2822) else Color(0xFFF2EEE0)
    val kenar = r.kursun
    KagitKart(
        Modifier
            .fillMaxWidth()
            .testTag(PLAN_FISI_ETIKETI)
            // Kenar kartın zemininin üstüne çizilir (arkasına çizilse zemin örterdi).
            .drawWithContent {
                drawContent()
                val k = 1.5.dp.toPx()
                drawRoundRect(
                    kenar,
                    topLeft = androidx.compose.ui.geometry.Offset(k / 2, k / 2),
                    size = androidx.compose.ui.geometry.Size(size.width - k, size.height - k),
                    cornerRadius = CornerRadius(4.dp.toPx()),
                    style = Stroke(width = k, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
                )
            },
        zemin = aydinger,
        golge = 0.dp,
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Metin(PlanFisMetni.KOKEN, stil = y.elNotuKucuk, renk = r.kursun)
            Metin(
                f.baslik,
                Modifier.semantics { contentDescription = PlanFisMetni.erisim(f) },
                stil = y.govde,
                renk = r.kursun,
            )
            Metin(PlanFisMetni.zaman(f), stil = y.govde, renk = r.murekkep)
            if (f.secenekler.size > 1) {
                Spacer(Modifier.height(6.dp))
                Metin(PlanFisMetni.SAAT_SEC, stil = y.kucuk, renk = r.kursun)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    f.secenekler.forEach { an ->
                        val secili = an == secim
                        IkincilDugme(
                            TurkceMetin.saat(an.toLocalTime()),
                            onClick = { onSec(f, an) },
                            modifier = Modifier.semantics { selected = secili },
                            boy = 40.dp,
                            renk = if (secili) r.murekkep else r.kursun,
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Metin(PlanFisMetni.dayanak(f), stil = y.kucuk, renk = r.kursun)
            PlanFisMetni.cakisan(f)?.let { Metin(it, stil = y.kucuk, renk = r.kursun) }
            Spacer(Modifier.height(8.dp))
            // Dar ekranda ya da büyük yazıda düğmeler alt alta iner (EZBER.md §8.9).
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IkincilDugme(PlanFisMetni.EKLE, onClick = { onEkle(f) }, renk = r.maviKalem, etkin = f.secenekler.size <= 1 || secim != null)
                IkincilDugme(PlanFisMetni.DEGIL, onClick = { onDegil(f) }, renk = r.kursun)
            }
        }
    }
}
