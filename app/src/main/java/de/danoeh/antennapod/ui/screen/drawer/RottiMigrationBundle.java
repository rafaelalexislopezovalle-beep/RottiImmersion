package de.danoeh.antennapod.ui.screen.drawer;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import androidx.documentfile.provider.DocumentFile;
import de.danoeh.antennapod.storage.importexport.DatabaseExporter;
import java.io.*;
import java.security.MessageDigest;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class RottiMigrationBundle {

    
    public static void unpack(Context c, android.net.Uri source,
            android.net.Uri destination) throws Exception {

        File db = null;
        File json = null;
        DocumentFile dbOutput = null;
        DocumentFile jsonOutput = null;

        try {
            db = File.createTempFile("restore-db-", ".db", c.getCacheDir());
            json = File.createTempFile("restore-rotti-", ".json", c.getCacheDir());

            boolean foundDb = false;
            boolean foundJson = false;

            try (InputStream raw = c.getContentResolver().openInputStream(source)) {
                if (raw == null) {
                    throw new IOException("ZIP no disponible");
                }

                try (java.util.zip.ZipInputStream zip =
                        new java.util.zip.ZipInputStream(raw)) {

                    ZipEntry entry;

                    while ((entry = zip.getNextEntry()) != null) {
                        File output;
                        long limit;

                        if ("AntennaPod.db".equals(entry.getName())
                                && !foundDb) {
                            foundDb = true;
                            output = db;
                            limit = 1073741824L;

                        } else if ("RottiImmersion.json".equals(entry.getName())
                                && !foundJson) {
                            foundJson = true;
                            output = json;
                            limit = 4194304L;

                        } else {
                            throw new IOException("Contenido ZIP invalido");
                        }

                        try (OutputStream out = new FileOutputStream(output)) {
                            byte[] buffer = new byte[65536];
                            long total = 0;
                            int n;

                            while ((n = zip.read(buffer)) != -1) {
                                total += n;
                                if (total > limit) {
                                    throw new IOException("Archivo demasiado grande");
                                }
                                out.write(buffer, 0, n);
                            }
                        }

                        zip.closeEntry();
                    }
                }
            }

            if (!foundDb || !foundJson) {
                throw new IOException("Respaldo incompleto");
            }

            try (SQLiteDatabase check = SQLiteDatabase.openDatabase(
                    db.getAbsolutePath(), null, SQLiteDatabase.OPEN_READONLY);
                 Cursor result = check.rawQuery("PRAGMA quick_check", null)) {

                if (check.getVersion() <= 0
                        || check.getVersion() >
                        de.danoeh.antennapod.storage.database.PodDBAdapter.VERSION
                        || !result.moveToFirst()
                        || !"ok".equalsIgnoreCase(result.getString(0))
                        || result.moveToNext()) {

                    throw new IOException("Base de datos invalida o incompatible");
                }
            }

            ByteArrayOutputStream buffer = new ByteArrayOutputStream();

            try (InputStream in = new FileInputStream(json)) {
                copy(in, buffer);
            }

            org.json.JSONObject root = new org.json.JSONObject(
                new String(buffer.toByteArray(),
                    java.nio.charset.StandardCharsets.UTF_8));

            int version = root.getInt("version");

            if (!"RottiImmersion".equals(root.getString("format"))
                    || version < 1 || version > 4) {
                throw new IOException("Estadisticas incompatibles");
            }

            root.getJSONObject("history");

            DocumentFile folder = DocumentFile.fromTreeUri(c, destination);

            if (folder == null || !folder.canWrite()) {
                throw new IOException("Carpeta no disponible");
            }

            String id = UUID.randomUUID().toString().substring(0, 8);

            dbOutput = folder.createFile(
                "application/x-sqlite3", "RottiRestore-" + id + ".db");

            jsonOutput = folder.createFile(
                "application/json", "RottiRestore-" + id + ".json");

            if (dbOutput == null || jsonOutput == null) {
                throw new IOException("No se pudieron crear los archivos");
            }

            writeVerified(c, db, dbOutput);
            writeVerified(c, json, jsonOutput);

        } catch (Exception e) {
            if (dbOutput != null) {
                dbOutput.delete();
            }

            if (jsonOutput != null) {
                jsonOutput.delete();
            }

            throw e;

        } finally {
            if (db != null) {
                db.delete();
                for (String suffix : new String[]{"-wal", "-shm", "-journal"}) {
                    new File(db.getAbsolutePath() + suffix).delete();
                }
            }

            if (json != null) {
                json.delete();
            }
        }
    }

    private static void writeVerified(Context c, File source,
            DocumentFile target) throws Exception {

        try (InputStream in = new FileInputStream(source);
             OutputStream out = c.getContentResolver()
                .openOutputStream(target.getUri(), "wt")) {

            if (out == null) {
                throw new IOException("Error de escritura");
            }

            copy(in, out);
        }

        try (InputStream original = new FileInputStream(source);
             InputStream saved = c.getContentResolver()
                .openInputStream(target.getUri())) {

            if (saved == null || !MessageDigest.isEqual(
                    digest(original), digest(saved))) {
                throw new IOException("Error de verificacion");
            }
        }
    }

    private RottiMigrationBundle() {
    }

    private static void copy(InputStream in, OutputStream out)
            throws IOException {
        byte[] buffer = new byte[65536];
        int n;
        while ((n = in.read(buffer)) != -1) {
            out.write(buffer, 0, n);
        }
    }

    private static byte[] digest(InputStream in) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] buffer = new byte[65536];
        int n;
        while ((n = in.read(buffer)) != -1) {
            md.update(buffer, 0, n);
        }
        return md.digest();
    }

    public static void write(Context context, DocumentFile folder,
            String date, byte[] statistics) throws Exception {

        File db = null;
        File bundle = null;
        DocumentFile target = null;

        try {
            db = File.createTempFile("rotti-db-", ".db",
                context.getCacheDir());

            try (FileOutputStream out = new FileOutputStream(db)) {
                int copied = DatabaseExporter.exportToStream(out, context);

                if (copied <= 0 || db.length() != copied) {
                    throw new IOException("Base de datos incompleta");
                }
            }

            try (SQLiteDatabase check = SQLiteDatabase.openDatabase(
                    db.getAbsolutePath(), null, SQLiteDatabase.OPEN_READONLY);
                 Cursor result = check.rawQuery("PRAGMA quick_check", null)) {

                if (!result.moveToFirst()
                        || !"ok".equalsIgnoreCase(result.getString(0))
                        || result.moveToNext()) {
                    throw new IOException("Base de datos inconsistente");
                }
            }

            bundle = File.createTempFile("rotti-bundle-", ".zip",
                context.getCacheDir());

            try (ZipOutputStream zip = new ZipOutputStream(
                    new BufferedOutputStream(new FileOutputStream(bundle)))) {

                zip.putNextEntry(new ZipEntry("AntennaPod.db"));

                try (InputStream in = new FileInputStream(db)) {
                    copy(in, zip);
                }

                zip.closeEntry();

                zip.putNextEntry(new ZipEntry("RottiImmersion.json"));
                zip.write(statistics);
                zip.closeEntry();
            }

            byte[] expected;

            try (InputStream in = new FileInputStream(bundle)) {
                expected = digest(in);
            }

            target = folder.createFile("application/zip",
                "RottiImmersion-Backup-" + date + "-"
                + UUID.randomUUID().toString().substring(0, 8) + ".zip");

            if (target == null) {
                throw new IOException("No se pudo crear el respaldo");
            }

            try (InputStream in = new FileInputStream(bundle);
                 OutputStream out = context.getContentResolver()
                    .openOutputStream(target.getUri(), "wt")) {

                if (out == null) {
                    throw new IOException("No se pudo escribir el respaldo");
                }

                copy(in, out);
            }

            try (InputStream in = context.getContentResolver()
                    .openInputStream(target.getUri())) {

                if (in == null ||
                        !MessageDigest.isEqual(expected, digest(in))) {
                    throw new IOException("Verificacion SHA-256 incorrecta");
                }
            }

        } catch (Exception ex) {
            if (target != null) {
                try {
                    target.delete();
                } catch (Exception ignored) {
                    // No afectar respaldos anteriores.
                }
            }

            throw ex;

        } finally {
            if (db != null) {
                db.delete();
                for (String suffix : new String[]{"-wal", "-shm", "-journal"}) {
                    new File(db.getAbsolutePath() + suffix).delete();
                }
            }

            if (bundle != null) {
                bundle.delete();
            }
        }
    }
}
