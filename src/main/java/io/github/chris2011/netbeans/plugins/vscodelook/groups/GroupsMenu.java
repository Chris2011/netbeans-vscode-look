package io.github.chris2011.netbeans.plugins.vscodelook.groups;

import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import java.awt.event.ActionEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import org.netbeans.api.project.Project;
import org.openide.nodes.Node;
import org.openide.util.ContextAwareAction;
import org.openide.util.Lookup;
import org.openide.util.Utilities;
import org.openide.util.actions.Presenter;

/**
 * "Project Groups" in the menu of projects, one or several: a new group of them, and every group with a tick where they are
 * in. One instance for all nodes, so that it is in the menu of a selection, too.
 */
public final class GroupsMenu extends AbstractAction implements ContextAwareAction, Presenter.Popup {

    public static final GroupsMenu INSTANCE = new GroupsMenu(null);

    private final Lookup context;

    private GroupsMenu(Lookup context) {
        super("Project Groups");
        this.context = context;
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        // only the submenu does something
    }

    @Override
    public Action createContextAwareInstance(Lookup context) {
        return new GroupsMenu(context);
    }

    /** The folders of the selected projects. */
    static Set<File> dirs(Lookup context) {
        Set<File> out = new LinkedHashSet<>();
        for (Node n : context.lookupAll(Node.class)) {
            Project p = n.getLookup().lookup(Project.class);
            File d = n instanceof GroupNodes.ProjectNode ? ((GroupNodes.ProjectNode) n).dir : p == null ? null : GroupNodes.dir(p);
            if (d != null) {
                out.add(d);
            }
        }
        return out;
    }

    @Override
    public JMenuItem getPopupPresenter() {
        return menu(new ArrayList<>(dirs(context == null ? Utilities.actionsGlobalContext() : context)));
    }

    static JMenu menu(List<File> dirs) {
        JMenu menu = new JMenu("Project Groups");
        JMenuItem create = new JMenuItem(dirs.size() == 1 ? "New Group with This Project..." : "New Group with " + dirs.size() + " Projects...");
        create.addActionListener(e -> GroupPanel.show(ProjectScope.active(), null, dirs));
        menu.add(create);
        ProjectGroups.importOnce();
        List<ProjectGroups.Group> all = ProjectGroups.all();
        if (!all.isEmpty()) {
            menu.addSeparator();
        }
        for (ProjectGroups.Group g : all) {
            boolean in = g.dirs.containsAll(dirs);
            JCheckBoxMenuItem item = new JCheckBoxMenuItem(g.name, new GroupIcon(g.color), in);
            item.addActionListener(e -> ProjectGroups.change(g.name, dirs, !in));
            menu.add(item);
        }
        menu.setEnabled(!dirs.isEmpty());
        return menu;
    }
}
