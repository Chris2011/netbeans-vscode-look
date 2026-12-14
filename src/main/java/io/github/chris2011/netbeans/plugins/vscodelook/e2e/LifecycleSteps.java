package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Windows;
import io.github.chris2011.netbeans.plugins.vscodelook.Installer;
import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar;
import io.github.chris2011.netbeans.plugins.vscodelook.project.OpenProjectAction;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NbWindows;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar;
import io.github.chris2011.netbeans.plugins.vscodelook.theme.ThemeInstaller;
import java.io.File;
import java.util.Arrays;
import org.openide.windows.TopComponent;
import java.util.List;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ui.OpenProjects;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;

/** E2E: layer overrides, opening a project in this window, uninstall back to the original state. */
public final class LifecycleSteps extends E2ESupport {

    public Boolean layerOverride() {
        String ours = "Actions/Project/io-github-chris2011-netbeans-plugins-vscodelook-OpenProjectAction.instance";
        for (String path : new String[] {
            "Menu/File/org-netbeans-modules-project-ui-OpenProject.shadow",
            "Toolbars/File/org-netbeans-modules-project-ui-OpenProject.shadow",
            "Shortcuts/DS-O.shadow",
            "ProjectsTabActions/org-netbeans-modules-project-ui-OpenProject.shadow"}) {
            FileObject shadow = FileUtil.getConfigFile(path);
            if (shadow == null || !ours.equals(shadow.getAttribute("originalFile"))) {
                return false;
            }
        }
        String recent = "Actions/Project/io-github-chris2011-netbeans-plugins-vscodelook-OpenRecentProjectAction.instance";
        for (String path : new String[] {
            "Menu/File/org-netbeans-modules-project-ui-RecentProjects.shadow",
            "ProjectsTabActions/org-netbeans-modules-project-ui-RecentProjects.shadow"}) {
            FileObject shadow = FileUtil.getConfigFile(path);
            if (shadow == null || !recent.equals(shadow.getAttribute("originalFile"))) {
                throw new AssertionError("Open Recent Project not replaced: " + path);
            }
        }
        return true;
    }

    public Boolean openThisWindow() throws Exception {
        String dirs = System.getProperty(E2EScenario.PROP + ".projects");
        if (dirs == null) {
            return null;
        }
        String[] both = dirs.split(";");
        Project a = OpenProjectAction.findProject(new File(both[0]));
        Project b = OpenProjectAction.findProject(new File(both[1]));
        if (a == null || b == null) {
            return false;
        }
        OpenProjects projects = OpenProjects.getDefault();
        projects.open(new Project[] {a}, false);
        if (!waitFor(() -> Arrays.asList(projects.getOpenProjects()).contains(a))) {
            return false;
        }
        OpenProjectAction.prefs().put(OpenProjectAction.PREF_CHOICE, OpenProjectAction.Choice.THIS_WINDOW.name());
        try {
            OpenProjectAction.open(b, new File(both[1]));
        } finally {
            OpenProjectAction.prefs().remove(OpenProjectAction.PREF_CHOICE);
        }
        return waitFor(() -> Arrays.equals(projects.getOpenProjects(), new Project[] {b}));
    }

    public Boolean uninstallRestores() throws Exception {
        // what the user had before the first install: the saved copy, or nothing (.absent marker)
        byte[][] expected = new byte[ThemeInstaller.FILES.length][];
        for (int i = 0; i < expected.length; i++) {
            FileObject saved = FileUtil.getConfigFile("VSCodeLook/original/" + ThemeInstaller.FILES[i][0]);
            expected[i] = saved == null ? null : saved.asBytes();
        }
        java.util.List<String> replaced = NbWindows.remembered();
        new Installer().uninstalled();
        if (!waitFor(() -> ActivityBar.installed() == null)) {
            return false;
        }
        for (int i = 0; i < expected.length; i++) {
            FileObject now = FileUtil.getConfigFile(ThemeInstaller.FILES[i][0]);
            if (expected[i] == null ? now != null : now == null || !Arrays.equals(expected[i], now.asBytes())) {
                return false;
            }
        }
        if (FileUtil.getConfigFile("VSCodeLook/original") != null) { // saved copies gone; settings.json may stay
            return false;
        }
        // the NetBeans windows the side bar replaced are open again, the title is NetBeans' own again
        return waitFor(() -> replaced.stream().allMatch(id -> Windows.opened(id) != null)
                && Windows.opened(SideBar.ID) == null
                && !io.github.chris2011.netbeans.plugins.vscodelook.titlebar.WindowTitle.isHidden());
    }

    /**
     * "New Window" in the same instance: project a gets its own window (separated editor mode) with its tree, b stays
     * open, a document of a lands in a's window, closing a closes the window.
     */
    public Boolean openInProjectWindow() throws Exception {
        String dirs = System.getProperty(E2EScenario.PROP + ".projects");
        if (dirs == null) {
            return null;
        }
        String[] both = dirs.split(";");
        File dirA = new File(both[0]);
        Project a = OpenProjectAction.findProject(dirA);
        Project b = OpenProjectAction.findProject(new File(both[1]));
        OpenProjects projects = OpenProjects.getDefault();
        if (!waitFor(() -> Arrays.asList(projects.getOpenProjects()).contains(b))) {
            return false;
        }
        OpenProjectAction.prefs().put(OpenProjectAction.PREF_CHOICE, OpenProjectAction.Choice.NEW_WINDOW.name());
        try {
            onEdt(() -> {
                OpenProjectAction.open(a, dirA);
                return null;
            });
        } finally {
            OpenProjectAction.prefs().remove(OpenProjectAction.PREF_CHOICE);
        }
        boolean bothOpen = waitFor(() -> Arrays.asList(projects.getOpenProjects()).containsAll(List.of(a, b)));
        String mode = onEdt(() -> io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectWindows.windows().keySet()
                .stream().filter(m -> io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectWindows.windows().get(m)
                        .equals(org.openide.filesystems.FileUtil.normalizeFile(dirA))).findFirst().orElse(null));
        boolean window = mode != null && waitFor(() -> org.openide.windows.WindowManager.getDefault().findMode(mode) != null
                && org.openide.windows.WindowManager.getDefault().findMode(mode).getSelectedTopComponent() != null);
        // the window is a VS Code window: activity bar, burger menu, search box, explorer of the project, status bar,
        // an editor area without the project (the empty-editor tab until a file opens)
        String frame = window ? waitForValue(() -> onEdt(() ->
                io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectWindows.frameReport(mode)),
                r -> r.equals("bar=true burger=true search=true view=explorer status=true editor=EmptyEditor")) : "no window";
        // a document of a, opened from anywhere, goes into a's window
        org.openide.filesystems.FileObject pom = org.openide.filesystems.FileUtil.toFileObject(new File(dirA, "pom.xml"));
        onEdt(() -> {
            org.openide.loaders.DataObject.find(pom).getLookup().lookup(org.openide.cookies.OpenCookie.class).open();
            return null;
        });
        boolean routed = waitFor(() -> TopComponent.getRegistry().getOpened().stream()
                .filter(tc -> tc.getLookup().lookup(org.openide.loaders.DataObject.class) != null
                        && tc.getLookup().lookup(org.openide.loaders.DataObject.class).getPrimaryFile().equals(pom))
                .anyMatch(tc -> mode != null && mode.equals(org.openide.windows.WindowManager.getDefault().findMode(tc).getName())));
        // a file open: the empty-editor tab is gone, the editor area shows only files
        boolean onlyFiles = !routed || waitFor(() -> java.util.Arrays.stream(org.openide.windows.WindowManager.getDefault()
                .getOpenedTopComponents(org.openide.windows.WindowManager.getDefault().findMode(mode)))
                .noneMatch(tc -> tc.getClass().getSimpleName().equals("EmptyEditor")));
        // the Output window goes to its panel window (docked below) and back when used from the main window
        String follow = !window ? "no window" : onEdt(() -> {
            TopComponent output = org.openide.windows.WindowManager.getDefault().findTopComponent("output");
            if (output == null) {
                return "no output window";
            }
            output.open();
            return io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectWindows.followReport(mode, output);
        });
        if (!frame.equals("bar=true burger=true search=true view=explorer status=true editor=EmptyEditor")
                || !follow.equals(mode + "Panel -> output") || !onlyFiles) {
            throw new AssertionError("frame: " + frame + "; output follows: " + follow + "; only files: " + onlyFiles);
        }
        // closing the project closes its window
        projects.close(new Project[] {a});
        boolean closed = waitFor(() -> org.openide.windows.WindowManager.getDefault().findMode(mode) == null
                || org.openide.windows.WindowManager.getDefault().getOpenedTopComponents(
                        org.openide.windows.WindowManager.getDefault().findMode(mode)).length == 0);
        if (!bothOpen || !window || !routed || !closed) {
            throw new AssertionError("bothOpen=" + bothOpen + " window=" + window + " (" + mode + ") routed=" + routed
                    + " closed=" + closed);
        }
        return true;
    }
}
