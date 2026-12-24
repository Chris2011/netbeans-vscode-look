package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectWindows;
import java.awt.BorderLayout;
import java.io.File;
import java.io.StringReader;
import java.util.List;
import javax.swing.SwingUtilities;
import org.netbeans.api.diff.DiffController;
import org.netbeans.api.diff.StreamSource;
import org.openide.DialogDisplayer;
import org.openide.NotifyDescriptor;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.cookies.OpenCookie;
import org.openide.windows.Mode;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/** Opening a changed file or its diff against HEAD in the editor area. */
public final class ScmOpen {

    private static final String DIFF = "vscodelook.diff";
    private static final String CONTENT = "vscodelook.diff.content";

    private ScmOpen() {
    }

    public static void openFile(File file) {
        FileObject fo = FileUtil.toFileObject(file);
        try {
            OpenCookie open = fo == null ? null : DataObject.find(fo).getLookup().lookup(OpenCookie.class);
            if (open != null) {
                open.open();
            }
        } catch (Exception ex) {
            // deleted file: nothing to open
        }
    }

    /** Diff HEAD (left) against the working copy (right), in the editor area of the window in use. Call on the EDT. */
    public static void diff(File root, GitChanges.Entry entry) {
        String mode = ProjectWindows.activeEditorMode();
        ScmView.RP.post(() -> {
            try {
                String head = GitChanges.headContent(root, entry.file);
                FileObject fo = FileUtil.toFileObject(entry.file);
                String mime = fo == null ? "text/plain" : fo.getMIMEType();
                StreamSource base = StreamSource.createSource(entry.path, entry.path + " (HEAD)", mime, new StringReader(head));
                StreamSource work = entry.file.exists()
                        ? StreamSource.createSource(entry.path, entry.path + " (Working Tree)", mime, entry.file)
                        : StreamSource.createSource(entry.path, entry.path + " (deleted)", mime, new StringReader(""));
                show(base, work, entry.file.getName() + " (Working Tree)", mode, entry.file,
                        head + '\0' + entry.file.lastModified() + ' ' + entry.file.length());
            } catch (Exception ex) {
                DialogDisplayer.getDefault().notifyLater(new NotifyDescriptor.Message("Git: " + ex.getMessage(),
                        NotifyDescriptor.ERROR_MESSAGE));
            }
        });
    }

    /** What a commit changed in a file, against its first parent. */
    static void diff(File root, GitGraph.Commit commit, GitChanges.Entry entry) {
        String mode = ProjectWindows.activeEditorMode();
        ScmView.RP.post(() -> {
            FileObject fo = FileUtil.toFileObject(entry.file);
            String mime = fo == null ? "text/plain" : fo.getMIMEType();
            String id = commit.id.substring(0, 7);
            String parent = commit.parents.isEmpty() ? null : commit.parents.get(0);
            StreamSource base = StreamSource.createSource(entry.path,
                    entry.path + " (" + (parent == null ? "new" : parent.substring(0, 7)) + ")", mime,
                    new StringReader(parent == null ? "" : GitLog.content(root, parent, entry.path)));
            StreamSource work = StreamSource.createSource(entry.path, entry.path + " (" + id + ")", mime,
                    new StringReader(GitLog.content(root, commit.id, entry.path)));
            show(base, work, entry.file.getName() + " (" + id + ")", mode, entry.file, commit.id);
        });
    }

    /** In the tab this diff already has in the window, if it is still open; {@code content} tells whether that is up to date. */
    private static void show(StreamSource base, StreamSource work, String title, String mode, File file, String content) {
        SwingUtilities.invokeLater(() -> {
            try {
                List<String> which = List.of(mode, file.getPath(), title);
                TopComponent tc = TopComponent.getRegistry().getOpened().stream()
                        .filter(t -> which.equals(t.getClientProperty(DIFF))).findFirst().orElse(null);
                boolean isNew = tc == null;
                if (isNew) {
                    tc = new TopComponent() {
                        @Override
                        public int getPersistenceType() {
                            return PERSISTENCE_NEVER; // it would come back empty after a restart
                        }
                    };
                    tc.setLayout(new BorderLayout());
                    tc.setDisplayName(title);
                    tc.putClientProperty(DIFF, which);
                }
                if (!content.equals(tc.getClientProperty(CONTENT))) {
                    DiffController controller = DiffController.createEnhanced(base, work);
                    tc.removeAll();
                    tc.add(controller.getJComponent(), BorderLayout.CENTER);
                    tc.revalidate();
                    tc.putClientProperty(CONTENT, content);
                }
                Mode editor = isNew ? WindowManager.getDefault().findMode(mode) : null;
                if (editor != null) {
                    editor.dockInto(tc);
                }
                tc.open();
                tc.requestActive();
            } catch (java.io.IOException ex) {
                // the file vanished meanwhile
            }
        });
    }
}
