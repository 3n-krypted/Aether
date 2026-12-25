package android.graphics;

/** Minimal JVM unit-test stub for android.graphics.Typeface (src/test only). */
public class Typeface {
    public static final int NORMAL = 0;
    public static final int BOLD = 1;
    public static final Typeface DEFAULT = new Typeface("default", NORMAL);

    public final String family;
    public final int style;

    private Typeface(String family, int style) {
        this.family = family;
        this.style = style;
    }

    public static Typeface create(Typeface family, int style) {
        return new Typeface(family != null ? family.family : "default", style);
    }

    public static Typeface create(String familyName, int style) {
        return new Typeface(familyName != null ? familyName : "default", style);
    }
}
