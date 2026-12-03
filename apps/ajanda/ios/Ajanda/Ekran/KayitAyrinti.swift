import SwiftUI

struct KayitAyrinti: View {
    @Environment(AjandaModeli.self) private var model
    @Environment(\.dismiss) private var kapat
    let kayitId: String
    var ornekTarihi: String?

    @State private var gorunum: KayitGorunumu?
    @State private var yuklendi = false
    @State private var duzenle = false
    @State private var silOnayi = false
    @State private var gecmis: GecmisSayfasi?

    var body: some View {
        Group {
            if let g = gorunum {
                icerik(g)
            } else if yuklendi {
                ContentUnavailableView("Kayıt yok", systemImage: "questionmark.circle",
                                       description: Text("Kayıt silinmiş ya da başka cihazdan değişmiş olabilir."))
            } else {
                ProgressView()
            }
        }
        .navigationTitle(gorunum.map { Metin.tur($0.kayit.tur) } ?? "Kayıt")
        .navigationBarTitleDisplayMode(.inline)
        .task(id: model.surum) { await yukle() }
        .sheet(isPresented: $duzenle) {
            if let g = gorunum { KayitFormu(duzenlenen: g) }
        }
    }

    private func yukle() async {
        let id = kayitId
        let bagli = model.kip == .bagli
        let sonuc = try? await CekirdekErisimi.paylasilan.arkada { c -> (KayitGorunumu?, GecmisSayfasi?) in
            (try c.kayit(kayitId: id), bagli ? try? c.gecmis(kayitId: id) : nil)
        }
        guard !Task.isCancelled else { return }
        gorunum = sonuc?.0
        gecmis = sonuc?.1
        yuklendi = true
    }

    @ViewBuilder
    private func icerik(_ g: KayitGorunumu) -> some View {
        let k = g.kayit
        List {
            Section {
                VStack(alignment: .leading, spacing: 8) {
                    HStack {
                        if let s = k.v3.simge, !s.isEmpty { Text(s).font(.title) }
                        Text(k.baslik).font(.title2.weight(.semibold))
                            .strikethrough(k.durum != .acik)
                            .textSelection(.enabled)
                    }
                    HStack(spacing: 6) {
                        Rozet(Metin.tur(k.tur), .accentColor)
                        Rozet(Metin.durum(k.durum), k.durum == .acik ? .green : .secondary)
                        if k.taslak { Rozet("Taslak", .orange) }
                        if g.bekleyen { Rozet("Gönderilmedi", .gray) }
                    }
                }
                .padding(.vertical, 4)
                if let a = k.aciklama, !a.isEmpty {
                    Text(a).textSelection(.enabled)
                }
            }

            Section("Zaman") {
                if let z = k.zaman {
                    LabeledContent("Ne zaman", value: Metin.zaman(z))
                    if let ifade = ifade(z), !ifade.isEmpty {
                        LabeledContent("İfade", value: ifade)
                    }
                } else {
                    Text("Tarihsiz").foregroundStyle(.secondary)
                }
                if let t = k.tekrar { LabeledContent("Tekrar", value: Metin.tekrar(t)) }
                if !k.hatirlatmalar.isEmpty {
                    LabeledContent("Hatırlatma", value: k.hatirlatmalar.map(Metin.hatirlatma).joined(separator: ", "))
                }
            }

            if !k.v3.baglantilar.isEmpty || k.v3.bolge != nil {
                Section("Ek bilgiler") {
                    if let b = k.v3.bolge { LabeledContent("Bölge", value: b) }
                    ForEach(k.v3.baglantilar, id: \.url) { b in
                        if let url = URL(string: b.url) {
                            Link(b.baslik ?? b.url, destination: url)
                        } else {
                            Text(b.url)
                        }
                    }
                }
            }

            Section("İşlemler") {
                if k.silindi {
                    Button("Geri yükle", systemImage: "arrow.uturn.backward") {
                        model.islem("Geri yüklendi") { try $0.geriYukle(kayitId: k.kayitId) }
                    }
                } else {
                    if k.taslak {
                        Button("Onayla", systemImage: "checkmark.seal") {
                            model.islem("Onaylandı") { try $0.onayla(kayitId: k.kayitId) }
                        }
                    }
                    if k.durum == .acik {
                        Button("Tamamlandı", systemImage: "checkmark.circle") {
                            durum(.tamam, k)
                        }
                        Button("İptal et", systemImage: "xmark.circle") {
                            durum(.iptal, k)
                        }
                    } else {
                        Button("Yeniden aç", systemImage: "arrow.uturn.backward.circle") {
                            durum(.acik, k)
                        }
                    }
                    Button("Düzenle", systemImage: "pencil") { duzenle = true }
                    Button("Sil", systemImage: "trash", role: .destructive) { silOnayi = true }
                        .confirmationDialog("“\(k.baslik)” silinsin mi?", isPresented: $silOnayi, titleVisibility: .visible) {
                            Button("Sil", role: .destructive) {
                                model.islem("Silindi") { try $0.sil(kayitId: k.kayitId) }
                                kapat()
                            }
                        }
                }
            }

            Section("Kaynak") {
                LabeledContent("Yol", value: Metin.kaynak(k.kaynak.yol))
                if let alinti = k.kaynak.alinti, !alinti.isEmpty {
                    Text("“\(alinti)”").font(.callout).foregroundStyle(.secondary)
                }
                LabeledContent("Oluşturma", value: Metin.anMetni(k.olusturmaMs))
                LabeledContent("Güncelleme", value: Metin.anMetni(k.guncellemeMs))
                LabeledContent("Revizyon", value: "\(k.revizyon)")
            }

            if model.kip == .bagli {
                Section("Geçmiş") {
                    if let gs = gecmis, !gs.satirlar.isEmpty {
                        ForEach(gs.satirlar, id: \.rev) { s in
                            VStack(alignment: .leading) {
                                Text("\(Metin.islem(s.islem)) · \(Metin.kaynak(s.yazar.yol))")
                                Text(Metin.anMetni(s.tsMs) + (s.alanlar.isEmpty ? "" : " · " + s.alanlar.joined(separator: ", ")))
                                    .font(.caption).foregroundStyle(.secondary)
                            }
                        }
                    } else if gecmis?.yukleniyor == true {
                        ProgressView()
                    } else {
                        Button("PC'den geçmişi iste") {
                            model.islem { try $0.gecmisIste(kayitId: k.kayitId, onceRev: nil) }
                        }
                    }
                }
            }
        }
    }

    private func durum(_ d: KayitDurumu, _ k: AjandaKaydi) {
        let o = k.tekrar != nil ? ornekTarihi : nil
        model.islem(Metin.durum(d)) { try $0.durumDegistir(kayitId: k.kayitId, durum: d, ornekTarihi: o) }
    }

    private func ifade(_ z: AjandaZamani) -> String? {
        switch z {
        case let .an(_, _, _, _, i), let .gun(_, _, _, i), let .donem(_, _, _, i): return i
        case .belirsiz: return nil
        }
    }
}
