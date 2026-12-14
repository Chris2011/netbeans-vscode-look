package io.github.chris2011.netbeans.plugins.vscodelook.project;

import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NodeTree;
import java.awt.BorderLayout;
import java.io.File;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ProjectUtils;
import org.netbeans.spi.project.ui.LogicalViewProvider;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.nodes.AbstractNode;
import org.openide.nodes.Children;
import org.openide.nodes.Node;
import org.openide.windows.TopComponent;

/** First tab of a project window: the project's tree (logical view), its selection drives the context actions. */
public final class ProjectTreeWindow extends TopComponent {

    final File dir;

    private ProjectTreeWindow(Project project) {
        dir = FileUtil.toFile(project.getProjectDirectory());
        setName(ProjectUtils.getInformation(project).getDisplayName());
        setToolTipText(dir == null ? getName() : dir.getAbsolutePath());
        setIcon(org.openide.util.ImageUtilities.icon2Image(ProjectUtils.getInformation(project).getIcon()));
        setLayout(new BorderLayout());
        Node root = root(project);
        NodeTree tree = new NodeTree(root);
        add(tree, BorderLayout.CENTER);
        tree.expand(root.getChildren().getNodes()[0]);
        putClientProperty(PROP_MAXIMIZATION_DISABLED, Boolean.TRUE);
    }

    /** The tree window of this project (one per project). */
    static ProjectTreeWindow of(Project project) {
        File dir = FileUtil.toFile(project.getProjectDirectory());
        for (TopComponent tc : TopComponent.getRegistry().getOpened()) {
            if (tc instanceof ProjectTreeWindow && ((ProjectTreeWindow) tc).dir.equals(dir)) {
                return (ProjectTreeWindow) tc;
            }
        }
        return new ProjectTreeWindow(project);
    }

    /** The project node inside an invisible root, so the project itself is the first row. */
    static Node root(Project project) {
        Node node;
        LogicalViewProvider view = project.getLookup().lookup(LogicalViewProvider.class);
        if (view != null) {
            node = view.createLogicalView();
        } else {
            try {
                node = DataObject.find(project.getProjectDirectory()).getNodeDelegate();
            } catch (java.io.IOException ex) {
                node = new AbstractNode(Children.LEAF);
            }
        }
        Children.Array children = new Children.Array();
        children.add(new Node[] {node});
        return new AbstractNode(children);
    }

    @Override
    public int getPersistenceType() {
        return PERSISTENCE_NEVER; // rebuilt from the project when its window is opened again
    }
}
