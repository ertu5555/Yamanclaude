package com.example.assist

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.core.YamanRuntime
import com.example.data.LocalSmartHomeEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

private const val WAKE_TAG = "YamanWakeWordService"
private const val CHANNEL_ID = "yaman_wake_word_channel_silent_v2"
private const val NOTIFICATION_ID = 4109
private const val SAMPLE_RATE_HZ = 16_000

/**
 * Always-ready SILENT Foreground Microphone Service that listens for the "Yaman" wake word
 * even when the app is closed/swiped away and the device screen is locked.
 *
 * Uses a Two-Stage Silent Architecture so Android's SpeechRecognizer never plays annoying
 * continuous start/stop beeps:
 *  - Stage 1: Silent AudioRecord Voice Activity Detection (VAD) with zero system sounds.
 *  - Stage 2: Single brief SpeechRecognizer pass triggered ONLY when human speech is detected,
 *             with brief recognition-chime suppression automatically restored on ready/finish.
 */
class YamanWakeWordService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var speechRecognizer: SpeechRecognizer? = null
    private var vadJob: Job? = null
    private var overlayObserverJob: Job? = null
    private var partialWakeLock: PowerManager.WakeLock? = null

    @Volatile
    private var isRecognizerActive = false

    @Volatile
    private var isDestroyed = false

    @Volatile
    private var explicitStopRequested = false

    private var lastTriggerTimeMs = 0L
    private var mutedStreams: MutableList<Int> = mutableListOf()

    private val unmuteRunnable = Runnable {
        restoreMutedStreams()
    }

    private val startVadRunnable = Runnable {
        if (!isDestroyed) {
            startSilentVadLoop()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        acquireBackgroundPartialWakeLock()
        val runtime = YamanRuntime.get(applicationContext)
        runtime.setWakeWordServiceRunning(true)

        overlayObserverJob = serviceScope.launch {
            runtime.isOverlayActive.collect { overlayActive ->
                if (overlayActive) {
                    pauseAllListening()
                } else if (!isDestroyed) {
                    scheduleVadResume(delayMs = 500L)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            explicitStopRequested = true
            val runtime = YamanRuntime.get(applicationContext)
            serviceScope.launch(Dispatchers.IO) {
                runtime.settingsStore.setWakeWordEnabled(false)
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            Log.w(WAKE_TAG, "Cannot start wake-word service without RECORD_AUDIO permission")
            stopSelf()
            return START_NOT_STICKY
        }

        explicitStopRequested = false
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        scheduleVadResume(delayMs = 200L)
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        // Keep listening even after the user swipes the app card away from Recents!
        if (!explicitStopRequested && !isDestroyed) {
            try {
                val restartIntent = Intent(applicationContext, YamanWakeWordService::class.java)
                val pending = PendingIntent.getForegroundService(
                    applicationContext,
                    4110,
                    restartIntent,
                    PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
                )
                val am = getSystemService(AlarmManager::class.java)
                am?.set(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    SystemClock.elapsedRealtime() + 800L,
                    pending
                )
            } catch (e: Exception) {
                Log.w(WAKE_TAG, "Task-removed keepalive skipped: ${e.message}")
            }
        }
    }

    /**
     * Stage 1: Completely silent passive AudioRecord Voice Activity Detection (VAD).
     * Never plays any system sound or beep while waiting for the user to speak.
     */
    @SuppressLint("MissingPermission")
    private fun startSilentVadLoop() {
        val runtime = YamanRuntime.get(applicationContext)
        if (isDestroyed || isRecognizerActive || runtime.isOverlayActive.value) return
        if (vadJob?.isActive == true) return

        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) return

        vadJob = serviceScope.launch(Dispatchers.IO) {
            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(3200)

            var recorder: AudioRecord? = null
            try {
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE_HZ,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    recorder.release()
                    recorder = null
                    Log.w(WAKE_TAG, "AudioRecord failed to init; retrying silently")
                    delay(1_200L)
                    if (isActive && !isDestroyed && !runtime.isOverlayActive.value) {
                        mainHandler.post { startSilentSpeechCheck() }
                    }
                    return@launch
                }

                recorder.startRecording()
                val frame = ShortArray(1600) // ~100ms per read at 16kHz
                var ambientFloor = 420.0
                var voicedFrames = 0

                while (isActive && !isDestroyed && !runtime.isOverlayActive.value && !isRecognizerActive) {
                    val readCount = recorder.read(frame, 0, frame.size)
                    if (readCount <= 0) {
                        delay(40L)
                        continue
                    }

                    var sumSq = 0.0
                    for (i in 0 until readCount) {
                        val s = frame[i].toDouble()
                        sumSq += s * s
                    }
                    val rms = sqrt(sumSq / readCount)

                    // Adaptive background noise floor so quiet rooms are sensitive & noisy rooms don't false-trigger
                    val triggerThreshold = (ambientFloor * 2.25).coerceIn(750.0, 2_800.0)
                    if (rms > triggerThreshold) {
                        voicedFrames += 1
                        if (voicedFrames >= 2) {
                            // Sustained human voice detected! Release AudioRecord cleanly and check for "Yaman"
                            break
                        }
                    } else {
                        voicedFrames = 0
                        ambientFloor = (ambientFloor * 0.94 + rms * 0.06).coerceIn(220.0, 1_400.0)
                    }
                }
            } catch (e: Exception) {
                Log.w(WAKE_TAG, "Silent VAD loop error: ${e.message}")
            } finally {
                runCatching { recorder?.stop() }
                runCatching { recorder?.release() }
            }

            if (isActive && !isDestroyed && !runtime.isOverlayActive.value && !isRecognizerActive) {
                mainHandler.post { startSilentSpeechCheck() }
            }
        }
    }

    /**
     * Stage 2: Runs a single brief SpeechRecognizer pass after VAD hears speech,
     * muting recognition system chimes transiently so the user hears ZERO background beeps.
     */
    private fun startSilentSpeechCheck() {
        val runtime = YamanRuntime.get(applicationContext)
        if (isDestroyed || isRecognizerActive || runtime.isOverlayActive.value) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Log.w(WAKE_TAG, "SpeechRecognizer unavailable on device")
            return
        }

        stopRecognizerOnly()
        isRecognizerActive = true
        muteRecognitionChimeBriefly()

        try {
            val sr = SpeechRecognizer.createSpeechRecognizer(this)
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    // Unmute immediately right after the start chime window has passed
                    mainHandler.removeCallbacks(unmuteRunnable)
                    mainHandler.postDelayed(unmuteRunnable, 120L)
                }

                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    muteRecognitionChimeBriefly()
                }

                override fun onError(error: Int) {
                    isRecognizerActive = false
                    stopRecognizerOnly()
                    restoreMutedStreamsDelayed(180L)
                    if (!isDestroyed && !runtime.isOverlayActive.value) {
                        val pauseMs = when (error) {
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 800L
                            SpeechRecognizer.ERROR_AUDIO -> 1_500L
                            else -> 280L
                        }
                        scheduleVadResume(pauseMs)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val matches = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        .orEmpty()
                    for (candidate in matches) {
                        if (checkForWakeWord(candidate, isFinal = false)) return
                    }
                }

                override fun onResults(results: Bundle?) {
                    isRecognizerActive = false
                    val matches = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        .orEmpty()
                    var triggered = false
                    for (candidate in matches) {
                        if (checkForWakeWord(candidate, isFinal = true)) {
                            triggered = true
                            break
                        }
                    }
                    stopRecognizerOnly()
                    restoreMutedStreamsDelayed(160L)
                    if (!triggered && !isDestroyed && !runtime.isOverlayActive.value) {
                        scheduleVadResume(260L)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            speechRecognizer = sr

            val recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "tr-TR")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 950L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 800L)
            }
            sr.startListening(recognizerIntent)
        } catch (e: Exception) {
            Log.w(WAKE_TAG, "Failed to start silent speech check: ${e.message}")
            isRecognizerActive = false
            stopRecognizerOnly()
            restoreMutedStreams()
            scheduleVadResume(1_200L)
        }
    }

    private fun muteRecognitionChimeBriefly() {
        try {
            val am = getSystemService(AudioManager::class.java) ?: return
            val targets = buildList {
                add(AudioManager.STREAM_SYSTEM)
                add(AudioManager.STREAM_NOTIFICATION)
                // Only mute STREAM_MUSIC transiently if user is NOT actively playing media
                if (!am.isMusicActive) {
                    add(AudioManager.STREAM_MUSIC)
                }
            }
            for (stream in targets) {
                if (!am.isStreamMute(stream)) {
                    am.adjustStreamVolume(stream, AudioManager.ADJUST_MUTE, 0)
                    if (stream !in mutedStreams) {
                        mutedStreams.add(stream)
                    }
                }
            }
            mainHandler.removeCallbacks(unmuteRunnable)
            mainHandler.postDelayed(unmuteRunnable, 450L)
        } catch (_: Exception) {
            // Device policy / DND might disallow muting certain streams; ignore safely
        }
    }

    private fun restoreMutedStreamsDelayed(delayMs: Long) {
        mainHandler.removeCallbacks(unmuteRunnable)
        mainHandler.postDelayed(unmuteRunnable, delayMs)
    }

    private fun restoreMutedStreams() {
        mainHandler.removeCallbacks(unmuteRunnable)
        if (mutedStreams.isEmpty()) return
        try {
            val am = getSystemService(AudioManager::class.java) ?: return
            val toRestore = mutedStreams.toList()
            mutedStreams.clear()
            for (stream in toRestore) {
                runCatching {
                    am.adjustStreamVolume(stream, AudioManager.ADJUST_UNMUTE, 0)
                }
            }
        } catch (_: Exception) {
            mutedStreams.clear()
        }
    }

    private fun checkForWakeWord(rawTranscript: String, isFinal: Boolean): Boolean {
        if (rawTranscript.isBlank()) return false
        val now = System.currentTimeMillis()
        if (now - lastTriggerTimeMs < 2_500L) return false

        val norm = LocalSmartHomeEngine.normalizeTr(rawTranscript)
        val wakeIndex = findWakeWordEndIndex(norm) ?: return false

        val trailing = norm.substring(wakeIndex).trim()
        if (!isFinal && trailing.isNotBlank() && trailing.length < 4) {
            return false
        }

        lastTriggerTimeMs = now
        pauseAllListening()
        restoreMutedStreams()
        wakeScreenForOverlay()

        val launchIntent = Intent(this, AssistActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
            )
            putExtra(AssistActivity.EXTRA_TRIGGER_SOURCE, "wake_word_yaman")
            if (trailing.length >= 4 && isFinal) {
                putExtra(AssistActivity.EXTRA_INITIAL_COMMAND, trailing)
                putExtra(AssistActivity.EXTRA_WAKE_GREETING, false)
            } else {
                putExtra(AssistActivity.EXTRA_WAKE_GREETING, true)
            }
        }
        try {
            startActivity(launchIntent)
        } catch (e: Exception) {
            Log.e(WAKE_TAG, "Unable to launch AssistActivity from wake service", e)
            scheduleVadResume(1_200L)
        }
        return true
    }

    private fun findWakeWordEndIndex(norm: String): Int? {
        val patterns = listOf(
            "hey yaman",
            "alo yaman",
            "yaman asistan",
            "yaman bey",
            "yaman",
            "yeman",
            "yamam"
        )
        for (p in patterns) {
            val regex = Regex("(?:^|\\s)$p(?:\\s|$)")
            val match = regex.find(norm)
            if (match != null) {
                return match.range.last + 1
            }
        }
        return null
    }

    private fun acquireBackgroundPartialWakeLock() {
        try {
            val pm = getSystemService(PowerManager::class.java) ?: return
            if (partialWakeLock == null) {
                partialWakeLock = pm.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "YamanAssist:SilentWakeListen"
                ).apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        } catch (e: Exception) {
            Log.w(WAKE_TAG, "Partial wakelock skipped: ${e.message}")
        }
    }

    @Suppress("DEPRECATION")
    private fun wakeScreenForOverlay() {
        try {
            val pm = getSystemService(PowerManager::class.java) ?: return
            if (!pm.isInteractive) {
                val wl = pm.newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                        PowerManager.ACQUIRE_CAUSES_WAKEUP or
                        PowerManager.ON_AFTER_RELEASE,
                    "YamanAssist:WakeOrb"
                )
                wl.acquire(6_000L)
            }
        } catch (e: Exception) {
            Log.w(WAKE_TAG, "Screen WakeLock acquisition skipped: ${e.message}")
        }
    }

    private fun scheduleVadResume(delayMs: Long) {
        mainHandler.removeCallbacks(startVadRunnable)
        mainHandler.postDelayed(startVadRunnable, delayMs)
    }

    private fun pauseAllListening() {
        mainHandler.removeCallbacks(startVadRunnable)
        vadJob?.cancel()
        vadJob = null
        stopRecognizerOnly()
    }

    private fun stopRecognizerOnly() {
        isRecognizerActive = false
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        } finally {
            speechRecognizer = null
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Yaman Sessiz Uyanma",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = "Uygulama kapalıyken ve kilit ekranında sessiz 'Yaman' uyanma servisi"
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }
            nm?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openAssistIntent = Intent(this, AssistActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(AssistActivity.EXTRA_WAKE_GREETING, true)
        }
        val openPending = PendingIntent.getActivity(
            this,
            100,
            openAssistIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, YamanWakeWordService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            101,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Yaman Sessizce Dinliyor")
            .setContentText("Kilit ekranında bile \"Yaman\" diyebilirsiniz")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(openPending)
            .addAction(0, "Seslen", openPending)
            .addAction(0, "Durdur", stopPending)
            .build()
    }

    override fun onDestroy() {
        isDestroyed = true
        overlayObserverJob?.cancel()
        pauseAllListening()
        restoreMutedStreams()
        runCatching {
            if (partialWakeLock?.isHeld == true) partialWakeLock?.release()
        }
        partialWakeLock = null
        YamanRuntime.get(applicationContext).setWakeWordServiceRunning(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.example.assist.ACTION_STOP_WAKE_WORD"

        fun start(context: Context) {
            val intent = Intent(context, YamanWakeWordService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, YamanWakeWordService::class.java))
        }
    }
}
