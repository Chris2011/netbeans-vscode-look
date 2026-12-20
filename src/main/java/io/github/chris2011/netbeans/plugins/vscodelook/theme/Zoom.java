package io.github.chris2011.netbeans.plugins.vscodelook.theme;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.awt.Font;
import java.beans.PropertyChangeListener;
import java.util.prefs.PreferenceChangeListener;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.text.JTextComponent;
import org.netbeans.api.editor.EditorRegistry;
import org.openide.awt.StatusDisplayer;

/**
 * The whole IDE larger or smaller, at once: the font of the look and feel, from which FlatLaf also takes the size of rows,
 * gaps and its icons, our own bars and icons, terminals, and the editors with their own zoom. Icons of NetBeans are
 * pictures of one size and stay as they are.
 */
public final class Zoom {

    /** Option: percent. */
    public static final String PERCENT = "zoom";
    private static final int[] STEPS = {70, 80, 90, 100, 110, 125, 150, 175, 200};
    /** NetBeans' zoom of an editor (Alt + mouse wheel): points added to its font. */
    private static final String EDITOR_ZOOM = "text-zoom";
    /** What we added to it. */
    private static final String OURS = "vscodelook.zoom";

    private static final PreferenceChangeListener OPTION = e -> {
        if (PERCENT.equals(e.getKey())) {
            SwingUtilities.invokeLater(Zoom::apply);
        }
    };
    private static final PropertyChangeListener EDITORS = e -> {
        if (EditorRegistry.FOCUS_GAINED_PROPERTY.equals(e.getPropertyName())) {
            editors();
        }
    };

    private Zoom() {
    }

    public static int percent() {
        return Math.max(50, Math.min(300, Settings.prefs().getInt(PERCENT, 100)));
    }

    /** A size of ours in pixels, as it is now. */
    public static int scale(int pixels) {
        return Math.round(pixels * percent() / 100f);
    }

    public static float scale(float size) {
        return size * percent() / 100f;
    }

    /** {@code by} 1: larger, -1: smaller, 0: normal. */
    public static void step(int by) {
        int next = by == 0 ? 100 : next(percent(), by);
        if (next == 100) {
            Settings.prefs().remove(PERCENT);
        } else {
            Settings.prefs().putInt(PERCENT, next);
        }
        StatusDisplayer.getDefault().setStatusText("Zoom: " + next + " %");
    }

    static int next(int now, int by) {
        int next = now;
        for (int s : STEPS) {
            if (by < 0 && s < now) {
                next = s; // the largest of the smaller ones
            } else if (by > 0 && s > now) {
                return s;
            }
        }
        return next;
    }

    /** At module start, before NetBeans builds its windows. */
    public static void install() {
        uninstallListeners();
        Settings.prefs().addPreferenceChangeListener(OPTION);
        EditorRegistry.addPropertyChangeListener(EDITORS);
        LiveColors.install();
        font();
        shown = percent();
    }

    private static void uninstallListeners() {
        EditorRegistry.removePropertyChangeListener(EDITORS);
        try {
            Settings.prefs().removePreferenceChangeListener(OPTION);
        } catch (IllegalArgumentException ex) {
            // was not listening
        }
    }

    public static void uninstall() {
        uninstallListeners();
        LiveColors.uninstall();
        UIManager.put("defaultFont", null);
    }

    /** The zoom or the look and feel changed. On the EDT. */
    static void apply() {
        font();
        int before = shown;
        shown = percent();
        LookRefresh.all(before / 100f, shown / 100f);
        editors();
    }

    /** The zoom components were made for. */
    private static int shown = 100;

    private static void font() {
        Font normal = UIManager.getLookAndFeelDefaults().getFont("defaultFont");
        UIManager.put("defaultFont", normal == null || percent() == 100 ? null
                : new javax.swing.plaf.FontUIResource(normal.deriveFont(scale(normal.getSize2D()))));
    }

    private static void editors() {
        for (JTextComponent c : EditorRegistry.componentList()) {
            int ours = c.getClientProperty(OURS) instanceof Integer ? (Integer) c.getClientProperty(OURS) : 0;
            int now = c.getClientProperty(EDITOR_ZOOM) instanceof Integer ? (Integer) c.getClientProperty(EDITOR_ZOOM) : 0;
            int want = Math.round(c.getFont().getSize2D() * (percent() - 100) / 100f);
            if (want != ours) { // a zoom of the user's own stays
                c.putClientProperty(OURS, want);
                c.putClientProperty(EDITOR_ZOOM, now - ours + want);
            }
        }
    }
}
