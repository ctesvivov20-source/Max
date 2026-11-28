package com.max

import android.app.*
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import java.util.Locale

class VoiceService : Service() {
    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false
    private val CHANNEL_ID = "max_channel"
    private val NOTIFICATION_ID = 1
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var recognizerIntent: Intent

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        prepareRecognizerIntent()
        
        // সার্ভিস চালু হওয়ার ১ সেকেন্ড পর মাইক চালু হবে
        handler.postDelayed({ startListening() }, 1000)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Max Assistant", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, VoiceService::class.java).apply { action = "STOP_SERVICE" }
        val stopPendingIntent = PendingIntent.getService(this, 0, stopIntent, PendingIntent.FLAG_IMMUTABLE)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Max is listening...")
            .setContentText("Say 'Max' followed by your command.")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop Listening", stopPendingIntent)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP_SERVICE") {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun prepareRecognizerIntent() {
        recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            
            // ⏱️ মাইক বেশিক্ষণ খোলা রাখার সেটিংস (৮ সেকেন্ড)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 8000)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 8000)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 8000)
        }
    }

    private fun startListening() {
        if (isListening) return

        // প্রতিবার নতুন করে তৈরি করা হচ্ছে যাতে সিস্টেম ব্লক না করে
        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    if (!matches.isNullOrEmpty()) {
                        handleCommand(matches[0].lowercase(Locale.getDefault()))
                    }
                    isListening = false
                    sendMicState(false)
                    scheduleRestart()
                }

                override fun onError(error: Int) {
                    isListening = false
                    sendMicState(false)
                    scheduleRestart() 
                }

                override fun onReadyForSpeech(params: Bundle?) { 
                    isListening = true 
                    sendMicState(true) // UI আপডেট: অন
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { 
                    isListening = false 
                    sendMicState(false)
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }

        isListening = true
        speechRecognizer?.startListening(recognizerIntent)
    }

    private fun handleCommand(text: String) {
        // শুধুমাত্র "max" শব্দটি থাকলেই কমান্ডটি ধরবে
        if (text.contains("max")) {
            val command = text.substringAfter("max").trim()
            if (command.isNotEmpty()) {
                val broadcast = Intent("MAX_COMMAND")
                broadcast.putExtra("command", command)
                sendBroadcast(broadcast)
            }
        }
    }

    private fun sendMicState(isOn: Boolean) {
        val intent = Intent("MAX_MIC_STATE")
        intent.putExtra("is_on", isOn)
        sendBroadcast(intent)
    }

    private fun scheduleRestart() {
        // মাইক বন্ধ হওয়ার পর ১ সেকেন্ড অপেক্ষা করে আবার চালু হবে
        handler.postDelayed({ startListening() }, 1000)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        speechRecognizer?.destroy()
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}
