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
            // এটি অ্যাপকে বাধ্য করবে ইন্টারনেটের বদলে ফোনের অফলাইন ভয়েস ব্যবহার করতে
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }
    }

    private fun startListening() {
        if (isListening) return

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
                    // এরর কোড চেক করা (Busy হলে বেশি সময় দেবে)
                    if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || error == SpeechRecognizer.ERROR_CLIENT) {
                        handler.postDelayed({ startListening() }, 3000) // ৩ সেকেন্ড অপেক্ষা
                    } else {
                        scheduleRestart() 
                    }
                }

                override fun onReadyForSpeech(params: Bundle?) { 
                    isListening = true 
                    sendMicState(true) 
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
        handler.postDelayed({ startListening() }, 1500) // ১.৫ সেকেন্ড অপেক্ষা
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        speechRecognizer?.destroy()
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}
