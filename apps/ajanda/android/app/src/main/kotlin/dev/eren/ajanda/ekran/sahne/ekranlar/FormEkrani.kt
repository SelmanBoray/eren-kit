package dev.eren.ajanda.ekran.sahne.ekranlar

import androidx.compose.foundation.border
import dev.eren.ajanda.ekran.sahne.bilesen.KagitKose
import dev.eren.ajanda.ekran.sahne.bilesen.kagitDokusu
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.cekirdek.HatirlatmaOnizlemesi
import dev.eren.ajanda.cekirdek.Hatirlatma
import dev.eren.ajanda.cekirdek.KayitGovdesi
import dev.eren.ajanda.ek.EkGorseli
import dev.eren.ajanda.ek.rememberFotografSecici
import dev.eren.ajanda.ekran.FormAlani
import dev.eren.ajanda.ekran.FormSorunu
import dev.eren.ajanda.ekran.sahne.bilesen.YuvarlakDugme
import dev.eren.ajanda.ekran.sahne.cizim.CizimOnerisi
import dev.eren.ajanda.ekran.sahne.cizim.varsayilanLevhaRengi
import dev.eren.ajanda.ekran.sahne.tema.LevhaRengi
import dev.eren.ajanda.ekran.sahne.tema.LocalSahneMetinStili
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.Simgeler
import dev.eren.ajanda.ekran.sahne.veri.FormDenetimi
import dev.eren.ajanda.ekran.sahne.veri.FormDeposu
import dev.eren.ajanda.ekran.sahne.veri.FormHali
import dev.eren.ajanda.ekran.sahne.veri.FormHaliKaydi
import dev.eren.ajanda.ekran.sahne.veri.FormIstegi
import dev.eren.ajanda.ekran.sahne.veri.FormKapisi
import dev.eren.ajanda.ekran.sahne.veri.FormMetinleri
import dev.eren.ajanda.ekran.sahne.veri.FormSonucu
import dev.eren.ajanda.ekran.sahne.veri.FormYuklemesi
import dev.eren.ajanda.ekran.sahne.veri.V3Eylemi
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Sistem fotoğraf seçicisini açan yuva: [kalan] kadar seçtirir, seçilen adresleri (`content://`) verir; döndürdüğü işlev
 * seçiciyi açar. Varsayılanı `dev.eren.ajanda.ek.rememberFotografSecici`.
 */
typealias FotografSeciciYuvasi = @Composable (kalan: Int, sonuc: (List<String>) -> Unit) -> () -> Unit

/** Üretimdeki görsel: fotoğraf hattının `EkGorseli`'si. */
val GercekEkGorseli: EkGorseliYuvasi = { id, aciklama, m -> EkGorseli(id, aciklama, m) }

/** Üretimdeki seçici: fotoğraf hattının sistem seçicisi. */
val GercekFotografSecici: FotografSeciciYuvasi = { kalan, sonuc ->
    val s = rememberFotografSecici(kalan) { uriler -> sonuc(uriler.map { it.toString() }) }
    ({ s.ac() })
}

/** Gezinme hedefinden formun isteği (SahneKok bağlarken: `FormEkrani(h.formIstegi(), ...)`). */
fun dev.eren.ajanda.ekran.sahne.gezinme.Hedef.Duzenle.formIstegi(): FormIstegi = FormIstegi(kayitId, tarih, retIslemId)

/** Yeni kayıtta başlık yerine hızlı seçilecek örnekler (SAHNE.md §3.8). */
internal val ORNEK_BASLIKLAR = listOf("Araba yıkama", "Dişçi", "Market", "Kargo", "Kahvaltı")

/** Sahnede çizilen çizim anahtarı (testler ve erişilebilirlik denetimi için; TalkBack okumaz). */
val FormCizimiAnahtari = androidx.compose.ui.semantics.SemanticsPropertyKey<String>("FormCizimi")

private val HALI_SAKLAYICI: Saver<FormHali?, Any> = Saver(
    save = { h -> h?.let(FormHaliKaydi::duz) ?: arrayListOf<String>() },
    restore = { l -> @Suppress("UNCHECKED_CAST") (l as List<String>).takeIf { it.isNotEmpty() }?.let(FormHaliKaydi::duzden) },
)

private val SORUN_SAKLAYICI = listSaver<List<FormSorunu>, String>(
    save = { l -> l.map { "${it.alan.name}\u0000${it.mesaj}" } },
    restore = { l -> l.mapNotNull { s -> s.split('\u0000', limit = 2).takeIf { it.size == 2 }?.let { (a, m) -> runCatching { FormSorunu(FormAlani.valueOf(a), m) }.getOrNull() } } },
)

/** Panelin gösterdiği sorun alanları. */
private fun FormPaneli.alanlar(): Set<FormAlani> = when (this) {
    FormPaneli.TUR -> setOf(FormAlani.TUR)
    FormPaneli.HATIRLATMA -> setOf(FormAlani.HATIRLATMA)
    FormPaneli.TEKRAR -> setOf(FormAlani.TEKRAR)
    FormPaneli.NOT -> setOf(FormAlani.ACIKLAMA)
    else -> emptySet()
}

/**
 * Yeni kayıt ve düzenleme formu (SAHNE.md §3.8, §5.11, §8.4, §8.6, §10). Tam ekran; zemin önerilen çizimin takımı.
 *
 * Hızlı yol kısa: açılınca başlık odaklanır, klavye açılır; başlık yazılırken çizim ve renk kendiliğinden gelir (150 ms
 * yazma durunca); klavyenin "Bitti"si ya da alttaki "Ekle" kaydeder. Gün, Takvim'den açıldıysa o gündür ([istek]
 * `tarih`), değilse bugün. Bugünde tür "gün içinde" (yanlış bir saat kurulmasın); ileri bir günde, açılışta da formda gün
 * değişince de, mezura önerilen saatle açık gelir ([FormHali.zamanOtomatik]) ve tek dokunuşla "Gün içinde"ye dönülür.
 * Önerilen saat kullanıcı fark etmeden kaydedilmez ([FormHali.saatOneri]): mezuranın altında öneri olduğu yazar, düğme
 * saati söyler ("Ekle · 09:00") ve klavyenin "Bitti"si kaydetmek yerine klavyeyi kapatıp saati gösterir. Tür, hatırlatma,
 * tekrar ve not özet hap'larının altında açılır. v3 alanları (çizim, fotoğraf, bağlantı, yer) [v3Acik] ile görünür ve
 * kaydedilmez ([FormKapisi]).
 *
 * Kaydedilmemiş içerik döndürmede ve süreç ölümünde `rememberSaveable` ile korunur ([FormHaliKaydi]). Çekirdek işleri
 * [depo]'da (arka iş parçacığı). Başarıda tostu depo gösterir (yeni kayıtta "Geri al" siler), sonra [onKaydedildi]
 * (izin anı: [FormSonucu.Kaydedildi.hatirlatmaVar]; çağıran yeni levhaya ya da güne döner) ve [onKapat].
 *
 * [depo] `null`: yer tutucu (önizleme); [ilkHali] verilirse yükleme yerine o kullanılır. [onTakimRengi]: zeminin takımı
 * (önerilen çizimden; durum ve gezinme çubuğu simgeleri buna göre açık ya da koyu).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FormEkrani(
    istek: FormIstegi,
    depo: FormDeposu?,
    bugun: LocalDate,
    onKapat: () -> Unit,
    modifier: Modifier = Modifier,
    onKaydedildi: (FormSonucu.Kaydedildi) -> Unit = {},
    v3Acik: Boolean = FormKapisi.V3_YAZMA_ACIK,
    ekGorseli: EkGorseliYuvasi = GercekEkGorseli,
    fotografSecici: FotografSeciciYuvasi = GercekFotografSecici,
    simdi: () -> LocalTime = { LocalTime.now() },
    cihazDilimi: String = ZoneId.systemDefault().id,
    ilkHali: FormHali? = null,
    onTakimRengi: (LevhaRengi) -> Unit = {},
) {
    var hali by rememberSaveable(stateSaver = HALI_SAKLAYICI) { mutableStateOf(ilkHali) }
    var sorunlar by rememberSaveable(stateSaver = SORUN_SAKLAYICI) { mutableStateOf(emptyList<FormSorunu>()) }
    var bulunamadi by rememberSaveable { mutableStateOf<String?>(null) }
    var acikPanelAdi by rememberSaveable { mutableStateOf<String?>(null) }
    var eklenenEkler by rememberSaveable { mutableStateOf(listOf<String>()) }
    var odaklandi by rememberSaveable { mutableStateOf(false) }
    var oynadi by rememberSaveable { mutableStateOf(false) }
    val acilisOynasin = remember { !oynadi }
    SideEffect { oynadi = true }
    // Süren kaydetmenin belirteci: döndürmeden sağ çıkar, sonucu yeniden kurulan form alır (depo VM'de yaşar).
    var bekleyenKayit by rememberSaveable { mutableStateOf<String?>(null) }
    val mesgul = bekleyenKayit != null
    var fotografHazirlaniyor by remember { mutableStateOf(false) }
    var sallanma by remember { mutableIntStateOf(0) }
    var onizleme by remember { mutableStateOf<Pair<KayitGovdesi, HatirlatmaOnizlemesi?>?>(null) }
    val baslikOdagi = remember { FocusRequester() }
    // Önerilen saat: klavyenin "Bitti"si onu kaydetmez, saati gösterir (not belirginleşir, zaman bölümü görünür yere gelir).
    // Vurgu o önerinindir: öneri kalkınca (sahiplenme, saatsize ya da bugüne dönüş) söner, yeni öneri soluk notla gelir.
    var saatVurgusu by rememberSaveable { mutableStateOf(false) }
    var saatiGoster by remember { mutableIntStateOf(0) }
    val zamanYeri = remember { BringIntoViewRequester() }
    val odakYoneticisi = LocalFocusManager.current
    LaunchedEffect(saatiGoster) {
        if (saatiGoster > 0) zamanYeri.bringIntoView()
    }
    val acikPanel = acikPanelAdi?.let { a -> FormPaneli.entries.firstOrNull { it.name == a } }

    // Yükleme: yeni durum yoksa kurulur; geri gelen formda yalnız kaydın hâli tazelenir (bu arada silinmiş olabilir).
    LaunchedEffect(istek) {
        val h = hali
        when {
            h == null && depo == null -> hali = FormHali.yeni(istek.tarih ?: bugun, bugun, cihazDilimi, listOf(Hatirlatma.Once(60)), true)
            h == null -> depo!!.yukle(istek) { y ->
                when (y) {
                    is FormYuklemesi.Hazir -> hali = y.hali
                    is FormYuklemesi.Bulunamadi -> bulunamadi = y.mesaj
                }
            }
            istek.kip == FormIstegi.Kip.DUZENLE && depo != null -> depo.metaOku(istek.kayitId!!) { m ->
                if (m == null) bulunamadi = "Kayıt bulunamadı; silinmiş ya da henüz eşitlenmemiş olabilir." else hali = hali?.copy(meta = m)
            }
        }
    }
    // Başlıktan öneri: yazma 150 ms durunca (SAHNE.md §5.11 [Ö]); hızlı yazarken renk titremesin.
    val baslik = hali?.form?.baslik
    LaunchedEffect(baslik) {
        if (baslik == null) return@LaunchedEffect
        delay(150)
        hali = hali?.oneriyiGuncelle()
    }
    // Hatırlatma notunun önizlemesi (çekirdeğin kuralı), form durunca.
    val govde = hali?.govde()
    LaunchedEffect(govde) {
        if (govde == null || depo == null || onizleme?.first == govde) return@LaunchedEffect
        delay(120)
        depo.onizle(govde) { o -> onizleme = govde to o }
    }
    // Yeni kayıtta başlık odaklanır ve klavye açılır (SAHNE.md §8.6 [Ö]); bir kez.
    LaunchedEffect(hali != null) {
        if (hali != null && istek.kip == FormIstegi.Kip.YENI && !odaklandi) {
            odaklandi = true
            runCatching { baslikOdagi.requestFocus() }
        }
    }

    fun degistir(vararg alan: FormAlani, f: (FormHali) -> FormHali) {
        val h = hali ?: return
        val yeni = f(h)
        hali = yeni
        if (saatVurgusu && !yeni.saatOneri) saatVurgusu = false
        if (alan.isNotEmpty() && sorunlar.any { it.alan in alan }) sorunlar = FormDenetimi.temizle(sorunlar, *alan)
    }

    fun paneliAc(sorun: List<FormSorunu>) {
        FormPaneli.entries.firstOrNull { p -> sorun.any { it.alan in p.alanlar() } }?.let { acikPanelAdi = it.name }
    }

    fun kaydet(onayla: Boolean = false) {
        val h = hali ?: return
        // Durumu canlı oku: aynı karedeki ikinci dokunuş ikinci kez kaydetmesin.
        if (bekleyenKayit != null || h.meta.silindi) return
        val on = FormDenetimi.denetle(h)
        if (on.isNotEmpty()) {
            sorunlar = on
            if (on.any { it.alan == FormAlani.BASLIK }) {
                sallanma++
                runCatching { baslikOdagi.requestFocus() }
            }
            paneliAc(on)
            return
        }
        if (depo == null) {
            onKapat()
            return
        }
        val b = java.util.UUID.randomUUID().toString()
        bekleyenKayit = b
        depo.kaydetVeTeslimEt(b, istek, h, onayla)
    }

    /**
     * Klavyenin "Bitti"si (ve Enter). Formdaki saat dokunulmamış bir öneriyse kaydetmez: klavye açıkken mezura çoğu zaman
     * görünmez, kullanıcının görmediği bir saat kurulmasın. Klavyeyi kapatır, zaman bölümünü görünür yere getirir ve notu
     * belirginleştirir; öneriyi saati üstünde yazan düğme kaydeder. Başka sorun varsa (boş başlık) her zamanki yol.
     */
    fun klavyedenKaydet() {
        val h = hali ?: return
        if (h.saatOneri && FormDenetimi.denetle(h).isEmpty()) {
            saatVurgusu = true
            saatiGoster++
            odakYoneticisi.clearFocus()
        } else {
            kaydet()
        }
    }

    // Kaydetmenin sonucu bu formun **şimdiki** hâline gelir: döndürmede kaydetmeyi başlatan kompozisyon gider, eski
    // geri çağrılar (eski gezinme nesnesi, kapanmış etkinlik) kullanılmaz. Belirteç depoda bilinmiyorsa (süreç yeniden
    // başladı) sonuç gelmeyecektir: form yeniden kaydedilebilir.
    val kaydedildiSon by rememberUpdatedState(onKaydedildi)
    val kapatSon by rememberUpdatedState(onKapat)
    val bekleyen = bekleyenKayit
    if (depo != null && bekleyen != null) {
        DisposableEffect(depo, bekleyen) {
            val birak = depo.sonucuDinle(bekleyen) { s ->
                bekleyenKayit = null
                when (s) {
                    is FormSonucu.Kaydedildi -> {
                        // v3 kapısı: ekler kayda yazılmadı; hazırlanan dosyalar bırakılmaz.
                        depo.ekleriSil(eklenenEkler)
                        eklenenEkler = emptyList()
                        kaydedildiSon(s)
                        kapatSon()
                    }
                    is FormSonucu.Sorunlu -> {
                        if (!s.dilimTanindi) hali = hali?.copy(dilimTanindi = false)
                        sorunlar = listOf(s.sorun)
                        paneliAc(sorunlar)
                    }
                }
            }
            if (birak == null) bekleyenKayit = null
            onDispose { birak?.invoke() }
        }
    }

    val h = hali
    val cizim = h?.cizim ?: CizimOnerisi.GENEL
    val takimRengi = varsayilanLevhaRengi(cizim)
    val takim = Sahne.levha(takimRengi)
    // Sistem çubuklarının simge rengi formun takımına uysun (SahneKok): değişince bildirilir.
    val takimBildir by rememberUpdatedState(onTakimRengi)
    SideEffect { takimBildir(takimRengi) }
    val hareket = Sahne.hareket
    // Boş fiş (DEFTER.md §6.6): zemin kâğıt + doku, yazı mürekkep; öneri değişince zemin artık renk değiştirmez.
    val zemin = Sahne.defter.kagit
    val yazi = Sahne.defter.murekkep
    val renkler = FormRenkleri(zemin, yazi, takim)
    fun sorunu(vararg a: FormAlani) = sorunlar.firstOrNull { it.alan in a }?.mesaj

    CompositionLocalProvider(
        LocalFormRenkleri provides renkler,
        LocalSahneMetinStili provides LocalSahneMetinStili.current.copy(color = yazi),
    ) {
        Column(
            modifier
                .fillMaxSize()
                .kagitDokusu()
                .semantics { this[FormCizimiAnahtari] = cizim }
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                val alan = maxHeight
                // Öneri plakası genişliğin %56'sı (DEFTER.md §6.6).
                val yanPay = maxWidth * 0.22f
                // Klavye açılınca sahne küçülür ama kalır: başlık yazılırken çizim görünsün.
                val sahneBoyu by animateDpAsState((alan * 0.36f).coerceIn(150.dp, 320.dp), hareket.oturma(), label = "sahneBoyu")
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    Box(Modifier.fillMaxWidth().height(sahneBoyu)) {
                        val kapak = h?.v3?.kapak?.takeIf { v3Acik }
                        FormSahnesi(
                            cizim = cizim,
                            takim = takim,
                            kapak = kapak,
                            ekGorseli = ekGorseli,
                            ilkGiris = acilisOynasin,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = 58.dp, bottom = 6.dp, start = if (kapak != null) 16.dp else yanPay, end = if (kapak != null) 16.dp else yanPay),
                        )
                        if (istek.kip != FormIstegi.Kip.YENI) {
                            Metin(
                                if (istek.kip == FormIstegi.Kip.RET) "Düzelt ve yeniden ekle" else "Düzenle",
                                stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight.SemiBold),
                                renk = yazi,
                                modifier = Modifier.align(Alignment.TopStart).padding(start = 18.dp, top = 24.dp).semantics { heading() },
                            )
                        }
                        YuvarlakDugme(
                            Simgeler.Kapat,
                            aciklama = "Vazgeç",
                            onClick = onKapat,
                            modifier = Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 10.dp),
                        )
                    }
                    when {
                        bulunamadi != null -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            FormSorunMetni(bulunamadi)
                        }
                        h == null -> Unit
                        else -> FormGovdesi(
                            h = h,
                            istek = istek,
                            bugun = bugun,
                            simdi = simdi,
                            cihazDilimi = cihazDilimi,
                            sorunlar = sorunlar,
                            sorunu = ::sorunu,
                            acikPanel = acikPanel,
                            panelSec = { p -> acikPanelAdi = if (acikPanel == p) null else p.name },
                            onizleme = onizleme?.takeIf { it.first == govde }?.second,
                            acilisOynasin = acilisOynasin,
                            sallanma = sallanma,
                            baslikOdagi = baslikOdagi,
                            v3Acik = v3Acik,
                            ekGorseli = ekGorseli,
                            fotografSecici = fotografSecici,
                            fotografHazirlaniyor = fotografHazirlaniyor,
                            fotograflarSecildi = { uriler ->
                                if (depo != null && uriler.isNotEmpty()) {
                                    fotografHazirlaniyor = true
                                    depo.fotograflariHazirla(uriler) { ekler, sorun ->
                                        fotografHazirlaniyor = false
                                        eklenenEkler = eklenenEkler + ekler.map { it.ekId }
                                        degistir { var v = it; ekler.forEach { e -> v = v.v3Eylem(V3Eylemi.FotografEkle(e)) }; v }
                                        if (sorun != null) sorunlar = sorunlar + sorun
                                    }
                                }
                            },
                            ekCikar = { id ->
                                degistir { it.v3Eylem(V3Eylemi.FotografCikar(id)) }
                                if (id in eklenenEkler) {
                                    depo?.ekleriSil(listOf(id))
                                    eklenenEkler = eklenenEkler - id
                                }
                            },
                            degistir = ::degistir,
                            klavyedenKaydet = ::klavyedenKaydet,
                            saatVurgusu = saatVurgusu,
                            zamanYeri = zamanYeri,
                        )
                    }
                }
            }
            AltDugmeler(h, istek, bulunamadi != null, mesgul, onKapat = onKapat, kaydet = ::kaydet)
        }
    }
}

/** Formun satırları; açılışta sırayla 30 dp aşağıdan gelir (SAHNE.md §5.11). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FormGovdesi(
    h: FormHali,
    istek: FormIstegi,
    bugun: LocalDate,
    simdi: () -> LocalTime,
    cihazDilimi: String,
    sorunlar: List<FormSorunu>,
    sorunu: (Array<out FormAlani>) -> String?,
    acikPanel: FormPaneli?,
    panelSec: (FormPaneli) -> Unit,
    onizleme: HatirlatmaOnizlemesi?,
    acilisOynasin: Boolean,
    sallanma: Int,
    baslikOdagi: FocusRequester,
    v3Acik: Boolean,
    ekGorseli: EkGorseliYuvasi,
    fotografSecici: FotografSeciciYuvasi,
    fotografHazirlaniyor: Boolean,
    fotograflarSecildi: (List<String>) -> Unit,
    ekCikar: (String) -> Unit,
    degistir: (Array<out FormAlani>, (FormHali) -> FormHali) -> Unit,
    klavyedenKaydet: () -> Unit,
    saatVurgusu: Boolean,
    zamanYeri: BringIntoViewRequester,
) {
    val r = LocalFormRenkleri.current
    fun s(vararg a: FormAlani) = sorunu(a)
    fun d(vararg a: FormAlani): ((FormHali) -> FormHali) -> Unit = { f -> degistir(a, f) }
    var sira = 0
    Column(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Durum şeridi: ret nedeni, silinmiş ya da taslak kayıt.
        val serit = when {
            h.meta.retIslem != null -> "${h.meta.retIslem} Eren servisine gönderilemedi. ${h.meta.retNedeni.orEmpty()} Düzeltip kaydedince yeniden gönderilir."
            h.meta.silindi -> "Bu kayıt silindi; düzenlemek için önce geri yükle."
            h.meta.taslak -> "Asistan önerisi: onaylanana dek hatırlatma kurulmaz."
            else -> null
        }
        if (serit != null) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .kademeliGiris(sira++, acilisOynasin)
                    .clip(KagitKose)
                    .kagitDokusu(Sahne.defter.kagitKart, doku = 0.5f)
                    .border(1.dp, Sahne.defter.cizgi, KagitKose)
                    .padding(14.dp),
            ) { FormSorunMetni(serit, soluk = h.meta.retIslem == null) }
        }

        Column(Modifier.kademeliGiris(sira++, acilisOynasin), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FormEtiketi("Ne yapacaksın?", Modifier.semantics { heading() })
            BaslikAlani(h, s(FormAlani.BASLIK), sallanma, baslikOdagi, d(FormAlani.BASLIK), klavyedenKaydet)
            FormSorunMetni(s(FormAlani.BASLIK) ?: FormDenetimi.sayac(h), soluk = s(FormAlani.BASLIK) == null)
        }

        AnimatedVisibility(
            visible = istek.kip == FormIstegi.Kip.YENI && h.form.baslik.isBlank(),
            enter = fadeIn(Sahne.hareket.solma()) + expandVertically(Sahne.hareket.oturma()),
            exit = fadeOut(Sahne.hareket.solma(160)) + shrinkVertically(Sahne.hareket.oturma()),
            modifier = Modifier.kademeliGiris(sira++, acilisOynasin),
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ORNEK_BASLIKLAR.forEachIndexed { i, o ->
                    FormHapi(o, secili = false, secimli = false, etiket = true, modifier = Modifier.belirme(i), onClick = {
                        degistir(arrayOf(FormAlani.BASLIK)) { it.baslikVer(o).oneriyiGuncelle() }
                    })
                }
            }
        }

        FormZamani(
            hali = h,
            bugun = bugun,
            simdi = simdi,
            degistir = d(FormAlani.ZAMAN, FormAlani.DILIM, FormAlani.TEKRAR),
            sorun = s(FormAlani.ZAMAN, FormAlani.DILIM, FormAlani.TEKRAR),
            modifier = Modifier.bringIntoViewRequester(zamanYeri).kademeliGiris(sira++, acilisOynasin),
            saatVurgusu = saatVurgusu,
        )
        DilimSatiri(h, cihazDilimi, s(FormAlani.DILIM)) { z -> degistir(arrayOf(FormAlani.DILIM)) { it.dilimVer(z) } }

        val paneller = FormPaneli.entries.filter { !it.v3 || v3Acik }
        Column(Modifier.kademeliGiris(sira++, acilisOynasin), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SecenekHaplari(
                paneller = paneller,
                acik = acikPanel,
                ozet = { panelOzeti(it, h, bugun) },
                sorunlu = { p -> sorunlar.any { it.alan in p.alanlar() } },
                onSec = panelSec,
            )
            PanelAlani(acikPanel) { p ->
                when (p) {
                    FormPaneli.TUR -> TurPaneli(h, d(FormAlani.TUR))
                    FormPaneli.HATIRLATMA -> HatirlatmaPaneli(h, bugun, onizleme, s(FormAlani.HATIRLATMA), d(FormAlani.HATIRLATMA))
                    FormPaneli.TEKRAR -> TekrarPaneli(h, d(FormAlani.TEKRAR, FormAlani.ZAMAN))
                    FormPaneli.NOT -> NotPaneli(h, s(FormAlani.ACIKLAMA), d(FormAlani.ACIKLAMA))
                    FormPaneli.CIZIM -> CizimPaneli(h, d())
                    FormPaneli.FOTOGRAF -> {
                        val ac = fotografSecici(dev.eren.ajanda.ekran.sahne.veri.FormV3.EK_ADET - h.v3.ekler.size, fotograflarSecildi)
                        FotografPaneli(h, ekGorseli, ac, fotografHazirlaniyor, d(), ekCikar)
                    }
                    FormPaneli.BAGLANTI -> BaglantiPaneli(h, d())
                    FormPaneli.YER -> YerPaneli(h, d())
                }
            }
        }
        FormSorunMetni(s(FormAlani.GENEL, FormAlani.TUR))
    }
}

/**
 * Başlık alanı (DEFTER.md §6.6): zeminsiz, Besley `yeniGiris` `murekkep`, altında 1.5 dp defter satırı; ipucu "Yaz ya da
 * aşağıdan seç" `kursun` %60. Mantıken tek
 * satır: klavyenin "Bitti"si ve Enter [kaydet]'i çağırır (§8.6), görünüşte kaydırır. [kaydet] formun klavye yoludur
 * (`klavyedenKaydet`): formdaki saat dokunulmamış bir öneriyse kaydetmez, saati gösterir (§3.8). TalkBack: "Başlık", sorun
 * varsa hata olarak.
 */
@Composable
private fun BaslikAlani(
    h: FormHali,
    sorun: String?,
    sallanma: Int,
    odak: FocusRequester,
    degistir: ((FormHali) -> FormHali) -> Unit,
    kaydet: () -> Unit,
) {
    val r = LocalFormRenkleri.current
    Column(Modifier.sallanma(sallanma)) {
        Box(Modifier.fillMaxWidth().heightIn(min = 52.dp), contentAlignment = Alignment.CenterStart) {
            if (h.form.baslik.isEmpty()) {
                Metin("Yaz ya da aşağıdan seç", stil = Sahne.yazi.yeniGiris, renk = Sahne.defter.kursun.copy(alpha = 0.6f), satirSiniri = 1)
            }
            BasicTextField(
                value = h.form.baslik,
                onValueChange = { s ->
                    if ('\n' in s) {
                        degistir { it.baslikVer(s.replace("\n", "")) }
                        kaydet()
                    } else {
                        degistir { it.baslikVer(s) }
                    }
                },
                textStyle = Sahne.yazi.yeniGiris.copy(color = r.yazi),
                cursorBrush = SolidColor(r.yazi),
                maxLines = 3,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { kaydet() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(odak)
                    .semantics {
                        contentDescription = "Başlık"
                        if (sorun != null) error(sorun)
                    },
            )
        }
        FormCizgi(1.5.dp)
    }
}

/**
 * Ekrana yapışık alt düğme(ler): "Ekle" / "Kaydet" / "Düzelt ve gönder"; taslakta "Onayla" ve "Yalnız kaydet" (eski formun
 * tek dokunuşla kaydedip onaylaması). Üstünde zemine geçen kısa degrade, kayan içerik altından geçsin.
 */
@Composable
private fun AltDugmeler(h: FormHali?, istek: FormIstegi, bulunamadi: Boolean, mesgul: Boolean, onKapat: () -> Unit, kaydet: (Boolean) -> Unit) {
    val r = LocalFormRenkleri.current
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(14.dp).background(Brush.verticalGradient(listOf(r.zemin.copy(alpha = 0f), r.zemin))))
        Column(
            Modifier.fillMaxWidth().kagitDokusu().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            when {
                bulunamadi -> FormBuyukDugme("Kapat", onKapat)
                h == null -> FormBuyukDugme("Ekle", {}, etkin = false)
                h.meta.taslak && istek.kip == FormIstegi.Kip.DUZENLE && !h.meta.silindi -> {
                    FormBuyukDugme(if (mesgul) "Kaydediliyor…" else "Onayla", { kaydet(true) }, mesgul = mesgul)
                    FormBuyukDugme("Yalnız kaydet", { kaydet(false) }, mesgul = mesgul, dolu = false)
                }
                else -> FormBuyukDugme(
                    when {
                        mesgul -> "Kaydediliyor…"
                        // Önerilen saat dokunulmadan duruyorsa düğme onu söyler: saat fark edilmeden kaydedilmez.
                        istek.kip == FormIstegi.Kip.YENI -> FormMetinleri.ekle(h)
                        istek.kip == FormIstegi.Kip.RET -> "Düzelt ve gönder"
                        else -> "Kaydet"
                    },
                    { kaydet(false) },
                    etkin = !h.meta.silindi,
                    mesgul = mesgul,
                )
            }
        }
    }
}
