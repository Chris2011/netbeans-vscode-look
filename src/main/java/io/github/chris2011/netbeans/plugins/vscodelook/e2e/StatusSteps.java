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
            for (String item : new String[] {"Open in Terminal", "Open in Integrated Terminal"}) {
                bad.append(terminal(window, item));
            }
            Thread.sleep(1000);
            snapshot(window, "status-project.png");
        } finally {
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
