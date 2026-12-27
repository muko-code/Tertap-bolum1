# Tertap tanıtım videosu

GitHub'da [Tertap tanıtım videosu](https://github.com/muko-code/Tertap-bolum1/actions/workflows/promo-video.yml) iş akışını açın. **Run workflow** menüsünden bu dosyaları içeren dalı seçip çalıştırın. İş bitince **Artifacts** bölümünden **tertap-tanitim** arşivini indirin.

Arşivdeki `tertap-tanitim.mp4` sessiz, 1920 × 1080 piksel, 30 FPS hızında bir H.264 videosudur. FFprobe 60 saniyeyi ve çözülen 1800 kareyi doğruladıktan sonra dosya yüklenir.

## Düzenleme

- `scene.js` içindeki `cues` dizisinde her satırın başlangıç ve bitiş saniyesi, metni, dikey konumu ve yazı boyutu bulunur. Bitiş anı aralığa dahil değildir. Aynı anda biten satırlar ekranda birlikte kalır.
- `stage.html` yazı tiplerini ve CSS geçişlerini tanımlar. Playwright, her karede zamanı kare numarasından hesaplar. Canvas çıktısı PNG olarak doğrudan FFmpeg'e akar.

## Yerel doğrulama

Node.js 24, FFmpeg ve FFprobe kurulu bir sistemde depo kökünden çalıştırın.

```sh
cd scripts/promo
npm ci
npx playwright install --with-deps --only-shell chromium
npm run render
```

Sistemdeki bir Chromium kurulumunu kullanmak için tarayıcı kurulum adımını atlayıp `CHROMIUM_PATH=/usr/bin/chromium npm run render` komutunu çalıştırabilirsiniz.
