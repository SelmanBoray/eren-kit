/**
 * `/gozlem` kanalı (Kulis K4; `docs/GOZLEM.md`, KULIS-KAYNAKLAR.md §5.3). Eşleşmiş ajanda cihazı (telefon)
 * PC'nin gözlem günlüğünü buradan çeker: kimlik (`eren-gozlem-auth-v1`) → `welcome` → `iste`/`parca`
 * (imleç ve teslim onayı), `ayar` (kaynak anahtarı), `sil` (PC'deki kopya). Yeni eşleştirme yoktur: cihaz
 * `/ajanda` eşleşmesinin anahtarıyla gelir. `gateway.ts` bağlantıyı buraya devreder.
 *
 * Güvenlik sınırı: yalnız kapsamı `ajanda` olan cihaz (`gozlemKapsamdaMi`, `hello`'da ve kimlik sonrası her
 * çerçevede taze okuma). Yukarı çerçeveler veri taşıyamaz (şema). Gözlem verisi yalnız bu bağlantıya yazılır:
 * depoya gitmez (depodan yalnız cihaz kaydı okunur), servis günlüğüne yalnız sayı, kod, şema alan adı ve cihaz kimliği,
 * hata için yalnız hata türü yazılır (`test/gozlem-kanal.test.ts` sabitler).
 *
 * Gözlem yüzü eşzamansızdır: bağlantının çerçeveleri sırayla işlenir (bağlantı başına iş sırası); yanıt
 * gelmeden kapanan bağlantıya bir şey yazılmaz.
 */
import {
  ESKI_CIHAZ_KAPSAMI,
  GOZLEM_CERCEVE_SEMALARI,
  GOZLEM_SINIRLARI,
  GOZLEM_SURUM_KAYIT_TIPLERI,
  GOZLEM_SURUMU,
  gozlemKapsamdaMi,
  gozlemKimlikImzaMetni,
  gozlemYukariCoz,
  semaylaDenetle,
  utf8Bayt,
} from "@eren/protocol";
import type {
  GozlemKaydi,
  GozlemKanalHatasi,
  GozlemKaynakHali,
  GozlemSurumluAsagi,
  GozlemSurumluYukari,
  GozlemSurumNo,
  HataKodu,
} from "@eren/protocol";
import type {
  AnahtarPortu,
  CihazKaydi,
  Depo,
  GozlemYuzu,
  Gunluk,
  IptalEt,
  RastgelePortu,
  SaatPortu,
  WsBaglantisi,
  ZamanlayiciPortu,
} from "./sozlesme.ts";

type Hello = Extract<GozlemSurumluYukari, { type: "hello" }>;
type Iste = Extract<GozlemSurumluYukari, { type: "iste" }>;
type Ayar = Extract<GozlemSurumluYukari, { type: "ayar" }>;
type Sil = Extract<GozlemSurumluYukari, { type: "sil" }>;
/** Yollanacak çerçeve, `v`'siz: sürümü bağlantınınkidir. */
type Asagi = GozlemSurumluAsagi extends infer M ? (M extends { v: number } ? Omit<M, "v"> : never) : never;

/** Kaynak hâlini bağlantının sürümüne indirir: sürüm 1 `siteler`'i tanımaz (katı şema), ona hiç yazılmaz. */
const kaynaklarSurumde = (v: GozlemSurumNo, liste: readonly GozlemKaynakHali[]): GozlemKaynakHali[] =>
  v === 1 ? liste.map(({ siteler: _siteler, ...k }) => k) : [...liste];

/** Bağlantı başına sırada bekleyebilecek en çok çerçeve; telefon yanıtı bekleyip yollar, fazlası kapanır. */
export const GOZLEM_BEKLEYEN_CERCEVE = 4;
/**
 * Bağlantının gönderim tamponunda (istemcinin henüz okumadığı) en çok bu kadar bayt varken yeni iş başlar; fazlası
 * `gecersiz_mesaj` + kapanış. Yanıtı bekleyip yollayan istemcide tampon her istekte boştur; okumadan istek yollayan
 * istemci paylaşılan süreçte belleği büyütemez (iş başına en çok bir aşağı çerçeve: sınır + 320 KiB).
 */
export const GOZLEM_TAMPON_SINIRI = 1024 * 1024;
/** Kanalın (bütün bağlantılar) dakikada kabul ettiği en çok `ayar`: her biri yoklayıcı sürecini başlatıp durdurabilir. */
export const GOZLEM_AYAR_SINIRI = 10;
/** `parca` zarfının (kayıtlar dışı alanlar) payı; kayıtların bayt sınırı `PARCA_BAYT`. */
const ZARF_PAYI = 256;

export interface GozlemKanaliBagimliliklari {
  depo: Pick<Depo, "kapsamliCihazGetir">;
  gozlem: GozlemYuzu;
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

export interface GozlemKanali {
  /** `/gozlem` yolundan gelen yeni bağlantı (gateway çalışıyorken). */
  baglantiAl(b: WsBaglantisi): void;
  /** Kaldırılan ya da anahtarı değişen cihazın açık bağlantılarını kapatır. */
  yetkiYokla(): void;
  /** Bütün bağlantıları kapatır (servis kapanışı). */
  kapat(): void;
}

interface Kimlik {
  readonly device_id: string;
  readonly public_key: string;
}

type Asama =
  | { ad: "hello_bekliyor" }
  | { ad: "yanit_bekliyor"; cihaz: CihazKaydi; client_nonce: string; server_nonce: string }
  | { ad: "gozlemde" }
  | { ad: "kapali" };

/**
 * Gönderim tamponunu bildiren bağlantı (`gateway-ajanda.ts` `TamponluWsBaglantisi` ile aynı): gerçeği `dis-dunya`
 * `bekleyenBayt` (`ws` `bufferedAmount`). Sözleşmedeki `WsBaglantisi`'nde yok; yoksa (sahte bağlantı) 0 sayılır.
 */
type TamponluWs = WsBaglantisi & { readonly bekleyenBayt?: () => number };

/** Atlanan kayıtların günlüğe yazılan sıra ve alan yolu sayısı (içerik değil). */
const ATLANAN_SIRA_SAYISI = 10;
const AYAR_PENCERESI_MS = 60_000;

interface Baglanti {
  readonly b: TamponluWs;
  /** `hello`'nun `v`'si; o ana dek `null` (ret çerçevesi en yeni sürümle gider). */
  surum: GozlemSurumNo | null;
  asama: Asama;
  sureIptal: IptalEt | null;
  kimlik: Kimlik | null;
  /** Bağlantının iş sırası; `bekleyen` sıradaki iş sayısı. */
  sira: Promise<void>;
  bekleyen: number;
  /** Bu bağlantıda `iste` işlendi mi: imleç yalnız ilk istekte geri alınabilir (`GozlemOkumaIstegi.ilk`). */
  isteGeldi: boolean;
}

const kapanisKodu = (code: HataKodu): number => {
  if (code === "mesaj_cok_buyuk") return 1009;
  if (code === "protokol_uyumsuz") return 1002;
  if (code === "ic_hata") return 1011;
  return 1008;
};

export const gozlemKanaliKur = (d: GozlemKanaliBagimliliklari): GozlemKanali => {
  const { depo, gozlem, anahtar, rastgele, saat, zamanlayici, gunluk } = d;
  const baglantilar = new Set<Baglanti>();
  /** Kabul edilen son `ayar`'ların anları (bütün bağlantılar; `GOZLEM_AYAR_SINIRI`). */
  let ayarAnlari: number[] = [];

  // Hata iletisi gözlem verisi ya da dosya yolu taşıyabilir: yalnız türü yazılır.
  const hataYaz = (olay: string, e: unknown): void => {
    gunluk.hata("gateway", olay, { kanal: "gozlem", hata_turu: e instanceof Error ? e.name : typeof e });
  };

  const acik = (g: Baglanti): boolean => g.asama.ad !== "kapali";
  const surumu = (g: Baglanti): GozlemSurumNo => g.surum ?? GOZLEM_SURUMU;

  const birak = (g: Baglanti): void => {
    g.asama = { ad: "kapali" };
    g.sureIptal?.();
    g.sureIptal = null;
    baglantilar.delete(g);
  };

  const reddet = (g: Baglanti, code: GozlemKanalHatasi): void => {
    if (!acik(g)) return;
    gunluk.uyari("gateway", "baglanti_ret", { kanal: "gozlem", code });
    g.b.gonder(JSON.stringify({ v: g.surum ?? GOZLEM_SURUMU, type: "error", code }));
    birak(g);
    g.b.kapat(kapanisKodu(code), code);
  };

  /**
   * Çerçeveyi kablo şemasından geçirip yollar. Tutmazsa kabloya çıkmaz, bağlantı `ic_hata` ile kapanır;
   * günlüğe yalnız tür ve alan yolları (değer değil). `false`: yollanmadı.
   */
  const yolla = (g: Baglanti, govde: Asagi): boolean => {
    if (!acik(g)) return false;
    const v = g.surum ?? GOZLEM_SURUMU;
    const m = { v, ...govde };
    const s = semaylaDenetle(GOZLEM_CERCEVE_SEMALARI[v].Asagi, m);
    if (!s.ok) {
      gunluk.hata("gateway", "asagi_denetim_hatasi", { kanal: "gozlem", type: m.type, yollar: s.yollar.join(",") });
      reddet(g, "ic_hata");
      return false;
    }
    g.b.gonder(JSON.stringify(s.mesaj));
    return true;
  };

  // Eşleşme hâlâ geçerli mi: kayıt var, kapsamı bu yolu açıyor, anahtar aynı. Kaldırma ayrı süreçten gelir.
  const yetkiSuruyor = (k: Kimlik): boolean => {
    const kayit = depo.kapsamliCihazGetir(k.device_id);
    return kayit !== null && gozlemKapsamdaMi(kayit.kapsam ?? ESKI_CIHAZ_KAPSAMI) && kayit.public_key === k.public_key;
  };

  /**
   * İşi bağlantının sırasına koyar. Hata bağlantıyı `ic_hata` ile kapatır; kapanmış bağlantıda iş koşmaz. İş
   * başlarken istemci önceki yanıtları okumamışsa (`GOZLEM_TAMPON_SINIRI`) iş koşmaz, bağlantı kapanır: sınır iş
   * sayısını değil okunmamış baytı tutar.
   */
  const sirayaKoy = (g: Baglanti, olay: string, f: () => Promise<void>): void => {
    if (g.bekleyen >= GOZLEM_BEKLEYEN_CERCEVE) return reddet(g, "gecersiz_mesaj");
    g.bekleyen += 1;
    g.sira = g.sira
      .then(async () => {
        if (!acik(g)) return;
        if ((g.b.bekleyenBayt?.() ?? 0) > GOZLEM_TAMPON_SINIRI) {
          gunluk.uyari("gateway", "tampon_doldu", { kanal: "gozlem", device_id: g.kimlik?.device_id ?? null });
          return reddet(g, "gecersiz_mesaj");
        }
        try {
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
  // Kimlik
  // ------------------------------------------------------------------------------------------

  const helloAl = (g: Baglanti, m: Hello): void => {
    // Bağlantının sürümü `hello`'nunkidir; bundan sonra başka `v` `protokol_uyumsuz` (`gozlemYukariCoz`).
    g.surum = m.v;
    // Erken: yerel oturum sunucudan imza alamaz, cihaz kaydının varlığını da öğrenemez.
    if (!d.uzakIzinli(g.b.uzakIp)) return reddet(g, "ip_uyusmuyor");
    const kayit = depo.kapsamliCihazGetir(m.device_id);
    if (kayit === null) return reddet(g, "cihaz_bilinmiyor");
    // Sınama başlamadan: sohbet kapsamlı cihaz bu yoldan sunucu imzası bile almaz.
    if (!gozlemKapsamdaMi(kayit.kapsam ?? ESKI_CIHAZ_KAPSAMI)) return reddet(g, "kanal_desteklenmiyor");
    const server_nonce = Buffer.from(rastgele.baytlar(32)).toString("base64");
    const server_signature = anahtar.imzala(
      gozlemKimlikImzaMetni({ rol: "pc", device_id: kayit.device_id, client_nonce: m.client_nonce, server_nonce }),
    );
    if (!yolla(g, { type: "auth_challenge", server_nonce, server_signature })) return;
    g.asama = { ad: "yanit_bekliyor", cihaz: kayit, client_nonce: m.client_nonce, server_nonce };
  };

  const yanitAl = (g: Baglanti, a: Extract<Asama, { ad: "yanit_bekliyor" }>, signature: string): void => {
    const metin = gozlemKimlikImzaMetni({
      rol: "telefon",
      device_id: a.cihaz.device_id,
      client_nonce: a.client_nonce,
      server_nonce: a.server_nonce,
    });
    if (!anahtar.dogrula(a.cihaz.public_key, metin, signature)) return reddet(g, "imza_gecersiz");
    if (g.b.uzakIp !== a.cihaz.tailscale_ip) return reddet(g, "ip_uyusmuyor");
    const kimlik: Kimlik = { device_id: a.cihaz.device_id, public_key: a.cihaz.public_key };
    // `hello` ile `auth_response` arasında kaldırılmış ya da kapsamı değişmiş olabilir: taze okunur.
    if (!yetkiSuruyor(kimlik)) return reddet(g, "cihaz_bilinmiyor");
    g.sureIptal?.();
    g.sureIptal = null;
    g.kimlik = kimlik;
    g.asama = { ad: "gozlemde" };
    g.b.kimlikDogrulandi();
    gunluk.bilgi("gateway", "kimlik_tamam", { kanal: "gozlem", device_id: kimlik.device_id });
    sirayaKoy(g, "gozlem_ozet_hatasi", async () => {
      const o = await gozlem.ozet();
      yolla(g, {
        type: "welcome",
        gunluk_id: o.gunluk_id,
        son_sira: o.son_sira,
        server_time_ms: saat.simdiMs(),
        kaynaklar: kaynaklarSurumde(surumu(g), o.kaynaklar),
      });
    });
  };

  // ------------------------------------------------------------------------------------------
  // Kimlik sonrası
  // ------------------------------------------------------------------------------------------

  /**
   * `iste` → `parca`. Kayıtlar tek tek kablo şemasından geçer; tutmayan (servis hatası) atlanır ama imleç onu
   * da geçer (telefon takılmaz). Sırası öncekinden büyük olmayan kayıt (bozuk günlükte çift sıra) da atlanır:
   * parça zarfı sıranın kesin artmasını ister, tek bozuk satır kanalı tıkamaz. Atlanan kayıt sonradan silinir:
   * günlüğe hata düzeyinde sırası ve tutmayan alan yolları yazılır (değer değil). Parça `PARCA_BAYT`'ı aşacaksa
   * kesilir, `devami` olur; ilk kayıt her zaman sığar.
   */
  const isteAl = async (g: Baglanti, m: Iste): Promise<void> => {
    const kimlik = g.kimlik as Kimlik;
    const v = surumu(g);
    const kayitSemasi = GOZLEM_CERCEVE_SEMALARI[v].Kayit;
    const surumTipleri: ReadonlySet<string> = new Set(GOZLEM_SURUM_KAYIT_TIPLERI[v]);
    const azami = Math.min(m.azami ?? GOZLEM_SINIRLARI.PARCA_ADET, GOZLEM_SINIRLARI.PARCA_ADET);
    const ilk = !g.isteGeldi;
    g.isteGeldi = true;
    // Eski sürümün onayı taşıyamadığı kayıtları kapsamaz; en yeni sürüm bütün tipleri taşır (bkz. `GozlemOkumaIstegi`).
    const okuma = await gozlem.oku({
      gunluk_id: m.gunluk_id,
      sonra_sira: m.sonra_sira,
      azami,
      tipler: v === GOZLEM_SURUMU ? undefined : GOZLEM_SURUM_KAYIT_TIPLERI[v],
      ilk,
    });
    if (!acik(g)) return;
    const kayitlar: GozlemKaydi[] = [];
    /** Bağlantının sürümünde olmayan (daha yeni) tipte kayıt: hata değildir, imleç sessizce geçer. */
    let surumDisi = 0;
    let sonSira = okuma.sonra_sira;
    let bayt = ZARF_PAYI;
    let devami = okuma.devami;
    const atlanan: number[] = [];
    const nedenler = new Set<string>();
    const yollar = new Set<string>();
    const atla = (sira: number, neden: string, y: readonly string[]): void => {
      atlanan.push(sira);
      nedenler.add(neden);
      for (const yol of y) if (yol !== "") yollar.add(yol);
    };
    for (const k of okuma.kayitlar) {
      if (!(k.sira > sonSira)) {
        atla(k.sira, "sira", ["sira"]);
        continue;
      }
      if (!surumTipleri.has(k.tip)) {
        surumDisi += 1;
        if (Number.isSafeInteger(k.sira)) sonSira = Math.max(sonSira, k.sira);
        continue;
      }
      const s = semaylaDenetle(kayitSemasi, k);
      if (!s.ok) {
        atla(k.sira, "sema", s.yollar);
        // Tam sayı olmayan sıra imlece giremez (parça zarfı tutmazdı); öyle kayıt yalnız atlanır.
        if (Number.isSafeInteger(k.sira)) sonSira = Math.max(sonSira, k.sira);
        continue;
      }
      const n = utf8Bayt(JSON.stringify(s.mesaj)).length + 1;
      if (kayitlar.length > 0 && bayt + n > GOZLEM_SINIRLARI.PARCA_BAYT) {
        devami = true;
        break;
      }
      kayitlar.push(s.mesaj);
      bayt += n;
      sonSira = Math.max(sonSira, s.mesaj.sira);
    }
    if (okuma.gunluk_id === null) {
      kayitlar.length = 0;
      devami = false;
      sonSira = 0;
    }
    if (atlanan.length > 0) {
      gunluk.hata("gateway", "gozlem_kayit_atlandi", {
        kanal: "gozlem",
        adet: atlanan.length,
        neden: [...nedenler].sort().join(","),
        siralar: atlanan.slice(0, ATLANAN_SIRA_SAYISI).join(","),
        yollar: [...yollar].slice(0, ATLANAN_SIRA_SAYISI).join(",").slice(0, 200),
      });
    }
    if (!yolla(g, { type: "parca", gunluk_id: okuma.gunluk_id, kayitlar, son_sira: sonSira, devami })) return;
    gunluk.bilgi("gateway", "gozlem_parca", {
      kanal: "gozlem",
      device_id: kimlik.device_id,
      adet: kayitlar.length,
      ...(surumDisi > 0 && { surum_disi: surumDisi }),
      son_sira: sonSira,
      devami,
      // Telefonun imleci bu günlüğün değil (kimlik tutmadı ya da PC'nin sayacını aştı): onay yok, baştan.
      bastan: okuma.gunluk_id !== m.gunluk_id || okuma.sonra_sira !== m.sonra_sira,
    });
  };

  const ayarAl = async (g: Baglanti, m: Ayar): Promise<void> => {
    const siteler = "siteler" in m ? m.siteler : undefined;
    const kaynaklar = await gozlem.ayarla({ kaynak: m.kaynak, acik: m.acik, basliklar: m.basliklar, siteler });
    if (!yolla(g, { type: "tamam", islem: "ayar", kaynaklar: kaynaklarSurumde(surumu(g), kaynaklar) })) return;
    gunluk.bilgi("gateway", "gozlem_ayar", {
      kanal: "gozlem",
      device_id: (g.kimlik as Kimlik).device_id,
      kaynak: m.kaynak,
      acik: m.acik,
      ...(m.basliklar !== undefined && { basliklar: m.basliklar }),
      ...(siteler !== undefined && { siteler }),
    });
  };

  const silAl = async (g: Baglanti, m: Sil): Promise<void> => {
    const kaynaklar = await gozlem.sil(m.kaynak);
    if (!yolla(g, { type: "tamam", islem: "sil", kaynaklar: kaynaklarSurumde(surumu(g), kaynaklar) })) return;
    gunluk.bilgi("gateway", "gozlem_sil", { kanal: "gozlem", device_id: (g.kimlik as Kimlik).device_id, kaynak: m.kaynak ?? "hepsi" });
  };

  /**
   * `ayar` kanal genelinde dakikada `GOZLEM_AYAR_SINIRI` ile sınırlıdır (her biri yoklayıcı sürecini başlatıp
   * durdurabilir; yeniden bağlanmak sayacı sıfırlamaz). Aşan `gecersiz_mesaj` + kapanış, ayar uygulanmaz.
   */
  const ayarKabul = (g: Baglanti): boolean => {
    const simdi = saat.simdiMs();
    ayarAnlari = ayarAnlari.filter((t) => simdi - t < AYAR_PENCERESI_MS);
    if (ayarAnlari.length >= GOZLEM_AYAR_SINIRI) {
      gunluk.uyari("gateway", "ayar_siniri", { kanal: "gozlem", device_id: (g.kimlik as Kimlik).device_id });
      reddet(g, "gecersiz_mesaj");
      return false;
    }
    ayarAnlari.push(simdi);
    return true;
  };

  // ------------------------------------------------------------------------------------------
  // Çerçeve
  // ------------------------------------------------------------------------------------------

  const cerceveIsle = (g: Baglanti, ham: string): void => {
    const sonuc = gozlemYukariCoz(ham, g.surum ?? undefined);
    if (!sonuc.ok) {
      gunluk.uyari("gateway", "cozum_hatasi", { kanal: "gozlem", code: sonuc.kod, yollar: sonuc.yollar.join(",") });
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
      case "gozlemde":
        // Kimlik sonrası her çerçeve: kaldırılan cihaz yoklamayı beklemeden ilk çerçevede kapanır.
        if (g.kimlik === null || !yetkiSuruyor(g.kimlik)) return reddet(g, "cihaz_bilinmiyor");
        if (m.type === "iste") return sirayaKoy(g, "gozlem_okuma_hatasi", () => isteAl(g, m));
        if (m.type === "ayar") {
          if (!ayarKabul(g)) return;
          return sirayaKoy(g, "gozlem_ayar_hatasi", () => ayarAl(g, m));
        }
        if (m.type === "sil") return sirayaKoy(g, "gozlem_sil_hatasi", () => silAl(g, m));
        return reddet(g, "yetkisiz");
      case "kapali":
        return;
    }
  };

  return {
    baglantiAl: (b) => {
      const g: Baglanti = { b, surum: null, asama: { ad: "hello_bekliyor" }, sureIptal: null, kimlik: null, sira: Promise.resolve(), bekleyen: 0, isteGeldi: false };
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
        gunluk.uyari("gateway", "yetki_kalkti", { kanal: "gozlem", device_id: g.kimlik.device_id });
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
