# Zaman TV & Radyo

Android telefonlar ve Android TV / Mi Box için TV, radyo, film-dizi kaynakları ve dini içerik uygulaması.

## Sürüm
- **2.4.0** (versionCode 6)
- Paket: `com.cengiz718.vakittvpro`
- Minimum Android: 7.0 (API 24)
- Arayüz: Jetpack Compose
- Oynatıcı: AndroidX Media3 / ExoPlayer

## Modüller
- TV ve radyo: M3U/M3U8, JSON, repo.json ve Xtream kaynakları; yerel dosya içe aktarma
- Oynatıcı: tam ekran, kalite seçimi, altyazı izi aç/kapatma ve XMLTV EPG
- TV & Radyo: Türkçe ulusal TV, haber, spor, belgesel/kültür, dini yayınlar ve radyo kanalları kategorili; resmî yayın sayfaları uygulama içinde açılır
- Haberler: TRT Haber, Anadolu Ajansı, BBC Türkçe, DW Türkçe ve NTV çoklu RSS akışı; haberler uygulama içinde açılır
- Film & dizi kaynakları
- Dini bilgi kütüphanesi: akaid, siyer, tefsir, peygamberler, sahabiler, hadis ve ahlak
- Dini videolar: YouTube video ve kanal sayfaları uygulama içi mobil WebView oynatımında açılır
- Çocuk modülü: resmî TRT/Diyanet video kanalları, eğitici içerikler ve genişletilmiş mini yarışma
- Namaz vakitleri, kıble, ezan hatırlatması ve zikirmatik
- Harem Altın piyasa sayfası ve Adıyaman 5 günlük hava tahmini
- Kaynak, piyasa sayfası ve hava verileri için son yenileme tarih/saat bilgisi

## Veri güncelliği
- Hava tahmini Open-Meteo üzerinden alınır; ekrandaki saat uygulamanın başarılı veri alış zamanıdır.
- Altın/döviz ekranı Harem Altın'ın canlı web sayfasını uygulama içinde gösterir; saat sayfanın son yüklenme saatidir, fiyat sağlayıcısının kendi kotasyon zamanı değildir.
- Yayın listesi/EPG için son başarılı kaynak yükleme zamanı gösterilir.
- YouTube videoları yayın sahibinin gömme/oynatma izinlerine ve bağlantının erişilebilir olmasına bağlıdır.

## Derleme
GitHub Actions, her push ve pull request'te birim testlerini çalıştırır; başarılı olursa Debug APK ve imzasız Release APK üretip artefakt olarak yükler.

Yerel derleme:
```bash
gradle testDebugUnitTest
gradle assembleDebug
gradle assembleRelease
```

> Release APK imzalama için uygulama sahibine ait Android keystore gerekir. Debug APK test amaçlıdır.

## Güvenlik ve sınırlar
- Uygulama kendi VPN tünelini kurmaz. DNS tercihi Android'in sistem Özel DNS ayarları üzerinden yapılır.
- IPTV kaynaklarının yayın hakları ve erişilebilirliği kaynak sağlayıcıya bağlıdır. Yalnızca kullanma hakkınız olan yayın listelerini ekleyin.
- Üçüncü taraf YouTube ve web içerikleri uygulamanın kontrolü dışındadır.
