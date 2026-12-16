package io.github.chris2011.netbeans.plugins.vscodelook.explorer;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.swing.event.ChangeListener;
import org.netbeans.api.project.FileOwnerQuery;
import org.netbeans.api.project.Project;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.util.ChangeSupport;
import org.openide.util.RequestProcessor;

/**
 * When something was last done in a project, for "Sort By: Last Touched": its newest file (so work in another program
 * or in a terminal counts, and it survives a restart) or an edit in the IDE that is not saved yet.
 */
public final class LastTouched {

    private static final RequestProcessor RP = new RequestProcessor(LastTouched.class);
    private static final ChangeSupport CHANGES = new ChangeSupport(LastTouched.class);
    /** Made by tools, not by the user. */
    private static final Set<String> SKIPPED = Set.of("build", "target", "out", "dist", "bin", "node_modules", ".git", ".gradle",
            ".hg", ".svn", ".codegraph", ".metals", ".idea");
    /** A very large project is read this far. */
    private static final int MAX_FILES = 20_000;
    private static final long FRESH = 30_000;

    /** Newest file and when that was read. */
    private static final Map<File, long[]> NEWEST = new ConcurrentHashMap<>();
    private static final Map<File, Long> EDITED = new ConcurrentHashMap<>();
    private static Set<DataObject> modified = Set.of();

    /** A document was changed or saved. */
    private static final ChangeListener DOCUMENTS = e -> RP.post(LastTouched::documentsChanged);
    /** Back from another program: files may have changed there. */
    private static final java.beans.PropertyChangeListener ACTIVATED = e -> {
        if (e.getOldValue() == null && e.getNewValue() != null && "touched".equals(ExplorerHeaderActions.sort())) {
            NEWEST.clear();
            CHANGES.fireChange();
        }
    };

    private LastTouched() {
    }

    public static void install() {
        uninstall();
        DataObject.getRegistry().addChangeListener(DOCUMENTS);
        java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().addPropertyChangeListener("activeWindow", ACTIVATED);
    }

    public static void uninstall() {
        DataObject.getRegistry().removeChangeListener(DOCUMENTS);
        java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().removePropertyChangeListener("activeWindow", ACTIVATED);
    }

    public static void addChangeListener(ChangeListener l) {
        CHANGES.addChangeListener(l);
    }

    public static void removeChangeListener(ChangeListener l) {
        CHANGES.removeChangeListener(l);
    }

    private static void documentsChanged() {
        Set<DataObject> now = new HashSet<>(DataObject.getRegistry().getModifiedSet());
        Set<DataObject> changed = new HashSet<>(now);
        changed.addAll(modified);
        Set<DataObject> same = new HashSet<>(now);
        same.retainAll(modified);
        changed.removeAll(same); // newly modified, or saved
        modified = now;
        for (DataObject d : changed) {
            Project owner = FileOwnerQuery.getOwner(d.getPrimaryFile());
            File dir = owner == null ? null : FileUtil.toFile(owner.getProjectDirectory());
            if (dir != null) {
                EDITED.put(dir, System.currentTimeMillis());
            }
        }
        if (!changed.isEmpty() && "touched".equals(ExplorerHeaderActions.sort())) {
            CHANGES.fireChange();
        }
    }

    /** Milliseconds since 1970. Reads the project's files: not on the EDT. */
    static long of(File dir) {
        long now = System.currentTimeMillis();
        long[] known = NEWEST.get(dir);
        if (known == null || now - known[1] > FRESH) {
            known = new long[] {newest(dir), now};
            NEWEST.put(dir, known);
        }
        return Math.max(known[0], EDITED.getOrDefault(dir, 0L));
    }

    /** The newest file of a project; a repository inside it is work of its own. */
    static long newest(File dir) {
        long[] newest = new long[1];
        int[] files = new int[1];
        try {
            Files.walkFileTree(dir.toPath(), new SimpleFileVisitor<Path>() {
                @Override
                public FileVisitResult preVisitDirectory(Path d, BasicFileAttributes a) {
                    boolean root = d.equals(dir.toPath());
                    return !root && (SKIPPED.contains(d.getFileName().toString()) || Files.exists(d.resolve(".git")))
                            ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path f, BasicFileAttributes a) {
                    newest[0] = Math.max(newest[0], a.lastModifiedTime().toMillis());
                    return ++files[0] < MAX_FILES ? FileVisitResult.CONTINUE : FileVisitResult.TERMINATE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path f, IOException ex) {
                    return FileVisitResult.CONTINUE; // gone or not readable
                }
            });
        } catch (IOException ex) {
            // what was read counts
        }
        return newest[0];
    }
}
