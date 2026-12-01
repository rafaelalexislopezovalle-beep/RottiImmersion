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
import de.danoeh.antennapod.playback.service.RottiClassification;

public final class RottiImmersionPanel {

    private static final int GOLD = Color.rgb(213, 164, 92);

    @android.annotation.SuppressLint("ViewConstructor")
    private static final class WeeklyChart extends android.view.View {
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final float[] ratios = new float[7];
        private final String[] days = new String[7];
        private final android.graphics.RectF rect = new android.graphics.RectF();
        WeeklyChart(Context c) {
            super(c);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        }
        void update(Map<String, long[]> data, long target) {
            StringBuilder description = new StringBuilder("Últimos siete días. ");
            for (int i = 0; i < 7; i++) {
                String day = date(i - 6);
                long[] values = data.get(day);
                long ms = values == null ? 0 : values[0] + values[1] + values[2];
                ratios[i] = (float) Math.max(0, Math.min(1, ms / (double) target));
                days[i] = day.substring(8);
                description.append(day).append(": ").append(duration(ms)).append(". ");
            }
            setContentDescription(description.toString());
            invalidate();
        }
        @Override protected void onDraw(android.graphics.Canvas canvas) {
            super.onDraw(canvas);
            float bottom = getHeight() - dp(getContext(), 26);
            float height = Math.max(0, bottom - dp(getContext(), 8));
            float slot = getWidth() / 7f;
            float width = Math.min(slot * 0.5f, dp(getContext(), 24));
            float radius = dp(getContext(), 5);
            paint.setTextSize(dp(getContext(), 11));
            paint.setTextAlign(android.graphics.Paint.Align.CENTER);
            for (int i = 0; i < 7; i++) {
                float x = (i + 0.5f) * slot;
                rect.set(x - width / 2, bottom - height, x + width / 2, bottom);
                paint.setColor(0xff393939);
                canvas.drawRoundRect(rect, radius, radius, paint);
                if (ratios[i] > 0) {
                    rect.top = bottom - height * ratios[i];
                    paint.setColor(i == 6 ? GOLD : 0xffa37842);
                    canvas.drawRoundRect(rect, radius, radius, paint);
                }
                paint.setColor(0xffbdbdbd);
                if (days[i] != null) canvas.drawText(days[i], x, getHeight() - dp(getContext(), 7), paint);
            }
        }
    }

    private static int dp(Context c, int n) {
        return Math.round(n * c.getResources().getDisplayMetrics().density);
    }

    private static android.graphics.drawable.GradientDrawable bg(Context c, int color, int radius) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radius));
        return d;
    }

    private static LinearLayout card(Context c, LinearLayout parent) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(c, 16), dp(c, 12), dp(c, 16), dp(c, 12));
        box.setBackground(bg(c, 0xff202020, 16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(c, 8), 0, dp(c, 8));
        parent.addView(box, lp);
        return box;
    }

    private static TextView heading(Context c, LinearLayout box, String title) {
        TextView t = text(c, box, 19);
        t.setText(title);
        t.setTypeface(null, android.graphics.Typeface.BOLD);
        return t;
    }

    private static void styleButton(Context c, Button button) {
        button.setAllCaps(false);
        button.setTextColor(0xffeeeeee);
        button.setTextSize(15);
        button.setBackground(bg(c, 0xff292929, 12));
        button.setMinHeight(dp(c, 48));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(c, 4), 0, dp(c, 4));
        button.setLayoutParams(lp);
    }

    private static void classificationDialog(Context c, SharedPreferences p, boolean external) {
        ScrollView scroll = new ScrollView(c);
        LinearLayout body = new LinearLayout(c);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(c, 20), dp(c, 8), dp(c, 20), dp(c, 12));
        scroll.addView(body);
        EditText minutes = new EditText(c);
        if (external) {
            minutes.setHint("Minutos nuevos, sin solapamiento");
            minutes.setInputType(InputType.TYPE_CLASS_NUMBER);
            body.addView(minutes);
        }
        Spinner[] fields = new Spinner[RottiClassification.AXES.length];
        for (int i = 0; i < fields.length; i++) {
            TextView label = new TextView(c);
            label.setText(RottiClassification.LABELS[i]);
            label.setPadding(0, dp(c, 10), 0, 0);
            body.addView(label);
            Spinner spinner = new Spinner(c);
            ArrayAdapter<String> choices = new ArrayAdapter<>(c,
                    android.R.layout.simple_spinner_dropdown_item, RottiClassification.NAMES[i]);
            spinner.setAdapter(choices);
            spinner.setSelection(RottiClassification.index(i, RottiClassification.choice(p, i)));
            if (external && i == 6) spinner.setSelection(3);
            fields[i] = spinner;
            body.addView(spinner);
        }
        AlertDialog dialog = new AlertDialog.Builder(c)
                .setTitle(external ? "Registrar sesión externa" : "Clasificar próximas reproducciones")
                .setView(scroll).setNegativeButton("Cancelar", null)
                .setPositiveButton("Guardar", null).create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            SharedPreferences.Editor edit = p.edit();
            String[] labels = new String[fields.length];
            for (int i = 0; i < labels.length; i++) {
                labels[i] = RottiClassification.OPTIONS[i][fields[i].getSelectedItemPosition()];
                if (!external) edit.putString(RottiClassification.preference(i), labels[i]);
            }
            if (external) {
                try {
                    int m = Integer.parseInt(minutes.getText().toString());
                    String day = date(0);
                    long old = p.getLong(day + "_external", 0);
                    if (m <= 0 || m > 1440 || old + m * 60000L > 86400000L) {
                        throw new IllegalArgumentException();
                    }
                    if ("auto".equals(labels[6])) labels[6] = "other";
                    RottiClassification.add(p, edit, day, m * 60000L, labels);
                    edit.putLong(day + "_external", old + m * 60000L);
                } catch (IllegalArgumentException ex) {
                    minutes.setError("Introduce minutos válidos");
                    return;
                }
            }
            edit.apply();
            RottiGoalWidget.refresh(c);
            dialog.dismiss();
        }));
        dialog.show();
    }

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
        t.setPadding(0, dp(c, 4), 0, dp(c, 4));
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
        scroll.setBackgroundColor(0xff101010);
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * c.getResources()
                .getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, pad);
        scroll.addView(box);

        LinearLayout daily = card(c, box);
        heading(c, daily, "Tu objetivo de hoy");
        TextView headline = text(c, daily, 32);
        headline.setTypeface(null, android.graphics.Typeface.BOLD);
        headline.setTextColor(GOLD);

        ProgressBar progress = new ProgressBar(c, null,
                android.R.attr.progressBarStyleHorizontal);
        progress.setMax(1000);
        progress.setProgressTintList(ColorStateList.valueOf(GOLD));
        daily.addView(progress, new LinearLayout.LayoutParams(-1, dp(c, 12)));
        TextView remaining = text(c, daily, 15);
        remaining.setTextColor(0xffbdbdbd);

        LinearLayout split = card(c, box);
        heading(c, split, "Tiempo de reproducción");
        TextView screenOn = text(c, split, 17);
        TextView screenOff = text(c, split, 17);
        LinearLayout summary = card(c, box);
        heading(c, summary, "Actividad acumulada");
        TextView totals = text(c, summary, 16);
        WeeklyChart weekChart = new WeeklyChart(c);
        summary.addView(weekChart, new LinearLayout.LayoutParams(-1, dp(c, 116)));

        LinearLayout classified = card(c, box);
        heading(c, classified, "Estadísticas clasificadas");
        TextView legend = text(c, classified, 13);
        legend.setText("Cada categoría describe las mismas horas. Pantalla encendida no demuestra atención ni vídeo visible.");
        legend.setTextColor(0xffbdbdbd);
        Spinner period = new Spinner(c);
        period.setAdapter(new ArrayAdapter<>(c, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Hoy", "Últimos 7 días", "Últimos 30 días", "Todo el historial"}));
        classified.addView(period);
        Spinner axis = new Spinner(c);
        axis.setAdapter(new ArrayAdapter<>(c, android.R.layout.simple_spinner_dropdown_item,
                RottiClassification.LABELS));
        classified.addView(axis);
        TextView breakdown = text(c, classified, 16);
        Button classify = new Button(c);
        classify.setText("Etiquetas de reproducción");
        classified.addView(classify);
        styleButton(c, classify);
        classify.setOnClickListener(v -> classificationDialog(c, p, false));

        LinearLayout languageGoals = card(c, box);
        heading(c, languageGoals, "Metas por idioma");
        TextView languages = text(c, languageGoals, 16);
        Button languageGoal = new Button(c);
        languageGoal.setText("Cambiar meta de un idioma");
        languageGoals.addView(languageGoal);
        styleButton(c, languageGoal);
        languageGoal.setOnClickListener(v -> {
            String[] codes = {"ru", "fr", "en", "es", "other"};
            String[] names = {"Ruso", "Francés", "Inglés", "Español", "Otro"};
            new AlertDialog.Builder(c).setTitle("Idioma").setItems(names, (d, selected) -> {
                String key = "rotti_goal_" + codes[selected];
                EditText input = new EditText(c);
                input.setInputType(InputType.TYPE_CLASS_NUMBER);
                input.setText(String.valueOf(p.getInt(key, selected == 0 ? 360 : 0)));
                new AlertDialog.Builder(c).setTitle(names[selected] + " · minutos por día (0 = sin meta)")
                        .setView(input).setNegativeButton("Cancelar", null)
                        .setPositiveButton("Guardar", (x, y) -> {
                            try {
                                int m = Integer.parseInt(input.getText().toString());
                                if (m < 0 || m > 1440) throw new IllegalArgumentException();
                                p.edit().putInt(key, m).apply();
                            } catch (IllegalArgumentException e) {
                                Toast.makeText(c, "Usa entre 0 y 1440 minutos", Toast.LENGTH_SHORT).show();
                            }
                        }).show();
            }).show();
        });
        LinearLayout actions = card(c, box);
        heading(c, actions, "Herramientas y respaldos");

        
        androidx.appcompat.widget.SwitchCompat repeat = new androidx.appcompat.widget.SwitchCompat(c);
        repeat.setText("Repeticion automatica");
        repeat.setTextSize(16);
        repeat.setTextColor(Color.WHITE);
        repeat.setPadding(0, 16, 0, 16);
        repeat.setChecked(p.getBoolean("repeat_enabled", false));

        repeat.setOnCheckedChangeListener((button, checked) ->
                p.edit().putBoolean(
                        "repeat_enabled", checked).apply());

        actions.addView(repeat);

        
        Button convert = new Button(c);
        convert.setText("Convertir video a MP3");
        actions.addView(convert);
        styleButton(c, convert);
        convert.setOnClickListener(v ->
                c.startActivity(new Intent(c, RottiConvertActivity.class)));

        
        Button manual = new Button(c);
        manual.setText("Registrar inmersion externa");
        actions.addView(manual);
        styleButton(c, manual);
        manual.setOnClickListener(v -> classificationDialog(c, p, true));

        Button archive = new Button(c);
        archive.setText("Historial permanente");
        actions.addView(archive);
        styleButton(c, archive);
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
        actions.addView(goal);
        styleButton(c, goal);

        Button export = new Button(c);
        export.setText("Compartir estadísticas CSV");
        actions.addView(export);
        styleButton(c, export);

        
        
        Button automatic = new Button(c);
        automatic.setText("Respaldo automatico");
        actions.addView(automatic);
        styleButton(c, automatic);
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
        actions.addView(backup);
        styleButton(c, backup);
        backup.setOnClickListener(v -> {
            Intent i = new Intent(c, RottiBackupActivity.class);
            i.putExtra("restore", false);
            c.startActivity(i);
        });

        
        Button migration = new Button(c);
        migration.setText("Recuperar respaldo ZIP");
        actions.addView(migration);
        styleButton(c, migration);
        migration.setOnClickListener(v -> {
            Intent i = new Intent(c, RottiBackupActivity.class);
            i.putExtra("migration", true);
            c.startActivity(i);
        });

        Button restore = new Button(c);
        restore.setText("Recuperar respaldo");
        actions.addView(restore);
        styleButton(c, restore);
        restore.setOnClickListener(v -> {
            Intent i = new Intent(c, RottiBackupActivity.class);
            i.putExtra("restore", true);
            c.startActivity(i);
        });

        LinearLayout recentCard = card(c, box);
        TextView recent = text(c, recentCard, 14);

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
                int selected = period.getSelectedItemPosition();
                int dimension = Math.max(0, axis.getSelectedItemPosition());
                String from = selected == 0 ? today : selected == 1 ? weekStart
                        : selected == 2 ? monthStart : "0000-00-00";
                long selectedTotal = selected == 0 ? total : selected == 1 ? week : selected == 2 ? month : all;
                Map<String, Long> groups = RottiClassification.totals(p, from, today, dimension);
                long classifiedMs = 0;
                StringBuilder details = new StringBuilder();
                for (Map.Entry<String, Long> entry : groups.entrySet()) {
                    classifiedMs += entry.getValue();
                    details.append(RottiClassification.name(dimension, entry.getKey()))
                            .append("  ·  ").append(duration(entry.getValue())).append("\n");
                }
                if (selectedTotal > classifiedMs) {
                    details.append("Histórico sin etiquetas  ·  ").append(duration(selectedTotal - classifiedMs));
                }
                if (classifiedMs > selectedTotal) {
                    details.append("\nEl respaldo contiene categorías que se solapan; no sumarlas.");
                }
                breakdown.setText(details.length() == 0 ? "Todavía no hay tiempo registrado" : details.toString());
                weekChart.update(data, target);
                Map<String, Long> byLanguage = RottiClassification.totals(p, today, today, 1);
                StringBuilder goals = new StringBuilder();
                for (String code : new String[]{"ru", "fr", "en", "es", "other"}) {
                    int goalMinutes = p.getInt("rotti_goal_" + code, "ru".equals(code) ? 360 : 0);
                    goals.append(RottiClassification.name(1, code)).append("  ·  ")
                            .append(duration((byLanguage.containsKey(code) ? byLanguage.get(code) : 0L)));
                    if (goalMinutes > 0) goals.append(" / ").append(duration(goalMinutes * 60000L));
                    goals.append("\n");
                }
                languages.setText(goals.toString());
                handler.postDelayed(this, 3000);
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

            csv.append("\nfecha,dimension,categoria,milisegundos\n");
            for (Map.Entry<String, ?> entry : new TreeMap<>(p.getAll()).entrySet()) {
                if (entry.getValue() instanceof Long && RottiClassification.validKey(entry.getKey())) {
                    String k = entry.getKey();
                    String[] parts = k.substring(22).split("_", 2);
                    csv.append(k, 11, 21).append(",").append(parts[0]).append(",")
                            .append(parts[1]).append(",").append(entry.getValue()).append("\n");
                }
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
