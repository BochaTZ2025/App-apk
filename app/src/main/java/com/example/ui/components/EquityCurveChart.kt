package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.EntryAlert
import com.example.data.model.JournalEntry
import com.example.data.model.JournalStatus
import com.example.ui.theme.BearishCrimson
import com.example.ui.theme.BearishCrimsonDim
import com.example.ui.theme.BgPrimary
import com.example.ui.theme.BorderGlass
import com.example.ui.theme.BullishEmerald
import com.example.ui.theme.BullishEmeraldDim
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.SurfaceHigher
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class EquityPoint(
    val timestampMillis: Long,
    val balanceUsd: Double,
    val rDelta: Double
)

@Composable
fun EquityCurveCard(
    alerts: List<EntryAlert>,
    journalEntries: List<JournalEntry>,
    currentBalance: Double,
    riskPercent: Double
) {
    val riskUsd = currentBalance * (riskPercent / 100.0)
    val points = remember(alerts, journalEntries, currentBalance, riskPercent) {
        val events = mutableListOf<Pair<Long, Double>>()
        alerts.filter { it.outcomeEnum.isClosed }.forEach { a ->
            val ts = a.hitTimestampMillis.takeIf { it > 0L } ?: a.createdAtMillis
            events.add(ts to (a.resultR * riskUsd))
        }
        journalEntries.filter { it.statusEnum != JournalStatus.PENDING }.forEach { j ->
            events.add(j.updatedAtMillis to (j.rMultipleResult * riskUsd))
        }
        val sorted = events.sortedBy { it.first }
        val totalDelta = sorted.sumOf { it.second }
        val startBalance = (currentBalance - totalDelta).coerceAtLeast(0.0)

        val curve = mutableListOf<EquityPoint>()
        curve.add(EquityPoint(sorted.firstOrNull()?.first ?: System.currentTimeMillis(), startBalance, 0.0))
        var running = startBalance
        sorted.forEach { (ts, usdDelta) ->
            running = (running + usdDelta).coerceAtLeast(0.0)
            curve.add(EquityPoint(ts, running, usdDelta))
        }
        curve
    }

    val startBal = points.firstOrNull()?.balanceUsd ?: currentBalance
    val endBal = points.lastOrNull()?.balanceUsd ?: currentBalance
    val peakBal = points.maxOfOrNull { it.balanceUsd } ?: currentBalance
    val maxDdUsd = remember(points) {
        var peak = 0.0
        var maxDd = 0.0
        points.forEach { p ->
            peak = max(peak, p.balanceUsd)
            maxDd = max(maxDd, peak - p.balanceUsd)
        }
        maxDd
    }
    val isUp = endBal >= startBal
    val lineColor = if (isUp) BullishEmerald else BearishCrimson

    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "EQUITY CURVE & DRAWDOWN",
                    style = MaterialTheme.typography.labelSmall,
                    color = GoldAccent,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "$${"%,.2f".format(endBal)} (${if (endBal - startBal >= 0) "+" else "-"}$${"%,.2f".format(abs(endBal - startBal))})",
                    style = MaterialTheme.typography.titleMedium,
                    color = lineColor,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Peak: $${"%,.0f".format(peakBal)}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text(
                    text = "Max DD: -$${"%,.2f".format(maxDdUsd)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (maxDdUsd > 0.0) BearishCrimson else TextMuted
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (points.size < 2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(BgPrimary)
                    .border(1.dp, BorderGlass, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Close signals or log Journal outcomes to plot your live equity curve.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }
        } else {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(BgPrimary)
                    .padding(12.dp)
            ) {
                val minVal = points.minOf { it.balanceUsd }
                val maxVal = points.maxOf { it.balanceUsd }
                val range = (maxVal - minVal).takeIf { it > 0.01 } ?: 100.0
                val padLow = minVal - range * 0.1
                val padHigh = maxVal + range * 0.1
                val totalSpan = (padHigh - padLow).coerceAtLeast(1.0)

                val stepX = size.width / (points.size - 1).coerceAtLeast(1)

                fun yFor(v: Double): Float {
                    val norm = ((v - padLow) / totalSpan).toFloat()
                    return size.height - norm * size.height
                }

                // Baseline dashed line at start balance
                val baseY = yFor(startBal)
                drawLine(
                    color = Color(0xFF475569),
                    start = Offset(0f, baseY),
                    end = Offset(size.width, baseY),
                    strokeWidth = 1.5f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                )

                val linePath = Path()
                val fillPath = Path()
                points.forEachIndexed { idx, pt ->
                    val x = idx * stepX
                    val y = yFor(pt.balanceUsd)
                    if (idx == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, size.height)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                    if (idx == points.lastIndex) {
                        fillPath.lineTo(x, size.height)
                        fillPath.close()
                    }
                }

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        listOf(lineColor.copy(alpha = 0.28f), Color.Transparent)
                    )
                )
                drawPath(
                    path = linePath,
                    color = lineColor,
                    style = Stroke(width = 4f, cap = StrokeCap.Round)
                )

                points.forEachIndexed { idx, pt ->
                    val x = idx * stepX
                    val y = yFor(pt.balanceUsd)
                    drawCircle(
                        color = if (pt.balanceUsd >= startBal) BullishEmerald else BearishCrimson,
                        radius = 5f,
                        center = Offset(x, y)
                    )
                }
            }
        }
    }
}

@Composable
fun DailyPnlCalendarCard(
    alerts: List<EntryAlert>,
    journalEntries: List<JournalEntry>,
    accountBalance: Double,
    riskPercent: Double
) {
    val riskUsd = accountBalance * (riskPercent / 100.0)
    val nowCal = remember { Calendar.getInstance() }
    val monthTitle = remember { SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date()) }
    val daysInMonth = nowCal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val targetYear = nowCal.get(Calendar.YEAR)
    val targetMonth = nowCal.get(Calendar.MONTH)

    val pnlByDay = remember(alerts, journalEntries, accountBalance, riskPercent) {
        val map = mutableMapOf<Int, Double>()
        val cal = Calendar.getInstance()

        fun addRecord(ts: Long, usd: Double) {
            if (ts <= 0L) return
            cal.timeInMillis = ts
            if (cal.get(Calendar.YEAR) == targetYear && cal.get(Calendar.MONTH) == targetMonth) {
                val dom = cal.get(Calendar.DAY_OF_MONTH)
                map[dom] = (map[dom] ?: 0.0) + usd
            }
        }

        alerts.filter { it.outcomeEnum.isClosed }.forEach { a ->
            val ts = a.hitTimestampMillis.takeIf { it > 0L } ?: a.createdAtMillis
            addRecord(ts, a.resultR * riskUsd)
        }
        journalEntries.filter { it.statusEnum != JournalStatus.PENDING }.forEach { j ->
            addRecord(j.updatedAtMillis, j.rMultipleResult * riskUsd)
        }
        map
    }

    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "DAILY P&L CALENDAR ($monthTitle)",
                style = MaterialTheme.typography.labelSmall,
                color = GoldAccent,
                fontWeight = FontWeight.Bold
            )
            val greenDays = pnlByDay.values.count { it > 0.0 }
            val redDays = pnlByDay.values.count { it < 0.0 }
            Text(
                text = "${greenDays}W / ${redDays}L days",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }
        Spacer(Modifier.height(10.dp))

        val rows = (1..daysInMonth).chunked(7)
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            rows.forEach { week ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    week.forEach { day ->
                        val pnl = pnlByDay[day]
                        val bg = when {
                            pnl == null -> SurfaceHigher
                            pnl > 0.0 -> BullishEmeraldDim
                            pnl < 0.0 -> BearishCrimsonDim
                            else -> SurfaceHigher
                        }
                        val border = when {
                            pnl == null -> BorderGlass
                            pnl > 0.0 -> BullishEmerald.copy(alpha = 0.6f)
                            pnl < 0.0 -> BearishCrimson.copy(alpha = 0.6f)
                            else -> BorderGlass
                        }
                        val txtColor = when {
                            pnl == null -> TextMuted
                            pnl > 0.0 -> BullishEmerald
                            pnl < 0.0 -> BearishCrimson
                            else -> TextPrimary
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(7.dp))
                                .background(bg)
                                .border(1.dp, border, RoundedCornerShape(7.dp))
                                .padding(vertical = 5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = day.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = txtColor,
                                fontWeight = FontWeight.Bold
                            )
                            if (pnl != null && abs(pnl) >= 0.01) {
                                Text(
                                    text = "${if (pnl >= 0) "+" else "-"}$${"%.0f".format(abs(pnl))}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = txtColor
                                )
                            }
                        }
                    }
                    repeat(7 - week.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
