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
/** `yuvalar`: yuva adı → o yuvanın güncel sürümü (telefonun o yuvaya yolladığı son görünümün sırası). */
const dizin = (sira: number, yuvalar: Record<string, number>): J => ({
  v: 1,
  tur: "dizin",
  sira,
  yuvalar: Object.entries(yuvalar).map(([yuva_adi, s]) => ({ yuva_adi, sira: s })),
});
const basit = (tur: string, sira: number, ek: J = {}): J => ({ v: 1, tur, sira, ...ek });

const sirali = (o: J): J => Object.fromEntries(Object.keys(o).sort().map((k) => [k, o[k]]));
const durum = (
  taban: number,
  d: { dizin?: [number, J]; son_sira?: J; gorunumler?: J; semalar?: [number, string[]] } = {},
): J => ({
  durum: "bagli",
  taban,
  dizin: { sira: d.dizin?.[0] ?? 0, yuvalar: sirali(d.dizin?.[1] ?? {}) },
  son_sira: d.son_sira ?? {},
  gorunumler: d.gorunumler ?? {},
  semalar: { sira: d.semalar?.[0] ?? 0, liste: d.semalar?.[1] ?? [] },
});
/** Sınama değeri: `tanisma_tamam.n` (16 bayt, base64). */
const N_ORNEK = "AAECAwQFBgcICQoLDA0ODw==";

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
    ], { [T]: durum(0, { dizin: [5, {}], son_sira: { [A]: 6, [B]: 5, [C]: 8 }, gorunumler: { [A]: 6, [C]: 8 } }) }),

    s("dizin düşürülen silmeyi onarır", "ipad", { [T]: durum(0) }, [
      [T, gor(2, A), "uygulandi"],
      [T, gor(3, B), "uygulandi"],
      [T, gor(4, C), "uygulandi"],
      [T, dizin(6, { [C]: 4, [A]: 2 }), "uygulandi"],
      [T, gor(5, B), "yok_sayildi"],
      [T, gor(5, E), "yok_sayildi"],
      [T, gor(7, B), "uygulandi"],
      [T, dizin(9, { [C]: 4 }), "uygulandi"],
      [T, dizin(8, { [A]: 2, [B]: 7, [C]: 4 }), "yok_sayildi"],
    ], { [T]: durum(0, { dizin: [9, { [C]: 4 }], son_sira: { [A]: 9, [B]: 9, [C]: 4 }, gorunumler: { [C]: 4 } }) }),

    // Telefon "unut" deyince E'yi yeniden üretti (sıra 5); aracı yalnız o görünümü düşürdü. Dizin güncel sürümü (5)
    // bildirdiği için eski sayfa (2) artık gösterilmez; aracının sakladığı ara sürüm (3) de geçmez.
    s("dizin sürümü: düşürülen güncellemenin eskisi gösterilmez", "ipad", { [T]: durum(0) }, [
      [T, gor(2, E), "uygulandi"],
      [T, gor(4, C), "uygulandi"],
      [T, dizin(6, { [E]: 5, [C]: 4 }), "uygulandi"],
      [T, gor(3, E), "yok_sayildi"],
    ], { [T]: durum(0, { dizin: [6, { [E]: 5, [C]: 4 }], son_sira: { [C]: 4, [E]: 2 }, gorunumler: { [C]: 4 } }) }),

    s("dizin sürümü: geç gelen güncel sürüm saklanır", "ipad", { [T]: durum(0) }, [
      [T, gor(2, E), "uygulandi"],
      [T, dizin(6, { [E]: 5 }), "uygulandi"],
      [T, gor(5, E), "uygulandi"],
      [T, dizin(6, { [E]: 5 }), "uygulandi"],
    ], { [T]: durum(0, { dizin: [6, { [E]: 5 }], son_sira: { [E]: 5 }, gorunumler: { [E]: 5 } }) }),

    s("ayrılma her şeyi siler", "ipad", { [T]: durum(0) }, [
      [T, gor(2, A), "uygulandi"],
      [T, basit("ayrilma", 3), "uygulandi"],
      [T, gor(4, A), "gonderen_tanimsiz"],
    ], {}),

    s("katılan: tanisma_tamam bağı kurar, taban eskiyi keser", "ipad", { [T]: { ...durum(0), durum: "bekliyor", tid } }, [
      [T, gor(50, A), "yok_sayildi"],
      [T, basit("tanisma_tamam", 59, { tid: "0123456789abcdef", n: N_ORNEK }), "yok_sayildi"],
      [T, basit("tanisma_tamam", 60, { tid, n: N_ORNEK }), "uygulandi"],
      [T, gor(55, A), "yok_sayildi"],
      [T, gor(61, A), "uygulandi"],
      [T, basit("tanisma_tamam", 62, { tid, n: N_ORNEK }), "yok_sayildi"],
    ], { [T]: durum(60, { son_sira: { [A]: 61 }, gorunumler: { [A]: 61 } }) }),

    s("yeniden bağlanınca önceki bağın ayrılması geçmez", "ipad", { [T]: durum(100) }, [
      [T, basit("ayrilma", 90), "yok_sayildi"],
      [T, gor(101, A), "uygulandi"],
    ], { [T]: durum(100, { son_sira: { [A]: 101 }, gorunumler: { [A]: 101 } }) }),

    s("bilinmeyen tür yok sayılır, yetenek şema listesini, tazele_iste hiçbir şeyi değiştirmez", "ipad", { [T]: durum(0) }, [
      [T, basit("cihaz_tanit", 3), "yok_sayildi"],
      [T, basit("yetenek", 4, { semalar: ["kulis-gun-1"] }), "uygulandi"],
      [T, basit("tazele_iste", 5), "uygulandi"],
    ], { [T]: durum(0, { semalar: [4, ["kulis-gun-1"]] }) }),

    s("tanıtan: tanisma bağı kurar, şema listesini alır", "telefon", {}, [
      [k.ipad, basit("tazele_iste", 1), "gonderen_tanimsiz"],
      [k.ipad, { ...tanisma, sira: 3 }, "uygulandi"],
      [k.ipad, basit("tazele_iste", 2), "yok_sayildi"],
      [k.ipad, basit("tazele_iste", 4), "uygulandi"],
    ], { [k.ipad]: durum(3, { semalar: [3, tanisma.semalar as string[]] }) }),

    // Aracı eski yetenek zarfını geciktirip yenisinden sonra verirse telefon eski şema listesine dönmez.
    s("sıra dışı yetenek: eski şema listesi yenisinin yerine geçmez", "telefon", {}, [
      [k.ipad, { ...tanisma, sira: 3 }, "uygulandi"],
      [k.ipad, basit("yetenek", 6, { semalar: ["kulis-gun-2", "ezber-1"] }), "uygulandi"],
      [k.ipad, basit("yetenek", 5, { semalar: ["kulis-gun-1"] }), "yok_sayildi"],
    ], { [k.ipad]: durum(3, { semalar: [6, ["kulis-gun-2", "ezber-1"]] }) }),

    // Bağlıyken geçerli tanisma (yeniden tanışma) durumu ilk tanışmadaki gibi kurar: görünümler, dizin ve şema listesi dahil.
    s("yeniden tanışma durumu sıfırlar, şema listesini yeniler", "telefon", {
      [k.ipad]: durum(3, { dizin: [7, { [A]: 5 }], son_sira: { [A]: 5 }, gorunumler: { [A]: 5 }, semalar: [6, ["kulis-gun-2"]] }),
    }, [
      [k.ipad, { ...tanisma, sira: 10 }, "uygulandi"],
      [k.ipad, basit("yetenek", 9, { semalar: ["ezber-1"] }), "yok_sayildi"],
      [k.ipad, gor(8, A), "yok_sayildi"],
    ], { [k.ipad]: durum(10, { semalar: [10, tanisma.semalar as string[]] }) }),

    s("iki telefon birbirinden bağımsız", "ipad", { [T]: durum(0), [k.ikinci_telefon]: durum(0) }, [
      [T, gor(5, A), "uygulandi"],
      [k.ikinci_telefon, gor(3, A), "uygulandi"],
      [k.ikinci_telefon, hepsi(6), "uygulandi"],
    ], {
      [T]: durum(0, { son_sira: { [A]: 5 }, gorunumler: { [A]: 5 } }),
      [k.ikinci_telefon]: durum(0, { dizin: [6, {}], son_sira: { [A]: 6 } }),
    }),
  ];
}
