package io.github.chris2011.netbeans.plugins.vscodelook.groups;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.explorer.ExplorerViews;
import io.github.chris2011.netbeans.plugins.vscodelook.project.OpenProjectAction;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectWindows;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.HeaderActions;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.SectionLayout;
import java.awt.Image;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.prefs.PreferenceChangeEvent;
import java.util.prefs.PreferenceChangeListener;
import java.util.stream.Collectors;
import javax.swing.Action;
import javax.swing.SwingUtilities;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ui.OpenProjects;
import org.openide.filesystems.FileUtil;
import org.openide.nodes.AbstractNode;
import org.openide.nodes.ChildFactory;
import org.openide.nodes.Children;
import org.openide.nodes.Node;
import org.openide.util.ImageUtilities;
import org.openide.util.WeakListeners;
import org.openide.util.lookup.Lookups;
import org.openide.xml.XMLUtil;

/**
 * The section "Project Groups" of the Explorer: every group with its projects, open ones as in the section Projects, closed
 * ones dim (a double click opens one), and last the workspace: all open projects of the window, in a group or not. It is
 * always there and cannot be deleted.
 */
public final class GroupNodes {

    /** Name of the last node. */
    static final String WORKSPACE = "Workspace";
    /** As a key: no group can be named like this. */
    private static final String NO_GROUP = "\n";

    private GroupNodes() {
    }

    public static Node root(ProjectScope scope) {
        ProjectGroups.importOnce();
        return new AbstractNode(Children.create(new Groups(scope), false)) {
            @Override
            public Action[] getActions(boolean context) {
                return new Action[] {GroupsAction.create(scope)};
            }
        };
    }

    /** Groups, open projects or windows changed; to be held, the sources know it weakly. */
    private static final class Watch implements ChangeListener, PropertyChangeListener, PreferenceChangeListener {
        private final Runnable changed;

        Watch(Runnable changed) {
            this.changed = changed;
            Settings.prefs().addPreferenceChangeListener(WeakListeners.create(PreferenceChangeListener.class, this, Settings.prefs()));
            OpenProjects.getDefault().addPropertyChangeListener(WeakListeners.propertyChange(this, OpenProjects.getDefault()));
            ProjectScope.addChangeListener(WeakListeners.change(this, ProjectScope.class));
        }

        @Override
        public void preferenceChange(PreferenceChangeEvent e) {
            if (ProjectGroups.KEY.equals(e.getKey())) {
                changed.run();
            }
        }

        @Override
        public void propertyChange(PropertyChangeEvent e) {
            if (OpenProjects.PROPERTY_OPEN_PROJECTS.equals(e.getPropertyName())) {
                changed.run();
            }
        }

        @Override
        public void stateChanged(ChangeEvent e) {
            changed.run();
        }
    }

    private static final class Groups extends ChildFactory<String> {
        private final ProjectScope scope;
        private final Watch watch = new Watch(() -> refresh(false));

        Groups(ProjectScope scope) {
            this.scope = scope;
        }

        @Override
        protected boolean createKeys(List<String> keys) {
            ProjectGroups.all().forEach(g -> keys.add(g.name));
            int n = keys.size();
            SwingUtilities.invokeLater(() -> SectionLayout.retitle(scope, "explorer.groups", "Project Groups" + (n == 0 ? "" : "  " + n)));
            keys.add(NO_GROUP);
            return true;
        }

        @Override
        protected Node createNodeForKey(String name) {
            return new GroupNode(name.equals(NO_GROUP) ? null : name, scope);
        }
    }

    static File dir(Project p) {
        return FileUtil.toFile(p.getProjectDirectory());
    }

    /** The open projects of the window. */
    static List<File> workspace(ProjectScope scope) {
        return Arrays.stream(scope.projects()).map(GroupNodes::dir).filter(d -> d != null).collect(Collectors.toList());
    }

    private static final class GroupNode extends AbstractNode {
        /** Null: the workspace. */
        private final String group;
        private final ProjectScope scope;
        private final Watch watch;

        GroupNode(String group, ProjectScope scope) {
            super(Children.create(new Projects(group, scope), true), Lookups.fixed());
            this.group = group;
            this.scope = scope;
            setName(group == null ? NO_GROUP : group);
            setValue("customDelete", Boolean.TRUE); // Delete asks in destroy(), as the menu does
            label();
            watch = new Watch(() -> {
                label();
                fireIconChange();
            });
        }

        private List<File> dirs() {
            ProjectGroups.Group g = group == null ? null : ProjectGroups.get(group);
            return g != null ? new ArrayList<>(g.dirs) : group == null ? workspace(scope) : List.of();
        }

        private void label() {
            setDisplayName((group == null ? WORKSPACE : group) + "  " + dirs().size());
            setShortDescription(group == null ? "All open projects of this window" : "Project group");
        }

        @Override
        public Image getIcon(int type) {
            ProjectGroups.Group g = group == null ? null : ProjectGroups.get(group);
            return ImageUtilities.icon2Image(new GroupIcon(g == null ? null : g.color));
        }

        @Override
        public Image getOpenedIcon(int type) {
            return getIcon(type);
        }

        @Override
        public boolean canDestroy() {
            return group != null;
        }

        @Override
        public void destroy() {
            GroupPanel.delete(group);
        }

        private Action open(String name, ProjectScope in, boolean only) {
            Action a = HeaderActions.action(name, null, () -> ProjectWindows.openAll(in, dirs(), only));
            a.setEnabled(!dirs().isEmpty());
            return a;
        }

        @Override
        public Action[] getActions(boolean context) {
            if (group == null) {
                return new Action[] {HeaderActions.action("New Group of These Projects...", null, () -> GroupPanel.show(scope, null, dirs()))};
            }
            return new Action[] {
                open("Open Group", scope, true), // it becomes the workspace
                open("Add to Workspace", scope, false),
                open("Open in New Window", null, true),
                null,
                HeaderActions.action("Add Projects...", null, () -> ProjectGroups.change(group, OpenProjectAction.choose(), true)),
                HeaderActions.action("Edit Group...", null, () -> GroupPanel.show(scope, group, List.of())),
                HeaderActions.action("Duplicate Group", null, () -> ProjectGroups.duplicate(group)),
                HeaderActions.action("Delete Group", null, () -> GroupPanel.delete(group))};
        }
    }

    /** A project of a group; {@code open}: null while it is closed. */
    private static final class Item {
        final File dir;
        final Project open;

        Item(File dir, Project open) {
            this.dir = dir;
            this.open = open;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Item && dir.equals(((Item) o).dir) && Objects.equals(open, ((Item) o).open);
        }

        @Override
        public int hashCode() {
            return dir.hashCode();
        }
    }

    private static final class Projects extends ChildFactory<Item> {
        private final String group;
        private final ProjectScope scope;
        private final Watch watch = new Watch(() -> refresh(false));

        Projects(String group, ProjectScope scope) {
            this.group = group;
            this.scope = scope;
        }

        @Override
        protected boolean createKeys(List<Item> keys) {
            ProjectGroups.Group g = group == null ? null : ProjectGroups.get(group);
            Map<File, Project> open = new LinkedHashMap<>();
            for (Project p : OpenProjects.getDefault().getOpenProjects()) {
                if (dir(p) != null) {
                    open.put(dir(p), p);
                }
            }
            (g != null ? g.dirs : group == null ? workspace(scope) : Set.<File>of()).stream()
                    .sorted((a, b) -> a.getName().compareToIgnoreCase(b.getName())).forEach(d -> keys.add(new Item(d, open.get(d))));
            return true;
        }

        @Override
        protected Node createNodeForKey(Item i) {
            return i.open != null ? ExplorerViews.projectNode(i.open) : new ClosedNode(i.dir, scope);
        }
    }

    /** A project of a group that is not open. */
    static final class ClosedNode extends AbstractNode {
        final File dir;
        private final ProjectScope scope;

        ClosedNode(File dir, ProjectScope scope) {
            super(Children.LEAF);
            this.dir = dir;
            this.scope = scope;
            setName(dir.getPath());
            setDisplayName(dir.getName());
            setShortDescription(dir.getPath() + " (closed)");
        }

        @Override
        public Image getIcon(int type) {
            return ImageUtilities.icon2Image(io.github.chris2011.netbeans.plugins.vscodelook.common.ActivityIcons.text("projects", 16));
        }

        @Override
        public String getHtmlDisplayName() {
            try {
                return "<font color='" + Colors.hex("VSCodeLook.descriptionForeground", "#9D9D9D", "#606060") + "'>"
                        + XMLUtil.toElementContent(getDisplayName()) + "</font>";
            } catch (java.io.CharConversionException ex) {
                return null;
            }
        }

        @Override
        public Action getPreferredAction() {
            return HeaderActions.action("Open Project", null, () -> ProjectWindows.openAll(scope, List.of(dir), false));
        }

        @Override
        public Action[] getActions(boolean context) {
            return new Action[] {getPreferredAction(), GroupsMenu.INSTANCE};
        }
    }
}
