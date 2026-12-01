package de.danoeh.antennapod.storage.database;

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
