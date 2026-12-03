/**
 * `turne-alici.json` senaryoları. Her adımın sonucu ve son durum burada elle yazılır (başvuru alıcısından
 * hesaplanmaz); `test/turne-vektor.test.ts` başvuru alıcısının aynı sonuca vardığını sınar.
 */
type J = Record<string, unknown>;
type Kimlikler = { telefon: string; ipad: string; ikinci_telefon: string };

const gor = (sira: number, yuva_adi: string): J => ({
  v: 1,
  tur: "gorunum",
  sira,
  yuva_adi,
  sema: "kulis-gun-1",
  uretim_ms: 1796288000000 + sira,
  veri_son_ms: null,
  govde: {},
});
const sil = (sira: number, yuvalar: string[]): J => ({ v: 1, tur: "gorunum_sil", sira, yuvalar });
const hepsi = (sira: number): J => ({ v: 1, tur: "gorunum_sil", sira, hepsi: true });
const dizin = (sira: number, yuvalar: string[]): J => ({ v: 1, tur: "dizin", sira, yuvalar });
const basit = (tur: string, sira: number, ek: J = {}): J => ({ v: 1, tur, sira, ...ek });

const durum = (taban: number, d: { dizin?: [number, string[]]; son_sira?: J; gorunumler?: J } = {}): J => ({
  durum: "bagli",
  taban,
  dizin: { sira: d.dizin?.[0] ?? 0, yuvalar: d.dizin?.[1] ?? [] },
  son_sira: d.son_sira ?? {},
  gorunumler: d.gorunumler ?? {},
});

const A = "kulis/gun/2026-12-01";
const B = "kulis/gun/2026-12-02";
const C = "kulis/genel";
const D = "kulis/hafta/2026-11-30";
const E = "ezber/sayfa";

export function senaryolar(k: Kimlikler, tid: string, tanisma: J): J[] {
  const T = k.telefon;
  const s = (ad: string, kendi: "ipad" | "telefon", baslangic: J, adimlar: [string, J, string][], son_durum: J): J => ({
    ad,
    kendi,
    baslangic,
    adimlar: adimlar.map(([gonderen, icerik, sonuc]) => ({ gonderen, icerik, sonuc })),
    son_durum,
  });
  return [
    s("sıra dışı varış", "ipad", { [T]: durum(10) }, [
      [T, gor(15, A), "uygulandi"],
      [T, gor(12, A), "yok_sayildi"],
      [T, gor(13, B), "uygulandi"],
    ], { [T]: durum(10, { son_sira: { [A]: 15, [B]: 13 }, gorunumler: { [A]: 15, [B]: 13 } }) }),

    s("yeniden oynatma ve taban altı", "ipad", { [T]: durum(10) }, [
      [T, gor(11, A), "uygulandi"],
      [T, gor(11, A), "yok_sayildi"],
      [T, basit("ayrilma", 5), "yok_sayildi"],
    ], { [T]: durum(10, { son_sira: { [A]: 11 }, gorunumler: { [A]: 11 } }) }),

    s("mezar: silinen yuvayı eski zarf diriltemez", "ipad", { [T]: durum(0) }, [
      [T, gor(4, A), "uygulandi"],
      [T, sil(6, [A]), "uygulandi"],
      [T, gor(5, A), "yok_sayildi"],
      [T, gor(7, A), "uygulandi"],
      [T, sil(8, [C]), "uygulandi"],
      [T, gor(3, C), "yok_sayildi"],
    ], { [T]: durum(0, { son_sira: { [A]: 7, [C]: 8 }, gorunumler: { [A]: 7 } }) }),

    s("hepsi eşiği ve sıra dışı varış", "ipad", { [T]: durum(0) }, [
      [T, gor(2, A), "uygulandi"],
      [T, gor(3, B), "uygulandi"],
      [T, gor(8, C), "uygulandi"],
      [T, hepsi(5), "uygulandi"],
      [T, gor(4, D), "yok_sayildi"],
      [T, gor(6, A), "uygulandi"],
      [T, hepsi(1), "yok_sayildi"],
    ], { [T]: durum(0, { dizin: [5, []], son_sira: { [A]: 6, [B]: 5, [C]: 8 }, gorunumler: { [A]: 6, [C]: 8 } }) }),

    s("dizin düşürülen silmeyi onarır", "ipad", { [T]: durum(0) }, [
      [T, gor(2, A), "uygulandi"],
      [T, gor(3, B), "uygulandi"],
      [T, gor(4, C), "uygulandi"],
      [T, dizin(6, [C, A]), "uygulandi"],
      [T, gor(5, B), "yok_sayildi"],
      [T, gor(5, E), "yok_sayildi"],
      [T, gor(7, B), "uygulandi"],
      [T, dizin(9, [C]), "uygulandi"],
      [T, dizin(8, [A, B, C]), "yok_sayildi"],
    ], { [T]: durum(0, { dizin: [9, [C]], son_sira: { [A]: 9, [B]: 9, [C]: 4 }, gorunumler: { [C]: 4 } }) }),

    s("ayrılma her şeyi siler", "ipad", { [T]: durum(0) }, [
      [T, gor(2, A), "uygulandi"],
      [T, basit("ayrilma", 3), "uygulandi"],
      [T, gor(4, A), "gonderen_tanimsiz"],
    ], {}),

    s("katılan: tanisma_tamam bağı kurar, taban eskiyi keser", "ipad", { [T]: { ...durum(0), durum: "bekliyor", tid } }, [
      [T, gor(50, A), "yok_sayildi"],
      [T, basit("tanisma_tamam", 59, { tid: "0123456789abcdef" }), "yok_sayildi"],
      [T, basit("tanisma_tamam", 60, { tid }), "uygulandi"],
      [T, gor(55, A), "yok_sayildi"],
      [T, gor(61, A), "uygulandi"],
      [T, basit("tanisma_tamam", 62, { tid }), "yok_sayildi"],
    ], { [T]: durum(60, { son_sira: { [A]: 61 }, gorunumler: { [A]: 61 } }) }),

    s("yeniden bağlanınca önceki bağın ayrılması geçmez", "ipad", { [T]: durum(100) }, [
      [T, basit("ayrilma", 90), "yok_sayildi"],
      [T, gor(101, A), "uygulandi"],
    ], { [T]: durum(100, { son_sira: { [A]: 101 }, gorunumler: { [A]: 101 } }) }),

    s("bilinmeyen tür yok sayılır, yetenek ve tazele_iste durumu değiştirmez", "ipad", { [T]: durum(0) }, [
      [T, basit("cihaz_tanit", 3), "yok_sayildi"],
      [T, basit("yetenek", 4, { semalar: ["kulis-gun-1"] }), "uygulandi"],
      [T, basit("tazele_iste", 5), "uygulandi"],
    ], { [T]: durum(0) }),

    s("tanıtan: tanisma bağı kurar", "telefon", {}, [
      [k.ipad, basit("tazele_iste", 1), "gonderen_tanimsiz"],
      [k.ipad, { ...tanisma, sira: 3 }, "uygulandi"],
      [k.ipad, basit("tazele_iste", 2), "yok_sayildi"],
      [k.ipad, basit("tazele_iste", 4), "uygulandi"],
    ], { [k.ipad]: durum(3) }),

    s("iki telefon birbirinden bağımsız", "ipad", { [T]: durum(0), [k.ikinci_telefon]: durum(0) }, [
      [T, gor(5, A), "uygulandi"],
      [k.ikinci_telefon, gor(3, A), "uygulandi"],
      [k.ikinci_telefon, hepsi(6), "uygulandi"],
    ], {
      [T]: durum(0, { son_sira: { [A]: 5 }, gorunumler: { [A]: 5 } }),
      [k.ikinci_telefon]: durum(0, { dizin: [6, []], son_sira: { [A]: 6 } }),
    }),
  ];
}
