package com.example.adapters

import android.util.Log
import com.example.core.Candle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "LocalBridgeServer"
const val LOCAL_BRIDGE_PORT = 8787
private const val MAX_BODY_BYTES = 4096

data class BridgeSymbolData(
    val normalizedSymbol: String,
    val rawSymbol: String,
    val price: Double,
    val lastTickMs: Long,
    val tickCount: Long,
    val candles1m: List<Candle>,
    val candles5m: List<Candle>,
)

data class LocalBridgeSnapshot(
    val running: Boolean = false,
    val port: Int = LOCAL_BRIDGE_PORT,
    val activeSymbol: String = "",
    val activePrice: Double = 0.0,
    val lastTickMs: Long = 0L,
    val totalTicks: Long = 0L,
    val candles1mCount: Int = 0,
    val candles5mCount: Int = 0,
    val trackedSymbols: List<String> = emptyList(),
    val lastError: String? = null,
)

class LocalBridgeServer {

    private val running = AtomicBoolean(false)
    private val totalTicks = AtomicLong(0L)
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private val clientPool = Executors.newCachedThreadPool()

    @Volatile
    private var authToken: String = ""

    @Volatile
    private var activeRawSymbol: String = ""

    @Volatile
    private var activeNormalizedSymbol: String = ""

    private val symbolStates = ConcurrentHashMap<String, MutableSymbolBucket>()

    private val _snapshot = MutableStateFlow(LocalBridgeSnapshot())
    val snapshot: StateFlow<LocalBridgeSnapshot> = _snapshot.asStateFlow()

    fun start(token: String) {
        authToken = token.trim()
        if (running.get()) {
            emitSnapshot()
            return
        }
        try {
            val socket = ServerSocket(LOCAL_BRIDGE_PORT, 16, InetAddress.getByName("127.0.0.1"))
            socket.reuseAddress = true
            serverSocket = socket
            running.set(true)
            _snapshot.value = _snapshot.value.copy(running = true, lastError = null)

            acceptThread = Thread({
                Log.i(TAG, "Local bridge started on 127.0.0.1:$LOCAL_BRIDGE_PORT")
                while (running.get()) {
                    try {
                        val client = socket.accept()
                        client.soTimeout = 4000
                        clientPool.execute { handleClient(client) }
                    } catch (e: Exception) {
                        if (running.get()) {
                            Log.w(TAG, "Accept error: ${e.message}")
                        }
                    }
                }
            }, "SignalPulse-LocalBridge").apply {
                isDaemon = true
                start()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start local bridge", e)
            running.set(false)
            _snapshot.value = _snapshot.value.copy(
                running = false,
                lastError = "ব্রিজ চালু করা যায়নি: ${e.localizedMessage ?: "Port busy"}",
            )
        }
    }

    fun stop() {
        running.set(false)
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        _snapshot.value = _snapshot.value.copy(running = false)
    }

    fun updateToken(token: String) {
        authToken = token.trim()
    }

    fun getDataForMarket(marketSymbol: String): BridgeSymbolData? {
        val targetNorm = normalizeSymbol(marketSymbol)
        // Exact match first, then prefix match (e.g. EURUSD matches EURUSDOTC)
        val bucket = symbolStates[targetNorm]
            ?: symbolStates.entries.firstOrNull { (k, _) ->
                k.startsWith(targetNorm.replace("OTC", "")) ||
                    targetNorm.startsWith(k.replace("OTC", ""))
            }?.value
            ?: if (activeNormalizedSymbol.isNotEmpty()) symbolStates[activeNormalizedSymbol] else null
        return bucket?.toSnapshot()
    }

    fun getActiveData(): BridgeSymbolData? {
        val key = activeNormalizedSymbol
        return if (key.isNotEmpty()) symbolStates[key]?.toSnapshot() else null
    }

    private fun handleClient(socket: Socket) {
        socket.use { sock ->
            try {
                val input = BufferedInputStream(sock.getInputStream())
                val output = sock.getOutputStream()

                val requestLine = readLine(input) ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val method = parts[0].uppercase()
                val rawPath = parts[1]
                val path = rawPath.substringBefore("?")
                val query = rawPath.substringAfter("?", "")

                val headers = mutableMapOf<String, String>()
                while (true) {
                    val line = readLine(input) ?: break
                    if (line.isEmpty()) break
                    val idx = line.indexOf(':')
                    if (idx > 0) {
                        headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                    }
                }

                if (method == "OPTIONS") {
                    writeResponse(output, 204, "No Content", "")
                    return
                }

                val queryToken = query.split("&")
                    .firstOrNull { it.startsWith("token=") }
                    ?.substringAfter("token=")
                    ?.let { java.net.URLDecoder.decode(it, "UTF-8") }
                    .orEmpty()

                val suppliedToken = headers["x-bridge-token"]
                    ?: headers["authorization"]?.removePrefix("Bearer ")?.removePrefix("bearer ")?.trim()
                    ?: queryToken

                if (authToken.isNotEmpty() && !constantTimeEquals(authToken, suppliedToken)) {
                    writeResponse(output, 401, "Unauthorized", """{"error":"invalid_token"}""")
                    return
                }

                when {
                    method == "GET" && path == "/signalpulse.user.js" -> {
                        val script = UserscriptTemplate.generate(authToken)
                        writeRawResponse(
                            out = output,
                            code = 200,
                            statusText = "OK",
                            contentType = "text/javascript; charset=utf-8",
                            body = script,
                            extraHeaders = mapOf("Content-Disposition" to "inline; filename=\"signalpulse.user.js\""),
                        )
                    }

                    method == "GET" && path == "/status" -> {
                        val snap = _snapshot.value
                        val json = JSONObject().apply {
                            put("running", snap.running)
                            put("active_symbol", snap.activeSymbol)
                            put("active_price", snap.activePrice)
                            put("total_ticks", snap.totalTicks)
                            put("candles_1m", snap.candles1mCount)
                            put("candles_5m", snap.candles5mCount)
                        }.toString()
                        writeResponse(output, 200, "OK", json)
                    }

                    method == "GET" && path == "/tick" -> {
                        val symParam = query.split("&")
                            .firstOrNull { it.startsWith("symbol=") }
                            ?.substringAfter("symbol=")
                            .orEmpty()
                        val data = if (symParam.isNotBlank()) getDataForMarket(symParam) else getActiveData()
                        if (data == null) {
                            writeResponse(output, 404, "Not Found", """{"error":"no_tick_yet"}""")
                        } else {
                            val json = JSONObject().apply {
                                put("symbol", data.rawSymbol)
                                put("price", data.price)
                                put("ts", data.lastTickMs / 1000L)
                                put("ticks", data.tickCount)
                                put("candles_1m", data.candles1m.size)
                                put("candles_5m", data.candles5m.size)
                            }.toString()
                            writeResponse(output, 200, "OK", json)
                        }
                    }

                    method == "POST" && path == "/update" -> {
                        val contentLen = headers["content-length"]?.toIntOrNull() ?: 0
                        if (contentLen <= 0 || contentLen > MAX_BODY_BYTES) {
                            writeResponse(output, 400, "Bad Request", """{"error":"invalid_body_length"}""")
                            return
                        }
                        val bodyBytes = ByteArray(contentLen)
                        var readTotal = 0
                        while (readTotal < contentLen) {
                            val n = input.read(bodyBytes, readTotal, contentLen - readTotal)
                            if (n <= 0) break
                            readTotal += n
                        }
                        val body = String(bodyBytes, 0, readTotal, Charsets.UTF_8)
                        val json = JSONObject(body)
                        val price = json.optDouble("price", Double.NaN)
                        if (price.isNaN() || price.isInfinite() || price <= 0.0) {
                            writeResponse(output, 400, "Bad Request", """{"error":"invalid_price"}""")
                            return
                        }
                        val rawSym = json.optString("symbol", "ACTIVE")
                            .replace(Regex("\\d{1,3}\\s*%"), "")
                            .replace(Regex("\\s+"), " ")
                            .trim()
                            .ifBlank { "ACTIVE" }
                            .take(32)
                        val tsRaw = json.optLong("ts", System.currentTimeMillis())
                        val tsMs = if (tsRaw in 1..9_999_999_999L) tsRaw * 1000L else System.currentTimeMillis()
                        recordTick(rawSym, price, tsMs)
                        val resp = JSONObject().apply {
                            put("ok", true)
                            put("symbol", rawSym)
                            put("price", price)
                            put("total_ticks", totalTicks.get())
                        }.toString()
                        writeResponse(output, 200, "OK", resp)
                    }

                    else -> writeResponse(output, 404, "Not Found", """{"error":"not_found"}""")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Bridge client error: ${e.message}")
            }
        }
    }

    private fun recordTick(rawSymbol: String, price: Double, tsMs: Long) {
        val norm = normalizeSymbol(rawSymbol)
        val bucket = symbolStates.computeIfAbsent(norm) { MutableSymbolBucket(norm, rawSymbol) }
        bucket.appendTick(rawSymbol, price, tsMs)
        activeRawSymbol = rawSymbol
        activeNormalizedSymbol = norm
        totalTicks.incrementAndGet()
        emitSnapshot()
    }

    private fun emitSnapshot() {
        val active = getActiveData()
        _snapshot.value = LocalBridgeSnapshot(
            running = running.get(),
            port = LOCAL_BRIDGE_PORT,
            activeSymbol = active?.rawSymbol.orEmpty(),
            activePrice = active?.price ?: 0.0,
            lastTickMs = active?.lastTickMs ?: 0L,
            totalTicks = totalTicks.get(),
            candles1mCount = active?.candles1m?.size ?: 0,
            candles5mCount = active?.candles5m?.size ?: 0,
            trackedSymbols = symbolStates.values.map { it.rawSymbol }.takeLast(8),
            lastError = null,
        )
    }

    private fun readLine(input: BufferedInputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = input.read()
            if (b == -1) return if (sb.isEmpty()) null else sb.toString()
            if (b == '\n'.code) break
            if (b != '\r'.code) sb.append(b.toChar())
            if (sb.length > 2048) break
        }
        return sb.toString()
    }

    private fun writeResponse(out: OutputStream, code: Int, statusText: String, jsonBody: String) {
        writeRawResponse(
            out = out,
            code = code,
            statusText = statusText,
            contentType = "application/json; charset=utf-8",
            body = jsonBody,
        )
    }

    private fun writeRawResponse(
        out: OutputStream,
        code: Int,
        statusText: String,
        contentType: String,
        body: String,
        extraHeaders: Map<String, String> = emptyMap(),
    ) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val header = buildString {
            append("HTTP/1.1 $code $statusText\r\n")
            append("Content-Type: $contentType\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
            append("Access-Control-Allow-Headers: Content-Type, X-Bridge-Token, Authorization\r\n")
            extraHeaders.forEach { (k, v) -> append("$k: $v\r\n") }
            append("Connection: close\r\n")
            append("Content-Length: ${bytes.size}\r\n\r\n")
        }
        out.write(header.toByteArray(Charsets.UTF_8))
        if (bytes.isNotEmpty()) out.write(bytes)
        out.flush()
    }

    private fun constantTimeEquals(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))

    private fun normalizeSymbol(raw: String): String =
        raw.uppercase()
            .replace("GOLD", "XAUUSD")
            .replace(Regex("[^A-Z0-9]"), "")

    private class MutableSymbolBucket(
        val normalizedSymbol: String,
        @Volatile var rawSymbol: String,
    ) {
        @Volatile var lastPrice: Double = 0.0
        @Volatile var lastTickMs: Long = 0L
        var ticks: Long = 0L
        private val c1m = ArrayDeque<Candle>()
        private val c5m = ArrayDeque<Candle>()

        @Synchronized
        fun appendTick(latestRaw: String, price: Double, tsMs: Long) {
            rawSymbol = latestRaw
            lastPrice = price
            lastTickMs = tsMs
            ticks += 1
            updateCandleDeque(c1m, price, tsMs, 60_000L, 100)
            updateCandleDeque(c5m, price, tsMs, 300_000L, 100)
        }

        private fun updateCandleDeque(
            deque: ArrayDeque<Candle>,
            price: Double,
            tsMs: Long,
            bucketMs: Long,
            maxSize: Int,
        ) {
            val bucketStart = (tsMs / bucketMs) * bucketMs
            val last = deque.lastOrNull()
            if (last != null && last.timestampMs == bucketStart) {
                deque.removeLast()
                deque.addLast(
                    last.copy(
                        high = maxOf(last.high, price),
                        low = minOf(last.low, price),
                        close = price,
                        volume = last.volume + 1.0,
                    ),
                )
            } else {
                deque.addLast(Candle(bucketStart, price, price, price, price, 1.0))
                while (deque.size > maxSize) deque.removeFirst()
            }
        }

        @Synchronized
        fun toSnapshot(): BridgeSymbolData = BridgeSymbolData(
            normalizedSymbol = normalizedSymbol,
            rawSymbol = rawSymbol,
            price = lastPrice,
            lastTickMs = lastTickMs,
            tickCount = ticks,
            candles1m = c1m.toList(),
            candles5m = c5m.toList(),
        )
    }
}
