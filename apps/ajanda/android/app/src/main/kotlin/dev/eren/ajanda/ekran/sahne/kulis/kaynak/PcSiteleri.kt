package dev.eren.ajanda.ekran.sahne.kulis.kaynak

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Window
import android.view.WindowManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.eren.ajanda.ekran.sahne.kagit.MetinBaglantisi
import dev.eren.ajanda.ekran.sahne.kulis.KulisBolumBasligi
import dev.eren.ajanda.ekran.sahne.kulis.KulisYuvaBaglami
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.kulisRenk
import dev.eren.ajanda.gozlem.AramaMotoru
import dev.eren.ajanda.gozlem.PcAramasi
import dev.eren.ajanda.gozlem.PcKanalDurumu
import dev.eren.ajanda.gozlem.PcKanalOzeti
import dev.eren.ajanda.gozlem.PcZiyareti
import dev.eren.ajanda.gozlem.TurkceMetin
import dev.eren.ajanda.gozlem.UzakKayit
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

/*
 * Bilgisayarda açılan siteler ve yapılan aramalar, bir gün için (EZBER.md §3.4, §8.7; GOZLEM.md "Siteler ve
 * aramalar"). Kulis'te Repertuvar'dan sonra, aynı yuvada durur (`KulisVarsayilanYuvalari`); veri telefondaki PC
 * defterindendir.
 *
 * Söz: liste yalnız söylenir (alan adı ve ziyaret sayısı), nitelenmez; sitede geçen süre ölçülmediği için süre
 * yazılmaz. Bilinmeyen bilinmiyor kalır: anahtar kapalıyken "site yok" denmez, servis siteleri tanımıyorsa o söylenir.
 *
 * Aramalar uygulamanın en hassas verisidir: sayısı yazılır, metinleri yalnız kullanıcı "Aramaları göster" deyince
 * açılır (omuz üstünden bir bakış okumasın); açık hâl kaydedilmez, gün ya da veri değişince, bölüm yeniden kurulunca
 * ve uygulama arka plana geçince kapanır; açıkken pencere ekran görüntüsüne ve son uygulamalar önizlemesine kapalıdır
 * (`FLAG_SECURE`). Sorgu ekrandan başka yere (bildirim, pencere öğesi, gün anlatısı, asistan) gitmez.
 * Ekranda sorgu yön ve denetim karakterlerinden arındırılır ([PcSiteMetni.sorgu]); alan adı şemanın ASCII biçimindedir
 * ve uluslararası ad `xn--` olarak kalır (benzer harfli taklit ad gerçek adın kılığına giremez).
 */

/** Siteler ve aramalar anahtarının ekrandaki hâli. */
enum class SiteDurumu {
    /** Okunuyor (bilgisayar kullanımı da açık). */
    ACIK,

    /** "Siteler ve aramalar" kapalı. */
    KAPALI,

    /** Siteler açık ama bilgisayar kullanımı kapalı: hiçbir şey okunmuyor. */
    KAYNAK_KAPALI,

    /** Anahtarın hâli henüz bilinmiyor (bilgisayar bildirmedi). */
    BILINMIYOR,

    /** Bilgisayardaki Eren servisi siteleri tanımıyor (eski sürüm). */
    DESTEKLENMIYOR,
}

@Immutable
data class SiteSatiri(val alan: String, val ziyaret: Long)

/** [anMs] telefon saatinde. */
@Immutable
class AramaSatiri(val anMs: Long, val motor: AramaMotoru, val sorgu: String) {
    override fun equals(other: Any?) = other is AramaSatiri && other.anMs == anMs && other.motor == motor && other.sorgu == sorgu
    override fun hashCode() = (anMs.hashCode() * 31 + motor.hashCode()) * 31 + sorgu.hashCode()
    override fun toString() = "AramaSatiri(anMs=$anMs, motor=$motor, sorgu=<${sorgu.length}>)"
}

/** Bir günün siteleri (ziyaret sayısına göre azalan) ve aramaları (zamana göre). */
@Immutable
data class PcSiteGunu(val durum: SiteDurumu, val siteler: List<SiteSatiri>, val aramalar: List<AramaSatiri>) {
    val ziyaret: Long get() = siteler.sumOf { it.ziyaret }
    val bos: Boolean get() = siteler.isEmpty() && aramalar.isEmpty()
}

/** Saf hesap. */
object PcSiteHesabi {
    /**
     * Anahtarın ekrandaki hâli; bölüm hiç çizilmeyecekse `null` (eşleşme yok, servis kanalı tanımıyor ya da bilgisayar
     * kullanımı hiç açılmadı: bunları Kaynaklar'daki satır söyler). Veri varsa bölüm yine çizilir ([gun]).
     */
    fun durum(d: PcKanalDurumu): SiteDurumu? = when {
        d.ozet == PcKanalOzeti.ESLESMEDI || d.ozet == PcKanalOzeti.SERVIS_ESKI -> null
        d.sitelerDestekli == false -> SiteDurumu.DESTEKLENMIYOR
        d.pcAcik != true -> if (d.pcSiteler == true) SiteDurumu.KAYNAK_KAPALI else null
        d.pcSiteler == true -> SiteDurumu.ACIK
        d.pcSiteler == false -> SiteDurumu.KAPALI
        else -> SiteDurumu.BILINMIYOR
    }

    /**
     * [kayitlar] PC saatindedir; [farkMs] (`PcKanalDurumu.etkinSaatFarkiMs`) çıkarılınca telefon saatine döner. Günün
     * `[basMs, sonMs)` (telefon saati) aralığında **başlayan** ziyaret ve arama sayılır. [durum] `null` ve veri yoksa
     * `null` (bölüm yok); veri var ama durum bilinmiyorsa [SiteDurumu.BILINMIYOR].
     */
    fun gun(kayitlar: List<UzakKayit>, basMs: Long, sonMs: Long, farkMs: Long, durum: SiteDurumu?): PcSiteGunu? {
        val adet = HashMap<String, Long>()
        val aramalar = ArrayList<AramaSatiri>()
        for (k in kayitlar) {
            val an = k.anMs - farkMs
            if (an < basMs || an >= sonMs) continue
            when (k) {
                is PcZiyareti -> adet[k.alan] = (adet[k.alan] ?: 0L) + k.adet
                is PcAramasi -> aramalar += AramaSatiri(an, k.motorTuru, k.sorgu)
                else -> {}
            }
        }
        val siteler = adet.map { (a, n) -> SiteSatiri(a, n) }.sortedWith(compareBy({ -it.ziyaret }, { it.alan }))
        val g = PcSiteGunu(durum ?: SiteDurumu.BILINMIYOR, siteler, aramalar.sortedBy { it.anMs })
        return if (durum == null && g.bos) null else g
    }
}

/** Bölümün metinleri ("bilgisayar", "Eren servisi"; D6). */
object PcSiteMetni {
    const val BASLIK = "Bilgisayarda siteler ve aramalar"
    const val ACIKLAMA = "Siteler ve aramalar: tarayıcı geçmişinden site adları ve arama sorguları. Sayfa adresi ve başlığı saklanmaz."
    const val NOT = "Sitede geçen süre ölçülmez; başka cihazdan eşitlenen geçmiş ve gizli pencere sayılmaz."
    const val KAPALI = "Siteler ve aramalar kapalı; bilgisayar tarayıcı geçmişini okumuyor."
    const val KAYNAK_KAPALI = "Bilgisayar kullanımı kapalı; siteler de okunmuyor."
    const val BILINMIYOR = "Siteler ve aramaların açık olup olmadığı henüz bilinmiyor; bilgisayara ilk bağlantıda öğrenilir."
    const val DESTEKLENMIYOR = "Bilgisayardaki Eren servisi siteleri ve aramaları henüz tanımıyor; servis güncellenince açılabilir."
    const val BOS = "Bu gün için bilgisayardan site kaydı gelmedi."
    const val BOS_BUGUN = "Bugün için henüz bilgisayardan site kaydı gelmedi; tarayıcı geçmişi 15 dakikada bir okunur."
    const val AC = "Siteleri ve aramaları aç"
    const val KAPAT = "Siteleri ve aramaları kapat"
    const val GOSTER = "Aramaları göster"
    const val GIZLE = "Aramaları gizle"
    const val ILK_SITE = 8

    // Toplam Int'i aşabilir (kayıt başına 100 000): Long olarak yazılır.
    fun ozet(site: Int, ziyaret: Long): String = "${TurkceMetin.sayi(site)} site, ${TurkceMetin.sayi(ziyaret)} ziyaret."
    fun ziyaret(n: Long): String = "${TurkceMetin.sayi(n)} ziyaret"
    fun aramaSayisi(n: Int): String = "${TurkceMetin.sayi(n)} arama."
    fun hepsi(n: Int): String = "Bütün siteler ($n)"

    /** Alan adı ekranda yalnız şemanın karakterleriyle (bozuk defter satırına karşı ikinci kat). */
    fun alan(a: String): String = a.filter { it in 'a'..'z' || it in '0'..'9' || it == '.' || it == '-' }.take(253)

    /**
     * Sorgunun ekran hâli: denetim, biçim (yön işaretleri), satır ayırıcı ve yalnız kalmış vekil karakterler boşluk olur,
     * boşluklar sadeleşir, bir harfin üstündeki birleşen işaretler [AZAMI_ISARET]'te kesilir (yığılan işaret satırın
     * dışına taşıp komşu satırların üstüne çizilirdi), en çok [AZAMI_SORGU] birim.
     */
    fun sorgu(s: String): String {
        val sb = StringBuilder()
        var i = 0
        var isaret = 0
        while (i < s.length) {
            val c = s[i]
            val tur = Character.getType(c).toByte()
            val yigilan = tur == Character.NON_SPACING_MARK || tur == Character.ENCLOSING_MARK
            when {
                Character.isHighSurrogate(c) && i + 1 < s.length && Character.isLowSurrogate(s[i + 1]) -> {
                    val cp = s.codePointAt(i)
                    val t = Character.getType(cp).toByte()
                    val isaretMi = t == Character.NON_SPACING_MARK || t == Character.ENCLOSING_MARK
                    when {
                        t == Character.FORMAT || t == Character.PRIVATE_USE || t == Character.UNASSIGNED -> sb.append(' ')
                        isaretMi && isaret >= AZAMI_ISARET -> {}
                        else -> sb.appendCodePoint(cp)
                    }
                    isaret = if (isaretMi) isaret + 1 else 0
                    i++
                }
                Character.isSurrogate(c) || tur == Character.CONTROL || tur == Character.FORMAT || tur == Character.LINE_SEPARATOR ||
                    tur == Character.PARAGRAPH_SEPARATOR || Character.isWhitespace(c) || Character.isSpaceChar(c) -> {
                    sb.append(' ')
                    isaret = 0
                }
                yigilan -> {
                    if (isaret < AZAMI_ISARET) sb.append(c)
                    isaret++
                }
                else -> {
                    sb.append(c)
                    isaret = 0
                }
            }
            i++
        }
        val sade = sb.toString().trim().replace(Regex(" {2,}"), " ")
        return if (sade.length <= AZAMI_SORGU) sade else sade.take(AZAMI_SORGU - 1).trimEnd() + "…"
    }

    const val AZAMI_SORGU = 120

    /** Bir harfin üstüne yığılabilecek en çok birleşen işaret (fazlası atılır; Türkçe ve Hint yazısı 2'yi aşmaz). */
    const val AZAMI_ISARET = 2

    fun aramaBasi(a: AramaSatiri, dilim: ZoneId): String {
        val z = Instant.ofEpochMilli(a.anMs).atZone(dilim)
        return "%02d:%02d · %s".format(z.hour, z.minute, a.motor.ad)
    }
}

const val PC_SITELERI_ETIKETI = "kulis_pc_siteleri"
const val PC_ARAMALARI_GOSTER_ETIKETI = "kulis_pc_aramalari_goster"
const val PC_SITELERI_HEPSI_ETIKETI = "kulis_pc_siteleri_hepsi"
const val PC_SITELERI_ANAHTAR_ETIKETI = "kulis_pc_siteleri_anahtar"

/** Kulis yuvası: günün siteleri ve aramaları. Kapı vermiyorsa (test, eşleşme yok) hiçbir şey çizmez. */
@Composable
fun PcSiteleriBolumu(baglam: KulisYuvaBaglami) {
    val kapi = LocalKaynakKapisi.current ?: return
    val tarih = baglam.gun.tarih
    var yenile by remember { mutableIntStateOf(0) }
    val gun by produceState<PcSiteGunu?>(null, kapi, tarih, yenile) { value = kapi.pcSiteGunu(tarih) }
    val g = gun ?: return
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(40.dp))
        PcSiteleriIcerik(g, baglam.gun.bugunMu, ZoneId.systemDefault(), anahtar = { acik ->
            scope.launch {
                kapi.pcSitelerAyarla(acik)
                yenile++
            }
        })
    }
}

/**
 * Çizildiği sürece etkinliğin penceresine `FLAG_SECURE` koyar (ekran görüntüsü, ekran kaydı ve son uygulamalar
 * önizlemesi boş kalır). Aynı pencerede birden çok açık liste olabilir (komşu günler; Ezber sayfasında açılan arama
 * sözcüğü de bunu kullanır): bayrak sonuncusu kalkınca kalkar.
 */
@Composable
internal fun EkranGoruntusuKapali() {
    val gorunum = LocalView.current
    DisposableEffect(gorunum) {
        val pencere = gorunum.context.etkinlik()?.window
        if (pencere != null) {
            val n = GUVENLI_PENCERELER[pencere] ?: 0
            GUVENLI_PENCERELER[pencere] = n + 1
            if (n == 0) pencere.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            if (pencere != null) {
                val n = (GUVENLI_PENCERELER[pencere] ?: 1) - 1
                if (n <= 0) {
                    GUVENLI_PENCERELER.remove(pencere)
                    pencere.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    GUVENLI_PENCERELER[pencere] = n
                }
            }
        }
    }
}

/** Pencere başına açık arama listesi sayısı (yalnız ana iş parçacığında; pencere gidince kendiliğinden düşer). */
private val GUVENLI_PENCERELER = java.util.WeakHashMap<Window, Int>()

private tailrec fun Context.etkinlik(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.etkinlik()
    else -> null
}

/** Bölümün içeriği (saf girdiden; görüntü testleri bunu çizer). [anahtar] `null` ise bağlantı yok. */
@Composable
fun PcSiteleriIcerik(g: PcSiteGunu, bugun: Boolean, dilim: ZoneId, anahtar: ((Boolean) -> Unit)?, modifier: Modifier = Modifier) {
    val r = Sahne.kulisRenk
    val y = Sahne.kulisYazi
    // Gün ya da veri değişince açık arama listesi kapanır; kaydedilmez (süreç ölümü, yapılandırma değişimi kapatır).
    val aramaHali = remember(g) { mutableStateOf(false) }
    var aramalarAcik by aramaHali
    var hepsi by remember(g) { mutableStateOf(false) }
    // Uygulama arka plana geçince kapanır: dönüşte sorgular kendiliğinden ekranda olmaz.
    val yasam = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(yasam, aramaHali) {
        val gozcu = LifecycleEventObserver { _, olay -> if (olay == Lifecycle.Event.ON_STOP) aramaHali.value = false }
        yasam.addObserver(gozcu)
        onDispose { yasam.removeObserver(gozcu) }
    }
    // Açıkken pencere ekran görüntüsüne ve son uygulamalar önizlemesine kapalıdır.
    if (aramalarAcik) EkranGoruntusuKapali()
    Column(modifier.fillMaxWidth().testTag(PC_SITELERI_ETIKETI)) {
        KulisBolumBasligi(PcSiteMetni.BASLIK)
        val durumSozu = when (g.durum) {
            SiteDurumu.ACIK -> if (g.siteler.isEmpty()) (if (bugun) PcSiteMetni.BOS_BUGUN else PcSiteMetni.BOS) else null
            SiteDurumu.KAPALI -> PcSiteMetni.KAPALI
            SiteDurumu.KAYNAK_KAPALI -> PcSiteMetni.KAYNAK_KAPALI
            SiteDurumu.BILINMIYOR -> PcSiteMetni.BILINMIYOR
            SiteDurumu.DESTEKLENMIYOR -> PcSiteMetni.DESTEKLENMIYOR
        }
        durumSozu?.let {
            Metin(it, stil = y.govde, renk = r.kursun)
            Spacer(Modifier.height(8.dp))
        }
        if (g.siteler.isNotEmpty()) {
            Metin(PcSiteMetni.ozet(g.siteler.size, g.ziyaret), stil = y.govde, renk = r.murekkep)
            Spacer(Modifier.height(6.dp))
            val gorunen = if (hepsi) g.siteler else g.siteler.take(PcSiteMetni.ILK_SITE)
            for (s in gorunen) {
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Metin(PcSiteMetni.alan(s.alan), Modifier.weight(1f), stil = y.satirAd, renk = r.murekkep)
                    Metin(PcSiteMetni.ziyaret(s.ziyaret), stil = y.kucuk, renk = r.kursun)
                }
            }
            if (!hepsi && g.siteler.size > PcSiteMetni.ILK_SITE) {
                MetinBaglantisi(PcSiteMetni.hepsi(g.siteler.size), { hepsi = true }, Modifier.testTag(PC_SITELERI_HEPSI_ETIKETI), renk = r.murekkep)
            }
        }
        if (g.aramalar.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Metin(PcSiteMetni.aramaSayisi(g.aramalar.size), stil = y.govde, renk = r.murekkep)
            if (aramalarAcik) {
                for (a in g.aramalar) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Metin(PcSiteMetni.aramaBasi(a, dilim), stil = y.kucuk, renk = r.kursun)
                        Metin(PcSiteMetni.sorgu(a.sorgu), stil = y.satirAd, renk = r.murekkep)
                    }
                }
            }
            MetinBaglantisi(
                if (aramalarAcik) PcSiteMetni.GIZLE else PcSiteMetni.GOSTER,
                { aramalarAcik = !aramalarAcik },
                Modifier.testTag(PC_ARAMALARI_GOSTER_ETIKETI),
                renk = r.murekkep,
            )
        }
        if (!g.bos) {
            Spacer(Modifier.height(8.dp))
            Metin(PcSiteMetni.NOT, stil = y.kucuk, renk = r.kursun)
        }
        val ac = anahtar
        if (ac != null && (g.durum == SiteDurumu.KAPALI || g.durum == SiteDurumu.ACIK)) {
            Spacer(Modifier.height(8.dp))
            if (g.durum == SiteDurumu.KAPALI) Metin(PcSiteMetni.ACIKLAMA, stil = y.kucuk, renk = r.kursun)
            val acilacak = g.durum == SiteDurumu.KAPALI
            MetinBaglantisi(
                if (acilacak) PcSiteMetni.AC else PcSiteMetni.KAPAT,
                { ac(acilacak) },
                Modifier.testTag(PC_SITELERI_ANAHTAR_ETIKETI),
                renk = r.murekkep,
            )
        }
    }
}
