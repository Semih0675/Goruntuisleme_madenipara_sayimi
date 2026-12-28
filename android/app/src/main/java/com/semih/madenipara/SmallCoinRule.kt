package com.semih.madenipara

/** Çapa göre 5/10 kuruş ayrımı şu an neden yapılamıyor. */
enum class GaugeWarning { NO_LIRA, TILTED, UNCLEAR }

/**
 * 5 ile 10 kuruşu, kısa çaplarının karedeki 1 TL'nin kısa çapına oranıyla ayırır.
 *
 * İki paranın Atatürklü yüzü aynı olduğu için modelin skoru burada işe yaramıyor.
 * Gerçek çaplardan beklenen oran 5 kuruş için 17,5/26,15 = 0,669, 10 kuruş için
 * 18,5/26,15 = 0,707. Sınırlar yalnızca [CoinGauge] ölçümü için geçerli, kutu için değil.
 *
 * 25 kuruşun da Atatürklü yüzü aynı; model 5 ya da 10 kuruşa 25 derse o da düzeltilir.
 *
 * @param five,ten,quarter,lira bu paraların sınıf numaraları
 */
class SmallCoinRule(private val five: Int, private val ten: Int, private val quarter: Int, val lira: Int) {

    fun isFiveOrTen(classId: Int) = classId == five || classId == ten

    fun applies(classId: Int) = isFiveOrTen(classId) || classId == quarter

    /** Oran 5 ya da 10 kuruşa ait olamazsa [classId] değişmez: ya para ya da 1 TL yanlış tanınmıştır. */
    fun classify(ratio: Double, classId: Int) = when {
        ratio < MIN_RATIO || ratio > MAX_RATIO -> classId
        ratio < BOUNDARY -> five
        else -> ten
    }

    companion object {
        const val BOUNDARY = 0.685
        const val MIN_ASPECT = 0.97   // 1 TL'nin kısa/uzun çapı bunun altındaysa telefon eğik
        const val FRAMES = 5          // ortancası alınan son ölçüm sayısı
        private const val MIN_RATIO = 0.62
        private const val MAX_RATIO = 0.745   // 10 ile 25 kuruşun (0,784) ortası
    }
}
