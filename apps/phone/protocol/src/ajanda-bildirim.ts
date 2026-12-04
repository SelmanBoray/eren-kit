/**
 * Bildirim yolu (`bildirim`, `docs/AJANDA.md` "Bildirim yolu"; tasarım `apps/ajanda/tasarim/EZBER.md` §4.7):
 * telefonun bir mesaj bildiriminde tanıdığı planı kendiliğinden eklediği köken. İnsan yolu değildir
 * (`kullaniciEmriMi` yanlış: kullanıcının alanlarına dokunamaz, silinmiş ya da bitmiş eşi yeniden yaratamaz),
 * tek istisnası kaydın taslak doğmamasıdır (kullanıcının açtığı kaynak anahtarı kalıcı bir emirdir).
 *
 * Bu modül yalnız saf kuralları ve sabitleri taşır; şemalar `ajanda.ts`'tedir (oradan buraya değer
 * alınmaz, döngü olmasın). Uygulama (Rust, yerel kipte yazar telefondur) aynı kuralları aynı vektörle
 * sınar (`vektorler/ajanda-bildirim.json`).
 */

/**
 * Yetenek adı (D5 müzakeresi, `hello.yetenekler`/`welcome.yetenekler`). Servis bunu ilan ediyorsa: `ekle`
 * `girdi_yolu:"bildirim"` taşıyabilir ve bu bağlantıya `bildirim` kökenli kayıt ve geçmiş olduğu gibi
 * gider. İlan etmiyorsa (eski servis ya da istemci istemedi) telefon bildirim yolunu hiç kullanmaz
 * (`ajandaBildirimKipi` → `fis`) ve servis o bağlantıya `bildirim` kökenini eski bir köke uyarlar
 * (`ajandaAsagiYetenege`). Yetenek eklemek sürüm artışı değildir.
 */
export const AJANDA_BILDIRIM_YETENEGI = "bildirim_yolu";

/**
 * Bildirim yolunun dar kalıbı. Kayıt yalnız bunları taşıyabilir: `tur` `randevu`, `baslik`, `zaman`
 * (`an`), `hatirlatmalar` (yalnız `once`), `aciklama` (yalnız şablon). Öteki her alan (`tekrar`, v3
 * alanları: `simge`, `bolge`, `bolge_konumu`, `varis`, `baglantilar`, `ekler`) yasaktır.
 */
export const AJANDA_BILDIRIM_SINIRLARI = {
  /** Başlık, UTF-16 birimi (genel sınır 200). */
  BASLIK: 120,
  /** Açıklama, UTF-16 birimi; tek satır (sekme ve satır sonu yok), şablonla başlar. */
  ACIKLAMA: 200,
  /** Zamanın `ifade`'si, UTF-16 birimi: iletideki zaman ifadesinin kendisi (tasarım §4.8). */
  IFADE: 40,
  HATIRLATMA_ADET: 3,
} as const;

/** Açıklamanın zorunlu öneki: "Bildirimden eklendi · {uygulama} · {konuşma} · {ileti saati}". */
export const AJANDA_BILDIRIM_ACIKLAMA_ONEKI = "Bildirimden eklendi · ";

/**
 * Tekilleştirme kapsamı (`ajandaTekilAnahtari` `kapsam`): bütün cihazların bildirim eklemeleri tek kapsam.
 * Aynı tür, başlık ve zaman çekirdeğiyle daha önce bildirimden doğmuş her kayıt (açık, bitmiş, iptal ya
 * da silinmiş) yeni eklemeyi engeller (`ajandaTekilKarari`, emir olmayan otomasyon kolu).
 */
export const AJANDA_BILDIRIM_TEKIL_KAPSAMI = "bildirim";

/**
 * Eşi olan bildirim eklemesinin reddi: `islem_sonucu{ok:false, code:"tutarsiz_kayit", kural}` (`kural`
 * açık kümedir; v2'ye uyarlamada düşer). Kayıt yazılmaz; uygulama iyimser kaydı geri alır.
 */
export const AJANDA_BILDIRIM_ES_KURALI = "bildirim_esi";

/**
 * Yetenek bilmeyen bağlantıda `bildirim` kökeninin uyarlandığı `oturum_id` işareti: `{yol:"arka_plan",
 * tur_kokeni:"sentetik", oturum_id:"bildirim"}` (eski istemci "otomatik" gösterir; kullanıcı yazdı demez,
 * asistan yazdı demez). Gerçek bir oturum değildir.
 */
export const AJANDA_BILDIRIM_ESKI_OTURUMU = "bildirim";

/** Bildirim eklemesinin denetlenen alanları (şemadan geçmiş `ekle` gövdesi). */
export type AjandaBildirimGirdisi = {
  tur: string;
  baslik: string;
  aciklama?: string | undefined;
  zaman?: { kesinlik: string; ifade?: string | undefined } | undefined;
  hatirlatmalar: readonly { tur: string }[];
  tekrar?: unknown;
  simge?: unknown;
  bolge?: unknown;
  bolge_konumu?: unknown;
  varis?: unknown;
  baglantilar?: unknown;
  ekler?: unknown;
};

/** Bozulan kural: alan yolu ve neden (vektörde `yol`). */
export type AjandaBildirimIhlali = { yol: string; neden: string };

const YASAK_ALANLAR = ["tekrar", "simge", "bolge", "bolge_konumu", "varis", "baglantilar", "ekler"] as const;


/**
 * Bildirim eklemesinin dar kalıbı (`AJANDA_BILDIRIM_SINIRLARI`). Boş liste geçerlidir. Sıra sabittir
 * (vektör ilk ihlalin yolunu da sınar): tür, başlık, zaman, hatırlatmalar, açıklama, yasak alanlar.
 * Şema `ekle`'de `girdi_yolu:"bildirim"` iken bunu uygular: servis ve uygulama aynı gövdeyi reddeder.
 */
export function ajandaBildirimIhlalleri(g: AjandaBildirimGirdisi): AjandaBildirimIhlali[] {
  const l: AjandaBildirimIhlali[] = [];
  if (g.tur !== "randevu") l.push({ yol: "tur", neden: "bildirim kaydı randevudur" });
  if (g.baslik.length > AJANDA_BILDIRIM_SINIRLARI.BASLIK) l.push({ yol: "baslik", neden: "bildirim başlığı çok uzun" });
  if (g.zaman === undefined) {
    l.push({ yol: "zaman", neden: "bildirim kaydı zamanlıdır" });
  } else if (g.zaman.kesinlik !== "an") {
    l.push({ yol: "zaman", neden: "bildirim kaydının zamanı an'dır" });
  } else if (g.zaman.ifade !== undefined && g.zaman.ifade.length > AJANDA_BILDIRIM_SINIRLARI.IFADE) {
    l.push({ yol: "zaman.ifade", neden: "bildirim zaman ifadesi çok uzun" });
  }
  if (g.hatirlatmalar.length > AJANDA_BILDIRIM_SINIRLARI.HATIRLATMA_ADET) {
    l.push({ yol: "hatirlatmalar", neden: "bildirim hatırlatması çok" });
  } else if (g.hatirlatmalar.some((h) => h.tur !== "once")) {
    l.push({ yol: "hatirlatmalar", neden: "bildirim hatırlatması yalnız önce" });
  }
  if (g.aciklama !== undefined) {
    const a = g.aciklama;
    if (!a.startsWith(AJANDA_BILDIRIM_ACIKLAMA_ONEKI) || /[\t\n\r]/.test(a) || a.length > AJANDA_BILDIRIM_SINIRLARI.ACIKLAMA) {
      l.push({ yol: "aciklama", neden: "bildirim açıklaması şablon dışı" });
    }
  }
  for (const a of YASAK_ALANLAR) {
    if (g[a] !== undefined) l.push({ yol: a, neden: "bildirim yolunda yasak alan" });
  }
  return l;
}

/** Telefonun bağlantı hali (kip): yerel kipte yazar telefondur; bağlı kipte servisin ilanına bakılır. */
export type AjandaBildirimBaglami = { kip: "yerel" } | { kip: "bagli"; yetenekler: readonly string[] | null };

/**
 * Bildirimden tanınan kesin plan ne olur: `ekle` (onaylı kayıt) ya da `fis` (öneri; kullanıcının onayına
 * sunulur, kayıt doğmaz). Yerel kipte hep `ekle`. Bağlı kipte yalnız son `welcome.yetenekler`
 * `bildirim_yolu` içeriyorsa `ekle`; yetenek yoksa (eski servis) ya da henüz bilinmiyorsa (`null`: bu
 * kurulumda hiç `welcome` alınmadı) `fis`. Kuyruktaki bildirim eklemesi de yollanmadan önce bununla
 * denetlenir: servis yeteneği artık ilan etmiyorsa işlem yollanmaz, fişe döner (reddedilen ya da sessizce
 * düşen kayıt olmaz).
 */
export function ajandaBildirimKipi(b: AjandaBildirimBaglami): "ekle" | "fis" {
  if (b.kip === "yerel") return "ekle";
  return b.yetenekler !== null && b.yetenekler.includes(AJANDA_BILDIRIM_YETENEGI) ? "ekle" : "fis";
}
