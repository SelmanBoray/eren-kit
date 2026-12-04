/**
 * Kurulum sırası, `FiilIsleyiciler` eşlemesi, kapanma. Bütün modüllerin değer olarak içe aktarıldığı
 * tek yer. Giriş kısmı yalnız dosya doğrudan çalıştırılınca işler. MODULLER.md, "ana".
 */
import { randomUUID } from "node:crypto";
import { appendFileSync, mkdirSync } from "node:fs";
import win32 from "node:path/win32";
import { fileURLToPath } from "node:url";
import { ESKI_CIHAZ_KAPSAMI, ozetKapsamdaMi, VARSAYILAN_IS_PROFILI } from "@eren/protocol";
import type { CmdAdi, CmdSonucu } from "@eren/protocol";
import { AJANDA_EK_KLASORU, AJANDA_EK_YETENEGI, ajandaEkleriKur } from "./ajanda-ekler.ts";
import type { AjandaEkDiski, AjandaEkleri } from "./ajanda-ekler.ts";
import { ajandaKopruSunucuKur } from "./ajanda-kopru-sunucu.ts";
import { AJANDA_SUNULAN_YETENEKLER, ajandaKur } from "./ajanda.ts";
import { akisKur } from "./akis.ts";
import { AyarHatasi, ayarKur, medyaKapaliNedeni, yollariUret } from "./ayar.ts";
import { bildirimKur } from "./bildirim.ts";
import { cihazKur } from "./cihaz.ts";
import { depoKur } from "./depo.ts";
import {
  ajandaEkDiskiKur,
  disDunyaKur,
  dosyaPortuKur,
  medyaDosyaKur,
  okumaCalistiricisiKur,
  ozetDiskiKur,
  tekduzeSaatKur,
  veriKokuIzniHazirla,
} from "./dis-dunya.ts";
import { gatewayKur } from "./gateway.ts";
import { ajandaEkliYuz } from "./gateway-ajanda.ts";
import { gunlukKur } from "./gunluk.ts";
import { islerKur } from "./isler.ts";
import { kilitKur } from "./kilit.ts";
import { kokIzniHataMetni } from "./kok-izni.ts";
import { konusmaKur } from "./konusma.ts";
import { kopruSunucuKur } from "./kopru-sunucu.ts";
import { kulisDisKur } from "./kulis-dis.ts";
import { kulisKur } from "./kulis.ts";
import { medyaIsleyiciKur } from "./medya-isle.ts";
import { medyaKur } from "./medya.ts";
import { OZET_KLASORU, ozetDeposuKur } from "./ozet-depo.ts";
import { okumaCalismaDizini, okumaOrtamiKur, ozetOkumaKur, sistemYereli } from "./ozet-okuma.ts";
import type { OzetOkumaBagimliliklari, OzetOkumaIsi } from "./ozet-okuma.ts";
import { VESTIYER_KLASORU, vestiyerDeposuKur } from "./vestiyer-depo.ts";
import { planlarKur } from "./planlar.ts";
import { sohbetlerKur } from "./sohbetler.ts";
import { takvimKur } from "./takvim.ts";
import { temizlikKur } from "./temizlik.ts";
import { veriyoluKur } from "./veriyolu.ts";
import type {
  AjandaKopruSunucu,
  AjandaYoneticisi,
  Ayar,
  Bildirim,
  CihazYoneticisi,
  CmdArgumani,
  Depo,
  DisDunya,
  FiilIsleyiciler,
  Gateway,
  GozlemYuzu,
  Gunluk,
  GunlukAlanlari,
  IsYoneticisi,
  KopruBaglami,
  KopruSunucu,
  LimitKilidi,
  MedyaAyari,
  MedyaDosyaPortu,
  MedyaIsleyici,
  MedyaYoneticisi,
  Ortam,
  OzetDeposu,
  OzetDiski,
  OzetOkumaAyari,
  VestiyerDeposu,
  VestiyerDiski,
  PlanYoneticisi,
  SaatPortu,
  SohbetYoneticisi,
  Sonuc,
  TakvimPortu,
  Temizlik,
  Veriyolu,
} from "./sozlesme.ts";

const MODUL = "ana";
const GUNLUK_AZAMI_BAYT = 10 * 1024 * 1024;
const GUNLUK_AZAMI_DOSYA = 5;
/** Örneklerin `kapat`'ı `taskkill` bekler (en çok 15 sn): takılan kapanış süreci sonsuza dek tutmasın. */
const KAPANIS_SINIRI_MS = 30_000;
/**
 * Medya dalgası. `medya.kapat()` süren ffmpeg/whisper aracını iptal sinyaliyle keser (süreç ağacı öldürülür),
 * bu yüzden çoğunlukla 1-2 sn'de döner; 5 dk videonun dökümü (en çok 900 sn) beklenmez. Bu sınır yalnız
 * güvenlik ağıdır: iptal tutmazsa kapanış en çok bu kadar bekler, sonra sürer. `KAPANIS_SINIRI_MS` (ve bekçinin
 * 40 sn'lik `kapanmaBeklemeMs`'i) içinde kalmalı, `sohbetler` (en çok 15 sn `taskkill`) ile toplamı 30 sn'nin altında.
 * Kesilen iş (ve sınırda bırakılan) kayıt `kabul` + `isleniyor` kalır; sonraki açılışta `medya.baslat()` o eki
 * yeniden kuyruğa alır (iş kaybolmaz, yalnız yinelenir).
 */
const MEDYA_KAPANIS_SINIRI_MS = 10_000;
const KAPANIS_SINYALLERI: readonly NodeJS.Signals[] = ["SIGINT", "SIGTERM", "SIGBREAK", "SIGHUP"];

const ROL_HATASI = { ok: false, code: "rol_fiil_izinsiz" } as const;

/**
 * Ezber Z11: "Eren de okusun" rıza metnine giren model sağlayıcısının adı (`/ozet` `welcome.saglayici`). Bugünkü
 * kurulumda asistan Claude Code'dur; harness bağımsızlığı gelince ayardan gelir (EZBER.md §5.1).
 */
const OZET_SAGLAYICI = "Anthropic";

/** Ajanda dalgası: kullanıcının IANA dilimi = PC'nin sistem dilimi, her çağrıda yeniden okunur (A0.4). */
const sistemDilimi = (): string => Intl.DateTimeFormat().resolvedOptions().timeZone;

export interface ServisGirdisi {
  dunya: DisDunya;
  ayar: Ayar;
  depoYolu: string;
  /**
   * Ajanda dalgası (MODULLER.md "Ajanda dalgası" > "ana"). Verilmezse ajanda açıktır ve dilim sistemden
   * okunur (`giris` hep böyle kurar). `{ sistemDilimi }` dilim kaynağını değiştirir (testler). `false`
   * ajandayı hiç kurmaz: takvim, ajanda modülü, ajanda borusu ve `/ajanda` yolu yoktur, `sohbetler` ve
   * `gateway` ajanda bağımlılıksız kurulur, davranış ajanda öncesiyle aynıdır (A0.6; birleşim testi sabitler).
   */
  ajanda?: false | { sistemDilimi: () => string };
  /**
   * Ek yedeği (`ek_yedegi`; AJANDA.md "Sürüm 3" > "Ek yedeği"): ek dosyalarının deposu (`giris`
   * `<veri kökü>\ajanda-ekler` ile kurar). Verilmezse ya da ajanda kapalıysa ek modülü kurulmaz, yetenek
   * sunulmaz, ek çerçeveleri bugünkü gibi reddedilir (testler ve eski çağıranlar değişmez).
   */
  ajandaEkDiski?: AjandaEkDiski;
  /** Ek yedeği kotası, bayt (`giris` `ayar.ts` `ajandaEkKotaBayt`'tan verir). Verilmezse `EK_TOPLAM_BAYT`. */
  ajandaEkKotaBayt?: number;
  /**
   * Ek yedeğinin gözlenen süresini ölçen tekdüze saat (`giris` `dis-dunya.ts` `tekduzeSaatKur` verir).
   * Verilmezse `dunya.saat` (testler sahte zamanla sürer).
   */
  ajandaEkTekduzeSaat?: SaatPortu;
  /**
   * Asistan araçlarının sözleşme 3 alanları (`giris` `ayar.ts` `ajandaAracV3`'ten, ayar `ajanda_arac_v3`).
   * Verilmezse kapalı: araç yüzü (şema, tanım, çıktı) v3 öncesiyle aynı, araçla v3 alanlı kayıt doğmaz.
   * Telefon sohbeti ve PC oturumu aynı değeri alır; kanal (`/ajanda`) etkilenmez.
   */
  ajandaAracV3?: boolean;
  /**
   * Medya dalgası (MODULLER.md "Medya dalgası" > S9). Yalnız `ayar.medya` doluyken okunur; `ayar.medya`
   * `null`/yoksa medya hiç kurulmaz, bu alan yok sayılır. Verilmezse (`giris` hep böyle) gerçekleri kurulur:
   * `medyaDosyaKur({kok: ayar.medya.kok})` ve `dunya.surec` ile `medyaIsleyiciKur`. Testler sahte ya da
   * geçici dizinli port ve işleyici verir (sahte dünyanın süreci `aracCalistir` çalıştırmaz).
   */
  medya?: { dosya: MedyaDosyaPortu; isleyici: MedyaIsleyici };
  /**
   * Kulis K4: `/gozlem` kanalının gözlem yüzü (`giris` Kulis modülünün `gozlem`'ini verir). Verilmezse
   * `/gozlem` dinlenmez; testler ve eski çağıranlar değişmez.
   */
  gozlem?: GozlemYuzu;
  /**
   * Ezber Z11: özet deposunun diski (`giris` `<veri kökü>\ozet` ile kurar). Verilirse özet deposu kurulur ve
   * `/ozet` dinlenir; verilmezse ikisi de yoktur (testler ve eski çağıranlar değişmez).
   */
  ozetDiski?: OzetDiski;
  /**
   * Ezber Z12: okuma işi. Yalnız `ozetDiski` de verilmişse kurulur (`giris` yalnız `ozet_okuma` ayarı açıksa
   * verir). Depo ve okuma ayarı (`aySiniri`, `baslangicDk`) verilmese de özet deposu okuma kurallarıyla çalışır.
   */
  ozetOkuma?: Omit<OzetOkumaBagimliliklari, "depo" | "saat" | "zamanlayici" | "gunluk" | "ayar"> & { ayar: OzetOkumaAyari };
  /**
   * Turne T2: vestiyer deposunun diski (`giris` `<veri kökü>\vestiyer` ile kurar). Verilirse depo kurulur ve
   * `/vestiyer` dinlenir; verilmezse ikisi de yoktur (testler ve eski çağıranlar değişmez).
   */
  vestiyerDiski?: VestiyerDiski;
}

export interface Servis {
  fiiller: FiilIsleyiciler;
  depo: Depo;
  veriyolu: Veriyolu;
  kilit: LimitKilidi;
  kopru: KopruSunucu;
  cihaz: CihazYoneticisi;
  isler: IsYoneticisi;
  planlar: PlanYoneticisi;
  /** Dilim 2: sohbet yöneticisi; `Konusma` örnekleri (sohbet başına bir) yalnız onun içindedir. */
  sohbetler: SohbetYoneticisi;
  /** Dilim 1: "geçmişi sil" düzenleyicisi; tek girişi `gateway`'in `/sohbet` `chat_clear` dalı. */
  temizlik: Temizlik;
  bildirim: Bildirim;
  gateway: Gateway;
  gunluk: Gunluk;
  /** Ajanda dalgası; `ServisGirdisi.ajanda === false` ise üçü de `null`. */
  takvim: TakvimPortu | null;
  ajanda: AjandaYoneticisi | null;
  ajandaKopru: AjandaKopruSunucu | null;
  /** Ek yedeği; `ServisGirdisi.ajandaEkDiski` yoksa ya da ajanda kapalıysa `null`. */
  ajandaEkleri: AjandaEkleri | null;
  /** Medya dalgası; `ayar.medya` `null` ise `null` (yüzler hiçbir modüle verilmez). */
  medya: MedyaYoneticisi | null;
  /** Ezber Z11: özet deposu; `ServisGirdisi.ozetDiski` yoksa `null`. Gateway yalnız kanal yüzünü görür. */
  ozet: OzetDeposu | null;
  /** Turne T2: vestiyer deposu; `ServisGirdisi.vestiyerDiski` yoksa `null`. Gateway yalnız kanal yüzünü görür. */
  vestiyer: VestiyerDeposu | null;
  baslat(): Promise<void>;
  kapat(): Promise<void>;
}

const hataAlanlari = (e: unknown): GunlukAlanlari => {
  const kod = (e as { code?: unknown } | null | undefined)?.code;
  return {
    hata_turu: e instanceof Error ? e.name : typeof e,
    ...(typeof kod === "string" ? { hata_kodu: kod } : {}),
    // Yalnız `AyarHatasi`: metni alan adı taşır, değer taşımaz. Başka iletiler güvenilmez metin taşıyabilir.
    ...(e instanceof AyarHatasi ? { ayar_hatasi: e.message } : {}),
  };
};

const gunlukYap = (dunya: DisDunya): Gunluk =>
  gunlukKur({
    kayit: dunya.kayit,
    saat: dunya.saat,
    azamiBayt: GUNLUK_AZAMI_BAYT,
    azamiDosya: GUNLUK_AZAMI_DOSYA,
  });

interface FiilModulleri {
  ayar: Pick<Ayar, "projeler">;
  planlar: Pick<PlanYoneticisi, "planOner">;
  isler: Pick<
    IsYoneticisi,
    "oturumlar" | "raporOku" | "durdur" | "soruSor" | "soruBekle" | "raporVer"
  >;
  cihaz: Pick<CihazYoneticisi, "uygulamalar" | "komut">;
  sohbetler: Pick<SohbetYoneticisi, "devirOzetiAl">;
}

/**
 * Rol denetimi `kopru-sunucu`'dadır; buradaki dallar tipi daraltır, yanlış bağlamı da geçirmez.
 * Dilim 2 (M4): ana oturum fiillerinin sohbeti YALNIZ jeton bağlamından (`baglam.sohbet_id`) gelir; fiil
 * girdisinde sohbet alanı yoktur, model seçemez.
 */
const fiilleriKur = ({ ayar, planlar, isler, cihaz, sohbetler }: FiilModulleri): FiilIsleyiciler => {
  const komutFiili =
    <A extends CmdAdi>(ad: A) =>
    async (girdi: CmdArgumani<A>, baglam: KopruBaglami, sinyal: AbortSignal): Promise<Sonuc<CmdSonucu>> =>
      baglam.rol === "telefon" ? cihaz.komut(baglam, ad, girdi, sinyal) : ROL_HATASI;

  return {
    // `profil` plan dışıdır: taslaktan ayrılır, plana ve özetine sızamaz (`Plan` katıdır).
    // Tabloda `chat_clear` yok: boru fiili değildir, `gateway` → `temizlik`'tir.
    plan_oner: async (girdi, baglam) => {
      if (baglam.rol !== "eren") return ROL_HATASI;
      const { profil, ...taslak } = girdi;
      return planlar.planOner(taslak, profil ?? VARSAYILAN_IS_PROFILI, { sohbet_id: baglam.sohbet_id });
    },
    oturumlar: async (girdi, baglam) =>
      baglam.rol === "eren"
        ? { ok: true, deger: isler.oturumlar(girdi, { sohbet_id: baglam.sohbet_id }) }
        : ROL_HATASI,
    rapor_oku: async (girdi, baglam) =>
      baglam.rol === "eren" ? isler.raporOku(girdi.id, { sohbet_id: baglam.sohbet_id }) : ROL_HATASI,
    projeler: async () => ({ ok: true, deger: await ayar.projeler() }),
    uygulamalar: async () => ({ ok: true, deger: cihaz.uygulamalar() }),
    oturum_durdur: async (girdi, baglam) =>
      baglam.rol === "eren" ? isler.durdur(girdi.id, "eren", { sohbet_id: baglam.sohbet_id }) : ROL_HATASI,
    devir_ozeti: async (girdi, baglam) =>
      baglam.rol === "eren" ? { ok: true, deger: sohbetler.devirOzetiAl(baglam, girdi.ozet) } : ROL_HATASI,
    kullaniciya_sor: async (girdi, baglam, sinyal) =>
      baglam.rol === "soru" ? isler.soruSor(baglam.is_id, girdi, sinyal) : ROL_HATASI,
    soru_bekle: async (girdi, baglam, sinyal) =>
      baglam.rol === "soru" ? isler.soruBekle(baglam.is_id, girdi, sinyal) : ROL_HATASI,
    foreground: komutFiili("foreground"),
    elements: komutFiili("elements"),
    screenshot: komutFiili("screenshot"),
    zoom: komutFiili("zoom"),
    click: komutFiili("click"),
    type_text: komutFiili("type_text"),
    key: komutFiili("key"),
    scroll: komutFiili("scroll"),
    drag: komutFiili("drag"),
    wait: komutFiili("wait"),
    open_app: komutFiili("open_app"),
    rapor_ver: async (girdi, baglam) =>
      baglam.rol === "telefon" ? isler.raporVer(baglam.is_id, girdi) : ROL_HATASI,
  };
};

export function servisKur({
  dunya,
  ayar,
  depoYolu,
  ajanda: ajandaSecenegi,
  ajandaEkDiski,
  ajandaEkKotaBayt,
  ajandaEkTekduzeSaat,
  ajandaAracV3 = false,
  medya: medyaSecenegi,
  gozlem,
  ozetDiski,
  ozetOkuma,
  vestiyerDiski,
}: ServisGirdisi): Servis {
  const { saat, zamanlayici, rastgele, dosya, surec, sistem, ws, boru, http, anahtar, transkript } = dunya;
  const gunluk = gunlukYap(dunya);

  const veriyolu = veriyoluKur({ gunluk });
  const depo = depoKur({ yol: depoYolu, saat, veriyolu, gunluk, anaSohbetAdi: ayar.asistanAdi });
  const kilit = kilitKur({ ayar, depo, dosya, saat, zamanlayici, veriyolu, gunluk });

  // Medya dalgası (MODULLER.md "Medya dalgası" > "Akışlar" > "Açılış"). Yalnız `ayar.medya` doluyken kurulur
  // ve o zaman yüzleri `sohbetler`, `temizlik`, `gateway`'e verilir; yoksa hiçbirine anahtar eklenmez ve
  // davranış medya öncesiyle aynıdır (M0.1). Kapalı nedeni `ayarKur`'un bulduğudur (arama yinelenmez).
  const medyaAyari = ayar.medya ?? null;
  const medya: MedyaYoneticisi | null = medyaAyari === null ? null : medyaYoneticisiKur(medyaAyari);
  function medyaYoneticisiKur(m: MedyaAyari): MedyaYoneticisi {
    const medyaDosya = medyaSecenegi?.dosya ?? medyaDosyaKur({ kok: m.kok });
    const isleyici =
      medyaSecenegi?.isleyici ?? medyaIsleyiciKur({ surec, ayar: m, veriKoku: ayar.yollar.kok, dosya: medyaDosya });
    return medyaKur({
      ayar: m,
      ramDusukMb: ayar.ramDusukMb,
      depo,
      dosya: medyaDosya,
      isleyici,
      saat,
      zamanlayici,
      rastgele,
      sistem,
      veriyolu,
      gunluk,
    });
  }
  if (medyaAyari === null) {
    const neden = medyaKapaliNedeni(ayar);
    if (neden !== null) gunluk.uyari(MODUL, "medya_kapali", { neden });
  } else {
    // Yol yazılmaz (M0.4): yalnız modelin bulunup bulunmadığı.
    gunluk.bilgi(MODUL, "medya_acik", {
      dokum_modeli: medyaAyari.dokumModeli !== null,
      dokum_vad: medyaAyari.dokumVadModeli !== null,
      dokum_dili: medyaAyari.dokumDili,
      kota_mb: Math.round(medyaAyari.kotaBayt / (1024 * 1024)),
    });
  }

  const akis = akisKur();
  const kopru = kopruSunucuKur({ boru, depo, rastgele, anahtar, zamanlayici, gunluk });

  // Ajanda dalgası. Tek yazar `ajanda`; araç çağrısının turu `sohbetler`'den okunur. `sohbetler` aşağıda
  // kurulur: bağ geç çözülür (yalnız araç çağrısı anında, `baslat`'tan sonra), kurulum sırası değişmez.
  const ajandaAcik = ajandaSecenegi !== false;
  const takvim = ajandaAcik ? takvimKur({ sistemDilimi: ajandaSecenegi?.sistemDilimi ?? sistemDilimi }) : null;
  // Ek yedeği: modül kuruluysa `ek_yedegi` sunulur ve `/ajanda` yüzüne ek modülü eklenir; ikisi birlikte.
  const ajandaEkleri =
    takvim === null || ajandaEkDiski === undefined
      ? null
      : ajandaEkleriKur({
          disk: ajandaEkDiski,
          depo,
          saat,
          zamanlayici,
          gunluk,
          ...(ajandaEkKotaBayt !== undefined && { kotaBayt: ajandaEkKotaBayt }),
          ...(ajandaEkTekduzeSaat !== undefined && { tekduze: ajandaEkTekduzeSaat }),
        });
  const ajanda =
    takvim === null
      ? null
      : ajandaKur({
          depo,
          takvim,
          saat,
          rastgele,
          gunluk,
          turBaglami: (sohbet, nesil) => sohbetler.konusma(sohbet)?.turBaglami?.(nesil) ?? null,
          // `/ajanda` yetenekleri: motordan bağımsız, servisin uyguladığı davranışlar (ek modülü kuruluysa `ek_yedegi`).
          yetenekler: ajandaEkleri === null ? AJANDA_SUNULAN_YETENEKLER : [...AJANDA_SUNULAN_YETENEKLER, AJANDA_EK_YETENEGI],
          aracV3: ajandaAracV3,
        });
  // Araç yüzü (v2 ya da v3) iki yerde aynı değerden: işleyiciler (girdi ve çıktı) ve boru (welcome, çıktı denetimi).
  const ajandaKopru =
    ajanda === null ? null : ajandaKopruSunucuKur({ boru, depo, rastgele, anahtar, zamanlayici, gunluk, aracV3: ajandaAracV3 });
  if (ajanda !== null) gunluk.bilgi(MODUL, "ajanda_arac_yuzu", { arac_v3: ajandaAracV3 });
  const cihaz = cihazKur({ ayar, saat, zamanlayici, rastgele, veriyolu, depo, gunluk });
  const isler = islerKur({
    ayar,
    depo,
    kilit,
    kopru,
    akis,
    surec,
    dosya,
    sistem,
    saat,
    zamanlayici,
    rastgele,
    veriyolu,
    gunluk,
  });
  const planlar = planlarKur({
    depo,
    isler,
    kilit,
    cihaz,
    nesil: (sohbet) => sohbetler.nesil(sohbet),
    // İnsan turu bilgisinin tek kaynağı o sohbetin örneğidir (yönetici yönlendirir); köprü bağlamı
    // buraya taşınmaz.
    insanTuru: (sohbet) => sohbetler.insanTuru(sohbet),
    tamYetki: () => ayar.tamYetki,
    dosya,
    rastgele,
    saat,
    veriyolu,
    gunluk,
  });
  // Örnekler (sohbet başına `Konusma`) yalnız yöneticinin içinde kurulur: `konusmaKur` kurucu olarak
  // verilir, sohbete özgü `sohbet_id`/`kapi`/`nesilAyir`'ı yönetici ekler. Aynı `veriyolu` bütün
  // örneklere ve yöneticinin kendi dinleyicilerine (`tur_bitti`, `eren_durumu`, `kilit_degisti`) gider.
  const sohbetler = sohbetlerKur({
    konusmaKur,
    ayar,
    depo,
    kilit,
    kopru,
    akis,
    surec,
    dosya,
    saat,
    zamanlayici,
    rastgele,
    veriyolu,
    gunluk,
    sistem,
    // A0.6: ikisi birlikte verilir ya da hiçbiri; yoksa örnekler ajanda öncesi gibi kurulur.
    ...(takvim !== null && ajandaKopru !== null && { takvim, ajandaKopru }),
    // Medya dalgası (S6): örneklere aynen geçer (ekli insan satırı, kuyruk başının içeriği, görsel bütçesi).
    ...(medya !== null && { medya }),
  });
  // `sohbetler`'den sonra, `gateway`'den önce. Transkript portu yalnız buraya bağlanır: dar porttur,
  // yalnız ana oturum nesillerinin oturum kimliklerini alır.
  const temizlik = temizlikKur({
    depo,
    sohbetler,
    isler,
    planlar,
    transkript,
    saat,
    gunluk,
    // Medya dalgası (S7): silme işleminden sonra o sohbetin medya dizinleri (beklenmez).
    ...(medya !== null && { medya }),
  });
  const bildirim = bildirimKur({ ayar, cihaz, http, zamanlayici, veriyolu, gunluk });
  // Ezber Z11: özet deposu. Eşleşmesi kalkan cihazın alanını bakım siler; depo hatası silme sayılmaz (atar →
  // eşleşmiş sayılır). Asistan, araç ve konuşma modüllerine verilmez; gateway yalnız kanal yüzünü alır.
  const ozet: OzetDeposu | null =
    ozetDiski === undefined
      ? null
      : ozetDeposuKur({
          disk: ozetDiski,
          saat,
          zamanlayici,
          gunluk,
          saglayici: OZET_SAGLAYICI,
          eslesmisMi: (id) => {
            const k = depo.kapsamliCihazGetir(id);
            return k !== null && ozetKapsamdaMi(k.kapsam ?? ESKI_CIHAZ_KAPSAMI);
          },
          // Z12: okuma oturumlarının (varsa) dökümleri `sil`'de, iş sonunda ve bakımda silinir.
          transkript,
          ...(ozetOkuma !== undefined && { okumaAyari: ozetOkuma.ayar }),
        });
  // Ezber Z12: okuma işi yalnız depoya ve kendi süreç portuna bağlanır; asistan ve araç modüllerine verilmez.
  const okuma: OzetOkumaIsi | null =
    ozet === null || ozetOkuma === undefined ? null : ozetOkumaKur({ ...ozetOkuma, depo: ozet, saat, zamanlayici, gunluk });
  // Turne T2: vestiyer deposu (kör posta kutusu). Eşleşmesi kalkan cihazın eşlemesi ve kutusu silinir; depo hatası
  // silme sayılmaz (atar → eşleşmiş sayılır). Asistan, araç ve konuşma modüllerine verilmez.
  const vestiyer: VestiyerDeposu | null =
    vestiyerDiski === undefined
      ? null
      : vestiyerDeposuKur({
          disk: vestiyerDiski,
          saat,
          zamanlayici,
          rastgele,
          gunluk,
          eslesmisMi: (id) => {
            const k = depo.kapsamliCihazGetir(id);
            return k !== null && (k.kapsam ?? ESKI_CIHAZ_KAPSAMI) === "ajanda";
          },
        });
  const gateway = gatewayKur({
    ayar,
    depo,
    sohbetler,
    planlar,
    isler,
    temizlik,
    cihaz,
    kilit,
    sistem,
    ws,
    anahtar,
    rastgele,
    saat,
    zamanlayici,
    veriyolu,
    gunluk,
    // `/ajanda` yolu, dinleme sınırı, kayıt yayını aboneliği, yetki yoklaması ve kanal kapanışı gateway'de.
    ...(ajanda !== null && { ajanda: ajandaEkleri === null ? ajanda : ajandaEkliYuz(ajanda, ajandaEkleri) }),
    // Medya dalgası (S5): `medya1` bağlantılarında `media_*`, `ekler` ön denetimi, `media_state` yayını.
    ...(medya !== null && { medya }),
    // Kulis K4: `/gozlem` yolu, sınırı, yetki yoklaması ve kapanışı gateway'de; veri Kulis'ten doğrudan kanala.
    ...(gozlem !== undefined && { gozlem }),
    // Ezber Z11: `/ozet` yalnız kanal yüzünü görür (not yazma, okuma ve bakım yok).
    ...(ozet !== null && {
      ozet: {
        hal: (id: string) => ozet.hal(id),
        ayarla: (id: string, acik: boolean) => ozet.ayarla(id, acik),
        ozetYaz: (id: string, gun: string, govde: Parameters<OzetDeposu["ozetYaz"]>[2]) => ozet.ozetYaz(id, gun, govde),
        notlar: (id: string, sonra: number, azami: number) => ozet.notlar(id, sonra, azami),
        sil: (id: string) => ozet.sil(id),
        yenidenDene: (id: string) => ozet.yenidenDene(id),
      },
    }),
    // Turne T2: `/vestiyer` yalnız kanal yüzünü görür (bakım ve kapanış `ana`'da).
    ...(vestiyer !== null && {
      vestiyer: {
        baglan: (id: string, bag: string) => vestiyer.baglan(id, bag),
        eslemeGecerliMi: (id: string, bag: string) => vestiyer.eslemeGecerliMi(id, bag),
        sonSira: (bag: string) => vestiyer.sonSira(bag),
        koy: (...a: Parameters<VestiyerDeposu["koy"]>) => vestiyer.koy(...a),
        al: (...a: Parameters<VestiyerDeposu["al"]>) => vestiyer.al(...a),
        geriAl: (...a: Parameters<VestiyerDeposu["geriAl"]>) => vestiyer.geriAl(...a),
        eslesmeYokla: () => vestiyer.eslesmeYokla(),
      },
    }),
  });

  const fiiller = fiilleriKur({ ayar, planlar, isler, cihaz, sohbetler });
  let kapanis: Promise<void> | null = null;

  /** `medya.kapat()`, en çok `MEDYA_KAPANIS_SINIRI_MS`; sınır dolarsa uyarı yazar ve kapanış sürer. */
  const medyaKapat = async (): Promise<void> => {
    if (medya === null) return;
    const bitti = await new Promise<boolean>((coz, reddet) => {
      const iptal = zamanlayici.sonra(MEDYA_KAPANIS_SINIRI_MS, () => coz(false));
      medya.kapat().then(
        () => {
          iptal();
          coz(true);
        },
        (e: unknown) => {
          iptal();
          reddet(e);
        },
      );
    });
    if (!bitti) gunluk.uyari(MODUL, "medya_kapanis_siniri", { sinir_ms: MEDYA_KAPANIS_SINIRI_MS });
  };

  return {
    fiiller,
    depo,
    veriyolu,
    kilit,
    kopru,
    cihaz,
    isler,
    planlar,
    sohbetler,
    temizlik,
    bildirim,
    gateway,
    gunluk,
    takvim,
    ajanda,
    ajandaKopru,
    ajandaEkleri,
    medya,
    ozet,
    vestiyer,

    async baslat() {
      const adimlar: ReadonlyArray<() => unknown> = [
        // Fabrikalar eşzamanlı olduğu için ilk okuma burada. Modüllerden sonra olması şart: `cihaz`
        // kilidi yalnız `kilit_degisti`'nden öğrenir, açılıştaki aktif kilidi başka yerden göremez.
        () => kilit.baslat(),
        // Ajanda dalgası: depo kimliği gateway ve köprüden önce kurulur (`karsila` ve araçlar onu okur).
        () => ajanda?.baslat(),
        // Ek yedeğinin periyodik temizliği (ilk tur arkada; açılışı bekletmez).
        () => ajandaEkleri?.baslat(),
        // Önceki ömrün ajanda jetonları ve açık bağlantıları: `sohbetler.baslat()` yenilerini üretmeden
        // önce (`eren` jetonlarını `sohbetler` kendisi siler). Silinen sayı ajanda borusunun günlüğünde.
        () => ajandaKopru?.jetonlariniSil(),
        // Ana oturumların köprüleri bağlanmadan dinliyor olmalı: `sohbetler.baslat()`'tan önce. Boru
        // açılamazsa (ad başka süreçte) `eren` borusu gibi açılış düşer: sahte bir sunucuya jeton gitmesin.
        // `eren` borusundan önce: iki boru bağımsızdır; sahte borunun adsız `baglan`'ı en son dinlenene
        // (`eren`) gittiği için eski birleşim testleri değişmeden kalır.
        // PC oturumları (AJANDA.md "PC oturumları"): araç öncesi kanca ajandanın PC defterine; PC anahtarı yoksa
        // PC rolleri yine reddedilir (`ajanda_pc_anahtarlari` boş).
        () => (ajanda === null ? undefined : ajandaKopru?.baslat(ajanda.araclar, ajanda.pcKanca)),
        () => kopru.baslat(fiiller),
        () => isler.uzlastir(),
        // Küresel, alansız: `ana`'da görünür. Önceki ömürde herhangi bir sohbette nesil açıldıysa.
        () => {
          if (depo.enBuyukNesil() <= 0) return;
          depo.olayEkle({
            type: "system_notice",
            seviye: "uyari",
            kod: "servis_yeniden_basladi",
            metin: "Servis yeniden başladı.",
          });
        },
        () => bildirim.baslat(),
        // Medya dalgası: açılış uzlaştırması (yetim bağlar, `alinan` diskten, yarım işlemenin yeniden
        // kuyruğu, silinecekler, sahipsiz dizinler) ilk `media_*` (`gateway`) ve ilk `icerik`
        // (`sohbetler`) çağrısından ÖNCE biter. Hiç atmaz; hatası `medya` günlüğündedir.
        () => medya?.baslat(),
        // Ezber Z11: ilk bakım (yarım silme, artık, saklama, eşleşmesi kalkan cihaz) `/ozet` açılmadan biter.
        () => ozet?.baslat(),
        // Ezber Z12: yarım denemeler hata sayılır, sonra yoklama başlar (ilk okuma arkada sürer).
        () => okuma?.baslat(),
        // Turne T2: yükleme ve ilk bakım (30 gün, eşleşmesi kalkan cihazın kutusu) `/vestiyer` açılmadan biter.
        () => vestiyer?.baslat(),
        () => gateway.baslat(),
        // Ana oturum jetonlarını siler, örnekleri kurar ve kurtarır, açılış sırasıyla uyandırır (süreç
        // açılışı arkada sürer). `ana` bunları ayrıca yapmaz.
        () => sohbetler.baslat(),
      ];
      try {
        for (const adim of adimlar) {
          if (kapanis !== null) return;
          await adim();
        }
      } catch (e) {
        // Açılış sürerken kapanış geldiyse kapanan depo bu dala düşürür: hata değil.
        if (kapanis === null) throw e;
      }
    },

    kapat() {
      kapanis ??= (async () => {
        // İş oturumları `detached`'tır, kimse öldürmez: sonraki açılış sahiplenir.
        const adimlar: ReadonlyArray<readonly [string, () => unknown]> = [
          // Yeni tetik kesilir: kilit olayı burada telefon işlerini durdurmasın.
          ["kilit", () => kilit.kapat()],
          // `sohbetler`'den önce: örneklerin dinleyicileri gittikten sonra biten işin sentetik notu
          // kaybolurdu.
          ["isler", () => isler.kapat()],
          ["planlar", () => planlar.kapat()],
          ["bildirim", () => bildirim.kapat()],
          // `sohbetler`'den önce: süren yeni sayfa, sonlandırma (ve transkript silme) bitsin, sonra
          // örnekler kapansın.
          ["temizlik", () => temizlik.kapat()],
          // Yoklamalar durur, bütün örnekler paralel kapanır; açık tur kısmi metniyle kalır.
          ["sohbetler", () => sohbetler.kapat()],
          ["cihaz", () => cihaz.kapat()],
          // `/ajanda` bağlantıları ve kayıt yayını aboneliği burada kapanır.
          ["gateway", () => gateway.kapat()],
          // Bağlantılar kapandıktan sonra, depodan önce: süren ek yazımı ve temizlik turu bitsin.
          ["ajandaEkleri", () => ajandaEkleri?.kapat()],
          // `gateway`'den sonra (bağlantılar kapandı), `depo`'dan önce (bakım depoyu okur).
          // Süren okuma kesilir (hata sayılır), sonra depo kapanır.
          ["okuma", () => okuma?.kapat()],
          ["ozet", () => ozet?.kapat()],
          ["vestiyer", () => vestiyer?.kapat()],
          // `gateway`'den sonra: kapanan yönetici `media_*`'ya `reddedildi{medya_yok}` döner, telefon bunu
          // kalıcı ret sayar; bağlantılar önce kapanmalı. `depo`'dan önce. Bekleme sınırlıdır (yukarıdaki not).
          ["medya", () => medyaKapat()],
          ["kopru", () => kopru.kapat()],
          ["ajandaKopru", () => ajandaKopru?.kapat()],
          ["depo", () => depo.kapat()],
        ];
        for (const [ad, adim] of adimlar) {
          try {
            await adim();
          } catch (e) {
            gunluk.hata(MODUL, "kapanis_hatasi", { adim: ad, ...hataAlanlari(e) });
          }
        }
      })();
      return kapanis;
    },
  };
}

// ---------------------------------------------------------------------------------------------
// Giriş: yalnız doğrudan çalıştırılınca
// ---------------------------------------------------------------------------------------------

const bos = (): void => {};

const ortamKopyasi = (): Ortam => {
  const kopya: Record<string, string> = {};
  for (const [ad, deger] of Object.entries(process.env)) {
    if (deger !== undefined) kopya[ad] = deger;
  }
  return kopya;
};

/** `gunluk` henüz yokken (bozuk ayar, bozuk anahtar): görünmez konsolda kaybolmasın. */
const erkenHataYaz = (ortam: Ortam, olay: string, e: unknown): void => {
  const satir = `${JSON.stringify({ ts_ms: Date.now(), seviye: "hata", modul: MODUL, olay, ...hataAlanlari(e) })}\n`;
  try {
    const log = yollariUret(ortam).log;
    mkdirSync(win32.dirname(log), { recursive: true });
    appendFileSync(log, satir);
  } catch {
    // `LOCALAPPDATA` yoksa dosya da yok: yalnız stderr kalır.
  }
  process.stderr.write(satir);
};

const giris = async (): Promise<void> => {
  // Süreç başında bir kez: `server_status.servis.baslangic_ms` (ana istisnadır, `Date.now` serbest).
  const baslangicMs = Date.now();
  // Eşzamanlı, ilk iş: kanal sonradan kopsa da "bekçi altında başlatıldık" bilgisi kalır.
  const bekciAltinda = typeof process.send === "function" && process.channel !== undefined;
  const ortam = ortamKopyasi();
  let gunluk: Gunluk | null = null;

  // Kurtarma periyodik tetikle olur (`PT5M`), ayrı koruyucu yok. Reddedilen söz de buraya düşer.
  const olumcul = (olay: string, e: unknown): never => {
    if (gunluk === null) erkenHataYaz(ortam, olay, e);
    else gunluk.hata(MODUL, olay, hataAlanlari(e));
    process.exit(1);
  };
  process.on("uncaughtException", (e, kaynak) => {
    olumcul(kaynak === "unhandledRejection" ? "yakalanmamis_ret" : "yakalanmamis_hata", e);
  });

  // `conhost` ölünce `EPIPE`. Stdout'a yazılmaz.
  process.stdout.on("error", bos);
  process.stderr.on("error", bos);

  try {
    const ayar = await ayarKur({ dosya: dosyaPortuKur(), ortam, execPath: process.execPath, baslangicMs });
    // Kökte anahtar, veritabanı, jeton ve çalışan kod durur: başka hesaba açık kökle açılmaz (kok-izni.ts).
    // `disDunyaKur` anahtarı okur/yazar; denetim ondan önce. Kök yoksa burada yalnız kullanıcıya açık oluşur.
    const izin = await veriKokuIzniHazirla(ayar.yollar.kok);
    if (!izin.guvenli) throw new AyarHatasi(kokIzniHataMetni(izin.sorunlar));
    const dunya = await disDunyaKur({ yollar: ayar.yollar });
    const g = gunlukYap(dunya);
    gunluk = g;

    const { kok, log, islerDizini, erenCwd, erenMcpDizini, vt } = ayar.yollar;
    // Dilim 2: nesil başına mcp dosyaları (`<erenMcpDizini>\<nesil>.json`) buraya yazılır.
    for (const dizin of [kok, win32.dirname(log), islerDizini, erenCwd, erenMcpDizini]) {
      await dunya.dosya.dizinOlustur(dizin);
    }

    // `schtasks /end` yalnız `conhost`'u öldürür, Node yaşar; `IgnoreNew` yetmez.
    if (!(await dunya.tekilKilit.al())) {
      g.bilgi(MODUL, "ikinci_ornek");
      process.exit(0);
    }

    // Kulis PC gözlemi (KULIS-KAYNAKLAR.md §5.1): servisin öteki modüllerinden bağımsızdır, hiçbiri onu içe
    // aktarmaz. `<kok>\kulis\ayar.json` PC anahtarını açmadıkça yoklayıcı başlamaz ve dosya oluşmaz
    // (varsayılan kapalı). Hiçbir yolu atmaz: hatası servisi düşürmez. K4: gateway yalnız `gozlem` yüzünü
    // görür (`/gozlem` kanalı); yüz `baslat`'tan önce de çalışır (günlük diskten okunur).
    const kulis = kulisKur({ saat: dunya.saat, zamanlayici: dunya.zamanlayici, gunluk: g, ...kulisDisKur({ veriKoku: kok, ortam }) });
    // Ek yedeği deposu veri kökünün altında: kökün izni (yukarıda denetlendi) alt klasöre geçer.
    const servis = servisKur({
      dunya,
      ayar,
      depoYolu: vt,
      ajandaEkDiski: ajandaEkDiskiKur(win32.join(kok, AJANDA_EK_KLASORU)),
      ajandaEkKotaBayt: ayar.ajandaEkKotaBayt,
      ajandaEkTekduzeSaat: tekduzeSaatKur(),
      ajandaAracV3: ayar.ajandaAracV3,
      gozlem: kulis.gozlem,
      // Ezber Z11: özet deposu veri kökünün altında (kökün izni alt klasöre geçer).
      ozetDiski: ozetDiskiKur(win32.join(kok, OZET_KLASORU)),
      // Ezber Z12: okuma işi yalnız `ozet_okuma` açıksa (varsayılan kapalı; ilk gerçek ölçümden sonra açılır).
      ...(ayar.ozetOkuma.acik && {
        ozetOkuma: {
          ayar: ayar.ozetOkuma,
          calistirici: okumaCalistiricisiKur(),
          claudeExe: ayar.claudeExe,
          nodeExe: ayar.nodeExe,
          aracBetigi: win32.normalize(fileURLToPath(new URL("./ozet-okuma-araci.ts", import.meta.url))),
          // Kişisel yol taşımayan, yalnız yöneticinin yazabildiği dizin (`okumaCalismaDizini`).
          cwd: okumaCalismaDizini(process.env.SystemRoot),
          ortam: () => okumaOrtamiKur(process.env),
          kimlikUret: () => randomUUID(),
          yerel: sistemYereli,
        },
      }),
      // Turne T2: vestiyer deposu da veri kökünün altında, `eren.db`'nin dışında (aynı disk portu kuralları).
      vestiyerDiski: ozetDiskiKur(win32.join(kok, VESTIYER_KLASORU)),
    });
    let kapaniyor = false;
    // Sinyal ve IPC aynı nazik yolu kullanır: 30 sn sınırı, kapanış sonrası `exit(0)`, takılırsa `exit(1)`.
    const kapat = (alanlar: GunlukAlanlari): void => {
      kapaniyor = true;
      g.bilgi(MODUL, "kapaniyor", alanlar);
      setTimeout(() => process.exit(1), KAPANIS_SINIRI_MS).unref();
      // Kulis açık dilimini yazar; servisin kapanışını bekletmez (ikisi yan yana, aynı süre sınırında).
      void Promise.allSettled([servis.kapat(), kulis.kapat()]).finally(() => process.exit(0));
    };
    for (const sinyal of KAPANIS_SINYALLERI) process.once(sinyal, () => kapat({ sinyal }));

    // Bekçi çocuğu olarak başlatıldıysa IPC kanalı vardır. Windows'ta sinyal gönderilemediğinden nabız
    // ve nazik kapanış buradan gelir. Kanal yoksa (elle başlatma) hiçbir şey kurulmaz.
    if (bekciAltinda) {
      const ipcKapat = (kaynak: string): void => {
        if (!kapaniyor) kapat({ kaynak });
      };
      process.on("message", (m: unknown) => {
        if (typeof m !== "object" || m === null) return;
        const { tur, n } = m as { tur?: unknown; n?: unknown };
        if (tur === "kapat") {
          ipcKapat("ipc_kapat");
        } else if (tur === "nabiz" && typeof n === "number" && Number.isFinite(n)) {
          try {
            // Kanal kapanmışsa atar ya da geri çağrıya hata verir: süreç çökmez.
            process.send?.({ tur: "nabiz_cevap", n }, bos);
          } catch {
            // Bekçi gitti: `disconnect` zaten nazik kapanışı başlatır.
          }
        }
      });
      process.on("disconnect", () => ipcKapat("ipc_kopuk"));
      // Bekçi başlatma sırasında öldüyse `disconnect` dinleyiciden önce gelip kaçmıştır: yetim kalma.
      if (!process.connected) ipcKapat("ipc_kopuk");
    }

    await servis.baslat();
    g.bilgi(MODUL, "basladi", { pid: process.pid, bekci_altinda: bekciAltinda });
    void kulis.baslat();
  } catch (e) {
    olumcul("baslatma_hatasi", e);
  }
};

if (import.meta.main) await giris();
