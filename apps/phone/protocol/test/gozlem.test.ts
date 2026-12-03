/**
 * `/gozlem` sözleşmesi (Kulis K4; `docs/GOZLEM.md`, KULIS-KAYNAKLAR.md §5.3). Vektörler `vektorler/gozlem-mesaj.json`:
 * Kotlin istemcisi aynı dosyayı kendi çözücüsüyle sınar. Mahremiyet değişmezi (§3.4 a): yukarı çerçevelerin
 * hiçbiri serbest metin ya da gözlem verisi taşıyamaz; aşağıdaki "yukarı şema" testleri bunu şemanın yapısından
 * sabitler.
 */
import assert from "node:assert/strict";
import { createPublicKey, verify } from "node:crypto";
import { readFileSync } from "node:fs";
import { describe, it } from "node:test";
import type { z } from "zod";
import {
  ajandaKimlikImzaMetni,
  GOZLEM_AZAMI_CERCEVE,
  GOZLEM_IMZA_ONEKI,
  GOZLEM_KANAL_HATALARI,
  GOZLEM_KAYIT_TIPLERI,
  GOZLEM_SINIRLARI,
  GOZLEM_ALAN_DESENI,
  GOZLEM_CERCEVE_SEMALARI,
  GOZLEM_SURUM_KAYIT_TIPLERI,
  GOZLEM_SURUMLERI,
  GOZLEM_SURUMU,
  GOZLEM_YUKARI_SEMALARI,
  gozlemAsagiCoz,
  GozlemGunlukId,
  GozlemKaydi,
  gozlemKaydiAnahtari,
  gozlemKaydiKaynagi,
  gozlemKapsamdaMi,
  gozlemKimlikImzaMetni,
  GozlemSira,
  GozlemYukari,
  gozlemYukariCoz,
  GozlemYukariKaynagi,
  HATA_KODLARI,
  Imza,
  kimlikImzaMetni,
  Nonce,
  OpakId,
} from "../src/index.ts";
import type { GozlemSurumNo, ImzaRolu } from "../src/index.ts";

/** `baglanti`: çözücüye verilen sabitlenmiş bağlantı sürümü; yoksa ilk çerçeve gibi bütün sürümler. */
type Oge = { ad: string; ham: string; gecerli: boolean; tur?: string; kod?: string; baglanti?: GozlemSurumNo };
interface Dosya {
  surum: number;
  surumler: number[];
  asagi: Oge[];
  yukari: Oge[];
  imza: {
    metinler: { girdi: { rol: ImzaRolu; device_id: string; client_nonce: string; server_nonce: string }; metin: string }[];
    ornek: { acik_anahtar: string; metin: string; imza: string };
  };
  kayit_anahtari: { kayit: unknown; anahtar: string }[];
}

const dosya = JSON.parse(readFileSync(new URL("../vektorler/gozlem-mesaj.json", import.meta.url), "utf8")) as Dosya;

const dene = (yon: Oge[], coz: (ham: string, baglanti?: GozlemSurumNo) => { ok: boolean; mesaj?: { type: string }; kod?: string }): void => {
  assert.ok(yon.length > 0);
  for (const o of yon) {
    const s = coz(o.ham, o.baglanti);
    if (o.gecerli) {
      assert.equal(s.ok, true, o.ad);
      assert.equal(s.mesaj?.type, o.tur, o.ad);
    } else {
      assert.equal(s.ok, false, o.ad);
      assert.equal(s.kod, o.kod, o.ad);
    }
  }
};

describe("gözlem vektörleri", () => {
  it("sürüm en yenisi, sürüm kümesi servisinkiyle aynı, adlar yön içinde tekil", () => {
    assert.equal(dosya.surum, GOZLEM_SURUMU);
    assert.deepEqual(dosya.surumler, [...GOZLEM_SURUMLERI]);
    for (const yon of [dosya.asagi, dosya.yukari]) assert.equal(new Set(yon.map((o) => o.ad)).size, yon.length);
  });

  it("aşağı yön çözücüyle aynı sonucu verir", () => dene(dosya.asagi, gozlemAsagiCoz));
  it("yukarı yön çözücüyle aynı sonucu verir", () => dene(dosya.yukari, gozlemYukariCoz));

  it("her mesaj türünden ve her kayıt tipinden geçerli örnek var", () => {
    const asagi = new Set(dosya.asagi.filter((o) => o.gecerli).map((o) => o.tur));
    for (const t of ["auth_challenge", "welcome", "parca", "tamam", "error"]) assert.ok(asagi.has(t), t);
    const yukari = new Set(dosya.yukari.filter((o) => o.gecerli).map((o) => o.tur));
    assert.deepEqual([...yukari].sort(), Object.keys(GOZLEM_YUKARI_SEMALARI).sort());
    const tipler = new Set<string>();
    for (const o of dosya.asagi.filter((x) => x.gecerli && x.tur === "parca")) {
      for (const k of (JSON.parse(o.ham) as { kayitlar: { tip: string }[] }).kayitlar) tipler.add(k.tip);
    }
    assert.deepEqual([...tipler].sort(), [...GOZLEM_KAYIT_TIPLERI].sort());
  });

  it("imza metni vektörü ve gerçek P-256 imzası", () => {
    for (const { girdi, metin } of dosya.imza.metinler) assert.equal(gozlemKimlikImzaMetni(girdi), metin);
    const { acik_anahtar, metin, imza } = dosya.imza.ornek;
    const anahtar = createPublicKey({ key: Buffer.from(acik_anahtar, "base64"), format: "der", type: "spki" });
    assert.equal(verify("sha256", Buffer.from(metin, "utf8"), anahtar, Buffer.from(imza, "base64")), true);
    assert.equal(verify("sha256", Buffer.from(`${metin}x`, "utf8"), anahtar, Buffer.from(imza, "base64")), false);
  });

  it("kayıt anahtarı vektörü", () => {
    for (const { kayit, anahtar } of dosya.kayit_anahtari) assert.equal(gozlemKaydiAnahtari(GozlemKaydi.parse(kayit)), anahtar);
  });
});

describe("gözlem kimliği ve kapsam", () => {
  const g = { device_id: "aj-1", client_nonce: "A".repeat(32), server_nonce: "B".repeat(32) };

  it("imza metni öteki kanallarınkinden ayrıdır, rol metne girer", () => {
    const tel = gozlemKimlikImzaMetni({ rol: "telefon", ...g });
    assert.ok(tel.startsWith(`${GOZLEM_IMZA_ONEKI}\ntelefon\nkanal:gozlem\nkapsam:ajanda\n`));
    assert.notEqual(tel, gozlemKimlikImzaMetni({ rol: "pc", ...g }));
    assert.notEqual(tel, ajandaKimlikImzaMetni({ rol: "telefon", ...g }));
    assert.notEqual(tel, kimlikImzaMetni({ rol: "telefon", kanal: "sohbet", ...g }));
    assert.notEqual(tel, kimlikImzaMetni({ rol: "telefon", kanal: "cihaz", ...g }));
  });

  it("yalnız ajanda kapsamı açar", () => {
    assert.equal(gozlemKapsamdaMi("ajanda"), true);
    assert.equal(gozlemKapsamdaMi("sohbet"), false);
  });

  it("hata kümesi HATA_KODLARI'nın altkümesi; eşleştirme kodu yok", () => {
    for (const k of GOZLEM_KANAL_HATALARI) assert.ok((HATA_KODLARI as readonly string[]).includes(k), k);
    assert.ok(!(GOZLEM_KANAL_HATALARI as readonly string[]).includes("eslestirme_kapali"));
  });

  it("çerçeve sınırları: en büyük parça aşağı sınırına sığar", () => {
    assert.ok(GOZLEM_SINIRLARI.PARCA_BAYT + 1024 < GOZLEM_AZAMI_CERCEVE.ASAGI);
    assert.ok(GOZLEM_AZAMI_CERCEVE.YUKARI < 16 * 1024);
  });

  it("kayıt kaynağı", () => {
    for (const o of dosya.asagi.filter((x) => x.gecerli && x.tur === "parca")) {
      for (const k of GozlemKaydi.array().parse((JSON.parse(o.ham) as { kayitlar: unknown[] }).kayitlar)) {
        const beklenen = "kaynak" in k ? k.kaynak : "pc";
        assert.equal(gozlemKaydiKaynagi(k), beklenen);
      }
    }
  });
});

// ---------------------------------------------------------------------------------------------
// §3.4 (a): yukarı çerçeveler veri taşıyamaz.
// ---------------------------------------------------------------------------------------------

type Sema = z.ZodType & { _zod: { def: { type: string; innerType?: Sema; shape?: Record<string, Sema>; catchall?: Sema } } };
const ic = (s: Sema): Sema => {
  let x = s;
  while (x._zod.def.type === "optional" || x._zod.def.type === "nullable") x = x._zod.def.innerType as Sema;
  return x;
};

/** Yukarıda izinli metin şemaları: hepsi sabit biçimli kimlik ya da kapalı liste. */
const IZINLI_METIN: ReadonlyMap<z.ZodType, string> = new Map<z.ZodType, string>([
  [OpakId, "cihaz kimliği"],
  [Nonce, "nonce"],
  [Imza, "imza"],
  [GozlemGunlukId, "günlük kimliği"],
  [GozlemYukariKaynagi, "kaynak (kapalı liste)"],
]);

describe("yukarı şema: serbest metin ve gözlem verisi taşıyamaz (§3.4 a)", () => {
  it("yukarı birleşimi tam olarak listelenen beş çerçevedir", () => {
    assert.equal(GozlemYukari.options.length, Object.keys(GOZLEM_YUKARI_SEMALARI).length);
    for (const s of Object.values(GOZLEM_YUKARI_SEMALARI)) assert.ok(GozlemYukari.options.includes(s as never));
  });

  it("her sürümün yukarı birleşimi tam olarak kendi listesidir", () => {
    for (const v of GOZLEM_SURUMLERI) {
      const t = GOZLEM_CERCEVE_SEMALARI[v];
      assert.equal(t.Yukari.options.length, Object.keys(t.yukariSemalari).length, `v${v}`);
      for (const s of Object.values(t.yukariSemalari)) assert.ok(t.Yukari.options.includes(s as never), `v${v}`);
    }
  });

  it("her alan kimlik, kapalı liste, mantıksal ya da tam sayıdır; dizi ve iç içe nesne yok; nesne katı (bütün sürümler)", () => {
    const ihlaller: string[] = [];
    const hepsi = GOZLEM_SURUMLERI.flatMap((v) => Object.entries(GOZLEM_CERCEVE_SEMALARI[v].yukariSemalari).map(([t, s]) => [`v${v}.${t}`, s] as const));
    for (const [tur, sema] of hepsi) {
      const def = (sema as unknown as Sema)._zod.def;
      if (def.catchall?._zod.def.type !== "never") ihlaller.push(`${tur}: katı değil`);
      for (const [alan, s] of Object.entries(def.shape ?? {})) {
        const x = ic(s);
        const t = x._zod.def.type;
        if (IZINLI_METIN.has(x) || t === "literal" || t === "boolean") continue;
        if (t === "number") {
          if (x.safeParse(1.5).success) ihlaller.push(`${tur}.${alan}: tam sayı değil`);
          continue;
        }
        ihlaller.push(`${tur}.${alan}: ${t}`);
      }
    }
    assert.deepEqual(ihlaller, []);
  });

  it("izinli metin şemaları gözlem verisine benzeyen metni reddeder", () => {
    // Cihaz kimliği eşleşmede PC'nin verdiği opak kimliktir (`OpakId`); servis onu yalnız eşleşmiş cihazlarla
    // karşılaştırır, saklamaz. Ad, başlık ve uygulama adı biçimindeki metin hiçbir yukarı alana sığmaz.
    for (const ornek of ["Visual Studio Code", "{baslik} - YouTube", "code.exe", "a b", "", "x".repeat(300)]) {
      for (const [s, ad] of IZINLI_METIN) assert.equal(s.safeParse(ornek).success, false, `${ad}: ${ornek}`);
    }
    // Kimlik ve kaynak dışındaki sayı alanı sıradır; metin olarak gelemez.
    assert.equal(GozlemSira.safeParse("41").success, false);
  });

  it("her geçerli yukarı çerçeveye eklenen alan (kayıt, metin, dizi) reddedilir", () => {
    const kayit = { tip: "pc_dilim", sira: 1, bas_ms: 1, bit_ms: 2, uyg: "x.exe", ad: "X", tur: "diger" };
    for (const o of dosya.yukari.filter((x) => x.gecerli)) {
      const m = JSON.parse(o.ham) as Record<string, unknown>;
      for (const [alan, deger] of [
        ["kayitlar", [kayit]],
        ["kayit", kayit],
        ["metin", "merhaba"],
        ["baslik", "{baslik}"],
        ["veri", { uyg: "x" }],
      ] as const) {
        const s = gozlemYukariCoz(JSON.stringify({ ...m, [alan]: deger }));
        assert.equal(s.ok, false, `${o.ad} + ${alan}`);
      }
    }
  });

  it("sürüm 2'nin yukarı eki yalnız `ayar.siteler` (mantıksal)", () => {
    const alanlar = (v: GozlemSurumNo) =>
      Object.fromEntries(Object.entries(GOZLEM_CERCEVE_SEMALARI[v].yukariSemalari).map(([t, s]) => [t, Object.keys((s as unknown as Sema)._zod.def.shape ?? {}).sort()]));
    const v1 = alanlar(1);
    const v2 = alanlar(2);
    assert.deepEqual({ ...v2, ayar: v2["ayar"]?.filter((a) => a !== "siteler") }, v1);
    assert.ok(v2["ayar"]?.includes("siteler"));
  });

  it("aşağı türleri (parca, tamam, welcome) yukarıda tanınmaz", () => {
    for (const o of dosya.asagi.filter((x) => x.gecerli)) {
      const s = gozlemYukariCoz(o.ham);
      assert.equal(s.ok, false, o.ad);
    }
  });
});

// ---------------------------------------------------------------------------------------------
// Z10 (sürüm 2): site ve arama kayıtları. Sayfa adresi ve başlığı kabloya sığmaz; eski sürüm onları görmez.
// ---------------------------------------------------------------------------------------------

describe("sürüm 2: pc_ziyaret ve pc_arama", () => {
  it("sürüm 1'in kayıt birleşimi değişmedi; yeni tipler yalnız sürüm 2'de", () => {
    assert.deepEqual([...GOZLEM_SURUM_KAYIT_TIPLERI[1]].sort(), ["commit", "kaynak_hali", "oturum", "pc_dilim", "pc_hal", "sayac"]);
    assert.deepEqual([...GOZLEM_SURUM_KAYIT_TIPLERI[2]].sort(), [...GOZLEM_KAYIT_TIPLERI].sort());
    const z = { tip: "pc_ziyaret", sira: 1, an_ms: 1, son_ms: 1, alan: "ornek.com", adet: 1 };
    assert.equal(GOZLEM_CERCEVE_SEMALARI[1].Kayit.safeParse(z).success, false);
    assert.equal(GOZLEM_CERCEVE_SEMALARI[2].Kayit.safeParse(z).success, true);
  });

  it("alan deseni: kayıt edilebilir alan; adres parçası, IP, tek etiket ve büyük harf tutmaz", () => {
    for (const iyi of ["ornek.com", "ornek.com.tr", "a-b.co", "xn--rnek-zoa.com", "ornek.xn--p1ai"]) assert.ok(GOZLEM_ALAN_DESENI.test(iyi), iyi);
    for (const kotu of [
      "ornek",
      "ornek.com/",
      "ornek.com/yol",
      "ornek.com?q=1",
      "ornek.com#x",
      "ornek.com:443",
      "kul@ornek.c",
      "https://ornek.com",
      "198.51.100.7",
      "[::1]",
      "-ornek.com",
      "ornek-.com",
      "ornek..com",
      ".ornek.com",
      "Ornek.com",
      "örnek.com",
      "ornek.com ",
      "a.b",
      `${"a".repeat(64)}.com`,
    ]) {
      assert.equal(GOZLEM_ALAN_DESENI.test(kotu), false, kotu);
    }
  });

  it("anahtar sırası: kayıt kimliği sıra dışı bütün alanlardır", () => {
    const k = GozlemKaydi.parse({ tip: "pc_arama", sira: 9, an_ms: 5, motor: "bing", sorgu: "{sorgu}" });
    assert.equal(gozlemKaydiAnahtari(k), '{"an_ms":5,"motor":"bing","sorgu":"{sorgu}","tip":"pc_arama"}');
    assert.equal(gozlemKaydiKaynagi(k), "pc");
  });
});
