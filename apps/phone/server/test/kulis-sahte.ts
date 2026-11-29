// Kulis testlerinin sahte portları: bellek içi disk (yazılan her şeyin geçmişiyle), elle sürülen yoklayıcı,
// sabit yanıtlı olay günlüğü.
import type { KulisDiski, KulisOrnek, OlayGunluguPortu, YoklayiciPortu, ZamanAraligi } from "../src/kulis-tipler.ts";

export interface SahteKulisDiski extends KulisDiski {
  readonly dosyalar: Map<string, string>;
  /** Diske bugüne dek giden her içerik (üzerine yazılan ve silinen dahil): mahremiyet testleri bunu tarar. */
  readonly yazilanlar: string[];
  /** Verilirse bir sonraki yazma işlemi bu hatayla atar (bir kez). */
  sonrakiYazmaHatasi: Error | null;
  /** Verilirse eklemeler bu söz çözülene dek bekler (takılan disk). */
  askida: Promise<void> | null;
  /**
   * Verilirse bir sonraki ekleme içeriği dosyaya yazdıktan SONRA bu hatayla atar (bir kez): diske boşaltma ya da
   * kapatma hatası. `yazilan` verilirse içeriğin yalnız o kadar karakteri yazılır (yarım yazma).
   */
  eklemeSonrasiHata: { readonly hata: Error; readonly yazilan?: number } | null;
  /** Bu adlardaki dosyalar silinemez (başka süreç tutuyor): `sil` EBUSY ile atar. */
  readonly silinemeyen: Set<string>;
}

export function sahteKulisDiski(): SahteKulisDiski {
  const dosyalar = new Map<string, string>();
  const yazilanlar: string[] = [];
  const disk: SahteKulisDiski = {
    dosyalar,
    yazilanlar,
    sonrakiYazmaHatasi: null,
    askida: null,
    eklemeSonrasiHata: null,
    silinemeyen: new Set<string>(),
    oku: async (ad) => dosyalar.get(ad) ?? null,
    atomikYaz: async (ad, icerik) => {
      hataVarsaAt();
      yazilanlar.push(icerik);
      dosyalar.set(ad, icerik);
    },
    ekle: async (ad, icerik) => {
      hataVarsaAt();
      if (disk.askida !== null) await disk.askida;
      const sonra = disk.eklemeSonrasiHata;
      disk.eklemeSonrasiHata = null;
      const yazilan = sonra?.yazilan === undefined ? icerik : icerik.slice(0, sonra.yazilan);
      yazilanlar.push(yazilan);
      dosyalar.set(ad, (dosyalar.get(ad) ?? "") + yazilan);
      if (sonra !== null) throw sonra.hata;
    },
    listele: async (dizin) => {
      const on = dizin === "" ? "" : `${dizin}/`;
      return [...dosyalar.keys()].filter((ad) => ad.startsWith(on) && !ad.slice(on.length).includes("/")).map((ad) => ad.slice(on.length));
    },
    sil: async (ad) => {
      if (disk.silinemeyen.has(ad)) throw Object.assign(new Error("dosya kullanımda"), { code: "EBUSY" });
      dosyalar.delete(ad);
    },
  };
  const hataVarsaAt = (): void => {
    const h = disk.sonrakiYazmaHatasi;
    if (h !== null) {
      disk.sonrakiYazmaHatasi = null;
      throw h;
    }
  };
  return disk;
}

export interface SahteYoklayiciSureci {
  readonly aralikMs: number;
  durduruldu: boolean;
  /** Yoklayıcının bir satırı. */
  satir(satir: string): void;
  /** Süreç kendiliğinden çıktı. */
  cik(): void;
}

export interface SahteYoklayici extends YoklayiciPortu {
  readonly surecler: SahteYoklayiciSureci[];
  /** Verilirse bir sonraki başlatma atar (bir kez). */
  sonrakiBaslatmaHatasi: Error | null;
  /** Çalışan son süreç; yoksa atar. */
  son(): SahteYoklayiciSureci;
  calisanSayisi(): number;
}

export function sahteYoklayici(): SahteYoklayici {
  const surecler: SahteYoklayiciSureci[] = [];
  const y: SahteYoklayici = {
    surecler,
    sonrakiBaslatmaHatasi: null,
    baslat({ aralikMs, satir, cikis }) {
      if (y.sonrakiBaslatmaHatasi !== null) {
        const h = y.sonrakiBaslatmaHatasi;
        y.sonrakiBaslatmaHatasi = null;
        throw h;
      }
      let cikti = false;
      const s: SahteYoklayiciSureci = {
        aralikMs,
        durduruldu: false,
        satir: (metin) => {
          if (!cikti) satir(metin);
        },
        cik: () => {
          if (cikti) return;
          cikti = true;
          cikis();
        },
      };
      surecler.push(s);
      return {
        durdur: () => {
          s.durduruldu = true;
          s.cik();
        },
      };
    },
    son() {
      const s = surecler[surecler.length - 1];
      if (s === undefined) throw new Error("yoklayıcı hiç başlatılmadı");
      return s;
    },
    calisanSayisi: () => surecler.filter((s) => !s.durduruldu).length,
  };
  return y;
}

export interface SahteOlayGunlugu extends OlayGunluguPortu {
  readonly sorgular: ZamanAraligi[];
  yanit: string | null;
}

export function sahteOlayGunlugu(yanit: string | null = ""): SahteOlayGunlugu {
  const o: SahteOlayGunlugu = {
    sorgular: [],
    yanit,
    gucOlaylari: async (aralik) => {
      o.sorgular.push(aralik);
      return o.yanit;
    },
  };
  return o;
}

/** Varsayılanları dolu örnek: etkin, kilitsiz, bilinmeyen bir uygulama. */
export function ornek(ust: Partial<KulisOrnek> = {}): KulisOrnek {
  return {
    pencere: true,
    exe: "Ornek.exe",
    yol: "C:\\Program Files\\Ornek\\Ornek.exe",
    ad: "Örnek Uygulama",
    baslik: "",
    bostaMs: 0,
    kilit: false,
    cerceve: false,
    cozuldu: false,
    ...ust,
  };
}

/** Örneğin yoklayıcıdan geldiği biçim (`kulis-yoklayici.ps1` satırı). */
export function ornekSatiri(ust: Partial<KulisOrnek> = {}): string {
  const o = ornek(ust);
  return JSON.stringify({
    v: 1,
    pencere: o.pencere,
    pid: 4242,
    exe: o.exe,
    yol: o.yol,
    ad: o.ad,
    baslik: o.baslik,
    bosta_ms: o.bostaMs ?? -1,
    kilit: o.kilit,
    cerceve: o.cerceve,
    cozuldu: o.cozuldu,
  });
}

/** Olay günlüğü XML'i (wevtutil biçiminde, uydurma). */
export function olayXml(olaylar: readonly { saglayici: string; kimlik: number; an: string; veri?: Readonly<Record<string, string>> }[]): string {
  return olaylar
    .map((o) => {
      const veri = Object.entries(o.veri ?? {})
        .map(([ad, deger]) => `<Data Name='${ad}'>${deger}</Data>`)
        .join("");
      return (
        `<Event xmlns='http://schemas.microsoft.com/win/2004/08/events/event'><System><Provider Name='${o.saglayici}' Guid='{00000000-0000-0000-0000-000000000000}'/>` +
        `<EventID>${o.kimlik}</EventID><Version>0</Version><TimeCreated SystemTime='${o.an}'/><Channel>System</Channel></System>` +
        `<EventData>${veri}</EventData></Event>`
      );
    })
    .join("\r\n");
}

export const GUC = "Microsoft-Windows-Kernel-Power";
export const GENEL = "Microsoft-Windows-Kernel-General";
export const SORUN = "Microsoft-Windows-Power-Troubleshooter";
