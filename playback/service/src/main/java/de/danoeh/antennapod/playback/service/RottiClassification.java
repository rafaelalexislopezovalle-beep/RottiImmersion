package de.danoeh.antennapod.playback.service;

import android.content.SharedPreferences;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.model.playback.MediaType;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Independent dimensions of the same elapsed time; never added together. */
public final class RottiClassification {
    public static final String[] AXES = {"format", "language", "kind", "attention", "repeat", "subtitles", "origin", "universe"};
    public static final String[] LABELS = {"Modalidad", "Idioma", "Contenido", "Atención", "Novedad", "Subtítulos", "Origen", "Universo"};
    public static final String[][] OPTIONS = {
        {"auto", "audiovisual_condensed", "audiovisual_original", "audio_condensed", "audio_original", "reading_audio", "unknown"},
        {"ru", "fr", "en", "es", "other", "unknown"},
        {"auto", "movie", "series", "podcast", "audiobook", "other", "unknown"},
        {"unknown", "active", "semiactive", "passive"},
        {"auto", "new", "repeated", "unknown"},
        {"unknown", "none", "native", "target", "other"},
        {"auto", "local", "rss", "elevenreader", "boox", "youtube", "other", "unknown"},
        {"auto", "marvel", "dc", "pixar", "disney", "other", "unknown"}
    };
    public static final String[][] NAMES = {
        {"Automático", "Audiovisual condensada", "Audiovisual original", "Auditiva condensada", "Auditiva original", "Lectura + audio", "Sin clasificar"},
        {"Ruso", "Francés", "Inglés", "Español", "Otro", "Sin clasificar"},
        {"Automático", "Película", "Serie", "Podcast", "Audiolibro", "Otro", "Sin clasificar"},
        {"Sin clasificar", "Activa", "Semiactiva", "Pasiva"},
        {"Automático", "Nuevo", "Repetido", "Sin clasificar"},
        {"Sin clasificar", "Sin subtítulos", "Idioma nativo", "Idioma objetivo", "Otro"},
        {"Automático", "Archivo local", "Podcast RSS", "ElevenReader", "BOOXReader", "YouTube", "Otro", "Sin clasificar"},
        {"Automático", "Marvel", "DC", "Pixar", "Disney", "Otro", "Sin clasificar"}
    };
    private static volatile boolean videoVisible;

    private RottiClassification() { }

    public static void setVideoVisible(boolean visible) { videoVisible = visible; }
    public static boolean isVideoVisible() { return videoVisible; }

    public static String inferFormat(String words, boolean video, boolean visible) {
        String lower = words == null ? "" : words.toLowerCase(Locale.ROOT);
        boolean condensed = lower.contains("condens") || lower.contains("dialogos")
                || lower.contains("diálogos") || lower.contains("dialogues")
                || lower.contains("condensé") || lower.contains("диалог");
        if (video && visible) return condensed ? "audiovisual_condensed" : "audiovisual_original";
        return condensed ? "audio_condensed" : "audio_original";
    }
    public static String preference(int axis) { return "rotti_class_" + AXES[axis]; }
    public static String choice(SharedPreferences p, int axis) {
        String value = p.getString(preference(axis), OPTIONS[axis][0]);
        return valid(axis, value) ? value : OPTIONS[axis][0];
    }
    public static boolean valid(int axis, String value) {
        for (String v : OPTIONS[axis]) if (v.equals(value)) return true;
        return false;
    }
    public static int index(int axis, String value) {
        for (int i = 0; i < OPTIONS[axis].length; i++) if (OPTIONS[axis][i].equals(value)) return i;
        return 0;
    }
    public static String name(int axis, String value) { return NAMES[axis][index(axis, value)]; }
    public static boolean validKey(String key) {
        if (!key.matches("rotti_stat_\\d{4}-\\d{2}-\\d{2}_[a-z]+_[a-z_]+")) return false;
        String[] parts = key.substring(22).split("_", 2);
        if (parts.length != 2) return false;
        for (int i = 0; i < AXES.length; i++) {
            if (AXES[i].equals(parts[0])) return valid(i, parts[1]) && !"auto".equals(parts[1]);
        }
        return false;
    }

    public static String[] classify(SharedPreferences p, FeedMedia media, boolean screenOn, boolean repeated) {
        String[] result = new String[AXES.length];
        boolean video = media != null && media.getMediaType() == MediaType.VIDEO;
        String words = media == null ? "" : (media.getEpisodeTitle() + " " + media.getFeedTitle()
                + " " + media.getLocalFileUrl()).toLowerCase(Locale.ROOT);
        boolean local = media != null && media.getItem() != null && media.getItem().getFeed() != null
                && media.getItem().getFeed().isLocalFeed();
        for (int i = 0; i < result.length; i++) result[i] = choice(p, i);
        if ("auto".equals(result[0])) {
            result[0] = media == null ? "unknown" : inferFormat(words, video, screenOn);
        }
        if ("auto".equals(result[2])) {
            result[2] = words.contains("audiobook") || words.contains("audiolibro") ? "audiobook"
                    : !local && media != null ? "podcast"
                    : words.matches("(?s).*s[0-9]{1,2}[ ._-]*e[0-9]{1,3}.*") || words.contains("temporada") ? "series"
                    : !RottiUniverse.universe(media == null ? "" : media.getFeedTitle(), media == null ? "" : media.getEpisodeTitle()).isEmpty() || words.contains("película")
                    || words.contains("pelicula") || words.contains("movies") ? "movie" : "unknown";
        }
        if ("auto".equals(result[4])) result[4] = media == null ? "unknown" : repeated ? "repeated" : "new";
        if ("auto".equals(result[6])) result[6] = media == null ? "unknown" : local ? "local" : "rss";
        if ("auto".equals(result[7])) {
            String universe = media == null ? "" : RottiUniverse.universe(media.getFeedTitle(), media.getEpisodeTitle());
            result[7] = universe.isEmpty() ? "unknown" : universe.toLowerCase(Locale.ROOT);
        }
        return result;
    }

    public static void add(SharedPreferences p, SharedPreferences.Editor e, String date, long ms, String[] labels) {
        for (int i = 0; i < AXES.length; i++) {
            String value = labels[i];
            if (!valid(i, value) || "auto".equals(value)) value = "unknown";
            String key = "rotti_stat_" + date + "_" + AXES[i] + "_" + value;
            e.putLong(key, p.getLong(key, 0) + ms);
        }
    }

    public static Map<String, Long> totals(SharedPreferences p, String from, String to, int axis) {
        Map<String, Long> values = new TreeMap<>();
        String marker = "_" + AXES[axis] + "_";
        for (Map.Entry<String, ?> entry : p.getAll().entrySet()) {
            String k = entry.getKey();
            if (!(entry.getValue() instanceof Long) || !validKey(k) || !k.substring(21).startsWith(marker)) continue;
            String day = k.substring(11, 21);
            if (day.compareTo(from) < 0 || day.compareTo(to) > 0) continue;
            String value = k.substring(21 + marker.length());
            values.put(value, (values.containsKey(value) ? values.get(value) : 0L) + (Long) entry.getValue());
        }
        return values;
    }
}
