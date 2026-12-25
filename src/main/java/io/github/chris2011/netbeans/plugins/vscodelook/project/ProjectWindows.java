package io.github.chris2011.netbeans.plugins.vscodelook.project;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.Window;
import java.beans.PropertyChangeListener;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.swing.SwingUtilities;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ProjectUtils;
import org.netbeans.api.project.ui.OpenProjects;
import org.openide.awt.Notification;
import org.openide.awt.NotificationDisplayer;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.util.RequestProcessor;
import org.openide.windows.Mode;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/**
 * Windows besides the main window in the same NetBeans instance (SPEC.md 3), like VS Code's: each has its own projects
 * (none in a new empty window, Ctrl+Shift+Alt+N), with activity bar, side bar, menus, search box, panels with its own
 * Output, Terminal and Notifications and a status bar ({@link ProjectFrame}, {@link ProjectLayout}). Nothing of the
 * main window is moved into it. Its editor area is a separated editor mode of NetBeans' window system
 * ({@code createModeFromXml}, public API) and shows only files (while none is open: the same as the main
 * window then); every document of its projects opens there, wherever it was opened from. A project closed in it
 * leaves the window; the window goes when it is closed, and its projects go back to the main window. The windows survive
 * a restart (NetBeans keeps separated modes; the projects of each window are remembered under
 * {@code projectWindows.<mode>}).
 */
public final class ProjectWindows {

    static final String PREFIX = "vscodeProject";
    private static final String PREF = "projectWindows.";
    /** Mode name to the project folders of its window (none: an empty window). The sets are replaced, never changed. */
    private static final Map<String, Set<File>> WINDOWS = new ConcurrentHashMap<>();
    private static boolean listening;
    /** Offers the workspace from before a group was opened. */
    private static Notification replaced;
    /** The projects of the last session are open: from now on a project missing from NetBeans' list was closed. */
    private static volatile boolean loaded;

    private ProjectWindows() {
    }

    // ---- which projects are where ---------------------------------------------------------------------

    /** The project folders of a window (empty for the main window and unknown windows). Any thread. */
    static Set<File> dirsOf(String mode) {
        return mode == null ? Set.of() : WINDOWS.getOrDefault(mode, Set.of());
    }

    /** The project folders of all windows besides the main window. Any thread. */
    static Set<File> allDirs() {
        Set<File> all = new HashSet<>();
        WINDOWS.values().forEach(all::addAll);
        return all;
    }

    private static File dirOf(Project project) {
        return FileUtil.toFile(project.getProjectDirectory());
    }

    /** The window (mode name) holding the project folder {@code dir}, or null. */
    private static String windowNameOf(File dir) {
        for (Map.Entry<String, Set<File>> e : WINDOWS.entrySet()) {
            if (e.getValue().contains(dir)) {
                return e.getKey();
            }
        }
        return null;
    }

    private static void setDirs(String mode, Set<File> dirs) {
        WINDOWS.put(mode, Set.copyOf(dirs));
        List<String> paths = new ArrayList<>();
        dirs.forEach(d -> paths.add(d.getAbsolutePath()));
        Settings.prefs().put(PREF + mode, String.join(File.pathSeparator, paths));
    }

    /** A window's projects changed: the main window's too, and the window's title. */
    private static void projectsChanged() {
        ProjectScope.changed();
        ProjectFrame.all().forEach(ProjectFrame::projectsChanged);
    }

    // ---- opening ------------------------------------------------------------------------------------

    /** Opens {@code project} (without closing the others) in a new window of its own; in its window if it has one. EDT. */
    public static void open(Project project) {
        listen();
        File dir = dirOf(project);
        String has = windowNameOf(dir);
        Mode mode = has != null ? ensureMode(has) : newWindow(Set.of(dir)); // first: it never shows up in the main window
        OpenProjects.getDefault().open(new Project[] {project}, false, true);
        show(mode);
        relocateDocuments();
    }

    /** A new window without projects (Ctrl+Shift+Alt+N). Call on the EDT. */
    public static void openEmpty() {
        listen();
        show(newWindow(Set.of()));
    }

    private static void show(Mode mode) {
        TopComponent selected = mode.getSelectedTopComponent();
        TopComponent tc = selected != null && selected.isOpened() ? selected : emptyEditor(mode);
        tc.open();
        tc.requestActive();
        ProjectFrame.decorate(tc, mode);
        Window w = SwingUtilities.getWindowAncestor(tc);
        if (w != null) {
            w.toFront();
        }
    }

    /**
     * Puts projects into the window of {@code scope} (the main window: out of every other) and opens them; their
     * documents follow. Call on the EDT.
     */
    static void moveInto(ProjectScope scope, Project... projects) {
        listen();
        Set<File> moved = new LinkedHashSet<>();
        Arrays.stream(projects).map(ProjectWindows::dirOf).forEach(moved::add);
        for (String name : new ArrayList<>(WINDOWS.keySet())) {
            Set<File> dirs = WINDOWS.get(name);
            if (!name.equals(scope.mode) && dirs != null && dirs.stream().anyMatch(moved::contains)) {
                Set<File> less = new LinkedHashSet<>(dirs);
                less.removeAll(moved);
                setDirs(name, less);
            }
        }
        if (scope.mode != null && WINDOWS.containsKey(scope.mode)) {
            Set<File> more = new LinkedHashSet<>(WINDOWS.get(scope.mode));
            more.addAll(moved);
            setDirs(scope.mode, more);
        }
        if (scope == ProjectScope.MAIN) {
            moved.stream().filter(d -> !KNOWN.contains(d)).forEach(FOR_MAIN::add);
        }
        projectsChanged();
        OpenProjects.getDefault().open(projects, false, true);
        relocateDocuments();
    }

    /**
     * Opens the projects of a group in the window of {@code scope} (null: a new window), with {@code only} instead of the
     * projects there, which close (a notification brings them back). They are looked up in the background. Any thread.
     */
    public static void openAll(ProjectScope scope, java.util.Collection<File> dirs, boolean only) {
        RP.post(() -> {
            List<Project> found = new ArrayList<>();
            List<String> gone = new ArrayList<>();
            for (File dir : dirs) {
                Project p = null;
                try {
                    p = OpenProjectAction.findProject(dir);
                } catch (java.io.IOException | IllegalArgumentException ex) {
                    java.util.logging.Logger.getLogger(ProjectWindows.class.getName()).log(java.util.logging.Level.INFO, "No project " + dir, ex);
                }
                if (p == null) {
                    gone.add(dir.getPath());
                } else {
                    found.add(p);
                }
            }
            SwingUtilities.invokeLater(() -> {
                if (!found.isEmpty()) {
                    openAll(scope, found.toArray(new Project[0]), only);
                }
                if (!gone.isEmpty()) {
                    org.openide.DialogDisplayer.getDefault().notifyLater(new org.openide.NotifyDescriptor.Message(
                            "Not there anymore, or not a project:\n" + String.join("\n", gone), org.openide.NotifyDescriptor.WARNING_MESSAGE));
                }
            });
        });
    }

    private static void openAll(ProjectScope scope, Project[] projects, boolean only) {
        listen();
        ProjectScope in = scope;
        if (in == null) {
            Mode mode = newWindow(Arrays.stream(projects).map(ProjectWindows::dirOf).collect(java.util.stream.Collectors.toSet())); // with the Explorer
            show(mode);
            in = new ProjectScope(mode.getName());
        }
        List<Project> others = new ArrayList<>(Arrays.asList(in.projects()));
        others.removeAll(Arrays.asList(projects));
        List<Project> added = new ArrayList<>(Arrays.asList(projects));
        added.removeAll(Arrays.asList(OpenProjects.getDefault().getOpenProjects()));
        Project main = OpenProjects.getDefault().getMainProject();
        moveInto(in, projects);
        if (only && !others.isEmpty()) {
            OpenProjects.getDefault().close(others.toArray(new Project[0]));
            boolean mainClosed = in == ProjectScope.MAIN && others.contains(main);
            offerRestore(in, others, added, mainClosed ? main : null);
        }
    }

    /** "Restore" opens the closed projects again and closes those that came instead; {@code main}: null, or the main project before. */
    private static void offerRestore(ProjectScope in, List<Project> closed, List<Project> added, Project main) {
        if (replaced != null) {
            replaced.clear(); // only the last workspace comes back
        }
        Notification[] n = {null};
        n[0] = NotificationDisplayer.getDefault().notify(
                "Workspace replaced, " + (closed.size() == 1 ? "1 project" : closed.size() + " projects") + " closed",
                io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons.text("projects", 16), "Restore", e -> {
                    n[0].clear();
                    moveInto(in, closed.toArray(new Project[0]));
                    OpenProjects.getDefault().close(added.toArray(new Project[0]));
                    if (main != null) {
                        OpenProjects.getDefault().setMainProject(main);
                    }
                });
        replaced = n[0];
    }

    /** A new window: a separated editor mode of NetBeans' window system with the given projects. */
    private static Mode newWindow(Set<File> dirs) {
        String name;
        long n = System.currentTimeMillis();
        do {
            name = PREFIX + Long.toString(n++, 36);
        } while (WINDOWS.containsKey(name) || WindowManager.getDefault().findMode(name) != null);
        Mode mode = WindowManager.getDefault().createModeFromXml(xml(name, bounds()));
        anchor(mode);
        setDirs(name, dirs);
        projectsChanged();
        return mode;
    }

    /** The mode of a remembered window, made again when NetBeans did not keep it. */
    private static Mode ensureMode(String name) {
        Mode mode = WindowManager.getDefault().findMode(name);
        if (mode == null) {
            mode = WindowManager.getDefault().createModeFromXml(xml(name, bounds()));
        }
        anchor(mode);
        return mode;
    }

    // ---- the empty editor -------------------------------------------------------------------------------

    /** Title of a window: its projects, "Welcome" without any. */
    static String title(String mode) {
        List<String> names = new ArrayList<>();
        ProjectScope scope = new ProjectScope(mode);
        for (Project p : scope.projects()) {
            names.add(ProjectUtils.getInformation(p).getDisplayName());
        }
        if (names.isEmpty()) { // not loaded yet
            dirsOf(mode).forEach(d -> names.add(d.getName()));
        }
        return names.isEmpty() ? "Welcome" : String.join(", ", names);
    }

    /** The empty-editor tab of a window (made when missing, docked there). */
    static TopComponent emptyEditor(Mode mode) {
        for (TopComponent tc : TopComponent.getRegistry().getOpened()) {
            if (tc instanceof EmptyEditor && ((EmptyEditor) tc).mode.equals(mode.getName())) {
                return tc;
            }
        }
        EmptyEditor e = new EmptyEditor(mode.getName(), title(mode.getName()));
        mode.dockInto(e);
        return e;
    }

    /** Only files in the editor area: the empty-editor tab goes when one opens, comes back when the last closes. */
    static void updateEmptyEditor(Mode mode) {
        if (!WINDOWS.containsKey(mode.getName())) {
            return;
        }
        TopComponent[] open = WindowManager.getDefault().getOpenedTopComponents(mode);
        boolean files = Arrays.stream(open).anyMatch(tc -> !(tc instanceof EmptyEditor));
        for (TopComponent tc : open) {
            if (tc instanceof EmptyEditor && files) {
                tc.putClientProperty(IN_CLOSE_ALL, Boolean.TRUE); // else NetBeans activates a tab of the main window
                tc.close();
            }
        }
        ProjectFrame frame = ProjectFrame.ofMode(mode);
        if (!files && open.length == 0 && (frame == null || !frame.closing)) { // the close button closes the window
            emptyEditor(mode).open();
        }
        if (frame != null) {
            frame.layout.showFiles(files);
        }
    }

    /** NetBeans' mark of a tab it closes with others; it takes the mark off right before it closes the tab. */
    private static final String IN_CLOSE_ALL = "inCloseAll";
    /** The files that are the only one in their window, with that mark. EDT only. */
    private static final Set<TopComponent> LAST = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private static final PropertyChangeListener CLOSING = e -> {
        TopComponent tc = (TopComponent) e.getSource();
        if (e.getNewValue() == null && LAST.contains(tc)) {
            unmark(tc);
            keepOpen(WindowManager.getDefault().findMode(tc));
        }
    };

    /** NetBeans disposes a window with its last tab before it tells anybody: the last file is watched for its closing. */
    private static void markLast() {
        Set<TopComponent> last = new HashSet<>();
        for (String name : WINDOWS.keySet()) {
            Mode mode = WindowManager.getDefault().findMode(name);
            TopComponent[] open = mode == null ? new TopComponent[0] : WindowManager.getDefault().getOpenedTopComponents(mode);
            if (open.length == 1 && !(open[0] instanceof EmptyEditor)) {
                last.add(open[0]);
            }
        }
        for (TopComponent tc : new ArrayList<>(LAST)) {
            if (!last.contains(tc)) {
                unmark(tc);
                tc.putClientProperty(IN_CLOSE_ALL, null);
            }
        }
        for (TopComponent tc : last) {
            if (LAST.add(tc)) {
                tc.putClientProperty(IN_CLOSE_ALL, Boolean.TRUE);
                tc.addPropertyChangeListener(IN_CLOSE_ALL, CLOSING);
            }
        }
    }

    private static void unmark(TopComponent tc) {
        LAST.remove(tc);
        tc.removePropertyChangeListener(IN_CLOSE_ALL, CLOSING);
    }

    /** The only file of a window is about to leave it: the empty editor first, so that the window stays. */
    private static void keepOpen(Mode mode) {
        if (mode == null || !WINDOWS.containsKey(mode.getName())) {
            return;
        }
        ProjectFrame frame = ProjectFrame.ofMode(mode);
        if (frame != null && !frame.closing && WindowManager.getDefault().getOpenedTopComponents(mode).length == 1) {
            emptyEditor(mode).open();
        }
    }

    /** Held here: the window system knows windows that are not open only weakly. */
    private static final Map<String, TopComponent> ANCHORS = new java.util.HashMap<>();

    /**
     * Keeps the mode (and its window) when the last file closes: {@code createModeFromXml} ignores "permanent" (NetBeans
     * 31), and a mode that is not permanent goes as soon as no window belongs to it. This one does, and is never opened.
     */
    private static void anchor(Mode mode) {
        TopComponent anchor = ANCHORS.computeIfAbsent(mode.getName(), n -> new EmptyEditor(n, n));
        if (WindowManager.getDefault().findMode(anchor) != mode) {
            mode.dockInto(anchor);
        }
    }

    /** A separated (own window) editor mode; permanent: the empty-editor tab comes back after the last file. */
    static String xml(String name, Rectangle b) {
        // like the .wsmode files NetBeans writes itself: no DOCTYPE (the 2.4 DTD is not in its catalog)
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<mode version=\"2.4\">\n"
                + "    <name unique=\"" + name + "\"/>\n"
                + "    <kind type=\"editor\"/>\n"
                + "    <state type=\"separated\"/>\n"
                + "    <bounds x=\"" + b.x + "\" y=\"" + b.y + "\" width=\"" + b.width + "\" height=\"" + b.height + "\"/>\n"
                + "    <frame state=\"0\"/>\n"
                + "    <empty-behavior permanent=\"true\"/>\n"
                + "</mode>\n";
    }

    /** Next to the main window, a little smaller. */
    private static Rectangle bounds() {
        Rectangle main = WindowManager.getDefault().getMainWindow().getBounds();
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        int w = Math.max(800, (int) (main.width * 0.85));
        int h = Math.max(600, (int) (main.height * 0.85));
        int x = Math.min(main.x + 60 * (1 + WINDOWS.size()), screen.x + screen.width - w);
        int y = Math.min(main.y + 40 * (1 + WINDOWS.size()), screen.y + screen.height - h);
        return new Rectangle(Math.max(screen.x, x), Math.max(screen.y, y), w, h);
    }

    /** The editor area {@code file} opens in, null: NetBeans' choice {@code preselected}. */
    static Mode modeForOpen(FileObject file, Mode preselected) {
        Mode target = windowOf(file);
        if (target == null) { // of no project
            target = WindowManager.getDefault().findMode(activeEditorMode());
        }
        return isProjectMode(target) || isProjectMode(preselected) ? target : null; // any editor area of the main window
    }

    /** The editor area of the window the user is in: a project window's, else the main window's. Call on the EDT. */
    public static String activeEditorMode() {
        ProjectFrame f = ProjectFrame.of(java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow());
        return f == null ? "editor" : f.mode.getName();
    }

    static boolean isProjectMode(Mode mode) {
        return mode != null && mode.getName().startsWith(PREFIX);
    }

    // ---- documents follow their project -------------------------------------------------------------

    /**
     * The window of the project folder deepest above {@code file}: a project window's mode, "editor" (the main window)
     * when that is an open project of the main window, else null. Only paths: asking NetBeans for the owner blocks the
     * EDT while projects load (all of it froze when a document opened then).
     */
    static Mode windowOf(FileObject file) {
        File f = file == null ? null : FileUtil.toFile(file);
        if (f == null) {
            return null;
        }
        String best = null;
        int depth = -1;
        for (Map.Entry<String, Set<File>> e : WINDOWS.entrySet()) {
            for (File d : e.getValue()) {
                if (ProjectScope.under(d, f) && d.getPath().length() > depth) {
                    best = e.getKey();
                    depth = d.getPath().length();
                }
            }
        }
        for (Project p : ProjectScope.MAIN.projects()) { // a module open in the main window beats its parent elsewhere
            File d = dirOf(p);
            if (d != null && ProjectScope.under(d, f) && d.getPath().length() > depth) {
                best = "editor";
                depth = d.getPath().length();
            }
        }
        return best == null ? null : WindowManager.getDefault().findMode(best);
    }

    /** Every open document into the window of its project. */
    private static void relocateDocuments() {
        for (TopComponent tc : TopComponent.getRegistry().getOpened()) {
            place(tc);
        }
    }

    /**
     * A document of a project with a window goes into that window (if it is in an editor area elsewhere); one of a
     * main window project goes back there. True when it moved.
     */
    static boolean place(TopComponent tc) {
        DataObject d = tc.getLookup().lookup(DataObject.class);
        Mode now = WindowManager.getDefault().findMode(tc);
        if (d == null || tc instanceof EmptyEditor || now != null && !WindowManager.getDefault().isEditorMode(now)) {
            return false;
        }
        Mode target = windowOf(d.getPrimaryFile());
        if (target != null && !isProjectMode(target) && !isProjectMode(now)) {
            return false; // a main window project's file anywhere in the main window stays there
        }
        // NetBeans opens documents in the editor area used last: a file of a main window project goes back there
        if (target == null || target == now) {
            return false;
        }
        keepOpen(now);
        target.dockInto(tc);
        tc.open();
        return true;
    }

    // ---- NetBeans' windows opened from a project window: an instance of its own --------------------------

    /** Client property of a window's own instance of a NetBeans window: its id, "preferredID@mode". */
    static final String OWN_ID = "vscodelook.ownId";
    /** preferredID to the action file opening it ({@code TopComponent.openAction}); read once. */
    private static volatile Map<String, FileObject> openActions;

    /** A layer action that opens a window by its preferredID, with a {@code component} to make it. */
    static boolean isOpenAction(FileObject def) {
        return def != null && def.getAttribute("preferredID") instanceof String
                && java.util.Collections.list(def.getAttributes()).contains("component");
    }

    private static Map<String, FileObject> openActions() {
        Map<String, FileObject> m = openActions;
        if (m == null) {
            Map<String, FileObject> found = new java.util.HashMap<>();
            java.util.Enumeration<? extends FileObject> all = FileUtil.getConfigFile("Actions") == null
                    ? java.util.Collections.emptyEnumeration() : FileUtil.getConfigFile("Actions").getData(true);
            while (all.hasMoreElements()) {
                FileObject fo = all.nextElement();
                if (isOpenAction(fo)) {
                    found.putIfAbsent((String) fo.getAttribute("preferredID"), fo);
                }
            }
            m = openActions = found;
        }
        return m;
    }

    /**
     * The project window's own action for a layer action that opens a window: it opens an instance of that window in
     * this project window ({@link #openOwn}); null for other actions.
     */
    static javax.swing.Action ownOpenAction(FileObject def, Mode mode) {
        if (!isOpenAction(def)) {
            return null;
        }
        javax.swing.Action a = new javax.swing.AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                if (!openOwn(def, mode)) { // the window exists once: NetBeans' action opens it in the main window
                    javax.swing.Action nb = FileUtil.getConfigObject(def.getPath(), javax.swing.Action.class);
                    if (nb != null) {
                        nb.actionPerformed(e);
                    }
                }
            }
        };
        a.putValue(javax.swing.Action.NAME, def.getAttribute("displayName"));
        Object icon = def.getAttribute("iconBase");
        if (icon instanceof String) {
            a.putValue("iconBase", icon);
        }
        return a;
    }

    /**
     * Opens the project window's own instance of the window {@code def} opens (id "preferredID@mode"): made by the
     * layer's {@code component} (a new one on every call where it is a {@code newvalue}), docked in this window. False
     * when the window exists once (its factory gives NetBeans' instance): that one is not moved.
     */
    static boolean openOwn(FileObject def, Mode mode) {
        String id = (String) def.getAttribute("preferredID");
        TopComponent tc = ownInstance(id, mode);
        if (tc == null) {
            Object made = def.getAttribute("component");
            if (!(made instanceof TopComponent) || ((TopComponent) made).isOpened()
                    || made == WindowManager.getDefault().findTopComponent(id)) {
                return false;
            }
            tc = (TopComponent) made;
            tc.putClientProperty(OWN_ID, id + "@" + mode.getName());
            mode.dockInto(tc);
        }
        tc.open();
        tc.requestActive();
        return true;
    }

    /** In a project window, opens its own instance of the window the layer action {@code path} opens; false otherwise. */
    public static boolean openOwnInActiveWindow(String path) {
        ProjectFrame f = ProjectFrame.of(java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow());
        FileObject def = FileUtil.getConfigFile(path);
        return f != null && isOpenAction(def) && openOwn(def, f.mode);
    }

    /** The window's instance of {@code id}: marked, or one NetBeans restored there ("id", "id_2", ...). */
    private static TopComponent ownInstance(String id, Mode mode) {
        String key = id + "@" + mode.getName();
        for (TopComponent tc : WindowManager.getDefault().getOpenedTopComponents(mode)) {
            Object mark = tc.getClientProperty(OWN_ID);
            String tid = WindowManager.getDefault().findTopComponentID(tc);
            if (key.equals(mark) || mark == null && tid != null && tid.replaceFirst("_\\d+$", "").equals(id)) {
                tc.putClientProperty(OWN_ID, key);
                return tc;
            }
        }
        return null;
    }

    /**
     * A window just opened while a project window was in use, not a document: a NetBeans window with an open action
     * gets an instance of its own there instead; one made anew for the occasion (a diff, a log, ...) is docked there.
     * NetBeans' windows that exist once stay where they are.
     */
    private static void adopt(TopComponent tc, ProjectFrame frame) {
        if (tc instanceof EmptyEditor || tc.getClientProperty(OWN_ID) != null
                || tc.getLookup().lookup(DataObject.class) != null
                || tc.getClass().getName().startsWith("io.github.chris2011.netbeans.plugins.vscodelook.")) {
            return; // documents follow their project; this plugin's windows (side bar, terminal) are the main window's
        }
        Mode now = WindowManager.getDefault().findMode(tc);
        String id = WindowManager.getDefault().findTopComponentID(tc);
        if (id == null || isProjectMode(now) || OWN.containsKey(id)) {
            return;
        }
        String base = id.replaceFirst("_\\d+$", "");
        FileObject def = openActions().get(base);
        if (def != null) {
            if (openOwn(def, frame.mode)) {
                tc.close();
            }
        } else if (FileUtil.getConfigFile("Windows2/Components/" + base + ".settings") == null) {
            tc.putClientProperty(OWN_ID, id + "@" + frame.mode.getName());
            frame.mode.dockInto(tc);
            tc.open();
            tc.requestActive();
        }
    }

    // ---- Output, Notifications, Terminal: each window has its own ------------------------------------

    /** NetBeans' windows a project window has itself (window id to view of {@link ProjectLayout}). */
    private static final Map<String, String> OWN = Map.of("output", ProjectLayout.OUTPUT,
            "NotificationCenterTopComponent", ProjectLayout.NOTIFICATIONS,
            io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalWindow.ID, ProjectLayout.TERMINAL);

    /**
     * NetBeans' Output, Notifications or Terminal was opened or activated while {@code active} was the focused window:
     * from a project window that means its own (Window &gt; Output there); NetBeans' one, just opened for it, closes
     * again. Nothing of the main window moves.
     */
    static void follow(TopComponent tc, Window active, boolean opened) {
        String own = OWN.get(WindowManager.getDefault().findTopComponentID(tc));
        ProjectFrame frame = ProjectFrame.of(active);
        if (own == null || frame == null) {
            return;
        }
        if (opened || isProjectMode(WindowManager.getDefault().findMode(tc))) {
            tc.close();
        }
        frame.layout.show(own);
        frame.window.toFront();
    }

    /** The output of the project window the user is in, null in the main window. */
    private static io.github.chris2011.netbeans.plugins.vscodelook.panel.OutputView activeOutput() {
        ProjectFrame f = ProjectFrame.of(java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow());
        return f == null ? null : f.layout.output;
    }

    // ---- listeners ------------------------------------------------------------------------------------

    private static final PropertyChangeListener CLOSED = e -> {
        if (TopComponent.Registry.PROP_TC_CLOSED.equals(e.getPropertyName())) {
            markLast(); // at once: the next one may close right after
            SwingUtilities.invokeLater(ProjectWindows::updateEmptyEditors);
        }
    };

    /** Every window without a file shows the empty editor, also one that went with its last tab. */
    static void updateEmptyEditors() {
        for (String name : new ArrayList<>(WINDOWS.keySet())) {
            Mode mode = WindowManager.getDefault().findMode(name);
            if (mode != null) {
                updateEmptyEditor(mode);
            } else {
                reopen(name);
            }
        }
    }

    /** The window went although nobody closed it: again, where it was. */
    private static void reopen(String name) {
        for (ProjectFrame f : ProjectFrame.all()) {
            if (f.mode.getName().equals(name) && !f.closing) {
                Rectangle place = f.window.getBounds();
                Mode mode = ensureMode(name);
                TopComponent empty = emptyEditor(mode);
                empty.open();
                ProjectFrame.decorate(empty, mode);
                Window now = SwingUtilities.getWindowAncestor(empty);
                if (now != null) {
                    now.setBounds(place);
                }
            }
        }
    }

    private static final PropertyChangeListener OPENED = e -> {
        boolean opened = TopComponent.Registry.PROP_TC_OPENED.equals(e.getPropertyName());
        boolean activated = TopComponent.Registry.PROP_ACTIVATED.equals(e.getPropertyName());
        if ((opened || activated) && e.getNewValue() instanceof TopComponent) {
            TopComponent tc = (TopComponent) e.getNewValue();
            // the window it was used from, before activating it moves the focus
            Window active = tc.getClientProperty(io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalWindow.STAYS) != null
                    ? null : java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow();
            SwingUtilities.invokeLater(() -> {
                if (opened && place(tc) && !isProjectMode(WindowManager.getDefault().findMode(tc))) {
                    tc.requestActive(); // back in the main window
                }
                follow(tc, active, opened);
                ProjectFrame from = opened && loaded ? ProjectFrame.of(active) : null;
                if (from != null) {
                    adopt(tc, from);
                }
                Mode mode = WindowManager.getDefault().findMode(tc);
                if (mode != null && WINDOWS.containsKey(mode.getName())) {
                    if (opened) {
                        updateEmptyEditor(mode);
                    }
                    ProjectFrame.decorate(tc, mode); // windows restored at startup get their frame parts
                }
                markLast();
            });
        }
    };

    private static final PropertyChangeListener PROJECTS = e -> {
        if (OpenProjects.PROPERTY_OPEN_PROJECTS.equals(e.getPropertyName())) {
            SwingUtilities.invokeLater(ProjectWindows::openProjectsChanged);
        }
    };

    /** Project folders open at the last look (to tell newly opened ones). EDT only. */
    private static final Set<File> KNOWN = new HashSet<>();
    /** Project folders being opened for the main window: theirs, whatever window is in use when they have loaded. EDT only. */
    private static final Set<File> FOR_MAIN = new HashSet<>();

    /**
     * Closed projects leave their window; a newly opened one becomes the newest recent project and, when NetBeans
     * opened it itself (New Project wizard, required projects, ...) while a project window was in use, goes into that
     * window, like everything opened from there.
     */
    private static void openProjectsChanged() {
        forgetClosedProjects();
        if (!loaded) {
            return; // the projects of the last session: where they were
        }
        ProjectFrame active = ProjectFrame.of(java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow());
        boolean moved = false;
        Set<File> now = new HashSet<>();
        for (Project p : OpenProjects.getDefault().getOpenProjects()) {
            File d = dirOf(p);
            if (d == null) {
                continue;
            }
            now.add(d);
            if (!KNOWN.contains(d)) {
                RecentList.record(p);
                if (!FOR_MAIN.remove(d) && active != null && windowNameOf(d) == null && WINDOWS.containsKey(active.mode.getName())) {
                    Set<File> more = new LinkedHashSet<>(WINDOWS.get(active.mode.getName()));
                    more.add(d);
                    setDirs(active.mode.getName(), more);
                    moved = true;
                }
            }
        }
        KNOWN.clear();
        KNOWN.addAll(now);
        if (moved) {
            projectsChanged();
            relocateDocuments();
        }
    }

    /** Projects closed in NetBeans leave their window; the window stays, also without any. */
    static void forgetClosedProjects() {
        if (!loaded) {
            return; // the projects of the last session are still opening
        }
        Set<File> open = new HashSet<>();
        for (Project p : OpenProjects.getDefault().getOpenProjects()) {
            File f = dirOf(p);
            if (f != null) {
                open.add(f);
            }
        }
        boolean changed = false;
        for (Map.Entry<String, Set<File>> e : new ArrayList<>(WINDOWS.entrySet())) {
            if (!open.containsAll(e.getValue())) {
                Set<File> left = new LinkedHashSet<>(e.getValue());
                left.retainAll(open);
                setDirs(e.getKey(), left);
                changed = true;
            }
        }
        if (changed) {
            projectsChanged();
        }
    }

    /** The window's close button: the window goes with its documents, its projects go to the main window. */
    static void windowClosed(Mode mode) {
        ProjectFrame frame = ProjectFrame.ofMode(mode);
        for (TopComponent tc : WindowManager.getDefault().getOpenedTopComponents(mode)) {
            tc.close();
        }
        WindowManager.getDefault().removeMode(mode);
        if (frame != null) {
            frame.dispose();
        }
        Settings.prefs().remove(PREF + mode.getName());
        io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalStore.forget(mode.getName());
        WINDOWS.remove(mode.getName());
        ANCHORS.remove(mode.getName());
        projectsChanged();
    }

    /** Closes a window as its close button does (E2E). Call on the EDT. */
    public static void closeWindow(String modeName) {
        Mode mode = WindowManager.getDefault().findMode(modeName);
        ProjectFrame frame = mode == null ? null : ProjectFrame.ofMode(mode);
        if (frame != null) {
            frame.closing = true;
        }
        if (mode != null) {
            windowClosed(mode);
        }
    }

    /** Routing on: called at startup (windows from the last session) and when the first window opens. */
    public static void listen() {
        if (listening) {
            return;
        }
        listening = true;
        io.github.chris2011.netbeans.plugins.vscodelook.panel.OutputRouter.active = ProjectWindows::activeOutput;
        try {
            for (String key : Settings.prefs().keys()) {
                if (key.startsWith(PREF)) {
                    Set<File> dirs = new LinkedHashSet<>();
                    for (String path : Settings.prefs().get(key, "").split(java.util.regex.Pattern.quote(File.pathSeparator))) {
                        if (!path.isEmpty()) {
                            dirs.add(new File(path));
                        }
                    }
                    WINDOWS.put(key.substring(PREF.length()), Set.copyOf(dirs));
                }
            }
        } catch (java.util.prefs.BackingStoreException ex) {
            // nothing remembered
        }
        TopComponent.getRegistry().addPropertyChangeListener(OPENED);
        TopComponent.getRegistry().addPropertyChangeListener(CLOSED);
        OpenProjects.getDefault().addPropertyChangeListener(PROJECTS);
        SwingUtilities.invokeLater(() -> { // windows from the last session
            dropOldPanelWindows();
            for (TopComponent tc : TopComponent.getRegistry().getOpened()) {
                Mode mode = WindowManager.getDefault().findMode(tc);
                if (mode != null && WINDOWS.containsKey(mode.getName())) {
                    anchor(mode);
                    ProjectFrame.decorate(tc, mode);
                }
            }
        });
        ProjectScope.changed();
        RP.post(() -> { // the projects of the last session load in the background
            try {
                OpenProjects.getDefault().openProjects().get();
            } catch (InterruptedException | java.util.concurrent.ExecutionException ex) {
                return;
            }
            SwingUtilities.invokeLater(() -> {
                loaded = true;
                for (Project p : OpenProjects.getDefault().getOpenProjects()) {
                    File d = dirOf(p);
                    if (d != null && KNOWN.add(d) && RecentList.entries().stream().noneMatch(r -> r.dir.equals(d))) {
                        RecentList.record(p); // the first start with this list
                    }
                }
                restoreEmptyWindows();
            });
        });
    }

    /**
     * Up to version 1.0.20261216 a project window had a second window docked below it, owned by the main window, into
     * which NetBeans' windows moved; NetBeans restores it. Its windows go back to the main window's panel.
     */
    private static void dropOldPanelWindows() {
        Mode output = WindowManager.getDefault().findMode("output");
        for (Mode m : new ArrayList<>(WindowManager.getDefault().getModes())) {
            if (isProjectMode(m) && m.getName().endsWith("Panel")) {
                for (TopComponent tc : WindowManager.getDefault().getOpenedTopComponents(m)) {
                    if (output != null) {
                        output.dockInto(tc);
                    } else {
                        tc.close();
                    }
                }
                WindowManager.getDefault().removeMode(m);
            }
        }
    }

    private static final RequestProcessor RP = new RequestProcessor(ProjectWindows.class);

    /** A window without files has nothing NetBeans would restore: show it again with the empty editor. */
    private static void restoreEmptyWindows() {
        forgetClosedProjects();
        for (String name : new ArrayList<>(WINDOWS.keySet())) {
            Mode mode = ensureMode(name);
            if (WindowManager.getDefault().getOpenedTopComponents(mode).length == 0) {
                TopComponent empty = emptyEditor(mode);
                empty.open();
                ProjectFrame.decorate(empty, mode);
            }
        }
        projectsChanged();
    }

    public static void unlisten() {
        listening = false;
        io.github.chris2011.netbeans.plugins.vscodelook.panel.OutputRouter.active = () -> null;
        for (ProjectFrame f : ProjectFrame.all()) {
            f.closing = true;
            f.dispose();
        }
        TopComponent.getRegistry().removePropertyChangeListener(OPENED);
        TopComponent.getRegistry().removePropertyChangeListener(CLOSED);
        OpenProjects.getDefault().removePropertyChangeListener(PROJECTS);
    }

    // ---- windows as seen from outside ---------------------------------------------------------------

    /** The project window {@code w} is or belongs to (dialog, popup), or null. */
    public static Window windowOf(Window w) {
        ProjectFrame f = ProjectFrame.of(w);
        return f == null ? null : f.window;
    }

    /** The window a file belongs to: the project window with it, else the main window. Call on the EDT. */
    public static ProjectScope scopeOf(File file) {
        for (ProjectFrame f : ProjectFrame.all()) {
            if (f.scope.contains(file)) {
                return f.scope;
            }
        }
        return ProjectScope.MAIN;
    }

    public static void toFront(ProjectScope scope) {
        Window w = WindowManager.getDefault().getMainWindow();
        for (ProjectFrame f : ProjectFrame.all()) {
            w = f.scope == scope ? f.window : w;
        }
        w.toFront();
    }

    /** The window of a project, or null. */
    static Window windowOfProject(File dir) {
        String name = windowNameOf(dir);
        for (ProjectFrame f : ProjectFrame.all()) {
            if (f.mode.getName().equals(name)) {
                return f.window;
            }
        }
        return null;
    }

    /** The layout and viewing modes of the project window {@code w} is or belongs to, or null. */
    public static io.github.chris2011.netbeans.plugins.vscodelook.viewmode.ViewWindow viewOf(Window w) {
        ProjectFrame f = ProjectFrame.of(w);
        return f == null ? null : f.view;
    }

    /** A project window, not one of its dialogs (palette keys). */
    public static boolean isProjectWindow(Window w) {
        ProjectFrame f = ProjectFrame.of(w);
        return f != null && f.window == w;
    }

    /** Sections were dragged in some window: all project windows show the new layout. */
    public static void sectionsMoved() {
        ProjectFrame.all().forEach(ProjectFrame::sectionsMoved);
    }

    // ---- tests, E2E -----------------------------------------------------------------------------------

    private static ProjectFrame frame(String modeName) {
        for (ProjectFrame f : ProjectFrame.all()) {
            if (f.mode.getName().equals(modeName)) {
                return f;
            }
        }
        return null;
    }

    /** E2E: what the window of {@code modeName} has: activity bar, burger, search box, side bar view, ... */
    public static String frameReport(String modeName) {
        ProjectFrame f = frame(modeName);
        return f == null ? "no frame" : f.report();
    }

    /** E2E: the menus of a window's burger ({@link ProjectFrame#menuReport()}). */
    public static String menuReport(String modeName) {
        ProjectFrame f = frame(modeName);
        return f == null ? "no frame" : f.menuReport();
    }

    /**
     * E2E: the first NetBeans window (by id) with an open action that gets an instance of its own in {@code modeName}:
     * "id: in own window, own id, NetBeans' one not moved"; closed again.
     */
    public static String ownWindowProbe(String modeName) {
        Mode mode = WindowManager.getDefault().findMode(modeName);
        for (String id : new java.util.TreeSet<>(openActions().keySet())) {
            if (openOwn(openActions().get(id), mode)) {
                TopComponent tc = ownInstance(id, mode);
                TopComponent nb = WindowManager.getDefault().findTopComponent(id);
                String r = id + ": " + (tc != null && WindowManager.getDefault().findMode(tc) == mode ? "in own window" : "elsewhere")
                        + ", own id " + (tc == null ? "-" : tc.getClientProperty(OWN_ID))
                        + ", NetBeans' one " + (nb != tc && (nb == null || WindowManager.getDefault().findMode(nb) != mode) ? "not moved" : "moved");
                if (tc != null) {
                    tc.close();
                }
                return r;
            }
        }
        return "no window with an open action of its own";
    }

    /** E2E: the window the user is in (mode name), null for the main window. */
    public static String activeWindow() {
        return ProjectScope.active().mode;
    }

    /** E2E: the areas of a project window with their tabs. */
    public static String layoutReport(String modeName) {
        ProjectFrame f = frame(modeName);
        return f == null ? "no frame" : f.layout.report();
    }

    /** E2E: what NetBeans has in the editor area of a project window. */
    public static String modeReport(String modeName) {
        Mode mode = WindowManager.getDefault().findMode(modeName);
        ProjectFrame f = mode == null ? null : ProjectFrame.ofMode(mode);
        StringBuilder sb = new StringBuilder(mode == null ? "no mode" : "mode");
        if (mode != null) {
            for (TopComponent tc : WindowManager.getDefault().getOpenedTopComponents(mode)) {
                sb.append(' ').append(tc.getClass().getSimpleName()).append('/').append(tc.getName());
            }
        }
        return sb.append("; remembered ").append(WINDOWS.containsKey(modeName)).append("; frame ").append(f != null)
                .append(f == null ? "" : " closing " + f.closing + " same mode " + (f.mode == mode) + " visible " + f.window.isVisible())
                .toString();
    }

    /** E2E: minimizes the panel at the bottom, or brings it back with the Notifications in front. */
    public static void minimizePanel(String modeName, boolean minimize) {
        ProjectLayout l = frame(modeName).layout;
        if (minimize) {
            l.minimize(ProjectLayout.Place.BOTTOM);
        } else {
            l.pressMinimized("Notifications");
        }
    }

    /** E2E: the output tabs of a project window. */
    public static List<String> outputs(String modeName) {
        ProjectFrame f = frame(modeName);
        return f == null ? List.of() : f.layout.output.titles();
    }

    /**
     * E2E: NetBeans' Output used from the project window: where it is then (mode, open or closed) and which view the
     * window shows.
     */
    public static String followReport(String modeName, TopComponent tc) {
        ProjectFrame f = frame(modeName);
        if (f == null) {
            return "no frame";
        }
        follow(tc, f.window, true);
        Mode m = WindowManager.getDefault().findMode(tc);
        return (tc.isOpened() ? "open" : "closed") + " in " + (m == null ? "-" : m.getName()) + ", window shows "
                + (f.layout.isShown(ProjectLayout.OUTPUT) ? "its output" : "no output");
    }

    /** E2E: the window of {@code dir}'s project (mode name), or null. */
    public static String windowNameOfProject(File dir) {
        return windowNameOf(dir);
    }

    /** Mode names of the windows with their project folders (tests, E2E). */
    public static Map<String, Set<File>> windows() {
        return WINDOWS;
    }
}
