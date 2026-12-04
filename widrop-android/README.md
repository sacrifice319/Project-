# WiDrop — Android ↔ iPhone dosya paylaşımı

Android telefonu, aynı Wi-Fi ağındaki iPhone (ve her tarayıcı) ile dosya ve metin
paylaşabilen küçük bir sunucuya çevirir. **iPhone'a uygulama kurmak gerekmez**: iPhone
kamerasıyla QR kodu okutmak yeterli, her şey Safari'de çalışır.

Hazır APK: [`../apk/WiDrop-1.0.apk`](../apk/WiDrop-1.0.apk) (Android 7.0 ve üzeri)

## Neler yapar
- **iPhone → Android:** Safari'den foto/video/dosya seçip gönderin. Dosyalar Android'de
  `İndirilenler/WiDrop` klasörüne kaydedilir.
- **Android → iPhone:** Uygulamada "Dosya seç" veya herhangi bir uygulamadaki **Paylaş → WiDrop**
  ile dosya ekleyin; iPhone'daki sayfada "İndir" / "Aç" ile alın (Dosyalar veya Fotoğraflar'a kaydedin).
- **Mesaj / pano:** İki yönlü metin ve bağlantı gönderme, tek dokunuşla kopyalama.
- Bilgisayarlar (Mac/Windows) ve diğer Android'ler de aynı adresle bağlanabilir.

## Kullanım
1. APK'yı Android telefona yükleyin (Ayarlar'dan "bilinmeyen kaynaklar"a izin verin).
2. Uygulamayı açın; bildirim izni isterse verin.
3. iPhone'u aynı Wi-Fi'ye bağlayın — Wi-Fi yoksa Android'de **hotspot** açıp iPhone'u ona bağlayın.
4. iPhone kamerasıyla ekrandaki QR kodu okutun, açılan sayfayı kullanın.

## Güvenlik
- Bağlantı adresinde rastgele bir erişim anahtarı (`?k=...`) bulunur; QR'ı görmeyen kişiler
  aynı ağda olsa bile erişemez.
- Trafik yerel ağda şifresiz HTTP'dir; kamuya açık Wi-Fi'lerde hotspot kullanmanız önerilir.
- Paylaşımı uygulamadan veya bildirimdeki **Durdur** ile kapatabilirsiniz.

## Neden "gerçek AirDrop" değil?
AirDrop, Apple'ın kapalı AWDL kablosuz protokolünü kullanır ve normal Android telefonlar bu
donanım/yazılım katmanına erişemez; bu yüzden hiçbir sıradan Android uygulaması iPhone'un
AirDrop menüsünde görünemez. WiDrop aynı işi standart Wi-Fi + tarayıcı üzerinden yapar.

## Derleme
```bash
# Android SDK (platform 34, build-tools 34) gerekir; local.properties içine sdk.dir yazın
./gradlew assembleDebug        # APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # sunucu testleri (Robolectric)
```

Yapı: `HttpServer.java` (bağımlılıksız HTTP sunucusu), `ServerService.java` (ön plan servisi),
`MainActivity.java` (arayüz, QR), `FileSaver.java` (kaydetme), `assets/index.html` (iPhone sayfası).
