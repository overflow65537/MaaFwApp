package com.aliothmoon.maafw.remote.internal

import com.aliothmoon.maafw.third.Command
import com.aliothmoon.maafw.third.Ln

/**
 * 导出目标虚拟屏的 WindowManager 关键状态。
 *
 * 用于确认游戏窗口实际拿到的 cutout / system bar insets，避免只凭虚拟屏的
 * DisplayInfo 推断，而漏掉 OEM 在窗口层注入的安全区。
 */
internal object WindowInsetsDiagnostics {

    private const val DELAY_MS = 15_000L
    private const val MAX_DISPLAY_LINES = 90
    private const val MAX_WINDOW_LINES = 90

    fun schedule(displayId: Int, packageName: String?) {
        if (displayId <= 0) {
            return
        }
        Thread({
            try {
                Thread.sleep(DELAY_MS)
                dump(displayId, packageName)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }, "WindowInsetsDiagnostics").apply { isDaemon = true }.start()
    }

    private fun dump(displayId: Int, packageName: String?) {
        val output = try {
            Command.execReadOutput("dumpsys", "window")
        } catch (e: Exception) {
            Ln.w("WindowDiag: dumpsys window failed", e)
            return
        }
        val lines = output.lineSequence().toList()
        val displayLines = extractDisplaySection(lines, displayId)
        Ln.i("WindowDiag display $displayId:\n" + displayLines.joinToString("\n"))

        if (!packageName.isNullOrEmpty()) {
            val windowLines = extractWindowSection(lines, packageName)
            if (windowLines.isNotEmpty()) {
                Ln.i("WindowDiag window $packageName:\n" + windowLines.joinToString("\n"))
            } else {
                Ln.w("WindowDiag: no window section found for $packageName")
            }
        }
    }

    private fun extractDisplaySection(lines: List<String>, displayId: Int): List<String> {
        val start = lines.indexOfFirst {
            it.trimStart().startsWith("Display: mDisplayId=$displayId ")
        }
        if (start < 0) {
            return listOf("(display section not found)")
        }
        val out = ArrayList<String>()
        out += lines[start]
        for (i in start + 1 until lines.size) {
            val line = lines[i]
            if (line.startsWith("  Display: mDisplayId=")) {
                break
            }
            if (isDisplayDiagnosticLine(line)) {
                out += line
                if (out.size >= MAX_DISPLAY_LINES) {
                    break
                }
            }
        }
        return out
    }

    private fun isDisplayDiagnosticLine(line: String): Boolean {
        val t = line.trimStart()
        return t.startsWith("init=") ||
            t.startsWith("overrideConfig=") ||
            t.startsWith("mCurrentFocus=") ||
            t.startsWith("mFocusedApp=") ||
            t.startsWith("DisplayFrames ") ||
            t.startsWith("ROTATION_") ||
            t.startsWith("WindowInsetsStateController") ||
            t.startsWith("InsetsState") ||
            t.startsWith("mDisplayFrame=") ||
            t.startsWith("mDisplayCutout=") ||
            t.startsWith("mRoundedCorners=") ||
            t.startsWith("mRoundedCornerFrame=") ||
            t.startsWith("mDisplayShape=") ||
            t.startsWith("InsetsSource ") ||
            t.startsWith("mDecorInsetsInfo:") ||
            t.startsWith("mLastLetterboxDetails=") ||
            t.startsWith("mNavigationBarPosition=") ||
            t.startsWith("mTopIsFullscreen=")
    }

    private fun extractWindowSection(lines: List<String>, packageName: String): List<String> {
        val start = lines.indexOfFirst { line ->
            line.trimStart().startsWith("Window #") && line.contains(packageName)
        }
        if (start < 0) {
            return emptyList()
        }
        val out = ArrayList<String>()
        for (i in start until lines.size) {
            val line = lines[i]
            if (i > start && line.trimStart().startsWith("Window #")) {
                break
            }
            if (i > start && line.isNotEmpty() && !line.startsWith(" ")) {
                break
            }
            out += line
            if (out.size >= MAX_WINDOW_LINES) {
                break
            }
        }
        return out
    }
}
