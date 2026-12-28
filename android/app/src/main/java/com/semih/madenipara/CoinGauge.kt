package com.semih.madenipara

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** Paranın kenarına oturan elipsin kısa ve uzun çapı (piksel). */
class Ellipse(val minor: Double, val major: Double)

/**
 * Paranın çapını görüntüden ölçer.
 *
 * Modelin kutusu paranın kenarından %10'a kadar kayabiliyor, 5 ile 10 kuruşun farkı ise %6.
 * Bu yüzden kutu yalnızca paranın yerini söyler: merkezden dışarı ışınlar çekilir, her ışında
 * rengin en sert değiştiği nokta bulunur, bu noktalara elips oturtulur. Yazı, gölge gibi
 * kenara uymayan noktalar elenir.
 */
object CoinGauge {
    private const val RAYS = 72
    private const val MIN_INLIERS = 0.6   // noktaların en az bu kadarı elipse uymalı
    private val COS = DoubleArray(RAYS) { cos(2 * PI * it / RAYS) }
    private val SIN = DoubleArray(RAYS) { sin(2 * PI * it / RAYS) }

    /** Ölçümün baktığı alan: kutunun ortasından her yöne kutu boyunun bu kadarı. */
    const val REACH = 0.85

    /**
     * @param pixels width x height ARGB görüntü
     * @param cx,cy,size kutunun merkezi ve boyu (sqrt(en * boy)), aynı görüntünün pikselinde
     * @return kenar güvenilir bulunamadıysa null
     */
    fun measure(pixels: IntArray, width: Int, height: Int, cx: Double, cy: Double, size: Double): Ellipse? {
        // 1) Geniş ara, merkezi düzelt: r(açı) = R + dx*cos + dy*sin
        val half = size / 2
        val wide = edges(pixels, width, height, cx, cy, half, 0.65, 1.35)
        val w = DoubleArray(RAYS) { 1.0 }
        var t = doubleArrayOf(half, 0.0, 0.0)
        repeat(15) {
            val m = Array(3) { DoubleArray(4) }
            for (r in 0..2) m[r][r] = 1e-9
            for (i in 0 until RAYS) {
                val f = doubleArrayOf(1.0, COS[i], SIN[i])
                for (r in 0..2) {
                    for (c in 0..2) m[r][c] += w[i] * f[r] * f[c]
                    m[r][3] += w[i] * f[r] * wide[i]
                }
            }
            t = SizeRefiner.solve(m)
            for (i in 0 until RAYS) {
                w[i] = 1 / max(abs(wide[i] - t[0] - t[1] * COS[i] - t[2] * SIN[i]) / half, 0.01)
            }
        }
        val radius = t[0]
        if (radius < 0.7 * half || radius > 1.3 * half) return null

        // 2) Dar ara, elips oturt, uymayan noktaları at
        val x0 = cx + t[1]
        val y0 = cy + t[2]
        val r = edges(pixels, width, height, x0, y0, radius, 0.85, 1.15)
        val sorted = r.sortedArray()
        val median = (sorted[RAYS / 2 - 1] + sorted[RAYS / 2]) / 2
        val px = DoubleArray(RAYS) { COS[it] * r[it] / radius }
        val py = DoubleArray(RAYS) { SIN[it] * r[it] / radius }
        val keep = BooleanArray(RAYS) { abs(r[it] / median - 1) < 0.08 }
        var conic: Conic? = null
        for (tolerance in doubleArrayOf(0.04, 0.025, 0.015, 0.015, 0.015)) {
            if (keep.count { it } < RAYS * MIN_INLIERS) return null
            val c = fit(px, py, keep) ?: return null
            for (i in 0 until RAYS) keep[i] = abs(c.offset(px[i], py[i])) < tolerance
            conic = c
        }
        if (conic == null || keep.count { it } < RAYS * MIN_INLIERS) return null
        return Ellipse(conic.minor * radius, conic.major * radius)
    }

    /** Her ışında rengin en sert değiştiği yerin merkeze uzaklığı; [lo]..[hi] çarpı [radius] arasında aranır. */
    private fun edges(
        pixels: IntArray, width: Int, height: Int,
        cx: Double, cy: Double, radius: Double, lo: Double, hi: Double,
    ): DoubleArray {
        val n = ceil((hi - lo) * radius).toInt().coerceIn(16, 64)
        val step = (hi - lo) / (n - 1)
        val raw = Array(3) { DoubleArray(n) }
        val smooth = Array(3) { DoubleArray(n) }
        val g = DoubleArray(n)
        return DoubleArray(RAYS) { a ->
            for (i in 0 until n) {
                val d = radius * (lo + step * i)
                sample(pixels, width, height, cx + COS[a] * d, cy + SIN[a] * d, raw, i)
            }
            for (ch in 0..2) {
                val p = raw[ch]
                smooth[ch][0] = p[0]
                smooth[ch][n - 1] = p[n - 1]
                for (i in 1 until n - 1) smooth[ch][i] = (p[i - 1] + 2 * p[i] + p[i + 1]) / 4
            }
            var best = 2
            for (i in 1 until n - 1) {
                var s = 0.0
                for (ch in 0..2) {
                    val d = smooth[ch][i + 1] - smooth[ch][i - 1]
                    s += d * d
                }
                g[i] = sqrt(s)
                if (i in 2..n - 3 && g[i] > g[best]) best = i
            }
            // Tepe noktasını parabolle örnekler arasına yerleştir
            val curve = g[best - 1] - 2 * g[best] + g[best + 1]
            val shift = if (curve < 0) (0.5 * (g[best - 1] - g[best + 1]) / curve).coerceIn(-0.5, 0.5) else 0.0
            radius * (lo + step * (best + shift))
        }
    }

    /** Dört komşu pikselin ağırlıklı ortalaması. */
    private fun sample(pixels: IntArray, width: Int, height: Int, x: Double, y: Double, out: Array<DoubleArray>, i: Int) {
        val fx = x.coerceIn(0.0, width - 1.0)
        val fy = y.coerceIn(0.0, height - 1.0)
        val x0 = fx.toInt().coerceIn(0, max(0, width - 2))
        val y0 = fy.toInt().coerceIn(0, max(0, height - 2))
        val x1 = (x0 + 1).coerceAtMost(width - 1)
        val y1 = (y0 + 1).coerceAtMost(height - 1)
        val u = fx - x0
        val v = fy - y0
        val a = pixels[y0 * width + x0]
        val b = pixels[y0 * width + x1]
        val c = pixels[y1 * width + x0]
        val d = pixels[y1 * width + x1]
        for (ch in 0..2) {
            val s = 16 - 8 * ch
            out[ch][i] = (1 - v) * ((1 - u) * ((a shr s) and 0xFF) + u * ((b shr s) and 0xFF)) +
                v * ((1 - u) * ((c shr s) and 0xFF) + u * ((d shr s) and 0xFF))
        }
    }

    /** a*x² + 2b*xy + c*y² = 1, (x, y) merkeze göre. */
    private class Conic(val a: Double, val b: Double, val c: Double, val x0: Double, val y0: Double) {
        private val mean = (a + c) / 2
        private val diff = hypot((a - c) / 2, b)
        val valid = mean - diff > 0
        val minor = 2 / sqrt(mean + diff)
        val major = 2 / sqrt(mean - diff)

        /** Noktanın elipsten uzaklığı, yarıçapa oranla. */
        fun offset(x: Double, y: Double): Double {
            val u = x - x0
            val v = y - y0
            return sqrt(a * u * u + 2 * b * u * v + c * v * v) - 1
        }
    }

    /** En küçük kareler: (x² - y²)p + 2xy*q + x*s + y*t + u = -(x² + y²) */
    private fun fit(x: DoubleArray, y: DoubleArray, keep: BooleanArray): Conic? {
        val m = Array(5) { DoubleArray(6) }
        for (i in x.indices) {
            if (!keep[i]) continue
            val f = doubleArrayOf(x[i] * x[i] - y[i] * y[i], 2 * x[i] * y[i], x[i], y[i], 1.0)
            val rhs = -(x[i] * x[i] + y[i] * y[i])
            for (r in 0..4) {
                for (c in 0..4) m[r][c] += f[r] * f[c]
                m[r][5] += f[r] * rhs
            }
        }
        val t = SizeRefiner.solve(m)
        val a = 1 + t[0]
        val b = t[1]
        val c = 1 - t[0]
        val det = a * c - b * b
        if (!(det > 1e-9)) return null
        val x0 = (b * t[3] - c * t[2]) / (2 * det)
        val y0 = (b * t[2] - a * t[3]) / (2 * det)
        val k = -(t[4] + (t[2] * x0 + t[3] * y0) / 2)
        if (!(k > 0)) return null
        return Conic(a / k, b / k, c / k, x0, y0).takeIf { it.valid }
    }
}
