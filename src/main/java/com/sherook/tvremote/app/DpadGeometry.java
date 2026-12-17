package com.sherook.tvremote.app;

/**
 * Where the D-pad's parts sit, in one place, so the drawing and the hit test cannot disagree.
 *
 * <p>The disc is a circle of {@link #size} dp. The OK button sits in the middle, the ring runs around
 * the edge, and each arrow sits on the line between the OK button and the ring: never under the OK
 * button, never against the ring.
 */
public final class DpadGeometry {
    public static final int UP = 0;
    public static final int DOWN = 1;
    public static final int LEFT = 2;
    public static final int RIGHT = 3;
    public static final int OK = 4;
    public static final int NONE = -1;

    public final float size;
    public final float radius;
    public final float okRadius;
    public final float arrowDistance;
    public final float arrowGlyph;
    public final float ringStroke;

    private DpadGeometry(float size) {
        this.size = size;
        this.radius = size / 2f;
        this.okRadius = size * 0.19f;
        this.arrowGlyph = size * 0.114f;
        this.arrowDistance = (okRadius + radius) / 2f;
        this.ringStroke = Math.max(1.5f, size * 0.006f);
    }

    public static DpadGeometry of(float sizeDp) {
        return new DpadGeometry(sizeDp);
    }

    /** Centre of one arrow, relative to the disc centre. */
    public float arrowX(int direction, float centerX) {
        if (direction == LEFT) {
            return centerX - arrowDistance;
        }
        if (direction == RIGHT) {
            return centerX + arrowDistance;
        }
        return centerX;
    }

    public float arrowY(int direction, float centerY) {
        if (direction == UP) {
            return centerY - arrowDistance;
        }
        if (direction == DOWN) {
            return centerY + arrowDistance;
        }
        return centerY;
    }

    /** The gap between the OK button's edge and an arrow's nearest edge. */
    public float gapFromOk() {
        return arrowDistance - arrowGlyph / 2f - okRadius;
    }

    /** The gap between an arrow's outer edge and the inside of the ring. */
    public float gapFromRing() {
        return (radius - ringStroke) - (arrowDistance + arrowGlyph / 2f);
    }

    /**
     * Which control a touch lands on: an arrow, the OK button, or nothing.
     *
     * @param x touch x in the view's coordinates
     * @param y touch y in the view's coordinates
     */
    public int hitTest(float x, float y, float centerX, float centerY) {
        float dx = x - centerX;
        float dy = y - centerY;
        float distance = (float) Math.sqrt(dx * dx + dy * dy);
        if (distance <= okRadius) {
            return OK;
        }
        if (distance > radius) {
            return NONE;
        }
        if (Math.abs(dx) > Math.abs(dy)) {
            return dx < 0 ? LEFT : RIGHT;
        }
        return dy < 0 ? UP : DOWN;
    }
}
