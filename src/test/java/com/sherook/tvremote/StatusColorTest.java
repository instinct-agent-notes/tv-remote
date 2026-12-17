package com.sherook.tvremote;

import com.sherook.tvremote.app.StatusColor;
import com.sherook.tvremote.app.TvConnection;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Every connection state has its own colour, and the four are visibly different. */
public class StatusColorTest {
    @Test
    public void eachStateHasItsOwnColour() {
        assertEquals(StatusColor.CONNECTED, StatusColor.forState(TvConnection.State.READY));
        assertEquals(StatusColor.TRYING, StatusColor.forState(TvConnection.State.CONNECTING));
        assertEquals(StatusColor.FAILED, StatusColor.forState(TvConnection.State.FAILED));
        assertEquals(StatusColor.IDLE, StatusColor.forState(TvConnection.State.NONE));
    }

    @Test
    public void theColoursAreDistinctAndOpaque() {
        int[] colors = {StatusColor.CONNECTED, StatusColor.TRYING, StatusColor.FAILED,
                StatusColor.IDLE};
        for (int i = 0; i < colors.length; i++) {
            assertEquals("colour " + i + " must be opaque", 0xFF, (colors[i] >>> 24) & 0xFF);
            for (int j = i + 1; j < colors.length; j++) {
                assertTrue("colours " + i + " and " + j + " must differ", colors[i] != colors[j]);
            }
        }
    }
}
