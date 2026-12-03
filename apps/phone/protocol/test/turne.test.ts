/**
 * Turne ve `/vestiyer` şemalarının yapı testleri: katılık, yasak alanlar (TURNE.md §7.4 f), önek ayrılığı, sınırların
 * birbirine sığması, saf yardımcılar.
 */
import assert from "node:assert/strict";
import { describe, it } from "node:test";
import type { z } from "zod";
import * as S from "../src/index.ts";

type Sema = z.ZodType & {
  _zod: { def: { type: string; innerType?: Sema; shape?: Record<string, Sema>; catchall?: Sema; element?: Sema; items?: Sema[]; in?: Sema; left?: Sema } };
};

/** Şemayı dolaşır; her nesne alanı için `f(yol, ad, nesneSemasi)`. */
function dolas(s: Sema, yol: string, f: (yol: string, nesne: Sema | undefined, ad: string | undefined) => void): void {
  const d = s._zod.def;
  if (d.type === "optional" || d.type === "nullable" || d.type === "readonly") return dolas(d.innerType!, yol, f);
  if (d.type === "pipe") return dolas(d.in!, yol, f);
  if (d.type === "object") {
    f(yol, s, undefined);
    for (const [a, x] of Object.entries(d.shape ?? {})) {
      f(`${yol}.${a}`, undefined, a);
      dolas(x, `${yol}.${a}`, f);
    }
  }
  if (d.type === "array") dolas(d.element!, `${yol}[]`, f);
  if (d.type === "tuple") for (const [i, x] of (d.items ?? []).entries()) dolas(x, `${yol}[${i}]`, f);
}

const katiSemalar = Object.fromEntries(S.TURNE_GORUNUM_SEMALARI.map((s) => [s, S.gorunumKatiSemasi(s) as unknown as Sema]));

describe("görünüm şemaları (TURNE.md §7.4 f)", () => {
  it("üretici şemasında her nesne katı", () => {
    const ihlal: string[] = [];
    for (const [ad, s] of Object.entries(katiSemalar)) {
      dolas(s, ad, (yol, nesne) => {
        if (nesne && nesne._zod.def.catchall?._zod.def.type !== "never") ihlal.push(yol);
      });
    }
    assert.deepEqual(ihlal, []);
  });

  it("yasak alan yok: paket adı, koordinat, mesaj, arama, adres, medya başlığı, bildirim", () => {
    const yasak = /paket|package|enlem|boylam|koordinat|konum|^lat|^lon|mesaj|ileti|sorgu|arama|url|adres|video|parca|sarki|bildirim|pencere|telefon_no|kisi/;
    const ihlal: string[] = [];
    for (const [ad, s] of Object.entries(katiSemalar)) dolas(s, ad, (yol, _n, alan) => alan !== undefined && yasak.test(alan) && ihlal.push(yol));
    assert.deepEqual(ihlal, []);
  });

  it("halka tür düzeyinde: altında ad ya da uygulama taşıyan alan yok", () => {
    const ihlal: string[] = [];
    dolas(katiSemalar["kulis-gun-1"]!, "kulis-gun-1", (yol, _n, alan) => {
      if (yol.includes(".halka") && alan !== undefined && /^(ad|uyg|uygulama|baslik_medya|sanatci|kanal)$/.test(alan)) ihlal.push(yol);
    });
    assert.deepEqual(ihlal, []);
    // `halka.isler[].baslik` kullanıcının kendi işinin adıdır (ajanda), bilinçli olarak izinli.
  });

  it("alan kümeleri sabit (yeni alan sözleşme değişikliğidir)", () => {
    const ust = Object.fromEntries(Object.entries(katiSemalar).map(([a, s]) => [a, Object.keys(s._zod.def.shape ?? {}).sort()]));
    assert.deepEqual(ust, {
      "kulis-gun-1": ["baslik", "bos", "dilim", "halka", "kadro", "kenar_notu", "kocanlar", "paragraflar", "plan", "repertuvar", "tamamlandi", "tarih"],
      "kulis-hafta-1": ["ad", "baslangic", "bitis", "en_hareketli_gun", "en_verimli_gun", "gunler", "sayilar"],
      "kulis-genel-1": ["kategoriler", "kaynaklar", "notlar", "rekorlar", "seriler"],
      "ezber-1": ["eren_notlari", "eskiler", "gruplar", "hesap_ms", "maddeler", "ogreniyor"],
    });
  });
});

describe("katı çerçeveler", () => {
  it("kart, QR, zarf ve vestiyer çerçeveleri bilinmeyen alanı reddeder", () => {
    const semalar: Record<string, Sema> = {
      kart: S.TurneKart as unknown as Sema,
      qr: S.TurneQr as unknown as Sema,
      zarf: S.TurneZarf as unknown as Sema,
      ...Object.fromEntries(Object.entries(S.VESTIYER_YUKARI_SEMALARI).map(([a, s]) => [`yukari.${a}`, s as unknown as Sema])),
      kutu: S.VestiyerKutu as unknown as Sema,
      sonuc: S.VestiyerSonuc as unknown as Sema,
    };
    const ihlal: string[] = [];
    for (const [ad, s] of Object.entries(semalar)) {
      dolas(s, ad, (yol, nesne) => {
        if (nesne && nesne._zod.def.catchall?._zod.def.type !== "never" && !yol.endsWith(".zarflar[].zarf")) ihlal.push(yol);
      });
    }
    assert.deepEqual(ihlal, []);
  });
});

describe("önekler ve sınırlar", () => {
  it("bütün etki alanı önekleri tekil ve birbirinin öneki değil", () => {
    const hepsi = [...Object.values(S.TURNE_ONEKLERI), S.VESTIYER_IMZA_ONEKI, S.VESTIYER_BAG_ONEKI, S.GOZLEM_IMZA_ONEKI, S.OZET_IMZA_ONEKI, "eren-auth-v1", "eren-ajanda-auth-v1"];
    assert.equal(new Set(hepsi).size, hepsi.length);
    for (const a of hepsi) for (const b of hepsi) if (a !== b) assert.ok(!`${b}\n`.startsWith(`${a}\n`), `${a} / ${b}`);
  });

  it("en büyük zarf zarf sınırına, en büyük koy yukarı sınırına, dolu kutu aşağı sınırına sığar", () => {
    const sifreliB64 = 4 * Math.ceil(S.TURNE_SINIRLARI.SIFRELI_AZAMI / 3);
    const zarfAzami = sifreliB64 + 600;
    assert.ok(zarfAzami <= S.TURNE_SINIRLARI.ZARF_METIN_AZAMI);
    assert.ok(zarfAzami + 200 <= S.VESTIYER_AZAMI_CERCEVE.YUKARI);
    assert.ok(S.VESTIYER_SINIRLARI.KUTU_BAYT + S.VESTIYER_SINIRLARI.KUTU_ADET * 200 + 200 <= S.VESTIYER_AZAMI_CERCEVE.ASAGI);
    assert.ok(zarfAzami <= S.VESTIYER_SINIRLARI.KUTU_BAYT, "tek en büyük zarf bir kutuya sığar");
    assert.equal(S.TURNE_SINIRLARI.SIFRELI_AZAMI - 16, S.TURNE_SINIRLARI.ACIK_METIN_AZAMI);
  });
});

describe("saf yardımcılar", () => {
  it("base64 ve hex gidiş dönüş", () => {
    for (let n = 0; n < 70; n++) {
      const b = new Uint8Array(n).map((_, i) => (i * 37 + n) & 0xff);
      assert.deepEqual(S.base64Coz(S.base64Yaz(b)), b);
      assert.equal(S.base64Yaz(b), Buffer.from(b).toString("base64"));
      assert.deepEqual(S.hexCoz(S.hexYaz(b)), b);
    }
    assert.equal(S.hexCoz("0A"), undefined);
  });

  it("çerçeve sınırları", () => {
    assert.equal(S.cerceveKur(new Uint8Array(S.TURNE_SINIRLARI.ACIK_METIN_AZAMI - 4))?.length, S.TURNE_SINIRLARI.ACIK_METIN_AZAMI);
    assert.equal(S.cerceveKur(new Uint8Array(S.TURNE_SINIRLARI.ACIK_METIN_AZAMI - 3)), undefined);
  });

  it("içerik UTF-8 çözücüsü katı: fazla uzun, vekil ve sınır üstü reddedilir", () => {
    const icerik = (orta: number[]) =>
      S.turneIcerikCoz(new Uint8Array([...Buffer.from('{"v":1,"tur":"ayrilma","sira":5,"x":"'), ...orta, ...Buffer.from('"}')])).ok;
    assert.equal(icerik([0xc3, 0xa7]), true);
    assert.equal(icerik([0xf0, 0x9f, 0x98, 0x80]), true);
    for (const kotu of [[0xc0, 0x80], [0xe0, 0x80, 0x80], [0xed, 0xa0, 0x80], [0xf4, 0x90, 0x80, 0x80], [0xff], [0xe2, 0x82]]) assert.equal(icerik(kotu), false, kotu.join(","));
  });

  it("yuva adı kuralı", () => {
    const z0 = "0123456789abcdef0123456789abcdef";
    assert.equal(S.icerikYuvaAdi({ tur: "gorunum", yuva_adi: "kulis/genel" }, z0), "kulis/genel");
    assert.equal(S.icerikYuvaAdi({ tur: "gorunum_sil" }, z0), `tek/${z0}`);
    assert.equal(S.icerikYuvaAdi({ tur: "tanisma" }, z0), `tek/${z0}`);
    assert.equal(S.icerikYuvaAdi({ tur: "dizin" }, z0), "dizin");
    assert.equal(S.icerikYuvaAdi({ tur: "tazele_iste" }, z0), "tazele_iste");
  });

  it("tarih denetimi", () => {
    for (const t of ["2026-02-28", "2028-02-29", "2000-02-29", "2026-12-31"]) assert.equal(S.tarihGecerliMi(t), true, t);
    for (const t of ["2026-02-29", "1900-02-29", "2026-13-01", "2026-00-10", "2026-1-01", "2026-04-31"]) assert.equal(S.tarihGecerliMi(t), false, t);
  });
});
