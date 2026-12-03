package dev.eren.ajanda.ekran.sahne.bilesen

import android.os.Build
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.LocalTime
import kotlin.math.abs

/**
 * Mezuranın iç durumu ve fiziği. [konum] ibrenin altındaki dakikadır (kesirli); şerit onu çizer.
 *
 * Kim bildirir: yalnız kullanıcının yaptığı değişiklikler ([degisti]) dışarı bildirilir. Dışarıdan gelen
 * değer (form başka yoldan değiştirdi) şeridi kaydırır ama geri bildirilmez. Sürüklerken ve fırlatırken her
 * adım geçişi anında bildirilir (okuma ve form canlı kalır), hareket bitince son adım bir kez daha.
 * Klavye, TalkBack ve yazarak girişte hedef hemen bildirilir; şerit ardından yayla oraya kayar.
 *
 * Değerden ayrı ikinci bir haber vardır: [kullaniciDokundu]. Kullanıcının mezuraya yaptığı her harekette, değer
 * aynı kalsa da, bir kez çağrılır (şeride dokunma, sürüklemenin başı, klavye ve TalkBack adımı, yazarak onay). İlk
 * çizimde, dışarıdan gelen değerde ve yarım kalan basmada (üst kaydırma hareketi aldı) çağrılmaz. Formun önerdiği
 * saati "kullanıcı gördü ve bıraktı" diye sahiplendirmek içindir; [degisti] bunu söyleyemez, çünkü değer değişmedi.
 *
 * Fırlatma iki evrelidir: (1) hedef adıma tam varacak biçimde ayarlanmış üstel yavaşlama (parmağın hızıyla
 * başlar), (2) son yarım adımda yaylı oturma (çentiğe "tık" diye girer). "Hareketi azalt"ta momentum ve yay
 * yoktur: bırakılan yerin en yakın adımına anında oturur (parmağı izlemek azaltılmaz; SAHNE.md §6).
 */
@Stable
internal class MezuraDurumu(ilkKonum: Float, ilkDeger: LocalTime?, private val kapsam: CoroutineScope) {
    var konum by mutableFloatStateOf(ilkKonum)
        private set

    /** Kullanıcı bu oturumda bir saat seçti ("saat yok" durumundan çıktı). */
    var yerelSecim by mutableStateOf(false)
        private set

    /** Son bildirilen (ya da dışarıdan alınıp benimsenen) değer; saniyesiz. */
    var bildirilen: LocalTime? = ilkDeger
        private set

    // Her kompozisyonda güncellenir: hareket işleyicileri hep güncel olanı görür.
    var hareket: SahneHareket = SahneHareket.Tam
    var degisti: (LocalTime) -> Unit = {}
    var kullaniciDokundu: () -> Unit = {}
    var titresim: HapticFeedback? = null
    var pxDk: Float = 1f
    var zipla: () -> Unit = {}

    /** İbrenin altındaki adım. */
    val adim: Int get() = MezuraHesap.oturt(konum)

    var surukleniyor = false
        private set
    private var kullanici = false
    private var hedef: Int? = null
    private var is_: Job? = null
    private var sonAdim = MezuraHesap.oturt(ilkKonum)
    private var sonTitresimNs = 0L

    /** Okunan değer: şerit tam [deger]'in üstündeyse o (5'in katı olmasa da), değilse ibrenin altındaki adım. */
    fun gosterilen(deger: LocalTime?): Int {
        val d = deger?.let { MezuraHesap.dakika(it) }
        return if (d != null && konum == d.toFloat()) d else adim
    }

    /**
     * Kullanıcı mezuraya dokundu (değer değişsin değişmesin). Hareket girişlerinden ve yazma alanının onayından
     * çağrılır; [bildir]'den değil: yarım kalan basmanın oturması da bildirir ama kullanıcının saate dokunuşu değildir.
     */
    fun dokundu() = kullaniciDokundu()

    private fun bildir(dk: Int) {
        val t = MezuraHesap.saat(dk)
        yerelSecim = true
        if (t != bildirilen) {
            bildirilen = t
            degisti(t)
        }
    }

    /**
     * Uç dışındaki değer ([MezuraHesap.ucDisiKorunur]): bildirilen değer 23:45'ten sonraysa ve hareket [varis]'a
     * varacaksa o değer (dakika), değilse `null`. Korunan değer yeniden bildirilmez; şerit ona döner.
     */
    private fun ucDisiDeger(varis: Float): Int? {
        val d = bildirilen?.let { MezuraHesap.dakika(it) } ?: return null
        return d.takeIf { MezuraHesap.ucDisiKorunur(d, varis) }
    }

    /** Şerit korunan değere döner; bildirim yok. */
    private fun ucDisinaDon(d: Int) {
        yerelSecim = true
        baslat(false) { otur(d, 0f, hareket.oturma()) }
    }

    /** snapshotFlow'dan: ibre yeni bir adıma geçti. */
    fun adimDegisti(yeni: Int) {
        if (yeni == sonAdim) return
        sonAdim = yeni
        if (!kullanici) return
        bildir(yeni)
        titret(yeni)
        zipla()
    }

    private fun titret(dk: Int) {
        val simdi = System.nanoTime()
        // Hızlı fırlatmada saniyede onlarca adım geçer; titreşim vızıltıya dönmesin.
        if (simdi - sonTitresimNs < TITRESIM_ARALIGI_NS) return
        sonTitresimNs = simdi
        val tur = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (dk % 30 == 0) HapticFeedbackType.SegmentTick else HapticFeedbackType.SegmentFrequentTick
        } else {
            HapticFeedbackType.TextHandleMove
        }
        titresim?.performHapticFeedback(tur)
    }

    /** Süren hareketi durdurur; durdurulan bir hareket var mıydı. */
    fun durdur(): Boolean {
        val vardi = is_?.isActive == true
        is_?.cancel()
        is_ = null
        hedef = null
        return vardi
    }

    private fun baslat(kullaniciHareketi: Boolean, blok: suspend () -> Unit) {
        durdur()
        kullanici = kullaniciHareketi
        is_ = kapsam.launch { blok() }
    }

    private suspend fun otur(hedefDk: Int, hiz: Float, spec: FiniteAnimationSpec<Float>) {
        hedef = hedefDk
        if (hareket.azalt) {
            konum = hedefDk.toFloat()
            return
        }
        AnimationState(konum, hiz).animateTo(hedefDk.toFloat(), spec) { konum = value }
        konum = hedefDk.toFloat()
    }

    // --- Parmak ---

    fun suruklemeBasladi() {
        durdur()
        surukleniyor = true
        kullanici = true
        dokundu()
        // Uç dışındaki değer (23:59) sürüklemenin başında 23:45'e inmez; geri sürüklenince adım geçişleri bildirir.
        if (ucDisiDeger(konum) != null) yerelSecim = true else bildir(adim)
    }

    fun suruklendi(farkPx: Float) {
        // Şerit parmakla gider: sola çekmek ibrenin altına sonraki saatleri getirir.
        konum = MezuraHesap.surukle(konum, -farkPx / pxDk)
    }

    fun birakildi(hizPx: Float) {
        surukleniyor = false
        val hiz = -hizPx / pxDk
        baslat(true) { firlat(hiz) }
    }

    private suspend fun firlat(hiz: Float) {
        val x0 = konum
        ucDisiDeger(x0 + if (hareket.azalt) 0f else hiz / MezuraHesap.SURTUNME)?.let { d ->
            // İleri (ya da yerinde) bırakıldı: uç dışındaki değer korunur, şerit ona döner.
            kullanici = false
            otur(d, if (hareket.azalt) 0f else hiz, hareket.kagitHizli())
            return
        }
        if (hareket.azalt) {
            val h = MezuraHesap.oturt(x0)
            otur(h, 0f, hareket.kagitHizli())
            bildir(h)
            return
        }
        val h = MezuraHesap.firlatmaHedefi(x0, hiz)
        val lambda = MezuraHesap.firlatmaSurtunmesi(x0, hiz, h)
        var v = hiz
        if (lambda != null) {
            hedef = h
            val durum = AnimationState(x0, hiz)
            durum.animateDecay(exponentialDecay(frictionMultiplier = lambda / MezuraHesap.SURTUNME)) {
                konum = value
                if (abs(h - value) < MezuraHesap.ADIM_DK * YAYA_GECIS) cancelAnimation()
            }
            v = durum.velocity
        }
        otur(h, v, hareket.kagitHizli())
        bildir(h)
    }

    /** Basılınca (dokunma ya da sürükleme başı) kaymayı durdurmak için; kayıyor muydu. */
    fun basildi(): Boolean = durdur()

    /** Bırakıldı ama ne dokunma ne sürükleme oldu (ör. üst kaydırma aldı): ara yerde kalmasın. */
    fun yarimKaldi() {
        kapsam.launch {
            // Basma, sürükleme başladığı için de iptal olabilir; sürüklemenin başlangıç bildirimi bir iki kare sonra gelir.
            repeat(2) { withFrameNanos { } }
            if (surukleniyor || is_?.isActive == true) return@launch
            val d = ucDisiDeger(konum)
            if (d != null) {
                if (konum != d.toFloat()) ucDisinaDon(d)
            } else if (konum != adim.toFloat()) {
                baslat(true) { val h = adim; otur(h, 0f, hareket.kagitHizli()); bildir(h) }
            }
        }
    }

    /**
     * Dokunma: kayan şeridi durdurduysa yalnız en yakın çentiğe oturur; durgun şeritte dokunulan çentik ibrenin
     * altına gelir ("saat yok" durumunda ilk seçim böyle de yapılır).
     */
    fun dokunuldu(xPx: Float, enPx: Float, kayiyordu: Boolean) {
        dokundu()
        val varis = if (kayiyordu) konum else konum + (xPx - enPx / 2f) / pxDk
        ucDisiDeger(varis)?.let { d ->
            ucDisinaDon(d)
            return
        }
        val h = if (kayiyordu) adim else MezuraHesap.oturt(varis)
        yerelSecim = true
        baslat(true) {
            otur(h, 0f, hareket.oturma())
            bildir(h)
        }
    }

    // --- Klavye, TalkBack, yazarak giriş ---

    /** [dk]'ya git: hemen bildirir, şerit yayla kayar (ara adımlar bildirilmez). */
    fun git(dk: Int) {
        val h = dk.coerceIn(MezuraHesap.EN_AZ_DK, MezuraHesap.EN_COK_DK)
        dokundu()
        bildir(h)
        baslat(false) { otur(h, 0f, hareket.kagitHizli()) }
        hedef = h
    }

    /** Bir adım ileri ya da geri ([fark] dakika). Art arda basışlar süren hareketin hedefinden sayılır. */
    fun adimAt(fark: Int, deger: LocalTime?) {
        val taban = hedef ?: gosterilen(deger)
        // 23:45'ten sonraki değerden ileri gidilmez (ileride çentik yok); geri adım şeride döner.
        if (ucDisiDeger((taban + fark).toFloat()) != null) {
            dokundu()
            return
        }
        git(MezuraHesap.adimla(taban, fark))
    }

    // --- Dışarıdan ---

    /** Form değeri başka yoldan değiştirdi: şerit oraya kayar, geri bildirilmez. */
    fun disaridan(t: LocalTime) {
        if (t == bildirilen) return
        bildirilen = t
        val dk = MezuraHesap.dakika(t)
        baslat(false) { otur(dk, 0f, hareket.oturma()) }
    }

    /** Değer dışarıdan boşaltıldı: "saat yok" durumu; şerit yerinde kalır. */
    fun bosaltildi() {
        bildirilen = null
        yerelSecim = false
    }

    /** "Saat yok" durumunda şeridin beklediği yer değişti (ör. bitiş şeridi başlangıcı izler). */
    fun bosKonumaGit(dk: Int) {
        if (yerelSecim || surukleniyor) return
        baslat(false) { otur(dk, 0f, hareket.oturma()) }
    }

    companion object {
        /** Yaylı oturmaya geçiş: hedefe bu kadar adım kala. */
        const val YAYA_GECIS = 0.6f
        const val TITRESIM_ARALIGI_NS = 25_000_000L
    }
}
