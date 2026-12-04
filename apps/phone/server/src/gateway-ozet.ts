/**
 * `/ozet` kanalı (Ezber Z11; `docs/OZET.md`, EZBER.md §5.3). "Eren de okusun" açıkken eşleşmiş ajanda cihazı
 * (telefon) günlük özetini buraya yollar ve PC'deki asistanın notlarını buradan çeker: kimlik
 * (`eren-ozet-auth-v1`) → `welcome` → `ayar` (rıza), `ozet` (yazım), `notlar_iste`/`notlar`, `sil`. Yeni eşleştirme
 * yoktur: cihaz `/ajanda` eşleşmesinin anahtarıyla gelir. `gateway.ts` bağlantıyı buraya devreder.
 *
 * Güvenlik sınırı: yalnız kapsamı `ajanda` olan cihaz (`ozetKapsamdaMi`, `hello`'da ve kimlik sonrası her
 * çerçevede taze okuma). Her işlem yalnız bağlantının kendi cihazının alanına gider. Rıza depoda, her yazımda
 * diskten taze okunur; kapalıysa `ozet` diske hiçbir şey yazmadan `error{kapali}` alır. Özet yalnız depoya
 * yazılır: `eren.db`'ye (depodan yalnız cihaz kaydı okunur), servis günlüğüne (yalnız gün, bayt, kod, sayı, şema
 * alan yolu ve cihaz kimliği) ve hata metnine (yalnız hata türü) girmez (`test/ozet-uctan-uca.test.ts`).
 *
 * Bu modülü yalnız `gateway.ts` içe aktarır; o da yalnız protokolü ve sözleşmenin tiplerini alır.
 */
import {
  ESKI_CIHAZ_KAPSAMI,
  OZET_SINIRLARI,
  OZET_SURUMU,
  OzetAsagi,
  ozetGovdeBayti,
  ozetKapsamdaMi,
  ozetKimlikImzaMetni,
  OzetNotu,
  ozetYukariCoz,
  semaylaDenetle,
  utf8Bayt,
} from "@eren/protocol";
import type { HataKodu, OzetKanalHatasi, OzetYukari, OzetAsagi as OzetAsagiTipi } from "@eren/protocol";
import type {
  AnahtarPortu,
  CihazKaydi,
  Depo,
  Gunluk,
  IptalEt,
  OzetCihazHali,
  OzetKanalYuzu,
  RastgelePortu,
  SaatPortu,
  WsBaglantisi,
  ZamanlayiciPortu,
} from "./sozlesme.ts";

type Hello = Extract<OzetYukari, { type: "hello" }>;
type Ayar = Extract<OzetYukari, { type: "ayar" }>;
type Ozet = Extract<OzetYukari, { type: "ozet" }>;
type NotlarIste = Extract<OzetYukari, { type: "notlar_iste" }>;
/** Yollanacak çerçeve, `v`'siz. */
type Asagi = OzetAsagiTipi extends infer M ? (M extends { v: number } ? Omit<M, "v"> : never) : never;

/** Bağlantı başına sırada bekleyebilecek en çok çerçeve; telefon yanıtı bekleyip yollar, fazlası kapanır. */
export const OZET_BEKLEYEN_CERCEVE = 4;
/** Gönderim tamponunda (istemcinin okumadığı) en çok bu kadar bayt varken yeni iş başlar; fazlası kapanış. */
export const OZET_TAMPON_SINIRI = 1024 * 1024;
/** Kanalın (bütün bağlantılar) dakikada kabul ettiği en çok `ayar` + `sil`. */
export const OZET_ISLEM_SINIRI = 10;
/** Bir cihazın saatte kabul edilen en çok `ozet`'i (7 günlük birikmiş kuyruk ve yeniden denemeler sığar). */
export const OZET_YAZIM_SINIRI = 24;
const ISLEM_PENCERESI_MS = 60_000;
const YAZIM_PENCERESI_MS = 60 * 60_000;
/** `notlar` zarfının (kayıtlar dışı alanlar) payı. */
const ZARF_PAYI = 256;

export interface OzetKanaliBagimliliklari {
  depo: Pick<Depo, "kapsamliCihazGetir">;
  ozet: OzetKanalYuzu;
  anahtar: Pick<AnahtarPortu, "imzala" | "dogrula">;
  rastgele: Pick<RastgelePortu, "baytlar">;
  saat: SaatPortu;
  zamanlayici: Pick<ZamanlayiciPortu, "sonra">;
  gunluk: Gunluk;
  /** Kimlik öncesi süre (`hello` → `welcome`), gateway'inkiyle aynı. */
  elSikismaMs: number;
  /** Gateway'in denetimi: Tailscale adresi ve PC'nin kendi adresi değil. */
  uzakIzinli: (ip: string) => boolean;
}

export interface OzetKanali {
  baglantiAl(b: WsBaglantisi): void;
  /** Kaldırılan ya da anahtarı değişen cihazın açık bağlantılarını kapatır. */
  yetkiYokla(): void;
  kapat(): void;
}

interface Kimlik {
  readonly device_id: string;
  readonly public_key: string;
}

type Asama =
  | { ad: "hello_bekliyor" }
  | { ad: "yanit_bekliyor"; cihaz: CihazKaydi; client_nonce: string; server_nonce: string }
  | { ad: "ozette" }
  | { ad: "kapali" };

type TamponluWs = WsBaglantisi & { readonly bekleyenBayt?: () => number };

interface Baglanti {
  readonly b: TamponluWs;
  asama: Asama;
  sureIptal: IptalEt | null;
  kimlik: Kimlik | null;
  sira: Promise<void>;
  bekleyen: number;
}

const kapanisKodu = (code: HataKodu | "kapali"): number => {
  if (code === "mesaj_cok_buyuk") return 1009;
  if (code === "protokol_uyumsuz") return 1002;
  if (code === "ic_hata") return 1011;
  return 1008;
};

export const ozetKanaliKur = (d: OzetKanaliBagimliliklari): OzetKanali => {
  const { depo, ozet, anahtar, rastgele, saat, zamanlayici, gunluk } = d;
  const baglantilar = new Set<Baglanti>();
  let islemAnlari: number[] = [];
  const yazimAnlari = new Map<string, number[]>();

  // Hata iletisi özet içeriği ya da dosya yolu taşıyabilir: yalnız türü yazılır.
  const hataYaz = (olay: string, e: unknown): void => {
    gunluk.hata("gateway", olay, { kanal: "ozet", hata_turu: e instanceof Error ? e.name : typeof e });
  };

  const acik = (g: Baglanti): boolean => g.asama.ad !== "kapali";

  const birak = (g: Baglanti): void => {
    g.asama = { ad: "kapali" };
    g.sureIptal?.();
    g.sureIptal = null;
    baglantilar.delete(g);
  };

  const reddet = (g: Baglanti, code: OzetKanalHatasi): void => {
    if (!acik(g)) return;
    gunluk.uyari("gateway", "baglanti_ret", { kanal: "ozet", code });
    g.b.gonder(JSON.stringify({ v: OZET_SURUMU, type: "error", code }));
    birak(g);
    g.b.kapat(kapanisKodu(code), code);
  };

  /** Kablo şemasından geçirip yollar; tutmazsa kabloya çıkmaz, `ic_hata` (günlüğe yalnız tür ve alan yolu). */
  const yolla = (g: Baglanti, govde: Asagi): boolean => {
    if (!acik(g)) return false;
    const m = { v: OZET_SURUMU, ...govde };
    const s = semaylaDenetle(OzetAsagi, m);
    if (!s.ok) {
      gunluk.hata("gateway", "asagi_denetim_hatasi", { kanal: "ozet", type: m.type, yollar: s.yollar.join(",") });
      reddet(g, "ic_hata");
      return false;
    }
    g.b.gonder(JSON.stringify(s.mesaj));
    return true;
  };

  const yetkiSuruyor = (k: Kimlik): boolean => {
    const kayit = depo.kapsamliCihazGetir(k.device_id);
    return kayit !== null && ozetKapsamdaMi(kayit.kapsam ?? ESKI_CIHAZ_KAPSAMI) && kayit.public_key === k.public_key;
  };

  const sirayaKoy = (g: Baglanti, olay: string, f: () => Promise<void>): void => {
    if (g.bekleyen >= OZET_BEKLEYEN_CERCEVE) return reddet(g, "gecersiz_mesaj");
    g.bekleyen += 1;
    g.sira = g.sira
      .then(async () => {
        if (!acik(g)) return;
        if ((g.b.bekleyenBayt?.() ?? 0) > OZET_TAMPON_SINIRI) {
          gunluk.uyari("gateway", "tampon_doldu", { kanal: "ozet", device_id: g.kimlik?.device_id ?? null });
          return reddet(g, "gecersiz_mesaj");
        }
        try {
          // Çerçeve geldiğinde yetki vardı; iş sırada beklerken eşleşme kalkmış olabilir (yoklama 2 sn'de bir).
          if (g.kimlik !== null && !yetkiSuruyor(g.kimlik)) return reddet(g, "cihaz_bilinmiyor");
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

  /** Kayan pencere sınırı; aşılırsa `false` (anı eklenmez). */
  const pencereKabul = (anlar: number[], pencereMs: number, sinir: number): { kabul: boolean; anlar: number[] } => {
    const simdi = saat.simdiMs();
    const kalan = anlar.filter((t) => simdi - t < pencereMs);
    if (kalan.length >= sinir) return { kabul: false, anlar: kalan };
    kalan.push(simdi);
    return { kabul: true, anlar: kalan };
  };

  const islemKabul = (g: Baglanti): boolean => {
    const s = pencereKabul(islemAnlari, ISLEM_PENCERESI_MS, OZET_ISLEM_SINIRI);
    islemAnlari = s.anlar;
    if (s.kabul) return true;
    gunluk.uyari("gateway", "islem_siniri", { kanal: "ozet", device_id: (g.kimlik as Kimlik).device_id });
    reddet(g, "gecersiz_mesaj");
    return false;
  };

  const yazimKabul = (g: Baglanti): boolean => {
    const id = (g.kimlik as Kimlik).device_id;
    const s = pencereKabul(yazimAnlari.get(id) ?? [], YAZIM_PENCERESI_MS, OZET_YAZIM_SINIRI);
    yazimAnlari.set(id, s.anlar);
    if (s.kabul) return true;
    gunluk.uyari("gateway", "yazim_siniri", { kanal: "ozet", device_id: id });
    reddet(g, "gecersiz_mesaj");
    return false;
  };

  // ------------------------------------------------------------------------------------------
  // Kimlik
  // ------------------------------------------------------------------------------------------

  const helloAl = (g: Baglanti, m: Hello): void => {
    if (!d.uzakIzinli(g.b.uzakIp)) return reddet(g, "ip_uyusmuyor");
    const kayit = depo.kapsamliCihazGetir(m.device_id);
    if (kayit === null) return reddet(g, "cihaz_bilinmiyor");
    if (!ozetKapsamdaMi(kayit.kapsam ?? ESKI_CIHAZ_KAPSAMI)) return reddet(g, "kanal_desteklenmiyor");
    const server_nonce = Buffer.from(rastgele.baytlar(32)).toString("base64");
    const server_signature = anahtar.imzala(ozetKimlikImzaMetni({ rol: "pc", device_id: kayit.device_id, client_nonce: m.client_nonce, server_nonce }));
    if (!yolla(g, { type: "auth_challenge", server_nonce, server_signature })) return;
    g.asama = { ad: "yanit_bekliyor", cihaz: kayit, client_nonce: m.client_nonce, server_nonce };
  };

  const welcomeYolla = (g: Baglanti, h: OzetCihazHali): void => {
    yolla(g, {
      type: "welcome",
      acik: h.acik,
      saglayici: h.saglayici,
      son_ozet_gunu: h.son_ozet_gunu,
      son_not_sira: h.son_not_sira,
      ay_okuma: h.ay_okuma,
      ay_siniri: h.ay_siniri,
      okuma: h.okuma,
      server_time_ms: saat.simdiMs(),
    });
  };

  const yanitAl = (g: Baglanti, a: Extract<Asama, { ad: "yanit_bekliyor" }>, signature: string): void => {
    const metin = ozetKimlikImzaMetni({ rol: "telefon", device_id: a.cihaz.device_id, client_nonce: a.client_nonce, server_nonce: a.server_nonce });
    if (!anahtar.dogrula(a.cihaz.public_key, metin, signature)) return reddet(g, "imza_gecersiz");
    if (g.b.uzakIp !== a.cihaz.tailscale_ip) return reddet(g, "ip_uyusmuyor");
    const kimlik: Kimlik = { device_id: a.cihaz.device_id, public_key: a.cihaz.public_key };
    if (!yetkiSuruyor(kimlik)) return reddet(g, "cihaz_bilinmiyor");
    g.sureIptal?.();
    g.sureIptal = null;
    g.kimlik = kimlik;
    g.asama = { ad: "ozette" };
    g.b.kimlikDogrulandi();
    gunluk.bilgi("gateway", "kimlik_tamam", { kanal: "ozet", device_id: kimlik.device_id });
    sirayaKoy(g, "ozet_hal_hatasi", async () => welcomeYolla(g, await ozet.hal(kimlik.device_id)));
  };

  // ------------------------------------------------------------------------------------------
  // Kimlik sonrası
  // ------------------------------------------------------------------------------------------

  const ayarAl = async (g: Baglanti, m: Ayar): Promise<void> => {
    const id = (g.kimlik as Kimlik).device_id;
    const h = await ozet.ayarla(id, m.acik);
    if (!yolla(g, { type: "tamam", islem: "ayar", acik: h.acik })) return;
    gunluk.bilgi("gateway", "ozet_ayar", { kanal: "ozet", device_id: id, acik: h.acik });
  };

  const ozetAl = async (g: Baglanti, m: Ozet): Promise<void> => {
    const id = (g.kimlik as Kimlik).device_id;
    const bayt = ozetGovdeBayti(m.govde);
    const sonuc = await ozet.ozetYaz(id, m.gun, m.govde);
    // Günlüğe yalnız gün, boyut ve kod (EZBER.md §5.3 değişmez 2).
    if (sonuc === "kapali") {
      gunluk.uyari("gateway", "ozet_ret", { kanal: "ozet", device_id: id, gun: m.gun, bayt, code: "kapali" });
      return reddet(g, "kapali");
    }
    if (sonuc === "gun_disi") {
      gunluk.uyari("gateway", "ozet_ret", { kanal: "ozet", device_id: id, gun: m.gun, bayt, code: "gun_disi" });
      return reddet(g, "gecersiz_mesaj");
    }
    if (!yolla(g, { type: "alindi", gun: m.gun })) return;
    gunluk.bilgi("gateway", "ozet_alindi", { kanal: "ozet", device_id: id, gun: m.gun, bayt });
  };

  /** Notlar tek tek kablo şemasından geçer; tutmayan atlanır (imleç onu da geçer), sayısı günlüğe. */
  const notlarAl = async (g: Baglanti, m: NotlarIste): Promise<void> => {
    const id = (g.kimlik as Kimlik).device_id;
    const azami = Math.min(m.azami ?? OZET_SINIRLARI.NOTLAR_ADET, OZET_SINIRLARI.NOTLAR_ADET);
    const okuma = await ozet.notlar(id, m.sonra_sira, azami);
    if (!acik(g)) return;
    const kayitlar: OzetNotu[] = [];
    let atlanan = 0;
    let bayt = ZARF_PAYI;
    let devami = okuma.devami;
    let sonSira = okuma.son_sira;
    for (const k of okuma.kayitlar) {
      const s = semaylaDenetle(OzetNotu, k);
      if (!s.ok) {
        atlanan += 1;
        continue;
      }
      const n = utf8Bayt(JSON.stringify(s.mesaj)).length + 1;
      if (kayitlar.length > 0 && bayt + n > OZET_SINIRLARI.NOTLAR_BAYT) {
        devami = true;
        sonSira = kayitlar.at(-1)?.sira ?? sonSira;
        break;
      }
      kayitlar.push(s.mesaj);
      bayt += n;
    }
    if (atlanan > 0) gunluk.hata("gateway", "ozet_not_atlandi", { kanal: "ozet", adet: atlanan });
    if (!yolla(g, { type: "notlar", kayitlar, son_sira: sonSira, devami })) return;
    gunluk.bilgi("gateway", "ozet_notlar", { kanal: "ozet", device_id: id, adet: kayitlar.length, son_sira: sonSira, devami });
  };

  const silAl = async (g: Baglanti): Promise<void> => {
    const id = (g.kimlik as Kimlik).device_id;
    const h = await ozet.sil(id);
    if (!yolla(g, { type: "tamam", islem: "sil", acik: h.acik })) return;
    gunluk.bilgi("gateway", "ozet_sil", { kanal: "ozet", device_id: id });
  };

  /** Z12: durmuş okumayı açar (§5.8 "Yeniden dene"); okumayı başlatmaz. */
  const yenidenAl = async (g: Baglanti): Promise<void> => {
    const id = (g.kimlik as Kimlik).device_id;
    const h = await ozet.yenidenDene(id);
    if (!yolla(g, { type: "tamam", islem: "yeniden_dene", acik: h.acik })) return;
    gunluk.bilgi("gateway", "ozet_yeniden", { kanal: "ozet", device_id: id });
  };

  // ------------------------------------------------------------------------------------------
  // Çerçeve
  // ------------------------------------------------------------------------------------------

  const cerceveIsle = (g: Baglanti, ham: string): void => {
    const sonuc = ozetYukariCoz(ham);
    if (!sonuc.ok) {
      // Yollar yalnız alan adı ve sıra numarasıdır (değer değil).
      gunluk.uyari("gateway", "cozum_hatasi", { kanal: "ozet", code: sonuc.kod, yollar: sonuc.yollar.join(",").slice(0, 200) });
      return reddet(g, sonuc.kod);
    }
    const m = sonuc.mesaj;
    const asama = g.asama;
    switch (asama.ad) {
      case "hello_bekliyor":
        if (m.type === "hello") return helloAl(g, m);
        return reddet(g, "yetkisiz");
      case "yanit_bekliyor":
        if (m.type === "auth_response") return yanitAl(g, asama, m.signature);
        return reddet(g, "yetkisiz");
      case "ozette":
        if (g.kimlik === null || !yetkiSuruyor(g.kimlik)) return reddet(g, "cihaz_bilinmiyor");
        switch (m.type) {
          case "ayar":
            if (!islemKabul(g)) return;
            return sirayaKoy(g, "ozet_ayar_hatasi", () => ayarAl(g, m));
          case "ozet":
            if (!yazimKabul(g)) return;
            return sirayaKoy(g, "ozet_yazim_hatasi", () => ozetAl(g, m));
          case "notlar_iste":
            return sirayaKoy(g, "ozet_notlar_hatasi", () => notlarAl(g, m));
          case "sil":
            if (!islemKabul(g)) return;
            return sirayaKoy(g, "ozet_sil_hatasi", () => silAl(g));
          case "yeniden_dene":
            if (!islemKabul(g)) return;
            return sirayaKoy(g, "ozet_yeniden_hatasi", () => yenidenAl(g));
          default:
            return reddet(g, "yetkisiz");
        }
      case "kapali":
        return;
    }
  };

  return {
    baglantiAl: (b) => {
      const g: Baglanti = { b, asama: { ad: "hello_bekliyor" }, sureIptal: null, kimlik: null, sira: Promise.resolve(), bekleyen: 0 };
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
      for (const g of [...baglantilar]) {
        if (g.kimlik === null || !acik(g)) continue;
        let suruyor: boolean;
        try {
          suruyor = yetkiSuruyor(g.kimlik);
        } catch (e) {
          hataYaz("yetki_yoklama_hatasi", e);
          continue;
        }
        if (suruyor) continue;
        gunluk.uyari("gateway", "yetki_kalkti", { kanal: "ozet", device_id: g.kimlik.device_id });
        reddet(g, "cihaz_bilinmiyor");
      }
    },
    kapat: () => {
      for (const g of [...baglantilar]) {
        birak(g);
        g.b.kapat(1001, "kapaniyor");
      }
    },
  };
};
