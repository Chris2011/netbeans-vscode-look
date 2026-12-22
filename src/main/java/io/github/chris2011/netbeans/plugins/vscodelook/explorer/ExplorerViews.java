package io.github.chris2011.netbeans.plugins.vscodelook.explorer;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Windows;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NodeTree;
import io.github.chris2011.netbeans.plugins.vscodelook.structure.StructureNodes;

import java.awt.Image;
import java.beans.PropertyChangeListener;
import java.io.IOException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import javax.swing.Action;
import javax.swing.JComponent;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ProjectManager;
import org.netbeans.api.project.ProjectUtils;
import org.netbeans.api.project.ui.OpenProjects;
import org.netbeans.api.queries.VisibilityQuery;
import org.netbeans.spi.project.ui.LogicalViewProvider;
import org.openide.explorer.ExplorerManager;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileStateInvalidException;
import org.openide.filesystems.FileUIUtils;
import org.openide.filesystems.FileUtil;
import org.openide.filesystems.ImageDecorator;
import org.openide.loaders.DataFilter;
import org.openide.loaders.DataFolder;
import org.openide.loaders.DataObject;
import org.openide.loaders.DataObjectNotFoundException;
import org.openide.nodes.AbstractNode;
import org.openide.nodes.ChildFactory;
import org.openide.nodes.Children;
import org.openide.nodes.FilterNode;
import org.openide.nodes.Node;
import org.openide.util.ImageUtilities;
import org.openide.util.Utilities;
import org.openide.util.WeakListeners;
import org.openide.util.lookup.Lookups;
import org.openide.windows.TopComponent;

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

    /** The main window's projects, as logical view (Projects) or as their folders (Files). */
    public static Node projectsRoot(boolean logical) {
        return projectsRoot(logical, ProjectScope.MAIN);
    }

    /** The projects of one window. */
    public static Node projectsRoot(boolean logical, ProjectScope scope) {
        return new AbstractNode(Children.create(new OpenProjectsFactory(logical, scope), true)) {
            /** Menu of the free area: that of NetBeans' Projects window (New, Open, Recent, Groups, ...), also for Files. */
            @Override
            public Action[] getActions(boolean context) {
                return Utilities.actionsForPath("ProjectsTabActions").toArray(new Action[0]);
            }
        };
    }

    /** The Favorites tree. NetBeans' window gets its favorites some time after it was created: the tree follows it. */
    public static NodeTree favorites() {
        NodeTree tree = new NodeTree(favoritesRoot());
        TopComponent original = Windows.finder.apply("favorites");
        if (original instanceof ExplorerManager.Provider) {
            tree.follow(((ExplorerManager.Provider) original).getExplorerManager());
        }
        return tree;
    }

    /** NetBeans' favorites with their menus (Add to, Remove from Favorites); without that window the plain folder. */
    private static Node favoritesRoot() {
        TopComponent original = Windows.finder.apply("favorites");
        if (original instanceof ExplorerManager.Provider) {
            return opening(((ExplorerManager.Provider) original).getExplorerManager().getRootContext());
        }
        try {
            FileObject folder = FileUtil.createFolder(FileUtil.getConfigRoot(), "Favorites");
            return opening(DataFolder.findFolder(folder).getNodeDelegate());
        } catch (IOException ex) {
            return new AbstractNode(Children.LEAF);
        }
    }

    /** The same tree, its files open and show what is in them. */
    public static Node opening(Node root) {
        return new FilterNode(root, StructureNodes.of(root));
    }

    private static final class OpenProjectsFactory extends ChildFactory<Project> {
        private final boolean logical;
        private final ProjectScope scope;
        private final javax.swing.event.ChangeListener windows = e -> refresh(false);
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

        OpenProjectsFactory(boolean logical, ProjectScope scope) {
            this.logical = logical;
            this.scope = scope;
            ProjectScope.addChangeListener(WeakListeners.change(windows, ProjectScope.class));
            LastTouched.addChangeListener(WeakListeners.change(windows, LastTouched.class));
            OpenProjects.getDefault().addPropertyChangeListener(
                    WeakListeners.propertyChange(listener, OpenProjects.getDefault()));
            java.util.prefs.Preferences prefs = io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings.prefs();
            prefs.addPreferenceChangeListener(WeakListeners.create(java.util.prefs.PreferenceChangeListener.class,
                    sortListener, prefs));
        }

        @Override
        protected boolean createKeys(List<Project> keys) {
            Project[] open = scope.projects();
            switch (ExplorerHeaderActions.sort()) {
                case "open": // as NetBeans lists them: the order they were opened
                    break;
                case "touched": // worked on last first
                    java.util.Map<Project, Long> touched = new java.util.HashMap<>();
                    for (Project p : open) {
                        java.io.File dir = FileUtil.toFile(p.getProjectDirectory());
                        touched.put(p, dir == null ? 0L : LastTouched.of(dir));
                    }
                    // a project around it has the same newest file: the work was in the inner one
                    Arrays.sort(open, Comparator.comparing((Project p) -> touched.get(p))
                            .thenComparing(p -> p.getProjectDirectory().getPath().length()).reversed());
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
                        .SectionLayout.retitle(scope, "explorer.projects", "Projects  " + n));
            }
            return true;
        }

        @Override
        protected Node createNodeForKey(Project project) {
            return logical ? projectNode(project) : filesNode(project);
        }
    }

    /** A project as in the section Projects. */
    public static Node projectNode(Project project) {
        LogicalViewProvider view = project.getLookup().lookup(LogicalViewProvider.class);
        return view != null ? new VcsNameNode(view.createLogicalView(), project) : filesNode(project);
    }

    private static Node filesNode(Project project) {
        try {
            DataFolder folder = (DataFolder) DataObject.find(project.getProjectDirectory());
            Node node = folder.getNodeDelegate();
            return VcsNameNode.files(node, new ProjectIcons(new FilterNode(node, folder.createNodeChildren(VISIBLE))),
                    project);
        } catch (DataObjectNotFoundException ex) {
            return null;
        }
    }

    /** NetBeans' Files window leaves out what "Files Ignored by the IDE" hides (.git, ...). */
    private static final DataFilter VISIBLE = new VisibleFiles();

    private static final class VisibleFiles implements DataFilter, DataFilter.FileBased {
        @Override
        public boolean acceptDataObject(DataObject d) {
            return acceptFileObject(d.getPrimaryFile());
        }

        @Override
        public boolean acceptFileObject(FileObject fo) {
            return VisibilityQuery.getDefault().isVisible(fo);
        }
    }

    /** Folders that are projects themselves (modules) get their project icon, as in NetBeans' Files window. */
    private static final class ProjectIcons extends StructureNodes.Files {
        ProjectIcons(Node original) {
            super(original);
        }

        @Override
        protected Node folder(Node node) {
            return new FilterNode(node, new ProjectIcons(node)) {
                @Override
                public Image getIcon(int type) {
                    return icon(super.getIcon(type), type);
                }

                @Override
                public Image getOpenedIcon(int type) {
                    return icon(super.getOpenedIcon(type), type);
                }

                private Image icon(Image folder, int type) {
                    FileObject fo = getLookup().lookup(FileObject.class);
                    ProjectManager.Result p = fo == null || !fo.isFolder() ? null : ProjectManager.getDefault().isProject2(fo);
                    if (p == null || p.getIcon() == null) {
                        return folder;
                    }
                    Image icon = ImageUtilities.icon2Image(p.getIcon());
                    try {
                        ImageDecorator d = FileUIUtils.getImageDecorator(fo.getFileSystem());
                        return d == null ? icon : d.annotateIcon(icon, type, Set.of(fo));
                    } catch (FileStateInvalidException ex) {
                        return icon;
                    }
                }
            };
        }
    }
}
