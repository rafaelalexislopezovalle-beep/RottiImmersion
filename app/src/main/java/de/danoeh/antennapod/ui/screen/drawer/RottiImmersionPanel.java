package de.danoeh.antennapod.ui.screen.drawer;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import java.text.SimpleDateFormat;
import java.util.*;

public final class RottiImmersionPanel {

    private static final int GOLD = Color.rgb(213, 164, 92);

    private static String duration(long ms) {
        long m = ms / 60000;
        return (m / 60) + " h " + (m % 60) + " min";
    }

    private static String date(int offset) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, offset);
        return new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
                .format(c.getTime());
    }

    private static TextView text(Context c, LinearLayout box, int size) {
        TextView t = new TextView(c);
        t.setTextSize(size);
        t.setTextColor(Color.WHITE);
        t.setPadding(0, 12, 0, 12);
        box.addView(t);
        return t;
    }

    private static TreeMap<String, long[]> history(SharedPreferences p) {
        TreeMap<String, long[]> data = new TreeMap<>();
        for (Map.Entry<String, ?> e : p.getAll().entrySet()) {
            String k = e.getKey();
            if (!(e.getValue() instanceof Long)
                    || !k.matches("\\d{4}-\\d{2}-\\d{2}(?:_screen_(on|off)|_external)")) {
                continue;
            }
            String dayKey = k.substring(0, 10);
            long[] day = data.get(dayKey);
            if (day == null) {
                day = new long[3];
                data.put(dayKey, day);
            }
            day[k.endsWith("_external") ? 2 : k.endsWith("_on") ? 0 : 1] = (Long) e.getValue();
        }
        return data;
    }

    public static void show(Context c) {
        new AlertDialog.Builder(c).setTitle("RottiImmersion")
                .setView(createContent(c)).setPositiveButton("Cerrar", null).show();
    }

    public static ScrollView createContent(Context c) {
        SharedPreferences p = c.getSharedPreferences(
                "rotti_immersion", Context.MODE_PRIVATE);

        ScrollView scroll = new ScrollView(c);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xff131313);
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * c.getResources()
                .getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, pad);
        scroll.addView(box);

        TextView headline = text(c, box, 26);
        headline.setTextColor(GOLD);

        ProgressBar progress = new ProgressBar(c, null,
                android.R.attr.progressBarStyleHorizontal);
        progress.setMax(1000);
        progress.setProgressTintList(ColorStateList.valueOf(GOLD));
        box.addView(progress);

        TextView remaining = text(c, box, 15);
        TextView screenOn = text(c, box, 17);
        TextView screenOff = text(c, box, 17);
        TextView totals = text(c, box, 18);

        
        androidx.appcompat.widget.SwitchCompat repeat = new androidx.appcompat.widget.SwitchCompat(c);
        repeat.setText("Repeticion automatica");
        repeat.setTextSize(16);
        repeat.setTextColor(Color.WHITE);
        repeat.setPadding(0, 16, 0, 16);
        repeat.setChecked(p.getBoolean("repeat_enabled", false));

        repeat.setOnCheckedChangeListener((button, checked) ->
                p.edit().putBoolean(
                        "repeat_enabled", checked).apply());

        box.addView(repeat);

        
        Button convert = new Button(c);
        convert.setText("Convertir video a MP3");
        box.addView(convert);
        convert.setOnClickListener(v ->
                c.startActivity(new Intent(c, RottiConvertActivity.class)));

        
        Button manual = new Button(c);
        manual.setText("Registrar inmersion externa");
        box.addView(manual);
        manual.setOnClickListener(v -> {
            EditText input = new EditText(c);
            input.setInputType(InputType.TYPE_CLASS_NUMBER);
            String key = date(0) + "_external";
            input.setText(String.valueOf(p.getLong(key, 0) / 60000L));
            new AlertDialog.Builder(c)
                .setTitle("Minutos externos totales de hoy")
                .setView(input)
                .setPositiveButton("Guardar", (dlg, which) -> {
                    try {
                        int m = Integer.parseInt(input.getText().toString());
                        if (m < 0 || m > 1440) {
                            throw new IllegalArgumentException();
                        }
                        p.edit().putLong(key, m * 60000L).apply();
                        RottiGoalWidget.refresh(c);
                    } catch (IllegalArgumentException ex) {
                        Toast.makeText(c, "Duracion invalida",
                            Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
        });
        
        Button archive = new Button(c);
        archive.setText("Historial permanente");
        box.addView(archive);
        archive.setOnClickListener(v -> {
            StringBuilder report = new StringBuilder();
            for (String k : new TreeSet<>(p.getAll().keySet())) {
                if (!k.startsWith("content_") || !k.endsWith("_title")) {
                    continue;
                }
                String id = k.substring(0, k.length() - 6);
                long on = p.getLong(id + "_on", 0);
                long off = p.getLong(id + "_off", 0);
                report.append(p.getString(k, "Sin titulo"))
                    .append("\n")
                    .append(p.getString(id + "_collection", ""))
                    .append("\nTotal: ").append(duration(on + off))
                    .append("\nLlegadas al final: ")
                    .append(p.getLong(id + "_completed", 0))
                    .append("\nPantalla encendida: ").append(duration(on))
                    .append("\nPantalla apagada: ").append(duration(off))
                    .append("\n\n");
            }
            new AlertDialog.Builder(c)
                .setTitle("Historial permanente")
                .setMessage(report.length() == 0
                    ? "Aun no hay contenido registrado" : report.toString())
                .setPositiveButton("Cerrar", null)
                .show();
        });

        Button goal = new Button(c);
        goal.setText("Cambiar meta diaria");
        box.addView(goal);

        Button export = new Button(c);
        export.setText("Compartir estadísticas CSV");
        box.addView(export);

        
        
        Button automatic = new Button(c);
        automatic.setText("Respaldo automatico");
        box.addView(automatic);
        automatic.setOnClickListener(v -> {
            new AlertDialog.Builder(c)
                .setTitle("Proteccion del historial")
                .setMessage("Ultima copia: "
                    + p.getString("auto_backup_last", "Ninguna"))
                .setPositiveButton("Elegir carpeta", (dlg, which) -> {
                    Intent i = new Intent(c, RottiBackupActivity.class);
                    i.putExtra("auto", true);
                    c.startActivity(i);
                })
                .setNegativeButton("Desactivar", (dlg, which) ->
                    RottiAutoBackupWorker.disable(c))
                .setNeutralButton("Cerrar", null)
                .show();
        });

        Button backup = new Button(c);
        backup.setText("Guardar respaldo");
        box.addView(backup);
        backup.setOnClickListener(v -> {
            Intent i = new Intent(c, RottiBackupActivity.class);
            i.putExtra("restore", false);
            c.startActivity(i);
        });

        
        Button migration = new Button(c);
        migration.setText("Recuperar respaldo ZIP");
        box.addView(migration);
        migration.setOnClickListener(v -> {
            Intent i = new Intent(c, RottiBackupActivity.class);
            i.putExtra("migration", true);
            c.startActivity(i);
        });

        Button restore = new Button(c);
        restore.setText("Recuperar respaldo");
        box.addView(restore);
        restore.setOnClickListener(v -> {
            Intent i = new Intent(c, RottiBackupActivity.class);
            i.putExtra("restore", true);
            c.startActivity(i);
        });

        TextView recent = text(c, box, 14);

        Handler handler = new Handler(Looper.getMainLooper());

        Runnable update = new Runnable() {
            @Override
            public void run() {
                int targetMinutes = Math.max(1,
                        p.getInt("goal_minutes", 360));
                long target = targetMinutes * 60000L;

                TreeMap<String, long[]> data = history(p);
                String today = date(0);
                long[] now = data.get(today);
                if (now == null) {
                    now = new long[3];
                }
                long total = now[0] + now[1] + now[2];

                headline.setText(duration(total) + " / " + duration(target));
                progress.setProgress((int) Math.min(1000,
                        1000.0 * total / target));

                remaining.setText(total >= target
                        ? "Meta diaria completada"
                        : "Faltan " + duration(target - total));

                screenOn.setText("Pantalla encendida: " + duration(now[0]));
                screenOff.setText("Pantalla apagada: " + duration(now[1]));

                long week = 0;
                long month = 0;
                long all = 0;
                String weekStart = date(-6);
                String monthStart = date(-29);

                StringBuilder list = new StringBuilder("Historial reciente\n\n");
                int count = 0;

                for (Map.Entry<String, long[]> e
                        : data.descendingMap().entrySet()) {
                    long value = e.getValue()[0] + e.getValue()[1] + e.getValue()[2];
                    all += value;
                    if (e.getKey().compareTo(weekStart) >= 0
                            && e.getKey().compareTo(today) <= 0) {
                        week += value;
                    }
                    if (e.getKey().compareTo(monthStart) >= 0
                            && e.getKey().compareTo(today) <= 0) {
                        month += value;
                    }
                    if (count++ < 30) {
                        list.append(e.getKey()).append("   ")
                                .append(duration(value)).append("\n");
                    }
                }

                totals.setText("Últimos 7 días: " + duration(week)
                        + "\nÚltimos 30 días: " + duration(month)
                        + "\nTotal histórico: " + duration(all));

                
                long next = (all / 3600000000L + 1) * 1000;
                for (long h : new long[]{500,1000,2000,3000,5000,10000}) {
                    if (all < h * 3600000L) {
                        next = h;
                        break;
                    }
                }
                totals.append("\nInmersion externa hoy: " + duration(now[2])
                    + "\nProxima meta: " + next + " h"
                    + "\nFaltan: " + duration(next * 3600000L - all));
                recent.setText(list.toString());
                handler.postDelayed(this, 2000);
            }
        };

        goal.setOnClickListener(v -> {
            EditText input = new EditText(c);
            input.setInputType(InputType.TYPE_CLASS_NUMBER);
            input.setText(String.valueOf(p.getInt("goal_minutes", 360)));

            new AlertDialog.Builder(c)
                    .setTitle("Meta diaria en minutos")
                    .setView(input)
                    .setPositiveButton("Guardar", (d, w) -> {
                        try {
                            int m = Integer.parseInt(input.getText().toString());
                            if (m >= 1 && m <= 1440) {
                                p.edit().putInt("goal_minutes", m).apply();
                                RottiGoalWidget.refresh(c);
                            } else {
                                Toast.makeText(c, "Usa entre 1 y 1440 minutos",
                                        Toast.LENGTH_SHORT).show();
                            }
                        } catch (NumberFormatException e) {
                            Toast.makeText(c, "Introduce un número válido",
                                    Toast.LENGTH_SHORT).show();
                        }
                    })
                    .setNegativeButton("Cancelar", null)
                    .show();
        });

        export.setOnClickListener(v -> {
            StringBuilder csv = new StringBuilder(
                    "fecha,pantalla_encendida_ms,pantalla_apagada_ms,externa_ms,total_ms\n");

            for (Map.Entry<String, long[]> e : history(p).entrySet()) {
                long[] a = e.getValue();
                csv.append(e.getKey()).append(",")
                        .append(a[0]).append(",")
                        .append(a[1]).append(",")
                        .append(a[2]).append(",").append(a[0] + a[1] + a[2]).append("\n");
            }

            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("text/plain");
            share.putExtra(Intent.EXTRA_TEXT, csv.toString());
            c.startActivity(Intent.createChooser(share,
                    "Exportar estadísticas"));
        });

        scroll.addOnAttachStateChangeListener(new android.view.View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(android.view.View v) {
                handler.removeCallbacks(update);
                handler.post(update);
            }
            @Override public void onViewDetachedFromWindow(android.view.View v) {
                handler.removeCallbacks(update);
            }
        });
        return scroll;
    }
}
