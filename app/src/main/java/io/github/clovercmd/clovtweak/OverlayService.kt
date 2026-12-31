package io.github.clovercmd.clovtweak

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Choreographer
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class OverlayService : Service() {
    private var wm: WindowManager? = null
    private var view: LinearLayout? = null
    private var label: TextView? = null
    private var frames = 0
    private var lastFpsAt = System.currentTimeMillis()
    @Volatile private var fps = 0
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var recording = false

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(t: Long) {
            frames++
            val now = System.currentTimeMillis()
            if (now - lastFpsAt >= 1000) { fps = frames; frames = 0; lastFpsAt = now }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }
    private val tick = object : Runnable {
        override fun run() {
            val m = Device.metrics(this@OverlayService)
            label?.text = "ClovTweak  FPS $fps\nRAM %.1f/%.1f GB  %.0f°C  %d%%".format(m.ramUsedGb, m.ramTotalGb, m.tempC, m.battery)
            handler.postDelayed(this, 1000)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return START_NOT_STICKY }
        startForeground(7, notification())
        if (view == null) show()
        return START_STICKY
    }

    private fun notification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) nm?.createNotificationChannel(
            NotificationChannel("overlay", "ClovTweak Overlay", NotificationManager.IMPORTANCE_LOW))
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, "overlay") else Notification.Builder(this)
        return b.setContentTitle("ClovTweak overlay").setContentText("FPS / RAM / suhu")
            .setSmallIcon(android.R.drawable.ic_menu_compass).build()
    }

    private fun show() {
        wm = getSystemService(WindowManager::class.java)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.argb(225, 12, 2, 4))
            setPadding(24, 18, 24, 18)
        }
        label = TextView(this).apply { setTextColor(Color.rgb(255, 225, 228)); textSize = 13f; text = "ClovTweak" }
        root.addView(label)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun btn(text: String, action: () -> Unit) = Button(this).apply {
            this.text = text; textSize = 11f; setTextColor(Color.WHITE); setBackgroundColor(Color.rgb(143, 16, 32)); setOnClickListener { action() }
        }
        row.addView(btn("DND") {
            scope.launch {
                val t = Tweaks.all.first { it.id == "dnd" }
                val r = Tweaks.set(this@OverlayService, t, !Tweaks.isOn(this@OverlayService, "dnd"))
                Toast.makeText(this@OverlayService, if (r.ok) "DND toggled" else "No shell access", Toast.LENGTH_SHORT).show()
            }
        })
        row.addView(btn("Shot") {
            scope.launch {
                val name = "/sdcard/Pictures/clovtweak-${System.currentTimeMillis()}.png"
                val r = Access.exec(this@OverlayService, "screencap -p $name")
                Toast.makeText(this@OverlayService, if (r.ok) name else "Screenshot needs shell access", Toast.LENGTH_SHORT).show()
            }
        })
        row.addView(btn("Rec") {
            if (recording) { Toast.makeText(this, "Recording (max 60s)", Toast.LENGTH_SHORT).show(); return@btn }
            recording = true
            scope.launch {
                val name = "/sdcard/Movies/clovtweak-${System.currentTimeMillis()}.mp4"
                val r = Access.exec(this@OverlayService, "screenrecord --time-limit 60 $name")
                recording = false
                Toast.makeText(this@OverlayService, if (r.ok) name else "Record needs shell access", Toast.LENGTH_LONG).show()
            }
        })
        row.addView(btn("Boost") {
            scope.launch {
                val ids = listOf("anim", "blur", "refresh", "dnd")
                var ok = 0
                ids.forEach { id ->
                    val t = Tweaks.all.first { it.id == id }
                    if (Tweaks.set(this@OverlayService, t, true).ok) ok++
                }
                Toast.makeText(this@OverlayService, if (ok > 0) "Boost: $ok tweaks on" else "Boost needs shell access", Toast.LENGTH_SHORT).show()
            }
        })
        row.addView(btn("Net") {
            scope.launch {
                val n = NetTest.run()
                Toast.makeText(this@OverlayService, "Ping %.0f ms • %.1f Mbps".format(n.pingMs, n.downMbps), Toast.LENGTH_LONG).show()
            }
        })
        row.addView(btn("X") { stopSelf() })
        root.addView(row)
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            type, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.START; x = 24; y = 120 }
        wm?.addView(root, params)
        view = root
        Choreographer.getInstance().postFrameCallback(frameCallback)
        handler.post(tick)
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        view?.let { runCatching { wm?.removeView(it) } }
        view = null
        super.onDestroy()
    }
}
