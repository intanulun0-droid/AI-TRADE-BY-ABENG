package com.elitebot.analyst

import android.net.Uri
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.elitebot.analyst.databinding.ActivityMainBinding
import com.elitebot.analyst.network.RetrofitClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.FileOutputStream

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var selectedImageUri: Uri? = null

    private val pairs = listOf(
        "XAUUSD", "BTCUSD", "EURUSD", "GBPUSD", "USDJPY",
        "AUDUSD", "USDCAD", "USDCHF", "NZDUSD"
    )
    private val modes = listOf("Balanced")

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedImageUri = uri
            binding.ivChartPreview.setImageURI(uri)
            binding.tvSelectedFile.text = "Gambar dipilih: ${uri.lastPathSegment ?: "chart"}"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.spPair.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            pairs
        )
        binding.spMode.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            modes
        )

        binding.btnPickImage.setOnClickListener {
            pickImageLauncher.launch("image/*")
        }

        binding.btnAnalyze.setOnClickListener {
            val uri = selectedImageUri
            if (uri == null) {
                Toast.makeText(this, "Pilih screenshot chart terlebih dahulu.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val pair = binding.spPair.selectedItem?.toString() ?: "XAUUSD"
            val mode = binding.spMode.selectedItem?.toString() ?: "Balanced"
            analyzeSelectedChart(uri, pair, mode)
        }
    }

    private fun analyzeSelectedChart(uri: Uri, pair: String, mode: String) {
        setLoading(true)
        lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val tempFile = uriToTempFile(uri)
                    val mimeType = contentResolver.getType(uri) ?: "image/png"
                    val requestFile = tempFile.asRequestBody(mimeType.toMediaTypeOrNull())
                    val imagePart = MultipartBody.Part.createFormData("image", tempFile.name, requestFile)

                    val pairPart = pair.toRequestBody("text/plain".toMediaTypeOrNull())
                    val modePart = mode.toRequestBody("text/plain".toMediaTypeOrNull())

                    RetrofitClient.api.analyzeChart(imagePart, pairPart, modePart)
                }

                binding.tvResult.text = buildString {
                    appendLine("Pair: ${result.pair} | Mode: ${result.mode}")
                    appendLine("Sinyal: ${result.signal} (${result.confidence}%)")
                    appendLine("Entry: ${result.entry}")
                    appendLine("SL: ${result.sl}")
                    appendLine("TP1: ${result.tp1} | TP2: ${result.tp2} | TP3: ${result.tp3}")
                    appendLine()
                    appendLine("Alasan Teknikal:")
                    appendLine(result.alasanTeknikal)
                    appendLine()
                    appendLine("Syarat Konfirmasi:")
                    appendLine(result.syaratKonfirmasi)
                    appendLine()
                    append(result.disclaimer)
                }
            } catch (e: Exception) {
                binding.tvResult.text = "Gagal menganalisis chart: ${e.localizedMessage ?: e.message}"
            } finally {
                setLoading(false)
            }
        }
    }

    private fun uriToTempFile(uri: Uri): File {
        val tempFile = File.createTempFile("chart_upload_", ".png", cacheDir)
        contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(tempFile).use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("Tidak dapat membaca file gambar.")
        return tempFile
    }

    private fun setLoading(isLoading: Boolean) {
        binding.btnAnalyze.isEnabled = !isLoading
        binding.btnPickImage.isEnabled = !isLoading
        binding.tvStatus.text = if (isLoading) "Menganalisis chart..." else "Siap menganalisis"
    }
}