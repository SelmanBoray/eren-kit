/**
 * Telefonun `guncelle`'sinde liste alanlarının (`ekler`, `baglantilar`) üç yönlü birleşimi, servis yolu uçtan
 * uca: gerçek depo (`:memory:`), gerçek ajanda modülü, `islemUygula`. Kurallar ve saf vektörler protokolde
 * (`protocol/test/ajanda-liste.test.ts`); burada servisin tabanı kendi geçmişinden kurduğu, birleşimi yazdığı,
 * geçersiz temelde "yalnız ekle"ye düştüğü ve bunu `korunan_alanlar` ile bildirdiği, sınırda reddettiği ve
 * okuduğu geçmiş satırı sayısı sınanır.
 */
import assert from "node:assert/strict";
import { afterEach, describe, it } from "node:test";
import {
  AJANDA_LISTE_TABAN_SATIR,
  AJANDA_LISTE_YETENEGI,
  AJANDA_SINIRLARI,
  AJANDA_SURUMU,
  type AjandaBaglanti,
  type AjandaEki,
  type AjandaIslem,
  AjandaIslemSonucu,
  type AjandaAsagi,
  type AjandaKaydi,
  type AjandaYazar,
  ajandaAsagiSurume,
} from "@eren/protocol";
import { AJANDA_SUNULAN_YETENEKLER, ajandaKur } from "../src/ajanda.ts";
import { listeTabaniOku } from "../src/ajanda-ortak.ts";
import { depoAc } from "../src/depo.ts";
import type { CihazYonetimliDepo } from "../src/depo.ts";
import type { AjandaBagimliliklari, AjandaIslemSonucuGovdesi } from "../src/sozlesme.ts";
import { sahteGunluk, sahteRastgele, sahteTakvim, sahteZaman } from "./sahte.ts";

const T0 = 1_795_606_200_000;
const DILIM = "Europe/Istanbul";
const TEL = "cihaz_tel";
const PC = "cihaz_pc";
const TEL2 = "cihaz_tel2";

const acik: CihazYonetimliDepo[] = [];
afterEach(() => {
  for (const d of acik.splice(0)) d.kapat();
});

const INSAN_TURU = {
  tur_kokeni: "insan" as const,
  turn_id: "tur_insan",
  mesaj_ani: { tarih: "2026-11-25", saat: "14:30", saat_dilimi: DILIM },
  insan_metni: "listeye bağlantı ekle",
  kaynak_msg_id: "m_0001",
};

type DepoYuzu = AjandaBagimliliklari["depo"];

/** `arac`: asistan aracı yolu (`ajanda_guncelle`, v3 yüzü, insan turu) da açılır; yalnız yarış penceresi testi kullanır. */
const kur = (arac = false) => {
  const zaman = sahteZaman(T0);
  const gunluk = sahteGunluk();
  const depo = depoAc({ yol: ":memory:", saat: zaman.saat, gunluk });
  acik.push(depo);
  const sayac = { satir: 0, cagri: 0 };
  const yuz: DepoYuzu = new Proxy(depo, {
    get(h, ad, r) {
      if (ad === "ajandaGecmisi") {
        return (g: Parameters<DepoYuzu["ajandaGecmisi"]>[0]) => {
          const s = h.ajandaGecmisi(g);
          sayac.satir += s.length;
          sayac.cagri++;
          return s;
        };
      }
      const v = Reflect.get(h, ad, r);
      return typeof v === "function" ? v.bind(h) : v;
    },
  });
  const ajanda = ajandaKur({ depo: yuz, takvim: sahteTakvim(DILIM), saat: zaman.saat, rastgele: sahteRastgele(), gunluk, turBaglami: () => (arac ? INSAN_TURU : null), ...(arac ? { aracV3: true } : {}) });
  ajanda.baslat();
  let n = 0;
  const islem = (cihaz: string, i: AjandaIslem, islem_id = `i_${++n}`): AjandaIslemSonucuGovdesi => {
    const s = ajanda.islemUygula(cihaz, islem_id, i);
    AjandaIslemSonucu.parse({ v: AJANDA_SURUMU, type: "islem_sonucu", islem_id, ...s });
    return s;
  };
  const kayit = (id: string): AjandaKaydi => {
    const k = depo.ajandaKaydiGetir(id);
    assert.ok(k !== null);
    return k;
  };
  const ekle = (id: string, alan: { ekler?: AjandaEki[]; baglantilar?: AjandaBaglanti[] } = {}, cihaz = TEL) =>
    islem(cihaz, { islem: "ekle", kayit_id: id, tur: "not", baslik: "Not", hatirlatmalar: [], girdi_yolu: "elle", ...alan });
  const guncelle = (cihaz: string, id: string, temel: number, degisiklik: Extract<AjandaIslem, { islem: "guncelle" }>["degisiklik"], islem_id?: string) =>
    islem(cihaz, { islem: "guncelle", kayit_id: id, temel_revizyon: temel, degisiklik }, islem_id);
  return { depo, gunluk, ajanda, islem, kayit, ekle, guncelle, sayac };
};

const ek = (id: string, kapak = false): AjandaEki => ({
  ek_id: `ek_${id}`,
  mime: "image/jpeg",
  bayt: 1000,
  ozet: "cd".repeat(32),
  olusturma_ms: T0,
  ...(kapak ? { kapak: true as const } : {}),
});
const bag = (id: string): AjandaBaglanti => ({ url: `https://ornek.example/${id}` });
const idler = (l: readonly AjandaEki[] | undefined) => (l ?? []).map((e) => e.ek_id.slice(3));

const X = ek("X");
const B = ek("B");
const A = ek("A");
const C = ek("C");
const D = ek("D");

describe("liste birleşimi (servis): senaryo", () => {
  it("telefon A ekler, araya PC C ekler: ikisi de kalır; geçmişte temel ve sonraki birleşim", () => {
    const o = kur();
    o.ekle("k1", { ekler: [X, B] });
    const r1 = o.kayit("k1").revizyon;
    // PC (güncel hali görerek) C ekler.
    assert.equal(o.guncelle(PC, "k1", r1, { ekler: [X, B, C] }).ok, true);
    // Telefonun bekleyen düzenlemesi, temeli r1.
    const s = o.guncelle(TEL, "k1", r1, { ekler: [X, B, A] });
    assert.deepEqual(s, { ok: true, kayit_id: "k1", rev: o.kayit("k1").revizyon });
    assert.deepEqual(o.kayit("k1").ekler, [X, B, C, A]);
    const g = o.depo.ajandaGecmisi({ kayit_id: "k1", adet: 1 })[0]!;
    assert.equal(g.temel_revizyon, r1);
    assert.deepEqual(g.onceki, { ekler: [X, B, C] });
    assert.deepEqual(g.sonraki, { ekler: [X, B, C, A] });
    assert.equal(g.korunan_alanlar, undefined);
  });

  it("aynı tabandan iki eşzamanlı değişiklik iki sırada aynı öğe kümesi; kapakta sonra işlenen kazanır", () => {
    const sonuc = (once: "tel" | "pc") => {
      const o = kur();
      o.ekle("k1", { ekler: [X, B], baglantilar: [bag("u1")] });
      const r = o.kayit("k1").revizyon;
      const tel = () => o.guncelle(TEL, "k1", r, { ekler: [ek("X", true), A], baglantilar: [bag("u1"), bag("u2")] });
      const pc = () => o.guncelle(PC, "k1", r, { ekler: [X, ek("B", true), C], baglantilar: [bag("u3")] });
      if (once === "tel") (tel(), pc());
      else (pc(), tel());
      return o.kayit("k1");
    };
    const a = sonuc("tel");
    const b = sonuc("pc");
    assert.deepEqual(new Set(idler(a.ekler)), new Set(["X", "C", "A"]), "B'yi telefon çıkardı");
    assert.deepEqual(new Set(idler(b.ekler)), new Set(idler(a.ekler)));
    assert.deepEqual(new Set(a.baglantilar?.map((x) => x.url)), new Set(b.baglantilar?.map((x) => x.url)));
    assert.deepEqual(a.baglantilar?.map((x) => x.url).sort(), ["https://ornek.example/u2", "https://ornek.example/u3"]);
    // Telefon X'e, PC B'ye kapak koydu; telefon B'yi çıkardı: kapak çakışmaz, X kapaklı.
    assert.deepEqual(a.ekler?.filter((e) => e.kapak).map((e) => e.ek_id), ["ek_X"]);
    assert.deepEqual(b.ekler?.filter((e) => e.kapak).map((e) => e.ek_id), ["ek_X"]);
  });

  it("kapak çakışması: iki taraf farklı öğeye kapak koydu, sonra işlenen kazanır, öteki kapaksız", () => {
    const o = kur();
    o.ekle("k1", { ekler: [X, B] });
    const r = o.kayit("k1").revizyon;
    o.guncelle(PC, "k1", r, { ekler: [X, ek("B", true)] });
    o.guncelle(TEL, "k1", r, { ekler: [ek("X", true), B] });
    assert.deepEqual(o.kayit("k1").ekler, [ek("X", true), B]);
  });
});

// Rastgele: tohumlu.
function rastgeleKur(tohum: number) {
  let s = tohum >>> 0;
  const r = (): number => {
    s = (s + 0x6d2b79f5) >>> 0;
    let t = s;
    t = Math.imul(t ^ (t >>> 15), t | 1);
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
  return { r, tam: (n: number) => Math.floor(r() * n) };
}

describe("liste birleşimi (servis): özellikler, rastgele işlem dizileri", () => {
  it("(a) hiçbir cihazın eklediği öğe düşmez, (c) öğe yalnız onu görmüş ve çıkarmış cihazca çıkar", () => {
    const R = rastgeleKur(11);
    let islemler = 0;
    let retler = 0;
    for (let tur = 0; tur < 40; tur++) {
      const o = kur();
      o.ekle("k1", { ekler: [X] });
      // Her cihazın görünümü: gördüğü revizyon ve iyimser listesi (yolladıkları dahil).
      const cihazlar = [TEL, TEL2, PC].map((ad) => ({ ad, rev: o.kayit("k1").revizyon, liste: [X] as AjandaEki[] }));
      // Model: kayıtta olması gereken anahtarlar.
      const model = new Set(["ek_X"]);
      let yeni = 0;
      for (let adim = 0; adim < 30; adim++) {
        const c = cihazlar[R.tam(cihazlar.length)]!;
        if (R.r() < 0.3) {
          // Eşitlenir: güncel hali görür.
          const k = o.kayit("k1");
          c.rev = k.revizyon;
          c.liste = k.ekler ?? [];
          continue;
        }
        const once = c.liste;
        let liste = once.filter(() => R.r() > 0.3);
        if (R.r() < 0.6 && model.size < AJANDA_SINIRLARI.EK_ADET - 1) liste = [...liste, ek(`${c.ad.slice(-3)}${++yeni}`)];
        if (liste.length === 0 && once.length === 0) continue;
        const s = o.guncelle(c.ad, "k1", c.rev, { ekler: liste.length === 0 ? null : liste });
        islemler++;
        const eklenen = liste.filter((e) => !once.some((x) => x.ek_id === e.ek_id)).map((e) => e.ek_id);
        const cikan = once.filter((e) => !liste.some((x) => x.ek_id === e.ek_id)).map((e) => e.ek_id);
        const beklenen = new Set(model);
        for (const k of eklenen) beklenen.add(k);
        for (const k of cikan) beklenen.delete(k);
        if (!s.ok) {
          // Yalnız sınır: birleşim EK_ADET'i aşardı.
          assert.equal(s.code, "tutarsiz_kayit");
          assert.ok(beklenen.size > AJANDA_SINIRLARI.EK_ADET, `beklenmeyen ret: ${JSON.stringify(s)}`);
          retler++;
          continue;
        }
        assert.equal(s.korunan_alanlar, undefined, "taban her zaman kurulur");
        model.clear();
        for (const k of beklenen) model.add(k);
        c.liste = liste;
        assert.deepEqual(new Set((o.kayit("k1").ekler ?? []).map((e) => e.ek_id)), model, `adım ${adim}`);
      }
    }
    assert.ok(islemler > 500, `işlem: ${islemler}`);
    assert.ok(retler < islemler / 10);
  });
});

describe("liste birleşimi (servis): taban geçmişten birebir kurulur", () => {
  it("rastgele dizilerde her ara revizyon: içe aktarma (ekle + guncelle), v2 biçimli satır, durum, silme ve geri yükleme", () => {
    const R = rastgeleKur(23);
    let karsilastirilan = 0;
    for (let tur = 0; tur < 15; tur++) {
      const o = kur();
      const anlik = new Map<string, Map<number, { ekler: AjandaEki[]; baglantilar: AjandaBaglanti[] }>>();
      const yaz = (id: string) => {
        const k = o.kayit(id);
        if (!anlik.has(id)) anlik.set(id, new Map());
        anlik.get(id)!.set(k.revizyon, { ekler: k.ekler ?? [], baglantilar: k.baglantilar ?? [] });
      };
      let n = 0;
      const kayitlar: string[] = [];
      for (let adim = 0; adim < 60; adim++) {
        const secim = R.tam(10);
        if (kayitlar.length === 0 || secim === 0) {
          // İçe aktarma gibi: kayıt listeleriyle doğar (Kol B `ekle`).
          const id = `k${++n}`;
          const s = o.ekle(id, R.r() < 0.6 ? { ekler: [ek(`${id}a`), ek(`${id}b`, true)], baglantilar: [bag(`${id}u`)] } : {});
          assert.equal(s.ok, true);
          kayitlar.push(id);
          yaz(id);
          continue;
        }
        const id = kayitlar[R.tam(kayitlar.length)]!;
        const k = o.kayit(id);
        let s: AjandaIslemSonucuGovdesi;
        if (k.silindi) s = o.islem(TEL, { islem: "geri_yukle", kayit_id: id });
        else if (secim === 1) s = o.islem(TEL, { islem: "sil", kayit_id: id });
        else if (secim === 2) s = o.islem(TEL, { islem: "durum", kayit_id: id, durum: k.durum === "acik" ? "tamam" : "acik" });
        else if (secim === 3) s = o.guncelle(TEL2, id, k.revizyon, { baslik: `b${adim}` }); // v2 istemcinin guncelle'si gibi
        else {
          const ekler = (k.ekler ?? []).filter(() => R.r() > 0.3);
          if (R.r() < 0.7 && ekler.length < 6) ekler.push(ek(`${id}_${adim}`));
          const baglantilar = (k.baglantilar ?? []).filter(() => R.r() > 0.3);
          if (R.r() < 0.5) baglantilar.push(bag(`${id}_${adim}`));
          // Bağlı kipte içe aktarma da güncel temelle `guncelle` yollar.
          s = o.guncelle(R.r() < 0.5 ? TEL : PC, id, k.revizyon, {
            ekler: ekler.length === 0 ? null : ekler,
            baglantilar: baglantilar.length === 0 ? null : baglantilar,
          });
        }
        assert.equal(s.ok, true, JSON.stringify(s));
        yaz(id);
      }
      const bas = o.depo.ajandaBasRev();
      for (const id of kayitlar) {
        const k = o.kayit(id);
        const revler = anlik.get(id)!;
        const dogum = Math.min(...revler.keys());
        for (let temel = 1; temel <= bas + 1; temel++) {
          const { sonuc } = listeTabaniOku(o.depo, k, temel, "cihaz_yok");
          const h = revler.get(temel);
          if (temel > k.revizyon) assert.deepEqual(sonuc, { ok: false, neden: "temel_ileride" });
          else if (temel < dogum) assert.deepEqual(sonuc, { ok: false, neden: "temel_dogumdan_once" });
          else if (h === undefined) assert.deepEqual(sonuc, { ok: false, neden: "temel_kaydin_degil" }, `${id} rev ${temel}`);
          else {
            assert.deepEqual(sonuc, { ok: true, taban: h }, `${id} rev ${temel}`);
            karsilastirilan++;
          }
        }
      }
    }
    assert.ok(karsilastirilan > 500, `karşılaştırılan: ${karsilastirilan}`);
  });

  it("v2 çağının liste alanı olmayan satırları (depoya doğrudan yazılmış) tabanı değiştirmez", () => {
    const o = kur();
    o.ekle("k1", { ekler: [X] });
    const k1 = o.kayit("k1");
    // v2 servisinin yazdığı gibi: parçada v3 alanı yok.
    const { revizyon: _r, guncelleme_ms: _g, ...govde } = k1;
    o.depo.ajandaDegisiklikYaz({
      kayit: { ...govde, baslik: "v2" },
      girdi: { islem: "guncelle", yazar: { yol: "elle", tur_kokeni: "insan", device_id: TEL2 }, temel_revizyon: k1.revizyon, onceki: { baslik: "Not" }, sonraki: { baslik: "v2" } },
      ts_ms: T0,
    });
    o.guncelle(PC, "k1", o.kayit("k1").revizyon, { ekler: [X, C] });
    assert.deepEqual(o.guncelle(TEL, "k1", k1.revizyon, { ekler: [X, A] }).ok, true);
    assert.deepEqual(o.kayit("k1").ekler, [X, C, A]);
  });
});

describe("liste birleşimi (servis): temel_revizyon doğrulaması", () => {
  const hazirla = () => {
    const o = kur();
    o.ekle("baska", {});
    o.ekle("k1", { ekler: [X, B] });
    const dogum = o.kayit("k1").revizyon;
    o.guncelle(PC, "k1", dogum, { ekler: [X, B, C] });
    return { o, dogum, baska: o.kayit("baska").revizyon };
  };
  for (const [ad, temel] of [
    ["güncelden büyük", (h: ReturnType<typeof hazirla>) => h.o.kayit("k1").revizyon + 5],
    ["başka kayda ait", (h: ReturnType<typeof hazirla>) => h.baska],
    ["kaydın doğumundan eski", (h: ReturnType<typeof hazirla>) => h.dogum - 1],
  ] as const) {
    it(`${ad}: yalnız ekle, hiçbir öğe çıkmaz, bastırılan çıkarma korunan_alanlar ile bildirilir`, () => {
      const h = hazirla();
      const t = temel(h);
      // Telefon B'yi çıkarıp A ekliyor; taban yok: B kalır, A girer.
      const s = h.o.guncelle(TEL, "k1", t, { ekler: [X, A] });
      assert.deepEqual(s, { ok: true, kayit_id: "k1", rev: h.o.kayit("k1").revizyon, korunan_alanlar: ["ekler"] });
      assert.deepEqual(h.o.kayit("k1").ekler, [X, B, C, A]);
      const g = h.o.depo.ajandaGecmisi({ kayit_id: "k1", adet: 1 })[0]!;
      assert.deepEqual(g.korunan_alanlar, ["ekler"]);
      assert.equal(g.temel_revizyon, t);
      const satir = h.o.gunluk.bul("liste_tabani_yok")[0];
      assert.ok(satir !== undefined);
      assert.equal(satir.alanlar?.korunan, "ekler");
      // Yalnız ekleme: bastırılan yok, bildirim yok.
      const s2 = h.o.guncelle(TEL, "k1", t, { ekler: [X, B, C, A, D] });
      assert.deepEqual(s2, { ok: true, kayit_id: "k1", rev: h.o.kayit("k1").revizyon });
      // Hiçbir şey değişmiyorsa bile bastırılan bildirilir (rev yok).
      const s3 = h.o.guncelle(TEL, "k1", t, { ekler: [X] });
      assert.deepEqual(s3, { ok: true, kayit_id: "k1", korunan_alanlar: ["ekler"] });
    });
  }
  it("temel güncel revizyon: birleşim gelenin kendisi (yerine geçmekle aynı, sıra dahil)", () => {
    const { o } = hazirla();
    const s = o.guncelle(TEL, "k1", o.kayit("k1").revizyon, { ekler: [C, X] });
    assert.equal(s.ok, true);
    assert.equal(s.korunan_alanlar, undefined);
    assert.deepEqual(o.kayit("k1").ekler, [C, X]);
  });
});

describe("liste birleşimi (servis): kuyrukta art arda iki işlem", () => {
  const hazirla = () => {
    const o = kur();
    o.ekle("k1", { ekler: [X, B] });
    return { o, r: o.kayit("k1").revizyon };
  };
  it("ikinci (temeli birincinin öncesi) ekler: birincinin, PC'nin ve ikincinin eklediği kalır", () => {
    const { o, r } = hazirla();
    assert.equal(o.guncelle(TEL, "k1", r, { ekler: [X, B, A] }).ok, true);
    o.guncelle(PC, "k1", o.kayit("k1").revizyon, { ekler: [X, B, A, C] });
    assert.equal(o.guncelle(TEL, "k1", r, { ekler: [X, B, A, D] }).ok, true);
    assert.deepEqual(o.kayit("k1").ekler, [X, B, A, C, D]);
  });
  it("ikinci birincinin eklediğini geri alır: çıkar (cihazın kendi satırı tabana işlenir)", () => {
    const { o, r } = hazirla();
    o.guncelle(TEL, "k1", r, { ekler: [X, B, A] });
    o.guncelle(PC, "k1", o.kayit("k1").revizyon, { ekler: [X, B, A, C] });
    o.guncelle(TEL, "k1", r, { ekler: [X, B] });
    assert.deepEqual(o.kayit("k1").ekler, [X, B, C]);
  });
  it("PC birincinin eklediğini çıkardı: ikinci onu geri getirmez", () => {
    const { o, r } = hazirla();
    o.guncelle(TEL, "k1", r, { ekler: [X, B, A] });
    o.guncelle(PC, "k1", o.kayit("k1").revizyon, { ekler: [X, B] });
    o.guncelle(TEL, "k1", r, { ekler: [X, B, A, D] });
    assert.deepEqual(o.kayit("k1").ekler, [X, B, D]);
  });
  it("birinci reddedilir: ikinci birincinin iyimser eklemesini taşır ve ekler (ret nedeni sürüyorsa o da reddedilir)", () => {
    const { o, r } = hazirla();
    // Birinci: bilinmeyen dilim yüzünden kalıcı ret, hiçbir şey yazılmaz.
    const s1 = o.guncelle(TEL, "k1", r, {
      ekler: [X, B, A],
      zaman: { kesinlik: "an", tarih: "2026-11-26", saat: "15:00", saat_dilimi: "Mars/Olympus" },
    });
    assert.equal(s1.code, "saat_dilimi_bilinmiyor");
    assert.equal(o.guncelle(TEL, "k1", r, { ekler: [X, B, A, D] }).ok, true);
    assert.deepEqual(o.kayit("k1").ekler, [X, B, A, D]);
  });
});

describe("liste birleşimi (servis): sınır", () => {
  it("birleşim EK_ADET'i aşarsa tutarsiz_kayit + kural (sonuçta ve günlükte), kayıt değişmez, sonuç kalıcı", () => {
    const o = kur();
    const alti = Array.from({ length: 6 }, (_, i) => ek(`t${i}`));
    o.ekle("k1", { ekler: alti });
    const r = o.kayit("k1").revizyon;
    o.guncelle(PC, "k1", r, { ekler: [...alti, C] });
    const once = o.kayit("k1");
    const s = o.guncelle(TEL, "k1", r, { ekler: [...alti, A, D] }, "i_sinir");
    assert.deepEqual(s, { ok: false, kayit_id: "k1", code: "tutarsiz_kayit", kural: "ek_siniri" });
    assert.deepEqual(o.kayit("k1"), once);
    const satir = o.gunluk.bul("liste_birlesimi_reddi")[0];
    assert.equal(satir?.alanlar?.kural, "ek_siniri");
    // Aynı islem_id: aynı kalıcı sonuç (ret listesine içeriğiyle düşen işlem yeniden yollansa da).
    assert.deepEqual(o.guncelle(TEL, "k1", r, { ekler: [...alti, A, D] }, "i_sinir"), s);
    // Kural tekrarsızlık kaydının kendisindedir (yeniden hesaplanmaz): depodan okunan gövde aynı.
    assert.deepEqual(o.depo.ajandaIslemSonucuBul(TEL, "i_sinir"), s);
    // Tekrar başka gövdeyle gelse de (sınır artık aşılmasa da) aynı kalıcı sonuç, aynı kural.
    assert.deepEqual(o.guncelle(TEL, "k1", r, { ekler: [A] }, "i_sinir"), s);
  });
  it("bağlantı sınırı: baglanti_siniri", () => {
    const o = kur();
    const bes = Array.from({ length: 5 }, (_, i) => bag(`t${i}`));
    o.ekle("k1", { baglantilar: bes });
    const r = o.kayit("k1").revizyon;
    o.guncelle(PC, "k1", r, { baglantilar: [...bes, ...Array.from({ length: 3 }, (_, i) => bag(`p${i}`))] });
    const s = o.guncelle(TEL, "k1", r, { baglantilar: [...bes, ...Array.from({ length: 3 }, (_, i) => bag(`q${i}`))] });
    assert.equal(s.code, "tutarsiz_kayit");
    assert.equal(s.kural, "baglanti_siniri");
    assert.equal(o.gunluk.bul("liste_birlesimi_reddi")[0]?.alanlar?.kural, "baglanti_siniri");
  });
});

describe("liste birleşimi (servis): v2 ve liste alanı taşımayan güncelleme", () => {
  it("liste alanı yoksa geçmiş hiç okunmaz, listeler aynen kalır", () => {
    const o = kur();
    o.ekle("k1", { ekler: [X, B], baglantilar: [bag("u1")] });
    o.sayac.satir = 0;
    o.sayac.cagri = 0;
    assert.equal(o.guncelle(TEL, "k1", 1, { baslik: "v2 başlık" }).ok, true);
    assert.deepEqual(o.sayac, { satir: 0, cagri: 0 });
    assert.deepEqual(o.kayit("k1").ekler, [X, B]);
    assert.deepEqual(o.kayit("k1").baglantilar, [bag("u1")]);
  });
  it("yetenek ilan edilir", () => {
    assert.ok(AJANDA_SUNULAN_YETENEKLER.includes(AJANDA_LISTE_YETENEGI));
  });
});

describe("liste birleşimi (servis): maliyet", () => {
  it("okunan geçmiş satırı: temelden sonraki satır kadar (sayfa payıyla), uzun geçmişte üst sınır ve yalnız ekle", () => {
    const o = kur();
    o.ekle("k1", { ekler: [X] });
    const dogum = o.kayit("k1").revizyon;
    // Uzun geçmiş: 600 değişiklik, her biri bütün v3 alanlarını taşımasa da satır yazar.
    for (let i = 0; i < 600; i++) o.guncelle(PC, "k1", o.kayit("k1").revizyon, { baslik: `b${i}` });
    const olc = (temel: number, ekler: AjandaEki[]) => {
      o.sayac.satir = 0;
      o.sayac.cagri = 0;
      const t0 = performance.now();
      const s = o.guncelle(TEL, "k1", temel, { ekler });
      return { s, ...o.sayac, ms: performance.now() - t0 };
    };
    const guncel = o.kayit("k1").revizyon;
    const tazeTemel = olc(guncel, [X, A]);
    assert.equal(tazeTemel.satir, 1, "temel güncel: tek satır");
    const on = olc(o.kayit("k1").revizyon - 10, [X, A, B]);
    assert.equal(on.satir, 11, "10 satır geride: 11 satır");
    const enKotu = olc(dogum, [X]);
    assert.ok(enKotu.satir <= AJANDA_LISTE_TABAN_SATIR + 16, `en kötü: ${enKotu.satir}`);
    assert.ok(enKotu.satir > AJANDA_LISTE_TABAN_SATIR);
    // Üst sınır aşıldı: yalnız ekle; telefonun çıkardığı A ve B kalır, bildirilir.
    assert.deepEqual(enKotu.s.korunan_alanlar, ["ekler"]);
    assert.deepEqual(o.kayit("k1").ekler, [X, A, B]);
    assert.equal(o.gunluk.bul("liste_tabani_yok")[0]?.alanlar?.neden, "gecmis_cok_uzun");
    // Ölçüm: test çıktısında görünür.
    console.log(`liste tabanı maliyeti: taze ${tazeTemel.satir} satır/${tazeTemel.cagri} sorgu, 10 geride ${on.satir}/${on.cagri}, en kötü ${enKotu.satir}/${enKotu.cagri} (${enKotu.ms.toFixed(1)} ms)`);
  });
});

/**
 * Aracın ve arka planın satırı: depoya doğrudan (araç yolu birleşime girmez; araç `ekler` yazamaz, bu satır
 * yalnız geçmişteki yazarın taban kurulumunda dışlandığını sınamak içindir). `yazar` dışlanması gereken her yolu sınamak için serbest.
 */
const dogrudanYaz = (o: ReturnType<typeof kur>, id: string, yazar: AjandaYazar, ekler: AjandaEki[]) => {
  const k = o.kayit(id);
  const { revizyon: _r, guncelleme_ms: _g, ...govde } = k;
  o.depo.ajandaDegisiklikYaz({
    kayit: { ...govde, ekler },
    girdi: { islem: "guncelle", yazar, onceki: { ekler: k.ekler ?? null }, sonraki: { ekler } },
    ts_ms: T0,
  });
};
const ARAC: AjandaYazar = { yol: "sohbet_araci", tur_kokeni: "insan", sohbet_id: "ana" };
const ARKA: AjandaYazar = { yol: "arka_plan", tur_kokeni: "sentetik", sohbet_id: "ana" };
const E = ek("E");
const F = ek("F");

describe("liste birleşimi (servis): kuyruk dizileri, araya öteki cihaz, araç ve arka plan yazar", () => {
  // Telefon [X,B]'yi (rev r) görür; birinci ve ikinci işlemin ikisinin de temeli r'dir (ikinci, birincinin
  // sonucunu görmeden kuyruktan yollanır). Araya PC (öteki cihaz, elle) C, araç E, arka plan F ekler.
  const hazirla = () => {
    const o = kur();
    o.ekle("k1", { ekler: [X, B] });
    return { o, r: o.kayit("k1").revizyon };
  };
  const araya = (o: ReturnType<typeof kur>) => {
    const k = o.kayit("k1");
    assert.equal(o.guncelle(PC, "k1", k.revizyon, { ekler: [...(k.ekler ?? []), C] }).ok, true);
    dogrudanYaz(o, "k1", ARAC, [...(o.kayit("k1").ekler ?? []), E]);
    dogrudanYaz(o, "k1", ARKA, [...(o.kayit("k1").ekler ?? []), F]);
  };

  it("ekle → çıkar: ikinci birincinin eklediğini çıkarır; arayı yazanların C, E, F'si kalır", () => {
    const { o, r } = hazirla();
    assert.equal(o.guncelle(TEL, "k1", r, { ekler: [X, B, A] }).ok, true);
    araya(o);
    const s = o.guncelle(TEL, "k1", r, { ekler: [X, B] });
    assert.equal(s.ok, true);
    assert.equal(s.korunan_alanlar, undefined);
    assert.deepEqual(o.kayit("k1").ekler, [X, B, C, E, F]);
  });

  it("çıkar → yeniden ekle: ikinci birincinin çıkardığını geri getirir; C, E, F kalır", () => {
    const { o, r } = hazirla();
    assert.equal(o.guncelle(TEL, "k1", r, { ekler: [X] }).ok, true);
    araya(o);
    const s = o.guncelle(TEL, "k1", r, { ekler: [X, B] });
    assert.equal(s.ok, true);
    assert.equal(s.korunan_alanlar, undefined);
    assert.deepEqual(o.kayit("k1").ekler, [X, C, E, F, B]);
  });

  it("çıkarmayı öteki cihaz yaptıysa (kendi satırı değil) ikinci geri getirmez", () => {
    const { o, r } = hazirla();
    assert.equal(o.guncelle(TEL2, "k1", r, { ekler: [X] }).ok, true);
    araya(o);
    assert.equal(o.guncelle(TEL, "k1", r, { ekler: [X, B, D] }).ok, true);
    assert.deepEqual(o.kayit("k1").ekler, [X, C, E, F, D]);
  });

  /**
   * Bilinen yan etki (bilinçli): birinci servis tarafında uygulandı ama telefon sonucunu alamadı ve işlemi
   * ret listesine düşürdü (kopmada deneme sınırı). Telefon iyimser A'yı geri alıp ikinciyi A'sız yollarsa,
   * birincinin satırı aynı cihazın kendi satırı olarak tabana işlendiği için A tabanda, gelende yoktur: ikinci
   * A'yı ÇIKARIR. Servisin bakışıyla bu tutarlıdır (telefonun yolladığı son hal kazanır, birincinin etkisi
   * telefonun gösterdiği hale iner); öteki yazarların eklediği düşmez. Ret listesindeki birinci aynı
   * `islem_id` ile yeniden yollanırsa tekrarsızlık kaydı eski `ok`'u döndürür, A geri gelmez.
   */
  it("birinci uygulandı ama telefonda ret listesine düştü: ikinci (A'sız) A'yı çıkarır; tekrar A'yı geri getirmez", () => {
    const { o, r } = hazirla();
    const s1 = o.guncelle(TEL, "k1", r, { ekler: [X, B, A] }, "i_birinci");
    assert.equal(s1.ok, true);
    araya(o);
    assert.equal(o.guncelle(TEL, "k1", r, { ekler: [X, B, D] }).ok, true);
    assert.deepEqual(o.kayit("k1").ekler, [X, B, C, E, F, D]);
    // Ret listesinden aynı islem_id ile yeniden: kalıcı sonuç aynı, kayıt değişmez.
    const once = o.kayit("k1");
    assert.deepEqual(o.guncelle(TEL, "k1", r, { ekler: [X, B, A] }, "i_birinci"), s1);
    assert.deepEqual(o.kayit("k1"), once);
  });

  it("birinci uygulandı, telefon iyimser A'yı tutup ikinciyi A'lı yollarsa A kalır", () => {
    const { o, r } = hazirla();
    assert.equal(o.guncelle(TEL, "k1", r, { ekler: [X, B, A] }).ok, true);
    araya(o);
    assert.equal(o.guncelle(TEL, "k1", r, { ekler: [X, B, A, D] }).ok, true);
    assert.deepEqual(o.kayit("k1").ekler, [X, B, A, C, E, F, D]);
  });
});

describe("liste birleşimi (servis): 'kendi satırı' yalnız o kaydın, aynı cihazın elle satırıdır", () => {
  it("aynı cihazın başka kayıttaki satırı tabana işlenmez", () => {
    const o = kur();
    o.ekle("k1", { ekler: [X, B] });
    const r = o.kayit("k1").revizyon;
    o.ekle("k2", { ekler: [X] });
    // Telefon k2'ye A ekler (aynı ek_id'li öğe, aynı cihaz, k1'in temelinden sonra).
    assert.equal(o.guncelle(TEL, "k2", o.kayit("k2").revizyon, { ekler: [X, A] }).ok, true);
    // PC k1'e A ekler; telefon A'yı görmeden k1'i (temel r) D ile yollar.
    assert.equal(o.guncelle(PC, "k1", o.kayit("k1").revizyon, { ekler: [X, B, A] }).ok, true);
    const s = o.guncelle(TEL, "k1", r, { ekler: [X, B, D] });
    assert.equal(s.ok, true);
    assert.equal(s.korunan_alanlar, undefined);
    assert.deepEqual(o.kayit("k1").ekler, [X, B, A, D], "PC'nin A'sı düşmez");
  });
  it("aracın, PC aracının ve arka planın satırı (aynı kayıt) tabana işlenmez", () => {
    const PC_ARACI: AjandaYazar = { yol: "pc_araci", tur_kokeni: "insan", oturum_id: "oturum_1" };
    for (const yazar of [ARAC, ARKA, PC_ARACI]) {
      const o = kur();
      o.ekle("k1", { ekler: [X, B] });
      const r = o.kayit("k1").revizyon;
      dogrudanYaz(o, "k1", yazar, [X, B, A]);
      assert.equal(o.guncelle(TEL, "k1", r, { ekler: [X, B, D] }).ok, true);
      assert.deepEqual(o.kayit("k1").ekler, [X, B, A, D], yazar.yol);
    }
  });
});

describe("liste birleşimi (servis): taban yok, korunan_alanlar ve v2'ye uyarlama", () => {
  const hazirla = () => {
    const o = kur();
    o.ekle("k1", { ekler: [X, B], baglantilar: [bag("u1"), bag("u2")] });
    return { o, ileride: o.kayit("k1").revizyon + 5 };
  };
  const v2ye = (s: AjandaIslemSonucuGovdesi) => {
    const u = ajandaAsagiSurume({ v: AJANDA_SURUMU, type: "islem_sonucu", islem_id: "i_x", ...s } as AjandaAsagi, 2);
    assert.ok(u.ok);
    return (u.mesaj as { korunan_alanlar?: unknown }).korunan_alanlar;
  };
  it("yalnız baglantilar'da çıkarma bastırıldı: korunan_alanlar [baglantilar]; v2'de []", () => {
    const { o, ileride } = hazirla();
    const s = o.guncelle(TEL, "k1", ileride, { ekler: [X, B, A], baglantilar: [bag("u1")] });
    assert.deepEqual(s.korunan_alanlar, ["baglantilar"]);
    assert.deepEqual(o.kayit("k1").baglantilar, [bag("u1"), bag("u2")]);
    assert.deepEqual(o.kayit("k1").ekler, [X, B, A]);
    assert.deepEqual(v2ye(s), []);
  });
  it("iki alanda bastırıldı: kanonik sırada [baglantilar, ekler]; geçmiş satırında da; v2'de []", () => {
    const { o, ileride } = hazirla();
    // Çıkarmalar bastırılır, eklemeler (A, u3) uygulanır: satır yazılır.
    const s = o.guncelle(TEL, "k1", ileride, { ekler: [X, A], baglantilar: [bag("u2"), bag("u3")] });
    assert.deepEqual(s.korunan_alanlar, ["baglantilar", "ekler"]);
    assert.deepEqual(o.kayit("k1").ekler, [X, B, A]);
    assert.deepEqual(o.kayit("k1").baglantilar, [bag("u1"), bag("u2"), bag("u3")]);
    assert.deepEqual(o.depo.ajandaGecmisi({ kayit_id: "k1", adet: 1 })[0]!.korunan_alanlar, ["baglantilar", "ekler"]);
    assert.deepEqual(v2ye(s), []);
  });
});

describe("liste birleşimi (servis): AJANDA_LISTE_TABAN_SATIR sınırı uçtan uca", () => {
  // Temelden sonra tam `n` satır; telefon B'yi çıkarıp A ekler. 128'de taban kurulur (çıkarma uygulanır),
  // 129'da `gecmis_cok_uzun` ile yalnız ekle. `arali`: araya başka kaydın satırları girer (revizyonlar ardışık değil).
  const dene = (n: number, arali: boolean) => {
    const o = kur();
    o.ekle("k1", { ekler: [X, B] });
    o.ekle("k2", {});
    const r = o.kayit("k1").revizyon;
    for (let i = 0; i < n; i++) {
      o.guncelle(PC, "k1", o.kayit("k1").revizyon, { baslik: `b${i}` });
      if (arali) o.guncelle(PC, "k2", o.kayit("k2").revizyon, { baslik: `c${i}` });
    }
    o.sayac.satir = 0;
    const s = o.guncelle(TEL, "k1", r, { ekler: [X, A] });
    return { o, s, okunan: o.sayac.satir };
  };
  for (const arali of [false, true]) {
    const ek_ = arali ? " (araya başka kayıt)" : "";
    it(`${AJANDA_LISTE_TABAN_SATIR} satır: taban kurulur${ek_}`, () => {
      const { o, s, okunan } = dene(AJANDA_LISTE_TABAN_SATIR, arali);
      assert.equal(s.ok, true);
      assert.equal(s.korunan_alanlar, undefined);
      assert.deepEqual(o.kayit("k1").ekler, [X, A]);
      assert.equal(o.gunluk.bul("liste_tabani_yok").length, 0);
      assert.ok(okunan >= AJANDA_LISTE_TABAN_SATIR + 1 && okunan <= AJANDA_LISTE_TABAN_SATIR + 16, `okunan ${okunan}`);
    });
    it(`${AJANDA_LISTE_TABAN_SATIR + 1} satır: gecmis_cok_uzun, yalnız ekle${ek_}`, () => {
      const { o, s, okunan } = dene(AJANDA_LISTE_TABAN_SATIR + 1, arali);
      assert.equal(s.ok, true);
      assert.deepEqual(s.korunan_alanlar, ["ekler"]);
      assert.deepEqual(o.kayit("k1").ekler, [X, B, A]);
      assert.equal(o.gunluk.bul("liste_tabani_yok")[0]?.alanlar?.neden, "gecmis_cok_uzun");
      assert.ok(okunan <= AJANDA_LISTE_TABAN_SATIR + 16, `okunan ${okunan}`);
    });
  }
});

describe("geri alma yarış penceresi", () => {
  // Telefon geri almada birleşmiş listeyi (taban: atma anı, gelen: atılan liste) kaydın o anki revizyonu R'yi
  // `temel_revizyon` yaparak yollar. Pencere: telefonun birleşimi hesapladığı an ile servisin işlediği an.
  const hazirla = (arac = false) => {
    const o = kur(arac);
    o.ekle("k1", { ekler: [X, B] });
    return { o, r: o.kayit("k1").revizyon };
  };

  it("öteki cihaz pencerede C ekler: telefonun işlemi C'yi düşürmez, sonuç [X,B,C,A]", () => {
    const { o, r } = hazirla();
    // Telefon [X,B,A]'yı temel R ile hazırlar; yollamadan önce PC C ekler (R+1).
    assert.equal(o.guncelle(PC, "k1", r, { ekler: [X, B, C] }).ok, true);
    assert.equal(o.kayit("k1").revizyon, r + 1);
    const s = o.guncelle(TEL, "k1", r, { ekler: [X, B, A] });
    assert.equal(s.ok, true);
    assert.equal(s.korunan_alanlar, undefined);
    assert.deepEqual(o.kayit("k1").ekler, [X, B, C, A]);
  });

  it("asistan aracı pencerede bağlantı ekler (baglanti_ekle): telefonun işlemi onu düşürmez", async () => {
    const { o, r } = hazirla(true);
    const bagA = bag("a");
    const bagC = bag("c");
    // Telefon bağlantı eklenmiş hali (temel R, [] -> [a]) hazırlar; araya araç c'yi ekler.
    const isleyici = o.ajanda.araclar.ajanda_guncelle as (g: unknown, b: unknown, s: AbortSignal) => Promise<{ ok: boolean; deger?: { sonuc?: string } }>;
    const g = await isleyici(
      { kayit_id: "k1", degisiklik: { baglanti_ekle: [bagC] } },
      { rol: "ana_oturum", sohbet_id: "ana", nesil: 3 },
      new AbortController().signal,
    );
    assert.ok(g.ok && g.deger?.sonuc === "guncellendi", JSON.stringify(g));
    assert.deepEqual(o.kayit("k1").baglantilar, [bagC]);
    assert.equal(o.guncelle(TEL, "k1", r, { baglantilar: [bagA] }).ok, true);
    assert.deepEqual(o.kayit("k1").baglantilar, [bagC, bagA]);
    assert.deepEqual(o.kayit("k1").ekler, [X, B], "ekler dokunulmadan kalır");
  });

  it("öteki cihaz pencerede X'i çıkarır: X çıkmış kalır, telefonun işlemi X'i geri getirmez", () => {
    const { o, r } = hazirla();
    assert.equal(o.guncelle(PC, "k1", r, { ekler: [B] }).ok, true);
    // Telefon geri almada [X,B,A] yollar (X'i görmüş, değiştirmemiş).
    const s = o.guncelle(TEL, "k1", r, { ekler: [X, B, A] });
    assert.equal(s.ok, true);
    assert.deepEqual(o.kayit("k1").ekler, [B, A]);
  });

  it("pencerede değişiklik yoksa sonuç telefonun birleşmiş listesinin kendisidir (önizleme ile servis örtüşür)", () => {
    const { o, r } = hazirla();
    const birlesmis = [X, B, A];
    const s = o.guncelle(TEL, "k1", r, { ekler: birlesmis });
    assert.equal(s.ok, true);
    assert.equal(s.korunan_alanlar, undefined);
    assert.deepEqual(o.kayit("k1").ekler, birlesmis);
  });
});
