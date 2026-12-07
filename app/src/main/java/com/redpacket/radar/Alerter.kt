package com.redpacket.radar

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/**
 * 三种提醒手段：高优先级通知（带铃声）、震动、屏幕顶部悬浮卡片。
 */
object Alerter {

    private const val CH_LOUD = "rp_loud"
    private const val CH_SILENT = "rp_silent"
    private const val OVERLAY_TTL = 8000L

    private var overlay: View? = null
    private val main = Handler(Looper.getMainLooper())

    fun alert(ctx: Context, hit: RedPacketMatcher.Hit) {
        val cfg = AlertConfig.load(ctx)
        ensureChannels(ctx)
        notify(ctx, hit, cfg)
        if (cfg.vibrate) vibrate(ctx)
        if (cfg.overlay) showOverlay(ctx, hit)
    }

    /** 设置页的“发一条测试提醒”，用来验证权限和铃声是否正常 */
    fun test(ctx: Context) {
        alert(
            ctx,
            RedPacketMatcher.Hit(
                packageName = ctx.packageName,
                title = "测试群",
                text = "[红包] 恭喜发财，大吉大利（这是一条测试提醒）",
                keyword = "红包"
            )
        )
    }

    private fun ensureChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        val loud = NotificationChannel(CH_LOUD, "红包提醒（响铃）", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "发现聊天应用里的新红包时提醒"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 300, 150, 300)
            enableLights(true)
            lightColor = Color.RED
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
        }
        val silent = NotificationChannel(CH_SILENT, "红包提醒（静音）", NotificationManager.IMPORTANCE_DEFAULT).apply {
            setSound(null, null)
            enableVibration(false)
        }
        nm.createNotificationChannel(loud)
        nm.createNotificationChannel(silent)
    }

    private fun notify(ctx: Context, hit: RedPacketMatcher.Hit, cfg: AlertConfig) {
        val appName = labelOf(ctx, hit.packageName)
        val title = if (appName.isNotEmpty()) "红包来了 · $appName" else "红包来了"
        val body = hit.text.ifBlank { "发现新的红包消息，快去群里看看" }
        val launch = ctx.packageManager.getLaunchIntentForPackage(hit.packageName)
        val contentIntent = if (launch != null) {
            PendingIntent.getActivity(
                ctx, 0, launch,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        } else null

        val builder = NotificationCompat.Builder(ctx, if (cfg.sound) CH_LOUD else CH_SILENT)
            .setSmallIcon(R.drawable.ic_stat_alert)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setColor(0xFFE53935.toInt())
        if (contentIntent != null) builder.setContentIntent(contentIntent)

        try {
            val id = (System.currentTimeMillis() % 100000).toInt()
            NotificationManagerCompat.from(ctx).notify(id, builder.build())
        } catch (e: Exception) {
            // 通知权限被关掉时静默失败，悬浮卡片仍然可见
        }
    }

    private fun vibrate(ctx: Context) {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                manager.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(400L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(400L)
            }
        } catch (e: Exception) {
            // 部分机型无马达或被系统限制，忽略
        }
    }

    private fun showOverlay(ctx: Context, hit: RedPacketMatcher.Hit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(ctx)) return
        val appCtx = ctx.applicationContext ?: ctx
        main.post {
            val wm = appCtx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return@post
            dismiss(wm)

            val density = appCtx.resources.displayMetrics.density
            val pad = (16 * density).toInt()
            val card = LinearLayout(appCtx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(pad, pad, pad, pad)
                background = GradientDrawable().apply {
                    cornerRadius = 18f * density
                    setColor(0xFFE53935.toInt())
                }
                elevation = 8f * density
            }
            card.addView(TextView(appCtx).apply {
                text = "红包来了 · ${labelOf(appCtx, hit.packageName)}".trim()
                setTextColor(Color.WHITE)
                textSize = 16f
                setTypeface(typeface, Typeface.BOLD)
            })
            card.addView(TextView(appCtx).apply {
                text = hit.text.ifBlank { "快去群里看看" }
                setTextColor(0xFFFFEBEE.toInt())
                textSize = 14f
                maxLines = 2
                setPadding(0, (4 * density).toInt(), 0, 0)
            })
            card.setOnClickListener {
                val launch = appCtx.packageManager.getLaunchIntentForPackage(hit.packageName)
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    try {
                        appCtx.startActivity(launch)
                    } catch (e: Exception) {
                    }
                }
                dismiss(wm)
            }

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                else WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP
                y = (48 * density).toInt()
            }

            try {
                wm.addView(card, params)
                overlay = card
                main.postDelayed({
                    if (overlay === card) dismiss(wm)
                }, OVERLAY_TTL)
            } catch (e: Exception) {
                overlay = null
            }
        }
    }

    private fun dismiss(wm: WindowManager) {
        val view = overlay ?: return
        try {
            wm.removeView(view)
        } catch (e: Exception) {
        }
        overlay = null
    }

    private fun labelOf(ctx: Context, pkg: String): String = try {
        val pm = ctx.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        ""
    }
}
