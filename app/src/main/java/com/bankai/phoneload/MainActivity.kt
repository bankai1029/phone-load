package com.bankai.phoneload

import android.app.Activity
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var reader: SystemReader
    private val handler = Handler(Looper.getMainLooper())
    private val d by lazy { resources.displayMetrics.density }

    private lateinit var cpuGauge: GaugeView
    private lateinit var tempGauge: GaugeView
    private lateinit var ramGauge: GaugeView
    private lateinit var coreBars: CoreBarsView
    private lateinit var thermalText: TextView
    private lateinit var batteryText: TextView
    private lateinit var cpuGraph: LineGraphView
    private lateinit var tempGraph: LineGraphView
    private lateinit var ramGraph: LineGraphView
    private lateinit var currentGraph: LineGraphView

    private val tick = object : Runnable {
        override fun run() {
            update()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        reader = SystemReader(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(buildUi())
    }

    override fun onResume() { super.onResume(); handler.post(tick) }
    override fun onPause() { super.onPause(); handler.removeCallbacks(tick) }

    // ---------- 화면 구성 ----------
    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(14), px(18), px(14), px(24))
        }
        root.addView(TextView(this).apply {
            text = "폰 부하 모니터"; textSize = 22f; setTextColor(Palette.TEXT)
            typeface = Typeface.DEFAULT_BOLD
        })
        root.addView(TextView(this).apply {
            text = "1초마다 갱신 · CPU 부하는 클럭 기준 추정치"
            textSize = 12f; setTextColor(Palette.SUB); setPadding(0, px(2), 0, px(12))
        })

        // 게이지 3개
        cpuGauge = GaugeView(this, "CPU 부하")
        tempGauge = GaugeView(this, "온도")
        ramGauge = GaugeView(this, "RAM")
        val gauges = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(cpuGauge, tempGauge, ramGauge).forEachIndexed { i, g ->
            gauges.addView(g, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                if (i > 0) marginStart = px(6)
            })
        }
        root.addView(card(gauges))

        thermalText = TextView(this).apply { textSize = 13f; setTextColor(Palette.TEXT) }
        root.addView(card(thermalText))

        coreBars = CoreBarsView(this)
        root.addView(card(coreBars, "CPU 코어별 클럭"))

        cpuGraph = LineGraphView(this, "CPU 부하 (최근 60초)", "%", Palette.BLUE, 0f, 100f)
        tempGraph = LineGraphView(this, "온도 (최근 60초)", "°C", Palette.ORANGE, decimals = 1)
        ramGraph = LineGraphView(this, "RAM 사용률 (최근 60초)", "%", Palette.PURPLE, 0f, 100f)
        currentGraph = LineGraphView(this, "배터리 전류 (최근 60초)", " mA", Palette.GREEN, fixedMin = 0f)
        root.addView(card(cpuGraph))
        root.addView(card(tempGraph))
        root.addView(card(ramGraph))

        batteryText = TextView(this).apply { textSize = 13f; setTextColor(Palette.TEXT); setPadding(0, 0, 0, px(8)) }
        val battBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(batteryText); addView(currentGraph)
        }
        root.addView(card(battBox, "배터리"))

        return ScrollView(this).apply {
            setBackgroundColor(Palette.BG)
            addView(root, MATCH_PARENT, WRAP_CONTENT)
        }
    }

    private fun card(content: View, title: String? = null): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(14), px(12), px(14), px(12))
            background = GradientDrawable().apply {
                setColor(Palette.CARD); cornerRadius = 16 * d
            }
        }
        if (title != null) box.addView(TextView(this).apply {
            text = title; textSize = 13f; setTextColor(Palette.SUB); setPadding(0, 0, 0, px(8))
        })
        box.addView(content, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        box.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = px(10) }
        return box
    }

    // ---------- 갱신 ----------
    private fun update() {
        val s = runCatching { reader.read() }.getOrNull() ?: return

        // CPU
        val cpuPct = s.cpuLoad?.times(100)
        cpuGauge.set(s.cpuLoad, cpuPct?.let { "${it.toInt()}%" } ?: "--",
            if (s.cpuLoad == null) "읽기 불가" else "${s.cores.count { it.curKhz != null }}/${s.cores.size} 코어")
        coreBars.set(s.cores)
        cpuGraph.push(cpuPct)

        // 온도: CPU 센서가 열려 있으면 그것, 아니면 배터리 온도
        val temp = s.cpuTempC ?: s.batteryTempC
        val tempSrc = if (s.cpuTempC != null) "CPU 센서" else "배터리 기준"
        // 25°C → 0, 50°C → 1 로 게이지 표시
        tempGauge.set(temp?.let { (it - 25f) / 25f }, temp?.let { "%.1f°".format(it) } ?: "--", tempSrc)
        tempGraph.push(temp)

        // RAM
        val ramRatio = if (s.ramTotal > 0) s.ramUsed.toFloat() / s.ramTotal else null
        ramGauge.set(ramRatio, ramRatio?.let { "${(it * 100).toInt()}%" } ?: "--",
            "%.1f/%.1fGB".format(s.ramUsed / 1e9, s.ramTotal / 1e9))
        ramGraph.push(ramRatio?.times(100))

        // 발열 상태
        val status = s.thermalStatus?.let { thermalLabel(it) } ?: "이 기기에선 확인 불가"
        val headroom = s.thermalHeadroom?.let {
            "\n스로틀링까지 여유: ${((1f - it).coerceIn(0f, 1f) * 100).toInt()}%  (100%=아주 여유, 0%=속도 제한 시작)"
        } ?: ""
        val battTemp = s.batteryTempC?.let { "\n배터리 온도: %.1f°C".format(it) } ?: ""
        thermalText.text = "발열 상태: $status$headroom$battTemp"

        // 배터리
        val parts = mutableListOf<String>()
        s.batteryLevel?.let { parts += "잔량 $it%" }
        parts += if (s.charging) "충전 중" else "사용 중(방전)"
        s.voltageV?.let { parts += "%.2fV".format(it) }
        if (s.currentMa != null && s.voltageV != null)
            parts += "%.2fW".format(s.currentMa / 1000f * s.voltageV)
        batteryText.text = parts.joinToString("  ·  ")
        currentGraph.push(s.currentMa)
    }

    private fun thermalLabel(st: Int) = when (st) {
        PowerManager.THERMAL_STATUS_NONE -> "정상 🟢"
        PowerManager.THERMAL_STATUS_LIGHT -> "약간 따뜻함 🟢"
        PowerManager.THERMAL_STATUS_MODERATE -> "따뜻함 🟡"
        PowerManager.THERMAL_STATUS_SEVERE -> "뜨거움 (성능 제한) 🟠"
        PowerManager.THERMAL_STATUS_CRITICAL -> "매우 뜨거움 🔴"
        PowerManager.THERMAL_STATUS_EMERGENCY -> "위험 🔴"
        PowerManager.THERMAL_STATUS_SHUTDOWN -> "종료 직전 🔴"
        else -> "알 수 없음"
    }

    private fun px(dp: Int) = (dp * d).toInt()
}
