package fi.radioplus.app;

import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import java.util.List;

/** A layout reuses the activity's controls, tuner callbacks and station editor. */
abstract class StationPanel extends ViewGroup {
    private final LinearLayout root;

    StationPanel(MainActivity activity) {
        super(activity);
        root = activity.findViewById(R.id.app_root);
        root.findViewById(R.id.primary_pane).setVisibility(GONE);
        root.findViewById(R.id.stations_pane).setVisibility(GONE);
        root.findViewById(R.id.classic_nav).setVisibility(GONE);
    }

    final <T extends View> T take(int id) {
        T view = root.findViewById(id);
        ((ViewGroup) view.getParent()).removeView(view);
        addView(view, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        return view;
    }

    final void attach() {
        root.addView(this, 0, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,
                LayoutParams.MATCH_PARENT));
    }

    abstract void bind(RadioServiceClient.RadioState state, String name, FavoriteStation known);
    abstract void showStations(List<FavoriteStation> items, boolean favorites, String moveKey,
                               String playing, String tuned);
    abstract void restoreEditorAnchor();
}
