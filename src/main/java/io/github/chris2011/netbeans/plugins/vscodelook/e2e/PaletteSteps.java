package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.palette.providers.ViewProvider;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.providers.FileProvider;
import io.github.chris2011.netbeans.plugins.vscodelook.menu.BurgerMenu;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.Palette;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteItem;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteKeys;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteSearchBox;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.awt.Component;
import java.util.Arrays;
import java.util.List;
import org.openide.filesystems.FileUtil;

/** E2E: command palette, providers, icons and toggles, compact menu. */
public final class PaletteSteps extends E2ESupport {

    public Boolean paletteEntry() throws Exception {
        // the menu bar builds itself asynchronously from the Menu folder (and again when it changes)
        waitFor(() -> {
            javax.swing.JMenuBar bar = BurgerMenu.Mode.mainMenuBar();
            return bar != null && java.util.Arrays.stream(bar.getComponents()).anyMatch(c -> c instanceof PaletteSearchBox && c.isShowing());
        });
        return onEdt(() -> {
            javax.swing.JMenuBar bar = ((javax.swing.JFrame) org.openide.windows.WindowManager.getDefault().getMainWindow()).getJMenuBar();
            boolean box = bar != null && java.util.Arrays.stream(bar.getComponents()).anyMatch(c -> c instanceof PaletteSearchBox && c.isShowing());
            // VS Code: the command center sits in the middle of the window
            PaletteSearchBox sb = (PaletteSearchBox) java.util.Arrays.stream(bar.getComponents())
                    .filter(c -> c instanceof PaletteSearchBox).findFirst().orElse(null);
            java.awt.Window window = org.openide.windows.WindowManager.getDefault().getMainWindow();
            java.awt.Rectangle r = sb == null ? null : javax.swing.SwingUtilities.convertRectangle(sb, sb.box(), window);
            if (r == null || Math.abs(r.getCenterX() - window.getWidth() / 2.0) > 40) {
                throw new AssertionError("search box not centered: " + r + " in window width " + window.getWidth());
            }
            boolean quickSearchHidden = FileUtil.getConfigFile("Menu/org-netbeans-modules-quicksearch-QuickSearchAction.shadow") == null;
            if (!box || !quickSearchHidden || !PaletteKeys.isInstalled()) {
                throw new AssertionError("box=" + box + " quickSearchHidden=" + quickSearchHidden + " keys=" + PaletteKeys.isInstalled());
            }
            return true;
        });
    }

    public java.util.List<String> paletteRows() throws Exception {
        return onEdt(() -> {
            java.util.List<String> rows = new java.util.ArrayList<>();
            if (Palette.current() != null) {
                for (Object r : Palette.current().rows()) {
                    rows.add(r instanceof PaletteItem ? ((PaletteItem) r).label : "[" + r + "]");
                }
            }
            return rows;
        });
    }

    public boolean paletteFinds(Palette.Mode mode, String text, java.util.function.Predicate<String> row) throws Exception {
        onEdt(() -> {
            Palette.open(mode);
            Palette.current().field.setText(text);
            return null;
        });
        try {
            boolean found = waitFor(() -> {
                Palette p = Palette.current();
                return p != null && p.rows().stream().anyMatch(r -> r instanceof PaletteItem && row.test(((PaletteItem) r).label));
            });
            if (!found) {
                throw new AssertionError("rows for '" + text + "': " + paletteRows());
            }
            return true;
        } finally {
            onEdt(() -> {
                if (Palette.current() != null) {
                    Palette.current().close();
                }
                return null;
            });
        }
    }

    public Boolean paletteCommands() throws Exception {
        boolean commands = paletteFinds(Palette.Mode.COMMANDS, ">open project", l -> l.contains("Open Project"));
        boolean prefs = paletteFinds(Palette.Mode.COMMANDS, ">fonts colors", l -> l.startsWith("Preferences:") && l.contains("Fonts"));
        return commands && prefs;
    }

    public Boolean paletteFiles() throws Exception {
        return paletteFinds(Palette.Mode.FILES, "pom", "pom.xml"::equals);
    }

    /** Ctrl+P without a query: the open files, below them those closed last, nothing else. */
    public Boolean paletteOpenAndClosed() throws Exception {
        org.openide.windows.TopComponent[] tabs = new org.openide.windows.TopComponent[2];
        for (int i = 0; i < 2; i++) {
            ViewModeSteps.open(TabSteps.file(i == 0 ? "PaletteOpen.txt" : "PaletteClosed.txt", "text\n"));
            tabs[i] = onEdt(() -> org.openide.windows.TopComponent.getRegistry().getActivated());
        }
        onEdt(tabs[1]::close);
        onEdt(() -> {
            Palette.open(Palette.Mode.FILES);
            return null;
        });
        String rows = waitForValue(() -> String.valueOf(paletteRows()), r -> r.contains("PaletteOpen.txt") && r.contains("PaletteClosed.txt"));
        snapshot(onEdt(() -> javax.swing.SwingUtilities.getWindowAncestor(Palette.current().field)), "palette-files.png");
        onEdt(() -> {
            Palette.current().close();
            return tabs[0].close();
        });
        if (!rows.matches("\\[\\[Open Editors\\], .*PaletteOpen\\.txt.*\\[Recently Closed\\], PaletteClosed\\.txt.*") || rows.contains("Recently Used")) {
            throw new AssertionError(rows);
        }
        return true;
    }

    public Boolean paletteJava() throws Exception {
        if (System.getProperty(E2EScenario.PROP + ".projects") == null) {
            return null;
        }
        // the Java index of a freshly opened project needs a moment; the palette asks it on every keystroke
        long end = System.currentTimeMillis() + 120_000;
        AssertionError last = null;
        while (System.currentTimeMillis() < end) {
            try {
                return paletteFinds(Palette.Mode.EVERYWHERE, "#PaletteProbe", "PaletteProbe"::equals)
                        // the types themselves, not only the constructor among the symbols
                        && !new io.github.chris2011.netbeans.plugins.vscodelook.palette.JavaSymbols.Types()
                                .search("PaletteProbe", 5, () -> false).isEmpty();
            } catch (AssertionError ex) {
                last = ex;
                Thread.sleep(3000);
            }
        }
        throw last;
    }

    public Boolean burger() throws Exception {
        waitFor(() -> {
            javax.swing.JMenuBar bar = BurgerMenu.Mode.mainMenuBar();
            return bar != null && java.util.Arrays.stream(bar.getComponents()).anyMatch(c -> c instanceof BurgerMenu && c.isVisible());
        });
        boolean compact = onEdt(() -> {
            javax.swing.JMenuBar bar = BurgerMenu.Mode.mainMenuBar();
            BurgerMenu burger = null;
            int visibleMenus = 0;
            for (java.awt.Component c : bar.getComponents()) {
                if (c instanceof BurgerMenu) {
                    burger = (BurgerMenu) c;
                } else if (c instanceof javax.swing.JMenu && c.isVisible()) {
                    visibleMenus++;
                }
            }
            if (burger == null || !burger.isVisible() || visibleMenus > 0) {
                throw new AssertionError("burger=" + burger + " visible menus=" + visibleMenus);
            }
            int barSize = bar.getComponentCount();
            burger.fill();
            int held = burger.getMenuComponentCount();
            boolean boxStays = java.util.Arrays.stream(bar.getComponents()).anyMatch(c -> c instanceof PaletteSearchBox);
            burger.restore();
            if (held < 5 || !boxStays || bar.getComponentCount() != barSize || burger.getParent() != bar) {
                throw new AssertionError("burger holds " + held + " menus, search box stays=" + boxStays
                        + ", bar " + barSize + " -> " + bar.getComponentCount());
            }
            return true;
        });
        Settings.prefs().put(Settings.MENU, Settings.MENU_FULL);
        try {
            return compact && waitFor(() -> java.util.Arrays.stream(BurgerMenu.Mode.mainMenuBar().getComponents())
                    .filter(c -> c instanceof javax.swing.JMenu && !(c instanceof BurgerMenu)).allMatch(java.awt.Component::isVisible));
        } finally {
            Settings.prefs().remove(Settings.MENU);
        }
    }

    /** "File Edit ... | hidden ones", and how far the search box is from the middle of the window. */
    private static String menus() {
        javax.swing.JMenuBar bar = BurgerMenu.Mode.mainMenuBar();
        StringBuilder shown = new StringBuilder();
        StringBuilder hidden = new StringBuilder();
        String off = "";
        for (java.awt.Component c : bar.getComponents()) {
            if (c instanceof BurgerMenu) {
                shown.append(c.isVisible() ? "… " : "");
            } else if (c instanceof javax.swing.JMenu) {
                (c.isVisible() ? shown : hidden).append(((javax.swing.JMenu) c).getText()).append(' ');
            } else if (c instanceof PaletteSearchBox) {
                java.awt.Rectangle box = ((PaletteSearchBox) c).box();
                java.awt.Window w = javax.swing.SwingUtilities.getWindowAncestor(c);
                int middle = javax.swing.SwingUtilities.convertPoint(c, box.x + box.width / 2, 0, w).x;
                off = Math.abs(middle - w.getWidth() / 2) + " px, " + box.width + " wide";
            }
        }
        return shown + "| " + hidden + "| " + off;
    }

    /** As many menus as fit beside the search box, the others behind …; the box stays in the middle. */
    public Boolean menuOverflow() throws Exception {
        java.awt.Frame main = org.openide.windows.WindowManager.getDefault().getMainWindow();
        int state = onEdt(main::getExtendedState);
        java.awt.Rectangle bounds = onEdt(main::getBounds);
        Settings.prefs().put(Settings.MENU, Settings.MENU_OVERFLOW);
        try {
            onEdt(() -> {
                main.setExtendedState(java.awt.Frame.NORMAL);
                main.setSize(1500, 900);
                return null;
            });
            String wide = waitForValue(() -> onEdt(PaletteSteps::menus), t -> t.startsWith("File Edit") && t.contains("… |"));
            Thread.sleep(500);
            snapshot(main, "menu-overflow.png");
            java.util.List<String> behind = onEdt(() -> {
                BurgerMenu more = (BurgerMenu) java.util.Arrays.stream(BurgerMenu.Mode.mainMenuBar().getComponents())
                        .filter(c -> c instanceof BurgerMenu).findFirst().orElseThrow();
                more.doClick();
                return java.util.Arrays.stream(more.getMenuComponents()).map(c -> ((javax.swing.JMenu) c).getText())
                        .collect(java.util.stream.Collectors.toList());
            });
            Thread.sleep(500);
            java.awt.Window popup = onEdt(() -> javax.swing.SwingUtilities.getWindowAncestor((javax.swing.JPopupMenu) java.util.Arrays.stream(
                    javax.swing.MenuSelectionManager.defaultManager().getSelectedPath()).filter(javax.swing.JPopupMenu.class::isInstance)
                    .findFirst().orElseThrow()));
            snapshot(popup, "menu-overflow-open.png");
            onEdt(() -> {
                javax.swing.MenuSelectionManager.defaultManager().clearSelectedPath();
                return null;
            });
            String closed = waitForValue(() -> onEdt(PaletteSteps::menus), wide::equals);
            onEdt(() -> {
                main.setSize(1150, 900);
                return null;
            });
            String narrow = waitForValue(() -> onEdt(PaletteSteps::menus), t -> t.startsWith("File") && t.indexOf('…') < wide.indexOf('…')
                    && t.endsWith(wide.substring(wide.lastIndexOf(',')))); // after the layout
            Thread.sleep(500);
            snapshot(main, "menu-overflow-narrow.png");
            // narrow: the buttons at the right push the box out of the middle, but the menus do not make it smaller
            boolean middle = wide.matches("(?s).*\\| [0-2] px, .*") && narrow.endsWith(wide.substring(wide.lastIndexOf(',')));
            if (!wide.contains("… |") || behind.isEmpty() || !wide.contains("| " + String.join(" ", behind) + " |") || !closed.equals(wide)
                    || narrow.indexOf('…') >= wide.indexOf('…') || !middle) {
                throw new AssertionError("wide [" + wide + "], behind the button " + behind + ", closed [" + closed + "], narrow [" + narrow + "]");
            }
            return true;
        } finally {
            Settings.prefs().remove(Settings.MENU);
            onEdt(() -> {
                main.setBounds(bounds);
                main.setExtendedState(state);
                return null;
            });
        }
    }

    public Boolean paletteIcons() throws Exception {
        java.util.List<PaletteItem> files = new FileProvider().search("pom", 5, () -> false);
        if (files.isEmpty() || files.get(0).icon == null) {
            throw new AssertionError("no file icon for " + (files.isEmpty() ? "-" : files.get(0).label));
        }
        java.util.List<PaletteItem> views = new ViewProvider().search("", 50, () -> false);
        boolean viewIcons = views.stream().filter(v -> v.label.startsWith("View:")).allMatch(v -> v.icon != null);
        boolean toggles = views.stream().anyMatch(v -> v.toggle != null && v.toggle.states.size() == 4) // Ask, This, Add, New
                && views.stream().anyMatch(v -> v.toggle != null && v.toggle.states.size() == 2);
        return viewIcons && toggles;
    }

    /** Compact menu: the next visible item in the menu bar sits right after the burger (no wide gap). */
    public Boolean burgerGap() throws Exception {
        String report = waitForValue(() -> onEdt(() -> { // after the bar's layout (the option was just switched)
            javax.swing.JMenuBar bar = BurgerMenu.Mode.mainMenuBar();
            bar.validate();
            StringBuilder sb = new StringBuilder();
            int burgerEnd = -1;
            int next = -1;
            sb.append(bar.getLayout().getClass().getName()).append(" in ")
                    .append(bar.getParent() == null ? "-" : bar.getParent().getClass().getName()).append(": ");
            for (java.awt.Component c : bar.getComponents()) {
                if (!c.isVisible()) {
                    sb.append("(hidden ").append(c.getClass().getSimpleName()).append(' ').append(c.getWidth()).append(") ");
                    continue;
                }
                sb.append(c.getClass().getName()).append(' ').append(c.getX()).append('+').append(c.getWidth());
                if (c instanceof javax.swing.JComponent) {
                    sb.append(" insets ").append(((javax.swing.JComponent) c).getInsets());
                }
                sb.append("; ");
                if (c instanceof BurgerMenu) {
                    burgerEnd = c.getX() + c.getWidth();
                } else if (burgerEnd >= 0 && next < 0 && c.getWidth() > 0) {
                    next = c.getX();
                }
            }
            return (next < 0 || next - burgerEnd <= 12 ? "ok " : "gap ") + sb;
        }), r -> r.startsWith("ok"));
        if (!report.startsWith("ok")) {
            throw new AssertionError(report);
        }
        return true;
    }
}
