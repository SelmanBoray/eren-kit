import XCTest
@testable import Ajanda

/// Kabukların sözleşme kuralları (java.time anlamı, P-256 kodlaması) ve çekirdeğin Swift üzerinden uçtan uca
/// kullanımı (gerçek Rust kitaplığı, geçici veritabanı).
final class ZamanTestleri: XCTestCase {
    let z = SistemZamani()

    func testIstanbul() throws {
        // 2026-12-03 14:30 Europe/Istanbul (+03) = 11:30Z
        let an = try z.yereldenAna(tarih: "2026-12-03", saat: "14:30", saatDilimi: "Europe/Istanbul")
        XCTAssertEqual(an, 1_796_297_400_000)
        let y = try z.andanYerele(anMs: an, saatDilimi: "Europe/Istanbul")
        XCTAssertEqual(y.tarih, "2026-12-03")
        XCTAssertEqual(y.saat, "14:30")
    }

    func testYazSaatiBoslugu() throws {
        // New York 2026-03-08 02:30 yok: java.time 03:30 EDT verir = 07:30Z.
        let an = try z.yereldenAna(tarih: "2026-03-08", saat: "02:30", saatDilimi: "America/New_York")
        XCTAssertEqual(an, 1_772_955_000_000)
        XCTAssertEqual(try z.andanYerele(anMs: an, saatDilimi: "America/New_York").saat, "03:30")
    }

    func testYazSaatiCakismasi() throws {
        // New York 2026-11-01 01:30 iki kez: java.time önceki ofseti (EDT, -4) seçer = 05:30Z.
        let an = try z.yereldenAna(tarih: "2026-11-01", saat: "01:30", saatDilimi: "America/New_York")
        XCTAssertEqual(an, 1_793_511_000_000)
    }

    func testGecersizGirdi() {
        XCTAssertThrowsError(try z.yereldenAna(tarih: "2026-02-30", saat: "10:00", saatDilimi: "Europe/Istanbul"))
        XCTAssertThrowsError(try z.yereldenAna(tarih: "2026-02-10", saat: "24:00", saatDilimi: "Europe/Istanbul"))
        XCTAssertThrowsError(try z.yereldenAna(tarih: "2026-02-10", saat: "10:00", saatDilimi: "Mars/Olympus"))
        XCTAssertNoThrow(try z.yereldenAna(tarih: "2028-02-29", saat: "10:00", saatDilimi: "UTC"))
    }

    func testOnculGregoryen() throws {
        // Foundation'ın Jülyen geçişine düşmez: 1500-03-01 UTC java.time'da -14826672000000.
        XCTAssertEqual(try z.yereldenAna(tarih: "1500-03-01", saat: "00:00", saatDilimi: "UTC"), -14_826_672_000_000)
        XCTAssertEqual(try z.andanYerele(anMs: -14_826_672_000_000, saatDilimi: "UTC").tarih, "1500-03-01")
    }
}

final class KimlikTestleri: XCTestCase {
    func testAnahtarVeImza() throws {
        let k = AnahtarlikKimlik()
        try k.anahtariSil()
        let acik = try k.acikAnahtar()
        XCTAssertEqual(acik.count, 91)
        XCTAssertTrue(P256Yardim.acikAnahtarMi(acik))
        XCTAssertEqual(try k.acikAnahtar(), acik, "ikinci çağrı aynı anahtar")
        let veri = Data("eren-ajanda-auth-v1 deneme".utf8)
        let imza = try k.imzala(veri: veri)
        XCTAssertLessThanOrEqual(imza.count, 72)
        XCTAssertTrue(try k.dogrula(acikAnahtar: acik, veri: veri, imza: imza))
        XCTAssertFalse(try k.dogrula(acikAnahtar: acik, veri: Data("başka".utf8), imza: imza))
        XCTAssertFalse(try k.dogrula(acikAnahtar: Data([1, 2, 3]), veri: veri, imza: imza))
        try k.anahtariSil()
        XCTAssertNotEqual(try k.acikAnahtar(), acik, "silindikten sonra yeni anahtar")
        try k.anahtariSil()
        XCTAssertEqual(try k.rastgele(uzunluk: 32).count, 32)
        XCTAssertThrowsError(try k.rastgele(uzunluk: 5000))
    }

    func testParmakIzi() {
        let iz = P256Yardim.parmakIzi(Data("abc".utf8))
        XCTAssertEqual(iz.split(separator: " ").count, 16)
        XCTAssertTrue(iz.hasPrefix("BA78 16BF"))
    }
}

final class SahteAlarm: AlarmKabugu, @unchecked Sendable {
    let kilit = NSLock()
    var kurulan: [KurulacakAlarm] = []
    func kur(alarm: KurulacakAlarm) throws { kilit.lock(); kurulan.append(alarm); kilit.unlock() }
    func iptal(alarmNo: Int64) throws {}
    func kacirilanlariGoster(bildirim: KacirilanBildirimi) throws {}
}

final class CekirdekTestleri: XCTestCase {
    func testUctanUca() throws {
        let dizin = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: dizin, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: dizin) }
        let alarm = SahteAlarm()
        let c = try Cekirdek.ac(veritabaniYolu: dizin.appendingPathComponent("a.db").path,
                                kimlik: AnahtarlikKimlik(), zaman: SistemZamani(), alarm: alarm)
        XCTAssertEqual(try c.kip(), .yerel)
        XCTAssertEqual(try c.eslesmeDurumu(), .yok)

        // Tarihsiz görev
        let gorev = try govdeyiHazirla(govde: KayitGovdesi(tur: .gorev, baslik: "Süt al", aciklama: nil, zaman: nil,
                                                          hatirlatmalar: [], tekrar: nil))
        let gid = try c.ekle(govde: gorev, girdiYolu: .elle)
        XCTAssertEqual(try c.liste(sorgu: ListeSorgusu(sekme: .tarihsiz, kapalilarDahil: false)).map(\.kayit.kayitId), [gid])

        // Gelecekte saatli randevu: alarm kurulmalı, takvimde görünmeli
        let yarin = Date().addingTimeInterval(86_400)
        let tarih = Metin.tarihMetni(yarin)
        let randevu = try govdeyiHazirla(govde: KayitGovdesi(
            tur: .randevu, baslik: "Diş hekimi", aciklama: "Kontrol",
            zaman: .an(tarih: tarih, saat: "15:00", sureDk: 30, saatDilimi: TimeZone.current.identifier, ifade: nil),
            hatirlatmalar: [.once(dk: 15)], tekrar: nil))
        let rid = try c.ekle(govde: randevu, girdiYolu: .elle)
        XCTAssertTrue(alarm.kurulan.contains { $0.kayitId == rid }, "randevu alarmı kurulmalı")
        XCTAssertTrue(try c.takvimGunu(tarih: tarih, kapalilarDahil: false).contains { $0.gorunum.kayit.kayitId == rid })
        let ay = try c.takvimAyi(yil: Int32(Metin.takvim.component(.year, from: yarin)),
                                 ay: Int32(Metin.takvim.component(.month, from: yarin)), kapalilarDahil: false)
        XCTAssertTrue(ay.gunler.contains { $0.tarih == tarih && $0.randevu == 1 })

        // Düzenle, tamamla, sil, geri yükle
        let k = try XCTUnwrap(try c.kayit(kayitId: rid)).kayit
        var yeni = randevu
        yeni.baslik = "Diş hekimi (ertelendi)"
        try c.duzenle(kayitId: rid, temel: DuzenlemeTemeli(revizyon: k.revizyon, govde: randevu), govde: yeni)
        XCTAssertEqual(try c.kayit(kayitId: rid)?.kayit.baslik, "Diş hekimi (ertelendi)")
        try c.durumDegistir(kayitId: gid, durum: .tamam, ornekTarihi: nil)
        XCTAssertEqual(try c.kayit(kayitId: gid)?.kayit.durum, .tamam)
        try c.sil(kayitId: gid)
        XCTAssertTrue(try c.liste(sorgu: ListeSorgusu(sekme: .silinenler, kapalilarDahil: true)).contains { $0.kayit.kayitId == gid })
        try c.geriYukle(kayitId: gid)

        // Dışa aktarma -> önizleme
        let disa = try c.disaAktar()
        XCTAssertEqual(disa.kayit, 2)
        let on = try c.iceAktarmaOnizlemesi(belge: disa.belge)
        XCTAssertEqual(on.toplam, 2)
        XCTAssertEqual(on.ayni, 2)

        // Yeniden açılış: veri kalıcı
        try c.alarmlariYenidenKur(neden: .uygulamaAcildi)
        XCTAssertGreaterThanOrEqual(try c.semaSurumu(), 3)
    }

    func testEslestirmeQr() {
        XCTAssertThrowsError(try eslestirmeQrCoz(metin: "{}"))
        XCTAssertFalse(cekirdekSurumu().isEmpty)
    }
}
