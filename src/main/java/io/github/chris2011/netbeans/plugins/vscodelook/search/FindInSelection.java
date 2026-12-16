package io.github.chris2011.netbeans.plugins.vscodelook.search;

import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityHost;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar;
import java.awt.Component;
import java.awt.event.ActionEvent;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Supplier;
import javax.swing.AbstractAction;
import org.netbeans.api.project.Project;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.nodes.Node;

/**
 * "Find..." in the menu of a project, folder or file: the Search view of the same window, limited to it (VS Code:
 * Find in Folder). NetBeans' menu item looks for its action in the tree it was opened on; NetBeans itself gives
 * one only to its own windows.
 */
public final class FindInSelection extends AbstractAction {

    private final transient Component tree;
    private final transient Supplier<Node[]> selection;

    public FindInSelection(Component tree, Supplier<Node[]> selection) {
        this.tree = tree;
        this.selection = selection;
    }

    /** Asked when the menu opens. */
    @Override
    public boolean isEnabled() {
        return !include().isEmpty();
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        String include = include();
        ActivityHost host = ProjectScope.of(tree).host();
        if (host != null) {
            host.searchIn(include);
        } else {
            SideBar.searchIn(include);
        }
    }

    /** The selection for "files to include"; empty when a part of it is in no project of this window. */
    private String include() {
        Project[] projects = ProjectScope.of(tree).projects();
        Set<String> paths = new LinkedHashSet<>();
        for (Node n : selection.get()) {
            String path = path(file(n), projects);
            if (path == null) {
                return "";
            }
            paths.add(path);
        }
        return String.join(", ", paths);
    }

    private static FileObject file(Node n) {
        Project project = n.getLookup().lookup(Project.class);
        if (project != null) {
            return project.getProjectDirectory();
        }
        DataObject d = n.getLookup().lookup(DataObject.class);
        return d != null ? d.getPrimaryFile() : n.getLookup().lookup(FileObject.class);
    }

    /** "./project/folder", from the innermost project around the file. */
    private static String path(FileObject file, Project[] projects) {
        String path = null;
        int depth = -1;
        for (Project p : projects) {
            FileObject dir = p.getProjectDirectory();
            String rel = file == null ? null : FileUtil.getRelativePath(dir, file);
            if (rel != null && dir.getPath().length() > depth) {
                depth = dir.getPath().length();
                // the field separates with commas: a comma in a name becomes the wildcard for one character
                path = ("./" + dir.getNameExt() + (rel.isEmpty() ? "" : "/" + rel)).replace(',', '?');
            }
        }
        return path;
    }
}
