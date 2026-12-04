/**
 * `/vestiyer` kanalı (Turne T2; `docs/VESTIYER.md` §10-§11, TURNE.md §9.9): eşleşmiş ajanda cihazları birbirine
 * uçtan uca şifreli zarf bırakır ve kendi kutularını çeker. Kimlik (`eren-vestiyer-auth-v1`, PC eşleşme anahtarı)
 * ve bağ kanıtı (kart + `eren-vestiyer-bag-v1`, bağ imza anahtarı) → `welcome` + `haber` → `koy`, `al`, `geri_al`.
 * Yeni eşleştirme yoktur: cihaz `/ajanda` eşleşmesinin anahtarıyla gelir. `gateway.ts` bağlantıyı buraya devreder.
 *
 * Kanal zarfı AÇMAZ ve YORUMLAMAZ: katı dış şemayı, gönderenin bağlantının bağı olduğunu ve zarf imzasını
 * (yalnız doğrulama, `vestiyer-imza.ts`) denetler; gerisi depoya opak nesne olarak gider. Günlüğe yalnız kod, sayı,
 * sıra, bayt ve cihaz kimliği yazılır; hata için yalnız türü. Bu modülü yalnız `gateway.ts` içe aktarır.
 */
import {
  ESKI_CIHAZ_KAPSAMI,
  semaylaDenetle,
  VESTIYER_AZAMI_CERCEVE,
  VESTIYER_SINIRLARI,
  VESTIYER_SURUMU,
  VestiyerAsagi,
  vestiyerBagImzaMetni,
  vestiyerKimlikImzaMetni,
  vestiyerYukariCoz,
} from "@eren/protocol";
import type { CihazKapsami, TurneKart, VESTIYER_KANAL_HATALARI, VestiyerYukari, VestiyerAsagi as VestiyerAsagiTipi } from "@eren/protocol";
import type {
  AnahtarPortu,
  CihazKaydi,
  Depo,
  Gunluk,
  IptalEt,
  RastgelePortu,
  SaatPortu,
  VestiyerKanalYuzu,
  WsBaglantisi,
  ZamanlayiciPortu,
} from "./sozlesme.ts";
import { imzaGecerliMi, kartGecerliMi, zarfImzasiGecerliMi } from "./vestiyer-imza.ts";

type KanalHatasi = (typeof VESTIYER_KANAL_HATALARI)[number];
type Hello = Extract<VestiyerYukari, { type: "hello" }>;
type AuthResponse = Extract<VestiyerYukari, { type: "auth_response" }>;
type Koy = Extract<VestiyerYukari, { type: "koy" }>;
type Al = Extract<VestiyerYukari, { type: "al" }>;
type GeriAl = Extract<VestiyerYukari, { type: "geri_al" }>;
/** Yollanacak çerçeve, `v`'siz. */
type Asagi = VestiyerAsagiTipi extends infer M ? (M extends { v: number } ? Omit<M, "v"> : never) : never;

/** Gönderim tamponunda (istemcinin okumadığı) bundan çok bayt varken yeni iş başlamaz; bağlantı kapanır. */
export const VESTIYER_TAMPON_SINIRI = 2 * VESTIYER_AZAMI_CERCEVE.ASAGI;
const KOY_PENCERESI_MS = 60_000;
/** `t` anı `simdi`'ye göre son dakikada mı (saat geri gittiyse gelecekteki an pencerede sayılmaz). */
const penceredeMi = (simdi: number, t: number): boolean => simdi - t >= 0 && simdi - t < KOY_PENCERESI_MS;

/** Bu kanalı açabilen kapsam: yalnız ajanda cihazı (kimlik metninde `kapsam:ajanda`). */
const kapsamdaMi = (k: CihazKapsami): boolean => k === "ajanda";

export interface VestiyerKanaliBagimliliklari {
  depo: Pick<Depo, "kapsamliCihazGetir">;
  vestiyer: VestiyerKanalYuzu;
  anahtar: Pick<AnahtarPortu, "imzala" | "dogrula">;
  rastgele: Pick<RastgelePortu, "baytlar">;
  saat: SaatPortu;
  zamanlayici: Pick<ZamanlayiciPortu, "sonra">;
  gunluk: Gunluk;
  /** Kimlik öncesi süre (`hello` → `welcome`): VESTIYER.md §10'da 10 s. */
  elSikismaMs: number;
  /** Gateway'in denetimi: Tailscale adresi ve PC'nin kendi adresi değil. */
  uzakIzinli: (ip: string) => boolean;
}

export interface VestiyerKanali {
  baglantiAl(b: WsBaglantisi): void;
  /** Eşleşmesi kalkan, anahtarı değişen ya da bağı başka cihaza taşınan bağlantıları kapatır; depoya silmeyi yoklatır. */
  yetkiYokla(): void;
  kapat(): void;
}

interface Kimlik {
  readonly device_id: string;
  readonly public_key: string;
  readonly bag_id: string;
  /** Kartın imza açığı: bu bağlantının zarf imzaları bununla doğrulanır. */
  readonly imza_acik: string;
}

type Asama =
  | { ad: "hello_bekliyor" }
  | { ad: "yanit_bekliyor"; cihaz: CihazKaydi; client_nonce: string; server_nonce: string }
  | { ad: "kutuda" }
  | { ad: "kapali" };

type TamponluWs = WsBaglantisi & { readonly bekleyenBayt?: () => number };

interface Baglanti {
  readonly b: TamponluWs;
  asama: Asama;
  sureIptal: IptalEt | null;
  kimlik: Kimlik | null;
  /** Depo eşlemeyi yazdı (`welcome` yollandı); ondan önce eşleme denetimi yapılmaz. */
  eslendi: boolean;
  sira: Promise<void>;
  bekleyen: number;
  sonHaberMs: number | null;
  haberIptal: IptalEt | null;
}

const kapanisKodu = (code: KanalHatasi): number => {
  if (code === "mesaj_cok_buyuk") return 1009;
  if (code === "protokol_uyumsuz") return 1002;
  if (code === "ic_hata") return 1011;
  return 1008;
};

export const vestiyerKanaliKur = (d: VestiyerKanaliBagimliliklari): VestiyerKanali => {
  const { depo, vestiyer, anahtar, rastgele, saat, zamanlayici, gunluk } = d;
  const baglantilar = new Set<Baglanti>();
  /** Cihaz başına son dakikadaki `koy` anları (yeniden bağlanmak sayacı sıfırlamaz). */
  const koyAnlari = new Map<string, number[]>();

  const hataYaz = (olay: string, e: unknown): void => {
    gunluk.hata("gateway", olay, { kanal: "vestiyer", hata_turu: e instanceof Error ? e.name : typeof e });
  };

  const acik = (g: Baglanti): boolean => g.asama.ad !== "kapali";

  const birak = (g: Baglanti): void => {
    g.asama = { ad: "kapali" };
    g.sureIptal?.();
    g.sureIptal = null;
    g.haberIptal?.();
    g.haberIptal = null;
    baglantilar.delete(g);
  };

  const reddet = (g: Baglanti, code: KanalHatasi): void => {
    if (!acik(g)) return;
    gunluk.uyari("gateway", "baglanti_ret", { kanal: "vestiyer", code, device_id: g.kimlik?.device_id ?? null });
    g.b.gonder(JSON.stringify({ v: VESTIYER_SURUMU, type: "error", code }));
    birak(g);
    g.b.kapat(kapanisKodu(code), code);
  };

  /** Kablo şemasından geçirip yollar; tutmazsa kabloya çıkmaz, `ic_hata` (günlüğe yalnız tür ve alan yolu). */
  const yolla = (g: Baglanti, govde: Asagi): boolean => {
    if (!acik(g)) return false;
    const m = { v: VESTIYER_SURUMU, ...govde };
    const s = semaylaDenetle(VestiyerAsagi, m);
    if (!s.ok) {
      gunluk.hata("gateway", "asagi_denetim_hatasi", { kanal: "vestiyer", type: m.type, yollar: s.yollar.join(",").slice(0, 200) });
      reddet(g, "ic_hata");
      return false;
    }
    g.b.gonder(JSON.stringify(s.mesaj));
    return true;
  };

  const cihazYetkili = (device_id: string, public_key: string): boolean => {
    const kayit = depo.kapsamliCihazGetir(device_id);
    return kayit !== null && kapsamdaMi(kayit.kapsam ?? ESKI_CIHAZ_KAPSAMI) && kayit.public_key === public_key;
  };

  const yetkiSuruyor = (g: Baglanti): boolean => {
    const k = g.kimlik;
    if (k === null) return true;
    if (!cihazYetkili(k.device_id, k.public_key)) return false;
    return !g.eslendi || vestiyer.eslemeGecerliMi(k.device_id, k.bag_id);
  };

  const sirayaKoy = (g: Baglanti, olay: string, f: () => Promise<void>): void => {
    if (g.bekleyen >= VESTIYER_SINIRLARI.BEKLEYEN_CERCEVE) {
      gunluk.uyari("gateway", "bekleyen_cerceve_siniri", { kanal: "vestiyer", device_id: g.kimlik?.device_id ?? null });
      return reddet(g, "gecersiz_mesaj");
    }
    g.bekleyen += 1;
    g.sira = g.sira
      .then(async () => {
        if (!acik(g)) return;
        if ((g.b.bekleyenBayt?.() ?? 0) > VESTIYER_TAMPON_SINIRI) {
          gunluk.uyari("gateway", "tampon_doldu", { kanal: "vestiyer", device_id: g.kimlik?.device_id ?? null });
          return reddet(g, "gecersiz_mesaj");
        }
        try {
          // Çerçeve geldiğinde yetki vardı; iş sırada beklerken eşleşme kalkmış ya da bağ taşınmış olabilir.
          if (!yetkiSuruyor(g)) return reddet(g, "cihaz_bilinmiyor");
          await f();
        } catch (e) {
          hataYaz(olay, e);
          reddet(g, "ic_hata");
        }
      })
      .finally(() => {
        g.bekleyen -= 1;
      });
  };

  // ------------------------------------------------------------------------------------------
  // haber: kutuya zarf düşünce, bağlantı başına en çok 2 s'de bir (arada gelenler tek habere toplanır)
  // ------------------------------------------------------------------------------------------

  const haberYolla = (g: Baglanti): void => {
    g.haberIptal = null;
    if (!acik(g) || g.kimlik === null || !g.eslendi) return;
    const son = vestiyer.sonSira(g.kimlik.bag_id);
    if (son === null) return;
    g.sonHaberMs = saat.simdiMs();
    yolla(g, { type: "haber", son_sira: son });
  };

  const haberPlanla = (g: Baglanti): void => {
    if (g.haberIptal !== null) return;
    const gecen = g.sonHaberMs === null ? Infinity : saat.simdiMs() - g.sonHaberMs;
    // Duvar saati geri gittiyse (gecen < 0) bekleme saatin geri gittiği kadar uzamaz: hemen yollanır.
    if (gecen < 0 || gecen >= VESTIYER_SINIRLARI.HABER_ARALIGI_MS) return haberYolla(g);
    g.haberIptal = zamanlayici.sonra(VESTIYER_SINIRLARI.HABER_ARALIGI_MS - gecen, () => haberYolla(g));
  };

  const alicilaraHaber = (bag_id: string): void => {
    for (const g of baglantilar) if (g.kimlik?.bag_id === bag_id && g.eslendi) haberPlanla(g);
  };

  /** Eşlemesi artık geçmeyen (bağ başka cihaza taşındı, cihaz kimliğini yeniledi) açık bağlantılar. */
  const eslemesiBozulanlariKapat = (): void => {
    for (const g of [...baglantilar]) {
      if (g.kimlik === null || !g.eslendi || !acik(g)) continue;
      if (vestiyer.eslemeGecerliMi(g.kimlik.device_id, g.kimlik.bag_id)) continue;
      gunluk.uyari("gateway", "esleme_degisti", { kanal: "vestiyer", device_id: g.kimlik.device_id });
      reddet(g, "cihaz_bilinmiyor");
    }
  };

  // ------------------------------------------------------------------------------------------
  // Kimlik
  // ------------------------------------------------------------------------------------------

  const helloAl = (g: Baglanti, m: Hello): void => {
    if (!d.uzakIzinli(g.b.uzakIp)) return reddet(g, "ip_uyusmuyor");
    const kayit = depo.kapsamliCihazGetir(m.device_id);
    if (kayit === null) return reddet(g, "cihaz_bilinmiyor");
    if (!kapsamdaMi(kayit.kapsam ?? ESKI_CIHAZ_KAPSAMI)) return reddet(g, "kanal_desteklenmiyor");
    const server_nonce = Buffer.from(rastgele.baytlar(32)).toString("base64");
    const server_signature = anahtar.imzala(vestiyerKimlikImzaMetni({ rol: "pc", device_id: kayit.device_id, client_nonce: m.client_nonce, server_nonce }));
    if (!yolla(g, { type: "auth_challenge", server_nonce, server_signature })) return;
    g.asama = { ad: "yanit_bekliyor", cihaz: kayit, client_nonce: m.client_nonce, server_nonce };
  };

  const yanitAl = (g: Baglanti, a: Extract<Asama, { ad: "yanit_bekliyor" }>, m: AuthResponse): void => {
    const { device_id } = a.cihaz;
    const kimlikMetni = vestiyerKimlikImzaMetni({ rol: "cihaz", device_id, client_nonce: a.client_nonce, server_nonce: a.server_nonce });
    if (!anahtar.dogrula(a.cihaz.public_key, kimlikMetni, m.signature)) return reddet(g, "imza_gecersiz");
    const kart: TurneKart = m.kart;
    const bagMetni = vestiyerBagImzaMetni({ device_id, bag_id: kart.bag_id, client_nonce: a.client_nonce, server_nonce: a.server_nonce });
    if (!kartGecerliMi(anahtar.dogrula, kart) || !imzaGecerliMi(anahtar.dogrula, kart.imza_acik, bagMetni, m.bag_imza)) return reddet(g, "kart_gecersiz");
    if (g.b.uzakIp !== a.cihaz.tailscale_ip) return reddet(g, "ip_uyusmuyor");
    if (!cihazYetkili(device_id, a.cihaz.public_key)) return reddet(g, "cihaz_bilinmiyor");
    g.sureIptal?.();
    g.sureIptal = null;
    const kimlik: Kimlik = { device_id, public_key: a.cihaz.public_key, bag_id: kart.bag_id, imza_acik: kart.imza_acik };
    g.kimlik = kimlik;
    g.asama = { ad: "kutuda" };
    g.b.kimlikDogrulandi();
    gunluk.bilgi("gateway", "kimlik_tamam", { kanal: "vestiyer", device_id });
    sirayaKoy(g, "vestiyer_baglan_hatasi", async () => {
      const h = await vestiyer.baglan(kimlik.device_id, kimlik.bag_id);
      g.eslendi = true;
      // Bağ bu cihaza taşındıysa ya da cihaz yeni bir bağla geldiyse eski bağlantılar artık geçersiz.
      eslemesiBozulanlariKapat();
      if (!yolla(g, { type: "welcome", kutu_id: h.kutu_id, son_sira: h.son_sira, server_time_ms: saat.simdiMs(), kota: h.kota })) return;
      haberYolla(g);
    });
  };

  // ------------------------------------------------------------------------------------------
  // Kimlik sonrası
  // ------------------------------------------------------------------------------------------

  /**
   * Kayan pencere; aşılırsa `false` (anı eklenmez). Saat duvar saatidir: geri giderse "gelecekteki" anlar sayılmaz
   * (yoksa pencere saatin geri gittiği kadar kapalı kalırdı).
   */
  const koyKabul = (device_id: string): boolean => {
    const simdi = saat.simdiMs();
    const kalan = (koyAnlari.get(device_id) ?? []).filter((t) => penceredeMi(simdi, t));
    if (kalan.length >= VESTIYER_SINIRLARI.KOY_DAKIKA) {
      koyAnlari.set(device_id, kalan);
      return false;
    }
    kalan.push(simdi);
    koyAnlari.set(device_id, kalan);
    return true;
  };

  const koyAl = async (g: Baglanti, m: Koy): Promise<void> => {
    const k = g.kimlik as Kimlik;
    const ret = (code: "cok_sik" | "zarf_gecersiz" | "alici_bilinmiyor" | "kota_asildi"): void => {
      gunluk.uyari("gateway", "vestiyer_koy_ret", { kanal: "vestiyer", device_id: k.device_id, code });
      yolla(g, { type: "sonuc", istek_id: m.istek_id, ok: false, code });
    };
    if (!koyKabul(k.device_id)) return ret("cok_sik");
    // Zarfın gönderen alanı bu bağlantının bağı olmalı ve gönderenin bağ anahtarıyla imzalı olmalı (VESTIYER.md §6.1).
    if (m.zarf.gonderen !== k.bag_id || !zarfImzasiGecerliMi(anahtar.dogrula, m.zarf, k.imza_acik)) return ret("zarf_gecersiz");
    const r = await vestiyer.koy(k.bag_id, m.yuva, m.zarf);
    if (!r.ok) return ret(r.code);
    if (!yolla(g, { type: "sonuc", istek_id: m.istek_id, ok: true, sira: r.sira })) return;
    if (r.yeni) alicilaraHaber(r.alici);
  };

  const alAl = async (g: Baglanti, m: Al): Promise<void> => {
    const k = g.kimlik as Kimlik;
    const r = await vestiyer.al(k.bag_id, m.kutu_id, m.sonra_sira, m.azami ?? VESTIYER_SINIRLARI.KUTU_ADET);
    yolla(g, { type: "kutu", kutu_id: r.kutu_id, zarflar: r.zarflar.map((z) => ({ ...z, zarf: { ...z.zarf } })), son_sira: r.son_sira, devami: r.devami });
  };

  const geriAlAl = async (g: Baglanti, m: GeriAl): Promise<void> => {
    const k = g.kimlik as Kimlik;
    const silinen = await vestiyer.geriAl(k.bag_id, m.alici, m.yuva);
    if (silinen > 0) gunluk.bilgi("gateway", "vestiyer_geri_al", { kanal: "vestiyer", device_id: k.device_id, silinen });
    yolla(g, { type: "sonuc", istek_id: m.istek_id, ok: true, silinen });
  };

  // ------------------------------------------------------------------------------------------
  // Çerçeve
  // ------------------------------------------------------------------------------------------

  const cerceveIsle = (g: Baglanti, ham: string): void => {
    const sonuc = vestiyerYukariCoz(ham);
    if (!sonuc.ok) {
      // Yollar yalnız alan adı ve sıra numarasıdır (değer değil).
      gunluk.uyari("gateway", "cozum_hatasi", { kanal: "vestiyer", code: sonuc.kod, yollar: sonuc.yollar.join(",").slice(0, 200) });
      return reddet(g, sonuc.kod);
    }
    const m = sonuc.mesaj;
    const asama = g.asama;
    switch (asama.ad) {
      case "hello_bekliyor":
        if (m.type === "hello") return helloAl(g, m);
        return reddet(g, "yetkisiz");
      case "yanit_bekliyor":
        if (m.type === "auth_response") return yanitAl(g, asama, m);
        return reddet(g, "yetkisiz");
      case "kutuda":
        if (g.kimlik === null || !cihazYetkili(g.kimlik.device_id, g.kimlik.public_key)) return reddet(g, "cihaz_bilinmiyor");
        switch (m.type) {
          case "koy":
            return sirayaKoy(g, "vestiyer_koy_hatasi", () => koyAl(g, m));
          case "al":
            return sirayaKoy(g, "vestiyer_al_hatasi", () => alAl(g, m));
          case "geri_al":
            return sirayaKoy(g, "vestiyer_geri_al_hatasi", () => geriAlAl(g, m));
          default:
            return reddet(g, "yetkisiz");
        }
      case "kapali":
        return;
    }
  };

  return {
    baglantiAl: (b) => {
      const g: Baglanti = {
        b,
        asama: { ad: "hello_bekliyor" },
        sureIptal: null,
        kimlik: null,
        eslendi: false,
        sira: Promise.resolve(),
        bekleyen: 0,
        sonHaberMs: null,
        haberIptal: null,
      };
      baglantilar.add(g);
      g.sureIptal = zamanlayici.sonra(d.elSikismaMs, () => reddet(g, "zaman_asimi"));
      b.kapanisDinle(() => birak(g));
      b.mesajDinle((ham) => {
        if (!acik(g)) return;
        try {
          cerceveIsle(g, ham);
        } catch (e) {
          hataYaz("cerceve_hatasi", e);
          reddet(g, "ic_hata");
        }
      });
    },
    yetkiYokla: () => {
      try {
        vestiyer.eslesmeYokla();
      } catch (e) {
        hataYaz("vestiyer_yoklama_hatasi", e);
      }
      for (const g of [...baglantilar]) {
        if (g.kimlik === null || !acik(g)) continue;
        let suruyor: boolean;
        try {
          suruyor = yetkiSuruyor(g);
        } catch (e) {
          hataYaz("yetki_yoklama_hatasi", e);
          continue;
        }
        if (suruyor) continue;
        gunluk.uyari("gateway", "yetki_kalkti", { kanal: "vestiyer", device_id: g.kimlik.device_id });
        reddet(g, "cihaz_bilinmiyor");
      }
      // Koy pencereleri: bağlantısı kalmayan cihazın boşalan kaydı tutulmaz.
      const simdi = saat.simdiMs();
      for (const [id, anlar] of koyAnlari) if (!anlar.some((t) => penceredeMi(simdi, t))) koyAnlari.delete(id);
    },
    kapat: () => {
      for (const g of [...baglantilar]) {
        birak(g);
        g.b.kapat(1001, "kapaniyor");
      }
    },
  };
};
