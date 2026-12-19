package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.outline.EditorOutline;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectWindows;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar;
import io.github.chris2011.netbeans.plugins.vscodelook.viewmode.LayoutButtons;
import io.github.chris2011.netbeans.plugins.vscodelook.viewmode.MainWindowView;
import io.github.chris2011.netbeans.plugins.vscodelook.viewmode.ViewMode;
import io.github.chris2011.netbeans.plugins.vscodelook.viewmode.ViewModes;
import io.github.chris2011.netbeans.plugins.vscodelook.viewmode.ViewWindow;
import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.io.File;
import java.util.HashSet;
import java.util.Set;
import javax.swing.JFrame;
import javax.swing.UIManager;
import org.openide.cookies.OpenCookie;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/** E2E: layout buttons, viewing modes, editor outline, compact mode. */
public final class ViewModeSteps extends E2ESupport {

    private static <T> T shown(Container in, Class<T> type) {
        for (Component c : in.getComponents()) {
            if (type.isInstance(c) && c.isShowing()) {
                return type.cast(c);
            }
            T deeper = c instanceof Container ? shown((Container) c, type) : null;
            if (deeper != null) {
                return deeper;
            }
        }
        return null;
    }

    private static Window main() {
        return WindowManager.getDefault().getMainWindow();
    }

    private static FileObject java() {
        String dirs = System.getProperty(E2EScenario.PROP + ".projects");
        return FileUtil.toFileObject(FileUtil.normalizeFile(new File(dirs.split(";")[1], "src/main/java/demo/PaletteProbe.java")));
    }

    private static void open(FileObject fo) throws Exception {
        onEdt(() -> {
            main().toFront();
            DataObject.find(fo).getLookup().lookup(OpenCookie.class).open();
            return null;
        });
        if (!waitFor(() -> {
            TopComponent tc = TopComponent.getRegistry().getActivated();
            DataObject d = tc == null ? null : tc.getLookup().lookup(DataObject.class);
            return d != null && d.getPrimaryFile().equals(fo);
        })) {
            throw new AssertionError(fo + " does not open");
        }
    }

    private static Set<String> openWindows() throws Exception {
        return onEdt(() -> {
            Set<String> ids = new HashSet<>();
            for (TopComponent tc : TopComponent.getRegistry().getOpened()) {
                if (tc.isShowing()) {
                    ids.add(WindowManager.getDefault().findTopComponentID(tc));
                }
            }
            return ids;
        });
    }

    public Boolean layoutButtons() throws Exception {
        onEdt(() -> {
            SideBar.show("explorer", false);
            TopComponent output = WindowManager.getDefault().findTopComponent("output");
            output.open();
            output.requestVisible();
            return null;
        });
        LayoutButtons buttons = onEdt(() -> shown(((JFrame) main()).getJMenuBar(), LayoutButtons.class));
        String all = waitForValue(() -> onEdt(() -> buttons == null ? "none" : buttons.report()), r -> r.startsWith("LEFT BOTTOM"));
        for (ViewWindow.Area area : new ViewWindow.Area[] {ViewWindow.Area.LEFT, ViewWindow.Area.BOTTOM}) {
            Set<String> before = openWindows();
            onEdt(() -> {
                MainWindowView.INSTANCE.toggle(area);
                return null;
            });
            String hidden = waitForValue(() -> onEdt(buttons::report), r -> !r.contains(area.name()));
            Thread.sleep(700);
            snapshot(main(), "layout-without-" + area.name().toLowerCase() + ".png");
            onEdt(() -> {
                MainWindowView.INSTANCE.toggle(area);
                return null;
            });
            String back = waitForValue(() -> onEdt(buttons::report), all::equals);
            Thread.sleep(700);
            Set<String> after = openWindows();
            if (hidden.contains(area.name()) || !back.equals(all) || !after.containsAll(before)) {
                throw new AssertionError(area + ": shown " + all + ", hidden " + hidden + ", back " + back + "; before " + before
                        + ", after " + after);
            }
        }
        return all.startsWith("LEFT BOTTOM");
    }

    private static String mode(ViewWindow w, ViewMode mode, java.util.function.Predicate<String> ok, String picture) throws Exception {
        onEdt(() -> {
            ViewModes.set(w, mode);
            return null;
        });
        String r = waitForValue(() -> onEdt(() -> ViewModes.report(w)), ok);
        Thread.sleep(800);
        snapshot(onEdt(w::window), picture);
        return ok.test(r) ? "" : mode + ": " + r + "; ";
    }

    private static String modes(ViewWindow w, String name) throws Exception {
        String normal = "null editorOnly=false fullScreen=false margin=0 zoom=";
        StringBuilder bad = new StringBuilder();
        bad.append(mode(w, ViewMode.EDITOR_ONLY, r -> r.startsWith("EDITOR_ONLY editorOnly=true fullScreen=false margin=0"), name + "-editor-only.png"));
        bad.append(mode(w, ViewMode.DISTRACTION_FREE, r -> r.startsWith("DISTRACTION_FREE editorOnly=true fullScreen=false margin=")
                && !r.contains("margin=0"), name + "-distraction-free.png"));
        bad.append(mode(w, null, r -> r.startsWith(normal), name + "-normal.png"));
        bad.append(mode(w, ViewMode.FULL_SCREEN, r -> r.startsWith("FULL_SCREEN editorOnly=false fullScreen=true"), name + "-full-screen.png"));
        bad.append(mode(w, ViewMode.ZEN, r -> r.startsWith("ZEN editorOnly=true fullScreen=true margin=") && !r.contains("margin=0"), name + "-zen.png"));
        bad.append(mode(w, ViewMode.PRESENTATION, r -> r.startsWith("PRESENTATION editorOnly=true fullScreen=true margin=0")
                && !r.endsWith("zoom=null") && !r.endsWith("zoom=0"), name + "-presentation.png"));
        bad.append(mode(w, null, r -> r.startsWith(normal) && (r.endsWith("zoom=0") || r.endsWith("zoom=null")), name + "-normal.png"));
        return bad.toString();
    }

    public Boolean modes() throws Exception {
        open(java());
        Set<String> before = openWindows();
        String bad = modes(MainWindowView.INSTANCE, "mode-main");
        waitFor(() -> MainWindowView.INSTANCE.isVisible(ViewWindow.Area.LEFT));
        Set<String> after = openWindows();
        if (!bad.isEmpty() || !after.containsAll(before)) {
            throw new AssertionError(bad + "before " + before + ", after " + after);
        }
        return true;
    }

    public Boolean projectWindowModes() throws Exception {
        Set<String> known = onEdt(() -> new HashSet<>(ProjectWindows.windows().keySet()));
        onEdt(() -> {
            ProjectWindows.openEmpty();
            return null;
        });
        String id = waitForValue(() -> onEdt(() -> ProjectWindows.windows().keySet().stream().filter(m -> !known.contains(m))
                .findFirst().orElse("")), m -> !m.isEmpty());
        waitFor(() -> ProjectWindows.viewOf(window(id)) != null);
        try {
            ViewWindow w = onEdt(() -> ProjectWindows.viewOf(window(id)));
            String before = onEdt(() -> ProjectWindows.layoutReport(id));
            java.awt.Rectangle bounds = onEdt(() -> w.window().getBounds());
            String bad = "";
            for (ViewMode m : new ViewMode[] {ViewMode.EDITOR_ONLY, ViewMode.FULL_SCREEN, ViewMode.ZEN}) {
                bad += mode(w, m, r -> r.startsWith(m.name()), "mode-project-" + m.name().toLowerCase() + ".png");
            }
            String full = onEdt(() -> w.window().getBounds().equals(w.window().getGraphicsConfiguration().getBounds()) ? "" : "not the whole screen; ");
            bad += mode(w, null, r -> r.startsWith("null editorOnly=false fullScreen=false"), "mode-project-normal.png");
            String after = onEdt(() -> ProjectWindows.layoutReport(id));
            java.awt.Rectangle boundsAfter = onEdt(() -> w.window().getBounds());
            if (!bad.isEmpty() || !full.isEmpty() || !after.equals(before) || !boundsAfter.equals(bounds)) {
                throw new AssertionError(bad + full + before + " / " + after + ", " + bounds + " / " + boundsAfter);
            }
            return true;
        } finally {
            onEdt(() -> {
                ProjectWindows.closeWindow(id);
                return null;
            });
        }
    }

    private static Window window(String mode) {
        org.openide.windows.Mode m = WindowManager.getDefault().findMode(mode);
        TopComponent tc = m == null ? null : m.getSelectedTopComponent();
        return tc == null ? null : javax.swing.SwingUtilities.getWindowAncestor(tc);
    }

    public Boolean outline() throws Exception {
        open(java());
        String probe = waitForValue(() -> onEdt(() -> {
            EditorOutline o = shown((Container) main(), EditorOutline.class);
            return o == null ? "none" : o.probe(8);
        }), r -> r.matches("lines=\\d{1,} colors=([3-9]|\\d\\d+) lens=true .*"));
        Thread.sleep(500);
        snapshot(main(), "outline-lens.png");
        onEdt(() -> {
            EditorOutline o = shown((Container) main(), EditorOutline.class);
            if (o != null) {
                o.probeEnd();
            }
            return null;
        });
        snapshot(main(), "outline.png");
        onEdt(() -> {
            Settings.prefs().putBoolean(EditorOutline.SHOWN, false);
            return null;
        });
        boolean off = waitFor(() -> shown((Container) main(), EditorOutline.class) == null);
        onEdt(() -> {
            Settings.prefs().remove(EditorOutline.SHOWN);
            return null;
        });
        boolean on = waitFor(() -> shown((Container) main(), EditorOutline.class) != null);
        if (!probe.contains("lens=true") || probe.contains("colors=1 ") || !off || !on) {
            throw new AssertionError(probe + ", switched off " + off + ", on again " + on);
        }
        return true;
    }

    /** Line numbers (row header of the editor), rows of the side bar's tree: both must survive the switch. */
    private static String parts() throws Exception {
        return onEdt(() -> {
            javax.swing.text.JTextComponent text = org.netbeans.api.editor.EditorRegistry.lastFocusedComponent();
            javax.swing.JScrollPane pane = text == null ? null
                    : (javax.swing.JScrollPane) javax.swing.SwingUtilities.getAncestorOfClass(javax.swing.JScrollPane.class, text);
            java.util.List<Integer> widths = new java.util.ArrayList<>();
            if (pane != null && pane.getRowHeader() != null) {
                widths.add(pane.getRowHeader().getWidth());
            }
            javax.swing.JTree tree = shown((Container) main(), javax.swing.JTree.class);
            return "line numbers " + widths + ", rows " + (tree == null ? "none" : tree.getRowCount())
                    + ", tool bar icons " + org.openide.awt.ToolbarPool.getDefault().getPreferredIconSize();
        });
    }

    /** Second start: the compact mode is on since the first. */
    public Boolean compactStart() throws Exception {
        int now = onEdt(() -> UIManager.getInt("Tree.rowHeight"));
        int normal = onEdt(() -> UIManager.getLookAndFeelDefaults().getInt("Tree.rowHeight"));
        int icons = onEdt(() -> org.openide.awt.ToolbarPool.getDefault().getPreferredIconSize());
        boolean rows = waitFor(() -> { // of the explorer, as painted
            javax.swing.JTree tree = shown((Container) main(), javax.swing.JTree.class);
            return tree != null && tree.getRowCount() > 0 && tree.getRowHeight() == now;
        });
        snapshot(main(), "compact-start.png");
        onEdt(() -> {
            Settings.prefs().remove("compactMode");
            return null;
        });
        boolean back = waitFor(() -> org.openide.awt.ToolbarPool.getDefault().getPreferredIconSize() == 24);
        if (now >= normal || !rows || icons != 16 || !back) {
            throw new AssertionError("rows " + now + " of " + normal + ", in the explorer " + rows + ", icons " + icons + ", back " + back);
        }
        return true;
    }

    public Boolean compactForNextStart() throws Exception {
        onEdt(() -> {
            Settings.prefs().putBoolean("compactMode", true);
            return null;
        });
        return true;
    }

    public Boolean compact() throws Exception {
        String whole = parts();
        int before = onEdt(() -> UIManager.getInt("Tree.rowHeight"));
        onEdt(() -> {
            Settings.prefs().putBoolean("compactMode", true);
            return null;
        });
        boolean lower = waitFor(() -> UIManager.getInt("Tree.rowHeight") < before);
        Thread.sleep(1500);
        snapshot(main(), "compact.png");
        onEdt(() -> {
            Settings.prefs().remove("compactMode");
            return null;
        });
        boolean back = waitFor(() -> UIManager.getInt("Tree.rowHeight") == before);
        Thread.sleep(1500);
        snapshot(main(), "compact-back.png");
        String after = parts();
        if (!lower || !back || !after.equals(whole) || whole.contains("[]") || whole.contains("[0]")) {
            throw new AssertionError("rows " + before + ", compact " + lower + ", back " + back + "; " + whole + " / " + after);
        }
        return true;
    }
}
