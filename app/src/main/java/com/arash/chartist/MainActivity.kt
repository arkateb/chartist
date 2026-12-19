package com.arash.chartist

import android.app.Activity
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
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
import kotlin.math.exp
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

data class Palette(val bg: Color, val panel: Color, val panel2: Color, val text: Color,
                   val muted: Color, val grid: Color, val accent: Color)
val DARK = Palette(Color(0xFF0B0E14), Color(0xFF131824), Color(0xFF1A2130), Color(0xFFE8EAF0),
    Color(0xFF8A93A6), Color(0xFF1E2637), Color(0xFF2962FF))
val LIGHT = Palette(Color(0xFFF2F4F8), Color(0xFFFFFFFF), Color(0xFFE7EBF2), Color(0xFF141A26),
    Color(0xFF5A6478), Color(0xFFD9E0EC), Color(0xFF2962FF))

enum class Tool { NONE, TREND, HLINE, RECT, MARKER }
data class Drawing(val type: Tool, val t1: Long, val p1: Double, val t2: Long, val p2: Double)

val DATA_SOURCES = listOf("Biquote", "Twelve Data", "Yahoo Finance", "Custom API")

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

fun fmtPrice(v: Double): String = when {
    abs(v) >= 1000 -> "%,.2f".format(v)
    abs(v) >= 10 -> "%.3f".format(v)
    else -> "%.5f".format(v)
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
    val view = LocalView.current
    val prefs = remember { ctx.getSharedPreferences("chartist", Context.MODE_PRIVATE) }
    var symbol by remember { mutableStateOf(prefs.getString("symbol", "EURUSD") ?: "EURUSD") }
    var tf by remember { mutableStateOf(Timeframe.entries[prefs.getInt("tf", 4).coerceIn(0, Timeframe.entries.size - 1)]) }
    var logScale by remember { mutableStateOf(prefs.getBoolean("log", false)) }
    var colorIdx by remember { mutableIntStateOf(prefs.getInt("colors", 0).coerceIn(0, COLOR_PRESETS.size - 1)) }
    var dark by remember { mutableStateOf(prefs.getBoolean("dark", true)) }
    var dataSource by remember { mutableStateOf(prefs.getString("source", "Biquote") ?: "Biquote") }
    var apiKey by remember { mutableStateOf(prefs.getString("apikey", "") ?: "") }
    var watchlist by remember {
        mutableStateOf((prefs.getString("watchlist", null)?.split(",")?.filter { it.isNotBlank() } ?: DEFAULT_WATCHLIST))
    }
    var bars by remember { mutableStateOf<List<Bar>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var showSymbols by remember { mutableStateOf(false) }
    var showWatchlist by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showTimeframes by remember { mutableStateOf(true) }
    var tool by remember { mutableStateOf(Tool.NONE) }
    var drawings by remember { mutableStateOf<List<Drawing>>(emptyList()) }
    val pal = if (dark) DARK else LIGHT

    SideEffect {
        val window = (ctx as? Activity)?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }

    LaunchedEffect(symbol, tf, logScale, colorIdx, watchlist, dark, dataSource, apiKey) {
        prefs.edit().putString("symbol", symbol).putInt("tf", tf.ordinal)
            .putBoolean("log", logScale).putInt("colors", colorIdx)
            .putBoolean("dark", dark).putString("source", dataSource).putString("apikey", apiKey)
            .putString("watchlist", watchlist.joinToString(",")).apply()
    }

    // Drawings are stored per symbol + timeframe
    LaunchedEffect(symbol, tf) {
        tool = Tool.NONE
        drawings = parseDrawings(prefs.getString("draw_${symbol}_${tf.label}", "") ?: "")
    }
    fun saveDrawings(list: List<Drawing>) {
        drawings = list
        prefs.edit().putString("draw_${symbol}_${tf.label}", serializeDrawings(list)).apply()
    }

    LaunchedEffect(symbol, tf) {
        loading = true; error = null; bars = emptyList()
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

    MaterialTheme(colorScheme = if (dark)
        darkColorScheme(primary = pal.accent, background = pal.bg, surface = pal.panel, onBackground = pal.text, onSurface = pal.text)
    else
        lightColorScheme(primary = pal.accent, background = pal.bg, surface = pal.panel, onBackground = pal.text, onSurface = pal.text)) {
        Surface(color = pal.bg, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                // Top bar
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable { showSymbols = true }) {
                        Text(symbol, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = pal.text)
                        val last = bars.lastOrNull()
                        if (last != null) {
                            val chg = if (bars.size > 1) (last.close - bars[bars.size - 2].close) / bars[bars.size - 2].close * 100 else 0.0
                            Text("${fmtPrice(last.close)}   ${if (chg >= 0) "+" else ""}${"%.2f".format(chg)}%",
                                fontSize = 13.sp, color = if (chg >= 0) COLOR_PRESETS[colorIdx].up else COLOR_PRESETS[colorIdx].down)
                        } else Text(if (loading) "Loading…" else "—", fontSize = 13.sp, color = pal.muted)
                    }
                    IconButton(onClick = { showTimeframes = !showTimeframes }) {
                        Icon(if (showTimeframes) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                            contentDescription = "Timeframes", tint = pal.muted)
                    }
                    IconButton(onClick = {
                        watchlist = if (symbol in watchlist) watchlist - symbol else watchlist + symbol
                    }) {
                        Icon(if (symbol in watchlist) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = "Watchlist", tint = if (symbol in watchlist) Color(0xFFF5C542) else pal.muted)
                    }
                    IconButton(onClick = { showSymbols = true }) { Icon(Icons.Filled.Search, "Symbols", tint = pal.text) }
                    IconButton(onClick = { showSettings = true }) { Icon(Icons.Filled.Settings, "Settings", tint = pal.text) }
                }
                // Timeframes (collapsible)
                if (showTimeframes) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Timeframe.entries.forEach { t ->
                            val sel = t == tf
                            Box(Modifier.clip(RoundedCornerShape(8.dp))
                                .background(if (sel) pal.accent else pal.panel2)
                                .clickable { tf = t }
                                .padding(horizontal = 12.dp, vertical = 6.dp)) {
                                Text(t.label, fontSize = 13.sp, color = if (sel) Color.White else pal.muted,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal)
                            }
                        }
                        Box(Modifier.clip(RoundedCornerShape(8.dp)).background(pal.panel2)
                            .clickable { showWatchlist = true }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                            Text("Watchlist", fontSize = 13.sp, color = pal.text)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                // Chart inside a defined frame
                Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(pal.panel)
                    .border(1.dp, pal.grid, RoundedCornerShape(12.dp))) {
                    when {
                        bars.isNotEmpty() -> CandleChart(symbol, bars, COLOR_PRESETS[colorIdx], logScale, tf, pal,
                            tool, drawings,
                            onAddDrawing = { saveDrawings(drawings + it) },
                            onUndoDrawing = { if (drawings.isNotEmpty()) saveDrawings(drawings.dropLast(1)) },
                            onClearDrawings = { saveDrawings(emptyList()) },
                            onToolChange = { tool = it })
                        error != null -> Text(error!!, color = pal.muted, modifier = Modifier.align(Alignment.Center))
                        else -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = pal.accent)
                    }
                }
                // OHLC strip (above navigation bar thanks to navigationBarsPadding)
                bars.lastOrNull()?.let { b ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        Ohlc("O", b.open, pal); Ohlc("H", b.high, pal); Ohlc("L", b.low, pal); Ohlc("C", b.close, pal)
                        Text(if (logScale) "LOG" else "LIN", fontSize = 11.sp, color = pal.muted)
                    }
                }
            }
        }
        if (showSymbols) SymbolSheet(pal, onDismiss = { showSymbols = false }) { s -> symbol = s; showSymbols = false }
        if (showWatchlist) WatchlistSheet(pal, watchlist, symbol, onDismiss = { showWatchlist = false },
            onPick = { symbol = it; showWatchlist = false },
            onRemove = { watchlist = watchlist - it },
            onAdd = { showWatchlist = false; showSymbols = true })
        if (showSettings) SettingsSheet(pal, dark, logScale, colorIdx, dataSource, apiKey,
            onDismiss = { showSettings = false },
            onDark = { dark = it }, onLog = { logScale = it }, onColors = { colorIdx = it },
            onSource = { dataSource = it }, onApiKey = { apiKey = it })
    }
}

@Composable
fun Ohlc(label: String, v: Double, pal: Palette) {
    Row { Text("$label ", fontSize = 12.sp, color = pal.muted); Text(fmtPrice(v), fontSize = 12.sp, color = pal.text) }
}

fun serializeDrawings(list: List<Drawing>): String =
    list.joinToString(";") { "${it.type.name},${it.t1},${it.p1},${it.t2},${it.p2}" }

fun parseDrawings(s: String): List<Drawing> {
    if (s.isBlank()) return emptyList()
    return s.split(";").mapNotNull { part ->
        val f = part.split(",")
        if (f.size != 5) null else try {
            Drawing(Tool.valueOf(f[0]), f[1].toLong(), f[2].toDouble(), f[3].toLong(), f[4].toDouble())
        } catch (e: Exception) { null }
    }
}

// ---------- Chart geometry ----------
class Geom(val chartW: Float, val chartH: Float, val spacing: Float, val offsetX: Float,
           val offsetY: Float, val hi: Double, val lo: Double, val log: Boolean, val count: Int) {
    val rightPad: Float = spacing * 2f
    fun xOf(i: Int): Float = chartW - rightPad - (count - 1 - i) * spacing + offsetX
    private fun tr(p: Double): Double = if (log && p > 0 && lo > 0) ln(p) else p
    fun yOf(p: Double): Float {
        val tHi = tr(hi); val tLo = tr(lo)
        return (chartH - (tr(p) - tLo) / (tHi - tLo) * chartH + offsetY).toFloat()
    }
    fun priceAt(y: Float): Double {
        val tHi = tr(hi); val tLo = tr(lo)
        val frac = (chartH - (y - offsetY)) / chartH
        val tv = tLo + frac * (tHi - tLo)
        return if (log && lo > 0) exp(tv) else tv
    }
    fun indexFloatAt(x: Float): Float =
        (count - 1) - (chartW - rightPad + offsetX - x) / spacing
    fun timeAt(x: Float, bars: List<Bar>): Long {
        if (bars.isEmpty()) return 0L
        val idx = indexFloatAt(x).coerceIn(0f, (bars.size - 1).toFloat())
        val i0 = floor(idx.toDouble()).toInt().coerceIn(0, bars.size - 1)
        val i1 = min(i0 + 1, bars.size - 1)
        val frac = idx - i0
        return (bars[i0].time + (bars[i1].time - bars[i0].time) * frac).toLong()
    }
    fun xOfTime(t: Long, bars: List<Bar>): Float {
        if (bars.isEmpty()) return 0f
        val idx: Float = when {
            t <= bars.first().time -> {
                val step = if (bars.size > 1) (bars[1].time - bars[0].time).coerceAtLeast(1) else 1
                -((bars.first().time - t).toFloat() / step)
            }
            t >= bars.last().time -> {
                val step = if (bars.size > 1) (bars.last().time - bars[bars.size - 2].time).coerceAtLeast(1) else 1
                (bars.size - 1) + (t - bars.last().time).toFloat() / step
            }
            else -> {
                var loI = 0; var hiI = bars.size - 1
                while (hiI - loI > 1) { val m = (loI + hiI) / 2; if (bars[m].time <= t) loI = m else hiI = m }
                val span = (bars[hiI].time - bars[loI].time).coerceAtLeast(1)
                loI + (t - bars[loI].time).toFloat() / span
            }
        }
        return chartW - rightPad - (count - 1 - idx) * spacing + offsetX
    }
}

// ---------- Chart ----------
@Composable
fun CandleChart(symbol: String, bars: List<Bar>, colors: CandleColors, logScale: Boolean,
                tf: Timeframe, pal: Palette, tool: Tool, drawings: List<Drawing>,
                onAddDrawing: (Drawing) -> Unit, onUndoDrawing: () -> Unit,
                onClearDrawings: () -> Unit, onToolChange: (Tool) -> Unit) {
    val density = LocalDensity.current
    // View state is keyed by symbol+timeframe only, NOT by bars: refresh never resets it.
    var candleW by remember(symbol, tf) { mutableFloatStateOf(11f) }
    var offsetX by remember(symbol, tf) { mutableFloatStateOf(0f) } // 0 = latest candle at right edge
    var offsetY by remember(symbol, tf) { mutableFloatStateOf(0f) }
    var priceZoom by remember(symbol, tf) { mutableFloatStateOf(1f) }
    var crosshair by remember(symbol, tf) { mutableStateOf<Offset?>(null) }
    var preview by remember(symbol, tf) { mutableStateOf<Drawing?>(null) }
    var showTools by remember { mutableStateOf(false) }
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(color = pal.muted, fontSize = 10.sp)
    val zone = remember { ZoneId.systemDefault() }
    val follow = offsetX < candleW * 1.5f

    // Preserve the visible window when new candles arrive while scrolled back.
    var prevCount by remember(symbol, tf) { mutableIntStateOf(0) }
    var prevLastTime by remember(symbol, tf) { mutableLongStateOf(0L) }
    LaunchedEffect(bars.size, bars.lastOrNull()?.time) {
        val lastTime = bars.lastOrNull()?.time ?: 0L
        if (prevCount > 0 && bars.size > prevCount && lastTime != prevLastTime && !follow) {
            offsetX += (bars.size - prevCount) * candleW
        }
        prevCount = bars.size
        prevLastTime = lastTime
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val axisW = with(density) { 62.dp.toPx() }
        val timeH = with(density) { 24.dp.toPx() }
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val chartW = widthPx - axisW
        val chartH = heightPx - timeH

        // Visible range + price window
        val visibleCount = if (chartW > 0) ceil(chartW / candleW).toInt() + 4 else 0
        val lastIdx = (bars.size - 1 - floor(offsetX / candleW).toInt()).coerceIn(0, max(0, bars.size - 1))
        val firstIdx = max(0, lastIdx - visibleCount)
        val endIdx = min(bars.size, lastIdx + 3)
        var hi = 1.0; var lo = 0.0
        if (bars.isNotEmpty() && firstIdx < endIdx) {
            hi = bars.subList(firstIdx, endIdx).maxOf { it.high }
            lo = bars.subList(firstIdx, endIdx).minOf { it.low }
            if (hi == lo) { hi += 1; lo -= 1 }
            val mid = (hi + lo) / 2
            val half = (hi - lo) / 2 / priceZoom * 1.06
            hi = mid + half; lo = mid - half
        }
        val geom = Geom(chartW, chartH, candleW, offsetX, offsetY, hi, lo, logScale, bars.size)
        val geomState = rememberUpdatedState(geom)
        val barsState = rememberUpdatedState(bars)
        val toolState = rememberUpdatedState(tool)

        var chartModifier = Modifier.fillMaxSize()
            .pointerInput(symbol, tf) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    if (toolState.value != Tool.NONE) return@detectTransformGestures
                    val g = geomState.value
                    val ch = crosshair
                    if (ch != null) {
                        // Crosshair active: finger moves it freely in both directions
                        crosshair = Offset(
                            (ch.x + pan.x).coerceIn(0f, g.chartW),
                            (ch.y + pan.y).coerceIn(0f, g.chartH))
                        return@detectTransformGestures
                    }
                    if (centroid.x > g.chartW) {
                        // Pinch or vertical drag on the price axis: vertical scale
                        priceZoom = (priceZoom * zoom * (1f - pan.y / size.height)).coerceIn(0.2f, 8f)
                    } else {
                        val oldW = candleW
                        candleW = (candleW * zoom).coerceIn(2.5f, 70f)
                        // Keep the pinch centroid anchored on the same candle
                        val idxFromRight = (g.chartW - g.rightPad - centroid.x + offsetX) / oldW
                        offsetX = idxFromRight * candleW - (g.chartW - g.rightPad - centroid.x)
                        // Natural pan: content follows the finger in all four directions
                        offsetX = (offsetX + pan.x).coerceIn(-g.chartW * 0.5f,
                            max(0f, (barsState.value.size - 5) * candleW))
                        offsetY = (offsetY + pan.y).coerceIn(-g.chartH * 0.9f, g.chartH * 0.9f)
                    }
                }
            }
            .pointerInput(symbol, tf) {
                detectTapGestures(
                    onLongPress = { if (toolState.value == Tool.NONE) crosshair = it },
                    onTap = { if (toolState.value == Tool.NONE) crosshair = null },
                    onDoubleTap = {
                        if (toolState.value == Tool.NONE) {
                            candleW = 11f; offsetX = 0f; offsetY = 0f; priceZoom = 1f; crosshair = null
                        }
                    })
            }
        if (tool != Tool.NONE) {
            chartModifier = chartModifier.pointerInput(symbol, tf, tool) {
                detectDragGestures(
                    onDragStart = { pos ->
                        val g = geomState.value; val b = barsState.value
                        val t = g.timeAt(pos.x.coerceIn(0f, g.chartW), b)
                        val p = g.priceAt(pos.y.coerceIn(0f, g.chartH))
                        preview = Drawing(tool, t, p, t, p)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val g = geomState.value; val b = barsState.value
                        val pos = change.position
                        val t = g.timeAt(pos.x.coerceIn(0f, g.chartW), b)
                        val p = g.priceAt(pos.y.coerceIn(0f, g.chartH))
                        preview = preview?.copy(t2 = t, p2 = p)
                    },
                    onDragEnd = {
                        preview?.let { onAddDrawing(it) }
                        preview = null
                    },
                    onDragCancel = { preview = null }
                )
            }
        }

        Box(chartModifier) {
            Canvas(Modifier.fillMaxSize()) {
                if (chartW <= 0 || chartH <= 0 || bars.isEmpty()) return@Canvas
                val g = geom
                // Grid + price labels (right axis, inside the frame)
                for (p in niceSteps(lo, hi, 6, logScale)) {
                    val yy = g.yOf(p)
                    if (yy < 0 || yy > chartH) continue
                    drawLine(pal.grid, Offset(0f, yy), Offset(chartW, yy), strokeWidth = 1f)
                    drawText(measurer, fmtPrice(p), Offset(chartW + 6f, yy - 14f), labelStyle)
                }
                // Axis separators
                drawLine(pal.grid, Offset(chartW, 0f), Offset(chartW, chartH), strokeWidth = 1f)
                drawLine(pal.grid, Offset(0f, chartH), Offset(chartW, chartH), strokeWidth = 1f)
                // Candles
                val bodyW = max(1f, candleW * 0.7f)
                for (i in firstIdx until endIdx) {
                    val b = bars[i]; val cx = g.xOf(i)
                    if (cx < -candleW || cx > chartW + candleW) continue
                    val col = if (b.close >= b.open) colors.up else colors.down
                    drawLine(col, Offset(cx, g.yOf(b.high)), Offset(cx, g.yOf(b.low)),
                        strokeWidth = max(1f, bodyW * 0.12f))
                    val top = g.yOf(max(b.open, b.close)); val bot = g.yOf(min(b.open, b.close))
                    drawRect(col, Offset(cx - bodyW / 2, top), Size(bodyW, max(1f, bot - top)))
                }
                // Drawings (+ live preview)
                val drawCol = Color(0xFFF5C542)
                for (d in drawings + listOfNotNull(preview)) {
                    val x1 = g.xOfTime(d.t1, bars); val y1 = g.yOf(d.p1)
                    val x2 = g.xOfTime(d.t2, bars); val y2 = g.yOf(d.p2)
                    when (d.type) {
                        Tool.TREND -> drawLine(drawCol, Offset(x1, y1), Offset(x2, y2), strokeWidth = 2.5f)
                        Tool.HLINE -> {
                            drawLine(drawCol, Offset(0f, y1), Offset(chartW, y1), strokeWidth = 1.5f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
                            drawRect(drawCol, Offset(chartW, y1 - 11f), Size(axisW, 22f))
                            drawText(measurer, fmtPrice(d.p1), Offset(chartW + 6f, y1 - 14f),
                                TextStyle(color = Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Bold))
                        }
                        Tool.RECT -> drawRect(drawCol,
                            Offset(min(x1, x2), min(y1, y2)),
                            Size(abs(x2 - x1), abs(y2 - y1)),
                            style = Stroke(width = 2f))
                        Tool.MARKER -> {
                            val path = Path().apply {
                                moveTo(x1, y1 - 16f); lineTo(x1 - 8f, y1 - 30f); lineTo(x1 + 8f, y1 - 30f); close()
                            }
                            drawPath(path, drawCol)
                        }
                        Tool.NONE -> {}
                    }
                }
                // Last price line
                val last = bars.last()
                val ly = g.yOf(last.close)
                if (ly in 0f..chartH) {
                    val col = if (last.close >= last.open) colors.up else colors.down
                    drawLine(col, Offset(0f, ly), Offset(chartW, ly), strokeWidth = 1f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                    drawRect(col, Offset(chartW, ly - 11f), Size(axisW, 22f))
                    drawText(measurer, fmtPrice(last.close), Offset(chartW + 6f, ly - 14f),
                        TextStyle(color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold))
                }
                // Time labels (bottom axis, inside the frame, spacing by zoom)
                val fmt = when (tf) {
                    Timeframe.W1, Timeframe.MN -> DateTimeFormatter.ofPattern("MMM yy")
                    Timeframe.D1 -> DateTimeFormatter.ofPattern("dd MMM")
                    else -> DateTimeFormatter.ofPattern("HH:mm")
                }
                val labelEvery = max(1, ceil(78f / candleW).toInt())
                for (i in firstIdx until endIdx) {
                    if (i % labelEvery != 0) continue
                    val cx = g.xOf(i)
                    if (cx < 26 || cx > chartW - 6) continue
                    drawLine(pal.grid, Offset(cx, chartH), Offset(cx, chartH + 5f), strokeWidth = 1f)
                    val txt = Instant.ofEpochMilli(bars[i].time).atZone(zone).format(fmt)
                    val w = measurer.measure(txt, labelStyle).size.width
                    drawText(measurer, txt, Offset(cx - w / 2f, chartH + 7f), labelStyle)
                }
                // Crosshair (free in both directions, price + time labels)
                crosshair?.let { ch ->
                    if (ch.x <= chartW && ch.y <= chartH) {
                        drawLine(pal.muted, Offset(ch.x, 0f), Offset(ch.x, chartH), 1f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f)))
                        drawLine(pal.muted, Offset(0f, ch.y), Offset(chartW, ch.y), 1f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f)))
                        // Price label on the right axis
                        drawRect(pal.panel2, Offset(chartW, ch.y - 11f), Size(axisW, 22f))
                        drawText(measurer, fmtPrice(g.priceAt(ch.y)), Offset(chartW + 6f, ch.y - 14f),
                            TextStyle(color = pal.text, fontSize = 10.sp, fontWeight = FontWeight.Bold))
                        // Time label on the bottom axis
                        val tTxt = Instant.ofEpochMilli(g.timeAt(ch.x, bars)).atZone(zone)
                            .format(DateTimeFormatter.ofPattern("dd MMM HH:mm"))
                        val tw = measurer.measure(tTxt, labelStyle).size.width + 12f
                        val tx = (ch.x - tw / 2f).coerceIn(0f, max(0f, chartW - tw))
                        drawRect(pal.panel2, Offset(tx, chartH + 2f), Size(tw, 20f))
                        drawText(measurer, tTxt, Offset(tx + 6f, chartH + 5f),
                            TextStyle(color = pal.text, fontSize = 10.sp))
                        // OHLC info box
                        val idx = g.indexFloatAt(ch.x).toInt().coerceIn(0, bars.size - 1)
                        val b = bars[idx]
                        val info = "O ${fmtPrice(b.open)}  H ${fmtPrice(b.high)}  L ${fmtPrice(b.low)}  C ${fmtPrice(b.close)}"
                        val iw = measurer.measure(info, TextStyle(fontSize = 11.sp)).size.width + 16f
                        drawRect(pal.panel2, Offset(8f, 8f), Size(min(chartW - 16f, iw), 26f))
                        drawText(measurer, info, Offset(16f, 12f), TextStyle(color = pal.text, fontSize = 11.sp))
                    }
                }
            }

            // Drawing toolbox (collapsible, top-left inside the frame)
            Column(Modifier.align(Alignment.TopStart).padding(8.dp)) {
                Box(Modifier.size(38.dp).clip(CircleShape)
                    .background(if (showTools || tool != Tool.NONE) pal.accent else pal.panel2)
                    .clickable { showTools = !showTools },
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Edit, contentDescription = "Drawing tools",
                        tint = if (showTools || tool != Tool.NONE) Color.White else pal.text,
                        modifier = Modifier.size(19.dp))
                }
                if (showTools) {
                    Spacer(Modifier.height(6.dp))
                    Column(Modifier.clip(RoundedCornerShape(10.dp)).background(pal.panel2).padding(4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        ToolButton("Cursor", tool == Tool.NONE, pal) { onToolChange(Tool.NONE) }
                        ToolButton("╱ Trend", tool == Tool.TREND, pal) { onToolChange(Tool.TREND) }
                        ToolButton("— H-Line", tool == Tool.HLINE, pal) { onToolChange(Tool.HLINE) }
                        ToolButton("▭ Rect", tool == Tool.RECT, pal) { onToolChange(Tool.RECT) }
                        ToolButton("▲ Marker", tool == Tool.MARKER, pal) { onToolChange(Tool.MARKER) }
                        ToolButton("Undo", false, pal) { onUndoDrawing() }
                        ToolButton("Clear all", false, pal) { onClearDrawings() }
                    }
                }
            }

            // Go-to-latest button (appears when scrolled away from the last candle)
            if (!follow) {
                Box(Modifier.align(Alignment.BottomEnd)
                    .padding(end = 70.dp, bottom = 34.dp)
                    .size(42.dp).clip(CircleShape).background(pal.accent)
                    .clickable { offsetX = 0f; offsetY = 0f },
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Go to latest candle",
                        tint = Color.White, modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

@Composable
fun ToolButton(label: String, selected: Boolean, pal: Palette, onClick: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(8.dp))
        .background(if (selected) pal.accent else Color.Transparent)
        .clickable { onClick() }
        .padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text(label, fontSize = 13.sp, color = if (selected) Color.White else pal.text)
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
    if (raw <= 0) return emptyList()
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
fun SymbolSheet(pal: Palette, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    var all by remember { mutableStateOf(CURATED) }
    LaunchedEffect(Unit) { try { all = Biquote.symbols() } catch (_: Exception) { } }
    val filtered = remember(query, all) {
        if (query.isBlank()) CURATED + all.filter { it !in CURATED }.take(60)
        else all.filter { it.name.contains(query, true) || it.description.contains(query, true) }.take(100)
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = pal.panel) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)
            .navigationBarsPadding()) {
            OutlinedTextField(query, { query = it }, placeholder = { Text("Search symbol…", color = pal.muted) },
                leadingIcon = { Icon(Icons.Filled.Search, null, tint = pal.muted) },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = pal.text, unfocusedTextColor = pal.text,
                    focusedBorderColor = pal.accent, unfocusedBorderColor = pal.grid))
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                items(filtered) { s ->
                    Row(Modifier.fillMaxWidth().clickable { onPick(s.name) }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s.name, color = pal.text, fontWeight = FontWeight.SemiBold)
                            Text(s.description, color = pal.muted, fontSize = 12.sp)
                        }
                        Text(s.type, color = pal.muted, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchlistSheet(pal: Palette, list: List<String>, current: String, onDismiss: () -> Unit,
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
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = pal.panel) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)
            .navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Watchlist", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = pal.text, modifier = Modifier.weight(1f))
                IconButton(onClick = onAdd) { Icon(Icons.Filled.Add, "Add", tint = pal.accent) }
            }
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                items(list) { s ->
                    Row(Modifier.fillMaxWidth().clickable { onPick(s) }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(s, color = if (s == current) pal.accent else pal.text, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f))
                        prices[s]?.let { (p, chg) ->
                            Text(fmtPrice(p), color = pal.text, fontSize = 13.sp)
                            Spacer(Modifier.width(10.dp))
                            Text("${if (chg >= 0) "+" else ""}${"%.2f".format(chg)}%", fontSize = 13.sp,
                                color = if (chg >= 0) Color(0xFF26A69A) else Color(0xFFEF5350))
                        }
                        IconButton(onClick = { onRemove(s) }) { Icon(Icons.Filled.Close, "Remove", tint = pal.muted) }
                    }
                }
            }
        }
    }
}

@Composable
fun Segmented(pal: Palette, options: List<Pair<Boolean, String>>, selected: Boolean, onPick: (Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (v, label) ->
            Box(Modifier.clip(RoundedCornerShape(8.dp)).background(if (selected == v) pal.accent else pal.panel2)
                .clickable { onPick(v) }.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(label, color = if (selected == v) Color.White else pal.muted)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(pal: Palette, dark: Boolean, logScale: Boolean, colorIdx: Int,
                  dataSource: String, apiKey: String, onDismiss: () -> Unit,
                  onDark: (Boolean) -> Unit, onLog: (Boolean) -> Unit, onColors: (Int) -> Unit,
                  onSource: (String) -> Unit, onApiKey: (String) -> Unit) {
    var colorsOpen by remember { mutableStateOf(false) }
    var sourceOpen by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = pal.panel) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp).padding(bottom = 28.dp).navigationBarsPadding()) {
            Text("Settings", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = pal.text)
            Spacer(Modifier.height(16.dp))
            Text("Theme", color = pal.muted, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            Segmented(pal, listOf(true to "Dark", false to "Light"), dark, onDark)
            Spacer(Modifier.height(20.dp))
            Text("Price scale", color = pal.muted, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            Segmented(pal, listOf(false to "Regular", true to "Logarithmic"), logScale, onLog)
            Spacer(Modifier.height(20.dp))
            // Candle colours: collapsible dropdown
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(pal.panel2)
                .clickable { colorsOpen = !colorsOpen }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("Candle colours", color = pal.text, modifier = Modifier.weight(1f))
                Box(Modifier.size(16.dp).clip(CircleShape).background(COLOR_PRESETS[colorIdx].up))
                Spacer(Modifier.width(4.dp))
                Box(Modifier.size(16.dp).clip(CircleShape).background(COLOR_PRESETS[colorIdx].down))
                Spacer(Modifier.width(8.dp))
                Text(COLOR_PRESETS[colorIdx].name, color = pal.muted, fontSize = 13.sp)
                Icon(if (colorsOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = "Candle colours", tint = pal.muted)
            }
            if (colorsOpen) {
                Spacer(Modifier.height(6.dp))
                COLOR_PRESETS.forEachIndexed { i, c ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(if (i == colorIdx) pal.panel2 else Color.Transparent)
                        .clickable { onColors(i); colorsOpen = false }.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(18.dp).clip(CircleShape).background(c.up))
                        Spacer(Modifier.width(6.dp))
                        Box(Modifier.size(18.dp).clip(CircleShape).background(c.down))
                        Spacer(Modifier.width(12.dp))
                        Text(c.name, color = pal.text)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            // Data source: collapsible selector + API key (prepared for later sources)
            Text("Data source", color = pal.muted, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(pal.panel2)
                .clickable { sourceOpen = !sourceOpen }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(dataSource, color = pal.text, modifier = Modifier.weight(1f))
                Icon(if (sourceOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = "Data source", tint = pal.muted)
            }
            if (sourceOpen) {
                Spacer(Modifier.height(6.dp))
                DATA_SOURCES.forEach { s ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(if (s == dataSource) pal.panel2 else Color.Transparent)
                        .clickable { onSource(s); sourceOpen = false }.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(s, color = pal.text, modifier = Modifier.weight(1f))
                        if (s != "Biquote") Text("soon", color = pal.muted, fontSize = 11.sp)
                    }
                }
            }
            if (dataSource != "Biquote") {
                Spacer(Modifier.height(6.dp))
                Text("$dataSource is not connected yet — Biquote stays active for now.",
                    color = pal.muted, fontSize = 12.sp)
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(apiKey, onApiKey, label = { Text("API key", color = pal.muted) },
                placeholder = { Text("Paste API key (stored on this device)", color = pal.muted) },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = pal.text, unfocusedTextColor = pal.text,
                    focusedBorderColor = pal.accent, unfocusedBorderColor = pal.grid))
            Spacer(Modifier.height(16.dp))
            Text("Drag with one finger to pan in any direction · pinch to zoom time · drag or pinch the price axis to scale price · long-press for crosshair, then drag it · double-tap to reset",
                color = pal.muted, fontSize = 12.sp)
        }
    }
}
