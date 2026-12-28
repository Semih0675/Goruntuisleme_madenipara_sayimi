package com.semih.madenipara

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max

/**
 * Para türünü model skoru ile gerçek çapı birleştirerek düzeltir.
 *
 * 5, 10 ve 25 kuruşun portreli yüzleri aynıdır, onları yalnızca boyutları ayırır. Karedeki
 * bütün paralar birlikte cetvel olarak kullanılır:
 *
 *     log(kutu boyu) = a + b*x + c*y + log(paranın gerçek çapı)
 *
 * a ölçeği, b ve c telefon eğik tutulduğunda ölçeğin kare boyunca değişmesini anlatır.
 * Tür olasılıkları ile bu üç katsayı sırayla güncellenir (EM). Boyu kimseye uymayan
 * kutular (üst üste binen paralar) için model skoru geçerli kalır.
 */
class SizeRefiner(diametersMm: List<Double>) {
    private val logDiameter = DoubleArray(diametersMm.size) { ln(diametersMm[it]) }

    /**
     * @param x,y kutu merkezleri, w,h kutu boyutları; hepsi kare kenarına bölünmüş (0..1)
     * @param scores her kutu için bütün sınıfların skorları
     * @return her kutunun sınıfı
     */
    fun refine(x: DoubleArray, y: DoubleArray, w: DoubleArray, h: DoubleArray, scores: List<FloatArray>): IntArray {
        val n = scores.size
        val k = logDiameter.size
        if (n < 2) return IntArray(n) { best(DoubleArray(k) { c -> scores[it][c].toDouble() }) }

        val mx = x.average()
        val my = y.average()
        val z = DoubleArray(n) { 0.5 * ln(w[it] * h[it]) }
        val prior = Array(n) { i ->
            normalize(DoubleArray(k) { c ->
                val p = scores[i][c] + SCORE_FLOOR
                p * p   // modele boydan daha çok güven
            })
        }
        var q = prior
        var inlier = Array(n) { DoubleArray(k) { 1.0 } }
        var sigma = 0.08

        repeat(ITERATIONS) {
            sigma = max(SIGMA, sigma * 0.7)
            // Ağırlıklı en küçük kareler: a, b, c
            val m = Array(3) { DoubleArray(4) }
            m[0][0] = 1e-6; m[1][1] = TILT_RIDGE; m[2][2] = TILT_RIDGE
            for (i in 0 until n) {
                val f = doubleArrayOf(1.0, x[i] - mx, y[i] - my)
                var sw = 0.0
                var swr = 0.0
                for (c in 0 until k) {
                    val weight = q[i][c] * inlier[i][c]
                    sw += weight
                    swr += weight * (z[i] - logDiameter[c])
                }
                for (r in 0..2) {
                    for (c in 0..2) m[r][c] += sw * f[r] * f[c]
                    m[r][3] += swr * f[r]
                }
            }
            val t = solve(m)
            val newQ = Array(n) { DoubleArray(k) }
            val newInlier = Array(n) { DoubleArray(k) }
            for (i in 0 until n) {
                val scale = t[0] + t[1] * (x[i] - mx) + t[2] * (y[i] - my)
                for (c in 0 until k) {
                    val e = (z[i] - scale - logDiameter[c]) / sigma
                    val g = (1 - OUTLIER) * exp(-0.5 * e * e) / sigma
                    newInlier[i][c] = g / (g + OUTLIER)
                    newQ[i][c] = prior[i][c] * (g + OUTLIER)
                }
                normalize(newQ[i])
            }
            q = newQ
            inlier = newInlier
        }
        return IntArray(n) { best(q[it]) }
    }

    private fun best(p: DoubleArray): Int = p.indices.maxByOrNull { p[it] } ?: 0

    private fun normalize(p: DoubleArray): DoubleArray {
        val s = p.sum()
        for (i in p.indices) p[i] /= s
        return p
    }

    companion object {
        /** Tedavüldeki paraların çapı (mm); anahtar paranın kuruş değeri. */
        val DIAMETER_MM = mapOf(5 to 17.5, 10 to 18.5, 25 to 20.5, 50 to 23.85, 100 to 26.15, 500 to 28.15)

        // Doğrulama fotoğraflarında seçilen ayarlar
        private const val SIGMA = 0.02
        private const val OUTLIER = 0.1
        private const val TILT_RIDGE = 10.0
        private const val SCORE_FLOOR = 0.003
        private const val ITERATIONS = 10

        /** Doğrusal sistem, Gauss-Jordan; son sütun eşitliğin sağ tarafı. */
        internal fun solve(m: Array<DoubleArray>): DoubleArray {
            val n = m.size
            for (c in 0 until n) {
                val pivot = (c until n).maxByOrNull { abs(m[it][c]) } ?: c
                val tmp = m[c]; m[c] = m[pivot]; m[pivot] = tmp
                for (r in 0 until n) {
                    if (r == c) continue
                    val f = m[r][c] / m[c][c]
                    for (j in c..n) m[r][j] -= f * m[c][j]
                }
            }
            return DoubleArray(n) { m[it][n] / m[it][it] }
        }
    }
}
