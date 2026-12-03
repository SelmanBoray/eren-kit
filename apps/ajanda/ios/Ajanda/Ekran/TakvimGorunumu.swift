import SwiftUI

/// Takvim sekmesi: ay ızgarası (`takvimAyi`) + seçili günün kayıtları (`takvimGunu`). Tekrarlı kaydın
/// örneğinde durum değişikliği yalnız o örneğe gider (`durumDegistir(…, ornekTarihi)`).
struct TakvimGorunumu: View {
    @Environment(AjandaModeli.self) private var model
    @Environment(\.horizontalSizeClass) private var genislik
    @State private var yil = Calendar.current.component(.year, from: Date())
    @State private var ay = Calendar.current.component(.month, from: Date())
    @State private var secili = Metin.tarihMetni(Date())
    @State private var ozet: [String: TakvimGunOzeti] = [:]
    @State private var ogeler: [TakvimOgesi] = []
    @State private var yeni = false

    var body: some View {
        Group {
            if genislik == .regular {
                HStack(alignment: .top, spacing: 0) {
                    ScrollView { izgara.padding() }
                        .frame(minWidth: 380, maxWidth: 520)
                    Divider()
                    gunListesi
                }
            } else {
                VStack(spacing: 0) {
                    izgara.padding(.horizontal).padding(.top, 8)
                    gunListesi
                }
            }
        }
        .navigationTitle("Takvim")
        .navigationBarTitleDisplayMode(.inline)
        .navigationDestination(for: TakvimHedefi.self) { KayitAyrinti(kayitId: $0.kayitId, ornekTarihi: $0.ornekTarihi) }
        .toolbar {
            ToolbarItemGroup(placement: .secondaryAction) {
                Button("Bugün") { bugune() }
            }
        }
        .task(id: "\(yil)-\(ay)-\(model.surum)-\(model.kapalilarDahil)") { await ayiYukle() }
        .task(id: "\(secili)-\(model.surum)-\(model.kapalilarDahil)") { await gunuYukle() }
        .sheet(isPresented: $yeni) {
            KayitFormu(duzenlenen: nil, ilkTarih: Metin.tarihten(secili))
        }
    }

    private var izgara: some View {
        VStack(spacing: 8) {
            HStack {
                Button { kaydir(-1) } label: { Image(systemName: "chevron.left") }
                Spacer()
                Text(Metin.ayBasligi(yil: yil, ay: ay)).font(.headline)
                Spacer()
                Button { kaydir(1) } label: { Image(systemName: "chevron.right") }
            }
            .buttonStyle(.borderless)
            let sutunlar = Array(repeating: GridItem(.flexible(), spacing: 4), count: 7)
            LazyVGrid(columns: sutunlar, spacing: 4) {
                ForEach(Metin.haftaGunleri, id: \.self) { g in
                    Text(Metin.haftaGunu(g)).font(.caption2).foregroundStyle(.secondary)
                }
                ForEach(Array(hucreler.enumerated()), id: \.offset) { _, t in
                    if t.isEmpty {
                        Color.clear.frame(height: 44)
                    } else {
                        hucre(t)
                    }
                }
            }
        }
        .gesture(DragGesture(minimumDistance: 30).onEnded { d in
            if d.translation.width < -40 { kaydir(1) } else if d.translation.width > 40 { kaydir(-1) }
        })
    }

    private func hucre(_ t: String) -> some View {
        let o = ozet[t]
        let bugun = t == Metin.tarihMetni(Date())
        let sec = t == secili
        return Button {
            secili = t
        } label: {
            VStack(spacing: 3) {
                Text(String(Int(t.suffix(2)) ?? 0))
                    .font(.callout.weight(bugun ? .bold : .regular))
                    .foregroundStyle(sec ? Color.white : (bugun ? Color.accentColor : Color.primary))
                HStack(spacing: 2) {
                    if let o {
                        if o.randevu > 0 { Circle().fill(.blue).frame(width: 5, height: 5) }
                        if o.gorev > 0 { Circle().fill(o.acik > 0 ? .orange : .green).frame(width: 5, height: 5) }
                        if o.notlar > 0 { Circle().fill(.gray).frame(width: 5, height: 5) }
                        if o.taslak > 0 { Circle().stroke(.orange).frame(width: 5, height: 5) }
                    }
                }
                .frame(height: 5)
            }
            .frame(maxWidth: .infinity, minHeight: 44)
            .background(sec ? Color.accentColor : Color.clear, in: RoundedRectangle(cornerRadius: 8))
        }
        .buttonStyle(.plain)
        .accessibilityLabel("\(Metin.tarihKisa(t)), \(o?.toplam ?? 0) kayıt")
    }

    private var gunListesi: some View {
        List {
            Section {
                if ogeler.isEmpty {
                    Text("Bu gün için kayıt yok").foregroundStyle(.secondary)
                }
                ForEach(ogeler) { o in
                    NavigationLink(value: TakvimHedefi(kayitId: o.gorunum.kayit.kayitId, ornekTarihi: o.ornekTarihi)) {
                        KayitSatiri(gorunum: o.gorunum, ornekDurumu: o.durum, ornekTarihi: o.ornekTarihi)
                    }
                    .swipeActions(edge: .leading) {
                        let acik = o.durum == .acik
                        Button {
                            model.islem(acik ? "Tamamlandı" : "Yeniden açıldı") {
                                try $0.durumDegistir(kayitId: o.gorunum.kayit.kayitId, durum: acik ? .tamam : .acik,
                                                     ornekTarihi: o.ornekTarihi)
                            }
                        } label: {
                            Label(acik ? "Tamamla" : "Aç", systemImage: acik ? "checkmark" : "arrow.uturn.backward")
                        }
                        .tint(.green)
                    }
                }
            } header: {
                HStack {
                    Text(Metin.gunBasligi(secili))
                    Spacer()
                    Button { yeni = true } label: { Image(systemName: "plus.circle") }
                        .accessibilityLabel("Bu güne ekle")
                }
            }
        }
        .listStyle(.insetGrouped)
    }

    /// Ayın hücreleri: Pazartesi başlangıçlı; boş dizgi = önceki aydan dolgu.
    private var hucreler: [String] {
        let takvim = Metin.takvim
        guard let ilk = takvim.date(from: DateComponents(year: yil, month: ay, day: 1)),
              let aralik = takvim.range(of: .day, in: .month, for: ilk) else { return [] }
        let haftaGunu = takvim.component(.weekday, from: ilk) // 1 = Pazar
        let bosluk = (haftaGunu + 5) % 7
        var s = Array(repeating: "", count: bosluk)
        for g in aralik { s.append(String(format: "%04d-%02d-%02d", yil, ay, g)) }
        return s
    }

    private func kaydir(_ n: Int) {
        var a = ay + n
        var y = yil
        if a < 1 { a = 12; y -= 1 }
        if a > 12 { a = 1; y += 1 }
        ay = a
        yil = y
    }

    private func bugune() {
        let b = Date()
        yil = Calendar.current.component(.year, from: b)
        ay = Calendar.current.component(.month, from: b)
        secili = Metin.tarihMetni(b)
    }

    private func ayiYukle() async {
        let (y, a, k) = (Int32(yil), Int32(ay), model.kapalilarDahil)
        guard let t = try? await CekirdekErisimi.paylasilan.arkada({ try $0.takvimAyi(yil: y, ay: a, kapalilarDahil: k) }),
              !Task.isCancelled else { return }
        ozet = Dictionary(t.gunler.map { ($0.tarih, $0) }, uniquingKeysWith: { a, _ in a })
    }

    private func gunuYukle() async {
        let (s, k) = (secili, model.kapalilarDahil)
        let o = (try? await CekirdekErisimi.paylasilan.arkada { try $0.takvimGunu(tarih: s, kapalilarDahil: k) }) ?? []
        guard !Task.isCancelled else { return }
        ogeler = o
    }
}

struct TakvimHedefi: Hashable {
    let kayitId: String
    let ornekTarihi: String?
}
