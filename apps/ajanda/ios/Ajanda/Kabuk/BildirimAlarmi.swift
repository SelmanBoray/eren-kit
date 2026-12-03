import Foundation
import UserNotifications

/// K3 karşılığı: çekirdeğin `AlarmKabugu`'su; iOS'ta alarm = yerel bildirim (UNUserNotificationCenter).
///
/// Android'den farklar ve kararlar:
/// - Bildirimin içeriği kurulurken belli olmalı (Android'de çalınca `alarmCaldi` sorulur). Başlık için
///   kayıt `kur` anında değil, alarm kuyruğunda okunur: geri çağrı etki kilidi altındadır, çekirdeğe
///   yeniden girmez. Kur/iptal aynı seri kuyrukta sırayla uygulanır (kur'dan hemen sonra gelen iptal
///   kur'u geçemez).
/// - Saat değişiminde göreli tetik kayar: uygulama `NSSystemClockDidChange`/`NSSystemTimeZoneDidChange`'te
///   `alarmlariYenidenKur` çağırır (Android `TIME_SET` alıcısının karşılığı), aynı numara yeniden kurulur.
/// - iOS uygulama başına en çok 64 bekleyen bildirim tutar (en yakın 64'ü). Çekirdeğin bütçesi 400'dür;
///   fazlası, sonraki açılıştaki yeniden kurulumda sıraya girer.
/// - Uygulama kapalıyken gösterilen bildirimi çekirdek bilmez; açılışta `teslimEdilenleriBildir`
///   bunları `alarmCaldi` ile teslim işaretler (yoksa çekirdek "kaçırıldı" özeti gösterirdi).
final class BildirimAlarmi: AlarmKabugu, @unchecked Sendable {
    static let onek = "ajanda-alarm-"
    static let kacirilanKimligi = "ajanda-kacirilan"

    private let kuyruk = DispatchQueue(label: "dev.eren.ajanda.alarm")
    private var merkez: UNUserNotificationCenter { UNUserNotificationCenter.current() }

    static func kimlik(_ no: Int64) -> String { "\(onek)\(no)" }

    static func alarmNo(_ kimlik: String) -> Int64? {
        guard kimlik.hasPrefix(onek) else { return nil }
        return Int64(kimlik.dropFirst(onek.count))
    }

    func kur(alarm: KurulacakAlarm) throws {
        kuyruk.async { [merkez] in
            let kayit = try? CekirdekErisimi.paylasilan.acikSa?.kayit(kayitId: alarm.kayitId)
            let icerik = UNMutableNotificationContent()
            icerik.title = kayit.map { $0.kayit.baslik } ?? Metin.tur(alarm.tur)
            var govde = Metin.tur(alarm.tur)
            if let o = alarm.ornekTarihi {
                // Tekrarlı kaydın örneği: dizinin ilk tarihi değil, bu örneğin tarihi.
                govde += " · " + Metin.tarihKisa(o)
                if let s = Metin.saat(kayit?.kayit.zaman) { govde += " " + s }
            } else if let z = kayit?.kayit.zaman {
                govde += " · " + Metin.zaman(z)
            }
            icerik.body = govde
            icerik.sound = .default
            icerik.threadIdentifier = "ajanda"
            icerik.userInfo = ["alarmNo": alarm.alarmNo, "kayitId": alarm.kayitId]
            let saniye = max(1, TimeInterval(alarm.tetikMs) / 1000 - Date().timeIntervalSince1970)
            let tetik = UNTimeIntervalNotificationTrigger(timeInterval: saniye, repeats: false)
            let istek = UNNotificationRequest(identifier: Self.kimlik(alarm.alarmNo), content: icerik, trigger: tetik)
            Self.kuruluYaz(alarm.alarmNo, alarm.tetikMs)
            merkez.add(istek) { hata in
                if let hata {
                    NSLog("Ajanda: alarm kurulamadı \(alarm.alarmNo): \(hata.localizedDescription)")
                    Self.kuruluSil([alarm.alarmNo])
                }
                self.budamayiPlanla()
            }
        }
    }

    func iptal(alarmNo: Int64) throws {
        kuyruk.async { [merkez] in
            merkez.removePendingNotificationRequests(withIdentifiers: [Self.kimlik(alarmNo)])
            Self.kuruluSil([alarmNo])
        }
    }

    func kacirilanlariGoster(bildirim: KacirilanBildirimi) throws {
        guard !bildirim.satirlar.isEmpty else { return }
        let icerik = UNMutableNotificationContent()
        if bildirim.satirlar.count == 1, let s = bildirim.satirlar.first {
            icerik.title = "Kaçırılan hatırlatma"
            icerik.body = s.baslik
            icerik.userInfo = ["kayitId": s.kayitId]
        } else {
            icerik.title = "\(bildirim.satirlar.count) hatırlatma kaçırıldı"
            icerik.body = bildirim.satirlar.prefix(6).map { "• " + $0.baslik }.joined(separator: "\n")
        }
        icerik.sound = .default
        icerik.threadIdentifier = "ajanda"
        let istek = UNNotificationRequest(identifier: Self.kacirilanKimligi, content: icerik, trigger: nil)
        kuyruk.async { [merkez] in merkez.add(istek, withCompletionHandler: nil) }
    }

    /// Uygulama kapalıyken çalmış alarmları çekirdeğe teslim edilmiş sayar. Kanıt, bildirim merkezinde
    /// durması değil (kullanıcı silmiş ya da dokunmuş olabilir): kurduğumuz, tetiği geçmiş ve artık
    /// beklemede olmayan her alarm iOS tarafından gösterilmiştir. Yoksa çekirdek bunları yeniden kurulumda
    /// "kaçırıldı" özetiyle bir daha gösterirdi. Ana iş parçacığından çağrılmaz.
    func teslimEdilenleriBildir(_ cekirdek: Cekirdek) async {
        let bekleyen = Set(await merkez.pendingNotificationRequests().map(\.identifier))
        let simdi = Int64(Date().timeIntervalSince1970 * 1000)
        var islenen: [Int64] = []
        for (no, tetik) in Self.kurulular() where tetik <= simdi && !bekleyen.contains(Self.kimlik(no)) {
            _ = try? cekirdek.alarmCaldi(alarmNo: no)
            islenen.append(no)
        }
        Self.kuruluSil(islenen)
    }

    private var budamaBekliyor = false

    /// iOS 64'ten fazlasını kurmadan atar: geleceği olup beklemede olmayan alarm defterden düşer (yoksa tetik
    /// geçince "gösterildi" sayılırdı). Art arda kurulumlarda tek yoklama.
    private func budamayiPlanla() {
        kuyruk.async { [self] in
            guard !budamaBekliyor else { return }
            budamaBekliyor = true
            kuyruk.asyncAfter(deadline: .now() + 1) { [self] in
                budamaBekliyor = false
                merkez.getPendingNotificationRequests { istekler in
                    // Defterin geleceği bekleyen isteklerden yeniden kurulur (yarışta yanlış silinen geri gelir);
                    // tetiği geçmiş satırlar açılıştaki teslim denetimine kalır.
                    let simdi = Int64(Date().timeIntervalSince1970 * 1000)
                    let eski = Self.kurulular()
                    var yeni = eski.filter { $0.value <= simdi }
                    for i in istekler {
                        guard let no = Self.alarmNo(i.identifier) else { continue }
                        if let t = eski[no] {
                            yeni[no] = t
                        } else if let t = (i.trigger as? UNTimeIntervalNotificationTrigger)?.nextTriggerDate() {
                            yeni[no] = Int64(t.timeIntervalSince1970 * 1000)
                        }
                    }
                    Self.defteriYaz(yeni)
                }
            }
        }
    }

    // MARK: - Kurulu alarm defteri (UserDefaults; yalnız alarm kuyruğunda ve açılışta)

    private static let defterKilidi = NSLock()
    private static let defterAnahtari = "kuruluAlarmlar"

    static func kurulular() -> [Int64: Int64] {
        defterKilidi.lock()
        defer { defterKilidi.unlock() }
        let ham = UserDefaults.standard.dictionary(forKey: defterAnahtari) as? [String: NSNumber] ?? [:]
        var d: [Int64: Int64] = [:]
        for (k, v) in ham { if let no = Int64(k) { d[no] = v.int64Value } }
        return d
    }

    static func kuruluYaz(_ no: Int64, _ tetik: Int64) {
        defterKilidi.lock()
        defer { defterKilidi.unlock() }
        var ham = UserDefaults.standard.dictionary(forKey: defterAnahtari) ?? [:]
        ham[String(no)] = NSNumber(value: tetik)
        UserDefaults.standard.set(ham, forKey: defterAnahtari)
    }

    static func defteriYaz(_ d: [Int64: Int64]) {
        defterKilidi.lock()
        defer { defterKilidi.unlock() }
        var ham: [String: Any] = [:]
        for (k, v) in d { ham[String(k)] = NSNumber(value: v) }
        UserDefaults.standard.set(ham, forKey: defterAnahtari)
    }

    static func kuruluSil(_ nolar: [Int64]) {
        guard !nolar.isEmpty else { return }
        defterKilidi.lock()
        defer { defterKilidi.unlock() }
        var ham = UserDefaults.standard.dictionary(forKey: defterAnahtari) ?? [:]
        for n in nolar { ham.removeValue(forKey: String(n)) }
        UserDefaults.standard.set(ham, forKey: defterAnahtari)
    }

    /// Öndeyken çalan ya da dokunulan alarm çekirdeğe zaten bildirildi: defterden düşer.
    static func islendiIsaretle(_ kimlik: String) {
        if let no = alarmNo(kimlik) { kuruluSil([no]) }
    }
}
