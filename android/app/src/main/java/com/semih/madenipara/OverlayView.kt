package com.semih.madenipara

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

/** Kamera görüntüsünün üstüne kutuları ve etiketleri çizer. */
class OverlayView(context: Context, attrs: AttributeSet?) : View(context, attrs) {

    private var detections: List<Detection> = emptyList()
    private var labels: List<String> = emptyList()
    private var imageW = 1
    private var imageH = 1

    private val palette = intArrayOf(
        Color.rgb(230, 25, 75), Color.rgb(60, 180, 75), Color.rgb(255, 225, 25),
        Color.rgb(0, 130, 200), Color.rgb(245, 130, 48), Color.rgb(145, 30, 180),
        Color.rgb(70, 240, 240),
    )
    private val boxPaint = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 6f; isAntiAlias = true }
    private val textBg = Paint().apply { style = Paint.Style.FILL }
    private val textPaint = Paint().apply { color = Color.BLACK; textSize = 38f; isAntiAlias = true; isFakeBoldText = true }

    fun setResults(dets: List<Detection>, labels: List<String>, imageWidth: Int, imageHeight: Int) {
        detections = dets
        this.labels = labels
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

        for (d in detections) {
            val color = palette[d.classId % palette.size]
            val r = RectF(
                offX + d.box.left * scale, offY + d.box.top * scale,
                offX + d.box.right * scale, offY + d.box.bottom * scale,
            )
            boxPaint.color = color
            canvas.drawOval(r, boxPaint)   // paralar yuvarlak, kutu yerine elips daha okunaklı

            val text = "${labels.getOrElse(d.classId) { "?" }} ${(d.score * 100).toInt()}%"
            val tw = textPaint.measureText(text)
            textBg.color = color
            canvas.drawRect(r.left, r.top - 46f, r.left + tw + 16f, r.top, textBg)
            canvas.drawText(text, r.left + 8f, r.top - 10f, textPaint)
        }
    }
}
