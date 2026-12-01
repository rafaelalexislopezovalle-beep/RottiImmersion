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

    private static final int ORANGE = Color.rgb(255, 121, 0);
    private static final int DARK = Color.rgb(10, 10, 10);

    private static Button action(Activity a, String label, boolean primary) {
        Button button = new Button(a);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextColor(primary ? Color.BLACK : Color.WHITE);
        button.setTextSize(14);
        button.setTypeface(null, android.graphics.Typeface.BOLD);
        button.setBackgroundTintList(null);
        button.setBackground(background(a, primary ? ORANGE : 0xff303030));
        button.setMinHeight(dp(a, 48));
        button.setPadding(dp(a, 12), 0, dp(a, 12), 0);
        return button;
    }

    private static void openDetails(Activity a, FeedItem item, Runnable close) {
        close.run();
        new MainActivityStarter(a).withOpenEpisode(item.getId()).start();
    }

    private static void play(Activity a, FeedItem item, Runnable close) {
        close.run();
        new de.danoeh.antennapod.actionbutton.PlayLocalActionButton(item).onClick(a);
    }

    private static void convert(Activity a, FeedItem item, Runnable close) {
        FeedMedia media = item.getMedia();
        if (media == null || media.getMediaType() != MediaType.VIDEO) return;
        android.content.Intent intent = new android.content.Intent(a, RottiConvertActivity.class);
        intent.putExtra("source", media.getLocalFileUrl());
        intent.putExtra("title", item.getTitle());
        intent.putExtra("rotti_item_id", item.getId());
        intent.putExtra("rotti_feed_id", item.getFeedId());
        intent.putExtra("rotti_media_id", media.getId());
        close.run();
        a.startActivity(intent);
    }

    private static void loadArtwork(ImageView cover, FeedItem item, java.util.Map<Long, Uri> posters) {
        FeedMedia media = item.getMedia();
        boolean video = media.getMediaType() == MediaType.VIDEO;
        int icon = video ? android.R.drawable.ic_media_play : android.R.drawable.ic_lock_silent_mode_off;
        cover.setBackgroundColor(0xff292929);
        Glide.with(cover).clear(cover);
        Uri poster = posters.get(item.getId());
        if (poster != null) {
            Glide.with(cover).load(poster).placeholder(icon).error(icon).centerCrop().into(cover);
            return;
        }
        String path = media.getLocalFileUrl();
        if (video && path != null && !path.isEmpty()) {
            Uri uri = Uri.parse(path);
            Object source = uri.getScheme() == null ? new File(path) : uri;
            Glide.with(cover).asBitmap().load(source).frame(30000000L)
                    .placeholder(icon).error(icon).centerCrop().into(cover);
        } else {
            Glide.with(cover).load(item.getImageLocation()).placeholder(icon).error(icon).centerCrop().into(cover);
        }
    }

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
        private final Button[] filters = new Button[5];
        private int filter = 0;
        private final boolean home;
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
            this.home = home;
            prefs = a.getSharedPreferences("rotti_immersion", android.content.Context.MODE_PRIVATE);
            setOrientation(VERTICAL);
            setBackgroundColor(DARK);
            setPadding(dp(a, 12), dp(a, 4), dp(a, 12), dp(a, 8));
            if (home) {
                LinearLayout goal = new LinearLayout(a);
                goal.setOrientation(VERTICAL);
                goal.setPadding(dp(a, 16), dp(a, 12), dp(a, 16), dp(a, 12));
                goal.setBackground(background(a, 0xff181818));
                TextView label = new TextView(a);
                label.setText("HOY  ·  META DE INMERSIÓN   ›");
                label.setLetterSpacing(0.10f);
                label.setTextColor(ORANGE);
                label.setTextSize(12);
                goal.addView(label);
                goalText = new TextView(a);
                goalText.setTextColor(Color.WHITE);
                goalText.setTextSize(22);
                goalText.setTypeface(null, android.graphics.Typeface.BOLD);
                goal.addView(goalText);
                goalProgress = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
                goalProgress.setMax(1000);
                goalProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(ORANGE));
                goal.addView(goalProgress, new LinearLayout.LayoutParams(-1, dp(a, 12)));
                goal.setOnClickListener(v -> {
                    if (a instanceof de.danoeh.antennapod.activity.MainActivity) {
                        ((de.danoeh.antennapod.activity.MainActivity) a)
                                .loadFragment(RottiScreenFragment.IMMERSION, null);
                    } else {
                        RottiImmersionPanel.show(a);
                    }
                });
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
            search.setBackground(background(a, 0xff171717));
            search.setPadding(dp(a, 12), 0, dp(a, 12), 0);
            LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(0, dp(a, 48), 1);
            searchParams.setMarginEnd(dp(a, 8));
            controls.addView(search, searchParams);
            Button refresh = new Button(a);
            refresh.setText("↻");
            refresh.setTextSize(22);
            refresh.setAllCaps(false);
            refresh.setTextColor(ORANGE);
            refresh.setBackground(background(a, 0xff242424));
            refresh.setContentDescription("Actualizar biblioteca");
            refresh.setOnClickListener(v -> refresh());
            controls.addView(refresh, new LinearLayout.LayoutParams(dp(a, 48), dp(a, 48)));
            addView(controls);
            HorizontalScrollView strip = new HorizontalScrollView(a);
            strip.setHorizontalScrollBarEnabled(false);
            LinearLayout chips = new LinearLayout(a);
            chips.setPadding(0, dp(a, 8), 0, dp(a, 4));
            String[] names = {"Todo", "Películas / series", "Solo audio", "Sin ver", "En curso"};
            for (int i = 0; i < names.length; i++) {
                final int index = i;
                Button chip = action(a, names[i], i == 0);
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, dp(a, 42));
                params.setMarginEnd(dp(a, 8));
                chips.addView(chip, params);
                filters[i] = chip;
                chip.setOnClickListener(v -> {
                    filter = index;
                    for (int j = 0; j < filters.length; j++) {
                        filters[j].setTextColor(j == filter ? Color.BLACK : Color.WHITE);
                        filters[j].setBackground(background(a, j == filter ? ORANGE : 0xff303030));
                    }
                    renderRows();
                });
            }
            strip.addView(chips);
            addView(strip);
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
            status.setVisibility(View.VISIBLE);
            status.setText("Cargando biblioteca...");
            task = worker.submit(() -> {
                try {
                    List<CinemaShelf> rows = new ArrayList<>();
                    List<FeedItem> resume = new ArrayList<>();
                    java.util.Map<Long, Uri> images = new java.util.HashMap<>();
                    java.util.Map<String, List<FeedItem>> universes = new java.util.LinkedHashMap<>();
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
                        java.util.Collections.sort(movies,
                                (x, y) -> RottiLibraryOrder.compare(x.getTitle(), y.getTitle()));
                        for (FeedItem item : movies) {
                            String universe = RottiLibraryOrder.universe(feed.getTitle(), item.getTitle());
                            if (universe.isEmpty()) continue;
                            if (!universes.containsKey(universe)) universes.put(universe, new ArrayList<>());
                            universes.get(universe).add(item);
                        }
                        findPosters(activity, movies, images);
                        if (!movies.isEmpty()) rows.add(new CinemaShelf(feed.getTitle(), movies));
                    }
                    java.util.Collections.sort(resume, (x, y) -> Long.compare(
                            y.getMedia().getLastPlayedTimeStatistics(), x.getMedia().getLastPlayedTimeStatistics()));
                    List<CinemaShelf> grouped = new ArrayList<>();
                    if (!resume.isEmpty()) grouped.add(new CinemaShelf("Continuar viendo", resume));
                    for (String universe : new String[]{"Marvel", "DC", "Pixar", "Disney"}) {
                        List<FeedItem> items = universes.get(universe);
                        if (items == null || items.isEmpty()) continue;
                        java.util.Collections.sort(items,
                                (x, y) -> RottiLibraryOrder.compare(x.getTitle(), y.getTitle()));
                        grouped.add(new CinemaShelf(universe, items));
                    }
                    for (CinemaShelf row : rows) {
                        boolean duplicate = false;
                        for (CinemaShelf universe : grouped) {
                            if (universe.name.equalsIgnoreCase(row.name)
                                    && universe.items.equals(row.items)) duplicate = true;
                        }
                        if (!duplicate) grouped.add(row);
                    }
                    activity.runOnUiThread(() -> {
                        if (!isAttachedToWindow() || request != generation) return;
                        allRows = grouped;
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

        private boolean matchesFilter(FeedItem item) {
            FeedMedia media = item.getMedia();
            if (media == null) return false;
            if (filter == 1) return media.getMediaType() == MediaType.VIDEO;
            if (filter == 2) return media.getMediaType() != MediaType.VIDEO;
            if (filter == 3) return !item.isPlayed() && media.getPosition() <= 0;
            if (filter == 4) return !item.isPlayed() && media.getPosition() > 0;
            return true;
        }

        private void renderRows() {
            String query = search.getText().toString().trim().toLowerCase(java.util.Locale.ROOT);
            List<CinemaShelf> filtered = new ArrayList<>();
            FeedItem featured = null;
            for (CinemaShelf row : allRows) {
                List<FeedItem> matching = new ArrayList<>();
                for (FeedItem item : row.items) {
                    if (!matchesFilter(item)) continue;
                    if (query.isEmpty() || (row.name != null && row.name.toLowerCase(java.util.Locale.ROOT).contains(query))
                            || (item.getTitle() != null && item.getTitle().toLowerCase(java.util.Locale.ROOT).contains(query))) {
                        matching.add(item);
                        if (featured == null && !item.isPlayed()
                                && item.getMedia().getMediaType() == MediaType.VIDEO) featured = item;
                    }
                }
                if (!matching.isEmpty()) filtered.add(new CinemaShelf(row.name, matching));
            }
            if (featured == null && !filtered.isEmpty()) featured = filtered.get(0).items.get(0);
            status.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
            status.setText(query.isEmpty() && filter == 0
                    ? "Añade tus carpetas locales para empezar.  Toca aquí para añadir contenido."
                    : "No hay resultados para este filtro.");
            status.setPadding(dp(activity, 8), dp(activity, 12), dp(activity, 8), dp(activity, 12));
            status.setOnClickListener(v -> {
                if (allRows.isEmpty()) {
                    close.run();
                    new MainActivityStarter(activity)
                            .withFragmentLoaded(de.danoeh.antennapod.ui.screen.AddFeedFragment.TAG).start();
                }
            });
            shelves.setAdapter(new CinemaAdapter(activity, close, filtered, posters,
                    home && query.isEmpty() && filter == 0 ? featured : null));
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
                Uri poster = link == null ? null : images.get(stem(link));
                if (poster == null && item.getTitle() != null) poster = images.get(stem(item.getTitle()));
                if (poster == null) {
                    String itemSource = item.getMedia().getLocalFileUrl();
                    String last = itemSource == null ? null : Uri.parse(itemSource).getLastPathSegment();
                    if (last != null) poster = images.get(stem(new File(last).getName()));
                }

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

    private static final class HeroHolder extends RecyclerView.ViewHolder {
        final ImageView cover;
        final TextView title;
        final Button play;
        final Button details;

        HeroHolder(View root, ImageView cover, TextView title, Button play, Button details) {
            super(root);
            this.cover = cover;
            this.title = title;
            this.play = play;
            this.details = details;
        }
    }

    private static final class CinemaAdapter
            extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

        private final Activity activity;
        private final Runnable close;
        private final List<CinemaShelf> rows;
        private final java.util.Map<Long, Uri> posters;
        private final FeedItem featured;

        CinemaAdapter(Activity a, Runnable close, List<CinemaShelf> rows,
                java.util.Map<Long, Uri> posters, FeedItem featured) {
            activity = a;
            this.close = close;
            this.rows = rows;
            this.posters = posters;
            this.featured = featured;
        }

        @Override
        public int getItemCount() {
            return rows.size() + (featured == null ? 0 : 1);
        }

        @Override
        public int getItemViewType(int position) {
            return featured != null && position == 0 ? 1 : 0;
        }

        private HeroHolder createHero() {
            FrameLayout frame = new FrameLayout(activity);
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(-1, dp(activity, 300));
            lp.setMargins(0, dp(activity, 8), 0, dp(activity, 8));
            frame.setLayoutParams(lp);
            frame.setBackground(background(activity, 0xff1c1c1c));
            frame.setClipToOutline(true);
            ImageView image = new ImageView(activity);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            frame.addView(image, new FrameLayout.LayoutParams(-1, -1));
            View shade = new View(activity);
            shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0x33000000, 0x44000000, 0xf9000000}));
            frame.addView(shade, new FrameLayout.LayoutParams(-1, -1));
            LinearLayout overlay = new LinearLayout(activity);
            overlay.setOrientation(LinearLayout.VERTICAL);
            overlay.setPadding(dp(activity, 16), dp(activity, 8), dp(activity, 16), dp(activity, 16));
            FrameLayout.LayoutParams content = new FrameLayout.LayoutParams(-1, -2, android.view.Gravity.BOTTOM);
            frame.addView(overlay, content);
            TextView eyebrow = new TextView(activity);
            eyebrow.setText("ROTTI  /  DESTACADO");
            eyebrow.setTextColor(ORANGE);
            eyebrow.setTextSize(12);
            eyebrow.setLetterSpacing(0.14f);
            eyebrow.setTypeface(null, android.graphics.Typeface.BOLD);
            overlay.addView(eyebrow);
            TextView title = new TextView(activity);
            title.setTextColor(Color.WHITE);
            title.setTextSize(26);
            title.setTypeface(null, android.graphics.Typeface.BOLD);
            title.setMaxLines(2);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            overlay.addView(title);
            LinearLayout buttons = new LinearLayout(activity);
            Button play = action(activity, "▶  Reproducir", true);
            Button details = action(activity, "Más información", false);
            LinearLayout.LayoutParams playParams = new LinearLayout.LayoutParams(0, dp(activity, 48), 1);
            playParams.setMarginEnd(dp(activity, 8));
            buttons.addView(play, playParams);
            buttons.addView(details, new LinearLayout.LayoutParams(0, dp(activity, 48), 1));
            overlay.addView(buttons);
            return new HeroHolder(frame, image, title, play, details);
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(
                @NonNull ViewGroup parent, int type) {
            if (type == 1) return createHero();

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
                new LinearLayout.LayoutParams(-1, dp(activity, 310)));

            return new ShelfHolder(row, title, horizontal);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder viewHolder, int position) {
            if (viewHolder instanceof HeroHolder) {
                HeroHolder hero = (HeroHolder) viewHolder;
                hero.title.setText(featured.getTitle());
                loadArtwork(hero.cover, featured, posters);
                hero.play.setOnClickListener(v -> play(activity, featured, close));
                hero.details.setOnClickListener(v -> openDetails(activity, featured, close));
                return;
            }
            ShelfHolder holder = (ShelfHolder) viewHolder;
            CinemaShelf shelf = rows.get(position - (featured == null ? 0 : 1));
            holder.title.setText(shelf.name + "  (" + shelf.items.size() + ")");

            LibraryAdapter adapter = new LibraryAdapter(activity, close);
            adapter.posters = posters;
            holder.horizontal.setAdapter(adapter);
            adapter.replace(shelf.items);
        }

        @Override
        public void onViewRecycled(@NonNull RecyclerView.ViewHolder holder) {
            if (holder instanceof HeroHolder) Glide.with(((HeroHolder) holder).cover).clear(((HeroHolder) holder).cover);
            super.onViewRecycled(holder);
        }
    }



    private static final class Card extends RecyclerView.ViewHolder {
        final ImageView cover;
        final TextView title;
        final TextView details;
        final ProgressBar progress;
        final Button mp3;

        Card(LinearLayout root, ImageView cover, TextView title,
             TextView details, ProgressBar progress, Button mp3) {
            super(root);
            this.cover = cover;
            this.title = title;
            this.details = details;
            this.progress = progress;
            this.mp3 = mp3;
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

            card.setBackground(background(activity, 0xff171717));
            card.setClipToOutline(true);

            RecyclerView.LayoutParams lp =
                    new RecyclerView.LayoutParams(dp(activity, 128), -2);

            lp.setMargins(dp(activity, 5), dp(activity, 5),
                    dp(activity, 5), dp(activity, 5));

            card.setLayoutParams(lp);

            ImageView image = new ImageView(activity);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            card.addView(image, new LinearLayout.LayoutParams(
                    -1, dp(activity, 180)));

            TextView title = new TextView(activity);
            title.setTextColor(Color.WHITE);
            title.setTextSize(14);
            title.setTypeface(null, android.graphics.Typeface.BOLD);
            title.setMaxLines(2);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            title.setMinLines(2);
            title.setPadding(dp(activity, 8), dp(activity, 6), dp(activity, 8), 0);
            card.addView(title);

            TextView details = new TextView(activity);
            details.setTextColor(ORANGE);
            details.setPadding(dp(activity, 8), 0, dp(activity, 8), 0);
            details.setTextSize(11);
            card.addView(details);

            ProgressBar progress = new ProgressBar(activity, null,
                    android.R.attr.progressBarStyleHorizontal);

            progress.setMax(100);
            progress.setProgressTintList(
                    android.content.res.ColorStateList.valueOf(ORANGE));

            card.addView(progress, new LinearLayout.LayoutParams(
                    -1, dp(activity, 4)));

            Button mp3 = action(activity, "Convertir MP3", false);
            mp3.setTextSize(11);
            mp3.setMinWidth(0);
            mp3.setMinimumWidth(0);
            mp3.setPadding(0, 0, 0, 0);
            mp3.setTextColor(ORANGE);
            LinearLayout.LayoutParams mp3Params = new LinearLayout.LayoutParams(-1, dp(activity, 48));
            mp3Params.setMargins(dp(activity, 5), dp(activity, 4), dp(activity, 5), 0);
            card.addView(mp3, mp3Params);
            return new Card(card, image, title, details, progress, mp3);
        }

        @Override
        public void onBindViewHolder(@NonNull Card card, int position) {
            FeedItem item = items.get(position);
            FeedMedia media = item.getMedia();

            boolean video = media.getMediaType() == MediaType.VIDEO;

            card.title.setText(item.getTitle());
            loadArtwork(card.cover, item, posters);

            long duration = media.getDuration();
            long minutes = duration / 60000L;

            int percent = duration <= 0 ? 0
                    : (int) Math.max(0, Math.min(100,
                    media.getPosition() * 100.0 / duration));

            card.details.setText((video ? "VIDEO" : "AUDIO")
                    + "  |  " + minutes + " min");

            card.progress.setProgress(item.isPlayed() ? 100 : percent);
            if (item.isPlayed()) card.details.append("  ·  VISTO");

            
            card.mp3.setVisibility(video ? View.VISIBLE : View.GONE);
            card.mp3.setOnClickListener(v -> convert(activity, item, close));
            card.mp3.setContentDescription("Convertir " + item.getTitle() + " a MP3");
            card.itemView.setOnClickListener(v -> play(activity, item, close));
            card.itemView.setOnLongClickListener(v -> {
                String[] actions = video ? new String[]{"Reproducir", "Detalles", "Convertir a MP3"}
                        : new String[]{"Reproducir", "Detalles"};
                new AlertDialog.Builder(activity).setTitle(item.getTitle())
                        .setItems(actions, (dialog, which) -> {
                            if (which == 0) play(activity, item, close);
                            else if (which == 1) openDetails(activity, item, close);
                            else convert(activity, item, close);
                        }).show();
                return true;
            });
        }

        @Override
        public void onViewRecycled(@NonNull Card card) {
            Glide.with(card.cover).clear(card.cover);
            super.onViewRecycled(card);
        }
    }
}
