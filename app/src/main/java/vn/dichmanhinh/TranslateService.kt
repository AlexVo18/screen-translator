package vn.dichmanhinh

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Vòng lặp: chụp cửa sổ đang xem -> đợi hình đứng yên -> OCR -> dịch -> vẽ đè.
 * Android 14+ chụp riêng cửa sổ ứng dụng nên lớp phủ không lọt vào ảnh và có thể theo dõi liên tục.
 * Android 11-13 chỉ chụp được cả màn hình, nên phải ẩn lớp phủ và chỉ chụp sau khi người dùng chạm/cuộn.
 */
class TranslateService : AccessibilityService() {
    private class Target(val id: Int, val bounds: Rect)

    private val windowCapture = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
    private val main = Handler(Looper.getMainLooper())
    private lateinit var thread: HandlerThread
    private lateinit var worker: Handler
    private lateinit var wm: WindowManager
    private lateinit var prefs: Prefs
    private lateinit var overlay: OverlayView
    private lateinit var button: TextView
    private var ready = false

    @Volatile private var active = false
    /** Tăng mỗi khi nội dung có thể đã đổi; kết quả của thế hệ cũ bị bỏ. */
    @Volatile private var generation = 0
    @Volatile private var overlayVisible = false

    // Chỉ dùng trên luồng worker.
    private val tracker = ScreenTracker()
    private val ocr = Ocr()
    private val translator = TextTranslator()
    private var lastWindow = -1
    private var lastWarning = 0L

    private val tick = Runnable { step() }

    override fun onServiceConnected() {
        if (ready) return
        prefs = Prefs(this)
        wm = getSystemService(WindowManager::class.java)
        thread = HandlerThread("translate").apply { start() }
        worker = Handler(thread.looper)
        overlay = OverlayView(this)
        wm.addView(overlay, params(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT,
            LayoutParams.FLAG_NOT_TOUCHABLE or LayoutParams.FLAG_LAYOUT_NO_LIMITS))
        addButton()
        ready = true
    }

    private fun params(w: Int, h: Int, flags: Int) = LayoutParams(
        w, h, LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_LAYOUT_IN_SCREEN or flags,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    }

    private fun addButton() {
        val density = resources.displayMetrics.density
        val size = (52 * density).toInt()
        button = TextView(this).apply {
            text = "Dịch"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        }
        val lp = params(size, size, LayoutParams.FLAG_NOT_TOUCH_MODAL or LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH)
        lp.x = resources.displayMetrics.widthPixels - size - (8 * density).toInt()
        lp.y = resources.displayMetrics.heightPixels / 2
        button.setOnClickListener { toggle() }
        button.setOnLongClickListener {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
        }
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var dragging = false
        button.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_OUTSIDE -> { if (!windowCapture) contentMoved(700); return@setOnTouchListener true }
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startX = lp.x; startY = lp.y; dragging = false }
                MotionEvent.ACTION_MOVE -> {
                    if (!dragging && (abs(e.rawX - downX) > slop || abs(e.rawY - downY) > slop)) {
                        dragging = true
                        v.cancelLongPress()
                    }
                    if (dragging) {
                        lp.x = startX + (e.rawX - downX).toInt()
                        lp.y = startY + (e.rawY - downY).toInt()
                        wm.updateViewLayout(v, lp)
                        return@setOnTouchListener true
                    }
                }
                MotionEvent.ACTION_UP -> if (dragging) { v.isPressed = false; return@setOnTouchListener true }
            }
            v.onTouchEvent(e)
        }
        paintButton()
        wm.addView(button, lp)
    }

    private fun paintButton() {
        button.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (active) 0xFF0B6E4F.toInt() else 0xB3444444.toInt())
        }
        button.contentDescription = if (active) "Tắt dịch màn hình" else "Bật dịch màn hình"
    }

    private fun toggle() {
        active = !active
        generation++
        paintButton()
        hideOverlay()
        worker.removeCallbacks(tick)
        if (active) worker.post { tracker.reset(); step() }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (!ready || !active || event.packageName == packageName) return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> contentMoved(400)
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                if (!windowCapture) contentMoved(400)
                // Trang có băng chuyền tự chạy cũng phát sự kiện cuộn, nên chỉ ẩn ngay khi cuộn thật.
                else if (abs(event.scrollDeltaY) > 20) { generation++; hideOverlay() }
            }
        }
    }

    private fun contentMoved(delay: Long) {
        if (!active) return
        generation++
        hideOverlay()
        worker.removeCallbacks(tick)
        worker.postDelayed(tick, delay)
    }

    private fun hideOverlay() { overlayVisible = false; overlay.clear() }

    private fun again(delay: Long) {
        worker.removeCallbacks(tick)
        if (active) worker.postDelayed(tick, delay)
    }

    // ---- Luồng worker ----

    private fun step() {
        if (!active) return
        if (!getSystemService(PowerManager::class.java).isInteractive) return again(3000)
        var next = POLL_MS
        try {
            val gen = generation
            val target = currentTarget()
            if (target == null) {
                main.post { hideOverlay() }
                tracker.reset()
            } else {
                if (target.id != lastWindow) { lastWindow = target.id; tracker.reset(); main.post { hideOverlay() } }
                val bitmap = capture(target)
                if (bitmap == null) next = 400
                else try {
                    if (!windowCapture) { translateAndShow(bitmap, target, gen); return }
                    // Lớp phủ vừa bị ẩn do cuộn: buộc theo dõi lại từ đầu.
                    if (!overlayVisible && shownGeneration != gen) { tracker.reset(); shownGeneration = gen }
                    when (tracker.onFrame(signature(bitmap), SystemClock.uptimeMillis())) {
                        ScreenTracker.Action.WAIT -> next = SETTLE_MS
                        ScreenTracker.Action.HIDE -> { main.post { hideOverlay() }; next = SETTLE_MS }
                        ScreenTracker.Action.TRANSLATE -> translateAndShow(bitmap, target, gen)
                        ScreenTracker.Action.KEEP -> Unit
                    }
                } finally { bitmap.recycle() }
            }
        } catch (e: Exception) {
            Log.w(TAG, "step failed", e)
            next = 1500
        }
        if (windowCapture || next != POLL_MS) again(next)
    }

    private var shownGeneration = -1

    private fun currentTarget(): Target? {
        val w = windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            .let { list -> list.firstOrNull { it.isActive } ?: list.firstOrNull() } ?: return null
        if (w.root?.packageName?.toString() == packageName) return null
        return Target(w.id, Rect().also(w::getBoundsInScreen))
    }

    /** Ảnh chỉ gồm vùng cửa sổ ứng dụng, hoặc null nếu lần này không chụp được. */
    private fun capture(target: Target): Bitmap? {
        val latch = CountDownLatch(1)
        var result: Bitmap? = null
        val callback = object : TakeScreenshotCallback {
            override fun onSuccess(s: ScreenshotResult) {
                val buffer = s.hardwareBuffer
                result = Bitmap.wrapHardwareBuffer(buffer, s.colorSpace)?.let { hw ->
                    hw.copy(Bitmap.Config.ARGB_8888, false).also { hw.recycle() }
                }
                buffer.close()
                latch.countDown()
            }
            override fun onFailure(code: Int) {
                if (code == ERROR_TAKE_SCREENSHOT_SECURE_WINDOW) warn("Ứng dụng này chặn chụp màn hình nên không dịch được")
                else if (code != ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT) Log.w(TAG, "screenshot error $code")
                latch.countDown()
            }
        }
        val direct = java.util.concurrent.Executor { it.run() }
        if (windowCapture) takeScreenshotOfWindow(target.id, direct, callback)
        else {
            Thread.sleep(80) // chờ lớp phủ biến mất khỏi khung hình
            takeScreenshot(Display.DEFAULT_DISPLAY, direct, callback)
        }
        latch.await(3, TimeUnit.SECONDS)
        val full = result ?: return null
        if (windowCapture) return full
        val r = Rect(target.bounds)
        // Bỏ thanh trạng thái (đồng hồ, biểu tượng) khỏi ảnh cả màn hình.
        r.top = maxOf(r.top, wm.currentWindowMetrics.windowInsets.getInsets(WindowInsets.Type.statusBars()).top)
        if (!r.intersect(0, 0, full.width, full.height)) return null
        target.bounds.set(r)
        return Bitmap.createBitmap(full, r.left, r.top, r.width(), r.height())
            .also { if (it !== full) full.recycle() }
    }

    private fun signature(b: Bitmap): IntArray {
        val small = Bitmap.createScaledBitmap(b, SIG_W, SIG_H, true)
        val px = IntArray(SIG_W * SIG_H)
        small.getPixels(px, 0, SIG_W, 0, 0, SIG_W, SIG_H)
        if (small !== b) small.recycle()
        return IntArray(px.size) { (Color.red(px[it]) * 3 + Color.green(px[it]) * 6 + Color.blue(px[it])) / 10 }
    }

    private fun translateAndShow(bitmap: Bitmap, target: Target, gen: Int) {
        val to = prefs.target
        val started = SystemClock.uptimeMillis()
        val (hanDefault, lines) = ocr.read(bitmap, prefs.source)
        val ocrDone = SystemClock.uptimeMillis()
        val bubbles = ArrayList<Bubble>()
        for (p in Grouper.group(lines)) {
            if (gen != generation) return
            val from = Script.languageOf(p.lines.joinToString(" "), hanDefault) ?: continue
            if (from == to || from == "vi") continue
            val text = Script.join(p.lines, from)
            val out = try { translator.translate(text, from, to) } catch (e: Exception) {
                Log.w(TAG, "translate $from>$to", e)
                warn("Chưa có gói ngôn ngữ. Mở Dịch Màn Hình và bấm Tải gói ngôn ngữ")
                break
            }
            if (out.isBlank() || out.equals(text, ignoreCase = true)) continue
            val b = p.box
            bubbles += Bubble(
                Box(b.left + target.bounds.left, b.top + target.bounds.top, b.right + target.bounds.left, b.bottom + target.bounds.top),
                out, backgroundAround(bitmap, b), p.lineSize)
        }
        Log.d(TAG, "ocr ${ocrDone - started} ms, translate ${SystemClock.uptimeMillis() - ocrDone} ms, ${bubbles.size} bubbles")
        main.post {
            if (active && gen == generation) { overlayVisible = true; overlay.show(bubbles) }
        }
    }

    /** Màu hay gặp nhất quanh viền đoạn chữ, thường là màu nền khung thoại. */
    private fun backgroundAround(bitmap: Bitmap, b: Box): Int {
        val counts = HashMap<Int, IntArray>()
        fun sample(x: Int, y: Int) {
            if (x !in 0 until bitmap.width || y !in 0 until bitmap.height) return
            val c = bitmap.getPixel(x, y)
            val key = (Color.red(c) shr 4 shl 8) or (Color.green(c) shr 4 shl 4) or (Color.blue(c) shr 4)
            val a = counts.getOrPut(key) { IntArray(4) }
            a[0]++; a[1] += Color.red(c); a[2] += Color.green(c); a[3] += Color.blue(c)
        }
        for (i in 0..40) {
            val x = b.left + b.width * i / 40; val y = b.top + b.height * i / 40
            sample(x, b.top - 3); sample(x, b.bottom + 3); sample(b.left - 3, y); sample(b.right + 3, y)
        }
        val a = counts.values.maxByOrNull { it[0] } ?: return Color.WHITE
        return Color.rgb(a[1] / a[0], a[2] / a[0], a[3] / a[0])
    }

    private fun warn(message: String) {
        val now = SystemClock.uptimeMillis()
        if (lastWarning != 0L && now - lastWarning < 15000) return
        lastWarning = now
        main.post { Toast.makeText(this, message, Toast.LENGTH_LONG).show() }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        active = false
        if (ready) {
            ready = false
            wm.removeView(overlay)
            wm.removeView(button)
            worker.removeCallbacksAndMessages(null)
            worker.post { ocr.close(); translator.close() }
            thread.quitSafely()
        }
        super.onDestroy()
    }

    private companion object {
        const val TAG = "DichManHinh"
        const val POLL_MS = 600L
        const val SETTLE_MS = 350L
        const val SIG_W = 36
        const val SIG_H = 72
    }
}
