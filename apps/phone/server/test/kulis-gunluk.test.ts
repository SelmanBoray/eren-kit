import assert from "node:assert/strict";
import { describe, it } from "node:test";
import { bekleyenSayisi, durumCoz, kulisGunluguKur, satirCoz, satirKur } from "../src/kulis-gunluk.ts";
import type { KulisGunlugu } from "../src/kulis-gunluk.ts";
import type { KulisKayit, PcDilimKaydi } from "../src/kulis-tipler.ts";
import { sahteKulisDiski } from "./kulis-sahte.ts";
import type { SahteKulisDiski } from "./kulis-sahte.ts";

const GUN = 86_400_000;
const T0 = Date.parse("2031-03-04T10:00:00.000Z");

const dilim = (bas: number, sureMs = 60_000, ust: Partial<PcDilimKaydi> = {}): KulisKayit => ({
  tip: "pc_dilim",
  bas_ms: bas,
  bit_ms: bas + sureMs,
  uyg: "Code.exe",
  ad: "Visual Studio Code",
  tur: "uretkenlik",
  ...ust,
});
const hal = (bas: number, h: "izlendi" | "kilitli" | "uyku" | "kapali" = "izlendi"): KulisKayit => ({ tip: "pc_hal", bas_ms: bas, bit_ms: bas + 60_000, hal: h });

async function kur(disk: SahteKulisDiski = sahteKulisDiski()): Promise<{ disk: SahteKulisDiski; g: KulisGunlugu }> {
  let n = 0;
  const g = kulisGunluguKur({ disk, rastgeleKimlik: () => `kimlik${++n}`.padEnd(16, "0") });
  await g.yukle();
  return { disk, g };
}

const siralar = (disk: SahteKulisDiski, gun: string): number[] =>
  (disk.dosyalar.get(`gunluk/${gun}.jsonl`) ?? "")
    .split("\n")
    .filter((s) => s !== "")
    .map((s) => (JSON.parse(s) as { sira: number }).sira);

describe("kulis-gunluk: yazma (§5.2)", () => {
  it("ilk yüklemede günlük kimliği üretilir ve durum yazılır", async () => {
    const { disk, g } = await kur();
    assert.equal(g.durum().gunluk_id, "kimlik1000000000");
    assert.equal(g.durum().sira, 0);
    assert.equal(durumCoz(disk.dosyalar.get("durum.json") ?? null)?.gunluk_id, "kimlik1000000000");
  });

  it("her kayıt tek artan sıra numarası alır; dosya yazım gününe (UTC) göre seçilir", async () => {
    const { disk, g } = await kur();
    await g.ekle([dilim(T0), hal(T0)], T0 + 60_000);
    await g.ekle([dilim(T0 + GUN)], T0 + GUN);
    assert.deepEqual(siralar(disk, "2031-03-04"), [1, 2]);
    assert.deepEqual(siralar(disk, "2031-03-05"), [3]);
    assert.equal(g.durum().sira, 3);
    assert.equal(g.durum().son_kayit_ms, T0 + GUN);
    assert.deepEqual(g.durum().dosyalar, { "2031-03-04": { ilk: 1, son: 2 }, "2031-03-05": { ilk: 3, son: 3 } });
  });

  it("sıfır ve eksi süreli kayıt yazılmaz", async () => {
    const { disk, g } = await kur();
    await g.ekle([dilim(T0, 0), dilim(T0, -5)], T0);
    assert.equal(g.durum().sira, 0);
    assert.equal(disk.dosyalar.has("gunluk/2031-03-04.jsonl"), false);
  });

  it("satır yalnız adı sayılan alanları taşır: kayda sonradan eklenen alan diske gitmez", () => {
    const fazlalik = { ham_baslik: "GIZLI", yol: "GIZLI", pid: 7 };
    const sizinti: KulisKayit = Object.assign({}, dilim(T0, 60_000, { site: "YouTube", baslik: "Bir Belgesel" }), fazlalik);
    const satir = satirKur(5, sizinti);
    assert.equal(satir.includes("GIZLI"), false);
    assert.deepEqual(Object.keys(JSON.parse(satir) as object).sort(), ["ad", "bas_ms", "baslik", "bit_ms", "sira", "site", "tip", "tur", "uyg"]);
    const halSatiri = satirKur(6, Object.assign({}, hal(T0), fazlalik));
    assert.equal(halSatiri.includes("GIZLI"), false);
    assert.deepEqual(Object.keys(JSON.parse(halSatiri) as object).sort(), ["bas_ms", "bit_ms", "hal", "sira", "tip"]);
  });

  it("satır çözme yazmanın tersidir; bozuk satır null", () => {
    const k = dilim(T0, 60_000, { site: "YouTube", tur: "video", baslik: "Bir Belgesel" });
    assert.deepEqual(satirCoz(satirKur(9, k)), { sira: 9, ...k });
    assert.deepEqual(satirCoz(satirKur(10, hal(T0, "uyku"))), { sira: 10, ...hal(T0, "uyku") });
    assert.equal(satirCoz("{"), null);
    assert.equal(satirCoz('{"sira":1,"tip":"pc_hal","bas_ms":1,"bit_ms":2,"hal":"ucuyor"}'), null);
    assert.equal(satirCoz('{"sira":1,"tip":"baska","bas_ms":1,"bit_ms":2}'), null);
  });

  it("sonra(): verilen sıradan sonraki kayıtlar, sınırla", async () => {
    const { g } = await kur();
    await g.ekle([dilim(T0), dilim(T0 + 1), dilim(T0 + 2)], T0);
    await g.ekle([dilim(T0 + GUN), dilim(T0 + GUN + 1)], T0 + GUN);
    assert.deepEqual((await g.sonra(0, 100)).map((k) => k.sira), [1, 2, 3, 4, 5]);
    assert.deepEqual((await g.sonra(2, 2)).map((k) => k.sira), [3, 4]);
    assert.deepEqual(await g.sonra(5, 10), []);
  });
});

describe("kulis-gunluk: yeniden yükleme", () => {
  it("durum kalıcıdır: yeni örnek sayaçtan sürer", async () => {
    const { disk, g } = await kur();
    await g.ekle([dilim(T0), dilim(T0 + 1)], T0);
    const { g: g2 } = await kur(disk);
    assert.equal(g2.durum().gunluk_id, "kimlik1000000000");
    await g2.ekle([dilim(T0 + 2)], T0);
    assert.deepEqual(siralar(disk, "2031-03-04"), [1, 2, 3]);
  });

  it("çökme eklemeden sonra, durum yazılmadan önce olduysa sayaç dosyadan kurtarılır", async () => {
    const { disk, g } = await kur();
    await g.ekle([dilim(T0)], T0);
    const eskiDurum = disk.dosyalar.get("durum.json") as string;
    await g.ekle([dilim(T0 + 1), dilim(T0 + 2)], T0);
    disk.dosyalar.set("durum.json", eskiDurum); // durum eski kaldı: sıra 1
    const { g: g2 } = await kur(disk);
    assert.equal(g2.durum().sira, 3);
    assert.deepEqual(g2.durum().dosyalar, { "2031-03-04": { ilk: 1, son: 3 } });
    await g2.ekle([dilim(T0 + 3)], T0);
    assert.deepEqual(siralar(disk, "2031-03-04"), [1, 2, 3, 4]);
  });

  it("durum yok ya da bozuksa günlük sıfırlanır: eski dosyalar silinir, kimlik değişir", async () => {
    const { disk, g } = await kur();
    await g.ekle([dilim(T0)], T0);
    disk.dosyalar.set("durum.json", "{bozuk");
    const g2 = kulisGunluguKur({ disk, rastgeleKimlik: () => "yenikimlik000000" });
    await g2.yukle();
    assert.equal(g2.durum().gunluk_id, "yenikimlik000000");
    assert.equal(g2.durum().sira, 0);
    assert.deepEqual(await disk.listele("gunluk"), []);
  });

  it("son bitişler son dosyalardan okunur; uyku ve kapalı hâl sayılmaz", async () => {
    const { disk, g } = await kur();
    await g.ekle([dilim(T0, 120_000), hal(T0), hal(T0 + 5 * GUN, "uyku")], T0);
    assert.deepEqual(g.sonBitisler(), { dilim: T0 + 120_000, hal: T0 + 60_000 });
    const { g: g2 } = await kur(disk);
    assert.deepEqual(g2.sonBitisler(), { dilim: T0 + 120_000, hal: T0 + 60_000 });
  });

  it("PC durumu ve denetim noktası kalıcıdır; denetim noktası da satır süzgecinden geçer", async () => {
    const { disk, g } = await kur();
    await g.pcDurumuYaz({ calisiyor: true, son_ornek_ms: T0, acik: [dilim(T0), hal(T0)] });
    const ham = JSON.parse(disk.dosyalar.get("durum.json") as string) as { pc: { acik: Record<string, unknown>[] } };
    (ham.pc.acik[0] as Record<string, unknown>)["ham_baslik"] = "GIZLI";
    disk.dosyalar.set("durum.json", JSON.stringify(ham));
    const { g: g2 } = await kur(disk);
    assert.deepEqual(g2.durum().pc, { calisiyor: true, son_ornek_ms: T0, acik: [dilim(T0), hal(T0)] });
  });
});

describe("kulis-gunluk: ömür (§5.2 [K])", () => {
  it("teslim alınan kayıt teslimden tam 7 gün sonra silinir, bir an önce değil", async () => {
    const { disk, g } = await kur();
    await g.ekle(Array.from({ length: 10 }, (_, i) => dilim(T0 + i)), T0);
    await g.teslimAl(6, T0 + 1000);
    assert.equal(await g.temizle(T0 + 1000 + 7 * GUN - 1), 0);
    assert.deepEqual(siralar(disk, "2031-03-04"), [1, 2, 3, 4, 5, 6, 7, 8, 9, 10]);
    assert.equal(await g.temizle(T0 + 1000 + 7 * GUN), 6);
    // Aynı gün dosyasının teslim alınmayan satırları kalır.
    assert.deepEqual(siralar(disk, "2031-03-04"), [7, 8, 9, 10]);
    assert.deepEqual(g.durum().dosyalar, { "2031-03-04": { ilk: 7, son: 10 } });
    assert.equal(bekleyenSayisi(g.durum()), 4);
  });

  it("sonradan teslim alınanlar kendi 7 gününü bekler; dosya boşalınca silinir", async () => {
    const { disk, g } = await kur();
    await g.ekle(Array.from({ length: 10 }, (_, i) => dilim(T0 + i)), T0);
    await g.teslimAl(6, T0);
    await g.teslimAl(10, T0 + 2 * GUN);
    assert.equal(await g.temizle(T0 + 7 * GUN), 6);
    assert.equal(await g.temizle(T0 + 9 * GUN - 1), 0);
    assert.equal(await g.temizle(T0 + 9 * GUN), 4);
    assert.deepEqual(await disk.listele("gunluk"), []);
    assert.deepEqual(g.durum().dosyalar, {});
    // Silme kalıcıdır ve yinelenebilir.
    assert.equal(await g.temizle(T0 + 30 * GUN), 0);
    const { g: g2 } = await kur(disk);
    assert.equal(g2.durum().sira, 10);
    assert.equal(bekleyenSayisi(g2.durum()), 0);
  });

  it("temizlikten sonra eklenen kayıt sıradan sürer ve teslim eşiği yeniden uygulanmaz", async () => {
    const { disk, g } = await kur();
    await g.ekle([dilim(T0), dilim(T0 + 1)], T0);
    await g.teslimAl(2, T0);
    await g.temizle(T0 + 7 * GUN);
    await g.ekle([dilim(T0 + 7 * GUN)], T0 + 7 * GUN);
    assert.deepEqual(siralar(disk, "2031-03-11"), [3]);
    assert.equal(await g.temizle(T0 + 8 * GUN), 0);
    assert.deepEqual(siralar(disk, "2031-03-11"), [3]);
  });

  it("teslim alınmayan kayıt en çok 60 gün bekler, sonra gün dosyasıyla düşer", async () => {
    const { disk, g } = await kur();
    await g.ekle([dilim(T0)], T0);
    await g.ekle([dilim(T0 + GUN)], T0 + GUN);
    const gunBasi = Date.parse("2031-03-04T00:00:00.000Z");
    assert.equal(await g.temizle(gunBasi + 60 * GUN - 1), 0);
    assert.equal(await g.temizle(gunBasi + 60 * GUN), 1);
    assert.deepEqual(await disk.listele("gunluk"), ["2031-03-05.jsonl"]);
    assert.equal(bekleyenSayisi(g.durum()), 1);
  });

  it("teslim onayı geri gitmez ve verilmemiş sırayı aşmaz", async () => {
    const { g } = await kur();
    await g.ekle([dilim(T0), dilim(T0 + 1), dilim(T0 + 2)], T0);
    await g.teslimAl(2, T0);
    await g.teslimAl(1, T0 + 1);
    await g.teslimAl(2, T0 + 2);
    await g.teslimAl(99, T0 + 3);
    assert.deepEqual(g.durum().teslim, [
      { sira: 2, an_ms: T0 },
      { sira: 3, an_ms: T0 + 3 },
    ]);
    assert.equal(bekleyenSayisi(g.durum()), 0);
  });

  it("hiç teslim alınmadıysa 7 gün kuralı hiçbir şeyi silmez", async () => {
    const { disk, g } = await kur();
    await g.ekle([dilim(T0)], T0);
    assert.equal(await g.temizle(T0 + 30 * GUN), 0);
    assert.deepEqual(siralar(disk, "2031-03-04"), [1]);
  });
});

describe("kulis-gunluk: durum çözme", () => {
  it("geçersiz içerik null", () => {
    for (const icerik of [null, "", "[]", '{"v":2}', '{"v":1,"gunluk_id":"","sira":0}', '{"v":1,"gunluk_id":"a","sira":-1}']) {
      assert.equal(durumCoz(icerik), null, String(icerik));
    }
  });

  it("eksik alanlar varsayılanla dolar", () => {
    assert.deepEqual(durumCoz('{"v":1,"gunluk_id":"abc","sira":4}'), {
      v: 1,
      gunluk_id: "abc",
      sira: 4,
      son_kayit_ms: null,
      teslim: [],
      dosyalar: {},
      pc: { calisiyor: false, son_ornek_ms: null, acik: [] },
    });
  });
});
