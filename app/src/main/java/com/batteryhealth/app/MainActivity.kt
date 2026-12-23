package com.batteryhealth.app

import android.app.Activity
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var batteryBox: LinearLayout
    private lateinit var usageBox: LinearLayout
    private lateinit var healthBadge: TextView
    private lateinit var healthHint: TextView

    private val ink = color(0xFF1C1C1E)
    private val ink2 = color(0xFF8A8A8E)
    private val accent = color(0xFF34C759)
    private val accentWarn = color(0xFFFF9F0A)
    private val accentBad = color(0xFFFF3B30)

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent != null) renderBattery(intent)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
    }

    override fun onStart() {
        super.onStart()
        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }

    override fun onStop() {
        super.onStop()
        try {
            unregisterReceiver(batteryReceiver)
        } catch (e: Exception) {
        }
    }

    override fun onResume() {
        super.onResume()
        refreshAll()
    }

    private fun color(hex: Long): Int = hex.toInt()

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun lpTop(top: Int): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        p.topMargin = dp(top)
        return p
    }

    private fun card(): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.setPadding(dp(16), dp(16), dp(16), dp(16))
        val bg = GradientDrawable()
        bg.shape = GradientDrawable.RECTANGLE
        bg.setColor(0xFFFFFFFF.toInt())
        bg.cornerRadius = dp(16).toFloat()
        c.background = bg
        c.elevation = dp(1).toFloat()
        return c
    }

    private fun buildUi() {
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(color(0xFFF2F2F7))

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(18), dp(24), dp(18), dp(32))

        val title = TextView(this)
        title.text = "电池健康"
        title.textSize = 27f
        title.setTextColor(ink)
        title.setTypeface(null, Typeface.BOLD)
        root.addView(title)

        val subtitle = TextView(this)
        subtitle.text = "电池状态 · 健康度 · 今日使用"
        subtitle.textSize = 13f
        subtitle.setTextColor(ink2)
        root.addView(subtitle, lpTop(4))

        // ---- 健康卡 ----
        val healthCard = card()
        val capLabel = TextView(this)
        capLabel.text = "电池健康度"
        capLabel.textSize = 13f
        capLabel.setTextColor(ink2)
        healthCard.addView(capLabel)

        healthBadge = TextView(this)
        healthBadge.text = "—"
        healthBadge.textSize = 34f
        healthBadge.setTextColor(ink2)
        healthBadge.setTypeface(null, Typeface.BOLD)
        healthCard.addView(healthBadge, lpTop(2))

        healthHint = TextView(this)
        healthHint.textSize = 12f
        healthHint.setTextColor(ink2)
        healthCard.addView(healthHint)

        batteryBox = LinearLayout(this)
        batteryBox.orientation = LinearLayout.VERTICAL
        batteryBox.setPadding(0, dp(10), 0, 0)
        healthCard.addView(batteryBox)

        root.addView(healthCard)

        // ---- 使用卡 ----
        val usageCard = card()
        val uTitle = TextView(this)
        uTitle.text = "使用情况"
        uTitle.textSize = 15f
        uTitle.setTextColor(ink)
        uTitle.setTypeface(null, Typeface.BOLD)
        usageCard.addView(uTitle)

        usageBox = LinearLayout(this)
        usageBox.orientation = LinearLayout.VERTICAL
        usageBox.setPadding(0, dp(6), 0, 0)
        usageCard.addView(usageBox)
        root.addView(usageCard, lpTop(16))

        val btn = Button(this)
        btn.text = "刷新"
        btn.setOnClickListener { refreshAll() }
        root.addView(btn, lpTop(18))

        val foot = TextView(this)
        foot.text = "数据来自 Android 系统接口，不同机型能读到的项目不同。"
        foot.textSize = 11f
        foot.setTextColor(ink2)
        foot.gravity = Gravity.CENTER
        root.addView(foot, lpTop(12))

        scroll.addView(root)
        setContentView(scroll)
    }

    private fun refreshAll() {
        val intent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (intent != null) renderBattery(intent)
        renderUsage()
    }

    // ---------------- 电池信息 ----------------

    private fun renderBattery(intent: Intent) {
        if (!::batteryBox.isInitialized) return
        batteryBox.removeAllViews()

        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val pct = if (level >= 0 && scale > 0) level * 100 / scale else -1
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val voltageMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)
        val health = intent.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
        val tech = intent.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) ?: "未知"

        val bm = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val currentNow = try {
            bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        } catch (e: Exception) {
            Int.MIN_VALUE
        }
        val chargeCounter = try {
            bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        } catch (e: Exception) {
            Int.MIN_VALUE
        }

        val sys = readSysInfo()
        val healthPct = sys.healthPct

        if (healthPct > 0) {
            healthBadge.text = "$healthPct%"
            healthBadge.setTextColor(healthColor(healthPct))
            val fullVal = sys.full
            val designVal = sys.design
            val fullText = if (fullVal != null) "${fullVal / 1000} mAh" else "—"
            val designText = if (designVal != null) "${designVal / 1000} mAh" else "—"
            healthHint.text = "满电容量 $fullText / 设计容量 $designText，按系统上报估算"
        } else {
            healthBadge.text = "—"
            healthBadge.setTextColor(ink2)
            healthHint.text = "此机型未向应用开放容量数据，下方显示系统健康状态"
        }

        addInfoRow(batteryBox, "当前电量", if (pct >= 0) "$pct%" else "—")
        addInfoRow(batteryBox, "状态", statusText(status) + plugText(plugged))
        addInfoRow(
            batteryBox,
            "温度",
            if (tempTenths != Int.MIN_VALUE) String.format(Locale.US, "%.1f °C", tempTenths / 10.0) else "—"
        )
        addInfoRow(batteryBox, "电压", if (voltageMv > 0) "$voltageMv mV" else "—")
        addInfoRow(batteryBox, "系统健康状态", healthText(health))

        val cycle = cycleCount(intent, bm, sys.cycle)
        if (cycle > 0) addInfoRow(batteryBox, "充电循环次数", "$cycle 次")

        if (currentNow != Int.MIN_VALUE) {
            addInfoRow(
                batteryBox,
                "瞬时电流",
                String.format(Locale.US, "%.0f mA", Math.abs(currentNow / 1000.0))
            )
        }
        if (chargeCounter != Int.MIN_VALUE && chargeCounter > 0) {
            addInfoRow(batteryBox, "当前电荷量", "${chargeCounter / 1000} mAh")
        }
        addInfoRow(batteryBox, "电池技术", tech)
    }

    private fun healthColor(pct: Int): Int = when {
        pct >= 85 -> accent
        pct >= 70 -> accentWarn
        else -> accentBad
    }

    private fun statusText(status: Int): String = when (status) {
        BatteryManager.BATTERY_STATUS_CHARGING -> "充电中"
        BatteryManager.BATTERY_STATUS_DISCHARGING -> "使用中"
        BatteryManager.BATTERY_STATUS_FULL -> "已充满"
        BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "未充电"
        else -> "未知"
    }

    private fun plugText(plugged: Int): String = when (plugged) {
        BatteryManager.BATTERY_PLUGGED_AC -> " · 电源"
        BatteryManager.BATTERY_PLUGGED_USB -> " · USB"
        BatteryManager.BATTERY_PLUGGED_WIRELESS -> " · 无线充电"
        else -> ""
    }

    private fun healthText(health: Int): String = when (health) {
        BatteryManager.BATTERY_HEALTH_GOOD -> "良好"
        BatteryManager.BATTERY_HEALTH_OVERHEAT -> "过热"
        BatteryManager.BATTERY_HEALTH_DEAD -> "损坏"
        BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "过压"
        BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "未知故障"
        BatteryManager.BATTERY_HEALTH_COLD -> "过冷"
        else -> "未知"
    }

    private fun cycleCount(intent: Intent, bm: BatteryManager, fallback: Int): Int {
        val fromIntent = intent.getIntExtra("android.intent.extra.cycle_count", -1)
        if (fromIntent > 0) return fromIntent
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                val m = bm.javaClass.getMethod("getCycleCount")
                val v = m.invoke(bm) as? Int
                if (v != null && v > 0) return v
            } catch (e: Exception) {
            }
        }
        return fallback
    }

    private data class SysInfo(
        val full: Long?,
        val design: Long?,
        val cycle: Int,
        val healthPct: Int
    )

    private fun readSysInfo(): SysInfo {
        val dirs = listOf(
            "/sys/class/power_supply/battery",
            "/sys/class/power_supply/BAT0",
            "/sys/class/power_supply/bms"
        )
        val full = findSys(dirs, listOf("charge_full", "batt_full_capacity"))
        val design = findSys(dirs, listOf("charge_full_design", "batt_design_capacity"))
        var pct = -1
        if (full != null && design != null && design > 0) {
            pct = Math.round(full * 100.0 / design).toInt()
        }
        val cycle = findSys(dirs, listOf("cycle_count"))?.toInt() ?: -1
        return SysInfo(full, design, cycle, pct)
    }

    private fun findSys(dirs: List<String>, names: List<String>): Long? {
        for (d in dirs) {
            for (n in names) {
                val v = readLongFile("$d/$n")
                if (v != null && v > 0) return v
            }
        }
        return null
    }

    private fun readLongFile(path: String): Long? {
        return try {
            val f = File(path)
            if (!f.exists() || !f.canRead()) return null
            f.readText().trim().toLongOrNull()
        } catch (e: Exception) {
            null
        }
    }

    // ---------------- 使用情况 ----------------

    private fun hasUsagePermission(): Boolean {
        return try {
            val appOps = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName)
            } else {
                appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName)
            }
            mode == AppOpsManager.MODE_ALLOWED
        } catch (e: Exception) {
            false
        }
    }

    private data class UsageData(
        val totalToday: Long,
        val apps: List<Pair<String, Long>>,
        val days: List<Pair<String, Long>>
    )

    private fun renderUsage() {
        if (!::usageBox.isInitialized) return
        usageBox.removeAllViews()

        if (!hasUsagePermission()) {
            val tip = TextView(this)
            tip.text = "开启「使用情况访问」后，才能统计各 App 的屏幕使用时长。\n数据只在本机读取，不会上传。"
            tip.textSize = 14f
            tip.setTextColor(ink2)
            tip.setLineSpacing(dp(4).toFloat(), 1f)
            usageBox.addView(tip)

            val b = Button(this)
            b.text = "去开启权限"
            b.setOnClickListener {
                try {
                    startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                } catch (e: Exception) {
                    startActivity(Intent(Settings.ACTION_SETTINGS))
                }
            }
            usageBox.addView(b, lpTop(10))
            return
        }

        val loading = TextView(this)
        loading.text = "统计中…"
        loading.textSize = 14f
        loading.setTextColor(ink2)
        usageBox.addView(loading)

        Thread {
            val data = buildUsageData()
            runOnUiThread {
                if (!isFinishing) showUsage(data)
            }
        }.start()
    }

    private fun buildUsageData(): UsageData {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val todayStart = cal.timeInMillis
        val now = System.currentTimeMillis()

        val map = appForegroundMap(usm, todayStart, now)

        val apps = map.entries
            .filter { it.value >= 1000L }
            .sortedByDescending { it.value }
            .take(12)
            .map { appLabel(it.key) to it.value }

        var totalToday = 0L
        for (v in map.values) totalToday += v

        val fmt = SimpleDateFormat("M月d日", Locale.CHINA)
        val days = ArrayList<Pair<String, Long>>()
        for (i in 0..6) {
            val c = Calendar.getInstance()
            c.timeInMillis = todayStart
            c.add(Calendar.DAY_OF_YEAR, -i)
            val ds = c.timeInMillis
            val c2 = Calendar.getInstance()
            c2.timeInMillis = ds
            c2.add(Calendar.DAY_OF_YEAR, 1)
            val de = Math.min(c2.timeInMillis, now)
            val t = if (de > ds) sumForeground(usm, ds, de) else 0L
            days.add(fmt.format(c.time) to t)
        }

        return UsageData(totalToday, apps, days)
    }

    private fun appForegroundMap(usm: UsageStatsManager, start: Long, end: Long): HashMap<String, Long> {
        val map = HashMap<String, Long>()
        val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end)
        if (stats == null) return map
        for (s in stats) {
            val t = s.totalTimeInForeground
            if (t <= 0L) continue
            map[s.packageName] = (map[s.packageName] ?: 0L) + t
        }
        return map
    }

    private fun sumForeground(usm: UsageStatsManager, start: Long, end: Long): Long {
        val map = appForegroundMap(usm, start, end)
        var total = 0L
        for (v in map.values) total += v
        return total
    }

    private fun appLabel(pkg: String): String {
        return try {
            val info = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(info).toString()
        } catch (e: Exception) {
            pkg
        }
    }

    private fun showUsage(data: UsageData) {
        usageBox.removeAllViews()

        val total = TextView(this)
        total.text = formatDuration(data.totalToday)
        total.textSize = 30f
        total.setTextColor(ink)
        total.setTypeface(null, Typeface.BOLD)
        usageBox.addView(total)

        val totalCap = TextView(this)
        totalCap.text = "今日屏幕使用（估算）"
        totalCap.textSize = 13f
        totalCap.setTextColor(ink2)
        usageBox.addView(totalCap)

        if (data.apps.isNotEmpty()) {
            val h = TextView(this)
            h.text = "用得多的是"
            h.textSize = 13f
            h.setTextColor(ink2)
            usageBox.addView(h, lpTop(16))
            for (p in data.apps) {
                addInfoRow(usageBox, p.first, formatDuration(p.second))
            }
        } else {
            val empty = TextView(this)
            empty.text = "今天还没有使用记录"
            empty.textSize = 14f
            empty.setTextColor(ink2)
            usageBox.addView(empty, lpTop(12))
        }

        val h2 = TextView(this)
        h2.text = "近 7 天"
        h2.textSize = 13f
        h2.setTextColor(ink2)
        usageBox.addView(h2, lpTop(16))
        for (d in data.days) {
            addInfoRow(usageBox, d.first, formatDuration(d.second))
        }
    }

    private fun addInfoRow(box: LinearLayout, name: String, value: String) {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.setPadding(0, dp(7), 0, dp(7))

        val n = TextView(this)
        n.text = name
        n.textSize = 14f
        n.setTextColor(ink)
        n.ellipsize = TextUtils.TruncateAt.END
        n.maxLines = 1

        val v = TextView(this)
        v.text = value
        v.textSize = 14f
        v.setTextColor(ink)
        v.gravity = Gravity.END

        row.addView(n, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(v, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        box.addView(row, lpTop(0))
    }

    private fun formatDuration(ms: Long): String {
        if (ms < 60000L) return "${ms / 1000} 秒"
        val totalMin = ms / 60000L
        val h = totalMin / 60
        val m = totalMin % 60
        return if (h > 0) "$h 小时 $m 分" else "$m 分"
    }
}
