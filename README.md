# Görüntü İşleme ile Madeni Para Sayımı

Telefon kamerasıyla masaya atılmış Türk madeni paralarını gerçek zamanlı tanıyan, sayan ve toplam tutarı hesaplayan Android uygulaması.

Ekranda örneğin şöyle görünür: **8 para · toplam 3,75 TL** (3 × 1 TL, 1 × 50 kr, ...)

## Yöntem

1. **Veri:** Çoğunda 5-15 karışık para olan üç açık veri seti birleştirilir (yaklaşık 2.800 fotoğraf, 23.600 etiketli para). 5 TL madeni para örneği çok az olduğu için bu sınıf henüz güvenilir değil.
2. **Model:** YOLOv8n nesne tespiti, Google Colab'da eğitilir.
3. **Mobil:** Model TFLite'a çevrilir; Android'de CameraX ile alınan her kare letterbox ile 640×640'a getirilir, model çalıştırılır, NMS uygulanır, küçük paraların türü çap farklarıyla düzeltilir (5 ve 10 kuruş, 1 TL'ye oranla) ve tespit edilen paraların değerleri toplanır.

## Sonuç

Modelin eğitimde görmediği 280 fotoğrafta (2.583 para):

- mAP@50: 0,979
- Para adedi doğru: 251/280 fotoğraf (%90)
- Toplam tutar tam doğru: 179/280 fotoğraf (%64, çap düzeltmesiyle), ortalama hata 0,09 TL

Bu sayılar küçültülmemiş model içindir. Telefondaki int8 model daha hızlıdır, aynı ölçümde tek karede 173/280 verir.

Hataların çoğu portreli yüzü üstte duran 5, 10 ve 25 kuruşlardadır, çünkü bu yüzler neredeyse aynıdır. Ayrıntılar `rapor/RAPOR.md` içinde.

## Klasörler

| Klasör | İçerik |
|---|---|
| `notebooks/` | Colab eğitim notebook'u: veri birleştirme, eğitim, test, TFLite export |
| `android/` | Kotlin + CameraX + TensorFlow Lite uygulaması |
| `rapor/` | Proje raporu |

## Çalıştırma

### 1. Modeli eğit

1. `notebooks/madeni_para_yolo_egitim.ipynb` dosyasını [Colab](https://colab.research.google.com)'da aç ("Dosya > Not defteri yükle").
2. Çalışma zamanını **T4 GPU** yap.
3. "Tümünü çalıştır"a bas ve Google Drive iznini ver.
4. Drive'daki `madeni_para_model_v2` klasöründen `best.tflite` ve `values.txt` dosyalarını al.


### 2. Uygulamayı çalıştır

1. `best.tflite` ve `values.txt` dosyalarını `android/app/src/main/assets/` klasörüne koy.
2. Android Studio'da **File > Open** ile `android` klasörünü aç, Gradle sync'in bitmesini bekle. JDK hatası çıkarsa Settings > Build Tools > Gradle bölümünde Gradle JDK olarak 17 seç.
3. Telefonu USB ile bağla (Geliştirici seçenekleri > USB hata ayıklama açık olmalı) ve ▶ Run'a bas.

## Kaynaklar

- Ultralytics YOLOv8: https://docs.ultralytics.com
- Veri: https://github.com/velicankurt/CoinDetectionProject
- Veri: https://github.com/beytullahagitakgun/yoloV5madenipara
- Veri (5 TL dahil): https://github.com/alp-cihan/coin-classifier
- İlk sürümde kullanılan veri, turkish_currency_rf (CC BY 4.0): https://universe.roboflow.com/eda-nur-hqwbu/turkish_currency_rf
