package com.skyblocklite.util;

public class ColorUtil {

    public static int rgba(int r, int g, int b, int a) {
        return (a << 24) | ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
    }

    public static int rgb(int r, int g, int b) {
        return rgba(r, g, b, 255);
    }

    public static int withAlpha(int rgb, int alpha) {
        return (rgb & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    public static int lerp(int c1, int c2, float t) {
        int r = (int) (red(c1) + (red(c2) - red(c1)) * t);
        int g = (int) (green(c1) + (green(c2) - green(c1)) * t);
        int b = (int) (blue(c1) + (blue(c2) - blue(c1)) * t);
        int a = (int) (alpha(c1) + (alpha(c2) - alpha(c1)) * t);
        return rgba(r, g, b, a);
    }

    public static int red(int color)   { return (color >> 16) & 0xFF; }
    public static int green(int color) { return (color >> 8)  & 0xFF; }
    public static int blue(int color)  { return color & 0xFF; }
    public static int alpha(int color) { return (color >> 24) & 0xFF; }
}