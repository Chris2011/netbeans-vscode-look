package io.github.chris2011.netbeans.plugins.vscodelook.project;

import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;
import java.util.Arrays;
import java.util.Map;
import java.util.function.Supplier;
import javax.swing.AbstractAction;
import javax.swing.AbstractButton;
import javax.swing.Action;
import javax.swing.KeyStroke;
import javax.swing.text.Keymap;
import org.netbeans.api.project.FileOwnerQuery;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ProjectUtils;
import org.netbeans.spi.project.ActionProvider;
import org.openide.awt.StatusDisplayer;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.nodes.Node;
import org.openide.util.Lookup;

/**
 * Build, run, ... of the project selected in the tree of a project window. NetBeans' own actions take the nodes of the
 * active tab: that is the side bar in the main window, but in a project window always the open file.
 */
public final class ProjectCommands {

    private record Command(String id, String label) {
    }

    /** By the file that defines NetBeans' action. */
    private static final Map<String, Command> COMMANDS = Map.of(
            "Actions/Project/org-netbeans-modules-project-ui-BuildMainProject.instance",
            new Command(ActionProvider.COMMAND_BUILD, "&Build Project"),
            "Actions/Project/org-netbeans-modules-project-ui-RebuildMainProject.instance",
            new Command(ActionProvider.COMMAND_REBUILD, "&Clean and Build Project"),
            "Actions/Project/org-netbeans-modules-project-ui-CleanMainProject.instance",
            new Command(ActionProvider.COMMAND_CLEAN, "Clean Project"),
            "Actions/Project/org-netbeans-modules-project-ui-RunMainProject.instance",
            new Command(ActionProvider.COMMAND_RUN, "&Run Project"),
            "Actions/Project/org-netbeans-modules-project-ui-TestProject.instance",
            new Command(ActionProvider.COMMAND_TEST, "&Test Project"),
            "Actions/Debug/org-netbeans-modules-debugger-ui-actions-DebugMainProjectAction.instance",
            new Command(ActionProvider.COMMAND_DEBUG, "&Debug Project"));

    private ProjectCommands() {
    }

    /** The file or folder of the first node, of the nearest parent for a node without one (e.g. "Dependencies"), or null. */
    static File fileOf(Node[] nodes) {
        for (Node n = nodes.length == 0 ? null : nodes[0]; n != null; n = n.getParentNode()) {
            FileObject fo = n.getLookup().lookup(FileObject.class);
            DataObject d = fo == null ? n.getLookup().lookup(DataObject.class) : null;
            Project p = fo == null && d == null ? n.getLookup().lookup(Project.class) : null;
            File f = d != null ? FileUtil.toFile(d.getPrimaryFile()) : p != null ? FileUtil.toFile(p.getProjectDirectory())
                    : fo != null ? FileUtil.toFile(fo) : null;
            if (f != null) {
                return f;
            }
        }
        return null;
    }

    /** The project the first node belongs to, or null. */
    static Project projectOf(Node[] nodes) {
        File f = fileOf(nodes);
        return f == null ? null : FileOwnerQuery.getOwner(org.openide.util.Utilities.toURI(f));
    }

    /** Runs the project command of a shortcut on the project of {@code nodes}; false: not such a shortcut, or no project. */
    public static boolean perform(KeyStroke key, Node[] nodes) {
        Keymap keymap = Lookup.getDefault().lookup(Keymap.class);
        Action a = keymap == null ? null : keymap.getAction(key);
        if (a == null) {
            return false;
        }
        for (Map.Entry<String, Command> e : COMMANDS.entrySet()) {
            if (a == FileUtil.getConfigObject(e.getKey(), Action.class)) {
                Project p = projectOf(nodes);
                if (p != null) {
                    run(p, e.getValue().id);
                }
                return p != null;
            }
        }
        return false;
    }

    /** For the menu of a project window: the command on the selected project; null: NetBeans' own action. */
    static Action menuAction(FileObject definition, Project selected) {
        Command c = definition == null || selected == null ? null : COMMANDS.get(definition.getPath());
        if (c == null) {
            return null;
        }
        Action a = new AbstractAction(c.label + " (" + ProjectUtils.getInformation(selected).getDisplayName() + ")") {
            @Override
            public void actionPerformed(ActionEvent e) {
                run(selected, c.id);
            }
        };
        a.setEnabled(supports(selected, c.id));
        return a;
    }

    /** A tool bar button of a project window: on the selected project; without one it does what it did before. */
    static void follow(AbstractButton b, FileObject definition, Supplier<Project> selected) {
        Command c = COMMANDS.get(definition.getPath());
        if (c == null) {
            return;
        }
        ActionListener[] before = b.getActionListeners();
        for (ActionListener l : before) {
            b.removeActionListener(l);
        }
        b.addActionListener(e -> {
            Project p = selected.get();
            if (p != null) {
                run(p, c.id);
            } else {
                for (ActionListener l : before) {
                    l.actionPerformed(e);
                }
            }
        });
    }

    private static boolean supports(Project p, String command) {
        ActionProvider ap = p.getLookup().lookup(ActionProvider.class);
        return ap != null && Arrays.asList(ap.getSupportedActions()).contains(command)
                && ap.isActionEnabled(command, Lookup.EMPTY);
    }

    static void run(Project p, String command) {
        if (supports(p, command)) {
            p.getLookup().lookup(ActionProvider.class).invokeAction(command, Lookup.EMPTY);
        } else { // never another project instead
            Toolkit.getDefaultToolkit().beep();
            StatusDisplayer.getDefault().setStatusText("Not available for " + ProjectUtils.getInformation(p).getDisplayName());
        }
    }
}
