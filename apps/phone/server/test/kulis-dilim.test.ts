import assert from "node:assert/strict";
import { describe, it } from "node:test";
import { dilimMakinesiKur, VARSAYILAN_DILIM_AYARI } from "../src/kulis-dilim.ts";
import type { DilimMakinesi } from "../src/kulis-dilim.ts";
import type { KulisKayit, KulisKurallari, KulisOrnek, PcDilimKaydi, PcHalKaydi, ZamanAraligi } from "../src/kulis-tipler.ts";
import { ornek } from "./kulis-sahte.ts";

const K: KulisKurallari = { basliklar: true, projeler: [] };
const T0 = 1_800_000_000_000;
const SN = 1000;
const DK = 60 * SN;
const SA = 60 * DK;

const EDITOR = ornek({ exe: "Code.exe", baslik: "a.ts - depo - Visual Studio Code" });
const TERMINAL = ornek({ exe: "WindowsTerminal.exe", baslik: "kabuk" });
const VIDEO = ornek({ exe: "chrome.exe", baslik: "Bir Belgesel - YouTube - Google Chrome" });
const OYUN = ornek({ exe: "oyun.exe", yol: "D:\\Kitaplik\\steamapps\\common\\Ornek Oyun\\oyun.exe" });

/** Makineyi sürer, çıkan bütün kayıtları ve boşlukları biriktirir. */
function surucu(m: DilimMakinesi = dilimMakinesiKur()) {
  const kayitlar: KulisKayit[] = [];
  const bosluklar: ZamanAraligi[] = [];
  const ver = (t: number, o: KulisOrnek): void => {
    const s = m.ornek(t, o, K);
    kayitlar.push(...s.kayitlar);
    if (s.bosluk !== null) bosluklar.push(s.bosluk);
  };
  return {
    m,
    kayitlar,
    bosluklar,
    ver,
    /** `bas`'tan `bit`'e (dahil) 5 saniyede bir aynı örnek; `bosta` verilirse girdi o andan beri yok. */
    surdur(bas: number, bit: number, o: KulisOrnek, sonGirdi?: number): void {
      for (let t = bas; t <= bit; t += 5 * SN) ver(t, sonGirdi === undefined ? o : { ...o, bostaMs: Math.max(0, t - sonGirdi) });
    },
    kapat(): void {
      kayitlar.push(...m.kapat());
    },
    dilimler: (): PcDilimKaydi[] => kayitlar.filter((k): k is PcDilimKaydi => k.tip === "pc_dilim"),
    haller: (): PcHalKaydi[] => kayitlar.filter((k): k is PcHalKaydi => k.tip === "pc_hal"),
  };
}

const araliklar = (l: readonly { bas_ms: number; bit_ms: number }[]): [number, number][] => l.map((k) => [k.bas_ms - T0, k.bit_ms - T0]);

describe("kulis-dilim: dilimleme", () => {
  it("aynı uygulamanın ardışık örnekleri tek dilimdir; uygulama değişince dilim o an biter", () => {
    const s = surucu();
    s.surdur(T0, T0 + 60 * SN, EDITOR);
    s.surdur(T0 + 65 * SN, T0 + 120 * SN, TERMINAL);
    s.kapat();
    assert.deepEqual(
      s.dilimler().map((d) => [d.uyg, d.bas_ms - T0, d.bit_ms - T0]),
      [
        ["Code.exe", 0, 65 * SN],
        ["WindowsTerminal.exe", 65 * SN, 120 * SN],
      ],
    );
    assert.deepEqual(s.haller(), [{ tip: "pc_hal", bas_ms: T0, bit_ms: T0 + 120 * SN, hal: "izlendi" }]);
  });

  it("başlık değişse de kimlik aynıysa dilim bölünmez (terminal başlığı her örnekte değişebilir)", () => {
    const s = surucu();
    for (let i = 0; i <= 12; i++) s.ver(T0 + i * 5 * SN, { ...TERMINAL, baslik: `iş ${i}` });
    s.kapat();
    assert.deepEqual(araliklar(s.dilimler()), [[0, 60 * SN]]);
  });

  it("medya başlığı değişince yeni dilim başlar", () => {
    const s = surucu();
    s.surdur(T0, T0 + 30 * SN, VIDEO);
    s.surdur(T0 + 35 * SN, T0 + 60 * SN, { ...VIDEO, baslik: "Başka Video - YouTube - Google Chrome" });
    s.kapat();
    assert.deepEqual(
      s.dilimler().map((d) => d.baslik),
      ["Bir Belgesel", "Başka Video"],
    );
  });

  it("kayıtta yalnız türetilmiş alanlar vardır", () => {
    const s = surucu();
    s.surdur(T0, T0 + 30 * SN, EDITOR);
    s.kapat();
    assert.deepEqual(Object.keys(s.dilimler()[0] as object).sort(), ["ad", "bas_ms", "bit_ms", "tip", "tur", "uyg"]);
  });

  it("öndeki pencere yokken dilim üretilmez, izleme sürer", () => {
    const s = surucu();
    s.surdur(T0, T0 + 30 * SN, EDITOR);
    s.surdur(T0 + 35 * SN, T0 + 60 * SN, ornek({ pencere: false, exe: "", kilit: false }));
    s.kapat();
    assert.deepEqual(araliklar(s.dilimler()), [[0, 35 * SN]]);
    assert.deepEqual(s.haller().map((h) => [h.hal, h.bas_ms - T0, h.bit_ms - T0]), [["izlendi", 0, 60 * SN]]);
  });
});

describe("kulis-dilim: boşta kesme (§4.3)", () => {
  it("girdi 3 dakikadır yoksa dilim son girdi anında biter", () => {
    const s = surucu();
    s.surdur(T0, T0 + 60 * SN, EDITOR); // etkin
    s.surdur(T0 + 65 * SN, T0 + 10 * DK, EDITOR, T0 + 62 * SN); // son girdi 62. saniyede
    s.kapat();
    assert.deepEqual(araliklar(s.dilimler()), [[0, 62 * SN]]);
    // Boşta geçen süre de izlenmiştir: "PC kullanılmıyordu" denebilir.
    assert.deepEqual(s.haller().map((h) => [h.hal, h.bit_ms - h.bas_ms]), [["izlendi", 10 * DK]]);
  });

  it("3 dakikanın altındaki duraklama dilimi bölmez", () => {
    const s = surucu();
    s.surdur(T0, T0 + 60 * SN, EDITOR);
    s.surdur(T0 + 65 * SN, T0 + 4 * DK - 10 * SN, EDITOR, T0 + 62 * SN); // en çok 2 dk 48 sn boşta
    s.surdur(T0 + 4 * DK - 5 * SN, T0 + 5 * DK, EDITOR);
    s.kapat();
    assert.deepEqual(araliklar(s.dilimler()), [[0, 5 * DK]]);
  });

  it("boştan dönüşte yeni dilim dönüş anında başlar", () => {
    const s = surucu();
    s.surdur(T0, T0 + 30 * SN, EDITOR);
    s.surdur(T0 + 35 * SN, T0 + 10 * DK, EDITOR, T0 + 30 * SN);
    // Kullanıcı 10 dk 3. saniyede döndü; örnek 10 dk 5. saniyede.
    s.surdur(T0 + 10 * DK + 5 * SN, T0 + 11 * DK, EDITOR, T0 + 10 * DK + 3 * SN);
    s.kapat();
    assert.deepEqual(araliklar(s.dilimler()), [
      [0, 30 * SN],
      [10 * DK + 3 * SN, 11 * DK],
    ]);
  });

  it("video, müzik ve oyunda boşta kesmesi yoktur", () => {
    for (const o of [VIDEO, ornek({ exe: "Spotify.exe", baslik: "Spotify" }), OYUN]) {
      const s = surucu();
      s.surdur(T0, T0 + 40 * DK, o, T0);
      s.kapat();
      const d = s.dilimler();
      assert.equal(d[0]?.bas_ms, T0, o.exe);
      assert.equal(d[d.length - 1]?.bit_ms, T0 + 40 * DK, o.exe);
      assert.equal(d.reduce((n, k) => n + k.bit_ms - k.bas_ms, 0), 40 * DK, o.exe);
    }
  });

  it("kesmesiz dilim 6 saat girdisizlikte biter", () => {
    const m = dilimMakinesiKur();
    const s = surucu(m);
    s.surdur(T0, T0 + 6 * SA + 10 * DK, OYUN, T0 + 10 * SN);
    s.kapat();
    const d = s.dilimler();
    assert.equal(d[0]?.bas_ms, T0);
    assert.equal(d[d.length - 1]?.bit_ms, T0 + 10 * SN + 6 * SA);
    assert.equal(d.reduce((n, k) => n + k.bit_ms - k.bas_ms, 0), 6 * SA + 10 * SN);
  });

  it("boşta süre okunamıyorsa kesme uygulanmaz", () => {
    const s = surucu();
    s.surdur(T0, T0 + 10 * DK, { ...EDITOR, bostaMs: null });
    s.kapat();
    assert.deepEqual(araliklar(s.dilimler()), [[0, 10 * DK]]);
  });
});

describe("kulis-dilim: kilit (§5.1)", () => {
  it("oturum kilitlenince dilim biter, hâl kilitliye döner; açılınca izleme sürer", () => {
    const s = surucu();
    s.surdur(T0, T0 + 60 * SN, VIDEO, T0);
    s.surdur(T0 + 65 * SN, T0 + 5 * DK, ornek({ exe: "LockApp.exe", kilit: true }));
    s.surdur(T0 + 5 * DK + 5 * SN, T0 + 6 * DK, EDITOR);
    s.kapat();
    assert.deepEqual(
      s.dilimler().map((d) => [d.uyg, d.bas_ms - T0, d.bit_ms - T0]),
      [
        ["chrome.exe", 0, 65 * SN],
        ["Code.exe", 5 * DK + 5 * SN, 6 * DK],
      ],
    );
    assert.deepEqual(
      s.haller().map((h) => [h.hal, h.bas_ms - T0, h.bit_ms - T0]),
      [
        ["izlendi", 0, 65 * SN],
        ["kilitli", 65 * SN, 5 * DK + 5 * SN],
        ["izlendi", 5 * DK + 5 * SN, 6 * DK],
      ],
    );
  });

  it("kilit bilgisi okunamasa da öndeki süreç kilit ekranıysa kilitlidir", () => {
    const s = surucu();
    s.surdur(T0, T0 + 30 * SN, ornek({ exe: "LockApp.exe", kilit: null }));
    s.kapat();
    assert.deepEqual(s.dilimler(), []);
    assert.deepEqual(s.haller().map((h) => h.hal), ["kilitli"]);
  });

  it("kilit bilgisi yokken öndeki pencere 10 saniyedir yoksa kilitli sayılır", () => {
    const s = surucu();
    s.surdur(T0, T0 + 20 * SN, EDITOR);
    s.surdur(T0 + 25 * SN, T0 + 60 * SN, ornek({ pencere: false, exe: "", kilit: null }));
    s.kapat();
    // 25. ve 30. saniyede henüz 10 sn dolmadı; 35. saniyede kilitli.
    assert.deepEqual(
      s.haller().map((h) => [h.hal, h.bas_ms - T0, h.bit_ms - T0]),
      [
        ["izlendi", 0, 35 * SN],
        ["kilitli", 35 * SN, 60 * SN],
      ],
    );
  });

  it("oturum açık okunuyorsa penceresizlik kilit sayılmaz (ör. yetki onayı ekranı)", () => {
    const s = surucu();
    s.surdur(T0, T0 + 60 * SN, ornek({ pencere: false, exe: "", kilit: false }));
    s.kapat();
    assert.deepEqual(s.haller().map((h) => h.hal), ["izlendi"]);
  });
});

describe("kulis-dilim: nabız boşluğu (§5.1)", () => {
  it("90 saniyeden uzun kesintide her şey son örnek anında kapanır ve boşluk bildirilir", () => {
    const s = surucu();
    s.surdur(T0, T0 + 60 * SN, EDITOR);
    s.surdur(T0 + 2 * SA, T0 + 2 * SA + 30 * SN, EDITOR);
    s.kapat();
    assert.deepEqual(s.bosluklar, [{ bas: T0 + 60 * SN, bit: T0 + 2 * SA }]);
    assert.deepEqual(araliklar(s.dilimler()), [
      [0, 60 * SN],
      [2 * SA, 2 * SA + 30 * SN],
    ]);
    assert.deepEqual(araliklar(s.haller()), [
      [0, 60 * SN],
      [2 * SA, 2 * SA + 30 * SN],
    ]);
  });

  it("90 saniyeye kadar gecikme boşluk değildir", () => {
    const s = surucu();
    s.surdur(T0, T0 + 30 * SN, EDITOR);
    s.surdur(T0 + 30 * SN + 90 * SN, T0 + 3 * DK, EDITOR);
    s.kapat();
    assert.deepEqual(s.bosluklar, []);
    assert.deepEqual(araliklar(s.dilimler()), [[0, 3 * DK]]);
  });

  it("önceki çalışmanın son örnek anı verilirse ilk örnek boşluğu bildirir", () => {
    const s = surucu(dilimMakinesiKur(VARSAYILAN_DILIM_AYARI, T0 - 8 * SA));
    s.ver(T0, EDITOR);
    assert.deepEqual(s.bosluklar, [{ bas: T0 - 8 * SA, bit: T0 }]);
    assert.deepEqual(s.kayitlar, []);
  });

  it("saatin küçük geri adımı akışı bölmez; büyük geri adım her şeyi kapatır", () => {
    const s = surucu();
    s.surdur(T0, T0 + 30 * SN, EDITOR);
    s.ver(T0 + 28 * SN, EDITOR); // 2 sn geri
    s.surdur(T0 + 35 * SN, T0 + 60 * SN, EDITOR);
    assert.deepEqual(s.kayitlar, []);
    s.ver(T0 - SA, EDITOR); // saat bir saat geri alındı
    assert.deepEqual(araliklar(s.dilimler()), [[0, 60 * SN]]);
    assert.deepEqual(s.bosluklar, []);
  });
});

describe("kulis-dilim: kesme ve denetim noktası (§5.2)", () => {
  it("açık dilim ve hâl en çok 15 dakikada bir kesilir; parçalar bitişiktir", () => {
    const s = surucu();
    s.surdur(T0, T0 + 40 * DK, EDITOR);
    assert.deepEqual(araliklar(s.dilimler()), [
      [0, 15 * DK],
      [15 * DK, 30 * DK],
    ]);
    assert.deepEqual(araliklar(s.haller()), [
      [0, 15 * DK],
      [15 * DK, 30 * DK],
    ]);
    s.kapat();
    assert.deepEqual(araliklar(s.dilimler()).at(-1), [30 * DK, 40 * DK]);
  });

  it("kesme anında girdi bir süredir yoksa parça son girdi anında biter, kalanı açık kalır", () => {
    const s = surucu();
    s.surdur(T0, T0 + 14 * DK, EDITOR);
    s.surdur(T0 + 14 * DK + 5 * SN, T0 + 15 * DK, EDITOR, T0 + 14 * DK); // 1 dk boşta, eşiğin altında
    assert.deepEqual(araliklar(s.dilimler()), [[0, 14 * DK]]);
    // Kullanıcı dönmezse kalan parça sıfır sürelidir ve yazılmaz.
    s.surdur(T0 + 15 * DK + 5 * SN, T0 + 20 * DK, EDITOR, T0 + 14 * DK);
    s.kapat();
    assert.deepEqual(araliklar(s.dilimler()), [[0, 14 * DK]]);
  });

  it("denetim noktası kapatılsaydı yazılacak kayıtlardır ve durumu değiştirmez", () => {
    const s = surucu();
    s.surdur(T0, T0 + 60 * SN, EDITOR);
    const nokta = s.m.acikKayitlar();
    assert.deepEqual(nokta, s.m.acikKayitlar());
    assert.deepEqual(
      nokta.map((k) => [k.tip, k.bas_ms - T0, k.bit_ms - T0]),
      [
        ["pc_dilim", 0, 60 * SN],
        ["pc_hal", 0, 60 * SN],
      ],
    );
    assert.equal(s.m.sonOrnekMs(), T0 + 60 * SN);
    s.kapat();
    assert.deepEqual(s.kayitlar, nokta);
    assert.deepEqual(s.m.kapat(), []);
    assert.deepEqual(s.m.acikKayitlar(), []);
  });

  it("hiçbir kayıt sıfır ya da eksi süreli değildir ve dilimler çakışmaz", () => {
    const s = surucu();
    const sira: readonly KulisOrnek[] = [EDITOR, TERMINAL, VIDEO, ornek({ pencere: false, exe: "", kilit: false }), ornek({ exe: "LockApp.exe", kilit: true }), OYUN];
    let t = T0;
    for (let i = 0; i < 600; i++) {
      const o = sira[(i * 7 + Math.floor(i / 13)) % sira.length] as KulisOrnek;
      t += i % 97 === 96 ? 20 * DK : 5 * SN;
      s.ver(t, { ...o, bostaMs: i % 50 > 40 ? 4 * DK : (i % 5) * SN });
    }
    s.kapat();
    for (const k of s.kayitlar) assert.ok(k.bit_ms > k.bas_ms, JSON.stringify(k));
    for (const liste of [s.dilimler(), s.haller()]) {
      const sirali = [...liste].sort((a, b) => a.bas_ms - b.bas_ms);
      for (let i = 1; i < sirali.length; i++) {
        assert.ok((sirali[i] as { bas_ms: number }).bas_ms >= (sirali[i - 1] as { bit_ms: number }).bit_ms, `çakışma: ${i}`);
      }
    }
  });
});
