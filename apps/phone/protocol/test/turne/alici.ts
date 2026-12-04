/**
 * Turne başvuru alıcısı: YALNIZ vektörlerin tutarlılığını sınamak için (zarfı açma sırası, QR okuma, kart
 * doğrulama, alıcı durum makinesi). Kural metni `docs/VESTIYER.md`'dedir; burası onun birebir, sade bir okumasıdır.
 */
import {
  base64Coz,
  bagIdHesapla,
  cerceveCoz,
  kanitMetni,
  kartImzaMetni,
  TURNE_ZAMAN,
  TurneKart,
  turneIcerikCoz,
  turneQrYapisiCoz,
  turneZarfYapisiCoz,
  utf8Bayt,
  zarfImzaMetni,
  zarfInfo,
  type TurneAcmaHatasi,
  type TurneQrHatasi,
} from "../../src/index.ts";
import { b64, bayt, dogrula, hex, hmac, hpkeAc, noktaGecerliMi, sha256 } from "./referans.ts";

/** Kart: şema (bag_id dahil), iki nokta eğri üstünde, imza tutuyor. */
export function kartGecerliMi(kart: unknown): kart is TurneKart {
  const s = TurneKart.safeParse(kart);
  if (!s.success) return false;
  const k = s.data;
  const imzaAcik = base64Coz(k.imza_acik)!;
  if (!noktaGecerliMi(imzaAcik.slice(26)) || !noktaGecerliMi(base64Coz(k.kutu_acik)!)) return false;
  return dogrula(imzaAcik, utf8Bayt(kartImzaMetni(k)), base64Coz(k.imza)!);
}

export const kanitHesapla = (sir: string, tid: string, tanitan: string, katilan: string): string =>
  b64(hmac(base64Coz(sir)!, utf8Bayt(kanitMetni(tid, tanitan, katilan))));

export type QrBaglami = { simdi_ms: number; kendi_bag_id: string; kendi_pc_parmak_izi: string };
/** Geçerli QR'da güvenlik kodu YOKTUR: kod tanıtanın `tanisma_tamam`'daki `n`'iyle hesaplanır (§4). */
export type QrSonucu = { gecerli: true; tanitan_bag_id: string; tid: string } | { gecerli: false; kod: TurneQrHatasi };

/** Katılanın QR adımları: yapı → saat → PC → kart → kendi kartı. */
export function qrOku(ham: string, b: QrBaglami): QrSonucu {
  const y = turneQrYapisiCoz(ham);
  if (!y.ok) return { gecerli: false, kod: y.kod };
  const qr = y.qr;
  if (qr.son < b.simdi_ms - TURNE_ZAMAN.QR_PAYI_MS) return { gecerli: false, kod: "qr_suresi_doldu" };
  if (qr.son > b.simdi_ms + TURNE_ZAMAN.QR_ILERI_MS) return { gecerli: false, kod: "qr_saat_uyusmuyor" };
  if (qr.pc !== b.kendi_pc_parmak_izi) return { gecerli: false, kod: "qr_baska_pc" };
  if (!kartGecerliMi(qr.kart)) return { gecerli: false, kod: "kart_gecersiz" };
  if (qr.kart.bag_id === b.kendi_bag_id) return { gecerli: false, kod: "kendi_karti" };
  return { gecerli: true, tanitan_bag_id: qr.kart.bag_id, tid: qr.tid };
}

export type ZarfBaglami = {
  simdi_ms: number;
  kendi: { bag_id: string; kutu_ozel: string };
  /** Güvenilen kartlar (bağlı ya da tanışma yanıtı beklenen). */
  guvenilenler: TurneKart[];
  /** Bu cihazın tanıtan olarak tuttuğu tanışmalar; `simdi_ms ≤ son + QR_PAYI_MS` olanlar canlıdır, ötekiler yok sayılır. */
  bekleyen_tanismalar: { tid: string; sir: string; son: number }[];
};
export type Gorulen = { gonderen: string; zarf_id: string }[];
export type AcmaSonucu = { ok: true; icerik: Record<string, unknown> } | { ok: false; kod: TurneAcmaHatasi };

const hata = (kod: TurneAcmaHatasi): AcmaSonucu => ({ ok: false, kod });

/** Zarfı açma sırası (`docs/VESTIYER.md` "Zarfı açma"). */
export function zarfAc(ham: string, b: ZarfBaglami, gorulen: Gorulen): AcmaSonucu {
  const y = turneZarfYapisiCoz(ham);
  if (!y.ok) return hata(y.kod);
  const z = y.zarf;
  if (z.alici !== b.kendi.bag_id) return hata("alici_degil");
  if (z.olusma_ms > b.simdi_ms + TURNE_ZAMAN.ILERI_MS || z.olusma_ms < b.simdi_ms - TURNE_ZAMAN.GERI_MS) return hata("zaman_disi");
  const sifreli = base64Coz(z.sifreli)!;
  const imzaMetni = utf8Bayt(zarfImzaMetni(z, hex(sha256(sifreli))));
  const kart = b.guvenilenler.find((k) => k.bag_id === z.gonderen);
  // Süresi geçmiş tanışma hiç yokmuş gibidir (silinmiş olsun olmasın); sınır dahil canlıdır.
  const canli = b.bekleyen_tanismalar.filter((t) => b.simdi_ms <= t.son + TURNE_ZAMAN.QR_PAYI_MS);

  if (kart !== undefined) {
    if (!dogrula(base64Coz(kart.imza_acik)!, imzaMetni, base64Coz(z.imza)!)) return hata("imza_gecersiz");
    if (gorulen.some((g) => g.gonderen === z.gonderen && g.zarf_id === z.zarf_id)) return hata("yinelenen");
  } else if (canli.length === 0) {
    return hata("gonderen_tanimsiz");
  }

  const acik = hpkeAc({ skR: base64Coz(b.kendi.kutu_ozel)!, enc: base64Coz(z.enc)!, info: utf8Bayt(zarfInfo(z)), aad: new Uint8Array(0), ct: sifreli });
  if (acik === undefined) return hata("cozulemedi");
  const j = cerceveCoz(acik.pt);
  if (j === undefined) return hata("cerceve_bozuk");
  const ic = turneIcerikCoz(j);
  if (!ic.ok) return hata("icerik_gecersiz");
  const icerik = ic.icerik;

  if (kart === undefined && icerik.tur !== "tanisma") return hata("gonderen_tanimsiz");
  if (icerik.tur === "tanisma") {
    const tk = icerik.kart;
    if (!kartGecerliMi(tk)) return hata("kart_gecersiz");
    // Güvenilen gönderende kartın imza açığı güvenilen kartınkiyle bayt bayt aynı olmalı (128 bitlik bag_id tek başına yetmez).
    if (tk.bag_id !== z.gonderen || (kart !== undefined && tk.imza_acik !== kart.imza_acik)) return hata("tanisma_gecersiz");
    if (kart === undefined && !dogrula(base64Coz(tk.imza_acik)!, imzaMetni, base64Coz(z.imza)!)) return hata("imza_gecersiz");
    const t = canli.find((x) => x.tid === icerik.tid);
    if (t === undefined) return hata("tanisma_gecersiz");
    if (icerik.kanit !== kanitHesapla(t.sir, t.tid, b.kendi.bag_id, z.gonderen)) return hata("tanisma_gecersiz");
  }
  return { ok: true, icerik };
}

// ---------------------------------------------------------------------------------------------
// Alıcı durum makinesi (açılmış içerikler üstünde)
// ---------------------------------------------------------------------------------------------

export type GonderenDurumu = {
  durum: "bekliyor" | "bagli";
  /** Yalnız `bekliyor`'da: katılanın beklediği tanışma. */
  tid?: string;
  /** Bu sıraya kadar (dahil) gelen her içerik eskidir (bağ kurulurken belirlenir). */
  taban: number;
  /** Son dizin (ya da `gorunum_sil{hepsi}` = boş dizin): yuva → o yuvanın güncel sürümü (sira). */
  dizin: { sira: number; yuvalar: Record<string, number> };
  /** Yuva başına son uygulanan sıra (görünüm ya da silme; mezar). */
  son_sira: Record<string, number>;
  /** Saklanan görünümler: yuva → sıra. */
  gorunumler: Record<string, number>;
  /** Gönderenin son bildirdiği şema listesi ve sırası (`tanisma` ya da `yetenek`); eski sıralı `yetenek` geçmez. */
  semalar: { sira: number; liste: string[] };
};
export type AliciDurumu = Record<string, GonderenDurumu>;
export type AdimSonucu = "uygulandi" | "yok_sayildi" | "gonderen_tanimsiz";

const yeniBagli = (taban: number, semalar: GonderenDurumu["semalar"] = { sira: 0, liste: [] }): GonderenDurumu => ({
  durum: "bagli",
  taban,
  dizin: { sira: 0, yuvalar: {} },
  son_sira: {},
  gorunumler: {},
  semalar,
});

export function adim(durum: AliciDurumu, gonderen: string, ic: Record<string, unknown>): AdimSonucu {
  const sira = ic.sira as number;
  const tur = ic.tur as string;
  const g = durum[gonderen];
  if (g === undefined) {
    if (tur !== "tanisma") return "gonderen_tanimsiz";
    durum[gonderen] = yeniBagli(sira, { sira, liste: ic.semalar as string[] });
    return "uygulandi";
  }
  if (g.durum === "bekliyor") {
    if (tur !== "tanisma_tamam" || ic.tid !== g.tid) return "yok_sayildi";
    durum[gonderen] = yeniBagli(sira);
    return "uygulandi";
  }
  if (sira <= g.taban) return "yok_sayildi";
  switch (tur) {
    case "gorunum": {
      const y = ic.yuva_adi as string;
      if (sira <= (g.son_sira[y] ?? 0)) return "yok_sayildi";
      if (sira < g.dizin.sira) {
        // Dizinden eski: yalnız dizinde olan ve dizinin bildirdiği sürümden eski olmayan görünüm saklanır.
        const surum = g.dizin.yuvalar[y];
        if (surum === undefined || sira < surum) return "yok_sayildi";
      }
      g.gorunumler[y] = sira;
      g.son_sira[y] = sira;
      return "uygulandi";
    }
    case "gorunum_sil":
    case "dizin": {
      if (tur === "gorunum_sil" && ic.hepsi !== true) {
        for (const y of ic.yuvalar as string[]) {
          if (sira > (g.son_sira[y] ?? 0)) {
            delete g.gorunumler[y];
            g.son_sira[y] = sira;
          }
        }
        return "uygulandi";
      }
      if (sira < g.dizin.sira) return "yok_sayildi";
      const yuvalar: Record<string, number> =
        tur === "dizin" ? Object.fromEntries((ic.yuvalar as { yuva_adi: string; sira: number }[]).map((o) => [o.yuva_adi, o.sira])) : {};
      g.dizin = { sira, yuvalar };
      for (const y of Object.keys(g.son_sira)) {
        const surum = yuvalar[y];
        if (surum === undefined) {
          if (g.son_sira[y]! < sira) {
            delete g.gorunumler[y];
            g.son_sira[y] = sira;
          }
        } else if (g.gorunumler[y] !== undefined && g.gorunumler[y]! < surum) {
          // Güncel sürüm bize ulaşmamış: eskisi gösterilmez (son_sira değişmez; geç gelen güncel sürüm saklanır).
          delete g.gorunumler[y];
        }
      }
      return "uygulandi";
    }
    case "ayrilma":
      delete durum[gonderen];
      return "uygulandi";
    case "tanisma":
      durum[gonderen] = yeniBagli(sira, { sira, liste: ic.semalar as string[] });
      return "uygulandi";
    case "yetenek":
      if (sira <= g.semalar.sira) return "yok_sayildi";
      g.semalar = { sira, liste: ic.semalar as string[] };
      return "uygulandi";
    case "tazele_iste":
      return "uygulandi";
    default:
      return "yok_sayildi";
  }
}

/** Durumun kanonik hâli (vektördeki `son_durum` ile karşılaştırma için): anahtarlar sıralı. */
export function durumYaz(d: AliciDurumu): unknown {
  const sirali = <T>(o: Record<string, T>): Record<string, T> => Object.fromEntries(Object.keys(o).sort().map((k) => [k, o[k]!]));
  return sirali(
    Object.fromEntries(
      Object.entries(d).map(([k, g]) => [
        k,
        {
          durum: g.durum,
          ...(g.tid === undefined ? {} : { tid: g.tid }),
          taban: g.taban,
          dizin: { sira: g.dizin.sira, yuvalar: sirali(g.dizin.yuvalar) },
          son_sira: sirali(g.son_sira),
          gorunumler: sirali(g.gorunumler),
          semalar: g.semalar,
        },
      ]),
    ),
  );
}

export { bagIdHesapla, bayt };
