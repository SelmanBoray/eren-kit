/**
 * Kablo sözleşmesinin temel sürümü: `/cihaz`, köprü borusu, QR, eşleştirme (`pair_request`,
 * `pair_result`) ve kimlik imza metni (`eren-auth-v1`) bunu taşır. Kotlin tarafı bu değeri ve
 * aşağıdaki `SINIRLAR` bloğunu birebir kopyalar (`Sinirlar.kt`, `SozlesmeTest.kt`): değişmez.
 */
export const PROTOKOL_SURUMU = 1 as const;

/**
 * `/sohbet` kanalının sürümü: eşleştirme dışındaki bütün `/sohbet` mesajları bunu taşır.
 * Hangi türün hangi sürümde olduğu `sohbetSurumu` (sohbet.ts) ve README "Sürümleme"dedir.
 * 2: dilim 1 (geçmişi sil, servis bilgisi). 3: dilim 2 (çoklu sohbet, `sohbet_id`). 4: dilim 3 (kısayol: `input:"kisayol"`, `baglam`).
 * 5: plandan `kesin_yapilacaklar` ve `kesin_yapilmayacaklar` kalktı (`plan_proposed`, `plan_hash`).
 * `kurulum/kur.ts` bu satırı metin olarak okur: satır başında `export const SOHBET_SURUMU = <n>` kalmalı.
 */
export const SOHBET_SURUMU = 5 as const;

/** Karakter sınırları UTF-16 birimi, adet sınırları öğe sayısıdır. */
export const SINIRLAR = {
  OPAK_ID: 64,
  JETON_MIN: 32,
  JETON_MAX: 128,
  NONCE_MIN: 24,
  NONCE_MAX: 88,
  ACIK_ANAHTAR_MAX: 256,
  IMZA_MAX: 256,
  ESLESTIRME_KODU_MIN: 6,
  ESLESTIRME_KODU_MAX: 32,
  CIHAZ_ETIKETI: 64,
  HATA_DETAYI: 500,
  YOL_SAYISI: 8,
  YOL_UZUNLUGU: 128,

  KULLANICI_METNI: 32_000,
  ASISTAN_METNI: 256_000,
  DELTA_METNI: 16_000,
  SISTEM_NOTU: 1_000,

  PLAN_BASLIK: 120,
  PLAN_CWD: 1_024,
  /** Windows komut satırı sınırı olan 32.767 karakterin altında kalır. */
  GOREV_METNI: 20_000,
  PLAN_UYGULAMA_ADET: 16,
  IZINLI_METIN: 4_000,
  IZINLI_METIN_ADET: 16,
  KIRLI_KAYNAK_ADET: 32,

  RAPOR_MADDE: 1_000,
  RAPOR_MADDE_ADET: 64,
  RAPOR_DOSYA_YOLU: 512,
  RAPOR_DOSYA_ADET: 256,
  RAPOR_GOVDE: 64_000,

  SORU_METNI: 4_000,
  SECENEK_METNI: 200,
  SECENEK_ADET: 8,
  CEVAP_METNI: 8_000,

  PAKET_ADI: 255,
  UYGULAMA_ADI: 120,
  UYGULAMA_LISTESI_ADET: 2_000,
  ELEMENT_ROL: 64,
  ELEMENT_METIN: 2_000,
  /** Modele giden element satırında `ad` ve `deger` için kırpma sınırı (kablo sınırı ELEMENT_METIN). */
  ELEMENT_SATIR_METIN: 500,
  ELEMENT_ADET: 500,
  ELEMENT_SORGU: 200,
  ON_PLAN_BASLIK: 256,
  YAZILAN_METIN: 4_000,
  KOORDINAT_MAX: 20_000,
  TEKRAR_MAX: 10,
  KAYDIRMA_MAX: 20,
  BEKLEME_SANIYE_MAX: 30,
  EKRAN_BASE64: 8 * 1024 * 1024,
  BILDIRIM_BASLIK: 120,
  BILDIRIM_METIN: 500,

  PROJE_ADI: 120,
  PROJE_NOTU: 500,
  PROJE_ADET: 512,
  OTURUM_ADET: 256,
  DEVIR_OZETI: 32_000,
} as const;

/**
 * Yalnız `/sohbet` (`SOHBET_SURUMU`) alanlarının sınırları. `SINIRLAR`'a eklenmez: Kotlin o bloğun
 * anahtar kümesini birebir sınar, bu sınırlar Kotlin'e hiç ulaşmaz.
 */
export const SOHBET_SINIRLARI = {
  /** `server_status.servis.surum`: `surum.json` `sha`'sı, kurulumdaki sürüm adı deseniyle aynı. */
  SERVIS_SURUMU: 64,
  /** Sohbet adı (v3): tek satır, UTF-16 birimi. Telefonun ad girdisi `maxLength` ile aynı. */
  SOHBET_ADI: 60,
  /** Silinmemiş sohbet üst sınırı (v3), `ana` dahil. `server_status.sohbetler` en çok bu kadar öğe. */
  SOHBET_ADET: 8,
  /** Kısayol bağlamının uygulama adı (v4): 1-80 UTF-16 birimi, kontrol karakteri yok. */
  BAGLAM_ADI: 80,
  /** `usage_report.isler` en çok bu kadar öğe (en yeni işler). */
  TUKETIM_IS_ADET: 50,
  /** `welcome.yetenekler` en çok bu kadar jeton (servisin `?yetenek=` okuma sınırıyla aynı). */
  YETENEK_ADET: 16,
  /** Bir yetenek jetonunun en çok uzunluğu (`YETENEK_JETONU_DESENI`). */
  YETENEK_JETONU: 32,
} as const;

/**
 * Medya eki sınırları (yetenek `medya1`, `medya.ts`). `SINIRLAR`'a eklenmez: Kotlin o bloğun anahtar
 * kümesini birebir sınar, bu sınırlar Kotlin'e hiç ulaşmaz. Sürüm artmaz ama sınırı değiştirmek
 * jetonsuz değişiklik değildir: yeni jeton (`medya2`) ister (README "Sürümleme"). Bayt sınırları ham
 * dosya baytıdır (base64 değil).
 */
export const MEDYA_SINIRLARI = {
  /** Bir mesajdaki ek üst sınırı; en çok biri video. */
  EK_ADET: 4,
  /** Fotoğraf dosyası. Telefon küçültür; manipülatör düşerse özgün dosya bu sınırla gider. */
  FOTO_BAYT: 15 * 1024 * 1024,
  /** Video dosyası (Selman kararı, 2026-11-27). */
  VIDEO_BAYT: 250 * 1024 * 1024,
  /** Video süresi, ms: 5 dk (Selman kararı). Telefonun beyanı; PC `ffprobe` ile yeniden ölçer. */
  VIDEO_SURE_MS: 300_000,
  /** `media_chunk.veri`'nin çözülmüş en çok baytı. Base64'ü ~683 KiB, 2 MiB çerçevenin altında. */
  PARCA_BAYT: 512 * 1024,
  /** Cihaz başına bitmemiş (yükleniyor ya da kabul edilmiş ama mesaja bağlanmamış) kayıt. */
  BEKLEYEN_YUKLEME: 8,
  /** Telefonda fotoğraf küçültmesinin uzun kenarı, px. */
  FOTO_UZUN_KENAR: 1568,
  /** `genislik`/`yukseklik` üst sınırı, px. */
  BOYUT_KENAR: 20_000,
} as const;

/** Tek bir kablo çerçevesinin ayrıştırma öncesi üst sınırı. */
export const AZAMI_CERCEVE = {
  SOHBET: 2 * 1024 * 1024,
  CIHAZ: 10 * 1024 * 1024,
  KOPRU: 12 * 1024 * 1024,
} as const;

/**
 * `/ajanda` kanalının en yüksek sürümü (ajanda uygulaması ve eşleştirmesi; QR'ın kendi sürümü var:
 * `AJANDA_QR_SURUMU`). Öteki iki sabitten bağımsızdır: `/sohbet`, `/cihaz`, boru ve `eren-auth-v1`
 * baytları bundan etkilenmez; ajanda imza metninin öneki de (`eren-ajanda-auth-v1`) bu sayıdan türemez.
 * Kural README "Sürümleme" ile aynıdır: mesaj, alan, kapalı liste öğesi eklemek ya da sınır
 * değiştirmek artıştır.
 * 1: ilk dilim. 2: saatsiz gün kaydında gün hatırlatması ve `gun_bolumu`, `gece_teyidi_gerekli`
 * (`docs/AJANDA.md` "Sürüm 2"). 3: kayıtta `simge`, `bolge`, `bolge_konumu`, `varis`, `baglantilar`,
 * `ekler`; `hello`/`welcome` `yetenekler`; ek yedeği çerçeveleri (`ek_*`).
 */
export const AJANDA_SURUMU = 3 as const;

/**
 * Bir tarafın aynı anda konuştuğu `/ajanda` sürümleri: artan, bitişik, en büyüğü `AJANDA_SURUMU`. Her
 * sürüm o sürümün bütün çerçevelerinin kesin şeklidir; bağlantının sürümü ilk yukarı çerçeveyle
 * sabitlenir. Sürüm eklemek iki tarafta ayrı kodlayıcı yüküdür: yalnız müzakere için eklenmez.
 */
export const AJANDA_SURUMLERI = [2, 3] as const;
export type AjandaSurumNo = (typeof AJANDA_SURUMLERI)[number];

/**
 * Ajanda eşleştirme QR'ının sürümü. Kanal sürümünden bilerek ayrıdır ve dondurulmuştur (imza öneki
 * gibi): QR'ın şekli değişmedikçe artmaz, böylece yeni servisin QR'ını eski uygulama da okur.
 */
export const AJANDA_QR_SURUMU = 2 as const;

/**
 * Yalnız ajanda alanlarının sınırları (`docs/AJANDA.md`). `SINIRLAR`'a eklenmez (Kotlin o bloğun
 * anahtar kümesini sınar). Karakter sınırları UTF-16 birimi, adet sınırları öğe sayısıdır.
 */
export const AJANDA_SINIRLARI = {
  /** Başlık: tek satır. */
  BASLIK: 200,
  /** Açıklama: çok satırlı. */
  ACIKLAMA: 4_000,
  /** Kullanıcının zaman ifadesi, birebir ("yarın 3'te"). */
  ZAMAN_IFADESI: 120,
  /** Kaynak izindeki kısa alıntı: tek satır. */
  ALINTI: 280,
  /** IANA saat dilimi adı. */
  SAAT_DILIMI: 64,
  TEKIL_ANAHTAR: 128,
  HATIRLATMA_ADET: 8,
  /** `once` hatırlatmasının en uzak öne alınışı: 28 gün, dakika. */
  HATIRLATMA_ONCE_DK: 40_320,
  /** Randevu süresi üst sınırı: 7 gün, dakika. */
  SURE_DK: 10_080,
  /** `donem` zamanının en uzun hali, iki uç dahil gün. */
  DONEM_GUN: 366,
  TEKRAR_ARALIK: 99,
  TEKRAR_ADET: 999,
  /** Tekrar eden kaydın örnek başına durum satırı üst sınırı. */
  ORNEK_ADET: 500,
  YIL_MIN: 1900,
  YIL_MAX: 2199,
  /** Silinmiş (mezar taşı) dahil kayıt üst sınırı: servis yeni eklemeyi `kayit_siniri` ile reddeder. */
  KAYIT_ADET: 50_000,
  /** `ajanda_listele` en çok bu kadar kayıt döner; `en_fazla` verilmezse `LISTE_VARSAYILAN`. */
  LISTE_ADET: 50,
  LISTE_VARSAYILAN: 20,
  /** `ajanda_listele.ara`. */
  ARAMA: 100,
  /** `gecmis` çerçevesinin sayfa boyu. */
  GECMIS_SAYFA: 20,
  /** Modele giden liste metninde açıklamanın kırpıldığı uzunluk (kablo sınırı `ACIKLAMA`). */
  MODEL_ACIKLAMA: 300,
  /** Araç `dayanak`'ının turun mesaj anından (aynı yerel gün içinde) sapabileceği dakika. */
  DAYANAK_SAPMA_DK: 10,
  /**
   * Uygulama kuyruğundaki bir işlemin sonuçsuz deneme sınırı (geçici ret ya da sonucu gelmeden
   * kopma): sınıra varan işlem ret listesine geçer, arkasındakiler gider (`ajandaKuyrukKarari`).
   */
  ISLEM_DENEME: 5,
  /**
   * Kurulmuş ama teslim edilmemiş hatırlatmanın kaçırılan olarak gösterildiği geçmiş, dakika
   * (`kacirilanHatirlatmalar`); daha eskisi sessizce düşer.
   */
  KACIRILAN_PENCERE_DK: 360,
  /**
   * Gece aralığı (v2): mesaj anının yerel saati 00:00 ile bu kadar dakika sonrası (dahil değil, 04:00)
   * arasındaysa insan turundaki takvime bağlı araç çağrısı `dayanak.gece_teyidi` ister
   * (`geceTeyidiEksikMi`, `gece_teyidi_gerekli`).
   */
  GECE_ARALIGI_DK: 240,

  // v3 (genişleme kuralı 5: bu sınırlar büyütülmez)

  /** `simge` anahtarı, ASCII. */
  SIMGE: 32,
  /** `bolge` adı: tek satır. */
  BOLGE: 60,
  /** `bolge_konumu.yaricap_m`, metre, iki uç dahil. */
  BOLGE_YARICAP_MIN: 50,
  BOLGE_YARICAP_MAX: 1_000,
  KAYIT_BAGLANTI_ADET: 10,
  /** `baglantilar[].url`: yazdırılabilir ASCII (`ajandaUrlGecerliMi`). */
  BAGLANTI_URL: 2_000,
  /** `baglantilar[].baslik`: tek satır. */
  BAGLANTI_BASLIK: 120,
  /** Kayıt başına ek üstverisi. */
  EK_ADET: 8,
  /** Bir ekin (küçültülmüş dosyanın) bayt üst sınırı: 4 MiB. */
  EK_BAYT: 4 * 1024 * 1024,
  /** `ekler[].genislik`/`yukseklik`, piksel. */
  EK_KENAR: 65_535,
  /** `ekler[].mime`, ASCII. */
  EK_MIME: 127,
  /** `ek_parca.veri`'nin ham bayt üst sınırı (256 KiB; base64 hali `ajandaBase64Boyu(EK_PARCA)`). */
  EK_PARCA: 256 * 1024,
  /** İndirmede bir `ek_iste`'ye en çok bu kadar `ek_parca`, sonra `ek_durum`. */
  EK_PENCERE: 4,
  /** Servisin bütün eklere ayırdığı varsayılan alan (2 GiB). Kablo sınırı değildir, ayarla değişir (`kota_asildi`). */
  EK_TOPLAM_BAYT: 2 * 1024 * 1024 * 1024,
  /** Hiçbir silinmemiş kayıtta geçmeyen ekin servisteki dosyasının silindiği gün. Kablo sınırı değildir. */
  EK_SAKLAMA_GUN: 30,
  /** `yetenekler` listesi ve bir yetenek adı. */
  YETENEK_ADET: 32,
  YETENEK_ADI: 32,
} as const;

/**
 * `/vestiyer` (Turne, `docs/VESTIYER.md` §10): bir alıcının kutusunda aynı gönderenden teslim edilmemiş en çok zarf ve
 * bayt (zarfın JSON baytı). Alıcı başına sınırın (`VESTIYER_SINIRLARI.BEKLEYEN_*`, 2 000 / 32 MiB) içindedir: tek bir
 * eşleşmiş cihaz bir alıcının kutusunu tek başına dolduramaz. Servis uygular (`kota_asildi`).
 */
export const VESTIYER_GONDEREN_SINIRLARI = {
  ZARF: 1000,
  BAYT: 16 * 1024 * 1024,
} as const;

/** `/ajanda` çerçevesinin ve ajanda borusunun ayrıştırma öncesi üst sınırı (UTF-16 birimi). */
export const AJANDA_AZAMI_CERCEVE = {
  KANAL: 2 * 1024 * 1024,
  BORU: 4 * 1024 * 1024,
} as const;
