# Proje Raporu: Görüntü İşleme ile Madeni Para Sayımı

> Taslak. Eğitim sonuçları geldikçe doldurulacak.

## 1. Giriş ve problem tanımı
## 2. İlgili çalışmalar
## 3. Veri seti
- Kaynaklar, lisans, sınıf dağılımı (notebook'taki tablo)
- Kendi çektiğimiz fotoğraflar
## 4. Ön işleme ve veri artırma
- Letterbox yeniden boyutlandırma, normalizasyon
- Augmentation: renk/parlaklık (HSV), 0-180° döndürme, ölçek, mosaic; yatay/dikey çevirme neden kapalı
## 5. Model ve eğitim
- YOLOv8n mimarisi, hiperparametreler
## 6. Sonuçlar
- mAP@50, mAP@50-95, precision, recall
- Sınıf bazında sonuçlar, confusion matrix, PR eğrisi
## 7. Mobil uygulama
- CameraX → letterbox → TFLite → NMS → toplam
- Telefonda FPS ve çıkarım süresi
## 8. Hata analizi
- Karışan sınıflar (5 kr / 10 kr), üst üste binen paralar, yansıma
## 9. Sonuç ve gelecek çalışmalar
## Kaynakça
