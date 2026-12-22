# Görüntü İşleme ile Madeni Para Sayımı

Telefon kamerasıyla masaya atılmış Türk madeni paralarını gerçek zamanlı tanıyan, sayan ve toplam tutarı hesaplayan Android uygulaması.

Ekranda örneğin şöyle görünür: **8 para · toplam 3,75 TL** (3 × 1 TL, 1 × 50 kr, ...)

## Yöntem

1. **Veri:** Roboflow'daki [turkish_currency_rf](https://universe.roboflow.com/eda-nur-hqwbu/turkish_currency_rf) dataset'i (CC BY 4.0). Banknot sınıfları çıkarılır, kendi çektiğimiz fotoğraflar (5 TL madeni para dahil) eklenir.
2. **Model:** YOLOv8n nesne tespiti, Google Colab'da eğitilir.
3. **Mobil:** Model TFLite'a çevrilir; Android'de CameraX ile alınan her kare letterbox ile 640×640'a getirilir, model çalıştırılır, NMS uygulanır ve tespit edilen paraların değerleri toplanır.

## Klasörler

| Klasör | İçerik |
|---|---|
| `notebooks/` | Colab eğitim notebook'u: indirme, banknot silme, eğitim, test, TFLite export |
| `android/` | Kotlin + CameraX + TensorFlow Lite uygulaması |
| `rapor/` | Proje raporu |

## Çalıştırma

### 1. Modeli eğit

1. `notebooks/madeni_para_yolo_egitim.ipynb` dosyasını [Colab](https://colab.research.google.com)'da aç ("Dosya > Not defteri yükle").
2. Çalışma zamanını **T4 GPU** yap.
3. 2. hücreye Roboflow API key'ini yaz, hücreleri sırayla çalıştır.
4. En sonda inen `coin_model.zip` içinden `best_float16.tflite` ve `values.txt` dosyalarını al.

> API key'i notebook'a yazdıktan sonra notebook'u repoya geri koyma, ya da koymadan önce key'i sil.

### 2. Uygulamayı çalıştır

1. `best_float16.tflite` ve `values.txt` dosyalarını `android/app/src/main/assets/` klasörüne koy.
2. Android Studio'da **File > Open** ile `android` klasörünü aç, Gradle sync'in bitmesini bekle.
3. Telefonu USB ile bağla (Geliştirici seçenekleri > USB hata ayıklama açık olmalı) ve ▶ Run'a bas.

## Kaynaklar

- Ultralytics YOLOv8: https://docs.ultralytics.com
- turkish_currency_rf dataset'i (CC BY 4.0): https://universe.roboflow.com/eda-nur-hqwbu/turkish_currency_rf
- Benzer çalışma: https://github.com/ynsgkturk/CoinDetectionProject
