package com.redpacket.radar

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat

class MainActivity : Activity() {

    private lateinit var textStatus: TextView
    private lateinit var switchEnabled: Switch
    private lateinit var switchNotification: Switch
    private lateinit var switchScreen: Switch
    private lateinit var switchSound: Switch
    private lateinit var switchVibrate: Switch
    private lateinit var switchOverlay: Switch
    private lateinit var editInclude: EditText
    private lateinit var editExclude: EditText
    private lateinit var editGroup: EditText
    private lateinit var editCooldown: EditText
    private lateinit var textScope: TextView
    private lateinit var config: AlertConfig

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        bindViews()
        config = AlertConfig.load(this)
        render(config)
        wireActions()
        askNotificationPermission()
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
    }

    override fun onPause() {
        saveConfig()
        super.onPause()
    }

    private fun bindViews() {
        textStatus = findViewById(R.id.text_status)
        switchEnabled = findViewById(R.id.switch_enabled)
        switchNotification = findViewById(R.id.switch_notification)
        switchScreen = findViewById(R.id.switch_screen)
        switchSound = findViewById(R.id.switch_sound)
        switchVibrate = findViewById(R.id.switch_vibrate)
        switchOverlay = findViewById(R.id.switch_overlay)
        editInclude = findViewById(R.id.edit_include)
        editExclude = findViewById(R.id.edit_exclude)
        editGroup = findViewById(R.id.edit_group)
        editCooldown = findViewById(R.id.edit_cooldown)
        textScope = findViewById(R.id.text_scope)
    }

    private fun render(cfg: AlertConfig) {
        switchEnabled.isChecked = cfg.enabled
        switchNotification.isChecked = cfg.useNotification
        switchScreen.isChecked = cfg.useScreenScan
        switchSound.isChecked = cfg.sound
        switchVibrate.isChecked = cfg.vibrate
        switchOverlay.isChecked = cfg.overlay
        editInclude.setText(cfg.includeRules)
        editExclude.setText(cfg.excludeRules)
        editGroup.setText(cfg.groupFilter)
        editCooldown.setText(cfg.cooldownSeconds.toString())
        updateScopeText()
        updateStatus()
    }

    private fun wireActions() {
        findViewById<Button>(R.id.btn_notification_permission).setOnClickListener {
            openSettings(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        findViewById<Button>(R.id.btn_accessibility_permission).setOnClickListener {
            openSettings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        findViewById<Button>(R.id.btn_overlay_permission).setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                openSettings(intent)
            } else {
                Toast.makeText(this, "当前系统无需额外授权", Toast.LENGTH_SHORT).show()
            }
        }
        findViewById<Button>(R.id.btn_scope).setOnClickListener { chooseApps() }
        findViewById<Button>(R.id.btn_save).setOnClickListener {
            saveConfig()
            Toast.makeText(this, "设置已保存", Toast.LENGTH_SHORT).show()
        }
        findViewById<Button>(R.id.btn_test).setOnClickListener {
            saveConfig()
            Alerter.test(this)
            Toast.makeText(this, "已发送一条测试提醒", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openSettings(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "当前系统打不开该设置页，请手动到系统设置里授权", Toast.LENGTH_LONG).show()
        }
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIFICATION)
        }
    }

    private fun updateStatus() {
        val notifOn = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
        val accessOn = isAccessibilityOn()
        val overlayOn = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)
        textStatus.text = buildString {
            append(if (notifOn) "✅ 通知读取已开启" else "⚠️ 通知读取未开启")
            append("\n")
            append(if (accessOn) "✅ 屏幕扫描已开启" else "– 屏幕扫描未开启（可选）")
            append("\n")
            append(if (overlayOn) "✅ 悬浮窗权限已开启" else "⚠️ 悬浮窗权限未开启")
        }
    }

    private fun isAccessibilityOn(): Boolean {
        val enabled = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabled.contains("$packageName/${ScreenScannerService::class.java.name}") ||
            enabled.contains("$packageName/.")
    }

    private fun chooseApps() {
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(intent, 0)
            .map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName != packageName }
            .sortedBy { pm.getApplicationLabel(it).toString() }
        if (apps.isEmpty()) {
            Toast.makeText(this, "没有可选的聊天应用", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = apps.map { pm.getApplicationLabel(it).toString() }
        val checked = BooleanArray(apps.size) { apps[it].packageName in config.appWhitelist }

        AlertDialog.Builder(this)
            .setTitle("选择要监听的聊天应用（都不选=全部）")
            .setMultiChoiceItems(labels.toTypedArray(), checked) { _, which, isChecked ->
                checked[which] = isChecked
            }
            .setPositiveButton("确定") { _, _ ->
                val selected = apps.indices.filter { checked[it] }.map { apps[it].packageName }.toSet()
                config = config.copy(appWhitelist = selected)
                AlertConfig.save(this, config)
                updateScopeText()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun updateScopeText() {
        if (config.appWhitelist.isEmpty()) {
            textScope.text = "全部应用"
            return
        }
        val pm = packageManager
        textScope.text = config.appWhitelist.joinToString("、") { pkg ->
            try {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            } catch (e: Exception) {
                pkg
            }
        }
    }

    private fun saveConfig() {
        if (!::config.isInitialized || !::editInclude.isInitialized) return
        val cfg = AlertConfig(
            enabled = switchEnabled.isChecked,
            useNotification = switchNotification.isChecked,
            useScreenScan = switchScreen.isChecked,
            sound = switchSound.isChecked,
            vibrate = switchVibrate.isChecked,
            overlay = switchOverlay.isChecked,
            cooldownSeconds = editCooldown.text.toString().toIntOrNull()?.coerceIn(5, 600) ?: 15,
            includeRules = editInclude.text.toString().ifBlank { AlertConfig.DEFAULT_INCLUDE },
            excludeRules = editExclude.text.toString(),
            groupFilter = editGroup.text.toString(),
            appWhitelist = config.appWhitelist
        )
        config = cfg
        AlertConfig.save(this, cfg)
    }

    companion object {
        private const val REQ_NOTIFICATION = 1001
    }
}
