package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.focus.FocusMode;
import io.github.chris2011.netbeans.plugins.vscodelook.navigator.NavigatorWindow;
import io.github.chris2011.netbeans.plugins.vscodelook.panel.Toasts;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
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

    private static FileObject file(String name, String text) throws Exception {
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
        windows.put("editor.sort.tabs", "None"); // sorted tabs stay sorted, also the pinned ones
        try {
            return pinnedAtTheLeft();
        } finally {
            windows.put("editor.sort.tabs", sort);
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

    public Boolean navigator() throws Exception {
        String errors = onEdt(TabSteps::errors);
        ViewModeSteps.open(ViewModeSteps.longJava());
        JTextComponent e = editor("class Outline");
        onEdt(() -> {
            Actions.forID("Window", "io.github.chris2011.netbeans.plugins.vscodelook.FloatingNavigator")
                    .actionPerformed(new ActionEvent(main(), ActionEvent.ACTION_PERFORMED, ""));
            return null;
        });
        NavigatorWindow w = onEdt(() -> NavigatorWindow.open(main()));
        String all = waitForValue(() -> onEdt(() -> w.probe("")), t -> t.contains("method399"));
        boolean same = onEdt(() -> w.probe("").equals(w.original()));
        Thread.sleep(500);
        snapshot(w, "navigator-window.png");
        String some = onEdt(() -> w.probe("METHOD37"));
        Thread.sleep(500);
        snapshot(w, "navigator-filter.png");
        onEdt(() -> {
            w.press(KeyEvent.VK_DOWN); // from method37 to method370
            w.press(KeyEvent.VK_ENTER);
            return null;
        });
        String there = waitForValue(() -> onEdt(() -> {
            int at = e.getCaretPosition();
            String text = e.getText().replace("\r\n", "\n");
            return text.substring(at, Math.min(text.length(), text.indexOf('\n', at)));
        }), t -> t.contains("method370"));
        // another kind of file: follows the editor
        ViewModeSteps.open(FileUtil.toFileObject(new File(projectB(), "pom.xml")));
        String xml = waitForValue(() -> onEdt(() -> w.probe("")), t -> t.contains("ArtifactId"));
        String title = onEdt(w::getTitle);
        onEdt(() -> {
            w.dispose();
            return null;
        });
        int rows = some.split("\n").length;
        if (!all.contains("method399") || !same || rows != 12 || !there.contains("method370") || !xml.contains("ArtifactId") || !errors.equals(onEdt(TabSteps::errors)) || !title.startsWith("pom.xml")) {
            throw new AssertionError("all: " + all.length() + " characters, as NetBeans' " + same + ", filtered " + rows + ": " + some + ", cursor at [" + there
                    + "], pom.xml: [" + xml.substring(0, Math.min(200, xml.length())) + "], title " + title + ", exceptions " + errors + " then " + onEdt(TabSteps::errors));
        }
        return true;
    }

    private static String colors() {
        javax.swing.JRootPane root = ((RootPaneContainer) main()).getRootPane();
        return root.getClientProperty("JRootPane.titleBarBackground") + " " + WorkspaceColors.of(root);
    }

    public Boolean workspaceColors() throws Exception {
        String none = onEdt(TabSteps::colors);
        StringBuilder bad = new StringBuilder();
        try {
            for (int i = 0; i < 2; i++) { // both themes
                onEdt(() -> {
                    WorkspaceColors.choose(ProjectScope.MAIN, "#A34A12");
                    return null;
                });
                String own = waitForValue(() -> onEdt(TabSteps::colors), t -> !t.contains("null"));
                Thread.sleep(500);
                snapshot(main(), "workspace-color-" + i + ".png");
                if (own.contains("null")) {
                    bad.append("theme ").append(i).append(": ").append(own).append("; ");
                }
                switchTheme();
            }
        } finally {
            onEdt(() -> {
                WorkspaceColors.choose(ProjectScope.MAIN, null);
                return null;
            });
        }
        String after = waitForValue(() -> onEdt(TabSteps::colors), "null null"::equals);
        if (!"null null".equals(none) || !"null null".equals(after) || bad.length() > 0) {
            throw new AssertionError("before " + none + ", " + bad + "after " + after);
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
