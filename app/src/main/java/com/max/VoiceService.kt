package com.max

import android.app.*
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.SpeechService
import org.vosk.android.RecognitionListener
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URL
import java.util.Locale
import java.util.zip.ZipInputStream

class VoiceService : Service() {
    private var speechService: SpeechService? = null
    private var model: Model? = null
    private val CHANNEL_ID = "max_channel"
    private val NOTIFICATION_ID = 1
    private val MODEL_URL = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip"

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification("Initializing..."))
        
        Thread {
            prepareAndLoadModel()
        }.start()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Max Assistant", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(status: String): Notification {
        val stopIntent = Intent(this, VoiceService::class.java).apply { action = "STOP_SERVICE" }
        val stopPendingIntent = PendingIntent.getService(this, 0, stopIntent, PendingIntent.FLAG_IMMUTABLE)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Max Assistant")
            .setContentText(status)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPendingIntent)
            .build()
    }

    private fun updateNotification(status: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(status))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP_SERVICE") {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun prepareAndLoadModel() {
        val modelDir = File(filesDir, "vosk-model-small-en-us-0.15")
        
        if (!modelDir.exists() || modelDir.list()?.isEmpty() == true) {
            try {
                updateNotification("Downloading Model (41MB)...")
                val zipFile = File(filesDir, "model.zip")
                URL(MODEL_URL).openStream().use { input ->
                    FileOutputStream(zipFile).use { output -> input.copyTo(output) }
                }
                updateNotification("Extracting Model...")
                unzip(zipFile, filesDir)
                zipFile.delete()
            } catch (e: Exception) {
                e.printStackTrace()
                updateNotification("Download failed.")
                return
            }
        }

        try {
            updateNotification("Loading Model...")
            model = Model(modelDir.absolutePath)
            startVoskListening()
        } catch (e: Exception) {
            e.printStackTrace()
            updateNotification("Failed to load model.")
        }
    }

    private fun unzip(zipFile: File, targetDir: File) {
        val zipInputStream = ZipInputStream(zipFile.inputStream())
        var zipEntry = zipInputStream.nextEntry
        while (zipEntry != null) {
            val file = File(targetDir, zipEntry.name)
            if (zipEntry.isDirectory) {
                file.mkdirs()
            } else {
                file.parentFile?.mkdirs()
                val fileOutputStream = FileOutputStream(file)
                zipInputStream.copyTo(fileOutputStream)
                fileOutputStream.close()
            }
            zipEntry = zipInputStream.nextEntry
        }
        zipInputStream.close()
    }

    private fun startVoskListening() {
        if (model == null || speechService != null) return

        val recognizer = Recognizer(model, 16000.0f)
        speechService = SpeechService(recognizer, 16000.0f)
        updateNotification("Listening for 'Max'...")

        val listener = object : RecognitionListener {
            override fun onPartialResult(hypothesis: String?) {
                if (hypothesis == null) return
                val json = JSONObject(hypothesis)
                if (json.has("partial")) {
                    val text = json.getString("partial").lowercase(Locale.getDefault())
                    // স্ক্রিনে দেখাবে Vosk কী শুনছে
                    val heardIntent = Intent("MAX_HEARD_TEXT")
                    heardIntent.putExtra("text", text)
                    sendBroadcast(heardIntent)
                    
                    if (text.contains("max")) {
                        sendMicState(true)
                    }
                }
            }

            override fun onResult(hypothesis: String?) {
                if (hypothesis == null) return
                val json = JSONObject(hypothesis)
                if (json.has("text")) {
                    val text = json.getString("text").lowercase(Locale.getDefault())
                    
                    val heardIntent = Intent("MAX_HEARD_TEXT")
                    heardIntent.putExtra("text", text)
                    sendBroadcast(heardIntent)

                    if (text.contains("max")) {
                        val command = text.substringAfter("max").trim()
                        if (command.isNotEmpty()) {
                            val broadcast = Intent("MAX_COMMAND")
                            broadcast.putExtra("command", command)
                            sendBroadcast(broadcast)
                        }
                    }
                }
                // এখানে sendMicState(false) দেব না, যাতে UI 'PROCESSING' এ আটকে না থাকে
            }

            override fun onFinalResult(hypothesis: String?) {}
            override fun onError(exception: Exception?) { exception?.printStackTrace() }
            override fun onTimeout() {}
        }

        speechService?.startListening(listener)
        sendMicState(true)
    }

    private fun sendMicState(isOn: Boolean) {
        val intent = Intent("MAX_MIC_STATE")
        intent.putExtra("is_on", isOn)
        sendBroadcast(intent)
    }

    override fun onDestroy() {
        speechService?.stop()
        speechService?.shutdown()
        model?.close()
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}
