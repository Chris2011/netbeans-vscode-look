package io.github.chris2011.netbeans.plugins.vscodelook.theme;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.awt.Color;
import java.awt.Component;
import java.awt.Window;
import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.prefs.PreferenceChangeListener;
import javax.swing.JRootPane;
import javax.swing.RootPaneContainer;
import javax.swing.SwingUtilities;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ui.OpenProjects;
import org.openide.filesystems.FileUtil;

/**
 * A color for each workspace (SPEC.md 2z), so that windows are told apart at a glance: title bar and activity bar of a
 * window have the color chosen for its project, or one made from the project's name. One color serves both themes: it is
 * made dark or pale enough that text and icons of the theme stay readable on it.
 */
public final class WorkspaceColors {

    /** Option: "off": only windows with a color of their own; "auto": every window. */
    public static final String KEY = "workspaceColors";
    /** Option: false: the main window never has a color, whatever its project. */
    public static final String MAIN = "workspaceColors.main";
    /** The chosen ones: folder|#RRGGBB|folder|#RRGGBB, "none" for a project without a color. */
    public static final String CHOSEN = "workspaceColors.chosen";
    public static final String NONE = "none";
    /** Name to color, as offered. */
    public static final Map<String, String> THEMES = new LinkedHashMap<>();
    /** Client property of a root pane: the color of its activity bar. */
    private static final String TINT = "vscodelook.workspaceColor";
    // FlatLaf's public client properties (FlatClientProperties.TITLE_BAR_BACKGROUND, _FOREGROUND)
    private static final String TITLE_BACKGROUND = "JRootPane.titleBarBackground";
    private static final String TITLE_FOREGROUND = "JRootPane.titleBarForeground";

    static {
        String[] t = {"Blue", "#0B4F9E", "Teal", "#0F6B6B", "Green", "#1F6B3A", "Olive", "#5F6B1A", "Gold", "#8A6500", "Orange", "#A34A12",
            "Red", "#A32A2A", "Pink", "#A32A6B", "Purple", "#6B35A8", "Slate", "#4A5A6B"};
        for (int i = 0; i < t.length; i += 2) {
            THEMES.put(t[i], t[i + 1]);
        }
    }

    private static final PreferenceChangeListener OPTIONS = e -> {
        if (e.getKey() != null && e.getKey().startsWith(KEY)) {
            later();
        }
    };
    private static final java.beans.PropertyChangeListener CHANGED = e -> {
        if ("lookAndFeel".equals(e.getPropertyName()) || OpenProjects.PROPERTY_OPEN_PROJECTS.equals(e.getPropertyName())
                || OpenProjects.PROPERTY_MAIN_PROJECT.equals(e.getPropertyName())) {
            later();
        }
    };
    private static final javax.swing.event.ChangeListener WINDOWS = e -> later();
    private static boolean installed;

    private WorkspaceColors() {
    }

    public static void install() {
        if (!installed) {
            installed = true;
            Settings.prefs().addPreferenceChangeListener(OPTIONS);
            javax.swing.UIManager.addPropertyChangeListener(CHANGED);
            OpenProjects.getDefault().addPropertyChangeListener(CHANGED);
            ProjectScope.addChangeListener(WINDOWS);
        }
        later();
    }

    public static void uninstall() {
        installed = false;
        Settings.prefs().removePreferenceChangeListener(OPTIONS);
        javax.swing.UIManager.removePropertyChangeListener(CHANGED);
        OpenProjects.getDefault().removePropertyChangeListener(CHANGED);
        ProjectScope.removeChangeListener(WINDOWS);
        ProjectScope.windows().keySet().forEach(w -> paint(w, null));
    }

    /** Shows {@code c} (null: none) on a window until {@link #endPreview()}, to see it before it is chosen. */
    static void preview(Window w, Color c) {
        paint(w, c);
    }

    static void endPreview() {
        later();
    }

    private static void later() {
        SwingUtilities.invokeLater(WorkspaceColors::apply);
    }

    private static void apply() {
        if (installed) {
            ProjectScope.windows().forEach((w, scope) -> paint(w, color(scope)));
        }
    }

    private static void paint(Window w, Color c) {
        JRootPane root = w instanceof RootPaneContainer ? ((RootPaneContainer) w).getRootPane() : null;
        if (root == null) {
            return;
        }
        boolean dark = Colors.isDark();
        root.putClientProperty(TITLE_BACKGROUND, c == null ? null : fit(c, dark));
        root.putClientProperty(TITLE_FOREGROUND, c == null ? null : text(dark));
        root.putClientProperty(TINT, c == null ? null : bar(c, dark));
        w.repaint();
    }

    private static Color text(boolean dark) {
        return dark ? new Color(0xE6E6E6) : new Color(0x202020);
    }

    /** The color of the activity bar {@code c} is in; null: the theme's. */
    public static Color of(Component c) {
        JRootPane root = SwingUtilities.getRootPane(c);
        return root == null ? null : (Color) root.getClientProperty(TINT);
    }

    /** Of the activity bar: a little darker than the title bar in the dark theme, a little paler in the light one. */
    static Color bar(Color c, boolean dark) {
        return Colors.mix(fit(c, dark), dark ? Color.BLACK : Color.WHITE, 0.75);
    }

    /** {@code c} so dark, or so pale, that the text of the theme is readable on it (WCAG AA). */
    static Color fit(Color c, boolean dark) {
        Color out = dark ? c : Colors.mix(c, Color.WHITE, 0.35);
        for (int i = 0; i < 40 && contrast(out, text(dark)) < (dark ? 6 : 8); i++) {
            out = Colors.mix(out, dark ? Color.BLACK : Color.WHITE, 0.9);
        }
        return out;
    }

    /** {@code c} as a mark on a background: as far from it as a mark has to be (WCAG, 3:1). */
    public static Color mark(Color c, Color back) {
        Color out = c;
        Color away = luminance(back) < 0.18 ? Color.WHITE : Color.BLACK;
        for (int i = 0; i < 40 && contrast(out, back) < 3; i++) {
            out = Colors.mix(out, away, 0.9);
        }
        return out;
    }

    static double contrast(Color a, Color b) {
        double x = luminance(a) + 0.05;
        double y = luminance(b) + 0.05;
        return Math.max(x, y) / Math.min(x, y);
    }

    private static double luminance(Color c) {
        double[] f = {0.2126, 0.7152, 0.0722};
        int[] v = {c.getRed(), c.getGreen(), c.getBlue()};
        double sum = 0;
        for (int i = 0; i < 3; i++) {
            double s = v[i] / 255.0;
            sum += f[i] * (s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4));
        }
        return sum;
    }

    // ---- which color ---------------------------------------------------------------------------------------

    /** null: none. */
    private static Color color(ProjectScope scope) {
        if (scope == ProjectScope.MAIN && !Settings.prefs().getBoolean(MAIN, true)) {
            return null;
        }
        String own = chosen(scope);
        if (own != null) {
            return NONE.equals(own) ? null : Color.decode(own);
        }
        return unchosen(scope);
    }

    /** The color of a window without a chosen one. */
    static Color unchosen(ProjectScope scope) {
        String folder = folder(scope.mainProject());
        return automatic() && !folder.isEmpty() ? Color.decode(automatic(new File(folder).getName())) : null;
    }

    /** Windows without a chosen color have one, too. */
    static boolean automatic() {
        return "auto".equals(Settings.prefs().get(KEY, "auto"));
    }

    /** One of the offered colors, always the same for a name. */
    static String automatic(String name) {
        return THEMES.values().toArray(new String[0])[Math.floorMod(name.hashCode() * 31 + name.length(), THEMES.size())];
    }

    private static String folder(Project p) {
        File f = p == null ? null : FileUtil.toFile(p.getProjectDirectory());
        return f == null ? "" : f.getPath();
    }

    /** Chosen for this window: "#RRGGBB", {@link #NONE}, null: nothing chosen. */
    public static String chosen(ProjectScope scope) {
        Map<String, String> all = parse(Settings.prefs().get(CHOSEN, ""));
        String own = all.get(folder(scope.mainProject()));
        for (Project p : scope.projects()) { // the window keeps its color while a project is added
            own = own != null ? own : all.get(folder(p));
        }
        return own;
    }

    /** {@code color}: "#RRGGBB", {@link #NONE}, null: as the option says. */
    public static void choose(ProjectScope scope, String color) {
        Map<String, String> all = parse(Settings.prefs().get(CHOSEN, ""));
        for (Project p : scope.projects()) {
            all.remove(folder(p));
        }
        String key = folder(scope.mainProject());
        all.remove(key);
        if (color != null) {
            all.put(key, color);
        }
        StringBuilder sb = new StringBuilder();
        all.forEach((f, c) -> sb.append(sb.length() == 0 ? "" : "|").append(f).append('|').append(c));
        if (sb.length() == 0) {
            Settings.prefs().remove(CHOSEN);
        } else {
            Settings.prefs().put(CHOSEN, sb.toString());
        }
    }

    static Map<String, String> parse(String s) {
        Map<String, String> out = new LinkedHashMap<>();
        String[] f = s.split("\\|", -1);
        for (int i = 0; i + 1 < f.length; i += 2) {
            if (f[i + 1].equals(NONE) || f[i + 1].matches("#[0-9a-fA-F]{6}")) {
                out.put(f[i], f[i + 1]);
            }
        }
        return out;
    }
}
