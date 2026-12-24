package io.github.chris2011.netbeans.plugins.vscodelook.terminal;

import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import java.awt.event.ActionEvent;
import java.io.File;
import javax.swing.AbstractAction;
import javax.swing.Action;
import org.openide.awt.DynamicMenuContent;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.nodes.Node;
import org.openide.util.ContextAwareAction;
import org.openide.util.Lookup;
import org.openide.util.Utilities;

/**
 * NetBeans' "Open in Terminal" (menu of a project, Tools menu of a file, Alt+Shift+K); the layer puts it in the place of
 * the original. NetBeans' terminal window exists once, at the main window: in a project window the terminal of that
 * window opens instead. In the main window the original does its work.
 */
public final class NetBeansTerminalAction extends AbstractAction implements ContextAwareAction {

    /** NetBeans' action; null without its terminal module. */
    private final Action original;
    private final Lookup context;

    NetBeansTerminalAction(Action original, Lookup context) {
        super(original == null ? "Open in Terminal" : (String) original.getValue(NAME));
        this.original = original;
        this.context = context;
        putValue(DynamicMenuContent.HIDE_WHEN_DISABLED, true);
    }

    /** For the layer. */
    public static Action create() {
        return new NetBeansTerminalAction(FileUtil.getConfigObject("VSCodeLook/NetBeans/OpenInTerminal.instance", Action.class),
                Utilities.actionsGlobalContext());
    }

    @Override
    public Action createContextAwareInstance(Lookup actionContext) {
        return new NetBeansTerminalAction(original instanceof ContextAwareAction
                ? ((ContextAwareAction) original).createContextAwareInstance(actionContext) : original, actionContext);
    }

    @Override
    public boolean isEnabled() {
        return original != null && original.isEnabled();
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        File dir = ProjectScope.active().host() == null ? null : folder();
        if (dir != null) {
            TerminalPanel.openIn(dir);
        } else {
            original.actionPerformed(e);
        }
    }

    /** The folder of the selected node, or the one its file is in. */
    private File folder() {
        Node node = context.lookup(Node.class);
        FileObject fo = node == null ? null : node.getLookup().lookup(FileObject.class);
        File f = fo == null ? null : FileUtil.toFile(fo);
        return f == null || f.isDirectory() ? f : f.getParentFile();
    }
}
