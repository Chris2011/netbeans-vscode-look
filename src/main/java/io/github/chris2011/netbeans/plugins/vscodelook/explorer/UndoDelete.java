package io.github.chris2011.netbeans.plugins.vscodelook.explorer;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.awt.event.ActionEvent;
import java.beans.PropertyChangeListener;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;
import javax.swing.Action;
import javax.swing.ImageIcon;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import org.netbeans.api.project.FileOwnerQuery;
import org.netbeans.api.project.Project;
import org.netbeans.api.queries.SharabilityQuery;
import org.openide.awt.Notification;
import org.openide.awt.NotificationDisplayer;
import org.openide.filesystems.FileAttributeEvent;
import org.openide.filesystems.FileChangeListener;
import org.openide.filesystems.FileEvent;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileRenameEvent;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.modules.Places;
import org.openide.nodes.Node;
import org.openide.util.RequestProcessor;

/**
 * Undo of a delete (SPEC.md 2z): Delete in a tree of the side bar copies the selected files and folders of open
 * projects first; once they are gone (after NetBeans' confirmation or Safe Delete), a notification offers them back
 * for some seconds (option, 30 by default). Deletes close together make one notification. Public APIs only: the
 * explorer's delete action, wrapped, and a file listener for the delete itself.
 */
public final class UndoDelete {

    public static final String KEY = "files.undoDelete";
    public static final String SECONDS = "files.undoDeleteSeconds";
    /** shortcut: a delete bigger than this is not kept, copying it would hold the delete up; a trash folder would not */
    static final long MAX_BYTES = 50L * 1024 * 1024;
    /** A confirmation left open longer: the copy goes. */
    private static final int WAIT_MS = 10 * 60 * 1000;
    private static final Logger LOG = Logger.getLogger(UndoDelete.class.getName());
    private static final RequestProcessor RP = new RequestProcessor(UndoDelete.class.getName());
    private static final AtomicInteger IDS = new AtomicInteger();
    /** Deleted, not yet in a notification. */
    private static final List<Kept> BATCH = new ArrayList<>();

    /** A deleted file and its copy. */
    record Kept(File file, Path copy) {
    }

    private UndoDelete() {
    }

    public static boolean enabled() {
        return Settings.prefs().getBoolean(KEY, true);
    }

    public static int seconds() {
        try {
            return Math.max(1, Integer.parseInt(Settings.prefs().get(SECONDS, "30")));
        } catch (NumberFormatException e) {
            return 30;
        }
    }

    /** {@code delete}, which first keeps a copy of the files of {@code selection}. */
    public static Action wrap(Action delete, Supplier<Node[]> selection) {
        return new Action() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (enabled()) {
                    keep(files(selection.get()));
                }
                delete.actionPerformed(e);
            }

            @Override
            public Object getValue(String key) {
                return delete.getValue(key);
            }

            @Override
            public void putValue(String key, Object value) {
                delete.putValue(key, value);
            }

            @Override
            public void setEnabled(boolean b) {
                delete.setEnabled(b);
            }

            @Override
            public boolean isEnabled() {
                return delete.isEnabled();
            }

            @Override
            public void addPropertyChangeListener(PropertyChangeListener l) {
                delete.addPropertyChangeListener(l);
            }

            @Override
            public void removePropertyChangeListener(PropertyChangeListener l) {
                delete.removePropertyChangeListener(l);
            }
        };
    }

    /** The files of the nodes worth keeping; one inside another selected one is in its copy. */
    public static List<File> files(Node[] nodes) {
        Set<File> all = new LinkedHashSet<>();
        for (Node n : nodes) {
            DataObject d = n.getLookup().lookup(DataObject.class);
            for (FileObject fo : d != null ? d.files() : Set.<FileObject>of()) {
                File f = FileUtil.toFile(fo);
                if (f != null && worth(fo)) {
                    all.add(f);
                }
            }
        }
        List<File> out = new ArrayList<>();
        for (File f : all) {
            boolean inner = false;
            for (File p = f.getParentFile(); p != null && !inner; p = p.getParentFile()) {
                inner = all.contains(p);
            }
            if (!inner) {
                out.add(f);
            }
        }
        return out;
    }

    /** Files of a project that belong to its sources (not build output, not private settings); a project window's too. */
    static boolean worth(FileObject fo) {
        Project p = FileOwnerQuery.getOwner(fo);
        if (p == null || fo.equals(p.getProjectDirectory())) {
            return false;
        }
        return SharabilityQuery.getSharability(fo) != SharabilityQuery.Sharability.NOT_SHARABLE;
    }

    /** Copies the files and waits for their delete; one not deleted in time (cancelled) loses its copy. */
    static void keep(List<File> files) {
        for (File f : files) {
            Path copy;
            try {
                copy = Places.getCacheSubdirectory("vscodelook/deleted/" + IDS.incrementAndGet()).toPath().resolve(f.getName());
                if (!copy(f.toPath(), copy)) {
                    delete(copy.getParent());
                    continue;
                }
            } catch (IOException | UncheckedIOException e) {
                LOG.log(Level.FINE, "copy before the delete", e);
                continue;
            }
            Kept k = new Kept(f, copy);
            FileChangeListener[] l = {null};
            Timer[] wait = {null};
            l[0] = new FileChangeListener() {
                @Override
                public void fileDeleted(FileEvent fe) {
                    if (!f.exists()) {
                        stop();
                        deleted(k);
                    }
                }

                private void stop() {
                    SwingUtilities.invokeLater(() -> {
                        if (wait[0] != null) {
                            wait[0].stop();
                        }
                    });
                    try {
                        FileUtil.removeFileChangeListener(l[0], f);
                    } catch (IllegalArgumentException e) {
                        // removed already
                    }
                }

                @Override
                public void fileFolderCreated(FileEvent fe) {
                }

                @Override
                public void fileDataCreated(FileEvent fe) {
                }

                @Override
                public void fileChanged(FileEvent fe) {
                }

                @Override
                public void fileRenamed(FileRenameEvent fe) {
                }

                @Override
                public void fileAttributeChanged(FileAttributeEvent fe) {
                }
            };
            FileUtil.addFileChangeListener(l[0], f);
            SwingUtilities.invokeLater(() -> {
                wait[0] = new Timer(WAIT_MS, e -> {
                    try {
                        FileUtil.removeFileChangeListener(l[0], f);
                    } catch (IllegalArgumentException ex) {
                        return; // deleted meanwhile
                    }
                    RP.post(() -> delete(copy.getParent()));
                });
                wait[0].setRepeats(false);
                wait[0].start();
            });
        }
    }

    /** Copies {@code from} (file or folder) to {@code to}; false: too big. */
    static boolean copy(Path from, Path to) throws IOException {
        long[] size = {0};
        try (Stream<Path> all = Files.walk(from)) {
            for (Path p : (Iterable<Path>) all::iterator) {
                Path target = to.resolve(from.relativize(p).toString());
                if (Files.isDirectory(p)) {
                    Files.createDirectories(target);
                } else {
                    size[0] += Files.size(p);
                    if (size[0] > MAX_BYTES) {
                        return false;
                    }
                    Files.createDirectories(target.getParent());
                    Files.copy(p, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
                }
            }
        }
        return true;
    }

    static void delete(Path p) {
        if (p == null || !Files.exists(p)) {
            return;
        }
        try (Stream<Path> all = Files.walk(p)) {
            all.sorted(Comparator.reverseOrder()).forEach(x -> x.toFile().delete());
        } catch (IOException e) {
            LOG.log(Level.FINE, "copy of a deleted file", e);
        }
    }

    private static void deleted(Kept k) {
        synchronized (BATCH) {
            BATCH.add(k);
        }
        SwingUtilities.invokeLater(() -> {
            Timer t = new Timer(300, e -> notifyBatch()); // a selection: one notification
            t.setRepeats(false);
            t.start();
        });
    }

    private static void notifyBatch() {
        List<Kept> kept;
        synchronized (BATCH) {
            if (BATCH.isEmpty()) {
                return;
            }
            kept = new ArrayList<>(BATCH);
            BATCH.clear();
        }
        int s = seconds();
        String title = kept.size() == 1 ? "Deleted " + kept.get(0).file().getName() : "Deleted " + kept.size() + " files";
        boolean[] done = {false};
        Notification[] n = {null};
        n[0] = NotificationDisplayer.getDefault().notify(title, new ImageIcon(new java.awt.image.BufferedImage(16, 16,
                java.awt.image.BufferedImage.TYPE_INT_ARGB)), "Undo (for " + s + " seconds)", e -> {
            if (!done[0]) {
                done[0] = true;
                n[0].clear();
                RP.post(() -> restore(kept));
            }
        });
        Timer expire = new Timer(s * 1000, e -> {
            if (!done[0]) {
                done[0] = true;
                n[0].clear();
                RP.post(() -> kept.forEach(k -> delete(k.copy().getParent())));
            }
        });
        expire.setRepeats(false);
        expire.start();
    }

    /** Puts the files back where they were and tells the IDE. */
    static void restore(List<Kept> kept) {
        for (Kept k : kept) {
            try {
                copy(k.copy(), k.file().toPath());
                FileUtil.refreshFor(k.file().getParentFile());
            } catch (IOException | UncheckedIOException e) {
                LOG.log(Level.WARNING, "Cannot restore " + k.file(), e);
            } finally {
                delete(k.copy().getParent());
            }
        }
    }
}
