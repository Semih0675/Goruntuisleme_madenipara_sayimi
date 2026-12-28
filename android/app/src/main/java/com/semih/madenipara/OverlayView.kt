package com.semih.madenipara

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View

/** Kamera görüntüsünün üstünde her paranın çevresine halka, altına da değerini çizer. */
class OverlayView(context: Context, attrs: AttributeSet?) : View(context, attrs) {

    private var detections: List<Detection> = emptyList()
    private var styles: List<CoinStyle> = emptyList()
    private var imageW = 1
    private var imageH = 1

    private val dp = resources.displayMetrics.density
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3 * dp }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 13f, resources.displayMetrics)
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    fun setResults(dets: List<Detection>, styles: List<CoinStyle>, imageWidth: Int, imageHeight: Int) {
        detections = dets
        this.styles = styles
        imageW = imageWidth
        imageH = imageHeight
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        // PreviewView "fitCenter" modunda: aynı ölçek ve kaydırmayı uygula
        val scale = minOf(width.toFloat() / imageW, height.toFloat() / imageH)
        val offX = (width - imageW * scale) / 2f
        val offY = (height - imageH * scale) / 2f
        val rings = detections.map { d ->
            RectF(
                offX + d.box.left * scale, offY + d.box.top * scale,
                offX + d.box.right * scale, offY + d.box.bottom * scale,
            )
        }

        // Önce bütün halkalar, sonra yazılar: yan yana paralarda yazının üstü çizilmesin
        for ((d, r) in detections.zip(rings)) {
            ringPaint.color = styles[d.classId].color
            canvas.drawOval(r, ringPaint)
        }
        val halfH = 9 * dp
        for ((d, r) in detections.zip(rings)) {
            val style = styles[d.classId]
            val halfW = textPaint.measureText(style.name) / 2 + 6 * dp
            val x = r.centerX()
            val y = r.bottom
            labelPaint.color = style.color
            canvas.drawRoundRect(x - halfW, y - halfH, x + halfW, y + halfH, halfH, halfH, labelPaint)
            canvas.drawText(style.name, x, y - (textPaint.ascent() + textPaint.descent()) / 2, textPaint)
        }
    }
}
