package af.shizuku.poc.core;

import java.util.ArrayList;
import java.util.List;

/** 运行日志，供「日志」页展示。 */
public final class RunLog {

    public static class Item {
        public final long time;
        public final String text;
        public final int kind;

        Item(long t, String s, int k) {
            time = t;
            text = s;
            kind = k;
        }
    }

    private static final List<Item> ITEMS = new ArrayList<>();

    private RunLog() {}

    public static void add(String text, int kind) {
        if (text == null || text.trim().isEmpty()) return;
        synchronized (ITEMS) {
            ITEMS.add(new Item(System.currentTimeMillis(), text, kind));
            if (ITEMS.size() > 400) ITEMS.remove(0);
        }
    }

    public static List<Item> snapshot() {
        synchronized (ITEMS) {
            return new ArrayList<>(ITEMS);
        }
    }

    public static void clear() {
        synchronized (ITEMS) {
            ITEMS.clear();
        }
    }
}
