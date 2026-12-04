/**
 * Özet deposu (Ezber Z11; `docs/OZET.md` "PC'de saklama", EZBER.md §5.4). "Eren de okusun" açıkken telefonun
 * `/ozet`'ten yolladığı günlük özetleri ve (Z12'de) asistanın yazdığı notları `<veri kökü>\ozet\` altında, cihaz
 * başına ayrı alanda tutar:
 *
 *   ozet\c<32 onaltılık>\durum.json        rıza (anahtar), son özet günü, son not sırası, okuma sayaçları
 *   ozet\c<32 onaltılık>\gelen\<gün>.json  özet; aynı gün yenisinin yerini alır, `GUN_GERI` günden eskisi silinir
 *   ozet\c<32 onaltılık>\notlar.jsonl      notlar, sıra artan, en çok `OZET_NOT_SINIRI`
 *
 * Alan adı cihaz kimliğinin özetidir (kimlik dosya adına girmez). Rıza her yazımda `durum.json`'dan taze okunur;
 * kapalı, yok ya da okunamıyorsa özet yazılmaz (kapalı sayılır). Rızayı yalnız `ayarla` açar.
 *
 * Silme dosyaları gerçekten siler: `sil` önce `sil_bekliyor` işaretini yazar, sonra `gelen\`'i ve notları siler,
 * sonra işareti kaldırır (çökme olursa bakım bitirir); `cihazSil` alanı `silinecek-…` adına taşıyıp siler. Bütün
 * işlemler tek iş sırasındadır. Dosya sistemine yalnız `OzetDiski` portundan dokunur. Günlüğe yalnız olay adı,
 * cihaz kimliği, gün, bayt ve neden yazılır; hata için yalnız türü: özet içeriği günlüğe ve hata metnine girmez.
 *
 * Z12 okuma işi (`ozet-okuma.ts`) depoya yalnız `okumaBaslat` / `okumaBitir` / `okumaKurtar` / `acikCihazlar` ile
 * dokunur. Maliyet kuralları burada, tek iş sırasında ve diske yazılarak uygulanır: deneme okuma BAŞLAMADAN
 * `durum.json`'a yazılır (sayaç, oturum kimliği), böylece çökme ya da yeniden başlama fazladan okuma doğurmaz.
 * Yerel gün ve ay geri gitmez (saat geri alınırsa kayıtlı değer korunur, iki günden/aydan fazla ileride kalmışsa
 * bugüne çekilir); özet günü kesin artan olmalıdır, yani saat oynasa da aynı özet ikinci kez okunmaz.
 *
 * Bu modülü yalnız `ana.ts` ve `ozet-sil.ts` (`eren ozet sil`) içe aktarır; asistan, araç ve konuşma modülleri
 * aktarmaz (`ozet-bagimlilik.test.ts`).
 */
import {
  OZET_SINIRLARI,
  OzetGovdesi,
  ozetGovdeBayti,
  OzetNotGirdisi,
  OzetNotu,
  semaylaDenetle,
  sha256Hex,
  utf8Bayt,
} from "@eren/protocol";
import type { OzetGovdesi as OzetGovdesiTipi, OzetNotGirdisi as OzetNotGirdisiTipi, OzetNotu as OzetNotuTipi } from "@eren/protocol";
import type {
  Gunluk,
  IptalEt,
  OzetCihazHali,
  OzetDeposu,
  OzetDiski,
  OzetNotOkumasi,
  OzetOkumaHali,
  OzetYazimSonucu,
  OzetOkumaAyari,
  OzetOkumaAtlamaNedeni,
  OzetOkumaBaslangici,
  OzetOkumaSonucu,
  OzetOkumaVerisi,
  SaatPortu,
  TranskriptPortu,
  ZamanlayiciPortu,
} from "./sozlesme.ts";

/** `<veri kökü>` altındaki klasör adı. */
export const OZET_KLASORU = "ozet";
/** Cihaz başına en çok not; aşınca en eskisi düşer (EZBER.md §5.4). */
export const OZET_NOT_SINIRI = 2_000;
/** Varsayılan aylık okuma sınırı (EZBER.md §5.5; `ayar.local.json` `ozet_okuma_ay_siniri`). */
export const OZET_AY_SINIRI = 31;
/** Varsayılan en erken okuma saati, günün dakikası (05:00). */
export const OZET_OKUMA_BASLANGIC_DK = 300;
/** Ardışık bu kadar hata işi durdurur (EZBER.md §5.5). */
export const OKUMA_HATA_SINIRI = 3;
/** Hatadan sonra aynı özetin yeniden denenmesi için en az bekleme. */
export const OKUMA_HATA_BEKLEMESI_MS = 60 * 60 * 1000;
/** Girdideki geçmiş: son 14 gün anahtar, son 20 not; anahtar ve `yanlis` listeleri sınırlı. */
export const OKUMA_GECMIS_GUN = 14;
export const OKUMA_SON_NOT = 20;
const OKUMA_ANAHTAR_SINIRI = 150;
const OKUMA_YANLIS_SINIRI = 100;
/** Dökümü silinmeyi bekleyen en çok oturum kimliği. */
const OKUMA_OTURUM_SINIRI = 40;
/** Bir okumada en çok not. */
export const OKUMA_NOT_SINIRI = 5;
const BAKIM_ARALIGI_MS = 60 * 60 * 1000;
const GUN_MS = 86_400_000;

const MODUL = "ozet";
const DURUM = "durum.json";
const NOTLAR = "notlar.jsonl";
const GELEN = "gelen";
/** Gerçek portun yarım yazım uzantısı (`OzetDiski.atomikYaz`). */
export const OZET_YARIM_UZANTISI = ".yaziliyor";
const SILINECEK = "silinecek-";
const ALAN_DESENI = /^c[0-9a-f]{32}$/;
const GUN_DOSYASI = /^(\d{4}-\d{2}-\d{2})\.json$/;

interface DurumDosyasi {
  surum: 1;
  device_id: string;
  acik: boolean;
  acik_degisti_ms: number | null;
  son_ozet_gunu: string | null;
  son_not_sira: number;
  sil_bekliyor: boolean;
  /** Okuma sayaçları. Z11 dosyasında yalnız ilk beş alan vardır; ötekiler yoksa varsayılanla okunur. */
  okuma: OkumaDurumu;
}

interface OkumaDurumu {
  /** `ay_okuma`'nın ayı (yerel `YYYY-MM`); geri gitmez. */
  ay: string | null;
  /** Bu ay başlatılan deneme (başarılı ya da değil). */
  ay_okuma: number;
  ardisik_hata: number;
  son_okuma_ms: number | null;
  hal: OzetOkumaHali;
  /** Son başarılı okumanın özet günü: yeni özet bundan kesin büyük olmalı. */
  son_okunan_gun: string | null;
  /** Son okunan (ya da aynı bulunup atlanan) özetin sha256'sı; silmede gider. */
  son_okunan_ozet: string | null;
  /** Son başarılı okumanın yerel günü (günde bir kuralı); geri gitmez. */
  son_okuma_gunu: string | null;
  /** Son denemenin başlangıcı (hata beklemesi). */
  son_deneme_ms: number | null;
  /** Süren (ya da çökmeyle yarım kalmış) deneme. */
  suren: { oturum: string; gun: string; ozet: string; yerel_gun: string; bas_ms: number } | null;
  /** Dökümü silinmeyi bekleyen oturum kimlikleri (en çok `OKUMA_OTURUM_SINIRI`). */
  oturumlar: string[];
  /** `yeniden_dene`'nin son açtığı gün (UTC); günde en çok bir kez açar. */
  yeniden_gunu: string | null;
}

const okumaVarsayilani = (): OkumaDurumu => ({
  ay: null,
  ay_okuma: 0,
  ardisik_hata: 0,
  son_okuma_ms: null,
  hal: "hazir",
  son_okunan_gun: null,
  son_okunan_ozet: null,
  son_okuma_gunu: null,
  son_deneme_ms: null,
  suren: null,
  oturumlar: [],
  yeniden_gunu: null,
});

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
const GUN_METNI = /^\d{4}-\d{2}-\d{2}$/;
const AY_METNI = /^\d{4}-\d{2}$/;
const HEX64 = /^[0-9a-f]{64}$/;

/** Z12 alanları: yoksa varsayılan, varsa biçimi doğru olmalı (değilse bütün durum bozuk sayılır). */
const okumaEkiCoz = (o: Record<string, unknown>): Omit<OkumaDurumu, "ay" | "ay_okuma" | "ardisik_hata" | "son_okuma_ms" | "hal"> | null => {
  const v = okumaVarsayilani();
  const gunMu = (x: unknown): boolean => x === null || (typeof x === "string" && GUN_METNI.test(x));
  const sayi = (x: unknown): x is number => typeof x === "number" && Number.isSafeInteger(x) && x >= 0;
  const al = <K extends keyof OkumaDurumu>(k: K, gecerli: (x: unknown) => boolean): OkumaDurumu[K] | undefined => {
    if (!(k in o)) return v[k];
    return gecerli(o[k]) ? (o[k] as OkumaDurumu[K]) : undefined;
  };
  const surenGecerli = (x: unknown): boolean => {
    if (x === null) return true;
    if (typeof x !== "object") return false;
    const s = x as Record<string, unknown>;
    return typeof s.oturum === "string" && UUID.test(s.oturum) && gunMu(s.gun) && s.gun !== null && typeof s.ozet === "string" && HEX64.test(s.ozet) && gunMu(s.yerel_gun) && s.yerel_gun !== null && sayi(s.bas_ms);
  };
  const sonuc = {
    son_okunan_gun: al("son_okunan_gun", gunMu),
    son_okunan_ozet: al("son_okunan_ozet", (x) => x === null || (typeof x === "string" && HEX64.test(x))),
    son_okuma_gunu: al("son_okuma_gunu", gunMu),
    son_deneme_ms: al("son_deneme_ms", (x) => x === null || sayi(x)),
    suren: al("suren", surenGecerli),
    oturumlar: al("oturumlar", (x) => Array.isArray(x) && x.length <= OKUMA_OTURUM_SINIRI && x.every((s) => typeof s === "string" && UUID.test(s))),
    yeniden_gunu: al("yeniden_gunu", gunMu),
  };
  return Object.values(sonuc).some((x) => x === undefined) ? null : (sonuc as Omit<OkumaDurumu, "ay" | "ay_okuma" | "ardisik_hata" | "son_okuma_ms" | "hal">);
};

/** `YYYY-MM` ya da `YYYY-MM-DD` farkı (ay ya da gün); `a - b`. */
const ayFarki = (a: string, b: string): number => (Number(a.slice(0, 4)) - Number(b.slice(0, 4))) * 12 + Number(a.slice(5, 7)) - Number(b.slice(5, 7));
const gunFarki = (a: string, b: string): number => Math.round((Date.parse(`${a}T00:00:00Z`) - Date.parse(`${b}T00:00:00Z`)) / 86_400_000);

type DurumOkumasi = { tur: "yok" } | { tur: "bozuk" } | { tur: "var"; d: DurumDosyasi };

export interface OzetDeposuBagimliliklari {
  disk: OzetDiski;
  saat: SaatPortu;
  zamanlayici: Pick<ZamanlayiciPortu, "herAralik">;
  gunluk: Gunluk;
  /** Cihaz hâlâ `/ozet` kapsamında eşleşmiş mi (gerçeği depodan). Atarsa eşleşmiş sayılır (silme yapılmaz). */
  eslesmisMi: (device_id: string) => boolean;
  /** Rıza metnine giren model sağlayıcısının adı (`welcome.saglayici`). */
  saglayici: string;
  /** Z12 okuma ayarı; yoksa varsayılanlar (31, 05:00). */
  okumaAyari?: Pick<OzetOkumaAyari, "aySiniri" | "baslangicDk">;
  /** Z12: okuma oturumlarının dökümlerini silen dar port; yoksa döküm silinmez (oturum kimlikleri yine tutulur). */
  transkript?: Pick<TranskriptPortu, "sil">;
}

/** Cihaz kimliğinden alan adı: kimlik dosya adına girmez, büyük/küçük harf çakışmaz. */
export const ozetAlanAdi = (device_id: string): string => `c${sha256Hex(utf8Bayt(`eren-ozet-cihaz\n${device_id}`)).slice(0, 32)}`;

const gunAni = (gun: string): number => Date.parse(`${gun}T00:00:00Z`);
const bugun = (ms: number): string => new Date(ms).toISOString().slice(0, 10);
const buAy = (ms: number): string => new Date(ms).toISOString().slice(0, 7);

const durumCoz = (metin: string): DurumDosyasi | null => {
  let x: unknown;
  try {
    x = JSON.parse(metin);
  } catch {
    return null;
  }
  if (typeof x !== "object" || x === null) return null;
  const d = x as Record<string, unknown>;
  const o = d.okuma as Record<string, unknown> | undefined;
  const sayi = (v: unknown): v is number => typeof v === "number" && Number.isSafeInteger(v) && v >= 0;
  const ok =
    d.surum === 1 &&
    typeof d.device_id === "string" &&
    typeof d.acik === "boolean" &&
    (d.acik_degisti_ms === null || sayi(d.acik_degisti_ms)) &&
    (d.son_ozet_gunu === null || (typeof d.son_ozet_gunu === "string" && GUN_DOSYASI.test(`${d.son_ozet_gunu}.json`))) &&
    sayi(d.son_not_sira) &&
    typeof d.sil_bekliyor === "boolean" &&
    typeof o === "object" &&
    o !== null &&
    (o.ay === null || typeof o.ay === "string") &&
    sayi(o.ay_okuma) &&
    sayi(o.ardisik_hata) &&
    (o.son_okuma_ms === null || sayi(o.son_okuma_ms)) &&
    (o.ay === null || (typeof o.ay === "string" && AY_METNI.test(o.ay))) &&
    (o.hal === "hazir" || o.hal === "durdu" || o.hal === "ay_siniri");
  if (!ok) return null;
  const ek = okumaEkiCoz(o);
  if (ek === null) return null;
  const durum = d as unknown as DurumDosyasi;
  return { ...durum, okuma: { ...durum.okuma, ...ek } };
};

export const ozetDeposuKur = (b: OzetDeposuBagimliliklari): OzetDeposu => {
  const { disk, saat, zamanlayici, gunluk } = b;
  let sira: Promise<unknown> = Promise.resolve();
  let periyot: IptalEt | null = null;

  /** Bütün işler tek sırada: rıza denetimi ile yazım arasına başka iş giremez. */
  const sirada = <T>(f: () => Promise<T>): Promise<T> => {
    const p = sira.then(f);
    sira = p.catch(() => undefined);
    return p;
  };

  const hataTuru = (e: unknown): string => (e instanceof Error ? e.name : typeof e);

  const yeniDurum = (device_id: string): DurumDosyasi => ({
    surum: 1,
    device_id,
    acik: false,
    acik_degisti_ms: null,
    son_ozet_gunu: null,
    son_not_sira: 0,
    sil_bekliyor: false,
    okuma: okumaVarsayilani(),
  });
  const aySiniri = b.okumaAyari?.aySiniri ?? OZET_AY_SINIRI;
  const baslangicDk = b.okumaAyari?.baslangicDk ?? OZET_OKUMA_BASLANGIC_DK;

  const durumOku = async (alan: string, device_id?: string): Promise<DurumOkumasi> => {
    const metin = await disk.oku([alan, DURUM]);
    if (metin === null) return { tur: "yok" };
    const d = durumCoz(metin);
    // Başka cihazın kimliğini taşıyan durum (elle kopyalanmış) bu alanın rızası sayılmaz.
    if (d === null || ozetAlanAdi(d.device_id) !== alan || (device_id !== undefined && d.device_id !== device_id)) return { tur: "bozuk" };
    return { tur: "var", d };
  };

  const durumYaz = (alan: string, d: DurumDosyasi): Promise<void> => disk.atomikYaz([alan, DURUM], `${JSON.stringify(d)}\n`);

  const hal = (d: DurumDosyasi | null): OzetCihazHali => {
    // Kanalın UTC ayı ile işin yerel ayı ayın ilk/son saatlerinde ayrışabilir; kayıtlı ay ileride ise o sayılır.
    const ay = buAy(saat.simdiMs());
    const sayac = d !== null && d.okuma.ay !== null && d.okuma.ay >= ay ? d.okuma.ay_okuma : 0;
    const okuma: OzetOkumaHali =
      d === null ? "hazir" : d.okuma.hal === "durdu" || d.okuma.ardisik_hata >= OKUMA_HATA_SINIRI ? "durdu" : sayac >= aySiniri ? "ay_siniri" : "hazir";
    return {
      acik: d?.acik ?? false,
      saglayici: b.saglayici,
      son_ozet_gunu: d?.son_ozet_gunu ?? null,
      son_not_sira: d?.son_not_sira ?? 0,
      ay_okuma: sayac,
      ay_siniri: aySiniri,
      okuma,
    };
  };

  /** Özet günü saklama penceresinde mi (PC'nin UTC gününe göre `[-GUN_GERI, +GUN_ILERI]`). */
  const pencerede = (gun: string): boolean => {
    const fark = Math.round((gunAni(gun) - gunAni(bugun(saat.simdiMs()))) / GUN_MS);
    return fark >= -OZET_SINIRLARI.GUN_GERI && fark <= OZET_SINIRLARI.GUN_ILERI;
  };

  const notlariOku = async (alan: string): Promise<OzetNotuTipi[]> => {
    const metin = await disk.oku([alan, NOTLAR]);
    if (metin === null) return [];
    const liste: OzetNotuTipi[] = [];
    let atlanan = 0;
    for (const satir of metin.split("\n")) {
      if (satir === "") continue;
      let x: unknown;
      try {
        x = JSON.parse(satir);
      } catch {
        atlanan += 1;
        continue;
      }
      const s = semaylaDenetle(OzetNotu, x);
      if (s.ok) liste.push(s.mesaj);
      else atlanan += 1;
    }
    if (atlanan > 0) gunluk.uyari(MODUL, "ozet_not_atlandi", { adet: atlanan });
    liste.sort((x, y) => x.sira - y.sira);
    return liste.filter((n, i) => i === 0 || n.sira !== liste[i - 1]?.sira);
  };

  /** `gelen\` ve notlar gider; yarım yazımlar da. Durum dosyası kalır (anahtar ve sıra). */
  const icerikSil = async (alan: string): Promise<void> => {
    await disk.dizinSil([alan, GELEN]);
    await disk.dosyaSil([alan, NOTLAR]);
    for (const ad of await disk.listele([alan])) {
      if (ad.endsWith(OZET_YARIM_UZANTISI)) await disk.dosyaSil([alan, ad]);
    }
  };

  /** Bütün alan: önce `silinecek-` adına (görünmez olur), sonra içindekilerle silinir. */
  const alanSil = async (alan: string): Promise<void> => {
    const hedef = `${SILINECEK}${alan}`;
    await disk.dizinSil([hedef]);
    await disk.tasi([alan], [hedef]);
    await disk.dizinSil([hedef]);
  };

  const alanVarMi = async (alan: string): Promise<boolean> => (await disk.listele([])).includes(alan);

  /** Saklama süresi dolmuş, adı gün olmayan ve yarım kalmış dosyalar. Silinen sayı. */
  const gelenBuda = async (alan: string): Promise<number> => {
    let n = 0;
    for (const ad of await disk.listele([alan, GELEN])) {
      const e = GUN_DOSYASI.exec(ad);
      const gun = e?.[1];
      if (gun !== undefined && !Number.isNaN(gunAni(gun)) && pencerede(gun)) continue;
      // İleriye düşen gün (saat geri alındı) de pencere dışıdır; özet yeniden gelirse yazılır.
      await disk.dosyaSil([alan, GELEN, ad]);
      n += 1;
    }
    return n;
  };

  const ayarla = (device_id: string, acik: boolean): Promise<OzetCihazHali> =>
    sirada(async () => {
      const alan = ozetAlanAdi(device_id);
      const o = await durumOku(alan, device_id);
      // Kapatmak için alan kurulmaz: hiç açılmamış cihazda diske hiçbir şey yazılmaz.
      if (!acik && o.tur === "yok") return hal(null);
      const d = o.tur === "var" ? o.d : yeniDurum(device_id);
      d.acik = acik;
      d.acik_degisti_ms = saat.simdiMs();
      await durumYaz(alan, d);
      gunluk.bilgi(MODUL, "ozet_anahtar", { device_id, acik });
      return hal(d);
    });

  const ozetYaz = (device_id: string, gun: string, govde: OzetGovdesiTipi): Promise<OzetYazimSonucu> =>
    sirada(async () => {
      const alan = ozetAlanAdi(device_id);
      // Rıza önce: yoksa, bozuksa ya da kapalıysa diske hiçbir şey yazılmaz (EZBER.md §5.3 değişmez 1).
      const o = await durumOku(alan, device_id);
      if (o.tur !== "var" || !o.d.acik || o.d.sil_bekliyor) return "kapali";
      if (!pencerede(gun)) return "gun_disi";
      // Kanal çözdü; depo yine de kendi kapısında denetler (başka çağıran olursa).
      const s = semaylaDenetle(OzetGovdesi, govde);
      if (!s.ok || ozetGovdeBayti(s.mesaj) > OZET_SINIRLARI.GOVDE_BAYT) throw new TypeError("ozet_govdesi_gecersiz");
      await disk.atomikYaz([alan, GELEN, `${gun}.json`], `${JSON.stringify({ surum: 1, gun, alindi_ms: saat.simdiMs(), govde: s.mesaj })}\n`);
      const d = o.d;
      if (d.son_ozet_gunu === null || gun > d.son_ozet_gunu) d.son_ozet_gunu = gun;
      await durumYaz(alan, d);
      await gelenBuda(alan);
      return "yazildi";
    });

  const notlar = (device_id: string, sonra_sira: number, azami: number): Promise<OzetNotOkumasi> =>
    sirada(async () => {
      const alan = ozetAlanAdi(device_id);
      const o = await durumOku(alan, device_id);
      // Yarım kalan silmede notlar dosyada durabilir; kullanıcı silmeyi istedi: geri verilmez.
      const liste = o.tur === "var" && !o.d.sil_bekliyor ? await notlariOku(alan) : [];
      const son = Math.max(o.tur === "var" ? o.d.son_not_sira : 0, liste.at(-1)?.sira ?? 0);
      // Telefonun imleci PC'nin verdiği son sırayı aşıyorsa (PC'deki alan yeniden kuruldu) baştan.
      const imlec = sonra_sira > son ? 0 : sonra_sira;
      const kalan = liste.filter((n) => n.sira > imlec);
      const kayitlar: OzetNotuTipi[] = [];
      let bayt = 0;
      for (const n of kalan) {
        if (kayitlar.length >= Math.min(azami, OZET_SINIRLARI.NOTLAR_ADET)) break;
        const k = utf8Bayt(JSON.stringify(n)).length + 1;
        if (kayitlar.length > 0 && bayt + k > OZET_SINIRLARI.NOTLAR_BAYT) break;
        kayitlar.push(n);
        bayt += k;
      }
      return { kayitlar, son_sira: kayitlar.at(-1)?.sira ?? imlec, devami: kayitlar.length < kalan.length };
    });

  /**
   * Okuma oturumlarının dökümlerini silmeyi dener; hiçbiri silinemez kalmadıysa liste boşalır (süren deneme
   * kalır). Sayılar günlüğe; hiç atmaz.
   */
  const dokumleriSil = async (d: DurumDosyasi): Promise<void> => {
    const t = b.transkript;
    const liste = d.okuma.oturumlar.filter((o) => o !== d.okuma.suren?.oturum);
    if (t === undefined || liste.length === 0) return;
    try {
      const s = await t.sil(liste);
      if (s.silinen > 0 || s.silinemeyen > 0) gunluk.bilgi(MODUL, "okuma_dokumu", { device_id: d.device_id, silinen: s.silinen, silinemeyen: s.silinemeyen });
      if (s.silinemeyen === 0) d.okuma.oturumlar = d.okuma.suren === null ? [] : [d.okuma.suren.oturum];
    } catch (e) {
      gunluk.hata(MODUL, "okuma_dokumu_hatasi", { hata_turu: hataTuru(e) });
    }
  };

  /** Bir alanın içeriğini çökmeye dayanıklı siler (işaret → dosyalar → işaret kalkar); yarım deneme kapanır. */
  const alanIcerigiSil = async (alan: string, d: DurumDosyasi): Promise<void> => {
    d.sil_bekliyor = true;
    await durumYaz(alan, d);
    await icerikSil(alan);
    d.sil_bekliyor = false;
    d.son_ozet_gunu = null;
    // Süren okuma artık notunu yazamaz (`okumaBitir` oturumu bulamaz); özetin özü (hash) de gider.
    d.okuma.suren = null;
    d.okuma.son_okunan_ozet = null;
    await dokumleriSil(d);
    await durumYaz(alan, d);
  };

  const sil = (device_id: string): Promise<OzetCihazHali> =>
    sirada(async () => {
      const alan = ozetAlanAdi(device_id);
      if (!(await alanVarMi(alan))) return hal(null);
      const o = await durumOku(alan, device_id);
      // Okunamayan durum kapalı rızayla yeniden kurulur (sıra korunamaz; telefon imleci baştan alır).
      const d = o.tur === "var" ? o.d : yeniDurum(device_id);
      await alanIcerigiSil(alan, d);
      gunluk.bilgi(MODUL, "ozet_silindi", { device_id });
      return hal(d);
    });

  const yenidenDene = (device_id: string): Promise<OzetCihazHali> =>
    sirada(async () => {
      const alan = ozetAlanAdi(device_id);
      const o = await durumOku(alan, device_id);
      if (o.tur !== "var") return hal(null);
      const d = o.d;
      const k = d.okuma;
      // Yalnız durmuş işi açar ve yalnız TEK deneme için: hata sayacı sınırın bir altına iner, bir hata daha işi
      // yeniden durdurur. Günde en çok bir kez (UTC günü; saat ileri kaymış kayıt iki günden sonra yok sayılır).
      // Durmamış işte hiçbir şey değişmez: hata beklemesi ve sayaçlar kanaldan atlatılamaz.
      if (k.hal === "durdu" || k.ardisik_hata >= OKUMA_HATA_SINIRI) {
        const gun = bugun(saat.simdiMs());
        const fark = k.yeniden_gunu === null ? 1 : gunFarki(gun, k.yeniden_gunu);
        if (fark >= 1 || fark < -2) {
          k.hal = "hazir";
          k.ardisik_hata = OKUMA_HATA_SINIRI - 1;
          k.son_deneme_ms = null;
          k.yeniden_gunu = gun;
          await durumYaz(alan, d);
          gunluk.bilgi(MODUL, "okuma_yeniden", { device_id });
        } else {
          gunluk.uyari(MODUL, "okuma_yeniden_reddi", { device_id, neden: "bugun_acildi" });
        }
      }
      return hal(d);
    });

  /** Gelen özetin gövdesi; yoksa, bozuksa ya da şemaya uymuyorsa `null` (bir bozuk dosya ötekileri engellemez). */
  const gelenOku = async (alan: string, gun: string): Promise<OzetGovdesiTipi | null> => {
    let metin: string | null;
    try {
      metin = await disk.oku([alan, GELEN, `${gun}.json`]);
    } catch {
      return null;
    }
    if (metin === null || utf8Bayt(metin).length > OZET_SINIRLARI.GOVDE_BAYT * 2) return null;
    try {
      const x = JSON.parse(metin) as { gun?: unknown; govde?: unknown };
      if (x.gun !== gun) return null;
      const s = semaylaDenetle(OzetGovdesi, x.govde);
      return s.ok && ozetGovdeBayti(s.mesaj) <= OZET_SINIRLARI.GOVDE_BAYT ? s.mesaj : null;
    } catch {
      return null;
    }
  };

  const ozetOzu = (g: OzetGovdesiTipi): string => sha256Hex(utf8Bayt(JSON.stringify(g)));

  /** Okumanın verisi: en yeni özet + 14 günün anahtarları + `yanlis` + son 20 not. Hepsi sınırlı. */
  const okumaVerisiKur = async (alan: string, gun: string, govde: OzetGovdesiTipi, gunler: readonly string[]): Promise<OzetOkumaVerisi> => {
    const gorulen = new Set<string>();
    const yanlis = new Set<string>();
    const gecmis: { gun: string; anahtarlar: string[] }[] = [];
    let toplam = 0;
    for (const g of gunler) {
      const fark = gunFarki(gun, g);
      if (fark < 0 || fark >= OKUMA_GECMIS_GUN) continue;
      const v = g === gun ? govde : await gelenOku(alan, g);
      if (v === null || v.ezber === undefined) continue;
      for (const a of v.ezber.yanlis) if (yanlis.size < OKUMA_YANLIS_SINIRI) yanlis.add(a);
      const anahtarlar: string[] = [];
      for (const t of v.ezber.taze) {
        if (gorulen.has(t.anahtar) || toplam >= OKUMA_ANAHTAR_SINIRI) continue;
        gorulen.add(t.anahtar);
        anahtarlar.push(t.anahtar);
        toplam += 1;
      }
      if (anahtarlar.length > 0) gecmis.push({ gun: g, anahtarlar });
    }
    const son_notlar = (await notlariOku(alan)).slice(-OKUMA_SON_NOT).map((n) => ({ tur: n.tur, metin: n.metin }));
    return { gun, govde, gecmis_anahtarlar: gecmis, yanlis: [...yanlis], son_notlar };
  };

  const atla = (neden: OzetOkumaAtlamaNedeni): OzetOkumaBaslangici => ({ tur: "yok", neden });

  const okumaBaslat = (device_id: string, oturum: string, yerel: { gun: string; dk: number }): Promise<OzetOkumaBaslangici> =>
    sirada(async () => {
      if (!UUID.test(oturum) || !GUN_METNI.test(yerel.gun)) throw new TypeError("okuma_girdisi_gecersiz");
      const alan = ozetAlanAdi(device_id);
      const o = await durumOku(alan, device_id);
      if (o.tur !== "var" || !o.d.acik || o.d.sil_bekliyor) return atla("kapali");
      const d = o.d;
      const k = d.okuma;
      if (k.suren !== null) return atla("suruyor");
      if (k.hal === "durdu" || k.ardisik_hata >= OKUMA_HATA_SINIRI) return atla("durdu");
      // Ay geri gitmez; kayıtlı ay iki aydan fazla ileride ise saat bir ara ileri kaymıştır: bugüne çekilir,
      // sayaç korunur (fazladan okuma yerine eksik okuma).
      const buay = yerel.gun.slice(0, 7);
      let ay = buay;
      let sayac = 0;
      if (k.ay !== null) {
        const fark = ayFarki(k.ay, buay);
        if (fark === 0 || fark > 1) sayac = k.ay_okuma;
        if (fark === 1) {
          ay = k.ay;
          sayac = k.ay_okuma;
        }
      }
      if (sayac >= aySiniri) return atla("ay_siniri");
      if (k.son_okuma_gunu !== null) {
        const fark = gunFarki(k.son_okuma_gunu, yerel.gun);
        // `fark > 2`: saat bir ara ileri kaymış; bugün okunmuş sayılır (yarın açılır), sonsuza dek kilitlenmez.
        if (fark >= 0) {
          if (fark > 2) {
            k.son_okuma_gunu = yerel.gun;
            await durumYaz(alan, d);
          }
          return atla("bugun_okundu");
        }
      }
      if (yerel.dk < baslangicDk) return atla("saat_erken");
      const simdi = saat.simdiMs();
      if (k.ardisik_hata > 0 && k.son_deneme_ms !== null) {
        const gecen = simdi - k.son_deneme_ms;
        // Saat iki saatten çok geri gittiyse bekleme yeniden başlar (fazladan deneme yok, sonsuz kilit de yok).
        if (gecen < -2 * OKUMA_HATA_BEKLEMESI_MS) {
          k.son_deneme_ms = simdi;
          await durumYaz(alan, d);
          return atla("hata_beklemesi");
        }
        if (gecen < OKUMA_HATA_BEKLEMESI_MS) return atla("hata_beklemesi");
      }
      const gunler = (await disk.listele([alan, GELEN]))
        .map((ad) => GUN_DOSYASI.exec(ad)?.[1])
        .filter((g): g is string => g !== undefined && !Number.isNaN(gunAni(g)))
        .sort()
        .reverse();
      let enYeni: { gun: string; govde: OzetGovdesiTipi } | null = null;
      for (const g of gunler) {
        if (k.son_okunan_gun !== null && g <= k.son_okunan_gun) break;
        const govde = await gelenOku(alan, g);
        if (govde !== null) {
          enYeni = { gun: g, govde };
          break;
        }
      }
      if (enYeni === null) return atla(gunler.length === 0 ? "ozet_yok" : "yeni_ozet_yok");
      const oz = ozetOzu(enYeni.govde);
      if (oz === k.son_okunan_ozet) {
        k.son_okunan_gun = enYeni.gun;
        await durumYaz(alan, d);
        return atla("ayni_ozet");
      }
      const veri = await okumaVerisiKur(alan, enYeni.gun, enYeni.govde, gunler);
      // Deneme okuma başlamadan diske: çökme ya da yeniden başlama sayacı geri almaz.
      k.ay = ay;
      k.ay_okuma = sayac + 1;
      k.son_deneme_ms = simdi;
      k.suren = { oturum, gun: enYeni.gun, ozet: oz, yerel_gun: yerel.gun, bas_ms: simdi };
      k.oturumlar = [...k.oturumlar.filter((x) => x !== oturum), oturum].slice(-OKUMA_OTURUM_SINIRI);
      await durumYaz(alan, d);
      gunluk.bilgi(MODUL, "okuma_basladi", { device_id, gun: enYeni.gun, ay_okuma: k.ay_okuma });
      return { tur: "basla", oturum, veri };
    });

  const hataSay = (k: OkumaDurumu): void => {
    k.ardisik_hata += 1;
    if (k.ardisik_hata >= OKUMA_HATA_SINIRI) k.hal = "durdu";
  };

  const okumaBitir = (device_id: string, oturum: string, sonuc: OzetOkumaSonucu): Promise<{ yazilan: number }> =>
    sirada(async () => {
      const alan = ozetAlanAdi(device_id);
      const o = await durumOku(alan, device_id);
      if (o.tur !== "var") return { yazilan: 0 };
      const d = o.d;
      const k = d.okuma;
      const s = k.suren;
      let yazilan = 0;
      if (s === null || s.oturum !== oturum) {
        // Arada `sil` geldi ya da deneme kurtarmada kapandı: not yazılmaz.
        gunluk.uyari(MODUL, "okuma_sonucu_atildi", { device_id, neden: "oturum_yok" });
        await dokumleriSil(d);
        await durumYaz(alan, d);
        return { yazilan: 0 };
      }
      k.suren = null;
      if (!sonuc.ok) {
        hataSay(k);
        gunluk.uyari(MODUL, "okuma_hatasi", { device_id, neden: sonuc.neden.slice(0, 40), ardisik: k.ardisik_hata });
      } else {
        // Dayanak özet hâlâ aynı mı (arada silinip yeniden gelmiş olabilir): değilse notlar atılır.
        const govde = await gelenOku(alan, s.gun);
        const gecerli = d.acik && !d.sil_bekliyor && govde !== null && ozetOzu(govde) === s.ozet;
        if (gecerli) {
          const girdiler = sonuc.notlar.slice(0, OKUMA_NOT_SINIRI).flatMap((n) => {
            const g = semaylaDenetle(OzetNotGirdisi, n);
            return g.ok ? [g.mesaj] : [];
          });
          yazilan = await notlariEkle(alan, d, girdiler);
        } else {
          gunluk.uyari(MODUL, "okuma_sonucu_atildi", { device_id, neden: "ozet_degisti" });
        }
        k.ardisik_hata = 0;
        k.hal = "hazir";
        k.son_okunan_gun = s.gun;
        k.son_okunan_ozet = s.ozet;
        k.son_okuma_ms = saat.simdiMs();
        k.son_okuma_gunu = k.son_okuma_gunu !== null && k.son_okuma_gunu > s.yerel_gun ? k.son_okuma_gunu : s.yerel_gun;
        gunluk.bilgi(MODUL, "okuma_bitti", { device_id, gun: s.gun, not: yazilan });
      }
      await dokumleriSil(d);
      await durumYaz(alan, d);
      return { yazilan };
    });

  /** Alan adları ve okunabilen durumları; okunamayan alan atlanır (bakım ilgilenir). */
  const alanlar = async (): Promise<{ alan: string; d: DurumDosyasi | null }[]> => {
    const liste: { alan: string; d: DurumDosyasi | null }[] = [];
    for (const ad of await disk.listele([])) {
      if (!ALAN_DESENI.test(ad)) continue;
      try {
        const o = await durumOku(ad);
        liste.push({ alan: ad, d: o.tur === "var" ? o.d : null });
      } catch (e) {
        gunluk.hata(MODUL, "ozet_durum_okunamadi", { hata_turu: hataTuru(e) });
        liste.push({ alan: ad, d: null });
      }
    }
    return liste;
  };

  const okumaKurtar = (): Promise<void> =>
    sirada(async () => {
      let liste: { alan: string; d: DurumDosyasi | null }[];
      try {
        liste = await alanlar();
      } catch (e) {
        gunluk.hata(MODUL, "okuma_kurtarma_hatasi", { hata_turu: hataTuru(e) });
        return;
      }
      for (const { alan, d } of liste) {
        if (d === null) continue;
        try {
          if (d.okuma.suren !== null) {
            // Servis okuma sürerken kapandı: deneme sayıldı, hata da sayılır (yeniden başlama bedava deneme değil).
            d.okuma.suren = null;
            hataSay(d.okuma);
            gunluk.uyari(MODUL, "okuma_yarim_kaldi", { device_id: d.device_id, ardisik: d.okuma.ardisik_hata });
          }
          await dokumleriSil(d);
          await durumYaz(alan, d);
        } catch (e) {
          gunluk.hata(MODUL, "okuma_kurtarma_hatasi", { hata_turu: hataTuru(e) });
        }
      }
    });

  const acikCihazlar = (): Promise<readonly string[]> =>
    sirada(async () => (await alanlar()).flatMap(({ d }) => (d !== null && d.acik && !d.sil_bekliyor ? [d.device_id] : [])));

  const tumunuSil = (hepsi: boolean): Promise<number> =>
    sirada(async () => {
      let n = 0;
      for (const { alan, d } of await alanlar()) {
        if (d !== null) await alanIcerigiSil(alan, d);
        // Döküm silinmesi denendi; `hepsi` ya da okunamayan durum: alan bütünüyle gider.
        if (hepsi || d === null) await alanSil(alan);
        n += 1;
      }
      for (const ad of await disk.listele([])) {
        if (ad.startsWith(SILINECEK)) await disk.dizinSil([ad]);
        else if (ad.endsWith(OZET_YARIM_UZANTISI)) await disk.dosyaSil([ad]);
      }
      gunluk.bilgi(MODUL, "ozet_hepsi_silindi", { alan: n, durum_dahil: hepsi });
      return n;
    });

  /** Notları sıra ve anla ekler (tek atomik yazım), en çok `OZET_NOT_SINIRI` tutar; `d.son_not_sira`'yı ilerletir (durumu çağıran yazar). */
  const notlariEkle = async (alan: string, d: DurumDosyasi, girdiler: readonly OzetNotGirdisiTipi[]): Promise<number> => {
    if (girdiler.length === 0) return 0;
    const liste = await notlariOku(alan);
    let sira = Math.max(d.son_not_sira, liste.at(-1)?.sira ?? 0);
    const an_ms = saat.simdiMs();
    const yeniler: OzetNotuTipi[] = [];
    for (const g of girdiler) {
      const yeni = semaylaDenetle(OzetNotu, { sira: sira + 1, an_ms, ...g });
      if (!yeni.ok) throw new TypeError("ozet_notu_gecersiz");
      sira += 1;
      yeniler.push(yeni.mesaj);
    }
    const tut = [...liste, ...yeniler].slice(-OZET_NOT_SINIRI);
    await disk.atomikYaz([alan, NOTLAR], tut.map((n) => `${JSON.stringify(n)}\n`).join(""));
    d.son_not_sira = sira;
    gunluk.bilgi(MODUL, "ozet_not_eklendi", { device_id: d.device_id, sira, adet: yeniler.length });
    return yeniler.length;
  };

  const notEkle = (device_id: string, girdi: OzetNotGirdisiTipi): Promise<OzetNotuTipi | null> =>
    sirada(async () => {
      const g = semaylaDenetle(OzetNotGirdisi, girdi);
      if (!g.ok) throw new TypeError("ozet_notu_gecersiz");
      const alan = ozetAlanAdi(device_id);
      const o = await durumOku(alan, device_id);
      if (o.tur !== "var" || !o.d.acik || o.d.sil_bekliyor) return null;
      const d = o.d;
      await notlariEkle(alan, d, [g.mesaj]);
      await durumYaz(alan, d);
      return (await notlariOku(alan)).at(-1) ?? null;
    });

  const ozetOku = (device_id: string, gun: string): Promise<OzetGovdesiTipi | null> =>
    sirada(async () => {
      const alan = ozetAlanAdi(device_id);
      const o = await durumOku(alan, device_id);
      if (o.tur !== "var" || !o.d.acik || o.d.sil_bekliyor || !GUN_DOSYASI.test(`${gun}.json`)) return null;
      const metin = await disk.oku([alan, GELEN, `${gun}.json`]);
      if (metin === null) return null;
      try {
        const s = semaylaDenetle(OzetGovdesi, (JSON.parse(metin) as { govde?: unknown }).govde);
        return s.ok ? s.mesaj : null;
      } catch {
        return null;
      }
    });

  const cihazSil = (device_id: string): Promise<void> =>
    sirada(async () => {
      const alan = ozetAlanAdi(device_id);
      if (!(await alanVarMi(alan))) return;
      await alanSil(alan);
      gunluk.bilgi(MODUL, "ozet_alan_silindi", { device_id, neden: "istek" });
    });

  const bakim = (): Promise<void> =>
    sirada(async () => {
      let adlar: readonly string[];
      try {
        adlar = await disk.listele([]);
      } catch (e) {
        gunluk.hata(MODUL, "ozet_bakim_hatasi", { hata_turu: hataTuru(e) });
        return;
      }
      for (const ad of adlar) {
        try {
          if (ad.startsWith(SILINECEK)) {
            await disk.dizinSil([ad]);
            continue;
          }
          if (ad.endsWith(OZET_YARIM_UZANTISI)) {
            await disk.dosyaSil([ad]);
            continue;
          }
          if (!ALAN_DESENI.test(ad)) continue;
          const o = await durumOku(ad);
          if (o.tur !== "var") {
            // Rızası okunamayan alan tutulmaz (kapalı sayılır, içindeki özet de gider).
            await alanSil(ad);
            gunluk.uyari(MODUL, "ozet_alan_silindi", { neden: o.tur === "yok" ? "durum_yok" : "durum_bozuk" });
            continue;
          }
          let eslesmis = true;
          try {
            eslesmis = b.eslesmisMi(o.d.device_id);
          } catch (e) {
            gunluk.hata(MODUL, "ozet_eslesme_okunamadi", { hata_turu: hataTuru(e) });
          }
          if (!eslesmis) {
            await alanSil(ad);
            gunluk.bilgi(MODUL, "ozet_alan_silindi", { device_id: o.d.device_id, neden: "eslesme_yok" });
            continue;
          }
          if (o.d.sil_bekliyor) {
            await alanIcerigiSil(ad, o.d);
            gunluk.bilgi(MODUL, "ozet_silindi", { device_id: o.d.device_id, yarim: true });
            continue;
          }
          // Silinemeyen dökümler saatlik yeniden denenir (süren deneme hariç).
          if (o.d.okuma.oturumlar.some((x) => x !== o.d.okuma.suren?.oturum)) {
            await dokumleriSil(o.d);
            await durumYaz(ad, o.d);
          }
          for (const x of await disk.listele([ad])) if (x.endsWith(OZET_YARIM_UZANTISI)) await disk.dosyaSil([ad, x]);
          const budanan = await gelenBuda(ad);
          if (budanan > 0) gunluk.bilgi(MODUL, "ozet_budandi", { device_id: o.d.device_id, adet: budanan });
        } catch (e) {
          gunluk.hata(MODUL, "ozet_bakim_hatasi", { hata_turu: hataTuru(e) });
        }
      }
    });

  return {
    hal: (device_id) =>
      sirada(async () => {
        const o = await durumOku(ozetAlanAdi(device_id), device_id);
        return hal(o.tur === "var" ? o.d : null);
      }),
    ayarla,
    ozetYaz,
    notlar,
    sil,
    yenidenDene,
    notEkle,
    ozetOku,
    cihazSil,
    okumaBaslat,
    okumaBitir,
    okumaKurtar,
    acikCihazlar,
    tumunuSil,
    bakim,
    baslat: async () => {
      if (periyot !== null) return;
      periyot = zamanlayici.herAralik(BAKIM_ARALIGI_MS, () => void bakim());
      await bakim();
    },
    kapat: async () => {
      periyot?.();
      periyot = null;
      await sira;
    },
  };
};
