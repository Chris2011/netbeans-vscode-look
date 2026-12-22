package io.github.chris2011.netbeans.plugins.vscodelook.explorer;

import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityHost;
import io.github.chris2011.netbeans.plugins.vscodelook.project.OpenProjectAction;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectWindows;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NodeTree;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.SectionLayout;
import io.github.chris2011.netbeans.plugins.vscodelook.structure.FileNesting;
import io.github.chris2011.netbeans.plugins.vscodelook.structure.StructureNodes;
import java.awt.event.ActionListener;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.swing.Action;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import org.netbeans.api.project.FileOwnerQuery;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ProjectUtils;
import org.netbeans.spi.project.ui.LogicalViewProvider;
import org.openide.DialogDisplayer;
import org.openide.NotifyDescriptor;
import org.openide.awt.StatusDisplayer;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.loaders.DataShadow;
import org.openide.nodes.Node;
import org.openide.util.RequestProcessor;
import org.openide.windows.TopComponent;

/**
 * NetBeans' commands for its explorer windows, on our sections: Window &gt; Projects, Files, Favorites, Services,
 * Navigator (Ctrl+1, 2, 3, 5, 7) open the section, Select in Projects, Files, Favorites (Ctrl+Shift+1, 2, 3) also select the file
 * there. The layer puts these actions in the place of NetBeans' own, so menus, context menus and changed shortcuts use
 * them, too (SPEC.md 2o).
 */
public final class Reveal {

    public static final String PROJECTS = "explorer.projects";
    public static final String FILES = "explorer.files";
    public static final String FAVORITES = "explorer.favorites";
    public static final String SERVICES = "services.nodes";
    public static final String NAVIGATOR = "navigator.symbols";

    private static final RequestProcessor RP = new RequestProcessor(Reveal.class);

    private Reveal() {
    }

    // ---- called from the layer ---------------------------------------------------------------------

    public static ActionListener projects() {
        return e -> section(PROJECTS);
    }

    public static ActionListener files() {
        return e -> section(FILES);
    }

    public static ActionListener favorites() {
        return e -> section(FAVORITES);
    }

    public static ActionListener services() {
        return e -> section(SERVICES);
    }

    public static ActionListener navigator() {
        return e -> section(NAVIGATOR);
    }

    public static Action selectInProjects(Map<String, ?> attributes) {
        return new SelectInAction(PROJECTS, attributes.get("displayName"));
    }

    public static Action selectInFiles(Map<String, ?> attributes) {
        return new SelectInAction(FILES, attributes.get("displayName"));
    }

    public static Action selectInFavorites(Map<String, ?> attributes) {
        return new SelectInAction(FAVORITES, attributes.get("displayName"));
    }

    // ---- sections ----------------------------------------------------------------------------------

    /** Opens a section in the window the user is in, with the keyboard in its tree. Call on the EDT. */
    public static void section(String key) {
        section(ProjectScope.active(), key);
    }

    /** Shows the view the section is in now, opens the section with enough room; its tree, or null. */
    static NodeTree section(ProjectScope scope, String key) {
        String view = SectionLayout.viewOf(key);
        if (view == null) {
            return null;
        }
        ActivityHost host = scope.host();
        if (host != null) {
            host.show(view);
        } else {
            SideBar.show(view, true);
            TopComponent bar = SideBar.get();
            if (bar != null) {
                bar.requestActive();
            }
        }
        JComponent content = SectionLayout.open(scope, key);
        if (content instanceof io.github.chris2011.netbeans.plugins.vscodelook.navigator.NavigatorView) {
            SwingUtilities.invokeLater(((io.github.chris2011.netbeans.plugins.vscodelook.navigator.NavigatorView) content)::focusFilter);
        }
        if (!(content instanceof NodeTree)) {
            return null;
        }
        NodeTree tree = (NodeTree) content;
        SwingUtilities.invokeLater(tree::focusTree); // after the side bar got the focus
        return tree;
    }

    // ---- a file in a section ------------------------------------------------------------------------

    /** Selects {@code file} in a section: in this window if the file belongs to it, else in the window it belongs to. */
    public static void file(String key, FileObject file) {
        file(key, file, true);
    }

    private static void file(String key, FileObject file, boolean mayOpenProject) {
        ProjectScope active = ProjectScope.active();
        File f = FileUtil.toFile(file);
        ProjectScope scope = FAVORITES.equals(key) || active.contains(f) ? active : ProjectWindows.scopeOf(f);
        if (scope != active) {
            ProjectWindows.toFront(scope);
        }
        NodeTree tree = section(scope, key);
        if (tree == null) {
            return;
        }
        RP.post(() -> { // the nodes are made in the background; waiting for them must not block the IDE
            Node node = find(tree.getExplorerManager().getRootContext(), file, PROJECTS.equals(key));
            Project owner = node == null && mayOpenProject && !FAVORITES.equals(key) ? FileOwnerQuery.getOwner(file) : null;
            SwingUtilities.invokeLater(() -> {
                if (node != null) {
                    tree.select(node);
                    StatusDisplayer.getDefault().setStatusText("");
                } else if (owner != null && !List.of(scope.projects()).contains(owner) && askToOpen(file, owner)) {
                    OpenProjectAction.add(scope, owner);
                    file(key, file, false);
                } else {
                    StatusDisplayer.getDefault().setStatusText(file.getNameExt() + " not found in "
                            + (FAVORITES.equals(key) ? "Favorites" : "the open projects"));
                }
            });
        });
    }

    /** As NetBeans offers it: the file's project is not open. */
    private static boolean askToOpen(FileObject file, Project owner) {
        return DialogDisplayer.getDefault().notify(new NotifyDescriptor.Confirmation(file.getNameExt() + " is in the project "
                + ProjectUtils.getInformation(owner).getDisplayName() + ", which is not open. Open it?",
                "Open Project", NotifyDescriptor.YES_NO_OPTION)) == NotifyDescriptor.YES_OPTION;
    }

    /**
     * The node of a file. {@code logical}: the projects know where their view shows it (the file's own project first);
     * otherwise, and for files a logical view does not show, down the folders. Null: not in this tree.
     */
    static Node find(Node root, FileObject file, boolean logical) {
        Node found = direct(root, file, logical);
        FileObject in = found != null ? null : FileNesting.parentOf(file);
        Node parent = in == null ? null : find(root, in, logical);
        if (parent != null) { // shown below the file it belongs to
            for (Node n : StructureNodes.nested(parent)) {
                DataObject d = n.getLookup().lookup(DataObject.class);
                if (d != null && d.getPrimaryFile().equals(file)) {
                    return n;
                }
            }
        }
        return found;
    }

    private static Node direct(Node root, FileObject file, boolean logical) {
        if (logical) {
            Project owner = FileOwnerQuery.getOwner(file);
            List<Node> projects = new ArrayList<>();
            for (Node p : root.getChildren().getNodes(true)) {
                boolean own = owner != null && owner.equals(p.getLookup().lookup(Project.class));
                projects.add(own ? 0 : projects.size(), p);
            }
            for (Node p : projects) {
                Project project = p.getLookup().lookup(Project.class);
                LogicalViewProvider view = project == null ? null : project.getLookup().lookup(LogicalViewProvider.class);
                Node found = view == null ? null : view.findPath(p, file);
                if (found != null) {
                    return found;
                }
            }
        }
        return down(root, file);
    }

    private static Node down(Node parent, FileObject file) {
        for (Node child : parent.getChildren().getNodes(true)) {
            DataObject d = child.getLookup().lookup(DataObject.class);
            if (d instanceof DataShadow) { // a favorite
                d = ((DataShadow) d).getOriginal();
            }
            FileObject f = d != null ? d.getPrimaryFile() : child.getLookup().lookup(FileObject.class);
            if (f == null) {
                continue;
            }
            if (f.equals(file) || d != null && d.files().contains(file)) {
                return child;
            }
            Node deeper = f.isFolder() && FileUtil.isParentOf(f, file) ? down(child, file) : null;
            if (deeper != null) {
                return deeper;
            }
        }
        return null;
    }
}
