package de.danoeh.antennapod.ui.screen.drawer;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.*;

import java.io.*;
import java.security.MessageDigest;
import java.util.Arrays;

public final class RottiConvertActivity extends Activity {

    private static final int OPEN = 201;
    private static final int SAVE = 202;

    private ProgressBar progress;
    private TextView status;
    private Button select;

    private Button save;
    private Button replace;
    private Uri convertedSource;
    private byte[] sourceFingerprint;

    private File result;
    private Thread worker;
    private volatile boolean destroyed;
    private String name = "RottiImmersion";

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);

        getWindow().addFlags(
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(32, 48, 32, 32);

        TextView title = new TextView(this);
        title.setText("RottiImmersion - MP3");
        title.setTextSize(26);
        title.setTextColor(Color.rgb(255, 122, 0));
        root.addView(title);

        status = new TextView(this);
        status.setTextSize(17);
        status.setPadding(0, 32, 0, 32);
        status.setText("Selecciona un video. El original se conservara.");
        root.addView(status);

        progress = new ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        root.addView(progress);

        select = new Button(this);
        select.setText("Seleccionar video");
        root.addView(select);

        save = new Button(this);
        save.setText("Guardar MP3");
        save.setEnabled(false);

        root.addView(save);

        replace = new Button(this);
        replace.setText("Sustituir video por MP3");
        replace.setEnabled(false);
        root.addView(replace);

        replace.setOnClickListener(v ->
            new android.app.AlertDialog.Builder(this)
                .setTitle("Sustituir video")
                .setMessage("Se guardara el MP3 en la misma coleccion. "
                    + "El video original se eliminara solo despues de "
                    + "verificar el archivo y la base de datos. "
                    + "Deten la reproduccion y no actualices la carpeta "
                    + "durante esta operacion.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Sustituir", (dialog, which) ->
                    replaceOriginal())
                .show());


        Button cancel = new Button(this);
        cancel.setText("Cerrar / cancelar");
        root.addView(cancel);

        setContentView(root);

        select.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.setType("video/*");
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(intent, OPEN);
        });

        save.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.setType("audio/mpeg");
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.putExtra(Intent.EXTRA_TITLE, name + ".mp3");
            startActivityForResult(intent, SAVE);
        });

        cancel.setOnClickListener(v -> finish());

        String source = getIntent().getStringExtra("source");

        if (source != null && !source.isEmpty()) {
            Uri uri = Uri.parse(source);

            if (uri.getScheme() == null) {
                uri = Uri.fromFile(new File(source));
            }

            startConversion(uri);
        }
    }

    private void startConversion(Uri source) {

        if (worker != null && worker.isAlive()) return;

        if (result != null) result.delete();

        result = null;
        convertedSource = null;
        sourceFingerprint = null;
        replace.setEnabled(false);


        select.setEnabled(false);
        save.setEnabled(false);

        progress.setProgress(0);
        progress.setIndeterminate(true);
        status.setText("Convirtiendo a MP3...");

        String title = getIntent().getStringExtra("title");

        if (title == null) {
            try (android.database.Cursor cursor =
                    getContentResolver().query(source,
                    new String[]{
                        android.provider.OpenableColumns.DISPLAY_NAME
                    }, null, null, null)) {

                if (cursor != null && cursor.moveToFirst()) {
                    title = cursor.getString(0);
                }
            } catch (Exception ignored) {}
        }

        if (title != null) {
            name = title.replaceAll("\\.[^.]+$", "")
                    .replace('/', '_').replace('\\', '_');
        }

        worker = new Thread(() -> {

            File temp = null;

            try {
                temp = File.createTempFile(
                        "rotti-audio-", ".mp3", getCacheDir());


                final byte[] fingerprint;

                if (getIntent().getLongExtra("rotti_item_id", 0) > 0
                        && source.toString().equals(
                            getIntent().getStringExtra("source"))
                        && "content".equals(source.getScheme())) {

                    try (InputStream in = getContentResolver()
                            .openInputStream(source)) {

                        if (in == null) {
                            throw new IOException("Video no disponible");
                        }
                        fingerprint = digest(in);
                    }

                } else {
                    fingerprint = null;
                }

                RottiAudioConverter.convert(
                        getApplicationContext(), source, temp,
                        percent -> runOnUiThread(() -> {
                            if (destroyed) return;
                            progress.setIndeterminate(false);
                            progress.setProgress(percent);
                            status.setText("Convirtiendo: " + percent + "%");
                        }));

                File completed = temp;

                runOnUiThread(() -> {
                    if (destroyed) {
                        completed.delete();
                        return;
                    }


                    result = completed;
                    convertedSource = source;
                    sourceFingerprint = fingerprint;
                    replace.setEnabled(fingerprint != null);

                    progress.setIndeterminate(false);
                    progress.setProgress(100);
                    status.setText(
                            "MP3 convertido y duracion verificada.\n"
                            + (completed.length() / 1048576)
                            + " MB. El video sigue intacto.");

                    save.setEnabled(true);
                    select.setEnabled(true);
                });

            } catch (Exception | LinkageError e) {

                if (temp != null) temp.delete();

                runOnUiThread(() -> {
                    if (destroyed) return;
                    progress.setIndeterminate(false);
                    status.setText("Error: " + e.getMessage());
                    select.setEnabled(true);
                });
            }
        }, "rotti-conversion");

        worker.start();
    }


    private void replaceOriginal() {
        if (result == null || convertedSource == null
                || sourceFingerprint == null
                || (worker != null && worker.isAlive())) {
            return;
        }

        final File completed = result;
        final Uri source = convertedSource;
        final byte[] fingerprint = sourceFingerprint.clone();

        final long itemId = getIntent().getLongExtra("rotti_item_id", 0);
        final long mediaId = getIntent().getLongExtra("rotti_media_id", 0);
        final long feedId = getIntent().getLongExtra("rotti_feed_id", 0);

        select.setEnabled(false);
        save.setEnabled(false);
        replace.setEnabled(false);
        progress.setIndeterminate(true);
        status.setText("Preparando sustitucion segura...");

        worker = new Thread(() -> {
            androidx.documentfile.provider.DocumentFile target = null;
            boolean verified = false;
            boolean databaseAttempted = false;

            try {
                de.danoeh.antennapod.model.feed.FeedItem item =
                    de.danoeh.antennapod.storage.database.DBReader
                        .getFeedItem(itemId);

                if (item == null || item.getMedia() == null
                        || item.getFeedId() != feedId
                        || item.getMedia().getId() != mediaId
                        || !source.toString().equals(
                            item.getMedia().getLocalFileUrl())
                        || item.getMedia().getMediaType() !=
                            de.danoeh.antennapod.model.playback.MediaType.VIDEO) {

                    throw new IOException("El episodio original ha cambiado");
                }

                boolean local = false;

                for (de.danoeh.antennapod.model.feed.Feed f :
                        de.danoeh.antennapod.storage.database.DBReader.getFeedList()) {
                    if (f.getId() == feedId && f.isLocalFeed()) {
                        local = true;
                        break;
                    }
                }

                if (!local) {
                    throw new IOException("Solo se permiten colecciones locales");
                }

                if (de.danoeh.antennapod.playback.service.PlaybackStatus
                        .isPlaying(item.getMedia())) {

                    throw new IOException(
                        "Selecciona otro episodio antes de sustituir este video");
                }

                Uri tree = android.provider.DocumentsContract
                    .buildTreeDocumentUri(source.getAuthority(),
                        android.provider.DocumentsContract
                            .getTreeDocumentId(source));

                androidx.documentfile.provider.DocumentFile folder =
                    androidx.documentfile.provider.DocumentFile
                        .fromTreeUri(this, tree);

                if (folder == null || !folder.canWrite()) {
                    throw new IOException("La carpeta no permite escritura");
                }

                androidx.documentfile.provider.DocumentFile original = null;
                java.util.Set<Uri> existing = new java.util.HashSet<>();

                for (androidx.documentfile.provider.DocumentFile f :
                        folder.listFiles()) {

                    existing.add(f.getUri());

                    if (f.getUri().equals(source) && f.isFile()) {
                        original = f;
                    }
                }

                if (original == null || original.getName() == null
                        || !original.canWrite()
                        || !original.getName().equals(item.getLink())) {

                    throw new IOException(
                        "No se pudo identificar el video original con seguridad");
                }

                String oldName = original.getName();
                int dot = oldName.lastIndexOf('.');
                String stem = dot > 0 ? oldName.substring(0, dot) : oldName;
                String newName = stem + ".mp3";

                if (folder.findFile(newName) != null) {
                    throw new IOException("Ya existe un MP3 con ese nombre");
                }

                target = folder.createFile("audio/mpeg", stem);

                if (target == null) {
                    throw new IOException("No se pudo crear el MP3");
                }

                if (existing.contains(target.getUri())) {
                    target = null;
                    throw new IOException("El proveedor devolvio un archivo existente");
                }

                if (!newName.equals(target.getName())) {
                    throw new IOException("Nombre de destino inesperado");
                }

                Uri targetUri = target.getUri();

                try (InputStream in = new FileInputStream(completed);
                     OutputStream out = getContentResolver()
                        .openOutputStream(targetUri, "wt")) {

                    if (out == null) {
                        throw new IOException("Destino no disponible");
                    }

                    byte[] buffer = new byte[65536];
                    int n;

                    while ((n = in.read(buffer)) != -1) {
                        if (destroyed || Thread.currentThread().isInterrupted()) {
                            throw new InterruptedException();
                        }
                        out.write(buffer, 0, n);
                    }
                }

                try (InputStream in = new FileInputStream(completed);
                     InputStream out = getContentResolver()
                        .openInputStream(targetUri)) {

                    if (out == null || !Arrays.equals(digest(in), digest(out))) {
                        throw new IOException("Fallo de verificacion del MP3");
                    }
                }

                verified = true;
                if (!confirmVerifiedReplacement()) {
                    throw new IOException("Cancelado. MP3 verificado conservado; video intacto");
                }

                try (InputStream current = getContentResolver()
                        .openInputStream(source)) {

                    if (current == null
                            || !Arrays.equals(fingerprint, digest(current))) {
                        throw new IOException("El video original ha sido modificado");
                    }
                }

                if (destroyed || Thread.currentThread().isInterrupted()
                        || de.danoeh.antennapod.playback.service.PlaybackStatus
                            .isPlaying(item.getMedia())) {

                    throw new IOException("Operacion detenida por seguridad");
                }

                databaseAttempted = true;

                de.danoeh.antennapod.storage.database.DBWriter
                    .rottiReplaceLocal(itemId, mediaId, feedId, oldName,
                        source.toString(), newName, targetUri.toString(),
                        completed.length()).get();

                de.danoeh.antennapod.model.feed.FeedItem check =
                    de.danoeh.antennapod.storage.database.DBReader
                        .getFeedItem(itemId);

                if (check == null || check.getMedia() == null
                        || check.getMedia().getId() != mediaId
                        || !newName.equals(check.getLink())
                        || !targetUri.toString().equals(
                            check.getMedia().getLocalFileUrl())
                        || check.getMedia().getMediaType() !=
                            de.danoeh.antennapod.model.playback.MediaType.AUDIO) {

                    throw new IOException(
                        "No se pudo verificar la nueva base de datos");
                }

                if (destroyed || Thread.currentThread().isInterrupted()
                        || de.danoeh.antennapod.playback.service.PlaybackStatus
                            .isPlaying(check.getMedia())) {

                    throw new IOException("Video conservado por seguridad");
                }

                String from = RottiIdentity.hex(fingerprint);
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
                boolean deleted = original.delete();

                final String message = deleted
                    ? "Sustitucion completada. MP3 verificado, "
                        + "episodio conservado y video eliminado."
                    : "MP3 incorporado. El proveedor no permitio "
                        + "eliminar el video original.";

                runOnUiThread(() -> {
                    if (destroyed) return;
                    progress.setIndeterminate(false);
                    progress.setProgress(100);
                    status.setText(message);
                    select.setEnabled(true);
                    save.setEnabled(true);
                });

            } catch (Exception e) {

                if (target != null && !verified && !databaseAttempted) {
                    target.delete();
                }

                final String message = "Sustitucion detenida: "
                    + e.getMessage()
                    + "\nComprueba la coleccion. No se ordeno eliminar el video "
                    + "si las verificaciones no finalizaron.";

                runOnUiThread(() -> {
                    if (destroyed) return;
                    progress.setIndeterminate(false);
                    status.setText(message);
                    select.setEnabled(true);
                    save.setEnabled(true);
                });
            }

        }, "rotti-replacement");

        worker.start();
    }

    private boolean confirmVerifiedReplacement() throws InterruptedException {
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

    private byte[] digest(InputStream in) throws Exception {
        MessageDigest hash = MessageDigest.getInstance("SHA-256");
        byte[] buffer = new byte[65536];
        int size;

        while ((size = in.read(buffer)) != -1) {

            if (Thread.currentThread().isInterrupted()) {
                throw new java.io.InterruptedIOException();
            }
            hash.update(buffer, 0, size);

        }

        return hash.digest();
    }

    @Override
    protected void onActivityResult(
            int request, int code, Intent data) {

        super.onActivityResult(request, code, data);

        if (code != RESULT_OK || data == null
                || data.getData() == null) return;

        if (request == OPEN) {

            startConversion(data.getData());

        } else if (request == SAVE && result != null) {

            Uri target = data.getData();
            if (target.equals(convertedSource)) {
                status.setText("No se permite sobrescribir el video original");
                return;
            }
            File completed = result;

            select.setEnabled(false);
            save.setEnabled(false);
            replace.setEnabled(false);
            status.setText("Guardando y verificando archivo...");
            progress.setIndeterminate(true);

            worker = new Thread(() -> {
                try {
                    try (InputStream in = new FileInputStream(completed);
                         OutputStream out = getContentResolver()
                                 .openOutputStream(target, "wt")) {

                        if (out == null) {
                            throw new IOException("Destino no disponible");
                        }

                        byte[] bytes = new byte[65536];
                        int size;

                        while ((size = in.read(bytes)) != -1) {
                            if (Thread.currentThread().isInterrupted()) {
                                throw new InterruptedException();
                            }
                            out.write(bytes, 0, size);
                        }
                    }

                    try (InputStream original =
                                 new FileInputStream(completed);
                         InputStream saved =
                                 getContentResolver().openInputStream(target)) {

                        if (saved == null || !Arrays.equals(
                                digest(original), digest(saved))) {
                            throw new IOException(
                                    "No coinciden los archivos");
                        }
                    }

                    runOnUiThread(() -> {
                        if (destroyed) return;
                        progress.setIndeterminate(false);
                        progress.setProgress(100);
                        status.setText(
                                "MP3 guardado y copia verificada.\n"
                                + "El video original se ha conservado.");
                        select.setEnabled(true);
                        save.setEnabled(true);
                    });

                } catch (Exception e) {
                    runOnUiThread(() -> {
                        if (destroyed) return;
                        progress.setIndeterminate(false);
                        status.setText("Error al guardar: " + e.getMessage());
                        select.setEnabled(true);
                        save.setEnabled(true);
                    });
                } finally {
                    if (destroyed) completed.delete();
                }
            }, "rotti-save");

            worker.start();
        }
    }

    @Override
    protected void onDestroy() {
        destroyed = true;

        if (worker != null && worker.isAlive()) {
            worker.interrupt();
        } else if (result != null) {
            result.delete();
        }

        super.onDestroy();
    }
}
