package dev.eren.ajanda.ekran.sahne.spot

import androidx.compose.runtime.Stable
import dev.eren.ajanda.cekirdek.AjandaKaydi
import dev.eren.ajanda.cekirdek.AjandaZamani
import dev.eren.ajanda.cekirdek.Degisim
import dev.eren.ajanda.cekirdek.DuzenlemeTemeli
import dev.eren.ajanda.cekirdek.KayitDurumu
import dev.eren.ajanda.cekirdek.KayitGovdesi
import dev.eren.ajanda.cekirdek.Sekme
import dev.eren.ajanda.ekran.CekirdekYuzu
import dev.eren.ajanda.ekran.KayitFormu
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.ZonedDateTime
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException
import kotlin.random.Random

/**
 * Spot'un durum tutucusu. Çekirdek çağrıları [calistirici]'da (üretimde Sahne'nin tek arka iş parçacığı; Bugün
 * deposuyla aynı sıra: `Executor { r -> ortam.arkada(is_ = r::run) }`), sonuçlar [anaya] ile ana iş parçacığında.
 * Durum ([model] dışındakiler) yalnız ana iş parçacığında değişir; genel yöntemler ana iş parçacığından çağrılır
 * ([degisti] hariç: her iş parçacığından).
 *
 * - **Uyanma** ([uyandir]): yığın ve bugünün takvim günü okunur. Yığın boşsa ışık yanmaz. Kendiliğinden uyanmada
 *   (Bugün'ün boş anı) bir iş sürüyorsa ya da sıradaki iş [BosAnHesabi.ESIK_DK]'dan yakınsa da yanmaz; çağrılınca
 *   (`zorla`, Tarihsizler'deki düğme) yanar.
 * - **Geçme** ([gec]): ışık geçilmemiş başka bir işe döner; [pasHakki] kez. Hak bitince ya da başka iş yoksa ışık
 *   dinlenir. Geçilen iş bu turda yeniden seçilmez.
 * - **Kabul** ([bugunAl]): kaydın şimdiki hâli okunur; kullanıcının gördüğüyle ([SpotAdayi.gorulen]) aynıysa iş
 *   düzenleme yolundan bugüne alınır: `duzenle(temel, gövde)` yalnız v2 zamanını değiştirir (saatsiz gün, cihaz
 *   dilimi; formun "tarih ver"iyle aynı). Kayıt bu arada değiştiyse yazılmaz, yeni hâli gösterilir; silindi, bitti
 *   ya da tarih aldıysa ışık kendiliğinden başka işe döner (hak harcanmaz).
 * - **Geri alma** ([geriAl]): iş eski zamanına (yok ya da belirsiz söz) döner; yalnız zamanı hâlâ yazılan gibiyse.
 * - **Değişiklik** ([degisti]): ışıktaki kayıt değiştiyse hemen yeniden okunur (yukarıdaki kural).
 *
 * Bir eylem başlayınca önceki eylemin geç gelen sonucu uygulanmaz.
 */
@Stable
class SpotDeposu(
    private val yuz: () -> CekirdekYuzu,
    private val calistirici: Executor,
    private val anaya: (() -> Unit) -> Unit,
    private val saat: () -> ZonedDateTime = { ZonedDateTime.now() },
    private val secici: SpotSecici = AgirlikliSecici(Random.Default),
    private val cihazDilimi: () -> String = { saat().zone.id },
    val pasHakki: Int = PAS_HAKKI,
) {
    private val _model = MutableStateFlow<SpotModeli>(SpotModeli.Gizli(SpotModeli.Neden.UYANMADI))
    val model: StateFlow<SpotModeli> = _model.asStateFlow()

    // Yalnız ana iş parçacığında.
    private val gecilenler = LinkedHashSet<String>()
    private var tur = 0
    private var kalanPas = pasHakki
    private var bosAn: BosAn? = null
    private var kapatildi = false
    private var nesil = 0
    private var kabul: Kabul? = null

    /** Son kabulün geri alma bilgisi: iş [eski] zamanına döner, yalnız zamanı hâlâ [yeni] ise. */
    private class Kabul(val kayitId: String, val eski: AjandaZamani?, val yeni: AjandaZamani?)

    private fun yaz(m: SpotModeli) {
        _model.value = m
    }

    /**
     * [is_]'i arka iş parçacığında çalıştırır; döndürdüğü uygulayıcı ana iş parçacığında, yalnız bu arada başka bir
     * eylem başlamadıysa çalışır. Hata [hata]'ya (kullanıcı metniyle) gider.
     */
    private fun arkada(hata: (String) -> Unit, is_: () -> () -> Unit) {
        val n = ++nesil
        try {
            calistirici.execute {
                val uygula: () -> Unit = try {
                    is_()
                } catch (e: Exception) {
                    val mesaj = KayitFormu.hataMesaji(e).mesaj
                    sonra { hata(mesaj) }
                } catch (_: LinkageError) {
                    sonra { hata(CEKIRDEK_YUKLENEMEDI) }
                }
                anaya { if (n == nesil) uygula() }
            }
        } catch (_: RejectedExecutionException) {
            // Kapanıyor.
        }
    }

    private fun turuSifirla() {
        gecilenler.clear()
        tur = 0
        kalanPas = pasHakki
        kabul = null
    }

    private fun isiga(aday: SpotAdayi, baskasiVar: Boolean, not: String?) =
        yaz(SpotModeli.Isikta(aday, tur, kalanPas, pasHakki, baskasiVar, bosAn, not))

    /**
     * Işığı yakar. [zorla] yanlışsa (kendiliğinden, Bugün'ün boş anında) kapatılmış ya da dinlenen ışık yeniden yanmaz
     * ve boş an yoksa ([BosAn.Dolu]) gizli kalır. Işık zaten bir işteyse ya da kabul gösteriliyorsa bir şey yapmaz.
     */
    fun uyandir(zorla: Boolean = false) {
        val m = _model.value
        if (m is SpotModeli.Isikta || m is SpotModeli.Alindi) return
        if (!zorla && (kapatildi || m is SpotModeli.Dinleniyor)) return
        if (zorla) kapatildi = false
        turuSifirla()
        arkada({ yaz(SpotModeli.Gizli(SpotModeli.Neden.UYANMADI)) }) {
            val c = yuz()
            val s = saat()
            val liste = adaylar(c, s)
            val bos = try {
                BosAnHesabi.hesapla(c.takvimGunu(s.toLocalDate().toString(), false), s.toLocalDate(), s.toLocalTime())
            } catch (_: Exception) {
                null
            }
            val secilen = if (liste.isEmpty()) null else secici.sec(liste)
            sonra {
                bosAn = bos
                when {
                    secilen == null -> yaz(SpotModeli.Gizli(SpotModeli.Neden.BOS_YIGIN))
                    !zorla && bos == BosAn.Dolu -> yaz(SpotModeli.Gizli(SpotModeli.Neden.DOLU_AN))
                    else -> isiga(secilen, liste.size > 1, null)
                }
            }
        }
    }

    /** "Başkası" ya da son öneride "Şimdi değil". */
    fun gec() {
        val m = _model.value as? SpotModeli.Isikta ?: return
        if (m.isleniyor) return
        gecilenler += m.aday.kayitId
        if (m.sonOneri) {
            nesil++
            yaz(SpotModeli.Dinleniyor(if (m.kalanPas <= 0) SpotMetinleri.HAK_BITTI else SpotMetinleri.BASKA_YOK))
            return
        }
        kalanPas--
        tur++
        yaz(m.copy(isleniyor = true, not = null, notHata = false))
        sonrakine(null, m)
    }

    /** Geçilmemiş başka bir işe döner; yoksa dinlenir ([not] başa eklenir). [onceki]: hata olursa geri konan. */
    private fun sonrakine(not: String?, onceki: SpotModeli.Isikta) {
        val gecilen = gecilenler.toSet()
        arkada({ mesaj -> yaz(onceki.copy(isleniyor = false, not = mesaj, notHata = true)) }) {
            val liste = adaylar(yuz(), saat()).filter { it.kayitId !in gecilen }
            val secilen = if (liste.isEmpty()) null else secici.sec(liste)
            sonra {
                if (secilen == null) {
                    yaz(SpotModeli.Dinleniyor(listOfNotNull(not, SpotMetinleri.BASKA_YOK).joinToString(" ")))
                } else {
                    isiga(secilen, liste.size > 1, not)
                }
            }
        }
    }

    /** "Bugüne al". */
    fun bugunAl() {
        val m = _model.value as? SpotModeli.Isikta ?: return
        if (m.isleniyor) return
        val aday = m.aday
        val acik = m.copy(isleniyor = false, not = null, notHata = false)
        yaz(m.copy(isleniyor = true, not = null, notHata = false))
        val gecilen = gecilenler.toSet()
        arkada({ mesaj -> yaz(acik.copy(not = mesaj, notHata = true)) }) {
            val c = yuz()
            val s = saat()
            val k = c.kayit(aday.kayitId)?.kayit
            when (val d = SpotKurali.durum(k, aday.gorulen)) {
                SpotKurali.Durum.UYGUN -> {
                    val yeni = bugune(c, k!!, s)
                    val kalan = try {
                        adaylar(c, s).size
                    } catch (_: Exception) {
                        -1
                    }
                    sonra {
                        kabul = Kabul(aday.kayitId, k.zaman, yeni)
                        yaz(SpotModeli.Alindi(aday, kalan))
                    }
                }
                SpotKurali.Durum.DEGISTI -> {
                    val yeniAday = SpotAdayi.kayittan(k!!, s.toLocalDate(), s.zone)
                    val digerVar = adaylar(c, s).any { it.kayitId != aday.kayitId && it.kayitId !in gecilen }
                    sonra { yaz(acik.copy(aday = yeniAday, baskasiVar = digerVar, not = SpotMetinleri.DEGISTI)) }
                }
                else -> sonra { sonrakine(SpotMetinleri.dondu(d), acik) }
            }
        }
    }

    /** Kabulü geri alır: iş eski zamanına (yok ya da belirsiz söz) döner ve yeniden ışığa çıkar. */
    fun geriAl() {
        val m = _model.value as? SpotModeli.Alindi ?: return
        val kb = kabul ?: return
        if (m.isleniyor || !m.geriAlinabilir) return
        yaz(m.copy(isleniyor = true))
        val gecilen = gecilenler.toSet()
        arkada({ mesaj -> yaz(m.copy(isleniyor = false, geriAlinabilir = false, not = mesaj)) }) {
            val c = yuz()
            val s = saat()
            val k = c.kayit(kb.kayitId)?.kayit
            if (k == null || k.silindi || k.durum != KayitDurumu.ACIK || k.zaman != kb.yeni) {
                sonra { yaz(m.copy(isleniyor = false, geriAlinabilir = false, not = SpotMetinleri.GERI_ALINAMADI)) }
            } else {
                val f = KayitFormu.kayittan(k, cihazDilimi())
                val temel = DuzenlemeTemeli(k.revizyon, f.govde())
                val g = f.govde()
                c.duzenle(k.kayitId, temel, c.govdeyiHazirla(KayitGovdesi(g.tur, g.baslik, g.aciklama, kb.eski, g.hatirlatmalar, g.tekrar)))
                val geri = c.kayit(k.kayitId)?.kayit?.takeIf(SpotKurali::uygunMu)?.let { SpotAdayi.kayittan(it, s.toLocalDate(), s.zone) }
                val digerVar = adaylar(c, s).any { it.kayitId != kb.kayitId && it.kayitId !in gecilen }
                sonra {
                    kabul = null
                    if (geri != null) isiga(geri, digerVar, SpotMetinleri.GERI_ALINDI) else yaz(SpotModeli.Dinleniyor(SpotMetinleri.GERI_ALINDI))
                }
            }
        }
    }

    /** Işığı bu oturum için kapatır; kendiliğinden yeniden yanmaz ([uyandir] `zorla` ile yanar). */
    fun kapat() {
        nesil++
        kapatildi = true
        kabul = null
        yaz(SpotModeli.Gizli(SpotModeli.Neden.KAPATILDI))
    }

    /** Dinlenen ya da kabulü gösterilen ışığı yeni bir tura çıkarır (haklar yenilenir). */
    fun birTurDaha() {
        val m = _model.value
        if (m is SpotModeli.Isikta) return
        if (m is SpotModeli.Alindi && m.isleniyor) return
        yaz(SpotModeli.Gizli(SpotModeli.Neden.UYANMADI))
        uyandir(zorla = true)
    }

    /**
     * Çekirdeğin değişiklik bildirimi (her iş parçacığından). Işıktaki kayıt değiştiyse yeniden okunur: içeriği
     * değiştiyse yeni hâli gösterilir, yığından çıktıysa ışık başka işe döner. Kabul yazılırken yok sayılır (kabul
     * kaydı zaten yeniden okur).
     */
    fun degisti(d: Degisim) = anaya bildirim@{
        val m = _model.value as? SpotModeli.Isikta ?: return@bildirim
        if (m.isleniyor || (!d.tumu && m.aday.kayitId !in d.kayitlar)) return@bildirim
        arkada({ }) {
            val c = yuz()
            val s = saat()
            val k = c.kayit(m.aday.kayitId)?.kayit
            when (val durum = SpotKurali.durum(k, m.aday.gorulen)) {
                SpotKurali.Durum.UYGUN -> sonra { }
                SpotKurali.Durum.DEGISTI -> {
                    val yeni = SpotAdayi.kayittan(k!!, s.toLocalDate(), s.zone)
                    sonra { yaz(m.copy(aday = yeni)) }
                }
                else -> sonra { sonrakine(SpotMetinleri.dondu(durum), m) }
            }
        }
    }

    // --- Arka iş parçacığında ---

    private fun adaylar(c: CekirdekYuzu, s: ZonedDateTime): List<SpotAdayi> =
        c.liste(Sekme.TARIHSIZ, false).map { it.kayit }.filter(SpotKurali::uygunMu)
            .map { SpotAdayi.kayittan(it, s.toLocalDate(), s.zone) }

    /**
     * İşi bugüne alır: formun düzenleme yolu (temel = kaydın şimdiki v2 gövdesi; yalnız zaman değişir, saatsiz gün,
     * cihaz dilimi). v3 alanlarına dokunulmaz (`duzenle` v2 gövdesi alır). Döner: yazılan zaman.
     */
    private fun bugune(c: CekirdekYuzu, k: AjandaKaydi, s: ZonedDateTime): AjandaZamani? {
        val f = KayitFormu.kayittan(k, cihazDilimi())
        val temel = DuzenlemeTemeli(k.revizyon, f.govde())
        val g = c.govdeyiHazirla(f.tarihVer(s.toLocalDate()).govde())
        c.duzenle(k.kayitId, temel, g)
        return g.zaman
    }

    private companion object {
        const val CEKIRDEK_YUKLENEMEDI = "Ajanda çekirdeği yüklenemedi."

        fun sonra(f: () -> Unit): () -> Unit = f
    }
}
