package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.project.OpenProjectAction;
import io.github.chris2011.netbeans.plugins.vscodelook.scm.GitChanges;
import io.github.chris2011.netbeans.plugins.vscodelook.scm.ScmOpen;
import io.github.chris2011.netbeans.plugins.vscodelook.scm.ScmView;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar;
import io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalPanel;
import io.github.chris2011.netbeans.plugins.vscodelook.terminal.TerminalSession;
import java.awt.Component;
import java.awt.Container;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.swing.JTree;
import javax.swing.tree.DefaultMutableTreeNode;
import org.netbeans.api.project.Project;
import org.netbeans.api.project.ui.OpenProjects;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.windows.TopComponent;

/** E2E: Git used in the terminal is noticed by Source Control and by NetBeans' own Git support. */
final class GitSteps extends E2ESupport {

    private static final String FILE = "notes.txt";

    /** Each command, the letter of the file in Source Control after it, and what NetBeans says about the file. */
    Boolean gitInTheTerminal() throws Exception {
        File dir = new File(projectB().getParentFile(), "gitshell");
        dir.mkdirs();
        Files.writeString(new File(dir, "pom.xml").toPath(), "<project xmlns=\"http://maven.apache.org/POM/4.0.0\">"
                + "<modelVersion>4.0.0</modelVersion><groupId>e2e</groupId><artifactId>gitshell</artifactId>"
                + "<version>1</version><packaging>pom</packaging></project>");
        Files.writeString(new File(dir, FILE).toPath(), "one\n");
        for (String c : new String[] {"init -b main", "add .", "-c user.name=e2e -c user.email=e2e@example.org commit -m one"}) {
            List<String> command = new ArrayList<>(List.of("git"));
            command.addAll(List.of(c.split(" ")));
            Process p = new ProcessBuilder(command).directory(dir).redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            if (p.waitFor() != 0) {
                throw new AssertionError("git " + c);
            }
        }
        FileUtil.refreshFor(dir);
        FileObject file = FileUtil.toFileObject(new File(dir, FILE));
        Project project = OpenProjectAction.findProject(dir);
        Settings.prefs().put("scm.selectedRepository", dir.getPath()); // others may be open, too
        OpenProjects.getDefault().open(new Project[] {project}, false);
        SideBar.show("scm", false);
        TerminalPanel.openIn(dir);
        TerminalPanel panel = onEdt(TerminalPanel::get);
        StringBuilder all = new StringBuilder();
        boolean failed = false;
        try {
            if (!waitFor(() -> in(panel, dir) != null && in(panel, dir).screenText().contains(dir.getName()))) {
                throw new AssertionError("no terminal");
            }
            TerminalSession s = onEdt(() -> in(panel, dir));
            String as = "git -c user.name=e2e -c user.email=e2e@example.org ";
            String[][] commands = {
                {"echo two>> " + FILE, "M", "modified"},
                {as + "commit -am two", "", ""},
                {"git reset --soft HEAD~1", "M", "modified"},
                {as + "commit -m three", "", ""},
                {"echo two>> " + FILE, "M", "modified"},
                {"git checkout -- " + FILE, "", ""},
                {"git rm --cached " + FILE, "D", ""},
                {"git add .", "", ""},
            };
            for (String[] c : commands) {
                long start = System.nanoTime();
                s.send(c[0] + (File.separatorChar == '\\' ? "\r" : "\n"));
                String ours = soon(() -> onEdt(() -> letter(ScmView.instance().changesPanel)), l -> l.equals(c[1]));
                long oursAt = (System.nanoTime() - start) / 1_000_000;
                String color = c[2].isEmpty() ? "" : hex("nb.versioning." + c[2] + ".color");
                String theirs = soon(() -> file.getFileSystem().getDecorator().annotateNameHtml(FILE, Collections.singleton(file)),
                        h -> color.isEmpty() ? h == null || !h.contains("color=") : String.valueOf(h).contains(color));
                long theirsAt = (System.nanoTime() - start) / 1_000_000;
                failed |= !ours.equals(c[1]) || !(color.isEmpty() ? theirs == null || !theirs.contains("color=")
                        : String.valueOf(theirs).contains(color));
                all.append('\n').append(c[0]).append(": ").append(oursAt).append(" ms ").append(ours).append(ours.equals(c[1]) ? "" : " NOT " + c[1])
                        .append(", NetBeans ").append(theirsAt).append(" ms ").append(theirs).append(" for ").append(color);
            }
            // nothing reads forever: reading the status does not count as a change
            Thread.sleep(3000); // the last command ends
            long index = new File(dir, ".git/index").lastModified();
            Thread.sleep(6000);
            boolean quiet = index == new File(dir, ".git/index").lastModified();
            Files.writeString(new File(new File(System.getProperty(E2EScenario.PROP)).getParentFile(), "git-times.txt").toPath(),
                    all.toString());
            if (failed || !quiet) {
                throw new AssertionError("quiet afterwards: " + quiet + all + "\n" + s.screenText());
            }
            return true;
        } finally {
            onEdt(() -> {
                panel.killAll();
                panel.close();
                return null;
            });
            OpenProjects.getDefault().close(new Project[] {project});
            Settings.prefs().remove("scm.selectedRepository");
        }
    }

    /** One tab for each file however often one goes to and fro; it shows what the file has become. */
    Boolean oneDiffTabForEachFile() throws Exception {
        File dir = new File(projectB().getParentFile(), "gitshell");
        File one = new File(dir, "pom.xml");
        File two = new File(dir, FILE);
        if (!new File(dir, ".git").exists()) {
            return null;
        }
        Files.writeString(one.toPath(), Files.readString(one.toPath()).replace("<version>1<", "<version>2<").replace("<packaging>", "\n<packaging>"));
        Files.writeString(two.toPath(), "a new line\n");
        GitChanges.State state = GitChanges.read(dir);
        for (int i = 0; i < 3; i++) {
            for (File f : new File[] {one, two}) {
                onEdt(() -> {
                    ScmOpen.diff(dir, entry(state, f));
                    return null;
                });
                String title = f.getName() + " (Working Tree)";
                if (!waitFor(() -> title.equals(TopComponent.getRegistry().getActivated().getDisplayName()))) {
                    throw new AssertionError("not in front: " + title);
                }
            }
        }
        java.util.List<TopComponent> tabs = onEdt(() -> TopComponent.getRegistry().getOpened().stream()
                .filter(t -> String.valueOf(t.getDisplayName()).matches("(pom.xml|" + FILE + ") \\(Working Tree\\)")).collect(java.util.stream.Collectors.toList()));
        TopComponent last = onEdt(() -> TopComponent.getRegistry().getActivated());
        Component before = last.getComponent(0);
        Files.writeString(two.toPath(), "another line and more\n");
        onEdt(() -> {
            ScmOpen.diff(dir, entry(state, two));
            return null;
        });
        boolean fresh = waitFor(() -> last.getComponentCount() == 1 && last.getComponent(0) != before);
        Thread.sleep(1500);
        snapshot("diff-" + (io.github.chris2011.netbeans.plugins.vscodelook.common.Colors.isDark() ? "dark" : "light") + ".png");
        onEdt(() -> {
            tabs.forEach(TopComponent::close);
            return null;
        });
        if (tabs.size() != 2 || !fresh) {
            throw new AssertionError(tabs.size() + " tabs, shows the change since: " + fresh);
        }
        return true;
    }

    /** The value once it is accepted, or the last one after 12 seconds. */
    private static String soon(java.util.concurrent.Callable<String> value, java.util.function.Predicate<String> ok) throws Exception {
        long end = System.nanoTime() + 12_000_000_000L;
        String last = value.call();
        while (!ok.test(last) && System.nanoTime() < end) {
            Thread.sleep(100);
            last = value.call();
        }
        return last;
    }

    private static TerminalSession in(TerminalPanel panel, File dir) {
        return panel.sessions().stream().filter(s -> dir.equals(s.cwd)).findFirst().orElse(null);
    }

    private static GitChanges.Entry entry(GitChanges.State state, File file) {
        return state.changes.stream().filter(e -> e.path.equals(file.getName())).findFirst().orElseThrow();
    }

    private static String hex(String key) {
        return String.format("#%06x", javax.swing.UIManager.getColor(key).getRGB() & 0xFFFFFF);
    }

    /** The letter of the file in the lists of changes; "" when it is not there. */
    private static String letter(Container in) {
        for (Component c : in.getComponents()) {
            if (c instanceof JTree && ((JTree) c).getModel().getRoot() instanceof DefaultMutableTreeNode) {
                for (Object n : Collections.list(((DefaultMutableTreeNode) ((JTree) c).getModel().getRoot()).depthFirstEnumeration())) {
                    Object o = ((DefaultMutableTreeNode) n).getUserObject();
                    if (o instanceof GitChanges.Entry && ((GitChanges.Entry) o).path.equals(FILE)) {
                        return String.valueOf(((GitChanges.Entry) o).letter);
                    }
                }
            } else if (c instanceof Container) {
                String found = letter((Container) c);
                if (!found.isEmpty()) {
                    return found;
                }
            }
        }
        return "";
    }
}
