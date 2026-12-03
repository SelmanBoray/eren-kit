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
 * Bu modülü yalnız `ana.ts` içe aktarır; asistan, araç ve konuşma modülleri aktarmaz (`ozet-bagimlilik.test.ts`).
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
  SaatPortu,
  ZamanlayiciPortu,
} from "./sozlesme.ts";

/** `<veri kökü>` altındaki klasör adı. */
export const OZET_KLASORU = "ozet";
/** Cihaz başına en çok not; aşınca en eskisi düşer (EZBER.md §5.4). */
export const OZET_NOT_SINIRI = 2_000;
/** Varsayılan aylık okuma sınırı (EZBER.md §5.5; Z12 ayarlanabilir yapar). */
export const OZET_AY_SINIRI = 31;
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
  /** Z12'nin okuma sayaçları; Z11 yalnız varsayılanı yazar ve gösterir. */
  okuma: { ay: string | null; ay_okuma: number; ardisik_hata: number; son_okuma_ms: number | null; hal: OzetOkumaHali };
}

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
    (o.hal === "hazir" || o.hal === "durdu" || o.hal === "ay_siniri");
  return ok ? (d as unknown as DurumDosyasi) : null;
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
    okuma: { ay: null, ay_okuma: 0, ardisik_hata: 0, son_okuma_ms: null, hal: "hazir" },
  });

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
    const simdi = saat.simdiMs();
    return {
      acik: d?.acik ?? false,
      saglayici: b.saglayici,
      son_ozet_gunu: d?.son_ozet_gunu ?? null,
      son_not_sira: d?.son_not_sira ?? 0,
      ay_okuma: d !== null && d.okuma.ay === buAy(simdi) ? d.okuma.ay_okuma : 0,
      ay_siniri: OZET_AY_SINIRI,
      okuma: d?.okuma.hal ?? "hazir",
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

  const sil = (device_id: string): Promise<OzetCihazHali> =>
    sirada(async () => {
      const alan = ozetAlanAdi(device_id);
      if (!(await alanVarMi(alan))) return hal(null);
      const o = await durumOku(alan, device_id);
      // Okunamayan durum kapalı rızayla yeniden kurulur (sıra korunamaz; telefon imleci baştan alır).
      const d = o.tur === "var" ? o.d : yeniDurum(device_id);
      d.sil_bekliyor = true;
      await durumYaz(alan, d);
      await icerikSil(alan);
      d.sil_bekliyor = false;
      d.son_ozet_gunu = null;
      await durumYaz(alan, d);
      gunluk.bilgi(MODUL, "ozet_silindi", { device_id });
      return hal(d);
    });

  const notEkle = (device_id: string, girdi: OzetNotGirdisiTipi): Promise<OzetNotuTipi | null> =>
    sirada(async () => {
      const g = semaylaDenetle(OzetNotGirdisi, girdi);
      if (!g.ok) throw new TypeError("ozet_notu_gecersiz");
      const alan = ozetAlanAdi(device_id);
      const o = await durumOku(alan, device_id);
      if (o.tur !== "var" || !o.d.acik || o.d.sil_bekliyor) return null;
      const liste = await notlariOku(alan);
      const d = o.d;
      const yeni = semaylaDenetle(OzetNotu, { sira: Math.max(d.son_not_sira, liste.at(-1)?.sira ?? 0) + 1, an_ms: saat.simdiMs(), ...g.mesaj });
      if (!yeni.ok) throw new TypeError("ozet_notu_gecersiz");
      const tut = [...liste, yeni.mesaj].slice(-OZET_NOT_SINIRI);
      await disk.atomikYaz([alan, NOTLAR], tut.map((n) => `${JSON.stringify(n)}\n`).join(""));
      d.son_not_sira = yeni.mesaj.sira;
      await durumYaz(alan, d);
      gunluk.bilgi(MODUL, "ozet_not_eklendi", { device_id, sira: yeni.mesaj.sira });
      return yeni.mesaj;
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
            await icerikSil(ad);
            o.d.sil_bekliyor = false;
            o.d.son_ozet_gunu = null;
            await durumYaz(ad, o.d);
            gunluk.bilgi(MODUL, "ozet_silindi", { device_id: o.d.device_id, yarim: true });
            continue;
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
    notEkle,
    ozetOku,
    cihazSil,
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
