package com.skyblocklite.remote;

import com.google.gson.JsonObject;

/**
 * Publishes unsolicited events (failsafe triggers, disconnect progress, game
 * chat) to all connected WebSocket clients. Safe to call from any thread.
 *
 * Event JSON shape:
 *   {"type":"event","event":"<name>","data":{...}}
 */
public final class RemoteEventBus {

    private static RemoteEventBus instance;

    public static RemoteEventBus getInstance() {
        if (instance == null) instance = new RemoteEventBus();
        return instance;
    }

    private RemoteEventBus() {}

    private volatile RemoteControlManager sink;

    public void attach(RemoteControlManager manager) {
        this.sink = manager;
    }

    public void detach() {
        this.sink = null;
    }

    public void publish(String event, JsonObject data) {
        RemoteControlManager m = sink;
        if (m == null) return;
        JsonObject envelope = new JsonObject();
        envelope.addProperty("type", "event");
        envelope.addProperty("event", event);
        if (data != null) envelope.add("data", data);
        else envelope.add("data", new JsonObject());
        m.broadcast(envelope.toString());
    }

    public void publish(String event, String key, String value) {
        JsonObject data = new JsonObject();
        data.addProperty(key, value);
        publish(event, data);
    }
}
