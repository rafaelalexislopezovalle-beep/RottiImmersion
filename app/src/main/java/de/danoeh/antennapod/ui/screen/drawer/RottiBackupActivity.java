package de.danoeh.antennapod.ui.screen.drawer;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.Toast;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.Map;
import org.json.JSONObject;
import de.danoeh.antennapod.playback.service.RottiClassification;

public class RottiBackupActivity extends Activity {
    
    static byte[] snapshot(SharedPreferences p) throws Exception {
        JSONObject root = new JSONObject();
                JSONObject values = new JSONObject();
                root.put("format", "RottiImmersion");
                root.put("version", 4);
                root.put("goal_minutes", p.getInt("goal_minutes", 360));

                for (Map.Entry<String, ?> e : p.getAll().entrySet()) {
                    if (e.getValue() instanceof Long
                            && e.getKey().matches(
                            "\\d{4}-\\d{2}-\\d{2}(?:_screen_(on|off)|_external)")) {
                        values.put(e.getKey(), e.getValue());
                    }
                }

                
                root.put("history", values);
                root.put("repeat_enabled",
                    p.getBoolean("repeat_enabled", false));

                JSONObject content = new JSONObject();

                for (Map.Entry<String, ?> e : p.getAll().entrySet()) {
                    if (e.getKey().matches(
                            "content_(?:[0-9]+|[fr][0-9a-f]{64}|p[0-9a-f]{32})_(on|off|last|completed|title|collection)")) {
                        content.put(e.getKey(), e.getValue());
                    }
                }

                root.put("content_history", content);
                JSONObject aliases = new JSONObject();
                for (Map.Entry<String, ?> e : p.getAll().entrySet()) {
                    if (e.getKey().matches("rotti_alias_[0-9a-f]{64}")
                            && e.getValue() instanceof String
                            && ((String) e.getValue()).matches("[0-9a-f]{64}")) {
                        aliases.put(e.getKey(), e.getValue());
                    }
                }
                root.put("content_aliases", aliases);
                JSONObject classified = new JSONObject();
                JSONObject preferences = new JSONObject();
                for (Map.Entry<String, ?> e : p.getAll().entrySet()) {
                    if (e.getValue() instanceof Long && RottiClassification.validKey(e.getKey())) {
                        classified.put(e.getKey(), e.getValue());
                    }
                }
                for (int i = 0; i < RottiClassification.AXES.length; i++) {
                    preferences.put(RottiClassification.preference(i), RottiClassification.choice(p, i));
                }
                root.put("classified_history", classified);
                root.put("classification_preferences", preferences);
                JSONObject goals = new JSONObject();
                for (String code : new String[]{"ru", "fr", "en", "es", "other"}) {
                    String k = "rotti_goal_" + code;
                    if (p.contains(k)) goals.put(k, p.getInt(k, 0));
                }
                root.put("language_goals", goals);


                
        byte[] result = root.toString(2)
            .getBytes(StandardCharsets.UTF_8);
        if (result.length > 4194304) {
            throw new IOException("Respaldo demasiado grande");
        }
        return result;
    }


    private static final int SAVE = 101;
    
    private static final int AUTO = 103;
    private static final int UNPACK_ZIP = 104;
    private static final int UNPACK_FOLDER = 105;
    private android.net.Uri migrationSource;


    private static final int RESTORE = 102;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        
        if (state != null) {
            String saved = state.getString("migration_source");
            if (saved != null) {
                migrationSource = android.net.Uri.parse(saved);
            }
            return;
        }
        
        
        if (getIntent().getBooleanExtra("migration", false)) {
            Intent zip = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            zip.addCategory(Intent.CATEGORY_OPENABLE);
            zip.setType("application/zip");
            startActivityForResult(zip, UNPACK_ZIP);
            return;
        }

        if (getIntent().getBooleanExtra("auto", false)) {
            Intent folder = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            folder.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(folder, AUTO);
            return;
        }
        boolean restore = getIntent().getBooleanExtra("restore", false);
        Intent i = new Intent(restore
                ? Intent.ACTION_OPEN_DOCUMENT
                : Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/json");
        if (!restore) {
            i.putExtra(Intent.EXTRA_TITLE,
                    "RottiImmersion-respaldo.json");
        }
        try {
            startActivityForResult(i, restore ? RESTORE : SAVE);
        } catch (Exception e) {
            Toast.makeText(this, "No hay selector de archivos",
                    Toast.LENGTH_LONG).show();
            finish();
        }
    }


    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (migrationSource != null) {
            state.putString("migration_source",
                migrationSource.toString());
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) {
            finish();
            return;
        }

        
        if (request == UNPACK_ZIP) {
            migrationSource = data.getData();
            Intent folder = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            folder.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            startActivityForResult(folder, UNPACK_FOLDER);
            return;
        }

        if (request == UNPACK_FOLDER) {
            final android.net.Uri source = migrationSource;
            final android.net.Uri destination = data.getData();

            if (source == null) {
                finish();
                return;
            }

            android.app.ProgressDialog progress =
                android.app.ProgressDialog.show(this,
                    "Recuperar respaldo", "Verificando archivos...",
                    true, false);

            new Thread(() -> {
                String message;

                try {
                    RottiMigrationBundle.unpack(
                        getApplicationContext(), source, destination);

                    message = "Archivos verificados. Importa el DB desde "
                        + "los ajustes de AntennaPod y el JSON desde "
                        + "Recuperar respaldo.";

                } catch (Exception e) {
                    message = "Error: " + e.getMessage();
                }

                final String resultMessage = message;

                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }

                    progress.dismiss();

                    new android.app.AlertDialog.Builder(this)
                        .setTitle("Recuperacion")
                        .setMessage(resultMessage)
                        .setPositiveButton("Aceptar", (dialog, which) ->
                            finish())
                        .setOnCancelListener(dialog -> finish())
                        .show();
                });
            }, "rotti-restore").start();

            return;
        }

        SharedPreferences p = getSharedPreferences(
                "rotti_immersion", Context.MODE_PRIVATE);

        try {
            
            if (request == AUTO) {
                
                int required = Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;

                if ((data.getFlags() & required) != required) {
                    throw new IOException("La carpeta requiere permisos de lectura y escritura");
                }

                getContentResolver().takePersistableUriPermission(
                    data.getData(),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);


                if (!p.edit().putString("auto_backup_folder",
                        data.getData().toString()).commit()) {
                    throw new IOException("No se pudo guardar la carpeta");
                }

                RottiAutoBackupWorker.schedule(this);
                Toast.makeText(this, "Respaldo automatico activado",
                    Toast.LENGTH_LONG).show();

            } else if (request == SAVE) {
                byte[] payload = snapshot(p);

                try (OutputStream out = getContentResolver()
                        .openOutputStream(data.getData(), "wt")) {
                    if (out == null) {
                        throw new IOException("Archivo no disponible");
                    }
                    out.write(payload);
                }

                Toast.makeText(this, "Respaldo guardado",
                        Toast.LENGTH_LONG).show();

            } else if (request == RESTORE) {
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();

                try (InputStream in = getContentResolver()
                        .openInputStream(data.getData())) {
                    if (in == null) {
                        throw new IOException("Archivo no disponible");
                    }

                    byte[] bytes = new byte[8192];
                    int n;
                    while ((n = in.read(bytes)) != -1) {
                        if (buffer.size() + n > 4194304) {
                            throw new IOException("Respaldo demasiado grande");
                        }
                        buffer.write(bytes, 0, n);
                    }
                }

                JSONObject root = new JSONObject(
                        new String(buffer.toByteArray(),
                        StandardCharsets.UTF_8));

                if (!"RottiImmersion".equals(root.getString("format"))
                        || (root.getInt("version") < 1 || root.getInt("version") > 4)) {
                    throw new IOException("Respaldo incompatible");
                }

                JSONObject values = root.getJSONObject("history");
                SharedPreferences.Editor editor = p.edit();
                Iterator<String> keys = values.keys();

                while (keys.hasNext()) {
                    String k = keys.next();
                    if (!k.matches(
                            "\\d{4}-\\d{2}-\\d{2}(?:_screen_(on|off)|_external)")) {
                        throw new IOException("Registro invalido");
                    }

                    long value = values.getLong(k);
                    if (value < 0 || value > 172800000L) {
                        throw new IOException("Duracion invalida");
                    }

                    editor.putLong(k, Math.max(p.getLong(k, 0), value));
                }

                
                JSONObject content = root.optJSONObject("content_history");

                if (content != null) {
                    Iterator<String> entries = content.keys();

                    while (entries.hasNext()) {
                        String k = entries.next();

                        if (!k.matches(
                                "content_(?:[0-9]+|[fr][0-9a-f]{64}|p[0-9a-f]{32})_(on|off|last|completed|title|collection)")) {
                            throw new IOException("Identificador invalido");
                        }

                        if (k.endsWith("_title") || k.endsWith("_collection")) {
                            String value = content.getString(k);
                            if (value.length() > 8192) {
                                throw new IOException("Texto invalido");
                            }
                            String previous = p.getString(k, null);
                            
                            if (previous != null && !previous.equals(value)
                                    && k.matches("content_[0-9]+_.*")) {
                                throw new IOException(
                                    "Conflicto de identidad del contenido");
                            }
                            editor.putString(k, value);
                        } else {
                            long value = content.getLong(k);
                            if (value < 0 || value > 10000000000000L) {
                                throw new IOException("Valor invalido");
                            }
                            editor.putLong(k,
                                Math.max(p.getLong(k, 0), value));
                        }
                    }
                }

                JSONObject aliases = root.optJSONObject("content_aliases");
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

                JSONObject classified = root.optJSONObject("classified_history");
                if (classified != null) {
                    Iterator<String> entries = classified.keys();
                    while (entries.hasNext()) {
                        String key = entries.next();
                        long value = classified.getLong(key);
                        if (!RottiClassification.validKey(key) || value < 0 || value > 172800000L) {
                            throw new IOException("Registro clasificado inválido");
                        }
                        editor.putLong(key, Math.max(p.getLong(key, 0), value));
                    }
                }
                JSONObject preferences = root.optJSONObject("classification_preferences");
                if (preferences != null) {
                    for (int i = 0; i < RottiClassification.AXES.length; i++) {
                        String key = RottiClassification.preference(i);
                        if (preferences.has(key)) {
                            String value = preferences.getString(key);
                            if (!RottiClassification.valid(i, value)) {
                                throw new IOException("Etiqueta inválida");
                            }
                            editor.putString(key, value);
                        }
                    }
                }

                JSONObject goals = root.optJSONObject("language_goals");
                if (goals != null) {
                    for (String code : new String[]{"ru", "fr", "en", "es", "other"}) {
                        String key = "rotti_goal_" + code;
                        if (goals.has(key)) {
                            int m = goals.getInt(key);
                            if (m < 0 || m > 1440) throw new IOException("Meta inválida");
                            editor.putInt(key, m);
                        }
                    }
                }
                if (root.has("repeat_enabled")) {
                    editor.putBoolean("repeat_enabled",
                        root.getBoolean("repeat_enabled"));
                }

                int goal = root.optInt("goal_minutes", 360);
                if (goal >= 1 && goal <= 1440) {
                    editor.putInt("goal_minutes", goal);
                }

                if (!editor.commit()) {
                    throw new IOException("No se pudo guardar");
                }

                RottiGoalWidget.refresh(this);
                Toast.makeText(this, "Historial recuperado: se conserva el maximo por fecha; no suma sesiones independientes",
                        Toast.LENGTH_LONG).show();
            }
        } catch (Exception e) {
            Toast.makeText(this, "Error: " + e.getMessage(),
                    Toast.LENGTH_LONG).show();
        }

        finish();
    }
}
