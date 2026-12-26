package io.github.chris2011.netbeans.plugins.vscodelook.startup;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.netbeans.api.project.FileOwnerQuery;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ui.OpenProjects;
import org.netbeans.modules.parsing.api.indexing.IndexingManager;
import org.openide.filesystems.FileObject;
import org.openide.util.RequestProcessor;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/**
 * The IDE is ready for work before every source folder was compared with its index: folders the index knows are taken
 * as they are ({@code netbeans.indexing.noRootsScan}, a switch of NetBeans that it asks for each folder), and compared
 * one project after the other once the start is over, those with open files first.
 */
public final class FastStart {

    public static final String KEY = "fastStart";
    static final String NO_SCAN = "netbeans.indexing.noRootsScan";
    private static final Logger LOG = Logger.getLogger(FastStart.class.getName());
    private static final RequestProcessor RP = new RequestProcessor("VS Code Look: index", 1);
    /** Between two projects: work that waits for the index gets its turn. */
    private static final int PAUSE = 1000;
    /** Seconds without indexing: the first scan is over. */
    private static final int QUIET = 5;
    private static boolean skipping;

    private FastStart() {
    }

    public static boolean isOn() {
        return Settings.prefs().getBoolean(KEY, true);
    }

    /** While modules start, before the projects open. */
    public static void install() {
        if (isOn() && System.getProperty(NO_SCAN) == null) { // set by the user: theirs
            System.setProperty(NO_SCAN, "true");
            skipping = true;
        }
    }

    /** The main window is there. {@code later}: work that reads the projects, it runs when they and the index are ready. */
    public static void uiReady(Runnable later) {
        if (skipping) {
            List<FileObject> open = openFiles();
            RP.post(() -> compare(open, later));
        } else {
            RP.post(later, 5000);
        }
    }

    private static List<FileObject> openFiles() {
        List<FileObject> files = new ArrayList<>();
        TopComponent active = TopComponent.getRegistry().getActivated();
        if (active != null) {
            files.add(active.getLookup().lookup(FileObject.class));
        }
        for (TopComponent t : TopComponent.getRegistry().getOpened()) {
            if (WindowManager.getDefault().isOpenedEditorTopComponent(t)) {
                files.add(t.getLookup().lookup(FileObject.class));
            }
        }
        files.removeIf(f -> f == null);
        return files;
    }

    private static void compare(List<FileObject> open, Runnable later) {
        long start = System.currentTimeMillis();
        Set<FileObject> dirs = new LinkedHashSet<>();
        try {
            List<Project> projects = Arrays.asList(OpenProjects.getDefault().openProjects().get());
            // the first scan is queued a little after the projects opened, in several parts
            for (int quiet = 0; quiet < QUIET; quiet++) {
                Thread.sleep(PAUSE);
                if (IndexingManager.getDefault().isIndexing()) {
                    quiet = -1;
                }
            }
            for (FileObject f : open) {
                Project p = FileOwnerQuery.getOwner(f);
                if (p != null && projects.contains(p)) {
                    dirs.add(p.getProjectDirectory());
                }
            }
            for (Project p : projects) {
                dirs.add(p.getProjectDirectory());
            }
        } catch (InterruptedException | ExecutionException ex) {
            LOG.log(Level.INFO, "projects did not open", ex);
        } finally {
            System.clearProperty(NO_SCAN);
        }
        LOG.info("Fast start: index ready " + (System.currentTimeMillis() - start) + " ms after the window");
        later.run();
        for (FileObject dir : dirs) {
            if (dir.isValid()) {
                IndexingManager.getDefault().refreshAllIndices(false, true, dir);
            }
            try {
                Thread.sleep(PAUSE);
            } catch (InterruptedException ex) {
                return;
            }
        }
        LOG.info("Fast start: " + dirs.size() + " projects compared with their index after "
                + (System.currentTimeMillis() - start) + " ms");
    }
}
