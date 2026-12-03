package dev.eren.ajanda.ekran.sahne.ekranlar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.Stable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.DurumGostergesi
import dev.eren.ajanda.ekran.HatirlatmaUyarilari
import dev.eren.ajanda.ekran.sahne.bilesen.AraBaslik
import dev.eren.ajanda.ekran.sahne.bilesen.BitenHapi
import dev.eren.ajanda.ekran.sahne.bilesen.BosGunGravuru
import dev.eren.ajanda.ekran.sahne.bilesen.bitisSaati
import dev.eren.ajanda.ekran.sahne.bilesen.DurumTonu
import dev.eren.ajanda.ekran.sahne.bilesen.GecisKarti
import dev.eren.ajanda.ekran.sahne.bilesen.GecisPenceresi
import dev.eren.ajanda.ekran.sahne.bilesen.HataNotu
import dev.eren.ajanda.ekran.sahne.bilesen.IkincilDugme
import dev.eren.ajanda.ekran.sahne.bilesen.KagitKart
import dev.eren.ajanda.ekran.sahne.bilesen.KalanKarti
import dev.eren.ajanda.ekran.sahne.bilesen.KocanKenari
import dev.eren.ajanda.ekran.sahne.bilesen.NotKagidi
import dev.eren.ajanda.ekran.sahne.bilesen.TostAlani
import dev.eren.ajanda.ekran.sahne.bilesen.TostDurumu
import dev.eren.ajanda.ekran.sahne.bilesen.YuvarlakDugme
import dev.eren.ajanda.ekran.sahne.bilesen.gravurYuvasiOnbellekli
import dev.eren.ajanda.ekran.sahne.bilesen.kagitKaymasi
import dev.eren.ajanda.ekran.sahne.bilesen.kartKenari
import dev.eren.ajanda.ekran.sahne.isik.GunSeridi
import dev.eren.ajanda.ekran.sahne.kulis.KOCAN_TAM_EN
import dev.eren.ajanda.ekran.sahne.isik.Isik
import dev.eren.ajanda.ekran.sahne.isik.IsikSahnesi
import dev.eren.ajanda.ekran.sahne.isik.SeritNoktasi
import dev.eren.ajanda.ekran.sahne.isik.seritNoktalari
import dev.eren.ajanda.ekran.sahne.perde.GunuKapatDugmesi
import dev.eren.ajanda.ekran.sahne.spot.SpotDeposu
import dev.eren.ajanda.ekran.sahne.spot.SpotModeli
import dev.eren.ajanda.ekran.sahne.spot.SpotSahnesi
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.Simgeler
import dev.eren.ajanda.ekran.sahne.veri.BugunDeposu
import dev.eren.ajanda.ekran.sahne.veri.BugunKaydi
import dev.eren.ajanda.ekran.sahne.veri.BugunModeli
import dev.eren.ajanda.ekran.sahne.veri.GecisGosterimi
import dev.eren.ajanda.ekran.sahne.veri.GecisKaynagi
import dev.eren.ajanda.ekran.sahne.veri.LevhaHali
import dev.eren.ajanda.ekran.sahne.veri.MozaikPlani
import dev.eren.ajanda.ekran.sahne.veri.YogunGun
import java.time.LocalDate

/**
 * Etkinliğe ait işler (başka etkinlik açmak, izin istemek). Bugün ekranı bunları yalnız çağırır.
 */
class BugunEylemleri(
    /** PC eşleştirme ekranı. */
    val eslestir: () -> Unit = {},
    /** Hatırlatma sorununun çözümü (izin iste, ayarı aç, "anladım"). */
    val hatirlatmaCoz: (HatirlatmaUyarilari.Uyari) -> Unit = {},
    /** Gönderilemeyen değişikliği düzeltip yeniden ekleme (SahneKok Sahne formuna bağlar). */
    val retDuzelt: (String) -> Unit = {},
)

/**
 * Bugün sekmesi (SAHNE.md §3.2–3.4, §5.1–5.5, §9): eski "Tarihliler" listesinin yerini alır.
 *
 * Yukarıdan aşağı: baş (tarih, PC göstergesi, ayarlar; gün cümlesi), bağlantı geçişinin kartı, durum şeritleri
 * (eşleşme yok, hatırlatma sorunu, gönderilemeyenler), önceki günlerden kalanlar, taslaklar ve günün mozaiği,
 * bitenler, yaklaşan günler. Altta tost (geri alma).
 *
 * Bağlantı geçişi (AYARLAR.md §6; [dev.eren.ajanda.ekran.sahne.veri.GecisDeposu]): koparma ve eşleşmeyi kaldırma
 * kart, `DEPO_DEGISTI` pencere. Kaynağı etkinliğin bağlamından bağlanır (yalnız `SahneEtkinligi` içinde); kart ya da
 * pencere ekranda çizildikten sonra depo uygulamanın işaretini yazar.
 *
 * [depo] `null` ise yer tutucu örneklerle çizilir (iskelet testleri); işlemler veriyi değiştirmez.
 *
 * Sahnenin günü ([dev.eren.ajanda.ekran.sahne.SahneSaati]; üçü de `SahneKok`'tan, aynı saatten):
 * - [isik]: başın altında gün şeridi (gök madalyonu ve saat cetveli, DEFTER.md §6.2). Zemin renklenmez, kart gölgesi
 *   sabittir. [Isik.Notr]: şerit çizilmez.
 * - [onGunuKapat]: akşam (perde açılabilirken) verilir; davet gün şeridinin gece yarısı ucunun altında durur.
 * - [spot], [spotVakti]: gündüz, günün verisi okunmuş ve gün yoğun değilken ışık kendiliğinden yanmayı dener (boş an
 *   kuralı depoda); yanarsa kartı mozaiğin (ya da boş günün) altında durur, günün işlerinin önüne geçmez.
 * - [kulisKocani]: Kulis'e giriş koçanı (KULIS.md §4 G2), başta göstergenin solunda; `tam` yer varsa doğrudur.
 *   `null`: koçan yok (Kulis bağlı değil; eski görüntüler).
 * - [onKulis]: liste en üstteyken aşağı çekip bırakmak Kulis'i açar (§4 G3, [KulisCekmesi]); `null`: çekme yok.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BugunEkrani(
    depo: BugunDeposu?,
    bugun: LocalDate,
    onKayit: (BugunKaydi) -> Unit,
    onAyarlar: () -> Unit,
    modifier: Modifier = Modifier,
    eylemler: BugunEylemleri = BugunEylemleri(),
    isik: Isik = Isik.Notr,
    onGunuKapat: (() -> Unit)? = null,
    spot: SpotDeposu? = null,
    spotVakti: Boolean = false,
    kulisKocani: (@Composable (tam: Boolean) -> Unit)? = null,
    onKulis: (() -> Unit)? = null,
) {
    val modelDurumu: State<BugunModeli> = depo?.model?.collectAsState() ?: remember(bugun) { mutableStateOf(vitrinModeli(bugun)) }
    val hareket = Sahne.hareket
    val hareketler = rememberBugunHareketleri(depo)
    // Bir işlemin hareketi sürerken ekran işlemin başladığı andaki modeli gösterir; çekirdek çağrısı çoktan gitti.
    val model = hareketler.dondur(modelDurumu.value)
    val tost = remember { TostDurumu() }

    // Depodan gelen tostlar (işlem sonucu, hata). Süresini depo tutar: ekran yeniden kurulunca (döndürme,
    // ayrıntıdan dönüş) tost kalan süresiyle döner; süresi dolan ya da eylemi kullanılan yeniden çıkmaz.
    if (depo != null) {
        val istek by depo.tost.collectAsState()
        val erisim = LocalAccessibilityManager.current
        LaunchedEffect(istek) {
            val t = istek ?: return@LaunchedEffect
            val g = t.geriAlma
            val sure = depo.tostSuresi(t.no) { TostDurumu.sure(g != null, erisim) } ?: return@LaunchedEffect
            tost.goster(
                t.mesaj, eylem = if (g != null) "Geri al" else null, hata = t.hata, sure = sure,
                onKalan = { depo.tostKalani(t.no, it) },
            ) { depo.tostuGeriAl(t) }
        }
    }

    // Bağlantı geçişi: kaynak etkinliğin bağlamından bir kez bağlanır (çekirdeğe girmez; ilk bağlanışta arkada okur).
    val gecis: GecisGosterimi? = depo?.gecis?.gecis?.collectAsState()?.value
    if (depo != null) {
        val baglam = LocalContext.current
        LaunchedEffect(depo, baglam) {
            if (!depo.gecis.bagli) GecisKaynagi.etkinliktenKur(baglam)?.let { depo.gecis.kaynakBagla(it) }
        }
    }
    val gecisKarti = gecis?.takeIf { !it.pencere }

    // Açılış hareketi yalnız soğuk açılışta ve ekran başına bir kez (§5.1 [A]): baş ve mozaik ilk kuruluşta
    // tüketir; kaydırıp ekrandan çıkan öğe dönünce, ekran dönünce yeniden oynamaz.
    val acilis = rememberSaveable(saver = AcilisHareketi.Saklayici) {
        (depo != null && !depo.acilisOynadi && hareket.uzamsal).let { AcilisHareketi(bas = it, mozaik = it) }
    }
    if (model.yuklendi && depo != null) SideEffect { depo.acilisOynadi = true }

    // Yoğun gün (§9): eşikte sıkışır, iki altına inince açılır.
    val yaziOlcegi = LocalDensity.current.fontScale
    var yogunKarari by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val yogun = if (model.yuklendi) YogunGun.karar(yogunKarari, model.yogunlukSayisi, yaziOlcegi > 1.3f) else false
    if (model.yuklendi && yogun != yogunKarari) SideEffect { yogunKarari = yogun }
    val parcalar = remember(model.acikler, model.taslaklar, yogun, yaziOlcegi) {
        MozaikPlani.kur(model.acikler, model.taslaklar, yogun, tekSutun = yaziOlcegi >= 1.5f)
    }

    var durumAcik by rememberSaveable { mutableStateOf(false) }
    var bitenlerAcik by rememberSaveable { mutableStateOf(false) }

    // Spot: kendiliğinden yanma yalnız gündüz, gün okunmuş ve yoğun değilken; kart yalnız ışık bir şey gösterirken.
    // Gün değişince yeniden denenir (dünkü durum depoda atılır). Kullanıcının elindeki kart (`sabit`: kabulün onayı
    // ve "Geri al", geri almanın onayı, oradan sürdürülen tur) ise koşulsuz kalır: taşınan iş günü yoğun yapsa ya da
    // akşam olsa da kullanıcı bastığı düğmenin sonucunu görür.
    val spotModeli = spot?.model?.collectAsState()?.value
    val spotKendiliginden = spot != null && spotVakti && model.yuklendi && !model.gunOkunamadi && !yogun
    if (spot != null) {
        LaunchedEffect(spot, spotKendiliginden, model.bugun) { if (spotKendiliginden) spot.uyandir() }
    }
    val spotKarti = spotModeli?.takeIf { it.sabit || (spotKendiliginden && it !is SpotModeli.Gizli) }
    val gunNoktalari = remember(model.acikler, model.bitenler) { seritNoktalari(model.acikler + model.bitenler) }

    val cekme = rememberKulisCekmesi(onKulis)
    IsikSahnesi(isik, modifier.fillMaxSize().kulisCekmesi(cekme)) {
        LazyColumn(
            Modifier.fillMaxSize(),
            state = rememberLazyListState(),
            contentPadding = sayfaPayi(),
            verticalArrangement = Arrangement.spacedBy(Sahne.olcu.aralik),
        ) {
            item(key = "bas") {
                BugunBasi(
                    model, acilis.tuket(AcilisHareketi.Parca.BAS), onAyarlar, onDurum = { durumAcik = true },
                    isik = isik, noktalar = gunNoktalari, onGunuKapat = onGunuKapat, kulisKocani = kulisKocani,
                )
            }
            if (gecisKarti != null && depo != null) {
                item(key = "gecis:${gecisKarti.tsMs}") {
                    GecisKarti(
                        gecisKarti.metin.baslik,
                        gecisKarti.metin.satirlar,
                        onTamam = { depo.gecis.kapat(gecisKarti) },
                        onCizildi = { depo.gecis.ekrandaGosterildi(gecisKarti) },
                        modifier = ogeHareketi(),
                    )
                }
            }
            durumSeritleri(model, eylemler, onDurum = { durumAcik = true })
            if (model.kalanlar.isNotEmpty()) {
                item(key = "kalanlar") { Kalanlar(model.kalanlar, hareketler, onKayit, ogeHareketi()) }
            }
            if (model.yuklendi) {
                if (model.gunOkunamadi) {
                    item(key = "okunamadi") { GunOkunamadi({ depo?.yenile() }, ogeHareketi()) }
                } else if (parcalar.isEmpty()) {
                    item(key = "bos") { BosGunGravuru(ogeHareketi()) }
                } else {
                    item(key = "mozaik") {
                        BugunMozaik(parcalar, model.siradaki, hareketler, acilis.tuket(AcilisHareketi.Parca.MOZAIK), onKayit, ogeHareketi())
                    }
                }
            }
            if (spotKarti != null && spot != null) {
                item(key = "spot") {
                    SpotSahnesi(
                        spotKarti,
                        onKabul = spot::bugunAl, onGec = spot::gec, onGeriAl = spot::geriAl,
                        onKapat = spot::kapat, onBirTurDaha = spot::birTurDaha,
                        modifier = ogeHareketi(),
                    )
                }
            }
            if (model.bitenler.isNotEmpty()) {
                item(key = "bitenler-baslik") {
                    BolumBasligi(
                        "Bitenler",
                        sayi = model.bitenler.size,
                        dugme = if (model.bitenleriGizle) "Göster" else "Gizle",
                        onDugme = { depo?.bitenleriGizle(!model.bitenleriGizle) },
                        modifier = ogeHareketi(),
                    )
                }
                if (!model.bitenleriGizle) {
                    item(key = "bitenler") {
                        Bitenler(model.bitenler, yogun && !bitenlerAcik, { bitenlerAcik = true }, hareketler, onKayit, ogeHareketi())
                    }
                }
            }
            for (g in model.yaklasanlar) {
                item(key = "g:${g.anahtar}") { AraBaslik(g.baslik, ogeHareketi()) }
                items(g.kayitlar, key = { "y:${g.anahtar}:${it.anahtar}" }) { k ->
                    BugunSatiri(k, hareketler, onKayit, ogeHareketi())
                }
            }
            item(key = "son") { Spacer(Modifier.height(1.dp)) }
        }
        // Tost alt çubuğun 10 dp üstünde (DEFTER.md §6.12): çubuğun alt payı + boyu + 10 dp.
        val olcu = Sahne.olcu
        TostAlani(
            tost,
            Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 16.dp, end = 16.dp, bottom = olcu.cubukAltPayi + olcu.cubukYuksekligi + TOST_CUBUK_ARASI),
        )
        KulisCekmeKagidi(cekme)
    }

    if (durumAcik) {
        BugunDurumPenceresi(model, depo, eylemler, onKapat = { durumAcik = false })
    }

    // Mutlaka görülmesi gereken geçiş (DEPO_DEGISTI): pencere; işaretlendiyse (döndürme) giriş hareketi oynamaz.
    val gecisPenceresi = gecis?.takeIf { it.pencere }
    if (gecisPenceresi != null && depo != null) {
        key(gecisPenceresi.tsMs) {
            GecisPenceresi(
                gecisPenceresi.metin.baslik,
                gecisPenceresi.metin.satirlar,
                girisOynasin = !gecisPenceresi.isaretlendi,
                onTamam = { depo.gecis.kapat(gecisPenceresi) },
                onCizildi = { depo.gecis.ekrandaGosterildi(gecisPenceresi) },
            )
        }
    }
}

/**
 * Açılış hareketi (§5.1) ekran başına bir kez. Baş ve mozaik LazyColumn öğesidir: kaydırınca ekrandan çıkan
 * öğe atılır, dönünce baştan kurulur. Karar öğenin içinde hatırlansaydı her dönüşte açılış yeniden oynardı;
 * burada her parça ilk kuruluşunda kararı alır ve tüketir. Ekran dönünce de korunur (kaydedilir).
 */
@Stable
internal class AcilisHareketi(bas: Boolean, mozaik: Boolean, isik: Boolean = bas) {
    /** [ISIK]: eskiden göğün yanması; gök kalktı, kayıt biçimi (üç değer) değişmesin diye parça durur. */
    enum class Parca { BAS, MOZAIK, ISIK }

    private val bekleyen = BooleanArray(3).also { it[0] = bas; it[1] = mozaik; it[2] = isik }

    /** Bu parça açılışı oynasın mı: ilk kuruluşta bekleyen karar; sonraki kuruluşlarda hep `false`. */
    @Composable
    fun tuket(p: Parca): Boolean {
        val oyna = remember { bekleyen[p.ordinal] }
        SideEffect { bekleyen[p.ordinal] = false }
        return oyna
    }

    companion object {
        val Saklayici: Saver<AcilisHareketi, List<Boolean>> = Saver(
            save = { listOf(it.bekleyen[0], it.bekleyen[1], it.bekleyen[2]) },
            restore = { AcilisHareketi(it[0], it[1], it.getOrElse(2) { false }) },
        )
    }
}

/**
 * Liste öğesinin yer değiştirme, giriş ve çıkış hareketi (§5.3). Hareket azaltılmışsa hiçbiri: öğe yeni
 * yerinde belirir (§6).
 */
@Composable
private fun LazyItemScope.ogeHareketi(): Modifier {
    val h = Sahne.hareket
    return if (h.azalt) {
        Modifier.animateItem(fadeInSpec = null, placementSpec = null, fadeOutSpec = null)
    } else {
        Modifier.animateItem(fadeInSpec = h.solma(220), placementSpec = h.oturma(), fadeOutSpec = h.solma(160))
    }
}

/**
 * Baş (§3.2): tarih satırı, PC göstergesi ve ayarlar; gün cümlesi; alt satır; ışık bağlıysa gün şeridi (akşam ucunda
 * perdenin daveti). Açılışta aşağıdan gelir.
 */
@Composable
private fun BugunBasi(
    model: BugunModeli,
    acilis: Boolean,
    onAyarlar: () -> Unit,
    onDurum: () -> Unit,
    isik: Isik,
    noktalar: List<SeritNoktasi>,
    onGunuKapat: (() -> Unit)?,
    kulisKocani: (@Composable (tam: Boolean) -> Unit)? = null,
) {
    val hareket = Sahne.hareket
    val d = LocalDensity.current
    val giris = remember { Animatable(if (acilis) 0f else 1f) }
    LaunchedEffect(Unit) { if (giris.value < 1f) giris.animateTo(1f, hareket.yumusak(460)) }
    // Gün cümlesi değişince (sıradaki iş değişti) yeniden belirir (§5.3): 0.3 → 1, 400 ms doğrusal.
    val cumleAlfa = remember { Animatable(1f) }
    val ilkCumle = remember { arrayOf<String?>(null) }
    LaunchedEffect(model.cumle) {
        val onceki = ilkCumle[0]
        ilkCumle[0] = model.cumle
        if (onceki != null && onceki.isNotEmpty() && onceki != model.cumle && !hareket.azalt) {
            cumleAlfa.snapTo(0.3f)
            cumleAlfa.animateTo(1f, tween(400, easing = LinearEasing))
        }
    }
    val g = model.durum.gosterge
    Column(
        Modifier
            .padding(start = 2.dp, end = 2.dp, top = 4.dp, bottom = 8.dp)
            .graphicsLayer {
                alpha = giris.value
                translationY = (1f - giris.value) * with(d) { 18.dp.toPx() }
            },
    ) {
        val d = Sahne.defter
        if (kulisKocani == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Metin(model.tarih, stil = Sahne.yazi.etiket, renk = d.kursun, modifier = Modifier.weight(1f), satirSiniri = 2)
                BaglantiDurumu(g.kisa, g.ton.sahne(), onClick = onDurum, modifier = Modifier.padding(start = 8.dp))
                YuvarlakDugme(Simgeler.Ayar, aciklama = "Ayarlar", onClick = onAyarlar, modifier = Modifier.padding(start = 4.dp))
            }
        } else {
            BasSatiri(
                tarih = { Metin(model.tarih, stil = Sahne.yazi.etiket, renk = d.kursun, satirSiniri = 2) },
                kocan = kulisKocani,
                sag = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BaglantiDurumu(g.kisa, g.ton.sahne(), onClick = onDurum)
                        YuvarlakDugme(Simgeler.Ayar, aciklama = "Ayarlar", onClick = onAyarlar, modifier = Modifier.padding(start = 4.dp))
                    }
                },
            )
        }
        if (model.cumle.isNotEmpty()) {
            Metin(
                model.cumle,
                stil = Sahne.yazi.gunBasligi,
                renk = d.murekkep,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .graphicsLayer { alpha = cumleAlfa.value }
                    .semantics { heading() },
            )
        }
        if (model.alt.isNotEmpty()) {
            Metin(model.alt, stil = Sahne.yazi.govde, renk = d.kursun, modifier = Modifier.padding(top = 10.dp))
        }
        // Işık yoksa şerit hiç çizilmez; akşamın daveti yine de başta kalır.
        if (isik.notr) {
            onGunuKapat?.let { GunuKapatDugmesi(it, Modifier.padding(top = 6.dp)) }
        } else {
            GunSeridi(
                isik, Modifier.padding(top = 16.dp), noktalar = noktalar, acilis = acilis,
                son = onGunuKapat?.let { f -> { GunuKapatDugmesi(f) } },
            )
        }
    }
}

/**
 * Baş satırı, kulis koçanıyla (KULIS.md §4 G2): solda tarih, sağda PC göstergesi ve ayarlar, koçan göstergenin hemen
 * solunda. Tarih tek satırda sığarken koçan tam boy (104 dp, "Kulis" yazılı) sığıyorsa tam, sığmıyorsa dar (yalnız
 * delikli kenar ve mini halka): dar telefonda tarih iki satıra kırılıp göstergeyle yarışmasın.
 */
@Composable
private fun BasSatiri(tarih: @Composable () -> Unit, kocan: @Composable (tam: Boolean) -> Unit, sag: @Composable () -> Unit) {
    SubcomposeLayout { k ->
        val bosluk = 8.dp.roundToPx()
        val serbest = k.copy(minWidth = 0, minHeight = 0)
        val sagP = subcompose("sag", sag).map { it.measure(serbest) }
        val sagG = sagP.maxOfOrNull { it.width } ?: 0
        val tarihM = subcompose("tarih", tarih)
        val tarihDogal = tarihM.maxOfOrNull { it.maxIntrinsicWidth(Constraints.Infinity) } ?: 0
        val kalan = k.maxWidth - sagG - 2 * bosluk
        val tam = kalan - tarihDogal >= KOCAN_TAM_EN.roundToPx()
        val kocanP = subcompose("kocan") { kocan(tam) }.map { it.measure(serbest) }
        val kocanG = kocanP.maxOfOrNull { it.width } ?: 0
        val tarihP = tarihM.map { it.measure(serbest.copy(maxWidth = (kalan - kocanG).coerceAtLeast(0))) }
        val h = maxOf(sagP.maxOfOrNull { it.height } ?: 0, kocanP.maxOfOrNull { it.height } ?: 0, tarihP.maxOfOrNull { it.height } ?: 0)
        layout(k.maxWidth, h) {
            tarihP.forEach { it.place(0, (h - it.height) / 2) }
            val sagX = k.maxWidth - sagG
            sagP.forEach { it.place(sagX, (h - it.height) / 2) }
            kocanP.forEach { it.place(sagX - bosluk - kocanG, (h - it.height) / 2) }
        }
    }
}

internal fun DurumGostergesi.Ton.sahne(): DurumTonu = when (this) {
    DurumGostergesi.Ton.IYI -> DurumTonu.IYI
    DurumGostergesi.Ton.SURUYOR -> DurumTonu.SURUYOR
    DurumGostergesi.Ton.CEVRIMDISI -> DurumTonu.CEVRIMDISI
    DurumGostergesi.Ton.UYARI -> DurumTonu.UYARI
}

/**
 * Bağlantı durumu (DEFTER.md §6.1, §10.4): zeminsiz; solda 8 dp işaret (bağlı `murekkep` dolu, sürüyor `kursun` dolu,
 * çevrimdışı `kursun` halka, uyarı `kirmiziKalem` dolu), yanında kısa metin Ysabeau 14 sp `kursun` (uyarıda
 * `kirmiziKalem`). Dokunma alanı 48 dp; dokununca durum penceresi. TalkBack: "Eren servisi bağlantısı: <metin>",
 * eylem "Ayrıntı" (eski göstergeyle aynı).
 */
@Composable
private fun BaglantiDurumu(kisa: String, ton: DurumTonu, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val d = Sahne.defter
    Row(
        modifier
            .heightIn(min = Sahne.olcu.dokunma)
            .widthIn(max = 200.dp)
            .clip(Sahne.olcu.kose)
            .clickable(role = Role.Button, onClickLabel = "Ayrıntı", onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "Eren servisi bağlantısı: $kisa" }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        DurumIsareti(ton)
        Metin(
            kisa, stil = Sahne.yazi.levhaAlt,
            renk = if (ton == DurumTonu.UYARI) d.kirmiziKalem else d.kursun,
            satirSiniri = 1,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

/** 8 dp durum işareti: dolu nokta ya da (çevrimdışı) halka; renk tek başına anlam taşımaz (biçim + metin). */
@Composable
private fun DurumIsareti(ton: DurumTonu, modifier: Modifier = Modifier) {
    val d = Sahne.defter
    val renk = when (ton) {
        DurumTonu.IYI -> d.murekkep
        DurumTonu.SURUYOR, DurumTonu.CEVRIMDISI -> d.kursun
        DurumTonu.UYARI -> d.kirmiziKalem
    }
    Box(
        modifier
            .size(8.dp)
            .then(if (ton == DurumTonu.CEVRIMDISI) Modifier.border(1.5.dp, renk, CircleShape) else Modifier.background(renk, CircleShape)),
    )
}

/** Eski ana ekranın şeritleri: eşleşme yok, hatırlatma sorunu, gönderilemeyenler. */
private fun LazyListScope.durumSeritleri(model: BugunModeli, eylemler: BugunEylemleri, onDurum: () -> Unit) {
    if (!model.yuklendi) return
    val d = model.durum
    if (!d.eslesmeVar) {
        item(key = "serit-eslesme") {
            NotSeridi("Eren servisiyle eşleşmedi; kayıtlar yalnız bu telefonda.", "Eşleştir", DurumTonu.CEVRIMDISI, eylemler.eslestir, ogeHareketi())
        }
    }
    val h = d.hatirlatmaSeridi
    if (h != null && d.hatirlatmaSeritMetni != null) {
        item(key = "serit-hatirlatma") {
            NotSeridi(
                "Hatırlatmalar çalmayabilir: ${d.hatirlatmaSeritMetni}", h.dugme, DurumTonu.UYARI,
                { eylemler.hatirlatmaCoz(h) }, ogeHareketi(), onGovde = onDurum,
            )
        }
    }
    if (d.retler.isNotEmpty()) {
        item(key = "serit-ret") {
            NotSeridi("${d.retler.size} değişiklik Eren servisine gönderilemedi.", "Gör", DurumTonu.UYARI, onDurum, ogeHareketi(), onGovde = onDurum)
        }
    }
}

/**
 * Durum şeridi (DEFTER.md §6.1): sayfaya iliştirilmiş not kâğıdı ([NotKagidi], üst kenarı yırtık). Başında 8 dp durum
 * işareti (uyarıda `kirmiziKalem` nokta; uzun metin kırmızı okunmasın diye metin hep `murekkep`), eylem ikincil düğme.
 * Metne dokunmak [onGovde] (varsa). Yazı ölçeği ≥ 1.3'te düğme metnin altına iner (metin dar sütuna sıkışmasın).
 * TalkBack: metin bir düğüm ("Ayrıntı" eylemiyle), düğme "<düğme>: <metin>" (eski şeritle aynı).
 */
@Composable
private fun NotSeridi(
    metin: String,
    dugme: String,
    ton: DurumTonu,
    onDugme: () -> Unit,
    modifier: Modifier = Modifier,
    onGovde: (() -> Unit)? = null,
) {
    val d = Sahne.defter
    val alta = LocalDensity.current.fontScale >= 1.3f
    val govde: @Composable (Modifier) -> Unit = { m ->
        // Dokunulabilir gövde en az 48 dp (tek satırda da); satır dikeyde ortalanır, işaret ilk satırın hizasında kalır.
        Box(
            m
                .clip(Sahne.olcu.kose)
                .then(if (onGovde != null) Modifier.clickable(onClickLabel = "Ayrıntı", onClick = onGovde).heightIn(min = GOVDE_EN_AZ) else Modifier)
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DurumIsareti(ton, Modifier.padding(top = 7.dp))
                Metin(metin, stil = Sahne.yazi.etiket, renk = d.murekkep, modifier = Modifier.weight(1f))
            }
        }
    }
    val eylem: @Composable (Modifier) -> Unit = { m ->
        IkincilDugme(dugme, onClick = onDugme, renk = d.murekkep, boy = 40.dp, modifier = m.semantics { contentDescription = "$dugme: $metin" })
    }
    NotKagidi(modifier.fillMaxWidth(), kayma = remember(metin) { kagitKaymasi(metin) }) {
        if (alta) {
            govde(Modifier.fillMaxWidth())
            eylem(Modifier.align(Alignment.End))
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                govde(Modifier.weight(1f))
                eylem(Modifier)
            }
        }
    }
}

/** Durum şeridinin dokunulabilir gövdesinin en az boyu (DEFTER.md §10.3: dokunma hedefi ≥ 48 dp). */
private val GOVDE_EN_AZ = 48.dp

/** Önceki günlerden kalan açık işler: küçük kartların yatay şeridi; sayfa kenarına taşar. */
@Composable
private fun Kalanlar(kalanlar: List<BugunKaydi>, h: BugunHareketleri, onKayit: (BugunKaydi) -> Unit, modifier: Modifier = Modifier) {
    val kenar = Sahne.olcu.kenar
    // Tamamlanan kalan şeritte solmuş durur (sonda); başlık açık olanları sayar.
    val acik = kalanlar.count { it.hal == LevhaHali.ACIK }
    Column(modifier) {
        AraBaslik(if (acik <= 1) "Önceki günlerden kalan" else "Önceki günlerden kalan $acik iş", Modifier.padding(bottom = 0.dp))
        Row(
            Modifier
                .kenaraTas(kenar)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = kenar),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (k in kalanlar) {
                key(k.anahtar) {
                    KalanKarti(
                        baslik = k.baslik,
                        alt = k.zaman,
                        cizim = gravurYuvasiOnbellekli(k.cizim),
                        tamam = h.tamamGorunsun(k),
                        onAc = { onKayit(k) },
                        onTamamla = { t -> h.tamamla(k, t) },
                        kilitli = h.kilitli(k.anahtar),
                        aciklama = k.aciklama,
                        erisim = { tamamlaEylemi(k, h, levha = false) },
                    )
                }
            }
        }
    }
}

/** Satırı sayfa payının dışına, ekran kenarına kadar genişletir (yatay şerit kenardan kayar). */
private fun Modifier.kenaraTas(kenar: Dp): Modifier = layout { m, c ->
    val k = kenar.roundToPx()
    val w = if (c.hasBoundedWidth) c.maxWidth + 2 * k else c.maxWidth
    val p = m.measure(c.copy(minWidth = w, maxWidth = w))
    layout(c.maxWidth, p.height) { p.place(-k, 0) }
}

/**
 * Bölüm başlığı ve sağında metin bağlantısı ("Gizle"; DEFTER.md §4.2: Ysabeau 600 `murekkep`, 3 dp aşağıda 1 dp alt
 * çizgi). Dokunma alanı 48 dp; TalkBack eylemi "<bölüm>: <düğme>".
 */
@Composable
private fun BolumBasligi(ad: String, sayi: Int, dugme: String, onDugme: () -> Unit, modifier: Modifier = Modifier) {
    val renk = Sahne.defter.murekkep
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        AraBaslik("$ad · $sayi", Modifier.weight(1f))
        Box(
            Modifier
                .heightIn(min = Sahne.olcu.dokunma)
                .clip(Sahne.olcu.kose)
                .clickable(role = Role.Button, onClickLabel = "$ad: $dugme", onClick = onDugme)
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Metin(
                dugme,
                stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight.SemiBold),
                renk = renk,
                modifier = Modifier.drawBehind {
                    val k = 1.dp.toPx()
                    val y = size.height + 3.dp.toPx() - k / 2f
                    drawLine(renk, Offset(0f, y), Offset(size.width, y), strokeWidth = k)
                },
            )
        }
    }
}

/** Bitenler (DEFTER.md §5.5, SAHNE.md §9): koçanlar; yoğun günde 6'yı geçerse ilk 5 + "ve N iş daha" koçanı. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Bitenler(
    bitenler: List<BugunKaydi>,
    kisalt: Boolean,
    onHepsi: () -> Unit,
    h: BugunHareketleri,
    onKayit: (BugunKaydi) -> Unit,
    modifier: Modifier = Modifier,
) {
    val gorunen = if (kisalt && bitenler.size > YogunGun.BITEN_SINIRI) bitenler.take(YogunGun.BITEN_SINIRI - 1) else bitenler
    val gorulen = remember { HashSet<String>() }
    val ilk = remember { booleanArrayOf(true) }
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        gorunen.forEachIndexed { i, k ->
            key(k.anahtar) {
                BitenHapi(
                    ad = k.baslik,
                    onAc = { onKayit(k) },
                    modifier = Modifier.giris(if (!ilk[0] && k.anahtar !in gorulen) Giris.YENI else Giris.YOK, i),
                    aciklama = k.aciklama,
                    iptal = k.iptal,
                    saat = bitisSaati(k),
                    erisim = {
                        if (k.tamamlanabilir) {
                            customActions = listOf(CustomAccessibilityAction("Yeniden aç") { h.tamamla(k, false); true })
                        }
                    },
                )
            }
        }
        if (gorunen.size < bitenler.size) {
            BitenFazlasi(bitenler.size - gorunen.size, onHepsi)
        }
    }
    SideEffect {
        ilk[0] = false
        gorulen.clear()
        bitenler.mapTo(gorulen) { it.anahtar }
    }
}

/**
 * "ve N iş daha" (SAHNE.md §9): bitenlerin koçanıyla aynı kâğıt (DEFTER.md §5.5): 44 dp, sol kenarda 8 dp delikli
 * koçan kenarı, `kagitKart`, `golge1`; içinde tik yerine yalnız söz, `kursun`. Dokunma alanı 48 dp; dokununca hepsi.
 */
@Composable
private fun BitenFazlasi(n: Int, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = Sahne.olcu.dokunma)
            .clip(Sahne.olcu.kose)
            .clickable(role = Role.Button, onClickLabel = "Hepsini göster", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            KocanKenari(Modifier.width(KOCAN_KENARI).fillMaxHeight())
            KagitKart(
                kayma = remember { kagitKaymasi("bitenler-fazlasi") },
                golge = Sahne.olcu.golge1,
                kenar = kartKenari(),
                sekil = KOCAN_SEKLI,
            ) {
                Box(Modifier.heightIn(min = 44.dp).padding(start = 10.dp, end = 14.dp), contentAlignment = Alignment.Center) {
                    Metin("ve $n iş daha", stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight.SemiBold), renk = Sahne.defter.kursun)
                }
            }
        }
    }
}

private val KOCAN_KENARI = 8.dp
private val KOCAN_SEKLI = RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)

/** Tost ile alt çubuk arası (DEFTER.md §6.12). */
private val TOST_CUBUK_ARASI = 10.dp

/**
 * Bugünün takvim günü okunamadı (çekirdek hatası): "boş gün" gösterilmez. Gün cümlesi ve gösterge nedeni
 * söyler; burada yeniden deneme (DEFTER.md §6.13 hata notu: not kâğıdı, kırmızı kalem dikey çizgi, ikincil düğme).
 * Okuma düzelince (dakika sayacı, değişiklik, öne geliş) gün kendiliğinden gelir.
 */
@Composable
private fun GunOkunamadi(onYenidenDene: () -> Unit, modifier: Modifier = Modifier) {
    HataNotu(
        "Okuma düzelince bugünün işleri burada görünür.",
        modifier.fillMaxWidth(),
        eylem = "Yeniden dene",
        onEylem = onYenidenDene,
    )
}
