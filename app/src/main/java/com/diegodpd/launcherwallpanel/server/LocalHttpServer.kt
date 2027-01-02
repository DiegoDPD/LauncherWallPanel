package com.diegodpd.launcherwallpanel.server

import android.util.Log
import com.diegodpd.launcherwallpanel.control.DeviceController
import com.diegodpd.launcherwallpanel.control.WallPanelBus
import com.diegodpd.launcherwallpanel.control.WallPanelCommand
import com.diegodpd.launcherwallpanel.control.WallPanelState
import com.diegodpd.launcherwallpanel.data.WallPanelPrefs
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class LocalHttpServer(
    private val prefs: WallPanelPrefs,
    private val controller: DeviceController,
    private val onMotionConfigChanged: () -> Unit
) {
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private var executor: ExecutorService? = null

    @Volatile
    private var running = false

    val isRunning: Boolean
        get() = running

    fun start(port: Int) {
        stop()
        try {
            val socket = ServerSocket(port)
            socket.reuseAddress = true
            serverSocket = socket
            running = true
            executor = Executors.newFixedThreadPool(4)

            acceptThread = Thread({
                Log.i(TAG, "HTTP server listening on port $port")
                while (running) {
                    try {
                        val client = socket.accept()
                        executor?.execute { handleClient(client) }
                    } catch (_: SocketException) {
                        break
                    } catch (e: Exception) {
                        Log.w(TAG, "Accept error: ${e.message}")
                    }
                }
            }, "WallPanelHttpAccept").apply {
                isDaemon = true
                start()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start HTTP server on port $port", e)
            running = false
        }
    }

    fun stop() {
        running = false
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        executor?.shutdownNow()
        executor = null
        acceptThread = null
    }

    private fun handleClient(client: Socket) {
        client.use { socket ->
            try {
                socket.soTimeout = 5_000
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))
                val output = socket.getOutputStream()

                val requestLine = reader.readLine() ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) {
                    sendJson(output, 400, "Bad Request", JSONObject().put("error", "Malformed request"))
                    return
                }

                val method = parts[0].uppercase()
                val rawTarget = parts[1]
                val qIdx = rawTarget.indexOf('?')
                val path = if (qIdx >= 0) rawTarget.substring(0, qIdx) else rawTarget
                val query = if (qIdx >= 0) parseQuery(rawTarget.substring(qIdx + 1)) else emptyMap()

                val headers = mutableMapOf<String, String>()
                var contentLength = 0
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    val colon = line.indexOf(':')
                    if (colon > 0) {
                        val key = line.substring(0, colon).trim().lowercase()
                        val value = line.substring(colon + 1).trim()
                        headers[key] = value
                        if (key == "content-length") {
                            contentLength = value.toIntOrNull() ?: 0
                        }
                    }
                }

                val bodyStr = if (contentLength > 0 && contentLength <= 65_536) {
                    val buf = CharArray(contentLength)
                    var readTotal = 0
                    while (readTotal < contentLength) {
                        val r = reader.read(buf, readTotal, contentLength - readTotal)
                        if (r <= 0) break
                        readTotal += r
                    }
                    String(buf, 0, readTotal)
                } else {
                    ""
                }

                if (method == "OPTIONS") {
                    sendJson(output, 200, "OK", JSONObject().put("ok", true))
                    return
                }

                if (path == "/health") {
                    sendJson(output, 200, "OK", JSONObject().put("ok", true))
                    return
                }

                if (!isAuthorized(headers, query)) {
                    sendJson(output, 401, "Unauthorized", JSONObject().put("error", "Invalid or missing API key"))
                    return
                }

                val jsonBody = parseJsonOrNull(bodyStr)
                routeRequest(method, path, query, jsonBody, output)
            } catch (e: Exception) {
                Log.w(TAG, "Client error: ${e.message}")
            }
        }
    }

    private fun isAuthorized(headers: Map<String, String>, query: Map<String, String>): Boolean {
        val expected = prefs.apiKey
        if (expected.isBlank()) return true

        val apiKeyHeader = headers["x-api-key"]
        if (apiKeyHeader == expected) return true

        val authHeader = headers["authorization"]
        if (authHeader != null && authHeader.startsWith("Bearer ", ignoreCase = true)) {
            if (authHeader.substring(7).trim() == expected) return true
        }

        if (query["key"] == expected) return true
        return false
    }

    private fun routeRequest(
        method: String,
        path: String,
        query: Map<String, String>,
        body: JSONObject?,
        output: OutputStream
    ) {
        when (path) {
            "/", "/status" -> {
                val status = controller.buildStatusJson(
                    motionDetected = WallPanelState.motionDetected,
                    lastMotionTimestampMs = WallPanelState.lastMotionTimestampMs,
                    cameraActive = WallPanelState.cameraActive,
                    lastMotionScore = WallPanelState.lastMotionScore
                )
                sendJson(output, 200, "OK", status)
            }

            "/screen/on" -> {
                controller.turnScreenOn()
                sendJson(output, 200, "OK", JSONObject().put("ok", true).put("action", "screen_on"))
            }

            "/screen/off" -> {
                val usedMethod = controller.turnScreenOff()
                sendJson(
                    output,
                    200,
                    "OK",
                    JSONObject()
                        .put("ok", true)
                        .put("action", "screen_off")
                        .put("method", usedMethod)
                )
            }

            "/brightness" -> {
                val level = body?.optInt("level", -1)?.takeIf { it in 0..100 }
                    ?: query["level"]?.toIntOrNull()?.takeIf { it in 0..100 }
                if (level == null) {
                    sendJson(
                        output,
                        400,
                        "Bad Request",
                        JSONObject().put("error", "Provide brightness 'level' between 0 and 100")
                    )
                    return
                }
                val systemApplied = controller.setBrightnessPercent(level)
                sendJson(
                    output,
                    200,
                    "OK",
                    JSONObject()
                        .put("ok", true)
                        .put("brightness", level)
                        .put("system_applied", systemApplied)
                )
            }

            "/reload" -> {
                WallPanelBus.dispatch(WallPanelCommand.Reload)
                sendJson(output, 200, "OK", JSONObject().put("ok", true).put("action", "reload"))
            }

            "/url" -> {
                val url = body?.optString("url", "")?.takeIf { it.isNotBlank() }
                    ?: query["url"]?.takeIf { it.isNotBlank() }
                if (url == null) {
                    sendJson(output, 400, "Bad Request", JSONObject().put("error", "Missing 'url' parameter"))
                    return
                }
                if (body?.optBoolean("save", false) == true) {
                    prefs.dashboardUrl = url
                }
                WallPanelBus.dispatch(WallPanelCommand.LoadUrl(url))
                sendJson(output, 200, "OK", JSONObject().put("ok", true).put("url", url))
            }

            "/overlay" -> {
                val enabled = when {
                    body?.has("enabled") == true -> body.optBoolean("enabled")
                    query.containsKey("enabled") -> query["enabled"].equals("true", ignoreCase = true)
                    else -> !WallPanelState.blackOverlayActive
                }
                WallPanelBus.dispatch(WallPanelCommand.SetBlackOverlay(enabled))
                sendJson(output, 200, "OK", JSONObject().put("ok", true).put("black_overlay", enabled))
            }

            "/motion", "/automation" -> {
                if (method == "POST" && body != null) {
                    if (body.has("enabled")) prefs.motionEnabled = body.optBoolean("enabled")
                    if (body.has("wake_screen")) prefs.motionWakeScreen = body.optBoolean("wake_screen")
                    if (body.has("sensitivity")) prefs.motionSensitivity = body.optInt("sensitivity", prefs.motionSensitivity)
                    if (body.has("hold_seconds")) prefs.motionHoldSeconds = body.optInt("hold_seconds", prefs.motionHoldSeconds)
                    if (body.has("auto_off_enabled")) prefs.autoOffEnabled = body.optBoolean("auto_off_enabled")
                    if (body.has("auto_off_minutes")) prefs.autoOffMinutes = body.optInt("auto_off_minutes", prefs.autoOffMinutes)
                    if (body.has("auto_dim_enabled")) prefs.autoDimEnabled = body.optBoolean("auto_dim_enabled")
                    if (body.has("auto_dim_minutes")) prefs.autoDimMinutes = body.optInt("auto_dim_minutes", prefs.autoDimMinutes)
                    if (body.has("auto_dim_level")) prefs.autoDimLevel = body.optInt("auto_dim_level", prefs.autoDimLevel)
                    onMotionConfigChanged()
                }
                sendJson(
                    output,
                    200,
                    "OK",
                    JSONObject()
                        .put("ok", true)
                        .put("motion_enabled", prefs.motionEnabled)
                        .put("motion_wake_screen", prefs.motionWakeScreen)
                        .put("motion_sensitivity", prefs.motionSensitivity)
                        .put("motion_hold_seconds", prefs.motionHoldSeconds)
                        .put("auto_off_enabled", prefs.autoOffEnabled)
                        .put("auto_off_minutes", prefs.autoOffMinutes)
                        .put("auto_dim_enabled", prefs.autoDimEnabled)
                        .put("auto_dim_minutes", prefs.autoDimMinutes)
                        .put("auto_dim_level", prefs.autoDimLevel)
                        .put("is_dimmed", WallPanelState.isDimmed)
                        .put("motion_detected", WallPanelState.motionDetected)
                        .put("camera_active", WallPanelState.cameraActive)
                )
            }

            else -> {
                sendJson(
                    output,
                    404,
                    "Not Found",
                    JSONObject().put("error", "Unknown endpoint: $path")
                )
            }
        }
    }

    private fun parseQuery(queryString: String): Map<String, String> {
        if (queryString.isBlank()) return emptyMap()
        val result = mutableMapOf<String, String>()
        for (pair in queryString.split("&")) {
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                result[k] = v
            }
        }
        return result
    }

    private fun parseJsonOrNull(text: String): JSONObject? {
        if (text.isBlank()) return null
        return try {
            JSONObject(text)
        } catch (_: Exception) {
            null
        }
    }

    private fun sendJson(output: OutputStream, statusCode: Int, statusText: String, json: JSONObject) {
        val bodyBytes = json.toString().toByteArray(StandardCharsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 $statusCode $statusText\r\n")
            append("Content-Type: application/json; charset=utf-8\r\n")
            append("Content-Length: ${bodyBytes.size}\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
            append("Access-Control-Allow-Headers: Content-Type, X-API-Key, Authorization\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }
        output.write(headers.toByteArray(StandardCharsets.UTF_8))
        output.write(bodyBytes)
        output.flush()
    }

    companion object {
        private const val TAG = "LocalHttpServer"
    }
}
