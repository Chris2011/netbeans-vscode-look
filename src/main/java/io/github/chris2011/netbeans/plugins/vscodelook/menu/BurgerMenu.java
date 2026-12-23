package io.github.chris2011.netbeans.plugins.vscodelook.menu;

import io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteSearchBox;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.Zoom;

import java.awt.Component;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.Window;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.ContainerAdapter;
import java.awt.event.ContainerEvent;
import java.util.prefs.PreferenceChangeListener;
import javax.swing.Box;
import javax.swing.JFrame;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.SwingUtilities;
import javax.swing.event.MenuEvent;
import javax.swing.event.MenuListener;
import org.openide.windows.WindowManager;

/**
 * The button of the title bar for the menus that are not in it (SPEC.md 2b): all of them behind ☰ (VS Code's compact
 * menu, the default), or those that do not fit beside the search box behind …; see {@link #arrange}. Registered in the
 * Menu folder of the layer; a project window has one of its own. While it is open it shows the bar's own (hidden) menus
 * and puts them back when it closes. A second MenuBar over the Menu folder must not be built: the layer's
 * {@code .instance} components (this button, the search box) are shared and would move into it, out of the title bar.
 */
public final class BurgerMenu extends JMenu {

    public BurgerMenu() {
        look(false);
        addMenuListener(new MenuListener() {
            @Override
            public void menuSelected(MenuEvent e) {
                fill();
            }

            @Override
            public void menuDeselected(MenuEvent e) {
                SwingUtilities.invokeLater(BurgerMenu.this::restore); // after a chosen item has run
            }

            @Override
            public void menuCanceled(MenuEvent e) {
                SwingUtilities.invokeLater(BurgerMenu.this::restore);
            }
        });
    }

    private void look(boolean more) {
        setIcon(ActivityIcons.text(more ? "more" : "menu", 20));
        setToolTipText(more ? "More Menus" : "Application Menu");
        getAccessibleContext().setAccessibleName(getToolTipText());
    }

    /** Menus borrowed from the menu bar while this button is open. */
    private final java.util.List<JMenu> borrowed = new java.util.ArrayList<>();

    private JMenuBar bar() {
        return getParent() instanceof JMenuBar ? (JMenuBar) getParent() : null;
    }

    /** Moves the menu bar's hidden menus into this button. */
    public void fill() {
        restore();
        JMenuBar bar = bar();
        if (bar == null) {
            return;
        }
        for (JMenu m : menus(bar)) {
            if (!m.isVisible()) {
                borrowed.add(m);
            }
        }
        for (JMenu m : borrowed) {
            bar.remove(m);
            m.setVisible(true);
            add(m);
        }
    }

    /** Puts the borrowed menus back behind this button, hidden again. */
    public void restore() {
        if (borrowed.isEmpty()) {
            return;
        }
        removeAll();
        JMenuBar bar = bar();
        java.util.List<JMenu> back = new java.util.ArrayList<>(borrowed);
        borrowed.clear();
        if (bar != null) {
            java.util.Set<String> there = new java.util.HashSet<>();
            menus(bar).forEach(m -> there.add(m.getText()));
            if (back.stream().noneMatch(m -> there.contains(m.getText()))) { // else the Menu folder changed meanwhile
                int at = bar.getComponentIndex(this) + 1;
                for (JMenu m : back) {
                    m.setVisible(false);
                    bar.add(m, at++);
                }
            }
            arrange(bar);
        }
    }

    int borrowedCount() {
        return borrowed.size();
    }

    // ---- which menus the bar shows ------------------------------------------------------------------------

    /** Client property: the original shape of a spacer shrunk by {@link #arrange}. */
    private static final String SHAPE = "vscodelook.spacerShape";

    private static java.util.List<JMenu> menus(JMenuBar bar) {
        java.util.List<JMenu> out = new java.util.ArrayList<>();
        for (Component c : bar.getComponents()) {
            if (c instanceof JMenu && !(c instanceof BurgerMenu)) {
                out.add((JMenu) c);
            }
        }
        return out;
    }

    /** Shows the menus of a title bar as the option says. */
    public static void arrange(JMenuBar bar) {
        arrange(bar, Settings.menu());
    }

    static void arrange(JMenuBar bar, String style) {
        BurgerMenu button = null;
        for (Component c : bar.getComponents()) {
            if (c instanceof BurgerMenu) {
                button = (BurgerMenu) c;
            } else if (c instanceof PaletteSearchBox) {
                c.removeComponentListener(RESIZED);
                c.addComponentListener(RESIZED);
            } else if (c instanceof Box.Filler) {
                space((Box.Filler) c, Settings.MENU_FULL.equals(style));
            }
        }
        if (button == null || !button.borrowed.isEmpty()) {
            return; // open: again when it closes
        }
        java.util.List<JMenu> menus = menus(bar);
        int shown = Settings.MENU_FULL.equals(style) ? menus.size()
                : Settings.MENU_OVERFLOW.equals(style) ? fitting(bar, button, menus) : 0;
        for (int i = 0; i < menus.size(); i++) {
            menus.get(i).setVisible(i < shown);
        }
        boolean needed = shown < menus.size() || Settings.MENU_BURGER.equals(style);
        button.setVisible(needed);
        if (needed) {
            button.look(shown > 0);
        }
        if (shown < menus.size()) { // between the last shown and the first hidden one
            int at = bar.getComponentIndex(button);
            int first = bar.getComponentIndex(menus.get(shown));
            if (shown == 0 ? at > first : at != first - 1) {
                bar.remove(button);
                bar.add(button, bar.getComponentIndex(menus.get(shown)));
            }
        }
        bar.revalidate();
        bar.repaint();
    }

    /**
     * How many menus fit, with the button for the others, at the left of the search box: it keeps its width and the middle
     * of the window, or as near to it as what is at its right allows.
     */
    private static int fitting(JMenuBar bar, BurgerMenu button, java.util.List<JMenu> menus) {
        int used = bar.getInsets().left;
        int right = bar.getInsets().right;
        boolean box = false;
        for (Component c : bar.getComponents()) {
            if (c instanceof PaletteSearchBox) {
                box = true;
            } else if (c.isVisible() && !(c instanceof JMenu) && !(c instanceof Box.Filler)) { // also of other plugins
                int width = c.getPreferredSize().width;
                used += box ? 0 : width;
                right += box ? width : 0;
            }
        }
        int end = bar.getWidth() - right;
        if (box) {
            Window window = SwingUtilities.getWindowAncestor(bar);
            int middle = window == null ? bar.getWidth() / 2
                    : SwingUtilities.convertPoint(window, window.getWidth() / 2, 0, bar).x;
            int width = PaletteSearchBox.boxWidth();
            end = Math.min(end - width, middle - width / 2) - Zoom.scale(8);
        }
        int all = used;
        for (JMenu m : menus) {
            all += m.getPreferredSize().width;
        }
        if (all <= end) {
            return menus.size();
        }
        used += button.getPreferredSize().width;
        int n = 0;
        while (n < menus.size() && (used += menus.get(n).getPreferredSize().width) <= end) {
            n++;
        }
        return n;
    }

    /**
     * NetBeans' Menu/Spacer (glue before the quick search) is there for all menus only. FlatLaf's menu bar layout sizes
     * glue even when hidden: shrunk to nothing, its shape restored after.
     */
    private static void space(Box.Filler f, boolean wanted) {
        Dimension[] shape = (Dimension[]) f.getClientProperty(SHAPE);
        if (!wanted && shape == null) {
            f.putClientProperty(SHAPE, new Dimension[] {f.getMinimumSize(), f.getPreferredSize(), f.getMaximumSize()});
            Dimension none = new Dimension(0, 0);
            f.changeShape(none, none, none);
        } else if (wanted && shape != null) {
            f.changeShape(shape[0], shape[1], shape[2]);
            f.putClientProperty(SHAPE, null);
        }
        f.setVisible(wanted);
    }

    /** On the search box, which has the free width: the window or something beside the menus has another width. */
    private static final ComponentAdapter RESIZED = new ComponentAdapter() {
        @Override
        public void componentResized(ComponentEvent e) {
            if (e.getComponent().getParent() instanceof JMenuBar) {
                arrange((JMenuBar) e.getComponent().getParent());
            }
        }
    };

    private static final ContainerAdapter REAPPLY = new ContainerAdapter() {
        @Override
        public void componentAdded(ContainerEvent e) {
            SwingUtilities.invokeLater(Mode::apply); // the menu bar rebuilds itself when the Menu folder changes
        }
    };
    private static final PreferenceChangeListener PREF = e -> {
        if (Settings.MENU.equals(e.getKey())) {
            SwingUtilities.invokeLater(Mode::apply);
        }
    };

    /** Applies the option to the main window's menu bar and keeps it applied. */
    public static final class Mode {
        /** Preferences.removePreferenceChangeListener throws for a listener that is not registered. */
        private static boolean listening;

        private Mode() {
        }

        public static void install() {
            JMenuBar bar = mainMenuBar();
            if (bar != null) {
                bar.removeContainerListener(REAPPLY);
                bar.addContainerListener(REAPPLY);
            }
            if (!listening) {
                Settings.prefs().addPreferenceChangeListener(PREF);
                listening = true;
            }
            apply();
        }

        public static void uninstall() {
            JMenuBar bar = mainMenuBar();
            if (listening) {
                Settings.prefs().removePreferenceChangeListener(PREF);
                listening = false;
            }
            if (bar != null) {
                bar.removeContainerListener(REAPPLY);
                arrange(bar, Settings.MENU_FULL);
                for (Component c : bar.getComponents()) {
                    c.removeComponentListener(RESIZED);
                }
            }
        }

        static void apply() {
            JMenuBar bar = mainMenuBar();
            if (bar != null) {
                arrange(bar);
            }
        }

        public static JMenuBar mainMenuBar() {
            Frame f = WindowManager.getDefault().getMainWindow();
            return f instanceof JFrame ? ((JFrame) f).getJMenuBar() : null;
        }
    }
}
