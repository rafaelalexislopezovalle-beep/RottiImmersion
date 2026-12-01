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

    @Test public void identifiesActualModality() {
        assertEquals("audiovisual_condensed", RottiClassification.inferFormat("dialogos en ruso", true, true));
        assertEquals("audio_condensed", RottiClassification.inferFormat("CONDENSED.mp4", true, false));
        assertEquals("audiovisual_original", RottiClassification.inferFormat("Iron Man.mp4", true, true));
        assertEquals("audio_original", RottiClassification.inferFormat("Podcast", false, true));
        assertEquals("audio_condensed", RottiClassification.inferFormat("CON DENS condensed", false, false));
    }

    @Test public void naturalOrderAndUniverses() {
        assertTrue(RottiLibraryOrder.compare("The Batman S2 E9", "The Batman S2 E10") < 0);
        assertTrue(RottiLibraryOrder.compare("2 - Film", "10 - Film") < 0);
        assertEquals("Marvel", RottiLibraryOrder.universe("MCU", "01 - Iron Man"));
        assertEquals("Pixar", RottiLibraryOrder.universe("Disney Pixar", "Toy Story"));
        assertEquals("DC", RottiLibraryOrder.universe("Series", "Batman Beyond"));
        assertEquals("Disney", RottiLibraryOrder.universe("Movies", "Frozen"));
        assertEquals("", RottiLibraryOrder.universe("Podcast", "Unknown episode"));
        assertTrue(RottiClassification.validKey("rotti_stat_2026-12-01_universe_marvel"));
    }
}
