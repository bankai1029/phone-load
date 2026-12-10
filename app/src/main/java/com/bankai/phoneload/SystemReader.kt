package com.bankai.phoneload

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import java.io.File
import kotlin.math.abs

data class CoreInfo(val index: Int, val curKhz: Long?, val minKhz: Long?, val maxKhz: Long?) {
    /** 최소~최대 클럭 사이에서 현재 클럭이 어디쯤인지 (0~1). 못 읽으면 null */
    val load: Float?
        get() {
            val c = curKhz ?: return null
            val mx = maxKhz ?: return null
            val mn = minKhz ?: 0L
            if (mx <= mn) return null
            return ((c - mn).toFloat() / (mx - mn)).coerceIn(0f, 1f)
        }
}

data class Snapshot(
    val cores: List<CoreInfo>,
    val cpuLoad: Float?,          // 코어 평균 (0~1)
    val cpuTempC: Float?,         // thermal zone에서 읽은 CPU 온도
    val batteryTempC: Float?,
    val thermalStatus: Int?,      // PowerManager.THERMAL_STATUS_*
    val thermalHeadroom: Float?,  // 1.0이면 스로틀링 시작 지점
    val ramUsed: Long,
    val ramTotal: Long,
    val batteryLevel: Int?,
    val currentMa: Float?,        // 절댓값 mA
    val voltageV: Float?,
    val charging: Boolean,
)

class SystemReader(private val ctx: Context) {
    private val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    private val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager

    private val coreCount: Int = run {
        val dirs = File("/sys/devices/system/cpu").listFiles { f -> f.name.matches(Regex("cpu\\d+")) }
        dirs?.size?.takeIf { it > 0 } ?: Runtime.getRuntime().availableProcessors()
    }

    // 최소/최대 클럭은 안 바뀌니 한 번만 읽음
    private val minFreq = LongArray(coreCount) { readLong("/sys/devices/system/cpu/cpu$it/cpufreq/cpuinfo_min_freq") ?: -1 }
    private val maxFreq = LongArray(coreCount) { readLong("/sys/devices/system/cpu/cpu$it/cpufreq/cpuinfo_max_freq") ?: -1 }

    private val cpuZones: List<File> = findCpuThermalZones()

    fun read(): Snapshot {
        val cores = (0 until coreCount).map { i ->
            CoreInfo(
                i,
                readLong("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq"),
                minFreq[i].takeIf { it >= 0 },
                maxFreq[i].takeIf { it > 0 },
            )
        }
        val loads = cores.mapNotNull { it.load }
        val cpuLoad = if (loads.isEmpty()) null else loads.average().toFloat()

        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }

        val batt: Intent? = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val tempRaw = batt?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val voltRaw = batt?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
        val status = batt?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).takeIf { it in 0..100 }

        return Snapshot(
            cores = cores,
            cpuLoad = cpuLoad,
            cpuTempC = readCpuTemp(),
            batteryTempC = if (tempRaw == Int.MIN_VALUE) null else tempRaw / 10f,
            thermalStatus = if (Build.VERSION.SDK_INT >= 29) pm.currentThermalStatus else null,
            thermalHeadroom = if (Build.VERSION.SDK_INT >= 30)
                pm.getThermalHeadroom(0).takeIf { !it.isNaN() } else null,
            ramUsed = mi.totalMem - mi.availMem,
            ramTotal = mi.totalMem,
            batteryLevel = level,
            currentMa = readCurrentMa(),
            voltageV = if (voltRaw > 0) (if (voltRaw > 1000) voltRaw / 1000f else voltRaw.toFloat()) else null,
            charging = charging,
        )
    }

    private fun readCurrentMa(): Float? {
        val raw = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        if (raw == 0 || raw == Int.MIN_VALUE) return null
        val a = abs(raw.toLong())
        // 원래는 µA 단위인데, 일부 기기는 mA로 줌
        return if (a < 20_000) a.toFloat() else a / 1000f
    }

    private fun readCpuTemp(): Float? {
        val temps = cpuZones.mapNotNull { z ->
            readLong(File(z, "temp").path)?.let { v -> if (abs(v) > 1000) v / 1000f else v.toFloat() }
        }.filter { it in 5f..130f }
        return temps.maxOrNull()
    }

    private fun findCpuThermalZones(): List<File> {
        val zones = File("/sys/class/thermal").listFiles { f -> f.name.startsWith("thermal_zone") } ?: return emptyList()
        val keys = listOf("cpu", "tsens", "soc", "ap", "mtktscpu", "big", "little")
        return zones.filter { z ->
            val type = runCatching { File(z, "type").readText().trim().lowercase() }.getOrNull() ?: return@filter false
            keys.any { type.contains(it) } && readLong(File(z, "temp").path) != null
        }
    }

    private fun readLong(path: String): Long? =
        runCatching { File(path).readText().trim().toLong() }.getOrNull()
}
