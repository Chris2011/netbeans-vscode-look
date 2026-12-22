package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.plugins.PluginModel;
import io.github.chris2011.netbeans.plugins.vscodelook.plugins.Plugins;
import io.github.chris2011.netbeans.plugins.vscodelook.plugins.PluginsView;
import io.github.chris2011.netbeans.plugins.vscodelook.scm.GitChanges;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar;
import io.github.chris2011.netbeans.plugins.vscodelook.search.SearchView;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** E2E: Search, Source Control and Plugins views. */
public final class ViewSteps extends E2ESupport {

    public Boolean searchFinds() throws Exception {
        SearchView view = onEdt(SearchView::new);
        onEdt(() -> {
            view.query.setText("artifactId");
            view.search();
            return null;
        });
        if (!waitFor(() -> view.root.getChildCount() > 0 && view.status.getText().contains("result"))) {
            return false;
        }
        // as a tree: folders (project first) above the files, match rows start with the line number
        String shape = onEdt(() -> {
            javax.swing.tree.DefaultMutableTreeNode top = (javax.swing.tree.DefaultMutableTreeNode) view.root.getChildAt(0);
            javax.swing.tree.DefaultMutableTreeNode leaf = top.getFirstLeaf();
            return top.getUserObject().getClass().getSimpleName() + " " + leaf.getUserObject();
        });
        if (!shape.startsWith("Folder ") || !shape.matches("(?s)Folder \\d+  .*")) {
            throw new AssertionError("results: " + shape);
        }
        // a folder opened by the user stays where it is: the tree does not scroll it to the top
        boolean scrolls = onEdt(() -> {
            java.util.Deque<java.awt.Component> todo = new java.util.ArrayDeque<>(List.of(view));
            while (!todo.isEmpty()) {
                java.awt.Component c = todo.pop();
                if (c instanceof javax.swing.JTree) {
                    return ((javax.swing.JTree) c).getScrollsOnExpand();
                }
                if (c instanceof java.awt.Container) {
                    todo.addAll(List.of(((java.awt.Container) c).getComponents()));
                }
            }
            return true;
        });
        if (scrolls) {
            throw new AssertionError("the result tree scrolls an opened folder to the top");
        }
        return true;
    }

    /**
     * Opening a document while NetBeans still loads projects must not let our code hold the EDT: finding the window of a
     * file asked NetBeans for its project, which waits for the loading (the IDE froze for up to 43 s on a Markdown
     * file). The EDT is sampled meanwhile; a failure names the code that holds it.
     */
    public Boolean documentOpensWithoutFreezing() throws Exception {
        String dirs = System.getProperty(E2EScenario.PROP + ".projects");
        if (dirs == null) {
            return null;
        }
        File md = new File(dirs.split(";")[0], "NOTES.md");
        java.nio.file.Files.writeString(md.toPath(), "# Notes\n\n> quote with ~~struck~~ text\n> more quote\n\n"
                + "- item ~~old~~ new\n- second\n\nPlain ~~strike~~ text.\n".repeat(3));
        int before = io.github.chris2011.netbeans.plugins.vscodelook.panel.NotificationLog.entries().size();
        org.openide.filesystems.FileObject fo = org.openide.filesystems.FileUtil.toFileObject(org.openide.filesystems.FileUtil.normalizeFile(md));
        onEdt(() -> {
            org.openide.loaders.DataObject.find(fo).getLookup().lookup(org.openide.cookies.OpenCookie.class).open();
            return null;
        });
        // samples of the EDT while it is busy: which code holds it
        java.util.Map<String, Integer> ours = new java.util.HashMap<>();
        java.util.Map<String, Integer> tops = new java.util.HashMap<>();
        int samples = 0;
        long sampleEnd = System.currentTimeMillis() + 15000;
        while (System.currentTimeMillis() < sampleEnd) {
            for (java.util.Map.Entry<Thread, StackTraceElement[]> t : Thread.getAllStackTraces().entrySet()) {
                if (t.getKey().getName().startsWith("AWT-EventQueue") && t.getValue().length > 0) {
                    samples++;
                    StackTraceElement[] all = t.getValue();
                    int loop = 0; // only what runs for the current event: below a nested event loop (a modal dialog) it waits
                    while (loop < all.length && !all[loop].getClassName().equals("java.awt.EventDispatchThread")) {
                        loop++;
                    }
                    StackTraceElement[] st = java.util.Arrays.copyOf(all, loop);
                    String top = "";
                    for (int i = 0; i < Math.min(st.length, 40) && top.isEmpty(); i++) {
                        String c = st[i].getClassName();
                        if (!c.startsWith("java.") && !c.startsWith("javax.") && !c.startsWith("sun.") && !c.startsWith("jdk.")
                                && !c.startsWith("org.netbeans.modules.projectapi") && !c.startsWith("org.netbeans.api.project")
                                && !c.startsWith("org.openide.util.Mutex") && !c.startsWith("org.netbeans.spi.project")
                                && !c.startsWith("org.netbeans.modules.project.")) {
                            top = c + "." + st[i].getMethodName();
                        }
                    }
                    tops.merge(top.isEmpty() ? "(waiting for events)" : top, 1, Integer::sum);
                    for (StackTraceElement e : st) {
                        if (e.getClassName().startsWith("io.github.chris2011.netbeans.plugins.vscodelook")
                                && !e.getClassName().contains(".e2e.") && !e.getClassName().endsWith("SubMenuReturn")) {
                            ours.merge(e.getClassName() + "." + e.getMethodName(), 1, Integer::sum);
                            break;
                        }
                    }
                }
            }
            Thread.sleep(100);
        }
        String held = samples + " samples; top " + tops.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(5).toList()
                + "; ours " + ours.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(5).toList();
        long worst = 0;
        for (int i = 0; i < 20; i++) {
            long t = System.nanoTime();
            onEdt(() -> null);
            worst = Math.max(worst, (System.nanoTime() - t) / 1_000_000);
            Thread.sleep(100);
        }
        int after = io.github.chris2011.netbeans.plugins.vscodelook.panel.NotificationLog.entries().size();
        String mime = fo.getMIMEType();
        snapshot("markdown.png");
        java.util.logging.Logger.getLogger(ViewSteps.class.getName()).info("document opened: mime " + mime
                + ", notifications +" + (after - before) + ", longest EDT wait " + worst + " ms; EDT " + held);
        onEdt(() -> {
            for (org.openide.windows.TopComponent tc : org.openide.windows.TopComponent.getRegistry().getOpened()) {
                org.openide.loaders.DataObject d = tc.getLookup().lookup(org.openide.loaders.DataObject.class);
                if (d != null && d.getPrimaryFile().equals(fo)) {
                    tc.close();
                }
            }
            return null;
        });
        int oursHeld = ours.values().stream().mapToInt(Integer::intValue).sum();
        onEdt(() -> { // a dialog the file brought up (NetBeans' exception report) would block the next steps
            for (java.awt.Window w : java.awt.Window.getWindows()) {
                if (w instanceof java.awt.Dialog && w.isShowing() && ((java.awt.Dialog) w).isModal()) {
                    w.dispatchEvent(new java.awt.event.WindowEvent(w, java.awt.event.WindowEvent.WINDOW_CLOSING));
                }
            }
            return null;
        });
        if (oursHeld > Math.max(3, samples / 10)) { // NetBeans' own waits (multitabs, project lock) are not ours to judge
            throw new AssertionError("our code held the EDT in " + oursHeld + " of " + samples + " samples; longest wait "
                    + worst + " ms; " + held);
        }
        return true;
    }

    public Boolean gitFlow() throws Exception {
        String dirs = System.getProperty(E2EScenario.PROP + ".projects");
        if (dirs == null) {
            return null;
        }
        File b = new File(dirs.split(";")[1]);
        org.netbeans.libs.git.GitClient client = org.netbeans.libs.git.GitRepository.getInstance(b).createClient();
        try {
            client.init(new org.netbeans.libs.git.progress.ProgressMonitor.DefaultProgressMonitor());
        } finally {
            client.release();
        }
        GitChanges.State s = GitChanges.read(b);
        if (s.changes.stream().noneMatch(e -> e.path.equals("pom.xml") && e.letter == 'U')) {
            return false;
        }
        GitChanges.stage(b, java.util.List.of(new File(b, "pom.xml")));
        s = GitChanges.read(b);
        if (s.staged.stream().noneMatch(e -> e.path.equals("pom.xml") && e.letter == 'A')) {
            return false;
        }
        GitChanges.commit(s, "e2e", false);
        s = GitChanges.read(b);
        boolean clean = s.staged.isEmpty() && s.changes.stream().noneMatch(e -> e.path.equals("pom.xml"));
        // a change for the next step (badge on the project icon)
        java.nio.file.Files.writeString(new File(b, "pom.xml").toPath(), "\n<!-- changed -->\n",
                java.nio.file.StandardOpenOption.APPEND);
        org.openide.filesystems.FileUtil.refreshFor(b);
        return clean;
    }

    public static final String SELF = "io.github.chris2011.netbeans.plugins.vscodelook";

    public Boolean pluginsView() throws Exception {
        PluginsView view = onEdt(PluginsView::new);
        if (!waitFor(() -> view.shown.installed.stream().anyMatch(p -> SELF.equals(p.codeName)))) {
            throw new AssertionError("own plugin not in Installed: " + view.status.getText());
        }
        int all = onEdt(() -> view.shown.installed.size());
        onEdt(() -> {
            view.search.setText("VS Code Look");
            view.render();
            return null;
        });
        return onEdt(() -> view.shown.installed.size() >= 1 && view.shown.installed.size() < all
                && view.shown.installed.stream().allMatch(p -> PluginModel.matches(p, "VS Code Look")));
    }

    /** Tools > Plugins (and every other caller of NetBeans' action): the Plugins view at the left, again and again. */
    public Boolean pluginsRedirected() throws Exception {
        javax.swing.Action tools = org.openide.filesystems.FileUtil.getConfigObject(
                "Actions/System/org-netbeans-modules-autoupdate-ui-actions-PluginManagerAction.instance", javax.swing.Action.class);
        List<String> before = dialogs(); // the IDE may show one of its own at any time
        for (int i = 0; i < 2; i++) {
            onEdt(() -> {
                io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar.show("explorer", false);
                tools.actionPerformed(new java.awt.event.ActionEvent(this, java.awt.event.ActionEvent.ACTION_PERFORMED, "installed"));
                return null;
            });
            boolean shown = waitFor(() -> io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar.isShowing("plugins"));
            Thread.sleep(500);
            List<String> opened = dialogs();
            before.forEach(opened::remove);
            if (!shown || !opened.isEmpty()) {
                throw new AssertionError("call " + (i + 1) + ": view shown " + shown + ", dialogs " + opened + ", before " + before);
            }
        }
        onEdt(() -> {
            io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar.show("explorer", false);
            return null;
        });
        return true;
    }

    /** A step opens NetBeans' installer itself. */
    static volatile boolean installerExpected;

    /** "Update All" opens one wizard for every plugin with an update; it is cancelled here. Skipped without updates. */
    public Boolean updateAllPlugins() throws Exception {
        PluginsView view = onEdt(PluginsView::new);
        onEdt(() -> {
            view.reload(true);
            return null;
        });
        waitFor(() -> view.status.getText().contains("installed,"));
        javax.swing.JButton all = onEdt(() -> button(view.updatesPanel));
        if (all == null) {
            return null;
        }
        List<String> before = dialogs();
        installerExpected = true;
        javax.swing.SwingUtilities.invokeLater(all::doClick); // modal: returns when the wizard is closed
        String opened = waitForValue(() -> {
            List<String> now = dialogs();
            before.forEach(now::remove);
            return now.toString();
        }, s -> !"[]".equals(s));
        Thread.sleep(3000);
        String text = onEdt(() -> {
            StringBuilder sb = new StringBuilder();
            for (java.awt.Window w : java.awt.Window.getWindows()) {
                if (w instanceof java.awt.Dialog && w.isShowing() && opened.contains("'" + ((java.awt.Dialog) w).getTitle() + "'")) {
                    texts(w, sb);
                    w.dispose();
                }
            }
            return sb.toString();
        });
        installerExpected = false;
        java.nio.file.Files.writeString(new File(new File(System.getProperty(E2EScenario.PROP)).getParentFile(),
                "update-all.txt").toPath(), all.getText() + "\n" + opened + "\n" + text);
        if (!opened.contains("Installer")) {
            throw new AssertionError(all.getText() + ": " + opened);
        }
        return true;
    }

    private static javax.swing.JButton button(java.awt.Container c) {
        for (java.awt.Component child : c.getComponents()) {
            if (child instanceof javax.swing.JButton && String.valueOf(((javax.swing.JButton) child).getText()).startsWith("Update All")) {
                return (javax.swing.JButton) child;
            }
            javax.swing.JButton b = child instanceof java.awt.Container ? button((java.awt.Container) child) : null;
            if (b != null) {
                return b;
            }
        }
        return null;
    }

    private static void texts(java.awt.Container c, StringBuilder sb) {
        for (java.awt.Component child : c.getComponents()) {
            if (child instanceof javax.swing.text.JTextComponent) {
                sb.append(((javax.swing.text.JTextComponent) child).getText()).append('\n');
            } else if (child instanceof java.awt.Container) {
                texts((java.awt.Container) child, sb);
            }
        }
    }

    /** The open dialogs: class and title. */
    private static List<String> dialogs() throws Exception {
        return onEdt(() -> {
            List<String> l = new ArrayList<>();
            for (java.awt.Window w : java.awt.Window.getWindows()) {
                if (w instanceof java.awt.Dialog && w.isShowing()) {
                    l.add(w.getClass().getName() + " '" + ((java.awt.Dialog) w).getTitle() + "'");
                }
            }
            return l;
        });
    }

    public Boolean localNbm() {
        String nbm = System.getProperty(E2EScenario.PROP + ".nbm");
        if (nbm == null) {
            return null;
        }
        return Plugins.unitsFromFiles(new File(nbm)).stream().anyMatch(u -> SELF.equals(u.getCodeName()));
    }

    /** Search, then Replace All in an open project: the file on disk has the new text. */
    public Boolean replaceAll() throws Exception {
        org.netbeans.api.project.Project[] open = org.netbeans.api.project.ui.OpenProjects.getDefault().getOpenProjects();
        if (open.length == 0) {
            return null;
        }
        java.io.File dir = org.openide.filesystems.FileUtil.toFile(open[0].getProjectDirectory());
        java.io.File file = new java.io.File(dir, "vscodelook-replace.txt");
        java.nio.file.Files.writeString(file.toPath(), "vscodelook-old one\nvscodelook-old two\n");
        org.openide.filesystems.FileUtil.refreshFor(dir);
        SearchView view = onEdt(SearchView::new);
        onEdt(() -> {
            view.confirmReplace = false;
            view.query.setText("vscodelook-old");
            view.search();
            return null;
        });
        if (!waitFor(() -> view.fileCount() == 1 && view.status.getText().contains("result"))) {
            throw new AssertionError("search: " + view.status.getText());
        }
        onEdt(() -> {
            view.replaceField.setText("vscodelook-new");
            view.replaceAll(null);
            return null;
        });
        boolean replaced = waitFor(() -> view.lastReplaced == 2);
        String now = java.nio.file.Files.readString(file.toPath());
        java.nio.file.Files.deleteIfExists(file.toPath());
        if (!replaced || !now.equals("vscodelook-new one\nvscodelook-new two\n")) {
            throw new AssertionError("replaced=" + view.lastReplaced + " file:\n" + now);
        }
        return true;
    }

    /** The view shows a new file and keeps the message begun before it. */
    public Boolean commitMessageStays() throws Exception {
        String dirs = System.getProperty(E2EScenario.PROP + ".projects");
        if (dirs == null) {
            return null;
        }
        File added = new File(dirs.split(";")[1], "added-while-writing.txt");
        onEdt(() -> {
            SideBar.show("scm", false);
            return null;
        });
        if (!waitFor(() -> commitMessage(SideBar.get()) != null)) {
            throw new AssertionError("no commit message field");
        }
        onEdt(() -> {
            commitMessage(SideBar.get()).setText("begun message");
            return null;
        });
        java.nio.file.Files.writeString(added.toPath(), "new");
        try {
            org.openide.filesystems.FileUtil.refreshFor(added.getParentFile());
            boolean listed = waitFor(() -> lists(SideBar.get(), added.getName()));
            String text = onEdt(() -> commitMessage(SideBar.get()).getText());
            if (!listed || !text.equals("begun message")) {
                throw new AssertionError("listed=" + listed + " text=" + text);
            }
            return true;
        } finally {
            onEdt(() -> {
                commitMessage(SideBar.get()).setText("");
                return null;
            });
            java.nio.file.Files.deleteIfExists(added.toPath());
            org.openide.filesystems.FileUtil.refreshFor(added.getParentFile());
        }
    }

    private static javax.swing.JTextArea commitMessage(java.awt.Container in) {
        for (java.awt.Component c : in.getComponents()) {
            if (c instanceof javax.swing.JTextArea && c.isShowing() && String.valueOf(((javax.swing.JTextArea) c)
                    .getClientProperty("JTextField.placeholderText")).startsWith("Message (")) {
                return (javax.swing.JTextArea) c;
            }
            javax.swing.JTextArea found = c instanceof java.awt.Container ? commitMessage((java.awt.Container) c) : null;
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /** A showing tree of changes has this file. */
    private static boolean lists(java.awt.Container in, String path) {
        for (java.awt.Component c : in.getComponents()) {
            if (c instanceof javax.swing.JTree && c.isShowing()) {
                Object root = ((javax.swing.JTree) c).getModel().getRoot();
                if (root instanceof javax.swing.tree.DefaultMutableTreeNode) {
                    for (Object n : java.util.Collections.list(
                            ((javax.swing.tree.DefaultMutableTreeNode) root).depthFirstEnumeration())) {
                        Object o = ((javax.swing.tree.DefaultMutableTreeNode) n).getUserObject();
                        if (o instanceof GitChanges.Entry && ((GitChanges.Entry) o).path.equals(path)) {
                            return true;
                        }
                    }
                }
            }
            if (c instanceof java.awt.Container && lists((java.awt.Container) c, path)) {
                return true;
            }
        }
        return false;
    }

    /** Header "..." of Changes: NetBeans' own Git actions, found and bound to the repository (SPEC.md 2j). */
    public Boolean gitHeaderMenu() throws Exception {
        io.github.chris2011.netbeans.plugins.vscodelook.scm.ScmView.instance();
        if (!waitFor(() -> org.openide.filesystems.FileUtil.getConfigFile(
                "Actions/Git/org-netbeans-modules-git-ui-push-PushAction.instance") != null)) {
            return false;
        }
        String report = onEdt(() -> {
            int actions = 0;
            java.util.List<String> menus = new java.util.ArrayList<>();
            for (Object o : io.github.chris2011.netbeans.plugins.vscodelook.scm.ScmHeaderActions.gitMenu()) {
                if (o instanceof javax.swing.Action) {
                    actions++;
                } else if (o instanceof javax.swing.JMenu) {
                    menus.add(((javax.swing.JMenu) o).getText());
                    actions += ((javax.swing.JMenu) o).getMenuComponentCount();
                }
            }
            return actions + " " + menus;
        });
        int actions = Integer.parseInt(report.substring(0, report.indexOf(' ')));
        if (actions < 35 || !report.contains("Branch") || !report.contains("Stash")) {
            throw new AssertionError("git menu: " + report);
        }
        return true;
    }

    /** Header "Sort By" of Projects: Path, then back to Name. */
    public Boolean projectsSort() throws Exception {
        org.openide.nodes.Node root = io.github.chris2011.netbeans.plugins.vscodelook.explorer.ExplorerViews.projectsRoot(true);
        io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings.prefs().put(
                io.github.chris2011.netbeans.plugins.vscodelook.explorer.ExplorerHeaderActions.SORT, "open");
        boolean ok = waitFor(() -> root.getChildren().getNodes(true).length
                == org.netbeans.api.project.ui.OpenProjects.getDefault().getOpenProjects().length);
        io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings.prefs().remove(
                io.github.chris2011.netbeans.plugins.vscodelook.explorer.ExplorerHeaderActions.SORT);
        return ok;
    }

    /** A branch merged into the one checked out, and one beside it: lanes, branches, files of a commit. */
    public Boolean gitGraph() throws Exception {
        File b = projectB();
        if (b == null) {
            return null;
        }
        String main = org.openide.filesystems.FileUtil.toFileObject(b) == null ? "" : git(b, "branch", "--show-current").trim();
        git(b, "stash", "-u");
        git(b, "switch", "-c", "feature");
        java.nio.file.Files.writeString(new File(b, "feature.txt").toPath(), "x");
        git(b, "add", "feature.txt");
        git(b, "commit", "-m", "feature: one");
        git(b, "switch", main);
        java.nio.file.Files.writeString(new File(b, "main.txt").toPath(), "x");
        git(b, "add", "main.txt");
        git(b, "commit", "-m", "fix: on the main branch");
        git(b, "merge", "--no-ff", "-m", "Merge branch 'feature'", "feature");
        git(b, "stash", "pop");
        onEdt(() -> {
            SideBar.show("scm", false);
            return null;
        });
        io.github.chris2011.netbeans.plugins.vscodelook.scm.GraphView graph = onEdt(() -> io.github.chris2011.netbeans.plugins.vscodelook.scm.ScmView.instance().graph);
        String want = "0 Merge branch 'feature' [" + main + "]; ";
        String rows = waitForValue(() -> onEdt(graph::report), r -> r.startsWith(want));
        if (!rows.startsWith(want) || !rows.contains("1 feature: one [feature]; ") || !rows.contains("0 fix: on the main branch []; ")) {
            throw new AssertionError("graph: " + rows);
        }
        onEdt(() -> {
            graph.openRow(0);
            return null;
        });
        String files = waitForValue(() -> onEdt(graph::report), r -> r.contains("file feature.txt"));
        Thread.sleep(500);
        snapshot(org.openide.windows.WindowManager.getDefault().getMainWindow(), "source-control-graph.png");
        if (!files.contains("[" + main + "]; file feature.txt; ")) {
            throw new AssertionError("files of the merge: " + files);
        }
        return true;
    }

    /** Behind the line of the cursor: who changed it, when, the message; it can be switched off. */
    public Boolean lineBlame() throws Exception {
        File b = projectB();
        if (b == null) {
            return null;
        }
        org.openide.filesystems.FileObject pom = org.openide.filesystems.FileUtil.toFileObject(new File(b, "pom.xml"));
        onEdt(() -> {
            org.openide.loaders.DataObject.find(pom).getLookup().lookup(org.openide.cookies.OpenCookie.class).open();
            return null;
        });
        waitFor(() -> { // on the EDT
            javax.swing.text.JTextComponent e = org.netbeans.api.editor.EditorRegistry.lastFocusedComponent();
            Object source = e == null ? null : e.getDocument().getProperty(javax.swing.text.Document.StreamDescriptionProperty);
            return source instanceof org.openide.loaders.DataObject && pom.equals(((org.openide.loaders.DataObject) source).getPrimaryFile());
        });
        javax.swing.text.JTextComponent editor = onEdt(() -> org.netbeans.api.editor.EditorRegistry.lastFocusedComponent());
        onEdt(() -> {
            editor.setCaretPosition(1);
            return null;
        });
        String text = waitForValue(() -> onEdt(() -> io.github.chris2011.netbeans.plugins.vscodelook.scm.LineBlame.probe(editor)), t -> !t.isEmpty());
        Thread.sleep(800);
        snapshot(org.openide.windows.WindowManager.getDefault().getMainWindow(), "line-blame.png");
        String order = onEdt(() -> { // the cursor at the end of the line stands before the text
            editor.setCaretPosition(editor.getDocument().getDefaultRootElement().getElement(0).getEndOffset() - 1);
            java.awt.Component note = io.github.chris2011.netbeans.plugins.vscodelook.scm.LineBlame.note(editor);
            double caret = editor.modelToView2D(editor.getCaretPosition()).getX();
            return note == null ? "no text" : note.getX() > caret && note.getX() < caret + 100 ? "" : "cursor " + caret + ", text " + note.getX();
        });
        onEdt(() -> {
            io.github.chris2011.netbeans.plugins.vscodelook.scm.LineBlame.hover(editor);
            return null;
        });
        String card = waitForValue(() -> onEdt(() -> {
            javax.swing.JComponent c = io.github.chris2011.netbeans.plugins.vscodelook.common.HoverCard.shown();
            if (c == null || !"blame.card".equals(c.getName())) { // goes at once while the mouse is elsewhere
                io.github.chris2011.netbeans.plugins.vscodelook.scm.LineBlame.hover(editor);
                return "";
            }
            java.awt.image.BufferedImage i = new java.awt.image.BufferedImage(c.getWidth(), c.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
            java.awt.Graphics2D g = i.createGraphics();
            c.printAll(g);
            g.dispose();
            javax.imageio.ImageIO.write(i, "png", new File(new File(System.getProperty(E2EScenario.PROP)).getParentFile(), "line-blame-card.png"));
            StringBuilder out = new StringBuilder();
            for (String n : new String[] {"author", "date", "message", "changed", "changes", "copy"}) {
                java.awt.Component l = ToastSteps.named(c, "blame.card." + n);
                out.append(l instanceof javax.swing.JLabel ? ((javax.swing.JLabel) l).getText() : "(no " + n + ")").append('|');
            }
            io.github.chris2011.netbeans.plugins.vscodelook.common.HoverCard.hide();
            return out.toString();
        }), t -> !t.isEmpty());
        onEdt(() -> {
            io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings.prefs().putBoolean(io.github.chris2011.netbeans.plugins.vscodelook.scm.LineBlame.KEY, false);
            return null;
        });
        String off = waitForValue(() -> onEdt(() -> io.github.chris2011.netbeans.plugins.vscodelook.scm.LineBlame.probe(editor)), String::isEmpty);
        onEdt(() -> {
            io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings.prefs().remove(io.github.chris2011.netbeans.plugins.vscodelook.scm.LineBlame.KEY);
            editor.setCaretPosition(0);
            return null;
        });
        if (!text.matches(".+, (just now|\\d+ \\w+ ago) \u2022 .+") || !off.isEmpty() || !order.isEmpty()
                || !card.matches(".+ <.+>\\|.+ \\(.+\\)\\|.+\\|\\d+ files? changed.*\\|Open Changes [0-9a-f]{8}\\|Copy Commit ID\\|")) {
            throw new AssertionError("behind the line: [" + text + "], switched off: [" + off + "], order: [" + order + "], card: [" + card + "]");
        }
        return true;
    }

    /** The commit button under the mouse: blue with white text in both themes. */
    public Boolean commitButtonColors() throws Exception {
        onEdt(() -> {
            SideBar.show("scm", false);
            return null;
        });
        StringBuilder bad = new StringBuilder();
        for (int i = 0; i < 2; i++) { // the other theme, then back
            switchTheme();
            Thread.sleep(500);
            String theme = onEdt(() -> io.github.chris2011.netbeans.plugins.vscodelook.common.Colors.isDark()) ? "dark" : "light";
            javax.swing.JButton b = onEdt(() -> commitButton((java.awt.Container) org.openide.windows.WindowManager.getDefault().getMainWindow()));
            onEdt(() -> {
                b.getModel().setRollover(true);
                return null;
            });
            snapshot(org.openide.windows.WindowManager.getDefault().getMainWindow(), "commit-button-" + theme + ".png");
            java.awt.Color c = onEdt(() -> {
                java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(b.getWidth(), b.getHeight(),
                        java.awt.image.BufferedImage.TYPE_INT_RGB);
                b.paint(img.createGraphics());
                b.getModel().setRollover(false);
                return new java.awt.Color(img.getRGB(10, b.getHeight() / 2));
            });
            if (c.getRed() > 40 || c.getBlue() < 160) {
                bad.append(theme).append(": ").append(c).append("; ");
            }
        }
        if (bad.length() > 0) {
            throw new AssertionError("commit button under the mouse: " + bad);
        }
        return true;
    }

    private static javax.swing.JButton commitButton(java.awt.Container in) {
        for (java.awt.Component c : in.getComponents()) {
            if (c instanceof javax.swing.JButton && c.isShowing() && String.valueOf(((javax.swing.JButton) c).getText()).endsWith(" Commit")) {
                return (javax.swing.JButton) c;
            }
            javax.swing.JButton b = c instanceof java.awt.Container ? commitButton((java.awt.Container) c) : null;
            if (b != null) {
                return b;
            }
        }
        return null;
    }

    private static String git(File dir, String... args) throws Exception {
        java.util.List<String> c = new java.util.ArrayList<>(java.util.List.of("git", "-c", "user.name=E2E", "-c", "user.email=e2e@example.invalid",
                "-c", "commit.gpgsign=false"));
        c.addAll(java.util.List.of(args));
        Process p = new ProcessBuilder(c).directory(dir).redirectErrorStream(true).start();
        p.getOutputStream().close();
        String out = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        if (p.waitFor() != 0) {
            throw new AssertionError(String.join(" ", args) + ": " + out);
        }
        return out;
    }
}
