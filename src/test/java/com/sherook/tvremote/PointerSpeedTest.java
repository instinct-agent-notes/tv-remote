package com.sherook.tvremote;

import com.sherook.tvremote.app.PointerSpeed;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * The touch page used to throw movement away: a step was sent only when one touch event moved
 * further than a whole step, so slow drags moved nothing. These are the numbers he gets now.
 */
public class PointerSpeedTest {
    private static final float STEP_PX = 26f;

    /** Steps produced by a 100 px horizontal swipe at one sensitivity. */
    private static int stepsForSwipe(float multiplier) {
        PointerSpeed speed = new PointerSpeed(STEP_PX);
        int total = 0;
        for (int i = 0; i < 10; i++) {
            total += Math.abs(speed.consume(10f, 0f, multiplier).steps);
        }
        return total;
    }

    @Test
    public void aSlowDragStillMovesTheCursor() {
        PointerSpeed speed = new PointerSpeed(STEP_PX);
        int steps = 0;
        // Ten pixels at a time, well under one 26 px step: the old code emitted nothing at all.
        for (int i = 0; i < 5; i++) {
            steps += Math.abs(speed.consume(10f, 0f, PointerSpeed.DEFAULT).steps);
        }
        assertTrue("a 50 px slow drag must move at least one step", steps >= 1);
    }

    @Test
    public void theDefaultIsFast() {
        // 100 px of finger at the default 3x is 300 px of cursor: 11 steps of 26 px.
        assertEquals(11, stepsForSwipe(PointerSpeed.DEFAULT));
        assertEquals(300f, 100f * PointerSpeed.cursorPxPerFingerPx(PointerSpeed.DEFAULT), 0.01f);
    }

    @Test
    public void theWholeRangeIsUseful() {
        int slow = stepsForSwipe(PointerSpeed.MIN);
        int fast = stepsForSwipe(PointerSpeed.MAX);
        assertEquals("0.5x is half the finger travel", 1, slow);
        assertEquals("10x is ten times the finger travel", 38, fast);
        assertTrue(fast > slow * 10);
    }

    @Test
    public void theRemainderIsKeptNotLost() {
        PointerSpeed speed = new PointerSpeed(STEP_PX);
        int steps = 0;
        // 27 px in three 9 px pieces: one whole step plus 1 px of carry.
        steps += speed.consume(9f, 0f, 1f).steps;
        steps += speed.consume(9f, 0f, 1f).steps;
        steps += speed.consume(9f, 0f, 1f).steps;
        assertEquals(1, steps);
        PointerSpeed.Move next = speed.consume(25f, 0f, 1f);
        assertEquals("the 1 px carry counts toward the next step", 1, next.steps);
    }

    @Test
    public void verticalDragsWinWhenTheyAreBigger() {
        PointerSpeed speed = new PointerSpeed(STEP_PX);
        PointerSpeed.Move move = speed.consume(5f, 80f, 1f);
        assertEquals(PointerSpeed.Move.AXIS_Y, move.axis);
        assertEquals(3, move.steps);
    }
}
