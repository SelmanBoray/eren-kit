import CryptoKit
import Foundation
import Security

/// K1 karşılığı: çekirdeğin `KimlikKabugu`'su (Android `KeystoreKimlik.kt`).
///
/// Cihaz anahtarı P-256; özel yarı anahtarlıkta (`kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`:
/// arka plan eşitlemesi kilitli ekranda da imzalar, yedekle başka cihaza geçmez). Secure Enclave
/// kullanılmaz: simülatörde yoktur ve imza motor kilidi altında alınır (hızlı kalmalı).
/// Açık yarı SPKI DER, imza ECDSA P-256 + SHA-256 DER (sözleşme `temel.ts`).
///
/// Motor kilidi altında çağrılır: çekirdeğe yeniden girmez. Hata iletisine anahtar malzemesi girmez.
final class AnahtarlikKimlik: KimlikKabugu, @unchecked Sendable {
    static let servis = "dev.eren.ajanda.cihaz_p256.v1"
    static let hesap = "cihaz"
    static let azamiRastgele: UInt32 = 4096
    /// DER ECDSA P-256 imzasının en büyük boyu.
    static let azamiImza = 72

    private let kilit = NSLock()
    private var onbellek: P256.Signing.PrivateKey?

    func acikAnahtar() throws -> Data {
        let der = try anahtar().publicKey.derRepresentation
        guard P256Yardim.acikAnahtarMi(der) else {
            throw KabukHatasi.Basarisiz(mesaj: "kimlik: cihaz anahtarı P-256 SPKI değil")
        }
        return der
    }

    func imzala(veri: Data) throws -> Data {
        do {
            return try anahtar().signature(for: veri).derRepresentation
        } catch let e as KabukHatasi {
            throw e
        } catch {
            throw KabukHatasi.Basarisiz(mesaj: "kimlik: imza başarısız (\(type(of: error)))")
        }
    }

    /// Bozuk anahtar ya da imza `false`'tur (PC'nin imzası reddedilir), hata değil.
    func dogrula(acikAnahtar: Data, veri: Data, imza: Data) throws -> Bool {
        P256Yardim.dogrula(acikAnahtar: acikAnahtar, veri: veri, imza: imza)
    }

    func rastgele(uzunluk: UInt32) throws -> Data {
        guard uzunluk <= Self.azamiRastgele else {
            throw KabukHatasi.Basarisiz(mesaj: "kimlik: rastgele uzunluğu sınır dışı (\(uzunluk))")
        }
        var bayt = Data(count: Int(uzunluk))
        let durum = bayt.withUnsafeMutableBytes { tampon -> OSStatus in
            guard let taban = tampon.baseAddress, tampon.count > 0 else { return errSecSuccess }
            return SecRandomCopyBytes(kSecRandomDefault, tampon.count, taban)
        }
        guard durum == errSecSuccess else {
            throw KabukHatasi.Basarisiz(mesaj: "kimlik: rastgele üretilemedi (\(durum))")
        }
        return bayt
    }

    func anahtariSil() throws {
        kilit.lock()
        defer { kilit.unlock() }
        onbellek = nil
        let durum = SecItemDelete(Self.sorgu() as CFDictionary)
        guard durum == errSecSuccess || durum == errSecItemNotFound else {
            throw KabukHatasi.Basarisiz(mesaj: "kimlik: anahtar silinemedi (\(durum))")
        }
    }

    // MARK: - Anahtarlık

    /// Kayıtlı anahtar; yoksa üretip saklar. Kayıt var ama okunamıyorsa sessizce yenisi üretilmez
    /// (eşleşme habersiz bozulurdu): hata fırlatılır.
    private func anahtar() throws -> P256.Signing.PrivateKey {
        kilit.lock()
        defer { kilit.unlock() }
        if let a = onbellek { return a }
        var sorgu = Self.sorgu()
        sorgu[kSecReturnData as String] = true
        sorgu[kSecMatchLimit as String] = kSecMatchLimitOne
        var sonuc: CFTypeRef?
        let durum = SecItemCopyMatching(sorgu as CFDictionary, &sonuc)
        switch durum {
        case errSecSuccess:
            guard let ham = sonuc as? Data, let a = try? P256.Signing.PrivateKey(rawRepresentation: ham) else {
                throw KabukHatasi.Basarisiz(mesaj: "kimlik: kayıtlı anahtar okunamadı")
            }
            onbellek = a
            return a
        case errSecItemNotFound:
            let a = P256.Signing.PrivateKey()
            var ekle = Self.sorgu()
            ekle[kSecValueData as String] = a.rawRepresentation
            ekle[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
            let eklendi = SecItemAdd(ekle as CFDictionary, nil)
            guard eklendi == errSecSuccess else {
                throw KabukHatasi.Basarisiz(mesaj: "kimlik: anahtar saklanamadı (\(eklendi))")
            }
            onbellek = a
            return a
        default:
            throw KabukHatasi.Basarisiz(mesaj: "kimlik: anahtarlık okunamadı (\(durum))")
        }
    }

    private static func sorgu() -> [String: Any] {
        [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: servis,
            kSecAttrAccount as String: hesap,
        ]
    }
}

/// Saf P-256 yardımcıları (Android `P256.kt`): biçim denetimi, doğrulama, parmak izi.
enum P256Yardim {
    /// `SEQUENCE { SEQUENCE { id-ecPublicKey, secp256r1 }, BIT STRING }` başı.
    static let spkiOneki: [UInt8] = [
        0x30, 0x59, 0x30, 0x13, 0x06, 0x07, 0x2A, 0x86, 0x48, 0xCE, 0x3D, 0x02, 0x01,
        0x06, 0x08, 0x2A, 0x86, 0x48, 0xCE, 0x3D, 0x03, 0x01, 0x07, 0x03, 0x42, 0x00,
    ]
    static let spkiUzunlugu = 91

    static func acikAnahtarMi(_ der: Data) -> Bool {
        let b = [UInt8](der)
        guard b.count == spkiUzunlugu else { return false }
        guard Array(b[0..<spkiOneki.count]) == spkiOneki else { return false }
        return b[spkiOneki.count] == 0x04
    }

    static func dogrula(acikAnahtar: Data, veri: Data, imza: Data) -> Bool {
        guard !imza.isEmpty, imza.count <= AnahtarlikKimlik.azamiImza, acikAnahtarMi(acikAnahtar),
              let anahtar = try? P256.Signing.PublicKey(derRepresentation: acikAnahtar),
              let i = try? P256.Signing.ECDSASignature(derRepresentation: imza)
        else { return false }
        return anahtar.isValidSignature(i, for: veri)
    }

    /// PC'deki `eslestir` komutunun parmak izi: SPKI DER'in SHA-256'sı, büyük harf onaltılık, dörtlü gruplar.
    static func parmakIzi(_ der: Data) -> String {
        let hex = SHA256.hash(data: der).map { String(format: "%02X", $0) }.joined()
        var gruplar: [String] = []
        var i = hex.startIndex
        while i < hex.endIndex {
            let j = hex.index(i, offsetBy: 4, limitedBy: hex.endIndex) ?? hex.endIndex
            gruplar.append(String(hex[i..<j]))
            i = j
        }
        return gruplar.joined(separator: " ")
    }

    /// Kablodaki (base64) açık anahtarı çözer; P-256 SPKI değilse `nil`.
    static func base64Coz(_ b64: String) -> Data? {
        guard let der = Data(base64Encoded: b64), acikAnahtarMi(der) else { return nil }
        return der
    }
}
