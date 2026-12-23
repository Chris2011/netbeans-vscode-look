package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityTab;
import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityItem;
import io.github.chris2011.netbeans.plugins.vscodelook.common.Windows;
import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar;
import io.github.chris2011.netbeans.plugins.vscodelook.explorer.ExplorerViews;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NbWindows;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBarWindows;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.SectionDrag;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.SectionLayout;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.Sections;
import java.awt.Component;
import java.nio.file.Files;
import java.io.File;
import java.util.Arrays;
import java.util.List;
import javax.swing.SwingUtilities;
import org.netbeans.api.project.ui.OpenProjects;
import org.openide.filesystems.FileUtil;
import org.openide.windows.TopComponent;

/** E2E: side bar replacing NetBeans' explorer windows, views, sections, contributed windows. */
public final class SideBarSteps extends E2ESupport {

    public Boolean sectionsMove() throws Exception {
        SideBar.show("explorer", false);
        SideBar bar = onEdt(SideBar::get);
        if (!waitFor(() -> SideBar.isShowing("explorer"))) {
            return false;
        }
        List<String> before = onEdt(() -> bar.sectionKeys("explorer"));
        // reorder: Favorites to the top of the Explorer
        onEdt(() -> {
            SectionLayout.move("explorer.favorites", "explorer", 0);
            return null;
        });
        boolean top = onEdt(() -> bar.sectionKeys("explorer").get(0).equals("explorer.favorites"));
        // into another view, then the drop target of an activity bar icon and of the shown stack
        onEdt(() -> {
            SectionLayout.move("explorer.favorites", "scm", Integer.MAX_VALUE);
            return null;
        });
        boolean inScm = onEdt(() -> bar.sectionKeys("scm").contains("explorer.favorites")
                && !bar.sectionKeys("explorer").contains("explorer.favorites"));
        boolean targets = onEdt(() -> {
            javax.swing.JRootPane root = ((javax.swing.JFrame) org.openide.windows.WindowManager.getDefault().getMainWindow()).getRootPane();
            ActivityTab scmTab = null;
            for (java.awt.Component c : ActivityBar.installed().top.getComponents()) {
                if (c instanceof ActivityTab && "scm".equals(((ActivityTab) c).item.viewId)) {
                    scmTab = (ActivityTab) c;
                }
            }
            java.awt.Point onTab = javax.swing.SwingUtilities.convertPoint(scmTab, scmTab.getWidth() / 2, scmTab.getHeight() / 2, root);
            SectionDrag.Target t = SectionDrag.targetAt(root, onTab);
            Sections explorer = (Sections) bar.shownStack();
            java.awt.Point inView = javax.swing.SwingUtilities.convertPoint(explorer, explorer.getWidth() / 2, 2, root);
            SectionDrag.Target v = SectionDrag.targetAt(root, inView);
            return t != null && "scm".equals(t.barView) && v != null && "explorer".equals(v.stack.view) && v.index == 0;
        });
        // back home, original order
        onEdt(() -> {
            SectionLayout.move("explorer.favorites", "explorer", before.indexOf("explorer.favorites"));
            return null;
        });
        boolean back = onEdt(() -> bar.sectionKeys("explorer").equals(before));
        if (!top || !inScm || !targets || !back) {
            throw new AssertionError("top=" + top + " inScm=" + inScm + " targets=" + targets + " back=" + back + " before=" + before);
        }
        return true;
    }

    public Boolean nbWindowsReplaced() throws Exception {
        // also when one of them is opened again later (Window > Projects): it must end up in the side bar
        onEdt(() -> {
            TopComponent projects = Windows.finder.apply("projectTabLogical_tc");
            if (projects != null) {
                projects.open();
            }
            return null;
        });
        boolean closed = waitFor(() -> Arrays.stream(NbWindows.REPLACED).allMatch(id -> Windows.opened(id) == null)
                && SideBar.isShowing("explorer"));
        if (!closed) {
            throw new AssertionError("still open: " + onEdt(() -> Arrays.stream(NbWindows.REPLACED)
                    .filter(id -> Windows.opened(id) != null).collect(java.util.stream.Collectors.toList())));
        }
        return true;
    }

    public Boolean toggle() throws Exception {
        ActivityItem explorer = item("explorer");
        boolean before = onEdt(() -> SideBar.isShowing("explorer"));
        click(explorer);
        if (!waitFor(() -> SideBar.isShowing("explorer") != before)) {
            return false;
        }
        click(explorer);
        if (!waitFor(() -> SideBar.isShowing("explorer") == before)) {
            return false;
        }
        if (!before) {
            click(explorer); // leave the explorer shown for the next steps
        }
        return waitFor(() -> SideBar.isShowing("explorer"));
    }

    public Boolean sideBarAtLeft() throws Exception {
        return onEdt(() -> {
            org.openide.windows.WindowManager wm = org.openide.windows.WindowManager.getDefault();
            TopComponent bar = Windows.opened(SideBar.ID);
            if (bar == null || !SideBarWindows.MODE.equals(wm.findMode(bar).getName())) {
                throw new AssertionError("side bar mode: " + (bar == null ? "closed" : wm.findMode(bar).getName()));
            }
            java.awt.Point p = javax.swing.SwingUtilities.convertPoint(bar, 0, 0, wm.getMainWindow());
            if (p.x > ActivityBar.BAR_SIZE + 40) { // right next to the activity bar
                throw new AssertionError("side bar starts at x=" + p.x);
            }
            return true;
        });
    }

    public Boolean noLeftColumn() throws Exception {
        // a window opened later in the old left column (Navigator) must also land in the side bar column
        onEdt(() -> {
            TopComponent navigator = Windows.finder.apply("navigatorTC");
            org.openide.windows.Mode old = org.openide.windows.WindowManager.getDefault().findMode("navigator");
            if (navigator != null && old != null) {
                old.dockInto(navigator);
                navigator.open();
            }
            return null;
        });
        boolean empty = waitFor(() -> TopComponent.getRegistry().getOpened().stream().noneMatch(SideBarWindows::inLeftColumn));
        if (!empty) {
            throw new AssertionError("still in the left column: " + onEdt(() -> TopComponent.getRegistry().getOpened().stream()
                    .filter(SideBarWindows::inLeftColumn).map(TopComponent::getName)
                    .collect(java.util.stream.Collectors.toList())));
        }
        return true;
    }

    public Boolean debugInSideBar() throws Exception {
        click(item("explorer"));
        waitFor(() -> SideBar.isShowing("explorer"));
        ActivityItem debug = ActivityBar.TOP.stream().filter(i -> "debuggingView".equals(i.windowId))
                .findFirst().orElseThrow();
        click(debug);
        boolean docked = waitFor(() -> {
            TopComponent tc = Windows.opened("debuggingView");
            return tc != null && SideBarWindows.MODE.equals(
                    org.openide.windows.WindowManager.getDefault().findMode(tc).getName())
                    && !SideBar.isShowing("explorer");
        });
        if (!docked) {
            return false;
        }
        click(item("explorer"));
        return waitFor(() -> SideBar.isShowing("explorer") && Windows.opened("debuggingView") == null);
    }

    public Boolean singleView() throws Exception {
        click(item("search"));
        return waitFor(() -> SideBar.isShowing("search") && !SideBar.isShowing("explorer"));
    }

    public Boolean multipleViews() throws Exception {
        Settings.prefs().putBoolean(Settings.MULTIPLE_VIEWS, true);
        try {
            click(item("explorer"));
            return waitFor(() -> SideBar.isShowing("search") && SideBar.isShowing("explorer"));
        } finally {
            Settings.prefs().remove(Settings.MULTIPLE_VIEWS);
            click(item("search")); // hide search again: explorer stays
        }
    }

    public Boolean explorerLists() throws Exception {
        return waitFor(() -> ExplorerViews.projectsRoot(true).getChildren().getNodes(true).length
                == OpenProjects.getDefault().getOpenProjects().length);
    }

    public Boolean testResultsPanel() throws Exception {
        ActivityItem tests = ActivityBar.TOP.stream().filter(i -> "gsf-testrunner-results".equals(i.windowId))
                .findFirst().orElseThrow();
        if (onEdt(() -> Windows.finder.apply(tests.windowId)) == null) {
            return null; // test runner UI not installed
        }
        click(tests);
        boolean docked = waitFor(() -> {
            TopComponent tc = Windows.opened(tests.windowId);
            return tc != null && SideBarWindows.MODE.equals(
                    org.openide.windows.WindowManager.getDefault().findMode(tc).getName());
        });
        if (!docked) {
            return false;
        }
        click(tests);
        boolean closed = waitFor(() -> Windows.opened(tests.windowId) == null);
        click(item("explorer"));
        return closed;
    }

    public Boolean contribution() throws Exception {
        if (FileUtil.getConfigFile("Windows2/Components/OpenFilesListTopComponent.settings") == null) {
            return null; // Opened Files is not installed in this profile
        }
        ActivityItem opened = ActivityBar.items().stream()
                .filter(i -> "OpenFilesListTopComponent".equals(i.windowId)).findFirst().orElse(null);
        if (opened == null || !opened.sideBar) {
            throw new AssertionError("no Opened Files item: " + ActivityBar.items().size() + " items");
        }
        if (onEdt(() -> ActivityBar.isActive(opened))) {
            click(opened); // already shown (it may have been moved into the column at startup): toggle off first
            waitFor(() -> !ActivityBar.isActive(opened));
        }
        click(opened);
        boolean docked = waitFor(() -> {
            TopComponent tc = Windows.opened("OpenFilesListTopComponent");
            return tc != null && SideBarWindows.MODE.equals(
                    org.openide.windows.WindowManager.getDefault().findMode(tc).getName());
        });
        click(item("explorer"));
        return docked && waitFor(() -> SideBar.isShowing("explorer"));
    }

    /** The tab row's minus (minimize group) closes the side bar instead of leaving a slim strip. */
    public Boolean minimizeCloses() throws Exception {
        SideBar.show("explorer", false);
        if (!waitFor(() -> SideBar.isShowing("explorer"))) {
            return false;
        }
        onEdt(() -> {
            org.openide.windows.WindowManager.getDefault().setTopComponentMinimized(SideBar.get(), true);
            return null;
        });
        boolean closed = waitFor(() -> !SideBar.get().isOpened()
                && !org.openide.windows.WindowManager.getDefault().isTopComponentMinimized(SideBar.get()));
        SideBar.show("explorer", false);
        return closed && waitFor(() -> SideBar.isShowing("explorer"));
    }

    /** Source Control's "Changes" is a normal section: into the Explorer and back home. */
    public Boolean scmSectionMoves() throws Exception {
        SideBar.show("explorer", false);
        SideBar bar = onEdt(SideBar::get);
        if (!waitFor(() -> SideBar.isShowing("explorer"))) {
            return false;
        }
        onEdt(() -> {
            io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.SectionLayout.move("scm.changes", "explorer", 0);
            return null;
        });
        boolean inExplorer = onEdt(() -> bar.sectionKeys("explorer").get(0).equals("scm.changes")
                && !bar.sectionKeys("scm").contains("scm.changes"));
        onEdt(() -> {
            io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.SectionLayout.move("scm.changes", "scm", 1);
            return null;
        });
        boolean home = onEdt(() -> bar.sectionKeys("scm").equals(java.util.List.of("scm.repositories", "scm.changes", "scm.graph")));
        if (!inExplorer || !home) {
            throw new AssertionError("inExplorer=" + inExplorer + " home=" + home + " scm=" + onEdt(() -> bar.sectionKeys("scm")));
        }
        return true;
    }

    /** The Projects section shows how many projects are open; project nodes carry NetBeans' versioning label. */
    public Boolean projectsCount() throws Exception {
        SideBar.show("explorer", false);
        SideBar bar = onEdt(SideBar::get);
        int open = OpenProjects.getDefault().getOpenProjects().length;
        return waitFor(() -> {
            for (java.awt.Component c : bar.shownStack().getComponents()) {
                if (c instanceof io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.Section
                        && "explorer.projects".equals(((io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.Section) c).key)) {
                    String header = ((io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.Section) c).headerText();
                    return header.endsWith("PROJECTS  " + open);
                }
            }
            return false;
        });
    }

    private static javax.swing.Action shortcut(String key) {
        return FileUtil.getConfigObject("Shortcuts/" + key + ".shadow", javax.swing.Action.class);
    }

    private static Object section(String key, boolean treeToo) {
        for (java.awt.Component c : SideBar.get().shownStack().getComponents()) {
            if (c instanceof io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.Section
                    && key.equals(((io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.Section) c).key)) {
                return treeToo ? findTree(c) : c;
            }
        }
        return null;
    }

    /** Ctrl+1, 2, 3, 5: our section opens (Files and Favorites are collapsed before) with room, no NetBeans window. */
    public Boolean windowShortcuts() throws Exception {
        String[][] all = {
            {"Actions/Project/org-netbeans-modules-project-ui-physical-tab-action.instance", "explorer.files"},
            {"Actions/Window/org-netbeans-modules-favorites-View.instance", "explorer.favorites"},
            {"Actions/Project/org-netbeans-modules-project-ui-logical-tab-action.instance", "explorer.projects"},
            {"Actions/Window/org-netbeans-core-ide-ServicesTabAction.instance", "services.nodes"}};
        StringBuilder bad = new StringBuilder();
        for (String[] a : all) {
            onEdt(() -> {
                SideBar.show("search", false);
                FileUtil.getConfigObject(a[0], javax.swing.Action.class).actionPerformed(
                        new java.awt.event.ActionEvent(this, java.awt.event.ActionEvent.ACTION_PERFORMED, ""));
                return null;
            });
            String state = waitForValue(() -> onEdt(() -> {
                Component c = (Component) section(a[1], false);
                io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NodeTree t =
                        (io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NodeTree) section(a[1], true);
                int third = SideBar.get().getHeight() / 4;
                return c == null ? "no section" : t == null || !t.isShowing() ? "closed"
                        : t.getHeight() < third ? "only " + t.getHeight() + " px" : "ok";
            }), "ok"::equals);
            boolean original = onEdt(() -> Arrays.stream(NbWindows.REPLACED).anyMatch(id -> Windows.opened(id) != null));
            if (!state.equals("ok") || original) {
                bad.append(a[1]).append(": ").append(state).append(original ? ", NetBeans window open" : "").append("; ");
            }
        }
        for (String key : new String[] {"D-1", "D-2", "DS-1", "DS-2"}) { // still bound to these actions
            if (shortcut(key) == null) {
                bad.append(key).append(" has no action; ");
            }
        }
        if (bad.length() > 0) {
            throw new AssertionError(bad.toString());
        }
        return true;
    }

    /** Select in Projects / Files on a Java file: the file's node is selected in our tree. */
    public Boolean selectIn() throws Exception {
        java.io.File b = projectB();
        org.openide.filesystems.FileObject file = FileUtil.toFileObject(new java.io.File(b, "src/main/java/demo/PaletteProbe.java"));
        StringBuilder bad = new StringBuilder();
        String[][] all = {{"org-netbeans-modules-project-ui-SelectInProjects", "explorer.projects"},
            {"org-netbeans-modules-project-ui-SelectInFiles", "explorer.files"}};
        for (int round = 0; round < 2; round++) { // again after the selection was changed
            for (String[] a : all) {
                onEdt(() -> {
                    SideBar.show("search", false);
                    javax.swing.Action action = FileUtil.getConfigObject("Actions/Window/SelectDocumentNode/" + a[0] + ".instance",
                            javax.swing.Action.class);
                    javax.swing.Action onFile = ((org.openide.util.ContextAwareAction) action).createContextAwareInstance(
                            org.openide.util.lookup.Lookups.singleton(org.openide.loaders.DataObject.find(file)));
                    if (!onFile.isEnabled() || String.valueOf(onFile.getValue(javax.swing.Action.NAME)).isBlank()) {
                        throw new AssertionError(a[0] + " enabled " + onFile.isEnabled() + " name " + onFile.getValue(javax.swing.Action.NAME));
                    }
                    onFile.actionPerformed(new java.awt.event.ActionEvent(this, java.awt.event.ActionEvent.ACTION_PERFORMED, ""));
                    return null;
                });
                String selected = waitForValue(() -> onEdt(() -> {
                    io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NodeTree t =
                            (io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NodeTree) section(a[1], true);
                    org.openide.nodes.Node[] n = t == null ? new org.openide.nodes.Node[0] : t.getExplorerManager().getSelectedNodes();
                    org.openide.loaders.DataObject d = n.length == 0 ? null : n[0].getLookup().lookup(org.openide.loaders.DataObject.class);
                    return d == null ? "nothing" : d.getPrimaryFile().getNameExt();
                }), "PaletteProbe.java"::equals);
                if (!selected.equals("PaletteProbe.java")) {
                    bad.append(a[1]).append(" selected ").append(selected).append("; ");
                }
                onEdt(() -> {
                    io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NodeTree t =
                            (io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NodeTree) section(a[1], true);
                    if (t != null) {
                        t.getExplorerManager().setSelectedNodes(new org.openide.nodes.Node[0]);
                    }
                    return null;
                });
            }
        }
        if (bad.length() > 0) {
            throw new AssertionError(bad.toString());
        }
        return true;
    }

    /** A real right click below the last project: NetBeans' menu of the Projects window, with Open Project. */
    public Boolean freeAreaMenu() throws Exception {
        StringBuilder bad = new StringBuilder();
        for (String key : new String[] {"explorer.projects", "explorer.files"}) {
            onEdt(() -> {
                io.github.chris2011.netbeans.plugins.vscodelook.explorer.Reveal.section(key);
                return null;
            });
            waitFor(() -> section(key, true) != null);
            Thread.sleep(1000);
            String items = onEdt(() -> {
                javax.swing.JTree tree = find((java.awt.Container) section(key, true), javax.swing.JTree.class);
                int y = tree.getHeight() - 3;
                if (tree.getRowForLocation(5, y) >= 0) {
                    return "no free area";
                }
                for (int id : new int[] {java.awt.event.MouseEvent.MOUSE_PRESSED, java.awt.event.MouseEvent.MOUSE_RELEASED}) {
                    tree.dispatchEvent(new java.awt.event.MouseEvent(tree, id, System.currentTimeMillis(), 0, 5, y, 1,
                            true, java.awt.event.MouseEvent.BUTTON3));
                }
                StringBuilder sb = new StringBuilder();
                for (javax.swing.MenuElement e : javax.swing.MenuSelectionManager.defaultManager().getSelectedPath()) {
                    if (e instanceof javax.swing.JPopupMenu) {
                        for (Component c : ((javax.swing.JPopupMenu) e).getComponents()) {
                            sb.append(c instanceof javax.swing.JMenuItem ? ((javax.swing.JMenuItem) c).getText() + ", " : "");
                        }
                    }
                }
                javax.swing.MenuSelectionManager.defaultManager().clearSelectedPath();
                return sb.toString();
            });
            if (!items.contains("Open Project") || !items.contains("New Project")) {
                bad.append(key).append(": ").append(items).append("; ");
            }
        }
        if (bad.length() > 0) {
            throw new AssertionError(bad.toString());
        }
        return true;
    }

    /**
     * Project nodes look like those of NetBeans' own Projects and Files windows: same label behind the name (branch,
     * incoming/outgoing), same icon with its badges. Run when the project is in a repository and has changes.
     */
    public Boolean likeNetBeansWindows() throws Exception {
        StringBuilder bad = new StringBuilder();
        for (boolean logical : new boolean[] {true, false}) {
            TopComponent original = onEdt(() -> Windows.finder.apply(logical ? "projectTabLogical_tc" : "projectTab_tc"));
            if (!(original instanceof org.openide.explorer.ExplorerManager.Provider)) {
                return null;
            }
            org.openide.nodes.Node theirRoot = ((org.openide.explorer.ExplorerManager.Provider) original).getExplorerManager().getRootContext();
            org.openide.nodes.Node ourRoot = ExplorerViews.projectsRoot(logical);
            String report = waitForValue(() -> {
                org.openide.nodes.Node[] their = theirRoot.getChildren().getNodes(true);
                org.openide.nodes.Node[] our = ourRoot.getChildren().getNodes(true);
                if (their.length != 1 || our.length != 1) {
                    return their.length + " / " + our.length + " nodes";
                }
                String a = their[0].getHtmlDisplayName();
                String b = our[0].getHtmlDisplayName();
                if (b == null || !b.contains("[") || !String.valueOf(a).equals(b)) {
                    return "names: " + a + " / " + b;
                }
                java.awt.Image ti = their[0].getIcon(java.beans.BeanInfo.ICON_COLOR_16x16);
                java.awt.Image oi = our[0].getIcon(java.beans.BeanInfo.ICON_COLOR_16x16);
                if (samePixels(ti, oi)) {
                    return "same " + b;
                }
                for (int i = 0; i < 2; i++) { // to look at
                    java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(20, 20, java.awt.image.BufferedImage.TYPE_INT_ARGB);
                    img.createGraphics().drawImage(new javax.swing.ImageIcon(i == 0 ? ti : oi).getImage(), 0, 0, null);
                    javax.imageio.ImageIO.write(img, "png", new File(new File(System.getProperty(E2EScenario.PROP)).getParentFile(),
                            (logical ? "projects" : "files") + "-icon-" + (i == 0 ? "netbeans" : "ours") + ".png"));
                }
                return "icons differ";
            }, r -> r.startsWith("same "));
            if (!report.startsWith("same ")) {
                bad.append(logical ? "Projects: " : "Files: ").append(report).append("; ");
            }
        }
        if (bad.length() > 0) {
            throw new AssertionError(bad.toString());
        }
        return true;
    }

    private static boolean samePixels(java.awt.Image a, java.awt.Image b) {
        java.awt.image.BufferedImage[] img = new java.awt.image.BufferedImage[2];
        for (int i = 0; i < 2; i++) {
            img[i] = new java.awt.image.BufferedImage(20, 20, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            img[i].createGraphics().drawImage(new javax.swing.ImageIcon(i == 0 ? a : b).getImage(), 0, 0, null);
        }
        for (int i = 0; i < 400; i++) { // a badge painted at another time differs by a shade at its edge; a missing one by much more
            for (int shift = 0; shift < 32; shift += 8) {
                if (Math.abs((img[0].getRGB(i % 20, i / 20) >> shift & 0xFF) - (img[1].getRGB(i % 20, i / 20) >> shift & 0xFF)) > 24) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Right click on a project in the explorer without the focus there first: Rename, Move and Copy are enabled
     * (the tree is the context of its menu, not the side bar's activated nodes, which follow the focus later).
     */
    public Boolean projectActionsEnabled() throws Exception {
        SideBar.show("explorer", false);
        String report = waitForValue(() -> onEdt(() -> {
            io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NodeTree tree = findTree(SideBar.viewFor("explorer"));
            if (tree == null) {
                return "no tree";
            }
            org.openide.nodes.Node[] projects = tree.getExplorerManager().getRootContext().getChildren().getNodes(true);
            if (projects.length == 0) {
                return "no project";
            }
            tree.getExplorerManager().setSelectedNodes(new org.openide.nodes.Node[] {projects[0]});
            StringBuilder sb = new StringBuilder();
            for (java.awt.Component c : tree.contextMenu().getComponents()) {
                if (c instanceof javax.swing.JMenuItem) {
                    String t = ((javax.swing.JMenuItem) c).getText();
                    if (t != null && (t.startsWith("Rename") || t.startsWith("Move") || t.startsWith("Copy"))) {
                        sb.append(t).append('=').append(c.isEnabled()).append(' ');
                    }
                }
            }
            return sb.toString().trim();
        }), r -> r.contains("Rename") && r.contains("Move") && r.contains("Copy") && !r.contains("=false"));
        if (!(report.contains("Rename") && report.contains("Move") && report.contains("Copy") && !report.contains("=false"))) {
            throw new AssertionError("project menu: " + report);
        }
        return true;
    }

    /**
     * Every item that is enabled in the menu of NetBeans' own Projects window is enabled in ours, for a Maven and a
     * Gradle project; the full comparison is in project-menus.txt.
     */
    public Boolean menusLikeNetBeans() throws Exception {
        File gradle = new File(projectB().getParentFile(), "g");
        gradle.mkdirs();
        java.nio.file.Files.writeString(new File(gradle, "settings.gradle").toPath(), "rootProject.name = 'g'\n");
        java.nio.file.Files.writeString(new File(gradle, "build.gradle").toPath(), "plugins { id 'java' }\n");
        org.openide.filesystems.FileUtil.refreshFor(gradle);
        org.netbeans.api.project.Project g = io.github.chris2011.netbeans.plugins.vscodelook.project.OpenProjectAction.findProject(gradle);
        OpenProjects.getDefault().open(new org.netbeans.api.project.Project[] {g}, false);
        SideBar.show("explorer", false);
        org.openide.explorer.ExplorerManager original = ((org.openide.explorer.ExplorerManager.Provider)
                Windows.finder.apply("projectTabLogical_tc")).getExplorerManager();
        StringBuilder all = new StringBuilder();
        try {
            waitFor(() -> original.getRootContext().getChildren().getNodes(true).length
                    == OpenProjects.getDefault().getOpenProjects().length);
            Thread.sleep(5000); // project actions ask the project in the background
            String missing = waitForValue(() -> onEdt(() -> {
                all.setLength(0);
                StringBuilder bad = new StringBuilder();
                io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NodeTree tree = findTree(SideBar.viewFor("explorer"));
                org.openide.nodes.Node[] own = tree.getExplorerManager().getRootContext().getChildren().getNodes(true);
                for (org.openide.nodes.Node n : original.getRootContext().getChildren().getNodes(true)) {
                    org.netbeans.api.project.Project p = n.getLookup().lookup(org.netbeans.api.project.Project.class);
                    org.openide.nodes.Node o = Arrays.stream(own)
                            .filter(x -> p.equals(x.getLookup().lookup(org.netbeans.api.project.Project.class))).findFirst().orElseThrow();
                    original.setSelectedNodes(new org.openide.nodes.Node[] {n});
                    tree.getExplorerManager().setSelectedNodes(new org.openide.nodes.Node[] {o});
                    java.util.Map<String, Boolean> theirs = items(org.openide.util.Utilities.actionsToPopup(n.getActions(false),
                            Windows.finder.apply("projectTabLogical_tc").getLookup()));
                    java.util.Map<String, Boolean> ours = items(tree.contextMenu());
                    all.append("== ").append(n.getDisplayName()).append("  (NetBeans / VS Code Look)\n");
                    theirs.forEach((text, enabled) -> {
                        all.append(text).append(": ").append(enabled).append(" / ").append(ours.get(text)).append('\n');
                        if (enabled && !Boolean.TRUE.equals(ours.get(text)) || "Find...".equals(text) && !ours.get(text)) {
                            bad.append(p.getProjectDirectory().getNameExt()).append(": ").append(text).append("; ");
                        }
                    });
                }
                return bad.toString();
            }), String::isEmpty);
            java.nio.file.Files.writeString(new File(new File(System.getProperty(E2EScenario.PROP)).getParentFile(),
                    "project-menus.txt").toPath(), all);
            if (!missing.isEmpty()) {
                throw new AssertionError("disabled: " + missing);
            }
            return true;
        } finally {
            OpenProjects.getDefault().close(new org.netbeans.api.project.Project[] {g});
        }
    }

    /**
     * Every project in a repository shows its branch, at once and after NetBeans' label cache forgot it (20 s): a
     * repository without commits, projects in folders of it, a repository inside it; then a checkout.
     */
    public Boolean branchesShown() throws Exception {
        File outer = new File(projectB().getParentFile().getParentFile(), "collection");
        String[][] repos = {{"", "feature/all"}, {"ide/inner", "develop"}};
        String[][] projects = {{"", "feature/all"}, {"ide/part", "feature/all"}, {"web/part2", "feature/all"}, {"ide/inner", "develop"}};
        for (String[] p : projects) {
            File dir = new File(outer, p[0]);
            dir.mkdirs();
            Files.writeString(new File(dir, "pom.xml").toPath(), "<project xmlns=\"http://maven.apache.org/POM/4.0.0\">"
                    + "<modelVersion>4.0.0</modelVersion><groupId>e2e</groupId><artifactId>r" + p[0].replace('/', '-')
                    + "</artifactId><version>1</version><packaging>pom</packaging></project>");
        }
        for (String[] r : repos) {
            File git = new File(new File(outer, r[0]), ".git");
            for (String d : new String[] {"refs/heads", "objects/info", "objects/pack"}) {
                new File(git, d).mkdirs();
            }
            Files.writeString(new File(git, "config").toPath(), "[core]\n\trepositoryformatversion = 0\n\tbare = false\n");
            Files.writeString(new File(git, "HEAD").toPath(), "ref: refs/heads/" + r[1] + "\n");
        }
        FileUtil.refreshFor(outer);
        java.util.Map<org.netbeans.api.project.Project, String> expected = new java.util.LinkedHashMap<>();
        for (String[] p : projects) {
            expected.put(io.github.chris2011.netbeans.plugins.vscodelook.project.OpenProjectAction.findProject(new File(outer, p[0])), p[1]);
        }
        OpenProjects.getDefault().open(expected.keySet().toArray(new org.netbeans.api.project.Project[0]), false);
        SideBar.show("explorer", false);
        try {
            String missing = waitForValue(() -> withoutBranch(expected), String::isEmpty);
            for (int i = 0; i < 25 && missing.isEmpty(); i++) { // each reading asks the decorators again
                Thread.sleep(1000);
                missing = withoutBranch(expected);
            }
            if (!missing.isEmpty()) {
                throw new AssertionError("no branch: " + missing);
            }
            File head = new File(outer, "ide/inner/.git/HEAD");
            Files.writeString(head.toPath(), "ref: refs/heads/other\n");
            FileUtil.refreshFor(head); // as NetBeans does when its window is activated
            expected.replaceAll((p, b) -> "develop".equals(b) ? "other" : b);
            missing = waitForValue(() -> withoutBranch(expected), String::isEmpty);
            if (!missing.isEmpty()) {
                throw new AssertionError("after the checkout: " + missing);
            }
            // Sort By: Last Touched: the project with the newest file first
            File newest = new File(outer, "web/part2/notes.txt");
            Files.writeString(newest.toPath(), "x");
            newest.setLastModified(System.currentTimeMillis() + 60_000);
            io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings.prefs().put(
                    io.github.chris2011.netbeans.plugins.vscodelook.explorer.ExplorerHeaderActions.SORT, "touched");
            String first = waitForValue(() -> onEdt(() -> findTree(SideBar.viewFor("explorer")).getExplorerManager()
                    .getRootContext().getChildren().getNodes(false)[0].getDisplayName()), n -> n.contains("rweb-part2"));
            io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings.prefs().remove(
                    io.github.chris2011.netbeans.plugins.vscodelook.explorer.ExplorerHeaderActions.SORT);
            if (!first.contains("rweb-part2")) {
                throw new AssertionError("last touched first: " + first);
            }
            return true;
        } finally {
            OpenProjects.getDefault().close(expected.keySet().toArray(new org.netbeans.api.project.Project[0]));
        }
    }

    private static String withoutBranch(java.util.Map<org.netbeans.api.project.Project, String> expected) throws Exception {
        return onEdt(() -> {
            java.util.Map<org.netbeans.api.project.Project, String> names = new java.util.HashMap<>();
            for (org.openide.nodes.Node n : findTree(SideBar.viewFor("explorer")).getExplorerManager().getRootContext()
                    .getChildren().getNodes(false)) {
                names.put(n.getLookup().lookup(org.netbeans.api.project.Project.class), n.getHtmlDisplayName());
            }
            StringBuilder bad = new StringBuilder();
            expected.forEach((p, branch) -> {
                if (!String.valueOf(names.get(p)).contains("[" + branch)) {
                    bad.append(p.getProjectDirectory().getNameExt()).append(": ").append(names.get(p)).append("; ");
                }
            });
            return bad.toString();
        });
    }

    private static java.util.Map<String, Boolean> items(javax.swing.JPopupMenu menu) {
        java.util.Map<String, Boolean> m = new java.util.LinkedHashMap<>();
        for (java.awt.Component c : menu.getComponents()) {
            if (c instanceof javax.swing.JMenuItem && ((javax.swing.JMenuItem) c).getText() != null) {
                m.put(((javax.swing.JMenuItem) c).getText(), c.isEnabled());
            }
        }
        return m;
    }

    /** Favorites lists what NetBeans' Favorites window has: at least the home folder. */
    public Boolean favoritesShown() throws Exception {
        SideBar.show("explorer", false);
        onEdt(() -> {
            SectionLayout.open(io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope.MAIN, "explorer.favorites");
            return null;
        });
        String names = waitForValue(() -> onEdt(() -> {
            StringBuilder sb = new StringBuilder();
            java.awt.Component section = SectionLayout.open(
                    io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope.MAIN, "explorer.favorites");
            io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NodeTree tree = findTree(section);
            if (tree != null) {
                for (org.openide.nodes.Node n : tree.getExplorerManager().getRootContext().getChildren().getNodes(true)) {
                    sb.append(n.getDisplayName()).append("; ");
                }
            }
            return sb.toString();
        }), s -> !s.isEmpty() && !s.contains("wait"));
        if (names.isEmpty()) {
            throw new AssertionError("Favorites is empty");
        }
        return true;
    }

    /** Find in Projects (Ctrl+Shift+F): our Search view, with NetBeans' scopes to choose. */
    public Boolean findInProjects() throws Exception {
        String shortcut = String.valueOf(FileUtil.getConfigFile("Shortcuts/DS-F.shadow").getAttribute("originalFile"));
        onEdt(() -> {
            SideBar.show("explorer", false);
            Object a = FileUtil.getConfigObject("Actions/Edit/io-github-chris2011-netbeans-plugins-vscodelook-FindInProjects.instance",
                    Object.class);
            ((java.awt.event.ActionListener) a).actionPerformed(new java.awt.event.ActionEvent(this, 0, "find"));
            return null;
        });
        boolean shown = waitFor(() -> SideBar.isShowing("search"));
        io.github.chris2011.netbeans.plugins.vscodelook.search.SearchView view = onEdt(() -> find(SideBar.get(),
                io.github.chris2011.netbeans.plugins.vscodelook.search.SearchView.class));
        // the scopes by name; Browse... would open NetBeans' folder chooser
        String scopes = onEdt(() -> {
            java.util.List<String> names = new java.util.ArrayList<>();
            for (int i = 0; i < view.scopeBox.getItemCount(); i++) {
                names.add(String.valueOf(view.scopeBox.getItemAt(i)));
            }
            String open = view.scopeId();
            for (int i = 0; i < names.size(); i++) {
                if (names.get(i).toLowerCase(java.util.Locale.ROOT).contains("main project")) {
                    view.scopeBox.setSelectedIndex(i);
                }
            }
            view.query.setText("artifactId");
            view.search();
            return open + " " + names;
        });
        String current = waitForValue(() -> onEdt(() -> view.scopeId() + " " + view.root.getChildCount()),
                s -> s.matches("main project [1-9].*"));
        onEdt(() -> {
            for (int i = 0; i < view.scopeBox.getItemCount(); i++) {
                if (String.valueOf(view.scopeBox.getItemAt(i)).toLowerCase(java.util.Locale.ROOT).contains("open projects")) {
                    view.scopeBox.setSelectedIndex(i);
                }
            }
            return null;
        });
        SideBar.show("explorer", false);
        if (!shortcut.contains("FindInProjects") || !shown || !scopes.startsWith("open projects ")
                || !current.matches("main project [1-9].*")) {
            throw new AssertionError("Ctrl+Shift+F " + shortcut + ", search shown " + shown + ", first scope and all " + scopes
                    + ", main project: " + current);
        }
        return true;
    }

    /** "Find..." on the project: our Search view, limited to the project. */
    public Boolean findInProject() throws Exception {
        SideBar.searchFor("artifactId");
        SideBar.show("explorer", false);
        onEdt(() -> {
            io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NodeTree tree = findTree(SideBar.viewFor("explorer"));
            tree.getExplorerManager().setSelectedNodes(new org.openide.nodes.Node[] {
                tree.getExplorerManager().getRootContext().getChildren().getNodes(true)[0]});
            for (java.awt.Component c : tree.contextMenu().getComponents()) {
                if (c instanceof javax.swing.JMenuItem && "Find...".equals(((javax.swing.JMenuItem) c).getText())) {
                    ((javax.swing.JMenuItem) c).doClick();
                }
            }
            return null;
        });
        boolean shown = waitFor(() -> SideBar.isShowing("search"));
        io.github.chris2011.netbeans.plugins.vscodelook.search.SearchView view = onEdt(() -> find(SideBar.get(),
                io.github.chris2011.netbeans.plugins.vscodelook.search.SearchView.class));
        String state = waitForValue(() -> onEdt(() -> view.scope() + " " + view.root.getChildCount()), s -> s.matches("\\./\\S+ [1-9].*"));
        onEdt(() -> {
            view.searchIn("");
            return null;
        });
        SideBar.show("explorer", false);
        if (!shown || !state.matches("\\./\\S+ [1-9].*")) {
            throw new AssertionError("search shown " + shown + ", scope and results: " + state);
        }
        return true;
    }

    private static io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NodeTree findTree(java.awt.Component c) {
        if (c instanceof io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NodeTree) {
            return (io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NodeTree) c;
        }
        if (c instanceof java.awt.Container) {
            for (java.awt.Component child : ((java.awt.Container) c).getComponents()) {
                io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NodeTree t = findTree(child);
                if (t != null) {
                    return t;
                }
            }
        }
        return null;
    }

    /** Right click beside the icons, too: the event comes from the window, as with a mouse. */
    private static boolean menuBesideIcons() throws Exception {
        return onEdt(() -> {
            ActivityBar bar = ActivityBar.installed();
            java.awt.Window w = javax.swing.SwingUtilities.getWindowAncestor(bar);
            java.awt.Point p = javax.swing.SwingUtilities.convertPoint(bar, bar.getWidth() / 2, bar.top.getHeight() + 30, w);
            java.awt.Point at = w.getLocationOnScreen();
            w.dispatchEvent(new java.awt.event.MouseEvent(w, java.awt.event.MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(), 0,
                    p.x, p.y, at.x + p.x, at.y + p.y, 1, true, java.awt.event.MouseEvent.BUTTON3));
            boolean open = Arrays.stream(javax.swing.MenuSelectionManager.defaultManager().getSelectedPath())
                    .anyMatch(m -> m instanceof javax.swing.JPopupMenu && ((javax.swing.JPopupMenu) m).getInvoker() == bar);
            javax.swing.MenuSelectionManager.defaultManager().clearSelectedPath();
            return open;
        });
    }

    /** Right click on an icon: ticks for all items; the menu stays open for more; hiding the shown view closes that view. */
    public Boolean hideItems() throws Exception {
        click(item("search"));
        waitFor(() -> SideBar.isShowing("search"));
        List<String> all = onEdt(() -> ActivityBar.installed().topNames());
        if (!menuBesideIcons()) {
            throw new AssertionError("no menu beside the icons");
        }
        javax.swing.JPopupMenu menu = onEdt(() -> {
            javax.swing.JComponent icon = (javax.swing.JComponent) ActivityBar.installed().top.getComponent(1);
            java.awt.Point at = icon.getLocationOnScreen();
            icon.dispatchEvent(new java.awt.event.MouseEvent(icon, java.awt.event.MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(), 0,
                    20, 20, at.x + 20, at.y + 20, 1, true, java.awt.event.MouseEvent.BUTTON3));
            return Arrays.stream(javax.swing.MenuSelectionManager.defaultManager().getSelectedPath())
                    .filter(javax.swing.JPopupMenu.class::isInstance).map(javax.swing.JPopupMenu.class::cast).findFirst().orElse(null);
        });
        if (menu == null) {
            throw new AssertionError("no menu");
        }
        try {
            int offered = onEdt(menu::getComponentCount);
            clickTick(menu, "Services");
            boolean gone = waitFor(() -> !ActivityBar.installed().topNames().contains("Services"));
            Thread.sleep(300);
            boolean open = onEdt(menu::isShowing);
            if (!gone || !open || offered != all.size()) {
                throw new AssertionError("hidden " + gone + ", menu still open " + open + ", " + offered + " items for " + all);
            }
            snapshot(onEdt(() -> javax.swing.SwingUtilities.getWindowAncestor(menu)), "activity-bar-menu.png");
            clickTick(menu, "Search");
            if (!waitFor(() -> !ActivityBar.installed().topNames().contains("Search") && !SideBar.isShowing("search"))) {
                throw new AssertionError("Search still there: " + onEdt(() -> ActivityBar.installed().topNames()));
            }
            snapshotRaw("activity-bar-hidden.png");
            if (onEdt(menu::isShowing)) {
                snapshot(onEdt(() -> javax.swing.SwingUtilities.getWindowAncestor(menu)), "activity-bar-menu-2.png");
            }
        } finally {
            onEdt(() -> {
                menu.setVisible(false);
                io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings.prefs()
                        .remove(io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings.HIDDEN_ITEMS);
                SideBar.show("explorer", false);
                return null;
            });
        }
        return waitFor(() -> ActivityBar.installed().topNames().equals(all));
    }

    /** As a mouse click: released over the item. */
    private static void clickTick(javax.swing.JPopupMenu menu, String name) throws Exception {
        onEdt(() -> {
            for (Component c : menu.getComponents()) {
                if (name.equals(((javax.swing.JMenuItem) c).getText())) {
                    c.dispatchEvent(new java.awt.event.MouseEvent(c, java.awt.event.MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(), 0,
                            5, 5, 1, false, java.awt.event.MouseEvent.BUTTON1));
                }
            }
            return null;
        });
    }

    /** Drops a section where the mouse would be: {@code part} of the height of the icon {@code name}. */
    private static void drop(String key, String name, double part, boolean alone) throws Exception {
        onEdt(() -> {
            java.awt.Component icon = ActivityBar.installed().top.getComponent(ActivityBar.installed().topNames().indexOf(name));
            javax.swing.JRootPane root = javax.swing.SwingUtilities.getRootPane(icon);
            SectionDrag.drop(key, SectionDrag.targetAt(root, javax.swing.SwingUtilities.convertPoint(icon, icon.getWidth() / 2,
                    (int) (icon.getHeight() * part), root)), root, alone);
            return null;
        });
    }

    /** Files between two icons, to another place, to the end, and back into the Explorer; it can be taken by its header. */
    public Boolean sectionBetweenIcons() throws Exception {
        String key = "explorer.files";
        List<String> before = onEdt(() -> ActivityBar.installed().topNames());
        List<String> sections = onEdt(() -> SideBar.get().sectionKeys("explorer"));
        StringBuilder bad = new StringBuilder();
        try {
            drop(key, "Search", 0.9, false);
            List<String> wanted = new java.util.ArrayList<>(before);
            wanted.add(before.indexOf("Search") + 1, "Files");
            if (!waitFor(() -> ActivityBar.installed().topNames().equals(wanted))) {
                bad.append("after Search: ").append(onEdt(() -> ActivityBar.installed().topNames())).append(" | ");
            }
            if (!waitFor(() -> SideBar.isShowing("custom." + key))) {
                bad.append("not shown | ");
            }
            boolean header = onEdt(() -> find((java.awt.Container) SideBar.viewFor("custom." + key),
                    io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.SectionHeader.class).isShowing());
            if (!header) {
                bad.append("no header | ");
            }
            snapshotRaw("section-alone.png");
            drop(key, "Explorer", 0.1, true);
            if (!waitFor(() -> ActivityBar.installed().topNames().get(0).equals("Files"))) {
                bad.append("first: ").append(onEdt(() -> ActivityBar.installed().topNames())).append(" | ");
            }
            String last = before.get(before.size() - 1);
            drop(key, last, 0.9, true);
            if (!waitFor(() -> ActivityBar.installed().topNames().indexOf("Files") == before.size())) {
                bad.append("last: ").append(onEdt(() -> ActivityBar.installed().topNames())).append(" | ");
            }
            drop(key, "Explorer", 0.5, true);
            if (!waitFor(() -> ActivityBar.installed().topNames().equals(before) && SideBar.get().sectionKeys("explorer").contains(key))) {
                bad.append("back: ").append(onEdt(() -> ActivityBar.installed().topNames())).append(" | ");
            }
        } finally {
            onEdt(() -> {
                SectionLayout.move(key, "explorer", sections.indexOf(key));
                io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings.prefs()
                        .remove(io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings.ITEM_ORDER);
                ActivityBar.itemsChanged();
                SideBar.show("explorer", false);
                return null;
            });
        }
        if (bad.length() > 0) {
            throw new AssertionError(bad.toString());
        }
        return true;
    }

    /** A section dropped on the free activity bar: own icon (its group's), its view shows it; moved back, it goes. */
    public Boolean sectionToActivityBar() throws Exception {
        String id = onEdt(() -> io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.CustomViews.create(
                "plugins.available", "plugins"));
        boolean icon = waitFor(() -> java.util.Arrays.stream(ActivityBar.installed().top.getComponents())
                .anyMatch(c -> c instanceof io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityTab
                        && id.equals(((io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityTab) c).item.viewId)
                        && "plugins".equals(((io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityTab) c).item.icon)));
        onEdt(() -> {
            SideBar.show(id, false);
            return null;
        });
        boolean shown = waitFor(() -> SideBar.isShowing(id) && SideBar.get().sectionKeys(id).contains("plugins.available"));
        onEdt(() -> {
            io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections.SectionLayout.move("plugins.available", "plugins", 99);
            return null;
        });
        boolean gone = waitFor(() -> java.util.Arrays.stream(ActivityBar.installed().top.getComponents())
                .noneMatch(c -> c instanceof io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityTab
                        && id.equals(((io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityTab) c).item.viewId)));
        if (!icon || !shown || !gone) {
            throw new AssertionError("icon=" + icon + " shown=" + shown + " gone=" + gone);
        }
        return true;
    }
}
