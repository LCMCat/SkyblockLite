package com.skyblocklite.command.commands;

import com.skyblocklite.command.Command;
import com.skyblocklite.route.RouteMode;
import com.skyblocklite.route.RoutePlayer;
import com.skyblocklite.route.RouteRecorder;
import com.skyblocklite.route.RouteSettingsHolder;
import com.skyblocklite.route.RouteStore;
import com.skyblocklite.route.Route;
import com.skyblocklite.route.RouteNode;
import com.skyblocklite.util.ChatUtils;

import java.util.List;

public class RouteCmd extends Command {

    public RouteCmd() {
        super("route", "Record and play XZ-node routes.",
                "<name>", "<name> aotv", "<name> <n>", "<name> insert <n>",
                "<name> del <n>", "<name> clear", "<name> save", "<name> delete",
                "stop", "list", "info [name]",
                "play <name>", "pause", "resume", "stop",
                "set <key> <value>", "settings");
    }

    @Override
    public void execute(String[] args) {
        if (args.length < 1) {
            syntaxError();
            return;
        }
        String sub = args[0].toLowerCase();

        switch (sub) {
            case "list"     -> doList();
            case "stop"     -> doStopPlaying();
            case "pause"    -> RoutePlayer.getInstance().pause();
            case "resume"   -> RoutePlayer.getInstance().resume();
            case "play"     -> doPlay(args);
            case "info"     -> doInfo(args);
            case "set"      -> doSet(args);
            case "settings" -> doSettings();
            default         -> doRecordOrEdit(args);
        }
    }

    // ────────────── playback ──────────────

    private void doPlay(String[] args) {
        if (args.length < 2) {
            syntaxError();
            return;
        }
        RoutePlayer.getInstance().play(args[1]);
    }

    private void doStopPlaying() {
        // If a route is being recorded, stop recording; otherwise stop playback.
        if (RouteRecorder.getInstance().isRecording()) {
            RouteRecorder.getInstance().stop();
        } else {
            RoutePlayer.getInstance().stop();
        }
    }

    // ────────────── listing / info ──────────────

    private void doList() {
        List<String> names = RouteStore.listNames();
        if (names.isEmpty()) {
            ChatUtils.send("No routes found in " + RouteStore.getRoutesDir());
        } else {
            ChatUtils.send("\u00a7aRoutes (" + names.size() + "):");
            for (String n : names) {
                String mode = "NORMAL";
                int nodes = 0;
                try {
                    Route r = RouteStore.load(n);
                    if (r != null) {
                        mode = r.getMode().name();
                        nodes = r.size();
                    }
                } catch (Exception ignored) {}
                ChatUtils.send("  \u00a77- " + n + "  [" + mode + ", " + nodes + " nodes]");
            }
        }
    }

    private void doInfo(String[] args) {
        if (args.length >= 2) {
            String name = args[1];
            try {
                Route r = RouteStore.load(name);
                if (r == null) {
                    ChatUtils.sendError("No such route: " + name);
                    return;
                }
                ChatUtils.send("\u00a7aRoute \u00a7f" + name + "\u00a7a mode=" + r.getMode()
                        + " nodes=" + r.size());
                if (r.size() > 0) {
                    ChatUtils.send("\u00a77  first=(" + fmt(r.get(0).x) + ", " + fmt(r.get(0).z) + ")");
                    RouteNode ln = r.get(r.size() - 1);
                    ChatUtils.send("\u00a77  last=(" + fmt(ln.x) + ", " + fmt(ln.z) + ")");
                }
            } catch (Exception e) {
                ChatUtils.sendError("Failed to read route: " + e.getMessage());
            }
            return;
        }
        RouteRecorder.getInstance().info();
    }

    // ────────────── settings ──────────────

    private void doSet(String[] args) {
        if (args.length < 3) {
            syntaxError();
            return;
        }
        String key = args[1];
        String value = args[2];
        boolean ok = RouteSettingsHolder.getSettings().set(key, value);
        if (ok) {
            RouteSettingsHolder.markDirty();
            ChatUtils.sendSuccess("route " + key + " = " + value + "  ("
                    + RouteSettingsHolder.getSettings().describe() + ")");
        } else {
            ChatUtils.sendError("Unknown setting or bad value: " + key + " " + value
                    + "\n\u00a77keys: sprint, render, loop, tolerance, pitch");
        }
    }

    private void doSettings() {
        ChatUtils.send("\u00a7aRoute settings: \u00a7f"
                + RouteSettingsHolder.getSettings().describe());
        ChatUtils.send("\u00a77  .route set <key> <value>  (sprint|render|loop|tolerance|pitch)");
    }

    // ────────────── recording / editing ──────────────

    private void doRecordOrEdit(String[] args) {
        // args[0] is the route name
        String name = args[0];

        // special: "<name> delete" deletes the saved file
        if (args.length >= 2 && args[1].equalsIgnoreCase("delete")) {
            if (RouteStore.delete(name)) {
                ChatUtils.sendSuccess("Deleted route file: " + name);
            } else {
                ChatUtils.sendError("No such route file: " + name);
            }
            return;
        }

        // "<name> save" saves the in-memory route
        if (args.length >= 2 && args[1].equalsIgnoreCase("save")) {
            ensureRecording(name);
            RouteRecorder.getInstance().save();
            return;
        }

        // "<name> clear"
        if (args.length >= 2 && args[1].equalsIgnoreCase("clear")) {
            ensureRecording(name);
            RouteRecorder.getInstance().clear();
            return;
        }

        // "<name> insert <n>"
        if (args.length >= 3 && args[1].equalsIgnoreCase("insert")) {
            Integer n = parseInt(args[2]);
            if (n == null) { syntaxError(); return; }
            ensureRecording(name);
            RouteRecorder.getInstance().insertNode(n,
                    RouteRecorder.currentPlayerX(), RouteRecorder.currentPlayerZ());
            return;
        }

        // "<name> del <n>"
        if (args.length >= 3 && args[1].equalsIgnoreCase("del")) {
            Integer n = parseInt(args[2]);
            if (n == null) { syntaxError(); return; }
            ensureRecording(name);
            RouteRecorder.getInstance().deleteNode(n);
            return;
        }

        // "<name> aotv" -> start new route in AOTV mode
        if (args.length >= 2 && args[1].equalsIgnoreCase("aotv")) {
            RouteRecorder.getInstance().start(name, RouteMode.AOTV);
            return;
        }

        // "<name> <n>" -> set node n to current position
        if (args.length >= 2) {
            Integer n = parseInt(args[1]);
            if (n == null) { syntaxError(); return; }
            ensureRecording(name);
            RouteRecorder.getInstance().setNode(n,
                    RouteRecorder.currentPlayerX(), RouteRecorder.currentPlayerZ());
            return;
        }

        // bare "<name>" -> start/continue recording in NORMAL mode
        RouteRecorder.getInstance().start(name, RouteMode.NORMAL);
    }

    private void ensureRecording(String name) {
        RouteRecorder rec = RouteRecorder.getInstance();
        if (!rec.isRecording()) {
            rec.start(name, RouteMode.NORMAL);
            return;
        }
        if (!rec.getEditing().getName().equalsIgnoreCase(name)) {
            ChatUtils.sendError("Already recording a different route: "
                    + rec.getEditing().getName() + ". Use .route stop first.");
            return;
        }
    }

    private Integer parseInt(String s) {
        try { return Integer.parseInt(s); } catch (Exception e) { return null; }
    }

    private static String fmt(double v) {
        return String.format("%.2f", v);
    }
}
