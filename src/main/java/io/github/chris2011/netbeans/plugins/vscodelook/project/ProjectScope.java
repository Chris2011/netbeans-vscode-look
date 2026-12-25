package io.github.chris2011.netbeans.plugins.vscodelook.project;

import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityHost;
import java.awt.Component;
import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.io.File;
import java.util.ArrayList;
import java.util.Set;
import java.util.List;
import javax.swing.SwingUtilities;
import javax.swing.event.ChangeListener;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ui.OpenProjects;
import org.openide.filesystems.FileUtil;
import org.openide.util.ChangeSupport;

/**
 * The projects one window works with (SPEC.md 3): a project window its own projects (none in a new empty window), the
 * main window every open project that is in no other window. Explorer, Search, Source Control, the palette and new terminals ask their
 * window's scope instead of NetBeans' list of open projects, which is one for the whole IDE.
 */
public final class ProjectScope {

    /** The main window. */
    public static final ProjectScope MAIN = new ProjectScope(null);
    private static final ChangeSupport CHANGES = new ChangeSupport(ProjectScope.class);

    /** Mode of the window ({@link ProjectWindows}), null: the main window. */
    final String mode;

    ProjectScope(String mode) {
        this.mode = mode;
    }

    /** The project folders of this window; for the main window: those in no other window are not listed. Any thread. */
    private Set<File> dirs() {
        return ProjectWindows.dirsOf(mode);
    }

    /** The scope of the window {@code c} is in (or whose dialog or panel it is in). Call on the EDT. */
    public static ProjectScope of(Component c) {
        Window w = c instanceof Window ? (Window) c : c == null ? null : SwingUtilities.getWindowAncestor(c);
        ProjectFrame frame = ProjectFrame.of(w);
        return frame == null ? MAIN : frame.scope;
    }

    /** The scope of the window the user is in. Call on the EDT. */
    public static ProjectScope active() {
        return of(KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow());
    }

    /** The open projects of this window, in NetBeans' order. Any thread. */
    public Project[] projects() {
        List<Project> out = new ArrayList<>();
        Set<File> own = mode == null ? ProjectWindows.allDirs() : dirs();
        for (Project p : OpenProjects.getDefault().getOpenProjects()) {
            File f = FileUtil.toFile(p.getProjectDirectory());
            if (mode != null ? own.contains(f) : f == null || !own.contains(f)) {
                out.add(p);
            }
        }
        return out.toArray(new Project[0]);
    }

    /** NetBeans' main project when it is in this window, else the window's first project, else null. */
    public Project mainProject() {
        Project main = OpenProjects.getDefault().getMainProject();
        Project[] all = projects();
        for (Project p : all) {
            if (p.equals(main)) {
                return p;
            }
        }
        return all.length == 0 ? null : all[0];
    }

    /** A file of this window: of its projects; files of no window (no project, libraries) belong to the main window. */
    public boolean contains(File file) {
        if (mode != null) {
            return dirs().stream().anyMatch(d -> under(d, file));
        }
        if (ProjectWindows.allDirs().stream().noneMatch(d -> under(d, file))) {
            return true;
        }
        for (Project p : projects()) { // a parent project open in the main window keeps its modules' files
            File d = FileUtil.toFile(p.getProjectDirectory());
            if (d != null && under(d, file)) {
                return true;
            }
        }
        return false;
    }

    static boolean under(File dir, File file) {
        return file != null && file.toPath().startsWith(dir.toPath());
    }

    /** The editor area of this window, null when it is closed. Call on the EDT. */
    public org.openide.windows.Mode editors() {
        return org.openide.windows.WindowManager.getDefault().findMode(mode == null ? "editor" : mode);
    }

    /** The project window itself; null for the main window. Call on the EDT. */
    public ActivityHost host() {
        for (ProjectFrame f : ProjectFrame.all()) {
            if (f.scope == this) {
                return f;
            }
        }
        return null;
    }

    /** Every window with its scope, the main window first. Call on the EDT. */
    public static java.util.Map<Window, ProjectScope> windows() {
        java.util.Map<Window, ProjectScope> out = new java.util.LinkedHashMap<>();
        out.put(org.openide.windows.WindowManager.getDefault().getMainWindow(), MAIN);
        for (ProjectFrame f : ProjectFrame.all()) {
            out.put(f.window, f.scope);
        }
        return out;
    }

    /** Told when a project got or lost its own window: the main window's projects changed. Add weakly. */
    public static void addChangeListener(ChangeListener l) {
        CHANGES.addChangeListener(l);
    }

    public static void removeChangeListener(ChangeListener l) {
        CHANGES.removeChangeListener(l);
    }

    static void changed() {
        CHANGES.fireChange();
    }
}
