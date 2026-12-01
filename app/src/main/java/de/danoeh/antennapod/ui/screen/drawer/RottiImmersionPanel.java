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

    private static final int ORANGE = Color.rgb(255, 121, 0);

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
                    paint.setColor(i == 6 ? ORANGE : 0xffb64d12);
                    canvas.drawRoundRect(rect, radius, radius, paint);
                }
                paint.setColor(0xffbdbdbd);
                if (days[i] != null) canvas.drawText(days[i], x, getHeight() - dp(getContext(), 7), paint);
            }
        }
    }

    @android.annotation.SuppressLint("ViewConstructor")
    private static final class GoalRing extends android.view.View {
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF arc = new android.graphics.RectF();
        private float fraction;
        private String amount = "0 h 0 min";
        private String target = "6 h 0 min";
        GoalRing(Context c) {
            super(c);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        }
        void update(long ms, long goal) {
            fraction = (float) Math.min(1, Math.max(0, ms / (double) goal));
            amount = duration(ms);
            target = duration(goal);
            setContentDescription("Hoy " + amount + " de " + target);
            invalidate();
        }
        @Override protected void onDraw(android.graphics.Canvas canvas) {
            super.onDraw(canvas);
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            float stroke = dp(getContext(), 9);
            float radius = Math.max(0, Math.min(cx, cy) - stroke - dp(getContext(), 4));
            arc.set(cx - radius, cy - radius, cx + radius, cy + radius);
            paint.setStyle(android.graphics.Paint.Style.STROKE);
            paint.setStrokeWidth(stroke);
            paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            paint.setColor(0xff353535);
            canvas.drawCircle(cx, cy, radius, paint);
            paint.setColor(ORANGE);
            if (fraction > 0) canvas.drawArc(arc, -90, 360 * fraction, false, paint);
            paint.setStyle(android.graphics.Paint.Style.FILL);
            paint.setTextAlign(android.graphics.Paint.Align.CENTER);
            paint.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD));
            paint.setColor(Color.WHITE);
            paint.setTextSize(dp(getContext(), 24));
            if (paint.measureText(amount) > radius * 1.6f && radius > 0) {
                paint.setTextSize(dp(getContext(), 24) * radius * 1.6f / paint.measureText(amount));
            }
            canvas.drawText(amount, cx, cy + dp(getContext(), 3), paint);
            paint.setTypeface(android.graphics.Typeface.DEFAULT);
            paint.setTextSize(dp(getContext(), 12));
            paint.setColor(0xffcccccc);
            canvas.drawText("META " + target, cx, cy + dp(getContext(), 24), paint);
        }
    }

    private static final class StatLine {
        final TextView value;
        final ProgressBar bar;

        StatLine(Context c, LinearLayout parent, String label) {
            LinearLayout row = new LinearLayout(c);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            TextView name = new TextView(c);
            name.setText(label);
            name.setTextColor(0xffeeeeee);
            name.setTextSize(14);
            row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
            value = new TextView(c);
            value.setTextColor(Color.WHITE);
            value.setTextSize(14);
            value.setTypeface(null, android.graphics.Typeface.BOLD);
            row.addView(value);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
            rowParams.setMargins(0, dp(c, 10), 0, dp(c, 4));
            parent.addView(row, rowParams);
            bar = new ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal);
            bar.setMax(1000);
            bar.setProgressTintList(ColorStateList.valueOf(ORANGE));
            bar.setProgressBackgroundTintList(ColorStateList.valueOf(0xff353535));
            parent.addView(bar, new LinearLayout.LayoutParams(-1, dp(c, 5)));
        }

        void update(long time, long total) {
            value.setText(duration(time));
            bar.setProgress(total <= 0 ? 0 : (int) Math.max(0, Math.min(1000, time * 1000.0 / total)));
        }
    }

    private static long sum(long[] values) {
        return values[0] + values[1] + values[2];
    }

    private static long[] screenTotals(Map<String, long[]> data, String from, String to) {
        long[] result = new long[3];
        for (Map.Entry<String, long[]> entry : data.entrySet()) {
            if (entry.getKey().compareTo(from) < 0 || entry.getKey().compareTo(to) > 0) continue;
            for (int i = 0; i < result.length; i++) result[i] += entry.getValue()[i];
        }
        return result;
    }

    private static long value(Map<String, Long> data, String key) {
        Long result = data.get(key);
        return result == null ? 0 : result;
    }

    private static String csvCell(String text) {
        return "\"" + (text == null ? "" : text.replace("\"", "\"\"")) + "\"";
    }

    private static TreeMap<String, Long> collections(SharedPreferences p) {
        TreeMap<String, Long> groups = new TreeMap<>();
        for (Map.Entry<String, ?> entry : p.getAll().entrySet()) {
            String key = entry.getKey();
            if (!key.startsWith("content_") || !key.endsWith("_collection")
                    || !(entry.getValue() instanceof String)) continue;
            String id = key.substring(0, key.length() - "_collection".length());
            String group = (String) entry.getValue();
            if (group.trim().isEmpty() || "null".equals(group)) group = "Sin colección";
            long elapsed = p.getLong(id + "_on", 0) + p.getLong(id + "_off", 0);
            groups.put(group, value(groups, group) + elapsed);
        }
        return groups;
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
        box.setBackground(bg(c, 0xff171717, 16));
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
        button.setBackgroundTintList(null);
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
        if (!external) {
            TextView hint = new TextView(c);
            hint.setText("Automático: el nombre del archivo permite inferir si está condensado; sin esa señal se considera original. El vídeo debe estar visible para contar como audiovisual. Ajusta las etiquetas si no corresponden.");
            hint.setTextSize(13);
            body.addView(hint);
        }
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
            if (external && i == 0) spinner.setSelection(RottiClassification.index(0, "reading_audio"));
            if (external && i == 6) spinner.setSelection(RottiClassification.index(6, "other"));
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
        scroll.setBackgroundColor(0xff080808);
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * c.getResources()
                .getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, pad);
        scroll.addView(box);

        TextView intro = heading(c, box, "Tu progreso");
        intro.setTextSize(28);
        TextView subtitle = text(c, box, 13);
        subtitle.setText("Cada minuto cuenta  ·  Inmersión sin límites");
        subtitle.setTextColor(0xffbdbdbd);

        LinearLayout daily = card(c, box);
        TextView dailyTitle = heading(c, daily, "HOY");
        dailyTitle.setTextColor(ORANGE);
        dailyTitle.setLetterSpacing(0.12f);
        GoalRing ring = new GoalRing(c);
        daily.addView(ring, new LinearLayout.LayoutParams(-1, dp(c, 178)));
        TextView remaining = text(c, daily, 16);
        remaining.setGravity(android.view.Gravity.CENTER);
        remaining.setTextColor(0xffeeeeee);
        Button goal = new Button(c);
        goal.setText("Cambiar meta diaria");
        daily.addView(goal);
        styleButton(c, goal);

        LinearLayout quick = card(c, box);
        heading(c, quick, "Sesión actual");
        TextView session = text(c, quick, 14);
        Button classify = new Button(c);
        classify.setText("Cambiar etiquetas de reproducción");
        quick.addView(classify);
        styleButton(c, classify);
        classify.setTextColor(ORANGE);
        classify.setOnClickListener(v -> classificationDialog(c, p, false));
        Button manual = new Button(c);
        manual.setText("+  Registrar inmersión externa");
        quick.addView(manual);
        styleButton(c, manual);
        manual.setTextColor(Color.BLACK);
        manual.setBackground(bg(c, ORANGE, 12));
        manual.setOnClickListener(v -> classificationDialog(c, p, true));

        LinearLayout periodRow = new LinearLayout(c);
        int[] periodSelection = {0};
        Button[] periodButtons = new Button[4];
        String[] periods = {"Hoy", "7 días", "30 días", "Todo"};
        for (int i = 0; i < periods.length; i++) {
            final int selected = i;
            Button tab = new Button(c);
            tab.setAllCaps(false);
            tab.setText(periods[i]);
            tab.setTextSize(13);
            tab.setPadding(0, 0, 0, 0);
            tab.setMinWidth(0);
            tab.setMinimumWidth(0);
            tab.setBackgroundTintList(null);
            tab.setTextColor(i == 0 ? Color.BLACK : Color.WHITE);
            tab.setBackground(bg(c, i == 0 ? ORANGE : 0xff242424, 10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(c, 44), 1);
            if (i != 0) lp.setMarginStart(dp(c, 5));
            periodRow.addView(tab, lp);
            periodButtons[i] = tab;
            tab.setOnClickListener(v -> {
                periodSelection[0] = selected;
                for (int j = 0; j < periodButtons.length; j++) {
                    periodButtons[j].setTextColor(j == selected ? Color.BLACK : Color.WHITE);
                    periodButtons[j].setBackground(bg(c, j == selected ? ORANGE : 0xff242424, 10));
                }
            });
        }
        box.addView(periodRow);

        LinearLayout modality = card(c, box);
        heading(c, modality, "Modalidades de inmersión");
        TextView selectedAmount = text(c, modality, 26);
        selectedAmount.setTypeface(null, android.graphics.Typeface.BOLD);
        selectedAmount.setTextColor(ORANGE);
        String[] modeKeys = {"audiovisual_condensed", "audiovisual_original",
                "audio_condensed", "audio_original", "reading_audio"};
        StatLine[] modes = new StatLine[modeKeys.length];
        for (int i = 0; i < modeKeys.length; i++) {
            modes[i] = new StatLine(c, modality, RottiClassification.name(0, modeKeys[i]));
        }
        StatLine unclassified = new StatLine(c, modality, "Sin clasificar / histórico");

        LinearLayout split = card(c, box);
        heading(c, split, "Pantalla y origen");
        StatLine screenOn = new StatLine(c, split, "Pantalla encendida");
        StatLine screenOff = new StatLine(c, split, "Pantalla apagada");
        StatLine external = new StatLine(c, split, "Registrada manualmente");

        LinearLayout classified = card(c, box);
        heading(c, classified, "Desglose detallado");
        TextView legend = text(c, classified, 12);
        legend.setText("Elige una dimensión. No sumes dimensiones entre sí: son las mismas horas. Pantalla encendida no garantiza atención ni vídeo visible.");
        legend.setTextColor(0xffbdbdbd);
        Spinner axis = new Spinner(c);
        axis.setAdapter(new ArrayAdapter<>(c, android.R.layout.simple_spinner_dropdown_item,
                RottiClassification.LABELS));
        axis.setSelection(1);
        classified.addView(axis);
        LinearLayout breakdown = new LinearLayout(c);
        breakdown.setOrientation(LinearLayout.VERTICAL);
        classified.addView(breakdown);
        int[] renderedAxis = {-1};
        List<String> categoryKeys = new ArrayList<>();
        List<StatLine> categoryLines = new ArrayList<>();
        StatLine[] historicalLine = {null};

        LinearLayout summary = card(c, box);
        heading(c, summary, "Últimos siete días");
        WeeklyChart weekChart = new WeeklyChart(c);
        summary.addView(weekChart, new LinearLayout.LayoutParams(-1, dp(c, 132)));
        TextView totals = text(c, summary, 15);
        TextView records = text(c, summary, 14);
        records.setTextColor(0xffcccccc);

        LinearLayout milestone = card(c, box);
        heading(c, milestone, "Tu camino a miles de horas");
        TextView milestoneText = text(c, milestone, 24);
        milestoneText.setTypeface(null, android.graphics.Typeface.BOLD);
        milestoneText.setTextColor(ORANGE);
        ProgressBar milestoneProgress = new ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal);
        milestoneProgress.setMax(1000);
        milestoneProgress.setProgressTintList(ColorStateList.valueOf(ORANGE));
        milestone.addView(milestoneProgress, new LinearLayout.LayoutParams(-1, dp(c, 8)));
        TextView milestoneRemaining = text(c, milestone, 14);

        LinearLayout libraryStats = card(c, box);
        heading(c, libraryStats, "Por colección · histórico");
        TextView collectionStats = text(c, libraryStats, 15);
        TextView collectionNote = text(c, libraryStats, 12);
        collectionNote.setText("Incluye títulos ya eliminados del dispositivo si fueron registrados.");
        collectionNote.setTextColor(0xffbdbdbd);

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
        repeat.setText("Repetición automática");
        repeat.setThumbTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{ORANGE, 0xffbbbbbb}));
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
        heading(c, recentCard, "Historial diario");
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

                ring.update(total, target);
                remaining.setText(total >= target
                        ? "Meta diaria completada"
                        : "Faltan " + duration(target - total));
                session.setText(RottiClassification.name(1, RottiClassification.choice(p, 1))
                        + "  ·  " + RottiClassification.name(0, RottiClassification.choice(p, 0))
                        + "\nAtención: " + RottiClassification.name(3, RottiClassification.choice(p, 3)));

                long week = 0;
                long month = 0;
                long all = 0;
                long best = 0;
                String weekStart = date(-6);
                String monthStart = date(-29);
                StringBuilder list = new StringBuilder();
                int count = 0;
                for (Map.Entry<String, long[]> e : data.descendingMap().entrySet()) {
                    long elapsed = sum(e.getValue());
                    all += elapsed;
                    best = Math.max(best, elapsed);
                    if (e.getKey().compareTo(weekStart) >= 0 && e.getKey().compareTo(today) <= 0) week += elapsed;
                    if (e.getKey().compareTo(monthStart) >= 0 && e.getKey().compareTo(today) <= 0) month += elapsed;
                    if (count++ < 30) list.append(e.getKey()).append("   ").append(duration(elapsed)).append("\n");
                }
                int streak = 0;
                int startDay = total > 0 ? 0 : -1;
                for (int i = startDay; i > -3660; i--) {
                    long[] day = data.get(date(i));
                    if (day == null || sum(day) == 0) break;
                    streak++;
                }
                totals.setText("7 días   " + duration(week) + "\n30 días   " + duration(month)
                        + "\nHistórico   " + duration(all));
                records.setText("Promedio diario (7 días): " + duration(week / 7)
                        + "\nMejor día: " + duration(best) + "\nRacha de actividad: " + streak + " días");
                long next = (all / 3600000000L + 1) * 1000;
                for (long h : new long[]{500, 1000, 2000, 3000, 5000, 10000}) {
                    if (all < h * 3600000L) { next = h; break; }
                }
                milestoneText.setText(duration(all) + " / " + next + " h");
                milestoneProgress.setProgress((int) Math.min(1000, all * 1000.0 / (next * 3600000L)));
                milestoneRemaining.setText("Faltan " + duration(Math.max(0, next * 3600000L - all)));
                recent.setText(list.length() == 0 ? "Aún no hay sesiones registradas" : list.toString());

                int selected = periodSelection[0];
                String from = selected == 0 ? today : selected == 1 ? weekStart
                        : selected == 2 ? monthStart : "0000-00-00";
                long[] periodTime = screenTotals(data, from, today);
                long selectedTotal = sum(periodTime);
                selectedAmount.setText(duration(selectedTotal));
                Map<String, Long> formats = RottiClassification.totals(p, from, today, 0);
                long known = 0;
                for (int i = 0; i < modes.length; i++) {
                    long ms = value(formats, modeKeys[i]);
                    modes[i].update(ms, selectedTotal);
                    known += ms;
                }
                unclassified.update(Math.max(value(formats, "unknown"), Math.max(0, selectedTotal - known)), selectedTotal);
                screenOn.update(periodTime[0], selectedTotal);
                screenOff.update(periodTime[1], selectedTotal);
                external.update(periodTime[2], selectedTotal);

                int dimension = Math.max(0, axis.getSelectedItemPosition());
                if (dimension != renderedAxis[0]) {
                    renderedAxis[0] = dimension;
                    breakdown.removeAllViews();
                    categoryKeys.clear();
                    categoryLines.clear();
                    for (String key : RottiClassification.OPTIONS[dimension]) {
                        if ("auto".equals(key) || "unknown".equals(key)) continue;
                        categoryKeys.add(key);
                        categoryLines.add(new StatLine(c, breakdown, RottiClassification.name(dimension, key)));
                    }
                    historicalLine[0] = new StatLine(c, breakdown, "Sin clasificar / histórico");
                }
                Map<String, Long> groups = RottiClassification.totals(p, from, today, dimension);
                long groupKnown = 0;
                for (int i = 0; i < categoryKeys.size(); i++) {
                    long ms = value(groups, categoryKeys.get(i));
                    categoryLines.get(i).update(ms, selectedTotal);
                    groupKnown += ms;
                }
                historicalLine[0].update(Math.max(value(groups, "unknown"), Math.max(0, selectedTotal - groupKnown)), selectedTotal);
                boolean overlap = known > selectedTotal || groupKnown > selectedTotal;
                legend.setText(overlap ? "Algunas categorías de un respaldo se solapan. No las sumes."
                        : "No sumes dimensiones entre sí: son las mismas horas. Pantalla encendida no garantiza atención ni vídeo visible.");

                List<Map.Entry<String, Long>> collectionRows = new ArrayList<>(collections(p).entrySet());
                Collections.sort(collectionRows, (x, y) -> Long.compare(y.getValue(), x.getValue()));
                StringBuilder collectionText = new StringBuilder();
                for (Map.Entry<String, Long> entry : collectionRows) {
                    if (entry.getValue() > 0) collectionText.append(entry.getKey()).append("  ·  ")
                            .append(duration(entry.getValue())).append("\n");
                }
                collectionStats.setText(collectionText.length() == 0 ? "Aún no hay tiempo por colección" : collectionText.toString());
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
            csv.append("\ncoleccion,milisegundos\n");
            for (Map.Entry<String, Long> e : collections(p).entrySet()) {
                csv.append(csvCell(e.getKey())).append(",").append(e.getValue()).append("\n");
            }
            csv.append("\ntitulo,coleccion,pantalla_encendida_ms,pantalla_apagada_ms,llegadas_al_final\n");
            for (String k : new TreeSet<>(p.getAll().keySet())) {
                if (!k.startsWith("content_") || !k.endsWith("_title")) continue;
                String id = k.substring(0, k.length() - 6);
                csv.append(csvCell(p.getString(k, ""))).append(",")
                        .append(csvCell(p.getString(id + "_collection", ""))).append(",")
                        .append(p.getLong(id + "_on", 0)).append(",")
                        .append(p.getLong(id + "_off", 0)).append(",")
                        .append(p.getLong(id + "_completed", 0)).append("\n");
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
