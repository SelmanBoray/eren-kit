import AVFoundation
import SwiftUI

/// PC ile eşleştirme (Android `kimlik/EslestirmeEkrani.kt`). PC'de `eslestir` komutunun çıktısı (QR ya da
/// metin) okunur; JSON satırı Rust'ta (`eslestirmeQrCoz`) doğrulanır, PC anahtarının parmak izi
/// gösterilir ve metinde `Parmak izi:` satırı varsa karşılaştırılır.
struct EslestirmeGorunumu: View {
    @Environment(AjandaModeli.self) private var model
    @Environment(\.dismiss) private var kapat
    @State private var metin = ""
    @State private var tarayici = false
    @State private var cozum: (qr: AjandaEslestirmeQr, parmakIzi: String)?
    @State private var hata: String?

    var body: some View {
        Form {
            Section {
                // verbatim: Markdown değil (yoksa "--" tipografik tireye döner, komut yanlış görünür).
                Text(verbatim: "PC'de \"eren eslestir --ajanda\" komutunu çalıştırın. Çıkan QR kodu okutun ya da metni buraya yapıştırın. Bağlantı Tailscale adresi üzerinden kurulur; telefonda Tailscale açık olmalı.")
                    .font(.callout)
            }
            Section("Eşleştirme verisi") {
                if AVCaptureDevice.default(for: .video) != nil {
                    Button("QR kodu okut", systemImage: "qrcode.viewfinder") { tarayici = true }
                }
                Button("Panodan yapıştır", systemImage: "doc.on.clipboard") {
                    metin = UIPasteboard.general.string ?? ""
                    coz()
                }
                TextField("{\"v\":…} satırı", text: $metin, axis: .vertical)
                    .font(.system(.footnote, design: .monospaced))
                    .lineLimit(3...8)
                    .autocorrectionDisabled()
                    .textInputAutocapitalization(.never)
                    .onChange(of: metin) { coz() }
            }
            if let hata {
                Section { Text(hata).foregroundStyle(.red) }
            }
            if let c = cozum {
                Section("PC") {
                    LabeledContent("Adres", value: "\(c.qr.host):\(c.qr.port)")
                    VStack(alignment: .leading, spacing: 4) {
                        Text("Parmak izi").font(.caption).foregroundStyle(.secondary)
                        Text(c.parmakIzi).font(.system(.footnote, design: .monospaced)).textSelection(.enabled)
                    }
                    Text("PC'deki parmak iziyle aynı olduğunu denetleyin.").font(.caption).foregroundStyle(.secondary)
                }
                Section {
                    Button("Eşleştir", systemImage: "link") {
                        let qr = c.qr
                        model.islem("Eşleştirme başladı") { try $0.eslestirmeBaslat(qr: qr) }
                        BaglantiYoneticisi.paylasilan.basla()
                        kapat()
                    }
                    .bold()
                }
            }
        }
        .navigationTitle("PC ile eşleştir")
        .sheet(isPresented: $tarayici) {
            QRTarayici { okunan in
                tarayici = false
                metin = okunan
                coz()
            }
            .ignoresSafeArea()
        }
    }

    private func coz() {
        cozum = nil
        hata = nil
        let m = metin
        guard !m.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return }
        guard m.count <= 8192 else { hata = "Metin çok uzun."; return }
        let satirlar = m.components(separatedBy: .newlines).map {
            $0.trimmingCharacters(in: CharacterSet.whitespaces.union(CharacterSet(charactersIn: "\u{FEFF}")))
        }
        guard let json = satirlar.first(where: { $0.hasPrefix("{") }) else {
            hata = "JSON satırı bulunamadı ({ ile başlayan satır)."
            return
        }
        do {
            let qr = try eslestirmeQrCoz(metin: json)
            guard let der = P256Yardim.base64Coz(qr.serverPublicKey) else {
                hata = "PC anahtarı P-256 değil."
                return
            }
            let iz = P256Yardim.parmakIzi(der)
            if let satir = satirlar.first(where: { $0.lowercased().hasPrefix("parmak izi:") }) {
                let yazilan = String(satir.dropFirst("parmak izi:".count)).filter { !$0.isWhitespace }.uppercased()
                if yazilan != iz.replacingOccurrences(of: " ", with: "") {
                    hata = "Parmak izi uyuşmuyor: veri değişmiş olabilir."
                    return
                }
            }
            cozum = (qr, iz)
        } catch let CekirdekHatasi.GecersizGirdi(alan, neden) {
            hata = alan == "kanal" ? "Bu veri sohbet uygulaması için; ajanda için `eren eslestir --ajanda` çıktısını kullanın."
                : alan.isEmpty ? "JSON çözülemedi." : "\(alan): \(neden)"
        } catch {
            hata = hataMetni(error)
        }
    }
}

/// AVFoundation QR tarayıcı.
struct QRTarayici: UIViewControllerRepresentable {
    let okundu: (String) -> Void

    func makeUIViewController(context: Context) -> TarayiciDenetleyici {
        let d = TarayiciDenetleyici()
        d.okundu = okundu
        return d
    }

    func updateUIViewController(_ uiViewController: TarayiciDenetleyici, context: Context) {}

    final class TarayiciDenetleyici: UIViewController, AVCaptureMetadataOutputObjectsDelegate {
        var okundu: ((String) -> Void)?
        private let oturum = AVCaptureSession()
        private var bitti = false
        private var katman: AVCaptureVideoPreviewLayer?

        override func viewDidLoad() {
            super.viewDidLoad()
            view.backgroundColor = .black
            guard let cihaz = AVCaptureDevice.default(for: .video),
                  let girdi = try? AVCaptureDeviceInput(device: cihaz), oturum.canAddInput(girdi) else { return }
            oturum.addInput(girdi)
            let cikti = AVCaptureMetadataOutput()
            guard oturum.canAddOutput(cikti) else { return }
            oturum.addOutput(cikti)
            cikti.setMetadataObjectsDelegate(self, queue: .main)
            cikti.metadataObjectTypes = [.qr]
            let k = AVCaptureVideoPreviewLayer(session: oturum)
            k.videoGravity = .resizeAspectFill
            view.layer.addSublayer(k)
            katman = k
            DispatchQueue.global(qos: .userInitiated).async { [oturum] in oturum.startRunning() }
        }

        override func viewDidLayoutSubviews() {
            super.viewDidLayoutSubviews()
            katman?.frame = view.bounds
        }

        override func viewWillDisappear(_ animated: Bool) {
            super.viewWillDisappear(animated)
            let o = oturum
            DispatchQueue.global(qos: .userInitiated).async { o.stopRunning() }
        }

        func metadataOutput(_ output: AVCaptureMetadataOutput, didOutput metadataObjects: [AVMetadataObject],
                            from connection: AVCaptureConnection) {
            guard !bitti, let o = metadataObjects.first as? AVMetadataMachineReadableCodeObject,
                  let s = o.stringValue else { return }
            bitti = true
            okundu?(s)
        }
    }
}
