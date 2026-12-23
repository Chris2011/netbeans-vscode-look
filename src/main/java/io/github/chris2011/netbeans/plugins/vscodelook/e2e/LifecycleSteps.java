package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Windows;
import io.github.chris2011.netbeans.plugins.vscodelook.Installer;
import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar;
import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityHost;
import io.github.chris2011.netbeans.plugins.vscodelook.explorer.ExplorerViews;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.FileIndex;
import io.github.chris2011.netbeans.plugins.vscodelook.project.EditorBackground;
import io.github.chris2011.netbeans.plugins.vscodelook.project.OpenProjectAction;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectWindows;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.search.SearchView;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NbWindows;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.Section;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.ThemeInstaller;
import java.io.File;
import java.util.Arrays;
import org.openide.windows.TopComponent;
import java.util.List;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ui.OpenProjects;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;

/** E2E: layer overrides, opening a project in this window, uninstall back to the original state. */
public final class LifecycleSteps extends E2ESupport {

    public Boolean layerOverride() {
        String ours = "Actions/Project/io-github-chris2011-netbeans-plugins-vscodelook-OpenProjectAction.instance";
        for (String path : new String[] {
            "Menu/File/org-netbeans-modules-project-ui-OpenProject.shadow",
            "Toolbars/File/org-netbeans-modules-project-ui-OpenProject.shadow",
            "Shortcuts/DS-O.shadow",
            "ProjectsTabActions/org-netbeans-modules-project-ui-OpenProject.shadow"}) {
            FileObject shadow = FileUtil.getConfigFile(path);
            if (shadow == null || !ours.equals(shadow.getAttribute("originalFile"))) {
                return false;
            }
        }
        String recent = "Actions/Project/io-github-chris2011-netbeans-plugins-vscodelook-OpenRecentProjectAction.instance";
        for (String path : new String[] {
            "Menu/File/org-netbeans-modules-project-ui-RecentProjects.shadow",
            "ProjectsTabActions/org-netbeans-modules-project-ui-RecentProjects.shadow"}) {
            FileObject shadow = FileUtil.getConfigFile(path);
            if (shadow == null || !recent.equals(shadow.getAttribute("originalFile"))) {
                throw new AssertionError("Open Recent Project not replaced: " + path);
            }
        }
        return true;
    }

    /** NetBeans' own actions (palette, customized tool bars and keys name them) are ours, too. */
    public Boolean openActionsReplaced() {
        String prefix = "Actions/Project/org-netbeans-modules-project-ui-";
        javax.swing.Action open = FileUtil.getConfigObject(prefix + "OpenProject.instance", javax.swing.Action.class);
        Object recent = FileUtil.getConfigObject(prefix + "RecentProjects.instance", javax.swing.Action.class);
        Object folder = FileUtil.getConfigObject(prefix + "actions-OpenProjectFolderAction.instance", javax.swing.Action.class);
        String names = open + ", " + recent + ", " + folder;
        if (open == null || open != OpenProjectAction.action() || !names.contains("vscodelook.project.OpenRecentProjectAction")
                || !names.contains("vscodelook.project.OpenProjectFolderAction")) {
            throw new AssertionError(names);
        }
        return true;
    }

    /** With a project open, opening another one asks: the dialog with its four buttons; cancelled, nothing opens. */
    public Boolean asksWhereToOpen() throws Exception {
        File dirA = new File(System.getProperty(E2EScenario.PROP + ".projects").split(";")[0]);
        Project a = OpenProjectAction.findProject(dirA);
        Project[] before = OpenProjects.getDefault().getOpenProjects();
        javax.swing.SwingUtilities.invokeLater(() -> { // modal
            try {
                OpenProjectAction.open(a, dirA);
            } catch (java.io.IOException ex) {
                throw new java.io.UncheckedIOException(ex);
            }
        });
        String buttons = waitForValue(() -> onEdt(() -> {
            for (java.awt.Window w : java.awt.Window.getWindows()) {
                if (w instanceof java.awt.Dialog && w.isShowing() && "Open Project".equals(((java.awt.Dialog) w).getTitle())) {
                    StringBuilder sb = new StringBuilder();
                    buttons(w, sb);
                    w.dispatchEvent(new java.awt.event.WindowEvent(w, java.awt.event.WindowEvent.WINDOW_CLOSING)); // the X
                    return sb.toString();
                }
            }
            return "";
        }), s -> !s.isEmpty());
        for (String b : new String[] {"This Window", "Add to Workspace", "New Window", "Remember my choice"}) {
            if (!buttons.contains(b + ";")) {
                throw new AssertionError("dialog: " + buttons);
            }
        }
        Thread.sleep(500);
        return Arrays.equals(before, OpenProjects.getDefault().getOpenProjects());
    }

    private static void buttons(java.awt.Container c, StringBuilder sb) {
        for (java.awt.Component child : c.getComponents()) {
            if (child instanceof javax.swing.AbstractButton && ((javax.swing.AbstractButton) child).getText() != null) {
                sb.append(((javax.swing.AbstractButton) child).getText()).append(';');
            } else if (child instanceof java.awt.Container) {
                buttons((java.awt.Container) child, sb);
            }
        }
    }

    public Boolean openThisWindow() throws Exception {
        String dirs = System.getProperty(E2EScenario.PROP + ".projects");
        if (dirs == null) {
            return null;
        }
        String[] both = dirs.split(";");
        Project a = OpenProjectAction.findProject(new File(both[0]));
        Project b = OpenProjectAction.findProject(new File(both[1]));
        if (a == null || b == null) {
            return false;
        }
        OpenProjects projects = OpenProjects.getDefault();
        projects.open(new Project[] {a}, false);
        if (!waitFor(() -> Arrays.asList(projects.getOpenProjects()).contains(a))) {
            return false;
        }
        OpenProjectAction.prefs().put(OpenProjectAction.PREF_CHOICE, OpenProjectAction.Choice.THIS_WINDOW.name());
        try {
            OpenProjectAction.open(b, new File(both[1]));
        } finally {
            OpenProjectAction.prefs().remove(OpenProjectAction.PREF_CHOICE);
        }
        return waitFor(() -> Arrays.equals(projects.getOpenProjects(), new Project[] {b}));
    }

    /** "Add to Workspace": the project opens next to the open one. */
    public Boolean addToThisWindow() throws Exception {
        String dirs = System.getProperty(E2EScenario.PROP + ".projects");
        if (dirs == null) {
            return null;
        }
        File dirA = new File(dirs.split(";")[0]);
        Project a = OpenProjectAction.findProject(dirA);
        OpenProjects projects = OpenProjects.getDefault();
        int before = projects.getOpenProjects().length;
        OpenProjectAction.prefs().put(OpenProjectAction.PREF_CHOICE, OpenProjectAction.Choice.ADD.name());
        try {
            onEdt(() -> {
                OpenProjectAction.open(a, dirA);
                return null;
            });
        } finally {
            OpenProjectAction.prefs().remove(OpenProjectAction.PREF_CHOICE);
        }
        boolean added = waitFor(() -> projects.getOpenProjects().length == before + 1
                && Arrays.asList(ProjectScope.MAIN.projects()).contains(a));
        String state = "open " + Arrays.toString(projects.getOpenProjects()) + ", main " + Arrays.toString(ProjectScope.MAIN.projects())
                + ", windows " + ProjectWindows.windows() + ", active " + onEdt(ProjectWindows::activeWindow) + ", before " + before;
        projects.close(new Project[] {a});
        if (!added || !waitFor(() -> projects.getOpenProjects().length == before)) {
            throw new AssertionError(state);
        }
        return true;
    }

    public Boolean uninstallRestores() throws Exception {
        // what the user had before the first install: the saved copy, or nothing (.absent marker)
        byte[][] expected = new byte[ThemeInstaller.FILES.length][];
        for (int i = 0; i < expected.length; i++) {
            FileObject saved = FileUtil.getConfigFile("VSCodeLook/original/" + ThemeInstaller.FILES[i][0]);
            expected[i] = saved == null ? null : saved.asBytes();
        }
        java.util.List<String> replaced = NbWindows.remembered();
        new Installer().uninstalled();
        if (!waitFor(() -> ActivityBar.installed() == null)) {
            return false;
        }
        for (int i = 0; i < expected.length; i++) {
            FileObject now = FileUtil.getConfigFile(ThemeInstaller.FILES[i][0]);
            if (expected[i] == null ? now != null : now == null || !Arrays.equals(expected[i], now.asBytes())) {
                return false;
            }
        }
        if (FileUtil.getConfigFile("VSCodeLook/original") != null) { // saved copies gone; settings.json may stay
            return false;
        }
        // the NetBeans windows the side bar replaced are open again, the title is NetBeans' own again
        return waitFor(() -> replaced.stream().allMatch(id -> Windows.opened(id) != null)
                && Windows.opened(SideBar.ID) == null
                && !io.github.chris2011.netbeans.plugins.vscodelook.titlebar.WindowTitle.isHidden());
    }

    /** Project window and main window: own projects, own explorer, search, index and views. Empty: all fine. */
    private String windowsApart(String mode, Project a, Project b) throws Exception {
        java.awt.Window window = onEdt(() -> javax.swing.SwingUtilities.getWindowAncestor(
                org.openide.windows.WindowManager.getDefault().findMode(mode).getSelectedTopComponent()));
        java.awt.Window main = org.openide.windows.WindowManager.getDefault().getMainWindow();
        ProjectScope scope = onEdt(() -> ProjectScope.of(window));
        ActivityHost host = onEdt(scope::host);
        File dirA = FileUtil.toFile(a.getProjectDirectory());
        StringBuilder bad = new StringBuilder();
        if (!Arrays.equals(scope.projects(), new Project[] {a}) || !Arrays.equals(ProjectScope.MAIN.projects(), new Project[] {b})) {
            bad.append("projects of the windows: ").append(Arrays.toString(scope.projects())).append(" / ")
                    .append(Arrays.toString(ProjectScope.MAIN.projects())).append("; ");
        }
        if (!waitFor(() -> ExplorerViews.projectsRoot(true).getChildren().getNodes(true).length == 1)) {
            bad.append("the main explorer lists the window's project; ");
        }
        // the palette's files
        for (File f : FileIndex.of(scope).fresh().files) {
            if (!f.toPath().startsWith(dirA.toPath())) {
                bad.append("window index has ").append(f).append("; ");
            }
        }
        for (File f : FileIndex.INSTANCE.fresh().files) {
            if (f.toPath().startsWith(dirA.toPath())) {
                bad.append("main index has ").append(f).append("; ");
            }
        }
        // Search in both windows at once: the same word, each finds its own pom.xml
        onEdt(() -> {
            host.searchFor("artifactId");
            SideBar.searchFor("artifactId");
            return null;
        });
        for (java.awt.Window w : new java.awt.Window[] {window, main}) {
            String found = waitForValue(() -> onEdt(() -> {
                SearchView v = find((java.awt.Container) w, SearchView.class);
                return v == null ? "no search view" : v.status.getText() + " " + v.root.getChildCount() + " project";
            }), t -> t.contains("in 1 file") && t.endsWith(" 1 project"));
            if (!found.contains("in 1 file") || !found.endsWith(" 1 project")) {
                bad.append(w == main ? "main" : "window").append(" search: ").append(found).append("; ");
            }
        }
        snapshot(window, "project-window-search.png");
        // every view can be in both windows
        for (String view : new String[] {"scm", "services", "plugins", "debug", "explorer"}) {
            boolean both = onEdt(() -> {
                host.show(view);
                SideBar.show(view, false);
                return host.isShowing(view) && SideBar.isShowing(view);
            });
            Thread.sleep(1500);
            snapshot(window, "project-window-" + view + ".png");
            int inWindow = onEdt(() -> count((java.awt.Container) window, Section.class));
            int inMain = onEdt(() -> count((java.awt.Container) main, Section.class));
            if (!both || inWindow == 0 || inWindow != inMain) {
                bad.append(view).append(" sections: window ").append(inWindow).append(", main ").append(inMain).append("; ");
            }
        }
        return bad.toString();
    }

    private static final String AREAS = "empty editor; BOTTOM Output, Terminal, Notifications; (RIGHT) ";
    private static org.openide.windows.InputOutput e2eOutput;

    /** The areas of the project window with their own Output, Terminal and Notifications; "" when all is right. */
    private static String projectLayout(String mode) throws Exception {
        String areas = waitForValue(() -> onEdt(() -> ProjectWindows.layoutReport(mode)), AREAS::equals);
        if (!areas.equals(AREAS)) {
            return areas;
        }
        java.awt.Window window = onEdt(() -> javax.swing.SwingUtilities.getWindowAncestor(
                org.openide.windows.WindowManager.getDefault().findMode(mode).getSelectedTopComponent()));
        onEdt(() -> {
            window.toFront();
            window.requestFocus();
            return null;
        });
        if (!waitFor(() -> java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow() == window)) {
            return "the project window does not get the focus";
        }
        // a run started here
        e2eOutput = onEdt(() -> org.openide.windows.IOProvider.getDefault().getIO("e2e output", true));
        e2eOutput.select();
        e2eOutput.getOut().println("Output of a run started in the project window");
        e2eOutput.getOut().close();
        String outputs = waitForValue(() -> onEdt(() -> ProjectWindows.outputs(mode).toString()), "[e2e output]"::equals);
        if (!outputs.equals("[e2e output]")) {
            return "outputs in the window: " + outputs;
        }
        org.openide.awt.Notification note = org.openide.awt.NotificationDisplayer.getDefault().notify("E2E notification",
                new javax.swing.ImageIcon(new java.awt.image.BufferedImage(16, 16, java.awt.image.BufferedImage.TYPE_INT_ARGB)),
                "Shown in the project window, too", null);
        Thread.sleep(1500);
        snapshot(window, "project-window-layout.png");
        String notes = onEdt(() -> io.github.chris2011.netbeans.plugins.vscodelook.panel.NotificationLog.entries().toString());
        note.clear();
        if ("[]".equals(notes)) {
            return "no notification in the window";
        }
        // the dash: the panel goes to the bar at the bottom and comes back from there
        onEdt(() -> {
            ProjectWindows.minimizePanel(mode, true);
            return null;
        });
        Thread.sleep(500);
        snapshot(window, "project-window-minimized.png");
        String minimized = onEdt(() -> ProjectWindows.layoutReport(mode));
        onEdt(() -> {
            ProjectWindows.minimizePanel(mode, false);
            return null;
        });
        String restored = onEdt(() -> ProjectWindows.layoutReport(mode));
        if (!minimized.equals("empty editor; BOTTOM minimized Output, Terminal, Notifications; (RIGHT) ") || !restored.equals(AREAS)) {
            return "minimized: " + minimized + "; restored: " + restored;
        }
        String report = exceptionReport(window);
        if (!report.isEmpty()) {
            return report;
        }
        // the terminal of this window, not the main window's
        onEdt(() -> {
            io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalPanel.toggle();
            return null;
        });
        boolean shell = waitFor(() -> javax.swing.SwingUtilities.getWindowAncestor(
                io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalPanel.get()) == window
                && io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalPanel.get().sessions().size() == 1);
        Thread.sleep(2000);
        snapshot(window, "project-window-terminal.png");
        onEdt(() -> {
            io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalPanel.get().killAll();
            return null;
        });
        return shell ? "" : "no terminal in the project window";
    }

    /** NetBeans' report of an exception in this window's Notifications: its name, and Show Details opens the report. */
    private static String exceptionReport(java.awt.Window window) throws Exception {
        String title = "Unexpected Exception";
        org.openide.util.Exceptions.printStackTrace(new NullPointerException()); // without a message NetBeans names the class
        io.github.chris2011.netbeans.plugins.vscodelook.panel.NotificationsView view = onEdt(() -> find(
                (java.awt.Container) window, io.github.chris2011.netbeans.plugins.vscodelook.panel.NotificationsView.class));
        String texts = waitForValue(() -> onEdt(() -> view != null && view.select(title) ? texts(view.details()) : "none"),
                t -> t.contains("Show Details"));
        snapshot(window, "project-window-exception.png");
        int message = onEdt(() -> view == null ? 0 : view.messageWidth());
        if (!texts.contains("Show Details") || !texts.contains("NullPointerException") || message < 100) {
            return "exception in the Notifications: " + texts + ", message column " + message;
        }
        java.util.Set<java.awt.Window> before = onEdt(E2EDialogs::showing);
        javax.swing.SwingUtilities.invokeLater(() -> E2EDialogs.link(view.details(), "Show Details").doClick(0)); // may be modal
        String opened = waitForValue(() -> onEdt(() -> E2EDialogs.closeNew(before)), t -> !t.isEmpty());
        return opened.isEmpty() ? "Show Details opens nothing" : "";
    }

    private static String texts(java.awt.Container c) {
        StringBuilder sb = new StringBuilder();
        for (java.awt.Component child : c.getComponents()) {
            sb.append(child instanceof javax.swing.JLabel ? ((javax.swing.JLabel) child).getText() + "|"
                    : child instanceof javax.swing.AbstractButton ? ((javax.swing.AbstractButton) child).getText() + "|" : "");
            sb.append(child instanceof java.awt.Container ? texts((java.awt.Container) child) : "");
        }
        return sb.toString();
    }

    private static int count(java.awt.Container c, Class<?> type) {
        int n = 0;
        for (java.awt.Component child : c.getComponents()) {
            n += type.isInstance(child) ? 1 : 0;
            n += child instanceof java.awt.Container ? count((java.awt.Container) child, type) : 0;
        }
        return n;
    }

    /**
     * "New Window" in the same instance: project a gets its own window (separated editor mode) with its tree, b stays
     * open, a document of a lands in a's window; nothing of the main window moves in; closing a leaves the window
     * empty, closing the window brings nothing back.
     */
    public Boolean openInProjectWindow() throws Exception {
        String dirs = System.getProperty(E2EScenario.PROP + ".projects");
        if (dirs == null) {
            return null;
        }
        String[] both = dirs.split(";");
        File dirA = new File(both[0]);
        Project a = OpenProjectAction.findProject(dirA);
        Project b = OpenProjectAction.findProject(new File(both[1]));
        OpenProjects projects = OpenProjects.getDefault();
        if (!waitFor(() -> Arrays.asList(projects.getOpenProjects()).contains(b))) {
            return false;
        }
        projects.openProjects().get(120, java.util.concurrent.TimeUnit.SECONDS); // b may still load on a slow machine
        OpenProjectAction.prefs().put(OpenProjectAction.PREF_CHOICE, OpenProjectAction.Choice.NEW_WINDOW.name());
        try {
            onEdt(() -> {
                OpenProjectAction.open(a, dirA);
                return null;
            });
        } finally {
            OpenProjectAction.prefs().remove(OpenProjectAction.PREF_CHOICE);
        }
        boolean bothOpen = waitFor(() -> Arrays.asList(projects.getOpenProjects()).containsAll(List.of(a, b)));
        String mode = onEdt(() -> ProjectWindows.windowNameOfProject(org.openide.filesystems.FileUtil.normalizeFile(dirA)));
        boolean window = mode != null && waitFor(() -> org.openide.windows.WindowManager.getDefault().findMode(mode) != null
                && org.openide.windows.WindowManager.getDefault().findMode(mode).getSelectedTopComponent() != null);
        // the window is a VS Code window: activity bar, burger menu, search box, explorer of the project, status bar,
        // an editor area without the project (the empty-editor tab until a file opens); NetBeans' windows that exist
        // once are not offered, Debugging is a view of its own
        String frame = window ? waitForValue(() -> onEdt(() -> ProjectWindows.frameReport(mode)),
                r -> r.startsWith(FRAME)) : "no window";
        boolean items = frame.contains("Debugging") && !frame.contains("Test Results");
        // menus of its own, made from the layer, with File > New Window
        String menus = window ? onEdt(() -> ProjectWindows.menuReport(mode)) : "no window";
        if (!menus.contains("menus=[File, Edit") || !menus.contains("borrowed=false") || !menus.contains("New Window")
                || !menus.contains("sameMenus") || !menus.contains("sameFile")) {
            throw new AssertionError("menus: " + menus);
        }
        // a NetBeans window opened from here: an instance of its own, docked here; NetBeans' one stays
        String own = window ? onEdt(() -> ProjectWindows.ownWindowProbe(mode)) : "no window";
        if (!own.contains("in own window") || !own.contains("@" + mode) || !own.contains("not moved")) {
            throw new AssertionError("own window: " + own);
        }
        String layout = window ? projectLayout(mode) : "no window";
        // a window made anew while the project window is in use (a diff, a log, ...) docks there
        TopComponent probe = onEdt(() -> {
            TopComponent t = new TopComponent();
            t.setName("E2E probe");
            t.open();
            return t;
        });
        String probeMode = waitForValue(() -> onEdt(() -> {
            org.openide.windows.Mode m = org.openide.windows.WindowManager.getDefault().findMode(probe);
            return m == null ? "-" : m.getName();
        }), mode::equals);
        onEdt(() -> probe.close());
        if (!probeMode.equals(mode)) {
            throw new AssertionError("a new window opened from the project window is in " + probeMode);
        }
        // a document of a, opened from anywhere, goes into a's window
        org.openide.filesystems.FileObject pom = org.openide.filesystems.FileUtil.toFileObject(new File(dirA, "pom.xml"));
        onEdt(() -> {
            org.openide.loaders.DataObject.find(pom).getLookup().lookup(org.openide.cookies.OpenCookie.class).open();
            return null;
        });
        boolean routed = waitFor(() -> TopComponent.getRegistry().getOpened().stream()
                .filter(tc -> tc.getLookup().lookup(org.openide.loaders.DataObject.class) != null
                        && tc.getLookup().lookup(org.openide.loaders.DataObject.class).getPrimaryFile().equals(pom))
                .anyMatch(tc -> mode != null && mode.equals(org.openide.windows.WindowManager.getDefault().findMode(tc).getName())));
        // a file open: the empty-editor tab is gone, the editor area shows only files
        boolean onlyFiles = !routed || waitFor(() -> java.util.Arrays.stream(org.openide.windows.WindowManager.getDefault()
                .getOpenedTopComponents(org.openide.windows.WindowManager.getDefault().findMode(mode)))
                .noneMatch(tc -> tc.getClass().getSimpleName().equals("EmptyEditor")));
        // Window > Output in the project window means its own; NetBeans' one does not stay open for it
        String follow = !window ? "no window" : onEdt(() -> {
            TopComponent output = org.openide.windows.WindowManager.getDefault().findTopComponent("output");
            return output == null ? "no output window" : ProjectWindows.followReport(mode, output);
        });
        // no second window of the main window docked below any more (nothing of it moves in)
        String panels = onEdt(() -> org.openide.windows.WindowManager.getDefault().getModes().stream()
                .map(org.openide.windows.Mode::getName).filter(n -> n.endsWith("Panel")).collect(java.util.stream.Collectors.joining(",")));
        if (!frame.startsWith(FRAME) || !items || !follow.equals("closed in output, window shows its output")
                || !panels.isEmpty() || !onlyFiles) {
            throw new AssertionError("frame: " + frame + "; Output: " + follow + "; panel windows: " + panels
                    + "; only files: " + onlyFiles);
        }
        if (!layout.isEmpty()) {
            throw new AssertionError("areas: " + layout);
        }
        // the last file closes: the empty editor again, no tab; panel and its output are the same as before
        onEdt(() -> {
            for (TopComponent tc : org.openide.windows.WindowManager.getDefault().getOpenedTopComponents(
                    org.openide.windows.WindowManager.getDefault().findMode(mode))) {
                tc.close();
            }
            return null;
        });
        String after = waitForValue(() -> onEdt(() -> ProjectWindows.layoutReport(mode) + " " + ProjectWindows.outputs(mode)),
                r -> r.equals(AREAS + " [e2e output]"));
        if (!after.equals(AREAS + " [e2e output]")) {
            throw new AssertionError("after the last file closed: " + after + "; " + onEdt(() -> ProjectWindows.modeReport(mode)));
        }
        String apart = window ? windowsApart(mode, a, b) : "";
        if (!apart.isEmpty()) {
            throw new AssertionError(apart);
        }
        // closing the project leaves the window (as VS Code's Close Folder)
        projects.close(new Project[] {a});
        boolean without = waitFor(() -> java.util.Set.of().equals(ProjectWindows.windows().get(mode)));
        // closing the window: its output goes on in the main window
        onEdt(() -> {
            ProjectWindows.closeWindow(mode);
            return null;
        });
        boolean closed = without && waitFor(() -> org.openide.windows.WindowManager.getDefault().findMode(mode) == null
                && !ProjectWindows.windows().containsKey(mode));
        boolean kept = waitFor(() -> e2eOutput != null && !e2eOutput.isClosed());
        onEdt(() -> {
            e2eOutput.closeInputOutput();
            return null;
        });
        if (!kept) {
            throw new AssertionError("the output was closed with the window");
        }
        if (!bothOpen || !window || !routed || !closed) {
            throw new AssertionError("bothOpen=" + bothOpen + " window=" + window + " (" + mode + ") routed=" + routed
                    + " closed=" + closed + " (without projects: " + without + ")");
        }
        return true;
    }

    private static final String FRAME = "bar=true burger=true search=true view=explorer status=true editor=EmptyEditor";

    /**
     * File &gt; New Window (Ctrl+Shift+Alt+N): a window without projects with the empty editor of the main window; a project opened from it
     * opens there without asking; closing the window gives the project back to the main window.
     */
    public Boolean newEmptyWindow() throws Exception {
        String dirs = System.getProperty(E2EScenario.PROP + ".projects");
        if (dirs == null) {
            return null;
        }
        File dirA = new File(dirs.split(";")[0]);
        Project a = OpenProjectAction.findProject(dirA);
        FileObject shortcut = FileUtil.getConfigFile("Shortcuts/DSA-N.shadow");
        if (shortcut == null || !String.valueOf(shortcut.getAttribute("originalFile")).endsWith("NewWindowAction.instance")) {
            throw new AssertionError("Ctrl+Shift+Alt+N: " + (shortcut == null ? "none" : shortcut.getAttribute("originalFile")));
        }
        java.util.Set<String> before = onEdt(() -> new java.util.HashSet<>(ProjectWindows.windows().keySet()));
        onEdt(() -> {
            FileUtil.getConfigObject(String.valueOf(shortcut.getAttribute("originalFile")), javax.swing.Action.class)
                    .actionPerformed(new java.awt.event.ActionEvent(this, 0, ""));
            return null;
        });
        String mode = waitForValue(() -> onEdt(() -> ProjectWindows.windows().keySet().stream()
                .filter(m -> !before.contains(m)).findFirst().orElse("")), m -> !m.isEmpty());
        String page = waitForValue(() -> onEdt(() -> ProjectWindows.layoutReport(mode)), r -> r.startsWith("empty editor"));
        String frame = onEdt(() -> ProjectWindows.frameReport(mode));
        java.awt.Window window = onEdt(() -> javax.swing.SwingUtilities.getWindowAncestor(
                org.openide.windows.WindowManager.getDefault().findMode(mode).getSelectedTopComponent()));
        Thread.sleep(1000);
        snapshot(window, "new-window.png");
        List<String> wanted = org.openide.util.Utilities.actionsForPath(EditorBackground.ACTIONS).stream()
                .map(x -> org.openide.awt.Actions.cutAmpersand(String.valueOf(x.getValue(javax.swing.Action.NAME)))).toList();
        List<String> shown = onEdt(() -> find(window, EditorBackground.class).texts());
        if (!page.startsWith("empty editor") || !frame.contains("view=null") || wanted.isEmpty() || !shown.equals(wanted)) {
            throw new AssertionError("new window: " + page + "; " + frame + "; actions " + shown + " instead of " + wanted);
        }
        // a project opened for the main window goes there, though this window is in use when it has loaded
        onEdt(() -> {
            OpenProjectAction.add(ProjectScope.MAIN, a);
            return null;
        });
        waitFor(() -> Arrays.asList(OpenProjects.getDefault().getOpenProjects()).contains(a));
        Thread.sleep(3000); // the windows hear of it after that
        String where = onEdt(() -> Arrays.toString(ProjectScope.MAIN.projects()) + " / " + ProjectWindows.windows().get(mode));
        boolean stays = Arrays.asList(ProjectScope.MAIN.projects()).contains(a) && onEdt(() -> mode.equals(ProjectWindows.activeWindow()));
        OpenProjects.getDefault().close(new Project[] {a});
        if (!stays || !waitFor(() -> !Arrays.asList(OpenProjects.getDefault().getOpenProjects()).contains(a))) {
            throw new AssertionError("a project for the main window, opened while the new window is in use: " + where);
        }
        // a project opened while it is the active window opens there, without the question
        onEdt(() -> {
            window.toFront();
            window.requestFocus();
            return null;
        });
        if (!mode.equals(waitForValue(() -> onEdt(ProjectWindows::activeWindow), mode::equals))) {
            throw new AssertionError("the new window does not get the focus");
        }
        onEdt(() -> {
            OpenProjectAction.open(a, dirA);
            return null;
        });
        ProjectScope scope = onEdt(() -> ProjectScope.of(window));
        boolean opened = waitFor(() -> Arrays.equals(scope.projects(), new Project[] {a})
                && !Arrays.asList(ProjectScope.MAIN.projects()).contains(a));
        String after = waitForValue(() -> onEdt(() -> ProjectWindows.layoutReport(mode)), r -> r.startsWith("empty editor"));
        onEdt(() -> {
            ProjectWindows.closeWindow(mode);
            return null;
        });
        boolean back = waitFor(() -> Arrays.asList(ProjectScope.MAIN.projects()).contains(a)
                && org.openide.windows.WindowManager.getDefault().findMode(mode) == null);
        OpenProjects.getDefault().close(new Project[] {a});
        if (!opened || !after.startsWith("empty editor") || !back) {
            throw new AssertionError("opened there: " + opened + "; then: " + after + "; back in main: " + back);
        }
        return true;
    }
}
