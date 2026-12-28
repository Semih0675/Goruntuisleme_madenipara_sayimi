package com.semih.madenipara

import android.graphics.Color
import kotlin.math.roundToInt

/** Bir para türünün ekrandaki adı ve rengi. Kamera üstündeki halka ile alttaki listede aynı renk kullanılır. */
class CoinStyle(value: Double) {
    private val kurus = (value * 100).roundToInt()

    val name = if (kurus < 100) "$kurus kr" else "${kurus / 100} TL"

    val color = when (kurus) {
        5 -> Color.rgb(77, 208, 225)
        10 -> Color.rgb(255, 128, 171)
        25 -> Color.rgb(156, 225, 90)
        50 -> Color.rgb(255, 167, 64)
        100 -> Color.rgb(179, 157, 255)
        else -> Color.rgb(255, 235, 110)
    }
}
