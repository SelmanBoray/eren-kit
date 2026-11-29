package dev.eren.ajanda.gozlem

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.random.Random

/** Örnek veri senaryoları (arayüz önizlemesi ve ekran görüntüsü testleri). */
enum class OrnekSenaryo {
    /** Altı haftalık zengin geçmiş, bugün akşama dek dolu; içgörüler çıkmış. */
    DOLU,

    /** Geçmiş dolu, bugün sakin: plan yok, telefona az bakılmış, az adım. */
    SAKIN_GUN,

    /** Geçmiş var ama bugüne hiç veri yok ([GunOzeti.bos]). */
    BOS_GUN,

    /** Kullanım erişimi ve adım izni verilmemiş: yalnız ajanda ve şarj. */
    IZIN_YOK,

    /** Altı günlük veri: içgörüler "öğreniyorum" durumunda. */
    OGRENIYOR,

    /** Uygulama yeni kuruldu: hiç veri yok, izinler verilmemiş, ajandada bugün iki iş. */
    YENI,
}

/** Örnek motorda çalan medya kaynağının hâli (öteki senaryolardan bağımsız; varsayılan: kaynak yok). */
enum class OrnekMedya {
    /** Bu yapıda çalan medya kaynağı yok (eski örnekler; Kulis medyasız hâliyle çizilir). */
    YOK,

    /** Bildirim erişimi verilmemiş. */
    IZIN_YOK,

    /** İzin var, dinleyici bağlı; son iki haftada ve bugün çalanlar var (adlı, adsız, yinelenen). */
    DOLU,

    /** İzin var ama dinleyici bugün 18:40'tan beri bağlı değil (kapsam orada biter). */
    KOPUK,
}

/**
 * Uydurma, belirlenimci örnek veriyle kurulmuş motor (gerçek kullanım verisi değildir; uygulama ve iş adları
 * uydurmadır). Bellek deposu ve sahte kaynaklar kullanır; [GozlemMotoru]'nun bütün yüzeyi çalışır ([GozlemMotoru.topla]
 * dahil, satırlar tekilleştiği için zararsız).
 *
 * Örnek: `OrnekGozlem.motor(OrnekSenaryo.DOLU).kulis()`; saat [VARSAYILAN_SIMDI] (Perşembe akşamı).
 */
object OrnekGozlem {
    val DILIM: ZoneId = ZoneId.of("Europe/Istanbul")
    val VARSAYILAN_SIMDI: ZonedDateTime = ZonedDateTime.of(2026, 3, 12, 21, 30, 0, 0, DILIM)

    fun motor(
        senaryo: OrnekSenaryo = OrnekSenaryo.DOLU,
        simdi: ZonedDateTime = VARSAYILAN_SIMDI,
        medya: OrnekMedya = OrnekMedya.YOK,
    ): GozlemMotoru {
        val uretici = Uretici(simdi, senaryo, medya)
        uretici.uret()
        uretici.medyaUret()
        return GozlemMotoru(uretici.depo, uretici.kaynaklar(), { simdi })
    }

    fun kulis(senaryo: OrnekSenaryo = OrnekSenaryo.DOLU, simdi: ZonedDateTime = VARSAYILAN_SIMDI): KulisOzeti = motor(senaryo, simdi).kulis()

    /** Örnek uygulamalar (uydurma paketler). */
    val UYGULAMALAR: List<UygulamaBilgisi> = listOf(
        UygulamaBilgisi("ornek.sohbet", "Sohbet", UygulamaTuru.MESAJ),
        UygulamaBilgisi("ornek.akis", "Akış", UygulamaTuru.SOSYAL),
        UygulamaBilgisi("ornek.video", "Kısa Video", UygulamaTuru.VIDEO),
        UygulamaBilgisi("ornek.gazete", "Gazete", UygulamaTuru.OKUMA),
        UygulamaBilgisi("ornek.muzik", "Müzik", UygulamaTuru.MUZIK),
        UygulamaBilgisi("ornek.harita", "Harita", UygulamaTuru.HARITA),
        UygulamaBilgisi("ornek.tarayici", "Tarayıcı", UygulamaTuru.TARAYICI),
        UygulamaBilgisi("dev.eren.ajanda", "Ajanda", UygulamaTuru.URETKENLIK),
        UygulamaBilgisi("ornek.bulmaca", "Bulmaca", UygulamaTuru.OYUN),
        UygulamaBilgisi("ornek.baslatici", "Ana ekran", UygulamaTuru.ANA_EKRAN),
    )
    private val AGIRLIK = intArrayOf(26, 18, 12, 8, 4, 3, 8, 9, 5, 7)

    private val ISLER = listOf(
        "Kargo teslimi", "Su faturası", "Market alışverişi", "Kitap iadesi", "Rapor taslağı", "Spor salonu",
        "Bitki sulama", "Toplantı notları", "Çamaşır", "Akşam yürüyüşü", "E-postaları yanıtla", "Ders tekrarı",
        "Banka işlemi", "Oda toplama", "Sunum provası", "Haftalık plan",
    )
    private val RANDEVULAR = listOf("Diş randevusu", "Kahve buluşması", "Proje toplantısı", "Kuaför", "Veteriner")

    /** Örnek içerik: (uygulama paketi, başlık, sanatçı ya da kanal). Hepsi uydurmadır. */
    private class Icerik(val paket: String, val baslik: String?, val sanatci: String?)

    private val GECE_TRENI = Icerik("ornek.muzik", "Gece Treni", "Kıyı Orkestrası")
    private val UZAK_LIMAN = Icerik("ornek.muzik", "Uzak Liman", "Deniz Feneri Üçlüsü")
    private val YAGMUR = Icerik("ornek.muzik", "Yağmur Sonrası", "Kıyı Orkestrası")
    private val SEHIR_SESLERI = Icerik("ornek.muzik", "Şehir Sesleri, 12. Bölüm", "Kayıt Odası")
    private val EKMEK = Icerik("ornek.video", "Fırında Ekşi Maya Ekmek: Baştan Sona Bütün Adımlar ve Sık Yapılan Hatalar", "Mutfak Defteri")
    private val RADYO = Icerik("ornek.video", "Eski Radyoları Onarmak, 4. Bölüm", "Lehim ve Lamba")
    private val TARAYICIDA = Icerik("ornek.tarayici", null, null)

    private class Uretici(val simdi: ZonedDateTime, val senaryo: OrnekSenaryo, val medya: OrnekMedya = OrnekMedya.YOK) {
        val depo = BellekGozlemDeposu()
        val kayit = GozlemKayitlari(depo)
        val simdiMs = simdi.toInstant().toEpochMilli()
        val bugun: LocalDate = simdi.toLocalDate()
        val ekran = ArrayList<EkranOlayi>()
        val adim = ArrayList<AdimOrnegi>()
        val sarj = ArrayList<SarjOlayi>()
        val isOlaylari = ArrayList<IsOlayi>()
        val gunIsleri = HashMap<LocalDate, MutableList<AjandaIsi>>()
        val tekrarsizlar = LinkedHashMap<String, AjandaIsi>()

        private val gunSayisi = when (senaryo) {
            OrnekSenaryo.OGRENIYOR -> 6
            OrnekSenaryo.YENI -> 0
            else -> 42
        }
        private val telefonVar = senaryo != OrnekSenaryo.IZIN_YOK && senaryo != OrnekSenaryo.YENI

        fun ms(g: LocalDate, saat: Int, dakika: Int = 0): Long = ZonedDateTime.of(g, LocalTime.of(saat, dakika), DILIM).toInstant().toEpochMilli()

        fun uret() {
            kayit.uygulamaYaz(UYGULAMALAR)
            val ilk = bugun.minusDays(gunSayisi.toLong() - 1)
            var sayac = 18_000L
            var acilisAni = ms(ilk.minusDays(3), 9)
            var acilisNo = 41
            var g = ilk
            while (gunSayisi > 0 && !g.isAfter(bugun)) {
                val r = Random(g.toEpochDay() * 7 + senaryo.ordinal)
                val haftaSonu = g.dayOfWeek == DayOfWeek.SATURDAY || g.dayOfWeek == DayOfWeek.SUNDAY
                val sakin = senaryo == OrnekSenaryo.SAKIN_GUN && g == bugun
                val bos = senaryo == OrnekSenaryo.BOS_GUN && g == bugun
                // Uyanış ve yatış (önceki gece).
                val uyanisDk = 7 * 60 + r.nextInt(-55, 70) + (if (haftaSonu) 60 else 0)
                val uyanis = ms(g, 0) + uyanisDk * 60_000L
                val yatis = ms(g, 23, 0) + r.nextInt(-50, 75) * 60_000L
                val gecBasladi = uyanisDk > 7 * 60 + 25

                if (g == ilk.plusDays(gunSayisi / 2L)) {
                    // Örnekte bir yeniden başlatma: sayaç sıfırlanır.
                    acilisAni = ms(g, 3, 10)
                    acilisNo++
                    sayac = 0
                }
                if (!bos) {
                    // Ekran oturumları.
                    if (telefonVar) oturumlar(r, g, uyanis, if (g == bugun) minOf(yatis, simdiMs) else yatis, haftaSonu, sakin)
                    // Adım: saat başı okuma.
                    if (telefonVar) {
                        for (s in 0..23) {
                            val an = ms(g, s, 5)
                            if (an > simdiMs) break
                            val uyanik = an in uyanis..yatis
                            var artis = if (uyanik) r.nextInt(120, if (sakin) 300 else 950) else r.nextInt(0, 15)
                            if (uyanik && !sakin && r.nextInt(100) < 12) artis += r.nextInt(1500, 3200)
                            sayac += artis
                            adim.add(AdimOrnegi(an, sayac, an - acilisAni, acilisNo))
                        }
                    }
                    // Şarj: gece takılı, sabah çıkarılır.
                    sarj.add(SarjOlayi(uyanis + 12 * 60_000L, false, r.nextInt(88, 101)))
                    if (yatis <= simdiMs) sarj.add(SarjOlayi(yatis - 8 * 60_000L, true, r.nextInt(18, 45)))
                    // İşler.
                    if (!sakin) isler(r, g, uyanis, haftaSonu, gecBasladi)
                }
                g = g.plusDays(1)
            }
            if (senaryo == OrnekSenaryo.YENI) {
                ekle(AjandaIsi("ornek-yeni-1", null, "Kargo teslimi", IsTuru.GOREV, IsDurumu.ACIK, bugun, LocalTime.of(10, 0)))
                ekle(AjandaIsi("ornek-yeni-2", null, "Diş randevusu", IsTuru.RANDEVU, IsDurumu.ACIK, bugun, LocalTime.of(16, 30)))
                return
            }
            kayit.ekranYaz(ekran.filter { it.anMs <= simdiMs })
            kayit.adimYaz(adim)
            kayit.sarjYaz(sarj.filter { it.anMs <= simdiMs })
            kayit.isYaz(isOlaylari.filter { it.anMs <= simdiMs })
            val bas = ms(ilk, 0)
            val son = if (senaryo == OrnekSenaryo.BOS_GUN) ms(bugun, 0) - 60 * 60_000L else simdiMs
            if (telefonVar) {
                kayit.imlecYaz(Kaynak.EKRAN, GozlemKayitlari.Imlec(bas, son))
                kayit.imlecYaz(Kaynak.ADIM, GozlemKayitlari.Imlec(bas, son))
            }
            kayit.imlecYaz(Kaynak.SARJ, GozlemKayitlari.Imlec(bas, son))
            kayit.imlecYaz(Kaynak.AJANDA, GozlemKayitlari.Imlec(bas, simdiMs))
            if (senaryo == OrnekSenaryo.BOS_GUN) {
                kayit.acikYaz(Kaynak.AJANDA, false, simdiMs)
            }
        }

        /** Dinleyicinin örnekteki bağlantı anı (kopuk örnekte bağlı değil). */
        private val medyaBas: Long get() = ms(bugun.minusDays(13), 7)
        private val medyaSon: Long get() = if (medya == OrnekMedya.KOPUK) minOf(ms(bugun, 18, 40), simdiMs) else simdiMs

        /** Çalan medya örneği: son iki hafta her gün sabah müzik ve akşam video; bugün Repertuvar'ı dolduran bir gün. */
        fun medyaUret() {
            if (medya != OrnekMedya.DOLU && medya != OrnekMedya.KOPUK) return
            val olaylar = ArrayList<MedyaOlayi>()
            var sira = 0
            fun cal(i: Icerik, g: LocalDate, saat: Int, dakika: Int, sureDk: Int) {
                val bas = ms(g, saat, dakika)
                val bit = bas + sureDk * 60_000L
                if (bas >= medyaSon) return
                val no = "ornek-${++sira}"
                olaylar.add(MedyaOlayi(bas, MedyaOlayTuru.BASLADI, no, i.paket, i.baslik, i.sanatci, if (i.baslik != null) (sureDk + 2) * 60_000L else null))
                if (bit <= medyaSon) olaylar.add(MedyaOlayi(bit, MedyaOlayTuru.BITTI, no))
            }
            var g = bugun.minusDays(13)
            while (g.isBefore(bugun)) {
                val r = Random(g.toEpochDay() * 13 + 5)
                cal(if (r.nextBoolean()) GECE_TRENI else UZAK_LIMAN, g, 8, r.nextInt(5, 40), r.nextInt(3, 6))
                cal(if (r.nextBoolean()) EKMEK else RADYO, g, 20, r.nextInt(0, 30), r.nextInt(18, 50))
                g = g.plusDays(1)
            }
            cal(GECE_TRENI, bugun, 8, 12, 4)
            cal(UZAK_LIMAN, bugun, 8, 16, 5)
            cal(EKMEK, bugun, 12, 20, 42)
            cal(GECE_TRENI, bugun, 13, 5, 4)
            cal(TARAYICIDA, bugun, 16, 10, 25)
            cal(SEHIR_SESLERI, bugun, 17, 0, 50)
            cal(GECE_TRENI, bugun, 18, 30, 4)
            cal(YAGMUR, bugun, 18, 34, 4)
            cal(RADYO, bugun, 19, 40, 45)
            kayit.medyaYaz(olaylar, adlar = true)
            kayit.medyaUygulamaYaz(UYGULAMALAR)
            kayit.imlecYaz(Kaynak.MEDYA, GozlemKayitlari.Imlec(medyaBas, medyaSon))
        }

        private fun uygulamaSec(r: Random, haftaSonu: Boolean): UygulamaBilgisi {
            val agirlik = AGIRLIK.copyOf()
            if (haftaSonu) {
                agirlik[1] += 10
                agirlik[2] += 10
            }
            var x = r.nextInt(agirlik.sum())
            for (i in agirlik.indices) {
                x -= agirlik[i]
                if (x < 0) return UYGULAMALAR[i]
            }
            return UYGULAMALAR[0]
        }

        private fun oturumlar(r: Random, g: LocalDate, uyanis: Long, son: Long, haftaSonu: Boolean, sakin: Boolean) {
            // Gece bir-iki kısa bakış.
            if (r.nextInt(100) < 30) oturum(r, ms(g, 2, r.nextInt(0, 50)), 90_000L, haftaSonu, tek = true)
            var t = uyanis
            while (t < son) {
                val uzun = r.nextInt(100) < (if (haftaSonu) 22 else 8)
                val sure = (if (uzun) r.nextInt(15, 45) else r.nextInt(1, 10)) * 60_000L + r.nextInt(0, 59) * 1000L
                val bitis = minOf(t + sure, son)
                oturum(r, t, bitis - t, haftaSonu)
                val bosluk = when {
                    sakin -> r.nextInt(70, 160)
                    r.nextInt(100) < 9 -> r.nextInt(50, 140)
                    else -> r.nextInt(3, 32)
                }
                t = bitis + bosluk * 60_000L
            }
        }

        private fun oturum(r: Random, bas: Long, sure: Long, haftaSonu: Boolean, tek: Boolean = false) {
            ekran.add(EkranOlayi(bas, EkranOlayTuru.EKRAN_ACILDI))
            ekran.add(EkranOlayi(bas + 1500, EkranOlayTuru.KILIT_ACILDI))
            val parca = if (tek) 1 else r.nextInt(1, 4)
            for (i in 0 until parca) {
                val an = bas + 2000 + i * (sure / parca)
                ekran.add(EkranOlayi(an, EkranOlayTuru.UYGULAMA, uygulamaSec(r, haftaSonu).paket))
            }
            ekran.add(EkranOlayi(bas + sure, EkranOlayTuru.EKRAN_KAPANDI))
            ekran.add(EkranOlayi(bas + sure, EkranOlayTuru.KILITLENDI))
        }

        private fun ekle(i: AjandaIsi) {
            gunIsleri.getOrPut(i.gun ?: bugun) { ArrayList() }.add(i)
            if (i.ornekTarihi == null) tekrarsizlar[i.kayitId] = i
        }

        private fun isler(r: Random, g: LocalDate, uyanis: Long, haftaSonu: Boolean, gecBasladi: Boolean) {
            // Her gün tekrar eden saatsiz bir iş (örnek): sabah vitamini.
            val vitaminBitti = r.nextInt(100) < 80 && uyanis + 20 * 60_000L <= simdiMs
            val vitAn = uyanis + 20 * 60_000L
            ekle(AjandaIsi("ornek-vitamin", g.toString(), "Vitamin", IsTuru.GOREV, if (vitaminBitti) IsDurumu.TAMAM else IsDurumu.ACIK, g, null, guncellemeMs = if (vitaminBitti) vitAn else 0))
            if (vitaminBitti) isOlaylari.add(IsOlayi(vitAn, IsOlayTuru.BITTI, "ornek-vitamin@$g", ms(g, 0), null, true))

            val adet = if (haftaSonu) r.nextInt(1, 4) else r.nextInt(3, 7)
            // Örüntü (içgörü için): güne geç başlanan günlerde işler daha çok biter.
            val olasilik = if (gecBasladi) 88 else 48
            for (n in 0 until adet) {
                val randevu = r.nextInt(100) < 20
                val baslik = if (randevu) RANDEVULAR[r.nextInt(RANDEVULAR.size)] else ISLER[r.nextInt(ISLER.size)]
                val saatli = randevu || r.nextInt(100) < 65
                val saat = if (saatli) LocalTime.of(r.nextInt(9, 21), listOf(0, 15, 30, 45)[r.nextInt(4)]) else null
                val id = "ornek-${g.toEpochDay()}-$n"
                val planMs = ms(g, saat?.hour ?: 0, saat?.minute ?: 0)
                val hedef = if (saat != null) planMs + r.nextInt(-20, 45) * 60_000L else ms(g, r.nextInt(10, 21), r.nextInt(60))
                val bitti = r.nextInt(100) < olasilik && hedef <= simdiMs && hedef > uyanis
                if (bitti) {
                    ekle(AjandaIsi(id, null, baslik, if (randevu) IsTuru.RANDEVU else IsTuru.GOREV, IsDurumu.TAMAM, g, saat, guncellemeMs = hedef))
                    isOlaylari.add(IsOlayi(hedef, IsOlayTuru.BITTI, id, planMs, null, true))
                } else if (g.isBefore(bugun) && !randevu && r.nextInt(100) < 45 &&
                    !(senaryo == OrnekSenaryo.SAKIN_GUN && g.plusDays(1) == bugun)
                ) {
                    // Ertesi güne ertelendi; orada açık kaldı.
                    val yeniGun = g.plusDays(1)
                    val yeniPlan = ms(yeniGun, saat?.hour ?: 0, saat?.minute ?: 0)
                    isOlaylari.add(IsOlayi(ms(g, 21, r.nextInt(60)), IsOlayTuru.ERTELENDI, id, planMs, yeniPlan, true))
                    ekle(AjandaIsi(id, null, baslik, IsTuru.GOREV, IsDurumu.ACIK, yeniGun, saat))
                } else {
                    ekle(AjandaIsi(id, null, baslik, if (randevu) IsTuru.RANDEVU else IsTuru.GOREV, IsDurumu.ACIK, g, saat))
                }
            }
        }

        fun kaynaklar(): GozlemKaynaklari {
            val izinli = telefonVar
            val olaylar = ekran.toList()
            val okumalar = adim.toList()
            val gunler = gunIsleri.mapValues { it.value.toList() }
            val tumu = tekrarsizlar.values.toList() +
                AjandaIsi("ornek-vitamin", null, "Vitamin", IsTuru.GOREV, IsDurumu.ACIK, bugun.minusDays(gunSayisi.toLong()), null, tekrarli = true)
            return GozlemKaynaklari(
                kullanim = object : KullanimOkuyucu {
                    override fun izin() = if (izinli) IzinDurumu.VAR else IzinDurumu.YOK
                    override fun olaylar(basMs: Long, bitMs: Long) = if (izinli) olaylar.filter { it.anMs in basMs..bitMs } else emptyList()
                    override fun uygulama(paket: String) = UYGULAMALAR.firstOrNull { it.paket == paket }
                },
                adim = object : AdimOkuyucu {
                    override fun izin() = if (izinli) IzinDurumu.VAR else IzinDurumu.YOK
                    override fun oku(): AdimOkumasi? = okumalar.lastOrNull()?.let { AdimOkumasi(it.sayac, it.acilistanBeriMs, it.acilisNo) }.takeIf { izinli }
                },
                sarj = object : SarjOkuyucu {
                    override fun oku() = SarjHali(takili = false, yuzde = 64)
                },
                ajanda = object : AjandaOkuyucu {
                    override fun gun(tarih: LocalDate) = gunler[tarih].orEmpty()
                    override fun tumu() = tumu
                },
                medya = if (medya == OrnekMedya.YOK) null else {
                    val hal = medya
                    val bagli = medyaBas
                    object : MedyaOkuyucu {
                        override fun izin() = if (hal == OrnekMedya.IZIN_YOK) IzinDurumu.YOK else IzinDurumu.VAR
                        override fun bagliBeri(): Long? = if (hal == OrnekMedya.DOLU) bagli else null
                        override fun uygulama(paket: String) = UYGULAMALAR.firstOrNull { it.paket == paket }
                    }
                },
            )
        }
    }
}
