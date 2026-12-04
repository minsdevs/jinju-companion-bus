package expo.modules.ridelive

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import expo.modules.kotlin.exception.Exceptions
import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition

/**
 * 탑승 중 남은 정류장을 다른 앱을 쓰는 동안에도 보여주는 진행 중 알림.
 * - 모든 Android: 고정(ongoing) 알림 + 진행 막대.
 * - Android 16+: Live Updates(상태바 칩 짧은 글자 + ProgressStyle)를 요청한다. 시스템·사용자 설정이 허용할 때만 칩으로 승격된다.
 * 앱이 보낸 값만 표시하며 위치를 추정하거나 계산하지 않는다.
 */
class RideLiveModule : Module() {
  private val context: Context
    get() = appContext.reactContext ?: throw Exceptions.ReactContextLost()
  private val manager: NotificationManager
    get() = context.getSystemService(NotificationManager::class.java)

  private var island: RideIsland? = null
  // 백그라운드에서는 RN 타이머가 멈추므로, 네이티브에서 주기 신호를 보내 JS가 서버 상태를 다시 받게 한다.
  private val ticker = Handler(Looper.getMainLooper())
  private var tick: Runnable? = null
  private fun stopTick() { tick?.let { ticker.removeCallbacks(it) }; tick = null }
  private fun island(): RideIsland = island ?: RideIsland(context.applicationContext).also { island = it }

  override fun definition() = ModuleDefinition {
    Name("RideLive")

    Events("onTick")

    Function("startTicker") { intervalMs: Int ->
      stopTick()
      val runnable = object : Runnable {
        override fun run() {
          sendEvent("onTick", mapOf<String, Any>())
          ticker.postDelayed(this, intervalMs.toLong())
        }
      }
      tick = runnable
      ticker.postDelayed(runnable, intervalMs.toLong())
    }

    Function("stopTicker") { stopTick() }

    OnDestroy { stopTick() }

    Function("canDrawOverlays") { island().canDraw() }
    // 백그라운드에서 앱이 빨리 정리되면 상단 표시가 사라지므로 배터리 최적화 예외를 요청한다.
    Function("batteryOptimizationIgnored") {
      val power = context.getSystemService(android.os.PowerManager::class.java)
      power?.isIgnoringBatteryOptimizations(context.packageName) ?: false
    }
    Function("requestIgnoreBatteryOptimizations") {
      val power = context.getSystemService(android.os.PowerManager::class.java)
      if (power?.isIgnoringBatteryOptimizations(context.packageName) != true) {
        runCatching {
          context.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            android.net.Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
      }
    }
    Function("openOverlaySettings") { island().openSettings() }
    Function("islandUpdate") { payload: Map<String, Any?> ->
      island().update(RideIsland.State(
        (payload["remaining"] as? Number)?.toInt(),
        (payload["progress"] as? Number)?.toFloat() ?: 0f,
        payload["destination"] as? String ?: "",
        payload["message"] as? String ?: "",
      ))
    }
    Function("islandShow") { island().show() }
    Function("islandHide") { island().hide() }

    Function("promotedAvailable") {
      Build.VERSION.SDK_INT >= 36 && manager.canPostPromotedNotifications()
    }

    Function("notificationsEnabled") { manager.areNotificationsEnabled() }

    Function("update") { payload: Map<String, Any?> -> show(payload) }

    Function("alert") { title: String, body: String ->
      ensureChannels()
      val builder = Notification.Builder(context, ALERT_CHANNEL)
        .setSmallIcon(R.drawable.ic_ride_live)
        .setContentTitle(title)
        .setContentText(body)
        .setAutoCancel(true)
        .setCategory(Notification.CATEGORY_REMINDER)
        .setContentIntent(launchIntent())
        .setColor(BRAND)
        .setGroup(ALERT_GROUP)
      manager.notify(ALERT_ID, builder.build())
    }

    Function("end") {
      manager.cancel(LIVE_ID)
      manager.cancel(ALERT_ID)
      island?.hide()
    }
  }

  private fun show(payload: Map<String, Any?>) {
    ensureChannels()
    val title = payload["title"] as? String ?: return
    val body = payload["body"] as? String ?: ""
    val chip = payload["chip"] as? String
    val total = (payload["total"] as? Number)?.toInt() ?: 0
    val done = (payload["done"] as? Number)?.toInt() ?: 0
    val builder = Notification.Builder(context, LIVE_CHANNEL)
      .setSmallIcon(R.drawable.ic_ride_live)
      .setContentTitle(title)
      .setContentText(body)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setShowWhen(false)
      .setCategory(Notification.CATEGORY_NAVIGATION)
      .setContentIntent(launchIntent())
      .setColor(BRAND)
      // 시스템 자동 묶음(그룹 요약)에 들어가면 Live Updates로 승격되지 않으므로 단독 그룹을 쓴다.
      .setGroup(LIVE_GROUP)
    if (Build.VERSION.SDK_INT >= 36) {
      if (!chip.isNullOrBlank()) builder.setShortCriticalText(chip)
      // Android 16 Live Updates 승격 요청(Notification.EXTRA_REQUEST_PROMOTED_ONGOING).
      builder.addExtras(Bundle().apply { putBoolean("android.requestPromotedOngoing", true) })
      if (total > 0) {
        val style = Notification.ProgressStyle()
          .setStyledByProgress(true)
          .setProgressTrackerIcon(Icon.createWithResource(context, R.drawable.ic_ride_live))
        // 정류장 사이 구간을 같은 길이로 나누고, 각 정류장에 점을 찍는다.
        for (i in 0 until total) style.addProgressSegment(Notification.ProgressStyle.Segment(SEGMENT).setColor(BRAND))
        for (i in 1 until total) style.addProgressPoint(Notification.ProgressStyle.Point(i * SEGMENT).setColor(BRAND))
        style.setProgress(done.coerceIn(0, total) * SEGMENT)
        builder.setStyle(style)
      }
    } else if (total > 0) {
      @Suppress("DEPRECATION")
      builder.setProgress(total, done.coerceIn(0, total), false)
    }
    manager.notify(LIVE_ID, builder.build())
  }

  private fun launchIntent(): PendingIntent? {
    val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    } ?: return null
    return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
  }

  private fun ensureChannels() {
    if (manager.getNotificationChannel(LIVE_CHANNEL) == null) {
      manager.createNotificationChannel(NotificationChannel(LIVE_CHANNEL, "탑승 중 안내", NotificationManager.IMPORTANCE_DEFAULT).apply {
        description = "내릴 곳까지 남은 정류장을 계속 보여줘요"
        setSound(null, null)
        enableVibration(false)
        setShowBadge(false)
      })
    }
    if (manager.getNotificationChannel(ALERT_CHANNEL) == null) {
      manager.createNotificationChannel(NotificationChannel(ALERT_CHANNEL, "하차 알림", NotificationManager.IMPORTANCE_HIGH).apply {
        description = "내릴 정류장이 가까워지면 알려줘요"
      })
    }
  }

  companion object {
    private const val LIVE_CHANNEL = "ride_live"
    private const val ALERT_CHANNEL = "ride_alert"
    private const val LIVE_ID = 7101
    private const val ALERT_ID = 7102
    private const val SEGMENT = 100
    private const val LIVE_GROUP = "jinju_ride_live"
    private const val ALERT_GROUP = "jinju_ride_alert"
    private val BRAND = Color.parseColor("#2F7A62")
  }
}
