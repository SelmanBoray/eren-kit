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
    // Sıra kanalın imlecidir: tam sayı, 0..2^53-1 değilse satır okunmaz (parça zarfı hiç tutmazdı).
    for (const sira of [5.5, -1, 2 ** 53]) {
      assert.equal(satirCoz(`{"sira":${sira},"tip":"pc_hal","bas_ms":1,"bit_ms":2,"hal":"uyku"}`), null, String(sira));
    }
    assert.equal(durumCoz(JSON.stringify({ v: 1, gunluk_id: "0123456789abcdef", sira: 2 ** 53 })), null);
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

  it("durum yok ya da bozuksa gün dosyaları silinmez: sayaç ve dizin dosyalardan yeniden kurulur, kimlik değişir", async () => {
    // Boş, NUL dolu (elektrik kesintisi), yarım JSON ve silinmiş durum dosyası.
    for (const bozuk of ["", "\0".repeat(200), "{bozuk", null]) {
      const { disk, g } = await kur();
      await g.ekle([dilim(T0), hal(T0)], T0);
      await g.ekle([dilim(T0 + GUN)], T0 + GUN);
      await g.ekle([dilim(T0 + 2 * GUN), dilim(T0 + 2 * GUN + 1)], T0 + 2 * GUN);
      await g.teslimAl(2, T0 + GUN);
      const onceki = await g.sonra(0, 100);
      if (bozuk === null) disk.dosyalar.delete("durum.json");
      else disk.dosyalar.set("durum.json", bozuk);

      const g2 = kulisGunluguKur({ disk, rastgeleKimlik: () => "yenikimlik000000" });
      assert.equal(await g2.yukle(), "yeniden_kuruldu", String(bozuk));
      assert.deepEqual(await g2.sonra(0, 100), onceki, String(bozuk));
      assert.deepEqual(g2.durum().dosyalar, {
        "2031-03-04": { ilk: 1, son: 2 },
        "2031-03-05": { ilk: 3, son: 3 },
        "2031-03-06": { ilk: 4, son: 5 },
      });
      // Kimlik kurtarılamaz: yenisi verilir, telefon baştan çeker (§5.3 değişmez 2); teslim geçmişi boştur.
      assert.equal(g2.durum().gunluk_id, "yenikimlik000000");
      assert.equal(g2.durum().sira, 5);
      assert.deepEqual(g2.durum().teslim, []);
      assert.equal(bekleyenSayisi(g2.durum()), 5);
      // Yeniden kurulan durum diske yazılmıştır ve sayaç sürer.
      assert.equal(durumCoz(disk.dosyalar.get("durum.json") ?? null)?.sira, 5);
      await g2.ekle([dilim(T0 + 2 * GUN + 2)], T0 + 2 * GUN);
      assert.deepEqual(siralar(disk, "2031-03-06"), [4, 5, 6]);
    }
  });

  it("durum da gün dosyası da yoksa ya da dosyalarda okunur kayıt yoksa günlük baştan başlar", async () => {
    const disk = sahteKulisDiski();
    disk.dosyalar.set("durum.json", "\0\0\0");
    disk.dosyalar.set("gunluk/2031-03-04.jsonl", "\0\0\0\0");
    const g = kulisGunluguKur({ disk, rastgeleKimlik: () => "yenikimlik000000" });
    assert.equal(await g.yukle(), "yeni");
    assert.equal(g.durum().sira, 0);
    assert.deepEqual(await disk.listele("gunluk"), []);
    assert.equal(durumCoz(disk.dosyalar.get("durum.json") ?? null)?.gunluk_id, "yenikimlik000000");
  });

  it("yarım kalmış ya da NUL ile biten son satır, sonradan eklenen kaydı yutmaz", async () => {
    for (const kuyruk of ['{"sira":3,"tip":"pc_dil', "\0".repeat(64)]) {
      const { disk, g } = await kur();
      await g.ekle([dilim(T0), dilim(T0 + 1)], T0);
      disk.dosyalar.set("gunluk/2031-03-04.jsonl", (disk.dosyalar.get("gunluk/2031-03-04.jsonl") as string) + kuyruk);
      const { g: g2 } = await kur(disk);
      await g2.ekle([dilim(T0 + 2)], T0);
      assert.deepEqual((await g2.sonra(0, 10)).map((k) => k.sira), [1, 2, 3]);
      const { g: g3 } = await kur(disk);
      assert.deepEqual((await g3.sonra(0, 10)).map((k) => k.sira), [1, 2, 3]);
    }
  });

  it("öldürülen yazmadan kalan geçici dosyalar süpürülür; gün dosyaları, durum ve ayar kalır", async () => {
    const { disk, g } = await kur();
    await g.ekle([dilim(T0)], T0);
    disk.dosyalar.set("ayar.json", "{}");
    disk.dosyalar.set("durum.json.4242.7.tmp", '{"pc":{"acik":[{"ad":"GIZLI"}]}}');
    disk.dosyalar.set("gunluk/2031-03-04.jsonl.4242.8.tmp", `${satirKur(1, dilim(T0, 60_000, { baslik: "GIZLI" }))}\n`);
    disk.dosyalar.set("gunluk/2031-03-01.jsonl.17.1.tmp", "GIZLI");
    assert.equal(await g.artikSupur(), 3);
    assert.deepEqual([...disk.dosyalar.keys()].sort(), ["ayar.json", "durum.json", "gunluk/2031-03-04.jsonl"]);
    assert.equal(await g.artikSupur(), 0);
    // Açılış da süpürür.
    disk.dosyalar.set("gunluk/2031-03-04.jsonl.4242.9.tmp", "GIZLI");
    await kur(disk);
    assert.deepEqual([...disk.dosyalar.keys()].sort(), ["ayar.json", "durum.json", "gunluk/2031-03-04.jsonl"]);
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

// Gözden geçirme bulgusu 1: ekleme, baytlar dosyaya indikten sonra da hata verebilir (diske boşaltma, kapatma)
// ya da yarıda kalabilir. Telefon sıra numarasıyla artımlı çeker (§5.3): çift sıra ya da atlanan kayıt olmaz.
describe("kulis-gunluk: ekleme hatasından sonra (§5.3)", () => {
  const DOSYA = "gunluk/2031-03-04.jsonl";
  const hata = (): Error => Object.assign(new Error("EIO"), { code: "EIO" });
  const satirlar = (disk: SahteKulisDiski): string[] => (disk.dosyalar.get(DOSYA) ?? "").split("\n").filter((s) => s !== "");
  const dosyadakiSiralar = (disk: SahteKulisDiski): number[] => satirlar(disk).flatMap((s) => satirCoz(s)?.sira ?? []);
  const tekil = (liste: readonly number[]): boolean => new Set(liste).size === liste.length;

  it("baytlar indikten sonra hata: sıra yeniden verilmez, sonra() inmiş kaydı da sonrakini de döner", async () => {
    const { disk, g } = await kur();
    await g.ekle([dilim(T0)], T0);
    disk.eklemeSonrasiHata = { hata: hata() };
    await assert.rejects(g.ekle([dilim(T0 + 60_000)], T0 + 60_000));
    await g.ekle([dilim(T0 + 120_000)], T0 + 120_000);
    assert.deepEqual(dosyadakiSiralar(disk), [1, 2, 3]);
    assert.deepEqual((await g.sonra(1, 10)).map((k) => [k.sira, (k as KulisKayit).bas_ms]), [[2, T0 + 60_000], [3, T0 + 120_000]]);
    assert.deepEqual((await g.sonra(2, 10)).map((k) => k.sira), [3]);
    // Yeniden yüklemede de aynı: sayaç dosyadaki en büyük sıradan sürer.
    const { g: g2 } = await kur(disk);
    await g2.ekle([dilim(T0 + 180_000)], T0 + 180_000);
    assert.deepEqual(dosyadakiSiralar(disk), [1, 2, 3, 4]);
  });

  it("hata ile sonraki başarılı ekleme arasında da inmiş kayıt atlanmaz (günün ilk eklemesi dahil)", async () => {
    const { disk, g } = await kur();
    disk.eklemeSonrasiHata = { hata: hata() };
    await assert.rejects(g.ekle([dilim(T0)], T0));
    assert.deepEqual((await g.sonra(0, 10)).map((k) => k.sira), [1]);
    disk.eklemeSonrasiHata = { hata: hata() };
    await assert.rejects(g.ekle([dilim(T0 + 60_000)], T0 + 60_000));
    assert.deepEqual((await g.sonra(1, 10)).map((k) => k.sira), [2]);
  });

  it("yarım yazma: sonraki kayıt yarım satıra yapışmaz, okunur kalır; sıralar tekildir", async () => {
    const { disk, g } = await kur();
    await g.ekle([dilim(T0)], T0);
    const ikiSatir = [dilim(T0 + 60_000), dilim(T0 + 120_000)];
    // İlk satır tam, ikincisi yarıda kesilir.
    disk.eklemeSonrasiHata = { hata: hata(), yazilan: satirKur(2, ikiSatir[0] as KulisKayit).length + 1 + 25 };
    await assert.rejects(g.ekle(ikiSatir, T0 + 120_000));
    assert.equal((disk.dosyalar.get(DOSYA) as string).endsWith("\n"), false);
    await g.ekle([dilim(T0 + 180_000)], T0 + 180_000);
    await g.ekle([dilim(T0 + 240_000)], T0 + 240_000);
    const okunan = dosyadakiSiralar(disk);
    assert.deepEqual(okunan, [1, 2, 4, 5]);
    assert.ok(tekil(okunan));
    // Yalnız yarıda kesilen satır okunmaz; ona yapışan kayıt yoktur.
    assert.equal(satirlar(disk).filter((s) => satirCoz(s) === null).length, 1);
    assert.deepEqual((await g.sonra(1, 10)).map((k) => [k.sira, (k as KulisKayit).bas_ms]), [[2, T0 + 60_000], [4, T0 + 180_000], [5, T0 + 240_000]]);
    // Onarım bir kezdir: sonraki eklemeler boş satır biriktirmez.
    assert.equal((disk.dosyalar.get(DOSYA) as string).split("\n\n").length, 1);
  });

  it("hiçbir bayt inmeden hata: çift sıra olmaz, sonraki kayıtlar okunur (sıra boşluğu zararsız)", async () => {
    const { disk, g } = await kur();
    await g.ekle([dilim(T0)], T0);
    disk.sonrakiYazmaHatasi = hata();
    await assert.rejects(g.ekle([dilim(T0 + 60_000)], T0 + 60_000));
    await g.ekle([dilim(T0 + 120_000)], T0 + 120_000);
    const okunan = dosyadakiSiralar(disk);
    assert.ok(tekil(okunan));
    assert.deepEqual((await g.sonra(1, 10)).map((k) => (k as KulisKayit).bas_ms), [T0 + 120_000]);
    assert.equal(satirlar(disk).every((s) => satirCoz(s) !== null), true);
  });
});

// Gözden geçirme bulgusu 4: başka sürecin tuttuğu dosya (virüs taraması) silinemez; bu, özelliği durdurmaz.
describe("kulis-gunluk: silinemeyen dosya", () => {
  it("silinemeyen geçici dosya yüklemeyi durdurmaz; atlanır, kilit kalkınca süpürülür", async () => {
    const { disk, g } = await kur();
    await g.ekle([dilim(T0)], T0);
    disk.dosyalar.set("durum.json.4242.7.tmp", "GIZLI");
    disk.dosyalar.set("gunluk/2031-03-04.jsonl.4242.8.tmp", "GIZLI");
    disk.dosyalar.set("gunluk/2031-03-01.jsonl.17.1.tmp", "GIZLI");
    disk.silinemeyen.add("durum.json.4242.7.tmp");
    disk.silinemeyen.add("gunluk/2031-03-04.jsonl.4242.8.tmp");
    const { g: g2 } = await kur(disk);
    assert.equal(g2.durum().sira, 1);
    await g2.ekle([dilim(T0 + 60_000)], T0 + 60_000);
    assert.deepEqual((await g2.sonra(0, 10)).map((k) => k.sira), [1, 2]);
    // Tutulmayan artık silindi, tutulanlar duruyor; süpürme atmaz.
    assert.deepEqual([...disk.dosyalar.keys()].sort(), ["durum.json", "durum.json.4242.7.tmp", "gunluk/2031-03-04.jsonl", "gunluk/2031-03-04.jsonl.4242.8.tmp"]);
    assert.equal(await g2.artikSupur(), 0);
    disk.silinemeyen.clear();
    assert.equal(await g2.artikSupur(), 2);
    assert.deepEqual([...disk.dosyalar.keys()].sort(), ["durum.json", "gunluk/2031-03-04.jsonl"]);
  });

  it("silinemeyen boş gün dosyası da yüklemeyi durdurmaz; sonraki yüklemede silinir", async () => {
    const { disk, g } = await kur();
    await g.ekle([dilim(T0)], T0);
    disk.dosyalar.set("gunluk/2031-03-05.jsonl", "");
    disk.silinemeyen.add("gunluk/2031-03-05.jsonl");
    const { g: g2 } = await kur(disk);
    assert.deepEqual(Object.keys(g2.durum().dosyalar), ["2031-03-04"]);
    disk.silinemeyen.clear();
    await kur(disk);
    assert.equal(disk.dosyalar.has("gunluk/2031-03-05.jsonl"), false);
  });
});
