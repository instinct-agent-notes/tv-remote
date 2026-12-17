package com.sherook.tvremote;

import com.sherook.tvremote.app.KeyRepeat;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** A held D-pad key repeats, accelerates, and stops the instant the finger lifts. */
public class KeyRepeatTest {
    /** Counts the repeats produced over a hold of {@code durationMs}, in 10 ms ticks. */
    private static int repeatsOver(KeyRepeat repeat, long durationMs) {
        repeat.start(0);
        int count = 0;
        for (long now = 10; now <= durationMs; now += 10) {
            if (repeat.due(now)) {
                count++;
            }
        }
        return count;
    }

    @Test
    public void nothingRepeatsBeforeTheHoldThreshold() {
        assertEquals(0, repeatsOver(new KeyRepeat(), 390));
    }

    @Test
    public void aOneSecondHoldRepeatsSixTimes() {
        // 400 ms hold, then 150, 150, 100, 100, 70, 70: six repeats inside one second, and the rate
        // is climbing by then.
        assertEquals(6, repeatsOver(new KeyRepeat(), 1000));
    }

    @Test
    public void aLongHoldKeepsAccelerating() {
        // Five seconds of holding a direction is about sixty moves, not a crawl of a few.
        assertEquals(63, repeatsOver(new KeyRepeat(), 5000));
    }

    @Test
    public void itAccelerates() {
        assertEquals(150, KeyRepeat.intervalFor(1));
        assertEquals(150, KeyRepeat.intervalFor(2));
        assertEquals(100, KeyRepeat.intervalFor(3));
        assertEquals(70, KeyRepeat.intervalFor(5));
        assertEquals("the fastest gap is capped", 70, KeyRepeat.intervalFor(50));
    }

    @Test
    public void releasingStopsEverything() {
        KeyRepeat repeat = new KeyRepeat();
        repeat.start(0);
        int count = 0;
        for (long now = 10; now <= 600; now += 10) {
            if (repeat.due(now)) {
                count++;
            }
        }
        assertTrue(count >= 1);
        repeat.release();
        int afterRelease = count;
        for (long now = 610; now <= 2000; now += 10) {
            if (repeat.due(now)) {
                afterRelease++;
            }
        }
        assertEquals("no trailing repeat after the finger lifts", count, afterRelease);
        assertFalse(repeat.isActive());
    }

    @Test
    public void aCancelledTouchNeverRepeats() {
        KeyRepeat repeat = new KeyRepeat();
        repeat.start(0);
        repeat.cancel();
        int count = 0;
        for (long now = 10; now <= 3000; now += 10) {
            if (repeat.due(now)) {
                count++;
            }
        }
        assertEquals(0, count);
        assertFalse(repeat.isActive());
    }

    @Test
    public void aSecondPressDoesNotRestartTheSchedule() {
        KeyRepeat repeat = new KeyRepeat();
        assertTrue(repeat.start(0));
        assertFalse("a repeated down event is not a new press", repeat.start(50));
    }
}
