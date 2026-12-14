package io.github.chris2011.netbeans.plugins.vscodelook.explorer;

import java.util.Set;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileStateInvalidException;
import org.openide.filesystems.FileStatusEvent;
import org.openide.filesystems.FileStatusListener;
import org.openide.filesystems.FileSystem;
import org.openide.nodes.FilterNode;
import org.openide.nodes.Node;
import org.openide.util.WeakListeners;
import org.openide.xml.XMLUtil;

/**
 * A project node with the versioning label NetBeans' Projects window shows (Git: the branch, e.g. "[main]"): the
 * name goes through the file system's {@link FileSystem#getDecorator() status decorator}, which the versioning
 * support fills. Refreshes when the status of the project folder changes (other branch, commit, ...).
 */
final class VcsNameNode extends FilterNode {

    private final FileObject dir;
    private final FileStatusListener status = this::statusChanged;

    VcsNameNode(Node original, FileObject dir) {
        super(original);
        this.dir = dir;
        try {
            FileSystem fs = dir.getFileSystem();
            fs.addFileStatusListener(WeakListeners.create(FileStatusListener.class, status, fs));
        } catch (FileStateInvalidException ex) {
            // folder gone: no label
        }
    }

    private void statusChanged(FileStatusEvent e) {
        if (e.hasChanged(dir) && e.isNameChange()) {
            fireDisplayNameChange(null, null);
        }
    }

    @Override
    public String getHtmlDisplayName() {
        String own = getOriginal().getHtmlDisplayName();
        String name = own != null ? own : escape(plainName(getOriginal().getDisplayName()));
        try {
            String annotated = dir.getFileSystem().getDecorator().annotateNameHtml(name, Set.of(dir));
            return annotated != null ? annotated : own;
        } catch (FileStateInvalidException | RuntimeException ex) {
            return own;
        }
    }

    /**
     * The name without an HTML label some nodes already carry in their plain display name (seen while a project
     * loads: {@code name<font color="#ffffff"> [main]</font>}); escaped, the tags would show. The decorator adds
     * the label again.
     */
    static String plainName(String s) {
        int tag = s == null ? -1 : s.indexOf('<');
        return tag > 0 && s.indexOf('>', tag) > tag ? s.substring(0, tag).trim() : s;
    }

    private static String escape(String s) {
        try {
            return XMLUtil.toElementContent(s);
        } catch (java.io.CharConversionException ex) {
            return s;
        }
    }
}
