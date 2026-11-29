package dev.eren.ajanda.ekran.sahne.kulis.kadro

import dev.eren.ajanda.ekran.sahne.kulis.KadroSatiri
import dev.eren.ajanda.ekran.sahne.kulis.KulisEsleyici
import dev.eren.ajanda.ekran.sahne.kulis.KulisGrubu
import dev.eren.ajanda.ekran.sahne.kulis.KulisGunu
import dev.eren.ajanda.ekran.sahne.kulis.KulisHali
import dev.eren.ajanda.ekran.sahne.kulis.KulisSayfalari
import dev.eren.ajanda.ekran.sahne.kulis.KulisYuvaBaglami
import dev.eren.ajanda.ekran.sahne.kulis.MotorKulisKaynagi
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekSenaryo

/** Kadro testlerinin verisi: motorun örnek günü (Perşembe 21:30, gün sürüyor) ve ondan türetilen uç durumlar. */
object KadroOrnekleri {
    val sayfalar: KulisSayfalari by lazy {
        (KulisEsleyici.yukle(MotorKulisKaynagi(OrnekGozlem.motor(OrnekSenaryo.DOLU), toplasin = false)) as KulisHali.Hazir).sayfalar
    }

    /** Bugün (sürüyor). */
    val bugun: KulisGunu get() = sayfalar.bugun

    /** Dün (kapanmış gün: son kullanım biliniyor). */
    val dun: KulisGunu get() = sayfalar.gunler[sayfalar.gunler.size - 2]

    /** Kalabalık bir gün: modelde beşten fazla satır (sınır ve sıralama kadroda). */
    val kalabalik: KulisGunu
        get() = bugun.copy(
            kadro = bugun.kadro + listOf(
                KadroSatiri("ornek.bulmaca", "Bulmaca", KulisGrubu.IZLE, 3, 2),
                KadroSatiri("ornek.harita", "Harita", KulisGrubu.OKU, 2, 1),
            ),
        )

    /** Tek uygulamalı gün. */
    val tek: KulisGunu get() = bugun.copy(kadro = bugun.kadro.take(1))

    /** İzin var, bir dakikayı dolduran uygulama yok. */
    val bos: KulisGunu get() = bugun.copy(kadro = emptyList())

    /**
     * Uzun ve bilinmeyen adlar: çok uzun bir ad, motorun adını bulamadığı (adı paket adı olan) bir paket ve
     * kaldırılmış bir paket (simgesi de yok).
     */
    val uzunAdlar: KulisGunu
        get() = dun.copy(
            kadro = listOf(
                KadroSatiri("ornek.akis", "Akış: Arkadaşlarının Paylaştıkları ve Daha Fazlası İçin Uzun Bir Ad", KulisGrubu.SOSYAL, 134, 21),
                KadroSatiri("com.instagram.android", "com.instagram.android", KulisGrubu.DIGER, 72, 9),
                KadroSatiri("dev.eren.ajanda", "Ajanda", KulisGrubu.OKU, 41, 6),
                KadroSatiri("com.kaldirilmis.oyun", "Eski Oyun", KulisGrubu.IZLE, 18, 1),
                KadroSatiri("org.telegram.messenger", "", KulisGrubu.SOSYAL, 4, 3),
            ),
        )

    /**
     * Robolectric'in paket yöneticisi uygulamanın kendi paketini tanımıyor; örnek günün "Ajanda" satırının gerçek
     * simge yolundan geçmesi için paket, manifestteki simgesiyle (`@android:drawable/ic_menu_agenda`) kurulur.
     * Öteki örnek paketler kurulmaz: simgesi bulunamayan uygulama gibi baskı harfiyle çizilir.
     */
    fun ajandayiKur() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        val ai = android.content.pm.ApplicationInfo().apply {
            packageName = AJANDA
            icon = android.R.drawable.ic_menu_agenda
            name = "Ajanda"
        }
        val pi = android.content.pm.PackageInfo().apply {
            packageName = AJANDA
            applicationInfo = ai
        }
        val golge = org.robolectric.Shadows.shadowOf(ctx.packageManager)
        golge.installPackage(pi)
        // Robolectric kendi paketinin adını yine bulamıyor; simge doğrudan paket adına bağlanır (manifestteki simge).
        golge.setApplicationIcon(AJANDA, ctx.getDrawable(android.R.drawable.ic_menu_agenda))
    }

    const val AJANDA = "dev.eren.ajanda"

    fun baglam(
        gun: KulisGunu = bugun,
        girisOynasin: Boolean = false,
        girisSaati: () -> Long = { Long.MAX_VALUE },
    ) = KulisYuvaBaglami(
        gun = gun,
        sayfalar = sayfalar,
        girisOynasin = girisOynasin,
        girisSaati = girisSaati,
        atlama = null,
        anaAtla = {},
        kaynaklaraGit = {},
        katmanAc = {},
    )
}
