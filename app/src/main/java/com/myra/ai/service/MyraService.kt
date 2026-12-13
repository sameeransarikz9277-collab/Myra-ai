package com.myra.ai.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.myra.ai.accessibility.MyraAccessibilityService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MyraService : Service(), TextToSpeech.OnInitListener {

    companion object {
        var lastHeard = ""
        var lastReply = ""
        var running = false
    }

    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speaking = false

    private val wakeWords = listOf("myra", "maira", "mira", "मायरा", "मीरा", "माइरा", "मैरा")

    private val aliases = mapOf(
        "व्हाट्सएप" to "whatsapp", "व्हाट्सऐप" to "whatsapp",
        "यूट्यूब" to "youtube", "क्रोम" to "chrome", "कैमरा" to "camera",
        "सेटिंग" to "settings", "इंस्टाग्राम" to "instagram",
        "टेलीग्राम" to "telegram", "जीमेल" to "gmail",
        "गैलरी" to "gallery", "मैप्स" to "maps", "फोन" to "phone"
    )

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onPartialResults(partialResults: Bundle?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onError(error: Int) {
            if (!speaking) handler.postDelayed({ listen() }, 700)
        }

        override fun onResults(results: Bundle?) {
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
            if (text.isNullOrBlank()) listen() else handle(text)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val n = buildNotification()
        if (Build.VERSION.SDK_INT >= 30) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(1, n)
        }
        tts = TextToSpeech(this, this)
        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this)
            recognizer?.setRecognitionListener(listener)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        running = true
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        recognizer?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            listen()
            return
        }
        tts?.setLanguage(Locale("hi", "IN"))
        tts?.setPitch(1.2f)
        tts?.voices
            ?.firstOrNull { it.locale.language == "hi" && it.name.contains("female", true) }
            ?.let { tts?.setVoice(it) }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                speaking = false
                handler.postDelayed({ listen() }, 400)
            }
            override fun onError(utteranceId: String?) {
                speaking = false
                handler.postDelayed({ listen() }, 400)
            }
        })
        ttsReady = true
        reply("नमस्ते, मैं मायरा हूँ। बताइए, क्या करना है?")
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("myra", "Myra AI", NotificationManager.IMPORTANCE_LOW)
        )
        return Notification.Builder(this, "myra")
            .setContentTitle("Myra AI")
            .setContentText("मायरा सुन रही है...")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .build()
    }

    private fun listen() {
        if (!running || speaking) return
        handler.post {
            recognizer?.cancel()
            val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            }
            recognizer?.startListening(i)
        }
    }

    private fun reply(text: String) {
        lastReply = text
        speaking = true
        handler.post { recognizer?.cancel() }
        if (ttsReady) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "myra")
        } else {
            speaking = false
            listen()
        }
    }

    private fun handle(text: String) {
        val t = text.lowercase(Locale.getDefault())
        val wake = wakeWords.firstOrNull { t.contains(it) }
        if (wake == null) {
            listen()
            return
        }
        lastHeard = text
        val cmd = t.replace(wake, "").trim()
        if (cmd.isEmpty()) reply("जी, बोलिए") else reply(execute(cmd))
    }

    private fun has(cmd: String, vararg words: String) = words.any { cmd.contains(it) }

    private fun need(
        acc: MyraAccessibilityService?,
        block: (MyraAccessibilityService) -> String
    ): String =
        if (acc == null) "पहले Accessibility permission चालू कीजिए" else block(acc)

    private fun execute(cmd: String): String {
        val acc = MyraAccessibilityService.instance
        return when {
            has(cmd, "खोल", "kholo", "open") -> openApp(cmd)
            has(cmd, "वॉल्यूम", "आवाज", "volume") && has(cmd, "बढ़", "badh", "up", "ज्यादा") -> volume(true)
            has(cmd, "वॉल्यूम", "आवाज", "volume") && has(cmd, "कम", "kam", "down") -> volume(false)
            has(cmd, "होम", "home") -> need(acc) { it.goHome(); "ठीक है, होम पर आ गई" }
            has(cmd, "पीछे", "peeche", "back") -> need(acc) { it.goBack(); "ठीक है, पीछे आ गई" }
            has(cmd, "रीसेंट", "recent") -> need(acc) { it.openRecents(); "रीसेंट ऐप्स खोल दिए" }
            has(cmd, "नीचे", "neeche", "down") -> need(acc) { it.scroll(true); "नीचे स्क्रॉल कर दिया" }
            has(cmd, "ऊपर", "upar", "up") -> need(acc) { it.scroll(false); "ऊपर स्क्रॉल कर दिया" }
            has(cmd, "समय", "टाइम", "time") ->
                "अभी " + SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Date()) + " हुए हैं"
            has(cmd, "बैटरी", "battery") -> battery()
            else -> "माफ़ कीजिए, मुझे ये समझ नहीं आया"
        }
    }

    private fun volume(up: Boolean): String {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
            AudioManager.FLAG_SHOW_UI
        )
        return if (up) "आवाज़ बढ़ा दी" else "आवाज़ कम कर दी"
    }

    private fun battery(): String {
        val bm = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val p = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return "बैटरी $p प्रतिशत है"
    }

    private fun openApp(cmd: String): String {
        var name = cmd
        for (w in listOf("खोल दो", "खोलो", "खोल", "kholo", "open")) name = name.replace(w, "")
        name = name.trim()
        if (name.isEmpty()) return "कौन सा ऐप खोलूँ?"
        aliases.forEach { (k, v) -> if (name.contains(k)) name = v }

        val pm = packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val match = pm.queryIntentActivities(launcher, 0)
            .firstOrNull { it.loadLabel(pm).toString().lowercase().contains(name) }
            ?: return "मुझे $name ऐप नहीं मिला"
        val i = pm.getLaunchIntentForPackage(match.activityInfo.packageName)
            ?: return "मैं $name नहीं खोल पाई"
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val starter: Context = MyraAccessibilityService.instance ?: this
        starter.startActivity(i)
        return "$name खोल रही हूँ"
    }
}
