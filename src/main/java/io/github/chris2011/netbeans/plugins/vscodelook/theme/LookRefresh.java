package io.github.chris2011.netbeans.plugins.vscodelook.theme;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.ui.FlatTreeUI;
import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.SectionLayout;
import io.github.chris2011.netbeans.plugins.vscodelook.viewmode.CompactMode;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.border.LineBorder;
import javax.swing.plaf.UIResource;
import javax.swing.text.JTextComponent;
import javax.swing.table.TableColumn;
import org.netbeans.swing.tabcontrol.TabDisplayer;
import org.netbeans.swing.tabcontrol.TabbedContainer;
import org.openide.explorer.view.TreeView;
import org.openide.windows.TopComponent;

/**
 * Shows another look and feel or font in all windows without a restart. Like {@link SwingUtilities#updateComponentTreeUI},
 * but NetBeans' editors keep their UI (a new one has no line numbers; their colors and fonts are settings they listen to),
 * trees keep theirs, too, and what has no border does not get one.
 */
public final class LookRefresh {

    private static final String AGAIN = "vscodelook.lookChanged";
    /** Borders and colors of the look and feel before, with their keys: some components have them set for good. */
    private static final Map<Object, String> BEFORE = new IdentityHashMap<>();
    /** Colors of lines that are made of one of these, by their value. */
    private static final String[] LINES = {"Panel.background", "ToolBar.background", "EditorPane.background", "controlShadow",
        "Component.borderColor", "Separator.foreground"};
    private static final Map<Integer, String> LINES_BEFORE = new HashMap<>();
    /**
     * Colors of the theme before by their value, for backgrounds and for text: NetBeans copies some into colors of its own
     * (the GUI builder, its hints, Output), and only the value tells they were the theme's.
     */
    private static final Map<Integer, String> BACKGROUNDS_BEFORE = new HashMap<>();
    private static final Map<Integer, String> TEXTS_BEFORE = new HashMap<>();
    /** Which key a value stands for when several keys have it: the most common first. */
    private static final String[] BACKGROUNDS = {"Panel.background", "control", "List.background", "Tree.background",
        "TextField.background", "EditorPane.background", "TextArea.background", "Table.background", "Viewport.background",
        "ScrollPane.background", "ToolBar.background", "window", "Label.background", "nb.output.background"};
    private static final String[] TEXTS = {"Label.foreground", "Panel.foreground", "textText", "controlText", "List.foreground",
        "Tree.foreground", "TextField.foreground", "EditorPane.foreground", "Label.disabledForeground", "textInactiveText",
        "nb.output.foreground"};
    /** A size or font as it is without zoom, and what it was made then: {@link Sized}. */
    private static final String SIZES = "vscodelook.sizes";

    private static final class Sized {
        Object normal;
        Object set;
    }

    private LookRefresh() {
    }

    /** Sets colors from the theme now and whenever it changes. */
    public static void with(JComponent c, Runnable colors) {
        c.putClientProperty(AGAIN, colors);
        colors.run();
    }

    private static List<String> keys() {
        List<String> keys = new ArrayList<>();
        for (Object key : new ArrayList<>(UIManager.getDefaults().keySet())) {
            if (key instanceof String && ((String) key).matches("control.*|.*([bB]order|[cC]olor|ground)(\\..*)?")) {
                keys.add((String) key);
            }
        }
        return keys;
    }

    /** Before another look and feel: what components may have kept of this one. */
    static void remember() {
        BEFORE.clear();
        LINES_BEFORE.clear();
        BACKGROUNDS_BEFORE.clear();
        TEXTS_BEFORE.clear();
        byValue(BACKGROUNDS, ".background", BACKGROUNDS_BEFORE);
        byValue(TEXTS, ".foreground", TEXTS_BEFORE);
        for (String key : keys()) {
            Object value = UIManager.get(key);
            if (value instanceof Border || value instanceof Color) {
                BEFORE.putIfAbsent(value, key);
            }
        }
        for (String key : LINES) {
            Color c = UIManager.getColor(key);
            if (c != null) {
                LINES_BEFORE.putIfAbsent(c.getRGB(), key);
            }
        }
    }

    private static void byValue(String[] first, String suffix, Map<Integer, String> out) {
        List<String> keys = new ArrayList<>(List.of(first));
        keys().stream().filter(k -> k.endsWith(suffix)).sorted().forEach(keys::add);
        for (String key : keys) {
            Color c = UIManager.getColor(key);
            if (c != null) {
                out.putIfAbsent(c.getRGB(), key);
            }
        }
    }

    /** The color of the new theme for a color a component has of its own; null: it is not one of the theme before. */
    static Color renew(Color c, boolean background) {
        String key = BEFORE.get(c);
        if (key == null && !(c instanceof UIResource)) {
            key = (background ? BACKGROUNDS_BEFORE : TEXTS_BEFORE).get(c.getRGB());
        }
        Color now = key == null ? null : UIManager.getColor(key);
        return now == null || now.getRGB() == c.getRGB() ? null : now;
    }

    /** Values of the look and feel before that NetBeans put over it once, at its start: the new one has its own. */
    private static void forgetOld() {
        for (String key : BEFORE.isEmpty() ? List.<String>of() : keys()) {
            Object now = UIManager.get(key);
            Object own = UIManager.getLookAndFeelDefaults().get(key);
            if (BEFORE.containsKey(now) && own instanceof Color && own != now) {
                UIManager.put(key, null);
            }
        }
    }

    /**
     * Everything that is there. Call on the EDT, after the look and feel or its defaults changed. {@code from}, {@code to}:
     * the zoom before and now, for sizes and fonts components have of their own.
     */
    static void all(float from, float to) {
        forgetOld();
        LiveColors.install();
        RoundedPanes.install();
        CompactMode.again();
        List<Component> roots = new ArrayList<>();
        for (Window w : Window.getWindows()) {
            if (w.isDisplayable()) {
                roots.add(w);
            }
        }
        for (TopComponent tc : TopComponent.getRegistry().getOpened()) { // minimized or behind another one
            if (SwingUtilities.getWindowAncestor(tc) == null) {
                roots.add(tc);
            }
        }
        for (JComponent c : SectionLayout.contents()) { // of views not shown now
            if (SwingUtilities.getWindowAncestor(c) == null) {
                roots.add(c);
            }
        }
        roots.addAll(io.github.chris2011.netbeans.plugins.vscodelook.navigator.NavigatorView.hidden());
        roots.forEach(c -> update(c, from, to));
        RoundedPanes.decorateEditors();
        io.github.chris2011.netbeans.plugins.vscodelook.tabs.UnsavedTabs.cover();
        ActivityBar.sizeChanged();
        for (Component c : roots) {
            c.invalidate();
            c.validate();
            c.repaint();
        }
        BEFORE.clear();
        BACKGROUNDS_BEFORE.clear();
        TEXTS_BEFORE.clear();
    }

    /**
     * NetBeans' tree view lets go of the nodes it shows when it gets a new UI, and the container of windows takes them out and
     * puts them in again: both leave empty rows in the trees after the next garbage collection.
     */
    private static boolean keepsUI(JComponent j) {
        return j instanceof TabbedContainer || j instanceof TreeView;
    }

    /** One window after its own borders changed. */
    static void window(Component c) {
        update(c, 1, 1);
        c.invalidate();
        c.validate();
        c.repaint();
    }

    private static boolean isEditor(Component c) {
        return c instanceof JTextComponent && ((JTextComponent) c).getDocument() != null
                && ((JTextComponent) c).getDocument().getProperty("mimeType") != null;
    }

    /** The color of the new theme for one of the old; null: not one of the theme's. */
    private static Color renew(Color c) {
        String key = BEFORE.containsKey(c) ? BEFORE.get(c) : LINES_BEFORE.get(c.getRGB());
        return key == null ? null : UIManager.getColor(key);
    }

    private static void lines(JComponent j) {
        Border b = j.getBorder();
        Object same = b == null || !BEFORE.containsKey(b) ? null : UIManager.get(BEFORE.get(b));
        if (same instanceof Border) {
            j.setBorder((Border) same);
        } else if (b != null && b.getClass() == LineBorder.class && !BEFORE.isEmpty()) {
            Color c = renew(((LineBorder) b).getLineColor());
            if (c != null) {
                j.setBorder(new LineBorder(c, ((LineBorder) b).getThickness(), ((LineBorder) b).getRoundedCorners()));
            }
        }
    }

    /** What a component got at 100 % or another zoom, for the zoom now: always from the normal size, so nothing drifts. */
    private static <T> T zoomed(JComponent j, String what, T now, java.util.function.BiFunction<T, Float, T> scale, float from, float to) {
        @SuppressWarnings("unchecked")
        Map<String, Sized> all = (Map<String, Sized>) j.getClientProperty(SIZES);
        if (all == null) {
            all = new HashMap<>();
            j.putClientProperty(SIZES, all);
        }
        Sized s = all.computeIfAbsent(what, k -> new Sized());
        if (s.set == null || !s.set.equals(now)) { // set by its owner, at the zoom before
            s.normal = scale.apply(now, 1 / from);
        }
        @SuppressWarnings("unchecked")
        T next = scale.apply((T) s.normal, to);
        s.set = next;
        return next;
    }

    private static java.awt.Dimension scale(java.awt.Dimension d, float by) {
        return new java.awt.Dimension(d.width > 2000 ? d.width : Math.round(d.width * by), d.height > 2000 ? d.height : Math.round(d.height * by));
    }

    private static void sizes(JComponent j, java.awt.Font before, float from, float to) {
        java.awt.Font f = j.getFont();
        if (j.isFontSet() && f == before && f != null && !(f instanceof UIResource)) {
            j.setFont(zoomed(j, "font", f, (x, by) -> x.deriveFont(x.getSize2D() * by), from, to));
        }
        if (j instanceof AbstractButton || j instanceof JLabel) {
            if (j.isPreferredSizeSet()) {
                j.setPreferredSize(zoomed(j, "preferred", j.getPreferredSize(), LookRefresh::scale, from, to));
            }
            if (j.isMinimumSizeSet()) {
                j.setMinimumSize(zoomed(j, "minimum", j.getMinimumSize(), LookRefresh::scale, from, to));
            }
            if (j.isMaximumSizeSet()) {
                j.setMaximumSize(zoomed(j, "maximum", j.getMaximumSize(), LookRefresh::scale, from, to));
            }
        }
        if (j instanceof JTable && ((JTable) j).getTableHeader() == null && ((JTable) j).getRowCount() > 0) {
            tabs((JTable) j, to / from);
        }
    }

    /**
     * NetBeans' editor puts its own mouse wheel listener before the one of the UI, and with each new UI once more: an open
     * file scrolled twice as far after another theme, then three times. Each listener stays once.
     */
    static void wheelOnce(JScrollPane pane) {
        java.util.Set<java.awt.event.MouseWheelListener> seen = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        for (java.awt.event.MouseWheelListener l : pane.getMouseWheelListeners()) {
            if (!seen.add(l)) {
                pane.removeMouseWheelListener(l); // one of them
            }
        }
    }

    private static void update(Component c, float from, float to) {
        if (isEditor(c)) {
            return;
        }
        if (c instanceof JComponent) {
            JComponent j = (JComponent) c;
            boolean plain = j.getBorder() == null;
            java.awt.Font font = j.isFontSet() ? j.getFont() : null;
            if (j instanceof JTree) {
                updateTree((JTree) j, from, to);
            } else if (!keepsUI(j)) {
                Component[] old = j instanceof TabDisplayer ? j.getComponents() : new Component[0];
                j.updateUI();
                if (j instanceof JScrollPane) {
                    wheelOnce((JScrollPane) j);
                }
                if (j.getComponentCount() > old.length) { // its new UI has added buttons, the old one left its own
                    for (Component c1 : old) {
                        j.remove(c1);
                    }
                }
            }
            if (plain && j.getBorder() instanceof UIResource) {
                j.setBorder(null);
            }
            lines(j);
            if (from != to) {
                sizes(j, font, from, to);
            }
            Color bg = j.isBackgroundSet() && j.getBackground() != null ? renew(j.getBackground(), true) : null;
            if (bg != null) {
                j.setBackground(bg);
            }
            Color fg = j.isForegroundSet() && j.getForeground() != null ? renew(j.getForeground(), false) : null;
            if (fg != null) {
                j.setForeground(fg);
            }
            if (j.getComponentPopupMenu() != null) {
                update(j.getComponentPopupMenu(), from, to);
            }
        }
        if (c instanceof JMenu) {
            update(((JMenu) c).getPopupMenu(), from, to);
        } else if (c instanceof Container) {
            for (Component child : ((Container) c).getComponents()) {
                update(child, from, to);
            }
        }
        Object again = c instanceof JComponent ? ((JComponent) c).getClientProperty(AGAIN) : null;
        if (again instanceof Runnable) {
            ((Runnable) again).run();
        }
    }

    /** NetBeans' editor tabs: a table whose columns are as wide as their text. */
    private static void tabs(JTable table, float by) {
        for (int i = 0; i < table.getColumnCount(); i++) {
            TableColumn c = table.getColumnModel().getColumn(i);
            int width = Math.round(c.getPreferredWidth() * by);
            if (by > 1) {
                c.setMaxWidth(width);
                c.setMinWidth(width);
            } else {
                c.setMinWidth(width);
                c.setMaxWidth(width);
            }
            c.setPreferredWidth(width);
        }
        Component cell = table.prepareRenderer(table.getCellRenderer(0, 0), 0, 0);
        if (cell != null) { // measures the tabs opened from now on
            SwingUtilities.updateComponentTreeUI(cell);
        }
    }

    /** Of FlatLaf's tree: taken from the theme each time it is set. */
    private static final String TREE = "selectionBackground: $Tree.selectionBackground; selectionForeground: $Tree.selectionForeground; "
            + "selectionInactiveBackground: $Tree.selectionInactiveBackground; "
            + "selectionInactiveForeground: $Tree.selectionInactiveForeground";

    /**
     * A tree keeps its UI: NetBeans holds the nodes of a tree only weakly, with a new UI rows can be gone. Colors, icons and
     * font are set instead.
     */
    private static void updateTree(JTree tree, float from, float to) {
        if (!(tree.getUI() instanceof FlatTreeUI)) {
            tree.updateUI();
            return;
        }
        FlatTreeUI ui = (FlatTreeUI) tree.getUI();
        if (tree.isBackgroundSet() && tree.getBackground() instanceof UIResource) {
            tree.setBackground(UIManager.getColor("Tree.background"));
        }
        if (tree.isForegroundSet() && tree.getForeground() instanceof UIResource) {
            tree.setForeground(UIManager.getColor("Tree.foreground"));
        }
        ui.setExpandedIcon(UIManager.getIcon("Tree.expandedIcon"));
        ui.setCollapsedIcon(UIManager.getIcon("Tree.collapsedIcon"));
        tree.putClientProperty(FlatClientProperties.STYLE, null);
        tree.putClientProperty(FlatClientProperties.STYLE, TREE);
        if (tree.getCellRenderer() instanceof JComponent) {
            SwingUtilities.updateComponentTreeUI((JComponent) tree.getCellRenderer());
        }
        if (from != to) {
            int row = tree.getRowHeight();
            if (tree.getFont() instanceof UIResource) {
                tree.setFont(UIManager.getFont("Tree.font"));
            }
            if (row > 0 && tree.getRowHeight() == row) { // not by itself with the font
                tree.setRowHeight(zoomed(tree, "row", row, (x, by) -> Math.round(x * by), from, to));
            }
        }
    }
}
