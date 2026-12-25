package android.graphics;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Minimal JVM unit-test stub for android.graphics.Color (src/test only). */
public class Color {
    public static final int BLACK = 0xFF000000;
    public static final int DKGRAY = 0xFF444444;
    public static final int GRAY = 0xFF888888;
    public static final int LTGRAY = 0xFFCCCCCC;
    public static final int WHITE = 0xFFFFFFFF;
    public static final int RED = 0xFFFF0000;
    public static final int GREEN = 0xFF00FF00;
    public static final int BLUE = 0xFF0000FF;
    public static final int YELLOW = 0xFFFFFF00;
    public static final int CYAN = 0xFF00FFFF;
    public static final int MAGENTA = 0xFFFF00FF;
    public static final int TRANSPARENT = 0;

    private static final Map<String, Integer> NAMED = new HashMap<>();
    static {
        NAMED.put("black", BLACK);
        NAMED.put("darkgray", DKGRAY);
        NAMED.put("gray", GRAY);
        NAMED.put("lightgray", LTGRAY);
        NAMED.put("white", WHITE);
        NAMED.put("red", RED);
        NAMED.put("green", GREEN);
        NAMED.put("blue", BLUE);
        NAMED.put("yellow", YELLOW);
        NAMED.put("cyan", CYAN);
        NAMED.put("magenta", MAGENTA);
        NAMED.put("aqua", 0xFF00FFFF);
        NAMED.put("fuchsia", 0xFFFF00FF);
        NAMED.put("darkgrey", DKGRAY);
        NAMED.put("grey", GRAY);
        NAMED.put("lightgrey", LTGRAY);
        NAMED.put("lime", 0xFF00FF00);
        NAMED.put("maroon", 0xFF800000);
        NAMED.put("navy", 0xFF000080);
        NAMED.put("olive", 0xFF808000);
        NAMED.put("purple", 0xFF800080);
        NAMED.put("silver", 0xFFC0C0C0);
        NAMED.put("teal", 0xFF008080);
    }

    public static int alpha(int color) {
        return color >>> 24;
    }

    public static int red(int color) {
        return (color >> 16) & 0xFF;
    }

    public static int green(int color) {
        return (color >> 8) & 0xFF;
    }

    public static int blue(int color) {
        return color & 0xFF;
    }

    public static int rgb(int red, int green, int blue) {
        return 0xFF000000 | ((red & 0xFF) << 16) | ((green & 0xFF) << 8) | (blue & 0xFF);
    }

    public static int argb(int alpha, int red, int green, int blue) {
        return ((alpha & 0xFF) << 24) | ((red & 0xFF) << 16) | ((green & 0xFF) << 8) | (blue & 0xFF);
    }

    public static int parseColor(String colorString) {
        if (colorString == null || colorString.isEmpty()) {
            throw new IllegalArgumentException("Empty color string");
        }
        if (colorString.charAt(0) == '#') {
            long color = Long.parseLong(colorString.substring(1), 16);
            if (colorString.length() == 7) {
                color |= 0xFF000000L;
            } else if (colorString.length() != 9) {
                throw new IllegalArgumentException("Unknown color: " + colorString);
            }
            return (int) color;
        }
        Integer named = NAMED.get(colorString.toLowerCase(Locale.ROOT));
        if (named != null) {
            return named;
        }
        throw new IllegalArgumentException("Unknown color: " + colorString);
    }

    public static void colorToHSV(int color, float[] hsv) {
        float r = red(color) / 255f;
        float g = green(color) / 255f;
        float b = blue(color) / 255f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float delta = max - min;
        float h = 0f;
        if (delta != 0f) {
            if (max == r) {
                h = 60f * (((g - b) / delta) % 6f);
            } else if (max == g) {
                h = 60f * (((b - r) / delta) + 2f);
            } else {
                h = 60f * (((r - g) / delta) + 4f);
            }
            if (h < 0f) h += 360f;
        }
        float s = max == 0f ? 0f : delta / max;
        hsv[0] = h;
        hsv[1] = s;
        hsv[2] = max;
    }

    public static int HSVToColor(int alpha, float[] hsv) {
        float h = ((hsv[0] % 360f) + 360f) % 360f;
        float s = Math.max(0f, Math.min(1f, hsv[1]));
        float v = Math.max(0f, Math.min(1f, hsv[2]));
        float c = v * s;
        float x = c * (1f - Math.abs((h / 60f) % 2f - 1f));
        float m = v - c;
        float r, g, b;
        if (h < 60f) { r = c; g = x; b = 0f; }
        else if (h < 120f) { r = x; g = c; b = 0f; }
        else if (h < 180f) { r = 0f; g = c; b = x; }
        else if (h < 240f) { r = 0f; g = x; b = c; }
        else if (h < 300f) { r = x; g = 0f; b = c; }
        else { r = c; g = 0f; b = x; }
        return argb(
            alpha,
            Math.round((r + m) * 255f),
            Math.round((g + m) * 255f),
            Math.round((b + m) * 255f)
        );
    }
}
