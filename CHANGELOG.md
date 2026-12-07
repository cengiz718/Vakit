# Değişiklik Günlüğü

## 2.4.0 — 2026-12-07
- Varsayılan canlı TV kaynağı yalnızca Türkçe kanallardan oluşacak şekilde sınırlandı; yabancı dildeki kanallar otomatik listeye alınmaz.
- Türkiye Gist listesindeki kanallar Türkçe kanal izin listesiyle filtrelenir; önceki genel/yedek M3U kaynakları varsayılanlardan çıkarıldı.
- Türkçe TV ve radyo kanalları eklendi; ulusal TV, haber, spor, belgesel/kültür, dini yayınlar ve radyo kategorilerine ayrıldı.
- M3U/JSON ile gelen kanal grupları da Türkçe kategorilere eşleştirildi.
- Doğrudan HLS akışı bulunmayan kanalların resmî yayın sayfaları uygulama içi WebView'da açılır; harici tarayıcıya atılmaz.
- TV/radyo ekranında hızlı kanal seçimi, oynatıcı kontrollerinin üstüne taşınarak mobilde kolay dokunulur hâle getirildi.
- Haberler TRT Haber, Anadolu Ajansı, BBC Türkçe, DW Türkçe ve NTV RSS kaynaklarından birleştirilen uygulama içi haber akışına dönüştürüldü.
- Haber başlıkları uygulama içi WebView'da açılır; dış tarayıcıya yönlendirme yapılmaz.
- YouTube videoları ve kanal sayfaları mobil YouTube arayüzüyle uygulama içi WebView'da açılacak şekilde düzeltildi.
- Çocuk modülündeki resmî video kanalları, eğitici içerikler ve mini yarışma genişletildi.
- Sürüm 2.4.0 / versionCode 6.

## 2.3.0 — 2026-12-07
- Ana menü Canlı, İçerik, Maneviyat ve Aile & Sistem gruplarına ayrıldı.
- Dini Bilgi alanına Dini Videolar bölümü eklendi.
- YouTube video bağlantıları uygulama içi WebView oynatıcısında açılacak şekilde düzenlendi.
- Harem Altın ekranına sayfanın son yüklenme tarih/saat bilgisi ve yenile düğmesi eklendi.
- Adıyaman hava tahmininde son başarılı veri alış zamanı gösterildi.
- Yayın kaynakları ve repo yüklemesinde son başarılı güncelleme zamanı gösterildi.
- Kullanılmayan eski çevrimdışı önbellek / yinelenen EPG ayrıştırıcısı kaldırıldı.
- İşlevsiz VPN servisi kaldırıldı; Android'in sistem Özel DNS ayarına dayalı yaklaşım korundu.
- README ve APK sürüm etiketleri 2.3.0 olarak güncellendi.

## 2.2.0
- Yerel M3U/M3U8/JSON içe aktarma ve EPG desteği.
- Namaz vakti, ezan hatırlatması ve dini içerik iyileştirmeleri.
