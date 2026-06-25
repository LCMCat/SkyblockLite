package com.skyblocklite.util;

import org.lwjgl.glfw.GLFW;

public final class KeyUtil {

    private KeyUtil() {}

    public static int getKeyCode(String name) {
        if (name == null || name.isEmpty()) return -1;
        String s = name.toUpperCase();

        if (s.length() == 1) {
            char c = s.charAt(0);
            if (c >= 'A' && c <= 'Z') return GLFW.GLFW_KEY_A + (c - 'A');
            if (c >= '0' && c <= '9') return GLFW.GLFW_KEY_0 + (c - '0');
        }

        switch (s) {
            case "SPACE": case "SPC": return GLFW.GLFW_KEY_SPACE;
            case "ENTER": case "RETURN": return GLFW.GLFW_KEY_ENTER;
            case "TAB": return GLFW.GLFW_KEY_TAB;
            case "BACKSPACE": case "BACK": return GLFW.GLFW_KEY_BACKSPACE;
            case "INSERT": return GLFW.GLFW_KEY_INSERT;
            case "DELETE": case "DEL": return GLFW.GLFW_KEY_DELETE;
            case "RIGHT": return GLFW.GLFW_KEY_RIGHT;
            case "LEFT": return GLFW.GLFW_KEY_LEFT;
            case "DOWN": return GLFW.GLFW_KEY_DOWN;
            case "UP": return GLFW.GLFW_KEY_UP;
            case "SHIFT": case "LSHIFT": return GLFW.GLFW_KEY_LEFT_SHIFT;
            case "RSHIFT": return GLFW.GLFW_KEY_RIGHT_SHIFT;
            case "CTRL": case "LCTRL": case "CONTROL": return GLFW.GLFW_KEY_LEFT_CONTROL;
            case "RCTRL": return GLFW.GLFW_KEY_RIGHT_CONTROL;
            case "ALT": case "LALT": return GLFW.GLFW_KEY_LEFT_ALT;
            case "RALT": return GLFW.GLFW_KEY_RIGHT_ALT;
            case "MINUS": return GLFW.GLFW_KEY_MINUS;
            case "EQUAL": case "EQUALS": return GLFW.GLFW_KEY_EQUAL;
            case "SEMICOLON": return GLFW.GLFW_KEY_SEMICOLON;
            case "APOSTROPHE": return GLFW.GLFW_KEY_APOSTROPHE;
            case "COMMA": return GLFW.GLFW_KEY_COMMA;
            case "PERIOD": case "DOT": return GLFW.GLFW_KEY_PERIOD;
            case "SLASH": return GLFW.GLFW_KEY_SLASH;
            case "BACKSLASH": return GLFW.GLFW_KEY_BACKSLASH;
            case "HOME": return GLFW.GLFW_KEY_HOME;
            case "END": return GLFW.GLFW_KEY_END;
            case "PAGEUP": case "PGUP": return GLFW.GLFW_KEY_PAGE_UP;
            case "PAGEDOWN": case "PGDN": return GLFW.GLFW_KEY_PAGE_DOWN;
            case "CAPSLOCK": case "CAPS": return GLFW.GLFW_KEY_CAPS_LOCK;
            case "SCROLLLOCK": return GLFW.GLFW_KEY_SCROLL_LOCK;
            case "NUMLOCK": return GLFW.GLFW_KEY_NUM_LOCK;
            case "ESC": case "ESCAPE": return GLFW.GLFW_KEY_ESCAPE;
            case "F1": return GLFW.GLFW_KEY_F1;
            case "F2": return GLFW.GLFW_KEY_F2;
            case "F3": return GLFW.GLFW_KEY_F3;
            case "F4": return GLFW.GLFW_KEY_F4;
            case "F5": return GLFW.GLFW_KEY_F5;
            case "F6": return GLFW.GLFW_KEY_F6;
            case "F7": return GLFW.GLFW_KEY_F7;
            case "F8": return GLFW.GLFW_KEY_F8;
            case "F9": return GLFW.GLFW_KEY_F9;
            case "F10": return GLFW.GLFW_KEY_F10;
            case "F11": return GLFW.GLFW_KEY_F11;
            case "F12": return GLFW.GLFW_KEY_F12;
            case "F13": return GLFW.GLFW_KEY_F13;
            case "F14": return GLFW.GLFW_KEY_F14;
            case "F15": return GLFW.GLFW_KEY_F15;
            case "F16": return GLFW.GLFW_KEY_F16;
            case "F17": return GLFW.GLFW_KEY_F17;
            case "F18": return GLFW.GLFW_KEY_F18;
            case "F19": return GLFW.GLFW_KEY_F19;
            case "F20": return GLFW.GLFW_KEY_F20;
            case "F21": return GLFW.GLFW_KEY_F21;
            case "F22": return GLFW.GLFW_KEY_F22;
            case "F23": return GLFW.GLFW_KEY_F23;
            case "F24": return GLFW.GLFW_KEY_F24;
            case "F25": return GLFW.GLFW_KEY_F25;
            default: return -1;
        }
    }

    public static String getKeyName(int code) {
        if (code < 0) return "NONE";
        if (code >= GLFW.GLFW_KEY_A && code <= GLFW.GLFW_KEY_Z) {
            return String.valueOf((char) ('A' + (code - GLFW.GLFW_KEY_A)));
        }
        if (code >= GLFW.GLFW_KEY_0 && code <= GLFW.GLFW_KEY_9) {
            return String.valueOf((char) ('0' + (code - GLFW.GLFW_KEY_0)));
        }
        if (code >= GLFW.GLFW_KEY_F1 && code <= GLFW.GLFW_KEY_F25) {
            return "F" + (code - GLFW.GLFW_KEY_F1 + 1);
        }
        switch (code) {
            case GLFW.GLFW_KEY_SPACE: return "SPACE";
            case GLFW.GLFW_KEY_ENTER: return "ENTER";
            case GLFW.GLFW_KEY_TAB: return "TAB";
            case GLFW.GLFW_KEY_BACKSPACE: return "BACKSPACE";
            case GLFW.GLFW_KEY_ESCAPE: return "ESC";
            case GLFW.GLFW_KEY_LEFT_SHIFT: return "LSHIFT";
            case GLFW.GLFW_KEY_RIGHT_SHIFT: return "RSHIFT";
            case GLFW.GLFW_KEY_LEFT_CONTROL: return "LCTRL";
            case GLFW.GLFW_KEY_RIGHT_CONTROL: return "RCTRL";
            case GLFW.GLFW_KEY_LEFT_ALT: return "LALT";
            case GLFW.GLFW_KEY_RIGHT_ALT: return "RALT";
            case GLFW.GLFW_KEY_UP: return "UP";
            case GLFW.GLFW_KEY_DOWN: return "DOWN";
            case GLFW.GLFW_KEY_LEFT: return "LEFT";
            case GLFW.GLFW_KEY_RIGHT: return "RIGHT";
            default: return "KEY_" + code;
        }
    }
}
