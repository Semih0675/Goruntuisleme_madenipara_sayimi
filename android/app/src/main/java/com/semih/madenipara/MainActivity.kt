package com.semih.madenipara

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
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
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import com.semih.madenipara.databinding.ActivityMainBinding
import com.semih.madenipara.databinding.ItemCoinBinding
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var cameraExecutor: ExecutorService
    @Volatile private var detector: CoinDetector? = null
    private var styles: List<CoinStyle> = emptyList()
    private var coinViews: List<ItemCoinBinding> = emptyList()   // sınıf sırasıyla

    @Volatile private var frozen = false
    private var lastFrameTime = 0L
    private var lastBitmap: Bitmap? = null   // ekrandaki sonucun hesaplandığı kare

    private val turkish = Locale("tr", "TR")

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startCamera()
            else Toast.makeText(this, R.string.no_permission, Toast.LENGTH_LONG).show()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        keepClearOfSystemBars()

        cameraExecutor = Executors.newSingleThreadExecutor()

        detector = try {
            CoinDetector(this)
        } catch (e: Exception) {
            binding.countText.text = getString(R.string.model_missing) + "\n" + e.message
            null
        }
        detector?.let {
            createCoinViews(it)
            showSummary(emptyList(), it)
        }

        binding.freezeButton.setOnClickListener {
            frozen = !frozen && lastBitmap != null
            binding.freezeButton.setText(if (frozen) R.string.resume else R.string.freeze)
            // Telefon oynasa da halkalar paraların üstünde kalsın diye görüntü de donar
            binding.frozenImage.setImageBitmap(if (frozen) lastBitmap else null)
            binding.frozenImage.isVisible = frozen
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
        val warning = det.warning

        val now = SystemClock.uptimeMillis()
        val fps = if (lastFrameTime > 0) 1000.0 / (now - lastFrameTime) else 0.0
        lastFrameTime = now

        runOnUiThread {
            if (frozen) return@runOnUiThread
            lastBitmap = bitmap
            binding.overlay.setResults(results, styles, bitmap.width, bitmap.height)
            showSummary(results, det)
            showWarning(warning)
            binding.fpsText.isVisible = true
            binding.fpsText.text = String.format(Locale.US, "%.1f FPS · çıkarım %d ms", fps, inferenceMs)
        }
    }

    /** Durum ve gezinme çubukları yazıların ve düğmenin üstüne gelmesin. */
    private fun keepClearOfSystemBars() {
        val panelPadding = binding.panel.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            binding.panel.updatePadding(bottom = panelPadding + bars.bottom)
            binding.fpsText.translationY = bars.top.toFloat()
            insets
        }
    }

    /** Alttaki liste: her para türü için bir sütun, küçükten büyüğe. */
    private fun createCoinViews(det: CoinDetector) {
        styles = det.values.map { CoinStyle(it) }
        coinViews = styles.map { style ->
            ItemCoinBinding.inflate(layoutInflater, binding.breakdown, false).apply {
                name.text = style.name
                name.setTextColor(style.color)
            }
        }
        det.values.indices.sortedBy { det.values[it] }.forEach { binding.breakdown.addView(coinViews[it].root) }
    }

    private fun showWarning(warning: GaugeWarning?) {
        binding.warningText.isVisible = warning != null
        when (warning) {
            GaugeWarning.NO_LIRA -> binding.warningText.setText(R.string.warning_no_lira)
            GaugeWarning.TILTED -> binding.warningText.setText(R.string.warning_tilted)
            GaugeWarning.UNCLEAR -> binding.warningText.setText(R.string.warning_unclear)
            null -> Unit
        }
    }

    private fun showSummary(results: List<Detection>, det: CoinDetector) {
        binding.countText.text = if (results.isEmpty()) getString(R.string.waiting) else "${results.size} para"
        binding.totalText.text = String.format(turkish, "%.2f TL", results.sumOf { det.values[it.classId] })

        val counts = results.groupingBy { it.classId }.eachCount()
        coinViews.forEachIndexed { id, view ->
            val n = counts[id] ?: 0
            view.count.text = n.toString()
            view.root.alpha = if (n > 0) 1f else 0.35f
            // 5 TL az bulunur, listede yalnızca görüldüğünde yer kaplar
            view.root.isVisible = n > 0 || det.values[id] < 5.0
        }
    }

    private fun rotate(src: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return src
        val m = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    override fun onDestroy() {
        super.onDestroy()
        // Son kare hâlâ işleniyor olabilir: modeli aynı iş parçacığında, o kare bitince kapat
        cameraExecutor.execute {
            detector?.close()
            detector = null
        }
        cameraExecutor.shutdown()
    }
}
