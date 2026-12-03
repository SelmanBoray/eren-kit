import SwiftUI

/// Ekleme ve düzenleme formu. Gövde çekirdekte `govdeyiHazirla` ile doğrulanır ve normalleşir; kural
/// ihlali alan adıyla gösterilir.
struct KayitFormu: View {
    @Environment(AjandaModeli.self) private var model
    @Environment(\.dismiss) private var kapat
    let duzenlenen: KayitGorunumu?
    /// Ret listesinden "düzelt": kaydetmek `retDuzelt` olur.
    var retIslemi: String?
    var ilkGovde: KayitGovdesi?
    var ilkTarih: Date?

    enum ZamanTuru: String, CaseIterable, Identifiable {
        case yok = "Tarihsiz", an = "Saatli", gun = "Gün", donem = "Dönem"
        var id: String { rawValue }
    }

    @State private var tur: KayitTuru = .gorev
    @State private var baslik = ""
    @State private var aciklama = ""
    @State private var zamanTuru: ZamanTuru = .yok
    /// Yeni kaydın varsayılanı: bir sonraki tam saat (şimdiki an seçilirse hatırlatma hemen geçmiş olurdu).
    @State private var tarih = KayitFormu.sonrakiTamSaat()
    @State private var bitis = Date().addingTimeInterval(86_400)
    @State private var sureDk: Int32 = 0
    @State private var gunBolumu: GunBolumu?
    @State private var dilim = TimeZone.current.identifier
    @State private var belirsizIfade: String?
    @State private var hatirlatmaDk: Set<Int32> = []
    @State private var mutlaklar: [Hatirlatma] = []
    @State private var tekrarVar = false
    @State private var siklik: TekrarSikligi = .haftalik
    @State private var aralik: Int32 = 1
    @State private var gunler: Set<HaftaGunu> = []
    @State private var bitisVar = false
    @State private var tekrarBitis = Date().addingTimeInterval(30 * 86_400)
    @State private var adet: Int32?
    @State private var onizleme: String?
    @State private var hata: String?
    @State private var kaydediliyor = false
    @State private var hazir = false
    @State private var varsayilanlar: [Int32] = [15]
    /// Form açılırken alınan düzenleme temeli (revizyon + gövde). Sonradan gelen eşitleme `duzenlenen`'i
    /// değiştirse de temel değişmez: çekirdek PC'nin arada yaptığı değişikliği korur.
    @State private var temel: (rev: Int64, govde: KayitGovdesi)?

    private let hatirlatmaSecenekleri: [Int32] = [0, 5, 10, 15, 30, 60, 120, 1440, 2880]
    private let sureSecenekleri: [Int32] = [0, 15, 30, 45, 60, 90, 120, 180, 240]

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    Picker("Tür", selection: $tur) {
                        ForEach([KayitTuru.gorev, .randevu, .not], id: \.self) { Text(Metin.tur($0)).tag($0) }
                    }
                    .pickerStyle(.segmented)
                    TextField("Başlık", text: $baslik)
                        .font(.headline)
                    TextField("Açıklama", text: $aciklama, axis: .vertical)
                        .lineLimit(2...8)
                }

                Section("Zaman") {
                    Picker("Zaman", selection: $zamanTuru) {
                        ForEach(ZamanTuru.allCases) { Text($0.rawValue).tag($0) }
                    }
                    .pickerStyle(.segmented)
                    switch zamanTuru {
                    case .yok:
                        if let i = belirsizIfade {
                            LabeledContent("Belirsiz", value: i)
                        }
                    case .an:
                        DatePicker("Tarih ve saat", selection: $tarih)
                        Picker("Süre", selection: $sureDk) {
                            ForEach(sureSecenekleri, id: \.self) { Text($0 == 0 ? "Yok" : Metin.sure($0)).tag($0) }
                        }
                    case .gun:
                        DatePicker("Gün", selection: $tarih, displayedComponents: .date)
                        Picker("Gün bölümü", selection: $gunBolumu) {
                            Text("Belirtilmedi").tag(GunBolumu?.none)
                            ForEach([GunBolumu.sabah, .ogle, .ogledenSonra, .aksam, .gece], id: \.self) {
                                Text(Metin.gunBolumu($0).capitalized(with: Metin.yerel)).tag(GunBolumu?.some($0))
                            }
                        }
                    case .donem:
                        DatePicker("Başlangıç", selection: $tarih, displayedComponents: .date)
                        DatePicker("Bitiş", selection: $bitis, in: tarih..., displayedComponents: .date)
                    }
                    if zamanTuru != .yok, dilim != TimeZone.current.identifier {
                        LabeledContent("Saat dilimi", value: dilim)
                    }
                }

                if zamanTuru != .yok {
                    Section {
                        ForEach(hatirlatmaSecenekleri, id: \.self) { dk in
                            Toggle(Metin.hatirlatma(.once(dk: dk)), isOn: Binding(
                                get: { hatirlatmaDk.contains(dk) },
                                set: { if $0 { hatirlatmaDk.insert(dk) } else { hatirlatmaDk.remove(dk) } }
                            ))
                        }
                        ForEach(Array(mutlaklar.enumerated()), id: \.offset) { i, h in
                            HStack {
                                Text(Metin.hatirlatma(h))
                                Spacer()
                                Button(role: .destructive) { mutlaklar.remove(at: i) } label: { Image(systemName: "minus.circle") }
                                    .buttonStyle(.borderless)
                            }
                        }
                    } header: {
                        Text("Hatırlatmalar")
                    } footer: {
                        if let o = onizleme { Text(o) }
                    }

                    Section("Tekrar") {
                        Toggle("Tekrarlansın", isOn: $tekrarVar)
                        if tekrarVar {
                            Picker("Sıklık", selection: $siklik) {
                                ForEach([TekrarSikligi.gunluk, .haftalik, .aylik, .yillik], id: \.self) {
                                    Text("Her " + Metin.siklik($0)).tag($0)
                                }
                            }
                            Stepper("Aralık: \(aralik) \(Metin.siklik(siklik))", value: $aralik, in: 1...99)
                            if siklik == .haftalik {
                                HStack {
                                    ForEach(Metin.haftaGunleri, id: \.self) { g in
                                        let secili = gunler.contains(g)
                                        Button(Metin.haftaGunu(g)) {
                                            if secili { gunler.remove(g) } else { gunler.insert(g) }
                                        }
                                        .buttonStyle(.bordered)
                                        .tint(secili ? .accentColor : .secondary)
                                        .font(.caption)
                                    }
                                }
                            }
                            Toggle("Bitiş tarihi", isOn: $bitisVar)
                            if bitisVar {
                                DatePicker("Bitiş", selection: $tekrarBitis, displayedComponents: .date)
                            }
                        }
                    }
                }

                if let hata {
                    Section { Text(hata).foregroundStyle(.red) }
                }
            }
            .navigationTitle(duzenlenen == nil && retIslemi == nil ? "Yeni kayıt" : "Düzenle")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Vazgeç") { kapat() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Kaydet") { kaydet() }
                        .disabled(baslik.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || kaydediliyor)
                }
            }
            .onAppear(perform: doldur)
            .task(id: onizlemeAnahtari) { await onizle() }
            .onChange(of: zamanTuru) { eski, yeni in
                // Tarihsizden zamana geçince varsayılan hatırlatmalar (yeni kayıtta).
                if hazir, eski == .yok, yeni != .yok, hatirlatmaDk.isEmpty, mutlaklar.isEmpty {
                    hatirlatmaDk = Set(varsayilanlar)
                }
            }
        }
    }

    static func sonrakiTamSaat() -> Date {
        let t = Calendar.current
        let simdi = Date()
        let saat = t.dateInterval(of: .hour, for: simdi)?.start ?? simdi
        return saat.addingTimeInterval(3600)
    }

    private var onizlemeAnahtari: String {
        "\(zamanTuru)|\(tarih.timeIntervalSince1970)|\(bitis.timeIntervalSince1970)|\(hatirlatmaDk.sorted())|\(mutlaklar.count)|\(gunBolumu.map { "\($0)" } ?? "")|\(tekrarVar)|\(siklik)|\(aralik)|\(gunler.count)"
    }

    // MARK: - Gövde <-> form

    private func doldur() {
        guard !hazir else { return }
        let g: KayitGovdesi? = ilkGovde ?? duzenlenen.map { govde(of: $0.kayit) }
        if let d = duzenlenen, let g { temel = (d.kayit.revizyon, g) } else if let g { temel = (0, g) }
        varsayilanlar = varsayilanHatirlatmalar().compactMap { if case let .once(dk) = $0 { return dk } else { return nil } }
        if let g {
            tur = g.tur
            baslik = g.baslik
            aciklama = g.aciklama ?? ""
            switch g.zaman {
            case nil:
                zamanTuru = .yok
            case let .an(t, s, sure, d, _)?:
                zamanTuru = .an
                tarih = Metin.saattenTarih(s, gun: Metin.tarihten(t) ?? Date())
                sureDk = sure ?? 0
                dilim = d
            case let .gun(t, b, d, _)?:
                zamanTuru = .gun
                tarih = Metin.tarihten(t) ?? Date()
                gunBolumu = b
                dilim = d
            case let .donem(b, e, d, _)?:
                zamanTuru = .donem
                tarih = Metin.tarihten(b) ?? Date()
                bitis = Metin.tarihten(e) ?? tarih
                dilim = d
            case let .belirsiz(i)?:
                zamanTuru = .yok
                belirsizIfade = i
            }
            for h in g.hatirlatmalar {
                switch h {
                case let .once(dk): hatirlatmaDk.insert(dk)
                case .mutlak: mutlaklar.append(h)
                }
            }
            if let t = g.tekrar {
                tekrarVar = true
                siklik = t.siklik
                aralik = max(1, t.aralik)
                gunler = Set(t.gunler ?? [])
                adet = t.adet
                if let b = t.bitisTarihi, let d = Metin.tarihten(b) {
                    bitisVar = true
                    tekrarBitis = d
                }
            }
        } else {
            if let ilkTarih {
                zamanTuru = .an
                tarih = Metin.saattenTarih("09:00", gun: ilkTarih)
                hatirlatmaDk = Set(varsayilanlar)
            }
        }
        DispatchQueue.main.async { hazir = true }
    }

    private func govde(of k: AjandaKaydi) -> KayitGovdesi {
        KayitGovdesi(tur: k.tur, baslik: k.baslik, aciklama: k.aciklama, zaman: k.zaman,
                     hatirlatmalar: k.hatirlatmalar, tekrar: k.tekrar)
    }

    private var asilGovde: KayitGovdesi? { temel?.govde }

    private func zamanUret() -> AjandaZamani? {
        let t = Metin.tarihMetni(tarih)
        let yeni: AjandaZamani?
        switch zamanTuru {
        case .yok:
            yeni = belirsizIfade.map { .belirsiz(ifade: $0) }
        case .an:
            yeni = .an(tarih: t, saat: Metin.saatMetni(tarih), sureDk: sureDk == 0 ? nil : sureDk, saatDilimi: dilim, ifade: nil)
        case .gun:
            yeni = .gun(tarih: t, gunBolumu: gunBolumu, saatDilimi: dilim, ifade: nil)
        case .donem:
            yeni = .donem(baslangic: t, bitis: Metin.tarihMetni(max(bitis, tarih)), saatDilimi: dilim, ifade: nil)
        }
        // Zaman değişmediyse asıl ifade korunur.
        if let asil = asilGovde?.zaman, let yeni, ifadesiz(asil) == ifadesiz(yeni) { return asil }
        return yeni
    }

    private func ifadesiz(_ z: AjandaZamani) -> AjandaZamani {
        switch z {
        case let .an(t, s, d, dl, _): return .an(tarih: t, saat: s, sureDk: d, saatDilimi: dl, ifade: nil)
        case let .gun(t, b, dl, _): return .gun(tarih: t, gunBolumu: b, saatDilimi: dl, ifade: nil)
        case let .donem(b, e, dl, _): return .donem(baslangic: b, bitis: e, saatDilimi: dl, ifade: nil)
        case .belirsiz: return z
        }
    }

    private func govdeUret() -> KayitGovdesi {
        let zaman = zamanUret()
        let asil = asilGovde
        var hat: [Hatirlatma]
        if zamanTuru == .yok {
            // Saat yok: hatırlatma seçimi gösterilmedi; asıl kayıt da zamansızsa olduğu gibi kalır.
            hat = asil?.zaman == nil || zaman == asil?.zaman ? (asil?.hatirlatmalar ?? []) : []
        } else {
            hat = hatirlatmaDk.sorted().map { .once(dk: $0) } + mutlaklar
        }
        // Kullanıcı değiştirmediyse asıl sıra korunur (çekirdek sıraya duyarlı karşılaştırır).
        if let a = asil?.hatirlatmalar, Set(a) == Set(hat), a.count == hat.count { hat = a }
        var tekrar: Tekrar?
        if tekrarVar, zamanTuru != .yok {
            tekrar = Tekrar(
                siklik: siklik,
                aralik: aralik,
                gunler: siklik == .haftalik && !gunler.isEmpty ? Metin.haftaGunleri.filter(gunler.contains) : nil,
                bitisTarihi: bitisVar ? Metin.tarihMetni(tekrarBitis) : nil,
                adet: bitisVar ? nil : adet
            )
            if let a = asil?.tekrar, var t = tekrar {
                // Gün sırası farkı değişiklik sayılmasın.
                if Set(t.gunler ?? []) == Set(a.gunler ?? []) { t.gunler = a.gunler }
                tekrar = t
            }
        }
        let a = aciklama.trimmingCharacters(in: .whitespacesAndNewlines)
        return KayitGovdesi(tur: tur, baslik: baslik, aciklama: a.isEmpty ? nil : a, zaman: zaman,
                            hatirlatmalar: hat, tekrar: tekrar)
    }

    private func onizle() async {
        guard zamanTuru != .yok else { onizleme = nil; return }
        let g = govdeUret()
        let o = try? await CekirdekErisimi.paylasilan.arkada { c in
            try c.hatirlatmaOnizlemesi(govde: try govdeyiHazirla(govde: g))
        }
        guard let o else { onizleme = nil; return }
        var parcalar: [String] = []
        if let ilk = o.ilkTetikMs { parcalar.append("İlk hatırlatma: \(Metin.anMetni(ilk))") }
        if let g = o.gunHatirlatmasi { parcalar.append("Gün hatırlatması: \(Metin.tarihKisa(g.tarih)) \(g.saat)") }
        if o.gecmis > 0 { parcalar.append("\(o.gecmis) hatırlatmanın zamanı geçmiş") }
        onizleme = parcalar.isEmpty ? nil : parcalar.joined(separator: " · ")
    }

    private func kaydet() {
        kaydediliyor = true
        hata = nil
        let g = govdeUret()
        let duzenlenen = duzenlenen
        let temel = temel
        let ret = retIslemi
        Task {
            do {
                try await CekirdekErisimi.paylasilan.arkada { c in
                    let hazir = try govdeyiHazirla(govde: g)
                    if let ret {
                        _ = try c.retDuzelt(islemId: ret, govde: hazir)
                    } else if let d = duzenlenen, let temel {
                        try c.duzenle(kayitId: d.kayit.kayitId,
                                      temel: DuzenlemeTemeli(revizyon: temel.rev, govde: temel.govde),
                                      govde: hazir)
                    } else {
                        _ = try c.ekle(govde: hazir, girdiYolu: .elle)
                    }
                }
                model.bilgi = duzenlenen == nil && ret == nil ? "Eklendi" : "Kaydedildi"
                model.yenile()
                BaglantiYoneticisi.paylasilan.simdiDene()
                kapat()
            } catch {
                hata = hataMetni(error)
                kaydediliyor = false
            }
        }
    }
}
