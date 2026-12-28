package com.semih.madenipara

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.util.Locale
import kotlin.concurrent.thread

/** Geçici: model sürümlerinin telefondaki hızını ölçer, sonuçları ekrana ve logcat'e (BENCH) yazar. */
class BenchActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val text = TextView(this).apply { setPadding(40, 160, 40, 40); textSize = 14f; setText("Ölçülüyor...\n") }
        setContentView(text)
        thread {
            fun out(s: String) {
                Log.i("BENCH", s)
                runOnUiThread { text.append(s + "\n") }
            }
            val px = IntArray(480 * 640) { Color.rgb(it % 256, (it / 480) % 256, (it * 7) % 256) }
            val bitmap = Bitmap.createBitmap(px, 480, 640, Bitmap.Config.ARGB_8888)
            for (model in listOf("int8_640", "int8_480", "drq_640", "f32_640", "f32_480")) {
                for (threads in listOf(1, 2, 4)) {
                    try {
                        val det = CoinDetector(this, "bench/$model.tflite", threads = threads)
                        repeat(4) { det.detect(bitmap) }
                        val run = ArrayList<Double>()
                        val all = ArrayList<Double>()
                        repeat(20) {
                            val t = System.nanoTime()
                            det.detect(bitmap)
                            all += (System.nanoTime() - t) / 1e6
                            run += det.lastRunMs
                        }
                        det.close()
                        out(String.format(Locale.US, "%s is_parcacigi=%d model=%.0f ms toplam=%.0f ms en_yavas=%.0f ms",
                            model, threads, run.sorted()[10], all.sorted()[10], all.max()))
                    } catch (e: Throwable) {
                        out("$model is_parcacigi=$threads HATA ${e.message}")
                    }
                    Thread.sleep(1500)
                }
            }
            out("BITTI")
        }
    }
}
