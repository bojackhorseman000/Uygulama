# Sade Launcher

AMOLED siyah, metin odaklı, özelleştirilebilir Android ana ekranı. Android 8.0+ (API 26), Kotlin / Jetpack Compose. İnternet izni, reklam, analiz servisi veya root gerekmez.

## Özellikler

- Ana ekranda favori uygulamalar ve canlı saat/tarih.
- Yukarı kaydırarak ya da Ara düğmesiyle açılan alfabetik uygulama menüsü; Türkçe sıralama, arama ve harf kısayolları.
- Uygulamaya uzun basarak favoriye ekleme, sıralama, adını değiştirme, gizleme ve sistem uygulama bilgisi.
- Arka plan/yazı rengi (HEX dahil), yazı tipi, kalınlığı, boyutu, aralık, hizalama, isteğe bağlı simgeler, saat boyutu/biçimi ve durum çubuğu.
- Gerçek Android widget desteği: Ayarlar > Widget ekle ve düzenle. Widget seçimi, sistem bağlama izni ve sağlayıcı yapılandırması; tam genişlik, yükseklik, favorilerin üstü/altı, kaldırma. Seçim ve boyut kalıcıdır.
- Ayarlar cihazda kalıcıdır. Varsayılan ana ekran seçimi sistemin onayıyla yapılır.

## Kurulum / derleme

GitHub Actions > Android APK > son başarılı çalıştırma > Artifacts > sade-launcher. ZIP içindeki app-release.apk dosyasını telefona aktar. Android'in ilgili kaynaktan uygulama yükleme iznini gerektiğinde aç. Uygulamada Ayarlar > Varsayılan ana ekran olarak seç.

Yerel derleme: Android Studio'da proje klasörünü aç, Gradle 8.9 ve JDK 17 kullan. Android SDK 35 gereklidir. Gradle kuruluysa:

```sh
gradle :app:testDebugUnitTest :app:assembleDebug
```

APK: app/build/outputs/apk/debug/app-debug.apk. Yerel debug APK geçici debug anahtarıyla imzalanır. Güncelleme uyumluluğu için GitHub Actions tarafından üretilen sabit imzalı release APK kullanılmalıdır. Gradle wrapper ikili dosyası henüz dahil değil; CI sabit Gradle sürümü kullanır.

## Kullanım

Ana ekranda boş alana uzun bas veya Ayarlar düğmesini kullan. Favori düzenlemek için uygulamaya uzun bas. Gizli uygulamalar Ayarlar bölümünden geri getirilebilir. Ana ekran tuşu ana sayfaya, geri tuşu menülerden ana ekrana döner. Başka bir launcher'a dönmek için Android Ayarlar > Uygulamalar > Varsayılan uygulamalar > Ana ekran.

## Kapsam

İlk sürüm yalnızca aktif Android kullanıcı profilindeki başlatılabilir uygulamaları listeler. İş profili, uygulama kullanım istatistikleri, zamanlanmış profiller, serbest sürükle-bırak yerleşim, serbest widget yerleşimi, duvar kâğıdı ve ayar yedekleme sonraki geliştirmelerdir. Gerçek cihaz davranışı ayrıca test edilmelidir.

## Sabit APK imzası

GitHub Actions, `SADE_SIGNING_SECRET` isimli repository secret içinden iki satır okur: PKCS12 parolası ve Base64 kodlu PKCS12 dosyası. Anahtar takma adı `sade-launcher` olmalıdır. Anahtarı, parolayı ve secret içeriğini hiçbir zaman kaynak koda ekleme. Aynı anahtarı tüm sürümlerde kullan ve güvenli çevrimdışı yedeğini sakla. Secret tanımlandıktan sonra Actions > Android APK > Run workflow ile main dalını derle. Önceki geçici debug imzalı sürümden sabit imzalı sürüme geçerken bir kez kaldırıp yeniden kurmak gerekir; yerel ayarlar silinebilir. Sonraki sürümlerde paket adı ve imza korunursa güncelleme mümkündür.

## v0.3.0

Ana ekran: daha hafif saat yazısı, kompakt arama düğmesi, saat hizalaması, yuvarlatılabilir widget köşeleri ve widget'ların saat ile favoriler arasında veya altta ayrı bölümlerde gösterilmesi. Ayarlar > Kaydırma kısayolları bölümünden sağa/sola kaydırma için uygulama, menü, ayarlar, widget yönetimi veya kapalı seçeneklerini seç. Varsayılan: sola uygulama menüsü, sağa ayarlar. Android sistem geri hareketini tetiklememek için ekran kenarından değil ortasından kaydır. Widget içindeki kaydırılabilir kontroller kendi hareketlerini yakalayabilir.
