package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.project.OpenProjectAction;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectWindows;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.WorkspaceColors;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.WindowEvent;
import java.io.File;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.Action;
import javax.swing.RootPaneContainer;
import javax.swing.SwingUtilities;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ui.OpenProjects;
import org.openide.cookies.OpenCookie;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.windows.Mode;
import org.openide.windows.TopComponent;
import org.openide.windows.WindowManager;

/** A project window stays, with its color, whatever happens to its files. */
final class WindowStaysSteps extends E2ESupport {

    private static final String COLOR = "#A32A2A";

    private File dir;
    private String mode;

    private Window window() {
        return ProjectScope.windows().entrySet().stream().filter(e -> e.getValue() != ProjectScope.MAIN)
                .map(java.util.Map.Entry::getKey).findFirst().orElse(null);
    }

    private static String color(Window w) {
        return w == null ? "no window" : w.isShowing() + " " + WorkspaceColors.of(((RootPaneContainer) w).getRootPane());
    }

    private Mode mode() {
        return WindowManager.getDefault().findMode(mode);
    }

    private TopComponent file() {
        for (TopComponent tc : WindowManager.getDefault().getOpenedTopComponents(mode())) {
            if (tc.getLookup().lookup(DataObject.class) != null) {
                return tc;
            }
        }
        return null;
    }

    private void open(String... names) throws Exception {
        for (String name : names) {
            onEdt(() -> {
                DataObject.find(FileUtil.toFileObject(new File(dir, name))).getLookup().lookup(OpenCookie.class).open();
                return null;
            });
        }
        if (!waitFor(() -> WindowManager.getDefault().getOpenedTopComponents(mode()).length == names.length && file() != null)) {
            throw new AssertionError("files open: " + onEdt(() -> ProjectWindows.modeReport(mode)));
        }
    }

    private static void closeAll() {
        FileUtil.getConfigObject("Actions/Window/org-netbeans-core-windows-actions-CloseAllDocumentsAction.instance", Action.class)
                .actionPerformed(new ActionEvent(WindowStaysSteps.class, 0, ""));
    }

    public Boolean stays() throws Exception {
        dir = new File(System.getProperty(E2EScenario.PROP + ".projects").split(";")[0]);
        Project a = OpenProjectAction.findProject(dir);
        java.nio.file.Files.writeString(new File(dir, "second.txt").toPath(), "second\n");
        FileUtil.refreshFor(dir);
        OpenProjects.getDefault().close(new Project[] {a});
        onEdt(() -> {
            ProjectWindows.open(a);
            return null;
        });
        waitFor(() -> ProjectWindows.windowNameOfProject(dir) != null);
        mode = ProjectWindows.windowNameOfProject(dir);
        waitFor(() -> window() != null && ProjectScope.of(window()).projects().length == 1);
        Window first = onEdt(this::window);
        String before = onEdt(() -> color(first));
        onEdt(() -> {
            WorkspaceColors.choose(ProjectScope.of(first), COLOR);
            return null;
        });
        String colored = waitForValue(() -> onEdt(() -> color(first)), c -> c.startsWith("true java") && !c.equals(before));
        AtomicInteger hidden = new AtomicInteger();
        first.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentHidden(ComponentEvent e) {
                hidden.incrementAndGet();
            }
        });
        StringBuilder bad = new StringBuilder();
        // one after the other, as with their X
        open("pom.xml", "second.txt");
        for (int i = 0; i < 2; i++) {
            onEdt(() -> file().close());
            Thread.sleep(300);
        }
        check(bad, "closed one by one", first, colored, hidden);
        // all at once, from the command; once more with none open
        open("pom.xml", "second.txt");
        for (String what : new String[] {"Close All Documents", "again, without a file"}) {
            onEdt(() -> {
                closeAll();
                return null;
            });
            check(bad, what, first, colored, hidden);
        }
        // Dock Window, as dragging it, takes the last tab to the main window without telling: NetBeans makes the window anew
        open("pom.xml");
        moveOut(bad, onEdt(this::file), colored);
        TopComponent diff = onEdt(() -> { // not a file
            TopComponent t = new TopComponent();
            t.setName("E2E diff");
            mode().dockInto(t);
            t.open();
            return t;
        });
        waitFor(() -> ProjectWindows.layoutReport(mode).startsWith("files"));
        moveOut(bad, diff, colored);
        // its own X closes it
        onEdt(() -> {
            Window w = window();
            w.dispatchEvent(new WindowEvent(w, WindowEvent.WINDOW_CLOSING));
            return null;
        });
        if (!waitFor(() -> window() == null && mode() == null)) {
            bad.append("its X does not close it | ");
        }
        onEdt(() -> {
            WorkspaceColors.choose(ProjectScope.MAIN, null);
            return null;
        });
        OpenProjects.getDefault().close(new Project[] {a});
        if (bad.length() > 0) {
            throw new AssertionError(bad.toString());
        }
        return true;
    }

    private void moveOut(StringBuilder bad, TopComponent tc, String colored) throws Exception {
        onEdt(() -> {
            tc.requestActive();
            return null;
        });
        waitFor(() -> TopComponent.getRegistry().getActivated() == tc);
        onEdt(() -> {
            FileUtil.getConfigObject("Actions/Window/org-netbeans-core-windows-actions-DockWindowAction.instance", Action.class)
                    .actionPerformed(new ActionEvent(this, 0, ""));
            return null;
        });
        if (onEdt(() -> WindowManager.getDefault().findMode(tc) == mode())) {
            bad.append(tc.getName()).append(" did not move | ");
        }
        String wanted = colored + " empty editor";
        String now = waitForValue(() -> onEdt(() -> color(window()) + " " + ProjectWindows.layoutReport(mode).split(";")[0]), wanted::equals);
        if (!now.equals(wanted)) {
            bad.append(tc.getName()).append(" moved out: ").append(now).append(" instead of ").append(wanted).append(" | ");
        }
        onEdt(() -> tc.close());
    }

    private void check(StringBuilder bad, String what, Window first, String colored, AtomicInteger hidden) throws Exception {
        waitFor(() -> file() == null && ProjectWindows.layoutReport(mode).startsWith("empty editor"));
        Thread.sleep(500);
        String now = onEdt(() -> (window() == first ? "same" : "other") + " " + color(window()) + " " + ProjectWindows.layoutReport(mode).split(";")[0]);
        if (hidden.getAndSet(0) > 0 || !now.equals("same " + colored + " empty editor")) {
            bad.append(what).append(": ").append(now).append(" instead of ").append(colored).append(" | ");
        }
    }
}
