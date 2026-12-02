package de.danoeh.antennapod.playback.service;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import java.util.Calendar;
import java.util.Locale;

public final class RottiImmersionTracker {
    private final SharedPreferences prefs;
    private final Context widgetContext;
    private long lastWidgetUpdate = -60000;
    private final PowerManager power;
    private final Handler handler = new Handler(Looper.getMainLooper());
    
    private boolean playing;
    
    private String contentKey;
    private String contentToken;
    private de.danoeh.antennapod.model.feed.FeedMedia currentMedia;
    private boolean repeated;

    private static final java.util.concurrent.ExecutorService HASH_WORKER =
        java.util.concurrent.Executors.newSingleThreadExecutor();

    private String contentTitle;
    private String collectionTitle;

    
public void setContent(de.danoeh.antennapod.model.feed.FeedMedia media) {
        if (media == null) {
            if (playing) {
                checkpoint();
            }
            contentKey = null;
            contentToken = null;
            currentMedia = null;
            return;
        }

        String title = "Sin titulo";
        String collection = "Sin coleccion";
        String remoteKey = null;

        if (media.getItem() != null) {
            title = String.valueOf(media.getItem().getTitle());

            de.danoeh.antennapod.model.feed.Feed feed =
                media.getItem().getFeed();

            if (feed != null) {
                collection = String.valueOf(feed.getTitle());

                if (!feed.isLocalFeed()) {
                    String feedUrl = feed.getDownloadUrl();
                    String guid = media.getItem().getItemIdentifier();

                    if (guid == null || guid.isEmpty()) {
                        guid = media.getDownloadUrl();
                    }

                    if (feedUrl != null && !feedUrl.isEmpty()
                            && guid != null && !guid.isEmpty()) {
                        remoteKey = "content_r" + hashText(
                            feedUrl + "\n" + guid);
                    }
                }
            }
        }

        String source = media.getLocalFileUrl();

        String token = remoteKey != null ? remoteKey
            : media.getId() + ":" + source;

        if (java.util.Objects.equals(token, contentToken)) {
            contentTitle = title;
            collectionTitle = collection;
            return;
        }

        if (playing) {
            checkpoint();
        }

        currentMedia = media;
        repeated = media.getItem() != null && media.getItem().isPlayed();
        contentToken = token;
        contentTitle = title;
        collectionTitle = collection;

        if (remoteKey != null) {
            contentKey = remoteKey;
            repeated = repeated || prefs.getLong(remoteKey + "_completed", 0) > 0;
            return;
        }

        final String pending = "content_p"
            + java.util.UUID.randomUUID().toString().replace("-", "");

        contentKey = pending;

        if (source == null || source.isEmpty()) {
            return;
        }

        HASH_WORKER.execute(() -> {
            try {
                String hash = hashFile(source);
                String alias = prefs.getString("rotti_alias_" + hash, hash);
                String canonical = "content_f" + (alias.matches("[0-9a-f]{64}") ? alias : hash);

                handler.post(() ->
                    reconcileIdentity(pending, canonical));

            } catch (Exception e) {
                android.util.Log.w("RottiIdentity",
                    "No se pudo calcular la huella", e);
            }
        });
    }

    private static String hex(byte[] bytes) {
        StringBuilder result = new StringBuilder();

        for (byte value : bytes) {
            result.append(String.format(
                java.util.Locale.ROOT, "%02x", value & 255));
        }

        return result.toString();
    }

    private static String hashText(String value) {
        try {
            return hex(java.security.MessageDigest
                .getInstance("SHA-256").digest(value.getBytes(
                    java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private String hashFile(String source) throws Exception {
        java.security.MessageDigest digest =
            java.security.MessageDigest.getInstance("SHA-256");

        android.net.Uri uri = android.net.Uri.parse(source);

        try (java.io.InputStream in = uri.getScheme() == null
                ? new java.io.FileInputStream(source)
                : widgetContext.getContentResolver()
                    .openInputStream(uri)) {

            if (in == null) {
                throw new java.io.IOException("Archivo no disponible");
            }

            byte[] buffer = new byte[262144];
            int count;

            while ((count = in.read(buffer)) != -1) {
                digest.update(buffer, 0, count);
            }
        }

        return hex(digest.digest());
    }

    private void reconcileIdentity(String pending, String canonical) {
        boolean active = pending.equals(contentKey);

        if (active && playing) {
            checkpoint();
        }

        long pendingLast = prefs.getLong(pending + "_last", 0);
        long canonicalLast = prefs.getLong(canonical + "_last", 0);

        SharedPreferences.Editor editor = prefs.edit();

        for (String suffix : new String[]{"_on", "_off", "_completed"}) {
            long value = prefs.getLong(pending + suffix, 0);

            if (value > 0) {
                editor.putLong(canonical + suffix,
                    prefs.getLong(canonical + suffix, 0) + value);
            }

            editor.remove(pending + suffix);
        }

        if (pendingLast >= canonicalLast) {
            for (String suffix : new String[]{"_title", "_collection"}) {
                String value = prefs.getString(pending + suffix, null);

                if (value != null) {
                    editor.putString(canonical + suffix, value);
                }
            }
        }

        if (pendingLast > 0) {
            editor.putLong(canonical + "_last",
                Math.max(pendingLast, canonicalLast));
        }

        editor.remove(pending + "_last");
        editor.remove(pending + "_title");
        editor.remove(pending + "_collection");

        editor.apply();

        if (active) {
            repeated = repeated || prefs.getLong(canonical + "_completed", 0) > 0;
            contentKey = canonical;
        }
    }


    private boolean screenOn;
    private boolean videoVisible;
    private long last;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (playing) {
                checkpoint();
                handler.postDelayed(this, 2000);
            }
        }
    };

    public RottiImmersionTracker(Context context) {
        widgetContext = context.getApplicationContext();
        prefs = context.getSharedPreferences("rotti_immersion", Context.MODE_PRIVATE);
        power = context.getSystemService(PowerManager.class);
    }

    
    public void recordEnd() {
        if (contentKey == null) {
            return;
        }
        if (playing) checkpoint();
        repeated = true;
        String k = contentKey + "_completed";
        prefs.edit()
            .putLong(k, prefs.getLong(k, 0) + 1)
            .putString(contentKey + "_title", contentTitle)
            .putString(contentKey + "_collection", collectionTitle)
            .putLong(contentKey + "_last", System.currentTimeMillis())
            .apply();
    }

    public void setPlaying(boolean value) {
        if (playing == value) {
            return;
        }
        if (playing) {
            checkpoint();
        }
        playing = value;
        if (!value) { refreshWidget(true); }
        handler.removeCallbacks(tick);
        if (playing) {
            last = SystemClock.elapsedRealtime();
            screenOn = power != null && power.isInteractive();
            videoVisible = RottiClassification.isVideoVisible();
            handler.postDelayed(tick, 2000);
        }
    }

    
    private void refreshWidget(boolean force) {
        long now = SystemClock.elapsedRealtime();
        if (!force && now - lastWidgetUpdate < 30000) {
            return;
        }
        lastWidgetUpdate = now;
        android.content.Intent intent = new android.content.Intent(
                "com.rotti.immersion.REFRESH_WIDGET");
        intent.setClassName(widgetContext,
                "de.danoeh.antennapod.ui.screen.drawer.RottiGoalWidget");
        widgetContext.sendBroadcast(intent);
    }

    private void checkpoint() {
        long now = SystemClock.elapsedRealtime();
        long elapsed = Math.max(0, now - last);
        last = now;
        if (elapsed == 0) return;
        long start = System.currentTimeMillis() - elapsed;
        long remaining = elapsed;
        SharedPreferences.Editor editor = prefs.edit();

        String[] classification = RottiClassification.classify(prefs, currentMedia, screenOn && videoVisible, repeated);
        while (remaining > 0) {
            Calendar day = Calendar.getInstance();
            day.setTimeInMillis(start);
            String date = String.format(Locale.ROOT, "%04d-%02d-%02d",
                    day.get(Calendar.YEAR), day.get(Calendar.MONTH) + 1,
                    day.get(Calendar.DAY_OF_MONTH));

            day.add(Calendar.DAY_OF_YEAR, 1);
            day.set(Calendar.HOUR_OF_DAY, 0);
            day.set(Calendar.MINUTE, 0);
            day.set(Calendar.SECOND, 0);
            day.set(Calendar.MILLISECOND, 0);

            long part = Math.min(remaining,
                    Math.max(1, day.getTimeInMillis() - start));

            String key = date + (screenOn ? "_screen_on" : "_screen_off");
            editor.putLong(key, prefs.getLong(key, 0) + part);
            RottiClassification.add(prefs, editor, date, part, classification);
            start += part;
            remaining -= part;
        }

        
        if (contentKey != null && elapsed > 0) {
            String k = contentKey + (screenOn ? "_on" : "_off");
            editor.putLong(k, prefs.getLong(k, 0) + elapsed);
            editor.putString(contentKey + "_title", contentTitle);
            editor.putString(contentKey + "_collection", collectionTitle);
            editor.putLong(contentKey + "_last", System.currentTimeMillis());
        }
        editor.apply();
        refreshWidget(false);
        screenOn = power != null && power.isInteractive();
        videoVisible = RottiClassification.isVideoVisible();
    }
}
