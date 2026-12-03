import assert from "node:assert/strict";
import { describe, it } from "node:test";
import { durumCoz, satirCoz } from "../src/kulis-gunluk.ts";
import { denetimNoktasiniKirp, kulisAyariCoz, kulisAyariYaz, kulisKur } from "../src/kulis.ts";
import type { Kulis, KulisKayit, KulisOrnek, PcDilimKaydi, SiraliKayit } from "../src/kulis-tipler.ts";
import { GUC, olayXml, ornekSatiri, sahteKulisDiski, sahteOlayGunlugu, sahteYoklayici } from "./kulis-sahte.ts";
import type { SahteKulisDiski } from "./kulis-sahte.ts";
import { sahteGunluk, sahteZaman } from "./sahte.ts";

const T0 = Date.parse("2031-03-04T10:00:00.000Z");
const SN = 1000;
const DK = 60 * SN;
const SA = 60 * DK;
const ACIK = kulisAyariYaz({ pc: { acik: true, basliklar: true } });
const BASLIKSIZ = kulisAyariYaz({ pc: { acik: true, basliklar: false } });
const KAPALI = kulisAyariYaz({ pc: { acik: false, basliklar: true } });

const EDITOR: Partial<KulisOrnek> = { exe: "Code.exe", baslik: "a.ts - depo - Visual Studio Code" };
const TERMINAL: Partial<KulisOrnek> = { exe: "WindowsTerminal.exe", baslik: "kabuk" };

/** Söz zincirini boşaltır: sahte portlar yalnız mikro görev kullanır. */
const bosalt = (): Promise<void> => new Promise((coz) => setImmediate(coz));

function ortam(g: { disk?: SahteKulisDiski; baslangicMs?: number; ayar?: string | null; olayYaniti?: string | null } = {}) {
  const disk = g.disk ?? sahteKulisDiski();
  if (g.ayar !== undefined && g.ayar !== null) disk.dosyalar.set("ayar.json", g.ayar);
  const zaman = sahteZaman(g.baslangicMs ?? T0);
  const yoklayici = sahteYoklayici();
  const olayGunlugu = sahteOlayGunlugu(g.olayYaniti === undefined ? "" : g.olayYaniti);
  const gunluk = sahteGunluk();
  let n = 0;
  const kulis: Kulis = kulisKur({
    saat: zaman.saat,
    zamanlayici: zaman.zamanlayici,
    disk,
    yoklayici,
    olayGunlugu,
    rastgeleKimlik: () => `kimlik${++n}`.padEnd(16, "0"),
    gunluk,
  });
  const kayitlar = (): SiraliKayit[] => {
    const liste: SiraliKayit[] = [];
    for (const [ad, icerik] of disk.dosyalar) {
      if (!ad.startsWith("gunluk/")) continue;
      for (const s of icerik.split("\n")) {
        const k = s === "" ? null : satirCoz(s);
        if (k !== null) liste.push(k);
      }
    }
    return liste.sort((a, b) => a.sira - b.sira);
  };
  return {
    disk,
    zaman,
    yoklayici,
    olayGunlugu,
    gunluk,
    kulis,
    kayitlar,
    dilimler: (): (SiraliKayit & PcDilimKaydi)[] => kayitlar().filter((k): k is SiraliKayit & PcDilimKaydi => k.tip === "pc_dilim"),
    durum: () => durumCoz(disk.dosyalar.get("durum.json") ?? null),
    /** Saati ilerletir ve zinciri boşaltır (zamanlayıcılar dahil). */
    async ilerlet(ms: number): Promise<void> {
      zaman.ilerlet(ms);
      await bosalt();
    },
    /** Çalışan yoklayıcıdan 5 saniye arayla `adet` örnek. */
    async besle(o: Partial<KulisOrnek>, adet: number): Promise<void> {
      for (let i = 0; i < adet; i++) {
        zaman.ilerlet(5 * SN);
        await bosalt();
        yoklayici.son().satir(ornekSatiri(o));
        await bosalt();
      }
    },
  };
}

describe("kulis: anahtar (§4.3 [K])", () => {
  it("ayar dosyası yokken hiçbir şey toplanmaz: yoklayıcı başlamaz, diske tek bayt yazılmaz", async () => {
    const o = ortam();
    await o.kulis.baslat();
    for (let i = 0; i < 130; i++) await o.ilerlet(DK);
    assert.equal(o.yoklayici.surecler.length, 0);
    assert.equal(o.disk.yazilanlar.length, 0);
    assert.equal(o.disk.dosyalar.size, 0);
    assert.equal(o.olayGunlugu.sorgular.length, 0);
    await o.kulis.kapat();
    assert.equal(o.disk.dosyalar.size, 0);
  });

  it("anahtar kapalı yazılmışsa da toplanmaz", async () => {
    const o = ortam({ ayar: KAPALI });
    await o.kulis.baslat();
    await o.ilerlet(5 * DK);
    assert.equal(o.yoklayici.surecler.length, 0);
    assert.deepEqual([...o.disk.dosyalar.keys()], ["ayar.json"]);
  });

  it("anahtar açıksa yoklayıcı 5 saniyelik aralıkla başlar", async () => {
    const o = ortam({ ayar: ACIK });
    await o.kulis.baslat();
    assert.equal(o.yoklayici.surecler.length, 1);
    assert.equal(o.yoklayici.son().aralikMs, 5000);
    assert.equal(o.durum()?.pc.calisiyor, true);
    assert.equal(o.gunluk.bul("yoklayici_basladi").length, 1);
  });

  it("anahtar çalışırken açılır ve kapanır (ayar dakikada bir okunur)", async () => {
    const o = ortam();
    await o.kulis.baslat();
    o.disk.dosyalar.set("ayar.json", ACIK);
    await o.ilerlet(DK);
    assert.equal(o.yoklayici.surecler.length, 1);
    await o.besle(EDITOR, 6);
    o.disk.dosyalar.set("ayar.json", KAPALI);
    await o.ilerlet(DK);
    assert.equal(o.yoklayici.son().durduruldu, true);
    // Açık dilim yazıldı; kapatılan kaynağın son nabzı tutulmaz (aradaki süre sonra sınıflanmaz).
    assert.deepEqual(o.dilimler().map((d) => [d.uyg, d.bit_ms - d.bas_ms]), [["Code.exe", 25 * SN]]);
    assert.deepEqual(o.durum()?.pc, { calisiyor: false, son_ornek_ms: null, acik: [] });
    // Kapalıyken gelen satır sayılmaz, yoklayıcı yeniden başlamaz.
    await o.ilerlet(10 * DK);
    assert.equal(o.yoklayici.surecler.length, 1);
  });

  it("ayarla() dosyayı yazar ve hemen uygular", async () => {
    const o = ortam();
    await o.kulis.baslat();
    await o.kulis.ayarla({ pc: { acik: true, basliklar: false } });
    assert.deepEqual(kulisAyariCoz(o.disk.dosyalar.get("ayar.json") ?? null), { pc: { acik: true, basliklar: false } });
    assert.equal(o.yoklayici.surecler.length, 1);
    await o.kulis.ayarla({ pc: { acik: false, basliklar: false } });
    assert.equal(o.yoklayici.son().durduruldu, true);
  });

  it("ayar çözme: yok, bozuk ve eksik içerik kapalıdır; başlıklar verilmezse açıktır", () => {
    for (const icerik of [null, "", "{", "[]", "{}", '{"pc":true}', '{"pc":{"acik":"evet"}}']) {
      assert.equal(kulisAyariCoz(icerik).pc.acik, false, String(icerik));
    }
    assert.deepEqual(kulisAyariCoz('{"pc":{"acik":true}}'), { pc: { acik: true, basliklar: true } });
    assert.deepEqual(kulisAyariCoz(BASLIKSIZ), { pc: { acik: true, basliklar: false } });
  });
});

describe("kulis: örnekten günlüğe", () => {
  it("örnekler dilim ve hâl kaydına dönüşür", async () => {
    const o = ortam({ ayar: ACIK });
    await o.kulis.baslat();
    await o.besle(EDITOR, 7); // T0+5 .. T0+35
    await o.besle(TERMINAL, 6); // T0+40 .. T0+65
    await o.kulis.kapat();
    assert.deepEqual(
      o.dilimler().map((d) => [d.sira, d.uyg, d.tur, d.bas_ms - T0, d.bit_ms - T0]),
      [
        [1, "Code.exe", "uretkenlik", 5 * SN, 40 * SN],
        [2, "WindowsTerminal.exe", "uretkenlik", 40 * SN, 65 * SN],
      ],
    );
    assert.deepEqual(
      o.kayitlar().filter((k) => k.tip === "pc_hal"),
      [{ sira: 3, tip: "pc_hal", bas_ms: T0 + 5 * SN, bit_ms: T0 + 65 * SN, hal: "izlendi" }],
    );
  });

  it("bozuk satır ve yoklayıcının hata satırı atlanır", async () => {
    const o = ortam({ ayar: ACIK });
    await o.kulis.baslat();
    await o.besle(EDITOR, 2);
    o.yoklayici.son().satir("bozuk");
    o.yoklayici.son().satir('{"v":1,"hata":true}');
    await o.besle(EDITOR, 2);
    await o.kulis.kapat();
    assert.deepEqual(o.dilimler().map((d) => d.bit_ms - d.bas_ms), [15 * SN]);
  });

  it("kapat() açık dilimi yazar, yoklayıcıyı durdurur, son nabzı saklar; yinelenebilir", async () => {
    const o = ortam({ ayar: ACIK });
    await o.kulis.baslat();
    await o.besle(EDITOR, 4);
    await o.kulis.kapat();
    await o.kulis.kapat();
    assert.equal(o.yoklayici.son().durduruldu, true);
    assert.equal(o.dilimler().length, 1);
    assert.deepEqual(o.durum()?.pc, { calisiyor: false, son_ornek_ms: T0 + 20 * SN, acik: [] });
    // Kapandıktan sonra hiçbir şey yeniden başlamaz.
    await o.ilerlet(10 * DK);
    assert.equal(o.yoklayici.surecler.length, 1);
  });

  it("diske yazılamazsa hata günlüğe düşer, modül çalışmayı sürdürür", async () => {
    const o = ortam({ ayar: ACIK });
    await o.kulis.baslat();
    await o.besle(EDITOR, 3);
    o.disk.sonrakiYazmaHatasi = Object.assign(new Error("disk dolu: C:\\gizli\\yol"), { code: "ENOSPC" });
    await o.besle(TERMINAL, 3); // editör dilimi yazılamadı
    await o.besle(EDITOR, 3); // terminal dilimi yazılır
    assert.deepEqual(o.gunluk.bul("ornek_hatasi", "hata").map((g) => g.alanlar), [{ hata_turu: "ENOSPC" }]);
    assert.deepEqual(o.dilimler().map((d) => d.uyg), ["WindowsTerminal.exe"]);
  });

  it("disk takılırsa bekleyen örnekler sınırlıdır: fazlası atılır, disk açılınca akış sürer", async () => {
    const o = ortam({ ayar: ACIK });
    await o.kulis.baslat();
    await o.besle(EDITOR, 2);
    let birak = (): void => {};
    o.disk.askida = new Promise((coz) => {
      birak = coz;
    });
    await o.besle(TERMINAL, 1); // editör dilimini yazmaya çalışır ve takılır
    for (let i = 0; i < 700; i++) o.yoklayici.son().satir(ornekSatiri(TERMINAL));
    await bosalt();
    assert.deepEqual(o.gunluk.bul("ornek_dustu", "uyari").map((g) => g.alanlar), [{ bekleyen: 500 }]);
    assert.deepEqual(o.dilimler(), []);
    o.disk.askida = null;
    birak();
    await bosalt();
    await o.besle(EDITOR, 4);
    assert.deepEqual(o.dilimler().map((d) => d.uyg), ["Code.exe", "WindowsTerminal.exe"]);
  });
});

describe("kulis: ham başlık diske yazılmaz (§4.3 [K])", () => {
  const ISARET = "HAM-BASLIK-ISARETI-5521";
  const YOL_ISARETI = "KULLANICI-KLASORU-8843";
  const yol = `C:\\Kullanicilar\\${YOL_ISARETI}\\AppData\\Local\\Programs\\uygulama.exe`;
  const medyaDisi: readonly Partial<KulisOrnek>[] = [
    { exe: "Code.exe", baslik: `${ISARET}.md - depo - Visual Studio Code` },
    { exe: "WindowsTerminal.exe", baslik: `${ISARET} komutu` },
    { exe: "WINWORD.EXE", baslik: `${ISARET}.docx - Word` },
    { exe: "Bilinmez.exe", baslik: `${ISARET} penceresi` },
    { exe: "explorer.exe", baslik: `C:\\Belgeler\\${ISARET}` },
    { exe: "chrome.exe", baslik: `${ISARET} - Örnek Banka - Google Chrome` },
    { exe: "chrome.exe", baslik: `${ISARET} - Gmail - Google Chrome` },
    { exe: "msedge.exe", baslik: `${ISARET} - YouTube - [InPrivate] - Microsoft\u200b Edge` },
    { exe: "Discord.exe", baslik: `@${ISARET} - Discord` },
    { exe: "ApplicationFrameHost.exe", baslik: `${ISARET} - Ayarlar`, cerceve: true, cozuldu: false },
    { exe: "LockApp.exe", baslik: `${ISARET}`, kilit: true },
  ];
  const medya: readonly Partial<KulisOrnek>[] = [
    { exe: "chrome.exe", baslik: `${ISARET} - YouTube - Google Chrome` },
    { exe: "Spotify.exe", baslik: `${ISARET} - ${ISARET}` },
    { exe: "vlc.exe", baslik: `${ISARET}.mkv - VLC media player` },
  ];

  /** Diske bugüne dek giden her bayt ve servis günlüğüne giden her girdi. */
  const herSey = (o: ReturnType<typeof ortam>): string => o.disk.yazilanlar.join("\n") + JSON.stringify(o.gunluk.girdiler);

  async function kos(ayar: string, ornekler: readonly Partial<KulisOrnek>[]): Promise<ReturnType<typeof ortam>> {
    const o = ortam({ ayar });
    await o.kulis.baslat();
    for (const ornek of ornekler) await o.besle({ ...ornek, yol }, 4);
    await o.ilerlet(DK); // denetim noktası da yazılsın
    for (const ornek of ornekler) await o.besle({ ...ornek, yol }, 2);
    await o.kulis.kapat();
    return o;
  }

  it("medya dışındaki hiçbir pencere başlığı günlüğe, durum dosyasına ya da servis günlüğüne girmez", async () => {
    const o = await kos(ACIK, medyaDisi);
    // Test boş geçmesin: kayıtlar gerçekten yazıldı.
    assert.ok(o.dilimler().length >= 16, `dilim: ${o.dilimler().length}`);
    assert.deepEqual([...new Set(o.dilimler().map((d) => d.uyg))].sort(), [
      "ApplicationFrameHost.exe",
      "Bilinmez.exe",
      "Code.exe",
      "Discord.exe",
      "WINWORD.EXE",
      "WindowsTerminal.exe",
      "chrome.exe",
      "explorer.exe",
      "msedge.exe",
    ]);
    assert.equal(herSey(o).includes(ISARET), false);
    assert.equal(herSey(o).includes(YOL_ISARETI), false);
  });

  it("başlıklar kapalıyken medya başlığı da hiçbir yere yazılmaz", async () => {
    const o = await kos(BASLIKSIZ, [...medyaDisi, ...medya]);
    assert.ok(o.dilimler().some((d) => d.site === "YouTube"));
    assert.equal(herSey(o).includes(ISARET), false);
    assert.equal(herSey(o).includes(YOL_ISARETI), false);
  });

  it("başlıklar açıkken yalnız medya başlığı, yalnız günlükte ve denetim noktasında durur; servis günlüğüne girmez", async () => {
    const o = await kos(ACIK, [...medyaDisi, ...medya]);
    const isaretli = o.dilimler().filter((d) => JSON.stringify(d).includes(ISARET));
    assert.deepEqual([...new Set(isaretli.map((d) => d.tur))].sort(), ["muzik", "video"]);
    for (const d of isaretli) {
      assert.ok(d.baslik === ISARET || d.baslik === `${ISARET}.mkv`, String(d.baslik));
      assert.ok(d.sanatci === undefined || d.sanatci === ISARET);
    }
    // Medya dışı uygulamaların kayıtlarında işaret yok.
    for (const d of o.dilimler()) {
      if (d.tur !== "video" && d.tur !== "muzik") assert.equal(JSON.stringify(d).includes(ISARET), false, d.uyg);
    }
    assert.equal(JSON.stringify(o.gunluk.girdiler).includes(ISARET), false);
    assert.equal(herSey(o).includes(YOL_ISARETI), false);
  });

  it("servis günlüğüne uygulama adı da girmez: yalnız sayı ve kapalı liste değeri", async () => {
    const o = await kos(ACIK, medyaDisi);
    const metin = JSON.stringify(o.gunluk.girdiler);
    for (const ad of ["Code.exe", "chrome.exe", "Visual Studio Code", "Gmail", "Discord"]) assert.equal(metin.includes(ad), false, ad);
    for (const g of o.gunluk.girdiler) {
      assert.equal(g.modul, "kulis");
      const alanlar: Readonly<Record<string, unknown>> = g.alanlar ?? {};
      for (const v of Object.values(alanlar)) assert.ok(typeof v === "number" || typeof v === "boolean" || /^[a-z_]+$/i.test(String(v)), String(v));
    }
  });
});

describe("kulis: yoklayıcının yaşamı (§5.1)", () => {
  it("yoklayıcı ölürse artan beklemeyle yeniden başlatılır", async () => {
    const o = ortam({ ayar: ACIK });
    await o.kulis.baslat();
    o.yoklayici.son().cik();
    assert.equal(o.gunluk.bul("yoklayici_cikti", "uyari").length, 1);
    await o.ilerlet(5 * SN - 1);
    assert.equal(o.yoklayici.surecler.length, 1);
    await o.ilerlet(1);
    assert.equal(o.yoklayici.surecler.length, 2);
    o.yoklayici.son().cik();
    await o.ilerlet(10 * SN - 1);
    assert.equal(o.yoklayici.surecler.length, 2);
    await o.ilerlet(1);
    assert.equal(o.yoklayici.surecler.length, 3);
  });

  it("bir dakika sorunsuz çalışan yoklayıcı için bekleme başa döner", async () => {
    const o = ortam({ ayar: ACIK });
    await o.kulis.baslat();
    o.yoklayici.son().cik();
    await o.ilerlet(5 * SN);
    await o.besle(EDITOR, 14); // 70 sn sorunsuz
    o.yoklayici.son().cik();
    await o.ilerlet(5 * SN);
    assert.equal(o.yoklayici.surecler.length, 3);
  });

  it("başlatılamazsa hata günlüğe düşer ve yeniden denenir", async () => {
    const o = ortam({ ayar: ACIK });
    o.yoklayici.sonrakiBaslatmaHatasi = Object.assign(new Error("powershell yok"), { code: "ENOENT" });
    await o.kulis.baslat();
    assert.equal(o.yoklayici.surecler.length, 0);
    assert.deepEqual(o.gunluk.bul("yoklayici_baslatilamadi", "hata").map((g) => g.alanlar), [{ hata_turu: "ENOENT" }]);
    await o.ilerlet(5 * SN);
    assert.equal(o.yoklayici.surecler.length, 1);
  });

  it("yoklayıcı yaşıyor ama iki dakika susuyorsa öldürülüp yeniden başlatılır", async () => {
    const o = ortam({ ayar: ACIK });
    await o.kulis.baslat();
    await o.besle(EDITOR, 3);
    const ilk = o.yoklayici.son();
    await o.ilerlet(DK); // 1. dakika: son satır 45 sn önce
    await o.ilerlet(DK); // 2. dakika: susuyor (1)
    assert.equal(ilk.durduruldu, false);
    await o.ilerlet(DK); // 3. dakika: susuyor (2)
    assert.equal(ilk.durduruldu, true);
    assert.equal(o.gunluk.bul("yoklayici_sustu", "uyari").length, 1);
    await o.ilerlet(5 * SN);
    assert.equal(o.yoklayici.surecler.length, 2);
    assert.equal(o.yoklayici.son().durduruldu, false);
  });

  it("durdurulmuş yoklayıcının geç gelen çıkışı yenisini etkilemez", async () => {
    const o = ortam({ ayar: ACIK });
    await o.kulis.baslat();
    const ilk = o.yoklayici.son();
    await o.kulis.ayarla({ pc: { acik: false, basliklar: true } });
    await o.kulis.ayarla({ pc: { acik: true, basliklar: true } });
    assert.equal(o.yoklayici.surecler.length, 2);
    ilk.cik();
    await o.ilerlet(10 * SN);
    assert.equal(o.yoklayici.surecler.length, 2);
    assert.equal(o.gunluk.bul("yoklayici_cikti").length, 0);
  });
});

describe("kulis: denetim noktası ve boşluk (§5.1, §5.2)", () => {
  it("dakikada bir denetim noktası yazılır; çöküşten sonra günlüğe bir kez geçer", async () => {
    const o = ortam({ ayar: ACIK });
    await o.kulis.baslat();
    await o.besle(EDITOR, 12); // T0+5 .. T0+60; 60. saniyede dakikalık iş de koşar
    await o.ilerlet(DK);
    const nokta = o.durum()?.pc;
    assert.equal(nokta?.son_ornek_ms, T0 + 60 * SN);
    assert.deepEqual(
      nokta?.acik.map((k: KulisKayit) => [k.tip, k.bas_ms - T0, k.bit_ms - T0]),
      [
        ["pc_dilim", 5 * SN, 60 * SN],
        ["pc_hal", 5 * SN, 60 * SN],
      ],
    );
    assert.deepEqual(o.kayitlar(), []);

    // Servis öldürüldü (kapat yok). Yeni süreç aynı diskle 30 saniye sonra açılır.
    const o2 = ortam({ disk: o.disk, baslangicMs: T0 + 2 * DK + 30 * SN });
    await o2.kulis.baslat();
    assert.deepEqual(
      o2.kayitlar().map((k) => [k.sira, k.tip, (k as KulisKayit).bas_ms - T0, (k as KulisKayit).bit_ms - T0]),
      [
        [1, "pc_dilim", 5 * SN, 60 * SN],
        [2, "pc_hal", 5 * SN, 60 * SN],
      ],
    );
    assert.deepEqual(o2.durum()?.pc.acik, []);
    // Üçüncü açılışta yinelenmez.
    await o2.kulis.kapat();
    const o3 = ortam({ disk: o.disk, baslangicMs: T0 + 5 * DK });
    await o3.kulis.baslat();
    assert.equal(o3.kayitlar().length, 2);
  });

  it("denetim noktası günlükte zaten duran kısımla çakışmaz", () => {
    const dilim: KulisKayit = { tip: "pc_dilim", bas_ms: 100, bit_ms: 500, uyg: "a.exe", ad: "A", tur: "diger" };
    const hal: KulisKayit = { tip: "pc_hal", bas_ms: 100, bit_ms: 500, hal: "izlendi" };
    assert.deepEqual(denetimNoktasiniKirp([dilim, hal], { dilim: 0, hal: 0 }), [dilim, hal]);
    assert.deepEqual(denetimNoktasiniKirp([dilim, hal], { dilim: 300, hal: 500 }), [{ ...dilim, bas_ms: 300 }]);
    assert.deepEqual(denetimNoktasiniKirp([dilim, hal], { dilim: 900, hal: 900 }), []);
  });

  it("yeniden açılışta son nabızla arasındaki boşluk olay günlüğünden sınıflanır", async () => {
    const o = ortam({ ayar: ACIK });
    await o.kulis.baslat();
    await o.besle(EDITOR, 4); // son örnek T0+20
    await o.kulis.kapat();

    const uyanis = T0 + 8 * SA;
    const xml = olayXml([
      { saglayici: GUC, kimlik: 506, an: new Date(T0 + 10 * DK).toISOString() },
      { saglayici: GUC, kimlik: 507, an: new Date(uyanis - DK).toISOString() },
    ]);
    const o2 = ortam({ disk: o.disk, baslangicMs: uyanis, olayYaniti: xml });
    await o2.kulis.baslat();
    await o2.besle(EDITOR, 1);
    assert.deepEqual(o2.olayGunlugu.sorgular, [{ bas: T0 + 20 * SN - 12 * SA, bit: uyanis + 5 * SN + DK }]);
    assert.deepEqual(
      o2.kayitlar().filter((k) => k.tip === "pc_hal" && k.hal === "uyku"),
      [{ sira: 3, tip: "pc_hal", bas_ms: T0 + 10 * DK, bit_ms: uyanis - DK, hal: "uyku" }],
    );
    assert.deepEqual(o2.gunluk.bul("bosluk").map((g) => g.alanlar), [
      { sure_sn: 8 * 3600 - 20 + 5, siniflandi: true, uyku_sn: 8 * 3600 - 11 * 60, kapali_sn: 0 },
    ]);
  });

  it("olay günlüğü okunamazsa boşluk kayıtsız kalır", async () => {
    const o = ortam({ ayar: ACIK });
    await o.kulis.baslat();
    await o.besle(EDITOR, 4);
    await o.kulis.kapat();
    const o2 = ortam({ disk: o.disk, baslangicMs: T0 + SA, olayYaniti: null });
    await o2.kulis.baslat();
    await o2.besle(EDITOR, 1);
    assert.equal(o2.kayitlar().some((k) => k.tip === "pc_hal" && k.hal !== "izlendi"), false);
    assert.deepEqual(o2.gunluk.bul("bosluk", "uyari").map((g) => g.alanlar?.["siniflandi"]), [false]);
  });

  it("kullanıcının kapattığı aralık sonradan sınıflanmaz", async () => {
    const o = ortam({ ayar: ACIK });
    await o.kulis.baslat();
    await o.besle(EDITOR, 4);
    await o.kulis.ayarla({ pc: { acik: false, basliklar: true } });
    await o.ilerlet(3 * SA);
    await o.kulis.ayarla({ pc: { acik: true, basliklar: true } });
    await o.besle(EDITOR, 2);
    assert.equal(o.olayGunlugu.sorgular.length, 0);
  });

  it("servis çökmüşken anahtar kapatıldıysa denetim noktası durum dosyasında kalmaz: günlüğe geçer, durum boşalır", async () => {
    const VIDEO: Partial<KulisOrnek> = { exe: "chrome.exe", baslik: "Ozel Belgesel - YouTube - Google Chrome" };
    const o = ortam({ ayar: ACIK });
    await o.kulis.baslat();
    await o.besle(VIDEO, 12);
    await o.ilerlet(DK);
    assert.ok((o.disk.dosyalar.get("durum.json") as string).includes("Ozel Belgesel"));

    // Servis öldürüldü; kullanıcı anahtarı servis kapalıyken kapattı; servis sonra açıldı.
    o.disk.dosyalar.set("ayar.json", KAPALI);
    const o2 = ortam({ disk: o.disk, baslangicMs: T0 + SA });
    await o2.kulis.baslat();
    assert.equal(o2.yoklayici.surecler.length, 0);
    assert.equal((o.disk.dosyalar.get("durum.json") as string).includes("Ozel Belgesel"), false);
    assert.deepEqual(o2.durum()?.pc, { calisiyor: false, son_ornek_ms: null, acik: [] });
    // Açıkken toplanan kısım kaybolmadı: ömür kurallarına bağlı günlük kaydı oldu.
    assert.deepEqual(o2.kayitlar().map((k) => [k.sira, k.tip, (k as KulisKayit).bas_ms - T0, (k as KulisKayit).bit_ms - T0]), [
      [1, "pc_dilim", 5 * SN, 60 * SN],
      [2, "pc_hal", 5 * SN, 60 * SN],
    ]);
    // Kapalı kalınan aralık, yeniden açılınca sınıflanmaz.
    await o2.kulis.ayarla({ pc: { acik: true, basliklar: true } });
    await o2.besle(EDITOR, 2);
    assert.equal(o2.olayGunlugu.sorgular.length, 0);
    assert.equal(o2.kayitlar().length, 2);
  });

  it("olağan kapanıştan sonra anahtar kapatıldıysa son nabız da tutulmaz", async () => {
    const o = ortam({ ayar: ACIK });
    await o.kulis.baslat();
    await o.besle(EDITOR, 4);
    await o.kulis.kapat();
    assert.equal(o.durum()?.pc.son_ornek_ms, T0 + 20 * SN);
    o.disk.dosyalar.set("ayar.json", KAPALI);
    const o2 = ortam({ disk: o.disk, baslangicMs: T0 + SA });
    await o2.kulis.baslat();
    assert.deepEqual(o2.durum()?.pc, { calisiyor: false, son_ornek_ms: null, acik: [] });
  });

  it("kapalıyken de geçici dosya artıkları süpürülür; başka dosya oluşmaz", async () => {
    const o = ortam({ ayar: KAPALI });
    o.disk.dosyalar.set("durum.json.4242.7.tmp", "GIZLI");
    o.disk.dosyalar.set("gunluk/2031-03-01.jsonl.4242.8.tmp", "GIZLI");
    await o.kulis.baslat();
    await o.ilerlet(DK);
    assert.deepEqual([...o.disk.dosyalar.keys()], ["ayar.json"]);
    assert.deepEqual(o.gunluk.bul("artik_supuruldu").map((g) => g.alanlar), [{ adet: 2 }]);
  });

  it("durum dosyası bozulursa toplanan kayıtlar kaybolmaz; servis günlüğüne yalnız sayı düşer", async () => {
    const o = ortam({ ayar: ACIK });
    await o.kulis.baslat();
    await o.besle(EDITOR, 3);
    await o.besle(TERMINAL, 3);
    await o.kulis.kapat();
    const onceki = o.kayitlar();
    assert.ok(onceki.length >= 3);
    o.disk.dosyalar.set("durum.json", "\0".repeat(200));
    const o2 = ortam({ disk: o.disk, baslangicMs: T0 + SA });
    await o2.kulis.baslat();
    assert.deepEqual(o2.kayitlar(), onceki);
    assert.equal(o2.durum()?.sira, onceki.length);
    assert.deepEqual(o2.gunluk.bul("gunluk_yeniden_kuruldu").map((g) => g.alanlar), [{ gun_dosyasi: 1, sira: onceki.length }]);
    await o2.besle(EDITOR, 2);
    await o2.kulis.kapat();
    assert.deepEqual(o2.kayitlar().map((k) => k.sira), Array.from({ length: o2.kayitlar().length }, (_, i) => i + 1));
  });

  it("durum dosyası yokken de ömür kuralı işler: 60 günü dolan gün dosyası kapalıyken silinir", async () => {
    const o = ortam({ ayar: KAPALI });
    const eski: KulisKayit = { tip: "pc_hal", bas_ms: T0 - 70 * 24 * SA, bit_ms: T0 - 70 * 24 * SA + DK, hal: "izlendi" };
    o.disk.dosyalar.set("gunluk/2030-12-24.jsonl", `${JSON.stringify({ sira: 1, ...eski })}\n`);
    await o.kulis.baslat();
    await o.ilerlet(DK);
    assert.deepEqual(o.kayitlar(), []);
    assert.equal(o.disk.dosyalar.has("gunluk/2030-12-24.jsonl"), false);
  });

  it("kapalıyken günlük elle silindiyse yeniden açılış eski dizini ve sayacı taşımaz", async () => {
    const o = ortam({ ayar: ACIK });
    await o.kulis.baslat();
    await o.besle(EDITOR, 3);
    await o.besle(TERMINAL, 3);
    await o.kulis.ayarla({ pc: { acik: false, basliklar: true } });
    const eskiKimlik = o.durum()?.gunluk_id;
    assert.ok(o.kayitlar().length > 0);
    // Kullanıcı `pc kapat` iletisindeki yolu izledi.
    for (const ad of [...o.disk.dosyalar.keys()]) if (ad !== "ayar.json") o.disk.dosyalar.delete(ad);
    for (let i = 0; i < 61; i++) await o.ilerlet(DK);
    assert.deepEqual([...o.disk.dosyalar.keys()], ["ayar.json"]);
    await o.kulis.ayarla({ pc: { acik: true, basliklar: true } });
    assert.deepEqual(o.durum()?.dosyalar, {});
    assert.equal(o.durum()?.sira, 0);
    assert.notEqual(o.durum()?.gunluk_id, eskiKimlik);
  });

  it("ömür temizliği saatte bir koşar", async () => {
    const o = ortam({ ayar: ACIK });
    await o.kulis.baslat();
    await o.besle(EDITOR, 3);
    await o.besle(TERMINAL, 3);
    assert.equal(o.dilimler().length, 1);
    // Telefon teslim aldı (K4'ün işi); burada durum dosyasına elle işlenir, servis yeniden açılır.
    await o.kulis.kapat();
    const d = JSON.parse(o.disk.dosyalar.get("durum.json") as string) as { teslim: unknown[]; sira: number };
    d.teslim = [{ sira: d.sira, an_ms: T0 }];
    o.disk.dosyalar.set("durum.json", JSON.stringify(d));
    const o2 = ortam({ disk: o.disk, baslangicMs: T0 + 7 * 24 * SA });
    await o2.kulis.baslat();
    assert.ok(o2.kayitlar().length > 0);
    await o2.ilerlet(DK);
    assert.deepEqual(o2.kayitlar(), []);
    assert.equal(o2.gunluk.bul("temizlendi").length, 1);
  });
});

// Gözden geçirme bulguları 1, 2 ve 4 (K3 son düzeltmeler).
describe("kulis: elle silme koşulu, dosya kilidi, ekleme hatası", () => {
  // `eren kulis` yönergesi: "Yoklayıcı satırı çalışmıyor olana dek bekle" (durum.json `pc.calisiyor: false`).
  // Servisin sırası doluyken kapatma bir dakikadan uzun sürer; koşul sağlanmadan silinen veri geri gelirdi.
  it("anahtar kapatıldıktan sonra durum 'çalışmıyor' dediyse son dilim yazılmıştır; o andan sonra silinen günlük geri gelmez", async () => {
    const o = ortam({ ayar: ACIK });
    await o.kulis.baslat();
    await o.besle({ exe: "vlc.exe", baslik: "Gizli Film.mkv - VLC media player" }, 4);
    // Disk takılı: uygulama değişince yazılan dilim sırayı tutar.
    let birak: () => void = () => undefined;
    o.disk.askida = new Promise((coz) => {
      birak = coz;
    });
    await o.besle(EDITOR, 4);
    o.disk.dosyalar.set("ayar.json", KAPALI);
    // Bir dakikadan fazla geçti; kapatma hâlâ sırada. Durum "çalışmıyor" demiyor: yönerge beklemeyi söyler.
    await o.ilerlet(DK);
    await o.ilerlet(30 * SN);
    assert.equal(o.durum()?.pc.calisiyor, true);
    o.disk.askida = null;
    birak();
    await bosalt();
    // Koşul sağlandı: son açık dilim günlükte, durum dosyasında PC izi yok.
    assert.deepEqual(o.durum()?.pc, { calisiyor: false, son_ornek_ms: null, acik: [] });
    assert.ok(o.dilimler().some((k) => k.uyg === "Code.exe"));
    assert.ok(o.dilimler().some((k) => k.uyg === "vlc.exe"));
    // Kullanıcı yönergedeki sırayla siler; servis saatlerce çalışır (dakikalık okuma, saatlik temizlik).
    for (const ad of [...o.disk.dosyalar.keys()]) if (ad.startsWith("gunluk/")) o.disk.dosyalar.delete(ad);
    o.disk.dosyalar.delete("durum.json");
    const once = o.disk.yazilanlar.length;
    for (let i = 0; i < 130; i++) await o.ilerlet(DK);
    assert.deepEqual([...o.disk.dosyalar.keys()], ["ayar.json"]);
    assert.equal(o.disk.yazilanlar.length, once);
  });

  it("silinemeyen geçici dosya PC gözlemini başlatmayı engellemez; kilit kalkınca süpürülür", async () => {
    const o = ortam({ ayar: ACIK });
    o.disk.dosyalar.set("gunluk/2031-03-01.jsonl.4242.8.tmp", "GIZLI");
    o.disk.silinemeyen.add("gunluk/2031-03-01.jsonl.4242.8.tmp");
    await o.kulis.baslat();
    assert.equal(o.yoklayici.calisanSayisi(), 1);
    assert.equal(o.durum()?.pc.calisiyor, true);
    assert.deepEqual(o.gunluk.bul("baslatma_hatasi"), []);
    // Saatlik süpürme kilitliyken atmaz (ömür temizliği de koşar), kilit kalkınca siler.
    await o.ilerlet(DK);
    assert.deepEqual(o.gunluk.bul("dakikalik_hatasi"), []);
    assert.equal(o.disk.dosyalar.has("gunluk/2031-03-01.jsonl.4242.8.tmp"), true);
    o.disk.silinemeyen.clear();
    for (let i = 0; i < 60; i++) await o.ilerlet(DK);
    assert.equal(o.disk.dosyalar.has("gunluk/2031-03-01.jsonl.4242.8.tmp"), false);
  });

  it("günlüğe ekleme baytlar indikten sonra hata verirse sonraki dilim aynı sırayı almaz", async () => {
    const o = ortam({ ayar: ACIK });
    await o.kulis.baslat();
    await o.besle(EDITOR, 3);
    o.disk.eklemeSonrasiHata = { hata: Object.assign(new Error("EIO"), { code: "EIO" }) };
    await o.besle(TERMINAL, 3);
    await o.besle(EDITOR, 3);
    await o.kulis.kapat();
    const siralar = o.kayitlar().map((k) => k.sira);
    assert.ok(siralar.length >= 3);
    assert.equal(new Set(siralar).size, siralar.length);
    assert.deepEqual(o.gunluk.bul("ornek_hatasi").map((g) => g.alanlar), [{ hata_turu: "EIO" }]);
  });
});
