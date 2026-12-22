package com.semih.madenipara

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import com.semih.madenipara.databinding.ActivityMainBinding
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var cameraExecutor: ExecutorService
    private var detector: CoinDetector? = null

    @Volatile private var frozen = false
    private var lastFrameTime = 0L

    private val turkish = Locale("tr", "TR")

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startCamera()
            else Toast.makeText(this, R.string.no_permission, Toast.LENGTH_LONG).show()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        cameraExecutor = Executors.newSingleThreadExecutor()

        detector = try {
            CoinDetector(this)
        } catch (e: Exception) {
            binding.totalText.setText(R.string.model_missing)
            binding.detailText.text = e.message
            null
        }

        binding.freezeButton.setOnClickListener {
            frozen = !frozen
            binding.freezeButton.setText(if (frozen) R.string.resume else R.string.freeze)
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun startCamera() {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            val provider = providerFuture.get()

            // Önizleme ve analiz aynı 4:3 oranda olsun ki kutular doğru yere çizilsin
            val selector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                .build()

            val preview = Preview.Builder().setResolutionSelector(selector).build().also {
                it.setSurfaceProvider(binding.previewView.surfaceProvider)
            }

            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(selector)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .build()
            analysis.setAnalyzer(cameraExecutor, ::analyze)

            provider.unbindAll()
            provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
        }, ContextCompat.getMainExecutor(this))
    }

    private fun analyze(image: ImageProxy) {
        val det = detector
        if (det == null || frozen) {
            image.close()
            return
        }
        val bitmap = image.use { rotate(it.toBitmap(), it.imageInfo.rotationDegrees) }
        val start = SystemClock.uptimeMillis()
        val results = det.detect(bitmap)
        val inferenceMs = SystemClock.uptimeMillis() - start

        val now = SystemClock.uptimeMillis()
        val fps = if (lastFrameTime > 0) 1000.0 / (now - lastFrameTime) else 0.0
        lastFrameTime = now

        runOnUiThread {
            if (frozen) return@runOnUiThread
            binding.overlay.setResults(results, det.labels, bitmap.width, bitmap.height)
            showSummary(results, det)
            binding.fpsText.text = String.format(Locale.US, "%.1f FPS · çıkarım %d ms", fps, inferenceMs)
        }
    }

    private fun showSummary(results: List<Detection>, det: CoinDetector) {
        if (results.isEmpty()) {
            binding.totalText.setText(R.string.waiting)
            binding.detailText.text = ""
            return
        }
        val total = results.sumOf { det.values[it.classId] }
        binding.totalText.text = String.format(turkish, "%d para · toplam %.2f TL", results.size, total)

        // "3 × 1 TL, 2 × 50 kr" gibi, değeri büyükten küçüğe
        binding.detailText.text = results.groupingBy { it.classId }.eachCount()
            .entries.sortedByDescending { det.values[it.key] }
            .joinToString(", ") { "${it.value} × ${det.labels[it.key]}" }
    }

    private fun rotate(src: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return src
        val m = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
        detector?.close()
    }
}
