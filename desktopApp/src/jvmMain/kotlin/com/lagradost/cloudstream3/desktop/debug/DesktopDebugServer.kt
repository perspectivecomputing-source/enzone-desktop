package com.lagradost.cloudstream3.desktop.debug

import com.lagradost.cloudstream3.desktop.DesktopErrorReporter
import com.lagradost.cloudstream3.desktop.ui.DesktopFullscreen
import com.sun.net.httpserver.HttpServer
import java.awt.KeyboardFocusManager
import java.awt.Frame
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

/**
 * Localhost-only debug/status server for manual feature checks and log tailing.
 *
 * Endpoints:
 * - GET  /health
 * - GET  /status
 * - GET  /logs?tail=200
 * - GET  /errors
 * - POST /fullscreen/exit   — emergency unlock
 * - POST /test/ping
 */
object DesktopDebugServer {
    const val DEFAULT_PORT = 8765

    private val serverRef = AtomicReference<HttpServer?>(null)

    @Volatile
    var port: Int = DEFAULT_PORT
        private set

    fun start(preferredPort: Int = DEFAULT_PORT) {
        if (serverRef.get() != null) return
        DesktopDebugLog.ensureStarted()
        var bound: HttpServer? = null
        var used = preferredPort
        for (offset in 0..20) {
            val candidate = preferredPort + offset
            try {
                val server = HttpServer.create(InetSocketAddress("127.0.0.1", candidate), 0)
                registerRoutes(server)
                server.executor = Executors.newCachedThreadPool { r ->
                    Thread(r, "enzone-debug-http").apply { isDaemon = true }
                }
                server.start()
                bound = server
                used = candidate
                break
            } catch (_: Throwable) {
                // try next port
            }
        }
        if (bound == null) {
            DesktopDebugLog.error("debug-server", "failed to bind near port $preferredPort")
            return
        }
        serverRef.set(bound)
        port = used
        DesktopDebugLog.info("debug-server", "listening on http://127.0.0.1:$used")
    }

    fun stop() {
        serverRef.getAndSet(null)?.stop(0)
        DesktopDebugLog.info("debug-server", "stopped")
    }

    private fun registerRoutes(server: HttpServer) {
        server.createContext("/health") { exchange ->
            respond(exchange, 200, "application/json", """{"ok":true,"port":$port}""")
        }
        server.createContext("/status") { exchange ->
            respond(exchange, 200, "application/json", DesktopDebugLog.statusJson())
        }
        server.createContext("/logs") { exchange ->
            if (exchange.requestMethod != "GET") {
                respond(exchange, 405, "text/plain", "GET only")
                return@createContext
            }
            val query = exchange.requestURI.query.orEmpty()
            val tail = query.substringAfter("tail=", "200").toIntOrNull()?.coerceIn(1, 2000) ?: 200
            val body = DesktopDebugLog.tail(tail).joinToString("\n")
            respond(exchange, 200, "text/plain; charset=utf-8", body)
        }
        server.createContext("/errors") { exchange ->
            respond(exchange, 200, "text/plain; charset=utf-8", DesktopErrorReporter.getSnapshot())
        }
        server.createContext("/fullscreen/exit") { exchange ->
            if (exchange.requestMethod != "POST" && exchange.requestMethod != "GET") {
                respond(exchange, 405, "text/plain", "POST or GET")
                return@createContext
            }
            val window = KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow as? Frame
            DesktopFullscreen.forceUnlock(window)
            DesktopDebugLog.playerFullscreen = false
            DesktopDebugLog.warn("debug-server", "fullscreen force-unlocked via HTTP")
            respond(exchange, 200, "application/json", """{"ok":true,"fullscreen":false}""")
        }
        server.createContext("/test/ping") { exchange ->
            DesktopDebugLog.info("test", "ping")
            respond(exchange, 200, "application/json", """{"ok":true,"pong":true}""")
        }
        server.createContext("/") { exchange ->
            val html = """
                <!doctype html>
                <html><head><meta charset="utf-8"><title>Enzone Debug</title>
                <style>
                  body{font-family:ui-monospace,Menlo,monospace;background:#111;color:#eee;padding:24px}
                  a{color:#8cf} pre{background:#1a1a1a;padding:12px;border-radius:8px;overflow:auto}
                </style></head><body>
                <h1>Enzone debug</h1>
                <p>Port $port</p>
                <ul>
                  <li><a href="/health">/health</a></li>
                  <li><a href="/status">/status</a></li>
                  <li><a href="/logs?tail=200">/logs</a></li>
                  <li><a href="/errors">/errors</a></li>
                  <li><a href="/fullscreen/exit">/fullscreen/exit</a> (emergency unlock)</li>
                  <li><a href="/test/ping">/test/ping</a></li>
                </ul>
                <h2>Status</h2>
                <pre id="status">loading…</pre>
                <h2>Recent logs</h2>
                <pre id="logs">loading…</pre>
                <script>
                  async function refresh(){
                    try{
                      document.getElementById('status').textContent = await (await fetch('/status')).text();
                      document.getElementById('logs').textContent = await (await fetch('/logs?tail=80')).text();
                    }catch(e){ console.error(e); }
                  }
                  refresh(); setInterval(refresh, 2000);
                </script>
                </body></html>
            """.trimIndent()
            respond(exchange, 200, "text/html; charset=utf-8", html)
        }
    }

    private fun respond(
        exchange: com.sun.net.httpserver.HttpExchange,
        code: Int,
        contentType: String,
        body: String,
    ) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", contentType)
        exchange.responseHeaders.add("Cache-Control", "no-store")
        exchange.sendResponseHeaders(code, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }
}
