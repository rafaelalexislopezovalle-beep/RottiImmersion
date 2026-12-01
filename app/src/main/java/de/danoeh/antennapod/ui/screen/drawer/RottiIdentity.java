package de.danoeh.antennapod.ui.screen.drawer;

import android.content.SharedPreferences;
import java.util.Locale;

final class RottiIdentity {
    private RottiIdentity() { }
    static String hex(byte[] value) {
        StringBuilder s = new StringBuilder();
        for (byte b : value) s.append(String.format(Locale.ROOT, "%02x", b & 255));
        return s.toString();
    }
    static boolean link(SharedPreferences prefs, String from, String to) {
        String canonical = prefs.getString("rotti_alias_" + from, from);
        if (!canonical.matches("[0-9a-f]{64}")) return false;
        String existing = prefs.getString("rotti_alias_" + to, null);
        if (existing != null && !canonical.equals(existing)) return false;
        return prefs.edit().putString("rotti_alias_" + to, canonical).commit();
    }
}
