package com.skyblocklite.remote;

import com.google.gson.JsonObject;

import java.util.concurrent.CompletableFuture;

/**
 * A unit of work enqueued from the WebSocket thread to be executed on the
 * Minecraft client thread. The WS thread awaits {@link #future} (with timeout)
 * and returns the result to the caller.
 */
public class RemoteTask {

    public final String id;
    public final JsonObject request;
    public final CompletableFuture<JsonObject> future = new CompletableFuture<>();

    public RemoteTask(String id, JsonObject request) {
        this.id = id;
        this.request = request;
    }
}
