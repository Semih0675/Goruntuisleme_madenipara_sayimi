package com.semih.madenipara

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Bir tespit: kutu orijinal görüntü pikselinde. */
data class Detection(
    val box: RectF,
    val classId: Int,
    val score: Float,
    val classScores: FloatArray,
)

/**
 * YOLOv8 TFLite modelini çalıştırır.
 *
 * Model girişi: [1, S, S, 3] (NHWC) veya [1, 3, S, S] (NCHW) float32, 0..1 aralığında RGB.
 * Ultralytics 8.4+ LiteRT export'u NCHW veriyor; ikisi de otomatik algılanır.
 * Model çıkışı: [1, 4 + sınıf sayısı, N] (cx, cy, w, h, sınıf skorları).
 * Görüntü oranı bozulmasın diye letterbox uygulanır (eğitimdekiyle aynı).
 */
class CoinDetector(
    context: Context,
    modelFile: String = "best.tflite",
    labelsFile: String = "values.txt",
    private val confThreshold: Float = 0.4f,
    private val iouThreshold: Float = 0.5f,
    threads: Int = 2,   // telefonlarda genelde iki hızlı çekirdek var
) {
    val labels: List<String>
    val values: List<Double>

    private val interpreter: Interpreter
    private val inputSize: Int
    private val inputNchw: Boolean
    private val numClasses: Int
    private val numBoxes: Int
    private val channelsFirst: Boolean
    private val inputBuffer: ByteBuffer
    private val input: FloatArray
    private val pixels: IntArray
    private val outputBuffer: ByteBuffer
    private val output: FloatArray
    private val letterbox: Bitmap
    private val letterboxCanvas: Canvas
    private val drawPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val tracker: CoinTracker

    /** Son karede 5/10 kuruşun çapı ölçülemediyse nedeni. */
    val warning: GaugeWarning? get() = tracker.warning

    init {
        // values.txt satırları: "sinif_adi,deger"  (Colab notebook'u üretiyor)
        val rows = context.assets.open(labelsFile).bufferedReader().readLines()
            .map { it.trim() }.filter { it.isNotEmpty() }
        labels = rows.map { it.substringBeforeLast(",") }
        values = rows.map { it.substringAfterLast(",").toDouble() }

        // Bütün paraların çapı biliniyorsa boyut düzeltmesi açılır
        val diameters = values.mapNotNull { SizeRefiner.DIAMETER_MM[(it * 100).roundToInt()] }
        val cents = values.map { (it * 100).roundToInt() }
        val rule = if (cents.containsAll(listOf(5, 10, 25, 100))) {
            SmallCoinRule(cents.indexOf(5), cents.indexOf(10), cents.indexOf(25), cents.indexOf(100))
        } else null
        tracker = CoinTracker(if (diameters.size == values.size) SizeRefiner(diameters) else null, rule)

        val options = Interpreter.Options().apply {
            setUseXNNPACK(true)   // açıkça istenmezse iş parçacığı sayısı dikkate alınmıyor
            setNumThreads(threads)
        }
        interpreter = Interpreter(loadModel(context, modelFile), options)

        val inShape = interpreter.getInputTensor(0).shape()   // [1, S, S, 3] veya [1, 3, S, S]
        inputNchw = inShape[1] == 3
        inputSize = if (inputNchw) inShape[2] else inShape[1]
        val outShape = interpreter.getOutputTensor(0).shape() // [1, 4+nc, N] veya [1, N, 4+nc]
        channelsFirst = outShape[1] < outShape[2]
        val channels = if (channelsFirst) outShape[1] else outShape[2]
        numBoxes = if (channelsFirst) outShape[2] else outShape[1]
        numClasses = channels - 4
        require(numClasses == labels.size) {
            "Model $numClasses sınıf veriyor ama $labelsFile içinde ${labels.size} satır var"
        }

        inputBuffer = ByteBuffer.allocateDirect(4 * inputSize * inputSize * 3).order(ByteOrder.nativeOrder())
        pixels = IntArray(inputSize * inputSize)
        input = FloatArray(inputSize * inputSize * 3)
        outputBuffer = ByteBuffer.allocateDirect(4 * outShape[1] * outShape[2]).order(ByteOrder.nativeOrder())
        output = FloatArray(outShape[1] * outShape[2])
        letterbox = Bitmap.createBitmap(inputSize, inputSize, Bitmap.Config.ARGB_8888)
        letterboxCanvas = Canvas(letterbox)
    }

    private fun loadModel(context: Context, name: String): MappedByteBuffer {
        context.assets.openFd(name).use { fd ->
            FileInputStream(fd.fileDescriptor).channel.use { ch ->
                return ch.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
            }
        }
    }

    fun detect(bitmap: Bitmap): List<Detection> {
        // 1) Letterbox: oranı koruyarak S x S kareye sığdır, boşlukları griyle doldur
        val scale = minOf(inputSize.toFloat() / bitmap.width, inputSize.toFloat() / bitmap.height)
        val newW = bitmap.width * scale
        val newH = bitmap.height * scale
        val padX = (inputSize - newW) / 2f
        val padY = (inputSize - newH) / 2f
        letterboxCanvas.drawColor(Color.rgb(114, 114, 114))
        letterboxCanvas.drawBitmap(bitmap, null, RectF(padX, padY, padX + newW, padY + newH), drawPaint)

        // 2) Normalize edip giriş tamponuna yaz
        letterbox.getPixels(pixels, 0, inputSize, 0, 0, inputSize, inputSize)
        // (önce diziye, sonra topluca tampona: tek tek putFloat telefonda çok yavaş)
        val n = pixels.size
        if (inputNchw) {
            for (i in 0 until n) {
                val p = pixels[i]
                input[i] = ((p shr 16) and 0xFF) * SCALE
                input[n + i] = ((p shr 8) and 0xFF) * SCALE
                input[2 * n + i] = (p and 0xFF) * SCALE
            }
        } else {
            for (i in 0 until n) {
                val p = pixels[i]
                input[3 * i] = ((p shr 16) and 0xFF) * SCALE
                input[3 * i + 1] = ((p shr 8) and 0xFF) * SCALE
                input[3 * i + 2] = (p and 0xFF) * SCALE
            }
        }
        inputBuffer.rewind()
        inputBuffer.asFloatBuffer().put(input)

        // 3) Çalıştır
        outputBuffer.rewind()
        interpreter.run(inputBuffer, outputBuffer)
        outputBuffer.rewind()
        outputBuffer.asFloatBuffer().get(output)
        val stride = numClasses + 4
        fun at(c: Int, i: Int) = if (channelsFirst) output[c * numBoxes + i] else output[i * stride + c]

        // Ultralytics TFLite çıktısı genelde 0..1 normalize; değilse piksel cinsindendir
        var maxCoord = 0f
        for (i in 0 until numBoxes) maxCoord = maxOf(maxCoord, at(0, i))
        val coordScale = if (maxCoord <= 1.5f) inputSize.toFloat() else 1f

        // 4) Skor eşiği
        val candidates = ArrayList<Detection>()
        for (i in 0 until numBoxes) {
            var best = 0
            var bestScore = 0f
            for (c in 0 until numClasses) {
                val s = at(4 + c, i)
                if (s > bestScore) { bestScore = s; best = c }
            }
            if (bestScore < confThreshold) continue

            val cx = at(0, i) * coordScale
            val cy = at(1, i) * coordScale
            val w = at(2, i) * coordScale
            val h = at(3, i) * coordScale
            // letterbox koordinatlarından orijinal görüntüye geri dön
            val box = RectF(
                ((cx - w / 2) - padX) / scale,
                ((cy - h / 2) - padY) / scale,
                ((cx + w / 2) - padX) / scale,
                ((cy + h / 2) - padY) / scale,
            )
            candidates.add(Detection(box, best, bestScore, FloatArray(numClasses) { at(4 + it, i) }))
        }

        // 5) NMS: sınıftan bağımsız, çünkü aynı para iki sınıf olarak sayılmamalı
        val coins = nms(candidates)

        // 6) Önceki karelerle birleştir, türü paraların birbirine göre boyuyla düzelt
        val unit = scale.toDouble() / inputSize   // orijinal piksel -> 0..1
        return tracker.update(coins.map {
            Coin(it.box.centerX() * unit, it.box.centerY() * unit, it.box.width() * unit, it.box.height() * unit, it.classScores, rim(bitmap, it.box))
        }).map { t ->
            val c = t.coin
            val box = RectF(
                ((c.x - c.w / 2) / unit).toFloat(), ((c.y - c.h / 2) / unit).toFloat(),
                ((c.x + c.w / 2) / unit).toFloat(), ((c.y + c.h / 2) / unit).toFloat(),
            )
            Detection(box, t.classId, t.score, c.scores)
        }
    }

    /** Kutunun içindeki paranın çapını, modele giren küçültülmüş kareden değil özgün görüntüden ölçer. */
    private fun rim(bitmap: Bitmap, box: RectF): Ellipse? {
        val size = sqrt(box.width() * box.height())
        val reach = size * CoinGauge.REACH.toFloat()
        val left = (box.centerX() - reach).toInt().coerceIn(0, bitmap.width - 1)
        val top = (box.centerY() - reach).toInt().coerceIn(0, bitmap.height - 1)
        val w = (box.centerX() + reach).toInt().coerceIn(left, bitmap.width - 1) - left + 1
        val h = (box.centerY() + reach).toInt().coerceIn(top, bitmap.height - 1) - top + 1
        val crop = IntArray(w * h)
        bitmap.getPixels(crop, 0, w, left, top, w, h)
        return CoinGauge.measure(crop, w, h, (box.centerX() - left).toDouble(), (box.centerY() - top).toDouble(), size.toDouble())
    }

    private fun nms(dets: List<Detection>): List<Detection> {
        val sorted = dets.sortedByDescending { it.score }.toMutableList()
        val keep = ArrayList<Detection>()
        while (sorted.isNotEmpty()) {
            val top = sorted.removeAt(0)
            keep.add(top)
            sorted.removeAll { iou(top.box, it.box) > iouThreshold }
        }
        return keep
    }

    private fun iou(a: RectF, b: RectF): Float {
        val ix = maxOf(0f, minOf(a.right, b.right) - maxOf(a.left, b.left))
        val iy = maxOf(0f, minOf(a.bottom, b.bottom) - maxOf(a.top, b.top))
        val inter = ix * iy
        val union = a.width() * a.height() + b.width() * b.height() - inter
        return if (union <= 0f) 0f else inter / union
    }

    fun close() = interpreter.close()

    private companion object {
        const val SCALE = 1f / 255f
    }
}
