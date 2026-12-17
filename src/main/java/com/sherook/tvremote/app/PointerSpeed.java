package com.sherook.tvremote.app;

/**
 * Turns a finger drag into D-pad steps at the user's chosen speed.
 *
 * <p>The TV protocol has no pointer, so the touch page walks the focus: a drag of one step's worth of
 * pixels is one press. The old code sent a step only when a single touch event moved further than a
 * whole step, and threw the rest of the movement away, so slow drags moved nothing at all and every
 * drag felt slow. This keeps the remainder, applies a sensitivity multiplier, and lets one frame emit
 * several steps.
 */
public final class PointerSpeed {
    public static final float MIN = 0.5f;
    public static final float MAX = 10f;
    public static final float DEFAULT = 3f;

    private final float stepPx;
    private float carryX;
    private float carryY;

    public PointerSpeed(float stepPx) {
        this.stepPx = Math.max(1f, stepPx);
    }

    /**
     * How many steps this movement is worth, and which axis won.
     *
     * @return a {@link Move} with the axis and the number of steps; steps is 0 when the drag has not
     *         added up to a whole step yet, and the remainder is kept for next time.
     */
    public Move consume(float dx, float dy, float multiplier) {
        float scale = Math.max(MIN, Math.min(MAX, multiplier));
        carryX += dx * scale;
        carryY += dy * scale;
        int stepsX = (int) Math.abs(carryX / stepPx);
        int stepsY = (int) Math.abs(carryY / stepPx);
        boolean horizontal = Math.abs(carryX) >= Math.abs(carryY);
        int steps = horizontal ? stepsX : stepsY;
        if (steps <= 0) {
            return new Move(horizontal ? Move.AXIS_X : Move.AXIS_Y, 0, horizontal ? carryX : carryY);
        }
        if (horizontal) {
            int sign = carryX > 0 ? 1 : -1;
            carryX -= sign * steps * stepPx;
            return new Move(Move.AXIS_X, sign * steps, carryX);
        }
        int sign = carryY > 0 ? 1 : -1;
        carryY -= sign * steps * stepPx;
        return new Move(Move.AXIS_Y, sign * steps, carryY);
    }

    public void reset() {
        carryX = 0;
        carryY = 0;
    }

    /** One frame's worth of movement: which axis, how many steps, and the sign. */
    public static final class Move {
        public static final int AXIS_X = 0;
        public static final int AXIS_Y = 1;
        public final int axis;
        /** Positive steps move right or down; negative steps move left or up. */
        public final int steps;
        public final float remainder;

        Move(int axis, int steps, float remainder) {
            this.axis = axis;
            this.steps = steps;
            this.remainder = remainder;
        }
    }

    /** How far the cursor travels, in pixels, for a finger travel of {@code fingerPx}. */
    public static float cursorPxPerFingerPx(float multiplier) {
        return Math.max(MIN, Math.min(MAX, multiplier));
    }
}
