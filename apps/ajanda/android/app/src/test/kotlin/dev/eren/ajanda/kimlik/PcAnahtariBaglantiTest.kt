package dev.eren.ajanda.kimlik

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec

/**
 * İnceleme 7: Android kablolaması. Üretimdeki kurucu (`KeystoreKimlik(context)`, `CekirdekErisimi`'nin kullandığı)
 * tutan doğrulamayı `/gozlem` istemcisinin okuduğu kopyaya ([PcAnahtari.al]) yazar; eşleşme kaldırılınca kopya
 * silinir (Robolectric'te Android Keystore yoktur: cihaz anahtarının silinmesi düşse de).
 */
@RunWith(SahneKosucusu::class)
@Config(sdk = [35], application = Application::class)
class PcAnahtariBaglantiTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun uretimKurucusuKopyayiGozleminOkuduguYereYazar() {
        val pc = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val veri = "eren-ajanda-auth-v1\npc".toByteArray()
        val imza = Signature.getInstance("SHA256withECDSA").run {
            initSign(pc.private)
            update(veri)
            sign()
        }
        val kabuk = KeystoreKimlik(context)
        assertTrue(kabuk.dogrula(pc.public.encoded, veri, imza))
        assertArrayEquals(pc.public.encoded, PcAnahtari.al(context).oku())

        runCatching { kabuk.anahtariSil() }
        assertNull(PcAnahtari.al(context).oku())
    }
}
