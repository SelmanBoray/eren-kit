package dev.eren.ajanda.ekran.sahne.kulis

import dev.eren.ajanda.gozlem.GozlemMotoru
import dev.eren.ajanda.gozlem.GunGorunumu
import dev.eren.ajanda.gozlem.GunOzeti
import dev.eren.ajanda.gozlem.HaftaGorunumu
import dev.eren.ajanda.gozlem.KulisOzeti
import java.time.LocalDate

/**
 * Kulis ekranının veri kaynağı. Ekran gözlem motorunu tekil nesneden (`Gozlem`) değil bu arayüzden alır: uygulamada
 * motorun kendisi ([MotorKulisKaynagi]), önizleme ve testte `OrnekGozlem.motor(...)` ya da sahte bir kaynak.
 *
 * Bütün yöntemler eşzamanlıdır (motor dosya okur): ana iş parçacığından çağrılmaz; [KulisEkrani] arka planda çağırır.
 */
interface KulisKaynagi {
    /** Okumadan önce yeni işaretleri topla (motorun "Kulis açılınca topla" akışı). Varsayılan: hiçbir şey. */
    fun topla() {}

    /** Bugün, bu hafta, rekorlar, seriler, içgörüler ve kaynaklar. */
    fun ozet(): KulisOzeti

    /** Geçmiş bir günün görünümü (pager'ın öteki sayfaları). */
    fun gun(tarih: LocalDate): GunGorunumu

    /** [gun]'ün haftası (pazartesi afişi bir önceki haftanındır). */
    fun hafta(gun: LocalDate): HaftaGorunumu

    /** Verinin başladığı günden bugüne günlük özetler (hangi günlerin sayfası olacağı buradan). */
    fun gecmis(): List<GunOzeti>
}

/**
 * İlk çağrıda kurulan kaynak (uygulamada `Gozlem.motor(context)` dosya dizinini açar; bu yüzden ana iş parçacığında
 * değil, ilk okumada, arka planda doğar).
 */
class GecikmeliKulisKaynagi(kur: () -> KulisKaynagi) : KulisKaynagi {
    private val ic by lazy(kur)
    override fun topla() = ic.topla()
    override fun ozet(): KulisOzeti = ic.ozet()
    override fun gun(tarih: LocalDate): GunGorunumu = ic.gun(tarih)
    override fun hafta(gun: LocalDate): HaftaGorunumu = ic.hafta(gun)
    override fun gecmis(): List<GunOzeti> = ic.gecmis()
}

/** Motorun kendisi. [toplasin]: okumadan önce [GozlemMotoru.topla] (örnek motorda zararsız; satırlar tekilleşir). */
class MotorKulisKaynagi(private val motor: GozlemMotoru, private val toplasin: Boolean = true) : KulisKaynagi {
    override fun topla() {
        if (toplasin) motor.topla()
    }

    override fun ozet(): KulisOzeti = motor.kulis()
    override fun gun(tarih: LocalDate): GunGorunumu = motor.gun(tarih)
    override fun hafta(gun: LocalDate): HaftaGorunumu = motor.hafta(gun)
    override fun gecmis(): List<GunOzeti> = motor.gecmis()
}
