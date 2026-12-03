package expo.modules.ridelive

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

/**
 * 다이나믹 아일랜드처럼 화면 상단 가운데에 떠 있는 작은 알약 표시(Android 오버레이).
 * 왼쪽 원형 링 안에 남은 정거장 수, 오른쪽에 내릴 정류장 이름. 1정거장 이하로 남으면 넓어지며 안내 문구를 보여준다.
 * 다른 앱 위에 표시 권한(SYSTEM_ALERT_WINDOW)이 있을 때만 그린다. 앱이 보낸 값만 표시한다.
 */
class RideIsland(private val context: Context) {
  private val main = Handler(Looper.getMainLooper())
  private val windows = context.getSystemService(WindowManager::class.java)
  private var root: LinearLayout? = null
  private var ring: RingView? = null
  private var label: TextView? = null
  private var detail: TextView? = null
  private var state = State(null, 0f, "", "")
  private var wanted = false

  data class State(val remaining: Int?, val progress: Float, val destination: String, val message: String)

  fun canDraw() = Settings.canDrawOverlays(context)

  fun openSettings() {
    val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:${context.packageName}"))
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
  }

  fun update(next: State) = main.post { state = next; render() }

  fun show() = main.post { wanted = true; attach(); render() }

  fun hide() = main.post {
    wanted = false
    root?.let { runCatching { windows.removeView(it) } }
    root = null
  }

  private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, context.resources.displayMetrics)

  @SuppressLint("ClickableViewAccessibility")
  private fun attach() {
    if (root != null || !canDraw()) return
    val pill = LinearLayout(context).apply {
      orientation = LinearLayout.HORIZONTAL
      gravity = Gravity.CENTER_VERTICAL
      background = GradientDrawable().apply { setColor(Color.BLACK); cornerRadius = dp(999f) }
      setPadding(dp(7f).toInt(), dp(6f).toInt(), dp(16f).toInt(), dp(6f).toInt())
      elevation = dp(6f)
      setOnClickListener {
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
          it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
          context.startActivity(it)
        }
      }
    }
    val ringView = RingView(context).apply { layoutParams = LinearLayout.LayoutParams(dp(30f).toInt(), dp(30f).toInt()) }
    val texts = LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(10f).toInt() }
    }
    val title = TextView(context).apply {
      setTextColor(Color.WHITE); setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f); typeface = Typeface.DEFAULT_BOLD; maxLines = 1
    }
    val sub = TextView(context).apply {
      setTextColor(Color.parseColor("#B8E6CF")); setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); maxLines = 1; visibility = View.GONE
    }
    texts.addView(title); texts.addView(sub)
    pill.addView(ringView); pill.addView(texts)
    val statusBar = context.resources.getIdentifier("status_bar_height", "dimen", "android").let { if (it > 0) context.resources.getDimensionPixelSize(it) else dp(24f).toInt() }
    val params = WindowManager.LayoutParams(
      WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
      WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
      WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
      PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = statusBar + dp(6f).toInt() }
    windows.addView(pill, params)
    root = pill; ring = ringView; label = title; detail = sub
  }

  private fun render() {
    if (!wanted) return
    attach()
    val s = state
    ring?.set(s.remaining, s.progress)
    label?.text = s.destination
    val urgent = s.remaining != null && s.remaining <= 1
    detail?.apply { text = s.message; visibility = if (urgent && s.message.isNotEmpty()) View.VISIBLE else View.GONE }
    root?.contentDescription = if (s.remaining == null) "${s.destination} 가는 중" else "${s.destination}까지 ${s.remaining}정거장"
  }

  /** 진행률 링 + 가운데 남은 정거장 수. */
  private inner class RingView(context: Context) : View(context) {
    private var remaining: Int? = null
    private var progress = 0f
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = dp(3f); color = Color.parseColor("#3A3A3C") }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = dp(3f); strokeCap = Paint.Cap.ROUND; color = Color.parseColor("#7BC8A4") }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#7BC8A4") }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD; textSize = dp(13f) }

    fun set(remaining: Int?, progress: Float) { this.remaining = remaining; this.progress = progress.coerceIn(0f, 1f); invalidate() }

    override fun onDraw(canvas: Canvas) {
      val inset = dp(2f)
      val box = RectF(inset, inset, width - inset, height - inset)
      if (remaining == 0) {
        canvas.drawCircle(width / 2f, height / 2f, width / 2f - inset, fill)
        text.color = Color.BLACK
      } else {
        canvas.drawArc(box, 0f, 360f, false, track)
        canvas.drawArc(box, -90f, 360f * progress, false, arc)
        text.color = Color.WHITE
      }
      val label = remaining?.toString() ?: "•"
      canvas.drawText(label, width / 2f, height / 2f - (text.descent() + text.ascent()) / 2f, text)
    }
  }
}
