# Tertap

**Tertap**, Android için dikkat dağıtmayan, klavye odaklı ve tamamen çevrimdışı çalışan bir roman ve öykü yazma uygulamasıdır. Türkçe ve Amerikan İngilizcesi için çevrimdışı tireleme sunar, satırları Knuth–Plass algoritmasıyla düzenler. Kitabınızı canlı A5 önizlemesinde karşılıklı sayfalar için aynalanmış kenar boşluklarıyla düzenleyebilir, PDF, PNG, `.tertap` veya düz metin olarak dışa aktarabilirsiniz.

[![APK İndir](https://img.shields.io/badge/Android-APK%20İndir-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://github.com/muko-code/Tertap-bolum1/releases/latest/download/Tertap.apk) [Son sürüm ve sürüm notları](https://github.com/muko-code/Tertap-bolum1/releases/latest)

Android’de kurulum için “Bilinmeyen uygulamaları yükle” izni gerekebilir. Tertap tamamen çevrimdışı çalışır ve reklam içermez.

## Termux ile İlişkisi

Tertap, [Termux for Android](https://github.com/termux/termux-app) projesinin açık kaynaklı arayüzünden uyarlanmış, **GPL-3.0-only** lisanslı bir türevdir. **Tertap bir terminal uygulaması değildir.** Terminal emülatörü, kabuk (shell), `termux-shared`, yerel başlatma paketi (native bootstrap) veya `com.termux` kod bağımlılığı içermez. Yazma çekirdeği (`tertap-core`) Tertap için sıfırdan yazıldı.

| Termux'tan uyarlananlar | Tertap'a özgü olanlar |
| --- | --- |
| Ana ekran, sol çekmece ve oturum listesi düzeni | Yerel raflar, kitaplar, bölümler ve sayfalar |
| Extra Keys çubuğu fikri ve komut giriş alanı | Yazma kısayolları, komut ayrıştırıcı ve komut rehberi |
| Tema, stil, renk ve dokunma geri bildirimi kaynakları | Metin editörü, dizgi motoru, A5 önizlemesi ve dışa aktarma |

[NOTICE](NOTICE) dosyasında belirtilen dört yerleşim ile stil, tema ve renk dosyaları birlikte 428 satır XML tutar. Dört çizim kaynağı (`drawable`) da bu uyarlamanın parçasıdır. Android bildirimi, Gradle ve ProGuard yapılandırmalarının bazı bölümleri de Termux proje şablonundan gelir.

## Öne Çıkan Özellikler

- **İki dilde yazma.** Arayüz ve komut satırı (`~ $`) Türkçe ve Amerikan İngilizcesini destekler. Komut rehberini `rehber` veya `help` ile açabilirsiniz.
- **Çevrimdışı dizgi.** Türkçede `hyph-tr` kalıpları, TDK kuralları ve kesme işareti koruması kullanılır. Örneğin satır `Ankara'` ile biterse kesme işaretinden sonra fazladan tire eklenmez. Amerikan İngilizcesinde `hyph-en-us` kalıpları kullanılır. Knuth–Plass, satır sonlarını paragrafın tamamını dikkate alarak seçer.
- **Canlı A5 mizanpajı.** `a5` ile kitap sayfa ayarlarını, `a5 3` ile üçüncü A5 sayfasını açın. Kenar boşlukları ve satır aralığı kitap başına kaydedilir. **Ayna satırı** açıkken İÇ cilt payı tek sayfalarda solda, çift sayfalarda sağda kalır. DIŞ boşluk karşı kenara geçer.
- **Dışa aktarma.** Kitabı A5 PDF veya düzenlenebilir `.tertap` dosyası olarak kaydedebilir, düz metin olarak paylaşabilirsiniz. Tek bir A5 sayfasını 300 DPI PNG olarak dışa aktarabilirsiniz. Ölçü kılavuzları yalnızca önizlemede görünür.
- **Beş gömülü yazı tipi.** Roboto Serif, Literata, Source Serif 4, Inter ve JetBrains Mono arasından seçim yapabilirsiniz. Roboto Serif ağırlık (`wght`), genişlik (`wdth`), optik boyut (`opsz`) ve çizgi kalınlığı (`GRAD`) için değişken eksenler sunar.
- **Yerel kitaplık ve kurtarma.** Raflar, kitaplar ve sayfalar cihazda tutulur. Tertap yeni kaydı geçici dosyaya yazar ve ana `.tertap` dosyasını atomik olarak değiştirir. Ana dosya bozulursa geçerli bir `.tertap.bak` yedeğinden kurtarma yapabilir.
- **Gizlilik.** Uygulama internet izni istemez, reklam göstermez ve hesap gerektirmez.

## Derleme ve Test

JDK 17 ve Android SDK Platform 36 (API 36) kurulu olmalıdır. Depo kökünde Gradle Wrapper ile hata ayıklama APK'sını derleyip birim testlerini çalıştırabilirsiniz.

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

## Geliştirme Süreci

Fikir, tasarım ve ürün yönlendirmesi geliştiriciye aittir. Kod, yapay zekâ araçlarının desteğiyle üretilir. [Sürekli entegrasyon iş akışı](.github/workflows/build-apk.yml) derlemeyi ve birim testlerini GitHub Actions üzerinde çalıştırarak değişiklikleri doğrular.

### Adı Nereden Geliyor?

**Tertap**, **Ter**mux'un “ter” hecesiyle ki**tap** sözcüğünün “tap” hecesinin birleşimidir.

[English overview](docs/en/index.md) · [Lisans](LICENSE.md) · [Atıflar](NOTICE) · [Güvenlik](SECURITY.md) · [Gizlilik politikası](https://muko-code.github.io/Tertap-bolum1/)
