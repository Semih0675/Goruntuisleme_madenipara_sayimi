package com.semih.madenipara

import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Bir karedeki para: merkez ve boyut kare kenarına bölünmüş (0..1), bütün sınıfların skorları.
 * [rim] paranın ölçülen kenarı, ölçülemediyse null.
 */
class Coin(val x: Double, val y: Double, val w: Double, val h: Double, val scores: FloatArray, val rim: Ellipse? = null)

/**
 * Aynı parayı arka arkaya gelen karelerde izler, skorunu ve boyunun ortalamasını alır.
 *
 * 5 ile 10 kuruşun çapı yalnızca %6 farklı, tek karede ölçülen boyun hatası da buna yakın.
 * Telefon sabit tutulunca ortalama bu hatayı küçültür; adet de kareden kareye oynamaz.
 *
 * 5/10 kuruş ayrımını, 1 TL'ye göre ölçülebildiyse, [SmallCoinRule] son 5 ölçümün ortancasıyla yapar.
 */
class CoinTracker(private val refiner: SizeRefiner?, private val rule: SmallCoinRule? = null) {

    private class Track(var coin: Coin, var logSize: Double, val scores: DoubleArray) {
        var frames = 1
        var missed = 0
        val ratios = ArrayDeque<Double>()   // kısa çap / 1 TL'nin kısa çapı, son ölçümler
    }

    /** İzlenen bir para: son görüldüğü yer ve karelerin ortalamasıyla bulunan sınıf. */
    class Tracked(val coin: Coin, val classId: Int, val score: Float)

    private var tracks = ArrayList<Track>()
    private var previousWarning: GaugeWarning? = null

    /** Karede 5/10 kuruş varken çap ölçülemiyorsa nedeni. Tek karelik aksamalar bildirilmez. */
    var warning: GaugeWarning? = null
        private set

    fun update(coins: List<Coin>): List<Tracked> {
        val pairs = match(coins)
        // Telefon başka yere çevrildiyse eski ölçümler geçersiz
        if (pairs.size * 2 < tracks.size) {
            tracks.clear()
            pairs.clear()
        }

        val shift = scaleChange(pairs, coins)
        val matched = pairs.values.toSet()
        for (t in tracks) {
            val i = pairs[t]
            if (i == null) {
                t.missed++
                continue
            }
            val c = coins[i]
            t.frames = min(t.frames + 1, MAX_FRAMES)
            t.missed = 0
            t.coin = c
            t.logSize += (logSize(c) - shift(c) - t.logSize) / t.frames
            for (k in t.scores.indices) t.scores[k] += (c.scores[k] - t.scores[k]) / t.frames
        }
        tracks.removeAll { t -> t.missed > MAX_MISSED || (t.missed > 0 && coins.any { near(t.coin, it) }) }
        coins.forEachIndexed { i, c ->
            if (i !in matched) tracks.add(Track(c, logSize(c) - shift(c), DoubleArray(c.scores.size) { c.scores[it].toDouble() }))
        }
        return classify()
    }

    private fun classify(): List<Tracked> {
        val scores = tracks.map { t -> FloatArray(t.scores.size) { t.scores[it].toFloat() } }
        val size = DoubleArray(tracks.size) { exp(tracks[it].logSize) }
        val ids = refiner?.refine(
            DoubleArray(tracks.size) { tracks[it].coin.x },
            DoubleArray(tracks.size) { tracks[it].coin.y },
            size, size, scores,
        ) ?: IntArray(tracks.size) { i -> scores[i].indices.maxByOrNull { scores[i][it] } ?: 0 }
        rule?.let { applyRule(it, ids) }
        return tracks.mapIndexed { i, t -> Tracked(t.coin, ids[i], scores[i].max()) }
    }

    /** Bu karedeki çapları 1 TL'ye oranlar, 5/10 kuruşların sınıfını [ids] içinde düzeltir. */
    private fun applyRule(rule: SmallCoinRule, ids: IntArray) {
        val liras = tracks.indices.filter { ids[it] == rule.lira && tracks[it].missed == 0 }.map { tracks[it].coin }
        val measured = liras.filter { it.rim != null }
        val flat = measured.filter { it.rim!!.minor / it.rim.major >= SmallCoinRule.MIN_ASPECT }

        var hasSmall = false
        for ((i, t) in tracks.withIndex()) {
            if (!rule.applies(ids[i])) continue
            val rim = t.coin.rim
            // En yakın 1 TL: ölçek kare boyunca az da olsa değişir
            val lira = flat.minByOrNull { hypot(it.x - t.coin.x, it.y - t.coin.y) }?.rim
            if (t.missed == 0 && rim != null && lira != null) {
                t.ratios.addLast(rim.minor / lira.minor)
                if (t.ratios.size > SmallCoinRule.FRAMES) t.ratios.removeFirst()
            }
            if (t.ratios.isNotEmpty()) ids[i] = rule.classify(median(t.ratios), ids[i])
            if (rule.isFiveOrTen(ids[i])) hasSmall = true
        }

        val now = when {
            !hasSmall || flat.isNotEmpty() -> null
            liras.isEmpty() -> GaugeWarning.NO_LIRA
            measured.isEmpty() -> GaugeWarning.UNCLEAR
            else -> GaugeWarning.TILTED
        }
        if (now == null || now == previousWarning) warning = now
        previousWarning = now
    }

    private fun median(values: Collection<Double>): Double {
        val s = values.sorted()
        return (s[(s.size - 1) / 2] + s[s.size / 2]) / 2
    }

    /** Her izi en yakın paraya bağla; bir para tek bir ize gider. */
    private fun match(coins: List<Coin>): HashMap<Track, Int> {
        val result = HashMap<Track, Int>()
        val used = BooleanArray(coins.size)
        val candidates = ArrayList<Triple<Double, Track, Int>>()
        for (t in tracks) for ((i, c) in coins.withIndex()) {
            if (near(t.coin, c)) candidates.add(Triple(hypot(t.coin.x - c.x, t.coin.y - c.y), t, i))
        }
        candidates.sortBy { it.first }
        for ((_, t, i) in candidates) {
            if (t in result || used[i]) continue
            result[t] = i
            used[i] = true
        }
        return result
    }

    private fun near(a: Coin, b: Coin) =
        hypot(a.x - b.x, a.y - b.y) < 0.4 * max(sqrt(a.w * a.h), sqrt(b.w * b.h))

    private fun logSize(c: Coin) = 0.5 * ln(c.w * c.h)

    /** Telefon yaklaşıp uzaklaşınca ya da eğilince boylar birlikte değişir; ortalamadan önce bu fark çıkarılır. */
    private fun scaleChange(pairs: Map<Track, Int>, coins: List<Coin>): (Coin) -> Double {
        if (pairs.isEmpty()) return { 0.0 }
        val m = Array(3) { DoubleArray(4) }
        m[0][0] = 1e-6; m[1][1] = 0.05; m[2][2] = 0.05
        for ((t, i) in pairs) {
            val c = coins[i]
            val f = doubleArrayOf(1.0, c.x - 0.5, c.y - 0.5)
            val d = logSize(c) - t.logSize
            for (r in 0..2) {
                for (k in 0..2) m[r][k] += f[r] * f[k]
                m[r][3] += f[r] * d
            }
        }
        val s = SizeRefiner.solve(m)
        return { c -> s[0] + s[1] * (c.x - 0.5) + s[2] * (c.y - 0.5) }
    }

    private companion object {
        const val MAX_FRAMES = 12   // ortalamaya giren kare sayısı
        const val MAX_MISSED = 2    // bu kadar kare görünmeyen para silinir
    }
}
