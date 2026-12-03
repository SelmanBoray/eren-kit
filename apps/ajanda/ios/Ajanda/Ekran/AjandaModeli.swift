import Foundation
import Observation

/// Arayüzün tek veri kaynağı: çekirdek sorgularının son hali. Çekirdek `Gozlemci.degisti` ile haber verir,
/// model kısa bir gecikmeyle (art arda değişiklikler tek yenilemede) yeniden sorgular.
@MainActor
@Observable
final class AjandaModeli {
    var tarihli: [KayitGorunumu] = []
    var tarihsiz: [KayitGorunumu] = []
    var taslaklar: [KayitGorunumu] = []
    var silinenler: [KayitGorunumu] = []
    var retler: [RetGirdisi] = []
    var baglanti: BaglantiDurumu?
    var eslesme: EslesmeDurumu = .yok
    var kip: CalismaKipi = .yerel
    var birlestirme: BirlestirmeOnizlemesi?
    var sonGecis: GecisOzeti?
    var kapalilarDahil = false { didSet { yenile() } }
    var hata: String?
    var bilgi: String?
    /// Takvim ve ayrıntı ekranları için: her değişiklikte artar (görünümler yeniden sorgular).
    var surum = 0
    var acilacakKayit: String?

    @ObservationIgnored private var gozlemciNo: UInt64?
    @ObservationIgnored private var bekleyen = false
    /// Yenileme sırası: geç biten eski sorgu yenisinin üstüne yazmasın.
    @ObservationIgnored private var yenilemeNo = 0

    init() {}

    func basla() {
        guard gozlemciNo == nil else { return }
        let gozlemci = ModelGozlemcisi { [weak self] in
            Task { @MainActor in self?.degisimGeldi() }
        }
        BaglantiYoneticisi.paylasilan.degisti = { [weak self] in
            Task { @MainActor in self?.degisimGeldi() }
        }
        Task {
            do {
                let no = try await CekirdekErisimi.paylasilan.arkada { $0.gozlemciEkle(gozlemci: gozlemci) }
                gozlemciNo = no
            } catch {
                hata = "Çekirdek açılamadı: \(hataMetni(error))"
            }
            yenile()
        }
    }

    private func degisimGeldi() {
        guard !bekleyen else { return }
        bekleyen = true
        Task {
            try? await Task.sleep(nanoseconds: 120_000_000)
            bekleyen = false
            yenile()
        }
    }

    struct Anlik: Sendable {
        var tarihli: [KayitGorunumu]
        var tarihsiz: [KayitGorunumu]
        var taslaklar: [KayitGorunumu]
        var silinenler: [KayitGorunumu]
        var retler: [RetGirdisi]
        var baglanti: BaglantiDurumu?
        var eslesme: EslesmeDurumu
        var kip: CalismaKipi
        var birlestirme: BirlestirmeOnizlemesi?
        var sonGecis: GecisOzeti?
    }

    func yenile() {
        let kapali = kapalilarDahil
        yenilemeNo += 1
        let no = yenilemeNo
        Task {
            do {
                let a = try await CekirdekErisimi.paylasilan.arkada { c in
                    Anlik(
                        tarihli: try c.liste(sorgu: ListeSorgusu(sekme: .tarihli, kapalilarDahil: kapali)),
                        tarihsiz: try c.liste(sorgu: ListeSorgusu(sekme: .tarihsiz, kapalilarDahil: kapali)),
                        taslaklar: try c.liste(sorgu: ListeSorgusu(sekme: .taslaklar, kapalilarDahil: true)),
                        silinenler: try c.liste(sorgu: ListeSorgusu(sekme: .silinenler, kapalilarDahil: true)),
                        retler: try c.retListesi(),
                        baglanti: try? c.baglantiDurumu(),
                        eslesme: (try? c.eslesmeDurumu()) ?? .yok,
                        kip: (try? c.kip()) ?? .yerel,
                        birlestirme: try? c.birlestirmeOnizlemesi(),
                        sonGecis: try? c.sonGecis()
                    )
                }
                guard no == yenilemeNo else { return }
                tarihli = a.tarihli
                tarihsiz = a.tarihsiz
                taslaklar = a.taslaklar
                silinenler = a.silinenler
                retler = a.retler
                baglanti = a.baglanti
                eslesme = a.eslesme
                kip = a.kip
                birlestirme = a.birlestirme
                sonGecis = a.sonGecis
                surum += 1
            } catch {
                hata = hataMetni(error)
            }
        }
    }

    /// Çekirdek işlemi: hata kullanıcıya gösterilir, başarıda isteğe bağlı bilgi.
    func islem(_ basari: String? = nil, _ is_: @escaping @Sendable (Cekirdek) throws -> Void) {
        Task {
            do {
                try await CekirdekErisimi.paylasilan.arkada(is_)
                if let basari { bilgi = basari }
                BaglantiYoneticisi.paylasilan.simdiDene()
            } catch {
                hata = hataMetni(error)
            }
            yenile()
        }
    }
}

final class ModelGozlemcisi: Gozlemci, @unchecked Sendable {
    let haber: @Sendable () -> Void
    init(_ haber: @escaping @Sendable () -> Void) { self.haber = haber }
    func degisti(degisim: Degisim) { haber() }
}

extension KayitGorunumu: Identifiable {
    public var id: String { kayit.kayitId }
}

extension RetGirdisi: Identifiable {
    public var id: String { islemId }
}

extension TakvimOgesi: Identifiable {
    public var id: String { gorunum.kayit.kayitId + "|" + (ornekTarihi ?? "") }
}
