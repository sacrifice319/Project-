# Ekolayzır

Root gerektirmeyen, **tüm sistem sesine** uygulanan Android ekolayzırı (Android 9+).

GitHub'daki açık kaynak ekolayzır projelerinin en iyi fikirlerini bir araya getirir.
Kod sıfırdan yazıldı; bu projelerden kod kopyalanmadı:

| Fikir | Nereden |
|---|---|
| Android'in `DynamicsProcessing` efektiyle root'suz, tüm sistemde EQ; 31 dar bantla pürüzsüz eğri | Equalizer314 |
| AutoEq kulaklık düzeltme profilleri (GraphicEQ ve ParametricEQ) | RootlessJamesDSP |
| Kırpılmayı önleyen otomatik ön kazanç ve sınırlayıcı (limiter) | RootlessJamesDSP / JamesDSP |
| 10 bant, bas/tiz, hazır ön ayarlar | FPlay, Felicity ve klasik ekolayzırlar |
| Müzik uygulamalarının ses oturumlarına bağlanma (yedek mod) | Wavelet / Equalizer314 |

## Özellikler
- Sürüklenebilir frekans grafiği (10 bant, ±12 dB, 0,5 dB adım)
- Bas ve tiz rafları, 15 hazır ön ayar, kendi ön ayarlarını kaydetme/silme
- AutoEq: autoeq.app'te kulaklığını seç, **GraphicEQ** ya da **ParametricEQ** metnini yapıştır
- Otomatik ön kazanç (yükseltirken cızırtı olmasın) ve sınırlayıcı
- Hızlı ayarlar kutucuğu, bildirimden kapatma, telefon açılınca otomatik başlama
- Müzik uygulamalarındaki "Ekolayzır" düğmesinden açılabilir

## Kurulum
1. [Sürümler (Releases)](https://github.com/sacrifice319/Project-/releases) sayfasından en yeni `Ekolayzir.apk` dosyasını telefona indir.
2. Dosyayı aç; "Bilinmeyen kaynaklardan yüklemeye" izin ver.
3. Uygulamayı aç, sağ üstteki anahtarla ekolayzırı aç. Bildirim izni istenirse ver
   (servis, arka planda kapanmasın diye kalıcı bir bildirim gösterir).
4. İstersen bildirim panelini düzenleyip "Ekolayzır" kutucuğunu ekle.

## Sorun giderme
- **"Bu cihaz tüm sistem ekolayzırına izin vermedi"**: Bazı üreticiler oturum 0'a efekt
  bağlamayı engeller. "Uygulama modu"nu aç; o zaman ekolayzır desteği bildiren müzik
  uygulamalarında (ör. birçok yerel müzik çalar) çalışır.
- **"Başka bir ses uygulaması kontrolü aldı"**: Wavelet, RootlessJamesDSP, Equalizer314 veya
  üreticinin kendi ses efektleri (Dolby, Dirac vb.) aynı anda açıksa birini kapat.
- **Ses fazla kısık**: Otomatik ön kazanç, en çok yükselttiğin bant kadar sesi önden kısar;
  bu cızırtıyı önler. İstersen kapatıp ön kazancı elle ayarla (sınırlayıcıyı açık tut).

## Derleme
GitHub Actions her `ekolayzir/` değişikliğinde APK'yı derler ve Releases'e ekler
(`.github/workflows/ekolayzir-apk.yml`). Yerelde Android SDK ile:

```
cd ekolayzir
gradle assembleRelease   # çıktı: app/build/outputs/apk/release/app-release.apk
```

APK, depodaki `app/ekolayzir-sideload.jks` anahtarıyla imzalanır; böylece yeni sürümler
eskisinin üzerine kurulur. Bu anahtar herkese açıktır, Play Store için kullanma.
