import Foundation
import Network
import UIKit

/// K2 karşılığı: tek WebSocket, yeniden bağlanma ve arka plan oturumu (Android `ag/` paketi,
/// sayılar `AgStratejisi.kt` ile aynı).
///
/// - Ön planda tek canlı bağlantı. Kopunca 1 s, 2 s, 4 s ... en çok 60 s, ±%20 sapma; sayaç yalnız `canli`
///   aşamasında sıfırlanır (el sıkışmayı reddeden uç sıkı döngü yaratmasın).
/// - Sürüm uyuşmazlığında artan bekleme yerine 30 dk; öne gelince hemen bir kez denenir.
/// - Açılış 20 s'de bitmezse kesilir; ping 30 s (yanıtsız ping kopma sayılır).
/// - Uygulama arka plana geçince 3 s beklenir; kuyrukta işlem varsa en çok 10 s daha boşalması beklenir.
/// - Arka plan oturumu (BGAppRefreshTask): bağlan, `canli && kuyrukta == 0` olunca kapat; üst sınır süre.
///
/// Bütün durum `q` seri kuyruğunda değişir; URLSession geri çağrıları da oraya gelir. Çekirdek çağrıları
/// bu kuyrukta yapılır (ana iş parçacığında hiç). `Tasima.gonder/kapat` çekirdeğin etki kilidi altında
/// gelir: `q`'yu beklemez, yalnız sokete yazar.
final class BaglantiYoneticisi: NSObject, URLSessionWebSocketDelegate, @unchecked Sendable {
    static let paylasilan = BaglantiYoneticisi()

    struct Ayarlar {
        var ilkBeklemeMs: Double = 1_000
        var enCokBeklemeMs: Double = 60_000
        var sapma: Double = 0.2
        var acilisSuresi: TimeInterval = 20
        var pingAraligi: TimeInterval = 30
        var birakmaGecikmesi: TimeInterval = 3
        var bosaltmaSuresi: TimeInterval = 10
        var surumBekleme: TimeInterval = 30 * 60
        var yukariTekrar: TimeInterval = 60
        /// `/ajanda` çerçeve sınırı 2 Mi UTF-16 birimi; UTF-8'de en çok 3 katı.
        var azamiMesajBayt = 6 * 1024 * 1024

        func bekleme(deneme: Int, r: Double) -> TimeInterval {
            guard deneme > 0 else { return 0 }
            let taban = min(enCokBeklemeMs, ilkBeklemeMs * pow(2, Double(min(deneme - 1, 30))))
            let kaydirilmis = taban * (1 + sapma * (2 * min(max(r, 0), 1) - 1))
            return max(0, min(enCokBeklemeMs, kaydirilmis)) / 1000
        }
    }

    let ayar = Ayarlar()
    private let q = DispatchQueue(label: "dev.eren.ajanda.ag")
    private lazy var oturum: URLSession = {
        let kuyruk = OperationQueue()
        kuyruk.underlyingQueue = q
        kuyruk.maxConcurrentOperationCount = 1
        let yapilandirma = URLSessionConfiguration.default
        // WebSocket görevinde bu süre boşta okuma süresi gibi davranır: ping (30 s) ve servis nabzı (30 s)
        // aralığından uzun olmalı. Açılış süresini `acilisSuresi` ayrıca keser.
        yapilandirma.timeoutIntervalForRequest = 75
        yapilandirma.waitsForConnectivity = false
        return URLSession(configuration: yapilandirma, delegate: self, delegateQueue: kuyruk)
    }()

    // Durum (yalnız q'da)
    private var soket: Soket?
    private var soketSayaci = 0
    private var deneme = 0
    private var surumUyusmaz = false
    private var gorunur = false
    private var arkaPlanTalebi = 0
    private var bekleyenDeneme: DispatchWorkItem?
    private var birakmaIsi: DispatchWorkItem?
    private var yoklamaIsi: DispatchWorkItem?
    private var agVar = true
    private let yol = NWPathMonitor()
    private var izleniyor = false

    /// Bağlantı değişince (arayüz yeniden çizsin).
    var degisti: (@Sendable () -> Void)?

    private final class Soket {
        let no: Int
        let gorev: URLSessionWebSocketTask
        let tasima: SoketTasima
        var nesil: UInt64?
        var acildi = false
        var kapandi = false
        var ping: DispatchSourceTimer?
        /// Yanıtı gelmemiş ping var mı (yarı açık TCP'de `sendPing` geri çağrısı hiç gelmez).
        var pongBekleniyor = false
        init(no: Int, gorev: URLSessionWebSocketTask) {
            self.no = no
            self.gorev = gorev
            tasima = SoketTasima(gorev: gorev)
        }
    }

    /// Çekirdeğin yazma ucu. Etki kilidi altında çağrılır: bloklamaz, çekirdeğe girmez.
    final class SoketTasima: Tasima, @unchecked Sendable {
        private weak var gorev: URLSessionWebSocketTask?
        private let kilit = NSLock()
        private var kapaniyor = false

        init(gorev: URLSessionWebSocketTask) { self.gorev = gorev }

        func gonder(metin: String) -> Bool {
            kilit.lock()
            let kapali = kapaniyor
            kilit.unlock()
            guard !kapali, let gorev else { return false }
            gorev.send(.string(metin)) { [weak self] hata in
                if hata != nil { self?.kapat(neden: "gönderilemedi") }
            }
            return true
        }

        func kapat(neden: String) {
            kilit.lock()
            let zaten = kapaniyor
            kapaniyor = true
            kilit.unlock()
            guard !zaten else { return }
            gorev?.cancel(with: .normalClosure, reason: neden.data(using: .utf8).map { Data($0.prefix(120)) })
        }
    }

    // MARK: - Dış yüz (her iş parçacığından; hemen döner)

    /// Uygulama açılışında bir kez.
    func izle() {
        q.async {
            guard !self.izleniyor else { return }
            self.izleniyor = true
            // Tekil nesne (süreç boyu yaşar): güçlü yakalama sızıntı değildir.
            self.yol.pathUpdateHandler = { p in
                self.q.async { self.agDegisti(varMi: p.status == .satisfied) }
            }
            self.yol.start(queue: self.q)
        }
    }

    /// Arka plana geçişte kısa çalışma süresi: bırakma gecikmesi ve kuyruk boşaltması askıya alınmadan bitsin.
    private var arkaPlanGorevi: UIBackgroundTaskIdentifier = .invalid

    private func arkaPlanGoreviniBitir() {
        let g = arkaPlanGorevi
        arkaPlanGorevi = .invalid
        if g != .invalid { DispatchQueue.main.async { UIApplication.shared.endBackgroundTask(g) } }
    }

    /// Arayüz göründü (öne geldi).
    func basla() {
        q.async {
            self.arkaPlanGoreviniBitir()
            self.gorunur = true
            self.birakmaIsi?.cancel()
            self.birakmaIsi = nil
            self.hemenDene()
        }
    }

    /// Arayüz arka plana geçti.
    func birak() {
        q.async {
            if self.arkaPlanGorevi == .invalid {
                self.arkaPlanGorevi = UIApplication.shared.beginBackgroundTask(withName: "ajanda-birak") { [self] in
                    q.async { self.talepYoksaKapat(); self.arkaPlanGoreviniBitir() }
                }
            }
            self.gorunur = false
            self.birakmaIsi?.cancel()
            let is_ = DispatchWorkItem { self.birakmaZamani(bosaltmaBasi: Date()) }
            self.birakmaIsi = is_
            self.q.asyncAfter(deadline: .now() + self.ayar.birakmaGecikmesi, execute: is_)
        }
    }

    /// Eşleştirmeden sonra ya da kullanıcı "şimdi dene" deyince.
    func simdiDene() {
        q.async { self.hemenDene() }
    }

    /// Arka plan oturumu: bağlanır, eşitlenince ya da süre dolunca `bitti` çağrılır.
    func arkaPlanOturumu(sure: TimeInterval, iptalMi: @escaping @Sendable () -> Bool = { false },
                         bitti: @escaping @Sendable (Bool) -> Void) {
        q.async {
            guard let c = try? CekirdekErisimi.paylasilan.al(), (try? c.baglantiAdresi()) ?? nil != nil else {
                bitti(false)
                return
            }
            // Yerel kipte eşleşme varsa bağlanma birleştirme onayı ister: yalnız ön planda.
            if (try? c.kip()) == .yerel { bitti(false); return }
            self.arkaPlanTalebi += 1
            let son = Date().addingTimeInterval(sure)
            self.hemenDene()
            func yokla() {
                let d = try? c.baglantiDurumu()
                let tamam = d.map { $0.asama == .canli && $0.kuyrukta == 0 } ?? false
                if tamam || Date() >= son || self.surumUyusmaz || iptalMi() {
                    self.arkaPlanTalebi -= 1
                    self.talepYoksaKapat()
                    bitti(tamam)
                } else {
                    self.q.asyncAfter(deadline: .now() + 1) { yokla() }
                }
            }
            self.q.asyncAfter(deadline: .now() + 1) { yokla() }
        }
    }

    // MARK: - İç (q)

    private var talepVar: Bool { gorunur || arkaPlanTalebi > 0 }

    private func birakmaZamani(bosaltmaBasi: Date) {
        guard !gorunur else { return }
        if let s = soket, s.nesil != nil,
           let d = try? CekirdekErisimi.paylasilan.acikSa?.baglantiDurumu(), d.kuyrukta > 0,
           Date().timeIntervalSince(bosaltmaBasi) < ayar.bosaltmaSuresi {
            let is_ = DispatchWorkItem { [weak self] in self?.birakmaZamani(bosaltmaBasi: bosaltmaBasi) }
            birakmaIsi = is_
            q.asyncAfter(deadline: .now() + 1, execute: is_)
            return
        }
        talepYoksaKapat()
    }

    private func talepYoksaKapat() {
        guard !talepVar else { return }
        bekleyenDeneme?.cancel()
        bekleyenDeneme = nil
        if let s = soket { s.tasima.kapat(neden: "uygulama arka planda") }
        // Kapanış çerçevesine kısa pay, sonra çalışma süresi bırakılır.
        q.asyncAfter(deadline: .now() + 1) { if !self.talepVar { self.arkaPlanGoreviniBitir() } }
    }

    private func agDegisti(varMi yeni: Bool) {
        let onceki = agVar
        agVar = yeni
        if !yeni {
            bekleyenDeneme?.cancel()
            bekleyenDeneme = nil
        } else if !onceki {
            // Yalnız ağ yokken geri gelince: aynı ağın yinelenen güncellemeleri beklemeyi sıfırlamasın.
            deneme = 0
            if !surumUyusmaz { hemenDene() }
        }
    }

    private func hemenDene() {
        bekleyenDeneme?.cancel()
        bekleyenDeneme = nil
        guard soket == nil, talepVar, agVar else { return }
        guard let c = try? CekirdekErisimi.paylasilan.al(),
              let adres = (try? c.baglantiAdresi()) ?? nil,
              var url = URL(string: adres)
        else { return }
        #if DEBUG
        // Yalnız geliştirme: Tailscale'siz makinede yerel deneme servisine gitmek için QR adresinin yerine.
        if let yeni = ProcessInfo.processInfo.environment["AJANDA_ADRES_YONLENDIR"],
           var parca = URLComponents(url: url, resolvingAgainstBaseURL: false) {
            parca.host = yeni
            url = parca.url ?? url
        }
        #endif
        soketSayaci += 1
        let gorev = oturum.webSocketTask(with: url)
        gorev.maximumMessageSize = ayar.azamiMesajBayt
        let s = Soket(no: soketSayaci, gorev: gorev)
        soket = s
        gorev.resume()
        // Açılış süresi
        q.asyncAfter(deadline: .now() + ayar.acilisSuresi) { [weak self] in
            guard let self, self.soket === s, !s.acildi else { return }
            s.gorev.cancel(with: .goingAway, reason: nil)
            self.kapandi(s, kod: nil)
        }
        haberVer()
    }

    private func soketBul(_ gorev: URLSessionTask) -> Soket? {
        guard let s = soket, s.gorev === gorev else { return nil }
        return s
    }

    private func acildi(_ s: Soket) {
        s.acildi = true
        do {
            let c = try CekirdekErisimi.paylasilan.al()
            s.nesil = try c.baglantiAcildi(tasima: s.tasima)
        } catch {
            NSLog("Ajanda: bağlantı açılamadı: \(hataMetni(error))")
            s.tasima.kapat(neden: "çekirdek bağlantıyı açamadı")
            kapandi(s, kod: nil)
            return
        }
        oku(s)
        let zamanlayici = DispatchSource.makeTimerSource(queue: q)
        zamanlayici.schedule(deadline: .now() + ayar.pingAraligi, repeating: ayar.pingAraligi)
        zamanlayici.setEventHandler { [weak self, weak s] in
            guard let self, let s else { return }
            if s.pongBekleniyor {
                // Önceki ping bir tam aralıkta yanıtlanmadı: bağlantı ölü sayılır.
                s.tasima.kapat(neden: "ping yanıtsız")
                s.gorev.cancel(with: .goingAway, reason: nil)
                self.kapandi(s, kod: nil)
                return
            }
            s.pongBekleniyor = true
            s.gorev.sendPing { hata in
                self.q.async {
                    s.pongBekleniyor = false
                    if hata != nil { s.tasima.kapat(neden: "ping yanıtsız") }
                }
            }
        }
        zamanlayici.resume()
        s.ping = zamanlayici
        durumuIsle()
    }

    private func oku(_ s: Soket) {
        s.gorev.receive { [weak self] sonuc in
            guard let self else { return }
            self.q.async {
                guard self.soket === s, !s.kapandi, let nesil = s.nesil else { return }
                switch sonuc {
                case let .success(.string(metin)):
                    do {
                        try CekirdekErisimi.paylasilan.al().cerceveGeldi(nesil: nesil, metin: metin)
                    } catch {
                        NSLog("Ajanda: çerçeve işlenemedi: \(hataMetni(error))")
                    }
                    self.durumuIsle()
                    self.oku(s)
                case .success:
                    // İkili çerçeve sözleşmede yok (1003).
                    s.gorev.cancel(with: .unsupportedData, reason: nil)
                    self.kapandi(s, kod: nil)
                case .failure:
                    let kod = s.gorev.closeCode == .invalid ? nil : Int32(s.gorev.closeCode.rawValue)
                    self.kapandi(s, kod: kod)
                }
            }
        }
    }

    /// Bağlantının bittiği tek yer (birden çok kez gelebilir; ilki sayılır).
    private func kapandi(_ s: Soket, kod: Int32?) {
        guard !s.kapandi else { return }
        s.kapandi = true
        s.ping?.cancel()
        s.ping = nil
        if let nesil = s.nesil {
            try? CekirdekErisimi.paylasilan.acikSa?.baglantiKapandi(nesil: nesil, kapanisKodu: kod)
        }
        if soket === s { soket = nil }
        yoklamaIsi?.cancel()
        yoklamaIsi = nil
        let d = try? CekirdekErisimi.paylasilan.acikSa?.baglantiDurumu()
        surumUyusmaz = d?.surumUyusmazligi != nil
        haberVer()
        guard talepVar, agVar else { return }
        let bekle: TimeInterval
        if surumUyusmaz {
            bekle = gorunur ? ayar.surumBekleme : .infinity
        } else {
            deneme += 1
            bekle = ayar.bekleme(deneme: deneme, r: Double.random(in: 0...1))
        }
        guard bekle.isFinite else { return }
        let is_ = DispatchWorkItem { [weak self] in self?.hemenDene() }
        bekleyenDeneme = is_
        q.asyncAfter(deadline: .now() + bekle, execute: is_)
    }

    /// Her çerçeveden sonra: canlıya ulaşınca sayaç sıfırlanır; yukarı deneme/geçmiş zaman aşımı yoklaması
    /// kurulur (çekirdek o anda `baglantiDurumu` çağrısında bağlantıyı kendisi kapatır).
    private func durumuIsle() {
        guard let d = try? CekirdekErisimi.paylasilan.acikSa?.baglantiDurumu() else { return }
        if d.asama == .canli {
            deneme = 0
            surumUyusmaz = false
        }
        yoklamaIsi?.cancel()
        yoklamaIsi = nil
        let simdi = SistemZamani().simdiMs()
        let anlar = [d.asama == .canli ? d.yukariDenemeMs : nil, d.gecmisBeklemeMs].compactMap { $0 }
        if soket != nil, let en = anlar.min() {
            let bekle = min(ayar.yukariTekrar, max(0.5, Double(en - simdi) / 1000))
            let is_ = DispatchWorkItem { [weak self] in self?.durumuIsle() }
            yoklamaIsi = is_
            q.asyncAfter(deadline: .now() + bekle, execute: is_)
        }
        haberVer()
    }

    private func haberVer() { degisti?() }

    // MARK: - URLSessionWebSocketDelegate (q'da)

    func urlSession(_ session: URLSession, webSocketTask: URLSessionWebSocketTask, didOpenWithProtocol protocol: String?) {
        guard let s = soketBul(webSocketTask), !s.acildi else { return }
        acildi(s)
    }

    func urlSession(_ session: URLSession, webSocketTask: URLSessionWebSocketTask,
                    didCloseWith closeCode: URLSessionWebSocketTask.CloseCode, reason: Data?) {
        guard let s = soketBul(webSocketTask) else { return }
        kapandi(s, kod: closeCode == .invalid ? nil : Int32(closeCode.rawValue))
    }

    func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError error: Error?) {
        guard let s = soketBul(task) else { return }
        let g = s.gorev
        kapandi(s, kod: g.closeCode == .invalid ? nil : Int32(g.closeCode.rawValue))
    }
}
