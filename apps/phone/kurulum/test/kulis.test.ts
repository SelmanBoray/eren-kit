import assert from "node:assert/strict";
import { describe, it } from "node:test";
import type { KulisDurumu } from "../../server/src/kulis-gunluk.ts";
import { kulisAyariCoz } from "../../server/src/kulis.ts";
import type { KulisDiski } from "../../server/src/kulis-tipler.ts";
import { durumSatirlari, kulisKomutu } from "../kulis.ts";

const T = Date.parse("2031-03-04T10:00:00.000Z");

function sahteDisk(ilk: Readonly<Record<string, string>> = {}): KulisDiski & { dosyalar: Map<string, string> } {
  const dosyalar = new Map(Object.entries(ilk));
  return {
    dosyalar,
    oku: async (ad) => dosyalar.get(ad) ?? null,
    atomikYaz: async (ad, icerik) => {
      dosyalar.set(ad, icerik);
    },
    ekle: async (ad, icerik) => {
      dosyalar.set(ad, (dosyalar.get(ad) ?? "") + icerik);
    },
    listele: async (dizin) => [...dosyalar.keys()].filter((ad) => ad.startsWith(`${dizin}/`)).map((ad) => ad.slice(dizin.length + 1)),
    sil: async (ad) => {
      dosyalar.delete(ad);
    },
  };
}

async function calistir(args: readonly string[], disk = sahteDisk()): Promise<{ kod: number; cikti: string[]; hata: string[]; disk: ReturnType<typeof sahteDisk> }> {
  const cikti: string[] = [];
  const hata: string[] = [];
  const kod = await kulisKomutu(args, { disk, kok: "C:\\ornek\\eren-kit\\kulis", simdiMs: () => T, yaz: (s) => cikti.push(s), hata: (s) => hata.push(s) });
  return { kod, cikti, hata, disk };
}

const DURUM: KulisDurumu = {
  v: 1,
  gunluk_id: "0123456789abcdef",
  sira: 240,
  son_kayit_ms: T - 4 * 60_000,
  teslim: [{ sira: 200, an_ms: T - 2 * 3_600_000 }],
  dosyalar: { "2031-03-03": { ilk: 150, son: 220 }, "2031-03-04": { ilk: 221, son: 240 } },
  pc: {
    calisiyor: true,
    son_ornek_ms: T - 12_000,
    acik: [{ tip: "pc_dilim", bas_ms: T - 60_000, bit_ms: T - 12_000, uyg: "GizliUygulama.exe", ad: "Gizli Uygulama", tur: "video", site: "GizliSite", baslik: "Gizli Başlık" }],
  },
};

describe("eren kulis durum", () => {
  it("hiç kurulmamışken: kapalı ve günlük yok", async () => {
    const s = await calistir(["durum"]);
    assert.equal(s.kod, 0);
    assert.deepEqual(s.cikti, [
      "Kulis PC gözlemi (C:\\ornek\\eren-kit\\kulis)",
      "  PC kullanımı : kapalı (hiçbir şey toplanmıyor)",
      "  Günlük       : yok (henüz hiç kayıt yazılmadı)",
    ]);
    assert.equal(s.disk.dosyalar.size, 0);
  });

  it("çalışırken: anahtar, yoklayıcı, son kayıt, bekleyen, teslim", async () => {
    const disk = sahteDisk({
      "ayar.json": '{"pc":{"acik":true,"basliklar":false}}',
      "durum.json": JSON.stringify(DURUM),
      "gunluk/2031-03-03.jsonl": "",
      "gunluk/2031-03-04.jsonl": "",
    });
    const s = await calistir(["durum"], disk);
    assert.deepEqual(s.cikti, [
      "Kulis PC gözlemi (C:\\ornek\\eren-kit\\kulis)",
      "  PC kullanımı : açık (medya başlıkları saklanmıyor)",
      "  Yoklayıcı    : çalışıyor (son nabız 12 sn önce)",
      "  Son kayıt    : 4 dk önce (sıra 240)",
      "  Bekleyen     : 40 kayıt (telefon henüz teslim almadı)",
      "  Teslim       : sıra 200, 2 sa 0 dk önce",
      "  Günlük       : kimlik 01234567, 2 gün dosyası",
      "  Toplanan     : uygulama adı (exe adıyla), başlangıç ve bitiş anı, tanınan site adı; PC'nin açık (izlenen), kilitli, uykuda ve kapalı olduğu aralıklar",
      "  Tarayıcı     : gizli pencere yalnız Edge ve Firefox'ta tanınır; Chrome, Brave, Opera ve Vivaldi'de site adı yazılır",
      "  Siteler      : kapalı (tarayıcı geçmişi okunmuyor; açmak için: eren kulis pc siteler ac)",
      "  Saklama      : teslim alınmayan kayıt PC'de 60 güne kadar durur; teslim alınan 7 gün sonra silinir",
      '  Elle silme   : eren kulis pc kapat; Yoklayıcı satırı "çalışmıyor" olana dek bekle (erken silinirse servis son açık kaydı yeniden yazar); sonra gunluk klasörünü ve durum.json dosyasını sil',
    ]);
  });

  it("başlıklar açıkken neyin saklandığını dar anlatmaz: arama sorgusu, hesap sayfası ve dosya adı da yazılır", () => {
    const satirlar = durumSatirlari({ kok: "K", ayar: { pc: { acik: true, basliklar: true } }, durum: DURUM, gunDosyasi: 2, simdiMs: T }).join("\n");
    for (const soz of ["arama sorgusu", "hesap sayfası", "dosya adı", "Edge ve Firefox", "Chrome", "60 güne kadar", "durum.json"]) {
      assert.ok(satirlar.includes(soz), soz);
    }
    assert.equal(satirlar.includes("video ve müzik adları"), false);
  });

  it("durum dosyası okunamıyorsa 'hiç kayıt yok' denmez; duran gün dosyaları ve saklama süresi söylenir", async () => {
    const disk = sahteDisk({ "durum.json": "\0\0\0", "gunluk/2031-03-03.jsonl": "x\n", "gunluk/2031-03-03.jsonl.1.2.tmp": "x" });
    const s = await calistir(["durum"], disk);
    assert.equal(s.kod, 0);
    const cikti = s.cikti.join("\n");
    assert.equal(cikti.includes("henüz hiç kayıt yazılmadı"), false);
    assert.ok(cikti.includes("durum dosyası okunamadı"));
    assert.ok(cikti.includes("1 gün dosyası"));
    assert.ok(cikti.includes("60 güne kadar"));
    assert.ok(cikti.includes("Elle silme"));
  });

  it("içerik göstermez: uygulama, site ve başlık çıktıya girmez", () => {
    const satirlar = durumSatirlari({ kok: "K", ayar: { pc: { acik: true, basliklar: true } }, durum: DURUM, gunDosyasi: 2, simdiMs: T }).join("\n");
    for (const gizli of ["Gizli", ".exe", "pc_dilim", "GizliSite"]) assert.equal(satirlar.includes(gizli), false, gizli);
  });

  it("nabız bayatsa durmuş görünür; servis kapattıysa çalışmıyor", () => {
    const satir = (pc: KulisDurumu["pc"]): string =>
      durumSatirlari({ kok: "K", ayar: { pc: { acik: true, basliklar: true } }, durum: { ...DURUM, pc }, gunDosyasi: 0, simdiMs: T })[2] as string;
    assert.equal(satir({ calisiyor: true, son_ornek_ms: T - 3 * 3_600_000, acik: [] }), "  Yoklayıcı    : durmuş görünüyor (son nabız 3 sa 0 dk önce)");
    assert.equal(satir({ calisiyor: false, son_ornek_ms: T - 5000, acik: [] }), "  Yoklayıcı    : çalışmıyor");
    assert.equal(satir({ calisiyor: true, son_ornek_ms: null, acik: [] }), "  Yoklayıcı    : başlatıldı, henüz nabız yok");
  });
});

describe("eren kulis pc", () => {
  it("ac: anahtarı açar; --basliksiz adları saklamaz", async () => {
    const s = await calistir(["pc", "ac"]);
    assert.equal(s.kod, 0);
    assert.deepEqual(kulisAyariCoz(s.disk.dosyalar.get("ayar.json") ?? null), { pc: { acik: true, basliklar: true } });
    const b = await calistir(["pc", "ac", "--basliksiz"]);
    assert.deepEqual(kulisAyariCoz(b.disk.dosyalar.get("ayar.json") ?? null), { pc: { acik: true, basliklar: false } });
    assert.ok(b.cikti[0]?.includes("saklanmaz"));
  });

  it("kapat: anahtarı kapatır, başlık tercihini korur", async () => {
    const disk = sahteDisk({ "ayar.json": '{"pc":{"acik":true,"basliklar":false}}' });
    const s = await calistir(["pc", "kapat"], disk);
    assert.equal(s.kod, 0);
    assert.deepEqual(kulisAyariCoz(disk.dosyalar.get("ayar.json") ?? null), { pc: { acik: false, basliklar: false } });
  });

  // Gösterilen metin, toplananı olduğundan dar anlatmaz (gözden geçirme bulgusu 3).
  it("ac iletisi: medya başlığının kapsamını, gizli pencere sınırını, 60 günü ve elle silmeyi söyler", async () => {
    const cikti = (await calistir(["pc", "ac"])).cikti.join("\n");
    // 1. Başlığın tamamı saklanır: yalnız video ve müzik adı değil.
    for (const soz of ["pencere başlığının tamamı", "arama sorgusu", "hesap sayfası", "dosyanın adı", "--basliksiz"]) assert.ok(cikti.includes(soz), soz);
    assert.equal(cikti.includes("video ve müzik adları"), false);
    // 2. Gizli pencere yalnız iki tarayıcıda tanınır.
    for (const soz of ["Gizli pencere yalnız Edge ve Firefox", "Chrome", "Brave", "Opera", "Vivaldi"]) assert.ok(cikti.includes(soz), soz);
    // 3. PC kopyası 60 güne kadar durur; silme komutu yoktur, elle silme yolu yazılıdır.
    for (const soz of ["60 gün", "7 gün", "silme komutu henüz yok", "C:\\ornek\\eren-kit\\kulis\\gunluk", "C:\\ornek\\eren-kit\\kulis\\durum.json"]) {
      assert.ok(cikti.includes(soz), soz);
    }
  });

  it("ac --basliksiz iletisi: başlık saklanmaz der, ama gizli pencerede site adının yazıldığını ve 60 günü yine söyler", async () => {
    const cikti = (await calistir(["pc", "ac", "--basliksiz"])).cikti.join("\n");
    assert.equal(cikti.includes("arama sorgusu"), false);
    for (const soz of ["saklanmaz", "Gizli pencere yalnız Edge ve Firefox", "Chrome", "site adı", "60 gün", "durum.json"]) assert.ok(cikti.includes(soz), soz);
  });

  it("kapat iletisi: kayıtların kendiliğinden hemen silinmediğini, 60 günü ve elle silme yolunu söyler", async () => {
    const cikti = (await calistir(["pc", "kapat"])).cikti.join("\n");
    assert.equal(cikti.includes("ömür kuralıyla silinir"), false);
    for (const soz of ["silinmez", "60 gün", "silme komutu henüz yok", 'Yoklayıcı satırı "çalışmıyor" olana dek bekle', "C:\\ornek\\eren-kit\\kulis\\gunluk", "C:\\ornek\\eren-kit\\kulis\\durum.json"]) {
      assert.ok(cikti.includes(soz), soz);
    }
  });

  // Toplananın tamamı söylenir: süre değil başlangıç ve bitiş anı, PC'nin hâl aralıkları, Spotify'da sanatçı.
  it("ac, yardım ve durum: başlangıç-bitiş anını, PC'nin kilitli/uyku/kapalı aralıklarını ve sanatçı adını söyler", async () => {
    const ac = (await calistir(["pc", "ac"])).cikti.join("\n");
    const yardim = (await calistir(["yardim"])).cikti.join("\n");
    const durum = durumSatirlari({ kok: "K", ayar: { pc: { acik: true, basliklar: true } }, durum: DURUM, gunDosyasi: 2, simdiMs: T }).join("\n");
    for (const [ad, metin] of [["ac", ac], ["yardim", yardim], ["durum", durum]] as const) {
      for (const soz of ["başlangıç ve bitiş anı", "kilitli", "uykuda", "kapalı olduğu aralıklar", "sanatçı adı", "exe adıyla"]) {
        assert.ok(metin.includes(soz), `${ad}: ${soz}`);
      }
      assert.equal(metin.includes("adı ve süresi"), false, ad);
    }
    for (const metin of [ac, yardim]) assert.ok(metin.includes("Windows olay günlüğünden"));
    // Başlıksızken sanatçı yazılmaz; hâl aralıkları ve başlangıç-bitiş yine söylenir.
    const basliksiz = (await calistir(["pc", "ac", "--basliksiz"])).cikti.join("\n");
    for (const soz of ["başlangıç ve bitiş anı", "kilitli", "uykuda", "sanatçı ve dosya adı yazılmaz"]) assert.ok(basliksiz.includes(soz), soz);
  });

  // Elle silme yönergesi süre değil doğrulanabilir koşul söyler (servisin sırası doluyken 1 dakika yetmez).
  it("elle silme yönergesi: bekleme süresi değil 'Yoklayıcı çalışmıyor' koşulu; erken silmenin sonucu yazılı", async () => {
    const metinler = [
      (await calistir(["pc", "ac"])).cikti.join("\n"),
      (await calistir(["pc", "kapat"])).cikti.join("\n"),
      (await calistir(["yardim"])).cikti.join("\n").replaceAll("\n", " "),
      durumSatirlari({ kok: "K", ayar: { pc: { acik: true, basliklar: true } }, durum: DURUM, gunDosyasi: 2, simdiMs: T }).join("\n"),
    ];
    for (const metin of metinler) {
      assert.ok(metin.includes('Yoklayıcı satırı "çalışmıyor" olana dek bekle'), metin);
      assert.ok(metin.includes("son açık kaydı yeniden yazar"), metin);
      assert.equal(metin.includes("1 dakika bekle"), false);
      assert.equal(metin.includes("en geç 1 dakika"), false);
    }
  });

  it("durum: anahtar kapalı ama servis henüz durdurmadıysa 'çalışmıyor' denmez; durdurunca denir", () => {
    const yoklayici = (acik: boolean, pc: KulisDurumu["pc"]): string =>
      durumSatirlari({ kok: "K", ayar: { pc: { acik, basliklar: true } }, durum: { ...DURUM, pc }, gunDosyasi: 1, simdiMs: T })[2] as string;
    // `pc kapat` yazıldı, servis henüz uygulamadı: durum.json hâlâ `calisiyor: true` (nabız taze ya da bayat).
    for (const nabiz of [T - 12_000, T - 3_600_000, null]) {
      const satir = yoklayici(false, { calisiyor: true, son_ornek_ms: nabiz, acik: [] });
      assert.ok(satir.startsWith("  Yoklayıcı    : durmayı bekliyor"), satir);
      assert.equal(satir.includes("çalışmıyor"), false, satir);
    }
    assert.equal(yoklayici(false, { calisiyor: false, son_ornek_ms: null, acik: [] }), "  Yoklayıcı    : çalışmıyor");
  });

  it("durum dosyası okunamıyorsa yoklayıcı 'çalışmıyor' sayılmaz: bilinmiyor denir", async () => {
    const s = await calistir(["durum"], sahteDisk({ "durum.json": "{", "gunluk/2031-03-03.jsonl": "x\n" }));
    assert.ok(s.cikti.includes("  Yoklayıcı    : bilinmiyor (durum dosyası okunamadı)"));
    assert.equal(s.cikti.join("\n").includes("Yoklayıcı    : çalışmıyor"), false);
  });

  it("yardım metni de başlığın kapsamını ve saklama süresini söyler", async () => {
    const cikti = (await calistir(["yardim"])).cikti.join("\n");
    for (const soz of ["arama sorgusu", "dosya adı", "60 gün"]) assert.ok(cikti.includes(soz), soz);
  });

  it("bilinmeyen komut ve seçenek 2 döner, hiçbir şey yazmaz", async () => {
    for (const args of [["sil"], ["pc"], ["pc", "ac", "--hizli"], ["pc", "kapat", "--basliksiz"], ["durum", "fazla"]]) {
      const s = await calistir(args);
      assert.equal(s.kod, 2, args.join(" "));
      assert.equal(s.disk.dosyalar.size, 0);
      assert.equal(s.hata.length, 1);
    }
  });

  it("yardım", async () => {
    for (const args of [[], ["yardim"], ["-h"]]) {
      const s = await calistir(args);
      assert.equal(s.kod, 0);
      assert.ok(s.cikti[0]?.startsWith("Kullanım: eren kulis"));
    }
  });
});

describe("eren kulis pc siteler (Z10)", () => {
  it("ac/kapat yalnız siteler anahtarını değiştirir; pc ac ve pc kapat onu korur", async () => {
    const disk = sahteDisk({ "ayar.json": '{"pc":{"acik":true,"basliklar":false}}' });
    assert.equal((await calistir(["pc", "siteler", "ac"], disk)).kod, 0);
    assert.deepEqual(kulisAyariCoz(disk.dosyalar.get("ayar.json") ?? null), { pc: { acik: true, basliklar: false, siteler: true } });
    await calistir(["pc", "kapat"], disk);
    assert.deepEqual(kulisAyariCoz(disk.dosyalar.get("ayar.json") ?? null), { pc: { acik: false, basliklar: false, siteler: true } });
    await calistir(["pc", "ac"], disk);
    assert.deepEqual(kulisAyariCoz(disk.dosyalar.get("ayar.json") ?? null), { pc: { acik: true, basliklar: true, siteler: true } });
    await calistir(["pc", "siteler", "kapat"], disk);
    assert.deepEqual(kulisAyariCoz(disk.dosyalar.get("ayar.json") ?? null), { pc: { acik: true, basliklar: true } });
  });

  it("ac iletisi toplananı dar anlatmaz: alan adı, an ve sayı, arama metninin tamamı, motorlar; saklanmayanlar", async () => {
    const cikti = (await calistir(["pc", "siteler", "ac"], sahteDisk({ "ayar.json": '{"pc":{"acik":true,"basliklar":true}}' }))).cikti.join("\n");
    for (const soz of [
      "alan adı",
      "ziyaret anı",
      "ziyaret sayısı",
      "arama kutusuna yazdığın metnin tamamı",
      "Google",
      "YouTube",
      "Firefox",
      "sayfa adresi",
      "sayfa başlığı",
      "eşitlenen",
      "önceki geçmiş",
      "Gizli pencere",
      "60 gün",
    ]) {
      assert.ok(cikti.includes(soz), soz);
    }
  });

  it("PC kullanımı kapalıyken açılırsa bunu söyler; durum satırı ve yardım siteleri anlatır", async () => {
    const s = await calistir(["pc", "siteler", "ac"]);
    assert.ok(s.cikti[0]?.includes("PC kullanımı kapalı"));
    const acik = durumSatirlari({ kok: "K", ayar: { pc: { acik: true, basliklar: true, siteler: true } }, durum: DURUM, gunDosyasi: 2, simdiMs: T });
    assert.equal(acik[2]?.startsWith("  Yoklayıcı"), true);
    assert.ok(acik.some((x) => x.startsWith("  Siteler      : açık")));
    const kapali = durumSatirlari({ kok: "K", ayar: { pc: { acik: true, basliklar: true } }, durum: DURUM, gunDosyasi: 2, simdiMs: T });
    assert.ok(kapali.some((x) => x.startsWith("  Siteler      : kapalı")));
    const yardim = (await calistir(["yardim"])).cikti.join("\n");
    for (const soz of ["pc siteler ac|kapat", "alan adı", "arama metni", "Sayfa adresi, sayfa başlığı"]) assert.ok(yardim.includes(soz), soz);
  });

  it("bilinmeyen alt seçenek 2 döner, dosya yazmaz", async () => {
    for (const args of [["pc", "siteler"], ["pc", "siteler", "ac", "--hepsi"], ["pc", "siteler", "belki"]]) {
      const s = await calistir(args);
      assert.equal(s.kod, 2, args.join(" "));
      assert.equal(s.disk.dosyalar.size, 0);
    }
  });
});
