package com.skyblocklite.remote;

/**
 * Remote control configuration. Persisted via ConfigManager.
 *
 * Defaults are safe: disabled until the user sets a token and turns it on.
 * allowChat gates chat/command sending from QQ (Hypixel chat-audit risk).
 */
public class RemoteConfig {

    public boolean enabled = false;
    public int port = 8765;
    public String token = "";
    public boolean allowChat = false;
    public boolean pushGameChat = false;
    public boolean autoScreenshotOnFailsafe = true;

    public RemoteConfig copy() {
        RemoteConfig c = new RemoteConfig();
        c.enabled = enabled;
        c.port = port;
        c.token = token;
        c.allowChat = allowChat;
        c.pushGameChat = pushGameChat;
        c.autoScreenshotOnFailsafe = autoScreenshotOnFailsafe;
        return c;
    }

    public void applyFrom(RemoteConfig other) {
        enabled = other.enabled;
        port = other.port;
        token = other.token;
        allowChat = other.allowChat;
        pushGameChat = other.pushGameChat;
        autoScreenshotOnFailsafe = other.autoScreenshotOnFailsafe;
    }
}
