// Uygulama simgesini üretir: swift betikler/simge-uret.swift <çıktı.png>
import AppKit

let boyut: CGFloat = 1024
let cikti = CommandLine.arguments.count > 1 ? CommandLine.arguments[1] : "AppIcon.png"
let temsil = NSBitmapImageRep(bitmapDataPlanes: nil, pixelsWide: Int(boyut), pixelsHigh: Int(boyut),
                              bitsPerSample: 8, samplesPerPixel: 4, hasAlpha: true, isPlanar: false,
                              colorSpaceName: .deviceRGB, bytesPerRow: 0, bitsPerPixel: 0)!
NSGraphicsContext.saveGraphicsState()
NSGraphicsContext.current = NSGraphicsContext(bitmapImageRep: temsil)
let alan = NSRect(x: 0, y: 0, width: boyut, height: boyut)
// Kâğıt zemin, mürekkep çizgileri (Defter yönü: kâğıt + mürekkep, renk yalnız kalem işaretinde)
NSColor(calibratedRed: 0.965, green: 0.937, blue: 0.878, alpha: 1).setFill()
alan.fill()
NSColor(calibratedRed: 0.80, green: 0.75, blue: 0.66, alpha: 1).setStroke()
for i in 0..<9 {
    let y = 170 + CGFloat(i) * 80
    let p = NSBezierPath()
    p.move(to: NSPoint(x: 120, y: y)); p.line(to: NSPoint(x: 904, y: y))
    p.lineWidth = 4; p.stroke()
}
// Kırmızı kenar çizgisi
NSColor(calibratedRed: 0.78, green: 0.24, blue: 0.20, alpha: 1).setStroke()
let kenar = NSBezierPath(); kenar.move(to: NSPoint(x: 250, y: 90)); kenar.line(to: NSPoint(x: 250, y: 934))
kenar.lineWidth = 6; kenar.stroke()
// Takvim simgesi (mürekkep)
let ayar = NSImage.SymbolConfiguration(pointSize: 470, weight: .regular)
    .applying(.init(paletteColors: [NSColor(calibratedRed: 0.13, green: 0.17, blue: 0.24, alpha: 1)]))
if let s = NSImage(systemSymbolName: "calendar", accessibilityDescription: nil)?.withSymbolConfiguration(ayar) {
    let r = NSRect(x: (boyut - s.size.width) / 2 + 40, y: (boyut - s.size.height) / 2, width: s.size.width, height: s.size.height)
    s.draw(in: r)
}
// Kalem işareti (tik)
NSColor(calibratedRed: 0.78, green: 0.24, blue: 0.20, alpha: 1).setStroke()
let tik = NSBezierPath()
tik.move(to: NSPoint(x: 600, y: 330)); tik.line(to: NSPoint(x: 680, y: 250)); tik.line(to: NSPoint(x: 840, y: 470))
tik.lineWidth = 46; tik.lineCapStyle = .round; tik.lineJoinStyle = .round; tik.stroke()
NSGraphicsContext.restoreGraphicsState()
try! temsil.representation(using: .png, properties: [:])!.write(to: URL(fileURLWithPath: cikti))
print(cikti)
