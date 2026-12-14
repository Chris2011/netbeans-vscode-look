package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import java.awt.BorderLayout;
import java.io.File;
import java.io.StringReader;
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

    /** Diff HEAD (left) against the working copy (right), in the editor area. */
    public static void diff(File root, GitChanges.Entry entry) {
        ScmView.RP.post(() -> {
            try {
                String head = GitChanges.headContent(root, entry.file);
                FileObject fo = FileUtil.toFileObject(entry.file);
                String mime = fo == null ? "text/plain" : fo.getMIMEType();
                StreamSource base = StreamSource.createSource(entry.path, entry.path + " (HEAD)", mime, new StringReader(head));
                StreamSource work = entry.file.exists()
                        ? StreamSource.createSource(entry.path, entry.path + " (Working Tree)", mime, entry.file)
                        : StreamSource.createSource(entry.path, entry.path + " (deleted)", mime, new StringReader(""));
                SwingUtilities.invokeLater(() -> {
                    try {
                        DiffController controller = DiffController.createEnhanced(base, work);
                        TopComponent tc = new TopComponent();
                        tc.setLayout(new BorderLayout());
                        tc.add(controller.getJComponent(), BorderLayout.CENTER);
                        tc.setDisplayName(entry.file.getName() + " (Working Tree)");
                        Mode editor = WindowManager.getDefault().findMode("editor");
                        if (editor != null) {
                            editor.dockInto(tc);
                        }
                        tc.open();
                        tc.requestActive();
                    } catch (java.io.IOException ex) {
                        // the file vanished meanwhile
                    }
                });
            } catch (Exception ex) {
                DialogDisplayer.getDefault().notifyLater(new NotifyDescriptor.Message("Git: " + ex.getMessage(),
                        NotifyDescriptor.ERROR_MESSAGE));
            }
        });
    }
}
