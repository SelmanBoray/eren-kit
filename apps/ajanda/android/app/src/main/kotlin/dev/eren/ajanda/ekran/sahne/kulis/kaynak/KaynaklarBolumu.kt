package dev.eren.ajanda.ekran.sahne.kulis.kaynak

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import dev.eren.ajanda.ekran.sahne.kagit.MetinBaglantisi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.eren.ajanda.ekran.sahne.kulis.KaynakHali
import dev.eren.ajanda.ekran.sahne.kulis.KulisBolumu
import dev.eren.ajanda.ekran.sahne.kulis.KulisKaynaklari
import dev.eren.ajanda.ekran.sahne.kulis.KulisMetin
import dev.eren.ajanda.ekran.sahne.kulis.KulisYuvaBaglami
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.kulisRenk
import dev.eren.ajanda.gozlem.Kaynak
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/**
 * Kulisin kaynakları (KULIS.md §5.11, §6, §9, §12): Kulis'in neyi nereden öğrendiği, her kaynağın izni, verme ve geri
 * alma yolu, toplanan geçmişi silme. Yuva sözleşmesinin girişi; dış dünya [LocalKaynakKapisi]'ndan.
 *
 * Gösterilen hâl modelden ([KulisYuvaBaglami.sayfalar] `.kaynaklar`) başlar; ayar ekranından ya da izin penceresinden
 * dönünce (`ON_RESUME`) ve her eylemden sonra bölüm kaynakları kapıdan yeniden okur, bir şey değiştiyse
 * [KaynakKapisi.kulisiYenile] der. Model yenilenince (Kulis yeniden okundu) yeni model esas alınır.
 */
@Composable
fun KaynaklarBolumu(baglam: KulisYuvaBaglami) {
    val kapi = LocalKaynakKapisi.current ?: rememberAndroidKaynakKapisi()
    val simdi = baglam.sayfalar.simdi
    KulisinKaynaklari(
        model = baglam.sayfalar.kaynaklar,
        kapi = kapi,
        bugun = simdi.toLocalDate(),
        dilim = simdi.zone,
    )
}

/** Bölümün canlı hâli: kapıdan okunan kaynaklar, bu oturumda izni gelenler, süren iş ve son bildiri. */
@Stable
internal class KaynakDurumu(ilk: KulisKaynaklari, reddedildi: Boolean) {
    var kaynaklar by mutableStateOf(ilk)
    var adimReddedildi by mutableStateOf(reddedildi)
    var izniGelenler by mutableStateOf(emptySet<Kaynak>())
    var mesgul by mutableStateOf(false)
    var bildiri by mutableStateOf<String?>(null)
    var onayAcik by mutableStateOf(false)

    /** Bilgisayar kaynağı (kapıdan ayrı okunur); `null`: henüz okunmadı ya da bu kapıda yok, satır ve gruplar çizilmez. */
    var pc by mutableStateOf<PcDurumu?>(null)
    var pcOnayAcik by mutableStateOf(false)

    /** "Mesajlardaki planlar" satırı (kapı [MesajPlanKapisi] ise); `null`: okunmadı, satır çizilmez. */
    var plan by mutableStateOf<MesajPlanDurumu?>(null)
    var planBilgiAcik by mutableStateOf(false)
    var planUygulamaAcik by mutableStateOf(false)

    /** Dışlama penceresinin listesi; `null`: okunamadı. */
    var planUygulamalari by mutableStateOf<List<PlanUygulamasi>?>(emptyList())

    suspend fun planTazele(kapi: KaynakKapisi) {
        val k = kapi as? MesajPlanKapisi ?: return
        val yeni = try {
            k.planDurumu()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        if (yeni != null) plan = yeni
    }

    /** Bilgisayar satırını kanaldan yeniden okur; okunamazsa eldeki kalır. */
    suspend fun pcTazele(kapi: KaynakKapisi) {
        val yeni = try {
            kapi.pcDurumu()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        if (yeni != null) pc = yeni
    }

    /**
     * Kapıdan yeniden okur. Hâli değişen kaynak varsa (ya da [zorla]) Kulis'in geri kalanı yenilensin diye kapıya
     * haber verir. Reddedilme bu oturumda bir kez öğrenildiyse kalır (yalnız izin yokken gösterilir).
     */
    suspend fun tazele(kapi: KaynakKapisi, zorla: Boolean = false) {
        val yeni = try {
            kapi.oku()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        adimReddedildi = adimReddedildi || kapi.izinReddedildi(Kaynak.ADIM)
        var degisti = zorla
        if (yeni != null) {
            val eski = kaynaklar
            izniGelenler = izniGelenler + KaynakHesap.izniGelenler(eski, yeni)
            degisti = degisti || KaynakHesap.degisenler(eski, yeni).isNotEmpty()
            kaynaklar = yeni
        }
        if (degisti) kapi.kulisiYenile()
    }
}

/** Bölümün çizimi (testler modeli ve kapıyı doğrudan verir). */
@Composable
internal fun KulisinKaynaklari(
    model: KulisKaynaklari,
    kapi: KaynakKapisi,
    bugun: LocalDate,
    dilim: ZoneId,
    modifier: Modifier = Modifier,
) {
    val r = Sahne.kulisRenk
    val y = Sahne.kulisYazi
    val durum = remember(kapi) { KaynakDurumu(model, kapi.izinReddedildi(Kaynak.ADIM)) }
    // Kulis yeniden okundu: yeni model esas (kapının son okumasıyla aynı ya da daha yeni).
    LaunchedEffect(model) { if (durum.kaynaklar !== model) durum.kaynaklar = model }
    val kapsam = rememberCoroutineScope()

    DonusuDinle {
        kapsam.launch {
            durum.tazele(kapi)
            durum.pcTazele(kapi)
            durum.planTazele(kapi)
        }
    }
    LaunchedEffect(kapi) { durum.planTazele(kapi) }
    // Otomatik eklemenin kipi başka yerde değişti (Ezber katmanı açıkken bölüm altta çizili kalır): satır hemen tazelenir.
    DisposableEffect(kapi) {
        val birak = (kapi as? MesajPlanKapisi)?.planDinle { kapsam.launch { durum.planTazele(kapi) } }
        onDispose { birak?.invoke() }
    }
    // Bilgisayar satırı: açılışta bir kez, sonra her çekmenin sonunda (ulaşılamadı, yeni veri, saat farkı).
    LaunchedEffect(kapi) { durum.pcTazele(kapi) }
    DisposableEffect(kapi) {
        val birak = kapi.pcDinle { kapsam.launch { durum.pcTazele(kapi) } }
        onDispose { birak() }
    }

    /** Bilgisayar kaynağının isteği: anahtar hemen yer değiştirir; istek başarısızsa eski hâle döner. */
    fun pcAyarla(acik: Boolean, basliklar: Boolean?) {
        val onceki = durum.pc ?: return
        if (durum.mesgul) return
        durum.pc = PcSatiri.degistir(onceki, acik, basliklar)
        durum.mesgul = true
        kapsam.launch {
            val oldu = try {
                kapi.pcAyarla(acik, basliklar)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                durum.pc = onceki
                false
            }
            durum.pcTazele(kapi)
            // Bilgisayarın izi açılınca da kapanınca da halkadan, koçandan, hikâyeden gelir ya da gider.
            if (oldu) kapi.kulisiYenile()
            durum.mesgul = false
        }
    }

    fun anahtar(k: Kaynak, acik: Boolean) {
        if (durum.mesgul) return
        // Bilgisayarı açmak, neyin toplanacağını söyleyen onaydan geçer; kapatmak hemen.
        if (k == Kaynak.PC) {
            if (acik) durum.pcOnayAcik = true else pcAyarla(false, null)
            return
        }
        val onceki = durum.kaynaklar
        durum.kaynaklar = KaynakHesap.degistir(onceki, k, if (acik) KaynakHali.ACIK else KaynakHali.KAPALI)
        durum.mesgul = true
        kapsam.launch {
            val oldu = try {
                kapi.acKapat(k, acik)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                durum.kaynaklar = onceki
                false
            }
            // Anahtar zaten yer değiştirdi; okuma aynısını söylese de Kulis'in geri kalanı yenilenmeli.
            durum.tazele(kapi, zorla = oldu)
            durum.mesgul = false
        }
    }

    fun denetim(s: KaynakSatiri) {
        when (s.denetim) {
            Denetim.AYARLARDAN_IZIN_VER, Denetim.AYARLARI_AC ->
                if (!kapi.ayarlariAc(s.kaynak)) durum.bildiri = KaynakMetni.AYAR_ACILAMADI
            Denetim.ESLES -> if (!kapi.eslestirmeyiAc()) durum.bildiri = PcMetni.ESLESME_YOLU
            Denetim.IZIN_VER -> {
                if (durum.mesgul) return
                durum.mesgul = true
                kapsam.launch {
                    val verildi = try {
                        kapi.izinIste(s.kaynak)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        false
                    }
                    if (!verildi && s.kaynak == Kaynak.ADIM) durum.adimReddedildi = true
                    durum.tazele(kapi)
                    durum.mesgul = false
                }
            }
            else -> Unit
        }
    }

    fun sil() {
        if (durum.mesgul) return
        durum.mesgul = true
        kapsam.launch {
            val basardi = try {
                kapi.gecmisiSil()
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            durum.onayAcik = false
            durum.bildiri = if (basardi) KaynakMetni.SILINDI else KaynakMetni.SILINEMEDI
            if (basardi) durum.tazele(kapi, zorla = true)
            durum.pcTazele(kapi)
            durum.planTazele(kapi)
            durum.mesgul = false
        }
    }

    /** "Mesajlardaki planlar": açmak bilgilendirmeden geçer; kapatmak hemen (saklananlar silinir). */
    fun planAyarla(acik: Boolean) {
        val k = kapi as? MesajPlanKapisi ?: return
        val onceki = durum.plan ?: return
        if (durum.mesgul) return
        durum.plan = onceki.copy(acik = acik)
        durum.mesgul = true
        kapsam.launch {
            try {
                k.planAc(acik)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                durum.plan = onceki
            }
            durum.planTazele(kapi)
            durum.mesgul = false
        }
    }

    /** Dışlanan uygulamalar penceresi: liste açılırken bir kez okunur. */
    fun planUygulamalariAc() {
        val k = kapi as? MesajPlanKapisi ?: return
        durum.planUygulamalari = emptyList()
        durum.planUygulamaAcik = true
        kapsam.launch {
            durum.planUygulamalari = try {
                k.planUygulamalari()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }
    }

    /** Bir uygulamayı dışlar ya da geri alır: satır hemen değişir, kapı yazamazsa eski hâline döner. */
    fun planDisla(a: PlanUygulamasi, disla: Boolean) {
        val k = kapi as? MesajPlanKapisi ?: return
        if (durum.mesgul) return
        val onceki = durum.planUygulamalari ?: return
        durum.planUygulamalari = onceki.map { if (it.paket == a.paket) it.copy(dislandi = disla) else it }
        durum.mesgul = true
        kapsam.launch {
            try {
                k.planDisla(a.paket, disla)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                durum.planUygulamalari = onceki
            }
            durum.planTazele(kapi)
            durum.mesgul = false
        }
    }

    fun adlariSakla(sakla: Boolean) {
        if (durum.mesgul) return
        val onceki = durum.kaynaklar
        durum.kaynaklar = KaynakHesap.adlariDegistir(onceki, sakla)
        durum.mesgul = true
        kapsam.launch {
            val oldu = try {
                kapi.medyaAdlariniSakla(sakla)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                durum.kaynaklar = onceki
                false
            }
            // Repertuvar ad saklamaya bağlıdır: Kulis'in geri kalanı da yenilenir.
            durum.tazele(kapi, zorla = oldu)
            durum.mesgul = false
        }
    }

    val kisitliAyar = remember(kapi) { kapi.kisitliAyarOlabilir() }
    val satirlar = KaynakHesap.satirlar(durum.kaynaklar, durum.adimReddedildi, bugun, dilim, kisitliAyar)
    val kademe = remember { Kademe() }

    val pc = durum.pc
    val pcSatiri = pc?.let { PcSatiri.satir(it, bugun, dilim) }

    @Composable
    fun Kart(s: KaynakSatiri, i: Int, girisOynasin: Boolean = true) = KaynakKarti(
        satir = s,
        sira = i,
        kademe = kademe,
        izniGeldi = s.kaynak in durum.izniGelenler && s.acik,
        mesgul = durum.mesgul,
        onAnahtar = { anahtar(s.kaynak, it) },
        onDenetim = { denetim(s) },
        onGeriAl = { if (!kapi.ayarlariAc(s.kaynak)) durum.bildiri = KaynakMetni.AYAR_ACILAMADI },
        onAltAnahtar = { if (s.kaynak == Kaynak.PC) pcAyarla(true, it) else adlariSakla(it) },
        onIkinciDugme = { if (!kapi.uygulamaBilgisiniAc()) durum.bildiri = KaynakMetni.AYAR_ACILAMADI },
        girisOynasin = girisOynasin,
    )

    KulisBolumu(KulisMetin.KULISIN_KAYNAKLARI, modifier.testTag(KAYNAKLAR_ETIKETI)) {
        // Bilgisayar kaynağı yoksa (okunamadı) bölüm eskisi gibi tek liste ve tek cümledir; varsa iki grup, her birinin
        // altında kendi sözü (KULIS-KAYNAKLAR.md §3.1, §7.7).
        if (pcSatiri != null) {
            KaynakGrubuBasligi(PcMetni.TELEFON_GRUBU, Modifier.padding(bottom = 8.dp).testTag(KAYNAK_GRUBU_TELEFON))
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            satirlar.forEachIndexed { i, s ->
                Kart(s, i)
                val p = durum.plan
                if (s.kaynak == Kaynak.BILDIRIM && p != null) {
                    Column(Modifier.testTag(MESAJ_PLAN_SATIRI)) {
                        KaynakKarti(
                            satir = MesajPlanMetni.satir(p),
                            sira = i,
                            kademe = kademe,
                            izniGeldi = false,
                            mesgul = durum.mesgul,
                            onAnahtar = { if (it) durum.planBilgiAcik = true else planAyarla(false) },
                            onDenetim = {},
                            onGeriAl = {},
                            girisOynasin = false,
                        )
                        // Açıkken dışlanan uygulamalar listesi (EZBER.md §8.7).
                        if (p.izin && p.acik) {
                            MetinBaglantisi(
                                MesajPlanMetni.uygulamaBaglantisi(p.dislanan),
                                onClick = { planUygulamalariAc() },
                                modifier = Modifier.padding(start = 6.dp).testTag(MESAJ_PLAN_UYGULAMA_BAGLANTISI),
                                etkin = !durum.mesgul,
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Metin(if (pcSatiri != null) PcMetni.TELEFON_SOZU else KulisMetin.GIZLILIK, stil = y.kucuk, renk = r.kursun)
        if (pcSatiri != null) {
            Spacer(Modifier.height(22.dp))
            KaynakGrubuBasligi(PcMetni.BILGISAYAR_GRUBU, Modifier.padding(bottom = 8.dp).testTag(KAYNAK_GRUBU_BILGISAYAR))
            // Bilgisayar satırı kapıdan sonra gelir (dosya okuması): "görününce düşen" giriş, bölüm zaten görünürken
            // gelen karta bildirim ulaşmadığı için onu boş yer olarak bırakıyordu. Satır yerinde belirir.
            Kart(pcSatiri, satirlar.size, girisOynasin = false)
            Spacer(Modifier.height(14.dp))
            Metin(PcMetni.BILGISAYAR_SOZU, stil = y.kucuk, renk = r.kursun)
        }
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, enabled = !durum.mesgul) {
                    durum.bildiri = null
                    durum.onayAcik = true
                }
                .testTag(GECMISI_SIL_ETIKETI),
            contentAlignment = Alignment.CenterStart,
        ) {
            Metin(
                KulisMetin.KULIS_GECMISINI_SIL,
                stil = y.dugme.copy(textDecoration = TextDecoration.Underline),
                renk = r.kirmiziKalem,
            )
        }
        AnimatedVisibility(
            visible = durum.bildiri != null,
            enter = fadeIn(Sahne.hareket.solma()) + expandVertically(Sahne.hareket.yumusak(360)),
            exit = fadeOut(Sahne.hareket.solma()) + shrinkVertically(Sahne.hareket.yumusak(360)),
        ) {
            var son by remember { mutableStateOf("") }
            durum.bildiri?.let { son = it }
            Metin(
                son,
                Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, bottom = 4.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag(BILDIRI_ETIKETI),
                stil = y.govde,
                renk = r.murekkep,
            )
        }
    }

    if (durum.onayAcik) {
        SilmeOnayi(
            mesgul = durum.mesgul,
            onSil = ::sil,
            onVazgec = { if (!durum.mesgul) durum.onayAcik = false },
            medya = KaynakHesap.medyaVar(durum.kaynaklar),
            pc = pc?.eslesti == true,
            bildirim = KaynakHesap.bildirimVar(durum.kaynaklar),
            // Mesajlardaki planlar açıksa bildirim kaynağının silinmesi onların tablolarını da götürür; kapalıyken
            // saklanan bir şey yoktur (kapatmak siler), döküm onu saymaz.
            plan = durum.plan?.acik == true,
        )
    }

    if (durum.planBilgiAcik) {
        MesajPlanBilgisi(
            onAc = {
                durum.planBilgiAcik = false
                planAyarla(true)
            },
            onVazgec = { durum.planBilgiAcik = false },
            kendiliginden = MesajPlanMetni.bilgiKendiliginden(durum.plan),
        )
    }

    if (durum.planUygulamaAcik) {
        MesajPlanUygulamalari(
            uygulamalar = durum.planUygulamalari,
            mesgul = durum.mesgul,
            onDisla = ::planDisla,
            onKapat = { durum.planUygulamaAcik = false },
        )
    }

    if (durum.pcOnayAcik) {
        PcAcmaOnayi(
            onAc = { basliklar ->
                durum.pcOnayAcik = false
                pcAyarla(true, basliklar)
            },
            onVazgec = { durum.pcOnayAcik = false },
        )
    }
}

/**
 * Uygulamaya dönüşü dinler: `ON_PAUSE` ya da `ON_STOP`'tan sonraki `ON_RESUME` (ayar ekranı, izin penceresi). İlk
 * `ON_RESUME` sayılmaz (o an model tazedir).
 */
@Composable
private fun DonusuDinle(donus: () -> Unit) {
    val yasam = LocalLifecycleOwner.current.lifecycle
    val son by rememberUpdatedState(donus)
    DisposableEffect(yasam) {
        var durdu = false
        val gozcu = LifecycleEventObserver { _, olay ->
            when (olay) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> durdu = true
                Lifecycle.Event.ON_RESUME -> if (durdu) {
                    durdu = false
                    son()
                }
                else -> Unit
            }
        }
        yasam.addObserver(gozcu)
        onDispose { yasam.removeObserver(gozcu) }
    }
}

/** Aynı anda görünür olan kartların girişi arası 70 ms (§8.1 `yazilis` kademesiyle aynı ritim). */
internal class Kademe {
    private var son = Long.MIN_VALUE / 2

    fun al(simdiMs: Long): Long {
        val bas = maxOf(simdiMs, son + ADIM_MS)
        son = bas
        return bas - simdiMs
    }

    companion object {
        const val ADIM_MS = 70L
    }
}

const val KAYNAKLAR_ETIKETI = "kulis_kaynaklar"
const val GECMISI_SIL_ETIKETI = "kulis_kaynak_gecmisi_sil"
const val BILDIRI_ETIKETI = "kulis_kaynak_bildiri"
const val SIL_ONAYI_ETIKETI = "kulis_kaynak_sil_onayi"
const val SIL_DUGMESI_ETIKETI = "kulis_kaynak_sil"
const val VAZGEC_DUGMESI_ETIKETI = "kulis_kaynak_vazgec"

fun kaynakSatiriEtiketi(k: Kaynak) = "kulis_kaynak_${k.anahtar}"
fun kaynakDenetimiEtiketi(k: Kaynak) = "kulis_kaynak_denetim_${k.anahtar}"
fun kaynakGeriAlEtiketi(k: Kaynak) = "kulis_kaynak_geri_al_${k.anahtar}"
fun kaynakAltAnahtarEtiketi(k: Kaynak) = "kulis_kaynak_alt_anahtar_${k.anahtar}"
fun kaynakIkinciDugmeEtiketi(k: Kaynak) = "kulis_kaynak_ikinci_dugme_${k.anahtar}"
fun kaynakTeshisEtiketi(k: Kaynak) = "kulis_kaynak_teshis_${k.anahtar}"
