package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.common.HandCursor;
import io.github.chris2011.netbeans.plugins.vscodelook.project.OpenProjectAction;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectWindows;
import io.github.chris2011.netbeans.plugins.vscodelook.scm.GitChanges;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NodeTree;
import io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalPanel;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Point;
import java.awt.Window;
import java.awt.event.MouseEvent;
import java.io.File;
import java.util.List;
import java.util.Set;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ui.OpenProjects;
import org.netbeans.libs.git.GitClient;
import org.netbeans.libs.git.GitRepository;
import org.netbeans.libs.git.progress.ProgressMonitor;
import org.openide.cookies.OpenCookie;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/** E2E: the status bar of the main window and of a project window, and terminals opened from there. */
final class StatusSteps extends E2ESupport {

    Boolean branchAndTerminal() throws Exception {
        String dirs = System.getProperty(E2EScenario.PROP + ".projects");
        if (dirs == null) {
            return null;
        }
        File a = new File(dirs.split(";")[0]);
        repository(a);
        repository(projectB());
        StringBuilder bad = new StringBuilder();
        JFrame main = onEdt(() -> (JFrame) WindowManager.getDefault().getMainWindow());
        onEdt(() -> {
            DataObject.find(FileUtil.toFileObject(new File(projectB(), "pom.xml"))).getLookup().lookup(OpenCookie.class).open();
            return null;
        });
        bad.append(branch(main, "main"));
        String ending = waitForValue(() -> onEdt(() -> {
            JLabel l = lineEnding(main);
            if (l == null) {
                return "no line ending";
            }
            l.dispatchEvent(new MouseEvent(l, MouseEvent.MOUSE_MOVED, System.currentTimeMillis(), 0, 3, 3, 0, false));
            return HandCursor.shows(l) ? "" : "arrow";
        }), String::isEmpty);
        bad.append(ending.isEmpty() ? "" : "cursor over the line ending: " + ending + "; ");
        snapshotRaw("status-main.png");

        Project project = OpenProjectAction.findProject(a);
        OpenProjectAction.prefs().put(OpenProjectAction.PREF_CHOICE, OpenProjectAction.Choice.NEW_WINDOW.name());
        try {
            onEdt(() -> {
                OpenProjectAction.open(project, a);
                return null;
            });
        } finally {
            OpenProjectAction.prefs().remove(OpenProjectAction.PREF_CHOICE);
        }
        String mode = waitForValue(() -> onEdt(() -> {
            String m = ProjectWindows.windowNameOfProject(FileUtil.normalizeFile(a));
            return m == null || ViewModeSteps.window(m) == null || ProjectScope.of(ViewModeSteps.window(m)).host() == null ? "" : m;
        }), m -> !m.isEmpty());
        try {
            JFrame window = onEdt(() -> (JFrame) ViewModeSteps.window(mode));
            bad.append(branch(window, "project"));
            bad.append(onEdt(() -> sash(window)));
            bad.append(terminal(window, "Open in Terminal"));
            Thread.sleep(1000);
            snapshot(window, "status-project.png");
            bad.append(changes(window, main, mode, a));
        } finally {
            waitFor(() -> ProjectScope.of(ViewModeSteps.window(mode)).host() != null); // after its last file: made anew
            onEdt(() -> {
                ProjectScope.of(ViewModeSteps.window(mode)).host().terminal().killAll();
                return null;
            });
            OpenProjects.getDefault().close(new Project[] {project});
            onEdt(() -> {
                ProjectWindows.closeWindow(mode);
                return null;
            });
        }
        if (bad.length() > 0) {
            throw new AssertionError(bad);
        }
        return true;
    }

    /** The branch is shown; a click on it opens the dialog to switch, which is closed again. */
    private static String branch(JFrame window, String name) throws Exception {
        activate(window);
        String text = waitForValue(() -> onEdt(() -> {
            Component c = ToastSteps.named(window, "status.branch");
            return c instanceof JLabel && c.isShowing() ? ((JLabel) c).getText() : "(none)";
        }), t -> !t.startsWith("("));
        if (text.startsWith("(")) {
            return name + " window: branch " + text + "; ";
        }
        Set<Window> before = onEdt(E2EDialogs::showing);
        int x = onEdt(() -> {
            Component c = ToastSteps.named(window, "status.branch");
            c.dispatchEvent(new MouseEvent(c, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, 5, 5, 1, false, MouseEvent.BUTTON1));
            return c.getX(); // in the status bar
        });
        String title = waitForValue(() -> onEdt(() -> {
            StringBuilder out = new StringBuilder();
            for (Window w : E2EDialogs.showing()) {
                if (!before.contains(w) && String.valueOf(((java.awt.Dialog) w).getTitle()).contains("Branch")) {
                    out.append(w.getOwner() == window ? "" : "not over its window: ").append(((java.awt.Dialog) w).getTitle());
                }
            }
            return out.toString();
        }), t -> !t.isEmpty());
        onEdt(() -> E2EDialogs.closeNew(before));
        waitFor(() -> E2EDialogs.showing().equals(before));
        return (title.isEmpty() || title.startsWith("not") ? name + " window: dialog [" + title + "]; " : "")
                + (x > 20 ? name + " window: branch at " + x + "; " : "");
    }

    /** The item in the menu of the window's project opens a terminal there, and none in the main window. */
    private static String terminal(JFrame window, String text) throws Exception {
        activate(window);
        TerminalPanel own = onEdt(() -> ProjectScope.of(window).host().terminal());
        TerminalPanel mains = onEdt(() -> ((io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalWindow)
                WindowManager.getDefault().findTopComponent(io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalWindow.ID)).panel);
        int before = own.sessions().size();
        int mainBefore = mains.sessions().size();
        waitFor(() -> find(window.getContentPane(), NodeTree.class) != null
                && find(window.getContentPane(), NodeTree.class).getExplorerManager().getRootContext().getChildren().getNodesCount() > 0);
        String pressed = onEdt(() -> {
            NodeTree tree = find(window.getContentPane(), NodeTree.class);
            tree.select(tree.getExplorerManager().getRootContext().getChildren().getNodes()[0]);
            JPopupMenu menu = tree.contextMenu();
            menu.show(tree, 20, 20);
            for (Component c : menu.getComponents()) {
                if (c instanceof JMenuItem && text.equals(((JMenuItem) c).getText())) {
                    ((JMenuItem) c).doClick();
                    menu.setVisible(false);
                    return c.isEnabled() ? "" : "disabled";
                }
            }
            menu.setVisible(false);
            return "not in the menu";
        });
        boolean opened = pressed.isEmpty() && waitFor(() -> own.sessions().size() == before + 1);
        TopComponent netbeans = onEdt(() -> WindowManager.getDefault().findTopComponent("TerminalContainerTopComponent"));
        boolean elsewhere = onEdt(() -> netbeans != null && netbeans.isOpened()) || mains.sessions().size() != mainBefore;
        return opened && !elsewhere ? "" : text + ": " + pressed + " in the window " + opened + ", in the main window " + elsewhere + "; ";
    }

    /** A double click on a change opens its diff once, in this window; "Open File" there, too. The main window stays behind. */
    private static String changes(JFrame window, JFrame main, String mode, File project) throws Exception {
        File file = new File(project, "e2e-changed.txt");
        java.nio.file.Files.writeString(file.toPath(), "new\n");
        FileUtil.refreshFor(file);
        List<String> activated = new java.util.concurrent.CopyOnWriteArrayList<>();
        String[] phase = {"double click"};
        java.awt.event.AWTEventListener listener = e -> {
            if (e.getID() == java.awt.event.WindowEvent.WINDOW_ACTIVATED && e.getSource() == main) {
                activated.add("main window in front after " + phase[0] + ", before: " + ((java.awt.event.WindowEvent) e).getOppositeWindow());
            }
        };
        try {
            activate(main); // its editor area is the one used last
            activate(window);
            onEdt(() -> {
                ProjectScope.of(window).host().show("scm");
                return null;
            });
            if (!waitFor(() -> changeRow(window, file) != null)) {
                return "changes: the new file is not shown; ";
            }
            List<TopComponent> before = onEdt(() -> List.of(TopComponent.getRegistry().getOpened().toArray(new TopComponent[0])));
            java.awt.Toolkit.getDefaultToolkit().addAWTEventListener(listener, java.awt.AWTEvent.WINDOW_EVENT_MASK);
            onEdt(() -> {
                javax.swing.JTree tree = changeTree(window, file);
                java.awt.Rectangle row = changeRow(window, file);
                for (int count = 1; count <= 2; count++) {
                    tree.dispatchEvent(new MouseEvent(tree, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0,
                            row.x + 5, row.y + 5, count, false, MouseEvent.BUTTON1));
                }
                return null;
            });
            waitFor(() -> !opened(before).isEmpty());
            Thread.sleep(2000); // a second one
            String diff = onEdt(() -> opened(before));
            snapshot(window, "changes-project.png");
            onEdt(() -> {
                phase[0] = "Open File";
                io.github.chris2011.netbeans.plugins.vscodelook.scm.ScmOpen.openFile(file);
                return null;
            });
            waitFor(() -> !opened(before).equals(diff));
            Thread.sleep(1000);
            String both = onEdt(() -> opened(before));
            String wanted = "e2e-changed.txt (Working Tree)@" + mode;
            return gitInTheTerminal(window, file) + button(window, file, "Stage Changes", "staged") + button(window, file, "Unstage Changes", "unstaged")
                    + (diff.equals(wanted) ? "" : "double click opened [" + diff + "]; ")
                    + (both.equals(wanted + ", e2e-changed.txt@" + mode) ? "" : "with Open File [" + both + "]; ")
                    + (activated.isEmpty() ? "" : activated + "; ");
        } finally {
            java.awt.Toolkit.getDefaultToolkit().removeAWTEventListener(listener);
            onEdt(() -> {
                for (TopComponent tc : TopComponent.getRegistry().getOpened()) {
                    if (String.valueOf(tc.getDisplayName()).startsWith(file.getName())) {
                        tc.close();
                    }
                }
                return null;
            });
            java.nio.file.Files.deleteIfExists(file.toPath());
            FileUtil.refreshFor(file.getParentFile());
        }
    }

    /** What Git does in the terminal of the project window is shown in the Source Control of that window. */
    private static String gitInTheTerminal(JFrame window, File file) throws Exception {
        TerminalPanel panel = onEdt(() -> ProjectScope.of(window).host().terminal());
        if (onEdt(() -> panel.sessions().isEmpty())) {
            return "no terminal for git; ";
        }
        for (String[] c : new String[][] {{"git add " + file.getName(), "Staged Changes"}, {"git reset", "Changes"}}) {
            onEdt(() -> {
                panel.sessions().get(0).send(c[0] + (File.separatorChar == '\\' ? "\r" : "\n"));
                return null;
            });
            if (!waitFor(() -> {
                java.awt.Rectangle row = changeRow(window, file);
                return row != null && changeTree(window, file).getPathForLocation(row.x + 5, row.y + 5).getPathComponent(1)
                        .toString().startsWith(c[1]);
            })) {
                return c[0] + " in the terminal is not noticed; ";
            }
        }
        return "";
    }

    /** The button at the right of the file's row does what its tool tip says; a picture with the mouse over it. */
    private static String button(JFrame window, File file, String text, String name) throws Exception {
        Point at = onEdt(() -> {
            javax.swing.JTree tree = changeTree(window, file);
            java.awt.Rectangle row = changeRow(window, file);
            for (int x = 0; x < tree.getWidth(); x++) {
                MouseEvent over = new MouseEvent(tree, MouseEvent.MOUSE_MOVED, System.currentTimeMillis(), 0, x + 5, row.y + 5, 0, false);
                if (text.equals(tree.getToolTipText(over))) {
                    tree.dispatchEvent(over);
                    return over.getPoint();
                }
            }
            return null;
        });
        if (at == null) {
            return text + ": no button; ";
        }
        snapshot(window, "changes-" + name + ".png");
        onEdt(() -> {
            javax.swing.JTree tree = changeTree(window, file);
            tree.dispatchEvent(new MouseEvent(tree, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, at.x, at.y, 1, false,
                    MouseEvent.BUTTON1));
            return null;
        });
        String then = "staged".equals(name) ? "Staged Changes" : "Changes";
        boolean done = waitFor(() -> {
            java.awt.Rectangle row = changeRow(window, file);
            return row != null && changeTree(window, file).getPathForLocation(row.x + 5, row.y + 5).getPathComponent(1).toString().startsWith(then);
        });
        return done ? "" : text + ": not done; ";
    }

    /** Tabs with files opened since, as "name@mode". */
    private static String opened(List<TopComponent> before) {
        return TopComponent.getRegistry().getOpened().stream()
                .filter(tc -> !before.contains(tc) && String.valueOf(tc.getDisplayName()).startsWith("e2e-"))
                .map(tc -> tc.getDisplayName() + "@" + WindowManager.getDefault().findMode(tc).getName())
                .sorted().collect(java.util.stream.Collectors.joining(", "));
    }

    private static java.awt.Rectangle changeRow(Container in, File file) {
        javax.swing.JTree tree = changeTree(in, file);
        for (int i = 0; tree != null && i < tree.getRowCount(); i++) {
            if (isChange(tree.getPathForRow(i).getLastPathComponent(), file)) {
                return tree.getRowBounds(i);
            }
        }
        return null;
    }

    private static javax.swing.JTree changeTree(Container in, File file) {
        for (Component c : in.getComponents()) {
            if (c instanceof javax.swing.JTree && c.isShowing()) {
                javax.swing.JTree tree = (javax.swing.JTree) c;
                for (int i = 0; i < tree.getRowCount(); i++) {
                    if (isChange(tree.getPathForRow(i).getLastPathComponent(), file)) {
                        return tree;
                    }
                }
            }
            javax.swing.JTree found = c instanceof Container ? changeTree((Container) c, file) : null;
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static boolean isChange(Object node, File file) {
        Object o = node instanceof javax.swing.tree.DefaultMutableTreeNode ? ((javax.swing.tree.DefaultMutableTreeNode) node).getUserObject() : null;
        return o instanceof GitChanges.Entry && ((GitChanges.Entry) o).path.endsWith(file.getName());
    }

    /** The mouse can drag the edge of the side bar where the edge is seen: from the side bar's card to the editors'. */
    private static String sash(JFrame window) {
        Container content = window.getContentPane();
        int y = content.getHeight() / 2;
        int from = -1;
        int to = -1;
        Component sash = null;
        for (int x = 0; x < content.getWidth() / 2; x++) {
            Component c = SwingUtilities.getDeepestComponentAt(content, x, y);
            if (c != null && c.getCursor().getType() == Cursor.E_RESIZE_CURSOR) {
                from = from < 0 ? x : from;
                to = x;
                sash = c;
            }
        }
        if (sash == null) {
            return "no edge to drag; ";
        }
        for (Component c : sash.getParent().getComponents()) {
            Point right = SwingUtilities.convertPoint(c, c.getWidth(), 0, content);
            if (c != sash && right.x != from) {
                return "edge to drag at " + from + " to " + to + ", side bar ends at " + right.x + "; ";
            }
        }
        return "";
    }

    private static JLabel lineEnding(Container in) {
        for (Component c : in.getComponents()) {
            if (c instanceof JLabel && c.isShowing() && String.valueOf(((JLabel) c).getText()).matches(".*\\((LF|CRLF)\\)")) {
                return (JLabel) c;
            }
            JLabel l = c instanceof Container ? lineEnding((Container) c) : null;
            if (l != null) {
                return l;
            }
        }
        return null;
    }

    private static void activate(JFrame window) throws Exception {
        onEdt(() -> {
            window.toFront();
            window.requestFocus();
            return null;
        });
        waitFor(window::isActive);
    }

    /** A repository with one commit, unless there is one. */
    private static void repository(File dir) throws Exception {
        if (new File(dir, ".git").exists()) {
            return;
        }
        GitClient client = GitRepository.getInstance(dir).createClient();
        try {
            client.init(new ProgressMonitor.DefaultProgressMonitor());
        } finally {
            client.release();
        }
        GitChanges.stage(dir, List.of(new File(dir, "pom.xml")));
        GitChanges.commit(GitChanges.read(dir), "e2e", false);
        FileUtil.refreshFor(dir);
    }
}
