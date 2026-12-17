package io.github.chris2011.netbeans.plugins.vscodelook.menu;

import io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;

import java.awt.Component;
import java.awt.Frame;
import java.awt.event.ContainerAdapter;
import java.awt.event.ContainerEvent;
import java.util.prefs.PreferenceChangeListener;
import javax.swing.JFrame;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.SwingUtilities;
import javax.swing.event.MenuEvent;
import javax.swing.event.MenuListener;
import org.openide.windows.WindowManager;

/**
 * VS Code's compact menu (SPEC.md 2b): one ☰ button at the left of the title bar that holds all menus.
 * Registered in the Menu folder of the layer. With the option on (default) the normal menus are hidden;
 * while the button is open it shows the menu bar's own (hidden) menus and puts them back when it closes.
 * A second MenuBar over the Menu folder must not be built: the layer's {@code .instance} components (this button,
 * the search box) are shared and would move into it, out of the title bar.
 */
public final class BurgerMenu extends JMenu {

    /** A window of its own (project window): menus made from the layer ({@link LayerMenus}), nothing borrowed. */
    private final boolean own;
    private final LayerMenus.OwnActions override;

    public BurgerMenu() {
        this(false, null);
    }

    /** The burger of a project window, with menus of its own; {@code override} gives the window's own actions. */
    public static BurgerMenu ofOwnMenus(LayerMenus.OwnActions override) {
        return new BurgerMenu(true, override);
    }

    private BurgerMenu(boolean own, LayerMenus.OwnActions override) {
        this.own = own;
        this.override = override;
        setIcon(ActivityIcons.text("menu", 20));
        setToolTipText("Application Menu");
        setVisible(Settings.burgerMenu());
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

    /** Menus borrowed from the menu bar while this button is open. */
    private final java.util.List<JMenu> borrowed = new java.util.ArrayList<>();

    /** The menu bar whose menus this button shows: the main window's, else the bar it sits in (tests). */
    private JMenuBar source() {
        JMenuBar main = Mode.mainMenuBar();
        return main != null ? main : getParent() instanceof JMenuBar ? (JMenuBar) getParent() : null;
    }

    /** Moves the menu bar's menus (NetBeans' lazy menus) into this button. */
    public void fill() {
        if (own) {
            removeAll();
            LayerMenus.create(override).forEach(this::add);
            return;
        }
        restore();
        JMenuBar bar = source();
        if (bar == null) {
            return;
        }
        for (Component c : bar.getComponents()) {
            if (c instanceof JMenu && !(c instanceof BurgerMenu)) {
                borrowed.add((JMenu) c);
            }
        }
        for (JMenu m : borrowed) {
            bar.remove(m);
            m.setVisible(true);
            add(m);
        }
    }

    /** Puts the borrowed menus back behind this button, hidden again by the compact mode. */
    public void restore() {
        if (borrowed.isEmpty()) {
            return;
        }
        removeAll();
        JMenuBar bar = source();
        if (bar != null) {
            boolean rebuilt = java.util.Arrays.stream(bar.getComponents())
                    .anyMatch(c -> c instanceof JMenu && !(c instanceof BurgerMenu)); // the Menu folder changed meanwhile
            if (!rebuilt) {
                int at = 0; // behind the bar's own burger
                for (int i = 0; i < bar.getComponentCount(); i++) {
                    if (bar.getComponent(i) instanceof BurgerMenu) {
                        at = i + 1;
                    }
                }
                for (JMenu m : borrowed) {
                    m.setVisible(!Settings.burgerMenu());
                    bar.add(m, at++);
                }
                bar.revalidate();
            }
        }
        borrowed.clear();
    }

    int borrowedCount() {
        return borrowed.size();
    }

    // ---- switching between the compact menu and the normal menu bar ---------------------------------

    private static final ContainerAdapter REAPPLY = new ContainerAdapter() {
        @Override
        public void componentAdded(ContainerEvent e) {
            SwingUtilities.invokeLater(Mode::apply); // the menu bar rebuilds itself when the Menu folder changes
        }
    };
    private static final PreferenceChangeListener PREF = e -> {
        if (Settings.BURGER_MENU.equals(e.getKey())) {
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
                apply(bar, false);
            }
        }

        static void apply() {
            JMenuBar bar = mainMenuBar();
            if (bar != null) {
                apply(bar, Settings.burgerMenu());
            }
        }

        /** Burger visible and normal menus hidden, or the other way round. */
        /** Client property: the original shape of a spacer shrunk by the compact menu. */
        private static final String SHAPE = "vscodelook.spacerShape";

        static void apply(JMenuBar bar, boolean burger) {
            for (Component c : bar.getComponents()) {
                if (c instanceof BurgerMenu) {
                    c.setVisible(burger);
                } else if (c instanceof JMenu) {
                    c.setVisible(!burger);
                } else if (c instanceof javax.swing.Box.Filler) {
                    // NetBeans' Menu/Spacer (glue before the quick search): next to the burger it is just a gap.
                    // FlatLaf's menu bar layout sizes glue even when hidden: shrink it to nothing, restore its shape after
                    javax.swing.Box.Filler f = (javax.swing.Box.Filler) c;
                    java.awt.Dimension[] shape = (java.awt.Dimension[]) f.getClientProperty(SHAPE);
                    if (burger && shape == null) {
                        f.putClientProperty(SHAPE, new java.awt.Dimension[] {f.getMinimumSize(), f.getPreferredSize(),
                                f.getMaximumSize()});
                        java.awt.Dimension none = new java.awt.Dimension(0, 0);
                        f.changeShape(none, none, none);
                    } else if (!burger && shape != null) {
                        f.changeShape(shape[0], shape[1], shape[2]);
                        f.putClientProperty(SHAPE, null);
                    }
                    c.setVisible(!burger);
                }
            }
            bar.revalidate();
            bar.repaint();
        }

        public static JMenuBar mainMenuBar() {
            Frame f = WindowManager.getDefault().getMainWindow();
            return f instanceof JFrame ? ((JFrame) f).getJMenuBar() : null;
        }
    }
}
