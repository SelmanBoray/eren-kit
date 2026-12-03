import Foundation

/// Arayüz metinleri ve tarih biçimleri (Türkçe).
enum Metin {
    static let yerel = Locale(identifier: "tr_TR")

    static func tur(_ t: KayitTuru) -> String {
        switch t {
        case .gorev: return "Görev"
        case .randevu: return "Randevu"
        case .not: return "Not"
        }
    }

    static func turSimgesi(_ t: KayitTuru) -> String {
        switch t {
        case .gorev: return "checklist"
        case .randevu: return "calendar.badge.clock"
        case .not: return "note.text"
        }
    }

    static func gunBolumu(_ g: GunBolumu) -> String {
        switch g {
        case .sabah: return "sabah"
        case .ogle: return "öğle"
        case .ogledenSonra: return "öğleden sonra"
        case .aksam: return "akşam"
        case .gece: return "gece"
        }
    }

    static func durum(_ d: KayitDurumu) -> String {
        switch d {
        case .acik: return "Açık"
        case .tamam: return "Tamamlandı"
        case .iptal: return "İptal"
        }
    }

    static func siklik(_ s: TekrarSikligi) -> String {
        switch s {
        case .gunluk: return "gün"
        case .haftalik: return "hafta"
        case .aylik: return "ay"
        case .yillik: return "yıl"
        }
    }

    static func haftaGunu(_ g: HaftaGunu) -> String {
        switch g {
        case .pzt: return "Pzt"
        case .sal: return "Sal"
        case .car: return "Çar"
        case .per: return "Per"
        case .cum: return "Cum"
        case .cmt: return "Cmt"
        case .paz: return "Paz"
        }
    }

    static let haftaGunleri: [HaftaGunu] = [.pzt, .sal, .car, .per, .cum, .cmt, .paz]

    static func tekrar(_ t: Tekrar) -> String {
        var s = t.aralik <= 1 ? "Her \(siklik(t.siklik))" : "\(t.aralik) \(siklik(t.siklik))da bir"
        if let g = t.gunler, !g.isEmpty { s += " (" + g.map(haftaGunu).joined(separator: ", ") + ")" }
        if let b = t.bitisTarihi { s += ", \(tarihKisa(b)) tarihine dek" }
        if let a = t.adet { s += ", \(a) kez" }
        return s
    }

    static func hatirlatma(_ h: Hatirlatma) -> String {
        switch h {
        case let .once(dk):
            if dk == 0 { return "Tam zamanında" }
            if dk % 1440 == 0 { return "\(dk / 1440) gün önce" }
            if dk % 60 == 0 { return "\(dk / 60) saat önce" }
            return "\(dk) dk önce"
        case let .mutlak(tarih, saat, _):
            return "\(tarihKisa(tarih)) \(saat)"
        }
    }

    static func zaman(_ z: AjandaZamani) -> String {
        switch z {
        case let .an(tarih, saat, sureDk, dilim, _):
            var s = "\(tarihKisa(tarih)) \(saat)"
            if let d = sureDk, d > 0 { s += " (\(sure(d)))" }
            if dilim != TimeZone.current.identifier { s += " · \(dilim)" }
            return s
        case let .gun(tarih, bolum, _, _):
            var s = tarihKisa(tarih)
            if let b = bolum { s += " · \(gunBolumu(b))" }
            return s
        case let .donem(bas, bit, _, _):
            return "\(tarihKisa(bas)) – \(tarihKisa(bit))"
        case let .belirsiz(ifade):
            return ifade
        }
    }

    static func sure(_ dk: Int32) -> String {
        if dk < 60 { return "\(dk) dk" }
        let s = dk / 60, k = dk % 60
        return k == 0 ? "\(s) sa" : "\(s) sa \(k) dk"
    }

    /// Kaydın sıralama/gruplama tarihi (`YYYY-MM-DD`); tarihsizse nil.
    static func baslangicTarihi(_ z: AjandaZamani?) -> String? {
        switch z {
        case let .an(tarih, _, _, _, _)?: return tarih
        case let .gun(tarih, _, _, _)?: return tarih
        case let .donem(bas, _, _, _)?: return bas
        default: return nil
        }
    }

    static func saat(_ z: AjandaZamani?) -> String? {
        if case let .an(_, saat, _, _, _)? = z { return saat }
        return nil
    }

    // MARK: - Tarih metinleri

    /// Her seferinde kurulur: cihaz dilimi uygulama açıkken değişirse eski dilimde kalmasın.
    static var takvim: Calendar {
        var c = Calendar(identifier: .gregorian)
        c.locale = yerel
        c.timeZone = TimeZone.current
        c.firstWeekday = 2
        return c
    }

    static func tarihten(_ s: String) -> Date? {
        guard let t = SistemZamani.tarihCoz(s) else { return nil }
        return takvim.date(from: DateComponents(year: Int(t.yil), month: Int(t.ay), day: Int(t.gun), hour: 12))
    }

    static func tarihMetni(_ d: Date) -> String {
        let c = takvim.dateComponents([.year, .month, .day], from: d)
        return String(format: "%04d-%02d-%02d", c.year ?? 1970, c.month ?? 1, c.day ?? 1)
    }

    static func saatMetni(_ d: Date) -> String {
        let c = takvim.dateComponents([.hour, .minute], from: d)
        return String(format: "%02d:%02d", c.hour ?? 0, c.minute ?? 0)
    }

    static func saattenTarih(_ saat: String, gun: Date = Date()) -> Date {
        let p = saat.split(separator: ":").compactMap { Int($0) }
        return takvim.date(bySettingHour: p.first ?? 9, minute: p.count > 1 ? p[1] : 0, second: 0, of: gun) ?? gun
    }

    static func tarihKisa(_ s: String) -> String {
        guard let d = tarihten(s) else { return s }
        let f = DateFormatter()
        f.locale = yerel
        f.calendar = takvim
        let buYil = takvim.component(.year, from: Date()) == takvim.component(.year, from: d)
        f.dateFormat = buYil ? "d MMM EEE" : "d MMM yyyy EEE"
        return f.string(from: d)
    }

    static func gunBasligi(_ s: String) -> String {
        guard let d = tarihten(s) else { return s }
        if takvim.isDateInToday(d) { return "Bugün · " + tarihKisa(s) }
        if takvim.isDateInTomorrow(d) { return "Yarın · " + tarihKisa(s) }
        if takvim.isDateInYesterday(d) { return "Dün · " + tarihKisa(s) }
        return tarihKisa(s)
    }

    static func ayBasligi(yil: Int, ay: Int) -> String {
        let f = DateFormatter()
        f.locale = yerel
        f.dateFormat = "LLLL yyyy"
        let d = takvim.date(from: DateComponents(year: yil, month: ay, day: 1)) ?? Date()
        return f.string(from: d).capitalized(with: yerel)
    }

    static func anMetni(_ ms: Int64) -> String {
        let f = DateFormatter()
        f.locale = yerel
        f.dateFormat = "d MMM HH:mm"
        return f.string(from: Date(timeIntervalSince1970: TimeInterval(ms) / 1000))
    }

    // MARK: - Bağlantı

    static func asama(_ a: BaglantiAsamasi) -> String {
        switch a {
        case .kopuk: return "Bağlı değil"
        case .eslestirme: return "Eşleştiriliyor"
        case .elSikisma: return "Bağlanıyor"
        case .telafi: return "Eşitleniyor"
        case .canli: return "Eşitlendi"
        }
    }

    static func kanalHatasi(_ h: AjandaKanalHatasi) -> String {
        switch h {
        case .protokolUyumsuz: return "Protokol uyumsuz (sürüm)"
        case .gecersizMesaj: return "Geçersiz mesaj"
        case .mesajCokBuyuk: return "Mesaj çok büyük"
        case .zamanAsimi: return "Zaman aşımı"
        case .icHata: return "PC'de iç hata"
        case .yetkisiz: return "Yetkisiz"
        case .imzaGecersiz: return "İmza geçersiz"
        case .ipUyusmuyor: return "IP uyuşmuyor"
        case .cihazBilinmiyor: return "Cihaz PC'de kayıtlı değil"
        case .kanalDesteklenmiyor: return "PC bu kanalı desteklemiyor"
        case .eslestirmeKapali: return "PC'de eşleştirme kapalı"
        case .eslestirmeKoduGecersiz: return "Eşleştirme kodu geçersiz ya da süresi doldu"
        }
    }

    static func retNedeni(_ n: KuyrukRetNedeni) -> String {
        switch n {
        case .kayitBulunamadi: return "Kayıt PC'de bulunamadı"
        case .kayitSilinmis: return "Kayıt silinmiş"
        case .kimlikCakisiyor: return "Kimlik çakışıyor"
        case .tutarsizKayit: return "Tutarsız kayıt"
        case .saatDilimiBilinmiyor: return "Saat dilimi bilinmiyor"
        case .ornekGecersiz: return "Tekrar örneği geçersiz"
        case .kayitSiniri: return "Kayıt sınırı aşıldı"
        case .sentetikTurdaIzinsiz: return "Bu tür için izin yok"
        case .dayanakUyusmuyor: return "Kayıt arada değişti"
        case .geceTeyidiGerekli: return "Gece saati teyidi gerekli"
        case .gecersizIslem: return "Geçersiz işlem"
        case .icHata: return "İç hata"
        case .teslimEdilemedi: return "PC'ye ulaştırılamadı"
        }
    }

    static func islem(_ i: IslemTuru) -> String {
        switch i {
        case .ekle: return "Ekleme"
        case .guncelle: return "Düzenleme"
        case .durum: return "Durum"
        case .onayla: return "Onay"
        case .sil: return "Silme"
        case .geriYukle: return "Geri yükleme"
        }
    }

    static func kaynak(_ y: KaynakYolu) -> String {
        switch y {
        case .sohbetAraci: return "Sohbetten"
        case .pcAraci: return "PC'deki oturumdan"
        case .arkaPlan: return "Arka plandan"
        case .sesliNot: return "Sesli nottan"
        case .elle: return "Elle"
        }
    }
}
