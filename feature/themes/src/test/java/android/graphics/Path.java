package android.graphics;

import java.util.ArrayList;
import java.util.List;

/**
 * Minimal pure-JVM stub of android.graphics.Path for unit testing
 * MtzStudioEngine.buildAppleG2SquirclePath without Robolectric.
 */
public class Path {

    public enum Direction {
        CW,
        CCW
    }

    public static final class Op {
        public final String kind;
        public final float[] args;

        Op(String kind, float... args) {
            this.kind = kind;
            this.args = args;
        }
    }

    public final List<Op> ops = new ArrayList<>();
    public boolean closed = false;

    public void moveTo(float x, float y) {
        ops.add(new Op("moveTo", x, y));
    }

    public void lineTo(float x, float y) {
        ops.add(new Op("lineTo", x, y));
    }

    public void cubicTo(float x1, float y1, float x2, float y2, float x3, float y3) {
        ops.add(new Op("cubicTo", x1, y1, x2, y2, x3, y3));
    }

    public void arcTo(
        float left,
        float top,
        float right,
        float bottom,
        float startAngle,
        float sweepAngle,
        boolean forceMoveTo
    ) {
        ops.add(new Op("arcTo", left, top, right, bottom, startAngle, sweepAngle, forceMoveTo ? 1f : 0f));
    }

    public void addRoundRect(
        float left,
        float top,
        float right,
        float bottom,
        float rx,
        float ry,
        Direction dir
    ) {
        ops.add(new Op("addRoundRect", left, top, right, bottom, rx, ry, dir == Direction.CW ? 0f : 1f));
    }

    public void close() {
        closed = true;
        ops.add(new Op("close"));
    }
}
