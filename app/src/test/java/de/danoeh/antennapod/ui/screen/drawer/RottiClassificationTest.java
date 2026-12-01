package de.danoeh.antennapod.ui.screen.drawer;

import de.danoeh.antennapod.playback.service.RottiClassification;
import org.junit.Test;
import static org.junit.Assert.*;

public class RottiClassificationTest {
    @Test public void allStoredLabelsAreValid() {
        for (int axis = 0; axis < RottiClassification.AXES.length; axis++) {
            for (String option : RottiClassification.OPTIONS[axis]) {
                String key = "rotti_stat_2026-12-01_" + RottiClassification.AXES[axis] + "_" + option;
                assertEquals(!"auto".equals(option), RottiClassification.validKey(key));
            }
        }
    }
    @Test public void rejectsInvalidLabelsAndKeys() {
        assertFalse(RottiClassification.validKey("rotti_stat_2026-12-01_format_bogus"));
        assertFalse(RottiClassification.validKey("rotti_stat_2026-12-01_fake_ru"));
        assertFalse(RottiClassification.validKey("2026-12-01_screen_on"));
        assertTrue(RottiClassification.validKey("rotti_stat_2026-12-01_format_audio_condensed"));
    }
}
