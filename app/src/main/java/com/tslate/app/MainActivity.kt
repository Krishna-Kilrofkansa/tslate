package com.tslate.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.tslate.app.audio.AudioRecorder
import com.tslate.app.normalization.TextNormalizer
import com.tslate.app.translation.Translator
import com.tslate.app.tts.Speaker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private lateinit var audioRecorder: AudioRecorder
    private lateinit var textNormalizer: TextNormalizer
    private lateinit var translator: Translator
    private lateinit var speaker: Speaker

    private var hasRecordPermission by mutableStateOf(false)

    private val requestPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted: Boolean ->
            hasRecordPermission = isGranted
        }

    private var whisperContext: com.whispercpp.whisper.WhisperContext? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        audioRecorder = AudioRecorder()
        textNormalizer = TextNormalizer()
        translator = Translator()
        speaker = Speaker(this)
        // Deploy NLLB CT2 model (see docs/nllb-integration-plan.md):
        //   scripts\deploy_nllb_adb.ps1
        val nllbDir = java.io.File(filesDir, Translator.MODEL_SUBDIR)
        val spmFile = java.io.File(nllbDir, Translator.SPM_FILENAME)
        try {
            translator.loadModel(nllbDir.absolutePath, spmFile.absolutePath)
            if (!translator.isLoaded) {
                Log.e("MainActivity", "NLLB not loaded — missing ${nllbDir.absolutePath}")
            }
        } catch (e: Exception) {
            Log.e("MainActivity", "Failed to load NLLB model", e)
        }

        // Initialize Whisper
        try {
            val whisperModelPath = java.io.File(filesDir, "ggml-tiny.bin").absolutePath
            if (java.io.File(whisperModelPath).exists()) {
                whisperContext = com.whispercpp.whisper.WhisperContext.createContextFromFile(whisperModelPath)
                Log.i("MainActivity", "Whisper model loaded successfully")
            } else {
                Log.e("MainActivity", "Whisper model not found at $whisperModelPath")
            }
        } catch (e: Exception) {
            Log.e("MainActivity", "Failed to load Whisper model", e)
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            hasRecordPermission = true
        } else {
            requestPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }

        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(0xFF121212)
                ) {
                    MainScreen(
                        hasPermission = hasRecordPermission,
                        onRecordStart = { audioRecorder.startRecording() },
                        onRecordStop = { 
                            val audioData = audioRecorder.stopRecording()
                            lifecycleScope.launch(Dispatchers.Main) {
                                processAudio(audioData)
                            }
                        }
                    )
                }
            }
        }
    }

    private var recognizedText by mutableStateOf("")
    private var translatedText by mutableStateOf("")

    private suspend fun processAudio(audioData: FloatArray) {
        if (whisperContext == null) {
            recognizedText = "Whisper model not loaded"
            return
        }
        
        Log.d("MainActivity", "Starting Whisper transcription...")
        val whisperStartTime = System.currentTimeMillis()
        val transcribed = whisperContext!!.transcribeData(audioData, printTimestamp = false).trim()
        val whisperTime = System.currentTimeMillis() - whisperStartTime
        Log.d("MainActivity", "Transcribed: $transcribed (took ${whisperTime}ms)")
        
        // 1. Normalize
        val normalized = textNormalizer.normalize(transcribed)
        recognizedText = normalized
        Log.d("MainActivity", "Normalized: $normalized")
        
        if (normalized.isEmpty()) return

        // 2. Translate (NLLB outputs Kannada script directly)
        withContext(Dispatchers.IO) {
            val startTime = System.currentTimeMillis()
            val srcLang = Translator.resolveSrcLang(normalized)
            val translatedKannada = translator.translate(normalized, srcLang)
            val translationTime = System.currentTimeMillis() - startTime

            withContext(Dispatchers.Main) {
                translatedText = translatedKannada
                Log.d(
                    "MainActivity",
                    "Translated ($srcLang -> kan_Knda): $translatedKannada (${translationTime}ms)"
                )
                speaker.speak(translatedKannada)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        translator.release()
        speaker.release()
        lifecycleScope.launch {
            whisperContext?.release()
        }
    }

    @Composable
    fun MainScreen(
        hasPermission: Boolean,
        onRecordStart: () -> Unit,
        onRecordStop: () -> Unit
    ) {
        var isRecording by remember { mutableStateOf(false) }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "TSlate",
                color = Color.White,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 40.dp, bottom = 40.dp)
            )

            // Transcription Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(bottom = 16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E1E)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text("Hindi (Recognized)", color = Color.Gray, fontSize = 14.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = recognizedText.ifEmpty { "..." },
                        color = Color.White,
                        fontSize = 20.sp
                    )
                }
            }

            // Translation Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(bottom = 40.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF2C2C2C)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text("Kannada (Translated)", color = Color.Gray, fontSize = 14.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = translatedText.ifEmpty { "..." },
                        color = Color(0xFFFFD700),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Record Button
            if (hasPermission) {
                val scale by animateFloatAsState(
                    targetValue = if (isRecording) 1.2f else 1.0f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
                )

                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(CircleShape)
                        .background(if (isRecording) Color.Red else Color(0xFF4CAF50))
                        .clickable {
                            isRecording = !isRecording
                            if (isRecording) onRecordStart() else onRecordStop()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isRecording) "■" else "●",
                        color = Color.White,
                        fontSize = 32.sp
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = if (isRecording) "Tap to stop" else "Tap to speak",
                    color = Color.Gray,
                    fontSize = 14.sp
                )
            } else {
                Text(
                    text = "Microphone permission required",
                    color = Color.Red
                )
            }
        }
    }
}
