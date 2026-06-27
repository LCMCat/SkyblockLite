package com.skyblocklite.remote;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.skyblocklite.SkyblockLite;
import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;

import java.net.InetSocketAddress;
import java.util.Collection;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Singleton orchestrator for the remote control WebSocket server.
 *
 * Threading:
 *   - Java-WebSocket runs the server on its own selector/reader threads.
 *   - {@link #onMessage} parses JSON, wraps it in a {@link RemoteTask} and
 *     enqueues it. It then awaits the task's future (with a timeout) and sends
 *     the result back to that single connection.
 *   - {@link #tick()} is driven from the client tick loop
 *     (ClientTickEvents.END_CLIENT_TICK) on the Minecraft main thread; it drains
 *     the queue and runs every dispatcher handler there, so all MC state access
 *     happens on the render/client thread.
 *   - {@link #broadcast(String)} sends unsolicited events to every connection
 *     from any thread (used by RemoteEventBus).
 *
 * Token auth: every request must carry a "token" field matching
 * {@link RemoteConfig#token}; otherwise the connection is closed.
 */
public class RemoteControlManager {

    private static RemoteControlManager instance;

    public static RemoteControlManager getInstance() {
        return instance;
    }

    public static void init(RemoteConfig config) {
        if (instance != null) {
            instance.stop();
        }
        if (config == null || !config.enabled) {
            instance = null;
            return;
        }
        instance = new RemoteControlManager(config);
        instance.start();
    }

    public static boolean isRunning() {
        return instance != null && instance.server != null;
    }

    private final RemoteConfig config;
    private final RemoteDispatcher dispatcher;
    private final ConcurrentLinkedQueue<RemoteTask> queue = new ConcurrentLinkedQueue<>();
    private final Set<WebSocket> connections = ConcurrentHashMap.newKeySet();
    private volatile WsServer server;

    private RemoteControlManager(RemoteConfig config) {
        this.config = config;
        this.dispatcher = new RemoteDispatcher(config);
    }

    private void start() {
        try {
            server = new WsServer(new InetSocketAddress("127.0.0.1", config.port));
            server.setReuseAddr(true);
            server.start();
            RemoteEventBus.getInstance().attach(this);
            SkyblockLite.LOGGER.info("[Remote] WebSocket server listening on 127.0.0.1:{}", config.port);
        } catch (Throwable t) {
            SkyblockLite.LOGGER.error("[Remote] Failed to start WebSocket server", t);
            server = null;
        }
    }

    private void stop() {
        RemoteEventBus.getInstance().detach();
        if (server != null) {
            try { server.stop(0); } catch (Throwable ignored) {}
            server = null;
        }
        connections.clear();
        queue.clear();
    }

    /** Called every client tick on the main thread. Drains and executes queued tasks. */
    public void tick() {
        RemoteTask t;
        while ((t = queue.poll()) != null) {
            try {
                SkyblockLite.LOGGER.info("[Remote] Processing request: type={}, id={}",
                    t.request.has("type") ? t.request.get("type").getAsString() : "unknown", t.id);
                JsonObject res = dispatcher.dispatch(t);
                if (res != null) {
                    t.future.complete(res);
                    SkyblockLite.LOGGER.info("[Remote] Request completed: id={}", t.id);
                }
                // null => handler completes the future asynchronously (screenshot)
            } catch (Throwable ex) {
                SkyblockLite.LOGGER.error("[Remote] Request failed: id={}", t.id, ex);
                if (!t.future.isDone()) t.future.complete(RemoteDispatcher.error(ex.toString()));
            }
        }
    }

    /** Broadcast a raw JSON string to every connected client. Thread-safe. */
    public void broadcast(String message) {
        if (server == null) return;
        try {
            Collection<WebSocket> all = connections;
            if (all.isEmpty()) return;
            for (WebSocket c : all) {
                if (c != null && c.isOpen()) c.send(message);
            }
        } catch (Throwable ignored) {}
    }

    public boolean hasClients() {
        return !connections.isEmpty();
    }

    // ────────────── WebSocketServer impl ──────────────

    private class WsServer extends WebSocketServer {
        WsServer(InetSocketAddress addr) { super(addr); }

        @Override
        public void onOpen(WebSocket conn, ClientHandshake handshake) {
            SkyblockLite.LOGGER.info("[Remote] Client connected: {}", conn.getRemoteSocketAddress());
            connections.add(conn);
        }

        @Override
        public void onClose(WebSocket conn, int code, String reason, boolean remote) {
            connections.remove(conn);
            SkyblockLite.LOGGER.info("[Remote] Client disconnected: {} ({})", conn.getRemoteSocketAddress(), code);
        }

        @Override
        public void onMessage(WebSocket conn, String message) {
            handleRequest(conn, message);
        }

        @Override
        public void onError(WebSocket conn, Exception ex) {
            SkyblockLite.LOGGER.warn("[Remote] WebSocket error", ex);
        }

        @Override
        public void onStart() {}
    }

    private void handleRequest(WebSocket conn, String message) {
        SkyblockLite.LOGGER.info("[Remote] Received request from {}: {}", conn.getRemoteSocketAddress(), message);

        JsonObject req;
        try {
            req = JsonParser.parseString(message).getAsJsonObject();
        } catch (Throwable t) {
            conn.send(RemoteDispatcher.error("Invalid JSON: " + t.getMessage()).toString());
            return;
        }

        // Token auth.
        String token = req.has("token") && req.get("token").isJsonPrimitive()
                ? req.get("token").getAsString() : "";
        if (config.token == null || config.token.isEmpty() || !config.token.equals(token)) {
            conn.send(RemoteDispatcher.error("Invalid or missing token").toString());
            SkyblockLite.LOGGER.warn("[Remote] Rejected request: bad token from {}", conn.getRemoteSocketAddress());
            return;
        }

        String id = req.has("id") && req.get("id").isJsonPrimitive() ? req.get("id").getAsString() : "" + System.nanoTime();
        RemoteTask task = new RemoteTask(id, req);
        queue.add(task);
        SkyblockLite.LOGGER.info("[Remote] Enqueued request: type={}, id={}, queue size={}",
            req.has("type") ? req.get("type").getAsString() : "unknown", id, queue.size());

        try {
            JsonObject res = task.future.get(15, TimeUnit.SECONDS);
            res = ensureId(res, id);
            conn.send(res.toString());
            SkyblockLite.LOGGER.info("[Remote] Sent response for request id={}", id);
        } catch (TimeoutException te) {
            SkyblockLite.LOGGER.error("[Remote] Request timed out: id={}", id);
            conn.send(ensureId(RemoteDispatcher.error("Request timed out (15s)"), id).toString());
        } catch (Throwable t) {
            SkyblockLite.LOGGER.error("[Remote] Internal error for request id={}", id, t);
            conn.send(ensureId(RemoteDispatcher.error("Internal error: " + t.getMessage()), id).toString());
        }
    }

    private JsonObject ensureId(JsonObject res, String id) {
        if (res == null) res = RemoteDispatcher.error("null result");
        res.addProperty("id", id);
        return res;
    }
}
