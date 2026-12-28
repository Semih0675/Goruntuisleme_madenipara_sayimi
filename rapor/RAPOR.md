# Proje Raporu: Görüntü İşleme ile Madeni Para Sayımı

## 1. Giriş ve problem tanımı

Bu projede, masaya rastgele atılmış 10-15 Türk madeni parasını telefon kamerasıyla gerçek zamanlı tanıyan, sayan ve toplam tutarı hesaplayan bir Android uygulaması geliştirildi. Tanınan paralar: 5, 10, 25 ve 50 kuruş, 1 TL ve 5 TL.

Problemi zorlaştıran noktalar:

- 5, 10 ve 25 kuruş renk ve desen olarak birbirine çok benzer. Aralarındaki boyut farkı da kameranın uzaklığı bilinmediği için tek başına kullanılamaz.
- Paralar her açıda durabilir, ön ya da arka yüzleri görünebilir ve birbirine değebilir.
- Metal yüzey ışığı yansıtır.
- Toplam tutarın doğru çıkması için karedeki **bütün** paraların doğru tanınması gerekir. Tek bir hata toplamı bozar.

## 2. Yöntem seçimi

Klasik yaklaşımda paralar Hough çember dönüşümüyle bulunur, sonra renk ve yarıçapa göre sınıflandırılır. Bu yöntem ışığa ve kamera uzaklığına çok bağlıdır. Bu yüzden konum ve sınıfı tek adımda bulan, telefonda çalışacak kadar küçük bir nesne tespit ağı olan **YOLOv8n** seçildi. Klasik yöntem bu projede denenmedi, karşılaştırma sonucu verilmiyor.

## 3. Veri seti

Üç açık veri seti birleştirildi. Fotoğrafların çoğunda aynı karede 5-16 karışık para vardır.

| Kaynak | Fotoğraf | Etiketli para |
|---|---|---|
| velicankurt/CoinDetectionProject | 1.547 | 14.767 |
| beytullahagitakgun/yoloV5madenipara | 1.224 | 8.603 |
| alp-cihan/coin-classifier (24 adet 5 TL içerir) | 25 | 247 |

Bu depolarda lisans belirtilmemiştir, bu nedenle fotoğraflar proje deposuna konmadı.

**Veri sızıntısını önleme:** İlk iki sette birbirinin kopyası ya da neredeyse aynısı olan yaklaşık 440 fotoğraf bulundu. Bunlar rastgele bölünseydi aynı sahne hem eğitimde hem testte yer alır, sonuç olduğundan iyi görünürdü. Fotoğraflar algısal hash (dHash, 16×16) ile gruplandı ve her grup bütünüyle tek bir bölüme kondu.

| Etiketli para | Eğitim | Doğrulama | Test |
|---|---|---|---|
| 5 kr | 3.198 | 392 | 391 |
| 10 kr | 3.446 | 469 | 499 |
| 25 kr | 4.507 | 578 | 668 |
| 50 kr | 3.413 | 544 | 485 |
| 1 TL | 3.859 | 597 | 538 |
| 5 TL | 20 | 2 | 2 |
| **Fotoğraf** | **2.237** | **279** | **280** |

## 4. Ön işleme ve veri artırma

- Uzun kenar en çok 1080 piksele küçültülür. Eğitimde ve uygulamada görüntü, oranı bozulmadan 640×640 kareye yerleştirilir (letterbox) ve 0-1 aralığına getirilir.
- Eğitim fotoğraflarının 90, 180 ya da 270 derece döndürülmüş birer kopyası eklendi (toplam 4.614 fotoğraf, 5 TL'li fotoğrafların 8'er kopyası var). Ara açılar kullanılmadı, çünkü döndürülen kutunun çevresine çizilen yeni kutu paradan büyük olur ve etiketi bozar.
- Eğitim sırasında renk ve parlaklık (HSV), ölçek ve mosaic artırma uygulandı.
- Yatay ve dikey aynalama kapalıdır, çünkü paranın üstündeki rakamlar ters döner.

## 5. Model ve eğitim

- YOLOv8n, 3,13 milyon parametre, COCO ağırlıklarından başlatıldı.
- 640×640 giriş, batch 16, Google Colab Tesla T4.
- En çok 60 epoch planlandı. Doğrulama sonucu 15 epoch boyunca iyileşmediği için eğitim 37. epoch'ta kendiliğinden durdu (yaklaşık 35 dakika). En iyi epoch'un ağırlıkları kullanıldı.

![Eğitim eğrileri](gorseller/egitim_egrileri.png)

## 6. Sonuçlar

Test setinde modelin eğitimde görmediği 280 fotoğraf ve 2.583 para vardır.

| mAP@50 | mAP@50-95 | Precision | Recall |
|---|---|---|---|
| 0,979 | 0,880 | 0,954 | 0,926 |

| Sınıf | Precision | Recall | mAP@50 | mAP@50-95 |
|---|---|---|---|---|
| 5 kr | 0,912 | 0,817 | 0,945 | 0,829 |
| 10 kr | 0,959 | 0,803 | 0,961 | 0,858 |
| 25 kr | 0,954 | 0,964 | 0,980 | 0,876 |
| 50 kr | 0,985 | 0,988 | 0,990 | 0,901 |
| 1 TL | 0,993 | 0,985 | 0,996 | 0,914 |
| 5 TL | 0,923 | 1,000 | 1,000 | 0,900 |

5 TL satırı yalnızca 2 paraya dayanır ve güvenilir değildir.

![Confusion matrix](gorseller/confusion_matrix.png)
![PR eğrisi](gorseller/pr_egrisi.png)

### Sayım ve toplam tutar

Uygulamanın asıl işi doğru adedi ve toplamı bulmaktır, bu yüzden mAP'in yanında bunlar da ölçüldü. Karşılaştırmadaki ilk model, çoğunda tek para olan 511 fotoğrafla eğitilmişti (turkish_currency_rf, 5 TL sınıfı yok). İki model de aynı 280 test fotoğrafında, 0,40 skor eşiğiyle çalıştırıldı.

| | İlk model | Son model |
|---|---|---|
| Bulunan para | %47,3 | %99,0 |
| Yeri ve türü doğru para | %26,1 | %93,8 |
| Para adedi doğru fotoğraf | 30/280 (%11) | 250/280 (%89) |
| Toplam tutarı tam doğru fotoğraf | 12/280 (%4) | 171/280 (%61) |
| Toplam tutarda ortalama hata | 1,64 TL | 0,11 TL |

Skor eşiği test setine bakılmadan, doğrulama setinde 0,20-0,60 arası denenerek seçildi. 0,30-0,40 arası en çok doğru toplamı verdi (179/279).

## 7. Mobil uygulama

Kotlin ile yazıldı. Her kamera karesinde şu adımlar çalışır:

1. CameraX son kareyi verir.
2. Kare letterbox ile 640×640'a getirilir.
3. TensorFlow Lite modeli çalışır.
4. Skoru eşiğin altında kalan kutular atılır.
5. Sınıftan bağımsız NMS uygulanır, böylece aynı para iki kez sayılmaz.
6. Paralar önceki karelerdeki yerleriyle eşleştirilir, skorların ve boyların ortalaması alınır.
7. Paraların türü, birbirlerine göre boylarıyla düzeltilir (aşağıda).
8. 5 ve 10 kuruş, çaplarının 1 TL'ye oranıyla ayrılır (aşağıda).
9. Paraların değerleri toplanır, adetle birlikte ekrana yazılır.

Eğitilen model TFLite'a çevrildi (12,8 MB). Aynı girdide PyTorch modeliyle karşılaştırıldığında kutular arasındaki fark en çok 0,001 piksel, skorlar arasındaki fark yaklaşık 10⁻⁷ çıktı. Yani dönüştürme doğruluğu düşürmedi. Uygulamada bu modelin 8 bit tam sayıya indirgenmiş hali kullanılır (int8, 3,4 MB). Tek karede, çap düzeltmesiyle birlikte toplamı doğru bulunan fotoğraf sayısı doğrulamada 181'den 178'e, testte 179'dan 173'e indi; karşılığında hız yaklaşık üç katına çıktı (Hız bölümü).

### Boyut bilgisiyle düzeltme

5, 10 ve 25 kuruşun portreli yüzleri aynı olduğu için bu paraları görünüşleri değil, çapları ayırır. Tedavüldeki paraların çapları sırasıyla 17,5 / 18,5 / 20,5 mm; 50 kr, 1 TL ve 5 TL için 23,85 / 26,15 / 28,15 mm'dir.

Kameranın uzaklığı bilinmediğinden karedeki bütün paralar birlikte cetvel olarak kullanılır. Her kutu için şu model kurulur:

`log(kutu boyu) = a + b·x + c·y + log(gerçek çap)`

Burada a ölçeği, b ve c ise telefon eğik tutulduğunda ölçeğin kare boyunca değişmesini anlatır. Tür olasılıkları ile a, b, c sırayla güncellenir (EM algoritması). Boyu hiçbir türe uymayan kutularda model skoru geçerli kalır. Ayarlar doğrulama setinde seçildi, test setinde bir kez ölçüldü (telefondaki TFLite modeliyle):

| Toplam tutarı tam doğru fotoğraf | Yalnızca model | Model + çap |
|---|---|---|
| Doğrulama | 174/279 | 181/279 |
| Test | 173/280 (%62) | 179/280 (%64) |

Kazanç küçük ama iki sette de aynı yöndedir. Test setinde 10 fotoğraf düzeldi, 4 fotoğraf bozuldu. 25 kuruşa kayan 10 kuruşlar 20'den 11'e indi. 5 ve 10 kuruşun çapı ise yalnızca %6 farklıdır, kutudan ölçülen boyun hatası %3-4 olduğu için bu iki parayı ayırmaya çoğu zaman yetmez. Tek başına boy, 5 ile 10 kuruşu ancak %74 doğrulukla ayırabildi. 
### 5 ve 10 kuruşu 1 TL'ye göre ayırma

Kutunun hatası, iki para arasındaki %6'lık farka yakındır. int8 modelde kutu paranın kenarından %10'a kadar kayabiliyor. Bu yüzden 5/10 kararı kutudan değil, paranın kendi kenarından verilir:

1. Kutunun merkezinden dışarı 72 ışın çekilir, her ışında rengin en sert değiştiği nokta bulunur.
2. Bu noktalara elips oturtulur, uymayan noktalar (yazı, gölge) atılır.
3. Paranın kısa çapı, karedeki en yakın 1 TL'nin kısa çapına bölünür. Gerçek çaplardan beklenen oran 5 kuruş için 0,669, 10 kuruş için 0,707'dir. Sınır 0,685 alındı.
4. Son 5 ölçümün ortancası kullanılır, böylece etiket kareden kareye değişmez.

Model bu paralara 25 kuruş dediğinde de oran 5 ya da 10 kuruşu gösteriyorsa sınıf düzeltilir. Karede 1 TL yoksa ya da 1 TL'nin kısa/uzun çap oranı 0,97'nin altındaysa (telefon eğik) yeni ölçüm alınmaz ve ekranda uyarı gösterilir.

Yöntem kendi çektiğimiz 9 fotoğrafta denendi. Her birinde Atatürklü yüzü üstte 4 adet 5 kuruş, 3 adet 10 kuruş ve 1 adet 1 TL vardır. Fotoğraflar uygulamanın kamera çözünürlüğüne (480 piksel genişlik) küçültüldü:

| Dik çekilmiş 7 fotoğraf, tek kare | Yalnızca model + kutu boyu | 1 TL'ye göre çap |
|---|---|---|
| Türü doğru 5 ve 10 kuruş | 21/49 | 49/49 |

Ölçülen oranlar 5 kuruşta 0,656-0,675, 10 kuruşta 0,687-0,714 çıktı. İki grup arasındaki boşluk dardır: aynı fotoğraflar 960 piksel genişlikte ölçülünce bir 10 kuruş 0,683 ile sınırın yanlış tarafında kaldı (48/49). Eğik çekilmiş diğer iki fotoğrafta (en/boy 0,95 ve 0,80) kural devreye girmedi, uyarı koşulu oluştu. Bu fotoğraflarda hep aynı 8 para vardır, sınır da bunların 5'ine bakılarak seçilmiştir. Sonuç başka paralarla ayrıca doğrulanmalıdır.

Hazır veri setindeki fotoğraflar çoğunlukla eğik ya da oranı bozulmuş olduğu için kural orada nadiren devreye girer: toplamı doğru fotoğraf doğrulamada 178'den 176'ya indi, testte 173'te kaldı.

### Hız

Ölçümler Samsung Galaxy M33 (Android 16) ile yapıldı. İlk sürüm (float32 model) kamera açıkken kare başına yaklaşık 710 ms harcadı ve 1,3-1,4 FPS verdi.

Aynı telefonda, kamera olmadan ölçülen model süreleri (2 iş parçacığı):

| Model | Giriş | Süre |
|---|---|---|
| float32 | 640 | 459 ms |
| int8 | 640 | 157 ms |
| int8 | 480 | 87 ms |

480 piksellik giriş doğrulamada toplamı doğru fotoğrafı 178'den 160'a düşürdüğü için 640 piksellik int8 model seçildi.

Çap ölçümü de dahil son sürüm, kamera açıkken aynı telefonda ölçüldü (46 saniyede 20 okuma):

| | İlk sürüm | Son sürüm |
|---|---|---|
| Kare başına süre (ortanca) | yaklaşık 710 ms | 132 ms (113-137) |
| FPS | 1,3-1,4 | 7,2 (7,0-8,4) |

Hemen ardından alınan 6 okumada hız 5,6-6,5 FPS'e (148-169 ms) indi. Nedeni araştırılmadı, telefonun ısınması olabilir.

Aynı denemede masada 17 para vardı. Sayıları okunabilen 12 ekran görüntüsünün 9'unda sonuç aynı çıktı (6,50 TL). Farklı çıkan 3 görüntüde telefon oynuyordu ya da paraların üstünde el vardı; bunların ikisinde uyarı da çıkmadı. Bu yüzden sonuç, telefon 1-2 saniye sabit tutulduktan sonra okunmalıdır.

## 8. Hata analizi

0,50 eşiğinde türü yanlış tahmin edilen paraların büyük bölümü en küçük üç para arasındadır:

| Gerçek → tahmin | Adet |
|---|---|
| 10 kr → 5 kr | 46 |
| 5 kr → 10 kr | 23 |
| 10 kr → 25 kr | 20 |
| 5 kr → 25 kr | 18 |

Bu türden 60 hatalı kesit tek tek incelendi. Yaklaşık 50'sinde paranın **Atatürk portreli yüzü** üstteydi. Bu yüz 5, 10 ve 25 kuruşta neredeyse aynıdır, paraları ayıran tek şey birkaç milimetrelik çap farkıdır. Hatalar arasında rakamlı yüzü üstte olan paralar bu yüzden azınlıktadır.

- 50 kr ve 1 TL iki renkli oldukları için neredeyse hiç karışmaz (doğru sınıflanma %99).
- Paraların yeri neredeyse her zaman bulunur (%99). Toplamı bozan şey kaçırılan para değil, yanlış türdür. Karışan paralar küçük değerli olduğu için ortalama hata 11 kuruşta kalır.
- Kalan hatalar üst üste binen, bulanık ya da çok eğik görünen paralardadır.

## 9. Sonuç ve gelecek çalışmalar

Çok paralı fotoğraflarla eğitilen model, paraların %99'unu buluyor ve adedi fotoğrafların %89'unda doğru sayıyor. Toplam tutar, çap düzeltmesiyle birlikte fotoğrafların %64'ünde kuruşu kuruşuna doğru.

Sınırlamalar:

- 5 ve 10 kuruşun Atatürklü yüzleri ancak karede 1 TL varsa ve telefon dik tutuluyorsa güvenle ayrılır.
- Telefon oynarken ya da paraların bir kısmı kapalıyken sonuç geçici olarak yanlış çıkabilir, uygulama bunu her zaman bildirmez.
- 5 TL için eğitimde yalnızca 20 örnek vardı, bu sınıf güvenilir değildir.
- Veri setlerinde aynı para takımı birçok kez farklı dizilişle çekilmiştir (279 doğrulama fotoğrafında yalnızca 105 farklı para bileşimi var). Ayrıca test fotoğrafları da eğitimle aynı kaynaklardan gelir. Başka telefon, ışık ve zeminde sonuç daha düşük olabilir.

Geliştirme önerileri:

- Telefonun eğimini hesaba katıp çap ölçümünü eğik çekimlerde de kullanmak, 1 TL yoksa 50 kuruşu ölçü almak.
- Kendi çektiğimiz fotoğrafları, özellikle 5 TL'yi, eğitime eklemek.

## Kaynakça

- Ultralytics YOLOv8: https://docs.ultralytics.com
- TensorFlow Lite / LiteRT: https://ai.google.dev/edge/litert
- Madeni para çapları: https://en.wikipedia.org/wiki/Coins_of_Turkey
- Android CameraX: https://developer.android.com/media/camera/camerax
- velicankurt/CoinDetectionProject: https://github.com/velicankurt/CoinDetectionProject
- beytullahagitakgun/yoloV5madenipara: https://github.com/beytullahagitakgun/yoloV5madenipara
- alp-cihan/coin-classifier: https://github.com/alp-cihan/coin-classifier
- turkish_currency_rf (ilk model, CC BY 4.0): https://universe.roboflow.com/eda-nur-hqwbu/turkish_currency_rf
