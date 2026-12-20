package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import javax.swing.DefaultListModel;
import javax.swing.JList;
import org.junit.Assume;
import org.junit.Test;

/** Lanes of the commit graph: branches, merges, and what git tells about a real repository. */
public class GitGraphTest {

    private static GitGraph.Commit commit(String id, String... parents) {
        GitGraph.Commit c = new GitGraph.Commit(GitGraph.Kind.COMMIT, id, List.of(parents));
        c.subject = id;
        return c;
    }

    /** "id@lane above>below": each lane by the commit it goes to. */
    private static String print(List<GitGraph.Row> rows) {
        return rows.stream().map(r -> r.commit.id + "@" + r.lane + " " + lanes(r.above) + ">" + lanes(r.below))
                .collect(Collectors.joining("\n"));
    }

    private static String lanes(List<GitGraph.Lane> l) {
        return l.stream().map(x -> x.to).collect(Collectors.joining(","));
    }

    @Test
    public void aMergeOpensALaneAndTheForkEndsIt() {
        // m merges b2 into a2; both came from r
        List<GitGraph.Row> rows = GitGraph.rows(List.of(commit("m", "a2", "b2"), commit("b2", "b1"), commit("b1", "r"),
                commit("a2", "r"), commit("r")), null, null);
        assertEquals("m@0 >a2,b2\nb2@1 a2,b2>a2,b1\nb1@1 a2,b1>a2,r\na2@0 a2,r>r,r\nr@0 r,r>", print(rows));
        assertEquals("the branch has a color of its own", false, rows.get(1).color == rows.get(3).color);
        assertEquals("both lanes end in the fork", "[-1, -1]", java.util.Arrays.toString(rows.get(4).next));
    }

    @Test
    public void severalBranchesSideBySide() {
        List<GitGraph.Row> rows = GitGraph.rows(List.of(commit("a", "r"), commit("b", "r"), commit("c", "r"), commit("r")), null, null);
        assertEquals("a@0 >r\nb@1 r>r,r\nc@2 r,r>r,r,r\nr@0 r,r,r>", print(rows));
        List<GitGraph.Row> octopus = GitGraph.rows(List.of(commit("m", "a", "b", "c"), commit("c"), commit("b"), commit("a")), null, null);
        assertEquals("m@0 >a,b,c\nc@2 a,b,c>a,b\nb@1 a,b>a\na@0 a>", print(octopus));
    }

    /** As in VS Code: blue down to the remote branch, then purple. */
    @Test
    public void colorsOfTheBranchAndItsRemote() {
        GitGraph.Commit head = commit("h", "o");
        head.head = true;
        head.refs = List.of("refs/heads/main");
        GitGraph.Commit pushed = commit("p", "q");
        pushed.refs = List.of("refs/remotes/origin/main");
        List<GitGraph.Row> rows = GitGraph.rows(List.of(head, commit("o", "p"), pushed, commit("q")), "refs/heads/main",
                "refs/remotes/origin/main");
        assertEquals("[0, 0, 1, 1]", rows.stream().map(r -> r.color).collect(Collectors.toList()).toString());
    }

    private static void git(File dir, String... args) throws Exception {
        List<String> c = new ArrayList<>(List.of("git", "-c", "user.name=Test", "-c", "user.email=t@example.invalid", "-c",
                "commit.gpgsign=false"));
        c.addAll(List.of(args));
        ProcessBuilder b = new ProcessBuilder(c).directory(dir).redirectErrorStream(true);
        Process p = b.start();
        String out = new String(p.getInputStream().readAllBytes());
        assertEquals(String.join(" ", args) + "\n" + out, 0, p.waitFor());
    }

    private static void commitFile(File dir, String file, String message) throws Exception {
        Files.writeString(new File(dir, file).toPath(), message);
        git(dir, "add", "-A");
        git(dir, "commit", "-q", "-m", message);
    }

    @Test
    public void realRepository() throws Exception {
        Assume.assumeTrue(GitStatusCommand.available());
        File dir = Files.createTempDirectory("graph").toFile();
        File remote = Files.createTempDirectory("graph-remote").toFile();
        git(remote, "init", "-q", "--bare", "-b", "main");
        git(dir, "init", "-q", "-b", "main");
        commitFile(dir, "a.txt", "feat: start \u2013 \u00e4\u00f6\u00fc");
        git(dir, "tag", "v1");
        commitFile(dir, "a.txt", "feat: second");
        git(dir, "switch", "-q", "-c", "feature");
        commitFile(dir, "f.txt", "feature: one");
        commitFile(dir, "f.txt", "feature: two");
        git(dir, "switch", "-q", "main");
        commitFile(dir, "b.txt", "fix: on main");
        git(dir, "merge", "-q", "--no-ff", "-m", "Merge branch 'feature'", "feature");
        git(dir, "remote", "add", "origin", remote.getPath());
        git(dir, "push", "-q", "-u", "origin", "main");
        commitFile(dir, "c.txt", "feat: not pushed yet");
        git(dir, "switch", "-q", "-c", "experiment", "v1");
        commitFile(dir, "e.txt", "experiment: another way");
        git(dir, "switch", "-q", "main");

        GitChanges.State s = GitStatusCommand.read(dir);
        assertEquals("origin/main", s.upstream);
        GitLog auto = GitLog.read(dir, s.upstream, false, 100);
        List<GitGraph.Row> rows = GitGraph.rows(auto.withChanges(s.ahead, s.behind), auto.branch, auto.upstream);
        String subjects = rows.stream().map(r -> r.lane + " " + r.commit.subject).collect(Collectors.joining("; "));
        assertTrue(subjects, subjects.startsWith("0 Outgoing Changes; 0 feat: not pushed yet; 0 Merge branch 'feature'; "));
        assertTrue("the merged branch beside it: " + subjects, subjects.contains("1 feature: one"));
        assertTrue(subjects, subjects.endsWith("0 feat: start \u2013 \u00e4\u00f6\u00fc"));
        assertFalse("not of this branch: " + subjects, subjects.contains("experiment"));
        GitLog all = GitLog.read(dir, s.upstream, true, 100);
        assertTrue(all.commits.stream().anyMatch(c -> c.subject.startsWith("experiment") && c.refs.contains("refs/heads/experiment")));
        assertTrue(all.commits.stream().anyMatch(c -> c.refs.contains("refs/tags/v1")));
        assertTrue("older ones", GitLog.read(dir, s.upstream, false, 2).more);
        GitGraph.Commit merge = auto.commits.get(1);
        assertEquals("against the first parent", "[f.txt A]", GitLog.files(dir, merge.id).stream()
                .map(e -> e.path + " " + e.letter).collect(Collectors.toList()).toString());
        assertEquals("feature: two", GitLog.content(dir, merge.id, "f.txt"));
        assertEquals("", GitLog.content(dir, merge.id, "none.txt"));

        // a picture to look at: build/graph.png
        rows = GitGraph.rows(all.withChanges(s.ahead, s.behind), all.branch, all.upstream);
        DefaultListModel<GraphRow.Item> model = new DefaultListModel<>();
        for (GitGraph.Row r : rows) {
            r.commit.author = r.commit.author.equals("Test") ? "Test Author" : r.commit.author;
            model.addElement(new GraphRow.Item(r, null));
            if (r.commit.id.equals(merge.id)) {
                GitLog.files(dir, merge.id).forEach(f -> model.addElement(new GraphRow.Item(r, f)));
            }
        }
        JList<GraphRow.Item> list = new JList<>(model);
        list.setCellRenderer(new GraphRow());
        list.setBackground(new Color(0x181818));
        list.setForeground(new Color(0xCCCCCC));
        list.setSelectionBackground(new Color(0x04395E));
        list.setSelectionForeground(Color.WHITE);
        list.setFixedCellHeight(24);
        list.setSelectedIndex(3);
        list.setSize(new Dimension(420, 24 * model.size()));
        list.doLayout();
        BufferedImage img = new BufferedImage(840, 48 * model.size(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.scale(2, 2);
        list.paint(g);
        g.dispose();
        javax.imageio.ImageIO.write(img, "png", new File("build", "graph.png"));
        int file = 0; // commits of the same second have no fixed order
        while (model.get(file).file == null) {
            file++;
        }
        assertEquals("f.txt", model.get(file).file.path);
        for (int lane = 0; lane < 2; lane++) { // the lines go on beside the files of a commit
            assertFalse("lane " + lane, img.getRGB(2 * (12 * lane + 8), 48 * file + 24) == list.getBackground().getRGB());
            assertFalse("lane " + lane, img.getRGB(2 * (12 * lane + 8), 48 * file + 24) == list.getSelectionBackground().getRGB());
        }
    }
}
