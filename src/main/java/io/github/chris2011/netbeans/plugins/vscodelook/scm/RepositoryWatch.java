package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import com.sun.nio.file.ExtendedWatchEventModifier;
import io.github.chris2011.netbeans.plugins.vscodelook.common.GeneratedFolders;
import java.io.File;
import java.io.IOException;
import java.nio.file.ClosedWatchServiceException;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Tells which repositories have changed files. One watch covers a whole working tree (Windows, {@code FILE_TREE}):
 * NetBeans' recursive listeners visit every folder first, which took minutes with several large repositories. Where
 * the system cannot do that there is no watch; NetBeans' own file events still come ({@link ScmView}).
 */
final class RepositoryWatch {

    private static final Logger LOG = Logger.getLogger(RepositoryWatch.class.getName());

    private final Consumer<File> changed;
    private final Map<WatchKey, File> keys = new ConcurrentHashMap<>();
    private WatchService service;
    private boolean closed;

    /** {@code changed} gets the root of a repository, on the thread of this watch. */
    RepositoryWatch(Consumer<File> changed) {
        this.changed = changed;
    }

    /** Watches exactly {@code roots} from now on. */
    synchronized void watch(Set<File> roots) {
        if (closed) {
            return;
        }
        keys.forEach((key, root) -> {
            if (!roots.contains(root)) {
                keys.remove(key);
                key.cancel();
            }
        });
        for (File root : roots) {
            if (!keys.containsValue(root)) {
                try {
                    if (service == null) {
                        service = FileSystems.getDefault().newWatchService();
                        Thread t = new Thread(() -> run(service), "VS Code Look: repositories");
                        t.setDaemon(true);
                        t.start();
                    }
                    keys.put(root.toPath().register(service, new WatchEvent.Kind<?>[] {StandardWatchEventKinds.ENTRY_CREATE,
                        StandardWatchEventKinds.ENTRY_DELETE, StandardWatchEventKinds.ENTRY_MODIFY},
                            ExtendedWatchEventModifier.FILE_TREE), root);
                } catch (IOException | UnsupportedOperationException | LinkageError ex) {
                    LOG.log(Level.FINE, "No watch for " + root, ex);
                }
            }
        }
    }

    synchronized void close() {
        closed = true;
        keys.clear();
        if (service != null) {
            try {
                service.close(); // ends the thread
            } catch (IOException ex) {
                LOG.log(Level.FINE, null, ex);
            }
        }
    }

    private void run(WatchService from) {
        try {
            while (true) {
                WatchKey key = from.take();
                File root = keys.get(key);
                boolean matters = false;
                for (WatchEvent<?> e : key.pollEvents()) {
                    matters |= e.kind() == StandardWatchEventKinds.OVERFLOW || matters((Path) e.context())
                            // a folder "changes" with each file in it, also a generated one
                            && !(e.kind() == StandardWatchEventKinds.ENTRY_MODIFY && root != null
                                    && new File(root, e.context().toString()).isDirectory());
                }
                if (matters && root != null) {
                    changed.accept(root);
                }
                if (!key.reset()) {
                    keys.remove(key); // the repository is gone
                }
            }
        } catch (InterruptedException | ClosedWatchServiceException ex) {
            // closed
        }
    }

    /**
     * Not generated folders. Of {@code .git} only HEAD and its log (commit, checkout, pull), the branches (fetch, push)
     * and the index (add, reset); the index not while NetBeans' library reads the status: that rewrites it and would
     * refresh forever.
     */
    static boolean matters(Path inRepository) {
        if (inRepository.startsWith(".git")) {
            String name = inRepository.toString().replace(File.separatorChar, '/');
            return name.equals(".git/HEAD") || name.equals(".git/logs/HEAD") || name.equals(".git/packed-refs")
                    || name.startsWith(".git/refs/") && !name.endsWith(".lock")
                    || name.equals(".git/index") && GitStatusCommand.inUse() != null;
        }
        for (Path name : inRepository) {
            if (GeneratedFolders.is(name.toString())) {
                return false;
            }
        }
        return true;
    }
}
