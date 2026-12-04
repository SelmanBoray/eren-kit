package dev.eren.ajanda.gozlem

/**
 * Telefondaki PC defteri: `/gozlem`'den gelen kayıtların kalıcı kopyası (KULIS-KAYNAKLAR.md §6.1, `Defter.PC`).
 *
 * Düzen: her kayıt bir satırdır; satırın anı [UzakKayit.anMs] (PC saati, düzeltilmeden), gövdesi kaydın kimlik
 * JSON'u ([UzakKayit.anahtar]). Depo aynı satırı ikinci kez yazmadığı için tekilleştirme kimlikle kendiliğinden
 * olur: günlük kimliği değişip PC baştan yollasa da, aynı parça iki kez gelse de kayıt bir kez durur ve hiçbir
 * kayıt atılmaz (GOZLEM.md "Günlük kimliği değişince").
 *
 * - [Defter.PC]: `pc_dilim` (video ve müzik adı atılmış kimlikle), `pc_hal`, `commit`. 400 gün.
 * - [Defter.PC_AD]: adlı dilimlerin tam kimliği; [AD_SAKLAMA_GUN] gün (§9 karar 5: adlar 90 gün, süre ve tür
 *   400 gün). Okurken ad, adsız kimliği tutan dilime eklenir.
 * - [Defter.HESAP]: `sayac`, `oturum`, `kaynak_hali` (üreticileri K7'de). 400 gün.
 * - Siteler ve aramalar (v2, Z10; EZBER.md §3.4): `pc_ziyaret` (yalnız alan adı, an, son an, adet) [Defter.PC]'ye,
 *   400 gün; `pc_arama` (motor ve kullanıcının yazdığı sorgu) [Defter.PC_AD]'a, [AD_SAKLAMA_GUN] gün: sorgu adlar
 *   kadar hassastır ve aynı 90 günlük budamaya, aynı saatlik iş güvencesine ([adVar]) girer. İkisi de PC kaynağının
 *   silmesiyle ([sil], her kapsamda) gider.
 *
 * İki dilim yalnız adlarıyla ayrılıyorsa (aynı aralık, aynı uygulama) 400 günlük defterde tek dilimdir: süre bir
 * kez sayılır. PC bir pencere için aynı aralıkta iki ad yazmaz; bu yalnız bozuk günlükte olur.
 *
 * Budama: 400 gün genel budamayla, adlar `GozlemToplayici`'nın günlük budamasıyla (telefon saatinin sıçramasına
 * karşı güvenilen saatle; `MEDYA_AD` ile aynı yerde). Defterde ad durdukça saatlik iş kurulu kalır
 * ([PcKanalIstemcisi.saatlikGerekli], [adVar]): PC kapalıyken ya da eşleşme kalkınca da adlar 90 günü aşmaz.
 */
class PcDefteri(private val depo: GozlemDeposu) {

    /** Kayıtları yazar; döner: yeni (daha önce olmayan) kayıt sayısı. */
    fun yaz(kayitlar: List<UzakKayit>): Int {
        val pc = ArrayList<HamSatir>()
        val ad = ArrayList<HamSatir>()
        val hesap = ArrayList<HamSatir>()
        val arama = ArrayList<HamSatir>()
        for (k in kayitlar) {
            when (k) {
                is PcDilimi -> {
                    pc += HamSatir(k.anMs, k.adsiz().anahtar())
                    if (k.adli) ad += HamSatir(k.anMs, k.anahtar())
                }
                is PcHali, is PcCommit, is PcZiyareti -> pc += HamSatir(k.anMs, k.anahtar())
                is PcAramasi -> arama += HamSatir(k.anMs, k.anahtar())
                is HesapSayaci, is HesapOturumu, is HesapKaynakHali -> hesap += HamSatir(k.anMs, k.anahtar())
            }
        }
        // Ad defteri önce: adsız satır yazılıp ad yazılamadan süreç ölürse yeniden çekmede ad yine gelir.
        depo.ekle(Defter.PC_AD, ad)
        return depo.ekle(Defter.PC_AD, arama) + depo.ekle(Defter.PC, pc) + depo.ekle(Defter.HESAP, hesap)
    }

    /**
     * `[basMs, bitMs)` aralığında **başlayan** kayıtlar (PC saatiyle), an sırasıyla. Uzun `pc_hal` aralıkları
     * günü önceden kapsayabilir: gün okuyan, başı yeterli payla geri çekmelidir. Ad defterinde adı duran dilim adıyla
     * döner; 90 günden eskiyse adsız.
     */
    fun kayitlar(basMs: Long, bitMs: Long): List<UzakKayit> {
        val adlar = HashMap<String, PcDilimi>()
        val sonuc = ArrayList<Pair<Long, UzakKayit>>()
        for (s in depo.oku(Defter.PC_AD, basMs, bitMs)) {
            when (val k = GozlemCozucu.anahtardan(s.govde)) {
                is PcDilimi -> adlar.putIfAbsent(k.adsiz().anahtar(), k)
                is PcAramasi -> sonuc += s.anMs to k
                else -> {}
            }
        }
        for (s in depo.oku(Defter.PC, basMs, bitMs)) {
            val k = GozlemCozucu.anahtardan(s.govde) ?: continue
            sonuc += s.anMs to (if (k is PcDilimi) adlar[s.govde] ?: k else k)
        }
        for (s in depo.oku(Defter.HESAP, basMs, bitMs)) GozlemCozucu.anahtardan(s.govde)?.let { sonuc += s.anMs to it }
        return sonuc.sortedBy { it.first }.map { it.second }
    }

    /** En eski PC kaydının anı (PC saati); yoksa `null`. */
    fun ilkAn(): Long? = listOfNotNull(depo.ilkAn(Defter.PC), depo.ilkAn(Defter.HESAP)).minOrNull()

    /** Telefondaki kopyayı siler: [kapsam] [SilKapsami.PC] ise PC kayıtlarını, [SilKapsami.HEPSI] ise hesapları da. */
    fun sil(kapsam: SilKapsami) {
        depo.defteriSil(Defter.PC)
        depo.defteriSil(Defter.PC_AD)
        if (kapsam == SilKapsami.HEPSI) depo.defteriSil(Defter.HESAP)
    }

    /** Video ve müzik adlarını [oncesiMs]'den eski kovalardan siler. */
    fun adlariBuda(oncesiMs: Long) = depo.buda(Defter.PC_AD, oncesiMs)

    /** Telefonda PC'den gelmiş video ya da müzik adı ya da arama sorgusu var mı (budanmayı bekleyen). */
    fun adVar(): Boolean = depo.ilkAn(Defter.PC_AD) != null

    companion object {
        /** Video ve müzik adlarının saklama süresi (`GozlemToplayici.MEDYA_AD_SAKLAMA_GUN` ile aynı söz). */
        const val AD_SAKLAMA_GUN = 90L

        /** Site ve arama kaydının an'ı telefon saatinden en çok bu kadar ileride olabilir (PC 24 saati aşanı yazmaz). */
        const val ILERI_PAYI_MS = 86_400_000L

        /**
         * Kayıt telefona yazılır mı ([telefonMs]: telefon saati). Budama gün kovasını telefon saatiyle siler; anı
         * ileride olan satır sözün süresini aşardı (PC saati bir an ileri atladıysa, servis bozuksa). Bu yüzden:
         * - `pc_arama`: an `[telefonMs - 90 gün, telefonMs + 1 gün]` dışındaysa yazılmaz (eskisi zaten budanacaktı);
         * - `pc_ziyaret`: son an `telefonMs + 1 gün`'den ilerideyse yazılmaz.
         * Öteki kayıtlar olduğu gibi. Yazılmayan kayıt yine teslim alınmış sayılır (imleç geçer): bilerek atılmıştır.
         */
        fun saklanirMi(k: UzakKayit, telefonMs: Long): Boolean = when (k) {
            is PcAramasi -> k.anMs <= telefonMs + ILERI_PAYI_MS && k.anMs >= telefonMs - AD_SAKLAMA_GUN * 86_400_000L
            is PcZiyareti -> k.sonMs <= telefonMs + ILERI_PAYI_MS
            else -> true
        }

        /** PC kaynağının kaydı mı (`gozlemKaydiKaynagi` = `pc`): PC'nin son verisi ve "durmuş" hesabı bunlarla. */
        fun pcKaydiMi(k: UzakKayit) = k is PcDilimi || k is PcHali || k is PcCommit

        /** Kaydın bittiği an (aralıksa sonu, anlıksa kendisi). */
        fun bitis(k: UzakKayit): Long = when (k) {
            is PcDilimi -> k.bitMs
            is PcHali -> k.bitMs
            is HesapOturumu -> k.bitMs
            else -> k.anMs
        }
    }
}

/** Silme isteğinin kapsamı: `sil{kaynak:"pc"}` ya da `sil{}`. */
enum class SilKapsami(val kod: String) {
    PC("pc"), HEPSI("hepsi");

    companion object {
        fun koddan(k: String?): SilKapsami? = entries.firstOrNull { it.kod == k }
    }
}

/** PC kaynağının anahtarı (`ayar`): [basliklar] ya da [siteler] `null` ise PC'deki değer kalır. */
data class PcAyari(val acik: Boolean, val basliklar: Boolean? = null, val siteler: Boolean? = null)

/**
 * Kanalın kalıcı hâli: imleç, son çekmenin sonucu, saat farkı, PC'nin bildirdiği anahtar ve bekleyen istekler
 * (tablo `gozlem-pckanal`: `"gozlem-"` motorundur; bir telefon kaynağının silinmesi imleci ve kuyruğu silmez).
 * Tablo her yazımda diske indirilir ([DosyaGozlemDeposu.tabloYaz]).
 *
 * @property cihaz son eşleşmenin `device_id`'si (bilgi için; PC'yi [pcAnahtari] belirler).
 * @property pcAnahtari bu hâlin ait olduğu PC: açık anahtarının SHA-256'sı ([PcKanalIstemcisi.parmakIzi]). Başka
 *   PC'ye eşleşilince imleç, PC'nin bildirdikleri ve kuyruk sıfırlanır (defter kalır); aynı PC'ye yeniden
 *   eşleşmek (yeni `device_id`) hiçbirini sıfırlamaz. `null`: bu sürümden önce yazılmış hâl.
 * @property sonVeriMs telefondaki en yeni PC kaydının bitişi (PC saati); yerel silmede sıfırlanır.
 * @property sonPcSaatiMs son başarılı bağlantıdaki `welcome.server_time_ms`.
 * @property saatFarkiMs son ölçülen `server_time_ms - telefon saati` (ham; [PcKanalDurumu.etkinSaatFarkiMs]).
 * @property nesil yerel her silmede artar: süren bir çekme silinen veriyi geri yazmasın diye.
 * @property pcSiteler PC'nin bildirdiği "siteler ve aramalar" anahtarı (yalnız v2 bağlantısı bildirir); `null`
 *   bilinmiyor.
 * @property servisSurumu son başarılı bağlantının sürümü (1: servis siteleri tanımıyor); `null` bilinmiyor.
 */
data class PcKanalKaydi(
    val cihaz: String? = null,
    val pcAnahtari: String? = null,
    val gunlukId: String? = null,
    val imlec: Long = 0,
    val sonDenemeMs: Long? = null,
    val sonBasariMs: Long? = null,
    val sonHata: PcKanalHatasi? = null,
    val saatFarkiMs: Long? = null,
    val sonPcSaatiMs: Long? = null,
    val sonVeriMs: Long? = null,
    val pcAcik: Boolean? = null,
    val pcBasliklar: Boolean? = null,
    val durmusAdayVeriMs: Long? = null,
    val durmusAdayPcMs: Long? = null,
    val ayar: PcAyari? = null,
    val ayarNo: Long = 0,
    val sil: SilKapsami? = null,
    val silNo: Long = 0,
    val nesil: Long = 0,
    val pcSiteler: Boolean? = null,
    val servisSurumu: Long? = null,
) {
    fun tablo(): Map<String, String> = buildMap {
        fun p(k: String, v: Any?) {
            if (v != null) put(k, v.toString())
        }
        p("cihaz", cihaz); p("pc_anahtari", pcAnahtari); p("gunluk_id", gunlukId); p("imlec", imlec)
        p("son_deneme", sonDenemeMs); p("son_basari", sonBasariMs); p("son_hata", sonHata?.name)
        p("saat_farki", saatFarkiMs); p("son_pc_saati", sonPcSaatiMs); p("son_veri", sonVeriMs)
        p("pc_acik", pcAcik); p("pc_basliklar", pcBasliklar)
        p("durmus_veri", durmusAdayVeriMs); p("durmus_pc", durmusAdayPcMs)
        p("ayar_acik", ayar?.acik); p("ayar_basliklar", ayar?.basliklar); p("ayar_no", ayarNo)
        p("sil", sil?.kod); p("sil_no", silNo); p("nesil", nesil)
        p("pc_siteler", pcSiteler); p("ayar_siteler", ayar?.siteler); p("servis_surumu", servisSurumu)
    }

    companion object {
        const val TABLO = "gozlem-pckanal"
        private val PC_ANAHTARI = Regex("^[0-9a-f]{64}$")

        fun oku(depo: GozlemDeposu): PcKanalKaydi = tablodan(depo.tablo(TABLO))

        fun tablodan(t: Map<String, String>): PcKanalKaydi {
            fun l(k: String) = t[k]?.toLongOrNull()
            fun b(k: String) = t[k]?.toBooleanStrictOrNull()
            val ayarAcik = b("ayar_acik")
            return PcKanalKaydi(
                cihaz = t["cihaz"],
                pcAnahtari = t["pc_anahtari"]?.takeIf { PC_ANAHTARI.matches(it) },
                gunlukId = t["gunluk_id"]?.takeIf { GozlemKanali.GUNLUK_ID.matches(it) },
                imlec = l("imlec")?.coerceIn(0, GozlemKanali.AZAMI_SAYI) ?: 0,
                sonDenemeMs = l("son_deneme"),
                sonBasariMs = l("son_basari"),
                sonHata = t["son_hata"]?.let { h -> PcKanalHatasi.entries.firstOrNull { it.name == h } },
                saatFarkiMs = l("saat_farki"),
                sonPcSaatiMs = l("son_pc_saati"),
                sonVeriMs = l("son_veri"),
                pcAcik = b("pc_acik"),
                pcBasliklar = b("pc_basliklar"),
                durmusAdayVeriMs = l("durmus_veri"),
                durmusAdayPcMs = l("durmus_pc"),
                ayar = ayarAcik?.let { PcAyari(it, b("ayar_basliklar"), b("ayar_siteler")) },
                ayarNo = l("ayar_no") ?: 0,
                sil = SilKapsami.koddan(t["sil"]),
                silNo = l("sil_no") ?: 0,
                nesil = l("nesil") ?: 0,
                pcSiteler = b("pc_siteler"),
                servisSurumu = l("servis_surumu")?.takeIf { it in GozlemKanali.SURUMLER },
            )
        }
    }
}
