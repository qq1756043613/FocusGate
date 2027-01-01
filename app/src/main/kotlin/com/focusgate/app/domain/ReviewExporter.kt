package com.focusgate.app.domain

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ReviewExporter {

    private sealed interface TimelineEntry {
        val timestamp: Long
        data class Session(val record: UsageSessionRecord) : TimelineEntry {
            override val timestamp: Long = record.startWallMs
        }
        data class Blocked(val record: BlockedAttemptRecord) : TimelineEntry {
            override val timestamp: Long = record.timestampWallMs
        }
        data class Saved(val record: SavedImpulseRecord) : TimelineEntry {
            override val timestamp: Long = record.timestampWallMs
        }
    }

    private fun dateTimeFormatter() = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA)
    private fun dateFormatter() = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)
    private fun timeFormatter() = SimpleDateFormat("HH:mm", Locale.CHINA)

    fun toCsv(snapshot: ReviewSnapshot): String {
        val fmt = dateTimeFormatter()
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.appendLine("记录类型,时间,应用名称,包名,打开目的,申请时长(分钟),实际使用(秒),结果说明")

        data class Row(val sortTs: Long, val line: String)
        val rows = mutableListOf<Row>()

        for (s in snapshot.sessions) {
            val endLabel = when (s.endReason) {
                SessionEndReason.TIME_UP -> "时间到期自动锁定"
                SessionEndReason.EARLY_FINISH -> "主动提前结束 (+1 清醒星)"
            }
            val line = listOf(
                "放行使用",
                fmt.format(Date(s.startWallMs)),
                s.appName,
                s.packageName,
                s.purpose,
                s.requestedMinutes.toString(),
                s.actualDurationSeconds.toString(),
                endLabel
            ).joinToString(",") { escapeCsv(it) }
            rows.add(Row(s.startWallMs, line))
        }

        for (b in snapshot.blockedAttempts) {
            val remMin = ((b.remainingCooldownMs + 59_999L) / 60_000L).coerceAtLeast(1L)
            val line = listOf(
                "冷却/宵禁拦截",
                fmt.format(Date(b.timestampWallMs)),
                b.appName,
                b.packageName,
                b.lastPurpose.orEmpty(),
                "0",
                "0",
                "剩余锁定约 $remMin 分钟"
            ).joinToString(",") { escapeCsv(it) }
            rows.add(Row(b.timestampWallMs, line))
        }

        for (sv in snapshot.savedImpulses) {
            val line = listOf(
                "主动劝退",
                fmt.format(Date(sv.timestampWallMs)),
                sv.appName,
                sv.packageName,
                "打开前主动放弃",
                "0",
                "0",
                "点亮 1 颗清醒星"
            ).joinToString(",") { escapeCsv(it) }
            rows.add(Row(sv.timestampWallMs, line))
        }

        rows.sortedByDescending { it.sortTs }.forEach { sb.appendLine(it.line) }
        return sb.toString()
    }

    fun toMarkdown(snapshot: ReviewSnapshot, exportedAtMs: Long = System.currentTimeMillis()): String {
        val dtFmt = dateTimeFormatter()
        val dayFmt = dateFormatter()
        val tmFmt = timeFormatter()
        val summary = snapshot.summary
        val earlyRate = if (summary.totalSessions > 0) {
            summary.earlyFinishCount * 100 / summary.totalSessions
        } else 0

        val sb = StringBuilder()
        sb.appendLine("# 念止 FocusGate · 应用使用复盘日志")
        sb.appendLine()
        sb.appendLine("- **统计范围**：${snapshot.rangeLabel}")
        sb.appendLine("- **导出时间**：${dtFmt.format(Date(exportedAtMs))}")
        sb.appendLine()
        sb.appendLine("## 核心指标")
        sb.appendLine()
        sb.appendLine("| 指标 | 数值 |")
        sb.appendLine("| :--- | :--- |")
        sb.appendLine("| 点亮清醒星 | ${summary.totalMindfulStars} 颗 |")
        sb.appendLine("| 主动劝退次数 | ${summary.totalSavedImpulses} 次 |")
        sb.appendLine("| 总放行次数 | ${summary.totalSessions} 次 |")
        sb.appendLine("| 累计实际使用 | ${GateStateCalculator.formatHumanMinutes(summary.totalActualSeconds)} |")
        sb.appendLine("| 冷却/宵禁拦截 | ${summary.totalBlockedAttempts} 次 |")
        sb.appendLine("| 主动提前结束 | ${summary.earlyFinishCount} 次（${earlyRate}%） |")
        sb.appendLine()

        if (summary.perAppBreakdown.isNotEmpty()) {
            sb.appendLine("## 分应用汇总")
            sb.appendLine()
            sb.appendLine("| 应用 | 放行次数 | 累计时长 | 主动劝退 | 提前结束 | 锁定拦截 |")
            sb.appendLine("| :--- | :---: | :---: | :---: | :---: | :---: |")
            for (item in summary.perAppBreakdown) {
                sb.appendLine(
                    "| ${escapeMd(item.appName)} | ${item.sessionCount} | " +
                        "${GateStateCalculator.formatHumanMinutes(item.totalActualSeconds)} | " +
                        "${item.savedImpulseCount} | ${item.earlyFinishCount} | ${item.blockedAttemptCount} |"
                )
            }
            sb.appendLine()
        }

        sb.appendLine("## 详细目的流水")
        sb.appendLine()

        val combined = buildList<TimelineEntry> {
            snapshot.sessions.forEach { add(TimelineEntry.Session(it)) }
            snapshot.blockedAttempts.forEach { add(TimelineEntry.Blocked(it)) }
            snapshot.savedImpulses.forEach { add(TimelineEntry.Saved(it)) }
        }.sortedByDescending { it.timestamp }

        if (combined.isEmpty()) {
            sb.appendLine("> 当前时间范围内暂无使用或拦截记录。")
        } else {
            val groupedByDay = combined.groupBy { dayFmt.format(Date(it.timestamp)) }
            for ((day, entries) in groupedByDay) {
                sb.appendLine("### $day")
                sb.appendLine()
                for (entry in entries) {
                    when (entry) {
                        is TimelineEntry.Session -> {
                            val r = entry.record
                            val badge = if (r.endReason == SessionEndReason.EARLY_FINISH) "提前结束 ✦" else "到期锁定"
                            val actual = GateStateCalculator.formatHumanMinutes(r.actualDurationSeconds)
                            sb.appendLine(
                                "- **${tmFmt.format(Date(r.startWallMs))}** · **${escapeMd(r.appName)}** " +
                                    "（申请 ${r.requestedMinutes} 分钟 · 实际 $actual · $badge）"
                            )
                            sb.appendLine("  > 目的：${escapeMd(r.purpose)}")
                        }
                        is TimelineEntry.Blocked -> {
                            val b = entry.record
                            val remMin = ((b.remainingCooldownMs + 59_999L) / 60_000L).coerceAtLeast(1L)
                            sb.appendLine(
                                "- **${tmFmt.format(Date(b.timestampWallMs))}** · **${escapeMd(b.appName)}** · " +
                                    "冷却/宵禁拦截（剩余约 $remMin 分钟）"
                            )
                        }
                        is TimelineEntry.Saved -> {
                            val sv = entry.record
                            sb.appendLine(
                                "- **${tmFmt.format(Date(sv.timestampWallMs))}** · **${escapeMd(sv.appName)}** · " +
                                    "✦ 主动放弃打开（点亮 1 颗清醒星）"
                            )
                        }
                    }
                }
                sb.appendLine()
            }
        }

        return sb.toString()
    }

    private fun escapeCsv(value: String): String {
        val needsQuote = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needsQuote) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    private fun escapeMd(value: String): String {
        return value.replace("|", "\\|").replace("\n", " ")
    }
}
