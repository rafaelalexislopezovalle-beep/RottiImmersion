package de.danoeh.antennapod.ui.screen.drawer;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Filename ordering and conservative franchise recognition for the local library. */
public final class RottiLibraryOrder {
    private static final Pattern TOKEN = Pattern.compile("[0-9]+|[^0-9]+");

    private RottiLibraryOrder() { }

    public static int compare(String first, String second) {
        String a = first == null ? "" : first;
        String b = second == null ? "" : second;
        Matcher x = TOKEN.matcher(a);
        Matcher y = TOKEN.matcher(b);
        while (x.find()) {
            if (!y.find()) return 1;
            String m = x.group();
            String n = y.group();
            int order;
            if (Character.isDigit(m.charAt(0)) && Character.isDigit(n.charAt(0))) {
                m = m.replaceFirst("^0+(?!$)", "");
                n = n.replaceFirst("^0+(?!$)", "");
                order = Integer.compare(m.length(), n.length());
                if (order == 0) order = m.compareTo(n);
            } else {
                order = m.compareToIgnoreCase(n);
            }
            if (order != 0) return order;
        }
        if (y.find()) return -1;
        return a.compareToIgnoreCase(b);
    }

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
