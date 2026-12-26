package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import javax.swing.JPopupMenu;
import java.util.Arrays;
import java.util.List;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.SectionLayout;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar;
import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar;
import io.github.chris2011.netbeans.plugins.vscodelook.focus.FocusMode;
import io.github.chris2011.netbeans.plugins.vscodelook.navigator.GoToSymbol;
import io.github.chris2011.netbeans.plugins.vscodelook.navigator.NavigatorView;
import io.github.chris2011.netbeans.plugins.vscodelook.panel.Toasts;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.tabs.PinnedArea;
import io.github.chris2011.netbeans.plugins.vscodelook.tabs.PinnedTabs;
import io.github.chris2011.netbeans.plugins.vscodelook.tabs.UnsavedTabs;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.WorkspaceColors;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.io.File;
import java.nio.file.Files;
import javax.swing.Action;
import javax.swing.RootPaneContainer;
import javax.swing.text.JTextComponent;
import org.netbeans.api.editor.EditorRegistry;
import org.netbeans.api.editor.fold.FoldHierarchy;
import org.netbeans.api.editor.fold.FoldUtilities;
import org.openide.awt.Actions;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.util.ContextAwareAction;
import org.openide.util.Exceptions;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/** Editor tabs, floating Navigator, workspace colors, focus mode without folds, exceptions as toasts (SPEC.md 2z). */
final class TabSteps extends E2ESupport {

    private static Window main() {
        return WindowManager.getDefault().getMainWindow();
    }

    static FileObject file(String name, String text) throws Exception {
        File f = new File(new File(System.getProperty(E2EScenario.PROP)).getParentFile(), name);
        Files.writeString(f.toPath(), text);
        return FileUtil.toFileObject(FileUtil.normalizeFile(f));
    }

    private static JTextComponent editor(String text) throws Exception {
        waitFor(() -> {
            JTextComponent e = EditorRegistry.lastFocusedComponent();
            return e != null && e.getText().contains(text);
        });
        return onEdt(() -> EditorRegistry.lastFocusedComponent());
    }

    public Boolean focusEverywhere() throws Exception {
        String[][] all = {{"focus.go", "package main\n\nfunc one() {\n\tprintln(1)\n}\n\nfunc two() {\n\tprintln(2)\n}\n", "println(2)",
            "func two() {\n\tprintln(2)\n}\n"},
            {"Focus.cs", "class A\n{\n    void One()\n    {\n        Run(1);\n    }\n\n    void Two()\n    {\n        Run(2);\n    }\n}\n", "Run(2)",
                "    void Two()\n    {\n        Run(2);\n    }\n"}};
        StringBuilder bad = new StringBuilder();
        onEdt(() -> {
            Settings.prefs().putBoolean(FocusMode.KEY, true);
            return null;
        });
        try {
            for (String[] f : all) {
                ViewModeSteps.open(file(f[0], f[1]));
                JTextComponent e = editor(f[2]);
                ViewModeSteps.caretAt(e, f[2]);
                String part = waitForValue(() -> onEdt(() -> FocusMode.probe(e)), f[3]::equals);
                Thread.sleep(300);
                snapshot(main(), "focus-" + f[0] + ".png");
                if (!part.equals(f[3])) {
                    bad.append(f[0]).append(": [").append(part).append("] ");
                }
            }
        } finally {
            onEdt(() -> {
                Settings.prefs().remove(FocusMode.KEY);
                return null;
            });
        }
        if (bad.length() > 0) {
            throw new AssertionError(bad);
        }
        return true;
    }

    private static int foldsOf(JTextComponent e) {
        int[] n = {0};
        e.getDocument().render(() -> {
            FoldHierarchy h = FoldHierarchy.get(e);
            h.lock();
            try {
                n[0] = FoldUtilities.findRecursive(h.getRootFold()).size();
            } finally {
                h.unlock();
            }
        });
        return n[0];
    }

    public Boolean folds() throws Exception {
        String dirs = System.getProperty(E2EScenario.PROP + ".projects");
        StringBuilder out = new StringBuilder();
        for (String folder : new String[] {"main", "test"}) {
            File f = new File(dirs.split(";")[1], "src/" + folder + "/java/demo/Folds" + folder + "Test.java");
            f.getParentFile().mkdirs();
            Files.writeString(f.toPath(), "package demo;\n\nimport java.util.List;\nimport java.util.Map;\n\n/** Doc. */\npublic class Folds" + folder
                    + "Test {\n\n    @Deprecated\n    public void one() {\n        List.of();\n    }\n\n    @Deprecated\n    public void two() {\n        List.of();\n    }\n}\n");
            long start = System.currentTimeMillis();
            ViewModeSteps.open(FileUtil.toFileObject(FileUtil.normalizeFile(f)));
            JTextComponent e = editor("class Folds" + folder);
            waitFor(() -> foldsOf(e) >= 4);
            out.append(onEdt(() -> foldsOf(e))).append(' ');
            java.util.logging.Logger.getLogger(TabSteps.class.getName()).info("E2E folds in " + folder + " after " + (System.currentTimeMillis() - start) + " ms");
        }
        snapshot(main(), "folds-test.png");
        String[] n = out.toString().trim().split(" ");
        if (Integer.parseInt(n[0]) < 4 || !n[0].equals(n[1])) { // imports, comment, methods
            throw new AssertionError("folds in src/main and src/test: " + out);
        }
        return true;
    }

    private static TopComponent active() {
        return TopComponent.getRegistry().getActivated();
    }

    private static String menuName(TopComponent tc) {
        for (Action a : tc.getActions()) {
            if (a instanceof ContextAwareAction && a.getClass().getName().endsWith(".PinTab")) {
                return String.valueOf(((ContextAwareAction) a).createContextAwareInstance(tc.getLookup()).getValue(Action.NAME));
            }
        }
        return "not in the menu";
    }

    public Boolean pinned() throws Exception {
        java.util.prefs.Preferences windows = org.openide.util.NbPreferences.root().node("org/netbeans/core/windows");
        String sort = windows.get("editor.sort.tabs", "None");
        windows.put("editor.sort.tabs", "None");
        onEdt(() -> { // the copied profile may have pinned ones
            new java.util.ArrayList<>(TopComponent.getRegistry().getOpened()).forEach(tc -> PinnedTabs.set(tc, false));
            return null;
        });
        try {
            pinnedAtTheLeft();
            for (String by : new String[] {"FullFilePath", "FileName"}) {
                windows.put("editor.sort.tabs", by);
                pinnedSorted();
                if (!by.equals(windows.get("editor.sort.tabs", ""))) {
                    throw new AssertionError("NetBeans' option is " + windows.get("editor.sort.tabs", "") + ", was " + by);
                }
            }
            return true;
        } finally {
            windows.put("editor.sort.tabs", sort);
        }
    }

    /** The tabs of this test in their order, pinned ones with a star. */
    private static String order(TopComponent tc) {
        StringBuilder out = new StringBuilder();
        boolean others = false;
        for (TopComponent t : WindowManager.getDefault().getOpenedTopComponents(WindowManager.getDefault().findMode(tc))) {
            DataObject d = t.getLookup().lookup(DataObject.class);
            String name = d == null ? "" : d.getPrimaryFile().getName();
            others |= !PinnedTabs.isPinned(t);
            if (name.startsWith("Sorted")) {
                out.append(name.substring(6)).append(PinnedTabs.isPinned(t) ? others ? "(not at the left)" : "*" : "").append(' ');
            }
        }
        return out.toString().trim();
    }

    /** NetBeans sorts the tabs: the pinned ones among themselves, and the others. */
    private void pinnedSorted() throws Exception {
        java.util.Map<String, TopComponent> tabs = new java.util.TreeMap<>();
        for (String name : new String[] {"D", "B", "A", "C"}) {
            ViewModeSteps.open(file("Sorted" + name + ".txt", name + "\n"));
            tabs.put(name, onEdt(TabSteps::active));
        }
        TopComponent any = tabs.get("A");
        StringBuilder is = new StringBuilder(onEdt(() -> order(any)));
        for (String name : new String[] {"D", "B"}) {
            onEdt(() -> {
                PinnedTabs.set(tabs.get(name), true);
                return null;
            });
            is.append(" | ").append(waitForValue(() -> onEdt(() -> order(any)), t -> t.contains(name + "*")));
        }
        ViewModeSteps.open(file("SortedAa.txt", "Aa\n")); // NetBeans sorts all tabs again
        TopComponent last = onEdt(TabSteps::active);
        is.append(" | ").append(waitForValue(() -> onEdt(() -> order(any)), "B* D* A Aa C"::equals));
        boolean active = onEdt(() -> last == active());
        // their area is beside the others, stays when those are scrolled, and a click there does not scroll them
        String area = waitForValue(() -> onEdt(() -> PinnedArea.probe(any)), "[SortedB, SortedD] at the left, without width 2"::equals);
        onEdt(() -> {
            PinnedArea.scrollToEnd(any);
            return null;
        });
        int scrolled = onEdt(() -> PinnedArea.scrolled(any));
        onEdt(() -> {
            PinnedArea.press(any, 1);
            return null;
        });
        boolean pressed = waitFor(() -> active() == tabs.get("D"));
        Thread.sleep(500);
        snapshot(main(), "tab-pinned-sorted.png");
        int after = onEdt(() -> PinnedArea.scrolled(any));
        onEdt(() -> {
            PinnedArea.wheel(any, -0.05); // a touchpad: a few pixels, not a whole tab
            return null;
        });
        int fine = after - onEdt(() -> PinnedArea.scrolled(any));
        if (after > 0 && (fine < 1 || fine > 15)) {
            throw new AssertionError("a small move of the touchpad scrolls the tabs by " + fine + " of " + after);
        }
        onEdt(last::close);
        is.append(" | ").append(waitForValue(() -> onEdt(() -> order(any)), "B* D* A C"::equals));
        for (String name : new String[] {"B", "D"}) {
            onEdt(() -> {
                PinnedTabs.set(tabs.get(name), false);
                return null;
            });
            is.append(" | ").append(waitForValue(() -> onEdt(() -> order(any)), t -> !t.contains(name + "*")));
        }
        String gone = waitForValue(() -> onEdt(() -> PinnedArea.probe(any)), "[] hidden, without width 0"::equals);
        onEdt(() -> {
            tabs.values().forEach(TopComponent::close);
            return null;
        });
        String expected = "A B C D | D* A B C | B* D* A C | B* D* A Aa C | B* D* A C | D* A B C | A B C D";
        if (!expected.equals(is.toString()) || !active) {
            throw new AssertionError("tabs " + is + ", expected " + expected + ", the opened one is active " + active);
        }
        if (!"[SortedB, SortedD] at the left, without width 2".equals(area) || !"[] hidden, without width 0".equals(gone) || !pressed || after != scrolled) {
            throw new AssertionError("area " + area + ", without pinned tabs " + gone + ", a click selects " + pressed + ", scrolled " + scrolled + " then " + after);
        }
    }

    private Boolean pinnedAtTheLeft() throws Exception {
        ViewModeSteps.open(ViewModeSteps.java());
        FileObject second = file("Pinned.txt", "pinned\n");
        ViewModeSteps.open(second);
        TopComponent tc = onEdt(TabSteps::active);
        int before = onEdt(tc::getTabPosition);
        String pinName = onEdt(() -> menuName(tc));
        onEdt(() -> {
            PinnedTabs.set(tc, true);
            return null;
        });
        boolean left = waitFor(() -> tc.getTabPosition() == 0);
        String unpinName = onEdt(() -> menuName(tc));
        int width = onEdt(() -> tc.getIcon().getWidth(null));
        Thread.sleep(500);
        snapshot(main(), "tab-pinned.png");
        Action close = Actions.forID("Window", "org.netbeans.core.windows.actions.CloseWindowAction");
        onEdt(() -> {
            if (close.isEnabled()) { // as its shortcut does
                close.actionPerformed(new ActionEvent(tc, ActionEvent.ACTION_PERFORMED, ""));
            }
            return null;
        });
        Thread.sleep(500);
        boolean stays = onEdt(tc::isOpened);
        // closed with its project, opened again: still pinned
        onEdt(tc::close);
        ViewModeSteps.open(second);
        TopComponent again = onEdt(TabSteps::active);
        boolean restored = waitFor(() -> PinnedTabs.isPinned(again) && again.getTabPosition() == 0);
        onEdt(() -> {
            PinnedTabs.set(again, false);
            return null;
        });
        boolean free = onEdt(() -> close.isEnabled() && !PinnedTabs.isPinned(again) && again.getClientProperty(TopComponent.PROP_CLOSING_DISABLED) == null
                && second.getAttribute("vscodelook.pinned") == null);
        onEdt(again::close);
        if (before == 0 || !left || !stays || !restored || !free || width <= 20 || !"Pin Tab".equals(pinName) || !"Unpin Tab".equals(unpinName)) {
            throw new AssertionError("position before " + before + ", at the left " + left + ", stays open " + stays + ", pinned after opening again "
                    + restored + ", free after " + free + ", icon " + width + ", menu " + pinName + "/" + unpinName);
        }
        return true;
    }

    public Boolean unsaved() throws Exception {
        FileObject f = file("Unsaved.txt", "text\n");
        ViewModeSteps.open(f);
        JTextComponent e = editor("text");
        String clean = onEdt(() -> String.valueOf(UnsavedTabs.probe().contains(f.getNameExt())));
        onEdt(() -> {
            e.getDocument().insertString(0, "new ", null);
            return null;
        });
        String dirty = waitForValue(() -> onEdt(() -> String.valueOf(UnsavedTabs.probe().contains(f.getNameExt()))), "true"::equals);
        Thread.sleep(500);
        snapshot(main(), "tab-unsaved.png");
        switchTheme();
        String light = waitForValue(() -> onEdt(() -> String.valueOf(UnsavedTabs.probe().contains(f.getNameExt()))), "true"::equals);
        Thread.sleep(500);
        snapshot(main(), "tab-unsaved-light.png");
        switchTheme();
        DataObject.find(f).getLookup().lookup(org.openide.cookies.SaveCookie.class).save();
        String saved = waitForValue(() -> onEdt(() -> String.valueOf(UnsavedTabs.probe().contains(f.getNameExt()))), "false"::equals);
        onEdt(() -> active().close());
        if (!"false".equals(clean) || !"true".equals(dirty) || !"true".equals(light) || !"false".equals(saved)) {
            throw new AssertionError("dot before " + clean + ", changed " + dirty + ", other theme " + light + ", saved " + saved);
        }
        return true;
    }

    private static String errors() {
        return String.valueOf(Toasts.shown().stream().filter(t -> t.contains("Exception")).count());
    }

    private static JPopupMenu symbols() {
        return Arrays.stream(javax.swing.MenuSelectionManager.defaultManager().getSelectedPath()).filter(JPopupMenu.class::isInstance)
                .map(JPopupMenu.class::cast).filter(p -> "navigator.symbols".equals(p.getName())).findFirst().orElse(null);
    }

    private static String line(JTextComponent e) {
        int at = e.getCaretPosition();
        String text = e.getText().replace("\r\n", "\n");
        return text.substring(at, Math.min(text.length(), text.indexOf('\n', at)));
    }

    public Boolean goToSymbol() throws Exception {
        String errors = onEdt(TabSteps::errors);
        ViewModeSteps.open(ViewModeSteps.longJava());
        JTextComponent e = editor("class Outline");
        NavigatorView w = onEdt(GoToSymbol::open);
        String all = waitForValue(() -> onEdt(() -> w.probe("")), t -> t.contains("method399"));
        boolean same = onEdt(() -> w.probe("").equals(w.original()));
        Thread.sleep(500);
        snapshot(onEdt(() -> javax.swing.SwingUtilities.getWindowAncestor(symbols())), "go-to-symbol.png");
        String some = onEdt(() -> w.probe("MTHD37"));
        int off = onEdt(() -> { // from the middle of the window
            JPopupMenu p = symbols();
            java.awt.Point at = p.getLocationOnScreen();
            java.awt.Rectangle in = main().getBounds();
            return Math.abs(at.x + p.getWidth() / 2 - in.x - in.width / 2) + Math.abs(at.y + p.getHeight() / 2 - in.y - in.height / 2);
        });
        Thread.sleep(500);
        snapshot(onEdt(() -> javax.swing.SwingUtilities.getWindowAncestor(symbols())), "go-to-symbol-filter.png");
        List<String> names = Arrays.stream(some.split("\n")).map(r -> r.replaceAll("<[^>]*>", "").replaceAll("\\(.*", "").trim())
                .collect(java.util.stream.Collectors.toList());
        String next = names.get(names.indexOf("method37") + 1); // method37 matches best and is selected
        onEdt(() -> {
            w.press(KeyEvent.VK_DOWN);
            w.press(KeyEvent.VK_ENTER);
            return null;
        });
        boolean closed = onEdt(() -> symbols() == null);
        String there = waitForValue(() -> onEdt(() -> line(e)), t -> t.contains(next + "("));
        int rows = some.split("\n").length;
        if (!all.contains("method399") || !same || rows != 23 || !some.contains("><b>37</b><") || off > 60 || !closed
                || !there.contains(next + "(")
                || !errors.equals(onEdt(TabSteps::errors))) {
            throw new AssertionError("all: " + all.length() + " characters, as NetBeans' " + same + ", filtered " + rows + ": " + some + ", " + off
                    + " px from the middle, closed " + closed + ", cursor at [" + there + "], exceptions " + errors + " then " + onEdt(TabSteps::errors));
        }
        return true;
    }

    /** Ctrl+Shift+F12 and Ctrl+F12 in a Java file open the list, not the Navigator; File Members also for a file of a tree. */
    public Boolean members() throws Exception {
        String errors = onEdt(TabSteps::errors);
        ViewModeSteps.open(ViewModeSteps.longJava());
        JTextComponent e = editor("class Outline");
        click(item("explorer"));
        waitFor(() -> SideBar.isShowing("explorer"));
        StringBuilder bad = new StringBuilder();
        for (String key : new String[] {"SD-F12", "D-F12"}) {
            onEdt(() -> e.requestFocusInWindow());
            onEdt(() -> {
                FileUtil.getConfigObject("Shortcuts/" + key + ".shadow", javax.swing.Action.class)
                        .actionPerformed(new ActionEvent(e, ActionEvent.ACTION_PERFORMED, ""));
                return null;
            });
            if (!waitFor(() -> symbols() != null)) {
                bad.append(key).append(" opens no list; ");
            }
            Thread.sleep(1000); // NetBeans' action went on later
            if (onEdt(() -> SideBar.isShowing("navigator") || io.github.chris2011.netbeans.plugins.vscodelook.common.Windows.opened("navigatorTC") != null)) {
                bad.append(key).append(" opens the Navigator; ");
            }
            onEdt(() -> {
                javax.swing.MenuSelectionManager.defaultManager().clearSelectedPath();
                return null;
            });
        }
        org.openide.loaders.DataObject other = org.openide.loaders.DataObject.find(
                FileUtil.toFileObject(new File(projectB(), "src/main/java/demo/PaletteProbe.java")));
        NavigatorView w = onEdt(() -> GoToSymbol.open(other, ((RootPaneContainer) main()).getRootPane()));
        String probe = waitForValue(() -> onEdt(() -> w.state() + "\n" + w.probe("")), t -> t.lines().count() > 1);
        onEdt(() -> {
            javax.swing.MenuSelectionManager.defaultManager().clearSelectedPath();
            return null;
        });
        String after = onEdt(TabSteps::errors);
        if (bad.length() > 0 || !probe.startsWith("PaletteProbe.java") || probe.lines().count() < 2 || !errors.equals(after)) {
            throw new AssertionError(bad + "file of a tree [" + probe + "], exceptions " + errors + " then " + after);
        }
        return true;
    }

    private static NavigatorView navigator() {
        return (NavigatorView) SectionLayout.open(ProjectScope.MAIN, "navigator.symbols");
    }

    private static List<String> column() {
        return Arrays.stream(WindowManager.getDefault().getOpenedTopComponents(WindowManager.getDefault().findMode("vscodeSideBar")))
                .map(org.openide.windows.TopComponent::getName).collect(java.util.stream.Collectors.toList());
    }

    public Boolean navigatorView() throws Exception {
        String errors = onEdt(TabSteps::errors);
        ViewModeSteps.open(ViewModeSteps.longJava());
        editor("class Outline");
        click(item("explorer"));
        waitFor(() -> SideBar.isShowing("explorer"));
        StringBuilder bad = new StringBuilder();
        click(item("navigator"));
        if (!waitFor(() -> SideBar.isShowing("navigator") && !SideBar.isShowing("explorer"))) {
            bad.append("does not replace the Explorer; ");
        }
        String java = waitForValue(() -> onEdt(() -> navigator().state() + "\n" + navigator().probe("")), t -> t.contains("method399"));
        Thread.sleep(500);
        snapshot(main(), "navigator-view.png");
        String some = onEdt(() -> navigator().probe("MTHD37"));
        snapshot(main(), "navigator-view-filter.png");
        onEdt(() -> navigator().probe(""));
        List<String> column = onEdt(TabSteps::column);
        // another kind of file: follows the editor
        ViewModeSteps.open(FileUtil.toFileObject(new File(projectB(), "pom.xml")));
        String xml = waitForValue(() -> onEdt(() -> navigator().state() + "\n" + navigator().probe("")), t -> t.contains("ArtifactId"));
        // as the other sections: into another view and back
        try {
            onEdt(() -> {
                SectionLayout.move("navigator.symbols", "explorer", 1);
                SideBar.show("explorer", false);
                return null;
            });
            boolean moved = waitFor(() -> SideBar.get().sectionKeys("explorer").contains("navigator.symbols"));
            String there = waitForValue(() -> onEdt(() -> navigator().state()), t -> t.startsWith("pom.xml"));
            Thread.sleep(500);
            snapshot(main(), "navigator-in-explorer.png");
            if (!moved || !there.startsWith("pom.xml")) {
                bad.append("moved into the Explorer ").append(moved).append(", shows ").append(there).append("; ");
            }
        } finally {
            onEdt(() -> {
                SectionLayout.move("navigator.symbols", "navigator", 0);
                SideBar.show("explorer", false);
                return null;
            });
        }
        // NetBeans' own command
        onEdt(() -> {
            FileUtil.getConfigObject("Actions/Window/org-netbeans-modules-navigator-ShowNavigatorAction.instance", javax.swing.Action.class)
                    .actionPerformed(new ActionEvent(main(), ActionEvent.ACTION_PERFORMED, ""));
            return null;
        });
        boolean command = waitFor(() -> SideBar.isShowing("navigator"));
        // Debugging alone in the column, too
        click(ActivityBar.TOP.stream().filter(i -> "debuggingView".equals(i.windowId)).findFirst().orElseThrow());
        waitFor(() -> column().size() == 1 && !column().contains("Navigator"));
        List<String> debug = onEdt(TabSteps::column);
        click(item("explorer"));
        waitFor(() -> SideBar.isShowing("explorer"));
        onEdt(() -> active().close());
        if (!java.startsWith("Outline") || !java.contains(" panel") || !java.contains("method399") || some.split("\n").length != 23 || !xml.startsWith("pom.xml panel")
                || !column.equals(List.of("Navigator")) || !command || debug.size() != 1 || !errors.equals(onEdt(TabSteps::errors))) {
            bad.append("java [").append(java, 0, Math.min(80, java.length())).append("], filtered ").append(some).append(", xml [").append(xml, 0, Math.min(80, xml.length()))
                    .append("], column ").append(column).append(", then ").append(debug).append(", command ").append(command)
                    .append(", exceptions ").append(errors).append(" then ").append(onEdt(TabSteps::errors));
        }
        if (bad.length() > 0) {
            throw new AssertionError(bad.toString());
        }
        return true;
    }

    private static String colors() {
        javax.swing.JRootPane root = ((RootPaneContainer) main()).getRootPane();
        return root.getClientProperty("JRootPane.titleBarBackground") + " " + WorkspaceColors.of(root);
    }

    private static void main(boolean colored) throws Exception {
        onEdt(() -> {
            Settings.prefs().putBoolean(WorkspaceColors.MAIN, colored);
            return null;
        });
    }

    /** The two options are on and off by themselves, and a color is on the window while its item is armed. */
    private static void menu(StringBuilder bad, String automatic) throws Exception {
        onEdt(() -> {
            WorkspaceColors.choose(ProjectScope.MAIN, null);
            new io.github.chris2011.netbeans.plugins.vscodelook.theme.WorkspaceColorAction().actionPerformed(null);
            return null;
        });
        waitForValue(() -> onEdt(TabSteps::colors), automatic::equals);
        javax.swing.JPopupMenu menu = onEdt(() -> (javax.swing.JPopupMenu) javax.swing.MenuSelectionManager.defaultManager().getSelectedPath()[0]);
        java.util.Map<String, javax.swing.JMenuItem> items = new java.util.HashMap<>();
        onEdt(() -> {
            for (java.awt.Component c : menu.getComponents()) {
                if (c instanceof javax.swing.JMenuItem) {
                    items.put(((javax.swing.JMenuItem) c).getText(), (javax.swing.JMenuItem) c);
                }
            }
            items.get("Red").setArmed(true);
            return null;
        });
        String red = onEdt(TabSteps::colors);
        Thread.sleep(500);
        snapshot(main(), "workspace-color-menu.png");
        javax.swing.JMenuItem every = items.get("Automatic for Every Window");
        javax.swing.JMenuItem noMain = items.get("No Color for the Main Window");
        onEdt(() -> {
            items.get("Red").setArmed(false);
            if (!every.isSelected()) {
                every.doClick(0);
            }
            noMain.doClick(0);
            return null;
        });
        String both = waitForValue(() -> onEdt(TabSteps::colors), "null null"::equals);
        if (red.equals(automatic) || !both.equals("null null") || !every.isSelected() || !noMain.isSelected()
                || !"auto".equals(Settings.prefs().get(WorkspaceColors.KEY, "auto")) || Settings.prefs().getBoolean(WorkspaceColors.MAIN, true)) {
            bad.append("menu: red ").append(red).append(", both options ").append(both).append(every.isSelected()).append(noMain.isSelected()).append("; ");
        }
        onEdt(() -> {
            menu.setVisible(false);
            Settings.prefs().remove(WorkspaceColors.MAIN);
            return null;
        });
        waitForValue(() -> onEdt(TabSteps::colors), automatic::equals);
    }

    public Boolean workspaceColors() throws Exception {
        org.netbeans.api.project.ui.OpenProjects.getDefault().open(new org.netbeans.api.project.Project[] {
            io.github.chris2011.netbeans.plugins.vscodelook.project.OpenProjectAction.findProject(projectB())}, false); // a color comes from a project
        String automatic = waitForValue(() -> onEdt(TabSteps::colors), t -> !t.contains("null"));
        StringBuilder bad = new StringBuilder();
        String none = "";
        try {
            for (int i = 0; i < 2; i++) { // both themes
                onEdt(() -> {
                    WorkspaceColors.choose(ProjectScope.MAIN, "#A34A12");
                    return null;
                });
                String own = waitForValue(() -> onEdt(TabSteps::colors), t -> !t.contains("null") && !t.equals(automatic));
                Thread.sleep(500);
                snapshot(main(), "workspace-color-" + i + ".png");
                if (own.contains("null") || own.equals(automatic)) {
                    bad.append("theme ").append(i).append(": ").append(own).append("; ");
                }
                switchTheme();
            }
            menu(bad, automatic);
            main(false); // whatever its project
            none = waitForValue(() -> onEdt(TabSteps::colors), "null null"::equals);
        } finally {
            onEdt(() -> {
                WorkspaceColors.choose(ProjectScope.MAIN, null);
                Settings.prefs().remove(WorkspaceColors.MAIN);
                Settings.prefs().remove(WorkspaceColors.KEY);
                return null;
            });
        }
        String after = waitForValue(() -> onEdt(TabSteps::colors), automatic::equals);
        if (automatic.contains("null") || !"null null".equals(none) || !automatic.equals(after) || bad.length() > 0) {
            throw new AssertionError("by itself " + automatic + ", " + bad + "main window without " + none + ", after " + after);
        }
        return true;
    }

    /** As any part of the IDE reports one. */
    public Boolean exceptionToast() throws Exception {
        Exceptions.printStackTrace(new IllegalStateException("E2E: an exception to be shown as a toast, with a message much longer than a toast"
                + " is wide, so it has to be cut at the end of its line"));
        String shown = waitForValue(() -> onEdt(() -> Toasts.shown().toString()), t -> t.contains("Exception"));
        Thread.sleep(500);
        snapshot(main(), "toast-exception.png");
        int widest = onEdt(() -> Toasts.components().stream().mapToInt(java.awt.Component::getWidth).max().orElse(0));
        boolean whole = onEdt(() -> Toasts.components().stream().allMatch(t -> t.getHeight() >= t.getPreferredSize().height
                && t.getParent().getY() + t.getY() + t.getHeight() <= t.getParent().getParent().getHeight()));
        int limit = io.github.chris2011.netbeans.plugins.vscodelook.theme.Zoom.scale(560);
        onEdt(() -> {
            for (javax.swing.JComponent t : Toasts.components()) {
                ((javax.swing.AbstractButton) ToastSteps.named(t, "toast.close")).doClick();
            }
            return null;
        });
        if (!shown.contains("Exception") || widest > limit || !whole) {
            throw new AssertionError("toasts: " + shown + ", width " + widest + " of " + limit + ", whole " + whole);
        }
        return true;
    }
}
