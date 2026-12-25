package io.github.chris2011.netbeans.plugins.vscodelook.project;

import io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons;
import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.scm.GitChanges;
import io.github.chris2011.netbeans.plugins.vscodelook.scm.ScmHeaderActions;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.LookRefresh;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.beans.PropertyChangeListener;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import javax.swing.event.ChangeListener;
import javax.swing.text.Document;
import javax.swing.text.JTextComponent;
import org.netbeans.api.editor.EditorRegistry;
import org.netbeans.api.project.FileOwnerQuery;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ui.OpenProjects;
import org.openide.filesystems.FileChangeAdapter;
import org.openide.filesystems.FileEvent;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.nodes.Node;
import org.openide.util.RequestProcessor;
import org.openide.util.Utilities;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/**
 * The Git branch at the left of a window's status bar, as in VS Code: of the repository with what was used last in this
 * window, a selected project (folder, file) or the file in the editor, else of the window's project. A click opens
 * NetBeans' dialog to switch to another branch.
 */
public final class BranchLabel extends JLabel {

    private static final RequestProcessor RP = new RequestProcessor(BranchLabel.class);
    /** The one in the main window. */
    private static BranchLabel main;

    private final ProjectScope scope;
    private Window window;
    /** What was used last in this window: the file in the editor, or the file or folder of the selected node. */
    private volatile File file;
    /** The selection while it was used last, null after an editor. */
    private Node[] selected;
    /** The repository shown. */
    private File root;
    /** Its HEAD, for a checkout from anywhere; only used on {@link #RP}. */
    private File head;
    private final FileChangeAdapter checkout = new FileChangeAdapter() {
        @Override
        public void fileChanged(FileEvent fe) {
            refresh();
        }

        @Override
        public void fileDataCreated(FileEvent fe) {
            refresh();
        }
    };
    private final PropertyChangeListener editors = e -> {
        if (EditorRegistry.FOCUS_GAINED_PROPERTY.equals(e.getPropertyName())) {
            follow(); // at once, in the order of the focus changes
        }
    };
    private final PropertyChangeListener nodes = e -> {
        TopComponent tc = TopComponent.getRegistry().getActivated();
        if (TopComponent.Registry.PROP_ACTIVATED_NODES.equals(e.getPropertyName()) && tc != null
                && SwingUtilities.getWindowAncestor(tc) == window) {
            select(TopComponent.getRegistry().getActivatedNodes());
        }
    };
    private final PropertyChangeListener projects = e -> {
        if (e.getOldValue() instanceof Project[] && e.getNewValue() instanceof Project[]) {
            List<Project> closed = new ArrayList<>(Arrays.asList((Project[]) e.getOldValue()));
            closed.removeAll(Arrays.asList((Project[]) e.getNewValue()));
            RP.post(() -> forget(closed));
        }
        refresh();
    };
    private final ChangeListener windows = e -> refresh();
    private final WindowAdapter activated = new WindowAdapter() {
        @Override
        public void windowActivated(WindowEvent e) { // a checkout elsewhere may not have been noticed
            refresh();
        }
    };

    BranchLabel(ProjectScope scope) {
        this.scope = scope;
        setName("status.branch");
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        LookRefresh.with(this, () -> setForeground(Colors.color("StatusBar.foreground", "#CCCCCC", "#202020")));
        setIcon(ActivityIcons.text("git", 16));
        setVisible(false);
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                Action a = root == null || !SwingUtilities.isLeftMouseButton(e) ? null : ScmHeaderActions.switchBranch(root);
                if (a != null) {
                    a.actionPerformed(new ActionEvent(BranchLabel.this, ActionEvent.ACTION_PERFORMED, ""));
                }
            }
        });
    }

    /** Adds the label to NetBeans' status bar of the main window, if it is built already. Call on the EDT. */
    public static void install() {
        Container line = statusLine(WindowManager.getDefault().getMainWindow());
        if (line == null || !(line.getLayout() instanceof BorderLayout) || main != null && main.getParent() == line) {
            return;
        }
        if (main == null) {
            main = new BranchLabel(ProjectScope.MAIN);
            main.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 0));
        }
        line.add(main, BorderLayout.WEST);
        line.revalidate();
    }

    /** NetBeans puts it at the bottom of the window or, by name the same, next to the minimized windows there. */
    private static Container statusLine(Container in) {
        for (Component c : in.getComponents()) {
            Container found = !(c instanceof Container) ? null
                    : "statusLine".equals(c.getName()) ? (Container) c : statusLine((Container) c);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    public static void uninstall() {
        if (main != null && main.getParent() != null) {
            Container line = main.getParent();
            line.remove(main);
            line.revalidate();
            line.repaint();
        }
        main = null;
    }

    @Override
    public void addNotify() {
        super.addNotify();
        window = SwingUtilities.getWindowAncestor(this);
        window.addWindowListener(activated);
        EditorRegistry.addPropertyChangeListener(editors);
        TopComponent.getRegistry().addPropertyChangeListener(nodes);
        OpenProjects.getDefault().addPropertyChangeListener(projects);
        ProjectScope.addChangeListener(windows);
        follow();
        refresh();
    }

    @Override
    public void removeNotify() {
        window.removeWindowListener(activated);
        EditorRegistry.removePropertyChangeListener(editors);
        TopComponent.getRegistry().removePropertyChangeListener(nodes);
        OpenProjects.getDefault().removePropertyChangeListener(projects);
        ProjectScope.removeChangeListener(windows);
        RP.post(() -> listen(null));
        super.removeNotify();
    }

    /** The editor in use, if it is in this window. */
    private void follow() {
        JTextComponent c = EditorRegistry.lastFocusedComponent();
        if (c == null || SwingUtilities.getWindowAncestor(c) != window) {
            return;
        }
        selected = null;
        Object source = c.getDocument().getProperty(Document.StreamDescriptionProperty);
        FileObject fo = source instanceof DataObject ? ((DataObject) source).getPrimaryFile()
                : source instanceof FileObject ? (FileObject) source : null;
        use(() -> fo == null ? null : FileUtil.toFile(fo));
    }

    /** Nodes were selected in this window. Call on the EDT. */
    void select(Node[] nodes) {
        if (nodes.length > 0) {
            selected = nodes;
            use(() -> ProjectCommands.fileOf(nodes));
        }
    }

    /** The project of the selection, null when an editor was used after it. Call on the EDT. */
    Project selectedProject() {
        return selected == null ? null : ProjectCommands.projectOf(selected);
    }

    private void use(Supplier<File> what) {
        RP.post(() -> {
            File now = what.get();
            if (now != null && !now.equals(file)) {
                file = now;
                refresh();
            }
        });
    }

    /** Nothing of a closed project is in use anymore. */
    private void forget(List<Project> closed) {
        for (Project p : closed) {
            File dir = FileUtil.toFile(p.getProjectDirectory());
            if (dir != null && ProjectScope.under(dir, file)) {
                file = null;
                SwingUtilities.invokeLater(() -> selected = null);
            }
        }
        refresh();
    }

    /** Reads the branch in the background; any thread. */
    void refresh() {
        RP.post(() -> {
            File used = file != null && scope.contains(file) ? file : null; // its project may have moved to another window
            File in = GitChanges.repositoryRoot(used);
            if (in == null && (used == null || FileOwnerQuery.getOwner(Utilities.toURI(used)) == null)) {
                Project p = scope.mainProject();
                in = p == null ? null : GitChanges.repositoryRoot(FileUtil.toFile(p.getProjectDirectory()));
            }
            File found = in;
            String branch = GitChanges.branchOf(found);
            SwingUtilities.invokeLater(() -> {
                root = found;
                setText(branch);
                setToolTipText(branch.isEmpty() ? null : found.getName() + " \u2013 Checkout Branch...");
                setVisible(!branch.isEmpty());
                if (isDisplayable()) {
                    RP.post(() -> listen(GitChanges.headOf(found)));
                }
            });
        });
    }

    private void listen(File now) {
        if (!Objects.equals(now, head)) {
            if (head != null) {
                FileUtil.removeFileChangeListener(checkout, head);
            }
            head = now;
            if (head != null) {
                FileUtil.addFileChangeListener(checkout, head);
            }
        }
    }
}
