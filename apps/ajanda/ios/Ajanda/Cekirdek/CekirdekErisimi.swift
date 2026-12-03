import Foundation

/// Süreç başına tek `Cekirdek` (Android `CekirdekErisimi.kt` karşılığı). Kabukları bağlar.
///
/// Kural (MIMARI.md "Geri çağrı kuralı"): çekirdek çağrıları eşzamanlıdır (SQLite, anahtarlık) ve ana
/// iş parçacığında yapılmaz; `arkada` bunları ayrı bir kuyruğa taşır. Geri çağrılar çekirdeğe aynı iş
/// parçacığında yeniden girmez.
final class CekirdekErisimi: @unchecked Sendable {
    static let paylasilan = CekirdekErisimi()

    let kimlik = AnahtarlikKimlik()
    let zaman = SistemZamani()
    let alarm = BildirimAlarmi()

    /// Çekirdek çağrılarının iş parçacıkları (eşzamanlı; çekirdek kendi kilitlerini tutar).
    let kuyruk = DispatchQueue(label: "dev.eren.ajanda.cekirdek", qos: .userInitiated, attributes: .concurrent)

    private let kilit = NSLock()
    private var acik: Cekirdek?
    private(set) var acilisHatasi: String?

    private init() {}

    /// Açık çekirdek; ilk çağrıda veritabanını açar. Ana iş parçacığından çağırma.
    func al() throws -> Cekirdek {
        kilit.lock()
        defer { kilit.unlock() }
        if let c = acik { return c }
        do {
            let c = try Cekirdek.ac(
                veritabaniYolu: try Self.veritabaniYolu(),
                kimlik: kimlik,
                zaman: zaman,
                alarm: alarm
            )
            acik = c
            acilisHatasi = nil
            return c
        } catch {
            acilisHatasi = String(describing: error)
            throw error
        }
    }

    /// Açıldıysa çekirdek (geri çağrılardan, açmaya kalkmadan okumak için).
    var acikSa: Cekirdek? {
        kilit.lock()
        defer { kilit.unlock() }
        return acik
    }

    /// Çekirdek işini arka kuyrukta çalıştırır.
    func arkada<T: Sendable>(_ is: @escaping @Sendable (Cekirdek) throws -> T) async throws -> T {
        try await withCheckedThrowingContinuation { devam in
            kuyruk.async {
                do {
                    devam.resume(returning: try `is`(try self.al()))
                } catch {
                    devam.resume(throwing: error)
                }
            }
        }
    }

    /// Veritabanı: Application Support/ajanda/ajanda.db (yedeklemeden hariç: cihaz anahtarına bağlı eşleşme
    /// başka cihaza taşınmamalı; kayıtların taşınması dışa/içe aktarmayladır).
    static func veritabaniYolu() throws -> String {
        let fm = FileManager.default
        var dizin = try fm.url(for: .applicationSupportDirectory, in: .userDomainMask, appropriateFor: nil, create: true)
            .appendingPathComponent("ajanda", isDirectory: true)
        try fm.createDirectory(at: dizin, withIntermediateDirectories: true)
        var degerler = URLResourceValues()
        degerler.isExcludedFromBackup = true
        try? dizin.setResourceValues(degerler)
        return dizin.appendingPathComponent("ajanda.db").path
    }
}

extension CekirdekHatasi {
    /// Kullanıcıya gösterilecek kısa metin.
    var kisaMetin: String {
        switch self {
        case let .Depo(mesaj): return "Depo hatası: \(mesaj)"
        case let .KabukCagrisi(mesaj): return "Sistem hatası: \(mesaj)"
        case let .Yazilmadi(parca): return "Henüz yok: \(parca)"
        case let .GecersizGirdi(alan, neden): return "\(alan): \(neden)"
        case let .KayitYok(kayitId): return "Kayıt bulunamadı (\(kayitId))"
        case let .Eslesme(mesaj): return "Eşleşme: \(mesaj)"
        case let .GecersizDurum(mesaj): return mesaj
        }
    }
}

func hataMetni(_ hata: Error) -> String {
    if let c = hata as? CekirdekHatasi { return c.kisaMetin }
    return hata.localizedDescription
}
