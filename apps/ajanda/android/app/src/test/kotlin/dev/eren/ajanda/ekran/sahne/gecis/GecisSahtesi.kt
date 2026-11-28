package dev.eren.ajanda.ekran.sahne.gecis

import dev.eren.ajanda.cekirdek.CalismaKipi
import dev.eren.ajanda.cekirdek.GecisNedeni
import dev.eren.ajanda.cekirdek.GecisOzeti
import dev.eren.ajanda.cekirdek.KoparmaSonucu
import dev.eren.ajanda.ekran.sahne.bugun.BugunCekirdegi
import dev.eren.ajanda.ekran.sahne.bugun.SIMDI
import dev.eren.ajanda.ekran.sahne.veri.BugunDeposu
import dev.eren.ajanda.ekran.sahne.veri.GecisKaynagi
import dev.eren.ajanda.kimlik.GecisMetinleri
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executor

/**
 * Geçiş kaynağının sahtesi: çekirdeğin `sonGecis()`'i [gecis]; Kol B'nin iki işareti ([uygulamada], [bildirimde])
 * gerçek kuralla ([GecisMetinleri.uygulamadaGosterilmeli]) okunur, [gosterildi] gerçek gibi yalnız uygulamanın
 * işaretine yazar. Her çağrı [cagrilar]'a, çağıran iş parçacığının adı [iplikler]'e düşer.
 */
class SahteGecisKaynagi(@Volatile var gecis: GecisOzeti? = null) : GecisKaynagi {
    @Volatile var uygulamada: Long? = null
    @Volatile var bildirimde: Long? = null
    @Volatile var hata: Exception? = null
    val cagrilar = CopyOnWriteArrayList<String>()
    val iplikler = CopyOnWriteArrayList<String>()

    override fun sonGecis(): GecisOzeti? {
        iplikler += Thread.currentThread().name
        cagrilar += "sonGecis"
        hata?.let { throw it }
        return gecis
    }

    override fun gosterilmeli(g: GecisOzeti): Boolean {
        iplikler += Thread.currentThread().name
        cagrilar += "gosterilmeli:${g.tsMs}"
        return GecisMetinleri.uygulamadaGosterilmeli(g, uygulamada, bildirimde)
    }

    override fun gosterildi(tsMs: Long) {
        iplikler += Thread.currentThread().name
        cagrilar += "gosterildi:$tsMs"
        uygulamada = tsMs
    }

    fun gosterildiSayisi(): Int = cagrilar.count { it.startsWith("gosterildi:") }
}

fun koparma(kayit: Int = 0, islem: Int = 0, yanitsiz: Int = 0, ret: Int = 0, okunamayan: Int = 0) =
    KoparmaSonucu(CalismaKipi.BAGLI, kayit, islem, yanitsiz, ret, false, okunamayan)

fun ozet(neden: GecisNedeni, ts: Long = 1_000, s: KoparmaSonucu = koparma()) =
    GecisOzeti(neden, ts, s, "depo-a", if (neden == GecisNedeni.DEPO_DEGISTI) "depo-b" else null)

/** Hemen (çağıran iş parçacığında) çalıştıran yürütücü. */
object Hemen : Executor {
    override fun execute(command: Runnable) = command.run()
}

/** Sahte çekirdek ve sahte geçiş kaynağıyla depo; gözlemci bağlı. */
fun gecisDeposu(
    k: SahteGecisKaynagi,
    c: BugunCekirdegi = BugunCekirdegi(),
    calistirici: Executor = Hemen,
): BugunDeposu = BugunDeposu(
    yuz = { c },
    saat = { SIMDI },
    calistirici = calistirici,
    anaya = { it() },
    baglan = { g -> c.gozlemci = g; { c.gozlemci = null } },
    gecisKaynagi = k,
)
