#!/usr/bin/env python3
"""RottiImmersion 1.1 safety patch for the audited Codespaces working tree.
Checks exact anchors; writes no files if any anchor is missing.
Never touches signing keys, media files or user databases on the build machine.
"""
from pathlib import Path
import sys, hashlib, json, shutil, datetime

root=Path.cwd()
app=Path("app/src/main/java/de/danoeh/antennapod/ui/screen/drawer")
storage=Path("storage/database/src/main/java/de/danoeh/antennapod/storage/database")
export=Path("storage/importexport/src/main/java/de/danoeh/antennapod/storage/importexport/DatabaseExporter.java")
play=Path("playback/service/src/main/java/de/danoeh/antennapod/playback/service")
ui=Path("app/src/main/java/de/danoeh/antennapod/ui/screen/preferences/ImportExportPreferencesFragment.java")
changes={}
def read(p):
    return changes.get(p,p.read_text(encoding="utf-8"))
def replace(p,old,new):
    s=read(p)
    if s.count(old)!=1:
        raise SystemExit("Anchor not unique or missing: "+str(p)+" :: "+old[:100])
    changes[p]=s.replace(old,new,1)
def add(p,content):
    if p.exists(): raise SystemExit("Unexpected existing file: "+str(p))
    changes[p]=content

# 1: stage database imports, never unlink the live SQLite database.
s=read(export)
start=s.index("    public static synchronized void importBackup(")
changes[export]=s[:start]+'''    public static synchronized void importBackup(Uri inputUri, Context context) throws IOException {
        de.danoeh.antennapod.storage.database.RottiDatabaseImport.stage(context, inputUri, context.getString(R.string.import_no_downgrade));
    }
}
'''
replace(storage/"PodDBAdapter.java",
'''        dbHelper = new PodDBHelper(PodDBAdapter.context, DATABASE_NAME, null);''',
'''        RottiDatabaseImport.applyPending(PodDBAdapter.context);
        dbHelper = new PodDBHelper(PodDBAdapter.context, DATABASE_NAME, null);''')
add(storage/"RottiDatabaseImport.java",'''package de.danoeh.antennapod.storage.database;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.system.Os;
import android.system.ErrnoException;
import java.io.*;

public final class RottiDatabaseImport {
    private RottiDatabaseImport() { }

    private static final String[] SUFFIXES = {"", "-wal", "-shm", "-journal"};
    private static final long LIMIT = 1073741824L;

    private static File sibling(File db, String suffix) {
        return new File(db.getAbsolutePath() + suffix);
    }

    private static void move(File source, File target) throws IOException {
        try {
            Os.rename(source.getAbsolutePath(), target.getAbsolutePath());
        } catch (ErrnoException e) {
            throw new IOException("No se pudo mover " + source.getName(), e);
        }
    }

    private static void copy(InputStream in, File target, long limit) throws IOException {
        try (FileOutputStream out = new FileOutputStream(target)) {
            byte[] buf = new byte[65536];
            long total = 0;
            int n;
            while ((n = in.read(buf)) != -1) {
                total += n;
                if (total > limit) throw new IOException("Respaldo demasiado grande");
                out.write(buf, 0, n);
            }
            out.getFD().sync();
        }
    }

    private static void validate(File file, String downgradeMessage) throws IOException {
        try (SQLiteDatabase db = SQLiteDatabase.openDatabase(
                file.getAbsolutePath(), null, SQLiteDatabase.OPEN_READONLY)) {
            if (db.getVersion() > PodDBAdapter.VERSION) {
                throw new IOException(downgradeMessage);
            }
            if (db.getVersion() <= 0) {
                throw new IOException("Version de base de datos incompatible");
            }
            try (Cursor c = db.rawQuery("PRAGMA quick_check", null)) {
                if (!c.moveToFirst() || !"ok".equalsIgnoreCase(c.getString(0))
                        || c.moveToNext()) {
                    throw new IOException("Base de datos danada");
                }
            }
            for (String table : new String[]{PodDBAdapter.TABLE_NAME_FEEDS,
                    PodDBAdapter.TABLE_NAME_FEED_ITEMS, PodDBAdapter.TABLE_NAME_FEED_MEDIA}) {
                try (Cursor c = db.rawQuery(
                        "SELECT name FROM sqlite_master WHERE type='table' AND name=?",
                        new String[]{table})) {
                    if (!c.moveToFirst()) throw new IOException("No es una base AntennaPod");
                }
            }
        } catch (android.database.sqlite.SQLiteException e) {
            throw new IOException("Base de datos no valida", e);
        }
    }

    public static synchronized void stage(Context context, Uri uri, String downgradeMessage) throws IOException {
        File db = context.getDatabasePath(PodDBAdapter.DATABASE_NAME);
        File parent = db.getParentFile();
        if (parent == null || (!parent.isDirectory() && !parent.mkdirs())) {
            throw new IOException("Directorio de base de datos no disponible");
        }
        File pending = sibling(db, ".rotti-pending");
        File active = sibling(db, ".rotti-rollback-active");
        if (pending.exists() || active.exists()) {
            throw new IOException("Hay una importacion pendiente. Reinicia primero.");
        }
        File tmp = File.createTempFile("rotti-import-", ".db", parent);
        try {
            try (InputStream in = context.getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IOException("Respaldo no disponible");
                copy(in, tmp, LIMIT);
            }
            validate(tmp, downgradeMessage);
            move(tmp, pending);
        } finally {
            tmp.delete();
            for (String suffix : new String[]{"-wal", "-shm", "-journal"}) {
                sibling(tmp, suffix).delete();
            }
        }
    }

    // Runs before SQLiteOpenHelper opens any connection in the new process.
    public static synchronized void applyPending(Context context) {
        File db = context.getDatabasePath(PodDBAdapter.DATABASE_NAME);
        File pending = sibling(db, ".rotti-pending");
        File active = sibling(db, ".rotti-rollback-active");
        try {
            if (!pending.exists()) {
                if (active.exists()) archive(db, active);
                return;
            }
            validate(pending, "Version de base de datos incompatible");
            if (!active.exists()) {
                File backup = sibling(db, ".rotti-copy-" + java.util.UUID.randomUUID());
                if (!backup.mkdir()) throw new IOException("No se pudo crear respaldo anterior");
                for (String suffix : SUFFIXES) {
                    File source = sibling(db, suffix);
                    if (source.exists()) {
                        try (InputStream in = new FileInputStream(source)) {
                            File target = new File(backup, db.getName() + suffix);
                            copy(in, target, Long.MAX_VALUE);
                            if (target.length() != source.length()) {
                                throw new IOException("Respaldo anterior incompleto");
                            }
                        }
                    }
                }
                // Publish complete recovery set before modifying any original.
                move(backup, active);
            }
            for (String suffix : new String[]{"-wal", "-shm", "-journal"}) {
                File sidecar = sibling(db, suffix);
                if (sidecar.exists() && !sidecar.delete()) {
                    throw new IOException("No se pudo separar el WAL anterior");
                }
            }
            // Atomic rename in the same filesystem. Recovery set remains available.
            move(pending, db);
            archive(db, active);
        } catch (IOException e) {
            // Do not silently create an empty database after a failed migration.
            throw new IllegalStateException("Importacion detenida; respaldo anterior conservado", e);
        }
    }

    private static void archive(File db, File active) throws IOException {
        move(active, sibling(db, ".rotti-rollback-" + java.util.UUID.randomUUID()));
    }
}
''')
replace(ui,'        builder.setMessage(R.string.import_ok);',
'''        builder.setMessage(getString(R.string.import_ok) + "\\n\\nRespaldo validado. La importacion se aplicara al reiniciar. "
                + "La base anterior se conservara en una copia privada de recuperacion.");''')

# 2: validate all MP3 frames, not only the first sample.
converter=app/"RottiAudioConverter.java"
replace(converter,'''                    if (test.readSampleData(
                            ByteBuffer.allocate(65536), 0) > 0) {
                        return;
                    }''',
'''                    decodeToEnd(test, f, expectedMs);
                    return;''')
s=read(converter)
assert s.rstrip().endswith("}")
changes[converter]=s.rstrip()[:-1]+'''
    private static void decodeToEnd(MediaExtractor extractor, MediaFormat format,
            long expectedMs) throws Exception {
        MediaCodec codec = MediaCodec.createDecoderByType("audio/mpeg");
        try {
            codec.configure(format, null, null, 0);
            codec.start();
            boolean inDone = false;
            boolean outDone = false;
            int rate = 0;
            int channels = 0;
            long frames = 0;
            long activity = SystemClock.elapsedRealtime();
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            while (!outDone) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new InterruptedIOException("Verificacion cancelada");
                }
                if (SystemClock.elapsedRealtime() - activity > 30000) {
                    throw new IOException("El MP3 no se puede decodificar completamente");
                }
                if (!inDone) {
                    int index = codec.dequeueInputBuffer(10000);
                    if (index >= 0) {
                        ByteBuffer input = codec.getInputBuffer(index);
                        if (input == null) throw new IOException("Buffer MP3 no disponible");
                        input.clear();
                        int size = extractor.readSampleData(input, 0);
                        if (size < 0) {
                            codec.queueInputBuffer(index, 0, 0, 0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inDone = true;
                        } else {
                            codec.queueInputBuffer(index, 0, size,
                                    extractor.getSampleTime(), 0);
                            extractor.advance();
                        }
                        activity = SystemClock.elapsedRealtime();
                    }
                }
                int index = codec.dequeueOutputBuffer(info, 10000);
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat pcm = codec.getOutputFormat();
                    int newRate = pcm.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    int newChannels = pcm.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    int encoding = pcm.containsKey("pcm-encoding")
                            ? pcm.getInteger("pcm-encoding") : AudioFormat.ENCODING_PCM_16BIT;
                    if (encoding != AudioFormat.ENCODING_PCM_16BIT
                            || newRate <= 0 || newChannels < 1 || newChannels > 2
                            || (rate != 0 && (rate != newRate || channels != newChannels))) {
                        throw new IOException("PCM de verificacion incompatible");
                    }
                    rate = newRate;
                    channels = newChannels;
                    activity = SystemClock.elapsedRealtime();
                } else if (index >= 0) {
                    try {
                        if (info.size > 0
                                && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            if (rate <= 0 || channels <= 0 || info.size % (2 * channels) != 0) {
                                throw new IOException("PCM MP3 incompleto");
                            }
                            frames += info.size / (2 * channels);
                        }
                        outDone = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                    } finally {
                        codec.releaseOutputBuffer(index, false);
                    }
                    activity = SystemClock.elapsedRealtime();
                }
            }
            if (rate <= 0 || frames <= 0 || Math.abs(frames * 1000L / rate - expectedMs)
                    > Math.max(2000L, expectedMs / 50L)) {
                throw new IOException("Duracion del MP3 decodificado incorrecta");
            }
        } finally {
            try { codec.stop(); } catch (Exception ignored) { }
            codec.release();
        }
    }
}
'''
# Explicit channel layout only; never guess a multichannel order.
replace(converter,'''                        if (newChannels != 1 && newChannels != 2) {
                            throw new IOException(
                                    "Esta version admite audio mono o estereo");
                        }''',
'''                        if (newChannels == 6) {
                            int mask = pcm.containsKey("channel-mask")
                                    ? pcm.getInteger("channel-mask") : 0;
                            // Android OUT_5POINT1 (back) and OUT_5POINT1_SIDE.
                            if (mask != 0xfc && mask != 0x63c) {
                                throw new IOException("Distribucion 5.1 no identificada");
                            }
                        } else if (newChannels != 1 && newChannels != 2) {
                            throw new IOException("Distribucion de canales no compatible");
                        }''')
replace(converter,'''                                    sampleRate, channels);''',
'''                                    sampleRate, channels == 6 ? 2 : channels);''')
replace(converter,'''                                    encoder.encode(samples, frames, out);''',
'''                                    if (channels == 6) {
                                        samples = RottiStereoMix.downmix51(samples);
                                    }
                                    encoder.encode(samples, frames, out);''')
add(app/"RottiStereoMix.java",'''package de.danoeh.antennapod.ui.screen.drawer;

final class RottiStereoMix {
    private RottiStereoMix() { }
    static short[] downmix51(short[] pcm) {
        if (pcm.length % 6 != 0) throw new IllegalArgumentException("Incomplete 5.1 frames");
        short[] stereo = new short[pcm.length / 3];
        for (int i = 0, j = 0; i < pcm.length; i += 6) {
            // FL FR FC LFE BL/SL BR/SR: prioritize dialogue, prevent clipping.
            double common = 0.707 * pcm[i + 2] + 0.25 * pcm[i + 3];
            stereo[j++] = sample((pcm[i] + common + 0.707 * pcm[i + 4]) / 2.664);
            stereo[j++] = sample((pcm[i + 1] + common + 0.707 * pcm[i + 5]) / 2.664);
        }
        return stereo;
    }
    private static short sample(double value) {
        return (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, Math.round(value)));
    }
}
''')

# 3: second confirmation, preserve content identity and refuse unsafe save targets.
activity=app/"RottiConvertActivity.java"
replace(activity,'''                verified = true;

                try (InputStream current''',
'''                verified = true;
                if (!confirmVerifiedReplacement()) {
                    throw new IOException("Cancelado. MP3 verificado conservado; video intacto");
                }

                try (InputStream current''')
replace(activity,'''                boolean deleted = original.delete();''',
'''                String from = RottiIdentity.hex(fingerprint);
                String to;
                try (InputStream in = getContentResolver().openInputStream(targetUri);
                     InputStream expected = new FileInputStream(completed)) {
                    if (in == null) throw new IOException("MP3 no disponible");
                    byte[] actual = digest(in);
                    if (!Arrays.equals(actual, digest(expected))) {
                        throw new IOException("MP3 modificado; video conservado");
                    }
                    to = RottiIdentity.hex(actual);
                }
                if (!RottiIdentity.link(getSharedPreferences("rotti_immersion", MODE_PRIVATE),
                        from, to)) {
                    throw new IOException("No se pudo conservar la identidad; video conservado");
                }
                if (destroyed || Thread.currentThread().isInterrupted()
                        || de.danoeh.antennapod.playback.service.PlaybackStatus
                            .isPlaying(check.getMedia())) {
                    throw new IOException("Video conservado por seguridad");
                }
                boolean deleted = original.delete();''')
replace(activity,'''    private byte[] digest(InputStream in) throws Exception {''',
'''    private boolean confirmVerifiedReplacement() throws InterruptedException {
        java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicBoolean confirmed =
                new java.util.concurrent.atomic.AtomicBoolean(false);
        runOnUiThread(() -> {
            if (destroyed || isFinishing()) {
                latch.countDown();
                return;
            }
            android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(this)
                    .setTitle("MP3 comprobado de principio a fin")
                    .setMessage("El audio completo se ha decodificado y la copia coincide. "
                            + "Confirma solo si deseas sustituir el episodio y borrar el video. "
                            + "Cancelar conserva ambos archivos.")
                    .setNegativeButton("Conservar video", null)
                    .setPositiveButton("Sustituir y borrar", (d, w) -> confirmed.set(true))
                    .create();
            dialog.setOnDismissListener(d -> latch.countDown());
            dialog.show();
        });
        latch.await();
        return confirmed.get() && !destroyed;
    }

    private byte[] digest(InputStream in) throws Exception {''')
replace(activity,'''            Uri target = data.getData();
            File completed = result;''',
'''            Uri target = data.getData();
            if (target.equals(convertedSource)) {
                status.setText("No se permite sobrescribir el video original");
                return;
            }
            File completed = result;''')
add(app/"RottiIdentity.java",'''package de.danoeh.antennapod.ui.screen.drawer;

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
''')
tracker=play/"RottiImmersionTracker.java"
replace(tracker,'''                String canonical = "content_f" + hashFile(source);''',
'''                String hash = hashFile(source);
                String alias = prefs.getString("rotti_alias_" + hash, hash);
                String canonical = "content_f" + (alias.matches("[0-9a-f]{64}") ? alias : hash);''')
replace(tracker,'''        last = now;
        long start = System.currentTimeMillis() - elapsed;''',
'''        last = now;
        if (elapsed == 0) return;
        long start = System.currentTimeMillis() - elapsed;''')

# 4: include aliases in portable backups; disclose conservative merge policy.
backup=app/"RottiBackupActivity.java"
replace(backup,'''                root.put("content_history", content);''',
'''                root.put("content_history", content);
                JSONObject aliases = new JSONObject();
                for (Map.Entry<String, ?> e : p.getAll().entrySet()) {
                    if (e.getKey().matches("rotti_alias_[0-9a-f]{64}")
                            && e.getValue() instanceof String
                            && ((String) e.getValue()).matches("[0-9a-f]{64}")) {
                        aliases.put(e.getKey(), e.getValue());
                    }
                }
                root.put("content_aliases", aliases);''')
replace(backup,'''                if (root.has("repeat_enabled")) {''',
'''                JSONObject aliases = root.optJSONObject("content_aliases");
                if (aliases != null) {
                    Iterator<String> aliasKeys = aliases.keys();
                    while (aliasKeys.hasNext()) {
                        String key = aliasKeys.next();
                        String value = aliases.getString(key);
                        String existing = p.getString(key, null);
                        if (!key.matches("rotti_alias_[0-9a-f]{64}")
                                || !value.matches("[0-9a-f]{64}")
                                || (existing != null && !existing.equals(value))) {
                            throw new IOException("Conflicto de identidad del respaldo");
                        }
                        editor.putString(key, value);
                    }
                }

                if (root.has("repeat_enabled")) {''')
replace(backup,'''Toast.makeText(this, "Historial recuperado",''',
'''Toast.makeText(this, "Historial recuperado: se conserva el maximo por fecha; no suma sesiones independientes",''')

# 5: repeat only on actual end, never on fast-forward or cast transition.
replace(play/"Media3PlaybackService.java",
'''        if (rottiRepeatEnabled
                && currentPlayable != null''',
'''        if (rottiRepeatEnabled
                && player != null
                && player.getPlaybackState() == Player.STATE_ENDED
                && currentPlayable != null''')

# 6: actual targeted JVM regression tests.
test=Path("app/src/test/java/de/danoeh/antennapod/ui/screen/drawer/RottiStereoMixTest.java")
add(test,'''package de.danoeh.antennapod.ui.screen.drawer;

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
''')
print("Checked", len(changes), "source files.")
if "--check" in sys.argv:
    print("CHECK ONLY: no files changed")
    sys.exit(0)
stamp=datetime.datetime.now().strftime("%Y%m%d-%H%M%S-%f")
backup_dir=Path("dist")/("source-before-stability-"+stamp)
for p in changes:
    if p.exists():
        dst=backup_dir/p
        dst.parent.mkdir(parents=True,exist_ok=True)
        shutil.copy2(p,dst)
for p,content in changes.items():
    p.parent.mkdir(parents=True,exist_ok=True)
    p.write_text(content,encoding="utf-8")
print("Source rollback:",backup_dir)
print("PATCH APPLIED. Compile and test before installing.")
