package io.github.chris2011.netbeans.plugins.vscodelook.terminal;

import java.awt.event.ActionEvent;
import java.io.File;
import java.util.Collection;
import javax.swing.AbstractAction;
import javax.swing.Action;
import org.openide.awt.DynamicMenuContent;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.nodes.Node;
import org.openide.util.ContextAwareAction;
import org.openide.util.Lookup;
import org.openide.util.Utilities;

/**
 * NetBeans' "Open in Terminal" (menu of a project or folder, Tools menu of a file, Alt+Shift+K); the layer puts it in the
 * place of the original: the terminal of the window the user is in opens instead of NetBeans' own. Only folders that are not on
 * this computer (remote projects) go to the original.
 */
public final class NetBeansTerminalAction extends AbstractAction implements ContextAwareAction {

    /** NetBeans' action; null without its terminal module. */
    private final Action original;
    private final Lookup context;
    /** For the Tools menu: folders and projects have it in their own menu. */
    private final boolean onlyFiles;

    NetBeansTerminalAction(Action original, Lookup context, boolean onlyFiles) {
        super(original == null ? "Open in Terminal" : (String) original.getValue(NAME));
        this.original = original;
        this.context = context;
        this.onlyFiles = onlyFiles;
        putValue(DynamicMenuContent.HIDE_WHEN_DISABLED, true);
    }

    /** For the layer. */
    public static Action create() {
        return create(false);
    }

    /** For the layer, Tools menu. */
    public static Action files() {
        return create(true);
    }

    private static Action create(boolean onlyFiles) {
        return new NetBeansTerminalAction(FileUtil.getConfigObject("VSCodeLook/NetBeans/OpenInTerminal.instance", Action.class),
                Utilities.actionsGlobalContext(), onlyFiles);
    }

    @Override
    public Action createContextAwareInstance(Lookup actionContext) {
        return new NetBeansTerminalAction(original instanceof ContextAwareAction
                ? ((ContextAwareAction) original).createContextAwareInstance(actionContext) : original, actionContext, onlyFiles);
    }

    @Override
    public boolean isEnabled() {
        FileObject fo = selected();
        return !(onlyFiles && fo != null && fo.isFolder()) && (folder() != null || original != null && original.isEnabled());
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        File dir = folder();
        if (dir != null) {
            TerminalPanel.openIn(dir);
        } else if (original != null) {
            original.actionPerformed(e);
        }
    }

    /** The file or folder of the only selected node; else null. */
    private FileObject selected() {
        Collection<? extends Node> nodes = context.lookupAll(Node.class);
        Lookup in = nodes.isEmpty() ? context : nodes.iterator().next().getLookup();
        FileObject fo = nodes.size() > 1 ? null : in.lookup(FileObject.class);
        DataObject object = nodes.size() > 1 ? null : in.lookup(DataObject.class);
        return fo == null && object != null ? object.getPrimaryFile() : fo;
    }

    /** The selected folder, or the one the selected file is in; null: none, or not on this computer. */
    private File folder() {
        FileObject fo = selected();
        File f = fo == null ? null : FileUtil.toFile(fo);
        return f == null || f.isDirectory() ? f : f.getParentFile();
    }
}
