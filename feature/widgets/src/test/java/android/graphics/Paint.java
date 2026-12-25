package android.graphics;

/** Minimal JVM unit-test stub for android.graphics.Paint (src/test only). */
public class Paint {
    public static final int ANTI_ALIAS_FLAG = 1;

    private float textSize = 12f;
    private float letterSpacing = 0f;
    private Typeface typeface = Typeface.DEFAULT;

    public Paint() {}

    public Paint(int flags) {}

    public float getTextSize() {
        return textSize;
    }

    public void setTextSize(float textSize) {
        this.textSize = textSize;
    }

    public float getLetterSpacing() {
        return letterSpacing;
    }

    public void setLetterSpacing(float letterSpacing) {
        this.letterSpacing = letterSpacing;
    }

    public Typeface getTypeface() {
        return typeface;
    }

    public Typeface setTypeface(Typeface typeface) {
        this.typeface = typeface;
        return typeface;
    }

    public float measureText(String text) {
        if (text == null || text.isEmpty()) return 0f;
        return text.length() * textSize * (0.55f + letterSpacing);
    }
}
