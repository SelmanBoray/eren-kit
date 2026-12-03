package dev.eren.ajanda.ekran.sahne.ezber

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.eren.ajanda.ekran.sahne.bilesen.TostDurumu
import dev.eren.ajanda.ezber.EzberDurumu
import dev.eren.ajanda.ezber.EzberSesi
import dev.eren.ajanda.ezber.Isaret
import dev.eren.ajanda.ezber.Madde
import dev.eren.ajanda.ezber.MaddeGrubu
import dev.eren.ajanda.ezber.MaddeTuru
import dev.eren.ajanda.ezber.UnutOzeti
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Sayfanın hâli (EZBER.md §8.8). */
sealed interface EzberSayfaHali {
    /** İlk okuma sürüyor (dosya; çoğu zaman bir karede biter). */
    data object Okunuyor : EzberSayfaHali

    /** Depo okunamadı. "Ezberi sil" yine erişilir. */
    data object Hata : EzberSayfaHali

    /**
     * Okundu. [hesaplaniyor]: arka planda hesap sürüyor (sayfa eldekini çizer); [hesapHatasi]: son hesap denemesi
     * başarısız oldu (eldeki kalır).
     */
    @Immutable
    data class Hazir(val durum: EzberDurumu, val hesaplaniyor: Boolean = false, val hesapHatasi: Boolean = false) : EzberSayfaHali
}

/** Açık pencere: geri dönüşsüz eylemlerin onayı ve ad düzeltme. */
sealed interface EzberPenceresi {
    @Immutable
    data class UnutOnayi(val madde: Madde, val ozet: UnutOzeti) : EzberPenceresi

    data object SilOnayi : EzberPenceresi

    @Immutable
    data class Duzelt(val madde: Madde) : EzberPenceresi
}

/**
 * Ezber sayfasının denetleyicisi: motorla konuşan tek yer. Okumalar ve eylemler [EzberKapisi.okumaBaglami]'nda, hesap
 * [EzberKapisi.hesapBaglami]'nda; sonuçlar [hal]'e yalnız daha yeni bir okumaysa yazılır (bkz. [EzberKapisi.oku]).
 * Eylemler sırayla yürür (bir eylemin okuması öbürünün yazımını beklemez, ama iki eylem iç içe geçmez).
 *
 * Geri alma (EZBER.md §2.5):
 * - "Doğru" kendisi geri alınır: ikinci dokunuş işareti kaldırır ([EzberMotoru.isaretiKaldir]).
 * - "Yanlış" madde gizlenir; tost "Bunu bir daha söylemeyeceğim." + "Geri al" ([EzberMotoru.isaretiKaldir]).
 * - "Düzelt" tost "Ad değişti." + "Geri al" (önceki ad: kullanıcınınsa o, değilse motorunki).
 * - Bölüm gizleme tost + "Geri al"; ayrıca sayfanın altında kalıcı "Geri getir" (gizli tür hesaba girmediği için geri
 *   getirince madde çıkmadıysa yeniden hesaplanır).
 * - "Unut" ve "Ezberi sil" geri alınamaz: önce onay penceresi (ne silineceği motorun sayılı cümlesiyle), sonra bilgi
 *   tostu.
 *
 * @param kapsam sayfanın ömrü (bileşimde `rememberCoroutineScope`).
 */
@Stable
class EzberDenetleyici(private val kapi: EzberKapisi, private val kapsam: CoroutineScope) : EzberEylemleri {
    var hal by mutableStateOf<EzberSayfaHali>(EzberSayfaHali.Okunuyor)
        private set
    var pencere by mutableStateOf<EzberPenceresi?>(null)
        private set

    /** Onaylanan silme sürüyor: pencerenin düğmeleri kilitli. */
    var mesgul by mutableStateOf(false)
        private set

    /** "Ezberi sil"den sonra, sayfa yeniden hesaplanana dek: silindi notu. */
    var silindi by mutableStateOf(false)
        private set
    val tost = TostDurumu()

    private var sonNo = 0L
    private val sira = Mutex()

    /** Sayfa açıldı: önce eldeki (hesaplamadan), sonra gerekiyorsa arka planda hesap ([EzberMotoru.gerekirseHesapla]). */
    fun ac() {
        kapsam.launch {
            if (hal is EzberSayfaHali.Hata) hal = EzberSayfaHali.Okunuyor
            val ilk = okuGuvenli() ?: run {
                hal = EzberSayfaHali.Hata
                return@launch
            }
            uygula(ilk, hesaplaniyor = true)
            runCatching { withContext(kapi.okumaBaglami) { kapi.bakildi() } }
            hesapla(zorla = false)
        }
    }

    /** "Yeniden dene" (hata ya da hesap hatası). */
    override fun yenidenDene() {
        if (hal is EzberSayfaHali.Hata) ac() else kapsam.launch { hesapla(zorla = true) }
    }

    /** "Doğru"; işaret zaten varsa kaldırır. */
    override fun dogru(m: Madde) = eylem {
        if (m.isaret == Isaret.DOGRU) kapi.motor.isaretiKaldir(m.anahtar) else kapi.motor.dogru(m.anahtar)
    }

    override fun yanlis(m: Madde) = eylem(
        sonra = {
            tost.goster(EzberSesi.YANLIS_TOSTU, eylem = EzberMetni.GERI_AL) { eylem { kapi.motor.isaretiKaldir(m.anahtar) } }
        },
    ) { kapi.motor.yanlis(m.anahtar) }

    override fun duzeltAc(m: Madde) {
        if (m.tur.duzeltilebilir) pencere = EzberPenceresi.Duzelt(m)
    }

    /** [ad] boşsa motorun adına döner. */
    fun duzelt(m: Madde, ad: String?) {
        pencere = null
        val onceki = if (m.isaret == Isaret.DUZELTILDI) m.nesneAdi else null
        var uygulandi = false
        eylem(
            sonra = {
                if (uygulandi) tost.goster(EzberMetni.AD_DEGISTI, eylem = EzberMetni.GERI_AL) { eylem { kapi.motor.duzelt(m.anahtar, onceki) } }
            },
        ) { uygulandi = kapi.motor.duzelt(m.anahtar, ad) }
    }

    /** "Unut"un onayı: önce motordan ne silineceği ([EzberMotoru.unutOnizle]), sonra pencere. */
    override fun unutIste(m: Madde) {
        kapsam.launch {
            sira.withLock {
                val ozet = runCatching { withContext(kapi.okumaBaglami) { kapi.motor.unutOnizle(m.anahtar) } }.getOrNull() ?: return@withLock
                pencere = EzberPenceresi.UnutOnayi(m, ozet)
            }
        }
    }

    fun unutOnayla() {
        val p = pencere as? EzberPenceresi.UnutOnayi ?: return
        if (mesgul) return
        mesgul = true
        var sonuc: UnutOzeti? = null
        eylem(
            sonra = {
                mesgul = false
                pencere = null
                sonuc?.let { tost.goster(it.metin) }
            },
        ) { sonuc = kapi.motor.unut(p.madde.anahtar) }
    }

    /** Bölüm başlığının "Gizle"si: grubun bütün türleri ([EzberMotoru.turuGizle]). */
    override fun grubuGizle(g: MaddeGrubu) {
        val turler = MaddeTuru.entries.filter { it.grup == g }
        val onceden = (hal as? EzberSayfaHali.Hazir)?.durum?.gizliTurler.orEmpty()
        val yeni = turler.filter { it !in onceden }
        eylem(
            sonra = { tost.goster(EzberMetni.grupGizlendi(g), eylem = EzberMetni.GERI_AL) { geriGetir(yeni) } },
        ) { for (t in yeni) kapi.motor.turuGizle(t, true) }
    }

    /** Sayfanın altındaki "Geri getir": bütün gizli türler. */
    override fun gizlileriGeriGetir() {
        val gizli = (hal as? EzberSayfaHali.Hazir)?.durum?.gizliTurler.orEmpty()
        geriGetir(gizli.toList())
    }

    private fun geriGetir(turler: List<MaddeTuru>) {
        if (turler.isEmpty()) return
        kapsam.launch {
            sira.withLock {
                val o = runCatching {
                    withContext(kapi.okumaBaglami) {
                        for (t in turler) kapi.motor.turuGizle(t, false)
                        kapi.oku()
                    }
                }.getOrNull() ?: return@withLock
                uygula(o)
            }
            // Gizliyken hesap olduysa tür hiç üretilmedi: madde ancak yeni hesapla döner.
            val d = (hal as? EzberSayfaHali.Hazir)?.durum ?: return@launch
            if (d.hesapMs != null && (d.maddeler + d.eskiler).none { it.tur in turler }) hesapla(zorla = true)
        }
    }

    override fun silIste() {
        pencere = EzberPenceresi.SilOnayi
    }

    fun silOnayla() {
        if (pencere != EzberPenceresi.SilOnayi || mesgul) return
        mesgul = true
        var tamam = false
        eylem(
            sonra = {
                mesgul = false
                pencere = null
                if (tamam) {
                    silindi = true
                    tost.goster(EzberMetni.EZBER_SILINDI)
                }
            },
        ) {
            kapi.ezberiSil()
            tamam = true
        }
    }

    fun pencereyiKapat() {
        if (!mesgul) pencere = null
    }

    // ---- iç -------------------------------------------------------------------------------------------------------

    /**
     * Bir eylem: [is_] okuma bağlamında, ardından okuma; sonuç [hal]'e, sonra [sonra] ana iş parçacığında. Hata
     * yutulur (sayfa eldekini gösterir); [sonra] yine çağrılır (pencere kapansın, düğmeler çözülsün).
     */
    private fun eylem(sonra: () -> Unit = {}, is_: () -> Unit) {
        kapsam.launch {
            sira.withLock {
                val o = runCatching {
                    withContext(kapi.okumaBaglami) {
                        is_()
                        kapi.oku()
                    }
                }.getOrNull()
                if (o != null) uygula(o)
                sonra()
            }
        }
    }

    private suspend fun okuGuvenli(): EzberKapisi.Okunan? = runCatching { withContext(kapi.okumaBaglami) { kapi.oku() } }.getOrNull()

    private suspend fun hesapla(zorla: Boolean) {
        (hal as? EzberSayfaHali.Hazir)?.let { hal = it.copy(hesaplaniyor = true, hesapHatasi = false) }
        val o = runCatching {
            withContext(kapi.hesapBaglami) {
                if (zorla) kapi.motor.hesapla() else kapi.motor.gerekirseHesapla()
            }
            withContext(kapi.okumaBaglami) { kapi.oku() }
        }
        val okunan = o.getOrNull()
        if (okunan != null) {
            if (okunan.durum.hesapMs != null) silindi = false
            uygula(okunan, hesaplaniyor = false)
        } else {
            (hal as? EzberSayfaHali.Hazir)?.let { hal = it.copy(hesaplaniyor = false, hesapHatasi = true) }
        }
    }

    private fun uygula(o: EzberKapisi.Okunan, hesaplaniyor: Boolean? = null) {
        val eski = hal as? EzberSayfaHali.Hazir
        val h = hesaplaniyor ?: eski?.hesaplaniyor ?: false
        if (o.no < sonNo) {
            // Daha yeni bir okuma çoktan yazıldı: yalnız hesap bayrağı güncellenir.
            if (eski != null && hesaplaniyor != null) hal = eski.copy(hesaplaniyor = h)
            return
        }
        sonNo = o.no
        hal = EzberSayfaHali.Hazir(o.durum, hesaplaniyor = h, hesapHatasi = eski?.hesapHatasi == true && hesaplaniyor == null)
    }
}
