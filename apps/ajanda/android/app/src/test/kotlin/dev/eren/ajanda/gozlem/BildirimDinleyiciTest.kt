package dev.eren.ajanda.gozlem

import android.service.notification.NotificationListenerService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * "Bildirim metni okunmaz" sözünü bildirim sayıları dinleyicisinde sabitler (EZBER.md §3.2, §6.4): dinleyicinin
 * derlenmiş kodunun sabit havuzu çözülür ve bildirime, sıralamaya ve konuşma kısayoluna dair **her** üye başvurusu bir
 * izin listesiyle karşılaştırılır. Listede olmayan bir alanı (başlık, metin, `extras`, ileti listesi, kişiler, simge,
 * eylemler, görünümler) okuyan bir satır bu sınamayı kırar; sınamayı gevşetmek sözü değiştirmektir ve kaynak satırının
 * metni ("Bildirim metni okunmaz.") onunla birlikte değişmelidir.
 *
 * `MedyaDinleyiciTest` ayrıdır ve değişmez: çalan medyanın dinleyicisi bildirimlere hiç dokunmaz.
 *
 * Neyi kanıtlar: dinleyicinin her üye başvurusu ve her `invokedynamic`'i tanımıyla izin listesindedir (yardımcıya,
 * uzantıya, yansımaya, `Object.toString`'e, dize birleştirmeye, taban sınıfın `this` üzerinden çağrılan yöntemine giden
 * yol listeyi değiştirmeden açılamaz; `BildirimSizintiOrnekleri.kt` bunu denetleyicinin kendisine sınatır) ve
 * uygulamada bildirim ve sıralama tiplerinin geçtiği tek dinleyici sınıfı budur. Neyi kanıtlayamaz: yerel (JNI) kod
 * ya da çalışırken yüklenen kod; başka bir sınıfta çalışırken birleştirilen adla yansıma; izinli alanların (kısayolun
 * kısa adı, paket) içine uygulamanın gerçekte ne koyduğu (cihazda doğrulanır).
 */
class BildirimDinleyiciTest {
    private val sinif = BildirimDinleyici::class.java

    /** Başvurulan bir üye: sahibi, adı ve JVM tanımı (bağımsız değişken ve dönüş tipleri). */
    private data class Uye(val sahip: String, val ad: String, val tanim: String)

    /**
     * Sınıf dosyasından çözülenler: başvurulan üyeler (sahip, ad), aynılarının tanımlı hâli ([tamUyeler]),
     * `invokedynamic` girdileri (ad ve tanım: lambda ve dize birleştirme), sınıf adları, dize sabitleri, bütün Utf8
     * girdileri, üst sınıf ve sınıfın kendi tanımladığı alan ve yöntem adları.
     */
    private class Havuz(
        val uyeler: Set<Pair<String, String>>,
        val tamUyeler: Set<Uye>,
        val dinamik: Set<Pair<String, String>>,
        val siniflar: Set<String>,
        val dizeler: Set<String>,
        val utf8: Set<String>,
        val ad: String,
        val ust: String?,
        val tanimlilar: Set<String>,
    )

    private fun havuz(bayt: ByteArray): Havuz {
        val g = DataInputStream(ByteArrayInputStream(bayt))
        check(g.readInt() == 0xCAFEBABE.toInt()) { "sınıf dosyası değil" }
        g.readUnsignedShort()
        g.readUnsignedShort()
        val n = g.readUnsignedShort()
        val utf = HashMap<Int, String>()
        val sinifAdi = HashMap<Int, Int>()
        val dize = ArrayList<Int>()
        val ref = ArrayList<Pair<Int, Int>>()
        val indy = ArrayList<Int>()
        val ad = HashMap<Int, Pair<Int, Int>>()
        var i = 1
        while (i < n) {
            when (val etiket = g.readUnsignedByte()) {
                1 -> utf[i] = g.readUTF()
                3, 4 -> g.readInt()
                5, 6 -> {
                    g.readLong()
                    i++
                }
                7 -> sinifAdi[i] = g.readUnsignedShort()
                8 -> dize += g.readUnsignedShort()
                9, 10, 11 -> ref += g.readUnsignedShort() to g.readUnsignedShort()
                12 -> ad[i] = g.readUnsignedShort() to g.readUnsignedShort()
                15 -> {
                    g.readUnsignedByte()
                    g.readUnsignedShort()
                }
                16, 19, 20 -> g.readUnsignedShort()
                17, 18 -> {
                    g.readUnsignedShort()
                    indy += g.readUnsignedShort()
                }
                else -> error("bilinmeyen sabit etiketi $etiket")
            }
            i++
        }
        g.readUnsignedShort()
        val bu = utf.getValue(sinifAdi.getValue(g.readUnsignedShort()))
        val ust = g.readUnsignedShort().takeIf { it != 0 }?.let { utf.getValue(sinifAdi.getValue(it)) }
        repeat(g.readUnsignedShort()) { g.readUnsignedShort() }
        val tanimlilar = HashSet<String>()
        repeat(2) {
            repeat(g.readUnsignedShort()) {
                g.readUnsignedShort()
                tanimlilar += utf.getValue(g.readUnsignedShort())
                g.readUnsignedShort()
                repeat(g.readUnsignedShort()) {
                    g.readUnsignedShort()
                    g.skipBytes(g.readInt())
                }
            }
        }
        val tam = ref.map { (s, nt) ->
            val (a, t) = ad.getValue(nt)
            Uye(utf.getValue(sinifAdi.getValue(s)), utf.getValue(a), utf.getValue(t))
        }.toSet()
        val dinamik = indy.map { nt -> ad.getValue(nt).let { (a, t) -> utf.getValue(a) to utf.getValue(t) } }.toSet()
        return Havuz(
            tam.map { it.sahip to it.ad }.toSet(), tam, dinamik, sinifAdi.values.map { utf.getValue(it) }.toSet(),
            dize.map { utf.getValue(it) }.toSet(), utf.values.toSet(), bu, ust, tanimlilar,
        )
    }

    /**
     * Dinleyici sınıfının (ve iç sınıflarının) **bütün** başvurularını denetler; döner: ihlaller (boşsa temiz).
     * - Bildirim tiplerinin üyeleri: yalnız [izinli].
     * - Sınıfın kendisine (ya da iç sınıfına) başvuru: yalnız orada tanımlı üyeler ve taban sınıftan [TABAN_IZINLI]
     *   (`this` üzerinden çağrılan taban yöntemin sahibi dinleyicinin kendisidir: `getActiveNotifications` böyle gelir).
     * - Taban sınıflar ([TABANLAR]) üzerinden: yalnız [TABAN_IZINLI].
     * - Öteki her başvuru tanımıyla birlikte [GENEL_IZINLI]'de olmalı: yardımcıya, uzantıya, yansımaya, `toString`'e,
     *   dize birleştirmeye giden her yol listeyi değiştirmeyi gerektirir.
     * - `invokedynamic` (lambda, dize birleştirme): ad ve tanım [DINAMIK_IZINLI]'de olmalı.
     */
    private fun ihlaller(siniflar: Map<String, ByteArray>): List<String> {
        val havuzlar = siniflar.values.map(::havuz)
        val kendi = havuzlar.map { it.ad }.toSet()
        val tanimli = havuzlar.flatMap { it.tanimlilar }.toSet()
        val sonuc = ArrayList<String>()
        for (h in havuzlar) {
            for (u in h.tamUyeler) {
                val izin = izinli[u.sahip]
                val tamam = when {
                    izin != null -> u.ad in izin
                    u.sahip in kendi -> u.ad in tanimli || u.ad in TABAN_IZINLI
                    u.sahip in TABANLAR -> u.ad in TABAN_IZINLI
                    else -> "${u.sahip}.${u.ad}${u.tanim}" in GENEL_IZINLI
                }
                if (!tamam) sonuc += "${h.ad}: ${u.sahip}.${u.ad}${u.tanim}"
            }
            for (d in h.dinamik) if (d !in DINAMIK_IZINLI) sonuc += "${h.ad}: invokedynamic ${d.first}${d.second}"
        }
        return sonuc
    }

    private companion object {
        val TABANLAR = setOf(
            "android/service/notification/NotificationListenerService", "android/app/Service",
            "android/content/ContextWrapper", "android/content/Context",
        )

        /** Uygulamanın yalnız kendi bildirimlerini okuyan sınıfları (kaçırılan alarm özeti). */
        val KENDI_BILDIRIMLERI = setOf("dev/eren/ajanda/alarm/Bildirimler")

        /** Taban sınıftan kullanılanlar: kurucu, `super.onDestroy()`, uygulama bağlamı ve kendi paket adı. */
        val TABAN_IZINLI = setOf("<init>", "onDestroy", "getApplicationContext", "getPackageName")

        /**
         * Dinleyicinin bildirim tipleri dışında yaptığı her çağrı, tanımıyla (`sahip.adTanım`). `Object` alan genel yöntemler yalnız
         * zararsızlar (eşitlik ve boşluk denetimi, tek öğeli liste): `Object.toString` **yoktur** (kısa ad
         * `StringBuilder(CharSequence)` ile dizeye çevrilir), yansıma yoktur.
         */
        val GENEL_IZINLI: Set<String> = setOf(
            "java/lang/Object.<init>()V",
            "java/lang/Object.getClass()Ljava/lang/Class;",
            "java/lang/Class.getSimpleName()Ljava/lang/String;",
            "java/lang/Integer.valueOf(I)Ljava/lang/Integer;",
            "java/lang/System.currentTimeMillis()J",
            "java/lang/StringBuilder.<init>(Ljava/lang/CharSequence;)V",
            "java/lang/StringBuilder.toString()Ljava/lang/String;",
            "java/util/concurrent/ExecutorService.execute(Ljava/lang/Runnable;)V",
            "java/lang/invoke/LambdaMetafactory.metafactory(Ljava/lang/invoke/MethodHandles\$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;",
            "java/lang/invoke/StringConcatFactory.makeConcatWithConstants(Ljava/lang/invoke/MethodHandles\$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/invoke/CallSite;",
            "kotlin/collections/CollectionsKt.emptyList()Ljava/util/List;",
            "kotlin/collections/CollectionsKt.listOf(Ljava/lang/Object;)Ljava/util/List;",
            "kotlin/jvm/internal/Intrinsics.areEqual(Ljava/lang/Object;Ljava/lang/Object;)Z",
            "kotlin/jvm/internal/Intrinsics.checkNotNull(Ljava/lang/Object;)V",
            "kotlin/jvm/internal/Intrinsics.checkNotNullExpressionValue(Ljava/lang/Object;Ljava/lang/String;)V",
            "android/os/Build\$VERSION.SDK_INTI",
            "android/os/Process.myUserHandle()Landroid/os/UserHandle;",
            "android/util/Log.w(Ljava/lang/String;Ljava/lang/String;)I",
            // Kendi tipleri: hepsinin girdisi temel tip ya da dize; bildirim nesnesi alan yok.
            "dev/eren/ajanda/gozlem/BildirimAni.<init>(JLjava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V",
            "dev/eren/ajanda/gozlem/BildirimBaglantisi.INSTANCELdev/eren/ajanda/gozlem/BildirimBaglantisi;",
            "dev/eren/ajanda/gozlem/BildirimBaglantisi.baglandi(J)V",
            "dev/eren/ajanda/gozlem/BildirimBaglantisi.koptu()V",
            "dev/eren/ajanda/gozlem/BildirimSuzgeci.INSTANCELdev/eren/ajanda/gozlem/BildirimSuzgeci;",
            "dev/eren/ajanda/gozlem/BildirimSuzgeci.kategori(Ljava/lang/String;)Ljava/lang/String;",
            "dev/eren/ajanda/gozlem/BildirimSuzgeci.sayilir(Ljava/lang/String;Ljava/lang/String;ZILjava/lang/Integer;)Z",
            "dev/eren/ajanda/gozlem/BildirimTekillestirici.<init>(IILkotlin/jvm/internal/DefaultConstructorMarker;)V",
            "dev/eren/ajanda/gozlem/BildirimTekillestirici.yeniMi(Ljava/lang/String;J)Z",
            "dev/eren/ajanda/gozlem/Gozlem.INSTANCELdev/eren/ajanda/gozlem/Gozlem;",
            "dev/eren/ajanda/gozlem/Gozlem.getYurutucu()Ljava/util/concurrent/ExecutorService;",
            "dev/eren/ajanda/gozlem/Gozlem.motor\$default(Ldev/eren/ajanda/gozlem/Gozlem;Landroid/content/Context;Lkotlin/jvm/functions/Function0;ILjava/lang/Object;)Ldev/eren/ajanda/gozlem/GozlemMotoru;",
            "dev/eren/ajanda/gozlem/GozlemMotoru.bildirimler(Ljava/util/List;J)V",
            // "Mesajlardaki planlar" (EZBER.md §3.3): bildirim nesnesini alan tek çağrı MesajOkuyucu.oku'dur; o da kendi
            // kapısını ilk komut olarak yeniden sınar ve kendi izin listesiyle sabitlenir (MesajOkuyucuTest).
            "dev/eren/ajanda/gozlem/MesajKapisi.acikMi()Z",
            "dev/eren/ajanda/gozlem/MesajOkuyucu.oku(Landroid/app/Notification;Ljava/lang/String;JLjava/lang/String;Ljava/lang/String;Ldev/eren/ajanda/gozlem/PlanBaglami;)Ldev/eren/ajanda/gozlem/PlanOkumasi;",
            "dev/eren/ajanda/gozlem/MesajPlanlari.baglam(Landroid/content/Context;)Ldev/eren/ajanda/gozlem/PlanBaglami;",
            "dev/eren/ajanda/gozlem/MesajPlanlari.isle(Landroid/content/Context;Ldev/eren/ajanda/gozlem/PlanOkumasi;)V",
            "dev/eren/ajanda/gozlem/MesajPlanlari.yukle(Landroid/content/Context;)V",
        )

        /** Lambda (motora gönderim: bağlam, anlar, bağlantı anı) ve yalnız dize alan dize birleştirme. */
        val DINAMIK_IZINLI: Set<Pair<String, String>> = setOf(
            "run" to "(Landroid/content/Context;Ljava/util/List;J)Ljava/lang/Runnable;",
            "run" to "(Landroid/content/Context;Landroid/app/Notification;Ljava/lang/String;JLjava/lang/String;Ljava/lang/String;)Ljava/lang/Runnable;",
            "run" to "(Landroid/content/Context;)Ljava/lang/Runnable;",
            "makeConcatWithConstants" to "(Ljava/lang/String;)Ljava/lang/String;",
        )
    }

    /** [c] ve iç sınıflarının derlenmiş hâli (ad -> bayt kodu). */
    private fun derlenmisler(c: Class<*>): Map<String, ByteArray> {
        val on = c.name.replace('.', '/')
        val yukleyici = checkNotNull(c.classLoader)
        val adres = checkNotNull(yukleyici.getResource("$on.class")) { "$on.class bulunamadı" }
        fun bizim(yol: String) = yol == "$on.class" || (yol.startsWith("$on$") && yol.endsWith(".class"))
        val yollar: List<String> = if (adres.protocol == "jar") {
            (adres.openConnection() as java.net.JarURLConnection).jarFile.entries().asSequence().map { it.name }.filter(::bizim).toList()
        } else {
            val dizin = File(adres.toURI()).parentFile!!
            dizin.listFiles()!!.map { on.substringBeforeLast('/') + "/" + it.name }.filter(::bizim)
        }
        return yollar.associate { it.substringAfterLast('/') to yukleyici.getResourceAsStream(it)!!.use { a -> a.readBytes() } }
    }

    private val notification = "android/app/Notification"
    private val sbn = "android/service/notification/StatusBarNotification"
    private val ranking = "android/service/notification/NotificationListenerService\$Ranking"
    private val rankingMap = "android/service/notification/NotificationListenerService\$RankingMap"
    private val kisayol = "android/content/pm/ShortcutInfo"

    /** Okunmasına izin verilen her şey. Bu listeye eklemek, kaynak satırının sözünü değiştirmektir. */
    private val izinli: Map<String, Set<String>> = mapOf(
        // Bildirimin kendisinden yalnız iki alan: kategori ve bayraklar.
        notification to setOf("category", "flags"),
        sbn to setOf("getNotification", "getPackageName", "getPostTime", "getKey", "getUser"),
        ranking to setOf("<init>", "getImportance", "isConversation", "getConversationShortcutInfo"),
        rankingMap to setOf("getRanking"),
        // Konuşma kısayolundan yalnız kimliği ve kısa adı (konuşmanın görünen adı).
        kisayol to setOf("getId", "getShortLabel"),
    )

    @Test
    fun bildirimUyeleriIzinListesinde() {
        val siniflar = derlenmisler(sinif)
        assertTrue("dinleyicinin sınıf dosyası okunmalı", "BildirimDinleyici.class" in siniflar)
        val hepsi = siniflar.values.flatMap { havuz(it).uyeler }.toSet()
        // Sınama gerçekten bir şey görüyor: dinleyici bayrakları ve kısayolun adını okur.
        assertTrue(hepsi.toString(), (notification to "flags") in hepsi && (kisayol to "getShortLabel") in hepsi)
        for ((sahip, ad) in hepsi) {
            val izin = izinli[sahip] ?: continue
            assertTrue("$sahip.$ad okunuyor: izin listesinde yok (bildirim metni okunmaz sözü)", ad in izin)
        }
    }

    /** Dinleyicinin bütün başvuruları izin listelerinde: bildirim tipleri dışından da hiçbir yol açık değil. */
    @Test
    fun dinleyicininButunBasvurulariIzinli() {
        val l = ihlaller(derlenmisler(sinif))
        assertTrue("izin listelerinde olmayan başvurular:\n" + l.sorted().joinToString("\n"), l.isEmpty())
    }

    /**
     * Denetleyicinin kendisi sınanır: bilinen sızıntı yollarının her biri (`BildirimSizintiOrnekleri.kt`; yardımcı,
     * yansıma, dize kalıbı, taban sınıf, lambda, uzantı) en az bir ihlal verir. Eski denetleyici (yalnız bildirim
     * tiplerinin üyelerine bakan) bunların çoğunu geçiriyordu.
     */
    @Test
    fun denetleyiciBilinenSizintiYollariniYakalar() {
        val ornekler = listOf(
            SizintiYardimla::class.java, SizintiYansima::class.java, SizintiDize::class.java, SizintiTaban::class.java,
            SizintiLambda::class.java, SizintiUzanti::class.java,
        )
        val gecen = ornekler.filter { ihlaller(derlenmisler(it)).isEmpty() }.map { it.simpleName }
        assertEquals("denetleyiciden geçen sızıntı örnekleri", emptyList<String>(), gecen)
    }

    /**
     * Uygulamanın bütün derlenmiş sınıfları: başka uygulamaların bildirimine ancak `StatusBarNotification` ya da
     * sıralama tipleriyle ulaşılır (dinleyicinin geri çağrısı, `getActiveNotifications`, `getSnoozedNotifications`,
     * `getCurrentRanking` hep bu tipleri döner). Bu tiplerin geçtiği tek sınıf dinleyicidir; bildirim dinleyicisi
     * olan sınıflar yalnız ikisidir; bildirim ek alanlarının anahtarları (`android.title` …) hiçbir sınıfta geçmez.
     */
    @Test
    fun uygulamadaBildirimeUlasanTekSinifDinleyici() {
        val adres = checkNotNull(sinif.classLoader.getResource(sinif.name.replace('.', '/') + ".class"))
        val on = "dev/eren/ajanda/"
        val dosyalar: List<ByteArray> = if (adres.protocol == "jar") {
            val jar = (adres.openConnection() as java.net.JarURLConnection).jarFile
            jar.entries().asSequence().filter { it.name.startsWith(on) && it.name.endsWith(".class") }
                .map { e -> jar.getInputStream(e).use { it.readBytes() } }.toList()
        } else {
            // .../dev/eren/ajanda/gozlem/BildirimDinleyici.class -> .../dev/eren/ajanda
            File(File(adres.toURI()).parentFile, "..").canonicalFile.walkTopDown()
                .filter { it.isFile && it.name.endsWith(".class") }.map { it.readBytes() }.toList()
        }
        assertTrue("uygulamanın sınıfları bulunamadı: $adres", dosyalar.size > 200)
        val tipler = listOf(sbn, ranking, rankingMap)
        val ekAnahtarlari = Regex("^android\\.(title|text|bigText|subText|summaryText|infoText|textLines|messages|historic|conversationTitle|people|selfDisplayName|messagingUser|callPerson)")
        val dinleyiciler = HashSet<String>()
        val ihlal = ArrayList<String>()
        for (d in dosyalar) {
            val h = havuz(d)
            if (h.ust == "android/service/notification/NotificationListenerService") dinleyiciler += h.ad
            val bizim = h.ad == "dev/eren/ajanda/gozlem/BildirimDinleyici" || h.ad.startsWith("dev/eren/ajanda/gozlem/BildirimDinleyici$")
            // Uygulamanın kendi bildirimlerini okuyan sınıf: `NotificationManager.getActiveNotifications` yalnız
            // çağıran uygulamanın bildirimlerini döner. Dinleyici değildir, sıralamaya ve dinleyici tipine dokunmaz.
            val kendiBildirimi = h.ad in KENDI_BILDIRIMLERI &&
                Uye("android/app/NotificationManager", "getActiveNotifications", "()[L$sbn;") in h.tamUyeler &&
                h.utf8.none { ranking in it || rankingMap in it || "NotificationListenerService" in it }
            if (!bizim && !kendiBildirimi) for (t in tipler) if (h.utf8.any { t in it }) ihlal += "${h.ad}: $t"
            // Metne erişen tek sınıf (EZBER.md §3.3): anahtarları yalnız orada geçer; MesajOkuyucuTest ayrıca sabitler.
            val okuyucu = h.ad == "dev/eren/ajanda/gozlem/MesajOkuyucu"
            if (!okuyucu) for (s in h.dizeler) if (ekAnahtarlari.containsMatchIn(s)) ihlal += "${h.ad}: \"$s\""
        }
        assertEquals(setOf("dev/eren/ajanda/gozlem/BildirimDinleyici", "dev/eren/ajanda/gozlem/MedyaDinleyici"), dinleyiciler)
        assertTrue("bildirime ulaşan başka sınıf:\n" + ihlal.joinToString("\n"), ihlal.isEmpty())
    }

    @Test
    fun icerikTasiyanTiplereVeCagrilaraBasvuruYok() {
        val yasakTip = listOf(
            "android/os/Bundle", "android/app/Notification\$MessagingStyle", "android/app/Person",
            "android/app/Notification\$Action", "android/widget/RemoteViews", "android/graphics/drawable/Icon",
            "android/app/PendingIntent", "android/app/RemoteInput",
        )
        val yasakAd = setOf(
            "extras", "tickerText", "getText", "getCharSequence", "getString", "getParcelableArray", "getMessages",
            "getActiveNotifications", "getSnoozedNotifications", "cancelNotification", "cancelNotifications",
            "cancelAllNotifications", "snoozeNotification", "setNotificationsShown", "getNotificationChannels",
            "getNotificationChannelGroups", "getCurrentRanking", "getPersons", "getLongLabel", "getIntent", "getIntents",
            "getExtras", "getChannel", "getConversationTitle", "getLabel",
        )
        for ((ad, bayt) in derlenmisler(sinif)) {
            val h = havuz(bayt)
            for (u in h.utf8) for (y in yasakTip) assertTrue("$ad içinde $y geçiyor", y !in u)
            for ((sahip, uye) in h.uyeler) assertTrue("$ad içinde $sahip.$uye çağrılıyor", uye !in yasakAd)
            // Bildirim ek alanlarının anahtarları derleyicide dize sabitine dönüşür ("android.title", "android.text" …).
            assertTrue("$ad içinde android. ile başlayan dize: ${h.dizeler}", h.dizeler.none { it.startsWith("android.") })
        }
    }

    /** Bildirime dokunan tek sınıf dinleyicidir: kaynağın saf yardımcıları ve okuyucusu bildirim tipi görmez. */
    @Test
    fun yardimcilarBildirimeDokunmaz() {
        val tipler = listOf(notification, sbn, ranking, rankingMap, kisayol, "android/os/Bundle")
        val yardimcilar = listOf(
            BildirimAni::class.java, BildirimKaydi::class.java, BildirimSayisi::class.java, BildirimGunu::class.java,
            KonusmaAdi::class.java, BildirimOkuyucu::class.java, BildirimDurumu::class.java, BildirimSuzgeci::class.java,
            BildirimTekillestirici::class.java, KonusmaKimligi::class.java, BildirimDefteri::class.java,
            BildirimBaglantisi::class.java, AndroidBildirimOkuyucu::class.java,
        )
        for (c in yardimcilar) for ((ad, bayt) in derlenmisler(c)) {
            val h = havuz(bayt)
            for (t in tipler) assertTrue("$ad bildirim tipine başvuruyor: $t", h.siniflar.none { it == t } && h.uyeler.none { it.first == t })
        }
    }

    /** Dinleyiciden motora giden tip metin alanı taşımaz; diske yazılan satırın tipi adı da taşımaz. */
    @Test
    fun aktarilanTiplerMetinTasimaz() {
        fun alanlar(c: Class<*>) = c.declaredFields.filter { !java.lang.reflect.Modifier.isStatic(it.modifiers) }.map { it.name }.toSet()
        assertEquals(setOf("anMs", "paket", "kategori", "kisayol", "konusmaAdi"), alanlar(BildirimAni::class.java))
        assertEquals(setOf("anMs", "paket", "kategori", "konusma"), alanlar(BildirimKaydi::class.java))
    }

    @Test
    fun yalnizBaglantiVeYeniBildirimGeriCagrisi() {
        val yasam = sinif.declaredMethods.map { it.name }.filter { it.startsWith("on") }.toSet()
        assertEquals(setOf("onListenerConnected", "onListenerDisconnected", "onDestroy", "onNotificationPosted"), yasam)
        // Yalnız sıralamalı biçim: tek bağımsız değişkenli biçim taban sınıfta kalır (o da bunu çağırır).
        assertEquals(listOf(2), sinif.declaredMethods.filter { it.name == "onNotificationPosted" }.map { it.parameterCount })
        val taban = NotificationListenerService::class.java.declaredMethods.map { it.name }.filter { it.startsWith("onNotification") }.toSet() - "onNotificationPosted"
        assertTrue("taban sınıfın geri çağrıları okunamadı", "onNotificationRemoved" in taban)
        assertEquals(emptySet<String>(), sinif.declaredMethods.map { it.name }.toSet() intersect taban)
    }

    @Test
    fun manifestAyriBilesenSurenleriKapatirYalnizSistemBaglanir() {
        val kok = listOf(File("src/main"), File("app/src/main")).first { File(it, "AndroidManifest.xml").exists() }
        val android = "http://schemas.android.com/apk/res/android"
        val belge = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
            .parse(File(kok, "AndroidManifest.xml")).documentElement
        val servisler = belge.getElementsByTagName("service")
        val hepsi = (0 until servisler.length).map { servisler.item(it) as Element }
        val servis = hepsi.single { it.getAttributeNS(android, "name") == ".gozlem.BildirimDinleyici" }
        // Medya dinleyicisi ayrı bileşen olarak durur.
        assertTrue(hepsi.any { it.getAttributeNS(android, "name") == ".gozlem.MedyaDinleyici" })
        assertEquals("android.permission.BIND_NOTIFICATION_LISTENER_SERVICE", servis.getAttributeNS(android, "permission"))
        assertEquals("Ajanda: bildirim sayıları", servis.getAttributeNS(android, "label"))
        val eylemler = servis.getElementsByTagName("action")
        assertEquals(1, eylemler.length)
        assertEquals("android.service.notification.NotificationListenerService", (eylemler.item(0) as Element).getAttributeNS(android, "name"))
        val meta = servis.getElementsByTagName("meta-data")
        val veriler = (0 until meta.length).map { meta.item(it) as Element }
            .associate { it.getAttributeNS(android, "name") to it.getAttributeNS(android, "value") }
        assertEquals(setOf("ongoing"), veriler.getValue(NotificationListenerService.META_DATA_DISABLED_FILTER_TYPES).split('|').toSet())
        assertEquals(
            setOf("conversations", "alerting", "silent"),
            veriler.getValue(NotificationListenerService.META_DATA_DEFAULT_FILTER_TYPES).split('|').toSet(),
        )
    }
}
