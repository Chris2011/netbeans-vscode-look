package io.github.chris2011.netbeans.plugins.vscodelook.palette;

import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import java.io.File;
import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ProjectUtils;
import org.netbeans.api.project.SourceGroup;
import org.netbeans.api.project.Sources;
import org.netbeans.api.project.ui.OpenProjects;
import org.netbeans.api.queries.SharabilityQuery;
import org.openide.filesystems.FileAttributeEvent;
import org.openide.filesystems.FileChangeListener;
import org.openide.filesystems.FileEvent;
import org.openide.filesystems.FileRenameEvent;
import org.openide.filesystems.FileUtil;
import org.openide.util.RequestProcessor;

/**
 * All files of a window's projects, as flat arrays so the palette can scan them per keystroke (SPEC.md 2b).
 * Built with java.nio in the background; any file or project change marks it stale and the next search rebuilds it.
 */
public final class FileIndex {

    /** Folders never worth searching for files. */
    static final Set<String> SKIP = Set.of(".git", ".hg", ".svn", "node_modules", "target", "build", "dist", "out",
            ".gradle", ".idea", ".vscode", "nbproject/private", "__pycache__", ".nb-gradle");

    /** The main window's projects. */
    public static final FileIndex INSTANCE = new FileIndex(ProjectScope.MAIN);
    private static final Map<ProjectScope, FileIndex> WINDOWS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final RequestProcessor RP = new RequestProcessor(FileIndex.class.getName(), 1);

    /** Snapshot: display path ("project/dir/File.java"), lower case path, file name (both cases), the file. */
    public static final class Snapshot {
        public final String[] paths;
        public final String[] lower;
        public final String[] names;
        public final String[] namesLower;
        public final int[] nameStart;
        public final File[] files;

        Snapshot(List<String> paths, List<File> files) {
            int n = paths.size();
            this.paths = paths.toArray(new String[n]);
            this.files = files.toArray(new File[n]);
            this.lower = new String[n];
            this.names = new String[n];
            this.namesLower = new String[n];
            this.nameStart = new int[n];
            for (int i = 0; i < n; i++) {
                lower[i] = this.paths[i].toLowerCase(Locale.ROOT);
                nameStart[i] = this.paths[i].lastIndexOf('/') + 1;
                names[i] = this.paths[i].substring(nameStart[i]);
                namesLower[i] = lower[i].substring(nameStart[i]);
            }
        }
    }

    private volatile Snapshot snapshot = new Snapshot(List.of(), List.of());
    private volatile boolean stale = true;
    private volatile RequestProcessor.Task building;
    private final Set<File> watched = new HashSet<>();
    private final FileChangeListener onChange = new FileChangeListener() {
        @Override
        public void fileFolderCreated(FileEvent fe) {
            stale = true;
        }

        @Override
        public void fileDataCreated(FileEvent fe) {
            stale = true;
        }

        @Override
        public void fileChanged(FileEvent fe) {
            // content changes do not change the file list
        }

        @Override
        public void fileDeleted(FileEvent fe) {
            stale = true;
        }

        @Override
        public void fileRenamed(FileRenameEvent fe) {
            stale = true;
        }

        @Override
        public void fileAttributeChanged(FileAttributeEvent fe) {
        }
    };

    private final ProjectScope scope;
    private final java.beans.PropertyChangeListener onProjects = e -> stale = true;
    private final javax.swing.event.ChangeListener onWindows = e -> stale = true;

    private FileIndex(ProjectScope scope) {
        this.scope = scope;
        OpenProjects.getDefault().addPropertyChangeListener(onProjects);
        ProjectScope.addChangeListener(onWindows);
    }

    /** The files of one window's projects. */
    public static FileIndex of(ProjectScope scope) {
        return scope == ProjectScope.MAIN ? INSTANCE : WINDOWS.computeIfAbsent(scope, FileIndex::new);
    }

    /** A project window closed: its index stops listening. */
    public static void dispose(ProjectScope scope) {
        FileIndex i = WINDOWS.remove(scope);
        if (i != null) {
            OpenProjects.getDefault().removePropertyChangeListener(i.onProjects);
            ProjectScope.removeChangeListener(i.onWindows);
            RP.post(() -> i.watched.forEach(root -> FileUtil.removeRecursiveListener(i.onChange, root)));
        }
    }

    /** The current snapshot; starts a rebuild in the background when stale (callers keep using the old one). */
    public Snapshot get() {
        if (stale && (building == null || building.isFinished())) {
            stale = false;
            building = RP.post(this::build);
        }
        return snapshot;
    }

    /** Waits for a running build, for callers that need the fresh list (first palette use, tests). */
    public Snapshot fresh() {
        get();
        RequestProcessor.Task t = building;
        if (t != null) {
            t.waitFinished();
        }
        return snapshot;
    }

    private void build() {
        Map<File, String> roots = new LinkedHashMap<>(); // root folder -> project display name
        for (Project p : scope.projects()) {
            String name = ProjectUtils.getInformation(p).getDisplayName();
            for (SourceGroup g : ProjectUtils.getSources(p).getSourceGroups(Sources.TYPE_GENERIC)) {
                File root = FileUtil.toFile(g.getRootFolder());
                if (root != null) {
                    roots.putIfAbsent(root, name);
                }
            }
        }
        List<String> paths = new ArrayList<>();
        List<File> files = new ArrayList<>();
        Set<Path> seen = new HashSet<>();
        for (Map.Entry<File, String> r : roots.entrySet()) {
            Path root = r.getKey().toPath();
            try {
                Files.walkFileTree(root, new SimpleFileVisitor<Path>() {
                    @Override
                    public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                        if (!dir.equals(root) && (skip(root.relativize(dir).toString().replace('\\', '/'))
                                || !seen.add(dir)
                                || SharabilityQuery.getSharability(dir.toUri()) == SharabilityQuery.Sharability.NOT_SHARABLE)) {
                            return FileVisitResult.SKIP_SUBTREE;
                        }
                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                        if (attrs.isRegularFile()) {
                            paths.add(r.getValue() + "/" + root.relativize(file).toString().replace('\\', '/'));
                            files.add(file.toFile());
                        }
                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult visitFileFailed(Path file, IOException exc) {
                        return FileVisitResult.CONTINUE;
                    }
                });
            } catch (IOException ex) {
                // unreadable root: leave it out
            }
            synchronized (watched) {
                if (watched.add(r.getKey())) {
                    FileUtil.addRecursiveListener(onChange, r.getKey());
                }
            }
        }
        snapshot = new Snapshot(paths, files);
    }

    /** A relative folder path to leave out: a known build/VCS folder name, or a hidden folder. */
    static boolean skip(String relativeDir) {
        String name = relativeDir.substring(relativeDir.lastIndexOf('/') + 1);
        return SKIP.contains(name) || SKIP.contains(relativeDir) || (name.startsWith(".") && name.length() > 1);
    }
}
