package com.sherook.tvremote;

import com.sherook.tvremote.app.TextFit;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** A label is shrunk to fit its chip, and never silently clipped. */
public class TextFitTest {
    /** Width grows linearly with the size, like a real typeface does to a first approximation. */
    private static TextFit.Measurer measurer(final float widthPerSp) {
        return new TextFit.Measurer() {
            @Override
            public float widthAt(float sizeSp) {
                return sizeSp * widthPerSp;
            }
        };
    }

    @Test
    public void shortLabelsKeepTheirSize() {
        float size = TextFit.sizeFor(measurer(4f), 13f, 8f, 0.5f, 200f);
        assertEquals(13f, size, 0.001f);
    }

    @Test
    public void longLabelsShrinkUntilTheyFit() {
        TextFit.Measurer measurer = measurer(10f);
        float size = TextFit.sizeFor(measurer, 13f, 8f, 0.5f, 100f);
        assertTrue("chosen size must fit", measurer.widthAt(size) <= 100f);
        assertTrue("chosen size must be as large as it can be", measurer.widthAt(size + 0.5f) > 100f);
        assertTrue(size >= 8f);
    }

    @Test
    public void nothingFitsMeansTheFloorAndAWarning() {
        TextFit.Measurer measurer = measurer(40f);
        float size = TextFit.sizeFor(measurer, 13f, 8f, 0.5f, 50f);
        assertEquals(8f, size, 0.001f);
        assertTrue(TextFit.overflowsAtMinimum(measurer, 8f, 50f));
    }

    @Test
    public void aLabelThatFitsAtTheFloorDoesNotWarn() {
        TextFit.Measurer measurer = measurer(4f);
        assertFalse(TextFit.overflowsAtMinimum(measurer, 8f, 100f));
    }
}
