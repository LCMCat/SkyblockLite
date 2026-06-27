package com.skyblocklite.route;

/**
 * Tunable parameters for route playback.
 * NORMAL fields apply to NORMAL playback; AOTV fields apply to AOTV playback.
 * Persisted via ConfigManager (routeSettings field).
 */
public class RouteSettings {

    // ────────────── NORMAL ──────────────
    public boolean sprint = true;
    public boolean render = true;
    public boolean loop = false;
    public double tolerance = 0.5;
    public double pitch = -10.0;

    // ────────────── AOTV ──────────────
    /** Horizontal (xz) arrival tolerance for AOTV nodes. Aiming at a block face
     *  lands the player beside the block, so this is larger than NORMAL tolerance. */
    public double aotvTolerance = 2.5;
    /** Ticks to wait after firing AOTV before assuming teleport failed. */
    public int aotvArrivalTimeout = 40;
    /** Max retry attempts for a single AOTV node before giving up. */
    public int aotvRetries = 3;

    public transient boolean dirty = false;

    public RouteSettings copy() {
        RouteSettings s = new RouteSettings();
        s.sprint = sprint;
        s.render = render;
        s.loop = loop;
        s.tolerance = tolerance;
        s.pitch = pitch;
        s.aotvTolerance = aotvTolerance;
        s.aotvArrivalTimeout = aotvArrivalTimeout;
        s.aotvRetries = aotvRetries;
        return s;
    }

    public void applyFrom(RouteSettings other) {
        sprint = other.sprint;
        render = other.render;
        loop = other.loop;
        tolerance = other.tolerance;
        pitch = other.pitch;
        aotvTolerance = other.aotvTolerance;
        aotvArrivalTimeout = other.aotvArrivalTimeout;
        aotvRetries = other.aotvRetries;
    }

    public boolean set(String key, String value) {
        try {
            switch (key.toLowerCase()) {
                case "sprint" -> { sprint = parseBool(value); dirty = true; return true; }
                case "render" -> { render = parseBool(value); dirty = true; return true; }
                case "loop"   -> { loop = parseBool(value); dirty = true; return true; }
                case "tolerance" -> { tolerance = Double.parseDouble(value); dirty = true; return true; }
                case "pitch" -> { pitch = Double.parseDouble(value); dirty = true; return true; }
                case "aotvtolerance" -> { aotvTolerance = Double.parseDouble(value); dirty = true; return true; }
                case "aotvarrivaltimeout" -> { aotvArrivalTimeout = Integer.parseInt(value); dirty = true; return true; }
                case "aotvretries" -> { aotvRetries = Integer.parseInt(value); dirty = true; return true; }
                default -> { return false; }
            }
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean parseBool(String v) {
        if (v == null) return false;
        v = v.trim().toLowerCase();
        return v.equals("true") || v.equals("on") || v.equals("1") || v.equals("yes");
    }

    public String describe() {
        return String.format(
                "sprint=%b render=%b loop=%b tolerance=%.2f pitch=%.1f | aotvTolerance=%.2f aotvTimeout=%d aotvRetries=%d",
                sprint, render, loop, tolerance, pitch,
                aotvTolerance, aotvArrivalTimeout, aotvRetries);
    }
}
