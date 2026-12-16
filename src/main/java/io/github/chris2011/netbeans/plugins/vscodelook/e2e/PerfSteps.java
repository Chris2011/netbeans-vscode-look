package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityBar;
import io.github.chris2011.netbeans.plugins.vscodelook.common.Windows;
import io.github.chris2011.netbeans.plugins.vscodelook.explorer.ExplorerViews;
import io.github.chris2011.netbeans.plugins.vscodelook.search.SearchView;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.NodeTree;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicLong;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ui.OpenProjects;
import org.openide.explorer.ExplorerManager;
import org.openide.explorer.view.BeanTreeView;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.loaders.DataObject;
import org.openide.windows.TopComponent;

/**
 * Times of everyday actions on the EDT, next to NetBeans' own windows where there is one. Not part of the normal run:
 * {@code VSCODELOOK_PERF=<projects, ;> gradlew :vscode-look:e2e -Pe2eOnly=perf}; results in perf.txt.
 */
public final class PerfSteps extends E2ESupport {

    private final StringBuilder out = new StringBuilder();

    public Boolean run() throws Exception {
        String dirs = System.getenv("VSCODELOOK_PERF");
        if (dirs == null) {
            return null;
        }
        List<Project> projects = new ArrayList<>();
        for (String d : dirs.split(";")) {
            Project p = io.github.chris2011.netbeans.plugins.vscodelook.project.OpenProjectAction.findProject(new File(d));
            if (p != null) {
                projects.add(p);
            }
        }
        OpenProjects.getDefault().open(projects.toArray(new Project[0]), false);
        waitFor(() -> OpenProjects.getDefault().getOpenProjects().length >= projects.size());
        SideBar.show("scm", false);
        Thread.sleep(5000);
        SideBar.show("explorer", false);
        Thread.sleep(45_000); // scanning, labels, Git status
        out.append(projects.size()).append(" projects\n");

        trees();
        painting();
        settings();
        views();
        editors(projects);
        fileStorm(projects);
        search();

        Files.writeString(new File(new File(System.getProperty(E2EScenario.PROP)).getParentFile(), "perf.txt").toPath(), out);
        return true;
    }

    // ---- measuring ---------------------------------------------------------------------------------

    private void time(String name, int n, Callable<?> action) throws Exception {
        for (int i = 0; i < 5; i++) {
            onEdt(action::call);
        }
        long sum = 0;
        long max = 0;
        for (int i = 0; i < n; i++) {
            long took = onEdt(() -> {
                long t = System.nanoTime();
                action.call();
                return System.nanoTime() - t;
            });
            sum += took;
            max = Math.max(max, took);
        }
        line(name, String.format(java.util.Locale.ROOT, "avg %8.3f ms  max %8.3f ms", sum / 1e6 / n, max / 1e6));
    }

    private void line(String name, String value) {
        out.append(String.format("%-52s %s%n", name, value));
    }

    /** How long the EDT keeps an event waiting while {@code work} runs. */
    private void latency(String name, Callable<?> work) throws Exception {
        List<Long> waits = java.util.Collections.synchronizedList(new ArrayList<>());
        boolean[] stop = {false};
        Thread probe = new Thread(() -> {
            while (!stop[0]) {
                long t = System.nanoTime();
                SwingUtilities.invokeLater(() -> waits.add(System.nanoTime() - t));
                try {
                    Thread.sleep(5);
                } catch (InterruptedException ex) {
                    return;
                }
            }
        }, "EDT latency");
        long begin = System.nanoTime();
        probe.start();
        work.call();
        stop[0] = true;
        probe.join();
        onEdt(() -> null);
        long took = System.nanoTime() - begin;
        long max = waits.stream().mapToLong(Long::longValue).max().orElse(0);
        long slow = waits.stream().filter(w -> w > 16_000_000).count();
        line(name, String.format(java.util.Locale.ROOT, "took %7.0f ms  EDT: longest wait %7.1f ms, %d of %d over 16 ms",
                took / 1e6, max / 1e6, slow, waits.size()));
    }

    private static void paint(Component c) {
        BufferedImage img = IMAGE;
        Graphics2D g = img.createGraphics();
        c.paint(g);
        g.dispose();
    }

    private static final BufferedImage IMAGE = new BufferedImage(1600, 1000, BufferedImage.TYPE_INT_RGB);

    // ---- what is measured --------------------------------------------------------------------------

    /** A NetBeans tree with its manager, as in the Projects window. */
    private static final class Original extends JPanel implements ExplorerManager.Provider {
        final ExplorerManager manager = new ExplorerManager();

        Original() {
            super(new BorderLayout());
            BeanTreeView view = new BeanTreeView();
            view.setRootVisible(false);
            add(view);
        }

        @Override
        public ExplorerManager getExplorerManager() {
            return manager;
        }
    }

    private void trees() throws Exception {
        ExplorerManager netbeans = ((ExplorerManager.Provider) Windows.finder.apply("projectTabLogical_tc")).getExplorerManager();
        JFrame[] frames = onEdt(() -> {
            Original original = new Original();
            original.manager.setRootContext(netbeans.getRootContext());
            NodeTree ours = new NodeTree(ExplorerViews.projectsRoot(true));
            Original sameLabels = new Original(); // NetBeans' tree with our nodes: what the branch in every label costs
            sameLabels.manager.setRootContext(ExplorerViews.projectsRoot(true));
            JFrame[] f = new JFrame[3];
            JPanel[] content = {ours, original, sameLabels};
            for (int i = 0; i < f.length; i++) {
                f[i] = new JFrame("perf");
                f[i].add(content[i]);
                f[i].setBounds(50 + i * 420, 50, 400, 700);
                f[i].setFocusableWindowState(false);
                f[i].setVisible(true);
            }
            return f;
        });
        Thread.sleep(8000);
        time("paint project tree: ours", 100, () -> {
            paint(frames[0].getContentPane());
            return null;
        });
        time("paint project tree: NetBeans", 100, () -> {
            paint(frames[1].getContentPane());
            return null;
        });
        time("paint project tree: NetBeans, our labels", 100, () -> {
            paint(frames[2].getContentPane());
            return null;
        });
        onEdt(() -> {
            for (JFrame f : frames) {
                f.dispose();
            }
            return null;
        });
    }

    private void painting() throws Exception {
        time("paint activity bar", 200, () -> {
            paint(ActivityBar.installed());
            return null;
        });
        time("paint side bar (explorer)", 100, () -> {
            paint(SideBar.get());
            return null;
        });
        JFrame main = (JFrame) org.openide.windows.WindowManager.getDefault().getMainWindow();
        time("paint title bar and tool bar (menu bar)", 100, () -> {
            paint(main.getJMenuBar());
            return null;
        });
        onEdt(() -> {
            SideBar.show("scm", false);
            return null;
        });
        Thread.sleep(3000);
        time("paint side bar (source control)", 100, () -> {
            paint(SideBar.get());
            return null;
        });
        onEdt(() -> {
            SideBar.show("plugins", false);
            return null;
        });
        Thread.sleep(3000);
        time("paint side bar (plugins)", 100, () -> {
            paint(SideBar.get());
            return null;
        });
    }

    private void settings() throws Exception {
        int[] n = {0};
        time("store a setting (one step of a sash drag)", 50, () -> {
            Settings.prefs().putInt("perf.size", n[0]++);
            return null;
        });
        Settings.prefs().remove("perf.size");
    }

    private void views() throws Exception {
        String[] views = {"explorer", "search", "scm", "plugins"};
        int[] n = {0};
        time("switch the side bar view", 40, () -> {
            SideBar.show(views[n[0]++ % views.length], false);
            SideBar.get().validate();
            paint(SideBar.get());
            return null;
        });
        onEdt(() -> {
            SideBar.show("explorer", false);
            return null;
        });
    }

    private void editors(List<Project> projects) throws Exception {
        List<FileObject> files = new ArrayList<>();
        for (Project p : projects) {
            for (FileObject c : p.getProjectDirectory().getChildren()) {
                if (c.isData() && files.size() < 12 && List.of("xml", "md", "gradle").contains(c.getExt())) {
                    files.add(c);
                }
            }
        }
        latency("open " + files.size() + " files", () -> {
            for (FileObject f : files) {
                onEdt(() -> {
                    DataObject.find(f).getLookup().lookup(org.openide.cookies.OpenCookie.class).open();
                    return null;
                });
                Thread.sleep(300);
            }
            Thread.sleep(2000);
            return null;
        });
        List<TopComponent> tabs = new ArrayList<>();
        for (TopComponent tc : TopComponent.getRegistry().getOpened()) {
            DataObject d = tc.getLookup().lookup(DataObject.class);
            if (d != null && files.contains(d.getPrimaryFile())) {
                tabs.add(tc);
            }
        }
        latency("switch editor tabs 40 times", () -> {
            for (int i = 0; i < 40; i++) {
                TopComponent tc = tabs.get(i % tabs.size());
                onEdt(() -> {
                    tc.requestActive();
                    return null;
                });
                Thread.sleep(50);
            }
            return null;
        });
        onEdt(() -> {
            tabs.forEach(TopComponent::close);
            return null;
        });
    }

    /** What a build does: many new files in an ignored folder; then one saved source file. */
    private void fileStorm(List<Project> projects) throws Exception {
        onEdt(() -> {
            SideBar.show("scm", false);
            return null;
        });
        Thread.sleep(4000);
        File dir = new File(FileUtil.toFile(projects.get(0).getProjectDirectory()), "build/perf");
        dir.mkdirs();
        FileUtil.refreshFor(dir);
        AtomicLong cpu = new AtomicLong(cpu());
        latency("600 build files written (source control shown)", () -> {
            for (int i = 0; i < 600; i++) {
                Files.writeString(new File(dir, "f" + i + ".class").toPath(), "x" + i);
                if (i % 50 == 49) {
                    FileUtil.refreshFor(dir);
                    Thread.sleep(200);
                }
            }
            Thread.sleep(4000);
            return null;
        });
        line("  CPU of all threads meanwhile", (cpu() - cpu.get()) / 1_000_000 + " ms");
        cpu.set(cpu());
        latency("20 saves of one source file", () -> {
            File f = new File(dir.getParentFile().getParentFile(), "perf-notes.txt");
            for (int i = 0; i < 20; i++) {
                Files.writeString(f.toPath(), "x" + i);
                FileUtil.refreshFor(f);
                Thread.sleep(300);
            }
            Thread.sleep(3000);
            return null;
        });
        line("  CPU of all threads meanwhile", (cpu() - cpu.get()) / 1_000_000 + " ms");
    }

    private static long cpu() {
        return ((com.sun.management.OperatingSystemMXBean) java.lang.management.ManagementFactory.getOperatingSystemMXBean())
                .getProcessCpuTime();
    }

    private void search() throws Exception {
        onEdt(() -> {
            SideBar.searchFor("import");
            return null;
        });
        SearchView view = onEdt(() -> find(SideBar.get(), SearchView.class));
        latency("search 'import' in all projects", () -> {
            waitFor(() -> view.status.getText().contains(" in "));
            return null;
        });
        line("  found", onEdt(() -> view.status.getText()));
        Thread.sleep(1000);
        time("paint side bar (search results)", 50, () -> {
            paint(SideBar.get());
            return null;
        });
        onEdt(() -> {
            SideBar.searchFor("");
            SideBar.show("explorer", false);
            return null;
        });
    }
}
