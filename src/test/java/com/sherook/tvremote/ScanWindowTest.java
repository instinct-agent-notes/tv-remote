package com.sherook.tvremote;

import com.sherook.tvremote.app.ScanWindow;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** The pairing screen must stop looking busy after ten seconds, and never before. */
public class ScanWindowTest {
    @Test
    public void nothingFoundForTenSecondsEndsTheScan() {
        ScanWindow window = new ScanWindow();
        window.start(1000);
        assertFalse("must not give up immediately", window.expired(1000));
        assertFalse(window.expired(1000 + ScanWindow.TIMEOUT_MS - 1));
        assertTrue(window.expired(1000 + ScanWindow.TIMEOUT_MS));
        assertTrue(window.expired(1000 + ScanWindow.TIMEOUT_MS + 5000));
        assertFalse(window.foundAny());
    }

    @Test
    public void aDeviceStopsTheEmptyStateForGood() {
        ScanWindow window = new ScanWindow();
        window.start(0);
        window.onDevices(1);
        assertTrue(window.foundAny());
        assertFalse("a TV was found, so the window never expires", window.expired(60000));
    }

    @Test
    public void anEmptyUpdateDoesNotCountAsFindingSomething() {
        ScanWindow window = new ScanWindow();
        window.start(0);
        window.onDevices(0);
        assertFalse(window.foundAny());
        assertTrue(window.expired(ScanWindow.TIMEOUT_MS));
    }

    @Test
    public void retryStartsAFreshWindow() {
        ScanWindow window = new ScanWindow();
        window.start(0);
        assertTrue(window.expired(ScanWindow.TIMEOUT_MS));
        window.start(ScanWindow.TIMEOUT_MS);
        assertFalse("a retry gets its own ten seconds", window.expired(ScanWindow.TIMEOUT_MS));
        assertTrue(window.expired(2 * ScanWindow.TIMEOUT_MS));
    }

    @Test
    public void aStoppedWindowNeverExpires() {
        ScanWindow window = new ScanWindow();
        window.start(0);
        window.stop();
        assertFalse(window.expired(ScanWindow.TIMEOUT_MS * 10));
    }
}
