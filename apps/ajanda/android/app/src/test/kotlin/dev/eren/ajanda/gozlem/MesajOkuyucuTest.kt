package dev.eren.ajanda.gozlem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "Metne yalnız `MesajOkuyucu` dokunur ve anahtar kapalıyken o da dokunmaz" sözünü derlenmiş koddan sabitler
 * (EZBER.md §3.3, §6.4 d). Bir sonraki düzenlemenin sözü sessizce delmemesi için her kural ayrı ve dar:
 *
 * 1. **Kapı ilk komuttur.** `oku`'nun bayt kodu, derleyicinin parametre denetimlerinden sonra `MesajKapisi.acikMi()`
 *    çağrısı, `ifne` ve `aconst_null; areturn` ile başlar: kapı kapalıyken başka hiçbir komut çalışmaz.
 * 2. **Tek giriş.** `MesajOkuyucu`'nun `oku`, `<init>`, `<clinit>` dışındaki bütün yöntemleri private; iç sınıfı yok
 *    (lambda gövdesi de private yöntemdir). Kapısız ikinci bir giriş eklemek bu sınamayı kırar.
 * 3. **Kapının tek yazanı.** `MesajKapisi.ayarla`'ya yalnız `MesajPlanDefteri` başvurur.
 * 4. **Metnin gittiği yer.** `MesajOkuyucu`'nun her üye başvurusu [OKUYUCU_IZINLI]'de: metin yalnız tanıyıcıya,
 *    parmak izine ve dize işlemlerine gider; günlük, dosya, ağ, yansıma yoktur.
 * 5. **Metne giden ad başka yerde yok.** Uygulamanın öteki sınıflarında bildirimin ek alanları, ileti listesi,
 *    `MessagingStyle` ve `Person` tipleri, `android.text` gibi anahtarlar geçmez.
 * 6. **Saklayanlar girdiyi görmez.** Depoya yazan ve plan taşıyan sınıflar `Notification` ve `Bundle` tipine
 *    başvurmaz; tanıyıcı paketi (`ezber/plan`) dosyaya, ağa, günlüğe dokunmaz.
 *
 * Neyi kanıtlayamaz: yerel (JNI) kod, çalışırken yüklenen kod, başka bir sınıfta çalışırken birleştirilen adla yansıma.
 */
class MesajOkuyucuTest {
    private val okuyucu = "dev/eren/ajanda/gozlem/MesajOkuyucu"
    private val kapi = SinifDosyasi.Uye("dev/eren/ajanda/gozlem/MesajKapisi", "acikMi", "()Z")
    private val parametreDenetimi = SinifDosyasi.Uye("kotlin/jvm/internal/Intrinsics", "checkNotNullParameter", "(Ljava/lang/Object;Ljava/lang/String;)V")

    private fun sinif(): SinifDosyasi {
        val d = SinifDosyasi.derlenmisler(MesajOkuyucu::class.java)
        assertEquals("MesajOkuyucu'nun iç sınıfı olmamalı", setOf("MesajOkuyucu.class"), d.keys)
        return SinifDosyasi(d.getValue("MesajOkuyucu.class"))
    }

    private fun u(b: ByteArray, i: Int) = b[i].toInt() and 0xff
    private fun u16(b: ByteArray, i: Int) = (u(b, i) shl 8) or u(b, i + 1)

    /** Kural 1: kapı, parametre denetimlerinden sonraki ilk komut. Döner: kapı çağrısının konumu. */
    private fun kapiKonumu(s: SinifDosyasi): Int {
        val oku = s.yontemler.single { it.ad == "oku" }
        val k = checkNotNull(oku.kod)
        var i = 0
        while (true) {
            val bas = i
            i += when (u(k, i)) {
                in 0x2a..0x2d -> 1
                0x19 -> 2
                else -> break
            }
            i += when (u(k, i)) {
                0x12 -> 2
                0x13 -> 3
                else -> { i = bas; break }
            }
            if (u(k, i) == 0xb8 && s.uye(u16(k, i + 1)) == parametreDenetimi) i += 3 else { i = bas; break }
        }
        assertEquals("ilk komut kapı çağrısı (invokestatic) olmalı", 0xb8, u(k, i))
        assertEquals(kapi, s.uye(u16(k, i + 1)))
        assertEquals("kapıdan sonra ifne", 0x9a, u(k, i + 3))
        assertTrue("ifne ileri atlamalı", u16(k, i + 4) in 5..0x7fff)
        assertEquals("kapı kapalıysa aconst_null", 0x01, u(k, i + 6))
        assertEquals("kapı kapalıysa areturn", 0xb0, u(k, i + 7))
        return i
    }

    @Test
    fun kapiIlkKomut() {
        assertTrue(kapiKonumu(sinif()) >= 0)
    }

    @Test
    fun tekGirisKapiliYontem() {
        val s = sinif()
        val acik = s.yontemler.filter { !it.ozel && it.ad != "<init>" && it.ad != "<clinit>" }.map { it.ad }
        assertEquals("private olmayan tek yöntem oku", listOf("oku"), acik)
        // Kapının başka bir yolla açılamadığı: okuyucu kapıyı yalnız okur.
        assertTrue(s.uyeler.none { it.sahip == "dev/eren/ajanda/gozlem/MesajKapisi" && it.ad != "acikMi" })
    }

    @Test
    fun kapiyiYalnizDefterYazar() {
        val yazanlar = SinifDosyasi.uygulama(MesajOkuyucu::class.java)
            .filter { s -> s.uyeler.any { it.sahip == "dev/eren/ajanda/gozlem/MesajKapisi" && it.ad == "ayarla" } }
            .map { it.ad }.toSet()
        assertEquals(setOf("dev/eren/ajanda/gozlem/MesajPlanDefteri"), yazanlar)
    }

    @Test
    fun okuyucununButunBasvurulariIzinli() {
        val s = sinif()
        val fazla = s.uyeler.map { it.toString() }.filter { it !in OKUYUCU_IZINLI && !it.startsWith("$okuyucu.") }.sorted()
        assertTrue("izin listesinde olmayan başvurular:\n" + fazla.joinToString("\n"), fazla.isEmpty())
        val dinamik = s.dinamik.filter { it !in OKUYUCU_DINAMIK }
        assertTrue("izinsiz invokedynamic: $dinamik", dinamik.isEmpty())
        // Sınama bir şey görüyor: ileti listesi okunuyor, metin tanıyıcıya gidiyor.
        assertTrue("android.messages" in s.dizeler)
        assertTrue(s.uyeler.any { it.ad == "isle" && it.sahip == "dev/eren/ajanda/ezber/plan/PlanTakipcisi" })
    }

    @Test
    fun metneGidenAdlarYalnizOkuyucuda() {
        val yasakSahip = listOf(
            "android/app/Notification\$MessagingStyle", "androidx/core/app/NotificationCompat\$MessagingStyle",
            "android/app/Person", "androidx/core/app/Person", "android/app/Notification\$Action", "android/app/RemoteInput",
        )
        val yasakUye = setOf(
            "android/app/Notification" to "extras", "android/app/Notification" to "tickerText",
            "androidx/core/app/NotificationCompat" to "getExtras", "android/os/Bundle" to "getCharSequence",
            "android/os/Bundle" to "getCharSequenceArray", "android/os/Bundle" to "getParcelableArray",
        )
        val anahtar = Regex("^android\\.(title|text|bigText|subText|summaryText|infoText|textLines|messages|historic|conversationTitle|people|selfDisplayName|messagingUser|template|isGroupConversation)")
        val ihlal = ArrayList<String>()
        val hepsi = SinifDosyasi.uygulama(MesajOkuyucu::class.java)
        assertTrue(hepsi.size > 200)
        for (s in hepsi) {
            if (s.ad == okuyucu) continue
            // Uygulamanın kendi bildirimlerini (NotificationManager.getActiveNotifications yalnız kendi bildirimlerini
            // döner) okuyan sınıf; dinleyici tipine dokunmaz (BildirimDinleyiciTest.KENDI_BILDIRIMLERI ile aynı koşul).
            val kendi = s.ad == "dev/eren/ajanda/alarm/Bildirimler" &&
                s.uyeler.any { it.sahip == "android/app/NotificationManager" && it.ad == "getActiveNotifications" } &&
                s.utf8.none { "NotificationListenerService" in it }
            for (m in s.uyeler) {
                if (yasakSahip.any { m.sahip == it || m.sahip.startsWith("$it\$") }) ihlal += "${s.ad}: $m"
                if ((m.sahip to m.ad) in yasakUye && !(kendi && m.ad == "extras")) ihlal += "${s.ad}: $m"
            }
            for (d in s.dizeler) if (anahtar.containsMatchIn(d)) ihlal += "${s.ad}: \"$d\""
        }
        assertTrue("metne giden ad okuyucu dışında:\n" + ihlal.joinToString("\n"), ihlal.isEmpty())
    }

    /**
     * Kural 5'in boşlukları (bağımsız inceleme): metne ek alan anahtarı ve yasak tip olmadan da ulaşılır;
     * `NotificationCompat.getContentText`, `Notification.Builder.recoverBuilder(..).getExtras()`, `actions` dizisi,
     * `RemoteViews` alanları, `writeToParcel`/`clone` ile kopya. Bunlar okuyucu dışında hiçbir sınıfta geçmez.
     * Ayrıca yabancı bildirime dokunan sınıflar sabittir: `Notification` ya da `StatusBarNotification` tipini anan her
     * sınıf [BILDIRIM_TIPINI_ANANLAR]'da; yeni bir sınıfın bildirim nesnesi alması bu listeyi değiştirmeyi gerektirir.
     */
    @Test
    fun metneGidenDolayliYollarYalnizOkuyucuda() {
        val hepsi = SinifDosyasi.uygulama(MesajOkuyucu::class.java)
        val ihlal = ArrayList<String>()
        val ananlar = sortedSetOf<String>()
        for (s in hepsi) {
            if (s.ad == okuyucu) continue
            ihlal += dolayliYollar(s)
            if (bildirimTipiniAnar(s)) ananlar += s.ad.substringBefore('$')
        }
        assertTrue("metne giden dolaylı yol okuyucu dışında:\n" + ihlal.joinToString("\n"), ihlal.isEmpty())
        assertEquals("bildirim tipini anan sınıflar değişti; yeni sınıfın metne dokunmadığını gösterin", BILDIRIM_TIPINI_ANANLAR, ananlar)
    }

    /** Sınama boşa geçmiyor: aynı denetim, metni dolaylı okuyan uydurma bir sınıfı yakalar. */
    @Test
    fun dolayliYolDenetimiYakalar() {
        val s = SinifDosyasi(SinifDosyasi.derlenmisler(DolayliOkuyanOrnek::class.java).getValue("MesajOkuyucuTest\$DolayliOkuyanOrnek.class"))
        assertEquals(2, dolayliYollar(s).size)
        assertTrue(bildirimTipiniAnar(s))
    }

    /** Yalnız bu sınamanın girdisi; uygulamada yoktur. */
    private class DolayliOkuyanOrnek {
        fun metin(n: android.app.Notification): CharSequence? = androidx.core.app.NotificationCompat.getContentText(n)
        fun eylemler(n: android.app.Notification): Int = n.actions?.size ?: 0
    }

    private fun bildirimTipiniAnar(s: SinifDosyasi) =
        s.utf8.any { "android/app/Notification;" in it || it == "android/app/Notification" || "android/service/notification/StatusBarNotification" in it }

    private fun dolayliYollar(s: SinifDosyasi): List<String> {
        val yasak = setOf(
            "android/app/Notification" to "actions", "android/app/Notification" to "publicVersion",
            "android/app/Notification" to "contentView", "android/app/Notification" to "bigContentView",
            "android/app/Notification" to "headsUpContentView", "android/app/Notification" to "tickerView",
            "android/app/Notification" to "largeIcon", "android/app/Notification" to "getLargeIcon",
            "android/app/Notification" to "writeToParcel", "android/app/Notification" to "clone",
            "android/app/Notification" to "getSettingsText",
            "android/app/Notification\$Builder" to "recoverBuilder", "android/app/Notification\$Builder" to "getExtras",
            "androidx/core/app/NotificationCompat" to "getContentTitle", "androidx/core/app/NotificationCompat" to "getContentText",
            "androidx/core/app/NotificationCompat" to "getContentInfo", "androidx/core/app/NotificationCompat" to "getSubText",
            "androidx/core/app/NotificationCompat" to "getAction", "androidx/core/app/NotificationCompat" to "getInvisibleActions",
            "androidx/core/app/NotificationCompat\$Builder" to "getExtras",
            "android/service/notification/StatusBarNotification" to "clone",
            "android/service/notification/StatusBarNotification" to "writeToParcel",
            "android/os/Bundle" to "keySet", "android/os/BaseBundle" to "keySet",
        )
        return s.uyeler.filter { (it.sahip to it.ad) in yasak }.map { "${s.ad}: $it" }
    }

    @Test
    fun saklayanlarGirdiyiGormezTaniyiciDisariDokunmaz() {
        val hepsi = SinifDosyasi.uygulama(MesajOkuyucu::class.java)
        val saklayanlar = hepsi.filter { s ->
            s.ad.startsWith("dev/eren/ajanda/gozlem/MesajPlan") || s.ad.startsWith("dev/eren/ajanda/gozlem/Plan") ||
                s.ad.startsWith("dev/eren/ajanda/gozlem/BildirimDefteri") || s.ad.startsWith("dev/eren/ajanda/gozlem/GozlemDeposu") ||
                s.ad.startsWith("dev/eren/ajanda/gozlem/DosyaGozlemDeposu") || s.ad.startsWith("dev/eren/ajanda/ezber/plan/") ||
                s.ad.startsWith("dev/eren/ajanda/ekran/sahne/ezber/PlanFis") || s.ad.startsWith("dev/eren/ajanda/ekran/sahne/ezber/AndroidPlanFis")
        }
        assertTrue(saklayanlar.any { it.ad == "dev/eren/ajanda/gozlem/MesajPlanDefteri" })
        val ihlal = ArrayList<String>()
        for (s in saklayanlar) for (t in s.utf8) {
            if ("android/app/Notification" in t || "android/os/Bundle" in t) ihlal += "${s.ad}: $t"
        }
        val disari = listOf("java/io/", "java/nio/", "java/net/", "android/util/Log", "kotlin/io/", "java/lang/reflect/", "android/content/")
        for (s in hepsi.filter { it.ad.startsWith("dev/eren/ajanda/ezber/plan/") }) for (m in s.uyeler) {
            if (disari.any { m.sahip.startsWith(it) } || (m.sahip == "java/lang/System" && m.ad in setOf("out", "err"))) ihlal += "${s.ad}: $m"
        }
        assertTrue(ihlal.joinToString("\n"), ihlal.isEmpty())
    }

    /** Aktarılan tipler metin alanı taşımaz: alanları sabit. */
    @Test
    fun aktarilanTiplerinAlanlari() {
        fun alanlar(c: Class<*>) = c.declaredFields.filter { !java.lang.reflect.Modifier.isStatic(it.modifiers) }.map { it.name }.toSet()
        assertEquals(setOf("adaylar"), alanlar(PlanOkumasi::class.java))
        assertEquals(setOf("paket", "bulgu"), alanlar(PlanAdayi::class.java))
        assertEquals(
            setOf("sinif", "yol", "konusma", "secenekler", "gun", "gunBolumu", "saatDilimi", "etkinlik", "yerTuru", "baslik", "ifade", "iletiAni", "teklifAni", "gerekceler"),
            alanlar(dev.eren.ajanda.ezber.plan.PlanBulgusu::class.java),
        )
        assertEquals(setOf("kimlik", "ad", "grup"), alanlar(dev.eren.ajanda.ezber.plan.Konusma::class.java))
    }

    @Test
    fun kapiSureceKapaliBaslar() {
        // Yeni bir sınıf yükleyicide nesne ilk kez kurulunca kapı kapalı.
        val y = object : ClassLoader(null) {}
        val c = Class.forName("dev.eren.ajanda.gozlem.MesajKapisi", true, java.net.URLClassLoader(arrayOf(MesajKapisi::class.java.protectionDomain.codeSource.location), y))
        assertEquals(false, c.getMethod("acikMi").invoke(null))
    }

    private companion object {
        /** `Notification` ya da `StatusBarNotification` tipini anan sınıflar (iç sınıflar dış sınıfın adıyla). */
        val BILDIRIM_TIPINI_ANANLAR: Set<String> = sortedSetOf(
            // Uygulamanın kendi bildirimlerini kurar ve yalnız kendi etkin bildirimlerini okur (kural 5'teki istisna).
            "dev/eren/ajanda/alarm/Bildirimler",
            // Dinleyici: kendi izin listesi BildirimDinleyiciTest'te; nesneyi yalnız MesajOkuyucu.oku'ya verir.
            "dev/eren/ajanda/gozlem/BildirimDinleyici",
        )

        /** `MesajOkuyucu`'nun başvurabileceği her üye (sahip.adTanım). Eklemek sözü değiştirmektir. */
        val OKUYUCU_IZINLI: Set<String> = setOf(
            "dev/eren/ajanda/gozlem/MesajKapisi.acikMi()Z",
            "kotlin/jvm/internal/Intrinsics.checkNotNullParameter(Ljava/lang/Object;Ljava/lang/String;)V",
            "kotlin/jvm/internal/Intrinsics.checkNotNullExpressionValue(Ljava/lang/Object;Ljava/lang/String;)V",
            "kotlin/jvm/internal/Intrinsics.areEqual(Ljava/lang/Object;Ljava/lang/Object;)Z",
            "kotlin/jvm/internal/Intrinsics.checkNotNull(Ljava/lang/Object;)V",
            "java/lang/Object.<init>()V",
            // Bildirimden: ek alanlar ve kategori; ek alanlardan dize, mantıksal, sayı, dizi ve kişi anahtarı.
            "android/app/Notification.extrasLandroid/os/Bundle;",
            "android/app/Notification.categoryLjava/lang/String;",
            "android/os/Bundle.getString(Ljava/lang/String;)Ljava/lang/String;",
            "android/os/Bundle.containsKey(Ljava/lang/String;)Z",
            "android/os/Bundle.getBoolean(Ljava/lang/String;)Z",
            "android/os/Bundle.getCharSequence(Ljava/lang/String;)Ljava/lang/CharSequence;",
            "android/os/Bundle.getParcelableArray(Ljava/lang/String;)[Landroid/os/Parcelable;",
            "android/os/Bundle.getParcelable(Ljava/lang/String;)Landroid/os/Parcelable;",
            "android/os/Bundle.getLong(Ljava/lang/String;)J",
            "android/app/Person.getKey()Ljava/lang/String;",
            // Konuşma: ad ve kimlik (anahtarlı özet), uygulama türü.
            "dev/eren/ajanda/gozlem/KonusmaKimligi.INSTANCELdev/eren/ajanda/gozlem/KonusmaKimligi;",
            "dev/eren/ajanda/gozlem/KonusmaKimligi.ad(Ljava/lang/String;)Ljava/lang/String;",
            "dev/eren/ajanda/gozlem/KonusmaKimligi.kimlik([BLjava/lang/String;Ljava/lang/String;)Ljava/lang/String;",
            "dev/eren/ajanda/gozlem/UygulamaTurleri.INSTANCELdev/eren/ajanda/gozlem/UygulamaTurleri;",
            "dev/eren/ajanda/gozlem/UygulamaTurleri.tur\$default(Ldev/eren/ajanda/gozlem/UygulamaTurleri;Ljava/lang/String;Ljava/lang/Integer;ZZILjava/lang/Object;)Ldev/eren/ajanda/gozlem/UygulamaTuru;",
            "dev/eren/ajanda/gozlem/UygulamaTuru.MESAJLdev/eren/ajanda/gozlem/UygulamaTuru;",
            // Bağlam: dışlananlar, tuz, görülen izler, takipçi.
            "dev/eren/ajanda/gozlem/PlanBaglami.getDislanan()Ljava/util/Set;",
            "dev/eren/ajanda/gozlem/PlanBaglami.getTuz()[B",
            "dev/eren/ajanda/gozlem/PlanBaglami.getGorulen()Ljava/util/Map;",
            "dev/eren/ajanda/gozlem/PlanBaglami.getTakipci()Ldev/eren/ajanda/ezber/plan/PlanTakipcisi;",
            // Metnin gittiği yerler: tanıyıcı ve parmak izi.
            "dev/eren/ajanda/ezber/plan/Konusma.<init>(Ljava/lang/String;Ljava/lang/String;Z)V",
            "dev/eren/ajanda/ezber/plan/Ileti.<init>(Ljava/lang/String;Ljava/time/Instant;Ldev/eren/ajanda/ezber/plan/GonderenTuru;)V",
            "dev/eren/ajanda/ezber/plan/Ileti.getMetin()Ljava/lang/String;",
            "dev/eren/ajanda/ezber/plan/Ileti.getAn()Ljava/time/Instant;",
            "dev/eren/ajanda/ezber/plan/Ileti.getGonderen()Ldev/eren/ajanda/ezber/plan/GonderenTuru;",
            "dev/eren/ajanda/ezber/plan/GonderenTuru.BENLdev/eren/ajanda/ezber/plan/GonderenTuru;",
            "dev/eren/ajanda/ezber/plan/GonderenTuru.KARSILdev/eren/ajanda/ezber/plan/GonderenTuru;",
            "dev/eren/ajanda/ezber/plan/GonderenTuru.BILINMIYORLdev/eren/ajanda/ezber/plan/GonderenTuru;",
            "dev/eren/ajanda/ezber/plan/IletiParmakIzi.INSTANCELdev/eren/ajanda/ezber/plan/IletiParmakIzi;",
            "dev/eren/ajanda/ezber/plan/IletiParmakIzi.hesapla([BLjava/lang/String;Ldev/eren/ajanda/ezber/plan/GonderenTuru;Ljava/time/Instant;Ljava/lang/String;)Ljava/lang/String;",
            "dev/eren/ajanda/ezber/plan/PlanTakipcisi.isle(Ldev/eren/ajanda/ezber/plan/Konusma;Ldev/eren/ajanda/ezber/plan/Ileti;)Ljava/util/List;",
            // Çıktı: metinsiz tipler.
            "dev/eren/ajanda/gozlem/PlanAdayi.<init>(Ljava/lang/String;Ldev/eren/ajanda/ezber/plan/PlanBulgusu;)V",
            "dev/eren/ajanda/gozlem/PlanOkumasi.<init>(Ljava/util/List;)V",
            // Dize ve koleksiyon işlemleri (yalnız bellek).
            "java/lang/StringBuilder.<init>(Ljava/lang/CharSequence;)V",
            "java/lang/StringBuilder.<init>()V",
            "java/lang/StringBuilder.append(Ljava/lang/String;)Ljava/lang/StringBuilder;",
            "java/lang/StringBuilder.toString()Ljava/lang/String;",
            "java/lang/String.toLowerCase(Ljava/util/Locale;)Ljava/lang/String;",
            "java/util/Locale.ROOTLjava/util/Locale;",
            "java/time/Instant.ofEpochMilli(J)Ljava/time/Instant;",
            "kotlin/text/Regex.<init>(Ljava/lang/String;)V",
            "kotlin/text/Regex.matches(Ljava/lang/CharSequence;)Z",
            "kotlin/text/Regex.containsMatchIn(Ljava/lang/CharSequence;)Z",
            "java/util/ArrayList.<init>()V",
            "java/util/ArrayList.add(Ljava/lang/Object;)Z",
            "java/util/ArrayList.size()I",
            "java/util/List.size()I",
            "java/util/List.iterator()Ljava/util/Iterator;",
            "java/util/Iterator.hasNext()Z",
            "java/util/Iterator.next()Ljava/lang/Object;",
            "java/util/Set.contains(Ljava/lang/Object;)Z",
            "java/util/Map.containsKey(Ljava/lang/Object;)Z",
            "java/util/Map.put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;",
            "java/lang/Long.valueOf(J)Ljava/lang/Long;",
            "java/lang/Boolean.booleanValue()Z",
            "java/lang/Boolean.valueOf(Z)Ljava/lang/Boolean;",
            "java/util/ArrayList.get(I)Ljava/lang/Object;",
            "java/util/ArrayList.iterator()Ljava/util/Iterator;",
            "java/lang/invoke/StringConcatFactory.makeConcatWithConstants(Ljava/lang/invoke/MethodHandles\$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/invoke/CallSite;",
            "java/util/ArrayList.add(ILjava/lang/Object;)V",
            "java/time/Instant.isAfter(Ljava/time/Instant;)Z",
        )

        val OKUYUCU_DINAMIK: Set<Pair<String, String>> = setOf(
            "makeConcatWithConstants" to "(Ljava/lang/String;)Ljava/lang/String;",
        )
    }
}
