package fi.radioplus.app;

import java.util.List;

/** A change of station can bring a row into view. Metadata and reorders must not
 * reset the user's scroll position. */
final class SplitList {
    private String active = "", moving = "";
    private Boolean favorites;

    boolean editing() { return !moving.isEmpty(); }
    boolean picked(FavoriteStation station) { return moving.equals(station.key()); }
    boolean playing(FavoriteStation station) { return active.equals(station.key()); }
    boolean switched(boolean saved) { return favorites == null || favorites != saved; }

    int update(List<FavoriteStation> items, boolean saved, String move, String playing, String tuned) {
        boolean switched = switched(saved);
        String follow = "";
        if (!move.isEmpty()) follow = move;
        else if (switched) follow = playing.isEmpty() ? tuned : playing;
        else if (!editing() && !playing.equals(active)) follow = playing;
        active = playing;
        moving = move;
        favorites = saved;
        int index = follow.isEmpty() ? -1 : StationOrder.indexOf(items, follow);
        return switched && !items.isEmpty() ? Math.max(0, index) : index;
    }

    // Both lists may contain stations from multiple bands, regardless of what is playing.
    static String columnUnit(List<FavoriteStation> items) {
        boolean fm = false, am = false;
        for (FavoriteStation item : items) {
            if (item.name.isEmpty() || item.hasGeneratedFrequencyName()) continue;
            if (item.isFm()) fm = true;
            else am = true;
            if (fm && am) return "MHz / kHz";
        }
        return fm ? "MHz" : am ? "kHz" : "";
    }

    static String frequency(FavoriteStation item, char decimal) {
        return item.isFm() ? FavoriteStation.formatFmFrequency(item.frequency).replace('.', decimal)
                : String.valueOf(item.frequency);
    }

    /** Preview insertion without mutating either saved list until the finger lifts. */
    static final class Drag {
        final int from;
        int to;

        Drag(int index) { from = to = index; }

        int sourceAt(int slot) {
            if (slot == to) return from;
            if (from <= slot && slot < to) return slot + 1;
            if (to < slot && slot <= from) return slot - 1;
            return slot;
        }

        // Scroll fastest at the very edge, up to four rows per second.
        static float rowsPerSecond(float y, float height, float rowHeight) {
            float edge = Math.max(1f, rowHeight * .65f);
            float distance = Math.min(y, height - y);
            float speed = Math.max(0f, Math.min(1f, 1f - distance / edge));
            return (y < height / 2f ? -4f : 4f) * speed;
        }
    }
}
