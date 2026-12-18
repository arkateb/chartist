package com.arash.chartist

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

// ---------- Models ----------
data class Bar(val time: Long, val open: Double, val high: Double, val low: Double, val close: Double)
data class SymbolInfo(val name: String, val description: String, val type: String)

enum class Timeframe(val label: String, val api: String, val limit: Int, val aggregate: String? = null) {
    M1("1m", "1m", 500), M5("5m", "5m", 500), M15("15m", "15m", 500), M30("30m", "30m", 500),
    H1("1h", "1h", 500), H4("4h", "4h", 500), D1("1D", "1d", 500),
    W1("1W", "1d", 500, "week"), MN("1M", "1d", 500, "month")
}

data class CandleColors(val name: String, val up: Color, val down: Color)
val COLOR_PRESETS = listOf(
    CandleColors("Classic", Color(0xFF26A69A), Color(0xFFEF5350)),
    CandleColors("Blue / Red", Color(0xFF2962FF), Color(0xFFFF3D00)),
    CandleColors("Mono", Color(0xFFE8EAF0), Color(0xFF5A6274)),
    CandleColors("Purple", Color(0xFF9C6BFF), Color(0xFFFF6B9D)),
    CandleColors("Gold", Color(0xFFF5C542), Color(0xFF8A6D3B))
)

val BG = Color(0xFF0B0E14)
val PANEL = Color(0xFF131824)
val PANEL2 = Color(0xFF1A2130)
val TEXT = Color(0xFFE8EAF0)
val MUTED = Color(0xFF8A93A6)
val ACCENT = Color(0xFF2962FF)
val GRID = Color(0xFF1E2637)

val DEFAULT_WATCHLIST = listOf("EURUSD", "GBPUSD", "XAUUSD", "USDJPY", "USDCHF", "EURJPY", "AUDUSD", "BTCUSD", "ETHUSD")
val CURATED = listOf(
    SymbolInfo("EURUSD", "Euro / US Dollar", "Forex"), SymbolInfo("GBPUSD", "Pound / US Dollar", "Forex"),
    SymbolInfo("USDJPY", "US Dollar / Yen", "Forex"), SymbolInfo("USDCHF", "US Dollar / Franc", "Forex"),
    SymbolInfo("AUDUSD", "Australian Dollar / US Dollar", "Forex"), SymbolInfo("USDCAD", "US Dollar / Canadian Dollar", "Forex"),
    SymbolInfo("NZDUSD", "NZ Dollar / US Dollar", "Forex"), SymbolInfo("EURJPY", "Euro / Yen", "Forex"),
    SymbolInfo("GBPJPY", "Pound / Yen", "Forex"), SymbolInfo("EURGBP", "Euro / Pound", "Forex"),
    SymbolInfo("XAUUSD", "Gold / US Dollar", "Commodity"), SymbolInfo("XAGUSD", "Silver / US Dollar", "Commodity"),
    SymbolInfo("USOIL", "Crude Oil", "Commodity"), SymbolInfo("BTCUSD", "Bitcoin / US Dollar", "Crypto"),
    SymbolInfo("ETHUSD", "Ethereum / US Dollar", "Crypto"), SymbolInfo("SOLUSD", "Solana / US Dollar", "Crypto"),
    SymbolInfo("XRPUSD", "Ripple / US Dollar", "Crypto"), SymbolInfo("DOGEUSD", "Dogecoin / US Dollar", "Crypto"),
    SymbolInfo("US30", "Dow Jones 30", "Index"), SymbolInfo("US500", "S&P 500", "Index"),
    SymbolInfo("USTEC", "Nasdaq 100", "Index"), SymbolInfo("DE30", "DAX 30", "Index"), SymbolInfo("DXY", "US Dollar Index", "Index")
)

// ---------- Data (biquote) ----------
object Biquote {
    private fun get(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10000; conn.readTimeout = 15000
        conn.setRequestProperty("User-Agent", "Chartist/1.0")
        return conn.inputStream.bufferedReader().use { it.readText() }
    }

    suspend fun bars(symbol: String, tf: Timeframe): List<Bar> = withContext(Dispatchers.IO) {
        val json = JSONObject(get("https://biquote.io/api/$symbol/ohlc?interval=${tf.api}&limit=${tf.limit}"))
        val arr = json.optJSONArray("bars") ?: JSONArray()
        val out = ArrayList<Bar>(arr.length())
        for (i in 0 until arr.length()) {
            val b = arr.getJSONObject(i)
            out.add(Bar(Instant.parse(b.getString("openTime")).toEpochMilli(),
                b.getDouble("open"), b.getDouble("high"), b.getDouble("low"), b.getDouble("close")))
        }
        out.sortBy { it.time }
        when (tf.aggregate) {
            "week" -> aggregate(out) { cal -> cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY); key(cal) }
            "month" -> aggregate(out) { cal -> cal.set(Calendar.DAY_OF_MONTH, 1); key(cal) }
            else -> out
        }
    }

    private fun key(cal: Calendar): Long {
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private fun aggregate(daily: List<Bar>, bucket: (Calendar) -> Long): List<Bar> {
        val map = LinkedHashMap<Long, Bar>()
        for (b in daily) {
            val cal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
            cal.timeInMillis = b.time
            val k = bucket(cal)
            val cur = map[k]
            map[k] = if (cur == null) Bar(k, b.open, b.high, b.low, b.close)
            else Bar(k, cur.open, max(cur.high, b.high), min(cur.low, b.low), b.close)
        }
        return map.values.toList()
    }

    suspend fun symbols(): List<SymbolInfo> = withContext(Dispatchers.IO) {
        val arr = JSONArray(get("https://biquote.io/api/symbols"))
        val out = ArrayList<SymbolInfo>()
        for (i in 0 until arr.length()) {
            val s = arr.getJSONObject(i)
            val type = s.optString("type")
            if (!s.optBoolean("hasData", false)) continue
            if (type !in listOf("Forex", "Crypto", "Commodity", "Index")) continue
            val name = s.optString("name")
            if (name.contains("_")) continue
            out.add(SymbolInfo(name, s.optString("description", name), type))
        }
        out.sortedBy { it.name }
    }
}

// ---------- App ----------
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ChartistApp() }
    }
}

@Composable
fun ChartistApp() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("chartist", Context.MODE_PRIVATE) }
    var symbol by remember { mutableStateOf(prefs.getString("symbol", "EURUSD") ?: "EURUSD") }
    var tf by remember { mutableStateOf(Timeframe.entries[prefs.getInt("tf", 4)]) }
    var logScale by remember { mutableStateOf(prefs.getBoolean("log", false)) }
    var colorIdx by remember { mutableIntStateOf(prefs.getInt("colors", 0)) }
    var watchlist by remember {
        mutableStateOf((prefs.getString("watchlist", null)?.split(",")?.filter { it.isNotBlank() } ?: DEFAULT_WATCHLIST))
    }
    var bars by remember { mutableStateOf<List<Bar>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var showSymbols by remember { mutableStateOf(false) }
    var showWatchlist by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }

    fun save() {
        prefs.edit().putString("symbol", symbol).putInt("tf", tf.ordinal)
            .putBoolean("log", logScale).putInt("colors", colorIdx)
            .putString("watchlist", watchlist.joinToString(",")).apply()
    }
    LaunchedEffect(symbol, tf, logScale, colorIdx, watchlist) { save() }

    LaunchedEffect(symbol, tf) {
        loading = true; error = null
        while (isActive) {
            try {
                bars = Biquote.bars(symbol, tf); error = null
            } catch (e: Exception) {
                if (bars.isEmpty()) error = "Data unavailable — check connection"
            }
            loading = false
            delay(15_000)
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = ACCENT, background = BG, surface = PANEL, onBackground = TEXT, onSurface = TEXT)) {
        Surface(color = BG, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                // Top bar
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable { showSymbols = true }) {
                        Text(symbol, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TEXT)
                        val last = bars.lastOrNull()
                        if (last != null) {
                            val chg = if (bars.size > 1) (last.close - bars[bars.size - 2].close) / bars[bars.size - 2].close * 100 else 0.0
                            Text("${fmtPrice(last.close)}   ${if (chg >= 0) "+" else ""}${"%.2f".format(chg)}%",
                                fontSize = 13.sp, color = if (chg >= 0) COLOR_PRESETS[colorIdx].up else COLOR_PRESETS[colorIdx].down)
                        } else Text(if (loading) "Loading…" else "—", fontSize = 13.sp, color = MUTED)
                    }
                    IconButton(onClick = {
                        watchlist = if (symbol in watchlist) watchlist - symbol else watchlist + symbol
                    }) {
                        Icon(if (symbol in watchlist) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = "Watchlist", tint = if (symbol in watchlist) Color(0xFFF5C542) else MUTED)
                    }
                    IconButton(onClick = { showSymbols = true }) { Icon(Icons.Filled.Search, "Symbols", tint = TEXT) }
                    IconButton(onClick = { showSettings = true }) { Icon(Icons.Filled.Settings, "Settings", tint = TEXT) }
                }
                // Timeframes
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Timeframe.entries.forEach { t ->
                        val sel = t == tf
                        Box(Modifier.clip(RoundedCornerShape(8.dp))
                            .background(if (sel) ACCENT else PANEL2)
                            .clickable { tf = t }
                            .padding(horizontal = 12.dp, vertical = 6.dp)) {
                            Text(t.label, fontSize = 13.sp, color = if (sel) Color.White else MUTED,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Box(Modifier.clip(RoundedCornerShape(8.dp)).background(PANEL2)
                        .clickable { showWatchlist = true }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Text("Watchlist", fontSize = 13.sp, color = TEXT)
                    }
                }
                Spacer(Modifier.height(6.dp))
                // Chart
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        bars.isNotEmpty() -> CandleChart(bars, COLOR_PRESETS[colorIdx], logScale, tf)
                        error != null -> Text(error!!, color = MUTED, modifier = Modifier.align(Alignment.Center))
                        else -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = ACCENT)
                    }
                }
                // OHLC strip
                bars.lastOrNull()?.let { b ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        Ohlc("O", b.open); Ohlc("H", b.high); Ohlc("L", b.low); Ohlc("C", b.close)
                        Text(if (logScale) "LOG" else "LIN", fontSize = 11.sp, color = MUTED)
                    }
                }
            }
        }
        if (showSymbols) SymbolSheet(onDismiss = { showSymbols = false }) { s -> symbol = s; showSymbols = false }
        if (showWatchlist) WatchlistSheet(watchlist, symbol, onDismiss = { showWatchlist = false },
            onPick = { symbol = it; showWatchlist = false },
            onRemove = { watchlist = watchlist - it },
            onAdd = { showWatchlist = false; showSymbols = true })
        if (showSettings) SettingsSheet(logScale, colorIdx, onDismiss = { showSettings = false },
            onLog = { logScale = it }, onColors = { colorIdx = it })
    }
}

@Composable
fun Ohlc(label: String, v: Double) {
    Row { Text("$label ", fontSize = 12.sp, color = MUTED); Text(fmtPrice(v), fontSize = 12.sp, color = TEXT) }
}

fun fmtPrice(v: Double): String = when {
    abs(v) >= 1000 -> "%,.2f".format(v)
    abs(v) >= 10 -> "%.3f".format(v)
    else -> "%.5f".format(v)
}

// ---------- Chart ----------
@Composable
fun CandleChart(bars: List<Bar>, colors: CandleColors, logScale: Boolean, tf: Timeframe) {
    val density = LocalDensity.current
    val axisW = with(density) { 64.dp.toPx() }
    val timeH = with(density) { 22.dp.toPx() }
    var candleW by remember(bars, tf) { mutableFloatStateOf(10f) }
    var offsetX by remember(bars, tf) { mutableFloatStateOf(0f) } // px scrolled from right edge
    var priceZoom by remember(bars, tf) { mutableFloatStateOf(1f) } // vertical scale multiplier
    var crosshair by remember { mutableStateOf<Offset?>(null) }
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(color = MUTED, fontSize = 10.sp)
    val zone = remember { ZoneId.systemDefault() }

    Box(Modifier.fillMaxSize()
        .pointerInput(bars, tf) {
            detectTransformGestures { centroid, pan, zoom, _ ->
                val chartW = size.width - axisW
                if (centroid.x > chartW) {
                    // Pinch or vertical drag on price axis: vertical scale
                    priceZoom = (priceZoom * zoom * (1f - pan.y / size.height)).coerceIn(0.2f, 8f)
                } else {
                    val oldW = candleW
                    candleW = (candleW * zoom).coerceIn(2f, 60f)
                    // keep centroid anchored
                    val idxFromRight = (chartW - centroid.x + offsetX) / oldW
                    offsetX = (idxFromRight * candleW - (chartW - centroid.x)).coerceAtLeast(-chartW * 0.5f)
                    offsetX = (offsetX - pan.x).coerceAtLeast(-chartW * 0.5f)
                }
            }
        }
        .pointerInput(bars, tf) {
            detectTapGestures(onLongPress = { crosshair = it }, onTap = { crosshair = null },
                onDoubleTap = { candleW = 10f; offsetX = 0f; priceZoom = 1f; crosshair = null })
        }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val chartW = size.width - axisW
            val chartH = size.height - timeH
            if (chartW <= 0 || chartH <= 0 || bars.isEmpty()) return@Canvas
            val spacing = candleW
            val visibleCount = ceil(chartW / spacing).toInt() + 2
            val lastIdx = bars.size - 1 - floor(offsetX / spacing).toInt()
            val firstIdx = max(0, lastIdx - visibleCount)
            val vis = bars.subList(firstIdx, min(bars.size, lastIdx + 2))
            if (vis.isEmpty()) return@Canvas
            var hi = vis.maxOf { it.high }; var lo = vis.minOf { it.low }
            if (hi == lo) { hi += 1; lo -= 1 }
            val mid = (hi + lo) / 2
            val half = (hi - lo) / 2 / priceZoom
            hi = mid + half; lo = mid - half
            fun ty(p: Double): Double = if (logScale && p > 0 && lo > 0) ln(p) else p
            val tHi = ty(hi); val tLo = ty(lo)
            fun y(p: Double): Float = (chartH - (ty(p) - tLo) / (tHi - tLo) * chartH).toFloat()
            fun xOf(i: Int): Float = chartW - (bars.size - 1 - i) * spacing + offsetX - spacing / 2

            // Grid + price labels (nice steps)
            val steps = niceSteps(lo, hi, 6, logScale)
            for (p in steps) {
                val yy = y(p)
                if (yy < 0 || yy > chartH) continue
                drawLine(GRID, Offset(0f, yy), Offset(chartW, yy), strokeWidth = 1f)
                drawText(measurer, fmtPrice(p), Offset(chartW + 6f, yy - 14f), labelStyle)
            }
            // Candles
            val bodyW = max(1f, spacing * 0.7f)
            for (i in firstIdx until min(bars.size, lastIdx + 2)) {
                val b = bars[i]; val cx = xOf(i)
                if (cx < -spacing || cx > chartW + spacing) continue
                val col = if (b.close >= b.open) colors.up else colors.down
                drawLine(col, Offset(cx, y(b.high)), Offset(cx, y(b.low)), strokeWidth = max(1f, bodyW * 0.12f))
                val top = y(max(b.open, b.close)); val bot = y(min(b.open, b.close))
                drawRect(col, Offset(cx - bodyW / 2, top), Size(bodyW, max(1f, bot - top)))
            }
            // Last price line
            val last = bars.last()
            val ly = y(last.close)
            if (ly in 0f..chartH) {
                val col = if (last.close >= last.open) colors.up else colors.down
                drawLine(col, Offset(0f, ly), Offset(chartW, ly), strokeWidth = 1f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                drawRect(col, Offset(chartW, ly - 11f), Size(axisW, 22f))
                drawText(measurer, fmtPrice(last.close), Offset(chartW + 6f, ly - 14f),
                    TextStyle(color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold))
            }
            // Time labels
            val fmt = when (tf) {
                Timeframe.W1, Timeframe.MN -> DateTimeFormatter.ofPattern("MMM yy")
                Timeframe.D1 -> DateTimeFormatter.ofPattern("dd MMM")
                else -> DateTimeFormatter.ofPattern("HH:mm")
            }
            val labelEvery = max(1, (90f / spacing).toInt())
            for (i in firstIdx until min(bars.size, lastIdx + 2)) {
                if ((bars.size - 1 - i) % labelEvery != 0) continue
                val cx = xOf(i)
                if (cx < 30 || cx > chartW - 10) continue
                val txt = Instant.ofEpochMilli(bars[i].time).atZone(zone).format(fmt)
                drawText(measurer, txt, Offset(cx - 24f, chartH + 4f), labelStyle)
            }
            // Crosshair
            crosshair?.let { ch ->
                if (ch.x <= chartW && ch.y <= chartH) {
                    drawLine(MUTED, Offset(ch.x, 0f), Offset(ch.x, chartH), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f)))
                    drawLine(MUTED, Offset(0f, ch.y), Offset(chartW, ch.y), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f)))
                    val idx = (bars.size - 1 - ((chartW - ch.x + offsetX) / spacing).toInt()).coerceIn(0, bars.size - 1)
                    val b = bars[idx]
                    val info = "${Instant.ofEpochMilli(b.time).atZone(zone).format(DateTimeFormatter.ofPattern("dd MMM HH:mm"))}  O ${fmtPrice(b.open)} H ${fmtPrice(b.high)} L ${fmtPrice(b.low)} C ${fmtPrice(b.close)}"
                    drawRect(PANEL2, Offset(8f, 8f), Size(min(chartW - 16f, info.length * 7.2f), 26f))
                    drawText(measurer, info, Offset(14f, 12f), TextStyle(color = TEXT, fontSize = 11.sp))
                }
            }
        }
    }
}

fun niceSteps(lo: Double, hi: Double, target: Int, log: Boolean): List<Double> {
    if (log && lo > 0) {
        val out = mutableListOf<Double>()
        var p = 10.0.pow(floor(log10(lo)))
        while (p <= hi * 10) {
            for (m in listOf(1.0, 2.0, 5.0)) {
                val v = p * m
                if (v in lo..hi) out.add(v)
            }
            p *= 10
        }
        if (out.size >= 3) return out
    }
    val raw = (hi - lo) / target
    val mag = 10.0.pow(floor(log10(raw)))
    val step = listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * mag }.firstOrNull { it >= raw } ?: (10 * mag)
    val out = mutableListOf<Double>()
    var v = ceil(lo / step) * step
    while (v <= hi) { out.add(v); v += step }
    return out
}

// ---------- Sheets ----------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SymbolSheet(onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    var all by remember { mutableStateOf(CURATED) }
    LaunchedEffect(Unit) { try { all = Biquote.symbols() } catch (_: Exception) { } }
    val filtered = remember(query, all) {
        if (query.isBlank()) CURATED + all.filter { it !in CURATED }.take(60)
        else all.filter { it.name.contains(query, true) || it.description.contains(query, true) }.take(100)
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = PANEL) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            OutlinedTextField(query, { query = it }, placeholder = { Text("Search symbol…", color = MUTED) },
                leadingIcon = { Icon(Icons.Filled.Search, null, tint = MUTED) },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = TEXT, unfocusedTextColor = TEXT,
                    focusedBorderColor = ACCENT, unfocusedBorderColor = GRID))
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                items(filtered) { s ->
                    Row(Modifier.fillMaxWidth().clickable { onPick(s.name) }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s.name, color = TEXT, fontWeight = FontWeight.SemiBold)
                            Text(s.description, color = MUTED, fontSize = 12.sp)
                        }
                        Text(s.type, color = MUTED, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchlistSheet(list: List<String>, current: String, onDismiss: () -> Unit,
                   onPick: (String) -> Unit, onRemove: (String) -> Unit, onAdd: () -> Unit) {
    var prices by remember { mutableStateOf<Map<String, Pair<Double, Double>>>(emptyMap()) }
    LaunchedEffect(list) {
        val m = mutableMapOf<String, Pair<Double, Double>>()
        for (s in list) {
            try {
                val b = Biquote.bars(s, Timeframe.H1)
                if (b.size >= 2) m[s] = b.last().close to (b.last().close - b[b.size - 2].close) / b[b.size - 2].close * 100
            } catch (_: Exception) { }
        }
        prices = m
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = PANEL) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Watchlist", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TEXT, modifier = Modifier.weight(1f))
                IconButton(onClick = onAdd) { Icon(Icons.Filled.Add, "Add", tint = ACCENT) }
            }
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                items(list) { s ->
                    Row(Modifier.fillMaxWidth().clickable { onPick(s) }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(s, color = if (s == current) ACCENT else TEXT, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f))
                        prices[s]?.let { (p, chg) ->
                            Text(fmtPrice(p), color = TEXT, fontSize = 13.sp)
                            Spacer(Modifier.width(10.dp))
                            Text("${if (chg >= 0) "+" else ""}${"%.2f".format(chg)}%", fontSize = 13.sp,
                                color = if (chg >= 0) Color(0xFF26A69A) else Color(0xFFEF5350))
                        }
                        IconButton(onClick = { onRemove(s) }) { Icon(Icons.Filled.Close, "Remove", tint = MUTED) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(logScale: Boolean, colorIdx: Int, onDismiss: () -> Unit,
                  onLog: (Boolean) -> Unit, onColors: (Int) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = PANEL) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
            Text("Settings", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TEXT)
            Spacer(Modifier.height(16.dp))
            Text("Price scale", color = MUTED, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(false to "Regular", true to "Logarithmic").forEach { (v, label) ->
                    Box(Modifier.clip(RoundedCornerShape(8.dp)).background(if (logScale == v) ACCENT else PANEL2)
                        .clickable { onLog(v) }.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text(label, color = if (logScale == v) Color.White else MUTED)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Text("Candle colours", color = MUTED, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            COLOR_PRESETS.forEachIndexed { i, c ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(if (i == colorIdx) PANEL2 else Color.Transparent)
                    .clickable { onColors(i) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(18.dp).clip(CircleShape).background(c.up))
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.size(18.dp).clip(CircleShape).background(c.down))
                    Spacer(Modifier.width(12.dp))
                    Text(c.name, color = TEXT)
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("Pinch to zoom time · drag or pinch the price axis to scale price · long-press for crosshair · double-tap to reset",
                color = MUTED, fontSize = 12.sp)
        }
    }
}
