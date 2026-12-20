package com.arash.chartist

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

// ---------- Indicator engine (built-in) + basic MQL4/MQL5 converter ----------

enum class IndType { SMA, EMA, RSI, MACD, BOLL, ARASH }

data class IndicatorConfig(
    val type: IndType,
    val period: Int = 20,
    val period2: Int = 26,
    val signal: Int = 9,
    val deviation: Double = 2.0,
    val colorIdx: Int = 0,
    val source: String = "built-in"
) {
    val isOscillator: Boolean get() = type == IndType.RSI || type == IndType.MACD
    val label: String
        get() = when (type) {
            IndType.SMA -> "SMA($period)"
            IndType.EMA -> "EMA($period)"
            IndType.RSI -> "RSI($period)"
            IndType.MACD -> "MACD($period,$period2,$signal)"
            IndType.BOLL -> "Bollinger($period, $deviation)"
            IndType.ARASH -> "Arash Pattern"
        }
    fun serialize(): String = "${type.name},$period,$period2,$signal,$deviation,$colorIdx,$source"
    companion object {
        fun parse(s: String): IndicatorConfig? {
            val f = s.split(",")
            if (f.size < 7) return null
            return try {
                IndicatorConfig(IndType.valueOf(f[0]), f[1].toInt(), f[2].toInt(), f[3].toInt(),
                    f[4].toDouble(), f[5].toInt(), f.drop(6).joinToString(","))
            } catch (e: Exception) { null }
        }
    }
}

val INDICATOR_COLORS = listOf(
    Color(0xFF2962FF), Color(0xFFFF6D00), Color(0xFF9C27B0),
    Color(0xFF00897B), Color(0xFFD81B60), Color(0xFF6D4C41)
)

fun smaSeries(values: List<Double>, period: Int): List<Double?> {
    if (period <= 0) return values.map { null }
    val out = ArrayList<Double?>(values.size)
    var sum = 0.0
    for (i in values.indices) {
        sum += values[i]
        if (i >= period) sum -= values[i - period]
        out.add(if (i >= period - 1) sum / period else null)
    }
    return out
}

fun emaSeries(values: List<Double>, period: Int): List<Double?> {
    if (period <= 0 || values.isEmpty()) return values.map { null }
    val k = 2.0 / (period + 1)
    val out = ArrayList<Double?>(values.size)
    var ema: Double? = null
    for (i in values.indices) {
        ema = if (ema == null) {
            if (i >= period - 1) values.subList(i - period + 1, i + 1).average() else null
        } else values[i] * k + ema * (1 - k)
        out.add(ema)
    }
    return out
}

fun rsiSeries(values: List<Double>, period: Int): List<Double?> {
    val out = MutableList<Double?>(values.size) { null }
    if (period <= 0 || values.size <= period) return out
    var gain = 0.0; var loss = 0.0
    for (i in 1..period) {
        val d = values[i] - values[i - 1]
        if (d > 0) gain += d else loss -= d
    }
    gain /= period; loss /= period
    out[period] = if (loss == 0.0) 100.0 else 100.0 - 100.0 / (1.0 + gain / loss)
    for (i in period + 1 until values.size) {
        val d = values[i] - values[i - 1]
        gain = (gain * (period - 1) + if (d > 0) d else 0.0) / period
        loss = (loss * (period - 1) + if (d < 0) -d else 0.0) / period
        out[i] = if (loss == 0.0) 100.0 else 100.0 - 100.0 / (1.0 + gain / loss)
    }
    return out
}

/** Returns (macd line, signal line, histogram). */
fun macdSeries(values: List<Double>, fast: Int, slow: Int, signal: Int):
        Triple<List<Double?>, List<Double?>, List<Double?>> {
    val ef = emaSeries(values, fast)
    val es = emaSeries(values, slow)
    val line = values.indices.map { i ->
        val a = ef[i]; val b = es[i]
        if (a != null && b != null) a - b else null
    }
    val lineVals = line.map { it ?: 0.0 }
    val firstIdx = line.indexOfFirst { it != null }
    val sigRaw = emaSeries(lineVals, signal)
    val sig = values.indices.map { i ->
        if (firstIdx >= 0 && i >= firstIdx + signal - 1) sigRaw[i] else null
    }
    val hist = values.indices.map { i ->
        val a = line[i]; val b = sig[i]
        if (a != null && b != null) a - b else null
    }
    return Triple(line, sig, hist)
}

/** Returns (middle, upper, lower). */
fun bollingerSeries(values: List<Double>, period: Int, deviation: Double):
        Triple<List<Double?>, List<Double?>, List<Double?>> {
    val mid = smaSeries(values, period)
    val upper = MutableList<Double?>(values.size) { null }
    val lower = MutableList<Double?>(values.size) { null }
    for (i in values.indices) {
        val m = mid[i] ?: continue
        var sq = 0.0
        for (j in i - period + 1..i) sq += (values[j] - m) * (values[j] - m)
        val sd = kotlin.math.sqrt(sq / period)
        upper[i] = m + deviation * sd
        lower[i] = m - deviation * sd
    }
    return Triple(mid, upper, lower)
}

// ---------- Arash Pattern (port of ArashPattern.mq4 v1.05) ----------
// Both legs (extreme + recent run-start), either confirms; standard +
// self-swing forms; k<=3; strong confirming candle (body>=50% of range,
// opposite shadow<=30%); first-close from the level candle; level = open
// of first in-leg-direction candle. Only closed candles: the last
// (forming) bar never confirms, so signals never repaint.

data class PatternSignal(val bullish: Boolean, val levelIdx: Int,
                         val confirmIdx: Int, val level: Double, val selfSwing: Boolean)

private fun isSwingLow(b: List<Bar>, i: Int): Boolean =
    i in 1 until b.size - 1 && b[i].low < b[i - 1].low && b[i].low < b[i + 1].low

private fun isSwingHigh(b: List<Bar>, i: Int): Boolean =
    i in 1 until b.size - 1 && b[i].high > b[i - 1].high && b[i].high > b[i + 1].high

/** Evaluate one leg candidate A..legEnd for confirming candle c. Returns levelIdx to level. */
private fun evalLeg(b: List<Bar>, bullish: Boolean, a: Int, legEnd: Int, c: Int): Pair<Int, Double>? {
    if (a < 0) return null
    var lvl = -1
    for (j in a..legEnd) {
        if (bullish && b[j].close < b[j].open) { lvl = j; break }
        if (!bullish && b[j].close > b[j].open) { lvl = j; break }
    }
    if (lvl < 0) return null
    val level = b[lvl].open
    for (j in lvl until c) {
        if (bullish && b[j].close > level) return null
        if (!bullish && b[j].close < level) return null
    }
    if (bullish && b[c].close <= level) return null
    if (!bullish && b[c].close >= level) return null
    return lvl to level
}

/** Both leg candidates before anchor (S standard, C self-swing); recent level wins. */
private fun evalBothLegs(b: List<Bar>, bullish: Boolean, anchor: Int, legEnd: Int, c: Int): Pair<Int, Double>? {
    // Extreme leg: highest swing high / lowest swing low before anchor,
    // stopping beyond the anchor extreme.
    var aExtreme = -1
    var j = anchor - 1
    while (j >= 1) {
        if (bullish) {
            if (b[j].low < b[anchor].low) break
            if (isSwingHigh(b, j) && (aExtreme < 0 || b[j].high > b[aExtreme].high)) aExtreme = j
        } else {
            if (b[j].high > b[anchor].high) break
            if (isSwingLow(b, j) && (aExtreme < 0 || b[j].low < b[aExtreme].low)) aExtreme = j
        }
        j--
    }
    // Recent leg: most recent swing before anchor, walked back to the first
    // candle of the consecutive in-leg-direction run ending at that swing.
    var aRecent = -1
    j = anchor - 1
    while (j >= 1) {
        if (bullish && isSwingHigh(b, j)) { aRecent = j; break }
        if (!bullish && isSwingLow(b, j)) { aRecent = j; break }
        j--
    }
    if (aRecent >= 0) {
        val swingInLeg = if (bullish) b[aRecent].close < b[aRecent].open
                         else b[aRecent].close > b[aRecent].open
        if (swingInLeg) {
            while (aRecent - 1 >= 0) {
                val older = aRecent - 1
                val olderInLeg = if (bullish) b[older].close < b[older].open
                                 else b[older].close > b[older].open
                if (!olderInLeg) break
                aRecent = older
            }
        }
    }
    val passRecent = evalLeg(b, bullish, aRecent, legEnd, c)
    if (passRecent != null) return passRecent
    return evalLeg(b, bullish, aExtreme, legEnd, c)
}

private fun strongCandle(b: List<Bar>, c: Int, bullish: Boolean): Boolean {
    val range = b[c].high - b[c].low
    if (range <= 0.0) return false
    if (bullish && b[c].close <= b[c].open) return false
    if (!bullish && b[c].close >= b[c].open) return false
    if (abs(b[c].close - b[c].open) / range < 0.50) return false
    val shadow = if (bullish) b[c].high - b[c].close else b[c].close - b[c].low
    return shadow / range <= 0.30
}

fun detectArashPattern(bars: List<Bar>): List<PatternSignal> {
    val out = mutableListOf<PatternSignal>()
    if (bars.size < 10) return out
    val lastClosed = bars.size - 2 // last bar is still forming
    for (c in 1..lastClosed) {
        for (bullish in listOf(true, false)) {
            if (!strongCandle(bars, c, bullish)) continue
            // Standard form: most recent swing S before C, k = c - s <= 3
            var s = -1
            var j = c - 1
            while (j >= 1) {
                if (bullish && isSwingLow(bars, j)) { s = j; break }
                if (!bullish && isSwingHigh(bars, j)) { s = j; break }
                j--
            }
            var signal: PatternSignal? = null
            if (s >= 0 && c - s in 1..3) {
                evalBothLegs(bars, bullish, s, s, c)?.let { (lvl, level) ->
                    signal = PatternSignal(bullish, lvl, c, level, false)
                }
            }
            // Self-swing form: C itself is the swing; right neighbour must be closed
            if (signal == null && c + 1 <= lastClosed) {
                val selfSwing = if (bullish)
                    bars[c].low < bars[c - 1].low && bars[c].low < bars[c + 1].low
                else
                    bars[c].high > bars[c - 1].high && bars[c].high > bars[c + 1].high
                if (selfSwing) {
                    evalBothLegs(bars, bullish, c, c, c)?.let { (lvl, level) ->
                        signal = PatternSignal(bullish, lvl, c, level, true)
                    }
                }
            }
            signal?.let { out.add(it) }
        }
    }
    return out
}

// ---------- Basic MQL4 / MQL5 converter ----------

data class MqlResult(val indicators: List<IndicatorConfig>, val message: String)

private fun intsIn(args: String): List<Int> =
    Regex("""\d+""").findAll(args).map { it.value.toInt() }.toList()

private fun doublesIn(args: String): List<Double> =
    Regex("""\d+(?:\.\d+)?""").findAll(args).map { it.value.toDouble() }.toList()

/**
 * Recognises the common indicator calls in pasted MQL4/MQL5 code and maps them
 * to the built-in engine, extracting parameters:
 *  - iMA(symbol, tf, period, shift, MODE_SMA/MODE_EMA, ...)  -> SMA / EMA
 *  - iRSI(symbol, tf, period, ...)                            -> RSI
 *  - iMACD(symbol, tf, fast, slow, signal, ...)               -> MACD
 *  - iBands(symbol, tf, period, deviation, shift, ...)        -> Bollinger
 * SetIndexBuffer / plot declarations are noted but custom drawing logic
 * (arrows, objects, alerts, EA trading) is not converted.
 */
fun convertMql(code: String): MqlResult {
    val found = mutableListOf<IndicatorConfig>()
    val notes = mutableListOf<String>()
    var color = 0

    Regex("""iMA\s*\(([^)]*)\)""").findAll(code).forEach { m ->
        val args = m.groupValues[1]
        val nums = intsIn(args)
        // MQL4: iMA(sym, tf, period, shift, method, price, shift2)
        // MQL5: iMA(sym, tf, period, shift, method, price)
        val period = nums.getOrNull(0)?.takeIf { it in 1..500 } ?: 20
        val ema = args.contains("MODE_EMA", true) || args.contains("EMA", true)
        found.add(IndicatorConfig(if (ema) IndType.EMA else IndType.SMA, period,
            colorIdx = color++ % INDICATOR_COLORS.size, source = "MQL"))
    }
    Regex("""iRSI\s*\(([^)]*)\)""").findAll(code).forEach { m ->
        val period = intsIn(m.groupValues[1]).getOrNull(0)?.takeIf { it in 1..200 } ?: 14
        found.add(IndicatorConfig(IndType.RSI, period,
            colorIdx = color++ % INDICATOR_COLORS.size, source = "MQL"))
    }
    Regex("""iMACD\s*\(([^)]*)\)""").findAll(code).forEach { m ->
        val nums = intsIn(m.groupValues[1])
        val fast = nums.getOrNull(0)?.takeIf { it in 1..200 } ?: 12
        val slow = nums.getOrNull(1)?.takeIf { it in 1..500 } ?: 26
        val sig = nums.getOrNull(2)?.takeIf { it in 1..200 } ?: 9
        found.add(IndicatorConfig(IndType.MACD, fast, slow, sig,
            colorIdx = color++ % INDICATOR_COLORS.size, source = "MQL"))
    }
    Regex("""iBands\s*\(([^)]*)\)""").findAll(code).forEach { m ->
        val args = m.groupValues[1]
        val period = intsIn(args).getOrNull(0)?.takeIf { it in 1..500 } ?: 20
        val dev = doublesIn(args).firstOrNull { it in 0.5..5.0 && abs(it - period) > 0.001 } ?: 2.0
        found.add(IndicatorConfig(IndType.BOLL, period, deviation = dev,
            colorIdx = color++ % INDICATOR_COLORS.size, source = "MQL"))
    }
    if (code.contains("SetIndexBuffer") || code.contains("SetIndexStyle") ||
        code.contains("#property indicator")) {
        notes.add("Buffer/plot declarations detected — mapped to line plots on the chart.")
    }
    if (Regex("""OrderSend|CTrade|MqlTradeRequest|Buy\(|Sell\(""").containsMatchIn(code)) {
        notes.add("Trading/EA logic is not converted — indicators only.")
    }
    if (Regex("""ObjectCreate|DRAW_ARROW|SetIndexArrow""").containsMatchIn(code)) {
        notes.add("Arrows/objects are not converted yet.")
    }
    val message = when {
        found.isEmpty() ->
            "No supported indicator found. Supported: iMA (SMA/EMA), iRSI, iMACD, iBands. " +
                "Custom calculations in this code cannot run in Chartist yet."
        else -> "Converted ${found.size} indicator(s): " +
            found.joinToString(", ") { it.label } +
            if (notes.isNotEmpty()) "\n" + notes.joinToString("\n") else ""
    }
    return MqlResult(found, message)
}

// ---------- Indicators sheet ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IndicatorsSheet(pal: Palette, active: List<IndicatorConfig>, onDismiss: () -> Unit,
                    onChange: (List<IndicatorConfig>) -> Unit) {
    var mql by remember { mutableStateOf("") }
    var resultMsg by remember { mutableStateOf<String?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = pal.panel, sheetState = sheetState) {
        Column(Modifier.fillMaxWidth().heightIn(max = 620.dp).verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp).padding(bottom = 28.dp).navigationBarsPadding()) {
            Text("Indicators", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = pal.text)
            Spacer(Modifier.height(12.dp))
            Text("Built-in — tap to add", color = pal.muted, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IndChip(pal, "SMA 20") { onChange(active + IndicatorConfig(IndType.SMA, 20, colorIdx = active.size % 6)) }
                IndChip(pal, "EMA 50") { onChange(active + IndicatorConfig(IndType.EMA, 50, colorIdx = active.size % 6)) }
                IndChip(pal, "RSI 14") { onChange(active + IndicatorConfig(IndType.RSI, 14, colorIdx = active.size % 6)) }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IndChip(pal, "MACD") { onChange(active + IndicatorConfig(IndType.MACD, 12, 26, 9, colorIdx = active.size % 6)) }
                IndChip(pal, "Bollinger 20") { onChange(active + IndicatorConfig(IndType.BOLL, 20, colorIdx = active.size % 6)) }
            }
            Spacer(Modifier.height(8.dp))
            val arashOn = active.any { it.type == IndType.ARASH }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                IndChip(pal, if (arashOn) "Arash Pattern ✓" else "Arash Pattern") {
                    if (arashOn) onChange(active.filter { it.type != IndType.ARASH })
                    else onChange(active + IndicatorConfig(IndType.ARASH, period = 1, source = "Arash"))
                }
                Text("Blue line = bullish, red = bearish", color = pal.muted, fontSize = 11.sp)
            }
            if (active.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text("On chart", color = pal.muted, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                active.forEachIndexed { i, cfg ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(pal.panel2)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(14.dp).clip(RoundedCornerShape(4.dp))
                            .background(INDICATOR_COLORS[cfg.colorIdx % INDICATOR_COLORS.size]))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(cfg.label, color = pal.text, fontSize = 14.sp)
                            Text(cfg.source, color = pal.muted, fontSize = 11.sp)
                        }
                        if (cfg.type == IndType.ARASH) {
                            Text(if (cfg.period == 1) "Arrows: On" else "Arrows: Off",
                                color = pal.accent, fontSize = 12.sp,
                                modifier = Modifier.clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        onChange(active.mapIndexed { j, c2 ->
                                            if (j == i) c2.copy(period = if (c2.period == 1) 0 else 1) else c2
                                        })
                                    }.padding(horizontal = 8.dp, vertical = 4.dp))
                        }
                        IconButton(onClick = { onChange(active.filterIndexed { j, _ -> j != i }) }) {
                            Icon(Icons.Filled.Close, "Remove indicator", tint = pal.muted)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("MQL4 / MQL5 converter", color = pal.text, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text("Paste indicator code (.mq4 / .mq5). Common calls — iMA, iRSI, iMACD, iBands — " +
                "are converted with their parameters and drawn by the built-in engine. " +
                "Custom logic, arrows and EA trading are not converted yet.",
                color = pal.muted, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(mql, { mql = it },
                placeholder = { Text("Paste MQL code here…", color = pal.muted) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp, max = 200.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = pal.text,
                    unfocusedTextColor = pal.text, focusedBorderColor = pal.accent,
                    unfocusedBorderColor = pal.grid))
            Spacer(Modifier.height(8.dp))
            Button(onClick = {
                val r = convertMql(mql)
                resultMsg = r.message
                if (r.indicators.isNotEmpty()) onChange(active + r.indicators)
            }, enabled = mql.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = pal.accent)) {
                Text("Convert & apply", color = Color.White)
            }
            resultMsg?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = pal.muted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun IndChip(pal: Palette, label: String, onClick: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(8.dp)).background(pal.panel2)
        .clickable { onClick() }.padding(horizontal = 14.dp, vertical = 8.dp)) {
        Text(label, color = pal.text, fontSize = 13.sp)
    }
}
