import SwiftUI

struct AnaGorunum: View {
    @Environment(AjandaModeli.self) private var model
    @State private var sekme = 0
    @State private var yeniKayit = false

    var body: some View {
        @Bindable var model = model
        TabView(selection: $sekme) {
            NavigationStack {
                KayitListesi(baslik: "Ajanda", tur: .tarihli)
                    .toolbar { ekleDugmesi }
            }
            .tabItem { Label("Ajanda", systemImage: "calendar.day.timeline.left") }
            .tag(0)

            NavigationStack {
                KayitListesi(baslik: "Tarihsiz", tur: .tarihsiz)
                    .toolbar { ekleDugmesi }
            }
            .tabItem { Label("Tarihsiz", systemImage: "tray") }
            .tag(1)

            NavigationStack {
                TakvimGorunumu()
                    .toolbar { ekleDugmesi }
            }
            .tabItem { Label("Takvim", systemImage: "calendar") }
            .tag(2)

            NavigationStack {
                AyarlarGorunumu()
            }
            .tabItem { Label("Ayarlar", systemImage: "gearshape") }
            .badge(model.retler.count + (model.birlestirme == nil ? 0 : 1))
            .tag(3)
        }
        .sheet(isPresented: $yeniKayit) {
            KayitFormu(duzenlenen: nil)
        }
        .sheet(item: Binding(
            get: { model.acilacakKayit.map(KimlikSarmali.init) },
            set: { model.acilacakKayit = $0?.id }
        )) { k in
            NavigationStack { KayitAyrinti(kayitId: k.id) }
        }
        .alert("Hata", isPresented: Binding(get: { model.hata != nil }, set: { if !$0 { model.hata = nil } })) {
            Button("Tamam", role: .cancel) {}
        } message: {
            Text(model.hata ?? "")
        }
        .overlay(alignment: .bottom) {
            if let b = model.bilgi {
                Text(b)
                    .font(.callout)
                    .padding(.horizontal, 14).padding(.vertical, 10)
                    .background(.thinMaterial, in: Capsule())
                    .padding(.bottom, 70)
                    .transition(.move(edge: .bottom).combined(with: .opacity))
                    .task(id: b) {
                        try? await Task.sleep(nanoseconds: 2_200_000_000)
                        withAnimation { model.bilgi = nil }
                    }
            }
        }
        .animation(.default, value: model.bilgi)
    }

    @ToolbarContentBuilder
    private var ekleDugmesi: some ToolbarContent {
        ToolbarItem(placement: .primaryAction) {
            Button { yeniKayit = true } label: { Label("Yeni kayıt", systemImage: "plus") }
                .keyboardShortcut("n", modifiers: .command)
        }
        ToolbarItem(placement: .topBarLeading) {
            BaglantiRozeti()
        }
    }
}

struct KimlikSarmali: Identifiable {
    let id: String
}

/// Bağlantı/kip durumunu gösteren küçük rozet.
struct BaglantiRozeti: View {
    @Environment(AjandaModeli.self) private var model

    var body: some View {
        let (metin, renk) = durum
        HStack(spacing: 5) {
            Circle().fill(renk).frame(width: 8, height: 8)
            Text(metin).font(.caption).foregroundStyle(.secondary).lineLimit(1)
        }
        .fixedSize()
        .padding(.horizontal, 6)
        .accessibilityElement(children: .combine)
    }

    private var durum: (String, Color) {
        if case .yok = model.eslesme { return ("Yalnız bu cihaz", .gray) }
        if model.kip == .yerel, model.birlestirme != nil { return ("Birleştirme onayı bekliyor", .orange) }
        guard let b = model.baglanti else { return ("—", .gray) }
        if b.surumUyusmazligi != nil { return ("Sürüm uyuşmuyor", .red) }
        if b.asama == .canli {
            return (b.kuyrukta > 0 ? "Gönderiliyor (\(b.kuyrukta))" : "Eşitlendi", b.kuyrukta > 0 ? .orange : .green)
        }
        if b.asama == .kopuk {
            return (b.kuyrukta > 0 ? "Çevrimdışı · \(b.kuyrukta) bekliyor" : "Çevrimdışı", .gray)
        }
        return (Metin.asama(b.asama), .orange)
    }
}
