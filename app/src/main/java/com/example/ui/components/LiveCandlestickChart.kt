package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardDoubleArrowRight
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.MarketInstrument
import com.example.data.model.TradeSetup
import com.example.ui.theme.BearishCrimson
import com.example.ui.theme.BgPrimary
import com.example.ui.theme.BorderGlass
import com.example.ui.theme.BullishEmerald
import com.example.ui.theme.CyanSignal
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHigher
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun LiveCandlestickChart(
    instrument: MarketInstrument,
    activeSetup: TradeSetup?,
    modifier: Modifier = Modifier
) {
    val allCandles = instrument.candles
    if (allCandles.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(250.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(BgPrimary)
                .border(1.dp, BorderGlass, RoundedCornerShape(16.dp))
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (instrument.isLiveFeedConnected && instrument.bidPrice > 0.0) {
                    "Live Spot: ${instrument.formatPrice(instrument.bidPrice)} — Waiting for live OHLC candles or switch to TradingView / Deriv."
                } else {
                    "Offline — unable to reach live market candle feed. Tap refresh or switch to TradingView / Deriv."
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        }
        return
    }

    var visibleCount by remember(instrument.symbol) { mutableIntStateOf(46) }
    var panBarsFromRight by remember(instrument.symbol, instrument.timeframe) { mutableFloatStateOf(0f) }
    var crosshairEnabled by remember { mutableStateOf(false) }
    var crosshairLocalIdx by remember { mutableIntStateOf(-1) }
    var crosshairYRatio by remember { mutableFloatStateOf(0.5f) }

    var showEma by remember { mutableStateOf(true) }
    var showOrderBlock by remember { mutableStateOf(true) }
    var showRsi by remember { mutableStateOf(true) }
    var showAskLine by remember { mutableStateOf(true) }

    val clampedVisibleCount = visibleCount.coerceIn(16, min(120, allCandles.size))
    val maxPan = (allCandles.size - clampedVisibleCount).coerceAtLeast(0).toFloat()
    val effectivePan = panBarsFromRight.coerceIn(0f, maxPan)
    val endIdxExclusive = (allCandles.size - effectivePan.roundToInt()).coerceIn(clampedVisibleCount, allCandles.size)
    val startIdx = (endIdxExclusive - clampedVisibleCount).coerceAtLeast(0)

    val visibleCandles = allCandles.subList(startIdx, endIdxExclusive)
    val visibleEma20 = if (instrument.ema20Series.size == allCandles.size) {
        instrument.ema20Series.subList(startIdx, endIdxExclusive)
    } else emptyList()
    val visibleEma50 = if (instrument.ema50Series.size == allCandles.size) {
        instrument.ema50Series.subList(startIdx, endIdxExclusive)
    } else emptyList()
    val visibleRsi = if (instrument.rsi14Series.size == allCandles.size) {
        instrument.rsi14Series.subList(startIdx, endIdxExclusive)
    } else emptyList()

    val inspectedCandle = if (crosshairEnabled && crosshairLocalIdx in visibleCandles.indices) {
        visibleCandles[crosshairLocalIdx]
    } else {
        visibleCandles.last()
    }
    val inspectedRsi = if (crosshairEnabled && crosshairLocalIdx in visibleRsi.indices) {
        visibleRsi[crosshairLocalIdx]
    } else {
        visibleRsi.lastOrNull() ?: 50.0
    }

    val timeFormatter = remember(instrument.timeframe) {
        val pattern = when (instrument.timeframe) {
            "D1" -> "dd MMM"
            "H4" -> "dd/MM HH:mm"
            else -> "HH:mm"
        }
        SimpleDateFormat(pattern, Locale.getDefault())
    }
    val fullTimeFormatter = remember {
        SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.getDefault())
    }

    val textMeasurer = rememberTextMeasurer()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(BgPrimary)
            .border(1.dp, BorderGlass, RoundedCornerShape(14.dp))
            .padding(10.dp)
    ) {
        // MT5 Chart Top Header: Symbol, TF, OHLC & Spread
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${instrument.symbol}, ${instrument.timeframe}",
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Spread ${instrument.spreadPoints} pts • ${instrument.dataSourceLabel}",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }

        Spacer(Modifier.height(3.dp))

        // MT5 OHLC Ticker Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val ohlcColor = if (inspectedCandle.close >= inspectedCandle.open) BullishEmerald else BearishCrimson
            Text(
                text = "O ${instrument.formatPrice(inspectedCandle.open)}  " +
                    "H ${instrument.formatPrice(inspectedCandle.high)}  " +
                    "L ${instrument.formatPrice(inspectedCandle.low)}  " +
                    "C ${instrument.formatPrice(inspectedCandle.close)}",
                style = MaterialTheme.typography.labelSmall,
                color = ohlcColor
            )
        }

        if (crosshairEnabled && crosshairLocalIdx in visibleCandles.indices) {
            Text(
                text = "Bar: ${fullTimeFormatter.format(Date(inspectedCandle.timestampSec * 1000L))}",
                style = MaterialTheme.typography.labelSmall,
                color = CyanSignal
            )
        }

        Spacer(Modifier.height(6.dp))

        // MT5 Chart Toolbar (Crosshair, Zoom -, Zoom +, Jump to Latest, Overlay toggles)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Mt5ToolChip(
                label = if (crosshairEnabled) "Crosshair ON" else "Crosshair",
                selected = crosshairEnabled,
                accent = CyanSignal,
                icon = Icons.Default.MyLocation,
                modifier = Modifier.testTag("mt5_crosshair_toggle"),
                onClick = {
                    crosshairEnabled = !crosshairEnabled
                    if (crosshairEnabled && crosshairLocalIdx !in visibleCandles.indices) {
                        crosshairLocalIdx = visibleCandles.lastIndex
                        crosshairYRatio = 0.5f
                    }
                }
            )
            Mt5IconToolButton(
                icon = Icons.Default.Add,
                contentDescription = "Zoom in chart",
                onClick = {
                    visibleCount = (visibleCount - 10).coerceAtLeast(16)
                }
            )
            Mt5IconToolButton(
                icon = Icons.Default.Remove,
                contentDescription = "Zoom out chart",
                onClick = {
                    visibleCount = (visibleCount + 10).coerceAtMost(min(120, allCandles.size))
                }
            )
            if (effectivePan > 0.5f) {
                Mt5ToolChip(
                    label = "Latest",
                    selected = true,
                    accent = GoldAccent,
                    icon = Icons.Default.KeyboardDoubleArrowRight,
                    onClick = { panBarsFromRight = 0f }
                )
            }
            Mt5ToolChip(
                label = "EMA",
                selected = showEma,
                accent = CyanSignal,
                onClick = { showEma = !showEma }
            )
            Mt5ToolChip(
                label = "ASK",
                selected = showAskLine,
                accent = BearishCrimson,
                onClick = { showAskLine = !showAskLine }
            )
            Mt5ToolChip(
                label = "OB",
                selected = showOrderBlock,
                accent = GoldAccent,
                onClick = { showOrderBlock = !showOrderBlock }
            )
            Mt5ToolChip(
                label = "RSI",
                selected = showRsi,
                accent = BullishEmerald,
                onClick = { showRsi = !showRsi }
            )
        }

        Spacer(Modifier.height(8.dp))

        // MAIN MT5 PRICE CHART CANVAS + Y-AXIS + X-AXIS
        val axisLabelStyle = remember {
            TextStyle(
                fontFamily = JetBrainsMonoFamily,
                fontSize = 9.5.sp,
                color = TextMuted
            )
        }
        val tagLabelStyle = remember {
            TextStyle(
                fontFamily = JetBrainsMonoFamily,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = BgPrimary
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(252.dp)
                .clipToBounds()
                .pointerInput(crosshairEnabled, visibleCandles.size, allCandles.size) {
                    detectTapGestures(
                        onTap = { offset ->
                            val axisWidthPx = 66.dp.toPx()
                            val plotW = (size.width - axisWidthPx).coerceAtLeast(1f)
                            val candleAreaW = plotW * 0.93f
                            val step = candleAreaW / visibleCandles.size.toFloat()
                            val idx = (offset.x / step).toInt().coerceIn(0, visibleCandles.lastIndex)
                            if (crosshairEnabled) {
                                crosshairLocalIdx = idx
                                val chartH = (size.height - 20.dp.toPx()).coerceAtLeast(1f)
                                crosshairYRatio = (offset.y / chartH).coerceIn(0f, 1f)
                            }
                        }
                    )
                }
                .pointerInput(crosshairEnabled, visibleCandles.size, allCandles.size) {
                    if (crosshairEnabled) {
                        detectDragGestures(
                            onDrag = { change, _ ->
                                change.consume()
                                val axisWidthPx = 66.dp.toPx()
                                val plotW = (size.width - axisWidthPx).coerceAtLeast(1f)
                                val candleAreaW = plotW * 0.93f
                                val step = candleAreaW / visibleCandles.size.toFloat()
                                crosshairLocalIdx = (change.position.x / step).toInt()
                                    .coerceIn(0, visibleCandles.lastIndex)
                                val chartH = (size.height - 20.dp.toPx()).coerceAtLeast(1f)
                                crosshairYRatio = (change.position.y / chartH).coerceIn(0f, 1f)
                            }
                        )
                    } else {
                        detectTransformGestures { _, pan, zoom, _ ->
                            if (abs(zoom - 1f) > 0.01f) {
                                val nextCount = (visibleCount / zoom).roundToInt()
                                    .coerceIn(16, min(120, allCandles.size))
                                visibleCount = nextCount
                            }
                            if (abs(pan.x) > 0.5f) {
                                val axisWidthPx = 66.dp.toPx()
                                val plotW = (size.width - axisWidthPx).coerceAtLeast(1f)
                                val step = (plotW * 0.93f) / visibleCandles.size.toFloat()
                                val barsDelta = pan.x / step.coerceAtLeast(1f)
                                panBarsFromRight = (panBarsFromRight + barsDelta).coerceIn(0f, maxPan)
                            }
                        }
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val axisWidth = 66.dp.toPx()
                val timeAxisHeight = 20.dp.toPx()
                val plotWidth = (size.width - axisWidth).coerceAtLeast(1f)
                val plotHeight = (size.height - timeAxisHeight).coerceAtLeast(1f)
                val candleAreaWidth = plotWidth * 0.93f // MT5 chart shift buffer on right

                // Compute price range including visible candles, Bid/Ask, and optional OB
                var rawMin = visibleCandles.minOf { it.low }
                var rawMax = visibleCandles.maxOf { it.high }
                if (effectivePan < 2f) {
                    rawMin = min(rawMin, instrument.bidPrice)
                    rawMax = max(rawMax, instrument.askPrice)
                }
                if (showOrderBlock) {
                    val obInRange = instrument.orderBlockLow > rawMin * 0.92 &&
                        instrument.orderBlockHigh < rawMax * 1.08
                    if (obInRange) {
                        rawMin = min(rawMin, instrument.orderBlockLow)
                        rawMax = max(rawMax, instrument.orderBlockHigh)
                    }
                }
                val baseRange = (rawMax - rawMin).coerceAtLeast(instrument.pipSize * 4.0)
                val pad = baseRange * 0.12
                val minP = rawMin - pad
                val maxP = rawMax + pad
                val totalRange = (maxP - minP).coerceAtLeast(1e-6)

                fun priceToY(price: Double): Float {
                    val norm = ((price - minP) / totalRange).toFloat().coerceIn(0f, 1f)
                    return plotHeight * (1f - norm)
                }

                fun yToPrice(y: Float): Double {
                    val norm = 1.0 - (y / plotHeight).coerceIn(0f, 1f)
                    return minP + norm * totalRange
                }

                // MT5 Dotted Horizontal Gridlines & Right Price Scale Labels
                val gridDash = PathEffect.dashPathEffect(floatArrayOf(3f, 6f), 0f)
                val hTicks = 5
                for (i in 0..hTicks) {
                    val frac = i / hTicks.toFloat()
                    val y = plotHeight * (0.08f + frac * 0.84f)
                    val tickPrice = yToPrice(y)
                    drawLine(
                        color = Color.White.copy(alpha = 0.08f),
                        start = Offset(0f, y),
                        end = Offset(plotWidth, y),
                        strokeWidth = 1f,
                        pathEffect = gridDash
                    )
                    val measured = textMeasurer.measure(
                        text = instrument.formatPrice(tickPrice),
                        style = axisLabelStyle
                    )
                    drawText(
                        textLayoutResult = measured,
                        topLeft = Offset(
                            x = plotWidth + 5.dp.toPx(),
                            y = (y - measured.size.height / 2f).coerceIn(0f, plotHeight - measured.size.height)
                        )
                    )
                }

                // MT5 Dotted Vertical Time Separator Gridlines & Bottom Time Labels
                val stepX = candleAreaWidth / visibleCandles.size.toFloat()
                val vStepBars = max(6, visibleCandles.size / 4)
                for (idx in visibleCandles.indices step vStepBars) {
                    val x = idx * stepX + stepX / 2f
                    drawLine(
                        color = Color.White.copy(alpha = 0.07f),
                        start = Offset(x, 0f),
                        end = Offset(x, plotHeight),
                        strokeWidth = 1f,
                        pathEffect = gridDash
                    )
                    val label = timeFormatter.format(Date(visibleCandles[idx].timestampSec * 1000L))
                    val measured = textMeasurer.measure(text = label, style = axisLabelStyle)
                    val textX = (x - measured.size.width / 2f)
                        .coerceIn(0f, (plotWidth - measured.size.width).coerceAtLeast(0f))
                    drawText(
                        textLayoutResult = measured,
                        topLeft = Offset(textX, plotHeight + 3.dp.toPx())
                    )
                }

                // Axis divider borders (MT5 frame)
                drawLine(
                    color = BorderGlass,
                    start = Offset(plotWidth, 0f),
                    end = Offset(plotWidth, plotHeight),
                    strokeWidth = 1.dp.toPx()
                )
                drawLine(
                    color = BorderGlass,
                    start = Offset(0f, plotHeight),
                    end = Offset(size.width, plotHeight),
                    strokeWidth = 1.dp.toPx()
                )

                // Clip plot area so candles/zones never bleed into axes
                clipRect(left = 0f, top = 0f, right = plotWidth, bottom = plotHeight) {
                    // Order Block zone
                    if (showOrderBlock) {
                        val obTopY = priceToY(instrument.orderBlockHigh)
                        val obBottomY = priceToY(instrument.orderBlockLow)
                        drawRect(
                            color = GoldAccent.copy(alpha = 0.10f),
                            topLeft = Offset(0f, min(obTopY, obBottomY)),
                            size = Size(plotWidth, max(3f, abs(obBottomY - obTopY)))
                        )
                    }

                    val bodyWidth = (stepX * 0.62f).coerceIn(2.5f, 16f)
                    val maxVol = visibleCandles.maxOf { it.volume }.coerceAtLeast(1.0)

                    visibleCandles.forEachIndexed { idx, c ->
                        val centerX = idx * stepX + stepX / 2f
                        val isBull = c.close >= c.open
                        val candleColor = if (isBull) BullishEmerald else BearishCrimson

                        // Subtle tick-volume histogram at bottom (MT5 Volumes style)
                        if (c.volume > 0.0) {
                            val volH = ((c.volume / maxVol) * plotHeight * 0.11f).toFloat()
                            drawRect(
                                color = candleColor.copy(alpha = 0.16f),
                                topLeft = Offset(centerX - bodyWidth / 2f, plotHeight - volH),
                                size = Size(bodyWidth, volH)
                            )
                        }

                        // Wick
                        val highY = priceToY(c.high)
                        val lowY = priceToY(c.low)
                        drawLine(
                            color = candleColor,
                            start = Offset(centerX, highY),
                            end = Offset(centerX, lowY),
                            strokeWidth = 1.3.dp.toPx(),
                            cap = StrokeCap.Round
                        )

                        // Candle body
                        val openY = priceToY(c.open)
                        val closeY = priceToY(c.close)
                        val topY = min(openY, closeY)
                        val bodyH = max(1.8.dp.toPx(), abs(closeY - openY))
                        drawRect(
                            color = candleColor,
                            topLeft = Offset(centerX - bodyWidth / 2f, topY),
                            size = Size(bodyWidth, bodyH)
                        )
                    }

                    // EMA 20 & EMA 50 overlays
                    if (showEma && visibleEma20.size == visibleCandles.size && visibleEma20.size > 1) {
                        val ema20Path = Path()
                        visibleEma20.forEachIndexed { idx, value ->
                            val x = idx * stepX + stepX / 2f
                            val y = priceToY(value)
                            if (idx == 0) ema20Path.moveTo(x, y) else ema20Path.lineTo(x, y)
                        }
                        drawPath(
                            path = ema20Path,
                            color = CyanSignal.copy(alpha = 0.92f),
                            style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    if (showEma && visibleEma50.size == visibleCandles.size && visibleEma50.size > 1) {
                        val ema50Path = Path()
                        visibleEma50.forEachIndexed { idx, value ->
                            val x = idx * stepX + stepX / 2f
                            val y = priceToY(value)
                            if (idx == 0) ema50Path.moveTo(x, y) else ema50Path.lineTo(x, y)
                        }
                        drawPath(
                            path = ema50Path,
                            color = GoldAccent.copy(alpha = 0.8f),
                            style = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }

                    // Active AI Setup SL / TP1 lines
                    if (activeSetup != null && activeSetup.pair.equals(instrument.symbol, ignoreCase = true)) {
                        val slVal = activeSetup.stopLoss.filter { it.isDigit() || it == '.' }.toDoubleOrNull()
                        val tp1Val = activeSetup.tp1.filter { it.isDigit() || it == '.' }.toDoubleOrNull()
                        if (slVal != null && slVal in minP..maxP) {
                            val slY = priceToY(slVal)
                            drawLine(
                                color = BearishCrimson,
                                start = Offset(0f, slY),
                                end = Offset(plotWidth, slY),
                                strokeWidth = 1.2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                            )
                        }
                        if (tp1Val != null && tp1Val in minP..maxP) {
                            val tpY = priceToY(tp1Val)
                            drawLine(
                                color = BullishEmerald,
                                start = Offset(0f, tpY),
                                end = Offset(plotWidth, tpY),
                                strokeWidth = 1.2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                            )
                        }
                    }

                    // MT5 Ask Line (Red/Crimson upper spread line)
                    if (showAskLine) {
                        val askY = priceToY(instrument.askPrice)
                        drawLine(
                            color = BearishCrimson.copy(alpha = 0.85f),
                            start = Offset(0f, askY),
                            end = Offset(plotWidth, askY),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    // MT5 Bid Line (Active Market Price line)
                    val bidY = priceToY(instrument.bidPrice)
                    drawLine(
                        color = BullishEmerald.copy(alpha = 0.9f),
                        start = Offset(0f, bidY),
                        end = Offset(plotWidth, bidY),
                        strokeWidth = 1.1.dp.toPx()
                    )

                    // Crosshair lines inside plot
                    if (crosshairEnabled && crosshairLocalIdx in visibleCandles.indices) {
                        val cx = crosshairLocalIdx * stepX + stepX / 2f
                        val cy = (crosshairYRatio * plotHeight).coerceIn(0f, plotHeight)
                        drawLine(
                            color = Color.White.copy(alpha = 0.55f),
                            start = Offset(cx, 0f),
                            end = Offset(cx, plotHeight),
                            strokeWidth = 1.dp.toPx()
                        )
                        drawLine(
                            color = Color.White.copy(alpha = 0.55f),
                            start = Offset(0f, cy),
                            end = Offset(plotWidth, cy),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                }

                // Right Y-Axis Pinned Price Tags (MT5 style)
                if (showAskLine) {
                    val askY = priceToY(instrument.askPrice)
                    val askLayout = textMeasurer.measure(
                        text = instrument.formatPrice(instrument.askPrice),
                        style = tagLabelStyle.copy(color = Color.White)
                    )
                    val tagH = askLayout.size.height + 4.dp.toPx()
                    val tagTop = (askY - tagH / 2f).coerceIn(0f, plotHeight - tagH)
                    drawRoundRect(
                        color = BearishCrimson,
                        topLeft = Offset(plotWidth + 2.dp.toPx(), tagTop),
                        size = Size(axisWidth - 4.dp.toPx(), tagH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                    drawText(
                        textLayoutResult = askLayout,
                        topLeft = Offset(plotWidth + 5.dp.toPx(), tagTop + 2.dp.toPx())
                    )
                }

                val bidY = priceToY(instrument.bidPrice)
                val bidLayout = textMeasurer.measure(
                    text = instrument.formatPrice(instrument.bidPrice),
                    style = tagLabelStyle
                )
                val bidTagH = bidLayout.size.height + 4.dp.toPx()
                val bidTagTop = (bidY - bidTagH / 2f).coerceIn(0f, plotHeight - bidTagH)
                drawRoundRect(
                    color = BullishEmerald,
                    topLeft = Offset(plotWidth + 2.dp.toPx(), bidTagTop),
                    size = Size(axisWidth - 4.dp.toPx(), bidTagH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
                drawText(
                    textLayoutResult = bidLayout,
                    topLeft = Offset(plotWidth + 5.dp.toPx(), bidTagTop + 2.dp.toPx())
                )

                if (crosshairEnabled && crosshairLocalIdx in visibleCandles.indices) {
                    val cy = (crosshairYRatio * plotHeight).coerceIn(0f, plotHeight)
                    val crossPrice = yToPrice(cy)
                    val crossLayout = textMeasurer.measure(
                        text = instrument.formatPrice(crossPrice),
                        style = tagLabelStyle
                    )
                    val cH = crossLayout.size.height + 4.dp.toPx()
                    val cTop = (cy - cH / 2f).coerceIn(0f, plotHeight - cH)
                    drawRoundRect(
                        color = CyanSignal,
                        topLeft = Offset(plotWidth + 2.dp.toPx(), cTop),
                        size = Size(axisWidth - 4.dp.toPx(), cH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                    drawText(
                        textLayoutResult = crossLayout,
                        topLeft = Offset(plotWidth + 5.dp.toPx(), cTop + 2.dp.toPx())
                    )
                }
            }
        }

        // MT5 INDICATOR SUB-WINDOW: RSI(14)
        if (showRsi && visibleRsi.size == visibleCandles.size && visibleRsi.size > 1) {
            HorizontalDivider(color = BorderGlass)
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "RSI(14)  ${"%.2f".format(inspectedRsi)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanSignal,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = when {
                        inspectedRsi >= 70.0 -> "Overbought (>=70)"
                        inspectedRsi <= 30.0 -> "Oversold (<=30)"
                        else -> "Neutral (30-70)"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        inspectedRsi >= 70.0 -> BearishCrimson
                        inspectedRsi <= 30.0 -> BullishEmerald
                        else -> TextMuted
                    }
                )
            }
            Spacer(Modifier.height(3.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                val axisWidth = 66.dp.toPx()
                val plotW = (size.width - axisWidth).coerceAtLeast(1f)
                val plotH = size.height
                val candleAreaW = plotW * 0.93f
                val stepX = candleAreaW / visibleRsi.size.toFloat()

                fun rsiToY(v: Double): Float {
                    val norm = (v.coerceIn(0.0, 100.0) / 100.0).toFloat()
                    return plotH * (1f - norm)
                }

                val dash = PathEffect.dashPathEffect(floatArrayOf(4f, 6f), 0f)
                listOf(70.0, 30.0).forEach { lvl ->
                    val y = rsiToY(lvl)
                    drawLine(
                        color = Color.White.copy(alpha = 0.14f),
                        start = Offset(0f, y),
                        end = Offset(plotW, y),
                        strokeWidth = 1f,
                        pathEffect = dash
                    )
                    val measured = textMeasurer.measure(
                        text = "${lvl.toInt()}.0",
                        style = axisLabelStyle
                    )
                    drawText(
                        textLayoutResult = measured,
                        topLeft = Offset(
                            plotW + 5.dp.toPx(),
                            (y - measured.size.height / 2f).coerceIn(0f, plotH - measured.size.height)
                        )
                    )
                }

                drawLine(
                    color = BorderGlass,
                    start = Offset(plotW, 0f),
                    end = Offset(plotW, plotH),
                    strokeWidth = 1.dp.toPx()
                )

                val rsiPath = Path()
                visibleRsi.forEachIndexed { idx, value ->
                    val x = idx * stepX + stepX / 2f
                    val y = rsiToY(value)
                    if (idx == 0) rsiPath.moveTo(x, y) else rsiPath.lineTo(x, y)
                }
                drawPath(
                    path = rsiPath,
                    color = CyanSignal,
                    style = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "OB: ${instrument.formatPrice(instrument.orderBlockLow)} - ${instrument.formatPrice(instrument.orderBlockHigh)}",
                style = MaterialTheme.typography.labelSmall,
                color = GoldAccent
            )
            Text(
                text = instrument.detectedPattern,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }
    }
}

@Composable
private fun Mt5ToolChip(
    label: String,
    selected: Boolean,
    accent: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) accent.copy(alpha = 0.16f) else SurfaceHigher)
            .border(
                1.dp,
                if (selected) accent.copy(alpha = 0.7f) else BorderGlass,
                RoundedCornerShape(7.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accent else TextMuted,
                modifier = Modifier.size(13.dp)
            )
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) accent else TextMuted,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun Mt5IconToolButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(32.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(SurfaceHigher)
            .border(1.dp, BorderGlass, RoundedCornerShape(7.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = TextPrimary,
            modifier = Modifier.size(15.dp)
        )
    }
}
