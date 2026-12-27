package dev.mozkey.bridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

/** Unit tests for DubeolsikOverlay floating preview badge positioning and clamping. */
@RunWith(RobolectricTestRunner.class)
public class DubeolsikBadgeTest {
    @Test
    public void topRowBadgeFloatsAboveFrameTopWithoutClipping() {
        // Simulated top-row `ㅅ` (t) key at y=4 inside a keyboard frame positioned at window y=1400.
        int[] pos = DubeolsikOverlay.computeBadgePosition(
            480f, 4f, 1080, 0, 1400, 126, 102, 18, 18f, 12f);
        // pillLeft = 480 - 63 = 417; winX = 417 - 18 = 399
        assertEquals(399, pos[0]);
        // pillTop = 4 - 102 - 18 = -116; winY = 1400 - 116 - 18 = 1266 (above keyboard, on screen)
        assertEquals(1266, pos[1]);
    }

    @Test
    public void leftAndRightEdgesClampInsideFrame() {
        int[] left = DubeolsikOverlay.computeBadgePosition(
            20f, 120f, 1080, 10, 1400, 126, 102, 18, 18f, 12f);
        // pillLeft clamped to margin=12 -> winX = 10 + (12 - 18) = 4
        assertEquals(4, left[0]);

        int[] right = DubeolsikOverlay.computeBadgePosition(
            1070f, 120f, 1080, 0, 1400, 126, 102, 18, 18f, 12f);
        // pillLeft clamped to 1080 - 12 - 126 = 942 -> winX = 942 - 18 = 924
        assertEquals(924, right[0]);
    }

    @Test
    public void screenTopClampsAtZeroWhenKeyboardIsNearTop() {
        int[] pos = DubeolsikOverlay.computeBadgePosition(
            480f, 4f, 1080, 0, 40, 126, 102, 18, 18f, 12f);
        assertEquals(0, pos[1]);
        assertTrue(pos[0] >= 0);
    }
}
