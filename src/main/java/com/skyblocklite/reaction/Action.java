package com.skyblocklite.reaction;

/**
 * A single recorded action on the unified reaction timeline.
 * Time is in milliseconds relative to the start of the recording.
 *
 * Format on disk (.sblreact):
 *   <timeMs>;<type>;<a>;<b>;<c>
 * where a/b/c meaning depends on type:
 *   KEY   -> a=keyName, b=pressed(true/false)
 *   MOUSE -> a=buttonName(left/right/middle), b=pressed(true/false)
 *   CHAT  -> a=fullMessage (may contain spaces; semicolons are escaped)
 *   ROT   -> a=yawDelta(float), b=pitchDelta(float)
 *   END   -> (no payload)
 */
public final class Action {
    public enum Type { KEY, MOUSE, CHAT, ROT, END }

    public final long timeMs;
    public final Type type;
    public final String a;
    public final String b;
    public final String c;

    public Action(long timeMs, Type type, String a, String b, String c) {
        this.timeMs = timeMs;
        this.type = type;
        this.a = a == null ? "" : a;
        this.b = b == null ? "" : b;
        this.c = c == null ? "" : c;
    }

    public static Action key(long t, String name, boolean pressed) {
        return new Action(t, Type.KEY, name, String.valueOf(pressed), "");
    }

    public static Action mouse(long t, String button, boolean pressed) {
        return new Action(t, Type.MOUSE, button, String.valueOf(pressed), "");
    }

    public static Action chat(long t, String message) {
        return new Action(t, Type.CHAT, escape(message), "", "");
    }

    public static Action rot(long t, float yawDelta, float pitchDelta) {
        return new Action(t, Type.ROT, String.valueOf(yawDelta), String.valueOf(pitchDelta), "");
    }

    public static Action end(long t) {
        return new Action(t, Type.END, "", "", "");
    }

    public boolean pressed() {
        return Boolean.parseBoolean(b);
    }

    public float yawDelta() {
        return Float.parseFloat(a);
    }

    public float pitchDelta() {
        return Float.parseFloat(b);
    }

    public String message() {
        return unescape(a);
    }

    public String serialize() {
        return timeMs + ";" + type.name() + ";" + escape(a) + ";" + escape(b) + ";" + escape(c);
    }

    public static Action deserialize(String line) {
        String[] parts = splitFixed(line, 5);
        long t = Long.parseLong(parts[0]);
        Type ty = Type.valueOf(parts[1]);
        return new Action(t, ty, unescape(parts[2]), unescape(parts[3]), unescape(parts[4]));
    }

    private static String escape(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace(";", "\\;").replace("\n", "\\n");
    }

    private static String unescape(String s) {
        if (s == null || s.isEmpty()) return "";
        StringBuilder sb = new StringBuilder(s.length());
        boolean esc = false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (esc) {
                switch (ch) {
                    case '\\' -> sb.append('\\');
                    case ';' -> sb.append(';');
                    case 'n' -> sb.append('\n');
                    default -> sb.append(ch);
                }
                esc = false;
            } else if (ch == '\\') {
                esc = true;
            } else {
                sb.append(ch);
            }
        }
        return sb.toString();
    }

    private static String[] splitFixed(String line, int n) {
        String[] out = new String[n];
        int idx = 0;
        int start = 0;
        boolean esc = false;
        for (int i = 0; i < line.length() && idx < n - 1; i++) {
            char ch = line.charAt(i);
            if (esc) { esc = false; continue; }
            if (ch == '\\') { esc = true; continue; }
            if (ch == ';') {
                out[idx++] = line.substring(start, i);
                start = i + 1;
            }
        }
        out[idx] = line.substring(start);
        while (idx + 1 < n) out[++idx] = "";
        return out;
    }
}
