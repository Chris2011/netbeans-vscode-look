package io.github.chris2011.netbeans.plugins.vscodelook.project;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.Window;
import java.beans.PropertyChangeListener;
import java.io.File;
import java.util.Map;
import org.netbeans.api.project.FileOwnerQuery;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ui.OpenProjects;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.windows.Mode;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/**
 * "Open Project in New Window" in the same NetBeans instance (SPEC.md 3): the project opens alongside the others and
 * gets a window of its own, a separated editor mode of NetBeans' window system ({@code createModeFromXml}, public
 * API), with activity bar, side bar (Explorer = this project), menu, search box and status bar ({@link ProjectFrame}).
 * Its editor area shows only files (while none is open: {@link EmptyEditor}); every document of the project opens
 * there, wherever it was opened from. The windows of the bottom panel (Output, Notifications, ...) used from it go to
 * its panel window, a second separated mode docked below it. Closing the project closes both. The windows survive a
 * restart (NetBeans keeps separated modes; the project of each window is remembered under
 * {@code projectWindows.<mode>}).
 */
public final class ProjectWindows {

    static final String PREFIX = "vscodeProject";
    private static final String PREF = "projectWindows.";
    /** Mode name to project folder; read off the EDT, too ({@link ProjectScope}). */
    private static final Map<String, File> WINDOWS = new java.util.concurrent.ConcurrentHashMap<>();
    private static boolean listening;

    private ProjectWindows() {
    }

    /** Opens {@code project} (without closing the others) in its own window. Call on the EDT. */
    public static void open(Project project) {
        listen();
        File dir = FileUtil.toFile(project.getProjectDirectory());
        Mode mode = modeFor(dir); // first: the project never shows up in the main window
        OpenProjects.getDefault().open(new Project[] {project}, false, true);
        TopComponent empty = emptyEditor(mode, dir);
        empty.open();
        empty.requestActive();
        ProjectFrame.decorate(empty, mode, dir);
        moveOpenDocuments(project, mode);
    }

    /** The empty-editor tab of a project window (made when missing, docked there). */
    static TopComponent emptyEditor(Mode mode, File dir) {
        for (TopComponent tc : TopComponent.getRegistry().getOpened()) {
            if (tc instanceof EmptyEditor && ((EmptyEditor) tc).dir.equals(dir)) {
                return tc;
            }
        }
        String name = dir.getName();
        try {
            Project p = io.github.chris2011.netbeans.plugins.vscodelook.project.OpenProjectAction.findProject(dir);
            if (p != null) {
                name = org.netbeans.api.project.ProjectUtils.getInformation(p).getDisplayName();
            }
        } catch (java.io.IOException ex) {
            // folder name
        }
        EmptyEditor e = new EmptyEditor(dir, name);
        mode.dockInto(e);
        return e;
    }

    /** Only files in the editor area: the empty-editor tab goes when one opens, comes back when the last closes. */
    static void updateEmptyEditor(Mode mode) {
        File dir = WINDOWS.get(mode.getName());
        if (dir == null) {
            return;
        }
        TopComponent[] open = WindowManager.getDefault().getOpenedTopComponents(mode);
        boolean files = java.util.Arrays.stream(open).anyMatch(tc -> !(tc instanceof EmptyEditor));
        for (TopComponent tc : open) {
            if (tc instanceof EmptyEditor && files) {
                tc.close();
            }
        }
        if (!files && open.length == 0) {
            ProjectFrame frame = ProjectFrame.ofMode(mode);
            if (frame == null || !frame.closing) { // the window's close button closes the window, not just the files
                emptyEditor(mode, dir).open();
            }
        }
    }

    // ---- panel windows (Output, Notifications, ...) follow the window they are used in -------------------

    /** Client property of a window moved into a project window: the mode it came from. */
    static final String HOME = "vscodelook.homeMode";
    /** Modes of the main window whose windows follow into project windows: the bottom panel. */
    static final java.util.Set<String> PANEL_MODES = java.util.Set.of("output");

    /** Puts {@code tc} into a project window as a tab, remembering where it lived. Call on the EDT. */
    static void bringInto(TopComponent tc, Mode target) {
        Mode now = WindowManager.getDefault().findMode(tc);
        if (now != target) {
            if (tc.getClientProperty(HOME) == null && now != null && !isProjectMode(now)) {
                tc.putClientProperty(HOME, now.getName());
            }
            target.dockInto(tc);
        }
        tc.open();
        tc.requestActive();
    }

    /** Back to the mode it came from in the main window. Call on the EDT. */
    static void sendHome(TopComponent tc) {
        Object home = tc.getClientProperty(HOME);
        Mode mode = home == null ? null : WindowManager.getDefault().findMode(String.valueOf(home));
        if (mode != null) {
            tc.putClientProperty(HOME, null);
            mode.dockInto(tc);
            tc.open();
            tc.requestVisible();
        } else {
            tc.close();
        }
    }

    static boolean isProjectMode(Mode mode) {
        return mode != null && mode.getName().startsWith(PREFIX);
    }


    /**
     * A window of the bottom panel was opened or activated while {@code active} was the focused window: into that
     * project window as a tab, or back to its place when it is used from the main window (SPEC.md 3).
     */
    static void follow(TopComponent tc, Window active) {
        Mode now = WindowManager.getDefault().findMode(tc);
        boolean panel = now != null && (PANEL_MODES.contains(now.getName()) || tc.getClientProperty(HOME) != null);
        if (!panel) {
            return;
        }
        ProjectFrame frame = ProjectFrame.of(active); // the project window or its panel window
        if (frame != null && now != panelFor(frame.mode)) {
            bringInto(tc, panelFor(frame.mode));
            frame.attachPanel();
        } else if (frame == null && active == WindowManager.getDefault().getMainWindow() && isProjectMode(now)) {
            sendHome(tc);
        }
    }

    /** The project's window, created when missing. */
    static Mode modeFor(File dir) {
        String name = PREFIX + Integer.toHexString(dir.getAbsolutePath().hashCode());
        Mode mode = WindowManager.getDefault().findMode(name);
        if (mode == null) {
            mode = WindowManager.getDefault().createModeFromXml(xml(name, bounds()));
        }
        Settings.prefs().put(PREF + name, dir.getAbsolutePath());
        if (WINDOWS.put(name, dir) == null) {
            ProjectScope.changed();
        }
        return mode;
    }

    /** A separated (own window) editor mode; permanent: the empty-editor tab comes back after the last file. */
    static String xml(String name, Rectangle b) {
        return xml(name, "editor", true, b);
    }

    static String xml(String name, String kind, boolean permanent, Rectangle b) {
        // like the .wsmode files NetBeans writes itself: no DOCTYPE (the 2.4 DTD is not in its catalog)
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<mode version=\"2.4\">\n"
                + "    <name unique=\"" + name + "\"/>\n"
                + "    <kind type=\"" + kind + "\"/>\n"
                + "    <state type=\"separated\"/>\n"
                + "    <bounds x=\"" + b.x + "\" y=\"" + b.y + "\" width=\"" + b.width + "\" height=\"" + b.height + "\"/>\n"
                + "    <frame state=\"0\"/>\n"
                + "    <empty-behavior permanent=\"" + permanent + "\"/>\n"
                + "</mode>\n";
    }

    static final String PANEL = "Panel";

    /** The panel window of a project window (bottom panel: Output, Notifications, ...), made when missing. */
    static Mode panelFor(Mode editor) {
        String name = editor.getName() + PANEL;
        Mode panel = WindowManager.getDefault().findMode(name);
        if (panel == null) {
            ProjectFrame frame = ProjectFrame.ofMode(editor);
            Rectangle b = frame != null ? frame.panelBounds() : new Rectangle(100, 600, 1000, 260);
            panel = WindowManager.getDefault().createModeFromXml(xml(name, "view", false, b));
        }
        return panel;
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

    /** The window of the project owning {@code file}, or null. */
    static Mode windowOf(FileObject file) {
        Project owner = file == null ? null : FileOwnerQuery.getOwner(file);
        File dir = owner == null ? null : FileUtil.toFile(owner.getProjectDirectory());
        if (dir == null) {
            return null;
        }
        for (Map.Entry<String, File> e : WINDOWS.entrySet()) {
            if (e.getValue().equals(dir)) {
                return WindowManager.getDefault().findMode(e.getKey());
            }
        }
        return null;
    }

    /** Documents of the project already open elsewhere move to its window. */
    private static void moveOpenDocuments(Project project, Mode target) {
        for (TopComponent tc : TopComponent.getRegistry().getOpened()) {
            route(tc, target);
        }
    }

    /** A document of a project with a window goes into that window (if it is in an editor window elsewhere). */
    static void route(TopComponent tc, Mode only) {
        DataObject d = tc.getLookup().lookup(DataObject.class);
        if (d == null || tc instanceof EmptyEditor) {
            return;
        }
        Mode target = windowOf(d.getPrimaryFile());
        Mode now = WindowManager.getDefault().findMode(tc);
        if (target != null && (only == null || only == target) && now != target
                && (now == null || WindowManager.getDefault().isEditorMode(now))) {
            target.dockInto(tc);
            tc.open();
        } else if (target == null && only == null && isProjectMode(now)) {
            // NetBeans opens documents in the editor area used last: a file of a main window project goes back there
            Project owner = FileOwnerQuery.getOwner(d.getPrimaryFile());
            Mode main = WindowManager.getDefault().findMode("editor");
            if (main != null && owner != null
                    && java.util.Arrays.asList(ProjectScope.MAIN.projects()).contains(owner)) {
                main.dockInto(tc);
                tc.open();
                tc.requestActive();
            }
        }
    }

    private static final PropertyChangeListener CLOSED = e -> {
        if (TopComponent.Registry.PROP_TC_CLOSED.equals(e.getPropertyName())) {
            javax.swing.SwingUtilities.invokeLater(() -> {
                for (String name : new java.util.ArrayList<>(WINDOWS.keySet())) {
                    Mode mode = WindowManager.getDefault().findMode(name);
                    if (mode != null) {
                        updateEmptyEditor(mode);
                    }
                }
            });
        }
    };

    private static final PropertyChangeListener OPENED = e -> {
        boolean opened = TopComponent.Registry.PROP_TC_OPENED.equals(e.getPropertyName());
        boolean activated = TopComponent.Registry.PROP_ACTIVATED.equals(e.getPropertyName());
        if ((opened || activated) && e.getNewValue() instanceof TopComponent) {
            TopComponent tc = (TopComponent) e.getNewValue();
            // the window it was used from, before activating it moves the focus
            Window active = java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow();
            javax.swing.SwingUtilities.invokeLater(() -> {
                if (opened) {
                    route(tc, null);
                }
                follow(tc, active);
                Mode now = WindowManager.getDefault().findMode(tc);
                if (opened && now != null && WINDOWS.containsKey(now.getName())) {
                    updateEmptyEditor(now);
                }
                Mode mode = WindowManager.getDefault().findMode(tc);
                File dir = mode == null ? null : WINDOWS.get(mode.getName());
                if (dir != null) {
                    ProjectFrame.decorate(tc, mode, dir); // windows restored at startup get their frame parts
                }
            });
        }
    };

    private static final PropertyChangeListener PROJECTS = e -> {
        if (OpenProjects.PROPERTY_OPEN_PROJECTS.equals(e.getPropertyName())) {
            javax.swing.SwingUtilities.invokeLater(ProjectWindows::closeWindowsOfClosedProjects);
        }
    };

    /** A project closed: its window goes (documents close with it, as when NetBeans closes a project). */
    static void closeWindowsOfClosedProjects() {
        java.util.Set<File> open = new java.util.HashSet<>();
        for (Project p : OpenProjects.getDefault().getOpenProjects()) {
            File f = FileUtil.toFile(p.getProjectDirectory());
            if (f != null) {
                open.add(f);
            }
        }
        for (java.util.Iterator<Map.Entry<String, File>> it = WINDOWS.entrySet().iterator(); it.hasNext();) {
            Map.Entry<String, File> e = it.next();
            if (!open.contains(e.getValue())) {
                Mode mode = WindowManager.getDefault().findMode(e.getKey());
                ProjectFrame frame = mode == null ? null : ProjectFrame.ofMode(mode);
                if (frame != null) {
                    frame.closing = true;
                }
                closePanel(e.getKey());
                if (mode != null) {
                    for (TopComponent tc : WindowManager.getDefault().getOpenedTopComponents(mode)) {
                        tc.close();
                    }
                    WindowManager.getDefault().removeMode(mode);
                }
                Settings.prefs().remove(PREF + e.getKey());
                it.remove();
                ProjectScope.changed();
            }
        }
    }

    /** The panel window of a project window goes; its windows (Output, ...) back to the main window first. */
    static void closePanel(String editorMode) {
        Mode panel = WindowManager.getDefault().findMode(editorMode + PANEL);
        if (panel != null) {
            for (TopComponent tc : WindowManager.getDefault().getOpenedTopComponents(panel)) {
                sendHome(tc);
            }
            WindowManager.getDefault().removeMode(panel);
        }
    }

    /** The project window's close button: the window and its panel go, the project goes to the main window. */
    static void windowClosed(Mode mode) {
        closePanel(mode.getName());
        for (TopComponent tc : WindowManager.getDefault().getOpenedTopComponents(mode)) {
            tc.close();
        }
        WindowManager.getDefault().removeMode(mode);
        Settings.prefs().remove(PREF + mode.getName());
        WINDOWS.remove(mode.getName());
        ProjectScope.changed();
    }

    /** The project is to open in the main window: its own window, if any, goes. Call on the EDT. */
    static void release(File dir) {
        for (Map.Entry<String, File> e : WINDOWS.entrySet()) {
            Mode mode = e.getValue().equals(dir) ? WindowManager.getDefault().findMode(e.getKey()) : null;
            if (mode != null) {
                ProjectFrame frame = ProjectFrame.ofMode(mode);
                if (frame != null) {
                    frame.closing = true;
                }
                windowClosed(mode);
            }
        }
    }

    /** The project window {@code w} is or belongs to (panel window, dialog), or null. */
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
        for (ProjectFrame f : ProjectFrame.all()) {
            if (f.dir.equals(dir)) {
                return f.window;
            }
        }
        return null;
    }

    /** A project window or its panel window, not their dialogs (palette keys). */
    public static boolean isProjectWindow(Window w) {
        ProjectFrame f = ProjectFrame.of(w);
        return f != null && (f.window == w || f.panelWindow() == w);
    }

    /** Sections were dragged in some window: all project windows show the new layout. */
    public static void sectionsMoved() {
        ProjectFrame.all().forEach(ProjectFrame::sectionsMoved);
    }

    /** Routing on: called at startup (windows from the last session) and when the first window opens. */
    public static void listen() {
        if (listening) {
            return;
        }
        listening = true;
        try {
            for (String key : Settings.prefs().keys()) {
                if (key.startsWith(PREF)) {
                    WINDOWS.put(key.substring(PREF.length()), new File(Settings.prefs().get(key, "")));
                }
            }
        } catch (java.util.prefs.BackingStoreException ex) {
            // nothing remembered
        }
        TopComponent.getRegistry().addPropertyChangeListener(OPENED);
        TopComponent.getRegistry().addPropertyChangeListener(CLOSED);
        OpenProjects.getDefault().addPropertyChangeListener(PROJECTS);
        javax.swing.SwingUtilities.invokeLater(() -> { // project windows from the last session
            for (TopComponent tc : TopComponent.getRegistry().getOpened()) {
                Mode mode = WindowManager.getDefault().findMode(tc);
                File dir = mode == null ? null : WINDOWS.get(mode.getName());
                if (dir != null) {
                    ProjectFrame.decorate(tc, mode, dir);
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
            javax.swing.SwingUtilities.invokeLater(ProjectWindows::restoreEmptyWindows);
        });
    }

    private static final org.openide.util.RequestProcessor RP = new org.openide.util.RequestProcessor(ProjectWindows.class);

    /**
     * A project window without files has nothing NetBeans would restore: show it again with the empty editor, else its
     * project would be in no window. Projects that are gone lose their window.
     */
    private static void restoreEmptyWindows() {
        closeWindowsOfClosedProjects();
        for (File dir : new java.util.ArrayList<>(WINDOWS.values())) {
            Mode mode = modeFor(dir);
            if (WindowManager.getDefault().getOpenedTopComponents(mode).length == 0) {
                TopComponent empty = emptyEditor(mode, dir);
                empty.open();
                ProjectFrame.decorate(empty, mode, dir);
            }
        }
    }

    public static void unlisten() {
        listening = false;
        for (ProjectFrame f : ProjectFrame.all()) {
            f.dispose();
        }
        TopComponent.getRegistry().removePropertyChangeListener(OPENED);
        TopComponent.getRegistry().removePropertyChangeListener(CLOSED);
        OpenProjects.getDefault().removePropertyChangeListener(PROJECTS);
    }

    /** E2E: what the project window of {@code modeName} has: activity bar, burger, search box, side bar view. */
    public static String frameReport(String modeName) {
        for (ProjectFrame f : ProjectFrame.all()) {
            if (f.mode.getName().equals(modeName)) {
                javax.swing.JMenuBar menus = ((javax.swing.RootPaneContainer) f.window).getRootPane().getJMenuBar();
                boolean burger = false;
                boolean search = false;
                for (java.awt.Component c : menus == null ? new java.awt.Component[0] : menus.getComponents()) {
                    burger |= c instanceof io.github.chris2011.netbeans.plugins.vscodelook.menu.BurgerMenu && c.isVisible();
                    search |= c instanceof io.github.chris2011.netbeans.plugins.vscodelook.palette.PaletteSearchBox;
                }
                TopComponent selected = f.mode.getSelectedTopComponent();
                return "bar=" + (f.bar.isShowing()) + " burger=" + burger + " search=" + search + " view=" + f.shownView()
                        + " status=" + f.statusShowing() + " editor=" + (selected == null ? "-" : selected.getClass().getSimpleName());
            }
        }
        return "no frame";
    }

    /** E2E: {@code tc} used from the project window comes in as a tab, used from the main window goes back. */
    public static String followReport(String modeName, TopComponent tc) {
        for (ProjectFrame f : ProjectFrame.all()) {
            if (f.mode.getName().equals(modeName)) {
                follow(tc, f.window);
                String in = WindowManager.getDefault().findMode(tc).getName();
                follow(tc, WindowManager.getDefault().getMainWindow());
                return in + " -> " + WindowManager.getDefault().findMode(tc).getName();
            }
        }
        return "no frame";
    }

    /** Mode names of the project windows (tests, E2E). */
    public static Map<String, File> windows() {
        return WINDOWS;
    }
}
