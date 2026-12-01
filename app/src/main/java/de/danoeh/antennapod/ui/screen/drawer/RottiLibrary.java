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
import androidx.recyclerview.widget.GridLayoutManager;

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
    private static final int DARK = Color.rgb(19, 19, 19);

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
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xff101010);
        root.setPadding(dp(a, 12), dp(a, 16), dp(a, 12), dp(a, 8));

        TextView brand = new TextView(a);
        brand.setText("ROTTIIMMERSION");
        brand.setTextSize(23);
        brand.setTextColor(GOLD);
        brand.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(brand);

        TextView subtitle = new TextView(a);
        subtitle.setText("Tu cine. Tu idioma. Tu progreso.");
        subtitle.setTextColor(0xffaaaaaa);
        subtitle.setPadding(0, dp(a, 5), 0, dp(a, 12));
        root.addView(subtitle);

        TextView status = new TextView(a);
        status.setTextColor(Color.LTGRAY);
        status.setText("Cargando biblioteca...");
        root.addView(status);

        RecyclerView shelves = new RecyclerView(a);
        shelves.setLayoutManager(
            new androidx.recyclerview.widget.LinearLayoutManager(a));
        root.addView(shelves, new LinearLayout.LayoutParams(-1, 0, 1));

        AlertDialog dialog = new AlertDialog.Builder(a)
            .setView(root)
            .setPositiveButton("Cerrar", null)
            .create();

        ExecutorService worker = Executors.newSingleThreadExecutor();

        dialog.setOnDismissListener(d -> worker.shutdownNow());
        dialog.show();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(-1, -1);
        }

        worker.execute(() -> {
            try {
                List<CinemaShelf> rows = new ArrayList<>();
                List<FeedItem> resume = new ArrayList<>();
                java.util.Map<Long, Uri> posters = new java.util.HashMap<>();

                for (Feed feed : DBReader.getFeedList()) {
                    if (Thread.currentThread().isInterrupted()) return;
                    if (!feed.isLocalFeed()) continue;

                    List<FeedItem> movies = new ArrayList<>();

                    for (FeedItem item : DBReader.getFeedItemList(
                            feed, FeedItemFilter.unfiltered(),
                            SortOrder.EPISODE_TITLE_A_Z, 0, 10000)) {

                        FeedMedia media = item.getMedia();
                        if (media == null) continue;

                        movies.add(item);

                        if (media.getPosition() > 0
                                && media.getDuration() > 0
                                && media.getPosition() < media.getDuration()) {
                            resume.add(item);
                        }
                    }

                    findPosters(a, movies, posters);

                    if (!movies.isEmpty()) {
                        rows.add(new CinemaShelf(feed.getTitle(), movies));
                    }
                }

                if (!resume.isEmpty()) {
                    rows.add(0, new CinemaShelf("Continuar viendo", resume));
                }

                a.runOnUiThread(() -> {
                    if (!dialog.isShowing()) return;

                    status.setText(rows.isEmpty()
                        ? "Importa carpetas locales desde AntennaPod."
                        : "Desliza para explorar tus colecciones");

                    shelves.setAdapter(
                        new CinemaAdapter(a, dialog, rows, posters));
                });

            } catch (Exception e) {
                a.runOnUiThread(() -> {
                    if (dialog.isShowing()) {
                        status.setText("Error: " + e.getMessage());
                    }
                });
            }
        });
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
        private final AlertDialog dialog;
        private final List<CinemaShelf> rows;
        private final java.util.Map<Long, Uri> posters;

        CinemaAdapter(Activity a, AlertDialog d, List<CinemaShelf> rows,
                java.util.Map<Long, Uri> posters) {
            activity = a;
            dialog = d;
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
            row.setPadding(0, dp(activity, 20), 0, dp(activity, 6));

            row.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));

            TextView title = new TextView(activity);
            title.setTextColor(Color.WHITE);
            title.setTextSize(21);
            title.setTypeface(null, android.graphics.Typeface.BOLD);
            title.setPadding(dp(activity, 5), 0, 0, dp(activity, 8));
            row.addView(title);

            RecyclerView horizontal = new RecyclerView(activity);
            horizontal.setLayoutManager(
                new androidx.recyclerview.widget.LinearLayoutManager(
                    activity, RecyclerView.HORIZONTAL, false));

            horizontal.setNestedScrollingEnabled(false);

            row.addView(horizontal,
                new LinearLayout.LayoutParams(-1, dp(activity, 300)));

            return new ShelfHolder(row, title, horizontal);
        }

        @Override
        public void onBindViewHolder(@NonNull ShelfHolder holder, int position) {
            CinemaShelf shelf = rows.get(position);
            holder.title.setText(shelf.name + "  (" + shelf.items.size() + ")");

            LibraryAdapter adapter = new LibraryAdapter(activity, dialog);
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
        private final AlertDialog dialog;
        private final List<FeedItem> items = new ArrayList<>();
        private java.util.Map<Long, Uri> posters =
            java.util.Collections.emptyMap();

        LibraryAdapter(Activity activity, AlertDialog dialog) {
            this.activity = activity;
            this.dialog = dialog;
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
            card.setPadding(dp(activity, 6), dp(activity, 6),
                    dp(activity, 6), dp(activity, 10));

            card.setBackground(background(activity, 0xff242424));

            RecyclerView.LayoutParams lp =
                    new RecyclerView.LayoutParams(dp(activity, 142), -2);

            lp.setMargins(dp(activity, 5), dp(activity, 5),
                    dp(activity, 5), dp(activity, 5));

            card.setLayoutParams(lp);

            ImageView image = new ImageView(activity);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            card.addView(image, new LinearLayout.LayoutParams(
                    -1, dp(activity, 195)));

            TextView title = new TextView(activity);
            title.setTextColor(Color.WHITE);
            title.setTextSize(15);
            title.setMaxLines(3);
            title.setMinLines(2);
            title.setPadding(0, dp(activity, 8), 0, 0);
            card.addView(title);

            TextView details = new TextView(activity);
            details.setTextColor(GOLD);
            details.setTextSize(12);
            card.addView(details);

            ProgressBar progress = new ProgressBar(activity, null,
                    android.R.attr.progressBarStyleHorizontal);

            progress.setMax(100);
            progress.setProgressTintList(
                    android.content.res.ColorStateList.valueOf(GOLD));

            card.addView(progress, new LinearLayout.LayoutParams(
                    -1, dp(activity, 8)));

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
                card.cover.setImageResource(icon);
            }

            long duration = media.getDuration();
            long minutes = duration / 60000L;

            int percent = duration <= 0 ? 0
                    : (int) Math.max(0, Math.min(100,
                    media.getPosition() * 100.0 / duration));

            card.details.setText((video ? "VIDEO" : "AUDIO")
                    + "  |  " + minutes + " min");

            card.progress.setProgress(percent);

            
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


                dialog.dismiss();
                activity.startActivity(intent);
                return true;
            });

            card.itemView.setOnClickListener(v -> {
                dialog.dismiss();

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
