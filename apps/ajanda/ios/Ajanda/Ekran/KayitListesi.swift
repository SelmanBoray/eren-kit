import SwiftUI

enum ListeTuru {
    case tarihli, tarihsiz
}

struct KayitListesi: View {
    @Environment(AjandaModeli.self) private var model
    let baslik: String
    let tur: ListeTuru
    @State private var arama = ""

    var body: some View {
        @Bindable var model = model
        List {
            if model.kip == .yerel, model.birlestirme != nil {
                Section {
                    NavigationLink {
                        BirlestirmeGorunumu()
                    } label: {
                        Label("PC'deki ajandayla birleştirme onayınızı bekliyor", systemImage: "arrow.triangle.merge")
                            .foregroundStyle(.orange)
                    }
                }
            }
            if !model.retler.isEmpty {
                Section {
                    NavigationLink {
                        RetListesi()
                    } label: {
                        Label("\(model.retler.count) değişiklik PC'de reddedildi", systemImage: "exclamationmark.triangle")
                            .foregroundStyle(.red)
                    }
                }
            }
            if tur == .tarihsiz, !model.taslaklar.isEmpty {
                Section("Taslaklar (onay bekliyor)") {
                    ForEach(suz(model.taslaklar)) { g in
                        NavigationLink(value: g.id) { KayitSatiri(gorunum: g) }
                    }
                }
            }
            switch tur {
            case .tarihli:
                let gruplar = gruplu(suz(model.tarihli))
                if gruplar.isEmpty {
                    bosDurum("Tarihli kayıt yok", "Sağ üstteki + ile randevu ya da görev ekleyin.")
                }
                ForEach(gruplar, id: \.0) { tarih, kayitlar in
                    Section(Metin.gunBasligi(tarih)) {
                        ForEach(kayitlar) { g in
                            NavigationLink(value: g.id) { KayitSatiri(gorunum: g) }
                                .swipeActions(edge: .leading) { tamamlaDugmesi(g) }
                                .swipeActions(edge: .trailing) { silDugmesi(g) }
                        }
                    }
                }
            case .tarihsiz:
                let liste = suz(model.tarihsiz)
                if liste.isEmpty {
                    bosDurum("Tarihsiz kayıt yok", "Tarihi olmayan işler ve notlar burada durur.")
                }
                Section {
                    ForEach(liste) { g in
                        NavigationLink(value: g.id) { KayitSatiri(gorunum: g) }
                            .swipeActions(edge: .leading) { tamamlaDugmesi(g) }
                            .swipeActions(edge: .trailing) { silDugmesi(g) }
                    }
                }
            }
        }
        .listStyle(.insetGrouped)
        .navigationTitle(baslik)
        .navigationDestination(for: String.self) { KayitAyrinti(kayitId: $0) }
        .searchable(text: $arama, prompt: "Ara")
        .refreshable {
            BaglantiYoneticisi.paylasilan.simdiDene()
            model.yenile()
        }
        .toolbar {
            ToolbarItem(placement: .secondaryAction) {
                Toggle("Kapananları göster", isOn: $model.kapalilarDahil)
            }
        }
    }

    private func suz(_ l: [KayitGorunumu]) -> [KayitGorunumu] {
        let a = arama.trimmingCharacters(in: .whitespaces)
        guard !a.isEmpty else { return l }
        return l.filter {
            $0.kayit.baslik.localizedCaseInsensitiveContains(a)
                || ($0.kayit.aciklama?.localizedCaseInsensitiveContains(a) ?? false)
        }
    }

    private func gruplu(_ l: [KayitGorunumu]) -> [(String, [KayitGorunumu])] {
        var sira: [String] = []
        var kova: [String: [KayitGorunumu]] = [:]
        for g in l {
            let t = Metin.baslangicTarihi(g.kayit.zaman) ?? "—"
            if kova[t] == nil { sira.append(t) }
            kova[t, default: []].append(g)
        }
        return sira.sorted().map { ($0, kova[$0] ?? []) }
    }

    @ViewBuilder
    private func tamamlaDugmesi(_ g: KayitGorunumu) -> some View {
        let acik = g.kayit.durum == .acik
        Button {
            model.islem(acik ? "Tamamlandı" : "Yeniden açıldı") {
                try $0.durumDegistir(kayitId: g.id, durum: acik ? .tamam : .acik, ornekTarihi: nil)
            }
        } label: {
            Label(acik ? "Tamamla" : "Aç", systemImage: acik ? "checkmark" : "arrow.uturn.backward")
        }
        .tint(.green)
    }

    @ViewBuilder
    private func silDugmesi(_ g: KayitGorunumu) -> some View {
        Button(role: .destructive) {
            model.islem("Silindi") { try $0.sil(kayitId: g.id) }
        } label: {
            Label("Sil", systemImage: "trash")
        }
    }

    private func bosDurum(_ b: String, _ a: String) -> some View {
        ContentUnavailableView(b, systemImage: "calendar", description: Text(a))
            .listRowBackground(Color.clear)
    }
}

struct KayitSatiri: View {
    let gorunum: KayitGorunumu
    var ornekDurumu: KayitDurumu?
    var ornekTarihi: String?

    var body: some View {
        let k = gorunum.kayit
        let durum = ornekDurumu ?? k.durum
        HStack(alignment: .top, spacing: 12) {
            Image(systemName: simge(durum, k.tur))
                .font(.title3)
                .foregroundStyle(durum == .acik ? Color.accentColor : .secondary)
                .frame(width: 26)
            VStack(alignment: .leading, spacing: 3) {
                HStack(spacing: 6) {
                    if let s = k.v3.simge, !s.isEmpty { Text(s) }
                    Text(k.baslik)
                        .font(.body.weight(.medium))
                        .strikethrough(durum != .acik)
                        .foregroundStyle(durum == .acik ? .primary : .secondary)
                        .lineLimit(2)
                }
                HStack(spacing: 6) {
                    if let z = k.zaman { Text(Metin.zaman(z)) }
                    if k.tekrar != nil { Image(systemName: "repeat") }
                    if !k.hatirlatmalar.isEmpty { Image(systemName: "bell") }
                }
                .font(.caption)
                .foregroundStyle(.secondary)
                HStack(spacing: 6) {
                    if k.taslak { Rozet("Taslak", .orange) }
                    if gorunum.bekleyen { Rozet("Gönderilmedi", .gray) }
                    if gorunum.ertelenen { Rozet("Ertelendi", .purple) }
                    if k.kaynak.yol != .elle { Rozet(Metin.kaynak(k.kaynak.yol), .blue) }
                }
            }
            Spacer(minLength: 0)
        }
        .padding(.vertical, 2)
    }

    private func simge(_ d: KayitDurumu, _ t: KayitTuru) -> String {
        switch d {
        case .tamam: return "checkmark.circle.fill"
        case .iptal: return "xmark.circle"
        case .acik: return t == .gorev ? "circle" : Metin.turSimgesi(t)
        }
    }
}

struct Rozet: View {
    let metin: String
    let renk: Color
    init(_ metin: String, _ renk: Color) {
        self.metin = metin
        self.renk = renk
    }

    var body: some View {
        Text(metin)
            .font(.caption2.weight(.semibold))
            .padding(.horizontal, 6).padding(.vertical, 2)
            .background(renk.opacity(0.15), in: Capsule())
            .foregroundStyle(renk)
    }
}
