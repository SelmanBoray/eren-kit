package dev.eren.ajanda.ekran.sahne.kulis.kaynak

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.eren.ajanda.ekran.sahne.kulis.KagitKart
import dev.eren.ajanda.ekran.sahne.kulis.KulisDugmesi
import dev.eren.ajanda.ekran.sahne.kulis.KulisMetin
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.kagit
import dev.eren.ajanda.ekran.sahne.tema.kulisRenk
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.PcKanalDurumu
import dev.eren.ajanda.gozlem.PcKanalOzeti
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/**
 * Bilgisayar kaynağı satırının hâli (KULIS-KAYNAKLAR.md §4.3, §7.7): kanalın durumunun ([PcKanalDurumu]) ekranın
 * ihtiyacı kadar, saf kopyası. Zamanlar telefon saatindedir.
 *
 * Adlandırma (D6, `KullaniciMetniTest`): telefonun eşleştiği servis "Eren servisi", makinenin kendisi "bilgisayar";
 * ekran metninde "PC" geçmez.
 *
 * @property acik kaynağın etkin anahtarı (bekleyen istek, yoksa bilgisayarın son bildirdiği).
 * @property basliklar medya sitelerinin ve oynatıcıların başlığı saklansın mı (bekleyen istek, yoksa bilgisayarın
 *   bildirdiği; hiç bilinmiyorsa açık: servisin varsayılanı).
 * @property sonVeriMs bilgisayarın yazdığı son kaydın anı (telefon saatinde); hiç veri yoksa `null`.
 * @property saatUyusmuyor iki cihazın saati 5 dakikadan çok ayrı: cihazları karşılaştıran hesaplar yapılmıyor.
 * @property silmeBekliyor silme isteği kuyrukta: bilgisayardaki kopya ilk bağlantıda silinecek.
 * @property ayarBekliyor açma ya da kapama isteği kuyrukta: bilgisayara ilk bağlantıda gidecek.
 */
@Immutable
data class PcDurumu(
    val ozet: PcKanalOzeti,
    val acik: Boolean,
    val basliklar: Boolean = true,
    val sonVeriMs: Long? = null,
    val saatUyusmuyor: Boolean = false,
    val silmeBekliyor: Boolean = false,
    val ayarBekliyor: Boolean = false,
) {
    /** Telefon bir Eren servisiyle eşleşmiş (yoksa satır yalnız eşleşme yolunu söyler). */
    val eslesti: Boolean get() = ozet != PcKanalOzeti.ESLESMEDI

    /** Satırda anahtar var mı (eşleşmiş ve servis kaynağı tanıyor). */
    val anahtarli: Boolean get() = eslesti && ozet != PcKanalOzeti.SERVIS_ESKI

    companion object {
        fun kanaldan(d: PcKanalDurumu) = PcDurumu(
            ozet = d.ozet,
            acik = d.pcAcik == true,
            basliklar = d.bekleyenAyar?.basliklar ?: d.pcBasliklar ?: true,
            sonVeriMs = d.sonVeriMs?.let { it - d.etkinSaatFarkiMs },
            saatUyusmuyor = d.saatUyusmuyor,
            silmeBekliyor = d.bekleyenSil != null,
            ayarBekliyor = d.bekleyenAyar != null,
        )
    }
}

/** Bilgisayar kaynağının metinleri (§4.3 "Ne zaman bozulur", §7.7, §3.1; D6 adlandırması). */
object PcMetni {
    const val AD = "Bilgisayar kullanımı"
    const val ACIKLAMA =
        "Bilgisayarda öndeki uygulama ve ne kadar kaldığın. Medya sitelerinin ve oynatıcıların pencere başlığı dışında başlık saklanmaz."

    const val TELEFON_GRUBU = "Bu telefondan"
    const val BILGISAYAR_GRUBU = "Bilgisayarından"

    /** §3.1'in üç cümlesinden ikisi (hesaplar grubu K7'de). */
    const val TELEFON_SOZU = "Bunlar telefondan çıkmaz; eşitlemeye ve asistana gitmez."
    const val BILGISAYAR_SOZU =
        "Bilgisayarın kendi kullanımını kendi diskine yazar ve yalnız bu telefona, aranızdaki özel ağdan yollar. Telefondan bilgisayara Kulis verisi gitmez."

    const val ESLESMEDI = "Eren servisiyle eşleşmedi."
    const val ESLES = "Eren servisiyle eşleş"
    /** Eşleştirme ekranı açılamadıysa: aynı ekranın öteki girişi (Bugün'deki "Eren servisi bağlantısı" penceresi). */
    const val ESLESME_YOLU = "Eşleştirme ekranı açılamadı; Bugün sayfasındaki Eren servisi bağlantısı penceresinden de eşleşebilirsin."
    const val SERVIS_ESKI = "Bilgisayardaki Eren servisi bu kaynağı henüz tanımıyor; servis güncellenince açılabilir."
    const val KAPALI = "Kapalı; bilgisayar bir şey toplamıyor. Telefona gelmiş olan, sen silene dek durur."
    const val ACMA_BEKLIYOR = "Açıldı; istek bilgisayara ilk bağlantıda gidecek."
    const val KAPAMA_BEKLIYOR = "Kapatma isteği bilgisayara ilk bağlantıda gidecek."
    const val HENUZ_VERI_YOK = "Henüz bilgisayardan veri gelmedi."
    const val SAAT_UYUSMUYOR = "Bilgisayarın saati telefonla uyuşmuyor; iki cihazı karşılaştıran notlar bekliyor."
    const val SILME_BEKLIYOR = "Bilgisayardaki kopya ilk bağlantıda silinecek."

    /** Anın yalın okunuşu: "21:05" (bugün), "dün 18:40", "9 Mart 18:40" (ek almaz; cümle içinde ad gibi durur). */
    fun an(ms: Long, bugun: LocalDate, dilim: ZoneId): String {
        val z = java.time.Instant.ofEpochMilli(ms).atZone(dilim)
        val saat = "%02d:%02d".format(z.hour, z.minute)
        return when (java.time.temporal.ChronoUnit.DAYS.between(z.toLocalDate(), bugun)) {
            0L -> saat
            1L -> "dün $saat"
            else -> "${dev.eren.ajanda.gozlem.TurkceMetin.tarih(z.toLocalDate())} $saat"
        }
    }

    fun sonVeri(ms: Long?, bugun: LocalDate, dilim: ZoneId): String =
        if (ms == null) HENUZ_VERI_YOK else "Son veri ${an(ms, bugun, dilim)}."

    fun ulasilamadi(ms: Long?, bugun: LocalDate, dilim: ZoneId): String =
        if (ms == null) "Bilgisayara ulaşılamadı; henüz veri gelmedi." else "Bilgisayara ulaşılamadı; son veri ${an(ms, bugun, dilim)}."

    fun hata(ms: Long?, bugun: LocalDate, dilim: ZoneId): String =
        if (ms == null) "Bilgisayardan veri alınamadı; yeniden denenecek." else "Bilgisayardan veri alınamadı; son veri ${an(ms, bugun, dilim)}."

    fun durmus(ms: Long?, bugun: LocalDate, dilim: ZoneId): String =
        if (ms == null) "Bilgisayarda gözlem durmuş görünüyor." else "Bilgisayarda gözlem durmuş görünüyor; son kayıt ${an(ms, bugun, dilim)}, sonrası bilinmiyor."

    /** Satırın ikinci anahtarı (§7.7). */
    const val BASLIKLARI_SAKLA = "Video ve müzik adlarını sakla"
    const val BASLIKLAR_ACIK = "Medya sitelerinde ve oynatıcılarda pencere başlığının tamamı saklanır; o sitedeki arama ya da açılan dosyanın adı da girebilir."
    const val BASLIKLAR_KAPALI = "Kapalıyken bilgisayar yalnız süre ve uygulama yazar. Saklanmış adlar, sen silene dek durur."

    // ---- Açma onayı -------------------------------------------------------------------------------------------------

    const val ONAY_BASLIK = "Bilgisayar kullanımı açılsın mı?"
    const val ONAY_NE_TOPLANIR =
        "Bilgisayardaki Eren servisi şunları yazar: öndeki uygulamanın adı, ne zaman başlayıp bittiği, tanınan bir sitenin adı; bilgisayarın açık, kilitli, uykuda ve kapalı olduğu aralıklar."
    const val ONAY_BASKA_BASLIK = "Başka hiçbir pencere başlığı diske yazılmaz. Gizli pencere yalnız Edge ve Firefox'ta tanınır."
    const val ONAY_OMUR = "Kayıtlar telefona geçtikten 7 gün sonra bilgisayardan silinir; telefona hiç geçmezse en çok 60 gün durur."
    const val AC = "Aç"

    /** "Kulis geçmişini sil" onayının ikinci satırı. */
    const val SILME_SATIRI = "Bilgisayar kullanımı da silinir: bu telefondaki kopyası hemen, bilgisayardaki kopyası ilk bağlantıda."

    /** Silinecekler dökümünde bilgisayar kaynağının parçası. */
    const val SILINECEKLER_PARCASI = "bilgisayardan gelen kayıtlar"
}

/** Bilgisayar satırının saf hesabı. */
object PcSatiri {
    fun satir(d: PcDurumu, bugun: LocalDate, dilim: ZoneId): KaynakSatiri {
        fun s(denetim: Denetim, acik: Boolean, vararg durum: String?) = KaynakSatiri(
            kaynak = Kaynak.PC,
            ad = PcMetni.AD,
            aciklama = PcMetni.ACIKLAMA,
            denetim = denetim,
            acik = acik,
            durum = durum.filterNotNull().joinToString(" ").ifEmpty { null },
            geriAlinabilir = false,
            murekkepli = acik && d.ozet == PcKanalOzeti.CALISIYOR,
        )
        val saat = if (d.saatUyusmuyor && d.eslesti) PcMetni.SAAT_UYUSMUYOR else null
        val sil = if (d.silmeBekliyor) PcMetni.SILME_BEKLIYOR else null
        val satir = when {
            d.ozet == PcKanalOzeti.ESLESMEDI -> s(Denetim.ESLES, false, PcMetni.ESLESMEDI, sil)
            d.ozet == PcKanalOzeti.SERVIS_ESKI -> s(Denetim.YOK, false, PcMetni.SERVIS_ESKI, sil)
            !d.acik -> s(Denetim.ANAHTAR, false, if (d.ayarBekliyor) PcMetni.KAPAMA_BEKLIYOR else PcMetni.KAPALI, sil)
            else -> {
                val ana = when (d.ozet) {
                    PcKanalOzeti.ULASILAMADI -> PcMetni.ulasilamadi(d.sonVeriMs, bugun, dilim)
                    PcKanalOzeti.HATA -> PcMetni.hata(d.sonVeriMs, bugun, dilim)
                    PcKanalOzeti.DURMUS -> PcMetni.durmus(d.sonVeriMs, bugun, dilim)
                    PcKanalOzeti.HENUZ_YOK, PcKanalOzeti.KAPALI ->
                        if (d.ayarBekliyor) PcMetni.ACMA_BEKLIYOR else PcMetni.sonVeri(d.sonVeriMs, bugun, dilim)
                    else -> if (d.ayarBekliyor && d.sonVeriMs == null) PcMetni.ACMA_BEKLIYOR else PcMetni.sonVeri(d.sonVeriMs, bugun, dilim)
                }
                s(Denetim.ANAHTAR, true, ana, saat, sil).copy(
                    altAnahtar = AltAnahtar(
                        PcMetni.BASLIKLARI_SAKLA,
                        d.basliklar,
                        if (d.basliklar) PcMetni.BASLIKLAR_ACIK else PcMetni.BASLIKLAR_KAPALI,
                    ),
                )
            }
        }
        return satir
    }

    /** Anahtarın hemen yer değiştirmesi için (gerçeği sonraki okuma söyler). */
    fun degistir(d: PcDurumu, acik: Boolean, basliklar: Boolean? = null): PcDurumu =
        d.copy(acik = acik, basliklar = basliklar ?: d.basliklar, ayarBekliyor = true)
}

/** Kaynaklar bölümünde grup başlığı (§7.7): `kucuk` kurşun, başlık rolüyle. */
@Composable
internal fun KaynakGrubuBasligi(metin: String, modifier: Modifier = Modifier) {
    Metin(
        metin,
        modifier.semantics { heading() },
        stil = Sahne.kulisYazi.satirAd,
        renk = Sahne.kulisRenk.kursun,
    )
}

/**
 * Bilgisayar kullanımını açmanın onayı: ne toplandığının tam listesi, başlıkların saklanması (ikinci anahtar, açık
 * gelir; kullanıcı burada kapatabilir), başka başlığın yazılmadığı ve kayıtların ömrü. "Vazgeç" önce (odak sırası).
 * Kâğıt kart [SilmeOnayi] gibi düşer; uzun yazıda kaydırılır (büyük yazı).
 */
@Composable
internal fun PcAcmaOnayi(onAc: (basliklar: Boolean) -> Unit, onVazgec: () -> Unit) {
    val r = Sahne.kulisRenk
    val y = Sahne.kulisYazi
    val h = Sahne.hareket
    var basliklar by rememberSaveable { mutableStateOf(true) }
    Dialog(onDismissRequest = onVazgec, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val g = remember { Animatable(if (h.azalt) 1f else 0f) }
        LaunchedEffect(Unit) { if (!h.azalt) launch { g.animateTo(1f, h.kagit()) } }
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(onVazgec) { detectTapGestures { onVazgec() } }
                .padding(horizontal = 20.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            KagitKart(
                Modifier
                    .widthIn(max = 400.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val v = g.value
                        alpha = v.coerceIn(0f, 1f)
                        translationY = (1f - v) * 24.dp.toPx()
                        rotationZ = (1f - v) * -1.5f
                    }
                    .pointerInput(Unit) { detectTapGestures { } }
                    .semantics { paneTitle = PcMetni.ONAY_BASLIK }
                    .testTag(PC_ONAYI_ETIKETI),
            ) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
                    Metin(PcMetni.ONAY_BASLIK, Modifier.semantics { heading() }, stil = y.kulisBolum, renk = r.murekkep)
                    Spacer(Modifier.size(10.dp))
                    Metin(PcMetni.ONAY_NE_TOPLANIR, stil = y.govde, renk = r.murekkep)
                    Spacer(Modifier.size(6.dp))
                    Metin(PcMetni.ONAY_BASKA_BASLIK, stil = y.govde, renk = r.murekkep)
                    Spacer(Modifier.size(10.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .toggleable(value = basliklar, role = Role.Switch) { basliklar = it }
                            .semantics { stateDescription = if (basliklar) KaynakMetni.ACIK else KaynakMetni.KAPALI_DURUM }
                            .testTag(PC_ONAY_BASLIK_ETIKETI),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Metin(PcMetni.BASLIKLARI_SAKLA, stil = y.satirAd, renk = r.murekkep)
                            Metin(if (basliklar) PcMetni.BASLIKLAR_ACIK else PcMetni.BASLIKLAR_KAPALI, stil = y.kucuk, renk = r.kursun)
                        }
                        KulisAnahtari(basliklar)
                    }
                    Spacer(Modifier.size(8.dp))
                    Metin(PcMetni.ONAY_OMUR, stil = y.kucuk, renk = r.kursun)
                    Spacer(Modifier.size(20.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
                        KulisDugmesi(KulisMetin.VAZGEC, onVazgec, Modifier.testTag(PC_VAZGEC_ETIKETI), birincil = false)
                        KulisDugmesi(PcMetni.AC, { onAc(basliklar) }, Modifier.testTag(PC_AC_ETIKETI))
                    }
                }
            }
        }
    }
}

const val PC_ONAYI_ETIKETI = "kulis_kaynak_pc_onayi"
const val PC_SILME_SATIRI_ETIKETI = "kulis_kaynak_pc_silme_satiri"
const val PC_ONAY_BASLIK_ETIKETI = "kulis_kaynak_pc_onay_baslik"
const val PC_AC_ETIKETI = "kulis_kaynak_pc_ac"
const val PC_VAZGEC_ETIKETI = "kulis_kaynak_pc_vazgec"
const val KAYNAK_GRUBU_TELEFON = "kulis_kaynak_grup_telefon"
const val KAYNAK_GRUBU_BILGISAYAR = "kulis_kaynak_grup_bilgisayar"
