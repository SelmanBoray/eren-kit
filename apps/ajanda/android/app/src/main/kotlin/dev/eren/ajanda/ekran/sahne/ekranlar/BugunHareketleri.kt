package dev.eren.ajanda.ekran.sahne.ekranlar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import dev.eren.ajanda.ekran.sahne.bilesen.Boyama
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.veri.BugunKaydi
import dev.eren.ajanda.ekran.sahne.veri.KayitIslemleri
import dev.eren.ajanda.ekran.sahne.veri.LevhaHali
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Bir kaydın sürmekte olan hareketi. */
enum class Surec { TAMAMLANIYOR, ONAYLANIYOR, VAZGECILIYOR }

/**
 * Kayıt ekranlarının (Bugün, Takvim, Tarihsizler) durum değiştiren hareketleri (SAHNE.md §5.2, §5.4, §5.5).
 *
 * **Eylem harekete bağlı değildir.** Çekirdek çağrısı dokunuş anında gider; hareket yalnız görüntüdür. Ekran
 * arka plana geçince Compose kare saatini durdurur ve hareket askıda kalır: eylem hareketin sonunu bekleseydi
 * telefonu kilitleyen kullanıcının tamamladığı iş çekirdekte açık kalır, süreç ölünce de kaybolurdu. Hareket
 * sürerken ekran, hareketin başladığı andaki modeli gösterir ([dondur]); yeni model (iş Bitenler'e indi, öneri
 * boyandı, taslak silindi) hareket de çekirdek de bitince gelir. O arada kayıt dokunmaya kapalıdır ([surec]).
 * "Hareketi azalt"ta ([SahneHareket.azalt]) hareket yoktur; model çekirdek bitince gelir (§6). İşlem yapan depo
 * yoksa (vitrin) hareket oynar, veri değişmez.
 *
 * Durum anahtarı kaydın [BugunKaydi.anahtar]'ıdır; değerler Compose durumu (çizim okur).
 *
 * Ekranda depo başına tek nesne yaşar ([rememberBugunHareketleri]); hareket ayarı ve titreşim değişince
 * yalnız bu alanlar güncellenir. Ayar değişince yeni nesne kurulsaydı kilitler ([surec]) boşalır ve aynı levhaya
 * ikinci dokunuş çift tamamlama ya da çift onay olurdu.
 */
@Stable
class BugunHareketleri internal constructor(
    private val kapsam: CoroutineScope,
    hareket: SahneHareket,
    private val depo: KayitIslemleri?,
    titresim: HapticFeedback,
) {
    /** "Hareketi azalt" ayarı; her işlemin başında okunur (süren hareket kendi kararıyla biter). */
    internal var hareket: SahneHareket = hareket

    internal var titresim: HapticFeedback = titresim

    /** Sürmekte olan süreçler (kilit). */
    val surec = mutableStateMapOf<String, Surec>()

    /**
     * Tamamlama: kartın başlığının üstüne çekilen el çizimi çizginin ilerlemesi (0..1, DEFTER.md §7.1 adım 2; eski
     * adı "yıkama bandı").
     */
    val yikama = mutableStateMapOf<String, Float>()

    /**
     * Eski vektör köpüğünün patlaması. Kartlar gravüre geçince köpük kalmadı (DEFTER.md §7.1: aşama 2'de ölür); bu
     * sınıf artık yazmaz, hep boştur. Takvim hâlâ okuduğu için alan durur.
     */
    val patlama = mutableStateMapOf<String, Float>()

    /** Onay: mürekkeple geçmenin ara değerleri (DEFTER.md §7.3) ve düğmelerin saydamlığı. */
    val boyama = mutableStateMapOf<String, Boyama>()
    val dugmeAlfa = mutableStateMapOf<String, Float>()

    /** Vazgeç: çıkış ilerlemesi (0..1: söner, küçülür, döner). */
    val cikis = mutableStateMapOf<String, Float>()

    /** Bitmemiş işlem sayısı (hareketi ya da çekirdek çağrısı sürüyor); sıfırdan büyükken ekran [donuk]'u gösterir. */
    private var acikIs by mutableIntStateOf(0)
    private var donuk: Any? by mutableStateOf(null)

    /**
     * İşlemi bitmiş ama ekranı hâlâ donuk modelde olan kayıtlar (yalnız ana iş parçacığında). Art arda iki işlemde
     * (A'ya dokun, 300 ms içinde B'ye) A biterken ekran B yüzünden eski modelde kalır; o modelde A işlem öncesi
     * hâlindedir (açık halka, öneri düğmeleri). A'nın kilidi ve hareketinin son hâli ekran canlı modele dönene dek
     * tutulur: A bitmiş görünür ve yeniden dokunulmaz (ikinci dokunuş Geri al'sız tostuyla B'nin geri alma tostunu
     * silerdi). Ekran canlıya dönünce hepsi birden silinir.
     */
    private val gosterimiBekleyen = ArrayList<String>()

    /** Ekranın en son gösterdiği model (yalnız ana iş parçacığında; çizimi tetiklemez). */
    private var sonGosterilen: Any? = null

    /**
     * Ekranın göstereceği model: bir işlemin hareketi ya da çekirdek çağrısı sürüyorsa işlemin başladığı andaki
     * model, değilse [canli]. Ekran her çizimde çağırır.
     */
    @Suppress("UNCHECKED_CAST")
    fun <M : Any> dondur(canli: M): M {
        val m = if (acikIs > 0) (donuk as? M ?: canli) else canli
        sonGosterilen = m
        return m
    }

    /** Bir işlem sürüyor (hareketi ya da çekirdek çağrısı bitmedi). */
    val suruyor: Boolean get() = acikIs > 0

    fun kilitli(anahtar: String) = anahtar in surec

    /** Daire dolu görünsün mü (tamamlama hareketi sürerken ekrandaki model henüz eski). */
    fun tamamGorunsun(k: BugunKaydi): Boolean = when (surec[k.anahtar]) {
        Surec.TAMAMLANIYOR -> k.hal != LevhaHali.BITTI
        else -> k.hal == LevhaHali.BITTI
    }

    private fun bitir(anahtar: String) {
        surec.remove(anahtar)
        yikama.remove(anahtar)
        patlama.remove(anahtar)
        boyama.remove(anahtar)
        dugmeAlfa.remove(anahtar)
        cikis.remove(anahtar)
    }

    /**
     * Tamamlar ya da yeniden açar; çekirdeğe hemen gider. [levha] (iş kartı; DEFTER.md §7.1 "Tamamlama"): (1) tik
     * dairenin içine `yazilis` ile çizilir (280 ms; dairenin kendisi çizer), aynı anda `CONFIRM`; (2) başlığın üstüne
     * el çizimi çizgi soldan sağa 240 ms ([yikama]); (3) 300 ms bekleme; sonra ekran yeni modele geçer ve kart
     * Bitenler'e iner. Satırda (çizgisi tikle birlikte gelir) 300 ms (§5.2). Hareket azaltılmışsa çizgi anında tam
     * (§7.4). Tamamlanamayan kayıtta (not; hangi günü olduğu belli olmayan tekrar) hiçbir şey yapmaz.
     */
    fun tamamla(k: BugunKaydi, tamam: Boolean = k.hal != LevhaHali.BITTI, levha: Boolean = false) {
        if (kilitli(k.anahtar) || !k.tamamlanabilir) return
        if (tamam) titresim.performHapticFeedback(HapticFeedbackType.Confirm)
        surec[k.anahtar] = Surec.TAMAMLANIYOR
        val gorunus: (suspend CoroutineScope.() -> Unit)? = when {
            !tamam -> null
            hareket.azalt -> {
                if (levha) yikama[k.anahtar] = 1f
                null
            }
            levha -> {
                {
                    launch {
                        Animatable(0f).animateTo(1f, tween(USTU_CIZGI_MS, delayMillis = TIK_MS, easing = SahneHareket.ACILIS)) { yikama[k.anahtar] = value }
                    }
                    delay((TIK_MS + USTU_CIZGI_MS + BEKLEME_MS).toLong())
                }
            }
            else -> {
                { delay(300) }
            }
        }
        yurut(listOf(k.anahtar), { depo?.tamamla(k, tamam, it) }, gorunus)
    }

    /**
     * Bir kez oynayan imza (§5.15) bu gösterimde oynasın mı: gün içinde bir kez (depo sayar). Depo yoksa
     * (vitrin) her gösterimde.
     */
    fun imzaOynasin(k: BugunKaydi): Boolean = depo?.imzaOynasin(k.anahtar) ?: true

    /**
     * Taslağı onaylar: çekirdeğe hemen; ekranda **mürekkeple geçme** (DEFTER.md §7.3): 120 ms hiçbir şey, sonra 600 ms
     * ([SahneHareket.murekkepleGecme]) boyunca gravürün mürekkep cephesi sol üstten sağ alta geçer, başlık kurşundan
     * mürekkebe döner, kâğıt aydıngerden karta geçer (kesikli kenar ilk üçte birde söner, kenar ve gölge gelir, "asistan
     * önerdi" notu kalkar); "Onayla"/"Vazgeç" 160 ms'de söner. Sonunda `CONFIRM` ve kart sıraya iner. Hareket
     * azaltılmışsa son hâl hemen gelir (cephe yok), `CONFIRM` hemen.
     */
    fun onayla(kayitlar: List<BugunKaydi>) {
        val bos = kayitlar.filterNot { kilitli(it.anahtar) }
        if (bos.isEmpty()) return
        bos.forEach { surec[it.anahtar] = Surec.ONAYLANIYOR }
        val idler = bos.map { it.kayitId }
        val cagir: (() -> Unit) -> Unit = { son -> if (idler.size == 1) depo?.onayla(idler.first(), son) else depo?.hepsiniOnayla(idler, son) }
        if (hareket.azalt) {
            titresim.performHapticFeedback(HapticFeedbackType.Confirm)
            bos.forEach { boyama[it.anahtar] = Boyama.BOYALI; dugmeAlfa[it.anahtar] = 0f }
            yurut(bos.map { it.anahtar }, cagir, null)
            return
        }
        val h = hareket
        yurut(bos.map { it.anahtar }, cagir) {
            for (k in bos) {
                val a = k.anahtar
                boyama[a] = Boyama.KARAKALEM
                launch {
                    Animatable(1f).animateTo(0f, tween(DUGME_SONME_MS, delayMillis = SahneHareket.MUREKKEPLE_GECME_GECIKMESI_MS)) { dugmeAlfa[a] = value }
                }
                launch {
                    Animatable(0f).animateTo(1f, h.murekkepleGecme()) { boyama[a] = Boyama(value, value, value) }
                }
            }
            delay((SahneHareket.MUREKKEPLE_GECME_GECIKMESI_MS + SahneHareket.MUREKKEPLE_GECME_MS).toLong())
            titresim.performHapticFeedback(HapticFeedbackType.Confirm)
        }
    }

    /** Öneriden vazgeç (§5.5): çekirdeğe hemen; levha 260 ms'de söner, küçülür, döner. */
    fun vazgec(k: BugunKaydi) {
        if (kilitli(k.anahtar)) return
        surec[k.anahtar] = Surec.VAZGECILIYOR
        if (hareket.azalt) {
            cikis[k.anahtar] = 1f
            yurut(listOf(k.anahtar), { depo?.vazgec(k.kayitId, it) }, null)
            return
        }
        yurut(listOf(k.anahtar), { depo?.vazgec(k.kayitId, it) }) {
            Animatable(0f).animateTo(1f, tween(260, easing = FastOutLinearInEasing)) { cikis[k.anahtar] = value }
        }
    }

    /**
     * İşlemi yürütür: çekirdek çağrısı ([cagri]) **hemen**, [gorunus] (varsa) aynı anda. İkisi de bitince işlem
     * biter; başka işlem sürmüyorsa ekran canlı modele döner, kilit açılır ve hareketin ara değerleri silinir.
     * Başka işlem sürüyorsa ekran donuk modelde kalır, bu işlemin kaydı da o ana dek kilitli ve hareketinin son
     * hâlinde kalır ([gosterimiBekleyen]). Ekran o arada bestecilikten çıkarsa hareket kesilir (`finally`);
     * çekirdek çağrısı zaten gitmiştir.
     */
    private fun yurut(anahtarlar: List<String>, cagri: (() -> Unit) -> Unit, gorunus: (suspend CoroutineScope.() -> Unit)?) {
        if (acikIs == 0) donuk = sonGosterilen
        acikIs++
        var kalan = 2
        val parcaBitti = {
            kalan--
            if (kalan == 0) {
                gosterimiBekleyen += anahtarlar
                acikIs--
                if (acikIs == 0) {
                    gosterimiBekleyen.forEach(::bitir)
                    gosterimiBekleyen.clear()
                    donuk = null
                }
            }
        }
        if (depo == null) {
            // Vitrin: veri yok; hareketin son hâli bir an görünür, sonra eski hâline döner.
            kapsam.launch {
                try {
                    delay(if (hareket.azalt) 0L else 400L)
                } finally {
                    parcaBitti()
                }
            }
        } else {
            cagri { parcaBitti() }
        }
        if (gorunus == null) {
            parcaBitti()
        } else {
            kapsam.launch {
                try {
                    coroutineScope { gorunus() }
                } finally {
                    parcaBitti()
                }
            }
        }
    }

    companion object {
        /** Tamamlamada tikin yazılışı (`yazilis`; dairenin kendisi çizer, burada yalnız bekleme). */
        const val TIK_MS = 280

        /** Başlığın üstü çizgisinin soldan sağa çekilişi. */
        const val USTU_CIZGI_MS = 240

        /** Çizgiden sonra, kart Bitenler'e inmeden önceki bekleme. */
        const val BEKLEME_MS = 300

        /** Onayda "Onayla"/"Vazgeç" düğmelerinin sönmesi. */
        const val DUGME_SONME_MS = 160
    }
}

@Composable
fun rememberBugunHareketleri(depo: KayitIslemleri?): BugunHareketleri {
    val kapsam = rememberCoroutineScope()
    val hareket = Sahne.hareket
    val titresim = LocalHapticFeedback.current
    val h = remember(depo) { BugunHareketleri(kapsam, hareket, depo, titresim) }
    SideEffect {
        h.hareket = hareket
        h.titresim = titresim
    }
    return h
}
