package com.sherook.tvremote.app;

/**
 * Shrinks a label until it fits, instead of clipping it.
 *
 * <p>A chip has a fixed width and a font name can be longer than it. Rather than ellipsizing (which
 * clips) the label is set in the largest size that still fits, down to a readable floor.
 */
public final class TextFit {
    /** Measures the rendered width of the text at a given text size, in pixels. */
    public interface Measurer {
        float widthAt(float sizeSp);
    }

    private TextFit() {
    }

    /**
     * The largest text size, at or below {@code startSp}, whose width fits {@code availablePx}.
     * Returns {@code minSp} when nothing fits.
     */
    public static float sizeFor(Measurer measurer, float startSp, float minSp, float step,
            float availablePx) {
        for (float size = startSp; size > minSp; size -= step) {
            if (measurer.widthAt(size) <= availablePx) {
                return size;
            }
        }
        return minSp;
    }

    /** True when the text still overflows at the floor size, which means the label must be shorter. */
    public static boolean overflowsAtMinimum(Measurer measurer, float minSp, float availablePx) {
        return measurer.widthAt(minSp) > availablePx;
    }
}
