package com.ytd.app

import android.content.Intent
import android.os.Bundle
import android.os.Environment
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.RadioGroup
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : AppCompatActivity() {

    private val videoOptions = listOf(
        "Best" to "bv*+ba/b",
        "2160p" to "bv*[height<=2160]+ba/b[height<=2160]/bv*+ba/b",
        "1080p" to "bv*[height<=1080]+ba/b[height<=1080]/bv*+ba/b",
        "720p" to "bv*[height<=720]+ba/b[height<=720]/bv*+ba/b",
        "480p" to "bv*[height<=480]+ba/b[height<=480]/bv*+ba/b",
        "360p" to "bv*[height<=360]+ba/b[height<=360]/bv*+ba/b"
    )
    private val audioOptions = listOf("mp3", "m4a", "opus", "flac", "wav")

    private var isEngineReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        Thread.setDefaultUncaughtExceptionHandler { _, throwable ->
            try {
                val logDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "YTD"
                ).apply { mkdirs() }
                File(logDir, "crash.txt").writeText(throwable.stackTraceToString())
            } catch (_: Exception) {
            }
        }

        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val etUrl = findViewById<EditText>(R.id.etUrl)
        val rgMode = findViewById<RadioGroup>(R.id.rgMode)
        val spFormat = findViewById<Spinner>(R.id.spFormat)
        val btnDownload = findViewById<Button>(R.id.btnDownload)
        val progressBar = findViewById<ProgressBar>(R.id.progressBar)
        val tvStatus = findViewById<TextView>(R.id.tvStatus)

        fun loadSpinner(isVideo: Boolean) {
            val labels = if (isVideo) videoOptions.map { it.first } else audioOptions
            spFormat.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
        }
        loadSpinner(true)

        rgMode.setOnCheckedChangeListener { _, checkedId ->
            loadSpinner(checkedId == R.id.rbVideo)
        }

        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            intent.getStringExtra(Intent.EXTRA_TEXT)?.let { etUrl.setText(it) }
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                YoutubeDL.getInstance().init(applicationContext)
                FFmpeg.getInstance().init(applicationContext)
                isEngineReady = true
                withContext(Dispatchers.Main) { tvStatus.text = "Mesin siap" }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { tvStatus.text = "Gagal init: ${e.message}" }
            }
        }

        btnDownload.setOnClickListener {
            val url = etUrl.text.toString().trim()
            if (url.isEmpty()) {
                tvStatus.text = "Masukkan URL dulu"
                return@setOnClickListener
            }
            if (!isEngineReady) {
                tvStatus.text = "Mesin masih dimuat..."
                return@setOnClickListener
            }

            val isVideo = rgMode.checkedRadioButtonId == R.id.rbVideo
            val selectedIndex = spFormat.selectedItemPosition
            val outDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "YTD"
            ).apply { mkdirs() }

            val request = YoutubeDLRequest(url).apply {
                if (isVideo) {
                    val fmt = videoOptions[selectedIndex].second
                    addOption("-f", fmt)
                    addOption("--merge-output-format", "mp4")
                    addOption("-o", "${outDir.absolutePath}/%(title)s [%(height)sp].%(ext)s")
                } else {
                    val ext = audioOptions[selectedIndex]
                    addOption("-x")
                    addOption("--audio-format", ext)
                    addOption("--audio-quality", "0")
                    addOption("-o", "${outDir.absolutePath}/%(title)s.%(ext)s")
                }
            }

            btnDownload.isEnabled = false
            progressBar.progress = 0
            tvStatus.text = "Mengunduh..."

            CoroutineScope(Dispatchers.IO).launch {
                try {
                    YoutubeDL.getInstance().execute(request) { progress, _, line ->
                        runOnUiThread {
                            progressBar.progress = progress.toInt().coerceIn(0, 100)
                            tvStatus.text = line ?: "Progress: ${progress.toInt()}%"
                        }
                    }
                    withContext(Dispatchers.Main) {
                        tvStatus.text = "Selesai -> ${outDir.absolutePath}"
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        tvStatus.text = "Error: ${e.message}"
                    }
                } finally {
                    withContext(Dispatchers.Main) { btnDownload.isEnabled = true }
                }
            }
        }
    }
}
