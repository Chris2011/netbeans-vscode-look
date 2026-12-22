package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.explorer.UndoDelete;
import io.github.chris2011.netbeans.plugins.vscodelook.panel.Toasts;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.awt.Component;
import java.awt.event.MouseEvent;
import java.io.File;
import java.nio.file.Files;
import javax.swing.JComponent;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;

/** Undo of a delete (SPEC.md 2z): a notification gives a deleted file back; after its time it goes. */
final class UndoSteps extends E2ESupport {

    private static JComponent toast(String title) {
        int i = Toasts.shown().indexOf(title);
        return i < 0 ? null : Toasts.components().get(i);
    }

    private static FileObject made(File f, String text) throws Exception {
        Files.writeString(f.toPath(), text);
        return FileUtil.toFileObject(FileUtil.normalizeFile(f));
    }

    private static void delete(FileObject fo) throws Exception {
        onEdt(() -> {
            fo.delete();
            return null;
        });
    }

    /** As Delete in a tree of the side bar, without NetBeans' confirmation. */
    private static void deleteInTree(FileObject fo) throws Exception {
        org.openide.nodes.Node node = DataObject.find(fo).getNodeDelegate();
        onEdt(() -> {
            UndoDelete.wrap(new javax.swing.AbstractAction() {
                @Override
                public void actionPerformed(java.awt.event.ActionEvent e) {
                    try {
                        DataObject.find(fo).delete();
                    } catch (java.io.IOException ex) {
                        throw new java.io.UncheckedIOException(ex);
                    }
                }
            }, () -> new org.openide.nodes.Node[] {node}).actionPerformed(new java.awt.event.ActionEvent(node, 0, "delete"));
            return null;
        });
    }

    public Boolean undoDelete() throws Exception {
        String dirs = System.getProperty(E2EScenario.PROP + ".projects");
        if (dirs == null) {
            return null;
        }
        File dir = new File(dirs.split(";")[0]);
        File undo = new File(dir, "UNDO.txt");
        File gone = new File(dir, "GONE.txt");
        try {
            // deleted, then given back from the toast
            deleteInTree(made(undo, "keep me"));
            boolean deleted = !undo.exists();
            String shown = waitForValue(() -> onEdt(() -> String.valueOf(toast("Deleted UNDO.txt") != null)), "true"::equals);
            if (!"true".equals(shown)) {
                FileObject parent = FileUtil.toFileObject(dir);
                org.netbeans.api.project.Project p = org.netbeans.api.project.FileOwnerQuery.getOwner(parent);
                throw new AssertionError("no toast: deleted " + deleted + ", toasts " + Toasts.shown() + ", owner " + p + ", open "
                        + (p != null && org.netbeans.api.project.ui.OpenProjects.getDefault().isProjectOpen(p)) + ", sharable "
                        + org.netbeans.api.queries.SharabilityQuery.getSharability(parent) + ", kept "
                        + UndoDelete.files(new org.openide.nodes.Node[] {DataObject.find(parent).getNodeDelegate()}));
            }
            onEdt(() -> {
                Component l = ToastSteps.named(toast("Deleted UNDO.txt"), "toast.details");
                l.dispatchEvent(new MouseEvent(l, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, 2, 2, 1, false,
                        MouseEvent.BUTTON1));
                return null;
            });
            boolean back = waitFor(() -> undo.exists());
            String text = back ? Files.readString(undo.toPath()) : "";
            boolean known = waitFor(() -> FileUtil.toFileObject(undo) != null); // the IDE sees it again
            String toastAfter = onEdt(() -> String.valueOf(toast("Deleted UNDO.txt") != null));

            // after its time: the toast goes, the file stays deleted
            onEdt(() -> {
                Settings.prefs().put(UndoDelete.SECONDS, "2");
                return null;
            });
            deleteInTree(made(gone, "let me go"));
            String goneShown = waitForValue(() -> onEdt(() -> String.valueOf(toast("Deleted GONE.txt") != null)), "true"::equals);
            String goneAfter = waitForValue(() -> onEdt(() -> String.valueOf(toast("Deleted GONE.txt") != null)), "false"::equals);
            boolean stillGone = !gone.exists();

            // option off: no toast
            onEdt(() -> {
                Settings.prefs().putBoolean(UndoDelete.KEY, false);
                return null;
            });
            deleteInTree(made(gone, "off"));
            Thread.sleep(1000);
            String offShown = onEdt(() -> String.valueOf(toast("Deleted GONE.txt") != null));
            if (!deleted || !"true".equals(shown) || !back || !"keep me".equals(text) || !known || !"false".equals(toastAfter)
                    || !"true".equals(goneShown) || !"false".equals(goneAfter) || !stillGone || !"false".equals(offShown)) {
                throw new AssertionError("deleted " + deleted + ", toast " + shown + ", back " + back + " '" + text + "', known "
                        + known + ", toast after " + toastAfter + "; expiring: toast " + goneShown + " then " + goneAfter
                        + ", still gone " + stillGone + "; off: toast " + offShown);
            }
            return true;
        } finally {
            onEdt(() -> {
                Settings.prefs().putBoolean(UndoDelete.KEY, false); // the cleaning up without toasts
                return null;
            });
            for (File f : new File[] {undo, gone}) {
                FileObject fo = FileUtil.toFileObject(f);
                if (fo != null) {
                    delete(fo);
                }
            }
            onEdt(() -> {
                Settings.prefs().remove(UndoDelete.SECONDS);
                Settings.prefs().remove(UndoDelete.KEY);
                return null;
            });
        }
    }
}
