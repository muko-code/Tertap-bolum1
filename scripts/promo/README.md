# Tertap tanıtım videosu

GitHub'da [Tertap tanıtım videosu](https://github.com/muko-code/Tertap-bolum1/actions/workflows/promo-video.yml) iş akışını açın. **Run workflow** menüsünden bu dosyaları içeren dalı seçip çalıştırın. İş bitince **Artifacts** bölümünden **tertap-tanitim** arşivini indirin.

Arşivdeki `tertap-tanitim.mp4` sessiz, 1920 × 1080 piksel, 30 FPS hızında bir H.264 videosudur. FFprobe 60 saniyeyi ve çözülen 1800 kareyi doğruladıktan sonra dosya yüklenir.

## Animasyon ve zamanlama

`scene.js` içindeki `window.renderFrame(frameIndex)` fonksiyonu 0 ile 1799 arasında bir tam sayı alır. Her çağrıda Canvas sıfırlanır ve sahne, kare numarasının 30'a bölünmesiyle bulunan zamana göre çizilir. Önceki kareye veya tarayıcının saatine ihtiyaç duyulmaz. Playwright yazı tipleri ve logo yüklendikten sonra kareleri PNG olarak FFmpeg'e aktarır.

| Kareler | Hareket |
| --- | --- |
| 0–209 | Sözcükler merkeze toplanır. Mat siyah daire büyüyerek ekranı kaplar. |
| 210–449 | Beyaz logo geometrik maskelerle açılır. Dikey şeritler açılır. |
| 450–779 | Raf ve kitap katmanları iç içe açılır. İki kanat ortadan açılıp sola katlanır. |
| 780–1079 | Yazılar maskelerin içinden yükselip ince bir çizgiye sıkışır. |
| 1080–1349 | Arama metni iki yönden girer ve üç panele ayrılır. |
| 1350–1619 | Üç belge yığını sırayla yükselir. Kenarlar hizalanır ve siyah bir daireye dönüşür. |
| 1620–1799 | Son mesaj yükselir. Logo, marka adı ve mağaza metni yerleşir. |

## Görsel dil

- `art.js` içindeki renkler uygulamanın `CommandGuideSheet`, `Library` ve `WriterBar` bileşenlerinden gelir. Siyah zemin, koyu gri katmanlar ve sıcak açık gri metin kullanılır. Pirinç rengi yalnızca noktalarda, ayırıcılarda ve dairenin kenarında görünür.
- `scene.js` düz köşeli yüzeyleri 8 piksel temel aralıkla yerleştirir. 2 piksel çizgiler katmanları ayırır. Raflar aynı köşeden içeri doğru açılır. Belge katmanlarının köşeleri yalnızca daireye geçerken yuvarlanır.
- Recursive yazı ailesinin aynı değişken font dosyaları iki farklı genişlik ayarıyla yüklenir. Kitap metnini çağrıştıran başlıklar orantılı, raf ve açıklama metinleri eş aralıklıdır. Türkçe için Latin ve genişletilmiş Latin kümeleri birlikte yüklenir.
- `assets/tertap.png` uygulamanın şeffaf simgesidir. Girişte ve finalde üç geometrik maske bu simgeyi açar.

## Yerel doğrulama

Node.js 24, FFmpeg ve FFprobe kurulu bir sistemde depo kökünden çalıştırın.

```sh
cd scripts/promo
npm ci
npx playwright install --with-deps --only-shell chromium
npm run render
```

Sistemdeki bir Chromium kurulumunu kullanmak için tarayıcı kurulum adımını atlayıp `CHROMIUM_PATH=/usr/bin/chromium npm run render` komutunu çalıştırabilirsiniz.
