import BackgroundTasks
import SwiftUI
import UserNotifications

@main
struct AjandaUygulamasi: App {
    @UIApplicationDelegateAdaptor(UygulamaTemsilcisi.self) private var temsilci
    @Environment(\.scenePhase) private var evre
    @State private var model = AjandaModeli()

    var body: some Scene {
        WindowGroup {
            AnaGorunum()
                .environment(model)
                .onAppear {
                    temsilci.model = model
                    model.basla()
                }
        }
        .onChange(of: evre) { _, yeni in
            switch yeni {
            case .active:
                BaglantiYoneticisi.paylasilan.basla()
                Arkaplan.acilistaYenidenKur(.uygulamaAcildi)
                model.yenile()
            case .background:
                BaglantiYoneticisi.paylasilan.birak()
                Arkaplan.planla()
            default:
                break
            }
        }
    }
}

/// Açılış, bildirim temsilcisi, arka plan eşitlemesi ve saat değişimi.
final class UygulamaTemsilcisi: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    weak var model: AjandaModeli?

    func application(_ application: UIApplication,
                     didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        UNUserNotificationCenter.current().delegate = self
        BaglantiYoneticisi.paylasilan.izle()
        Arkaplan.kaydet()
        Arkaplan.acilistaYenidenKur(.acilis)
        let nc = NotificationCenter.default
        nc.addObserver(forName: .NSSystemClockDidChange, object: nil, queue: nil) { _ in
            Arkaplan.acilistaYenidenKur(.saatDegisti)
        }
        nc.addObserver(forName: .NSSystemTimeZoneDidChange, object: nil, queue: nil) { _ in
            NSTimeZone.resetSystemTimeZone()
            Arkaplan.acilistaYenidenKur(.dilimDegisti)
        }
        // İlk açılışta bildirim izni (hatırlatmalar bildirimle gelir).
        UNUserNotificationCenter.current().getNotificationSettings { s in
            if s.authorizationStatus == .notDetermined {
                UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge]) { _, _ in
                    Arkaplan.acilistaYenidenKur(.uygulamaAcildi)
                }
            }
        }
        return true
    }

    /// Uygulama öndeyken alarm bildirimi: çekirdek hâlâ geçerli sayıyorsa gösterilir (Android
    /// `alarmCaldi` -> bildirim), kayıt arada değiştiyse susar.
    func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification) async
        -> UNNotificationPresentationOptions {
        let k = notification.request.identifier
        guard let no = BildirimAlarmi.alarmNo(k) else { return [.banner, .sound, .list] }
        BildirimAlarmi.islendiIsaretle(k)
        let gecerli = (try? await CekirdekErisimi.paylasilan.arkada { try $0.alarmCaldi(alarmNo: no) }) ?? nil
        return gecerli == nil ? [] : [.banner, .sound, .list]
    }

    /// Bildirime dokunuldu: kaydı aç.
    func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse) async {
        let k = response.notification.request.identifier
        if let no = BildirimAlarmi.alarmNo(k) {
            BildirimAlarmi.islendiIsaretle(k)
            _ = try? await CekirdekErisimi.paylasilan.arkada { try $0.alarmCaldi(alarmNo: no) }
        }
        if let id = response.notification.request.content.userInfo["kayitId"] as? String {
            await MainActor.run { model?.acilacakKayit = id }
        }
    }
}

enum Arkaplan {
    static let esitlemeKimligi = "dev.eren.ajanda.esitleme"

    static func kaydet() {
        BGTaskScheduler.shared.register(forTaskWithIdentifier: esitlemeKimligi, using: nil) { gorev in
            guard let g = gorev as? BGAppRefreshTask else { gorev.setTaskCompleted(success: false); return }
            planla()
            let bitti = Bayrak()
            g.expirationHandler = {
                if bitti.ilk() { g.setTaskCompleted(success: false) }
            }
            BaglantiYoneticisi.paylasilan.arkaPlanOturumu(sure: 25, iptalMi: { bitti.atildiMi }) { tamam in
                acilistaYenidenKur(.periyodik)
                if bitti.ilk() { g.setTaskCompleted(success: tamam) }
            }
        }
    }

    /// 15 dk'dan önce değil (Android periyodik işinin alt sınırı); iOS zamanı kendisi seçer.
    static func planla() {
        let istek = BGAppRefreshTaskRequest(identifier: esitlemeKimligi)
        istek.earliestBeginDate = Date(timeIntervalSinceNow: 15 * 60)
        try? BGTaskScheduler.shared.submit(istek)
    }

    /// Teslim edilmiş bildirimleri çekirdeğe bildirir, sonra bütün alarmları yeniden kurdurur.
    static func acilistaYenidenKur(_ neden: YenidenKurmaNedeni) {
        Task.detached {
            guard let c = try? CekirdekErisimi.paylasilan.al() else { return }
            await CekirdekErisimi.paylasilan.alarm.teslimEdilenleriBildir(c)
            _ = try? await CekirdekErisimi.paylasilan.arkada { try $0.alarmlariYenidenKur(neden: neden) }
        }
    }
}

final class Bayrak: @unchecked Sendable {
    private let kilit = NSLock()
    private var atildi = false
    var atildiMi: Bool {
        kilit.lock()
        defer { kilit.unlock() }
        return atildi
    }

    func ilk() -> Bool {
        kilit.lock()
        defer { kilit.unlock() }
        if atildi { return false }
        atildi = true
        return true
    }
}
