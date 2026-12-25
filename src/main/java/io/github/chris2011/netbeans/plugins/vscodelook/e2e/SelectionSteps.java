package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.project.OpenProjectAction;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectWindows;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar;
import java.awt.Component;
import java.awt.Container;
import java.awt.KeyboardFocusManager;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.io.File;
import java.nio.file.Files;
import java.util.List;
import javax.swing.Action;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JTree;
import javax.swing.KeyStroke;
import javax.swing.text.JTextComponent;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ui.OpenProjects;
import org.netbeans.spi.project.ui.support.BuildExecutionSupport;
import org.openide.awt.Actions;
import org.openide.cookies.OpenCookie;
import org.openide.explorer.view.Visualizer;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.windows.WindowManager;

/** E2E: the selected project is the one of the branch and of the build key, until an editor is used again. */
final class SelectionSteps extends E2ESupport {

    /** With a click into the tree and the key itself, in the main window and in a project window with both projects. */
    Boolean selectedProjectCounts() throws Exception {
        if (projectB() == null) {
            return null;
        }
        File one = project("selone", "branch-one");
        File two = project("seltwo", "branch-two");
        Project[] projects = {OpenProjectAction.findProject(one), OpenProjectAction.findProject(two)};
        Project main = OpenProjects.getDefault().getMainProject();
        OpenProjects.getDefault().setMainProject(null);
        OpenProjects.getDefault().open(projects, false);
        String mode = null;
        StringBuilder bad = new StringBuilder();
        try {
            SideBar.show("explorer", false);
            open(one);
            bad.append(check(onEdt(() -> (JFrame) WindowManager.getDefault().getMainWindow()), "main window", one, two));
            ProjectWindows.openAll(null, List.of(one, two), false);
            if (!waitFor(() -> ProjectWindows.windowNameOfProject(two) != null
                    && ViewModeSteps.window(ProjectWindows.windowNameOfProject(two)) != null)) {
                throw new AssertionError(bad + "no project window");
            }
            mode = ProjectWindows.windowNameOfProject(two);
            String name = mode;
            open(one);
            bad.append(check(onEdt(() -> (JFrame) ViewModeSteps.window(name)), "project window", one, two));
        } finally {
            OpenProjects.getDefault().close(projects);
            if (mode != null) {
                String name = mode;
                onEdt(() -> {
                    ProjectWindows.closeWindow(name);
                    return null;
                });
            }
            OpenProjects.getDefault().setMainProject(main);
        }
        if (bad.length() > 0) {
            throw new AssertionError(bad);
        }
        return true;
    }

    private static String check(JFrame window, String name, File one, File two) throws Exception {
        onEdt(() -> {
            window.toFront();
            window.requestFocus();
            return null;
        });
        waitFor(window::isActive);
        StringBuilder bad = new StringBuilder();
        bad.append(step(window, name + ", file of one", () -> click(editor(window), 30, 5), () -> editor(window) != null,
                "branch-one", "selone"));
        bad.append(step(window, name + ", two selected", () -> click(window, two), () -> row(window, two) != null,
                "branch-two", "seltwo"));
        snapshot(window, "selected-" + name.replace(' ', '-') + ".png");
        bad.append(step(window, name + ", back in the file", () -> click(editor(window), 30, 5), () -> true,
                "branch-one", "selone"));
        return bad.toString();
    }

    private static String step(JFrame window, String what, Runnable go, java.util.function.BooleanSupplier ready, String branch,
            String project) throws Exception {
        if (!waitFor(ready)) {
            return what + ": nothing to go to; ";
        }
        onEdt(() -> {
            go.run();
            return null;
        });
        Thread.sleep(700); // the focus has moved
        String shown = waitForValue(() -> onEdt(() -> {
            Component c = ToastSteps.named(window, "status.branch");
            return c instanceof JLabel && c.isShowing() ? ((JLabel) c).getText() : "(none)";
        }), branch::equals);
        Object before = BuildExecutionSupport.getLastFinishedItem();
        String pressed = onEdt(() -> {
            Component focus = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
            KeyStroke key = (KeyStroke) Actions.forID("Project", "org.netbeans.modules.project.ui.BuildMainProject")
                    .getValue(Action.ACCELERATOR_KEY); // of the user's keymap
            if (focus == null || key == null) {
                return "focus " + focus + ", key " + key;
            }
            KeyEvent e = new KeyEvent(focus, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), key.getModifiers(), key.getKeyCode(),
                    KeyEvent.CHAR_UNDEFINED);
            focus.dispatchEvent(e);
            return focus.getClass().getSimpleName() + ", " + key + ", used: " + e.isConsumed();
        });
        waitFor(() -> BuildExecutionSupport.getLastFinishedItem() != before);
        BuildExecutionSupport.Item built = BuildExecutionSupport.getLastFinishedItem();
        String title = built == null || built == before ? "nothing" : built.getDisplayName();
        return (branch.equals(shown) ? "" : what + ": branch " + shown + "; ")
                + (title.contains(project) ? "" : what + ": built " + title + " from " + pressed + "; ");
    }

    /** A Maven project whose build does nothing, in its own repository. */
    private static File project(String name, String branch) throws Exception {
        File dir = new File(projectB().getParentFile(), name);
        dir.mkdirs();
        Files.writeString(new File(dir, "pom.xml").toPath(), "<project xmlns=\"http://maven.apache.org/POM/4.0.0\">"
                + "<modelVersion>4.0.0</modelVersion><groupId>e2e</groupId><artifactId>" + name + "</artifactId>"
                + "<version>1</version><packaging>pom</packaging></project>");
        Files.writeString(new File(dir, "nbactions.xml").toPath(), "<actions><action><actionName>build</actionName>"
                + "<packagings><packaging>*</packaging></packagings><goals><goal>validate</goal></goals></action></actions>");
        Files.writeString(new File(dir, name + ".txt").toPath(), name + "\n");
        Process p = new ProcessBuilder("git", "init", "-b", branch).directory(dir).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        if (p.waitFor() != 0) {
            throw new AssertionError("git init");
        }
        FileUtil.refreshFor(dir);
        return FileUtil.normalizeFile(dir);
    }

    private static void open(File dir) throws Exception {
        onEdt(() -> {
            DataObject.find(FileUtil.toFileObject(new File(dir, dir.getName() + ".txt"))).getLookup().lookup(OpenCookie.class).open();
            return null;
        });
    }

    private static JTextComponent editor(JFrame window) {
        JTextComponent c = org.netbeans.api.editor.EditorRegistry.componentList().stream()
                .filter(e -> e.isShowing() && javax.swing.SwingUtilities.getWindowAncestor(e) == window
                && String.valueOf(e.getDocument().getProperty(javax.swing.text.Document.TitleProperty)).contains("selone"))
                .findFirst().orElse(null);
        return c;
    }

    private record Row(JTree tree, Rectangle at) {
    }

    /** The row of the project in a tree of the window. */
    private static Row row(Container in, File project) {
        for (Component c : in.getComponents()) {
            if (c instanceof JTree && c.isShowing()) {
                JTree tree = (JTree) c;
                for (int i = 0; i < tree.getRowCount(); i++) {
                    Object last = tree.getPathForRow(i).getLastPathComponent();
                    Project p = last instanceof javax.swing.tree.TreeNode && tree.getParent() != null
                            && javax.swing.SwingUtilities.getAncestorOfClass(
                                    io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NodeTree.class, tree) != null
                            ? Visualizer.findNode(last).getLookup().lookup(Project.class) : null;
                    if (p != null && project.equals(FileUtil.toFile(p.getProjectDirectory()))) {
                        return new Row(tree, tree.getRowBounds(i));
                    }
                }
            } else if (c instanceof Container) {
                Row found = row((Container) c, project);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static void click(JFrame window, File project) {
        Row r = row(window, project);
        r.tree.scrollRectToVisible(r.at);
        click(r.tree, r.at.x + r.at.width / 2, r.at.y + r.at.height / 2);
    }

    private static void click(Component c, int x, int y) {
        for (int id : new int[] {MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED, MouseEvent.MOUSE_CLICKED}) {
            c.dispatchEvent(new MouseEvent(c, id, System.currentTimeMillis(),
                    id == MouseEvent.MOUSE_PRESSED ? java.awt.event.InputEvent.BUTTON1_DOWN_MASK : 0, x, y, 1, false, MouseEvent.BUTTON1));
        }
    }
}
