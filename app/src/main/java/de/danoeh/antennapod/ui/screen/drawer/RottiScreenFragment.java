package de.danoeh.antennapod.ui.screen.drawer;

import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import androidx.annotation.NonNull;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import com.google.android.material.appbar.MaterialToolbar;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.activity.MainActivity;

public final class RottiScreenFragment extends Fragment {
    public static final String HOME = "rotti_home";
    public static final String CINEMA = "rotti_cinema";
    public static final String IMMERSION = "rotti_immersion_screen";
    public static final String LEGACY_HOME = "rotti_original_home";
    private static final String MODE = "rotti_mode";
    private RottiLibrary.CinemaView cinema;

    public static RottiScreenFragment create(String mode) {
        RottiScreenFragment f = new RottiScreenFragment();
        Bundle args = new Bundle();
        args.putString(MODE, mode);
        f.setArguments(args);
        return f;
    }

    @NonNull
    @Override public View onCreateView(@NonNull LayoutInflater inflater,
            ViewGroup container, Bundle savedInstanceState) {
        MainActivity a = (MainActivity) requireActivity();
        String mode = getArguments() == null ? HOME : getArguments().getString(MODE, HOME);
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xff080808);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            v.setPadding(0, insets.getInsets(WindowInsetsCompat.Type.statusBars()).top, 0, 0);
            return insets;
        });
        MaterialToolbar toolbar = new MaterialToolbar(a);
        toolbar.setTitle(IMMERSION.equals(mode) ? R.string.rotti_immersion
                : CINEMA.equals(mode) ? R.string.rotti_cinema : R.string.rotti_brand);
        toolbar.setTitleTextColor(0xffff7900);
        toolbar.setSubtitle("ROTTI  •  1.4.1");
        toolbar.setSubtitleTextColor(0xff999999);
        toolbar.setNavigationIconTint(Color.WHITE);
        toolbar.setBackgroundColor(0xff080808);
        int height = Math.round(56 * getResources().getDisplayMetrics().density);
        root.addView(toolbar, new LinearLayout.LayoutParams(-1, height));
        a.setupToolbarToggle(toolbar, false);
        if (IMMERSION.equals(mode)) {
            root.addView(RottiImmersionPanel.createContent(a), new LinearLayout.LayoutParams(-1, 0, 1));
        } else {
            cinema = new RottiLibrary.CinemaView(a, HOME.equals(mode), () -> { });
            root.addView(cinema, new LinearLayout.LayoutParams(-1, 0, 1));
        }
        return root;
    }

    @Override public void onResume() {
        super.onResume();
        if (cinema != null) cinema.refresh();
    }

    @Override public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden && cinema != null) cinema.refresh();
    }

    @Override public void onDestroyView() {
        cinema = null;
        super.onDestroyView();
    }
}
