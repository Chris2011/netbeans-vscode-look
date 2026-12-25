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
                out.append(p.isLeaf() ? "" : " can be opened:");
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

    private static javax.swing.JCheckBox box(Container in, String text) {
        for (Component c : in.getComponents()) {
            javax.swing.JCheckBox b = c instanceof javax.swing.JCheckBox && text.equals(((javax.swing.JCheckBox) c).getText()) ? (javax.swing.JCheckBox) c
                    : c instanceof Container ? box((Container) c, text) : null;
            if (b != null) {
                return b;
            }
        }
        return null;
    }

    /** A command in the menu of a group. */
    private static void press(String group, String command) throws Exception {
        onEdt(() -> {
            for (Node g : tree("explorer.groups").getExplorerManager().getRootContext().getChildren().getNodes(true)) {
                for (javax.swing.Action x : g.getName().equals(group) ? g.getActions(false) : new javax.swing.Action[0]) {
                    if (x != null && command.equals(x.getValue(javax.swing.Action.NAME))) {
                        x.actionPerformed(new java.awt.event.ActionEvent(g, 0, ""));
                        return null;
                    }
                }
            }
            throw new AssertionError("no " + command);
        });
    }

    private static javax.swing.JFileChooser chooser() {
        return Arrays.stream(Window.getWindows()).filter(Window::isShowing).map(w -> find(w, javax.swing.JFileChooser.class))
                .filter(c -> c != null).findFirst().orElse(null);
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
            check(bad, "whole workspace", "All of it: a b; Workspace: a b; ", shown("All of it: a b; Workspace: a b; "));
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
            Node[] nodes = onEdt(() -> tree("explorer.groups").getExplorerManager().getRootContext().getChildren().getNodes(true));
            if (nodes[nodes.length - 1].canDestroy() || !nodes[0].canDestroy()) {
                bad.append("the workspace, and only it, cannot be deleted | ");
            }
            check(bad, "two groups", "All of it: a b; Both: a; Workspace: a b; ", shown("All of it: a b; Both: a; Workspace: a b; "));
            onEdt(() -> {
                javax.swing.JTree t = find(tree("explorer.groups"), javax.swing.JTree.class);
                for (int r = 0; r < t.getRowCount(); r++) {
                    t.expandRow(r);
                }
                return null;
            });
            Thread.sleep(500);
            snapshotRaw("groups-section.png");
            onEdt(() -> {
                ProjectGroups.delete("All of it");
                return null;
            });
            check(bad, "deleted", "Both: a; Workspace: a b; ", shown("Both: a; Workspace: a b; "));
            // closed ones stay in the group, and open again from there
            OpenProjects.getDefault().close(new Project[] {a});
            check(bad, "closed", "Both: (a); Workspace: b; ", shown("Both: (a); Workspace: b; "));
            // the group becomes the workspace, and the notification brings the one before back
            press("Both", "Open Group");
            check(bad, "opened", "Both: a; Workspace: a; ", shown("Both: a; Workspace: a; "));
            String title = "Workspace replaced, 1 project closed";
            if ("true".equals(waitForValue(() -> onEdt(() -> String.valueOf(UndoSteps.toast(title) != null)), "true"::equals))) {
                snapshotRaw("groups-replaced.png");
                onEdt(() -> {
                    Component l = ToastSteps.named(UndoSteps.toast(title), "toast.details");
                    l.dispatchEvent(new java.awt.event.MouseEvent(l, java.awt.event.MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, 2, 2, 1,
                            false, java.awt.event.MouseEvent.BUTTON1));
                    return null;
                });
                check(bad, "restored", "Both: (a); Workspace: b; ", shown("Both: (a); Workspace: b; "));
            } else {
                bad.append("no Restore | ");
            }
            press("Both", "Add to Workspace");
            check(bad, "added", "Both: a; Workspace: a b; ", shown("Both: a; Workspace: a b; "));
            // in a window of its own, which begins with the Explorer
            press("Both", "Open in New Window");
            File dirA = org.openide.filesystems.FileUtil.toFile(a.getProjectDirectory());
            waitFor(() -> ProjectWindows.windowNameOfProject(dirA) != null);
            String window = ProjectWindows.windowNameOfProject(dirA);
            String own = waitForValue(() -> onEdt(() -> String.valueOf(ProjectWindows.frameReport(window))), r -> r.contains("view=explorer"));
            if (!own.contains("view=explorer")) {
                bad.append("new window: ").append(own).append(" | ");
            }
            ProjectWindows.openAll(ProjectScope.MAIN, List.of(dirA), false);
            check(bad, "back from the window", "Both: a; Workspace: a b; ", shown("Both: a; Workspace: a b; "));
            onEdt(() -> {
                ProjectWindows.closeWindow(window);
                return null;
            });
            // the Delete key asks as the menu does
            onEdt(() -> {
                ProjectGroups.duplicate("Both");
                return null;
            });
            shown("Both: a; Both copy: a; Workspace: a b; ");
            SwingUtilities.invokeLater(() -> {
                NodeTree groups = tree("explorer.groups");
                try {
                    groups.getExplorerManager().setSelectedNodes(new Node[] {groups.getExplorerManager().getRootContext().getChildren().getNodes(true)[1]});
                } catch (java.beans.PropertyVetoException ex) {
                    throw new AssertionError(ex);
                }
                groups.getActionMap().get("delete").actionPerformed(new java.awt.event.ActionEvent(groups, 0, ""));
            });
            java.util.function.Supplier<java.awt.Dialog> question = () -> Arrays.stream(Window.getWindows()).filter(Window::isShowing)
                    .filter(java.awt.Dialog.class::isInstance).map(java.awt.Dialog.class::cast).filter(d -> "Delete Group".equals(d.getTitle())).findFirst().orElse(null);
            if (waitFor(() -> question.get() != null)) {
                Thread.sleep(500);
                snapshot(question.get(), "groups-delete-key.png");
                onEdt(() -> {
                    ((javax.swing.JDialog) question.get()).getRootPane().getDefaultButton().doClick();
                    return null;
                });
                check(bad, "deleted by key", "Both: a; Workspace: a b; ", shown("Both: a; Workspace: a b; "));
            } else {
                bad.append("Delete key: no question | ");
            }
            // a copy, and an empty group that gets a closed project from the file chooser
            press("Both", "Duplicate Group");
            check(bad, "copy", "Both: a; Both copy: a; Workspace: a b; ", shown("Both: a; Both copy: a; Workspace: a b; "));
            onEdt(() -> {
                ProjectGroups.delete("Both copy");
                ProjectGroups.save(null, new ProjectGroups.Group("Empty", "#0B4F9E", List.of()));
                return null;
            });
            OpenProjects.getDefault().close(new Project[] {a});
            check(bad, "empty", "Both: (a); Empty:; Workspace: b; ", shown("Both: (a); Empty:; Workspace: b; "));
            SwingUtilities.invokeLater(() -> io.github.chris2011.netbeans.plugins.vscodelook.groups.GroupPanel.show(ProjectScope.MAIN, "Empty", List.of()));
            waitFor(() -> dialog() != null);
            SwingUtilities.invokeLater(() -> ((AbstractButton) named(dialog(), "group.more")).doClick());
            if (waitFor(() -> chooser() != null)) {
                Thread.sleep(1000);
                onEdt(() -> {
                    chooser().setSelectedFiles(new File[] {org.openide.filesystems.FileUtil.toFile(a.getProjectDirectory())});
                    chooser().approveSelection();
                    return null;
                });
                waitFor(() -> chooser() == null);
            } else {
                bad.append("no file chooser | ");
            }
            for (Project p : List.of(a, b)) { // one closed, one open
                String name = org.netbeans.api.project.ProjectUtils.getInformation(p).getDisplayName();
                if (!waitFor(() -> box(dialog(), name) != null && box(dialog(), name).getIcon() != null)) {
                    bad.append("dialog: no ").append(name).append(" with its icon | ");
                }
            }
            create("Empty", "groups-dialog-added.png");
            check(bad, "chosen", "Both: (a); Empty: (a); Workspace: b; ", shown("Both: (a); Empty: (a); Workspace: b; "));
        } finally {
            Window d = dialog();
            onEdt(() -> {
                if (d != null) {
                    d.dispose();
                }
                List.of("All of it", "Both", "Both copy", "Empty").forEach(ProjectGroups::delete);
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
