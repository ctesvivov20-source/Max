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
    private lateinit var tvHeard: TextView
    private lateinit var switchAlwaysListen: Switch
    private lateinit var cyberpunkMicView: CyberpunkMicView
    private lateinit var tts: TextToSpeech
    private lateinit var commandReceiver: BroadcastReceiver
    private lateinit var micStateReceiver: BroadcastReceiver
    private lateinit var heardTextReceiver: BroadcastReceiver

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        tvHeard = findViewById(R.id.tvHeard)
        switchAlwaysListen = findViewById(R.id.switchAlwaysListen)
        cyberpunkMicView = findViewById(R.id.cyberpunkMicView)
        tts = TextToSpeech(this, this)

        requestPermissions()
        askForBatteryOptimization()
        
        val prefs = getSharedPreferences("MaxPrefs", Context.MODE_PRIVATE)
        val isAlwaysListening = prefs.getBoolean("always_listen", false)
        switchAlwaysListen.isChecked = isAlwaysListening
        if (isAlwaysListening) {
            tvStatus.text = "LISTENING..."
            tvStatus.setTextColor(0xFF00FF41.toInt())
        }

        switchAlwaysListen.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("always_listen", isChecked).apply()
            val intent = Intent(this, VoiceService::class.java)
            if (isChecked) {
                startForegroundService(intent)
                tvStatus.text = "LOADING MODEL..."
                tvStatus.setTextColor(0xFF00FF41.toInt())
            } else {
                stopService(intent)
                tvStatus.text = "SYSTEM OFFLINE"
                tvStatus.setTextColor(0xFFFF003C.toInt())
                cyberpunkMicView.setListening(false)
                tvHeard.text = ""
            }
        }

        findViewById<Button>(R.id.btnSettings).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        
        commandReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                intent?.getStringExtra("command")?.let { processCommand(it) }
            }
        }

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

        // Vosk যা শুনছে তা স্ক্রিনে দেখানোর রিসিভার
        heardTextReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val text = intent?.getStringExtra("text") ?: ""
                tvHeard.text = "Heard: $text"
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

    private fun processCommand(cmd: String) {
        // Vosk মাঝে মাঝে 'flash light' লিখে, তাই স্মার্ট চেক
        when {
            cmd.contains("flashlight") || cmd.contains("flash light") || cmd.contains("torch") -> {
                if (cmd.contains("on")) { toggleFlashlight(true); speak("Flashlight on") }
                else if (cmd.contains("off")) { toggleFlashlight(false); speak("Flashlight off") }
            }
            cmd.contains("battery") || cmd.contains("charge") -> { getBattery() }
            cmd.contains("volume up") || cmd.contains("increase volume") -> { adjustVolume(true); speak("Volume up") }
            cmd.contains("volume down") || cmd.contains("decrease volume") -> { adjustVolume(false); speak("Volume down") }
            
            cmd.contains("go home") || cmd.contains("home screen") -> { checkAccessibility { MyAccessibilityService.instance?.goHome(); speak("Going home") } }
            cmd.contains("go back") -> { checkAccessibility { MyAccessibilityService.instance?.goBack(); speak("Going back") } }
            cmd.contains("lock screen") || cmd.contains("lock phone") -> { checkAccessibility { MyAccessibilityService.instance?.lockScreen(); speak("Locking") } }
            cmd.contains("scroll up") || cmd.contains("previous") -> { checkAccessibility { MyAccessibilityService.instance?.scroll(false); speak("Scrolling up") } }
            cmd.contains("scroll down") || cmd.contains("next") -> { checkAccessibility { MyAccessibilityService.instance?.scroll(true); speak("Scrolling down") } }
            
            cmd.contains("play music") || cmd.contains("play song") -> { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY); speak("Playing") }
            cmd.contains("pause music") || cmd.contains("pause song") -> { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE); speak("Paused") }
            
            cmd.contains("open settings") -> { startActivity(Intent(Settings.ACTION_SETTINGS)); speak("Opening settings") }
            cmd.startsWith("open ") -> { openAppByName(cmd.replace("open ", "").trim()) }
            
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
            registerReceiver(heardTextReceiver, IntentFilter("MAX_HEARD_TEXT"), Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(commandReceiver, IntentFilter("MAX_COMMAND"))
            registerReceiver(micStateReceiver, IntentFilter("MAX_MIC_STATE"))
            registerReceiver(heardTextReceiver, IntentFilter("MAX_HEARD_TEXT"))
        }
    }

    override fun onPause() {
        super.onPause()
        try { 
            unregisterReceiver(commandReceiver) 
            unregisterReceiver(micStateReceiver)
            unregisterReceiver(heardTextReceiver)
        } catch (e: Exception) {}
    }

    override fun onDestroy() {
        tts.shutdown()
        super.onDestroy()
    }
}
