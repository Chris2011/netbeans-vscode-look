package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.groups.ProjectGroups;
import io.github.chris2011.netbeans.plugins.vscodelook.project.OpenProjectAction;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectWindows;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NodeTree;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.SectionLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.AbstractButton;
import javax.swing.JMenu;
import javax.swing.JPopupMenu;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ui.OpenProjects;
import org.openide.nodes.Node;

/** Groups of projects: the dialog in the place of NetBeans', the section, several selected ones, a project in two groups. */
final class GroupSteps extends E2ESupport {

    static Component named(Container in, String name) {
        for (Component c : in.getComponents()) {
            if (name.equals(c.getName())) {
                return c;
            }
            Component deeper = c instanceof Container ? named((Container) c, name) : null;
            if (deeper != null) {
                return deeper;
            }
        }
        return null;
    }

    static Window dialog() {
        return Arrays.stream(Window.getWindows()).filter(w -> w.isShowing() && named(w, "group.name") != null).findFirst().orElse(null);
    }

    private static NodeTree tree(String section) {
        return (NodeTree) SectionLayout.open(ProjectScope.MAIN, section);
    }

    /** The section as text: group: project project; group: ... */
    private static String shown() {
        StringBuilder out = new StringBuilder();
        for (Node g : tree("explorer.groups").getExplorerManager().getRootContext().getChildren().getNodes(true)) {
            out.append(g.getDisplayName().replaceAll("  \\d+$", "")).append(':');
            for (Node p : g.getChildren().getNodes(true)) {
                Project open = p.getLookup().lookup(Project.class);
                out.append(' ').append(open != null ? open.getProjectDirectory().getNameExt() : "(" + p.getDisplayName() + ")");
            }
            out.append("; ");
        }
        return out.toString();
    }

    private static String shown(String expected) throws Exception {
        return waitForValue(() -> onEdt(GroupSteps::shown), expected::equals);
    }

    /** Name into the open dialog, then its first button. */
    private static void create(String name, String picture) throws Exception {
        if (!waitFor(() -> dialog() != null)) {
            throw new AssertionError("no dialog");
        }
        onEdt(() -> {
            ((JTextField) named(dialog(), "group.name")).setText(name);
            return null;
        });
        Thread.sleep(500);
        snapshot(dialog(), picture);
        onEdt(() -> {
            ((AbstractButton) named(dialog(), "group.save")).doClick();
            return null;
        });
        waitFor(() -> dialog() == null);
    }

    /** "Project Groups" in the menu of what is selected in a section. */
    private static JMenu menu(JPopupMenu popup) {
        return (JMenu) Arrays.stream(popup.getComponents()).filter(c -> c instanceof JMenu && "Project Groups".equals(((JMenu) c).getText()))
                .findFirst().orElseThrow(() -> new AssertionError("no Project Groups in the menu"));
    }

    private static void click(JMenu menu, String text) {
        for (Component c : menu.getMenuComponents()) {
            if (c instanceof AbstractButton && ((AbstractButton) c).getText().startsWith(text)) {
                SwingUtilities.invokeLater(((AbstractButton) c)::doClick); // may open a dialog
                return;
            }
        }
        throw new AssertionError("no " + text);
    }

    public Boolean groups() throws Exception {
        List<Project> all = new ArrayList<>();
        for (String dir : System.getProperty(E2EScenario.PROP + ".projects").split(";")) {
            all.add(OpenProjectAction.findProject(new File(dir)));
        }
        Project a = all.get(0);
        Project b = all.get(1);
        OpenProjects.getDefault().close(OpenProjects.getDefault().getOpenProjects());
        waitFor(() -> OpenProjects.getDefault().getOpenProjects().length == 0);
        OpenProjects.getDefault().open(new Project[] {a, b}, false);
        waitFor(() -> OpenProjects.getDefault().getOpenProjects().length == 2);
        onEdt(() -> { // NetBeans takes over the settings of an older version, groups among them
            ProjectGroups.importOnce();
            ProjectGroups.all().forEach(g -> ProjectGroups.delete(g.name));
            return null;
        });
        StringBuilder bad = new StringBuilder();
        try {
            onEdt(() -> {
                SideBar.show("explorer", false);
                return null;
            });
            check(bad, "no groups", "Workspace: a b; ", shown("Workspace: a b; "));
            // the whole workspace, from the command of NetBeans
            SwingUtilities.invokeLater(() -> org.openide.filesystems.FileUtil.getConfigObject(
                    "Actions/Project/org-netbeans-modules-project-ui-groups-GroupsMenu.instance", javax.swing.Action.class)
                    .actionPerformed(new java.awt.event.ActionEvent(this, 0, "")));
            create("All of it", "groups-dialog.png");
            check(bad, "whole workspace", "All of it: a b; Workspace:; ", shown("All of it: a b; Workspace:; "));
            // two selected in Projects, by the menu
            onEdt(() -> {
                NodeTree projects = tree("explorer.projects");
                projects.getExplorerManager().setSelectedNodes(projects.getExplorerManager().getRootContext().getChildren().getNodes(true));
                JMenu menu = menu(projects.contextMenu());
                click(menu, "New Group with 2 Projects");
                return null;
            });
            create("Both", "groups-dialog-selected.png");
            // one of them out of the second group: it is in one, the other in two
            onEdt(() -> {
                NodeTree projects = tree("explorer.projects");
                projects.getExplorerManager().setSelectedNodes(Arrays.stream(projects.getExplorerManager().getRootContext().getChildren().getNodes(true))
                        .filter(n -> b.equals(n.getLookup().lookup(Project.class))).toArray(Node[]::new));
                click(menu(projects.contextMenu()), "Both");
                return null;
            });
            check(bad, "two groups", "All of it: a b; Both: a; Workspace:; ", shown("All of it: a b; Both: a; Workspace:; "));
            snapshotRaw("groups-section.png");
            onEdt(() -> {
                ProjectGroups.delete("All of it");
                return null;
            });
            check(bad, "deleted", "Both: a; Workspace: b; ", shown("Both: a; Workspace: b; "));
            // closed ones stay in the group, and open again from there
            OpenProjects.getDefault().close(new Project[] {a});
            check(bad, "closed", "Both: (a); Workspace: b; ", shown("Both: (a); Workspace: b; "));
            ProjectWindows.openAll(ProjectScope.MAIN, ProjectGroups.get("Both").dirs, true);
            check(bad, "only this group", "Both: a; Workspace:; ", shown("Both: a; Workspace:; "));
        } finally {
            Window d = dialog();
            onEdt(() -> {
                if (d != null) {
                    d.dispose();
                }
                List.of("All of it", "Both").forEach(ProjectGroups::delete);
                return null;
            });
            OpenProjects.getDefault().close(new Project[] {a});
            OpenProjects.getDefault().open(new Project[] {b}, false);
        }
        if (bad.length() > 0) {
            throw new AssertionError(bad.toString());
        }
        return true;
    }

    private static void check(StringBuilder bad, String what, String expected, String is) {
        if (!expected.equals(is)) {
            bad.append(what).append(": ").append(is).append(" instead of ").append(expected).append(" | ");
        }
    }
}
