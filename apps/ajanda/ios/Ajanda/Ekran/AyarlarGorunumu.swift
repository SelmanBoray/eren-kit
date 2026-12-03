import SwiftUI
import UniformTypeIdentifiers
import UserNotifications

struct AyarlarGorunumu: View {
    @Environment(AjandaModeli.self) private var model
    @State private var kaldirOnayi = false
    @State private var koparOnayi = false
    @State private var disaDosya: URL?
    @State private var iceSecici = false
    @State private var iceBelge: Data?
    @State private var iceOnizleme: IceAktarmaOnizlemesi?
    @State private var bildirimIzni: UNAuthorizationStatus = .notDetermined

    var body: some View {
        @Bindable var model = model
        List {
            Section("PC bağlantısı") {
                switch model.eslesme {
                case .yok:
                    Text("Eşleşme yok: kayıtlar yalnız bu cihazda.").foregroundStyle(.secondary)
                    NavigationLink("PC ile eşleştir") { EslestirmeGorunumu() }
                case let .bekliyor(host, port):
                    LabeledContent("Eşleştiriliyor", value: "\(host):\(port)")
                    Button("Vazgeç", role: .destructive) { model.islem { try $0.eslesmeyiKaldir() } }
                case let .eslesti(deviceId, host, port):
                    LabeledContent("PC", value: "\(host):\(port)")
                    LabeledContent("Cihaz kimliği", value: String(deviceId.prefix(12)) + "…")
                case let .reddedildi(kod):
                    Text("PC eşleşmeyi reddetti: \(Metin.kanalHatasi(kod))").foregroundStyle(.red)
                    NavigationLink("Yeniden eşleştir") { EslestirmeGorunumu() }
                }
                LabeledContent("Çalışma kipi", value: model.kip == .bagli ? "PC'ye bağlı" : "Yerel")
                if let b = model.baglanti {
                    LabeledContent("Durum", value: Metin.asama(b.asama))
                    if b.kuyrukta > 0 { LabeledContent("Gönderilmeyi bekleyen", value: "\(b.kuyrukta)") }
                    if let t = b.sonEsitlenmeMs { LabeledContent("Son eşitleme", value: Metin.anMetni(t)) }
                    if let h = b.sonHata { LabeledContent("Son hata", value: Metin.kanalHatasi(h)) }
                    if let s = b.surumUyusmazligi {
                        Text(s == .servisEski ? "PC'deki servis eski: PC'yi güncelleyin."
                             : s == .uygulamaEski ? "Uygulama eski: güncelleyin." : "Sürüm uyuşmuyor.")
                            .foregroundStyle(.red)
                    }
                }
                if case .eslesti = model.eslesme {
                    Button("Şimdi eşitle", systemImage: "arrow.triangle.2.circlepath") {
                        BaglantiYoneticisi.paylasilan.simdiDene()
                    }
                }
                if model.birlestirme != nil {
                    NavigationLink("Birleştirme önizlemesi") { BirlestirmeGorunumu() }
                }
                if !model.retler.isEmpty {
                    NavigationLink("Reddedilen değişiklikler (\(model.retler.count))") { RetListesi() }
                }
                if case .eslesti = model.eslesme {
                    Button("Bağlantıyı kopar (kayıtlar kalır)", role: .destructive) { koparOnayi = true }
                        .confirmationDialog("PC bağlantısı koparılsın mı? Kayıtlar bu cihazda kalır; gönderilmemiş değişiklikler PC'ye gitmez.",
                                            isPresented: $koparOnayi, titleVisibility: .visible) {
                            Button("Kopar", role: .destructive) {
                                model.islem("Bağlantı koparıldı") { _ = try $0.baglantiyiKopar() }
                            }
                        }
                    Button("Eşleşmeyi kaldır", role: .destructive) { kaldirOnayi = true }
                        .confirmationDialog("Eşleşme ve cihaz anahtarı silinsin mi? Kayıtlar bu cihazda kalır.",
                                            isPresented: $kaldirOnayi, titleVisibility: .visible) {
                            Button("Kaldır", role: .destructive) {
                                model.islem("Eşleşme kaldırıldı") { try $0.eslesmeyiKaldir() }
                            }
                        }
                }
                if let g = model.sonGecis {
                    Text(gecisMetni(g)).font(.caption).foregroundStyle(.secondary)
                }
            }

            Section("Hatırlatmalar") {
                switch bildirimIzni {
                case .denied:
                    Text("Bildirim izni kapalı: hatırlatmalar gösterilemez.").foregroundStyle(.red)
                    Button("Ayarları aç") {
                        if let u = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(u) }
                    }
                case .notDetermined:
                    Button("Bildirim izni ver") {
                        Task {
                            _ = try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge])
                            await izniOku()
                            model.islem { try $0.alarmlariYenidenKur(neden: .uygulamaAcildi) }
                        }
                    }
                default:
                    Label("Bildirimler açık", systemImage: "bell.badge").foregroundStyle(.green)
                }
                Text("iOS bir uygulamaya en çok 64 bekleyen bildirim tanır; en yakın 64 hatırlatma kurulu tutulur, kalanlar uygulama açıldıkça sıraya girer.")
                    .font(.caption).foregroundStyle(.secondary)
            }

            Section("Görünüm") {
                Toggle("Tamamlanan ve iptal edilenleri göster", isOn: $model.kapalilarDahil)
                NavigationLink("Silinenler (\(model.silinenler.count))") { SilinenlerListesi() }
            }

            Section("Yedek") {
                Button("Dışa aktar (ajanda.json)", systemImage: "square.and.arrow.up") { disaAktar() }
                if let u = disaDosya {
                    ShareLink(item: u) { Label("Paylaş: \(u.lastPathComponent)", systemImage: "doc") }
                }
                Button("İçe aktar…", systemImage: "square.and.arrow.down") { iceSecici = true }
            }

            Section("Hakkında") {
                LabeledContent("Uygulama", value: Bundle.main.surumMetni)
                LabeledContent("Çekirdek", value: cekirdekSurumu())
                LabeledContent("SQLite", value: sqliteSurumu())
            }
        }
        .navigationTitle("Ayarlar")
        .task { await izniOku() }
        .fileImporter(isPresented: $iceSecici, allowedContentTypes: [.json, .data]) { sonuc in
            guard case let .success(url) = sonuc else { return }
            let erisim = url.startAccessingSecurityScopedResource()
            defer { if erisim { url.stopAccessingSecurityScopedResource() } }
            guard let veri = try? Data(contentsOf: url) else { model.hata = "Dosya okunamadı."; return }
            iceBelge = veri
            Task {
                do {
                    iceOnizleme = try await CekirdekErisimi.paylasilan.arkada { try $0.iceAktarmaOnizlemesiBayt(belge: veri) }
                } catch {
                    model.hata = hataMetni(error)
                }
            }
        }
        .sheet(item: Binding(get: { iceOnizleme.map { OnizlemeSarmali(o: $0) } }, set: { if $0 == nil { iceOnizleme = nil } })) { s in
            IceAktarmaOnayi(onizleme: s.o) {
                guard let veri = iceBelge else { return }
                let iz = s.o.iz
                model.islem("İçe aktarıldı") { _ = try $0.iceAktarBayt(belge: veri, iz: iz) }
                iceOnizleme = nil
            } vazgec: {
                iceOnizleme = nil
            }
        }
    }

    private func izniOku() async {
        bildirimIzni = await UNUserNotificationCenter.current().notificationSettings().authorizationStatus
    }

    private func disaAktar() {
        Task {
            do {
                let d = try await CekirdekErisimi.paylasilan.arkada { try $0.disaAktar() }
                let bicim = aktarmaBicimi()
                let url = FileManager.default.temporaryDirectory.appendingPathComponent(bicim.belgeAdi)
                try d.belge.write(to: url, atomically: true, encoding: .utf8)
                disaDosya = url
                model.bilgi = "\(d.kayit) kayıt dışa aktarıldı"
            } catch {
                model.hata = hataMetni(error)
            }
        }
    }

    private func gecisMetni(_ g: GecisOzeti) -> String {
        let neden: String
        switch g.neden {
        case .koparma: neden = "Bağlantı koparıldı"
        case .eslesmeKaldirildi: neden = "Eşleşme kaldırıldı"
        case .depoDegisti: neden = "PC'deki depo değişti"
        }
        var s = "\(neden) (\(Metin.anMetni(g.tsMs)))"
        if g.koparma.gonderilmeyenIslem > 0 { s += " · \(g.koparma.gonderilmeyenIslem) değişiklik PC'ye gitmedi" }
        return s
    }
}

struct OnizlemeSarmali: Identifiable {
    let o: IceAktarmaOnizlemesi
    var id: String { o.iz }
}

struct IceAktarmaOnayi: View {
    let onizleme: IceAktarmaOnizlemesi
    let onayla: () -> Void
    let vazgec: () -> Void

    var body: some View {
        NavigationStack {
            List {
                Section("Belgede") {
                    LabeledContent("Toplam kayıt", value: "\(onizleme.toplam)")
                    LabeledContent("Dışa aktarma", value: Metin.anMetni(onizleme.disaAktarmaMs))
                }
                Section("Ne olacak") {
                    satir("Yeni", onizleme.yeni)
                    satir("Güncellenecek", onizleme.guncellenecek)
                    satir("Aynı", onizleme.ayni)
                    satir("Atlanacak", onizleme.atlanacak)
                    satir("Silinecek", onizleme.silinecek)
                    satir("Geri yüklenecek", onizleme.geriYuklenecek)
                    satir("Geçersiz", onizleme.gecersiz)
                    satir("Sınır aşan", onizleme.sinirAsan)
                    if onizleme.kuyrugaGirecekIslem > 0 {
                        satir("PC'ye gidecek işlem", onizleme.kuyrugaGirecekIslem)
                    }
                }
                if !onizleme.gecersizler.isEmpty {
                    Section("Geçersizler") {
                        ForEach(onizleme.gecersizler, id: \.sira) { g in
                            Text("#\(g.sira) \(g.alan): \(g.neden)").font(.caption)
                        }
                    }
                }
            }
            .navigationTitle("İçe aktarma")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Vazgeç", action: vazgec) }
                ToolbarItem(placement: .confirmationAction) { Button("Uygula", action: onayla) }
            }
        }
    }

    @ViewBuilder
    private func satir(_ b: String, _ n: Int32) -> some View {
        if n > 0 { LabeledContent(b, value: "\(n)") }
    }
}

struct SilinenlerListesi: View {
    @Environment(AjandaModeli.self) private var model

    var body: some View {
        List {
            if model.silinenler.isEmpty {
                Text("Silinen kayıt yok").foregroundStyle(.secondary)
            }
            ForEach(model.silinenler) { g in
                KayitSatiri(gorunum: g)
                    .swipeActions {
                        Button("Geri yükle") {
                            model.islem("Geri yüklendi") { try $0.geriYukle(kayitId: g.id) }
                        }
                        .tint(.blue)
                    }
            }
        }
        .navigationTitle("Silinenler")
    }
}

struct RetListesi: View {
    @Environment(AjandaModeli.self) private var model
    @State private var duzeltilen: RetGirdisi?

    var body: some View {
        List {
            if model.retler.isEmpty {
                Text("Reddedilen değişiklik yok").foregroundStyle(.secondary)
            }
            ForEach(model.retler) { r in
                VStack(alignment: .leading, spacing: 4) {
                    Text(r.govde?.baslik ?? r.kayitId).font(.headline)
                    Text("\(Metin.islem(r.islem)) · \(Metin.retNedeni(r.neden))").font(.callout)
                    Text(Metin.anMetni(r.tsMs)).font(.caption).foregroundStyle(.secondary)
                    if r.ulasmisOlabilir {
                        Text("Değişiklik PC'ye ulaşmış olabilir.").font(.caption).foregroundStyle(.orange)
                    }
                    HStack {
                        if r.govde != nil {
                            Button("Düzelt") { duzeltilen = r }.buttonStyle(.bordered)
                        }
                        Button("At", role: .destructive) {
                            model.islem("Atıldı") { try $0.retAt(islemId: r.islemId) }
                        }
                        .buttonStyle(.bordered)
                    }
                }
                .padding(.vertical, 4)
            }
        }
        .navigationTitle("Reddedilenler")
        .sheet(item: $duzeltilen) { r in
            KayitFormu(duzenlenen: nil, retIslemi: r.islemId, ilkGovde: r.govde)
        }
    }
}

/// Yerel kipte eşleştikten sonra PC'deki ajandayla birleştirme onayı (D4).
struct BirlestirmeGorunumu: View {
    @Environment(AjandaModeli.self) private var model
    @Environment(\.dismiss) private var kapat

    var body: some View {
        List {
            if let b = model.birlestirme {
                Section {
                    Text("Bu cihazdaki kayıtlar PC'deki ajandayla birleştirilecek. Onaylamadan önce özeti inceleyin.")
                        .font(.callout)
                }
                Section("Özet") {
                    LabeledContent("PC'den gelecek", value: "\(b.servistenGelecek)")
                    LabeledContent("Yeni (bu cihazdan)", value: "\(b.yeni)")
                    LabeledContent("Değişen", value: "\(b.degisen)")
                    LabeledContent("Aynı", value: "\(b.ayni)")
                    LabeledContent("Çakışan", value: "\(b.cakisanlar.count)")
                    LabeledContent("PC'de silinmiş", value: "\(b.pcSilmisler.count)")
                    LabeledContent("PC'ye gidecek işlem", value: "\(b.islem)")
                    if !b.olasiCiftler.isEmpty { LabeledContent("Olası çift kayıt", value: "\(b.olasiCiftler.count)") }
                }
                Section {
                    Button("Birleştirmeyi onayla") {
                        let iz = b.iz
                        model.islem("Birleştirildi") { _ = try $0.birlestirmeyiOnayla(iz: iz) }
                        kapat()
                    }
                    .bold()
                    Button("Vazgeç (yerel kipte kal)", role: .destructive) {
                        model.islem("Birleştirmeden vazgeçildi") { _ = try $0.birlestirmedenVazgec() }
                        kapat()
                    }
                }
            } else {
                Text("Bekleyen birleştirme yok").foregroundStyle(.secondary)
            }
        }
        .navigationTitle("Birleştirme")
    }
}

extension Bundle {
    var surumMetni: String {
        let s = infoDictionary?["CFBundleShortVersionString"] as? String ?? "?"
        let d = infoDictionary?["CFBundleVersion"] as? String ?? "?"
        return "\(s) (\(d))"
    }
}
