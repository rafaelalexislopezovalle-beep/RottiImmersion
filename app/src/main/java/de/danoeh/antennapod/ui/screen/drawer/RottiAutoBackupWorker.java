package de.danoeh.antennapod.ui.screen.drawer;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import androidx.documentfile.provider.DocumentFile;
import androidx.work.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.TimeUnit;

public class RottiAutoBackupWorker extends Worker {

    public RottiAutoBackupWorker(Context c, WorkerParameters params) {
        super(c, params);
    }

    public static void schedule(Context c) {
        WorkManager manager = WorkManager.getInstance(c);

        manager.enqueueUniquePeriodicWork(
            "rotti_daily_backup",
            ExistingPeriodicWorkPolicy.KEEP,
            new PeriodicWorkRequest.Builder(
                RottiAutoBackupWorker.class, 24, TimeUnit.HOURS)
                .setInitialDelay(24, TimeUnit.HOURS)
                .build());

        manager.enqueueUniqueWork(
            "rotti_immediate_backup",
            ExistingWorkPolicy.KEEP,
            new OneTimeWorkRequest.Builder(
                RottiAutoBackupWorker.class).build());
    }

    public static void disable(Context c) {
        c.getSharedPreferences("rotti_immersion", Context.MODE_PRIVATE)
            .edit().remove("auto_backup_folder").apply();

        WorkManager manager = WorkManager.getInstance(c);
        manager.cancelUniqueWork("rotti_daily_backup");
        manager.cancelUniqueWork("rotti_immediate_backup");
    }

    @Override
    public Result doWork() {
        Context c = getApplicationContext();
        SharedPreferences p = c.getSharedPreferences(
            "rotti_immersion", Context.MODE_PRIVATE);

        String location = p.getString("auto_backup_folder", null);
        if (location == null) {
            return Result.success();
        }

        DocumentFile file = null;

        try {
            DocumentFile folder = DocumentFile.fromTreeUri(
                c, Uri.parse(location));

            if (folder == null || !folder.canWrite()) {
                throw new IOException("Carpeta no disponible");
            }

            byte[] original = RottiBackupActivity.snapshot(p);

            String date = new SimpleDateFormat(
                "yyyy-MM-dd_HH-mm-ss", Locale.ROOT).format(new Date());

            file = folder.createFile("application/json",
                "RottiImmersion_" + date + "_"
                + UUID.randomUUID().toString().substring(0, 8));

            if (file == null) {
                throw new IOException("No se pudo crear la copia");
            }

            try (OutputStream out = c.getContentResolver()
                    .openOutputStream(file.getUri(), "wt")) {
                if (out == null) {
                    throw new IOException("Error de escritura");
                }
                out.write(original);
            }

            ByteArrayOutputStream recovered = new ByteArrayOutputStream();

            try (InputStream in = c.getContentResolver()
                    .openInputStream(file.getUri())) {
                if (in == null) {
                    throw new IOException("Error de verificacion");
                }

                byte[] buffer = new byte[8192];
                int n;

                while ((n = in.read(buffer)) != -1) {
                    if (recovered.size() + n > original.length) {
                        throw new IOException("Tamano incorrecto");
                    }
                    recovered.write(buffer, 0, n);
                }
            }

            if (!Arrays.equals(original, recovered.toByteArray())) {
                throw new IOException("Copia incorrecta");
            }

            
            // Conservar el JSON incluso si falla el respaldo integral.
            file = null;

            RottiMigrationBundle.write(c, folder, date, original);

            p.edit().putString("auto_backup_last", date).apply();

            return Result.success();

        } catch (Exception e) {
            if (file != null) {
                try {
                    file.delete();
                } catch (Exception ignored) {
                    // Conservar las copias anteriores.
                }
            }

            android.util.Log.w("RottiBackup", "Backup failed", e);
            return Result.retry();
        }
    }
}
