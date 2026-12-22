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

    static FileObject java() {
        String dirs = System.getProperty(E2EScenario.PROP + ".projects");
        return FileUtil.toFileObject(FileUtil.normalizeFile(new File(dirs.split(";")[1], "src/main/java/demo/PaletteProbe.java")));
    }

    static void open(FileObject fo) throws Exception {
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

    /** A longer file outside of the projects. */
    static FileObject longJava() throws Exception {
        StringBuilder sb = new StringBuilder("package demo;\n\n/** For the outline. */\npublic class Outline {\n\n    private int counter;\n");
        for (int i = 0; i < 400; i++) {
            sb.append("\n    /** Number ").append(i).append(" */\n    public String method").append(i).append("(int value) {\n        counter += value * ")
                    .append(i).append(";\n        return \"text ").append(i).append("\" + Math.max(counter, value);\n    }\n");
        }
        File f = new File(new File(System.getProperty(E2EScenario.PROP)).getParentFile(), "Outline.java");
        java.nio.file.Files.writeString(f.toPath(), sb.append("}\n"));
        return FileUtil.toFileObject(FileUtil.normalizeFile(f));
    }

    private static EditorOutline outlineNow() {
        return shown((Container) main(), EditorOutline.class);
    }

    /** Words whose color in the outline is none of those the editor paints them with; also words that are not seen. */
    private static String wrongColors() throws Exception {
        return onEdt(() -> {
            javax.swing.text.JTextComponent editor = org.netbeans.api.editor.EditorRegistry.lastFocusedComponent();
            StringBuilder bad = new StringBuilder();
            for (String word : new String[] {"package", "Outline {", "counter;", "method0", "Number 5", "method200", "\"text 399", "max"}) {
                int at = editor.getText().replace("\r\n", "\n").indexOf(word);
                java.awt.Rectangle r = editor.modelToView2D(at).getBounds();
                r.width = editor.getFontMetrics(editor.getFont()).stringWidth(word.split(" ")[0]);
                java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(r.width, r.height, java.awt.image.BufferedImage.TYPE_INT_RGB);
                java.awt.Graphics2D g = img.createGraphics();
                g.translate(-r.x, -r.y);
                g.clipRect(r.x, r.y, r.width, r.height);
                editor.paint(g);
                g.dispose();
                Set<String> there = new HashSet<>();
                for (int x = 0; x < r.width; x++) {
                    for (int y = 0; y < r.height; y++) {
                        there.add(String.format("%06X", img.getRGB(x, y) & 0xFFFFFF));
                    }
                }
                String color = outlineNow().colorOf(word);
                if (!there.contains(color)) {
                    bad.append(word).append(" ").append(color).append("; ");
                }
            }
            return bad.toString();
        });
    }

    /** How far ten light touchpad events (a tenth of a notch each) scroll the editor, over the editor and over the outline. */
    private static String touchpad() throws Exception {
        return onEdt(() -> {
            javax.swing.text.JTextComponent editor = org.netbeans.api.editor.EditorRegistry.lastFocusedComponent();
            javax.swing.JViewport view = (javax.swing.JViewport) javax.swing.SwingUtilities.getAncestorOfClass(javax.swing.JViewport.class, editor);
            StringBuilder out = new StringBuilder();
            for (java.awt.Component over : new java.awt.Component[] {view.getParent(), outlineNow()}) {
                view.setViewPosition(new java.awt.Point(0, 0));
                for (int i = 0; i < 10; i++) {
                    over.dispatchEvent(new java.awt.event.MouseWheelEvent(over, java.awt.event.MouseEvent.MOUSE_WHEEL, System.currentTimeMillis(),
                            0, 20, 20, 0, 0, 0, false, java.awt.event.MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, 0, 0.1));
                }
                out.append(view.getViewPosition().y).append(' ');
            }
            view.setViewPosition(new java.awt.Point(0, 0));
            return out.toString().trim();
        });
    }

    public Boolean outline() throws Exception {
        open(longJava());
        String probe = waitForValue(() -> onEdt(() -> {
            EditorOutline o = outlineNow();
            return o == null ? "none" : o.probe(400);
        }), r -> r.matches("lines=2\\d{3} colors=([5-9]|\\d\\d+) preview=true .*"));
        String wrong = waitForValue(ViewModeSteps::wrongColors, String::isEmpty);
        Thread.sleep(500);
        snapshot(main(), "outline-preview.png");
        onEdt(() -> {
            outlineNow().probeEnd();
            return null;
        });
        snapshot(main(), "outline.png");
        String touchpad = touchpad();
        StringBuilder themes = new StringBuilder();
        for (int i = 0; i < 2; i++) { // another theme: at once, without touching the editor
            switchTheme();
            long start = System.currentTimeMillis();
            String left = waitForValue(ViewModeSteps::wrongColors, String::isEmpty);
            long ms = System.currentTimeMillis() - start;
            System.err.println("E2E outline in the new colors after ms: " + ms);
            snapshot(main(), "outline-theme-" + i + ".png");
            if (!left.isEmpty() || ms > 3000) {
                themes.append(ms).append(" ms: ").append(left).append(" | ");
            }
        }
        String touchpadAfter = touchpad();
        String[] way = touchpad.split(" ");
        if (way[0].equals("0") || !way[0].equals(way[1]) || !touchpad.equals(touchpadAfter)) {
            themes.append("touchpad over editor and outline: ").append(touchpad).append(", after the theme: ").append(touchpadAfter);
        }
        onEdt(() -> {
            Settings.prefs().putBoolean(EditorOutline.SHOWN, false);
            return null;
        });
        boolean off = waitFor(() -> outlineNow() == null);
        onEdt(() -> {
            Settings.prefs().remove(EditorOutline.SHOWN);
            return null;
        });
        boolean on = waitFor(() -> outlineNow() != null);
        open(java());
        if (!probe.contains("preview=true") || !wrong.isEmpty() || themes.length() > 0 || !off || !on) {
            throw new AssertionError(probe + ", other colors than the editor: " + wrong + ", after the theme: " + themes + ", switched off " + off
                    + ", on again " + on);
        }
        return true;
    }

    static void caretAt(javax.swing.text.JTextComponent editor, String text) throws Exception {
        onEdt(() -> {
            int at = editor.getText().replace("\r\n", "\n").indexOf(text);
            editor.setCaretPosition(at);
            editor.scrollRectToVisible(editor.modelToView2D(at).getBounds());
            return null;
        });
    }

    /** The method at the cursor keeps its colors, the rest is dim; the cursor moves, the part moves along. */
    public Boolean focusMode() throws Exception {
        open(longJava());
        waitFor(() -> { // on the EDT
            javax.swing.text.JTextComponent e = org.netbeans.api.editor.EditorRegistry.lastFocusedComponent();
            return e != null && e.getDocument().getLength() > 10_000;
        });
        javax.swing.text.JTextComponent editor = onEdt(() -> org.netbeans.api.editor.EditorRegistry.lastFocusedComponent());
        caretAt(editor, "counter += value * 200;");
        onEdt(() -> {
            Settings.prefs().putBoolean(io.github.chris2011.netbeans.plugins.vscodelook.focus.FocusMode.KEY, true);
            return null;
        });
        String part = waitForValue(() -> {
            if (onEdt(editor::getCaretPosition) == 0) { // NetBeans sets it when the editor is ready, after ours
                caretAt(editor, "counter += value * 200;");
                Thread.sleep(300);
            }
            return onEdt(() -> io.github.chris2011.netbeans.plugins.vscodelook.focus.FocusMode.probe(editor));
        }, p -> p.contains("method200("));
        Thread.sleep(800);
        snapshot(main(), "focus-mode.png");
        caretAt(editor, "public String method5("); // the line where the method begins is in it, too
        String moved = waitForValue(() -> onEdt(() -> io.github.chris2011.netbeans.plugins.vscodelook.focus.FocusMode.probe(editor)),
                p -> p.contains("method5("));
        onEdt(() -> {
            Settings.prefs().remove(io.github.chris2011.netbeans.plugins.vscodelook.focus.FocusMode.KEY);
            return null;
        });
        String off = waitForValue(() -> onEdt(() -> io.github.chris2011.netbeans.plugins.vscodelook.focus.FocusMode.probe(editor)), String::isEmpty);
        open(java());
        if (!part.contains("public String method200(int value) {") || part.contains("method199(") || part.contains("method201(")
                || !moved.contains("method5(") || moved.contains("method200(") || !off.isEmpty()) {
            throw new AssertionError("in focus: [" + part + "], after the cursor moved: [" + moved + "], switched off: [" + off + "]");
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
            StringBuilder rows = new StringBuilder(tree == null ? "none" : String.valueOf(tree.getRowCount()));
            for (int i = 0; tree != null && i < tree.getRowCount(); i++) {
                rows.append(" ").append(tree.getPathForRow(i).getLastPathComponent());
            }
            return "line numbers " + widths + ", rows " + rows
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
        source();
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

    /** The Java file in its editor, and the explorer with its projects. */
    private static void source() throws Exception {
        open(java());
        onEdt(() -> {
            SideBar.show("explorer", false);
            return null;
        });
        waitForValue(ViewModeSteps::parts, p -> !p.contains("[]") && !p.contains("[0]") && p.contains(" b 1"));
        onEdt(() -> {
            shown((Container) main(), javax.swing.JTree.class).expandRow(0); // what is open has to stay open
            return null;
        });
        waitForValue(ViewModeSteps::parts, p -> p.contains("Source Packages") && p.contains("Project Files"));
        Thread.sleep(2000);
    }

    /** Background of the editor and of the side bar's tree, as brightness from 0 to 255. */
    private static int[] brightness() throws Exception {
        return onEdt(() -> {
            java.awt.Component text = org.netbeans.api.editor.EditorRegistry.lastFocusedComponent();
            java.awt.Component tree = shown((Container) main(), javax.swing.JTree.class);
            return new int[] {light(text), light(tree)};
        });
    }

    private static int light(Component c) {
        java.awt.Color x = c == null ? java.awt.Color.GRAY : c.getBackground();
        return (x.getRed() + x.getGreen() + x.getBlue()) / 3;
    }

    /** Dark to light and back, without a restart and without losing anything. */
    public Boolean themeSwitch() throws Exception {
        source();
        String whole = parts();
        Set<String> windows = openWindows();
        boolean dark = onEdt(() -> io.github.chris2011.netbeans.plugins.vscodelook.common.Colors.isDark());
        StringBuilder bad = new StringBuilder();
        StringBuilder times = new StringBuilder();
        java.util.concurrent.atomic.AtomicReference<String> seen = new java.util.concurrent.atomic.AtomicReference<>("");
        javax.swing.Timer progress = new javax.swing.Timer(50, e -> { // what the status bar tells meanwhile
            org.netbeans.modules.progress.spi.InternalHandle h = org.netbeans.modules.progress.spi.Controller.getDefault().getModel().getSelectedHandle();
            if (h != null && h.getDisplayName().startsWith("Switching to the ") && seen.get().isEmpty()) {
                seen.set(h.getDisplayName());
                javax.swing.Timer picture = new javax.swing.Timer(400, e1 -> {
                    javax.swing.JRootPane root = ((javax.swing.JFrame) main()).getRootPane();
                    java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(root.getWidth(), root.getHeight(),
                            java.awt.image.BufferedImage.TYPE_INT_RGB);
                    root.paint(img.createGraphics());
                    try {
                        javax.imageio.ImageIO.write(img, "png", new File(new File(System.getProperty(E2EScenario.PROP)).getParentFile(),
                                "theme-progress.png"));
                    } catch (java.io.IOException ex) {
                        throw new java.io.UncheckedIOException(ex);
                    }
                });
                picture.setRepeats(false);
                picture.start();
            }
        });
        progress.start();
        for (int i = 0; i < 2; i++) {
            boolean want = i == 1 ? dark : !dark;
            long stuck = switchTheme();
            if (stuck > 1500) {
                bad.append("the IDE did not answer for ").append(stuck).append(" ms; ");
            }
            times.append(stuck).append(' ');
            Thread.sleep(1000);
            System.gc(); // nodes are held weakly: what a tree shows must stay
            Thread.sleep(1500);
            int[] b = brightness();
            boolean is = onEdt(() -> io.github.chris2011.netbeans.plugins.vscodelook.common.Colors.isDark());
            if (is != want || b[0] < 128 != want || b[1] < 128 != want) {
                bad.append(want ? "dark" : "light").append(": theme dark=").append(is).append(", editor ").append(b[0]).append(", tree ")
                        .append(b[1]).append("; ");
            }
            snapshot(main(), "theme-" + (want ? "dark" : "light") + ".png");
            if (!parts().equals(whole)) {
                bad.append(whole).append(" / ").append(parts()).append("; ");
            }
        }
        progress.stop();
        System.err.println("E2E theme switch, longest without an answer in ms: " + times + ", progress: " + seen.get());
        if (seen.get().isEmpty()) {
            bad.append("no progress shown; ");
        }
        Set<String> after = openWindows();
        if (bad.length() > 0 || !after.containsAll(windows)) {
            throw new AssertionError(bad + "windows " + windows + " / " + after);
        }
        return true;
    }

    public Boolean zoom() throws Exception {
        source();
        String whole = parts();
        String normal = sizes();
        onEdt(() -> {
            Settings.prefs().putInt("zoom", 150);
            return null;
        });
        String large = waitForValue(ViewModeSteps::sizes, s -> !s.equals(normal));
        Thread.sleep(1500);
        large = sizes();
        snapshot(main(), "zoom-150.png");
        onEdt(() -> {
            io.github.chris2011.netbeans.plugins.vscodelook.theme.Zoom.step(0);
            return null;
        });
        String back = waitForValue(ViewModeSteps::sizes, normal::equals);
        Thread.sleep(1500);
        snapshot(main(), "zoom-100.png");
        String after = parts();
        if (!normal.equals("font 14.0, activity bar 48, row 22, editor 0") || !large.startsWith("font 21.0, activity bar 72, row ")
                || large.contains("row 22,") || large.endsWith("editor 0") || !back.equals(normal) || !after.equals(whole)) {
            throw new AssertionError(normal + " -> " + large + " -> " + back + "; " + whole + " / " + after);
        }
        return true;
    }

    private static String sizes() throws Exception {
        return onEdt(() -> {
            Object zoom = org.netbeans.api.editor.EditorRegistry.lastFocusedComponent().getClientProperty("text-zoom");
            return "font " + UIManager.getFont("Label.font").getSize2D() + ", activity bar "
                    + io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar.installed().getWidth() + ", row "
                    + shown((Container) main(), javax.swing.JTree.class).getRowHeight() + ", editor " + (zoom == null ? 0 : zoom);
        });
    }
}
