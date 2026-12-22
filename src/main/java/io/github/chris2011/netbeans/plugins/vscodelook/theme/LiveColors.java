package io.github.chris2011.netbeans.plugins.vscodelook.theme;

import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.UIDefaults;
import javax.swing.UIManager;
import javax.swing.plaf.ColorUIResource;

/**
 * Theme colors that follow a switch between dark and light. NetBeans' tabs, their buttons and some other parts ask for
 * their colors once and keep them as long as the IDE runs; what they get from here is always the color of the theme in
 * use. NetBeans does the same for the accent color.
 */
final class LiveColors {

    private static final String[] KEPT = {"EditorTab.", "ViewTab.", "nb.multitabs.", "TabControlIcon.", "SlidingButton.",
        "TabbedContainer.", "nb.heapview.", "nb.output.", "nb.html.", "nb.explorer.", "Nb.", "controlShadow", "controlDkShadow"};

    private static final Map<String, Live> COLORS = new HashMap<>();

    private LiveColors() {
    }

    /** At module start, before NetBeans builds its windows, and again after a new look and feel. */
    static void install() {
        UIDefaults theme = UIManager.getLookAndFeelDefaults();
        List<String> keys = new ArrayList<>();
        for (Object k : new ArrayList<>(theme.keySet())) {
            for (String kept : KEPT) {
                if (k instanceof String && ((String) k).startsWith(kept)) {
                    keys.add((String) k);
                }
            }
        }
        for (String key : keys) {
            Object value = theme.get(key);
            if (value instanceof Color) {
                UIManager.put(key, COLORS.computeIfAbsent(key, k -> new Live(k, (Color) value)));
            }
        }
    }

    static void uninstall() {
        COLORS.keySet().forEach(key -> UIManager.put(key, null));
        COLORS.clear();
    }

    private static final class Live extends ColorUIResource {
        private final String key;
        private transient UIDefaults theme;
        private int rgb;

        Live(String key, Color now) {
            super(now);
            this.key = key;
            this.rgb = now.getRGB();
        }

        @Override
        public int getRGB() {
            UIDefaults now = UIManager.getLookAndFeelDefaults(); // not the look and feel: it is set before its colors are
            if (theme != now && key != null) { // null: in the super constructor
                theme = now;
                Object c = now.get(key);
                rgb = c instanceof Color && c != this ? ((Color) c).getRGB() : rgb;
            }
            return rgb;
        }
    }
}
