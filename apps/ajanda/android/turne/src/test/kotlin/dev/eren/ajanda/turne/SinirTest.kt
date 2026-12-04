package dev.eren.ajanda.turne

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit

/**
 * Onay kapısının derleme sınırı. `:turne` ayrı bir Gradle modülüdür; uygulama (`:app`) yalnız public yüzeyi görür.
 * Bu test, modül DIŞINDA yazılmış küçük Kotlin dosyalarını (`package dis`, ayrı `-module-name`) bu modülün derlenmiş
 * sınıflarına karşı gerçek Kotlin derleyicisiyle (Kotlin eklentisinin kullandığı `kotlinCompilerClasspath`, ayrı süreç)
 * derler:
 *
 * - [DENETIM]: uygulamanın kullanacağı yüzey (kimliği aç, QR, aç, kabul, onayla, geri yükle, kapat) derlenmeli.
 *   Derleme düzeneği gerçekten çalışıyor mu, bunun karşı sınamasıdır.
 * - [DENEMELER]: onaylı alıcıya ya da onay kaydına onay adımı ve mühürlü geri yükleme dışında ulaşan her yol
 *   derlenMEmeli; her dosyada beklenen erişim hatası (ör. "is internal") çıkmalı.
 *
 * Yakalamadıkları: yansıtma (reflection; `internal` bayt kodunda public'tir), Java kaynakları (Java `internal`'ı
 * görmez; `:app`'te Java kaynağı yok), kimlik dosyasındaki yuva tuzunu diskten okuyup mührü elle hesaplamak. Liste
 * burada sayılan yollardır; yeni bir public yol eklenirse buraya bir deneme eklenmelidir.
 */
class SinirTest {
    @Test
    fun uygulamaninYuzeyiDerlenir() {
        val s = derle(mapOf("Denetim.kt" to DENETIM))
        assertEquals("denetim dosyası derlenmeli:\n${s.cikti}", 0, s.cikis)
    }

    @Test fun onayliAliciKurulamaz() = reddedilir("OnayliAliciKurucusu.kt")
    @Test fun onayliAlicidanTuretilemez() = reddedilir("OnayliAliciAltSinifi.kt")
    @Test fun onayliAliciKopyalanamaz() = reddedilir("OnayliAliciKopyasi.kt")
    @Test fun onayKaydiKurulamaz() = reddedilir("OnayKaydiKurucusu.kt")
    @Test fun onayKaydiMuhursuzCozulemez() = reddedilir("OnayKaydiCozucusu.kt")
    @Test fun cozulmusKayitlaYuklenemez() = reddedilir("CozulmusKayitlaYukleme.kt")
    @Test fun onaysizKatilanKurulamaz() = reddedilir("OnaysizKatilanKurucusu.kt")
    @Test fun acilmisZarfUydurulamaz() = reddedilir("AcildiKurucusu.kt")
    @Test fun tanismaKanitiUydurulamaz() = reddedilir("TanismaKanitiKurucusu.kt")
    @Test fun bagKimligiKurulamaz() = reddedilir("BagKimligiKurucusu.kt")
    @Test fun baskaDosyaylaDepoKurulamaz() = reddedilir("KimlikDeposuKurucusu.kt")
    @Test fun kasaYazilamaz() = reddedilir("SahteKasa.kt")
    @Test fun onayMuhruHesaplanamaz() = reddedilir("OnayMuhru.kt")
    @Test fun yuvaTuzunaErisilemez() = reddedilir("YuvaTuzu.kt")
    @Test fun gondericiKurulamaz() = reddedilir("GondericiKurucusu.kt")
    @Test fun zarfKapiyaUgramadanKapatilamaz() = reddedilir("ZarfKapatici.kt")
    @Test fun geciciAnahtarSecilemez() = reddedilir("GeciciAnahtar.kt")
    @Test fun baglarBaskaKimlikleKurulamaz() = reddedilir("TurneBaglariKurucusu.kt")
    @Test fun gelenZarfUydurulamaz() = reddedilir("GelenIsle.kt")
    @Test fun baglarinKimligineErisilemez() = reddedilir("BaglarinKimligi.kt")
    @Test fun bagBilgisiUydurulamaz() = reddedilir("BagBilgisiKurucusu.kt")
    @Test fun depoDogrudanYazilamaz() = reddedilir("BagDeposu.kt")
    @Test fun vestiyerOturumuKurulamaz() = reddedilir("VestiyerOturumu.kt")

    private fun reddedilir(ad: String) {
        val beklenen = requireNotNull(DENEMELER[ad]) { ad }.first
        val satirlar = DENEME_SONUCU.hatalar.filter { it.contains(ad) }
        assertTrue(
            "$ad derlenmemeliydi (beklenen hata: $beklenen); derleyici çıktısı:\n${DENEME_SONUCU.cikti}",
            satirlar.any { beklenen.containsMatchIn(it) },
        )
    }

    private class Sonuc(val cikis: Int, val cikti: String) {
        val hatalar: List<String> get() = cikti.lines().filter { ": error: " in it || it.startsWith("error: ") }
    }

    private companion object {
        val ERISIM = Regex("(?i)(is internal in|is private in|cannot access)")

        /** Uygulamanın meşru kullanımı (sonraki dilimin ihtiyaç duyduğu yüzey). */
        val DENETIM = """
            package dis

            import android.content.Context
            import dev.eren.ajanda.turne.*
            import java.security.SecureRandom

            fun kullan(context: Context, ham: String, kayitMetni: String, kartMetni: String, spki: ByteArray): Int {
                val depo: KimlikDeposu = KeystoreKasasi.depo(context)
                val kimlik: BagKimligi = depo.ac("Telefon")
                depo.etiketiDegistir(null)
                val sira: Long = depo.sonrakiSira()
                if (kimlik.yeniUretildi) depo.sifirla(null)
                val qr: QrTanitimi = Tanisma.qrUret(kimlik.kart, Tanisma.pcParmakIzi(spki), 0L, SecureRandom())
                val baglam = kimlik.acmaBaglami(emptyMap(), listOf(qr.bekleyen), { _, _ -> false }, 0L)
                val gonderici: TurneGonderici = kimlik.gonderici(SecureRandom()) { 0L }
                val durum = AliciDurumu()
                val sonuc: AcmaSonucu = ZarfAcici.ac(ham, baglam)
                if (sonuc is AcmaSonucu.Acildi) {
                    val adim: AdimSonucu = durum.uygula(sonuc.gonderen, sonuc.icerik)
                    val katilan: OnaysizKatilan? = Tanisma.kabulEt(sonuc, kimlik.bagId, 0L, SecureRandom())
                    if (katilan != null) {
                        val tamam: GidenZarf = gonderici.tanismaTamam(katilan)
                        val kod: String = katilan.kod.gosterim
                        val girdiler: GuvenlikKoduGirdileri = katilan.girdiler
                        val saklananGirdi: String = TurneJson.yaz(girdiler.json())
                        val yeniden: GuvenlikKodu? = GuvenlikKoduGirdileri.coz(TurneJson.oku(saklananGirdi))?.kod(kimlik.bagId, katilan.kart.bagId)
                        val alici: OnayliAlici? = katilan.onayla(kimlik, 0L)
                        if (alici != null) {
                            val sayfa: GidenZarf = gonderici.sayfa(alici, SayfaIcerigi.Yetenek(listOf("ajanda-1")))
                            val saklanacak: String = TurneJson.yaz(alici.kayit.json())
                            val menuKodu: String = alici.girdiler.kod(kimlik.bagId, alici.kart.bagId).gosterim
                        }
                    }
                } else if (sonuc is AcmaSonucu.Hata) {
                    val k: AcmaHatasi = sonuc.kod
                } else if (sonuc is AcmaSonucu.AnahtarArizasi) {
                    if (sonuc.kalici) depo.sifirla(null)
                }
                val canli: Boolean = qr.bekleyen.canliMi(0L)
                val kart: Kart = Kart.coz(kartMetni) ?: return 0
                val geri: OnayliAlici? = OnayliAlici.yukle(kimlik, kart, TurneJson.oku(kayitMetni))
                val ayrilma: GidenZarf = gonderici.ayrilma(kart)
                val etiket: String = gosterimIcin(kart.etiket ?: "")
                val pc = object : VestiyerPcBaglantisi {
                    override fun eslesme(): VestiyerEslesmesi? = VestiyerEslesmesi("telefon-1", "127.0.0.1", 1, spki)
                    override fun imzala(veri: ByteArray): ByteArray = veri
                }
                val baglar: TurneBaglari = TurneBaglari.ac(context, pc, "Telefon")
                val liste: List<BagBilgisi> = baglar.baglar()
                val satir: String = liste.firstOrNull()?.let { it.guvenlikKodu.gosterim + it.durum.kod + it.sonTeslimMs } ?: ""
                val tanisma: TanismaBaslatma = baglar.tanismaBaslat()
                if (tanisma is TanismaBaslatma.Qr) baglar.tanismayiIptal(tanisma.tid)
                val onay: OnaySonucu = baglar.onayla(kart.bagId)
                val kalkti: Boolean = baglar.reddet(kart.bagId) || baglar.bagiKaldir(kart.bagId)
                val konan: Int = baglar.sayfaKoy(SayfaIcerigi.GorunumSil(null)) + baglar.sayfaKoy(SayfaIcerigi.Yetenek(emptyList()), kart.bagId) + baglar.dizinKoy()
                baglar.tazelemeYapildi(kart.bagId)
                val es: EsitlemeSonucu = baglar.esitle()
                val bekle: Long = baglar.sonrakiDenemeMs()
                baglar.izle { o: TurneOlayi -> }.close()
                val sayac: Map<String, Int> = baglar.sayaclar()
                val kendi: Kart = baglar.kendiKarti
                baglar.kimligiSifirla()
                return if (geri == null) 0 else 1
            }
        """.trimIndent()

        private fun deneme(govde: String, beklenen: Regex = ERISIM): Pair<Regex, String> = beklenen to """
            package dis

            import dev.eren.ajanda.turne.*

        """.trimIndent() + "\n" + govde.trimIndent() + "\n"

        /** Dosya adı -> (beklenen hata, kaynak). Her dosya tek bir yolu dener. */
        val DENEMELER: Map<String, Pair<Regex, String>> = linkedMapOf(
            "OnayliAliciKurucusu.kt" to deneme("fun f(kart: Kart, kayit: OnayKaydi) = OnayliAlici(kart, kayit)"),
            "OnayliAliciAltSinifi.kt" to deneme(
                "class Sahte(kart: Kart, kayit: OnayKaydi) : OnayliAlici(kart, kayit)",
                Regex("(?i)(is internal in|cannot access|type is final)"),
            ),
            "OnayliAliciKopyasi.kt" to deneme(
                "fun f(a: OnayliAlici) = a.copy()",
                Regex("(?i)unresolved reference 'copy'"),
            ),
            "OnayKaydiKurucusu.kt" to deneme("""fun f() = OnayKaydi("a", "b", "c", 0L, "d", ByteArray(32))"""),
            "OnayKaydiCozucusu.kt" to deneme("fun f(d: JDeger?) = OnayKaydi.coz(d)"),
            "CozulmusKayitlaYukleme.kt" to deneme(
                "fun f(k: BagKimligi, kart: Kart, kayit: OnayKaydi) = OnayliAlici.yukle(k, kart, kayit)",
                Regex("(?i)(is internal in|cannot access|type mismatch)"),
            ),
            "OnaysizKatilanKurucusu.kt" to deneme("""fun f(kart: Kart, kod: GuvenlikKodu) = OnaysizKatilan(kart, "t", "n", kod, 0L, "x")"""),
            "AcildiKurucusu.kt" to deneme("""fun f(ic: Icerik, t: TanismaKaniti?) = AcmaSonucu.Acildi("g", "z", 0L, ic, t)"""),
            "TanismaKanitiKurucusu.kt" to deneme("fun f(kart: Kart, b: BekleyenTanisma) = TanismaKaniti(kart, b, emptyList())"),
            "AnahtarArizasiKurucusu.kt" to deneme("fun f() = AcmaSonucu.AnahtarArizasi(false)"),
            "GuvenlikKoduGirdileriKurucusu.kt" to deneme(
                """fun f() = GuvenlikKoduGirdileri(GuvenlikKoduGirdileri.Rol.TANITAN, "0123456789abcdef", "AAECAwQFBgcICQoLDA0ODw==")""",
            ),
            "BagKimligiKurucusu.kt" to deneme("fun f(kart: Kart) = BagKimligi(kart, TODO(), TODO(), ByteArray(32), TODO(), false)"),
            "KimlikDeposuKurucusu.kt" to deneme("fun f(dosya: java.io.File) = KimlikDeposu(dosya, TODO(), java.security.SecureRandom()) { 0L }"),
            "SahteKasa.kt" to deneme("abstract class Kasa : AnahtarKasasi"),
            "OnayMuhru.kt" to deneme("""fun f(k: BagKimligi) = k.onayMuhru("a", "b", "c", "d", 0L)"""),
            "YuvaTuzu.kt" to deneme("fun f(k: BagKimligi) = k.yuvaTuzu"),
            "GondericiKurucusu.kt" to deneme("fun f() = TurneGonderici(TODO(), java.security.SecureRandom(), { 0L })"),
            "ZarfKapatici.kt" to deneme("fun f() = ZarfKapatici"),
            "TurneBaglariKurucusu.kt" to deneme(
                "fun f(k: KimlikDeposu, pc: VestiyerPcBaglantisi) = TurneBaglari(k, java.io.File(\"x\"), pc, TODO(), java.security.SecureRandom(), { 0L }, null)",
            ),
            "GelenIsle.kt" to deneme("""fun f(t: TurneBaglari, k: BagKimligi, a: AcmaSonucu.Acildi) = t.gelenIsle(k, a, "0011223344556677", 1L)"""),
            "BaglarinKimligi.kt" to deneme("fun f(t: TurneBaglari) = t.kimlik.yeniUretildi"),
            "BagBilgisiKurucusu.kt" to deneme(
                "fun f(k: GuvenlikKodu) = BagBilgisi(\"a\", null, Platform.IOS, BagDurumu.ONAYLI, k, null, emptyList(), null, 0, false)",
            ),
            "BagDeposu.kt" to deneme("fun f() = BagDeposu(java.io.File(\"x\"))"),
            "VestiyerOturumu.kt" to deneme("fun f() = VestiyerOturumu::class"),
            "GeciciAnahtar.kt" to deneme(
                "fun f(k: BagKimligi) = k.gonderici(java.security.SecureRandom(), { 0L }, TODO())",
                Regex("(?i)(is internal in|cannot access|too many arguments)"),
            ),
        )

        /**
         * Bütün denemeler tek derlemede (derleyici her dosyanın hatalarını ayrı ayrı yazar). Her dosya kendi paketinde:
         * aynı adlı `f`'ler birbirine "conflicting overloads" hatası yazdırmasın.
         */
        val DENEME_SONUCU: Sonuc by lazy {
            val kaynaklar = DENEMELER.mapValues { (ad, d) ->
                d.second.replaceFirst("package dis\n", "package dis.${ad.removeSuffix(".kt").lowercase(java.util.Locale.ROOT)}\n")
            }
            derle(kaynaklar).also {
                assertTrue("denemeler derlenmemeliydi:\n${it.cikti}", it.cikis != 0)
            }
        }

        /** Bu modülün sınıfları + Kotlin stdlib + android.jar: dışarıdaki bir modülün göreceği sınıf yolu. */
        private fun sinifYolu(): List<File> = listOf(
            OnayliAlici::class.java, Unit::class.java, Class.forName("android.content.Context"),
        ).map { File(requireNotNull(it.protectionDomain?.codeSource?.location) { it.name }.toURI()) }.distinct()

        /** Argüman dosyası için tırnaklı yol(lar); ters bölü kaçış sayılmasın diye `/`. */
        private fun yol(s: String) = "\"" + s.replace('\\', '/') + "\""
        private fun yol(f: File) = yol(f.absolutePath)

        fun derle(dosyalar: Map<String, String>): Sonuc {
            val derleyici = System.getProperty("turne.kotlin.derleyici")
            if (derleyici.isNullOrEmpty()) fail("turne.kotlin.derleyici yok: test Gradle ile (:turne:testDebugUnitTest) koşmalı")
            val dizin = Files.createTempDirectory("turne-sinir").toFile()
            try {
                val kaynaklar = dosyalar.map { (ad, metin) -> File(dizin, ad).also { it.writeText(metin, Charsets.UTF_8) } }
                val javaArg = File(dizin, "java.arg")
                javaArg.writeText(
                    "-cp\n" + yol(derleyici!!) +
                        "\norg.jetbrains.kotlin.cli.jvm.K2JVMCompiler\n",
                )
                val kotlinArg = File(dizin, "kotlinc.arg")
                kotlinArg.writeText(
                    listOf(
                        "-no-stdlib", "-no-reflect", "-module-name", "sinir_denemesi", "-jvm-target", "17",
                        "-d", yol(File(dizin, "cikti")),
                        "-classpath", yol(sinifYolu().joinToString(File.pathSeparator) { it.absolutePath }),
                    ).joinToString("\n") + "\n" + kaynaklar.joinToString("\n") { yol(it) } + "\n",
                )
                val java = File(System.getProperty("java.home"), "bin/java").absolutePath
                val p = ProcessBuilder(java, "@" + javaArg.absolutePath, "@" + kotlinArg.absolutePath)
                    .directory(dizin).redirectErrorStream(true).start()
                val cikti = p.inputStream.bufferedReader(Charsets.UTF_8).readText()
                if (!p.waitFor(5, TimeUnit.MINUTES)) {
                    p.destroyForcibly()
                    fail("derleyici zaman aşımı")
                }
                return Sonuc(p.exitValue(), cikti)
            } finally {
                dizin.deleteRecursively()
            }
        }
    }
}
