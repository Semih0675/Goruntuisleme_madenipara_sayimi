# Proje Raporu: Görüntü İşleme ile Madeni Para Sayımı

> Taslak. Eğitim sonuçları geldikçe doldurulacak.

## 1. Giriş ve problem tanımı
## 2. İlgili çalışmalar
## 3. Veri seti
- Kaynak: Roboflow, turkish_currency_rf (CC BY 4.0)
- Banknot sınıfları ve hiç madeni para içermeyen 999 görüntü çıkarıldı, geriye 511 görüntü kaldı (459 eğitim, 32 doğrulama, 20 test)

| Sınıf | Eğitim | Doğrulama | Test |
|---|---|---|---|
| 5 kr | 138 | 8 | 3 |
| 10 kr | 75 | 5 | 2 |
| 25 kr | 99 | 7 | 6 |
| 50 kr | 114 | 9 | 6 |
| 1 TL | 108 | 10 | 8 |

(Sayılar etiketlenmiş para adedidir.)

- Görüntülerin çoğunda tek para var. Kendi çektiğimiz, çok paralı fotoğraflar henüz eklenmedi.
- 5 TL madeni para veri setinde yok.
## 4. Ön işleme ve veri artırma
- Letterbox yeniden boyutlandırma, normalizasyon
- Augmentation: renk/parlaklık (HSV), 0-180° döndürme, ölçek, mosaic; yatay/dikey çevirme neden kapalı
## 5. Model ve eğitim
- YOLOv8n, 3,13 milyon parametre, COCO ön eğitimli ağırlıklardan başlatıldı
- 100 epoch, 640×640 giriş, batch 16, Google Colab Tesla T4

![Eğitim eğrileri](gorseller/egitim_egrileri.png)
## 6. Sonuçlar
Test seti (20 görüntü, 25 para):

| mAP@50 | mAP@50-95 | Precision | Recall |
|---|---|---|---|
| 0,917 | 0,766 | 0,894 | 0,835 |

| Sınıf | mAP@50 | mAP@50-95 |
|---|---|---|
| 5 kr | 1,000 | 0,866 |
| 10 kr | 0,646 | 0,582 |
| 25 kr | 0,952 | 0,787 |
| 50 kr | 1,000 | 0,771 |
| 1 TL | 0,986 | 0,824 |

Test seti çok küçük (örneğin 10 kr için yalnızca 2 para), bu yüzden sınıf bazındaki değerler kaba birer göstergedir.

![Confusion matrix](gorseller/confusion_matrix.png)
![PR eğrisi](gorseller/pr_egrisi.png)
## 7. Mobil uygulama
- CameraX → letterbox → TFLite → NMS → toplam
- Telefonda FPS ve çıkarım süresi
## 8. Hata analizi
- Test setindeki sınıf karışıklıklarının hepsi 25 kr yönünde: 2 adet 10 kr'nin 1'i, 3 adet 5 kr'nin 1'i ve 8 adet 1 TL'nin 1'i 25 kr olarak tahmin edildi
- Üst üste binen paralar ve yansıma: kendi fotoğraflarımızla denenecek
## 9. Sonuç ve gelecek çalışmalar
## Kaynakça
