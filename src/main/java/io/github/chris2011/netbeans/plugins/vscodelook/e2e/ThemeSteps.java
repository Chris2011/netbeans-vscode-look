package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityTab;
import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.RoundedPanes;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.ThemeInstaller;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import javax.swing.UIManager;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;

/** E2E: activity bar present, theme files, dark/light theme, font size, rounded panes. */
public final class ThemeSteps extends E2ESupport {

    public Boolean barInstalled() throws Exception {
        return onEdt(() -> {
            ActivityBar bar = ActivityBar.installed();
            if (bar == null || !bar.isShowing() || bar.getWidth() != ActivityBar.itemSize()) {
                return false;
            }
            return tabs(bar) == ActivityBar.items().size() + ActivityBar.BOTTOM.size();
        });
    }

    public static int tabs(Container c) {
        int n = 0;
        for (Component child : c.getComponents()) {
            if (child instanceof ActivityTab) {
                n += child.getWidth() == ActivityBar.itemSize() && child.getHeight() == ActivityBar.itemSize() ? 1 : 0;
            } else if (child instanceof Container) {
                n += tabs((Container) child);
            }
        }
        return n;
    }

    public Boolean themeInstalled() throws IOException {
        for (String[] file : ThemeInstaller.FILES) {
            FileObject installed = FileUtil.getConfigFile(file[0]);
            try (InputStream bundled = ThemeInstaller.class.getResourceAsStream("/io/github/chris2011/netbeans/plugins/vscodelook/theme/" + file[0])) {
                if (installed == null || !Arrays.equals(installed.asBytes(), bundled.readAllBytes())) {
                    return false;
                }
            }
        }
        return true;
    }

    public Boolean lightThemeActive() {
        return !Colors.isDark()
                && new Color(0xFAFAFD).equals(UIManager.getColor("ActivityBar.background"))
                && new Color(0x0069CC).equals(UIManager.getColor("Button.default.background"));
    }

    /** FlatLaf.properties is read at startup, so this only holds on the start after the install. */
    public Boolean themeActive() {
        return new Color(0x181818).equals(UIManager.getColor("ActivityBar.background"));
    }

    public Boolean fontSize() {
        java.awt.Font f = UIManager.getFont("Label.font");
        if (f == null || f.getSize() < 14) {
            throw new AssertionError("Label.font=" + f);
        }
        return true;
    }

    public Boolean roundedPanes() throws Exception {
        return onEdt(() -> {
            int cards = 0;
            java.util.Deque<java.awt.Component> todo = new java.util.ArrayDeque<>();
            todo.add(org.openide.windows.WindowManager.getDefault().getMainWindow());
            while (!todo.isEmpty()) {
                java.awt.Component c = todo.poll();
                if (c instanceof javax.swing.JComponent && ((javax.swing.JComponent) c).getBorder() instanceof RoundedPanes.CardBorder) {
                    cards++;
                }
                if (c instanceof java.awt.Container) {
                    todo.addAll(java.util.Arrays.asList(((java.awt.Container) c).getComponents()));
                }
            }
            int editors = RoundedPanes.decorateEditors(true);
            if (cards == 0 || editors == 0) {
                StringBuilder chain = new StringBuilder();
                for (org.openide.windows.Mode m : org.openide.windows.WindowManager.getDefault().getModes()) {
                    if (org.openide.windows.WindowManager.getDefault().isEditorMode(m) && m.getTopComponents().length > 0) {
                        for (java.awt.Container p = m.getTopComponents()[0].getParent(); p != null && chain.length() < 900; p = p.getParent()) {
                            javax.swing.border.Border bd = p instanceof javax.swing.JComponent ? ((javax.swing.JComponent) p).getBorder() : null;
                            chain.append(p.getClass().getSimpleName()).append('[').append(bd == null ? "-" : bd.getClass().getSimpleName()).append("] ");
                        }
                        break;
                    }
                }
                javax.swing.border.Border nb = UIManager.getBorder("Nb.ScrollPane.border");
                throw new AssertionError("panes with the rounded card border: " + cards + ", editor containers: " + editors
                        + ", Nb.ScrollPane.border=" + (nb == null ? null : nb.getClass().getSimpleName()) + ", editor ancestors: " + chain);
            }
            return true;
        });
    }

    /** No title in the title bar; the search box names the IDE with its version. */
    public Boolean titleInSearchBox() throws Exception {
        String box = io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteSearchBox.title();
        boolean named = box.contains("NetBeans") && box.matches(".*\\d.*") && box.endsWith("Search");
        if (!named) {
            throw new AssertionError("search box text: " + box);
        }
        return waitFor(io.github.chris2011.netbeans.plugins.vscodelook.titlebar.WindowTitle::isHidden);
    }

    private static String use(String theme) throws Exception {
        onEdt(() -> {
            io.github.chris2011.netbeans.plugins.vscodelook.settings.SettingsRegistry.byKey(
                    io.github.chris2011.netbeans.plugins.vscodelook.theme.ColorThemes.KEY).set(theme); // as Apply in the options
            return null;
        });
        Thread.sleep(300);
        waitFor(() -> !io.github.chris2011.netbeans.plugins.vscodelook.theme.ThemeSwitch.busy());
        Thread.sleep(1500);
        return onEdt(() -> {
            Color panel = UIManager.getColor("Panel.background");
            ActivityBar bar = ActivityBar.installed();
            java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(bar.getWidth(), bar.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
            bar.paint(img.createGraphics());
            java.awt.Window main = org.openide.windows.WindowManager.getDefault().getMainWindow();
            javax.swing.JTree tree = find(main, javax.swing.JTree.class);
            return String.format("%s dark=%s panel=%06X bar=%06X tree=%s", UIManager.getLookAndFeel().getName(), Colors.isDark(), panel.getRGB() & 0xFFFFFF,
                    img.getRGB(2, bar.getHeight() / 2) & 0xFFFFFF, tree == null ? "none" : tree.getBackground().getRGB() == UIManager.getColor("Tree.background").getRGB());
        });
    }

    public Boolean themeForNextStart() throws Exception {
        return use("arc_theme_dark").startsWith("Arc Theme Dark ");
    }

    /** What {@link #themeForNextStart} chose in the start before; then VS Code's again, for the steps that follow. */
    public Boolean themeFromTheStart() throws Exception {
        String id = io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings.prefs().get(
                io.github.chris2011.netbeans.plugins.vscodelook.theme.ColorThemes.KEY, "");
        if (id.isEmpty()) {
            return null;
        }
        Thread.sleep(3000);
        snapshot(org.openide.windows.WindowManager.getDefault().getMainWindow(), "flatlaf-start.png");
        String is = onEdt(() -> UIManager.getLookAndFeel().getName() + String.format(" panel=%06X bar=%06X", UIManager.getColor("Panel.background").getRGB()
                & 0xFFFFFF, UIManager.getColor("ActivityBar.background").getRGB() & 0xFFFFFF));
        String after = use("");
        if (!is.equals("Arc Theme Dark panel=383C4A bar=383C4A") || !after.contains("dark=true panel=181818 bar=181818")) {
            throw new AssertionError(id + ": " + is + ", VS Code again: " + after);
        }
        return true;
    }

    /** Themes of FlatLaf, chosen in the options, without a restart; then VS Code's again. */
    public Boolean flatLafThemes() throws Exception {
        boolean dark = onEdt(Colors::isDark);
        onEdt(() -> {
            io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar.show("explorer", false); // a tree to look at
            return null;
        });
        waitFor(() -> io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar.isShowing("explorer"));
        String before = use("");
        StringBuilder bad = new StringBuilder();
        String[][] expected = {{"arc_theme_dark", "Arc Theme Dark dark=true panel=383C4A bar=383C4A tree=true"},
            {"Cobalt_2", "Cobalt 2 dark=true panel=001B36 bar=001B36 tree=true"},
            {"SolarizedLight", "Solarized Light dark=false panel=EEE8D5 bar=EEE8D5 tree=true"},
            {"FlatLaf macOS Dark", "FlatLaf macOS Dark dark=true panel=1E1E1E bar=1E1E1E tree=true"}};
        for (String[] e : expected) {
            String is = use(e[0]);
            snapshot(org.openide.windows.WindowManager.getDefault().getMainWindow(), "flatlaf-" + e[0].replace(' ', '-') + ".png");
            if (!is.equals(e[1])) {
                bad.append(is).append(", expected ").append(e[1]).append("; ");
            }
        }
        String after = use("");
        if (!after.equals(before) && dark) {
            bad.append("VS Code again: ").append(after).append(", was ").append(before);
        }
        if (onEdt(Colors::isDark) != dark) {
            switchTheme();
        }
        if (bad.length() > 0) {
            throw new AssertionError(bad);
        }
        return true;
    }

    /** settings.json holds every category; the options dialog has a page for each below VS Code Look. */
    public Boolean settingsJson() throws Exception {
        String text = io.github.chris2011.netbeans.plugins.vscodelook.settings.JsonPreferences.get().file().asText("UTF-8");
        for (String c : io.github.chris2011.netbeans.plugins.vscodelook.settings.SettingsRegistry.CATEGORIES.keySet()) {
            if (!text.contains("\"" + c + "\": {")) {
                throw new AssertionError("category " + c + " missing in settings.json:\n" + text);
            }
        }
        int nodes = io.github.chris2011.netbeans.plugins.vscodelook.options.AllOptions.load(FileUtil.getConfigRoot()).stream()
                .flatMap(c -> c.pages.stream()).filter(p -> p.path.equals("Appearance/VSCodeLook")).mapToInt(p -> p.pages.size()).sum();
        return nodes == io.github.chris2011.netbeans.plugins.vscodelook.settings.SettingsRegistry.CATEGORIES.size();
    }

    /** The new options dialog: every category with its pages, a page opens, Tools > Options points to it. */
    public Boolean optionsDialog() throws Exception {
        String report = onEdt(() -> {
            io.github.chris2011.netbeans.plugins.vscodelook.options.OptionsWindow w =
                    new io.github.chris2011.netbeans.plugins.vscodelook.options.OptionsWindow();
            java.util.List<String> names = new java.util.ArrayList<>();
            int pages = 0;
            for (io.github.chris2011.netbeans.plugins.vscodelook.options.AllOptions.Page c : w.categories()) {
                names.add(c.path + "(" + c.pages.size() + ")");
                pages += c.pages.size();
            }
            w.select("Appearance/VSCodeLook");
            boolean opened = w.isShown("Appearance/VSCodeLook/sideBar"); // the first of its pages
            w.cancelAll();
            return names.size() + " categories, " + pages + " pages, VS Code Look opened=" + opened + " " + names;
        });
        boolean menu = "Actions/Window/io-github-chris2011-netbeans-plugins-vscodelook-OpenOptions.instance".equals(
                FileUtil.getConfigFile("Menu/Tools/org-netbeans-modules-options-OptionsWindowAction.shadow").getAttribute("originalFile"));
        if (!menu || !report.contains("opened=true") || Integer.parseInt(report.split(" ")[0]) < 5) {
            throw new AssertionError("menu=" + menu + " " + report);
        }
        return true;
    }

    /** Picture and tree outline of the options dialog (options.png, options-tree.txt next to the result). */
    /** Every page of the new options dialog opens without an exception, its own or one only written to the log. */
    public Boolean everyOptionsPage() throws Exception {
        java.util.List<String> problems = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        String[] current = {""};
        java.util.logging.Handler handler = new java.util.logging.Handler() {
            @Override
            public void publish(java.util.logging.LogRecord r) {
                Throwable t = r.getThrown();
                if (t instanceof IllegalStateException && "cannot open system clipboard".equals(t.getMessage())) {
                    return; // NetBeans polls it; Windows gives it to nobody while the screen is locked
                }
                // bugs only: modules also log settings that are missing (e.g. no PHP code sniffer chosen)
                if ((t instanceof RuntimeException || t instanceof Error) && r.getLevel().intValue() >= java.util.logging.Level.INFO.intValue()) {
                    StackTraceElement[] st = t.getStackTrace();
                    problems.add(current[0] + ": " + t + (st.length == 0 ? "" : " at " + st[0]));
                }
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        java.util.logging.Logger root = java.util.logging.Logger.getLogger("");
        java.awt.Dialog[] dialog = new java.awt.Dialog[1];
        io.github.chris2011.netbeans.plugins.vscodelook.options.OptionsWindow w = onEdt(() -> {
            io.github.chris2011.netbeans.plugins.vscodelook.options.OptionsWindow o =
                    new io.github.chris2011.netbeans.plugins.vscodelook.options.OptionsWindow();
            dialog[0] = o.createDialog(false);
            dialog[0].setVisible(true);
            return o;
        });
        root.addHandler(handler);
        int pages = 0;
        try {
            for (io.github.chris2011.netbeans.plugins.vscodelook.options.AllOptions.Page c : w.categories()) {
                java.util.List<String> paths = new java.util.ArrayList<>();
                leaves(c, paths);
                for (String path : paths) {
                    current[0] = path;
                    onEdt(() -> {
                        w.select(path);
                        return null;
                    });
                    Thread.sleep(700); // pages load in the background, too
                    if (!onEdt(() -> path.equals(w.shownPath()) && w.isShown(path))) {
                        problems.add(path + ": not shown");
                    }
                    pages++;
                }
            }
            current[0] = "OK, then close";
            onEdt(() -> {
                w.applyAll();
                dialog[0].dispose();
                return null;
            });
            Thread.sleep(1000);
        } finally {
            root.removeHandler(handler);
        }
        if (!problems.isEmpty() || pages < 30) {
            throw new AssertionError(pages + " pages; " + String.join(" | ", problems));
        }
        return true;
    }

    private static void leaves(io.github.chris2011.netbeans.plugins.vscodelook.options.AllOptions.Page page, java.util.List<String> paths) {
        if (page.pages.isEmpty()) {
            paths.add(page.path);
        }
        page.pages.forEach(p -> leaves(p, paths));
    }

    /** Links and buttons of NetBeans open the options with OptionsDisplayer: our dialog, at the wanted page. */
    public Boolean optionsRedirected() throws Exception {
        java.util.List<io.github.chris2011.netbeans.plugins.vscodelook.options.AllOptions.Page> categories =
                io.github.chris2011.netbeans.plugins.vscodelook.options.AllOptions.load(org.openide.filesystems.FileUtil.getConfigRoot());
        java.util.List<String> wanted = new java.util.ArrayList<>();
        for (io.github.chris2011.netbeans.plugins.vscodelook.options.AllOptions.Page c : categories) {
            if (c.path.equals("Editor")) {
                wanted.add(c.pages.get(3).path); // a tab of a category
                wanted.add(c.pages.get(c.pages.size() - 1).path);
            } else if (c.pages.isEmpty() && !c.path.equals("General") && wanted.size() < 3) {
                wanted.add(c.path); // a category without tabs
            }
        }
        StringBuilder bad = new StringBuilder();
        for (String path : wanted) {
            onEdt(() -> {
                org.netbeans.api.options.OptionsDisplayer.getDefault().open(path);
                return null;
            });
            String shown = waitForValue(() -> onEdt(() -> {
                io.github.chris2011.netbeans.plugins.vscodelook.options.OptionsWindow w =
                        io.github.chris2011.netbeans.plugins.vscodelook.options.OptionsRedirect.last;
                java.awt.Dialog d = io.github.chris2011.netbeans.plugins.vscodelook.options.OptionsRedirect.lastDialog;
                return w == null || !d.isShowing() ? "not shown" : w.shownPath();
            }), path::equals);
            if (!path.equals(shown)) {
                bad.append(path).append(" opened ").append(shown).append("; ");
            }
            onEdt(() -> {
                java.awt.Dialog d = io.github.chris2011.netbeans.plugins.vscodelook.options.OptionsRedirect.lastDialog;
                if (d != null) {
                    d.dispose();
                }
                return null;
            });
            waitFor(() -> io.github.chris2011.netbeans.plugins.vscodelook.options.OptionsRedirect.last == null);
        }
        if (bad.length() > 0 || wanted.size() < 3) {
            throw new AssertionError(wanted + ": " + bad);
        }
        return true;
    }

    /** The search of the options dialog shows the page it found and marks the text there ("indent": Formatting). */
    public Boolean optionsSearchMarks() throws Exception {
        javax.swing.JDialog[] dialog = new javax.swing.JDialog[1];
        io.github.chris2011.netbeans.plugins.vscodelook.options.OptionsWindow w = onEdt(() -> {
            io.github.chris2011.netbeans.plugins.vscodelook.options.OptionsWindow ow =
                    new io.github.chris2011.netbeans.plugins.vscodelook.options.OptionsWindow();
            dialog[0] = new javax.swing.JDialog(org.openide.windows.WindowManager.getDefault().getMainWindow(), "Options", false);
            dialog[0].setContentPane(ow.component());
            dialog[0].setSize(1200, 800);
            dialog[0].setVisible(true);
            ow.search("indent");
            return ow;
        });
        try {
            String found = waitForValue(() -> onEdt(() -> w.shownPath() + " " + w.markedTexts()), r -> !r.endsWith("[]"));
            snapshot(dialog[0], "options-search.png");
            if (found.endsWith("[]") || !found.toLowerCase(java.util.Locale.ROOT).contains("indent")) {
                throw new AssertionError("options search: " + found);
            }
            return true;
        } finally {
            onEdt(() -> {
                w.cancelAll();
                dialog[0].dispose();
                return null;
            });
        }
    }

    public Boolean optionsThemePreview() throws Exception {
        javax.swing.JDialog[] dialog = new javax.swing.JDialog[1];
        String theme = UIManager.getLookAndFeel().getName();
        io.github.chris2011.netbeans.plugins.vscodelook.options.OptionsWindow w = onEdt(() -> {
            io.github.chris2011.netbeans.plugins.vscodelook.options.OptionsWindow ow =
                    new io.github.chris2011.netbeans.plugins.vscodelook.options.OptionsWindow();
            dialog[0] = new javax.swing.JDialog(org.openide.windows.WindowManager.getDefault().getMainWindow(), "Options", false);
            dialog[0].setContentPane(ow.component());
            dialog[0].setSize(1000, 700);
            dialog[0].setVisible(true);
            ow.select("Appearance/VSCodeLook/view");
            return ow;
        });
        try {
            Thread.sleep(1500);
            StringBuilder bad = new StringBuilder();
            onEdt(() -> {
                javax.swing.JLabel picture = named(dialog[0], "theme.preview");
                javax.swing.JScrollPane inner = (javax.swing.JScrollPane) javax.swing.SwingUtilities.getAncestorOfClass(javax.swing.JScrollPane.class, picture);
                javax.swing.JScrollPane page = (javax.swing.JScrollPane) javax.swing.SwingUtilities.getAncestorOfClass(javax.swing.JScrollPane.class, inner);
                inner.dispatchEvent(new java.awt.event.MouseWheelEvent(inner, java.awt.event.MouseEvent.MOUSE_WHEEL, 0, 0, 50, 50, 0, false,
                        java.awt.event.MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, 2));
                int scrolled = page.getVerticalScrollBar().getValue();
                if (scrolled == 0) {
                    bad.append("the wheel does not scroll; ");
                }
                page.getVerticalScrollBar().setValue(0);
                return null;
            });
            javax.swing.JComboBox<?> themes = onEdt(() -> find(named(dialog[0], "theme.preview").getParent(), javax.swing.JComboBox.class));
            snapshot(dialog[0], "options-theme-now.png");
            for (String name : new String[] {"Dracula", "FlatLaf Light"}) {
                onEdt(() -> {
                    themes.showPopup();
                    ((javax.swing.plaf.basic.ComboPopup) themes.getUI().getAccessibleChild(themes, 0)).getList().setSelectedValue(name, true);
                    return null;
                });
                Thread.sleep(500);
                snapshot(dialog[0], "options-theme-" + name.replace(' ', '-') + ".png");
            }
            onEdt(() -> {
                themes.hidePopup();
                return null;
            });
            Thread.sleep(500);
            if (!theme.equals(UIManager.getLookAndFeel().getName())) {
                bad.append("the theme changed to ").append(UIManager.getLookAndFeel().getName());
            }
            if (bad.length() > 0) {
                throw new AssertionError(bad);
            }
            return true;
        } finally {
            onEdt(() -> {
                w.cancelAll();
                dialog[0].dispose();
                return null;
            });
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends java.awt.Component> T named(java.awt.Container in, String name) {
        for (java.awt.Component c : in.getComponents()) {
            T found = name.equals(c.getName()) ? (T) c : c instanceof java.awt.Container ? named((java.awt.Container) c, name) : null;
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    public Boolean optionsPicture() throws Exception {
        java.io.File dir = new java.io.File(System.getProperty(E2EScenario.PROP)).getParentFile();
        javax.swing.JDialog[] dialog = new javax.swing.JDialog[1];
        io.github.chris2011.netbeans.plugins.vscodelook.options.OptionsWindow w = onEdt(() -> {
            io.github.chris2011.netbeans.plugins.vscodelook.options.OptionsWindow ow =
                    new io.github.chris2011.netbeans.plugins.vscodelook.options.OptionsWindow();
            dialog[0] = new javax.swing.JDialog(org.openide.windows.WindowManager.getDefault().getMainWindow(), "Options", false);
            dialog[0].setContentPane(ow.component());
            dialog[0].setSize(1200, 800);
            dialog[0].setVisible(true);
            ow.select("Editor");
            return ow;
        });
        Thread.sleep(2500);
        String outline = onEdt(() -> {
            StringBuilder sb = new StringBuilder();
            javax.swing.JTree tree = w.tree();
            for (int i = 0; i < tree.getRowCount(); i++) {
                tree.expandRow(i);
            }
            for (int i = 0; i < tree.getRowCount(); i++) {
                javax.swing.tree.TreePath p = tree.getPathForRow(i);
                sb.append("  ".repeat(p.getPathCount() - 1)).append(p.getLastPathComponent()).append('\n');
            }
            java.awt.Container root = dialog[0].getRootPane();
            java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(root.getWidth(), root.getHeight(),
                    java.awt.image.BufferedImage.TYPE_INT_RGB);
            java.awt.Graphics2D g = img.createGraphics();
            root.paint(g);
            g.dispose();
            javax.imageio.ImageIO.write(img, "png", new java.io.File(dir, "options.png"));
            w.cancelAll();
            dialog[0].dispose();
            return sb.toString();
        });
        java.nio.file.Files.writeString(new java.io.File(dir, "options-tree.txt").toPath(), outline);
        return true;
    }
}
