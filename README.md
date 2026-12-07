# Sağlık Takip (Android)

İlaç hatırlatma ve tansiyon takibini tek uygulamada toplayan kişisel sağlık defteri.
(Eski adı: Tansiyon Takip. Paket adı aynı kaldığı için eski kayıtlar korunur.)

## İlaç modülü
- İlaç adı, her seferde kaç tane alınacağı ve günde birden fazla saat girilebilir
- Aynı saatteki ilaçlar için **tek bildirim**; farklı saatler için ayrı bildirim
- Bildirimde **Aldım** ve **10 dk ertele** butonları
- **Bugün** sekmesi: alınanlar, bekleyenler, eksikler (saatinden 60 dk sonra alınmayan = kaçırıldı)
- **Haftalık not**: son 7 günde kaç gün / kaç doz kaçırıldı, önceki haftaya göre karşılaştırma

## Tansiyon modülü
- Büyük/küçük tansiyon, nabız, not; tarih ve saat seçilebilir
- Ortalamalar: son 1 gün, 1 hafta, 1 ay, 1 yıl, tümü
- Değişimler: son ölçüm / dün / önceki 7 gün / önceki 30 güne göre düşüş-yükseliş
- Seçilen döneme göre grafik (büyük, küçük, nabız)
- Sabah/akşam ölçüm hatırlatması, doktorla paylaşma

## Ayarlar
- Gündüz / gece / sistem teması, 6 renk teması (+ Android 12+ duvar kâğıdı renkleri)
- Hatırlatmalar ve izinler, pil optimizasyonu kısayolu
- Google Drive yedekleme (2.1'de açılacak)
- Sürüm notları ve Hakkında

Telefon yeniden başlasa da tüm hatırlatmalar kendiliğinden yeniden kurulur.

## Derleme
Her push'ta GitHub Actions debug APK üretir (Actions → son çalıştırma → `TansiyonTakip-apk`).
