import {
  AJANDA_ALANLARI,
  AJANDA_LISTE_ALANLARI,
  AJANDA_LISTE_ANAHTARLARI,
  AJANDA_LISTE_TABAN_SATIR,
  type AjandaAlanDegisikligi,
  type AjandaAlani,
  type AjandaBaglanti,
  type AjandaEki,
  type AjandaGecmisGirdisi,
  type AjandaListeKurali,
  type AjandaListeTabaniSonucu,
  type AjandaListeTabaniYokNedeni,
  type AjandaKonumKapisiNedeni,
  ajandaBolgeTabani,
  ajandaKonumKapisi,
  ajandaListeBirlesimi,
  ajandaListeTabani,
  AjandaKaydi,
  type AjandaKayitOzeti,
  type AjandaParca,
  type AjandaRetNedeni,
  type AjandaZamani,
  type AjandaZamaniGirdisi,
  ajandaZamanOzeti,
  type Hatirlatma,
  type HatirlatmaGirdisi,
  hatirlatmaOzeti,
  kanonikJson,
} from "@eren/protocol";
import type { AjandaBagimliliklari, AjandaDegisiklikYazimi, TakvimPortu } from "./sozlesme.ts";

/**
 * Ajanda modülünün iç yardımcıları (`ajanda.ts` ve `ajanda-araclar.ts` paylaşır): adım sonucu, geçmiş
 * parçası (fark), dilim doldurma ve denetimi, doğrulayıp yazma, araç çıktısının kayıt özeti. Kayıt
 * metni hiçbir yerde günlüğe gitmez; burada günlük yok.
 */

export const MODUL = "ajanda";

/** Bir kural adımının sonucu: değer ya da kapalı listeden ret nedeni. */
export type Adim<T> = { ok: true; deger: T } | { ok: false; neden: AjandaRetNedeni };
export const reddet = (neden: AjandaRetNedeni): { ok: false; neden: AjandaRetNedeni } => ({ ok: false, neden });

/** Kaydın yazılacak hali: `revizyon` ve `guncelleme_ms`'i depo koyar. */
export type YeniHal = AjandaDegisiklikYazimi["kayit"];
export type GecmisGovdesi = AjandaDegisiklikYazimi["girdi"];

export type AjandaDeposu = AjandaBagimliliklari["depo"];

export function govde(k: AjandaKaydi): YeniHal {
  const { revizyon: _r, guncelleme_ms: _g, ...geri } = k;
  return geri;
}

/** Geçmişte izlenen alanlar: kayıt alanları + taslak ve silinme. `ornekler` ayrıca (tam liste). */
const IZLENEN = [...AJANDA_ALANLARI, "taslak", "silindi"] as const;

/**
 * İki hal arasındaki fark: yalnız değişen alanların öncesi ve sonrası (`AjandaParca`). Olmayan alan
 * `null`. `ornekler` değiştiyse iki tam liste (budama ya da `ORNEK_ADET` atması geçmişte durur).
 */
export function fark(
  once: YeniHal,
  sonra: YeniHal,
  sec: { ornekler?: boolean } = {},
): { onceki: AjandaParca; sonraki: AjandaParca } {
  const onceki: Record<string, unknown> = {};
  const sonraki: Record<string, unknown> = {};
  for (const alan of IZLENEN) {
    const a = once[alan] ?? null;
    const s = sonra[alan] ?? null;
    if (kanonikJson(a) === kanonikJson(s)) continue;
    onceki[alan] = a;
    sonraki[alan] = s;
  }
  if (sec.ornekler !== false && kanonikJson(once.ornekler) !== kanonikJson(sonra.ornekler)) {
    onceki.ornekler = once.ornekler;
    sonraki.ornekler = sonra.ornekler;
  }
  return { onceki: onceki as AjandaParca, sonraki: sonraki as AjandaParca };
}

/** Doğan kaydın geçmiş parçası: kaydın var olan alanları, durum ve taslak. */
export function dogumParcasi(k: YeniHal): AjandaParca {
  const p: Record<string, unknown> = {};
  for (const alan of AJANDA_ALANLARI) if (k[alan] !== undefined) p[alan] = k[alan];
  p.taslak = k.taslak;
  return p as AjandaParca;
}

/** Kaydın var olan alanları (kanonik sırada): emirle doğan kaydın `elle_alanlar`'ı için. */
export function verilenAlanlar(g: Partial<Record<AjandaAlani, unknown>>, haric: readonly AjandaAlani[] = ["durum"]): AjandaAlani[] {
  return AJANDA_ALANLARI.filter((a) => !haric.includes(a) && g[a] !== undefined);
}

// Dilim

/** Araç zamanının dilimi verilmemişse turun mesaj anının dilimi (`AJANDA.md` "Araç yolu"). */
export function zamanDoldur(z: AjandaZamaniGirdisi, dilim: string): AjandaZamani {
  if (z.kesinlik === "belirsiz") return z;
  return { ...z, saat_dilimi: z.saat_dilimi ?? dilim };
}

export function hatirlatmaDoldur(h: HatirlatmaGirdisi, dilim: string): Hatirlatma {
  if (h.tur === "once") return h;
  return { ...h, saat_dilimi: h.saat_dilimi ?? dilim };
}

/** Zamanın ve `mutlak` hatırlatmaların dilimi servisin veritabanında var mı (`saat_dilimi_bilinmiyor`). */
export function dilimlerBilinir(
  takvim: TakvimPortu,
  zaman: AjandaZamani | null | undefined,
  hatirlatmalar: readonly Hatirlatma[] | undefined,
): boolean {
  if (zaman !== null && zaman !== undefined && zaman.kesinlik !== "belirsiz" && !takvim.dilimBiliniyorMu(zaman.saat_dilimi)) {
    return false;
  }
  return (hatirlatmalar ?? []).every((h) => h.tur !== "mutlak" || takvim.dilimBiliniyorMu(h.saat_dilimi));
}

/** Kaydın kendi dilimi (`belirsiz` ya da zamansızda yok). */
export function kayitDilimi(k: Pick<AjandaKaydi, "zaman">): string | undefined {
  return k.zaman === undefined || k.zaman.kesinlik === "belirsiz" ? undefined : k.zaman.saat_dilimi;
}

// Yazım

/**
 * Yeni hali `AjandaKaydi` ile doğrular (bozuksa `tutarsiz_kayit`, hiçbir şey yazılmaz), sonra depoya
 * tek değişiklik olarak yazar. Depo atarsa (veritabanı, iç tutarlılık) hata yukarı gider: çağıran
 * işlemi geri alır ve `ic_hata` döner.
 */
export function dogrulaVeYaz(
  depo: AjandaDeposu,
  yeni: YeniHal,
  revizyon: number,
  girdi: GecmisGovdesi,
  ts_ms: number,
): Adim<AjandaKaydi> {
  if (!AjandaKaydi.safeParse({ ...yeni, revizyon, guncelleme_ms: ts_ms }).success) return reddet("tutarsiz_kayit");
  return { ok: true, deger: depo.ajandaDegisiklikYaz({ kayit: yeni, girdi, ts_ms }) };
}

/**
 * Değişikliğin anı: servis saati, ama kaydın son güncellemesinden geri değil (saat geri alınsa da
 * `guncelleme_ms >= olusturma_ms` ve kayıt başına zaman sırası korunur).
 */
export function degisiklikAni(simdi: number, onceki: Pick<AjandaKaydi, "guncelleme_ms"> | null): number {
  return onceki === null ? simdi : Math.max(simdi, onceki.guncelleme_ms);
}

/** Araç çıktısının kayıt özeti: metin, bölge adı ve konum taşımaz (`AjandaKayitOzeti`). */
export function kayitOzeti(k: AjandaKaydi, simdiMs: number, takvim: TakvimPortu): AjandaKayitOzeti {
  const ozet: AjandaKayitOzeti = {
    kayit_id: k.kayit_id,
    revizyon: k.revizyon,
    durum: k.durum,
    taslak: k.taslak,
    silindi: k.silindi,
    hatirlatma: hatirlatmaOzeti(k, simdiMs, takvim.anCevir),
  };
  if (k.zaman !== undefined) ozet.zaman = ajandaZamanOzeti(k.zaman);
  // v3: varış kuralı (pencere, çıkış bayrağı); bölge adı ve konum özete girmez.
  if (k.varis !== undefined) ozet.varis = k.varis;
  return ozet;
}

// Liste birleşimi (telefonun `guncelle`'si; `protocol` `ajanda-liste.ts`)

/** Taban kurulumunda geçmişin okunduğu en büyük sayfa (sayfa, temele kalan revizyon sayısıyla da sınırlıdır). */
const TABAN_SAYFA = 16;

/** Taban kurulumu için okunan geçmiş: satırlar (en yeniden temele) ve depodan okunan satır sayısı. */
export type TabanSatirlari = { satirlar: AjandaGecmisGirdisi[]; okunan: number };

/**
 * Taban kurulumunun geçmişi: kaydın geçmişi en yeniden geriye sayfa sayfa, temel satırına, temelden eski bir
 * satıra, geçmişin başına ya da `AJANDA_LISTE_TABAN_SATIR` aşılana kadar okunur. `okunan`: depodan okunan satır
 * sayısı (en çok `AJANDA_LISTE_TABAN_SATIR + TABAN_SAYFA`; temel güncelse 1). Temel güncelden büyükse hiç okunmaz.
 * Liste tabanı (`ajandaListeTabani`) ve bölge tabanı (`ajandaBolgeTabani`) aynı okumayı paylaşır (`tabanOkuyucu`).
 */
export function tabanSatirlariOku(depo: Pick<AjandaDeposu, "ajandaGecmisi">, k: AjandaKaydi, temel: number): TabanSatirlari {
  const satirlar: AjandaGecmisGirdisi[] = [];
  let okunan = 0;
  if (temel <= k.revizyon) {
    let once: number | undefined;
    for (;;) {
      // Revizyonlar tek sayaçtandır: `[temel, once)` aralığında kaydın en çok `once - temel` satırı vardır.
      const adet = Math.min(TABAN_SAYFA, (once ?? k.revizyon + 1) - temel);
      if (adet <= 0) break;
      const sayfa = depo.ajandaGecmisi({ kayit_id: k.kayit_id, adet, ...(once === undefined ? {} : { once_rev: once }) });
      okunan += sayfa.length;
      let bitti = sayfa.length < adet;
      for (const s of sayfa) {
        if (s.rev < temel) {
          bitti = true;
          break;
        }
        satirlar.push(s);
        if (s.rev === temel) {
          bitti = true;
          break;
        }
      }
      if (bitti || satirlar.length > AJANDA_LISTE_TABAN_SATIR) break;
      once = sayfa[sayfa.length - 1]!.rev;
    }
  }
  return { satirlar, okunan };
}

/** Geçmişi ilk istekte bir kez okuyan okuyucu (`guncelle`'de liste ve bölge tabanı aynı okumayı paylaşır). */
export function tabanOkuyucu(depo: Pick<AjandaDeposu, "ajandaGecmisi">, k: AjandaKaydi, temel: number): () => TabanSatirlari {
  let okunmus: TabanSatirlari | undefined;
  return () => (okunmus ??= tabanSatirlariOku(depo, k, temel));
}

/** `temel_revizyon`'daki listeler (`ajandaListeTabani`); okuma `tabanSatirlariOku`'dur. */
export function listeTabaniOku(
  depo: Pick<AjandaDeposu, "ajandaGecmisi">,
  k: AjandaKaydi,
  temel: number,
  kendi: string,
  oku: () => TabanSatirlari = tabanOkuyucu(depo, k, temel),
): { sonuc: AjandaListeTabaniSonucu; okunan: number } {
  const { satirlar, okunan } = oku();
  return { sonuc: ajandaListeTabani({ temel, guncel: k, satirlar, kendi }), okunan };
}

export type ListeBirlesimi =
  | {
      ok: true;
      /** Liste alanları birleşmiş değişiklik (boş liste `null`: alan kalkar). */
      degisiklik: AjandaAlanDegisikligi;
      /** Taban kurulamadığı için çıkarmaları uygulanmayan liste alanları (`korunan_alanlar`), kanonik sırada. */
      korunan: AjandaAlani[];
      /** Taban kurulamadıysa nedeni (günlük); liste alanı yoksa ya da taban kurulduysa yok. */
      taban_yok?: AjandaListeTabaniYokNedeni;
      /** Taban için okunan geçmiş satırı (ölçüm). */
      okunan: number;
    }
  | { ok: false; kural: AjandaListeKurali };

/**
 * Telefonun `guncelle`'sindeki liste alanlarını (`ekler`, `baglantilar`) tabana göre birleştirir
 * (`ajandaListeBirlesimi`); öteki alanlar aynen geçer. Değişiklik liste alanı taşımıyorsa (v2 istemci ya da
 * yalnız tekil alan) geçmiş okunmaz, değişiklik aynen döner. Taban kurulamazsa "yalnız ekle": hiçbir öğe
 * çıkarılmaz; çıkarması bastırılan alan `korunan`'a girer (işlem sonucu ve geçmiş satırı `korunan_alanlar`).
 * Sonuç sınırı aşarsa `{ok:false, kural}` (çağıran `tutarsiz_kayit` ve v3'te `kural` döner). Asistan aracının
 * yolu buraya girmez: araç `ekler` yazamaz, bağlantıyı `baglanti_ekle`/`baglanti_cikar` ile güncel kayda uygular.
 */
export function listeleriBirlestir(
  depo: Pick<AjandaDeposu, "ajandaGecmisi">,
  k: AjandaKaydi,
  d: AjandaAlanDegisikligi,
  temel: number,
  kendi: string,
  oku: () => TabanSatirlari = tabanOkuyucu(depo, k, temel),
): ListeBirlesimi {
  const alanlar = AJANDA_LISTE_ALANLARI.filter((a) => d[a] !== undefined);
  if (alanlar.length === 0) return { ok: true, degisiklik: d, korunan: [], okunan: 0 };
  const { sonuc, okunan } = listeTabaniOku(depo, k, temel, kendi, oku);
  const yeni: Record<string, unknown> = { ...d };
  const korunan: AjandaAlani[] = [];
  for (const alan of alanlar) {
    const b =
      alan === "ekler"
        ? ajandaListeBirlesimi<"ek_id">(sonuc.ok ? sonuc.taban.ekler : null, d.ekler ?? [], k.ekler ?? [], AJANDA_LISTE_ANAHTARLARI.ekler)
        : ajandaListeBirlesimi<"url">(
            sonuc.ok ? sonuc.taban.baglantilar : null,
            d.baglantilar ?? [],
            k.baglantilar ?? [],
            AJANDA_LISTE_ANAHTARLARI.baglantilar,
          );
    if (!b.ok) return { ok: false, kural: b.kural };
    if (b.bastirilan.length > 0) korunan.push(alan);
    yeni[alan] = b.liste.length === 0 ? null : (b.liste as AjandaEki[] | AjandaBaglanti[]);
  }
  return { ok: true, degisiklik: yeni as AjandaAlanDegisikligi, korunan, ...(sonuc.ok ? {} : { taban_yok: sonuc.neden }), okunan };
}

// Bölge ve konum çifti (telefonun `guncelle`'si; `protocol` `ajandaKonumKapisi`)

export type KonumKapisi = {
  /** Konumu kapıdan geçmezse `bolge_konumu`'su çıkarılmış değişiklik; geçerse aynen. */
  degisiklik: AjandaAlanDegisikligi;
  /** Kapı kapandıysa nedeni (günlük; `korunan_alanlar`'a `bolge_konumu` girer). */
  neden?: AjandaKonumKapisiNedeni;
  /** Taban kurulamadıysa nedeni (günlük). */
  taban_yok?: AjandaListeTabaniYokNedeni;
};

/**
 * `bolge` ile `bolge_konumu` tek çifttir. Telefonun `guncelle`'si `bolge_konumu` verip `bolge` vermiyorsa konum,
 * yalnız kaydın güncel bölgesi `temel_revizyon`'daki bölgeyle (`ajandaBolgeTabani`, liste tabanıyla aynı geçmiş
 * ve `kendi` ölçütü) aynı yerse uygulanır; değilse ya da taban kurulamazsa konum değişiklikten çıkarılır, kalan
 * değişiklik uygulanır ve çağıran `bolge_konumu`'yu `korunan_alanlar`'a koyar. Değişiklik konum taşımıyorsa
 * (v2 istemci, asistan aracı: araçta `bolge_konumu` yok) ya da çifti birlikte veriyorsa geçmiş okunmaz.
 */
export function konumKapisi(
  k: AjandaKaydi,
  d: AjandaAlanDegisikligi,
  temel: number,
  kendi: string,
  oku: () => TabanSatirlari,
): KonumKapisi {
  if (d.bolge_konumu === undefined || d.bolge !== undefined) return { degisiklik: d };
  const t = ajandaBolgeTabani({ temel, guncel: k, satirlar: oku().satirlar, kendi });
  const kapi = ajandaKonumKapisi({ degisiklik: d, guncel: k, taban: t.ok ? t.taban : null });
  if (kapi.uygula) return { degisiklik: d };
  const { bolge_konumu: _k, ...geri } = d;
  return { degisiklik: geri, neden: kapi.neden, ...(t.ok ? {} : { taban_yok: t.neden }) };
}
