import Foundation

/// Çekirdeğin saati ve dilim çevirisi (Android `JavaZaman.kt` karşılığı).
///
/// Sözleşmenin başvuru kuralı java.time'dır: `ZonedDateTime.of(LocalDate, LocalTime, ZoneId)`.
/// - Yaz saati boşluğu (yerel saat yok): saat boşluk kadar ileri itilir; an = yerel - önceki ofset.
/// - Çakışma (yerel saat iki kez): önceki (daha büyük) ofset seçilir.
/// Takvim öncül Gregoryen'dir (Foundation'ın Jülyen geçişi kullanılmaz; gün sayısı elle hesaplanır).
/// Saf ve kilitsiz; çekirdeğe geri çağrı yapmaz (motor kilidi altında çağrılır).
final class SistemZamani: ZamanKabugu, @unchecked Sendable {
    func simdiMs() -> Int64 {
        Int64((Date().timeIntervalSince1970 * 1000).rounded(.down))
    }

    func cihazDilimi() -> String {
        TimeZone.current.identifier
    }

    func yereldenAna(tarih: String, saat: String, saatDilimi: String) throws -> Int64 {
        guard let tz = TimeZone(identifier: saatDilimi) else {
            throw KabukHatasi.Basarisiz(mesaj: "çevrilemedi (\(saatDilimi)): bilinmeyen dilim")
        }
        guard let gun = Self.tarihCoz(tarih) else {
            throw KabukHatasi.Basarisiz(mesaj: "çevrilemedi (\(saatDilimi)): tarih \(tarih)")
        }
        guard let sn = Self.saatCoz(saat) else {
            throw KabukHatasi.Basarisiz(mesaj: "çevrilemedi (\(saatDilimi)): saat \(saat)")
        }
        let yerel = Self.gunSayisi(yil: gun.yil, ay: gun.ay, gun: gun.gun) * 86_400 + Int64(sn.saniye)
        return Self.yereldenAnSaniye(yerel, tz) * 1000 + Int64(sn.milisaniye)
    }

    func andanYerele(anMs: Int64, saatDilimi: String) throws -> YerelAn {
        guard let tz = TimeZone(identifier: saatDilimi) else {
            throw KabukHatasi.Basarisiz(mesaj: "çevrilemedi (\(saatDilimi)): bilinmeyen dilim")
        }
        let an = Self.tabanBol(anMs, 1000)
        let yerel = an + Int64(Self.ofset(tz, an))
        let gunNo = Self.tabanBol(yerel, 86_400)
        let gunIci = yerel - gunNo * 86_400
        let (y, m, d) = Self.tarihten(gunNo)
        return YerelAn(
            tarih: Self.tarihMetni(y, m, d),
            saat: String(format: "%02d:%02d", Int(gunIci / 3600), Int((gunIci % 3600) / 60)),
            saatDilimi: saatDilimi
        )
    }

    // MARK: - Saf yardımcılar (testler doğrudan çağırır)

    static func ofset(_ tz: TimeZone, _ anSaniye: Int64) -> Int {
        tz.secondsFromGMT(for: Date(timeIntervalSince1970: TimeInterval(anSaniye)))
    }

    /// Yerel saniyeden (UTC'ymiş gibi sayılan) ana, java.time kuralıyla.
    static func yereldenAnSaniye(_ yerel: Int64, _ tz: TimeZone) -> Int64 {
        // Aday ofsetler: yerel saatin bir gün öncesi ve sonrasındaki ofsetler (aynı iki gün içinde iki geçiş
        // olmadığı varsayılır; tz verisinde böyle bir dilim yok).
        let once = ofset(tz, yerel - 86_400)
        let sonra = ofset(tz, yerel + 86_400)
        let adaylar = Set([once, sonra, ofset(tz, yerel)])
        let gecerli = adaylar.filter { ofset(tz, yerel - Int64($0)) == $0 }
        if let o = gecerli.max() {
            return yerel - Int64(o) // tek ofset ya da çakışmada önceki (büyük) ofset
        }
        // Boşluk: yerel saat boşluk kadar ileri, sonraki ofsetle -> an = yerel - önceki (küçük) ofset.
        return yerel - Int64(adaylar.min() ?? once)
    }

    static func tabanBol(_ a: Int64, _ b: Int64) -> Int64 {
        let q = a / b
        return (a % b != 0 && (a < 0) != (b < 0)) ? q - 1 : q
    }

    /// 1970-01-01'den gün sayısı (öncül Gregoryen; H. Hinnant `days_from_civil`).
    static func gunSayisi(yil: Int64, ay: Int64, gun: Int64) -> Int64 {
        let y = ay <= 2 ? yil - 1 : yil
        let era = tabanBol(y, 400)
        let yoe = y - era * 400
        let mp = (ay + 9) % 12
        let doy = (153 * mp + 2) / 5 + gun - 1
        let doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146_097 + doe - 719_468
    }

    /// Gün sayısından tarih (`civil_from_days`).
    static func tarihten(_ z0: Int64) -> (Int64, Int64, Int64) {
        let z = z0 + 719_468
        let era = tabanBol(z, 146_097)
        let doe = z - era * 146_097
        let yoe = (doe - doe / 1460 + doe / 36524 - doe / 146_096) / 365
        let doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        let mp = (5 * doy + 2) / 153
        let d = doy - (153 * mp + 2) / 5 + 1
        let m = mp < 10 ? mp + 3 : mp - 9
        return (yoe + era * 400 + (m <= 2 ? 1 : 0), m, d)
    }

    static func tarihMetni(_ y: Int64, _ m: Int64, _ d: Int64) -> String {
        if y > 9999 { return String(format: "+%lld-%02lld-%02lld", y, m, d) }
        return String(format: "%04lld-%02lld-%02lld", y, m, d)
    }

    static func artikMi(_ y: Int64) -> Bool { (y % 4 == 0 && y % 100 != 0) || y % 400 == 0 }

    /// `LocalDate.parse` (ISO_LOCAL_DATE, 4 haneli yıl): geçersiz gün (30 Şubat) reddedilir.
    static func tarihCoz(_ s: String) -> (yil: Int64, ay: Int64, gun: Int64)? {
        let p = s.split(separator: "-", omittingEmptySubsequences: false)
        guard p.count == 3, p[0].count == 4, p[1].count == 2, p[2].count == 2,
              p.allSatisfy({ $0.allSatisfy(\.isASCII) && $0.allSatisfy(\.isNumber) }),
              let y = Int64(p[0]), let m = Int64(p[1]), let d = Int64(p[2]),
              (1...12).contains(m), d >= 1
        else { return nil }
        let ayGunleri: [Int64] = [31, artikMi(y) ? 29 : 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31]
        guard d <= ayGunleri[Int(m - 1)] else { return nil }
        return (y, m, d)
    }

    /// `LocalTime.parse` (ISO_LOCAL_TIME): `HH:mm`, `HH:mm:ss`, `HH:mm:ss.SSS...`.
    static func saatCoz(_ s: String) -> (saniye: Int, milisaniye: Int)? {
        let p = s.split(separator: ":", omittingEmptySubsequences: false)
        guard p.count == 2 || p.count == 3, p[0].count == 2, p[1].count == 2,
              let h = Int(p[0]), let m = Int(p[1]), (0...23).contains(h), (0...59).contains(m)
        else { return nil }
        var sn = 0
        var ms = 0
        if p.count == 3 {
            let sp = p[2].split(separator: ".", omittingEmptySubsequences: false)
            guard sp[0].count == 2, let x = Int(sp[0]), (0...59).contains(x), sp.count <= 2 else { return nil }
            sn = x
            if sp.count == 2 {
                let kesir = sp[1]
                guard (1...9).contains(kesir.count), kesir.allSatisfy(\.isNumber) else { return nil }
                ms = Int(String((kesir + "000").prefix(3))) ?? 0
            }
        }
        return (h * 3600 + m * 60 + sn, ms)
    }
}
