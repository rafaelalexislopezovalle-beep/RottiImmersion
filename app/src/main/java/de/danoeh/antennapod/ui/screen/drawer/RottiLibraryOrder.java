package de.danoeh.antennapod.ui.screen.drawer;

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
        return de.danoeh.antennapod.playback.service.RottiUniverse.universe(collection, title);
    }
}
