package com.skyblocklite.remote;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonNull;
import com.google.gson.JsonPrimitive;
import com.skyblocklite.SkyblockLiteClient;
import com.skyblocklite.config.ConfigManager;
import com.skyblocklite.failsafe.EmergencyType;
import com.skyblocklite.failsafe.FailsafeManager;
import com.skyblocklite.module.Module;
import com.skyblocklite.module.ModuleManager;
import com.skyblocklite.module.settings.*;
import com.skyblocklite.route.RoutePlayer;
import com.skyblocklite.route.RouteSettingsHolder;
import com.skyblocklite.route.RouteStore;
import com.skyblocklite.reaction.ReactionPlayer;
import com.skyblocklite.reaction.ReactionStore;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.text.Text;

import java.util.List;

/**
 * Routes a parsed JSON request to the right handler. Every handler runs on the
 * Minecraft client thread (the task queue drains there), so it is safe to touch
 * mc.player / module state / the network handler directly.
 *
 * Returns a JsonObject result that will be sent back to the caller, or
 * {@code null} when the handler completes the task future asynchronously
 * (e.g. screenshot, whose PNG encoding is offloaded to a worker thread).
 */
public class RemoteDispatcher {

    private final RemoteConfig config;

    public RemoteDispatcher(RemoteConfig config) {
        this.config = config;
    }

    public JsonObject dispatch(RemoteTask task) {
        JsonObject req = task.request;
        String type = safeStr(req, "type");
        try {
            switch (type) {
                case "status":      return status();
                case "modules":     return modules();
                case "module":      return moduleDetail(req);
                case "toggle":      return toggle(req);
                case "set":         return set(req);
                case "bind":        return bind(req);
                case "failsafe":    return failsafe(req);
                case "chat":        return chat(req);
                case "cmd":         return cmd(req);
                case "screenshot":  return screenshot(task);
                case "route":       return route(req);
                case "record":      return record(req);
                case "disconnect":  return disconnect(req);
                case "config":      return config(req);
                default:            return error("Unknown type: " + type);
            }
        } catch (Throwable t) {
            return error(t.getClass().getSimpleName() + ": " + t.getMessage());
        }
    }

    // ────────────── status ──────────────

    private JsonObject status() {
        MinecraftClient mc = MinecraftClient.getInstance();
        JsonObject d = new JsonObject();

        // connection
        boolean inGame = mc.player != null && mc.world != null;
        d.addProperty("inGame", inGame);
        d.addProperty("fps", mc.getCurrentFps());
        ServerInfo sv = mc.getCurrentServerEntry();
        d.addProperty("server", sv != null && sv.address != null ? sv.address : (inGame ? "integrated/single" : "none"));

        if (inGame) {
            PlayerEntity p = mc.player;
            JsonObject pos = new JsonObject();
            pos.addProperty("x", round(p.getX()));
            pos.addProperty("y", round(p.getY()));
            pos.addProperty("z", round(p.getZ()));
            pos.addProperty("yaw", round(p.getYaw()));
            pos.addProperty("pitch", round(p.getPitch()));
            d.add("pos", pos);
            d.addProperty("health", round(p.getHealth()));
            d.addProperty("food", mc.player.getHungerManager().getFoodLevel());
            d.addProperty("inSkyblock", isInSkyblock(mc));
            if (p.getMainHandStack() != null) {
                d.addProperty("mainHand", p.getMainHandStack().getName().getString());
            }
        }

        // modules summary
        ModuleManager mm = SkyblockLiteClient.getInstance().getModuleManager();
        JsonObject mods = new JsonObject();
        for (Module m : mm.getModules()) {
            mods.addProperty(m.getName(), m.isEnabled());
        }
        d.add("modules", mods);

        // failsafe
        FailsafeManager fm = FailsafeManager.getInstance();
        JsonObject fs = new JsonObject();
        fs.addProperty("enabled", SkyblockLiteClient.getInstance().isFailsafeEnabled());
        fs.addProperty("triggered", fm.hasTriggeredFailsafe());
        EmergencyType et = fm.getTriggeredType();
        fs.addProperty("triggerType", et == null ? "NONE" : et.name());
        fs.addProperty("holding", fm.isHoldingTrigger());
        Module am = fm.getActiveMacro();
        fs.addProperty("activeMacro", am == null ? "none" : am.getName());
        d.add("failsafe", fs);

        // route player
        JsonObject rp = new JsonObject();
        rp.addProperty("state", RoutePlayer.getInstance().getState().name());
        if (RoutePlayer.getInstance().getActive() != null) {
            rp.addProperty("route", RoutePlayer.getInstance().getActive().getName());
            rp.addProperty("index", RoutePlayer.getInstance().getCurrentIndex());
        }
        d.add("route", rp);

        // reaction player
        d.addProperty("reactionPlaying", ReactionPlayer.getInstance().isRunning());

        return ok(d);
    }

    // ────────────── modules ──────────────

    private JsonObject modules() {
        JsonArray arr = new JsonArray();
        for (Module m : SkyblockLiteClient.getInstance().getModuleManager().getModules()) {
            JsonObject o = new JsonObject();
            o.addProperty("name", m.getName());
            o.addProperty("category", m.getCategory().getName());
            o.addProperty("enabled", m.isEnabled());
            o.addProperty("key", m.getKeyCode() > 0 ? keyName(m.getKeyCode()) : "none");
            o.addProperty("settings", m.getAllSettings().size());
            arr.add(o);
        }
        JsonObject d = new JsonObject();
        d.add("modules", arr);
        return ok(d);
    }

    private JsonObject moduleDetail(JsonObject req) {
        String name = safeStr(req, "module");
        Module m = SkyblockLiteClient.getInstance().getModuleManager().getModule(name).orElse(null);
        if (m == null) return error("No such module: " + name);
        JsonObject d = new JsonObject();
        d.addProperty("name", m.getName());
        d.addProperty("description", m.getDescription());
        d.addProperty("category", m.getCategory().getName());
        d.addProperty("enabled", m.isEnabled());
        d.addProperty("key", m.getKeyCode() > 0 ? keyName(m.getKeyCode()) : "none");
        JsonArray groups = new JsonArray();
        for (SettingGroup g : m.getGroups()) {
            JsonObject go = new JsonObject();
            go.addProperty("name", g.getName());
            JsonArray sa = new JsonArray();
            for (Setting<?> s : g.getSettings()) {
                JsonObject so = new JsonObject();
                so.addProperty("name", s.getName());
                so.addProperty("type", settingType(s));
                so.add("value", settingToJson(s));
                addRange(so, s);
                sa.add(so);
            }
            go.add("settings", sa);
            groups.add(go);
        }
        d.add("groups", groups);
        return ok(d);
    }

    // ────────────── toggle / set / bind ──────────────

    private JsonObject toggle(JsonObject req) {
        String name = safeStr(req, "module");
        Module m = SkyblockLiteClient.getInstance().getModuleManager().getModule(name).orElse(null);
        if (m == null) return error("No such module: " + name);
        m.toggle();
        return ok(name + " is now " + (m.isEnabled() ? "ON" : "OFF"));
    }

    private JsonObject set(JsonObject req) {
        String modName = safeStr(req, "module");
        String settingName = safeStr(req, "setting");
        Module m = SkyblockLiteClient.getInstance().getModuleManager().getModule(modName).orElse(null);
        if (m == null) return error("No such module: " + modName);
        Setting<?> target = null;
        for (Setting<?> s : m.getAllSettings()) {
            if (s.getName().equalsIgnoreCase(settingName)) { target = s; break; }
        }
        if (target == null) return error("No such setting: " + settingName);
        if (!req.has("value")) return error("Missing value");
        String valStr = req.get("value").isJsonPrimitive()
                ? req.get("value").getAsString() : req.get("value").toString();
        boolean applied = applySetting(target, valStr);
        if (!applied) return error("Could not apply value '" + valStr + "' to " + settingName);
        return ok(settingName + " = " + valStr);
    }

    private JsonObject bind(JsonObject req) {
        String modName = safeStr(req, "module");
        Module m = SkyblockLiteClient.getInstance().getModuleManager().getModule(modName).orElse(null);
        if (m == null) return error("No such module: " + modName);
        if (safeStr(req, "key").equalsIgnoreCase("clear") || safeStr(req, "key").equalsIgnoreCase("none")) {
            m.setKeyCode(-1);
            return ok(modName + " bind cleared");
        }
        int code = com.skyblocklite.util.KeyUtil.getKeyCode(safeStr(req, "key"));
        if (code < 0) return error("Invalid key: " + safeStr(req, "key"));
        m.setKeyCode(code);
        return ok(modName + " bound to " + com.skyblocklite.util.KeyUtil.getKeyName(code));
    }

    // ────────────── failsafe ──────────────

    private JsonObject failsafe(JsonObject req) {
        String action = safeStr(req, "action");
        FailsafeManager fm = FailsafeManager.getInstance();
        switch (action) {
            case "status": {
                JsonObject d = new JsonObject();
                d.addProperty("enabled", SkyblockLiteClient.getInstance().isFailsafeEnabled());
                d.addProperty("triggered", fm.hasTriggeredFailsafe());
                EmergencyType et = fm.getTriggeredType();
                d.addProperty("triggerType", et == null ? "NONE" : et.name());
                d.addProperty("holding", fm.isHoldingTrigger());
                Module am = fm.getActiveMacro();
                d.addProperty("activeMacro", am == null ? "none" : am.getName());
                return ok(d);
            }
            case "test": {
                if (fm.hasTriggeredFailsafe()) return error("A failsafe is already triggered.");
                fm.requestTestTrigger();
                return ok("Test failsafe requested.");
            }
            case "reset": {
                fm.stopAll();
                return ok("Failsafe state reset.");
            }
            default:
                return error("Unknown failsafe action: " + action + " (status|test|reset)");
        }
    }

    // ────────────── chat / cmd ──────────────

    private JsonObject chat(JsonObject req) {
        if (!config.allowChat) return error("Chat sending is disabled (allowChat=false in config).");
        String msg = safeStr(req, "message");
        if (msg.isEmpty()) return error("Empty message.");
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.getNetworkHandler() == null) return error("Not connected to a server.");
        mc.getNetworkHandler().sendChatMessage(msg);
        return ok("Sent: " + msg);
    }

    private JsonObject cmd(JsonObject req) {
        if (!config.allowChat) return error("Command sending is disabled (allowChat=false in config).");
        String c = safeStr(req, "command");
        if (c.isEmpty()) return error("Empty command.");
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.getNetworkHandler() == null) return error("Not connected to a server.");
        String trimmed = c.startsWith("/") ? c.substring(1) : c;
        mc.getNetworkHandler().sendChatCommand(trimmed);
        return ok("Command: " + c);
    }

    // ────────────── screenshot (async) ──────────────

    private JsonObject screenshot(RemoteTask task) {
        ScreenshotUtil.captureAsync(b64 -> {
            JsonObject res;
            if (b64 == null) {
                res = error("Screenshot capture failed.");
            } else {
                JsonObject d = new JsonObject();
                d.addProperty("image", b64);
                d.addProperty("format", "png");
                res = ok(d);
            }
            task.future.complete(res);
        });
        return null; // future completed asynchronously
    }

    // ────────────── route ──────────────

    private JsonObject route(JsonObject req) {
        String action = safeStr(req, "action");
        RoutePlayer rp = RoutePlayer.getInstance();
        switch (action) {
            case "list": {
                List<String> names = RouteStore.listNames();
                JsonArray a = new JsonArray();
                for (String n : names) a.add(n);
                JsonObject d = new JsonObject();
                d.add("routes", a);
                d.addProperty("count", names.size());
                return ok(d);
            }
            case "play": {
                String name = safeStr(req, "name");
                boolean ok = rp.play(name);
                return ok ? ok("Playing route: " + name) : error("Failed to play route: " + name);
            }
            case "pause":   rp.pause();  return ok("Route paused.");
            case "resume":  rp.resume(); return ok("Route resumed.");
            case "stop":    rp.stop();   return ok("Route stopped.");
            case "delete": {
                String name = safeStr(req, "name");
                boolean ok = RouteStore.delete(name);
                return ok ? ok("Deleted route: " + name) : error("No such route: " + name);
            }
            case "info": {
                String name = safeStr(req, "name");
                JsonObject d = new JsonObject();
                d.addProperty("state", rp.getState().name());
                if (rp.getActive() != null) {
                    d.addProperty("route", rp.getActive().getName());
                    d.addProperty("mode", rp.getActive().getMode().name());
                    d.addProperty("nodes", rp.getActive().size());
                    d.addProperty("index", rp.getCurrentIndex());
                }
                if (!name.isEmpty()) {
                    try {
                        com.skyblocklite.route.Route r = RouteStore.load(name);
                        if (r != null) {
                            d.addProperty("name", r.getName());
                            d.addProperty("mode", r.getMode().name());
                            d.addProperty("nodes", r.size());
                        }
                    } catch (Exception ignored) {}
                }
                d.addProperty("settings", RouteSettingsHolder.getSettings().describe());
                return ok(d);
            }
            case "set": {
                String k = safeStr(req, "key");
                String v = safeStr(req, "value");
                boolean ok = RouteSettingsHolder.getSettings().set(k, v);
                if (!ok) return error("Unknown setting: " + k);
                RouteSettingsHolder.markDirty();
                return ok("route " + k + " = " + v);
            }
            default:
                return error("Unknown route action: " + action);
        }
    }

    // ────────────── record ──────────────

    private JsonObject record(JsonObject req) {
        String action = safeStr(req, "action");
        switch (action) {
            case "list": {
                List<String> names = ReactionStore.listNames();
                JsonArray a = new JsonArray();
                for (String n : names) a.add(n);
                JsonObject d = new JsonObject();
                d.add("recordings", a);
                d.addProperty("count", names.size());
                return ok(d);
            }
            case "delete": {
                String name = safeStr(req, "name");
                boolean ok = ReactionStore.delete(name);
                SkyblockLiteClient.getInstance().refreshFailsafeReactionList();
                return ok ? ok("Deleted recording: " + name) : error("No such recording: " + name);
            }
            case "play": {
                String name = safeStr(req, "name");
                if (!ReactionStore.getRecordingFile(name).toFile().exists()) return error("No such recording: " + name);
                ReactionPlayer.getInstance().play(name, c -> {});
                return ok("Playing recording: " + name);
            }
            case "stop": {
                ReactionPlayer.getInstance().stop();
                return ok("Reaction playback stopped.");
            }
            default:
                return error("Unknown record action: " + action);
        }
    }

    // ────────────── helpers ──────────────

    public static JsonObject ok(Object data) {
        JsonObject o = new JsonObject();
        o.addProperty("ok", true);
        if (data instanceof JsonObject) o.add("data", (JsonObject) data);
        else if (data instanceof String) o.addProperty("data", (String) data);
        else if (data instanceof Boolean) o.addProperty("data", (Boolean) data);
        else if (data instanceof Number) o.addProperty("data", (Number) data);
        return o;
    }

    public static JsonObject error(String msg) {
        JsonObject o = new JsonObject();
        o.addProperty("ok", false);
        o.addProperty("error", msg);
        return o;
    }

    private static String safeStr(JsonObject o, String key) {
        if (o == null || !o.has(key) || !o.get(key).isJsonPrimitive()) return "";
        return o.get(key).getAsString();
    }

    private static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static String keyName(int code) {
        try {
            return com.skyblocklite.util.KeyUtil.getKeyName(code);
        } catch (Throwable t) {
            return "code" + code;
        }
    }

    private static boolean isInSkyblock(MinecraftClient mc) {
        try {
            if (mc.world == null) return false;
            Scoreboard sb = mc.world.getScoreboard();
            if (sb == null) return false;
            ScoreboardObjective obj = sb.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
            if (obj == null) return false;
            Text display = obj.getDisplayName();
            String title = display == null ? "" : display.getString();
            return title.replaceAll("(?i)§[0-9a-fk-or]", "").toLowerCase().contains("skyblock");
        } catch (Throwable t) {
            return false;
        }
    }

    private static String settingType(Setting<?> s) {
        if (s instanceof BooleanSetting) return "boolean";
        if (s instanceof DoubleSetting) return "double";
        if (s instanceof IntegerSetting) return "integer";
        if (s instanceof EnumSetting) return "enum";
        if (s instanceof ColorSetting) return "color";
        if (s instanceof StringSetting) return "string";
        if (s instanceof StringListSetting) return "stringlist";
        return "unknown";
    }

    private static JsonElement settingToJson(Setting<?> s) {
        try {
            if (s instanceof BooleanSetting) return new JsonPrimitive(((BooleanSetting) s).getValue());
            if (s instanceof DoubleSetting) return new JsonPrimitive(((DoubleSetting) s).getValue());
            if (s instanceof IntegerSetting) return new JsonPrimitive(((IntegerSetting) s).getValue());
            if (s instanceof EnumSetting) return new JsonPrimitive(((EnumSetting<?>) s).getValue().name());
            if (s instanceof ColorSetting) return new JsonPrimitive(((ColorSetting) s).getValue());
            if (s instanceof StringSetting) return new JsonPrimitive(((StringSetting) s).getValue());
            if (s instanceof StringListSetting) return new JsonPrimitive(((StringListSetting) s).getValue());
        } catch (Throwable ignored) {}
        return JsonNull.INSTANCE;
    }

    private static void addRange(JsonObject so, Setting<?> s) {
        if (s instanceof DoubleSetting) {
            DoubleSetting d = (DoubleSetting) s;
            so.addProperty("min", d.getMinimum());
            so.addProperty("max", d.getMaximum());
        } else if (s instanceof IntegerSetting) {
            IntegerSetting i = (IntegerSetting) s;
            so.addProperty("min", i.getMinimum());
            so.addProperty("max", i.getMaximum());
        } else if (s instanceof EnumSetting) {
            JsonArray modes = new JsonArray();
            for (Enum<?> e : ((EnumSetting<?>) s).getModes()) modes.add(e.name());
            so.add("modes", modes);
        } else if (s instanceof StringListSetting) {
            JsonArray modes = new JsonArray();
            for (String m : ((StringListSetting) s).getModes()) modes.add(m);
            so.add("modes", modes);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static boolean applySetting(Setting<?> s, String valStr) {
        try {
            if (s instanceof BooleanSetting) {
                ((BooleanSetting) s).setValue(parseBool(valStr));
                return true;
            } else if (s instanceof DoubleSetting) {
                ((DoubleSetting) s).setValue(Double.parseDouble(valStr));
                return true;
            } else if (s instanceof IntegerSetting) {
                ((IntegerSetting) s).setValue(Integer.parseInt(valStr));
                return true;
            } else if (s instanceof EnumSetting) {
                EnumSetting es = (EnumSetting) s;
                for (Enum<?> mode : (Enum<?>[]) es.getModes().toArray(new Enum[0])) {
                    if (mode.name().equalsIgnoreCase(valStr)) { es.setValue(mode); return true; }
                }
                return false;
            } else if (s instanceof ColorSetting) {
                ((ColorSetting) s).setValue((int) Long.parseLong(valStr.replace("#", ""), 16));
                return true;
            } else if (s instanceof StringSetting) {
                ((StringSetting) s).setValue(valStr);
                return true;
            } else if (s instanceof StringListSetting) {
                ((StringListSetting) s).setValue(valStr);
                return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static boolean parseBool(String v) {
        if (v == null) return false;
        v = v.trim().toLowerCase();
        return v.equals("true") || v.equals("on") || v.equals("1") || v.equals("yes");
    }

    // ────────────── disconnect (manual trigger) ──────────────

    private JsonObject disconnect(JsonObject req) {
        // Trigger actual disconnect (DisconnectFailsafe will be invoked naturally)
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.getNetworkHandler() == null) {
            return error("Not connected to a server.");
        }

        // Actual disconnect - triggers DisconnectFailsafe naturally
        mc.getNetworkHandler().getConnection().disconnect(
            Text.of("Manual disconnect from remote control")
        );

        return ok("Disconnected; DisconnectFailsafe will handle reconnect");
    }

    // ────────────── config (remote config control) ──────────────

    private JsonObject config(JsonObject req) {
        String action = safeStr(req, "action");

        // Query current config
        if (action.isEmpty()) {
            JsonObject d = new JsonObject();
            d.addProperty("enabled", config.enabled);
            d.addProperty("port", config.port);
            d.addProperty("token", config.token);
            d.addProperty("allowChat", config.allowChat);
            d.addProperty("pushGameChat", config.pushGameChat);
            d.addProperty("autoScreenshotOnFailsafe", config.autoScreenshotOnFailsafe);
            return ok(d);
        }

        // Set config values
        if (action.equals("set")) {
            boolean needRestart = false;

            if (req.has("enabled")) {
                boolean newEnabled = parseBool(safeStr(req, "enabled"));
                if (config.enabled != newEnabled) needRestart = true;
                config.enabled = newEnabled;
            }
            if (req.has("port")) {
                try {
                    int newPort = Integer.parseInt(safeStr(req, "port"));
                    if (config.port != newPort) needRestart = true;
                    config.port = newPort;
                } catch (NumberFormatException e) {
                    return error("Invalid port number");
                }
            }
            if (req.has("token")) {
                config.token = safeStr(req, "token");
            }
            if (req.has("pushGameChat")) {
                config.pushGameChat = parseBool(safeStr(req, "pushGameChat"));
            }
            if (req.has("allowChat")) {
                config.allowChat = parseBool(safeStr(req, "allowChat"));
            }
            if (req.has("autoScreenshotOnFailsafe")) {
                config.autoScreenshotOnFailsafe = parseBool(safeStr(req, "autoScreenshotOnFailsafe"));
            }

            // Persist config to file
            ConfigManager.getInstance().saveConfig();

            // Restart WebSocket server if enabled/port changed
            if (needRestart) {
                RemoteControlManager.init(config);
            }

            JsonObject d = new JsonObject();
            d.addProperty("enabled", config.enabled);
            d.addProperty("port", config.port);
            d.addProperty("allowChat", config.allowChat);
            d.addProperty("pushGameChat", config.pushGameChat);
            d.addProperty("autoScreenshotOnFailsafe", config.autoScreenshotOnFailsafe);
            return ok(d);
        }

        return error("Unknown config action: " + action);
    }
}
