package com.focusgate.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.focusgate.app.data.ReviewRange
import com.focusgate.app.domain.BlockedAttemptRecord
import com.focusgate.app.domain.DailyStarCount
import com.focusgate.app.domain.GateStateCalculator
import com.focusgate.app.domain.ReviewSnapshot
import com.focusgate.app.domain.SavedImpulseRecord
import com.focusgate.app.domain.SessionEndReason
import com.focusgate.app.domain.UsageSessionRecord
import com.focusgate.app.ui.components.AppIcons
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.hypot
import kotlin.random.Random

private enum class TimelineFilter(val label: String) {
    ALL("全部"),
    SAVED("主动劝退"),
    SESSIONS("放行目的"),
    BLOCKED("锁定拦截")
}

private sealed interface UiTimelineItem {
    val sortTs: Long
    val key: String

    data class Session(val record: UsageSessionRecord) : UiTimelineItem {
        override val sortTs: Long = record.startWallMs
        override val key: String = "s_${record.id}_${record.startWallMs}"
    }

    data class Blocked(val record: BlockedAttemptRecord) : UiTimelineItem {
        override val sortTs: Long = record.timestampWallMs
        override val key: String = "b_${record.id}_${record.timestampWallMs}"
    }

    data class Saved(val record: SavedImpulseRecord) : UiTimelineItem {
        override val sortTs: Long = record.timestampWallMs
        override val key: String = "sv_${record.id}_${record.timestampWallMs}"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(
    selectedRange: ReviewRange,
    snapshot: ReviewSnapshot,
    onSelectRange: (ReviewRange) -> Unit,
    onSaveMarkdown: () -> Unit,
    onSaveCsv: () -> Unit,
    onShareMarkdown: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var timelineFilter by remember { mutableStateOf(TimelineFilter.ALL) }
    var showExportSheet by remember { mutableStateOf(false) }
    val dtFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.CHINA) }

    val timelineItems = remember(snapshot, searchQuery, timelineFilter) {
        val q = searchQuery.trim().lowercase()
        buildList {
            if (timelineFilter == TimelineFilter.ALL || timelineFilter == TimelineFilter.SAVED) {
                snapshot.savedImpulses.forEach { sv ->
                    if (q.isEmpty() || sv.appName.lowercase().contains(q)) {
                        add(UiTimelineItem.Saved(sv))
                    }
                }
            }
            if (timelineFilter == TimelineFilter.ALL || timelineFilter == TimelineFilter.SESSIONS) {
                snapshot.sessions.forEach { s ->
                    if (q.isEmpty() ||
                        s.appName.lowercase().contains(q) ||
                        s.purpose.lowercase().contains(q)
                    ) {
                        add(UiTimelineItem.Session(s))
                    }
                }
            }
            if (timelineFilter == TimelineFilter.ALL || timelineFilter == TimelineFilter.BLOCKED) {
                snapshot.blockedAttempts.forEach { b ->
                    if (q.isEmpty() ||
                        b.appName.lowercase().contains(q) ||
                        b.lastPurpose.orEmpty().lowercase().contains(q)
                    ) {
                        add(UiTimelineItem.Blocked(b))
                    }
                }
            }
        }.sortedByDescending { it.sortTs }
    }

    val summary = snapshot.summary

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "复盘",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .clickable { showExportSheet = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(AppIcons.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("导出", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        // Sleek segmented range selector
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    ReviewRange.entries.forEach { range ->
                        val selected = selectedRange == range
                        val shortLabel = when (range) {
                            ReviewRange.TODAY -> "今日"
                            ReviewRange.LAST_7_DAYS -> "7 天"
                            ReviewRange.LAST_30_DAYS -> "30 天"
                            ReviewRange.ALL -> "全部"
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(11.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.surface else Color.Transparent
                                )
                                .clickable { onSelectRange(range) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = shortLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }

        // Mindful Starlight Sky + 28-Day Heatmap Card
        item {
            MindfulStarlightCard(
                starCount = summary.totalMindfulStars,
                savedCount = summary.totalSavedImpulses,
                earlyFinishCount = summary.earlyFinishCount,
                heatmap = snapshot.heatmap28Days
            )
        }

        // Unified 2x2 minimalist metrics card
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        MetricCell(
                            label = "主动劝退",
                            value = "${summary.totalSavedImpulses}",
                            unit = "次",
                            accentPrimary = summary.totalSavedImpulses > 0,
                            modifier = Modifier.weight(1f)
                        )
                        MetricCell(
                            label = "放行次数",
                            value = "${summary.totalSessions}",
                            unit = "次",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Row(modifier = Modifier.fillMaxWidth()) {
                        MetricCell(
                            label = "累计使用",
                            value = GateStateCalculator.formatHumanMinutes(summary.totalActualSeconds),
                            unit = "",
                            modifier = Modifier.weight(1f)
                        )
                        MetricCell(
                            label = "冷却/宵禁拦截",
                            value = "${summary.totalBlockedAttempts}",
                            unit = "次",
                            accentError = summary.totalBlockedAttempts > 0,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Per-app distribution
        if (summary.perAppBreakdown.isNotEmpty()) {
            item {
                val maxWeight = summary.perAppBreakdown.maxOf {
                    (it.totalActualSeconds + it.savedImpulseCount * 60L).coerceAtLeast(1L)
                }
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "应用分布",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        summary.perAppBreakdown.forEach { item ->
                            val w = (item.totalActualSeconds + item.savedImpulseCount * 60L).coerceAtLeast(1L)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item.appName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "劝退${item.savedImpulseCount} · ${GateStateCalculator.formatHumanMinutes(item.totalActualSeconds)} · 拦${item.blockedAttemptCount}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (w.toFloat() / maxWeight.toFloat()).coerceIn(0.06f, 1f) },
                                    strokeCap = StrokeCap.Round,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Timeline header + search + filter pills
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "清醒与目的流水",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 2.dp)
                )
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("搜索目的或应用名") },
                    leadingIcon = { Icon(AppIcons.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TimelineFilter.entries.forEach { f ->
                        val active = timelineFilter == f
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                            border = if (active) null else BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .clickable { timelineFilter = f }
                        ) {
                            Text(
                                text = f.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        if (timelineItems.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "当前范围暂无记录。每次主动克制、写下目的或被冷却拦下的瞬间都会沉淀在这里。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        } else {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        timelineItems.forEachIndexed { idx, item ->
                            when (item) {
                                is UiTimelineItem.Saved -> SavedTimelineRow(item.record, dtFmt)
                                is UiTimelineItem.Session -> SessionTimelineRow(item.record, dtFmt)
                                is UiTimelineItem.Blocked -> BlockedTimelineRow(item.record, dtFmt)
                            }
                            if (idx < timelineItems.lastIndex) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showExportSheet) {
        ModalBottomSheet(
            onDismissRequest = { showExportSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "导出「${snapshot.rangeLabel}」复盘",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                ExportActionRow(
                    icon = AppIcons.Description,
                    title = "保存为 Markdown 日志 (.md)",
                    subtitle = "含清醒星统计与按日分组的目的流水",
                    onClick = {
                        showExportSheet = false
                        onSaveMarkdown()
                    }
                )
                ExportActionRow(
                    icon = AppIcons.TableChart,
                    title = "保存为 CSV 表格 (.csv)",
                    subtitle = "UTF-8 编码，Excel / WPS 直接打开不乱码",
                    onClick = {
                        showExportSheet = false
                        onSaveCsv()
                    }
                )
                ExportActionRow(
                    icon = AppIcons.Share,
                    title = "直接分享 Markdown",
                    subtitle = "发送到微信文件传输助手、备忘录或 Obsidian",
                    onClick = {
                        showExportSheet = false
                        onShareMarkdown()
                    }
                )
            }
        }
    }
}

@Composable
private fun MindfulStarlightCard(
    starCount: Int,
    savedCount: Int,
    earlyFinishCount: Int,
    heatmap: List<DailyStarCount>
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val visibleStars = starCount.coerceAtMost(64)
    val starPositions = remember(visibleStars) {
        val rng = Random(20270101)
        List(visibleStars) { idx ->
            Triple(
                0.08f + rng.nextFloat() * 0.84f,
                0.18f + rng.nextFloat() * 0.68f,
                idx % 3 == 0
            )
        }
    }
    val dustPositions = remember {
        val rng = Random(90210)
        List(28) {
            Triple(
                0.04f + rng.nextFloat() * 0.92f,
                0.08f + rng.nextFloat() * 0.84f,
                0.2f + rng.nextFloat() * 0.35f
            )
        }
    }

    val cardBg = if (isDark) Color(0xFF0E1619) else Color(0xFFFFFFFF)
    val cardBorder = if (isDark) null else BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
    val titleColor = if (isDark) Color(0xFF8AB5A4) else Color(0xFF1F5A47)
    val subColor = if (isDark) Color(0xFF7B8C95) else Color(0xFF6B7780)
    val starNumberColor = if (isDark) Color(0xFFF3C67A) else Color(0xFFB5711D)
    val skyColors = if (isDark) {
        listOf(Color(0xFF091013), Color(0xFF132225))
    } else {
        listOf(Color(0xFFF1F5F3), Color(0xFFE4EEE9))
    }
    val lineColor = if (isDark) Color(0xFF74B49C).copy(alpha = 0.16f) else Color(0xFF1F5A47).copy(alpha = 0.14f)
    val dustColor = if (isDark) Color(0xFFAEC7BE) else Color(0xFF7A968B)
    val goldStar = if (isDark) Color(0xFFF6CB82) else Color(0xFFC98225)
    val sageStar = if (isDark) Color(0xFFD7EFE5) else Color(0xFF286E58)

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = cardBg,
        border = cardBorder,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "清醒星图",
                        style = MaterialTheme.typography.labelMedium,
                        color = titleColor
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (starCount == 0) {
                            "每次主动放弃打开或提前结束，点亮 1 颗星"
                        } else {
                            "主动劝退 $savedCount 次 · 提前结束 $earlyFinishCount 次"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = subColor
                    )
                }
                Text(
                    text = "✦ $starCount",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = starNumberColor
                )
            }

            Spacer(Modifier.height(12.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(124.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.verticalGradient(colors = skyColors))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    dustPositions.forEach { (nx, ny, alpha) ->
                        drawCircle(
                            color = dustColor.copy(alpha = alpha * 0.35f),
                            radius = 1.6f,
                            center = Offset(nx * size.width, ny * size.height)
                        )
                    }

                    if (starPositions.size >= 3) {
                        val maxDist = size.width * 0.22f
                        for (i in starPositions.indices) {
                            val p1 = Offset(starPositions[i].first * size.width, starPositions[i].second * size.height)
                            for (j in i + 1 until minOf(i + 6, starPositions.size)) {
                                val p2 = Offset(starPositions[j].first * size.width, starPositions[j].second * size.height)
                                if (hypot(p1.x - p2.x, p1.y - p2.y) < maxDist) {
                                    drawLine(
                                        color = lineColor,
                                        start = p1,
                                        end = p2,
                                        strokeWidth = 1.1f
                                    )
                                }
                            }
                        }
                    }

                    starPositions.forEach { (nx, ny, isGold) ->
                        val c = Offset(nx * size.width, ny * size.height)
                        val core = if (isGold) goldStar else sageStar
                        drawCircle(color = core.copy(alpha = 0.16f), radius = 10f, center = c)
                        drawCircle(color = core.copy(alpha = 0.42f), radius = 5f, center = c)
                        drawCircle(color = core, radius = 2.6f, center = c)
                    }
                }

                if (starCount == 0) {
                    Text(
                        text = "等待点亮第一颗清醒星 ✦",
                        style = MaterialTheme.typography.labelSmall,
                        color = subColor,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }

            if (heatmap.size == 28) {
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "近 28 天清醒热力图",
                        style = MaterialTheme.typography.labelSmall,
                        color = subColor
                    )
                    Text(
                        text = "越亮越清醒",
                        style = MaterialTheme.typography.labelSmall,
                        color = subColor.copy(alpha = 0.75f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    heatmap.chunked(14).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            rowItems.forEach { day ->
                                val cellColor = if (isDark) {
                                    when {
                                        day.starCount <= 0 -> Color(0xFF192429)
                                        day.starCount == 1 -> Color(0xFF235243)
                                        day.starCount <= 3 -> Color(0xFF449176)
                                        else -> Color(0xFFE8B064)
                                    }
                                } else {
                                    when {
                                        day.starCount <= 0 -> Color(0xFFEDF1EE)
                                        day.starCount == 1 -> Color(0xFFBBDCD0)
                                        day.starCount <= 3 -> Color(0xFF539B82)
                                        else -> Color(0xFFD6933A)
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(cellColor)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricCell(
    label: String,
    value: String,
    unit: String,
    accentPrimary: Boolean = false,
    accentError: Boolean = false,
    modifier: Modifier = Modifier
) {
    val valColor = when {
        accentError -> MaterialTheme.colorScheme.error
        accentPrimary -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    Column(modifier = modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = valColor
            )
            if (unit.isNotEmpty()) {
                Spacer(Modifier.width(3.dp))
                Text(
                    text = unit,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun ExportActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SavedTimelineRow(
    record: SavedImpulseRecord,
    dtFmt: SimpleDateFormat
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${record.appName} · 主动劝退 ✦",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "${dtFmt.format(Date(record.timestampWallMs))} · 打开前主动放弃，点亮 1 颗清醒星",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SessionTimelineRow(
    record: UsageSessionRecord,
    dtFmt: SimpleDateFormat
) {
    val early = record.endReason == SessionEndReason.EARLY_FINISH
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(
                            if (early) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                        )
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = record.appName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = dtFmt.format(Date(record.startWallMs)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = if (early) "提前结束 ✦" else "到期锁定",
                style = MaterialTheme.typography.labelSmall,
                color = if (early) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = record.purpose,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(start = 15.dp)
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = "申请 ${record.requestedMinutes}m · 实际 ${GateStateCalculator.formatHumanMinutes(record.actualDurationSeconds)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 15.dp)
        )
    }
}

@Composable
private fun BlockedTimelineRow(
    record: BlockedAttemptRecord,
    dtFmt: SimpleDateFormat
) {
    val remMin = ((record.remainingCooldownMs + 59_999L) / 60_000L).coerceAtLeast(1L)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.error)
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${record.appName} · 锁定拦截",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.error
            )
            Text(
                text = "${dtFmt.format(Date(record.timestampWallMs))} · 剩余约 ${remMin} 分钟",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
