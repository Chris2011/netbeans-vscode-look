package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import io.github.chris2011.netbeans.plugins.vscodelook.project.ProjectScope;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import javax.swing.SwingUtilities;
import org.junit.Assume;
import org.junit.Test;

/** Many and large repositories: all are listed at once, and none holds up the others. */
public class ManyRepositoriesTest {

    private static File repository(Path in, String name) throws Exception {
        Path git = Files.createDirectories(in.resolve(name).resolve(".git"));
        Files.writeString(git.resolve("HEAD"), "ref: refs/heads/main\n");
        return in.resolve(name).toFile();
    }

    private static boolean waitFor(BooleanSupplier ok) throws Exception {
        for (int i = 0; i < 100; i++) {
            boolean[] now = new boolean[1];
            SwingUtilities.invokeAndWait(() -> now[0] = ok.getAsBoolean());
            if (now[0]) {
                return true;
            }
            Thread.sleep(50);
        }
        return false;
    }

    private static GitChanges.State state(ScmView v, File root) {
        return v.shownStates.stream().filter(s -> s.root.equals(root)).findFirst().orElse(null);
    }

    @Test
    public void listedAtOnceAndALargeOneHoldsUpNothing() throws Exception {
        Assume.assumeFalse("needs a display", java.awt.GraphicsEnvironment.isHeadless());
        Path dir = Files.createTempDirectory("repos");
        File large = repository(dir, "large");
        File small = repository(dir, "small");
        File broken = repository(dir, "broken");
        CountDownLatch done = new CountDownLatch(1);
        ScmView[] v = new ScmView[1];
        SwingUtilities.invokeAndWait(() -> v[0] = new ScmView(ProjectScope.MAIN,
                () -> new LinkedHashSet<>(List.of(large, small, broken)), root -> {
                    if (root.equals(large)) {
                        done.await();
                    } else if (root.equals(broken)) {
                        throw new java.io.IOException("no objects");
                    }
                    return new GitChanges.State(root, "main", List.of(), List.of(new GitChanges.Entry(new File(root, "x"), "x", 'M')));
                }));
        try {
            assertTrue("the small one is read", waitFor(() -> v[0].shownStates.size() == 3 && state(v[0], small).note == null
                    && state(v[0], broken).note.contains("no objects")));
            assertNotNull("the large one is listed while it is read", state(v[0], large).note);
            assertEquals("main", state(v[0], large).branch);
            assertEquals(1, v[0].repositoriesPanel.getComponentCount());
            done.countDown();
            assertTrue(waitFor(() -> state(v[0], large).note == null));
            assertNull(state(v[0], small).note);
        } finally {
            done.countDown();
            v[0].dispose();
        }
    }

    /** Git > Initialize Repository: the project was open before it was a repository. */
    @Test
    public void newRepositoryIsNoticed() throws Exception {
        Assume.assumeFalse("needs a display", java.awt.GraphicsEnvironment.isHeadless());
        File dir = Files.createTempDirectory("repos").toFile();
        org.openide.filesystems.FileObject folder = org.openide.filesystems.FileUtil.toFileObject(
                org.openide.filesystems.FileUtil.normalizeFile(dir));
        ScmView[] v = new ScmView[1];
        SwingUtilities.invokeAndWait(() -> v[0] = new ScmView(ProjectScope.MAIN,
                () -> new File(dir, ".git").exists() ? Set.of(dir) : Set.of(),
                root -> new GitChanges.State(root, "main", List.of(), List.of())));
        try {
            Thread.sleep(500);
            assertTrue(v[0].shownStates.isEmpty());
            folder.createFolder(".git");
            assertTrue(waitFor(() -> v[0].shownStates.size() == 1));
        } finally {
            v[0].dispose();
        }
    }

    /** One watch for a whole working tree, without its generated folders and what reading the status writes. */
    @Test
    public void changesAreNoticedAnywhereInARepository() throws Exception {
        Assume.assumeTrue("only Windows watches a tree", File.separatorChar == '\\');
        File repo = repository(Files.createTempDirectory("repos"), "r");
        Path deep = Files.createDirectories(repo.toPath().resolve("src/a/b"));
        Path build = Files.createDirectories(repo.toPath().resolve("sub/node_modules/x"));
        BlockingQueue<File> changed = new LinkedBlockingQueue<>();
        RepositoryWatch watch = new RepositoryWatch(changed::add);
        try {
            watch.watch(Set.of(repo));
            Files.writeString(build.resolve("index.js"), "x");
            Files.writeString(repo.toPath().resolve(".git/index.lock"), "x");
            assertNull("generated files and locks", changed.poll(700, TimeUnit.MILLISECONDS));
            if (GitStatusCommand.inUse() != null) {
                Files.writeString(repo.toPath().resolve(".git/index"), "x");
                assertEquals("git add", repo, changed.poll(5, TimeUnit.SECONDS));
                Thread.sleep(300);
                changed.clear();
            }
            Files.writeString(deep.resolve("X.java"), "x");
            assertEquals(repo, changed.poll(5, TimeUnit.SECONDS));
            Thread.sleep(300);
            changed.clear();
            Files.writeString(repo.toPath().resolve(".git/HEAD"), "ref: refs/heads/other\n");
            assertEquals("a checkout", repo, changed.poll(5, TimeUnit.SECONDS));
            watch.watch(Set.of());
            Thread.sleep(300);
            changed.clear();
            Files.writeString(deep.resolve("Y.java"), "x");
            assertNull("no longer watched", changed.poll(700, TimeUnit.MILLISECONDS));
        } finally {
            watch.close();
        }
        assertFalse(RepositoryWatch.matters(Path.of("node_modules", "a")));
        assertTrue("git push", RepositoryWatch.matters(Path.of(".git", "refs", "remotes", "origin", "main")));
    }

    /** Only with -Dscm.measure="folder;folder": how long real repositories take (reads only). */
    @Test
    public void measure() throws Exception {
        String dirs = System.getenv("SCM_MEASURE");
        Assume.assumeTrue(dirs != null);
        long start = System.nanoTime();
        List<String> out = Collections.synchronizedList(new ArrayList<>());
        java.util.concurrent.ExecutorService four = java.util.concurrent.Executors.newFixedThreadPool(4);
        Set<File> roots = new LinkedHashSet<>();
        for (String d : dirs.split(";")) {
            File root = new File(d);
            roots.add(root);
            four.submit(() -> {
                long t = System.nanoTime();
                String r;
                try {
                    GitChanges.State s = GitChanges.read(root);
                    r = s.changes.size() + " changes";
                } catch (Exception ex) {
                    r = ex.toString();
                }
                out.add(String.format("%6.1f s %s, done at %.1f s: %s", (System.nanoTime() - t) / 1e9, root,
                        (System.nanoTime() - start) / 1e9, r));
            });
        }
        RepositoryWatch watch = new RepositoryWatch(f -> { });
        long t = System.nanoTime();
        watch.watch(roots);
        out.add("watching all: " + (System.nanoTime() - t) / 1_000_000 + " ms");
        four.shutdown();
        four.awaitTermination(9, TimeUnit.MINUTES);
        watch.close();
        Files.write(Path.of(System.getenv("SCM_MEASURE_OUT")), out);
    }
}
