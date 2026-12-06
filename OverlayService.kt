package com.example.voiceoverlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.*
import kotlin.math.abs

class OverlayService : Service() {
    private lateinit var wm: WindowManager
    private lateinit var container: LinearLayout
    private lateinit var panel: LinearLayout
    private lateinit var params: WindowManager.LayoutParams
    private var player: MediaPlayer? = null
    private var volume = 1f
    private var loop = false
    private var nowPlaying: TextView? = null
    private var added = false

    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_NOT_STICKY

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("ov", "Overlay", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "ov")
            .setContentTitle("Voice Overlay চালু আছে")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else startForeground(1, n)
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        buildUi()
    }

    private fun buildUi() {
        container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val bubble = TextView(this).apply {
            text = "🎵"; textSize = 24f; gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFFE53935.toInt()) }
        }
        container.addView(bubble, LinearLayout.LayoutParams(dp(52), dp(52)))
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            visibility = View.GONE
            background = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(0xEE222222.toInt()) }
        }
        container.addView(panel, LinearLayout.LayoutParams(dp(250), -2))

        params = WindowManager.LayoutParams(
            -2, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = 0; y = dp(150) }

        var sx = 0; var sy = 0; var tx = 0f; var ty = 0f; var moved = false
        bubble.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = params.x; sy = params.y; tx = e.rawX; ty = e.rawY; moved = false; true }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - tx).toInt(); val dy = (e.rawY - ty).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    if (moved) { params.x = sx + dx; params.y = sy + dy; wm.updateViewLayout(container, params) }
                    true
                }
                MotionEvent.ACTION_UP -> { if (!moved) togglePanel(); true }
                else -> false
            }
        }
        wm.addView(container, params)
        added = true
    }

    private fun togglePanel() {
        if (panel.visibility == View.VISIBLE) panel.visibility = View.GONE
        else { rebuildPanel(); panel.visibility = View.VISIBLE }
        wm.updateViewLayout(container, params)
    }

    private fun rebuildPanel() {
        panel.removeAllViews()
        nowPlaying = TextView(this).apply { text = "—"; setTextColor(Color.WHITE) }
        panel.addView(nowPlaying)

        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        Store.load(this).forEach { t ->
            box.addView(Button(this).apply {
                text = t.name; isAllCaps = false
                setOnClickListener { play(t) }
            })
        }
        val sv = ScrollView(this).apply { addView(box) }
        panel.addView(sv, LinearLayout.LayoutParams(-1, dp(200)))

        val row = LinearLayout(this)
        row.addView(Button(this).apply {
            text = "⏯"; setOnClickListener { player?.let { if (it.isPlaying) it.pause() else it.start() } }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(Button(this).apply {
            text = "■"; setOnClickListener { stopPlayer() }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(Button(this).apply {
            text = if (loop) "🔁 on" else "🔁 off"
            setOnClickListener {
                loop = !loop; player?.isLooping = loop
                text = if (loop) "🔁 on" else "🔁 off"
            }
        }, LinearLayout.LayoutParams(0, -2, 1.4f))
        panel.addView(row)

        panel.addView(SeekBar(this).apply {
            max = 100; progress = (volume * 100).toInt()
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) {
                    volume = p / 100f; player?.setVolume(volume, volume)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })
        panel.addView(Button(this).apply {
            text = "✕ ওভারলে বন্ধ"; setOnClickListener { stopSelf() }
        })
    }

    private fun play(t: Track) {
        try {
            player?.release()
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
            )
            mp.setDataSource(this, t.uri)
            mp.isLooping = loop
            mp.setVolume(volume, volume)
            mp.setOnCompletionListener { nowPlaying?.text = "—" }
            mp.prepare()
            mp.start()
            player = mp
            nowPlaying?.text = "▶ " + t.name
        } catch (e: Exception) {
            Toast.makeText(this, "প্লে করা যায়নি: " + e.message, Toast.LENGTH_LONG).show()
        }
    }

    private fun stopPlayer() {
        player?.release(); player = null; nowPlaying?.text = "—"
    }

    override fun onDestroy() {
        stopPlayer()
        if (added) try { wm.removeView(container) } catch (_: Exception) {}
        super.onDestroy()
    }
}
