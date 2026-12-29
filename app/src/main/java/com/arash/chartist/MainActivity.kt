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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Undo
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
import androidx.compose.ui.input.pointer.PointerEventPass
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.concurrent.TimeUnit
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
    CandleColors("Black / White", Color(0xFFFFFFFF), Color(0xFF111111)),
    CandleColors("Purple", Color(0xFF9C6BFF), Color(0xFFFF6B9D)),
    CandleColors("Gold", Color(0xFFF5C542), Color(0xFF8A6D3B))
)

data class Palette(val bg: Color, val panel: Color, val panel2: Color, val text: Color,
                   val muted: Color, val grid: Color, val accent: Color)
val DARK = Palette(Color(0xFF0B0E14), Color(0xFF131824), Color(0xFF1A2130), Color(0xFFE8EAF0),
    Color(0xFF8A93A6), Color(0xFF1E2637), Color(0xFF2962FF))
val LIGHT = Palette(Color(0xFFF2F4F8), Color(0xFFFFFFFF), Color(0xFFE7EBF2), Color(0xFF141A26),
    Color(0xFF5A6478), Color(0xFFD9E0EC), Color(0xFF2962FF))

enum class Tool { NONE, TREND, HLINE, VLINE, RECT, MARKER, FIB, CHANNEL }

val DRAW_COLORS = listOf(
    Color(0xFFF5C542), Color(0xFF2962FF), Color(0xFFEF5350), Color(0xFF26A69A),
    Color(0xFF9C27B0), Color(0xFF141A26), Color(0xFFFFFFFF)
)

data class Drawing(
    val id: Long, val type: Tool,
    val t1: Long, val p1: Double, val t2: Long, val p2: Double,
    val colorIdx: Int = 1, val width: Float = 2.5f,
    val fillAlpha: Float = 0.15f, val size: Float = 1f,
    val dashed: Boolean = false, val extendRight: Boolean = true,
    val t3: Long = 0L, val p3: Double = 0.0
) {
    val color: Color get() = DRAW_COLORS[colorIdx % DRAW_COLORS.size]
}

val DATA_SOURCES = listOf("Biquote", "Yahoo", "Custom")
const val APP_VERSION = "1.9"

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
fun httpGet(url: String): String {
    val conn = URL(url).openConnection() as HttpURLConnection
    conn.connectTimeout = 10000; conn.readTimeout = 15000
    conn.setRequestProperty("User-Agent", "Mozilla/5.0 Chartist/$APP_VERSION")
    val code = conn.responseCode
    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
    val body = stream?.bufferedReader()?.use { it.readText() } ?: ""
    if (code !in 200..299) throw Exception("HTTP $code")
    return body
}

object Biquote {
    private fun get(url: String): String = httpGet(url)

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

object Yahoo {
    fun mapSymbol(s: String): String = when (s) {
        "XAUUSD" -> "GC=F"; "XAGUSD" -> "SI=F"; "USOIL" -> "CL=F"
        "US30" -> "^DJI"; "US500" -> "^GSPC"; "USTEC" -> "^NDX"
        "DE30" -> "^GDAXI"; "DXY" -> "DX-Y.NYB"
        "BTCUSD" -> "BTC-USD"; "ETHUSD" -> "ETH-USD"; "SOLUSD" -> "SOL-USD"
        "XRPUSD" -> "XRP-USD"; "DOGEUSD" -> "DOGE-USD"
        else -> if (s.length == 6) "$s=X" else s
    }
    suspend fun bars(symbol: String, tf: Timeframe): List<Bar> = withContext(Dispatchers.IO) {
        val (interval, range) = when (tf) {
            Timeframe.M1 -> "1m" to "5d"; Timeframe.M5 -> "5m" to "1mo"
            Timeframe.M15 -> "15m" to "1mo"; Timeframe.M30 -> "30m" to "3mo"
            Timeframe.H1 -> "60m" to "1y"; Timeframe.H4 -> "60m" to "2y"
            Timeframe.D1 -> "1d" to "5y"; Timeframe.W1 -> "1wk" to "10y"
            Timeframe.MN -> "1mo" to "max"
        }
        val sym = java.net.URLEncoder.encode(mapSymbol(symbol), "UTF-8")
        val json = JSONObject(httpGet(
            "https://query1.finance.yahoo.com/v8/finance/chart/$sym?interval=$interval&range=$range"))
        val result = json.getJSONObject("chart").getJSONArray("result").getJSONObject(0)
        val ts = result.getJSONArray("timestamp")
        val q = result.getJSONObject("indicators").getJSONArray("quote").getJSONObject(0)
        val o = q.getJSONArray("open"); val h = q.getJSONArray("high")
        val l = q.getJSONArray("low"); val c = q.getJSONArray("close")
        val out = ArrayList<Bar>()
        for (i in 0 until ts.length()) {
            if (o.isNull(i) || h.isNull(i) || l.isNull(i) || c.isNull(i)) continue
            out.add(Bar(ts.getLong(i) * 1000, o.getDouble(i), h.getDouble(i), l.getDouble(i), c.getDouble(i)))
        }
        if (out.isEmpty()) throw Exception("Yahoo: no data for $symbol")
        if (tf == Timeframe.H4) {
            // aggregate 1h -> 4h buckets (UTC)
            val map = LinkedHashMap<Long, Bar>()
            for (b in out) {
                val k = b.time - (b.time % (4L * 3600_000L))
                val cur = map[k]
                map[k] = if (cur == null) Bar(k, b.open, b.high, b.low, b.close)
                else Bar(k, cur.open, max(cur.high, b.high), min(cur.low, b.low), b.close)
            }
            map.values.toList()
        } else out.takeLast(tf.limit)
    }
}

object CustomSource {
    // Expects a biquote-like JSON: {"bars":[{"openTime":..., "open":..,"high":..,"low":..,"close":..}]}
    // Request: {base}/{symbol}/ohlc?interval={tf}&limit={n}&apikey={key}
    suspend fun bars(base: String, apiKey: String, symbol: String, tf: Timeframe): List<Bar> =
        withContext(Dispatchers.IO) {
            val root = base.trim().trimEnd('/')
            if (root.isBlank()) throw Exception("Custom: enter the base URL in Settings")
            val sep = if (root.contains("?")) "&" else "?"
            val url = "$root/$symbol/ohlc?interval=${tf.api}&limit=${tf.limit}" +
                if (apiKey.isNotBlank()) "&apikey=${java.net.URLEncoder.encode(apiKey, "UTF-8")}" else ""
            val json = JSONObject(httpGet(url))
            val arr = json.optJSONArray("bars") ?: throw Exception("Custom: no bars in response")
            val out = ArrayList<Bar>(arr.length())
            for (i in 0 until arr.length()) {
                val b = arr.getJSONObject(i)
                val t = try { Instant.parse(b.getString("openTime")).toEpochMilli() }
                        catch (e: Exception) { b.getLong("openTime") }
                out.add(Bar(t, b.getDouble("open"), b.getDouble("high"),
                    b.getDouble("low"), b.getDouble("close")))
            }
            out.sortBy { it.time }
            if (out.isEmpty()) throw Exception("Custom: empty bars")
            out
        }
}


// ---------- Live ticks (Biquote SignalR) ----------
data class LiveTick(
    val symbol: String,
    val bid: Double,
    val ask: Double,
    val mid: Double,
    val timeMs: Long,
    val dayDiffPercent: Double
)

data class LiveFeedState(val connected: Boolean = false, val tick: LiveTick? = null)

object BiquoteLive {
    private val client = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    /**
     * Streams ticks for one symbol from Biquote's public SignalR hub.
     * The flow reconnects by itself; cancelling collection closes the socket.
     * Only the currently open chart subscribes, so leaving the chart (or
     * switching symbol/source) tears the connection down.
     */
    fun stream(symbol: String): Flow<LiveFeedState> = callbackFlow {
        var socket: WebSocket? = null
        val job = launch(Dispatchers.IO) {
            var backoffMs = 2_000L
            while (isActive) {
                val done = CompletableDeferred<Unit>()
                try {
                    val negotiate = Request.Builder()
                        .url("https://biquote.io/hubs/tick/negotiate?negotiateVersion=1")
                        .post("".toRequestBody("application/json".toMediaType()))
                        .header("User-Agent", "Mozilla/5.0 Chartist/$APP_VERSION")
                        .build()
                    val token = client.newCall(negotiate).execute().use { response ->
                        if (!response.isSuccessful) throw Exception("SignalR negotiate HTTP ${response.code}")
                        JSONObject(response.body?.string() ?: "{}").getString("connectionToken")
                    }
                    val encoded = java.net.URLEncoder.encode(token, "UTF-8")
                    val request = Request.Builder()
                        .url("wss://biquote.io/hubs/tick?id=$encoded")
                        .header("User-Agent", "Mozilla/5.0 Chartist/$APP_VERSION")
                        .build()
                    socket = client.newWebSocket(request, object : WebSocketListener() {
                        private var subscribed = false

                        override fun onOpen(webSocket: WebSocket, response: Response) {
                            // SignalR JSON handshake first; subscribe after its ack.
                            webSocket.send("{\"protocol\":\"json\",\"version\":1}\u001e")
                        }

                        override fun onMessage(webSocket: WebSocket, text: String) {
                            for (frame in text.split('\u001e')) {
                                if (frame.isBlank()) continue
                                try {
                                    val msg = JSONObject(frame)
                                    if (!subscribed && msg.length() == 0) {
                                        subscribed = true
                                        val subscribe = JSONObject()
                                            .put("type", 1)
                                            .put("invocationId", "subscribe")
                                            .put("target", "Subscribe")
                                            .put("arguments", JSONArray().put(JSONArray().put(symbol)))
                                        webSocket.send(subscribe.toString() + "\u001e")
                                        trySend(LiveFeedState(connected = true))
                                        backoffMs = 2_000L
                                        continue
                                    }
                                    if (msg.optString("target") != "ReceiveTick") continue
                                    val t = msg.optJSONArray("arguments")?.optJSONObject(0) ?: continue
                                    if (!t.optString("symbol").equals(symbol, ignoreCase = true)) continue
                                    val bid = t.optDouble("bid", Double.NaN)
                                    val ask = t.optDouble("ask", Double.NaN)
                                    val mid = t.optDouble("mid", if (bid.isFinite() && ask.isFinite()) (bid + ask) / 2 else bid)
                                    if (!bid.isFinite() || bid <= 0) continue
                                    val timeMs = try {
                                        Instant.parse(t.getString("timestamp")).toEpochMilli()
                                    } catch (_: Exception) {
                                        System.currentTimeMillis()
                                    }
                                    trySend(
                                        LiveFeedState(
                                            connected = true,
                                            tick = LiveTick(
                                                symbol = symbol,
                                                bid = bid,
                                                ask = if (ask.isFinite() && ask > 0) ask else bid,
                                                mid = if (mid.isFinite() && mid > 0) mid else bid,
                                                timeMs = timeMs,
                                                dayDiffPercent = t.optDouble("dayDiffPercent", 0.0)
                                            )
                                        )
                                    )
                                } catch (_: Exception) {
                                    // Ignore keep-alive / malformed frames; the socket stays up.
                                }
                            }
                        }

                        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                            webSocket.close(1000, null)
                            if (!done.isCompleted) done.complete(Unit)
                        }

                        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                            if (!done.isCompleted) done.complete(Unit)
                        }

                        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                            if (!done.isCompleted) done.complete(Unit)
                        }
                    })
                    done.await()
                } catch (_: Exception) {
                    // Reconnect below; REST refresh keeps the chart usable meanwhile.
                }
                trySend(LiveFeedState(connected = false))
                if (!isActive) break
                delay(backoffMs)
                backoffMs = min(backoffMs * 2, 30_000L)
            }
        }
        awaitClose {
            job.cancel()
            socket?.close(1000, "chart closed")
        }
    }
}

private fun timeframeMillis(tf: Timeframe): Long? = when (tf) {
    Timeframe.M1 -> 60_000L
    Timeframe.M5 -> 5 * 60_000L
    Timeframe.M15 -> 15 * 60_000L
    Timeframe.M30 -> 30 * 60_000L
    Timeframe.H1 -> 60 * 60_000L
    Timeframe.H4 -> 4 * 60 * 60_000L
    Timeframe.D1 -> 24 * 60 * 60_000L
    Timeframe.W1, Timeframe.MN -> null
}

private fun aggregateBucketStart(timeMs: Long, tf: Timeframe): Long {
    val cal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    cal.timeInMillis = timeMs
    if (tf == Timeframe.W1) cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
    if (tf == Timeframe.MN) cal.set(Calendar.DAY_OF_MONTH, 1)
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
}

/**
 * Overlays the latest tick on the REST history: updates the forming candle,
 * or opens the next candle when the timeframe rolls over. The Arash Pattern
 * detector still ignores the last (forming) bar, so it never repaints.
 */
fun applyLiveTick(bars: List<Bar>, tick: LiveTick?, tf: Timeframe): List<Bar> {
    if (bars.isEmpty() || tick == null) return bars
    // A seeded weekend/old quote must not rewrite the last closed candle.
    if (abs(System.currentTimeMillis() - tick.timeMs) > 180_000L) return bars
    val price = tick.bid
    val step = timeframeMillis(tf)
    val bucket = if (step != null) tick.timeMs - (tick.timeMs % step)
                 else aggregateBucketStart(tick.timeMs, tf)
    val last = bars.last()
    return when {
        bucket < last.time -> bars
        bucket == last.time -> bars.dropLast(1) + last.copy(
            high = max(last.high, price),
            low = min(last.low, price),
            close = price
        )
        else -> bars + Bar(bucket, price, price, price, price)
    }
}

suspend fun fetchBars(source: String, customUrl: String, apiKey: String,
                      symbol: String, tf: Timeframe): List<Bar> = when (source) {
    "Yahoo" -> Yahoo.bars(symbol, tf)
    "Custom" -> CustomSource.bars(customUrl, apiKey, symbol, tf)
    else -> Biquote.bars(symbol, tf)
}

fun fmtPrice(v: Double): String = when {
    abs(v) >= 1000 -> "%,.2f".format(v)
    abs(v) >= 10 -> "%.3f".format(v)
    else -> "%.5f".format(v)
}

fun fmtAxisPrice(v: Double, range: Double): String = when {
    range >= 200 -> "%,.0f".format(v)
    range >= 20 -> "%,.1f".format(v)
    range >= 2 -> "%.2f".format(v)
    range >= 0.2 -> "%.3f".format(v)
    range >= 0.02 -> "%.4f".format(v)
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
    // Light theme is the default on first launch
    var dark by remember { mutableStateOf(prefs.getBoolean("dark", false)) }
    var dataSource by remember { mutableStateOf(when (prefs.getString("source", "Biquote")) {
        "Yahoo", "Yahoo Finance" -> "Yahoo"
        "Custom", "Custom API" -> "Custom"
        else -> "Biquote"
    }) }
    var apiKey by remember { mutableStateOf(prefs.getString("apikey", "") ?: "") }
    var customUrl by remember { mutableStateOf(prefs.getString("customurl", "") ?: "") }
    var watchlist by remember {
        mutableStateOf((prefs.getString("watchlist", null)?.split(",")?.filter { it.isNotBlank() } ?: DEFAULT_WATCHLIST))
    }
    var indicators by remember {
        mutableStateOf((prefs.getString("indicators", "") ?: "").split(";")
            .filter { it.isNotBlank() }.mapNotNull { IndicatorConfig.parse(it) })
    }
    var bars by remember { mutableStateOf<List<Bar>>(emptyList()) }
    var liveState by remember(symbol, dataSource) { mutableStateOf(LiveFeedState()) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var showSymbols by remember { mutableStateOf(false) }
    var showWatchlist by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showIndicators by remember { mutableStateOf(false) }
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

    LaunchedEffect(symbol, tf, logScale, colorIdx, watchlist, dark, dataSource, apiKey, customUrl, indicators) {
        prefs.edit().putString("symbol", symbol).putInt("tf", tf.ordinal)
            .putBoolean("log", logScale).putInt("colors", colorIdx)
            .putBoolean("dark", dark).putString("source", dataSource).putString("apikey", apiKey).putString("customurl", customUrl)
            .putString("watchlist", watchlist.joinToString(","))
            .putString("indicators", indicators.joinToString(";") { it.serialize() }).apply()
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

    LaunchedEffect(symbol, tf, dataSource, apiKey, customUrl) {
        loading = true; error = null; bars = emptyList()
        while (isActive) {
            try {
                bars = fetchBars(dataSource, customUrl, apiKey, symbol, tf); error = null
            } catch (e: Exception) {
                if (bars.isEmpty()) error = "$dataSource data unavailable: ${e.message ?: "check connection/settings"}"
            }
            loading = false
            delay(15_000)
        }
    }

    // Live ticks for the open chart (Biquote only). Switching symbol/source
    // cancels this effect, which closes the socket; Yahoo/Custom keep the
    // 15-second REST refresh above.
    LaunchedEffect(symbol, dataSource) {
        liveState = LiveFeedState()
        if (dataSource == "Biquote") {
            BiquoteLive.stream(symbol).collect { state ->
                liveState = if (state.tick != null) state
                            else state.copy(tick = liveState.tick)
            }
        }
    }
    LaunchedEffect(symbol, dataSource) {
        while (isActive) {
            nowMs = System.currentTimeMillis()
            delay(5_000)
        }
    }
    val liveTick = liveState.tick
    val liveFresh = liveState.connected && liveTick != null &&
        abs(nowMs - liveTick.timeMs) <= 180_000L
    val displayBars = remember(bars, liveTick, tf) { applyLiveTick(bars, liveTick, tf) }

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
                        val last = displayBars.lastOrNull()
                        if (last != null) {
                            val chg = if (displayBars.size > 1) (last.close - displayBars[displayBars.size - 2].close) / displayBars[displayBars.size - 2].close * 100 else 0.0
                            Text("${fmtPrice(last.close)}   ${if (chg >= 0) "+" else ""}${"%.2f".format(chg)}%",
                                fontSize = 13.sp, color = if (chg >= 0) COLOR_PRESETS[colorIdx].up else COLOR_PRESETS[colorIdx].down)
                            if (dataSource == "Biquote") {
                                val tick = liveTick
                                Text(
                                    when {
                                        tick != null && liveFresh ->
                                            "● LIVE   Bid ${fmtPrice(tick.bid)}   Ask ${fmtPrice(tick.ask)}"
                                        tick != null -> "○ Last quote   Bid ${fmtPrice(tick.bid)}   Ask ${fmtPrice(tick.ask)}"
                                        else -> "○ Connecting live…"
                                    },
                                    fontSize = 11.sp,
                                    color = if (liveFresh) Color(0xFF26A69A) else pal.muted
                                )
                            }
                        } else Text(if (loading) "Loading…" else "—", fontSize = 13.sp, color = pal.muted)
                    }
                    IconButton(onClick = { showTimeframes = !showTimeframes }, modifier = Modifier.size(38.dp)) {
                        Icon(if (showTimeframes) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                            contentDescription = "Timeframes", tint = pal.muted)
                    }
                    IconButton(onClick = { showWatchlist = true }, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Filled.List, contentDescription = "Watchlist", tint = pal.text)
                    }
                    IconButton(onClick = {
                        watchlist = if (symbol in watchlist) watchlist - symbol else watchlist + symbol
                    }, modifier = Modifier.size(38.dp)) {
                        Icon(if (symbol in watchlist) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = "Add to watchlist", tint = if (symbol in watchlist) Color(0xFFF5C542) else pal.muted)
                    }
                    IconButton(onClick = { showIndicators = true }, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Filled.ShowChart, contentDescription = "Indicators", tint = pal.text)
                    }
                    IconButton(onClick = { showSymbols = true }, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Filled.Search, "Symbols", tint = pal.text)
                    }
                    IconButton(onClick = { showSettings = true }, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Filled.Settings, "Settings", tint = pal.text)
                    }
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
                    }
                    Spacer(Modifier.height(6.dp))
                }
                // Chart inside a defined frame; go-to-latest sits OUTSIDE the frame
                var showLatest by remember { mutableStateOf(false) }
                var latestReset by remember { mutableIntStateOf(0) }
                Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 4.dp)) {
                    Box(Modifier.fillMaxSize().padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(pal.panel)
                        .border(1.dp, pal.grid, RoundedCornerShape(12.dp))) {
                        when {
                            displayBars.isNotEmpty() -> CandleChart(symbol, displayBars, COLOR_PRESETS[colorIdx], logScale, tf, pal,
                                tool, drawings, indicators, latestReset,
                                onDrawingsChange = { saveDrawings(it) },
                                onToolChange = { tool = it },
                                onLatestVisibility = { showLatest = it })
                            error != null -> Text(error!!, color = pal.muted, modifier = Modifier.align(Alignment.Center))
                            else -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = pal.accent)
                        }
                    }
                    if (showLatest) {
                        Box(Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 20.dp).size(32.dp)
                            .clip(RoundedCornerShape(8.dp)).background(pal.accent)
                            .clickable { latestReset++ },
                            contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "Go to latest candle",
                                tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
        if (showSymbols) SymbolSheet(pal, onDismiss = { showSymbols = false }) { s -> symbol = s; showSymbols = false }
        if (showWatchlist) WatchlistSheet(pal, watchlist, symbol, dataSource, customUrl, apiKey, onDismiss = { showWatchlist = false },
            onPick = { symbol = it; showWatchlist = false },
            onRemove = { watchlist = watchlist - it },
            onAdd = { showWatchlist = false; showSymbols = true })
        if (showIndicators) IndicatorsSheet(pal, indicators, onDismiss = { showIndicators = false },
            onChange = { indicators = it })
        if (showSettings) SettingsSheet(pal, dark, logScale, colorIdx, dataSource, apiKey, customUrl,
            onDismiss = { showSettings = false },
            onDark = { dark = it }, onLog = { logScale = it }, onColors = { colorIdx = it },
            onSource = { dataSource = it }, onApiKey = { apiKey = it },
            onCustomUrl = { customUrl = it })
    }
}

fun serializeDrawings(list: List<Drawing>): String =
    list.joinToString(";") {
        "${it.type.name},${it.t1},${it.p1},${it.t2},${it.p2},${it.id},${it.colorIdx},${it.width},${it.fillAlpha},${it.size},${if (it.dashed) 1 else 0},${if (it.extendRight) 1 else 0},${it.t3},${it.p3}"
    }

fun parseDrawings(s: String): List<Drawing> {
    if (s.isBlank()) return emptyList()
    return s.split(";").mapNotNull { part ->
        val f = part.split(",")
        try {
            when {
                f.size >= 10 -> Drawing(f[5].toLong(), Tool.valueOf(f[0]), f[1].toLong(), f[2].toDouble(),
                    f[3].toLong(), f[4].toDouble(), f[6].toInt(), f[7].toFloat(), f[8].toFloat(), f[9].toFloat(),
                    dashed = f.getOrNull(10) == "1" ||
                        (f.size < 11 && Tool.valueOf(f[0]) in listOf(Tool.HLINE, Tool.VLINE)),
                    extendRight = f.getOrNull(11) != "0",
                    t3 = f.getOrNull(12)?.toLongOrNull() ?: 0L,
                    p3 = f.getOrNull(13)?.toDoubleOrNull() ?: 0.0)
                f.size == 5 -> Drawing(part.hashCode().toLong(), Tool.valueOf(f[0]), f[1].toLong(),
                    f[2].toDouble(), f[3].toLong(), f[4].toDouble())
                else -> null
            }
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

fun distToSegment(p: Offset, a: Offset, b: Offset): Float {
    val dx = b.x - a.x; val dy = b.y - a.y
    val len2 = dx * dx + dy * dy
    if (len2 == 0f) return (p - a).getDistance()
    val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / len2).coerceIn(0f, 1f)
    return (p - Offset(a.x + t * dx, a.y + t * dy)).getDistance()
}

val FIB_LEVELS = listOf(0.0, 0.236, 0.382, 0.5, 0.618, 0.786, 1.0)

// ---------- Chart ----------
@Composable
fun CandleChart(symbol: String, bars: List<Bar>, colors: CandleColors, logScale: Boolean,
                tf: Timeframe, pal: Palette, tool: Tool, drawings: List<Drawing>,
                indicators: List<IndicatorConfig>, latestReset: Int,
                onDrawingsChange: (List<Drawing>) -> Unit,
                onToolChange: (Tool) -> Unit,
                onLatestVisibility: (Boolean) -> Unit) {
    val density = LocalDensity.current
    // View state is keyed by symbol+timeframe only, NOT by bars: refresh never resets it.
    var candleW by remember(symbol, tf) { mutableFloatStateOf(11f) }
    var offsetX by remember(symbol, tf) { mutableFloatStateOf(0f) } // 0 = latest candle at right edge
    var offsetY by remember(symbol, tf) { mutableFloatStateOf(0f) }
    var priceZoom by remember(symbol, tf) { mutableFloatStateOf(1f) }
    var crosshair by remember(symbol, tf) { mutableStateOf<Offset?>(null) }
    var preview by remember(symbol, tf) { mutableStateOf<Drawing?>(null) }
    var pending by remember(symbol, tf) { mutableStateOf<Pair<Long, Double>?>(null) }
    var selectedId by remember(symbol, tf) { mutableStateOf<Long?>(null) }
    var editOpen by remember(symbol, tf) { mutableStateOf(false) }
    var showTools by remember { mutableStateOf(false) }
    var magnet by remember { mutableStateOf(true) }
    var drawColorIdx by remember { mutableIntStateOf(1) } // blue by default
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(color = pal.muted, fontSize = 10.sp)
    val zone = remember { ZoneId.systemDefault() }
    val follow = offsetX < candleW * 1.5f
    val selected = drawings.firstOrNull { it.id == selectedId }

    // Go-to-latest button lives outside the frame (parent); report visibility
    // and react to its taps. Hidden while any menu is open or a tool is armed.
    val latestVisible = !follow && !editOpen && !showTools && tool == Tool.NONE
    LaunchedEffect(latestVisible) { onLatestVisibility(latestVisible) }
    LaunchedEffect(latestReset) {
        if (latestReset > 0) { offsetX = 0f; offsetY = 0f }
    }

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

    // Indicator series (recomputed when data or config changes)
    val closes = remember(bars) { bars.map { it.close } }
    val overlaySeries = remember(bars, indicators) {
        indicators.filter { !it.isOscillator }.map { cfg ->
            cfg to when (cfg.type) {
                IndType.SMA -> listOf(smaSeries(closes, cfg.period))
                IndType.EMA -> listOf(emaSeries(closes, cfg.period))
                IndType.BOLL -> bollingerSeries(closes, cfg.period, cfg.deviation)
                    .let { listOf(it.first, it.second, it.third) }
                else -> emptyList()
            }
        }
    }
    // Arash Pattern signals (closed candles only, no repaint)
    val arashCfg = indicators.firstOrNull { it.type == IndType.ARASH }
    val patternSignals = remember(bars, arashCfg != null) {
        if (arashCfg != null) detectArashPattern(bars) else emptyList()
    }
    val oscillators = remember(bars, indicators) {
        indicators.filter { it.isOscillator }.map { cfg ->
            cfg to when (cfg.type) {
                IndType.RSI -> listOf(rsiSeries(closes, cfg.period))
                IndType.MACD -> macdSeries(closes, cfg.period, cfg.period2, cfg.signal)
                    .let { listOf(it.first, it.second, it.third) }
                else -> emptyList()
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val axisW = with(density) { 58.dp.toPx() }
        val timeH = with(density) { 21.dp.toPx() }   // time-axis labels (bottom area is purely the axis)
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val chartW = widthPx - axisW
        val oscH = if (oscillators.isEmpty()) 0f else with(density) { (84 * oscillators.size).dp.toPx() }
        val chartH = heightPx - timeH - oscH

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
        val drawingsState = rememberUpdatedState(drawings)
        val selectedState = rememberUpdatedState(selected)
        val magnetState = rememberUpdatedState(magnet)
        val pendingState = rememberUpdatedState(pending)
        val drawColorState = rememberUpdatedState(drawColorIdx)

        // ----- helpers (used by the gesture handler) -----
        fun snapPoint(pos: Offset, forTool: Tool = toolState.value): Pair<Long, Double> {
            val g = geomState.value; val b = barsState.value
            val x = pos.x.coerceIn(0f, g.chartW); val y = pos.y.coerceIn(0f, g.chartH)
            var t = g.timeAt(x, b)
            var p = g.priceAt(y)
            if (magnetState.value && b.isNotEmpty()) {
                // nearest candle by centre (round, not truncate -> no skipping)
                val idx = kotlin.math.round(g.indexFloatAt(x)).toInt().coerceIn(0, b.size - 1)
                if (forTool == Tool.VLINE) {
                    t = b[idx].time // vertical line sits on the candle centre
                } else {
                    // nearest OHLC among the nearest candle and its neighbours,
                    // so the snap target changes smoothly instead of jumping
                    var best: Double? = null; var bestDist = Float.MAX_VALUE; var bestTime = t
                    for (j in max(0, idx - 1)..min(b.size - 1, idx + 1)) {
                        for (cand in listOf(b[j].open, b[j].high, b[j].low, b[j].close)) {
                            val dist = abs(g.yOf(cand) - y)
                            if (dist < bestDist) { bestDist = dist; best = cand; bestTime = b[j].time }
                        }
                    }
                    if (best != null && bestDist < 42f) {
                        p = best
                        if (forTool != Tool.HLINE) t = bestTime
                    }
                }
            }
            return t to p
        }

        fun snapCrosshair(pos: Offset): Offset {
            val g = geomState.value; val b = barsState.value
            if (b.isEmpty()) return pos
            val idx = kotlin.math.round(g.indexFloatAt(pos.x)).toInt().coerceIn(0, b.size - 1)
            return Offset(g.xOf(idx), pos.y.coerceIn(0f, g.chartH))
        }

        fun handlesOf(d: Drawing): List<Offset> {
            val g = geomState.value; val b = barsState.value
            val x1 = g.xOfTime(d.t1, b); val y1 = g.yOf(d.p1)
            val x2 = g.xOfTime(d.t2, b); val y2 = g.yOf(d.p2)
            return when (d.type) {
                Tool.HLINE -> listOf(Offset(56f, y1))
                Tool.VLINE -> listOf(Offset(x1, 56f))
                Tool.MARKER -> listOf(Offset(x1, y1))
                Tool.RECT -> listOf(Offset(x1, y1), Offset(x2, y2), Offset(x1, y2), Offset(x2, y1))
                Tool.CHANNEL -> listOf(Offset(x1, y1), Offset(x2, y2),
                    Offset(g.xOfTime(d.t3, b), g.yOf(d.p3)))
                else -> listOf(Offset(x1, y1), Offset(x2, y2))
            }
        }

        fun hitDrawing(pos: Offset): Drawing? {
            val g = geomState.value; val b = barsState.value
            return drawingsState.value.lastOrNull { d ->
                val x1 = g.xOfTime(d.t1, b); val y1 = g.yOf(d.p1)
                val x2 = g.xOfTime(d.t2, b); val y2 = g.yOf(d.p2)
                when (d.type) {
                    Tool.TREND -> distToSegment(pos, Offset(x1, y1), Offset(x2, y2)) < 26f
                    Tool.HLINE -> abs(pos.y - y1) < 22f
                    Tool.VLINE -> abs(pos.x - x1) < 22f
                    Tool.RECT -> pos.x in min(x1, x2) - 14f..max(x1, x2) + 14f &&
                        pos.y in min(y1, y2) - 14f..max(y1, y2) + 14f
                    Tool.MARKER -> (pos - Offset(x1, y1)).getDistance() < 40f * d.size
                    Tool.CHANNEL -> {
                        val dp = channelOffset(d)
                        distToSegment(pos, Offset(x1, y1), Offset(x2, y2)) < 26f ||
                        distToSegment(pos, Offset(x1, g.yOf(d.p1 + dp)),
                            Offset(x2, g.yOf(d.p2 + dp))) < 26f ||
                        (pos.x in min(x1, x2)..max(x1, x2) &&
                         pos.y in min(min(y1, y2), min(g.yOf(d.p1 + dp), g.yOf(d.p2 + dp)))..
                                   max(max(y1, y2), max(g.yOf(d.p1 + dp), g.yOf(d.p2 + dp))))
                    }
                    Tool.FIB -> FIB_LEVELS.any { lv ->
                        abs(pos.y - g.yOf(d.p1 + (d.p2 - d.p1) * lv)) < 18f &&
                            pos.x in min(x1, x2) - 10f..max(chartW, max(x1, x2))
                    } || distToSegment(pos, Offset(x1, y1), Offset(x2, y2)) < 22f
                    Tool.NONE -> false
                }
            }
        }

        fun updateDrawing(d: Drawing) {
            onDrawingsChange(drawingsState.value.map { if (it.id == d.id) d else it })
        }

        fun finishNewDrawing(d: Drawing) {
            onDrawingsChange(drawingsState.value + d)
            selectedId = d.id
            editOpen = true
            preview = null
            pending = null
            onToolChange(Tool.NONE) // drawn once -> stays selected, ready to edit
        }

        val gestureModifier = Modifier.fillMaxSize().pointerInput(symbol, tf) {
            awaitPointerEventScope {
                while (true) {
                    val downEvent = awaitPointerEvent(PointerEventPass.Main)
                    val down = downEvent.changes.firstOrNull { it.pressed } ?: continue
                    // Touches on overlay buttons (pencil, toolbox, edit menu, play)
                    // are consumed by those buttons first — never treat them as chart touches.
                    if (down.isConsumed) continue
                    val startPos = down.position
                    val g0 = geomState.value
                    // Decide what this touch does
                    val sel = selectedState.value
                    val handleIdx = if (toolState.value == Tool.NONE && sel != null)
                        handlesOf(sel).indexOfFirst { (it - startPos).getDistance() < 44f } else -1
                    val bodyHit = if (toolState.value == Tool.NONE && handleIdx < 0) hitDrawing(startPos) else null
                    if (bodyHit != null) { selectedId = bodyHit.id }
                    var dragTarget: Drawing? = bodyHit ?: sel
                    var localPreview: Drawing? = null
                    val mode = when {
                        toolState.value != Tool.NONE -> 1 // draw
                        handleIdx >= 0 -> 2 // drag handle
                        bodyHit != null -> 3 // drag body
                        else -> 0 // pan / crosshair
                    }
                    if (mode == 1) {
                        val (t, p) = snapPoint(startPos)
                        val pend = pendingState.value
                        localPreview = if (pend != null)
                            Drawing(-1, toolState.value, pend.first, pend.second, t, p, drawColorState.value)
                        else Drawing(-1, toolState.value, t, p, t, p, drawColorState.value)
                        preview = localPreview
                    }
                    var lastPos = startPos
                    var moved = false
                    var longPressed = false
                    var prevCentroid = startPos
                    var prevSpan = 0f
                    var pinch = false
                    var wasPinch = false
                    var active = true
                    while (active) {
                        val ev = if (!moved && !longPressed && mode == 0 && !pinch)
                            withTimeoutOrNull(450) { awaitPointerEvent(PointerEventPass.Main) }
                        else awaitPointerEvent(PointerEventPass.Main)
                        if (ev == null) {
                            longPressed = true
                            if (toolState.value == Tool.NONE && startPos.x <= g0.chartW && startPos.y <= g0.chartH)
                                crosshair = snapCrosshair(startPos)
                            continue
                        }
                        val pressed = ev.changes.filter { it.pressed }
                        if (pressed.isEmpty()) {
                            // ---- finger up ----
                            val upPos = ev.changes.firstOrNull()?.position ?: lastPos
                            when {
                                pinch -> { /* nothing */ }
                                mode == 1 -> {
                                    val pv = localPreview
                                    val pend = pendingState.value
                                    val singleTapTool = toolState.value in
                                        listOf(Tool.HLINE, Tool.VLINE, Tool.MARKER)
                                    when {
                                        pv == null -> {}
                                        moved || pend != null || singleTapTool -> {
                                            val (t, p) = snapPoint(upPos)
                                            val d = pv.copy(
                                                id = System.currentTimeMillis(),
                                                t3 = if (toolState.value == Tool.CHANNEL) (pv.t1 + t) / 2 else 0L,
                                                p3 = if (toolState.value == Tool.CHANNEL)
                                                    (pv.p1 + p) / 2 + abs(p - pv.p1) * 0.35 +
                                                        (geomState.value.hi - geomState.value.lo) * 0.04 else 0.0,
                                                dashed = toolState.value in listOf(Tool.HLINE, Tool.VLINE),
                                                t2 = if (singleTapTool) pv.t1 else t,
                                                p2 = if (singleTapTool) pv.p1 else p)
                                            finishNewDrawing(d)
                                        }
                                        else -> { // tap-tap drawing: first point placed
                                            pending = pv.t1 to pv.p1
                                            preview = null
                                        }
                                    }
                                }
                                !moved && !longPressed -> {
                                    // ---- tap ----
                                    val hit = hitDrawing(upPos)
                                    if (hit != null) {
                                        selectedId = hit.id
                                        editOpen = true
                                        crosshair = null
                                    } else {
                                        // tap on empty chart: deselect + close menus
                                        selectedId = null
                                        editOpen = false
                                        showTools = false
                                        crosshair = null
                                    }
                                }
                                mode == 3 && !moved -> { editOpen = true }
                            }
                            active = false
                            break
                        }
                        if (pressed.size >= 2) {
                            if (!pinch) { prevSpan = 0f } // fresh pinch: no first-frame jump
                            pinch = true; wasPinch = true; moved = true
                            val centroid = Offset(
                                pressed.map { it.position.x }.average().toFloat(),
                                pressed.map { it.position.y }.average().toFloat())
                            val span = (pressed[0].position - pressed[1].position).getDistance()
                            if (prevSpan > 0f) {
                                val zoom = (span / prevSpan).coerceIn(0.92f, 1.09f)
                                val pan = centroid - prevCentroid
                                val g = geomState.value
                                if (centroid.x > g.chartW) {
                                    priceZoom = (priceZoom * zoom * (1f - pan.y / size.height))
                                        .coerceIn(0.2f, 8f)
                                } else {
                                    val oldW = candleW
                                    candleW = (candleW * zoom).coerceIn(2.5f, 70f)
                                    // anchor the candle under the fingers; rightPad scales
                                    // with candleW, so use the NEW pad on the new side
                                    val idxFromRight = (g.chartW - 2f * oldW - centroid.x + offsetX) / oldW
                                    offsetX = idxFromRight * candleW - (g.chartW - 2f * candleW - centroid.x)
                                    offsetX = (offsetX + pan.x).coerceIn(-g.chartW * 0.5f,
                                        max(0f, (barsState.value.size - 5) * candleW))
                                    offsetY = (offsetY + pan.y).coerceIn(-g.chartH * 0.9f, g.chartH * 0.9f)
                                }
                            }
                            prevCentroid = centroid; prevSpan = span
                            pressed.forEach { it.consume() }
                            continue
                        }
                        val pos = pressed[0].position
                        if (wasPinch) {
                            // one finger lifted after pinch: re-baseline, no pan jump
                            wasPinch = false; pinch = false; prevSpan = 0f
                            lastPos = pos
                            pressed.forEach { it.consume() }
                            continue
                        }
                        val delta = pos - lastPos
                        if ((pos - startPos).getDistance() > 12f) moved = true
                        val g = geomState.value
                        when (mode) {
                            0 -> {
                                if (crosshair != null) {
                                    // horizontal: candle-to-candle, stops at candle centres
                                    crosshair = snapCrosshair(pos)
                                } else if (startPos.x > g.chartW) {
                                    // drag on price axis: vertical scale
                                    priceZoom = (priceZoom * (1f - delta.y / size.height))
                                        .coerceIn(0.2f, 8f)
                                } else {
                                    // natural pan: content follows the finger, all 4 directions
                                    offsetX = (offsetX + delta.x).coerceIn(-g.chartW * 0.5f,
                                        max(0f, (barsState.value.size - 5) * candleW))
                                    offsetY = (offsetY + delta.y).coerceIn(-g.chartH * 0.9f, g.chartH * 0.9f)
                                }
                            }
                            1 -> {
                                val (t, p) = snapPoint(pos)
                                localPreview = localPreview?.copy(t2 = t, p2 = p)
                                preview = localPreview
                            }
                            2 -> {
                                val d = dragTarget
                                if (d != null) {
                                    val (t, p) = snapPoint(pos, d.type)
                                    val nd = when {
                                        d.type == Tool.HLINE -> d.copy(p1 = p, p2 = p)
                                        d.type == Tool.VLINE -> d.copy(t1 = t, t2 = t)
                                        d.type == Tool.MARKER -> d.copy(t1 = t, p1 = p, t2 = t, p2 = p)
                                        d.type == Tool.CHANNEL && handleIdx == 2 -> d.copy(t3 = t, p3 = p)
                                        d.type == Tool.RECT && handleIdx == 2 -> d.copy(t1 = t, p2 = p)
                                        d.type == Tool.RECT && handleIdx == 3 -> d.copy(t2 = t, p1 = p)
                                        handleIdx == 0 -> d.copy(t1 = t, p1 = p)
                                        else -> d.copy(t2 = t, p2 = p)
                                    }
                                    dragTarget = nd
                                    updateDrawing(nd)
                                }
                            }
                            3 -> {
                                val d = dragTarget
                                if (d != null && moved) {
                                    val dt = g.timeAt(pos.x, barsState.value) -
                                        g.timeAt(lastPos.x, barsState.value)
                                    val dp = g.priceAt(pos.y) - g.priceAt(lastPos.y)
                                    var nd = d.copy(
                                        t1 = d.t1 + dt, t2 = d.t2 + dt,
                                        p1 = d.p1 + dp, p2 = d.p2 + dp,
                                        t3 = if (d.t3 != 0L) d.t3 + dt else 0L,
                                        p3 = if (d.t3 != 0L) d.p3 + dp else 0.0)
                                    if (magnetState.value && barsState.value.isNotEmpty()) {
                                        val b = barsState.value
                                        if (d.type == Tool.VLINE) {
                                            val idx = kotlin.math.round(g.indexFloatAt(pos.x))
                                                .toInt().coerceIn(0, b.size - 1)
                                            nd = nd.copy(t1 = b[idx].time, t2 = b[idx].time)
                                        } else if (d.type == Tool.HLINE) {
                                            val idx = kotlin.math.round(g.indexFloatAt(pos.x))
                                                .toInt().coerceIn(0, b.size - 1)
                                            var best: Double? = null; var bestDist = Float.MAX_VALUE
                                            for (j in max(0, idx - 1)..min(b.size - 1, idx + 1)) {
                                                for (cand in listOf(b[j].open, b[j].high, b[j].low, b[j].close)) {
                                                    val dist = abs(g.yOf(cand) - pos.y)
                                                    if (dist < bestDist) { bestDist = dist; best = cand }
                                                }
                                            }
                                            if (best != null && bestDist < 42f)
                                                nd = nd.copy(p1 = best, p2 = best)
                                        }
                                    }
                                    dragTarget = nd
                                    updateDrawing(nd)
                                }
                            }
                        }
                        lastPos = pos
                        pressed.forEach { it.consume() }
                    }
                }
            }
        }

        Box(Modifier.fillMaxSize()) {
          Box(gestureModifier) {
            Canvas(Modifier.fillMaxSize()) {
                if (chartW <= 0 || chartH <= 0 || bars.isEmpty()) return@Canvas
                val g = geom
                // Grid + price labels (right axis, inside the frame)
                for (p in niceSteps(lo, hi, 9, logScale)) {
                    val yy = g.yOf(p)
                    if (yy < 0 || yy > chartH) continue
                    drawLine(pal.grid, Offset(0f, yy), Offset(chartW, yy), strokeWidth = 1f)
                    drawAxisLabel(measurer, fmtAxisPrice(p, hi - lo), chartW, yy, null, pal.muted)
                }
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
                    if (col == Color.White) {
                        drawRect(Color(0xFF111111), Offset(cx - bodyW / 2, top),
                            Size(bodyW, max(1f, bot - top)), style = Stroke(width = 1.4f))
                    }
                }
                // Overlay indicators
                for ((cfg, seriesList) in overlaySeries) {
                    val baseCol = INDICATOR_COLORS[cfg.colorIdx % INDICATOR_COLORS.size]
                    seriesList.forEachIndexed { si, series ->
                        val col = if (si == 0) baseCol else baseCol.copy(alpha = 0.55f)
                        var prev: Offset? = null
                        for (i in firstIdx until endIdx) {
                            val v = series.getOrNull(i)
                            if (v == null) { prev = null; continue }
                            val pt = Offset(g.xOf(i), g.yOf(v))
                            if (prev != null && pt.y in -50f..chartH + 50f)
                                drawLine(col, prev, pt, strokeWidth = 2f)
                            prev = pt
                        }
                    }
                    val lastV = seriesList.firstOrNull()?.lastOrNull { it != null }
                    if (lastV != null) {
                        drawText(measurer, "${cfg.label} ${fmtPrice(lastV)}", Offset(62.dp.toPx(), 8.dp.toPx()),
                            TextStyle(color = baseCol, fontSize = 10.sp, fontWeight = FontWeight.Bold))
                    }
                }
                // Arash Pattern: level line (blue bullish / red bearish) + arrow
                if (arashCfg != null) {
                    val showArrows = arashCfg.period == 1
                    for (sig in patternSignals) {
                        if (sig.confirmIdx < firstIdx - 2 || sig.levelIdx > endIdx) continue
                        val col = if (sig.bullish) Color.Blue else Color.Red
                        val y = g.yOf(sig.level)
                        val x1 = g.xOf(sig.levelIdx)
                        val x2 = g.xOf(sig.confirmIdx) + candleW
                        if (y in -20f..chartH + 20f && x2 > 0 && x1 < chartW) {
                            val a = Offset(max(0f, x1), y); val b2 = Offset(min(chartW, x2), y)
                            // soft neon glow under the level line
                            drawLine(col.copy(alpha = 0.10f), a, b2, strokeWidth = 11f)
                            drawLine(col.copy(alpha = 0.20f), a, b2, strokeWidth = 7f)
                            drawLine(col.copy(alpha = 0.40f), a, b2, strokeWidth = 4.5f)
                            drawLine(col, a, b2, strokeWidth = 2.6f)
                            drawLine(Color.White.copy(alpha = 0.55f), a, b2, strokeWidth = 1f)
                        }
                        if (showArrows && sig.confirmIdx in firstIdx until endIdx) {
                            val cx = g.xOf(sig.confirmIdx)
                            val ah = 14f; val aw = 9f
                            val path = Path()
                            if (sig.bullish) {
                                val tipY = g.yOf(bars[sig.confirmIdx].low) + 8f
                                path.moveTo(cx, tipY)
                                path.lineTo(cx - aw, tipY + ah)
                                path.lineTo(cx + aw, tipY + ah)
                            } else {
                                val tipY = g.yOf(bars[sig.confirmIdx].high) - 8f
                                path.moveTo(cx, tipY)
                                path.lineTo(cx - aw, tipY - ah)
                                path.lineTo(cx + aw, tipY - ah)
                            }
                            path.close()
                            drawPath(path, col)
                        }
                    }
                    drawText(measurer, "Arash Pattern", Offset(62.dp.toPx(), 40.dp.toPx()),
                        TextStyle(color = Color.Blue, fontSize = 10.sp, fontWeight = FontWeight.Bold))
                }
                // Drawings (+ live preview / pending point)
                for (d in drawings + listOfNotNull(preview)) {
                    drawDrawing(d, g, bars, chartW, measurer, d.id == selectedId)
                }
                pending?.let { (t, p) ->
                    val c = Offset(g.xOfTime(t, bars), g.yOf(p))
                    drawCircle(Color.White, radius = 9f, center = c)
                    drawCircle(DRAW_COLORS[drawColorIdx], radius = 6f, center = c)
                }
                // Selection handles
                selected?.let { d ->
                    for (h in handlesOf(d)) {
                        drawCircle(Color.White, radius = 11f, center = h)
                        drawCircle(d.color, radius = 11f, center = h, style = Stroke(width = 3f))
                        drawCircle(d.color, radius = 4f, center = h)
                    }
                }
                // Last price line
                val last = bars.last()
                val ly = g.yOf(last.close)
                if (ly in 0f..chartH) {
                    val col = if (last.close >= last.open) colors.up else colors.down
                    // neon glow: layered translucent strokes, bright core —
                    // the line lifts off the candles like it is flying up
                    val dash = PathEffect.dashPathEffect(floatArrayOf(7f, 6f))
                    drawLine(col.copy(alpha = 0.08f), Offset(0f, ly), Offset(chartW, ly),
                        strokeWidth = 12f, pathEffect = dash)
                    drawLine(col.copy(alpha = 0.16f), Offset(0f, ly), Offset(chartW, ly),
                        strokeWidth = 8f, pathEffect = dash)
                    drawLine(col.copy(alpha = 0.35f), Offset(0f, ly), Offset(chartW, ly),
                        strokeWidth = 4.5f, pathEffect = dash)
                    drawLine(col, Offset(0f, ly), Offset(chartW, ly), strokeWidth = 2f,
                        pathEffect = dash)
                    drawLine(Color.White.copy(alpha = 0.65f), Offset(0f, ly), Offset(chartW, ly),
                        strokeWidth = 0.9f, pathEffect = dash)
                    drawAxisLabel(measurer, fmtPrice(last.close), chartW, ly, col, Color.White, bold = true)
                }
                // Oscillator sub-windows (RSI / MACD)
                var oscTop = chartH
                for ((cfg, seriesList) in oscillators) {
                    val panelH = oscH / max(1, oscillators.size)
                    drawLine(pal.grid, Offset(0f, oscTop), Offset(chartW, oscTop), strokeWidth = 1f)
                    val baseCol = INDICATOR_COLORS[cfg.colorIdx % INDICATOR_COLORS.size]
                    val (vLo, vHi) = if (cfg.type == IndType.RSI) 0.0 to 100.0 else {
                        var mn = 0.0; var mx = 0.0
                        for (s in seriesList) for (i in firstIdx until endIdx) {
                            val v = s.getOrNull(i) ?: continue
                            if (v < mn) mn = v; if (v > mx) mx = v
                        }
                        if (mx == mn) { mx += 1; mn -= 1 }
                        mn to mx
                    }
                    fun oy(v: Double): Float =
                        (oscTop + panelH - (v - vLo) / (vHi - vLo) * panelH).toFloat()
                    if (cfg.type == IndType.RSI) {
                        for (lvl in listOf(30.0, 70.0)) {
                            drawLine(pal.grid, Offset(0f, oy(lvl)), Offset(chartW, oy(lvl)), 1f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f)))
                            drawAxisLabel(measurer, lvl.toInt().toString(), chartW, oy(lvl), null, pal.muted)
                        }
                    } else {
                        drawLine(pal.grid, Offset(0f, oy(0.0)), Offset(chartW, oy(0.0)), 1f)
                    }
                    // MACD histogram bars
                    if (cfg.type == IndType.MACD && seriesList.size >= 3) {
                        val hist = seriesList[2]
                        for (i in firstIdx until endIdx) {
                            val v = hist.getOrNull(i) ?: continue
                            val cx = g.xOf(i)
                            drawLine(if (v >= 0) colors.up else colors.down,
                                Offset(cx, oy(0.0)), Offset(cx, oy(v)),
                                strokeWidth = max(1f, candleW * 0.5f))
                        }
                    }
                    seriesList.take(2).forEachIndexed { si, series ->
                        val col = if (si == 0) baseCol else Color(0xFFFF6D00)
                        var prev: Offset? = null
                        for (i in firstIdx until endIdx) {
                            val v = series.getOrNull(i)
                            if (v == null) { prev = null; continue }
                            val pt = Offset(g.xOf(i), oy(v))
                            if (prev != null) drawLine(col, prev, pt, strokeWidth = 2f)
                            prev = pt
                        }
                    }
                    val lastV = seriesList.firstOrNull()?.lastOrNull { it != null }
                    drawText(measurer,
                        cfg.label + if (lastV != null) "  ${"%.2f".format(lastV)}" else "",
                        Offset(10f, oscTop + 6f),
                        TextStyle(color = baseCol, fontSize = 10.sp, fontWeight = FontWeight.Bold))
                    oscTop += panelH
                }
                // Time labels (bottom axis, inside the frame, spacing by zoom)
                val axisTop = chartH + oscH
                val fmt = when {
                    tf == Timeframe.W1 || tf == Timeframe.MN -> DateTimeFormatter.ofPattern("MMM yy")
                    tf == Timeframe.D1 -> DateTimeFormatter.ofPattern("dd MMM")
                    candleW < 3.5f -> DateTimeFormatter.ofPattern("dd MMM")
                    candleW < 6f -> DateTimeFormatter.ofPattern("dd HH:mm")
                    else -> DateTimeFormatter.ofPattern("HH:mm")
                }
                // Labels never overlap at any zoom: spacing is based on the
                // measured label width (in px, density-aware), and any label
                // that would touch the previous one is skipped.
                val sampleW = measurer.measure("00:00", labelStyle).size.width
                val minGapPx = sampleW + 16.dp.toPx()
                val labelEvery = max(1, ceil(minGapPx / candleW).toInt())
                var lastLabelRight = -1e9f
                for (i in firstIdx until endIdx) {
                    if (i % labelEvery != 0) continue
                    val cx = g.xOf(i)
                    if (cx < -20 || cx > chartW + 20) continue
                    val txt = Instant.ofEpochMilli(bars[i].time).atZone(zone).format(fmt)
                    val w = measurer.measure(txt, labelStyle).size.width
                    val lx = (cx - w / 2f).coerceIn(4.dp.toPx(), max(4.dp.toPx(), widthPx - w - 4.dp.toPx()))
                    if (lx < lastLabelRight + 8.dp.toPx()) continue
                    lastLabelRight = lx + w
                    drawLine(pal.grid, Offset(cx, axisTop), Offset(cx, axisTop + 5f), strokeWidth = 1f)
                    drawText(measurer, txt, Offset(lx, axisTop + 3.dp.toPx()), labelStyle)
                }
                drawLine(pal.grid, Offset(0f, axisTop + timeH), Offset(widthPx, axisTop + timeH), strokeWidth = 1f)
                // Crosshair (free in both directions)
                crosshair?.let { ch ->
                    if (ch.x <= chartW && ch.y <= chartH) {
                        drawLine(pal.muted, Offset(ch.x, 0f), Offset(ch.x, axisTop), 1f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f)))
                        drawLine(pal.muted, Offset(0f, ch.y), Offset(chartW, ch.y), 1f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f)))
                        drawAxisLabel(measurer, fmtPrice(g.priceAt(ch.y)), chartW, ch.y,
                            pal.panel2, pal.text, bold = true)
                        // Crosshair sits on a candle centre: chip shows that candle's time,
                        // fully inside the chart with a clear gap above the time axis.
                        val idx = kotlin.math.round(g.indexFloatAt(ch.x)).toInt()
                            .coerceIn(0, bars.size - 1)
                        val b = bars[idx]
                        val tTxt = Instant.ofEpochMilli(b.time).atZone(zone)
                            .format(DateTimeFormatter.ofPattern("EEE dd MMM HH:mm"))
                        val chipStyle = TextStyle(color = Color.White, fontSize = 11.sp,
                            fontWeight = FontWeight.Bold)
                        val tm = measurer.measure(tTxt, chipStyle)
                        val chipW = tm.size.width + 20.dp.toPx()
                        val chipH = tm.size.height + 10.dp.toPx()
                        val tx = (ch.x - chipW / 2f).coerceIn(4.dp.toPx(),
                            max(4.dp.toPx(), chartW - chipW - 4.dp.toPx()))
                        val chipTop = axisTop - chipH - 10.dp.toPx()
                        drawRoundRect(pal.accent, Offset(tx, chipTop), Size(chipW, chipH),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx(), 8.dp.toPx()))
                        drawText(measurer, tTxt,
                            Offset(tx + (chipW - tm.size.width) / 2f,
                                chipTop + (chipH - tm.size.height) / 2f), chipStyle)
                        // OHLC info box: clear of the pencil button, solid background
                        val info = "O ${fmtPrice(b.open)}  H ${fmtPrice(b.high)}  L ${fmtPrice(b.low)}  C ${fmtPrice(b.close)}"
                        val infoStyle = TextStyle(color = pal.text, fontSize = 11.sp)
                        val im = measurer.measure(info, infoStyle)
                        val boxX = 62.dp.toPx()
                        val boxW = min(im.size.width + 16.dp.toPx(), chartW - boxX - 4.dp.toPx())
                        val boxH = im.size.height + 8.dp.toPx()
                        drawRoundRect(pal.panel2, Offset(boxX, 8.dp.toPx()), Size(boxW, boxH),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx(), 6.dp.toPx()))
                        drawText(measurer, info,
                            Offset(boxX + 8.dp.toPx(), 8.dp.toPx() + (boxH - im.size.height) / 2f),
                            infoStyle)
                    }
                }
            }
          } // end chart gesture layer — overlays below are siblings on top of it

            // Drawing toolbox (collapsible, minimal icons, top-left inside the frame)
            Column(Modifier.align(Alignment.TopStart).padding(8.dp)) {
                Box(Modifier.size(46.dp).clip(CircleShape)
                    .background(if (showTools || tool != Tool.NONE) pal.accent else pal.panel2)
                    .border(1.dp, pal.grid, CircleShape)
                    .clickable { showTools = !showTools },
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Edit, contentDescription = "Drawing tools",
                        tint = if (showTools || tool != Tool.NONE) Color.White else pal.text,
                        modifier = Modifier.size(21.dp))
                }
                if (showTools) {
                    Spacer(Modifier.height(6.dp))
                    Column(Modifier.clip(RoundedCornerShape(12.dp)).background(pal.panel2)
                        .border(1.dp, pal.grid, RoundedCornerShape(12.dp)).padding(4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        ToolIconButton(Tool.NONE, tool == Tool.NONE, pal) {
                            onToolChange(Tool.NONE); pending = null; preview = null; showTools = false
                        }
                        ToolIconButton(Tool.TREND, tool == Tool.TREND, pal) { onToolChange(Tool.TREND); showTools = false }
                        ToolIconButton(Tool.HLINE, tool == Tool.HLINE, pal) { onToolChange(Tool.HLINE); showTools = false }
                        ToolIconButton(Tool.VLINE, tool == Tool.VLINE, pal) { onToolChange(Tool.VLINE); showTools = false }
                        ToolIconButton(Tool.RECT, tool == Tool.RECT, pal) { onToolChange(Tool.RECT); showTools = false }
                        ToolIconButton(Tool.FIB, tool == Tool.FIB, pal) { onToolChange(Tool.FIB); showTools = false }
                        ToolIconButton(Tool.MARKER, tool == Tool.MARKER, pal) { onToolChange(Tool.MARKER); showTools = false }
                        ToolIconButton(Tool.CHANNEL, tool == Tool.CHANNEL, pal) { onToolChange(Tool.CHANNEL); showTools = false }
                        // Magnet toggle
                        Box(Modifier.size(40.dp).clip(RoundedCornerShape(9.dp))
                            .background(if (magnet) pal.accent else pal.panel)
                            .border(1.dp, if (magnet) pal.accent else pal.grid, RoundedCornerShape(9.dp))
                            .clickable { magnet = !magnet },
                            contentAlignment = Alignment.Center) {
                            MagnetIcon(if (magnet) Color.White else pal.muted, magnet)
                        }
                        Box(Modifier.size(40.dp).clip(RoundedCornerShape(9.dp))
                            .clickable {
                                if (drawings.isNotEmpty()) {
                                    onDrawingsChange(drawings.dropLast(1)); selectedId = null
                                }
                            }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Undo, "Undo drawing", tint = pal.text,
                                modifier = Modifier.size(19.dp))
                        }
                        Box(Modifier.size(40.dp).clip(RoundedCornerShape(9.dp))
                            .clickable { onDrawingsChange(emptyList()); selectedId = null; editOpen = false },
                            contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Delete, "Clear drawings", tint = pal.text,
                                modifier = Modifier.size(19.dp))
                        }
                    }
                }
            }

            // Hint while a draw tool is armed (tap chip to cancel)
            if (tool != Tool.NONE) {
                val hint = when (tool) {
                    Tool.HLINE -> "Tap on the chart to place the line  ✕"
                    Tool.VLINE -> "Tap on the chart to place the line  ✕"
                    Tool.MARKER -> "Tap on the chart to place the marker  ✕"
                    else -> "Drag on the chart to draw  ✕"
                }
                Box(Modifier.align(Alignment.TopCenter).padding(top = 10.dp)
                    .clip(RoundedCornerShape(50)).background(pal.accent)
                    .clickable { onToolChange(Tool.NONE); pending = null; preview = null }
                    .padding(horizontal = 14.dp, vertical = 7.dp)) {
                    Text(hint, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            // Edit menu for the selected drawing
            if (editOpen && selected != null) {
                val d = selected
                Row(Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = 38.dp, start = 6.dp, end = 6.dp)
                    .horizontalScroll(rememberScrollState())
                    .clip(RoundedCornerShape(14.dp)).background(pal.panel2)
                    .border(1.dp, pal.grid, RoundedCornerShape(14.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DRAW_COLORS.forEachIndexed { i, c ->
                        Box(Modifier.size(24.dp).clip(CircleShape).background(c)
                            .border(if (i == d.colorIdx) 2.dp else 1.dp,
                                if (i == d.colorIdx) pal.accent else pal.grid, CircleShape)
                            .clickable {
                                drawColorIdx = i
                                updateDrawing(d.copy(colorIdx = i))
                            })
                    }
                    EditIconButton(pal, "width", d.width) {
                        val next = when {
                            d.width < 2f -> 2.5f; d.width < 3.5f -> 4f; else -> 1.5f
                        }
                        updateDrawing(d.copy(width = next))
                    }
                    if (d.type == Tool.RECT || d.type == Tool.FIB || d.type == Tool.CHANNEL) {
                        EditIconButton(pal, "fill", if (d.fillAlpha > 0f) 1f else 0f) {
                            val next = when {
                                d.fillAlpha < 0.05f -> 0.15f
                                d.fillAlpha < 0.25f -> 0.35f
                                else -> 0f
                            }
                            updateDrawing(d.copy(fillAlpha = next))
                        }
                    }
                    EditIconButton(pal, "style", if (d.dashed) 1f else 0f) {
                        updateDrawing(d.copy(dashed = !d.dashed))
                    }
                    if (d.type == Tool.FIB) {
                        EditIconButton(pal, "extend", if (d.extendRight) 1f else 0f) {
                            updateDrawing(d.copy(extendRight = !d.extendRight))
                        }
                    }
                    if (d.type == Tool.MARKER) {
                        EditIconButton(pal, "size", d.size) {
                            val next = when {
                                d.size < 1.2f -> 1.6f; d.size < 1.8f -> 2.2f; else -> 0.8f
                            }
                            updateDrawing(d.copy(size = next))
                        }
                    }
                    IconButton(onClick = {
                        onDrawingsChange(drawings.filter { it.id != d.id })
                        selectedId = null; editOpen = false
                    }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Filled.Delete, "Delete drawing", tint = Color(0xFFEF5350),
                            modifier = Modifier.size(19.dp))
                    }
                    IconButton(onClick = { editOpen = false; selectedId = null },
                        modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Filled.Check, "Done", tint = pal.accent,
                            modifier = Modifier.size(19.dp))
                    }
                }
            }

        }
    }
}

/** Icon buttons for the drawing edit menu (thickness / style / fill / extend / size). */
@Composable
fun EditIconButton(pal: Palette, kind: String, value: Float, onClick: () -> Unit) {
    val active = when (kind) {
        "fill", "style", "extend" -> value > 0f
        else -> false
    }
    val col = if (active) Color.White else pal.text
    Box(Modifier.size(36.dp).clip(RoundedCornerShape(9.dp))
        .background(if (active) pal.accent else pal.panel)
        .border(1.dp, if (active) pal.accent else pal.grid, RoundedCornerShape(9.dp))
        .clickable { onClick() }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(24.dp)) {
            val w = size.width; val h = size.height
            when (kind) {
                "width" -> { // three lines, current thickness highlighted
                    val widths = listOf(1.5f, 2.5f, 4f)
                    widths.forEachIndexed { i, lw ->
                        val y = h * (0.26f + i * 0.24f)
                        drawLine(if (lw == value) pal.accent else col.copy(alpha = 0.45f),
                            Offset(w * 0.12f, y), Offset(w * 0.88f, y), strokeWidth = lw + 1f)
                    }
                }
                "style" -> { // solid preview on top, dashed below; active one highlighted
                    drawLine(if (value == 0f) pal.accent else col.copy(alpha = 0.45f),
                        Offset(w * 0.10f, h * 0.34f), Offset(w * 0.90f, h * 0.34f), strokeWidth = 3f)
                    drawLine(if (value > 0f) Color.White else col.copy(alpha = 0.45f),
                        Offset(w * 0.10f, h * 0.68f), Offset(w * 0.90f, h * 0.68f), strokeWidth = 3f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 5f)))
                }
                "fill" -> { // rectangle, half filled
                    drawRect(col.copy(alpha = 0.55f), Offset(w * 0.16f, h * 0.26f),
                        Size(w * 0.34f, h * 0.48f))
                    drawRect(col, Offset(w * 0.16f, h * 0.26f), Size(w * 0.68f, h * 0.48f),
                        style = Stroke(width = 2.4f))
                }
                "extend" -> { // level line extending right with arrow
                    drawLine(col, Offset(w * 0.08f, h * 0.38f), Offset(w * 0.62f, h * 0.38f), 2.6f)
                    drawLine(col, Offset(w * 0.08f, h * 0.66f), Offset(w * 0.86f, h * 0.66f), 2.6f)
                    val p = Path().apply {
                        moveTo(w * 0.86f, h * 0.66f); lineTo(w * 0.70f, h * 0.54f)
                        lineTo(w * 0.70f, h * 0.78f); close()
                    }
                    drawPath(p, col)
                }
                "size" -> { // small and big marker triangles
                    val small = Path().apply {
                        moveTo(w * 0.28f, h * 0.72f); lineTo(w * 0.16f, h * 0.44f)
                        lineTo(w * 0.40f, h * 0.44f); close()
                    }
                    drawPath(small, col.copy(alpha = 0.55f))
                    val big = Path().apply {
                        moveTo(w * 0.68f, h * 0.86f); lineTo(w * 0.46f, h * 0.30f)
                        lineTo(w * 0.90f, h * 0.30f); close()
                    }
                    drawPath(big, col)
                }
            }
        }
    }
}

/** Minimal line icons for the drawing tools (no text labels). */
@Composable
fun ToolIconButton(tool: Tool, selected: Boolean, pal: Palette, onClick: () -> Unit) {
    val col = if (selected) Color.White else pal.text
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(9.dp))
        .background(if (selected) pal.accent else Color.Transparent)
        .clickable { onClick() }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(22.dp)) {
            val w = size.width; val h = size.height
            val sw = 2.2f
            when (tool) {
                Tool.NONE -> { // cursor arrow
                    val p = Path().apply {
                        moveTo(w * 0.28f, h * 0.12f); lineTo(w * 0.28f, h * 0.78f)
                        lineTo(w * 0.48f, h * 0.60f); lineTo(w * 0.62f, h * 0.88f)
                        lineTo(w * 0.74f, h * 0.80f); lineTo(w * 0.60f, h * 0.54f)
                        lineTo(w * 0.82f, h * 0.54f); close()
                    }
                    drawPath(p, col)
                }
                Tool.TREND -> {
                    drawLine(col, Offset(w * 0.15f, h * 0.85f), Offset(w * 0.85f, h * 0.15f), sw)
                    drawCircle(col, 3.2f, Offset(w * 0.15f, h * 0.85f))
                    drawCircle(col, 3.2f, Offset(w * 0.85f, h * 0.15f))
                }
                Tool.HLINE -> {
                    drawLine(col, Offset(w * 0.08f, h * 0.5f), Offset(w * 0.92f, h * 0.5f), sw)
                    drawCircle(col, 3.2f, Offset(w * 0.5f, h * 0.5f))
                }
                Tool.VLINE -> {
                    drawLine(col, Offset(w * 0.5f, h * 0.08f), Offset(w * 0.5f, h * 0.92f), sw)
                    drawCircle(col, 3.2f, Offset(w * 0.5f, h * 0.5f))
                }
                Tool.RECT -> drawRect(col, Offset(w * 0.14f, h * 0.24f),
                    Size(w * 0.72f, h * 0.52f), style = Stroke(sw))
                Tool.FIB -> {
                    // level lines with the diagonal and endpoint dots
                    val levels = listOf(0.12f, 0.36f, 0.5f, 0.64f, 0.88f)
                    for ((i, f) in levels.withIndex()) {
                        drawLine(col, Offset(w * 0.10f, h * f), Offset(w * 0.90f, h * f),
                            if (i == 0 || i == levels.size - 1) sw else 1.5f)
                    }
                    drawLine(col, Offset(w * 0.18f, h * 0.88f), Offset(w * 0.82f, h * 0.12f), 1.6f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 3f)))
                    drawCircle(col, 3.4f, Offset(w * 0.18f, h * 0.88f))
                    drawCircle(col, 3.4f, Offset(w * 0.82f, h * 0.12f))
                }
                Tool.CHANNEL -> {
                    drawLine(col, Offset(w * 0.12f, h * 0.78f), Offset(w * 0.88f, h * 0.38f), sw)
                    drawLine(col, Offset(w * 0.12f, h * 0.52f), Offset(w * 0.88f, h * 0.12f), sw)
                    drawCircle(col, 3f, Offset(w * 0.12f, h * 0.78f))
                    drawCircle(col, 3f, Offset(w * 0.88f, h * 0.38f))
                    drawCircle(col, 3f, Offset(w * 0.5f, h * 0.32f))
                }
                Tool.MARKER -> {
                    val p = Path().apply {
                        moveTo(w * 0.5f, h * 0.88f); lineTo(w * 0.22f, h * 0.42f)
                        lineTo(w * 0.78f, h * 0.42f); close()
                    }
                    drawPath(p, col)
                    drawCircle(col, 3f, Offset(w * 0.5f, h * 0.24f))
                }
            }
        }
    }
}

@Composable
fun MagnetIcon(col: Color, on: Boolean) {
    Canvas(Modifier.size(22.dp)) {
        val w = size.width; val h = size.height
        // horseshoe magnet: two legs, curved base, pole caps
        val p = Path().apply {
            moveTo(w * 0.30f, h * 0.10f)
            lineTo(w * 0.30f, h * 0.55f)
            arcTo(androidx.compose.ui.geometry.Rect(w * 0.30f, h * 0.35f, w * 0.70f, h * 0.88f),
                180f, -180f, false)
            lineTo(w * 0.70f, h * 0.10f)
        }
        drawPath(p, col, style = Stroke(width = 4.2f))
        // pole caps
        drawRect(col, Offset(w * 0.30f - 3.4f, h * 0.06f), Size(6.8f, 5f))
        drawRect(col, Offset(w * 0.70f - 3.4f, h * 0.06f), Size(6.8f, 5f))
        if (!on) {
            // slash = magnet off
            drawLine(col, Offset(w * 0.12f, h * 0.88f), Offset(w * 0.88f, h * 0.12f), 2.6f)
        }
    }
}

/** Price-axis label: right-aligned inside the axis strip, never clipped. */
fun androidx.compose.ui.graphics.drawscope.DrawScope.drawAxisLabel(
    measurer: androidx.compose.ui.text.TextMeasurer, text: String,
    chartW: Float, y: Float, bg: Color?, fg: Color, bold: Boolean = false
) {
    val style = TextStyle(color = fg, fontSize = 10.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
    val m = measurer.measure(text, style)
    val h = max(m.size.height.toFloat() + 4.dp.toPx(), 18.dp.toPx())
    val top = (y - h / 2f).coerceIn(0f, max(0f, size.height - h))
    if (bg != null) drawRect(bg, Offset(chartW, top), Size(size.width - chartW, h))
    drawText(measurer, text,
        Offset(size.width - 6.dp.toPx() - m.size.width, top + (h - m.size.height) / 2f), style)
}

fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDrawing(
    d: Drawing, g: Geom, bars: List<Bar>, chartW: Float,
    measurer: androidx.compose.ui.text.TextMeasurer, isSelected: Boolean
) {
    val x1 = g.xOfTime(d.t1, bars); val y1 = g.yOf(d.p1)
    val x2 = g.xOfTime(d.t2, bars); val y2 = g.yOf(d.p2)
    val col = d.color
    val axisW = size.width - chartW
    val dash = if (d.dashed) PathEffect.dashPathEffect(floatArrayOf(9f, 7f)) else null
    when (d.type) {
        Tool.TREND -> drawLine(col, Offset(x1, y1), Offset(x2, y2), strokeWidth = d.width, pathEffect = dash)
        Tool.HLINE -> {
            drawLine(col, Offset(0f, y1), Offset(chartW, y1), strokeWidth = d.width,
                pathEffect = dash)
            drawAxisLabel(measurer, fmtPrice(d.p1), chartW, y1, col, Color.White, bold = true)
        }
        Tool.VLINE -> {
            drawLine(col, Offset(x1, 0f), Offset(x1, g.chartH), strokeWidth = d.width,
                pathEffect = dash)
        }
        Tool.RECT -> {
            val tl = Offset(min(x1, x2), min(y1, y2))
            val sz = Size(abs(x2 - x1), abs(y2 - y1))
            if (d.fillAlpha > 0f) drawRect(col.copy(alpha = d.fillAlpha), tl, sz)
            drawRect(col, tl, sz, style = Stroke(width = d.width, pathEffect = dash))
        }
        Tool.MARKER -> {
            val s = d.size
            val path = Path().apply {
                moveTo(x1, y1 - 4f * s); lineTo(x1 - 9f * s, y1 - 20f * s)
                lineTo(x1 + 9f * s, y1 - 20f * s); close()
            }
            drawPath(path, col)
            drawCircle(col, radius = 3.5f * s, center = Offset(x1, y1 - 27f * s))
        }
        Tool.FIB -> {
            val left = min(x1, x2)
            val right = if (d.extendRight) chartW else max(x1, x2)
            // fill bands between levels
            if (d.fillAlpha > 0f) {
                for (i in 0 until FIB_LEVELS.size - 1) {
                    val ya = g.yOf(d.p1 + (d.p2 - d.p1) * FIB_LEVELS[i])
                    val yb = g.yOf(d.p1 + (d.p2 - d.p1) * FIB_LEVELS[i + 1])
                    drawRect(col.copy(alpha = d.fillAlpha * (0.5f + i * 0.12f)),
                        Offset(left, min(ya, yb)), Size(max(0f, right - left), abs(yb - ya)))
                }
            }
            drawLine(col.copy(alpha = 0.6f), Offset(x1, y1), Offset(x2, y2), 1.5f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f)))
            for (lv in FIB_LEVELS) {
                val price = d.p1 + (d.p2 - d.p1) * lv
                val yy = g.yOf(price)
                drawLine(col, Offset(left, yy), Offset(right, yy),
                    strokeWidth = if (lv == 0.5 || lv == 0.618) d.width else 1.4f,
                    pathEffect = dash)
                val label = "${(lv * 100).let { if (it % 1.0 == 0.0) it.toInt().toString() else "%.1f".format(it) }}  ${fmtPrice(price)}"
                drawText(measurer, label, Offset(left + 6f, yy - 16f),
                    TextStyle(color = col, fontSize = 10.sp, fontWeight = FontWeight.Bold))
            }
        }
        Tool.CHANNEL -> {
            val dp = channelOffset(d)
            val ay1 = g.yOf(d.p1 + dp); val ay2 = g.yOf(d.p2 + dp)
            if (d.fillAlpha > 0f) {
                val fill = Path().apply {
                    moveTo(x1, y1); lineTo(x2, y2); lineTo(x2, ay2); lineTo(x1, ay1); close()
                }
                drawPath(fill, col.copy(alpha = d.fillAlpha))
            }
            drawLine(col, Offset(x1, y1), Offset(x2, y2), strokeWidth = d.width, pathEffect = dash)
            drawLine(col, Offset(x1, ay1), Offset(x2, ay2), strokeWidth = d.width, pathEffect = dash)
            drawLine(col.copy(alpha = 0.45f), Offset(x1, (y1 + ay1) / 2), Offset(x2, (y2 + ay2) / 2),
                strokeWidth = 1.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f)))
        }
        Tool.NONE -> {}
    }
    if (isSelected && d.type != Tool.HLINE && d.type != Tool.VLINE) {
        // subtle highlight of the selected shape's bounds
        val tl = Offset(min(x1, x2) - 6f, min(y1, y2) - 6f)
        drawRect(col.copy(alpha = 0.5f), tl,
            Size(abs(x2 - x1) + 12f, abs(y2 - y1) + 12f),
            style = Stroke(width = 1.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))))
    }
}

/** Price offset of a channel's parallel line from its main line. */
fun channelOffset(d: Drawing): Double {
    if (d.t2 == d.t1) return d.p3 - d.p1
    val frac = (d.t3 - d.t1).toDouble() / (d.t2 - d.t1).toDouble()
    return d.p3 - (d.p1 + (d.p2 - d.p1) * frac)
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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = pal.panel, sheetState = sheetState) {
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
fun WatchlistSheet(pal: Palette, list: List<String>, current: String,
                   dataSource: String, customUrl: String, apiKey: String, onDismiss: () -> Unit,
                   onPick: (String) -> Unit, onRemove: (String) -> Unit, onAdd: () -> Unit) {
    var prices by remember { mutableStateOf<Map<String, Pair<Double, Double>>>(emptyMap()) }
    LaunchedEffect(list) {
        val m = mutableMapOf<String, Pair<Double, Double>>()
        for (s in list) {
            try {
                val b = fetchBars(dataSource, customUrl, apiKey, s, Timeframe.H1)
                if (b.size >= 2) m[s] = b.last().close to (b.last().close - b[b.size - 2].close) / b[b.size - 2].close * 100
            } catch (_: Exception) { }
        }
        prices = m
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = pal.panel, sheetState = sheetState) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)
            .navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Watchlist", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = pal.text, modifier = Modifier.weight(1f))
                IconButton(onClick = onAdd) { Icon(Icons.Filled.Add, "Add", tint = pal.accent) }
            }
            if (list.isEmpty()) {
                Text("Watchlist is empty — tap + or the star on a chart to add symbols.",
                    color = pal.muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 16.dp))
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
                  dataSource: String, apiKey: String, customUrl: String, onDismiss: () -> Unit,
                  onDark: (Boolean) -> Unit, onLog: (Boolean) -> Unit, onColors: (Int) -> Unit,
                  onSource: (String) -> Unit, onApiKey: (String) -> Unit,
                  onCustomUrl: (String) -> Unit) {
    var colorsOpen by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = pal.panel, sheetState = sheetState) {
        // Fixed height + fully-expanded sheet: content changes never make it jump
        Column(Modifier.fillMaxWidth().height(620.dp).verticalScroll(scrollState)
            .padding(horizontal = 16.dp).padding(bottom = 28.dp).navigationBarsPadding()) {
            Text("Settings", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = pal.text)
            Spacer(Modifier.height(16.dp))
            Text("Theme", color = pal.muted, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            Segmented(pal, listOf(false to "Light", true to "Dark"), dark, onDark)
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
            // Data source: three modes — Biquote / Yahoo / Custom
            Text("Data source", color = pal.muted, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DATA_SOURCES.forEach { src ->
                    Box(Modifier.clip(RoundedCornerShape(8.dp))
                        .background(if (dataSource == src) pal.accent else pal.panel2)
                        .clickable { onSource(src) }
                        .padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text(src, color = if (dataSource == src) Color.White else pal.muted)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            when (dataSource) {
                "Yahoo" -> { /* no fields */ }
                "Custom" -> {
                    Text("Your own server. Chartist requests " +
                        "{address}/{symbol}/ohlc?interval=1h&limit=500&apikey=KEY and expects " +
                        "biquote-like JSON: {\"bars\":[{\"openTime\":\"...\",\"open\":0,\"high\":0,\"low\":0,\"close\":0}]}",
                        color = pal.muted, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(customUrl, onCustomUrl,
                        label = { Text("Address (base URL)", color = pal.muted) },
                        placeholder = { Text("https://example.com/api", color = pal.muted) },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = pal.text,
                            unfocusedTextColor = pal.text, focusedBorderColor = pal.accent,
                            unfocusedBorderColor = pal.grid))
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(apiKey, onApiKey, label = { Text("API key", color = pal.muted) },
                        placeholder = { Text("Paste API key (stored on this device)", color = pal.muted) },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = pal.text,
                            unfocusedTextColor = pal.text, focusedBorderColor = pal.accent,
                            unfocusedBorderColor = pal.grid))
                }
                else -> { /* Biquote: no fields */ }
            }
            Spacer(Modifier.height(16.dp))
            Text("Drag with one finger to pan in any direction · pinch to zoom time · drag or pinch the price axis to scale price · long-press for crosshair, then drag it · tap a drawing to edit it, drag its handles to reshape · tap empty chart to close menus",
                color = pal.muted, fontSize = 12.sp)
            Spacer(Modifier.height(28.dp))
            HorizontalDivider(color = pal.grid)
            Spacer(Modifier.height(12.dp))
            Text("Chartist v$APP_VERSION", color = pal.text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Text("by Arash", color = pal.muted, fontSize = 12.sp)
        }
    }
}
