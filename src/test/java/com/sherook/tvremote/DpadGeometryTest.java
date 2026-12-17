package com.sherook.tvremote;

import com.sherook.tvremote.app.DpadGeometry;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * The arrows must sit between the OK button and the ring, and the hit test must agree with where
 * they are drawn.
 */
public class DpadGeometryTest {
    private static final float[] SIZES = {220f, 280f, 340f};

    @Test
    public void arrowsSitBetweenTheOkButtonAndTheRing() {
        for (float size : SIZES) {
            DpadGeometry g = DpadGeometry.of(size);
            assertTrue(size + ": arrow overlaps the OK button (" + g.gapFromOk() + ")",
                    g.gapFromOk() >= size * 0.03f);
            assertTrue(size + ": arrow touches the ring (" + g.gapFromRing() + ")",
                    g.gapFromRing() >= size * 0.02f);
            assertTrue(size + ": arrow must be big enough to read", g.arrowGlyph >= size * 0.10f);
            assertTrue(size + ": arrow must not crowd the disc", g.arrowGlyph <= size * 0.14f);
        }
    }

    @Test
    public void everyArrowIsCentredInItsQuadrant() {
        for (float size : SIZES) {
            DpadGeometry g = DpadGeometry.of(size);
            float cx = size / 2f;
            float cy = size / 2f;
            assertEquals(cx, g.arrowX(DpadGeometry.UP, cx), 0.01f);
            assertEquals(cy - g.arrowDistance, g.arrowY(DpadGeometry.UP, cy), 0.01f);
            assertEquals(cx, g.arrowX(DpadGeometry.DOWN, cx), 0.01f);
            assertEquals(cy + g.arrowDistance, g.arrowY(DpadGeometry.DOWN, cy), 0.01f);
            assertEquals(cx - g.arrowDistance, g.arrowX(DpadGeometry.LEFT, cx), 0.01f);
            assertEquals(cy, g.arrowY(DpadGeometry.LEFT, cy), 0.01f);
            assertEquals(cx + g.arrowDistance, g.arrowX(DpadGeometry.RIGHT, cx), 0.01f);
        }
    }

    @Test
    public void theHitTestAgreesWithTheDrawing() {
        for (float size : SIZES) {
            DpadGeometry g = DpadGeometry.of(size);
            float cx = size / 2f;
            float cy = size / 2f;
            assertEquals(DpadGeometry.UP, g.hitTest(g.arrowX(DpadGeometry.UP, cx),
                    g.arrowY(DpadGeometry.UP, cy), cx, cy));
            assertEquals(DpadGeometry.DOWN, g.hitTest(g.arrowX(DpadGeometry.DOWN, cx),
                    g.arrowY(DpadGeometry.DOWN, cy), cx, cy));
            assertEquals(DpadGeometry.LEFT, g.hitTest(g.arrowX(DpadGeometry.LEFT, cx),
                    g.arrowY(DpadGeometry.LEFT, cy), cx, cy));
            assertEquals(DpadGeometry.RIGHT, g.hitTest(g.arrowX(DpadGeometry.RIGHT, cx),
                    g.arrowY(DpadGeometry.RIGHT, cy), cx, cy));
            assertEquals(DpadGeometry.OK, g.hitTest(cx, cy, cx, cy));
            assertEquals(DpadGeometry.NONE, g.hitTest(-5, -5, cx, cy));
        }
    }

    @Test
    public void theOkButtonIsComfortablyBig() {
        for (float size : SIZES) {
            DpadGeometry g = DpadGeometry.of(size);
            assertTrue(size + ": OK is only " + (g.okRadius * 2) + "dp across",
                    g.okRadius * 2 >= 80f);
        }
    }
}
