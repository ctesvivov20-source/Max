package com.max

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.KeyEvent
import android.widget.Button
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var tvStatus: TextView
    private lateinit var switchAlwaysListen: Switch
    private lateinit var cyberpunkMicView: CyberpunkMicView
    private lateinit var speechRecognizer: SpeechRecognizer
    private lateinit var tts: TextToSpeech
    private lateinit var commandReceiver: BroadcastReceiver
    private lateinit var micStateReceiver: BroadcastReceiver

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        switchAlwaysListen = findViewById(R.id.switchAlwaysListen)
        cyberpunkMicView = findViewById(R.id.cyberpunkMicView)
        tts = TextToSpeech(this, this)

        requestPermissions()
        askForBatteryOptimization()
        setupSpeechRecognizer()
        
        val prefs = getSharedPreferences("MaxPrefs", Context.MODE_PRIVATE)
        val isAlwaysListening = prefs.getBoolean("always_listen", false)
        switchAlwaysListen.isChecked = isAlwaysListening
        if (isAlwaysListening) {
            tvStatus.text = "LISTENING..."
            tvStatus.setTextColor(0xFF00FF41.toInt()) // Green
        }

        switchAlwaysListen.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("always_listen", isChecked).apply()
            val intent = Intent(this, VoiceService::class.java)
            if (isChecked) {
                startForegroundService(intent)
                tvStatus.text = "LISTENING..."
                tvStatus.setTextColor(0xFF00FF41.toInt())
            } else {
                stopService(intent)
                tvStatus.text = "SYSTEM OFFLINE"
                tvStatus.setTextColor(0xFFFF003C.toInt()) // Red
                cyberpunkMicView.setListening(false)
            }
        }

        findViewById<Button>(R.id.btnSettings).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        
        // কমান্ড রিসিভার
        commandReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                intent?.getStringExtra("command")?.let { processCommand(it) }
            }
        }

        // মাইক অন/অফ স্টেট রিসিভার (UI অ্যানিমেশনের জন্য)
        micStateReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val isOn = intent?.getBooleanExtra("is_on", false) ?: false
                cyberpunkMicView.setListening(isOn)
                if (isOn) {
                    tvStatus.text = "LISTENING..."
                    tvStatus.setTextColor(0xFF00FF41.toInt())
                } else {
                    tvStatus.text = "PROCESSING..."
                    tvStatus.setTextColor(0xFFFF003C.toInt())
                }
            }
        }
    }

    private fun askForBatteryOptimization() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
            intent.data = Uri.parse("package:$packageName")
            startActivity(intent)
        }
    }

    private fun requestPermissions() {
        val permissions = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        ActivityCompat.requestPermissions(this, permissions.toTypedArray(), 1)
    }

    private fun setupSpeechRecognizer() {
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
        speechRecognizer.setRecognitionListener(object : android.speech.RecognitionListener {
            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (!matches.isNullOrEmpty()) {
                    tvStatus.text = "You: ${matches[0]}"
                    processCommand(cleanCommand(matches[0]))
                }
            }
            override fun onError(error: Int) { tvStatus.text = "Try again." }
            override fun onReadyForSpeech(params: Bundle?) { tvStatus.text = "Listening..." }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
    }

    private fun cleanCommand(rawCmd: String): String {
        return rawCmd.lowercase(Locale.getDefault())
            .replace(Regex("[^a-z0-9\\s]"), "") 
            .replace("\\s+".toRegex(), " ") 
            .trim()
    }

    private fun processCommand(cmd: String) {
        when {
            cmd.contains("flashlight on") || cmd.contains("flash light on") || cmd.contains("torch on") -> {
                toggleFlashlight(true); speak("Flashlight on")
            }
            cmd.contains("flashlight off") || cmd.contains("flash light off") || cmd.contains("torch off") -> {
                toggleFlashlight(false); speak("Flashlight off")
            }
            cmd.contains("battery") -> { getBattery() }
            cmd.contains("volume up") || cmd.contains("increase volume") -> { adjustVolume(true); speak("Volume up") }
            cmd.contains("volume down") || cmd.contains("decrease volume") -> { adjustVolume(false); speak("Volume down") }
            
            cmd.contains("go home") || cmd.contains("home screen") -> { checkAccessibility { MyAccessibilityService.instance?.goHome(); speak("Going home") } }
            cmd.contains("go back") -> { checkAccessibility { MyAccessibilityService.instance?.goBack(); speak("Going back") } }
            cmd.contains("lock screen") || cmd.contains("lock phone") -> { checkAccessibility { MyAccessibilityService.instance?.lockScreen(); speak("Locking") } }
            cmd.contains("scroll up") || cmd.contains("previous") -> { checkAccessibility { MyAccessibilityService.instance?.scroll(false); speak("Scrolling up") } }
            cmd.contains("scroll down") || cmd.contains("next") -> { checkAccessibility { MyAccessibilityService.instance?.scroll(true); speak("Scrolling down") } }
            
            cmd.contains("play music") || cmd.contains("play song") -> { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY); speak("Playing") }
            cmd.contains("pause music") || cmd.contains("pause song") -> { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE); speak("Paused") }
            cmd.contains("next song") -> { sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT); speak("Next song") }
            
            cmd.contains("open settings") -> { startActivity(Intent(Settings.ACTION_SETTINGS)); speak("Opening settings") }
            cmd.startsWith("open ") -> { openAppByName(cmd.replace("open ", "").trim()) }
            
            cmd.contains("alarm") -> { setAlarm(cmd) }
            else -> speak("Sorry, I didn't understand.")
        }
    }

    private fun checkAccessibility(action: () -> Unit) {
        if (MyAccessibilityService.instance != null) {
            action()
        } else {
            speak("Please enable screen control first.")
        }
    }

    private fun setAlarm(cmd: String) {
        val regex = Regex("(\\d{1,2})[:\\s]?(\\d{2})?\\s*(am|pm)")
        val match = regex.find(cmd)
        
        if (match != null) {
            var hour = match.groupValues[1].toIntOrNull() ?: 7
            var minute = match.groupValues[2].toIntOrNull() ?: 0
            val amPm = match.groupValues[3].lowercase()
            
            if (amPm == "pm" && hour < 12) hour += 12
            if (amPm == "am" && hour == 12) hour = 0

            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour)
                putExtra(AlarmClock.EXTRA_MINUTES, minute)
                putExtra(AlarmClock.EXTRA_MESSAGE, "Max Voice Alarm")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                startActivity(intent)
                speak("Setting alarm for $hour $minute")
            } catch (e: Exception) {
                speak("Cannot set alarm.")
            }
        } else {
            speak("Please say the time clearly.")
        }
    }

    private fun openAppByName(appName: String) {
        val pm = packageManager
        val packages = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        for (pkg in packages) {
            if (pm.getApplicationLabel(pkg).toString().lowercase().contains(appName)) {
                val intent = pm.getLaunchIntentForPackage(pkg.packageName)
                if (intent != null) { startActivity(intent); speak("Opening $appName"); return }
            }
        }
        speak("App not found.")
    }

    private fun sendMediaKey(keyCode: Int) {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    private fun toggleFlashlight(turnOn: Boolean) {
        try {
            val cameraManager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            cameraManager.setTorchMode(cameraManager.cameraIdList[0], turnOn)
        } catch (e: Exception) {}
    }

    private fun adjustVolume(up: Boolean) {
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
    }

    private fun getBattery() {
        val bm = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        speak("Battery is at ${bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)} percent")
    }

    private fun speak(text: String) {
        tvStatus.text = text
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "")
    }

    override fun onInit(status: Int) { if (status == TextToSpeech.SUCCESS) tts.language = Locale.US }

    override fun onResume() {
        super.onResume()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(commandReceiver, IntentFilter("MAX_COMMAND"), Context.RECEIVER_NOT_EXPORTED)
            registerReceiver(micStateReceiver, IntentFilter("MAX_MIC_STATE"), Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(commandReceiver, IntentFilter("MAX_COMMAND"))
            registerReceiver(micStateReceiver, IntentFilter("MAX_MIC_STATE"))
        }
    }

    override fun onPause() {
        super.onPause()
        try { 
            unregisterReceiver(commandReceiver) 
            unregisterReceiver(micStateReceiver)
        } catch (e: Exception) {}
    }

    override fun onDestroy() {
        speechRecognizer.destroy()
        tts.shutdown()
        super.onDestroy()
    }
}
