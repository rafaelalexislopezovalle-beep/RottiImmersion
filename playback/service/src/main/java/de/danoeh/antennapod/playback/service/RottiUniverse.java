package de.danoeh.antennapod.playback.service;

import java.util.Locale;

/** Shared conservative classification of recognized movie universes. */
public final class RottiUniverse {
    private RottiUniverse() { }

    public static String universe(String collection, String title) {
        String text = ((collection == null ? "" : collection) + " " + (title == null ? "" : title))
                .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ");
        if (text.matches(".*\\b(pixar|toy story|ratatouille|finding nemo|finding dory|inside out|incredibles|monsters inc|monsters university|wall e|cars [123]|brave|elemental|luca|onward)\\b.*")) {
            return "Pixar";
        }
        if (text.matches(".*\\b(marvel|mcu|avengers|iron man|captain america|doctor strange|black panther|ant man|guardians of the galaxy|spider man|spider verse|thor|hulk|black widow|shang chi|eternals|deadpool|captain marvel)\\b.*")) {
            return "Marvel";
        }
        if (text.matches(".*\\b(dc|dceu|batman|superman|wonder woman|justice league|young justice|teen titans|aquaman|shazam|green lantern|flash|suicide squad|tomorrowverse)\\b.*")) {
            return "DC";
        }
        if (text.matches(".*\\b(disney|frozen|moana|mulan|lion king|aladdin|zootopia|tangled|encanto|beauty and the beast|little mermaid|lilo and stitch)\\b.*")) {
            return "Disney";
        }
        return "";
    }
}
