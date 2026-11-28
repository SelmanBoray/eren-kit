import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { describe, it } from "node:test";
import {
  AJANDA_LISTE_ALANLARI,
  AJANDA_LISTE_KURALLARI,
  AJANDA_LISTE_TABAN_SATIR,
  AJANDA_LISTE_TABANI_YOK_NEDENLERI,
  AJANDA_LISTE_YETENEGI,
  AJANDA_SINIRLARI,
  AJANDA_YETENEKLERI,
  type AjandaBaglanti,
  AjandaBaglantilar,
  type AjandaEki,
  AjandaEkler,
  type AjandaListeTabanSatiri,
  type AjandaYazar,
  ajandaKuyrukKarari,
  ajandaListeBirlesimi,
  ajandaListeTabani,
  type AjandaAsagi,
  ajandaAsagiSurume,
  AjandaParca,
  kanonikJson,
} from "../src/index.ts";

/**
 * Liste alanlarının üç yönlü birleşimi (`ajanda-liste.ts`): vektörler (Rust aynı dosyayla sınar), rastgele
 * işlem dizileriyle özellikler (hiçbir eklenen düşmez; iki eşzamanlı değişiklik iki sırada aynı küme; öğe
 * yalnız tabana göre onu çıkaranca çıkar) ve tabanın geçmişten kurulumu (her ara revizyonda yazılmış listeyle
 * birebir). Servisin uçtan uca yolu `server/test/ajanda-liste-birlesimi.test.ts`'te.
 */

type Oge = AjandaEki | AjandaBaglanti;
type Anahtar = "ek_id" | "url";
type BirlesimVektoru = {
  ad: string;
  anahtar: Anahtar;
  taban: Oge[] | null;
  gelen: Oge[];
  guncel: Oge[];
  beklenen: { liste: Oge[]; bastirilan: string[]; kapaksiz_kalan: string[] } | { kural: string };
};
type TabanVektoru = {
  ad: string;
  temel: number;
  guncel: { revizyon: number; ekler?: AjandaEki[]; baglantilar?: AjandaBaglanti[] };
  satirlar: AjandaListeTabanSatiri[];
  kendi?: string;
  beklenen: { taban: { ekler: AjandaEki[]; baglantilar: AjandaBaglanti[] } } | { neden: string };
};
const belge = JSON.parse(readFileSync(new URL("../vektorler/ajanda-liste-birlesimi.json", import.meta.url), "utf8")) as {
  yetenek: string;
  sinirlar: Record<string, number>;
  kurallar: string[];
  taban_yok_nedenleri: string[];
  birlesim: BirlesimVektoru[];
  taban: TabanVektoru[];
  korunan_alanlar: {
    liste_alanlari: string[];
    durumlar: ({ ad: string; beklenen: string[] } & Partial<Record<"ekler" | "baglantilar", { taban: Oge[] | null; gelen: Oge[]; guncel: Oge[] }>>)[];
    v2_uyarlama: { ad: string; v3: Record<string, unknown>; v2: Record<string, unknown> }[];
  };
};

// eslint-disable-next-line @typescript-eslint/no-explicit-any
const birles = (taban: readonly Oge[] | null, gelen: readonly Oge[], guncel: readonly Oge[], a: Anahtar) => ajandaListeBirlesimi(taban as any, gelen as any, guncel as any, a);
const anahtarlar = (l: readonly Oge[], a: Anahtar): string[] => l.map((o) => (o as Record<string, string>)[a]!);
const listeGecerli = (l: readonly Oge[], a: Anahtar): boolean =>
  l.length === 0 || (a === "ek_id" ? AjandaEkler : AjandaBaglantilar).safeParse(l).success;

describe("liste birleşimi: vektörler", () => {
  it("sabitler vektörle aynı", () => {
    assert.equal(belge.yetenek, AJANDA_LISTE_YETENEGI);
    assert.ok((AJANDA_YETENEKLERI as readonly string[]).includes(AJANDA_LISTE_YETENEGI));
    assert.deepEqual(belge.kurallar, [...AJANDA_LISTE_KURALLARI]);
    assert.deepEqual(belge.taban_yok_nedenleri, [...AJANDA_LISTE_TABANI_YOK_NEDENLERI]);
    assert.deepEqual(belge.sinirlar, {
      EK_ADET: AJANDA_SINIRLARI.EK_ADET,
      KAYIT_BAGLANTI_ADET: AJANDA_SINIRLARI.KAYIT_BAGLANTI_ADET,
      AJANDA_LISTE_TABAN_SATIR,
    });
  });

  for (const v of belge.birlesim) {
    it(`birlesim: ${v.ad}`, () => {
      // Girdiler şemaca geçerli listelerdir (boş: alan yok).
      for (const l of [v.taban ?? [], v.gelen, v.guncel]) assert.ok(listeGecerli(l, v.anahtar), "girdi geçerli");
      const s = birles(v.taban, v.gelen, v.guncel, v.anahtar);
      if ("kural" in v.beklenen) {
        assert.deepEqual(s, { ok: false, kural: v.beklenen.kural });
        return;
      }
      assert.deepEqual(s, { ok: true, ...v.beklenen });
      assert.ok(listeGecerli(v.beklenen.liste, v.anahtar), "çıktı geçerli");
    });
  }

  for (const v of belge.taban) {
    it(`taban: ${v.ad}`, () => {
      for (const s of v.satirlar) {
        AjandaParca.parse(s.onceki);
        AjandaParca.parse(s.sonraki);
      }
      const s = ajandaListeTabani({ temel: v.temel, guncel: v.guncel, satirlar: v.satirlar, kendi: v.kendi });
      assert.deepEqual(s, "neden" in v.beklenen ? { ok: false, neden: v.beklenen.neden } : { ok: true, taban: v.beklenen.taban });
    });
  }
});

// Rastgele: tohumlu, tekrarlanabilir.

function rastgeleKur(tohum: number) {
  let s = tohum >>> 0;
  const r = (): number => {
    s = (s + 0x6d2b79f5) >>> 0;
    let t = s;
    t = Math.imul(t ^ (t >>> 15), t | 1);
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
  const tam = (n: number): number => Math.floor(r() * n);
  const karistir = <T>(l: T[]): T[] => {
    const k = [...l];
    for (let i = k.length - 1; i > 0; i--) {
      const j = tam(i + 1);
      [k[i], k[j]] = [k[j]!, k[i]!];
    }
    return k;
  };
  return { r, tam, karistir };
}
type Rastgele = ReturnType<typeof rastgeleKur>;

const ek = (id: string, kapak = false): AjandaEki => ({
  ek_id: id,
  mime: "image/jpeg",
  bayt: 1000,
  ozet: "ab".repeat(32),
  olusturma_ms: 1_795_606_200_000,
  ...(kapak ? { kapak: true as const } : {}),
});
const bag = (id: string, baslik?: string): AjandaBaglanti => ({ url: `https://ornek.example/${id}`, ...(baslik === undefined ? {} : { baslik }) });

/** Tabandan bir tarafın değişikliği: çıkar, ekle (taraf önekli yeni kimlik, ya da ortak kimlik), değiştir, sırala. */
function tarafTuret(R: Rastgele, taban: readonly Oge[], a: Anahtar, onek: string, sayac: { n: number }, ortak: string[]): Oge[] {
  let l = [...taban];
  l = l.filter(() => R.r() > 0.3);
  const ekle = R.tam(3);
  for (let i = 0; i < ekle; i++) {
    const id = ortak.length > 0 && R.r() < 0.25 ? ortak[R.tam(ortak.length)]! : `${onek}${++sayac.n}`;
    if (anahtarlar(l, a).includes(a === "ek_id" ? id : bag(id).url)) continue;
    l.push(a === "ek_id" ? ek(id, false) : bag(id, R.r() < 0.5 ? `b${R.tam(3)}` : undefined));
  }
  if (a === "ek_id") {
    // Kapak: kaldır, başka öğeye taşı ya da dokunma (en çok bir kapak).
    const secim = R.tam(3);
    if (secim === 0) l = l.map((o) => ek((o as AjandaEki).ek_id));
    else if (secim === 1 && l.length > 0) {
      const k = R.tam(l.length);
      l = l.map((o, i) => ek((o as AjandaEki).ek_id, i === k));
    }
  } else {
    l = l.map((o) => (R.r() < 0.2 ? bag((o as AjandaBaglanti).url.split("/").pop()!, `y${R.tam(3)}`) : o));
  }
  if (R.r() < 0.3) l = R.karistir(l);
  return l;
}

function tabanTuret(R: Rastgele, a: Anahtar): Oge[] {
  const n = R.tam(5);
  const kapak = R.tam(n + 1);
  return Array.from({ length: n }, (_, i) => (a === "ek_id" ? ek(`t${i}`, i === kapak) : bag(`t${i}`, R.r() < 0.5 ? "t" : undefined)));
}

const degeri = (l: readonly Oge[], a: Anahtar, k: string): Oge | undefined => l.find((o) => (o as Record<string, string>)[a] === k);
const kapakSayisi = (l: readonly Oge[]): number => l.filter((o) => (o as AjandaEki).kapak === true).length;

describe("liste birleşimi: özellikler (rastgele işlem dizileri)", () => {
  for (const a of ["ek_id", "url"] as const) {
    it(`${a}: (a) eklenen düşmez, (c) yalnız tabana göre çıkaran çıkarır, (b) iki sıra aynı küme ve gelen kazanır`, () => {
      const R = rastgeleKur(a === "ek_id" ? 1 : 2);
      for (let tur = 0; tur < 3000; tur++) {
        const T = tabanTuret(R, a);
        const sayac = { n: 0 };
        const ortak = ["o1", "o2"];
        const A = tarafTuret(R, T, a, "a", sayac, ortak);
        const B = tarafTuret(R, T, a, "b", sayac, ortak);
        for (const l of [T, A, B]) assert.ok(listeGecerli(l, a), "türetilen geçerli");
        const kT = new Set(anahtarlar(T, a));
        const kA = new Set(anahtarlar(A, a));
        const kB = new Set(anahtarlar(B, a));

        // Eşzamanlı değişiklik yokken birleşim gelenin kendisidir.
        assert.deepEqual(birles(T, A, T, a), { ok: true, liste: A, bastirilan: [], kapaksiz_kalan: [] });

        // A önce işlendi (güncel = A), sonra B gelir; ve tersi.
        const AB = birles(T, B, A, a);
        const BA = birles(T, A, B, a);
        assert.ok(AB.ok && BA.ok, "sınır aşılmaz (en çok 4 + 2 + 2)");
        for (const [s, gelen, guncel] of [
          [AB.liste, B, A],
          [BA.liste, A, B],
        ] as const) {
          const kS = new Set(anahtarlar(s, a));
          assert.equal(kS.size, s.length, "anahtar tekil");
          assert.ok(listeGecerli(s, a), "sonuç geçerli");
          assert.ok(kapakSayisi(s) <= 1, "en çok bir kapak");
          // (a) Hiçbir tarafın eklediği öğe düşmez.
          for (const k of [...kA, ...kB]) if (!kT.has(k)) assert.ok(kS.has(k), `eklenen ${k} düştü`);
          // (c) Tabandaki öğe yalnız onu çıkaran tarafça çıkar.
          for (const k of kT) assert.equal(kS.has(k), kA.has(k) && kB.has(k), `taban öğesi ${k}`);
          // Gelen tabana göre değiştirdiyse (ya da ekledi) onun değeri kalır, kapağı dahil.
          for (const k of kS) {
            const g = degeri(gelen, a, k);
            const t = degeri(T, a, k);
            const c = degeri(guncel, a, k);
            if (g === undefined) continue;
            const gelenDegistirdi = t === undefined ? c === undefined || kanonikJson(g) !== kanonikJson(c) : kanonikJson(g) !== kanonikJson(t);
            if (gelenDegistirdi) assert.deepEqual(degeri(s, a, k), g, `gelenin değeri ${k}`);
          }
        }
        // (b) Aynı tabandan iki değişiklik, iki sırada aynı öğe kümesi.
        assert.deepEqual(new Set(anahtarlar(AB.liste, a)), new Set(anahtarlar(BA.liste, a)));
        // Taban yok ("yalnız ekle"): güncelin hiçbir öğesi düşmez, gelenin her öğesi girer.
        const Y = birles(null, B, A, a);
        assert.ok(Y.ok);
        const kY = new Set(anahtarlar(Y.liste, a));
        for (const k of [...kA, ...kB]) assert.ok(kY.has(k), `yalnız eklede ${k} düştü`);
        assert.deepEqual(new Set(Y.bastirilan), new Set([...kA].filter((k) => !kB.has(k))));
      }
    });
  }

  it("sınır: birleşim EK_ADET'i aşarsa ek_siniri, KAYIT_BAGLANTI_ADET'i aşarsa baglanti_siniri", () => {
    const g = Array.from({ length: 5 }, (_, i) => ek(`g${i}`));
    const c = Array.from({ length: 4 }, (_, i) => ek(`c${i}`));
    assert.deepEqual(birles([], g, c, "ek_id"), { ok: false, kural: "ek_siniri" });
    assert.deepEqual(birles(null, g, c, "ek_id"), { ok: false, kural: "ek_siniri" });
    const gb = Array.from({ length: 6 }, (_, i) => bag(`g${i}`));
    const cb = Array.from({ length: 5 }, (_, i) => bag(`c${i}`));
    assert.deepEqual(birles([], gb, cb, "url"), { ok: false, kural: "baglanti_siniri" });
  });
});

// Taban kurulumu: geçmişi saf biçimde üretip her ara revizyonda karşılaştırır.

const YAZARLAR: AjandaYazar[] = [
  { yol: "elle", tur_kokeni: "insan", device_id: "cihaz_a" },
  { yol: "elle", tur_kokeni: "insan", device_id: "cihaz_b" },
  { yol: "pc_araci", tur_kokeni: "insan", oturum_id: "oturum_1" },
];

type Hal = { ekler?: AjandaEki[]; baglantilar?: AjandaBaglanti[]; baslik: string; silindi: boolean };

/** `fark` gibi: yalnız değişen alanlar, olmayan `null`. */
function parca(once: Hal, sonra: Hal): { onceki: Record<string, unknown>; sonraki: Record<string, unknown> } {
  const onceki: Record<string, unknown> = {};
  const sonraki: Record<string, unknown> = {};
  for (const alan of ["baslik", "baglantilar", "ekler", "silindi"] as const) {
    const a = once[alan] ?? null;
    const s = sonra[alan] ?? null;
    if (kanonikJson(a) === kanonikJson(s)) continue;
    onceki[alan] = a;
    sonraki[alan] = s;
  }
  return { onceki, sonraki };
}

describe("liste tabanı: geçmişten geri kurulum", () => {
  it("rastgele dizilerde her ara revizyonun tabanı o revizyonda yazılmış listeyle birebir aynı", () => {
    const R = rastgeleKur(7);
    let toplam = 0;
    for (let tur = 0; tur < 200; tur++) {
      let rev = R.tam(5); // başka kayıtların revizyonları araya girer
      const dogum = ++rev;
      let hal: Hal = { baslik: "b0", silindi: false };
      // İçe aktarma gibi: doğumda liste alanlarıyla gelebilir.
      if (R.r() < 0.5) hal.ekler = tabanTuret(R, "ek_id").slice(0, 3) as AjandaEki[];
      if (R.r() < 0.5) hal.baglantilar = tabanTuret(R, "url").slice(0, 3) as AjandaBaglanti[];
      if (hal.ekler?.length === 0) delete hal.ekler;
      if (hal.baglantilar?.length === 0) delete hal.baglantilar;
      const dogumParca: Record<string, unknown> = { baslik: hal.baslik };
      if (hal.ekler !== undefined) dogumParca.ekler = hal.ekler;
      if (hal.baglantilar !== undefined) dogumParca.baglantilar = hal.baglantilar;
      const satirlar: AjandaListeTabanSatiri[] = [{ rev: dogum, islem: "ekle", yazar: YAZARLAR[0]!, onceki: {}, sonraki: dogumParca as AjandaParca }];
      const anlik = new Map<number, Hal>([[dogum, hal]]);
      const sayac = { n: 0 };
      const adim = 1 + R.tam(25);
      for (let i = 0; i < adim; i++) {
        rev += 1 + (R.r() < 0.3 ? R.tam(3) : 0);
        const yeni: Hal = { ...hal };
        let islem: AjandaListeTabanSatiri["islem"] = "guncelle";
        const secim = R.tam(6);
        if (secim === 0) {
          yeni.baslik = `b${rev}`; // v2 çağı gibi: liste alanı olmayan satır
        } else if (secim === 1) {
          islem = hal.silindi ? "geri_yukle" : "sil";
          yeni.silindi = !hal.silindi;
        } else if (secim === 2) {
          islem = "durum"; // listeye dokunmaz, parça başka alanda
        } else {
          const e = tarafTuret(R, hal.ekler ?? [], "ek_id", `e${rev}_`, sayac, []) as AjandaEki[];
          const b = tarafTuret(R, hal.baglantilar ?? [], "url", `u${rev}_`, sayac, []) as AjandaBaglanti[];
          if (e.length > 0) yeni.ekler = e.slice(0, AJANDA_SINIRLARI.EK_ADET);
          else delete yeni.ekler;
          if (b.length > 0) yeni.baglantilar = b.slice(0, AJANDA_SINIRLARI.KAYIT_BAGLANTI_ADET);
          else delete yeni.baglantilar;
          if (R.r() < 0.3) yeni.baslik = `b${rev}`;
        }
        const p = islem === "durum" ? { onceki: { durum: "acik" }, sonraki: { durum: "tamam" } } : parca(hal, yeni);
        satirlar.unshift({ rev, islem, yazar: YAZARLAR[R.tam(3)]!, onceki: p.onceki as AjandaParca, sonraki: p.sonraki as AjandaParca });
        hal = yeni;
        anlik.set(rev, hal);
      }
      const guncel = { revizyon: rev, ekler: hal.ekler, baglantilar: hal.baglantilar };
      for (let temel = 1; temel <= rev + 1; temel++) {
        const s = ajandaListeTabani({ temel, guncel, satirlar: satirlar.filter((x) => x.rev >= temel) });
        const h = anlik.get(temel);
        if (temel > rev) assert.deepEqual(s, { ok: false, neden: "temel_ileride" });
        else if (temel < dogum) assert.deepEqual(s, { ok: false, neden: "temel_dogumdan_once" });
        else if (h === undefined) assert.deepEqual(s, { ok: false, neden: "temel_kaydin_degil" }, `rev ${temel}`);
        else {
          assert.deepEqual(s, { ok: true, taban: { baglantilar: h.baglantilar ?? [], ekler: h.ekler ?? [] } }, `rev ${temel}`);
          toplam++;
        }
      }
    }
    assert.ok(toplam > 1000, `karşılaştırılan ara revizyon: ${toplam}`);
  });

  it("satırın parçasında liste alanı yoksa o satır listeyi değiştirmemiştir; tek parçada varsa tutarsız", () => {
    const yazar = YAZARLAR[0]!;
    const guncel = { revizyon: 3, ekler: [ek("x")] };
    const v2Satiri = { rev: 3, islem: "guncelle" as const, yazar, onceki: { baslik: "a" }, sonraki: { baslik: "b" } };
    const dogum = { rev: 2, islem: "ekle" as const, yazar, onceki: {}, sonraki: { ekler: [ek("x")] } };
    assert.deepEqual(ajandaListeTabani({ temel: 2, guncel, satirlar: [v2Satiri, dogum] }), { ok: true, taban: { baglantilar: [], ekler: [ek("x")] } });
    const yarim = { ...v2Satiri, sonraki: { ekler: [ek("x")] } } as AjandaListeTabanSatiri;
    assert.deepEqual(ajandaListeTabani({ temel: 2, guncel, satirlar: [yarim, dogum] }), { ok: false, neden: "gecmis_tutarsiz" });
    // En yeni satır güncel revizyon değilse (eksik okuma) tutarsız.
    assert.deepEqual(ajandaListeTabani({ temel: 2, guncel: { ...guncel, revizyon: 4 }, satirlar: [v2Satiri, dogum] }), { ok: false, neden: "gecmis_tutarsiz" });
  });

  it("üst sınır: temelden sonra AJANDA_LISTE_TABAN_SATIR satır geçer, bir fazlası gecmis_cok_uzun", () => {
    const yazar = YAZARLAR[2]!;
    const satir = (rev: number) => ({ rev, islem: "guncelle" as const, yazar, onceki: { baslik: "a" }, sonraki: { baslik: "b" } });
    const kur = (n: number) => Array.from({ length: n + 1 }, (_, i) => satir(1000 - i));
    const temel = (n: number) => 1000 - n;
    assert.equal(ajandaListeTabani({ temel: temel(AJANDA_LISTE_TABAN_SATIR), guncel: { revizyon: 1000 }, satirlar: kur(AJANDA_LISTE_TABAN_SATIR) }).ok, true);
    assert.deepEqual(ajandaListeTabani({ temel: temel(AJANDA_LISTE_TABAN_SATIR + 1), guncel: { revizyon: 1000 }, satirlar: kur(AJANDA_LISTE_TABAN_SATIR + 1) }), {
      ok: false,
      neden: "gecmis_cok_uzun",
    });
  });
});

describe("liste birleşimi: kuyrukta art arda iki işlem (saf)", () => {
  // Telefon [X,B]'yi (rev 5) önce [X,B,A] (birinci), onayı görmeden [X,B,A,D] ya da [X,B] (ikinci) yapar;
  // ikisinin de temeli 5'tir. Taban kurulumu bu cihazın kendi satırını (birincinin) tabana işler.
  const tel = { yol: "elle" as const, tur_kokeni: "insan" as const, device_id: "cihaz_tel" };
  const pc = { yol: "pc_araci" as const, tur_kokeni: "insan" as const, oturum_id: "oturum_1" };
  const X = ek("X");
  const B_ = ek("B");
  const A = ek("A");
  const C = ek("C");
  const D = ek("D");
  const s5 = { rev: 5, islem: "guncelle" as const, yazar: pc, onceki: { baslik: "a" }, sonraki: { baslik: "b" } };
  const s6 = { rev: 6, islem: "guncelle" as const, yazar: tel, onceki: { ekler: [X, B_] }, sonraki: { ekler: [X, B_, A] } };
  const ikinci = (satirlar: AjandaListeTabanSatiri[], guncel: AjandaEki[], gelen: AjandaEki[]) => {
    const t = ajandaListeTabani({ temel: 5, guncel: { revizyon: satirlar[0]!.rev, ekler: guncel }, satirlar, kendi: "cihaz_tel" });
    assert.ok(t.ok);
    return birles(t.taban.ekler, gelen, guncel, "ek_id");
  };

  it("ikinci ekler: birincinin ve PC'nin eklediği kalır", () => {
    const s7 = { rev: 7, islem: "guncelle" as const, yazar: pc, onceki: { ekler: [X, B_, A] }, sonraki: { ekler: [X, B_, A, C] } };
    assert.deepEqual(ikinci([s7, s6, s5], [X, B_, A, C], [X, B_, A, D]), { ok: true, liste: [X, B_, A, C, D], bastirilan: [], kapaksiz_kalan: [] });
  });
  it("ikinci birincinin eklediğini çıkarır: çıkar (kendi satırı tabanda)", () => {
    const s7 = { rev: 7, islem: "guncelle" as const, yazar: pc, onceki: { ekler: [X, B_, A] }, sonraki: { ekler: [X, B_, A, C] } };
    assert.deepEqual(ikinci([s7, s6, s5], [X, B_, A, C], [X, B_]), { ok: true, liste: [X, B_, C], bastirilan: [], kapaksiz_kalan: [] });
  });
  it("PC birincinin eklediğini çıkardı: ikinci onu geri getirmez", () => {
    const s7 = { rev: 7, islem: "guncelle" as const, yazar: pc, onceki: { ekler: [X, B_, A] }, sonraki: { ekler: [X, B_] } };
    assert.deepEqual(ikinci([s7, s6, s5], [X, B_], [X, B_, A, D]), { ok: true, liste: [X, B_, D], bastirilan: [], kapaksiz_kalan: [] });
  });
  it("sıra: birinci [X,B]'yi [B,X] yaptı, ikinci geri [X,B] yaptı: kullanıcının son sırası kalır", () => {
    // Kendi satırı tabana sırasıyla işlenir (taban [B,X] olur); güncel tabana eşit, sonuç gelenin kendisidir.
    const s6s = { rev: 6, islem: "guncelle" as const, yazar: tel, onceki: { ekler: [X, B_] }, sonraki: { ekler: [B_, X] } };
    const t = ajandaListeTabani({ temel: 5, guncel: { revizyon: 6, ekler: [B_, X] }, satirlar: [s6s, s5], kendi: "cihaz_tel" });
    assert.deepEqual(t, { ok: true, taban: { baglantilar: [], ekler: [B_, X] } });
    assert.deepEqual(ikinci([s6s, s5], [B_, X], [X, B_]), { ok: true, liste: [X, B_], bastirilan: [], kapaksiz_kalan: [] });
  });
  it("sıra: kendi satırının görmediği taban öğesi satırın sırasından sonra gelir", () => {
    // PC rev 6'da B'yi çıkardı; telefonun birincisi (rev 7, B'siz halden) [X,A]'yı [A,X] yaptı. Taban (rev 5)
    // [X,B,A]: satırın sırası [A,X], satırın hiç görmediği B (çıkarılmamış, tabanda kalır) sonda.
    const a5 = { rev: 5, islem: "guncelle" as const, yazar: pc, onceki: { baslik: "a" }, sonraki: { baslik: "b" } };
    const p6 = { rev: 6, islem: "guncelle" as const, yazar: pc, onceki: { ekler: [X, B_, A] }, sonraki: { ekler: [X, A] } };
    const k7 = { rev: 7, islem: "guncelle" as const, yazar: tel, onceki: { ekler: [X, A] }, sonraki: { ekler: [A, X] } };
    const t = ajandaListeTabani({ temel: 5, guncel: { revizyon: 7, ekler: [A, X] }, satirlar: [k7, p6, a5], kendi: "cihaz_tel" });
    assert.deepEqual(t, { ok: true, taban: { baglantilar: [], ekler: [A, X, B_] } });
  });
  it("birinci reddedildi (satırı yok): ikinci birincinin iyimser eklemesini kendi eklemesi olarak taşır", () => {
    assert.deepEqual(ikinci([s5], [X, B_], [X, B_, A, D]), { ok: true, liste: [X, B_, A, D], bastirilan: [], kapaksiz_kalan: [] });
  });
  it("kalıcı ret (tutarsiz_kayit, sınır) kuyrukta ret listesine gider, ret listesi işlemi içeriğiyle tutar", () => {
    assert.deepEqual(ajandaKuyrukKarari({ olay: "sonuc", ok: false, code: "tutarsiz_kayit" }, 0), { karar: "ret_listesi", neden: "tutarsiz_kayit" });
  });
});

describe("liste birleşimi: korunan_alanlar'ın genişleyen anlamı (vektör)", () => {
  const k = belge.korunan_alanlar;
  it("liste alanları kanonik sırada", () => {
    assert.deepEqual(k.liste_alanlari, [...AJANDA_LISTE_ALANLARI]);
  });
  for (const d of k.durumlar) {
    it(`durum: ${d.ad}`, () => {
      // Servisin `listeleriBirlestir`'i gibi: alan, o alanda bastırılan öğe varsa korunur.
      const korunan = AJANDA_LISTE_ALANLARI.filter((alan) => {
        const g = d[alan];
        if (g === undefined) return false;
        const s = birles(g.taban, g.gelen, g.guncel, alan === "ekler" ? "ek_id" : "url");
        assert.ok(s.ok);
        return s.bastirilan.length > 0;
      });
      assert.deepEqual(korunan, d.beklenen);
    });
  }
  for (const d of k.v2_uyarlama) {
    it(`v2'ye uyarlama: ${d.ad}`, () => {
      // v2'de alan listesi v2 kümesine süzülür: liste alanı adları düşer, boşalan liste [] kalır (alan atılmaz).
      assert.deepEqual(ajandaAsagiSurume(d.v3 as AjandaAsagi, 3), { ok: true, mesaj: d.v3 });
      assert.deepEqual(ajandaAsagiSurume(d.v3 as AjandaAsagi, 2), { ok: true, mesaj: d.v2 });
    });
  }
});

describe("liste tabanı: 'kendi satırı' ölçütü (yalnız aynı device_id, temelden sonra, elle yolu)", () => {
  // Temel rev 5: [X]. Rev 6'da dışlanması gereken bir yazar A ekler. Taban [X] kalmalıdır; işlenseydi [X, A]
  // olurdu ve telefonun A'sız listesi A'yı çıkarırdı (başkasının eklediği düşerdi).
  const X = ek("X");
  const A = ek("A");
  const KENDI = "cihaz_tel";
  const temelSatiri = { rev: 5, islem: "guncelle" as const, yazar: { yol: "elle" as const, tur_kokeni: "insan" as const, device_id: KENDI }, onceki: {}, sonraki: { ekler: [X] } };
  const taban = (yazar: AjandaYazar, kendi: string | null = KENDI) =>
    ajandaListeTabani({
      temel: 5,
      guncel: { revizyon: 6, ekler: [X, A] },
      satirlar: [{ rev: 6, islem: "guncelle", yazar, onceki: { ekler: [X] }, sonraki: { ekler: [X, A] } }, temelSatiri],
      kendi: kendi ?? undefined,
    });
  const yalnizTemel = { ok: true, taban: { baglantilar: [], ekler: [X] } };
  const dislananlar: [string, AjandaYazar][] = [
    ["sohbet_araci (aynı device_id ile bile)", { yol: "sohbet_araci", tur_kokeni: "insan", sohbet_id: "ana", device_id: KENDI }],
    ["pc_araci (aynı device_id ile bile)", { yol: "pc_araci", tur_kokeni: "insan", oturum_id: "oturum_1", device_id: KENDI }],
    ["arka_plan (aynı device_id ile bile)", { yol: "arka_plan", tur_kokeni: "sentetik", sohbet_id: "ana", device_id: KENDI }],
    ["sesli_not (insan yolu ama elle değil)", { yol: "sesli_not", tur_kokeni: "insan", device_id: KENDI }],
    ["öteki cihazın elle satırı", { yol: "elle", tur_kokeni: "insan", device_id: "cihaz_tel2" }],
    ["device_id'siz elle satırı", { yol: "elle", tur_kokeni: "insan" }],
  ];
  for (const [ad, yazar] of dislananlar) {
    it(`dışlanır: ${ad}`, () => {
      assert.deepEqual(taban(yazar), yalnizTemel);
      // Birleşimde: telefonun A'sız listesi A'yı düşürmez.
      const t = taban(yazar);
      assert.ok(t.ok);
      assert.deepEqual(birles(t.taban.ekler, [X], [X, A], "ek_id"), { ok: true, liste: [X, A], bastirilan: [], kapaksiz_kalan: [] });
    });
  }
  it("işlenir: aynı device_id'nin temelden sonraki elle satırı", () => {
    assert.deepEqual(taban({ yol: "elle", tur_kokeni: "insan", device_id: KENDI }), { ok: true, taban: { baglantilar: [], ekler: [X, A] } });
  });
  it("kendi verilmezse hiçbir satır işlenmez", () => {
    assert.deepEqual(taban({ yol: "elle", tur_kokeni: "insan", device_id: KENDI }, null), yalnizTemel);
  });
  it("dışlanır: temelden önceki kendi satırı (verilse de yok sayılır)", () => {
    // Rev 4'te kendi satırı A'yı eklemiş olsun; temel 5'ten eski olduğu için tabana işlenmez.
    const eski = { rev: 4, islem: "guncelle" as const, yazar: temelSatiri.yazar, onceki: { ekler: null }, sonraki: { ekler: [A] } };
    const s = ajandaListeTabani({ temel: 5, guncel: { revizyon: 5, ekler: [X] }, satirlar: [temelSatiri, eski], kendi: KENDI });
    assert.deepEqual(s, yalnizTemel);
  });
});
