package de.danoeh.antennapod.ui.screen.drawer;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;

import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.model.feed.FeedItemFilter;
import de.danoeh.antennapod.model.feed.SortOrder;
import de.danoeh.antennapod.model.playback.MediaType;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.ui.appstartintent.MainActivityStarter;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class RottiLibrary {

    private static final int GOLD = Color.rgb(213, 164, 92);
    private static final int DARK = Color.rgb(10, 10, 10);

    private static int dp(Activity a, int value) {
        return Math.round(value * a.getResources()
                .getDisplayMetrics().density);
    }

    private static GradientDrawable background(Activity a, int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(a, 12));
        return d;
    }

    
public static void show(Activity a) {
        AlertDialog dialog = new AlertDialog.Builder(a).setPositiveButton("Cerrar", null).create();
        dialog.setView(new CinemaView(a, true, dialog::dismiss));
        dialog.show();
        if (dialog.getWindow() != null) dialog.getWindow().setLayout(-1, -1);
    }

    // Constructed exclusively in Java with the host Activity and screen configuration.
    // This view is never inflated from an XML layout.
    @android.annotation.SuppressLint("ViewConstructor")
    public static final class CinemaView extends LinearLayout {
        private final Activity activity;
        private final Runnable close;
        private final RecyclerView shelves;
        private final TextView status;
        private final EditText search;
        private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
        private final TextView goalText;
        private final ProgressBar goalProgress;
        private final android.content.SharedPreferences prefs;
        private ExecutorService worker;
        private java.util.concurrent.Future<?> task;
        private int generation;
        private List<CinemaShelf> allRows = new ArrayList<>();
        private java.util.Map<Long, Uri> posters = new java.util.HashMap<>();

        public CinemaView(Activity a, boolean home, Runnable close) {
            super(a);
            activity = a;
            this.close = close;
            prefs = a.getSharedPreferences("rotti_immersion", android.content.Context.MODE_PRIVATE);
            setOrientation(VERTICAL);
            setBackgroundColor(DARK);
            setPadding(dp(a, 12), dp(a, 4), dp(a, 12), dp(a, 8));
            if (home) {
                LinearLayout goal = new LinearLayout(a);
                goal.setOrientation(VERTICAL);
                goal.setPadding(dp(a, 16), dp(a, 12), dp(a, 16), dp(a, 12));
                goal.setBackground(background(a, 0xff231e17));
                TextView label = new TextView(a);
                label.setText("INMERSIÓN DE HOY");
                label.setTextColor(GOLD);
                label.setTextSize(12);
                goal.addView(label);
                goalText = new TextView(a);
                goalText.setTextColor(Color.WHITE);
                goalText.setTextSize(22);
                goalText.setTypeface(null, android.graphics.Typeface.BOLD);
                goal.addView(goalText);
                goalProgress = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
                goalProgress.setMax(1000);
                goalProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(GOLD));
                goal.addView(goalProgress, new LinearLayout.LayoutParams(-1, dp(a, 12)));
                goal.setOnClickListener(v -> RottiImmersionPanel.show(a));
                goal.setContentDescription("Ver estadísticas de inmersión");
                addView(goal);
            } else {
                goalText = null;
                goalProgress = null;
            }
            TextView subtitle = new TextView(a);
            subtitle.setText("MIS COLECCIONES");
            subtitle.setTextColor(0xffbdbdbd);
            subtitle.setTextSize(12);
            subtitle.setLetterSpacing(0.12f);
            subtitle.setTypeface(null, android.graphics.Typeface.BOLD);
            subtitle.setPadding(0, dp(a, 10), 0, dp(a, 6));
            addView(subtitle);
            LinearLayout controls = new LinearLayout(a);
            controls.setOrientation(HORIZONTAL);
            controls.setGravity(android.view.Gravity.CENTER_VERTICAL);
            search = new EditText(a);
            search.setSingleLine(true);
            search.setTextSize(15);
            search.setHint("Buscar en mis colecciones");
            search.setTextColor(Color.WHITE);
            search.setHintTextColor(0xffbdbdbd);
            search.setBackground(background(a, 0xff202020));
            search.setPadding(dp(a, 12), 0, dp(a, 12), 0);
            LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(0, dp(a, 48), 1);
            searchParams.setMarginEnd(dp(a, 8));
            controls.addView(search, searchParams);
            Button refresh = new Button(a);
            refresh.setText("↻");
            refresh.setTextSize(22);
            refresh.setAllCaps(false);
            refresh.setTextColor(GOLD);
            refresh.setBackground(background(a, 0xff242424));
            refresh.setContentDescription("Actualizar biblioteca");
            refresh.setOnClickListener(v -> refresh());
            controls.addView(refresh, new LinearLayout.LayoutParams(dp(a, 48), dp(a, 48)));
            addView(controls);
            status = new TextView(a);
            status.setTextColor(Color.LTGRAY);
            status.setText("Cargando biblioteca...");
            status.setTextSize(13);
            addView(status);
            shelves = new RecyclerView(a);
            shelves.setLayoutManager(new androidx.recyclerview.widget.LinearLayoutManager(a));
            addView(shelves, new LinearLayout.LayoutParams(-1, 0, 1));
            search.addTextChangedListener(new android.text.TextWatcher() {
                @Override public void beforeTextChanged(CharSequence x, int start, int count, int after) { }
                @Override public void onTextChanged(CharSequence x, int start, int before, int count) { renderRows(); }
                @Override public void afterTextChanged(android.text.Editable x) { }
            });
            setFocusableInTouchMode(true);
            requestFocus();
        }

        private final Runnable goalTick = new Runnable() {
            @Override public void run() {
                if (!isAttachedToWindow() || goalText == null) return;
                String date = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT)
                        .format(new java.util.Date());
                long total = prefs.getLong(date + "_screen_on", 0)
                        + prefs.getLong(date + "_screen_off", 0)
                        + prefs.getLong(date + "_external", 0);
                long target = Math.max(1, prefs.getInt("goal_minutes", 360)) * 60000L;
                goalText.setText(duration(total) + " / " + duration(target));
                goalProgress.setProgress((int) Math.max(0, Math.min(1000, total * 1000.0 / target)));
                handler.postDelayed(this, 2000);
            }
        };

        private static String duration(long ms) {
            long m = ms / 60000;
            return (m / 60) + " h " + (m % 60) + " min";
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            worker = Executors.newSingleThreadExecutor();
            handler.post(goalTick);
            refresh();
        }

        @Override protected void onDetachedFromWindow() {
            generation++;
            handler.removeCallbacks(goalTick);
            if (task != null) task.cancel(true);
            if (worker != null) worker.shutdownNow();
            worker = null;
            super.onDetachedFromWindow();
        }

        public void refresh() {
            if (worker == null || worker.isShutdown() || !isAttachedToWindow()) return;
            if (task != null && !task.isDone()) return;
            final int request = ++generation;
            status.setText("Cargando biblioteca...");
            task = worker.submit(() -> {
                try {
                    List<CinemaShelf> rows = new ArrayList<>();
                    List<FeedItem> resume = new ArrayList<>();
                    java.util.Map<Long, Uri> images = new java.util.HashMap<>();
                    for (Feed feed : DBReader.getFeedList()) {
                        if (Thread.currentThread().isInterrupted()) return;
                        if (!feed.isLocalFeed()) continue;
                        List<FeedItem> movies = new ArrayList<>();
                        for (FeedItem item : DBReader.getFeedItemList(feed, FeedItemFilter.unfiltered(),
                                SortOrder.EPISODE_TITLE_A_Z, 0, 10000)) {
                            if (Thread.currentThread().isInterrupted()) return;
                            FeedMedia media = item.getMedia();
                            if (media == null) continue;
                            movies.add(item);
                            if (!item.isPlayed() && media.getPosition() > 0
                                    && media.getDuration() > 0 && media.getPosition() < media.getDuration()) {
                                resume.add(item);
                            }
                        }
                        findPosters(activity, movies, images);
                        if (!movies.isEmpty()) rows.add(new CinemaShelf(feed.getTitle(), movies));
                    }
                    java.util.Collections.sort(resume, (x, y) -> Long.compare(
                            y.getMedia().getLastPlayedTimeStatistics(), x.getMedia().getLastPlayedTimeStatistics()));
                    if (!resume.isEmpty()) rows.add(0, new CinemaShelf("Continuar viendo", resume));
                    activity.runOnUiThread(() -> {
                        if (!isAttachedToWindow() || request != generation) return;
                        allRows = rows;
                        posters = images;
                        renderRows();
                    });
                } catch (Exception e) {
                    activity.runOnUiThread(() -> {
                        if (isAttachedToWindow() && request == generation) {
                            status.setText("No se pudo cargar la biblioteca. Pulsa Actualizar.");
                        }
                    });
                }
            });
        }

        private void renderRows() {
            String query = search.getText().toString().trim().toLowerCase(java.util.Locale.ROOT);
            List<CinemaShelf> filtered = new ArrayList<>();
            for (CinemaShelf row : allRows) {
                if (query.isEmpty()) {
                    filtered.add(row);
                    continue;
                }
                List<FeedItem> matching = new ArrayList<>();
                for (FeedItem item : row.items) {
                    if ((row.name != null && row.name.toLowerCase(java.util.Locale.ROOT).contains(query))
                            || (item.getTitle() != null && item.getTitle().toLowerCase(java.util.Locale.ROOT).contains(query))) {
                        matching.add(item);
                    }
                }
                if (!matching.isEmpty()) filtered.add(new CinemaShelf(row.name, matching));
            }
            status.setText(filtered.isEmpty()
                    ? (query.isEmpty() ? "Agrega carpetas locales desde Podcasts (+)." : "No hay resultados.")
                    : "Desliza para explorar tus colecciones");
            shelves.setAdapter(new CinemaAdapter(activity, close, filtered, posters));
        }
    }

    private static String stem(String name) {
        int dot = name.lastIndexOf('.');
        return (dot > 0 ? name.substring(0, dot) : name)
            .toLowerCase(java.util.Locale.ROOT);
    }

    private static void findPosters(Activity a, List<FeedItem> items,
            java.util.Map<Long, Uri> posters) {

        if (items.isEmpty()) return;

        java.util.Map<String, Uri> images = new java.util.HashMap<>();

        try {
            String source = items.get(0).getMedia().getLocalFileUrl();
            if (source == null) return;

            Uri uri = Uri.parse(source);

            if ("content".equals(uri.getScheme())) {
                Uri tree = android.provider.DocumentsContract
                    .buildTreeDocumentUri(uri.getAuthority(),
                        android.provider.DocumentsContract.getTreeDocumentId(uri));

                androidx.documentfile.provider.DocumentFile folder =
                    androidx.documentfile.provider.DocumentFile.fromTreeUri(a, tree);

                if (folder != null) {
                    for (androidx.documentfile.provider.DocumentFile f
                            : folder.listFiles()) {
                        String name = f.getName();
                        String type = f.getType();

                        if (name != null && type != null
                                && type.startsWith("image/")) {
                            images.put(stem(name), f.getUri());
                        }
                    }
                }

            } else {
                File file = new File(uri.getScheme() == null
                    ? source : uri.getPath());
                File parent = file.getParentFile();
                File[] files = parent == null ? null : parent.listFiles();

                if (files != null) {
                    for (File f : files) {
                        if (f.getName().toLowerCase(java.util.Locale.ROOT)
                                .matches(".*\\.(jpg|jpeg|png|webp)$")) {
                            images.put(stem(f.getName()), Uri.fromFile(f));
                        }
                    }
                }
            }

            for (FeedItem item : items) {
                String link = item.getLink();
                if (link == null) continue;
                Uri poster = images.get(stem(link));

                if (poster != null) {
                    posters.put(item.getId(), poster);
                }
            }

        } catch (Exception ignored) {
            // Usar miniaturas si no existen portadas accesibles.
        }
    }

    private static final class CinemaShelf {
        final String name;
        final List<FeedItem> items;

        CinemaShelf(String name, List<FeedItem> items) {
            this.name = name;
            this.items = items;
        }
    }

    private static final class ShelfHolder extends RecyclerView.ViewHolder {
        final TextView title;
        final RecyclerView horizontal;

        ShelfHolder(View root, TextView title, RecyclerView horizontal) {
            super(root);
            this.title = title;
            this.horizontal = horizontal;
        }
    }

    private static final class CinemaAdapter
            extends RecyclerView.Adapter<ShelfHolder> {

        private final Activity activity;
        private final Runnable close;
        private final List<CinemaShelf> rows;
        private final java.util.Map<Long, Uri> posters;

        CinemaAdapter(Activity a, Runnable close, List<CinemaShelf> rows,
                java.util.Map<Long, Uri> posters) {
            activity = a;
            this.close = close;
            this.rows = rows;
            this.posters = posters;
        }

        @Override
        public int getItemCount() {
            return rows.size();
        }

        @NonNull
        @Override
        public ShelfHolder onCreateViewHolder(
                @NonNull ViewGroup parent, int type) {

            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(0, dp(activity, 16), 0, dp(activity, 3));

            row.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));

            TextView title = new TextView(activity);
            title.setTextColor(Color.WHITE);
            title.setTextSize(20);
            title.setTypeface(null, android.graphics.Typeface.BOLD);
            title.setPadding(dp(activity, 5), 0, 0, dp(activity, 8));
            row.addView(title);

            RecyclerView horizontal = new RecyclerView(activity);
            horizontal.setLayoutManager(
                new androidx.recyclerview.widget.LinearLayoutManager(
                    activity, RecyclerView.HORIZONTAL, false));

            horizontal.setNestedScrollingEnabled(false);

            row.addView(horizontal,
                new LinearLayout.LayoutParams(-1, dp(activity, 305)));

            return new ShelfHolder(row, title, horizontal);
        }

        @Override
        public void onBindViewHolder(@NonNull ShelfHolder holder, int position) {
            CinemaShelf shelf = rows.get(position);
            holder.title.setText(shelf.name + "  (" + shelf.items.size() + ")");

            LibraryAdapter adapter = new LibraryAdapter(activity, close);
            adapter.posters = posters;
            holder.horizontal.setAdapter(adapter);
            adapter.replace(shelf.items);
        }
    }



    private static final class Card extends RecyclerView.ViewHolder {
        final ImageView cover;
        final TextView title;
        final TextView details;
        final ProgressBar progress;

        Card(LinearLayout root, ImageView cover, TextView title,
             TextView details, ProgressBar progress) {
            super(root);
            this.cover = cover;
            this.title = title;
            this.details = details;
            this.progress = progress;
        }
    }

    private static final class LibraryAdapter
            extends RecyclerView.Adapter<Card> {

        private final Activity activity;
        private final Runnable close;
        private final List<FeedItem> items = new ArrayList<>();
        private java.util.Map<Long, Uri> posters =
            java.util.Collections.emptyMap();

        LibraryAdapter(Activity activity, Runnable close) {
            this.activity = activity;
            this.close = close;
        }

        void replace(List<FeedItem> data) {
            items.clear();
            items.addAll(data);
            notifyDataSetChanged();
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        @NonNull
        @Override
        public Card onCreateViewHolder(
                @NonNull ViewGroup parent, int type) {

            LinearLayout card = new LinearLayout(activity);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(0, 0, 0, dp(activity, 6));

            card.setBackground(background(activity, 0xff151515));
            card.setClipToOutline(true);

            RecyclerView.LayoutParams lp =
                    new RecyclerView.LayoutParams(dp(activity, 148), -2);

            lp.setMargins(dp(activity, 5), dp(activity, 5),
                    dp(activity, 5), dp(activity, 5));

            card.setLayoutParams(lp);

            ImageView image = new ImageView(activity);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            card.addView(image, new LinearLayout.LayoutParams(
                    -1, dp(activity, 216)));

            TextView title = new TextView(activity);
            title.setTextColor(Color.WHITE);
            title.setTextSize(14);
            title.setTypeface(null, android.graphics.Typeface.BOLD);
            title.setMaxLines(3);
            title.setMinLines(2);
            title.setPadding(dp(activity, 8), dp(activity, 6), dp(activity, 8), 0);
            card.addView(title);

            TextView details = new TextView(activity);
            details.setTextColor(GOLD);
            details.setPadding(dp(activity, 8), 0, dp(activity, 8), 0);
            details.setTextSize(11);
            card.addView(details);

            ProgressBar progress = new ProgressBar(activity, null,
                    android.R.attr.progressBarStyleHorizontal);

            progress.setMax(100);
            progress.setProgressTintList(
                    android.content.res.ColorStateList.valueOf(GOLD));

            card.addView(progress, new LinearLayout.LayoutParams(
                    -1, dp(activity, 4)));

            return new Card(card, image, title, details, progress);
        }

        @Override
        public void onBindViewHolder(@NonNull Card card, int position) {
            FeedItem item = items.get(position);
            FeedMedia media = item.getMedia();

            boolean video = media.getMediaType() == MediaType.VIDEO;

            card.title.setText(item.getTitle());
            card.cover.setBackgroundColor(0xff383838);

            int icon = video
                    ? android.R.drawable.ic_media_play
                    : android.R.drawable.ic_lock_silent_mode_off;

            String path = media.getLocalFileUrl();
            if (path == null || path.isEmpty()) {
                path = media.getStreamUrl();
            }

            Object source = null;

            if (path != null) {
                Uri uri = Uri.parse(path);

                if ("content".equals(uri.getScheme())
                        || "file".equals(uri.getScheme())) {
                    source = uri;
                } else if (uri.getScheme() == null) {
                    source = new File(path);
                }
            }

            Glide.with(card.cover).clear(card.cover);

            
            Uri poster = posters.get(item.getId());

            if (poster != null) {
                Glide.with(card.cover)
                    .load(poster)
                    .placeholder(icon)
                    .error(icon)
                    .centerCrop()
                    .into(card.cover);

            } else if (video && source != null) {
                Glide.with(card.cover)
                        .asBitmap()
                        .load(source)
                        .frame(5000000L)
                        .placeholder(icon)
                        .error(icon)
                        .centerCrop()
                        .into(card.cover);
            } else {
                Glide.with(card.cover).load(item.getImageLocation()).placeholder(icon).error(icon).centerCrop().into(card.cover);
            }

            long duration = media.getDuration();
            long minutes = duration / 60000L;

            int percent = duration <= 0 ? 0
                    : (int) Math.max(0, Math.min(100,
                    media.getPosition() * 100.0 / duration));

            card.details.setText((video ? "VIDEO" : "AUDIO")
                    + "  |  " + minutes + " min");

            card.progress.setProgress(item.isPlayed() ? 100 : percent);
            if (item.isPlayed()) card.details.append("  ·  VISTO");

            
            card.itemView.setOnLongClickListener(v -> {
                if (!video) return false;

                android.content.Intent intent =
                        new android.content.Intent(
                                activity, RottiConvertActivity.class);

                intent.putExtra("source", media.getLocalFileUrl());
                intent.putExtra("title", item.getTitle());
                intent.putExtra("rotti_item_id", item.getId());
                intent.putExtra("rotti_feed_id", item.getFeedId());
                intent.putExtra("rotti_media_id", media.getId());


                close.run();
                activity.startActivity(intent);
                return true;
            });

            card.itemView.setOnClickListener(v -> {
                close.run();

                new MainActivityStarter(activity)
                        .withOpenEpisode(item.getId())
                        .start();
            });
        }

        @Override
        public void onViewRecycled(@NonNull Card card) {
            Glide.with(card.cover).clear(card.cover);
            super.onViewRecycled(card);
        }
    }
}
