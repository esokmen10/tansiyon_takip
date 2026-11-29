# Tansiyon Takip (Android)

Sabah ve akşam hatırlatmalı tansiyon kayıt uygulaması.

## Özellikler
- Büyük/küçük tansiyon, nabız ve not ile kayıt (sabah/akşam otomatik etiketlenir)
- Her ölçüm renkli kategoriyle gösterilir (Normal, Yükselmiş, Evre 1, Evre 2, Çok yüksek, Düşük)
- Son 7 günün sabah ve akşam ortalaması
- Son 30 ölçümün grafiği (140/90 sınır çizgileriyle)
- Sabah ve akşam bildirimi: saatleri ayarlanabilir, ayrı ayrı açılıp kapatılabilir; telefon yeniden başlasa da devam eder
- Bildirime dokununca doğrudan ölçüm ekleme ekranı açılır
- Paylaş butonu: tüm ölçümleri tablo metni olarak WhatsApp/e-posta ile doktora gönderme
- Veriler yalnızca telefonda saklanır (internet izni yok)

## APK nasıl alınır

### Yol 1 – GitHub (bilgisayarda Android Studio gerekmez)
1. github.com'da yeni bir repo aç (Private olabilir).
2. "Add file → Upload files" ile bu klasörün İÇİNDEKİ her şeyi yükle (`.github` klasörü dahil).
3. Repo'da **Actions** sekmesine gir; "APK oluştur" işi ~5 dk içinde biter.
4. İşe tıkla → en altta **TansiyonTakip-apk** dosyasını indir, zip'ten `app-debug.apk` çıkar.
5. APK'yı telefona at ve aç ("bilinmeyen kaynaklara izin ver" demen gerekebilir).

### Yol 2 – Android Studio
Klasörü Android Studio'da aç → telefonu USB ile bağla → ▶ Run.

## Önemli
- İlk açılışta bildirim iznini ver.
- Xiaomi, Oppo, Huawei gibi telefonlarda bildirimler gecikirse: Ayarlar → Uygulamalar → Tansiyon Takip → Pil → "Kısıtlama yok" ve "Otomatik başlatma" açık olsun.
- Uygulama tıbbi cihaz değildir; değerlendirme için doktoruna danış.
