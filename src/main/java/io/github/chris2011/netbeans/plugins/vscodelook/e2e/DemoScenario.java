package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.SectionLayout;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NodeTree;
import io.github.chris2011.netbeans.plugins.vscodelook.groups.ProjectGroups;
import io.github.chris2011.netbeans.plugins.vscodelook.common.HoverCard;
import io.github.chris2011.netbeans.plugins.vscodelook.focus.FocusMode;
import io.github.chris2011.netbeans.plugins.vscodelook.navigator.GoToSymbol;
import io.github.chris2011.netbeans.plugins.vscodelook.navigator.NavigatorView;
import io.github.chris2011.netbeans.plugins.vscodelook.options.OptionsWindow;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.Palette;
import io.github.chris2011.netbeans.plugins.vscodelook.panel.Toasts;
import io.github.chris2011.netbeans.plugins.vscodelook.project.OpenProjectAction;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectWindows;
import io.github.chris2011.netbeans.plugins.vscodelook.scm.ChangeTree;
import io.github.chris2011.netbeans.plugins.vscodelook.scm.LineBlame;
import io.github.chris2011.netbeans.plugins.vscodelook.scm.ScmView;
import io.github.chris2011.netbeans.plugins.vscodelook.search.SearchView;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar;
import io.github.chris2011.netbeans.plugins.vscodelook.tabs.PinnedArea;
import io.github.chris2011.netbeans.plugins.vscodelook.tabs.PinnedTabs;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.ColorThemes;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.ThemeSwitch;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.WorkspaceColors;
import io.github.chris2011.netbeans.plugins.vscodelook.viewmode.ViewWindow;
import java.awt.Frame;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriter;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageOutputStream;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.RootPaneContainer;
import javax.swing.text.JTextComponent;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ProjectManager;
import org.netbeans.api.project.ui.OpenProjects;
import org.openide.LifecycleManager;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.util.RequestProcessor;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/**
 * Screenshots and slow GIFs for the README ({@code gradlew :vscode-look:demo}). Runs only when started with
 * {@code -Dvscodelook.demo=<output dir>} and {@code -Dvscodelook.demo.project=<project dir>}; the windows are painted
 * offscreen, so the IDE may lie behind other windows. {@code -Dvscodelook.demo.stage=install|dark|features}.
 */
public final class DemoScenario extends E2ESupport {

    static final String PROP = "vscodelook.demo";
    private static final int WIDTH = 1440, HEIGHT = 900, GIF_WIDTH = 1200;

    private final File out = new File(System.getProperty(PROP));
    private final List<BufferedImage> frames = new ArrayList<>();
    private final List<Integer> holds = new ArrayList<>();
    /** The part of the window in the pictures; null: all of it. */
    private Rectangle part;
    /** The part of the screen in the pictures, with the project windows; null: the main window. */
    private Rectangle desk;

    public static void runIfRequested() {
        if (System.getProperty(PROP) != null) {
            Settings.setExpanded("explorer.favorites", false); // it shows the home folder with the user's name
            RequestProcessor.getDefault().post(() -> {
                try {
                    new DemoScenario().run(System.getProperty(PROP + ".stage", "dark"));
                } catch (Throwable t) {
                    org.openide.util.Exceptions.printStackTrace(t);
                } finally {
                    LifecycleManager.getDefault().exit();
                }
            }, 3000);
        }
    }

    private void run(String stage) throws Exception {
        out.mkdirs();
        if (stage.equals("install")) { // first start: the theme files are written, they apply after the restart
            waitFor(() -> FileUtil.getConfigFile("LookAndFeel/FlatLaf.properties") != null);
            Thread.sleep(2000);
            editorColors("FlatLaf Dark");
            return;
        }
        prepare();
        if (stage.equals("features")) {
            features();
            return;
        }
        png("overview-dark.png");

        // side bar views
        frame(1800);
        SideBar.searchFor("ActivityBar");
        for (int i = 0; i < 300 && !onEdt(() -> { // the first search waits for the index
            SearchView v = find(WindowManager.getDefault().getMainWindow(), SearchView.class);
            return v != null && v.fileCount() > 0 && v.status.getText().contains("result");
        }); i++) {
            Thread.sleep(300);
        }
        Thread.sleep(1500);
        frame(2600);
        png("search.png");
        onEdt(() -> {
            ChangeTree.setTreeMode(false);
            SideBar.show("scm", false);
            return null;
        });
        waitFor(() -> SideBar.isShowing("scm"));
        Thread.sleep(3000);
        frame(2200);
        onEdt(() -> {
            ChangeTree.setTreeMode(true);
            ScmView.instance().reshow();
            return null;
        });
        Thread.sleep(1500);
        frame(2600);
        png("source-control.png");
        onEdt(() -> {
            SideBar.show("plugins", false);
            return null;
        });
        Thread.sleep(4000);
        frame(2200);
        onEdt(() -> {
            SideBar.show("explorer", false);
            return null;
        });
        Thread.sleep(1500);
        frame(1800);
        gif("side-bar.gif");

        // command palette: commands, then files
        type(Palette.Mode.COMMANDS, ">open pro");
        type(Palette.Mode.FILES, "SideBar");
        gif("command-palette.gif");

        options("options.png", "Editor");
    }

    private static final String CODE = "src/main/java/io/github/chris2011/netbeans/plugins/vscodelook/";

    /** One GIF for each: focus mode, commit of the line, editor tabs, Navigator, undo delete, workspace colors, themes. */
    private void features() throws Exception {
        onEdt(() -> {
            for (javax.swing.JComponent t : Toasts.components()) { // of the start
                ((javax.swing.AbstractButton) ToastSteps.named(t, "toast.close")).doClick();
            }
            return null;
        });
        only("focusMode", this::focusMode);
        only("lineCommit", this::lineCommit);
        only("editorTabs", this::editorTabs);
        only("goToSymbol", this::goToSymbol);
        only("undoDelete", this::undoDelete);
        only("workspaceColors", this::workspaceColors);
        only("themeSwitch", this::themeSwitch);
        only("colorThemes", this::colorThemes);
        only("projectGroups", this::projectGroups);
        only("projectWindow", this::projectWindow);
        only("plugins", () -> {
            onEdt(() -> {
                SideBar.show("plugins", false);
                return null;
            });
            Thread.sleep(4000);
            png("plugins.png");
        });
    }

    private interface Recording {
        void run() throws Exception;
    }

    /** {@code -PdemoOnly=themeSwitch,projectGroups}: only these of the features. */
    private static void only(String name, Recording r) throws Exception {
        String wanted = System.getProperty(PROP + ".only", "");
        if (wanted.isEmpty() || List.of(wanted.split(",")).contains(name)) {
            r.run();
        }
    }

    private static FileObject demoFile(String path) {
        return FileUtil.toFileObject(FileUtil.normalizeFile(new File(System.getProperty(PROP + ".project"), path)));
    }

    /** Opens a file of the demo project; its editor. */
    private static JTextComponent open(String path) throws Exception {
        FileObject file = demoFile(path);
        ViewModeSteps.open(file);
        if (!waitFor(() -> editor(file) != null)) {
            throw new AssertionError("no editor for " + path);
        }
        Thread.sleep(2500); // syntax colors, Git, outline
        return onEdt(() -> editor(file));
    }

    /** The editor of the file, whichever window is active; null: not there yet. */
    private static JTextComponent editor(FileObject file) {
        for (TopComponent tc : TopComponent.getRegistry().getOpened()) {
            org.openide.loaders.DataObject d = tc.getLookup().lookup(org.openide.loaders.DataObject.class);
            JTextComponent e = d == null || !d.getPrimaryFile().equals(file) ? null : find(tc, javax.swing.JEditorPane.class);
            if (e != null) {
                return e;
            }
        }
        return null;
    }

    /** The editors with their tabs, {@code height} pixels from the top; 0: all of them. */
    private void onlyEditors(int height) throws Exception {
        part = onEdt(() -> {
            Window main = WindowManager.getDefault().getMainWindow();
            TopComponent tc = TopComponent.getRegistry().getOpened().stream() // not the active one: that may be the side bar
                    .filter(t -> t.isShowing() && WindowManager.getDefault().isOpenedEditorTopComponent(t)).findFirst().orElseThrow();
            Rectangle r = javax.swing.SwingUtilities.convertRectangle(tc.getParent(), tc.getBounds(), main);
            int top = Math.max(0, r.y - 46);
            return new Rectangle(r.x, top, r.width, height > 0 ? height : r.y + r.height - top);
        });
    }

    /** The cursor at a text, its line in the middle. */
    private static void caretAt(JTextComponent e, String text) throws Exception {
        ViewModeSteps.caretAt(e, text);
        onEdt(() -> {
            Rectangle r = e.modelToView2D(e.getCaretPosition()).getBounds();
            int h = e.getVisibleRect().height;
            e.scrollRectToVisible(new Rectangle(0, r.y - h / 2, 1, h));
            return null;
        });
    }

    private void focusMode() throws Exception {
        JTextComponent e = open(CODE + "palette/Fuzzy.java");
        onlyEditors(0);
        caretAt(e, "private static boolean fits");
        Thread.sleep(1200);
        frame(1800);
        onEdt(() -> {
            Settings.prefs().putBoolean(FocusMode.KEY, true);
            return null;
        });
        for (String at : new String[] {"private static boolean fits", "char prev = text", "Scored(T value"}) {
            caretAt(e, at);
            Thread.sleep(1200);
            frame(2000);
        }
        gif("focus-mode.gif");
        onEdt(() -> {
            Settings.prefs().remove(FocusMode.KEY);
            return null;
        });
    }

    private void lineCommit() throws Exception {
        JTextComponent e = open(CODE + "palette/Fuzzy.java");
        onlyEditors(0);
        for (String at : new String[] {"int score = 0;", "int boundary = found;"}) {
            caretAt(e, at);
            waitForValue(() -> onEdt(() -> LineBlame.probe(e)), t -> !t.isEmpty());
            Thread.sleep(500);
            frame(1800);
        }
        BufferedImage[] card = {null};
        for (int i = 0; i < 50 && card[0] == null; i++) { // it goes at once while the mouse is elsewhere
            onEdt(() -> {
                LineBlame.hover(e);
                return null;
            });
            for (int j = 0; j < 20 && card[0] == null; j++) {
                Thread.sleep(20);
                card[0] = onEdt(() -> HoverCard.shown() == null ? null : captureNow());
            }
        }
        frames.add(card[0]);
        holds.add(5000);
        ImageIO.write(card[0], "png", new File(out, "line-commit.png"));
        gif("line-commit.gif");
    }

    private void editorTabs() throws Exception {
        java.util.prefs.Preferences windows = org.openide.util.NbPreferences.root().node("org/netbeans/core/windows");
        windows.put("editor.sort.tabs", "FileName");
        List<TopComponent> tabs = new ArrayList<>();
        JTextComponent e = null;
        for (String f : new String[] {"palette/Palette.java", "sidebar/SideBar.java", "search/TextSearch.java", "terminal/TerminalPanel.java",
            "scm/GitStatusCommand.java", "activitybar/ActivityHost.java"}) {
            e = open(CODE + f);
            tabs.add(onEdt(() -> TopComponent.getRegistry().getActivated()));
        }
        onlyEditors(420);
        frame(1600);
        JTextComponent typed = e;
        onEdt(() -> {
            typed.getDocument().insertString(0, "// TODO\n", null);
            typed.setCaretPosition(7);
            return null;
        });
        Thread.sleep(1500);
        frame(2200);
        org.openide.loaders.DataObject.find(demoFile(CODE + "activitybar/ActivityHost.java")).getLookup().lookup(org.openide.cookies.SaveCookie.class).save();
        Thread.sleep(1500);
        frame(1400);
        for (int i : new int[] {1, 0}) {
            onEdt(() -> {
                PinnedTabs.set(tabs.get(i), true);
                return null;
            });
            Thread.sleep(1500);
            frame(2200);
        }
        open(CODE + "common/Colors.java");
        frame(2400);
        TopComponent any = tabs.get(0);
        for (int i = 0; i < 2; i++) { // the pinned ones stay
            onEdt(() -> {
                PinnedArea.scrollToEnd(any);
                return null;
            });
            Thread.sleep(600);
            frame(2400);
            onEdt(() -> {
                tabs.get(2).requestActive();
                return null;
            });
            Thread.sleep(1500);
            frame(1800);
        }
        gif("editor-tabs.gif");
        onEdt(() -> {
            PinnedTabs.set(tabs.get(0), false);
            PinnedTabs.set(tabs.get(1), false);
            return null;
        });
        windows.remove("editor.sort.tabs");
    }

    private void goToSymbol() throws Exception {
        open(CODE + "palette/Fuzzy.java");
        NavigatorView w = onEdt(GoToSymbol::open);
        for (int i = 0; i < 10 && !onEdt(() -> w.probe("")).contains("isBoundary"); i++) { // while NetBeans scans
            waitForValue(() -> onEdt(() -> w.probe("")), t -> t.contains("isBoundary"));
        }
        Thread.sleep(1200);
        frame(2200);
        String text = "scor";
        for (int i = 1; i <= text.length(); i++) {
            String typed = text.substring(0, i);
            onEdt(() -> w.probe(typed));
            Thread.sleep(700);
            frame(i == text.length() ? 2600 : 350);
        }
        onEdt(() -> {
            w.press(java.awt.event.KeyEvent.VK_DOWN);
            w.press(java.awt.event.KeyEvent.VK_ENTER);
            return null;
        });
        Thread.sleep(1200);
        frame(2400);
        gif("go-to-symbol.gif");
    }

    /** Some more projects, in two groups: the section, and the dialog over it. */
    private void projectGroups() throws Exception {
        File root = new File(System.getProperty(PROP + ".project")).getParentFile();
        List<Project> more = new ArrayList<>();
        List<File> dirs = new ArrayList<>();
        for (String name : new String[] {"shop-api", "shop-web", "shop-common", "docs-site"}) {
            File dir = new File(root, name);
            more.add(mavenProject(dir));
            dirs.add(dir);
        }
        OpenProjects.getDefault().open(more.toArray(new Project[0]), false, true);
        waitFor(() -> OpenProjects.getDefault().getOpenProjects().length >= 5);
        String[] colors = WorkspaceColors.THEMES.values().toArray(new String[0]);
        onEdt(() -> {
            ProjectGroups.save(null, new ProjectGroups.Group("Shop", colors[5], dirs.subList(0, 3)));
            ProjectGroups.save(null, new ProjectGroups.Group("Frontend", colors[1], List.of(dirs.get(1), dirs.get(3))));
            SideBar.show("explorer", false);
            NodeTree tree = (NodeTree) SectionLayout.open(ProjectScope.MAIN, "explorer.groups");
            for (org.openide.nodes.Node n : tree.getExplorerManager().getRootContext().getChildren().getNodes(true)) {
                tree.expand(n);
            }
            return null;
        });
        Thread.sleep(6000);
        png("project-groups.png");
        javax.swing.SwingUtilities.invokeLater(() -> io.github.chris2011.netbeans.plugins.vscodelook.groups.GroupPanel.show(ProjectScope.MAIN, "Shop", List.of()));
        waitFor(() -> GroupSteps.dialog() != null);
        Thread.sleep(1500);
        png("project-groups-dialog.png");
        onEdt(() -> {
            GroupSteps.dialog().dispose();
            return null;
        });
    }

    private static Project mavenProject(File dir) throws Exception {
        dir.mkdirs();
        java.nio.file.Files.writeString(new File(dir, "pom.xml").toPath(), "<project xmlns=\"http://maven.apache.org/POM/4.0.0\">\n"
                + "  <modelVersion>4.0.0</modelVersion>\n  <groupId>demo</groupId>\n  <artifactId>" + dir.getName() + "</artifactId>\n  <version>1</version>\n"
                + "  <properties><maven.compiler.release>21</maven.compiler.release></properties>\n</project>\n");
        FileUtil.refreshFor(dir);
        return ProjectManager.getDefault().findProject(FileUtil.toFileObject(FileUtil.normalizeFile(dir)));
    }

    /** Open Project with a second project: the question, New Window, a file there, both windows side by side. */
    private void projectWindow() throws Exception {
        File dir = FileUtil.normalizeFile(new File(new File(System.getProperty(PROP + ".project")).getParentFile(), "shop-api"));
        File source = new File(dir, "src/main/java/shop/Order.java");
        source.getParentFile().mkdirs();
        java.nio.file.Files.writeString(source.toPath(), """
                package shop;

                import java.math.BigDecimal;
                import java.util.ArrayList;
                import java.util.List;

                /** An order of the shop with its items. */
                public class Order {

                    private final String customer;
                    private final List<Item> items = new ArrayList<>();

                    public Order(String customer) {
                        this.customer = customer;
                    }

                    public void add(String name, int count, BigDecimal price) {
                        items.add(new Item(name, count, price));
                    }

                    /** What the customer pays. */
                    public BigDecimal total() {
                        return items.stream()
                                .map(i -> i.price().multiply(BigDecimal.valueOf(i.count())))
                                .reduce(BigDecimal.ZERO, BigDecimal::add);
                    }

                    @Override
                    public String toString() {
                        return customer + ": " + items.size() + " items, " + total();
                    }

                    record Item(String name, int count, BigDecimal price) {
                    }
                }
                """);
        Project shop = mavenProject(dir);
        open(CODE + "palette/Fuzzy.java");
        Window main = WindowManager.getDefault().getMainWindow();
        Rectangle before = onEdt(main::getBounds);
        onEdt(() -> {
            main.setBounds(40, 40, 1200, 740);
            main.validate();
            return null;
        });
        desk = new Rectangle(20, 20, 1540, 900);
        Thread.sleep(2000);
        frame(1800);
        javax.swing.SwingUtilities.invokeLater(() -> {
            try {
                OpenProjectAction.open(shop, dir);
            } catch (java.io.IOException ex) {
                org.openide.util.Exceptions.printStackTrace(ex);
            }
        });
        if (!waitFor(() -> newWindowButton() != null)) {
            throw new AssertionError("no question");
        }
        Thread.sleep(1200);
        frame(2600);
        javax.swing.SwingUtilities.invokeLater(() -> newWindowButton().doClick());
        String id = waitForValue(() -> onEdt(() -> String.valueOf(ProjectWindows.windowNameOfProject(dir))), m -> !m.equals("null"));
        waitFor(() -> ViewModeSteps.window(id) != null && ViewModeSteps.window(id).isShowing());
        Window own = onEdt(() -> ViewModeSteps.window(id));
        onEdt(() -> { // so that both can be seen
            own.setBounds(420, 190, 1100, 700);
            own.validate();
            return null;
        });
        Thread.sleep(8000); // Maven loads the project
        frame(2400);
        onEdt(() -> {
            javax.swing.JTree tree = find(own, javax.swing.JTree.class);
            for (int i = 0; tree != null && i < 3; i++) { // project, Source Packages, package
                tree.expandRow(i);
            }
            return null;
        });
        Thread.sleep(2500);
        frame(1800);
        FileObject file = FileUtil.toFileObject(source);
        ViewModeSteps.open(file);
        waitFor(() -> editor(file) != null);
        onEdt(() -> { // room for the editor
            ViewWindow view = ProjectWindows.viewOf(own);
            for (ViewWindow.Area a : new ViewWindow.Area[] {ViewWindow.Area.RIGHT, ViewWindow.Area.BOTTOM}) {
                if (view.isVisible(a)) {
                    view.toggle(a);
                }
            }
            return null;
        });
        Thread.sleep(5000);
        frame(4000);
        gif("project-window.gif");
        onEdt(() -> {
            ProjectWindows.closeWindow(id);
            main.setBounds(before);
            return null;
        });
    }

    /** New Window in the question of Open Project; null: not asked. */
    private static javax.swing.AbstractButton newWindowButton() {
        for (Window w : Window.getWindows()) {
            if (w instanceof JDialog && w.isShowing()) {
                javax.swing.AbstractButton b = newWindowButton((JDialog) w);
                if (b != null) {
                    return b;
                }
            }
        }
        return null;
    }

    private static javax.swing.AbstractButton newWindowButton(java.awt.Container c) {
        for (java.awt.Component child : c.getComponents()) {
            javax.swing.AbstractButton b = child instanceof javax.swing.AbstractButton && "New Window".equals(((javax.swing.AbstractButton) child).getText())
                    ? (javax.swing.AbstractButton) child : child instanceof java.awt.Container ? newWindowButton((java.awt.Container) child) : null;
            if (b != null) {
                return b;
            }
        }
        return null;
    }

    private void undoDelete() throws Exception {
        FileObject f = demoFile("scripts/release.go");
        onEdt(() -> {
            SideBar.show("scm", false);
            return null;
        });
        Thread.sleep(3000);
        frame(1600);
        UndoSteps.deleteInTree(f);
        waitForValue(() -> onEdt(() -> String.valueOf(UndoSteps.toast("Deleted release.go") != null)), "true"::equals);
        Thread.sleep(3000); // Source Control has it, too
        frame(3000);
        png("undo-delete.png");
        onEdt(() -> {
            java.awt.Component l = ToastSteps.named(UndoSteps.toast("Deleted release.go"), "toast.details");
            l.dispatchEvent(new java.awt.event.MouseEvent(l, java.awt.event.MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, 2, 2, 1, false,
                    java.awt.event.MouseEvent.BUTTON1));
            return null;
        });
        Thread.sleep(4000);
        frame(2200);
        gif("undo-delete.gif");
        onEdt(() -> {
            SideBar.show("explorer", false);
            return null;
        });
    }

    /** Dark, light, dark: the only recording with both. */
    private void themeSwitch() throws Exception {
        part = null;
        open(CODE + "palette/Fuzzy.java");
        frame(1800);
        for (int i = 0; i < 2; i++) {
            switchTheme();
            Thread.sleep(2500);
            frame(2200);
        }
        gif("theme-switch.gif");
    }

    private void workspaceColors() throws Exception {
        open(CODE + "palette/Fuzzy.java");
        try {
            for (String name : new String[] {"Blue", "Teal", "Purple", "Orange"}) {
                onEdt(() -> {
                    WorkspaceColors.choose(ProjectScope.MAIN, WorkspaceColors.THEMES.get(name));
                    return null;
                });
                Thread.sleep(1200);
                frame(1500);
            }
            gif("workspace-colors.gif");
        } finally {
            onEdt(() -> {
                WorkspaceColors.choose(ProjectScope.MAIN, null);
                return null;
            });
        }
    }

    /** The themes of FlatLaf, one after the other, as with Apply in the options; then the options with the choice. */
    private void colorThemes() throws Exception {
        part = null;
        open(CODE + "palette/Fuzzy.java");
        var theme = io.github.chris2011.netbeans.plugins.vscodelook.settings.SettingsRegistry.byKey(ColorThemes.KEY);
        for (String id : new String[] {"", "arc_theme_dark", "Cobalt_2", "Dracula", "nord", "one_dark", ""}) {
            onEdt(() -> {
                theme.set(id);
                return null;
            });
            Thread.sleep(500);
            waitFor(() -> !ThemeSwitch.busy());
            Thread.sleep(2500);
            frame(1700);
        }
        gif("color-themes.gif");
        options("options-vscode-look.png", "Appearance/VSCodeLook/view");
    }

    /**
     * The editor's color profile for the next start. NetBeans sets it when the user picks a look and feel in the
     * options; the demo picks it on the command line, which leaves the editor in NetBeans' white default colors.
     */
    private static void editorColors(String profile) throws Exception {
        FileUtil.getConfigFile("Editors").setAttribute("currentFontColorProfile", profile);
    }

    /** Window size, one open project, one Java file in the editor, the Explorer at the left. */
    private void prepare() throws Exception {
        onEdt(() -> {
            JFrame f = (JFrame) WindowManager.getDefault().getMainWindow();
            f.setExtendedState(Frame.NORMAL);
            f.setBounds(40, 40, WIDTH, HEIGHT);
            return null;
        });
        File dir = new File(System.getProperty(PROP + ".project"));
        FileObject fo = FileUtil.toFileObject(FileUtil.normalizeFile(dir));
        Project p = ProjectManager.getDefault().findProject(fo);
        if (OpenProjects.getDefault().getOpenProjects().length == 0) {
            OpenProjects.getDefault().open(new Project[] {p}, false, true);
        }
        for (int i = 0; i < 600 && OpenProjects.getDefault().getOpenProjects().length == 0; i++) {
            Thread.sleep(300); // a restart reopens the project slowly
        }
        Thread.sleep(45000); // Maven loads the project, the index is built
        onEdt(() -> { // no start page or other documents
            for (TopComponent tc : new ArrayList<>(TopComponent.getRegistry().getOpened())) {
                if (WindowManager.getDefault().isEditorTopComponent(tc)) {
                    tc.close();
                }
            }
            return null;
        });
        FileObject file = fo.getFileObject("src/main/java/io/github/chris2011/netbeans/plugins/vscodelook/palette/Fuzzy.java");
        org.openide.loaders.DataObject.find(file).getLookup().lookup(org.openide.cookies.OpenCookie.class).open();
        onEdt(() -> {
            SideBar.show("explorer", false);
            return null;
        });
        Thread.sleep(15000); // project nodes, Git status and editor colors settle
        onEdt(() -> { // again: NetBeans may have activated Services meanwhile
            SideBar.show("explorer", false);
            return null;
        });
        waitFor(() -> SideBar.isShowing("explorer"));
        Thread.sleep(1500);
        onEdt(() -> { // the project and its source folder open, as after a few clicks
            javax.swing.JTree tree = find(WindowManager.getDefault().getMainWindow(), javax.swing.JTree.class);
            if (tree != null) {
                tree.expandRow(0);
                tree.expandRow(1);
            }
            return null;
        });
        Thread.sleep(3000);
    }

    private void type(Palette.Mode mode, String text) throws Exception {
        onEdt(() -> {
            Palette.open(mode);
            // the demo IDE runs in the background without focus: keep the palette open anyway
            Window dialog = javax.swing.SwingUtilities.getWindowAncestor(Palette.current().field);
            for (java.awt.event.WindowFocusListener l : dialog.getWindowFocusListeners()) {
                dialog.removeWindowFocusListener(l);
            }
            return null;
        });
        Thread.sleep(1200);
        frame(1200);
        for (int i = 1; i <= text.length(); i++) {
            String part = text.substring(0, i);
            onEdt(() -> {
                Palette.current().field.setText(part);
                return null;
            });
            Thread.sleep(i == text.length() ? 2000 : 350);
            frame(i == text.length() ? 2800 : 260);
        }
        onEdt(() -> {
            Palette.current().close();
            return null;
        });
        Thread.sleep(600);
    }

    private void options(String picture, String page) throws Exception {
        JDialog[] dialog = new JDialog[1];
        onEdt(() -> {
            OptionsWindow ow = new OptionsWindow();
            Window main = WindowManager.getDefault().getMainWindow();
            dialog[0] = new JDialog((Frame) main, "Options", false);
            dialog[0].setContentPane(ow.component());
            dialog[0].setBounds(main.getX() + 120, main.getY() + 80, 1200, 740);
            dialog[0].setVisible(true);
            ow.tree().expandRow(0);
            ow.select(page);
            return null;
        });
        Thread.sleep(3000);
        png(picture);
        onEdt(() -> {
            dialog[0].dispose();
            return null;
        });
    }

    /** The main window with its visible owned windows (palette, popups, dialogs) painted on top. */
    private BufferedImage capture() throws Exception {
        return onEdt(this::captureNow);
    }

    private BufferedImage captureNow() {
        Window main = WindowManager.getDefault().getMainWindow();
        Rectangle area = desk != null ? desk : main.getBounds();
        BufferedImage img = new BufferedImage(area.width, area.height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        if (desk != null) {
            g.setColor(new java.awt.Color(0x3A4A5C));
            g.fillRect(0, 0, area.width, area.height);
        }
        paint(g, main, area.getLocation());
        for (Window w : Window.getWindows()) {
            if (desk != null && w.isShowing() && ProjectWindows.isProjectWindow(w)) {
                paint(g, w, area.getLocation());
            }
        }
        g.dispose();
        Rectangle r = part == null ? null : part.intersection(new Rectangle(img.getWidth(), img.getHeight()));
        return r == null ? img : img.getSubimage(r.x, r.y, r.width, r.height);
    }

    private static void paint(Graphics2D g, Window w, Point origin) {
        Point at = new Point(w.getX() - origin.x, w.getY() - origin.y);
        java.awt.Container content = w instanceof RootPaneContainer ? ((RootPaneContainer) w).getRootPane() : w;
        Point inner = w == content ? new Point() : javax.swing.SwingUtilities.convertPoint(content, 0, 0, w);
        Graphics2D c = (Graphics2D) g.create(at.x + inner.x, at.y + inner.y, content.getWidth(), content.getHeight());
        content.paint(c);
        c.dispose();
        for (Window owned : w.getOwnedWindows()) {
            if (owned.isShowing()) {
                paint(g, owned, origin);
            }
        }
    }

    private void frame(int holdMs) throws Exception {
        frames.add(capture());
        holds.add(holdMs);
    }

    private void png(String name) throws Exception {
        ImageIO.write(capture(), "png", new File(out, name));
    }

    private void gif(String name) throws Exception {
        ImageWriter w = ImageIO.getImageWritersByFormatName("gif").next();
        try (ImageOutputStream ios = ImageIO.createImageOutputStream(new File(out, name))) {
            w.setOutput(ios);
            w.prepareWriteSequence(null);
            for (int i = 0; i < frames.size(); i++) {
                BufferedImage img = scale(frames.get(i));
                IIOMetadata md = w.getDefaultImageMetadata(ImageTypeSpecifier.createFromRenderedImage(img), null);
                String format = md.getNativeMetadataFormatName();
                IIOMetadataNode root = (IIOMetadataNode) md.getAsTree(format);
                IIOMetadataNode gce = child(root, "GraphicControlExtension");
                gce.setAttribute("disposalMethod", "none");
                gce.setAttribute("userInputFlag", "FALSE");
                gce.setAttribute("transparentColorFlag", "FALSE");
                gce.setAttribute("transparentColorIndex", "0");
                gce.setAttribute("delayTime", Integer.toString(holds.get(i) / 10));
                if (i == 0) { // loop forever
                    IIOMetadataNode app = new IIOMetadataNode("ApplicationExtension");
                    app.setAttribute("applicationID", "NETSCAPE");
                    app.setAttribute("authenticationCode", "2.0");
                    app.setUserObject(new byte[] {1, 0, 0});
                    child(root, "ApplicationExtensions").appendChild(app);
                }
                md.setFromTree(format, root);
                w.writeToSequence(new IIOImage(img, null, md), null);
            }
            w.endWriteSequence();
        } finally {
            w.dispose();
        }
        frames.clear();
        holds.clear();
        part = null;
        desk = null;
    }

    private static IIOMetadataNode child(IIOMetadataNode root, String name) {
        for (int i = 0; i < root.getLength(); i++) {
            if (root.item(i).getNodeName().equals(name)) {
                return (IIOMetadataNode) root.item(i);
            }
        }
        IIOMetadataNode n = new IIOMetadataNode(name);
        root.appendChild(n);
        return n;
    }

    private static BufferedImage scale(BufferedImage src) {
        if (src.getWidth() <= GIF_WIDTH) {
            return src;
        }
        int h = Math.round(src.getHeight() * (GIF_WIDTH / (float) src.getWidth()));
        BufferedImage dst = new BufferedImage(GIF_WIDTH, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = dst.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, GIF_WIDTH, h, null);
        g.dispose();
        return dst;
    }
}
