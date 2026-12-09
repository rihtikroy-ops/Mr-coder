package com.example.llama

import java.io.File
import kotlin.math.roundToLong

enum class ThreadMode(val label: String, val threadsHint: Int, val description: String) {
    ECO("Eco", 2, "Low heat & battery impact (2 threads)"),
    BALANCED("Balanced", 4, "Recommended for 6-8 GB RAM devices (4 threads)"),
    PERFORMANCE("Performance", 6, "Max throughput on flagship cores (6 threads)"),
}

/**
 * Hardware RAM & CPU guard reading live /proc/meminfo.
 * Ensures only one heavy GGUF model fits safely in memory at a time.
 */
object RamGuard {

    data class RamStatus(
        val totalBytes: Long,
        val availableBytes: Long,
    ) {
        fun totalMB(): Long = totalBytes / (1024L * 1024L)
        fun availableMB(): Long = availableBytes / (1024L * 1024L)
        fun usedPercent(): Int {
            if (totalBytes <= 0L) return 0
            return (((totalBytes - availableBytes).toDouble() / totalBytes.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        }
    }

    data class Verdict(
        val canLoad: Boolean,
        val estimatedRequiredMB: Long,
        val availableMB: Long,
        val reason: String,
    )

    fun readStatus(): RamStatus {
        var totalKb = 0L
        var availKb = 0L
        var freeKb = 0L
        runCatching {
            File("/proc/meminfo").forEachLine { line ->
                val parts = line.trim().split(Regex("\\s+"))
                if (parts.size >= 2) {
                    val value = parts[1].toLongOrNull() ?: 0L
                    when {
                        line.startsWith("MemTotal:") -> totalKb = value
                        line.startsWith("MemAvailable:") -> availKb = value
                        line.startsWith("MemFree:") -> freeKb = value
                    }
                }
            }
        }
        val effectiveTotal = if (totalKb > 0) totalKb * 1024L else Runtime.getRuntime().maxMemory() * 4L
        val effectiveAvail = when {
            availKb > 0 -> availKb * 1024L
            freeKb > 0 -> freeKb * 1024L
            else -> effectiveTotal / 2L
        }
        return RamStatus(totalBytes = effectiveTotal, availableBytes = effectiveAvail)
    }

    fun estimatedRuntimeBytes(modelSizeBytes: Long): Long {
        val kvOverhead = (modelSizeBytes * 0.30).roundToLong()
        val runtimeFixed = 200L * 1024L * 1024L
        return modelSizeBytes + kvOverhead + runtimeFixed
    }

    fun check(modelSizeBytes: Long, status: RamStatus = readStatus()): Verdict {
        val requiredBytes = estimatedRuntimeBytes(modelSizeBytes)
        val requiredMB = requiredBytes / (1024L * 1024L)
        val availMB = status.availableMB()
        val totalMB = status.totalMB()

        return when {
            isHeavyModel(modelSizeBytes) && totalMB < 10_240L -> Verdict(
                canLoad = false,
                estimatedRequiredMB = requiredMB,
                availableMB = availMB,
                reason = "Requires ~12 GB+ device RAM (${totalMB} MB detected). Use 1.5B-3B models.",
            )
            availMB < requiredMB -> Verdict(
                canLoad = false,
                estimatedRequiredMB = requiredMB,
                availableMB = availMB,
                reason = "Needs ~${requiredMB} MB free RAM (${availMB} MB available right now).",
            )
            else -> Verdict(
                canLoad = true,
                estimatedRequiredMB = requiredMB,
                availableMB = availMB,
                reason = "Fits safely (~${requiredMB} MB est. vs ${availMB} MB free).",
            )
        }
    }

    fun isHeavyModel(sizeBytes: Long): Boolean = sizeBytes >= 3_800_000_000L

    fun recommendMode(status: RamStatus = readStatus()): ThreadMode {
        val cores = Runtime.getRuntime().availableProcessors()
        val totalMB = status.totalMB()
        return when {
            totalMB >= 10_240L && cores >= 8 -> ThreadMode.PERFORMANCE
            totalMB >= 5_120L && cores >= 4 -> ThreadMode.BALANCED
            else -> ThreadMode.ECO
        }
    }

    fun clusterProfile(): String {
        val cores = Runtime.getRuntime().availableProcessors()
        val abi = android.os.Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        return "$cores cores • $abi"
    }
}
