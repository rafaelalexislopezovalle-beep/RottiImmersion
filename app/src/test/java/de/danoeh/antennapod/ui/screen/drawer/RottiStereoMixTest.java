package de.danoeh.antennapod.ui.screen.drawer;

import org.junit.Test;
import static org.junit.Assert.*;

public class RottiStereoMixTest {
    @Test public void silenceRemainsSilent() {
        assertArrayEquals(new short[]{0, 0}, RottiStereoMix.downmix51(new short[6]));
    }
    @Test public void centreGoesToBothChannels() {
        short[] s = RottiStereoMix.downmix51(new short[]{0,0,20000,0,0,0});
        assertEquals(s[0], s[1]);
        assertTrue(s[0] > 0);
    }
    @Test public void leftRemainsLeft() {
        short[] s = RottiStereoMix.downmix51(new short[]{20000,0,0,0,0,0});
        assertTrue(s[0] > 0);
        assertEquals(0, s[1]);
    }
    @Test public void fullScaleDoesNotWrap() {
        short[] s = RottiStereoMix.downmix51(new short[]{
                32767,32767,32767,32767,32767,32767,
                -32768,-32768,-32768,-32768,-32768,-32768});
        assertTrue(s[0] > 32000 && s[1] > 32000);
        assertTrue(s[2] < -32000 && s[3] < -32000);
    }
    @Test(expected=IllegalArgumentException.class)
    public void incompleteFrameRejected() {
        RottiStereoMix.downmix51(new short[5]);
    }
}
