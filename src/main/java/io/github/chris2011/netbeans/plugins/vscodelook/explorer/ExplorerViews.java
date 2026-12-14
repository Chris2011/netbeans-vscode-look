package io.github.chris2011.netbeans.plugins.vscodelook.explorer;

import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NodeTree;

import java.beans.PropertyChangeListener;
import java.io.IOException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import javax.swing.JComponent;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ProjectUtils;
import org.netbeans.api.project.ui.OpenProjects;
import org.netbeans.spi.project.ui.LogicalViewProvider;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataFolder;
import org.openide.loaders.DataObject;
import org.openide.loaders.DataObjectNotFoundException;
import org.openide.nodes.AbstractNode;
import org.openide.nodes.ChildFactory;
import org.openide.nodes.Children;
import org.openide.nodes.FilterNode;
import org.openide.nodes.Node;
import org.openide.util.WeakListeners;
import org.openide.util.lookup.Lookups;

/** Contents of the side bar views, built only from public NetBeans APIs (see SPEC.md 2.3). */
public final class ExplorerViews {

    private ExplorerViews() {
    }

    /** Services: the nodes the IDE registers under UI/Runtime (databases, servers, ...). */
    public static JComponent services() {
        Children.Array children = new Children.Array();
        for (Node node : Lookups.forPath("UI/Runtime").lookupAll(Node.class)) {
            children.add(new Node[] {new FilterNode(node)}); // the original may already sit in the Services window
        }
        return new NodeTree(new AbstractNode(children));
    }

    /** Open projects, as logical view (Projects) or as their folders (Files). */
    public static Node projectsRoot(boolean logical) {
        return new AbstractNode(Children.create(new OpenProjectsFactory(logical), true));
    }

    public static Node favoritesRoot() {
        try {
            FileObject folder = FileUtil.createFolder(FileUtil.getConfigRoot(), "Favorites");
            return new FilterNode(DataFolder.findFolder(folder).getNodeDelegate());
        } catch (IOException ex) {
            return new AbstractNode(Children.LEAF);
        }
    }

    private static final class OpenProjectsFactory extends ChildFactory<Project> {
        private final boolean logical;
        private final PropertyChangeListener listener = e -> {
            if (OpenProjects.PROPERTY_OPEN_PROJECTS.equals(e.getPropertyName())) {
                refresh(false);
            }
        };

        /** The sort order (header menu "Sort By") changed. */
        private final java.util.prefs.PreferenceChangeListener sortListener = e -> {
            if (ExplorerHeaderActions.SORT.equals(e.getKey())) {
                refresh(false);
            }
        };

        OpenProjectsFactory(boolean logical) {
            this.logical = logical;
            OpenProjects.getDefault().addPropertyChangeListener(
                    WeakListeners.propertyChange(listener, OpenProjects.getDefault()));
            java.util.prefs.Preferences prefs = io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings.prefs();
            prefs.addPreferenceChangeListener(WeakListeners.create(java.util.prefs.PreferenceChangeListener.class,
                    sortListener, prefs));
        }

        @Override
        protected boolean createKeys(List<Project> keys) {
            Project[] open = OpenProjects.getDefault().getOpenProjects();
            switch (ExplorerHeaderActions.sort()) {
                case "open": // as NetBeans lists them: the order they were opened
                    break;
                case "type": // the project's kind (its implementation: Maven, Gradle, Ant, PHP, ...), then the name
                    Arrays.sort(open, Comparator.comparing((Project p) -> p.getClass().getName())
                            .thenComparing(p -> ProjectUtils.getInformation(p).getDisplayName(), String.CASE_INSENSITIVE_ORDER));
                    break;
                case "path":
                    Arrays.sort(open, Comparator.comparing(p -> p.getProjectDirectory().getPath(),
                            String.CASE_INSENSITIVE_ORDER));
                    break;
                default:
                    Arrays.sort(open, Comparator.comparing(p -> ProjectUtils.getInformation(p).getDisplayName(),
                            String.CASE_INSENSITIVE_ORDER));
            }
            keys.addAll(Arrays.asList(open));
            if (logical) { // the Projects section shows how many projects are open
                int n = open.length;
                javax.swing.SwingUtilities.invokeLater(() -> io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections
                        .SectionLayout.retitle("explorer.projects", "Projects  " + n));
            }
            return true;
        }

        @Override
        protected Node createNodeForKey(Project project) {
            if (logical) {
                LogicalViewProvider view = project.getLookup().lookup(LogicalViewProvider.class);
                if (view != null) {
                    // with the versioning label (Git branch) like NetBeans' Projects window
                    return new VcsNameNode(view.createLogicalView(), project.getProjectDirectory());
                }
            }
            try {
                Node folder = DataObject.find(project.getProjectDirectory()).getNodeDelegate();
                String name = ProjectUtils.getInformation(project).getDisplayName();
                return new FilterNode(folder) {
                    @Override
                    public String getDisplayName() {
                        return name;
                    }
                };
            } catch (DataObjectNotFoundException ex) {
                return null;
            }
        }
    }
}
