package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.util.List;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.netbeans.libs.git.GitClient;
import org.netbeans.libs.git.GitRepository;
import org.netbeans.libs.git.progress.ProgressMonitor;

/** Status split, stage, unstage, discard and commit against a real temporary repository (SPEC.md 2.5). */
public class GitChangesTest {

    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    private static String letters(List<GitChanges.Entry> entries) {
        StringBuilder sb = new StringBuilder();
        entries.forEach(e -> sb.append(e.path).append('=').append(e.letter).append(' '));
        return sb.toString().trim();
    }

    @Test
    public void stageCommitModifyUnstageDiscard() throws Exception {
        File root = tmp.newFolder("repo");
        GitClient client = GitRepository.getInstance(root).createClient();
        try {
            client.init(new ProgressMonitor.DefaultProgressMonitor());
        } finally {
            client.release();
        }
        File a = new File(root, "a.txt");
        Files.writeString(a.toPath(), "one\n");
        assertEquals(root, GitChanges.repositoryRoot(new File(root, "sub/dir")));

        GitChanges.State s = GitChanges.read(root);
        assertEquals("a.txt=U", letters(s.changes));
        assertTrue(s.staged.isEmpty());

        GitChanges.stage(root, List.of(a));
        s = GitChanges.read(root);
        assertEquals("a.txt=A", letters(s.staged));
        assertTrue(s.changes.isEmpty());

        GitChanges.commit(s, "first", false);
        s = GitChanges.read(root);
        assertTrue(s.staged.isEmpty() && s.changes.isEmpty());
        assertFalse(s.branch.isEmpty());
        assertEquals("one\n", GitChanges.headContent(root, a));

        Files.writeString(a.toPath(), "two\n");
        s = GitChanges.read(root);
        assertEquals("a.txt=M", letters(s.changes));

        GitChanges.stage(root, List.of(a));
        GitChanges.unstage(root, List.of(a));
        s = GitChanges.read(root);
        assertTrue("unstaged again", s.staged.isEmpty());
        assertEquals("a.txt=M", letters(s.changes));

        GitChanges.discard(root, s.changes.get(0));
        assertEquals("one\n", Files.readString(a.toPath()));

        File b = new File(root, "b.txt");
        Files.writeString(b.toPath(), "new\n");
        GitChanges.commit(GitChanges.read(root), "smart commit stages all", true);
        assertTrue(GitChanges.read(root).changes.isEmpty());
    }

    /** Every pattern offered ignores the file, whatever is in its name, and leaves what was in .gitignore. */
    @Test
    public void ignores() throws Exception {
        assertEquals(List.of("/a.log", "*.log"), GitChanges.ignorePatterns("a.log"));
        assertEquals(List.of("/x/y/a.log", "*.log", "/x/y/"), GitChanges.ignorePatterns("x/y/a.log"));
        assertEquals("no extension", List.of("/.env"), GitChanges.ignorePatterns(".env"));
        File root = tmp.newFolder("ignore");
        GitClient client = GitRepository.getInstance(root).createClient();
        try {
            client.init(new ProgressMonitor.DefaultProgressMonitor());
        } finally {
            client.release();
        }
        String path = "b [1]/#!c d.t[x]t";
        File file = new File(root, path);
        assertTrue(file.getParentFile().mkdirs());
        Files.writeString(file.toPath(), "x");
        Files.writeString(new File(root, "b 1.txt").toPath(), "x");
        File gitignore = new File(root, ".gitignore");
        String before = "# mine\r\n/other"; // the last line has no end
        for (String pattern : GitChanges.ignorePatterns(path)) {
            Files.writeString(gitignore.toPath(), before);
            assertEquals(".gitignore=U b 1.txt=U " + path + "=U", letters(GitChanges.read(root).changes));
            GitChanges.ignore(root, pattern);
            assertEquals(before + "\r\n" + pattern + "\r\n", Files.readString(gitignore.toPath()));
            assertEquals(pattern, ".gitignore=U b 1.txt=U", letters(GitChanges.read(root).changes));
        }
        Files.delete(gitignore.toPath());
        GitChanges.ignore(root, "/b 1.txt");
        assertEquals("/b 1.txt\n", Files.readString(gitignore.toPath()));
    }

    /** What git prints becomes the same rows as NetBeans' library gives. */
    @Test
    public void statusOfTheInstalledGit() throws Exception {
        File root = tmp.newFolder("status");
        GitChanges.State s = GitStatusCommand.parse(root, "M  staged.txt\0 M src/b c.txt\0MM both.txt\0A  new.txt\0 D gone.txt\0"
                + "?? \u00e4.txt\0?? nested/\0UU conflict.txt\0", "main");
        assertEquals("both.txt=M new.txt=A staged.txt=M", letters(s.staged));
        assertEquals("both.txt=M conflict.txt=C gone.txt=D src/b c.txt=M \u00e4.txt=U", letters(s.changes));
        assertEquals("", letters(GitStatusCommand.parse(root, "", "main").changes));

        GitClient client = GitRepository.getInstance(root).createClient();
        try {
            client.init(new ProgressMonitor.DefaultProgressMonitor());
        } finally {
            client.release();
        }
        File a = new File(root, "a.txt");
        Files.writeString(a.toPath(), "one\n");
        Files.writeString(new File(root, "gone.txt").toPath(), "x\n");
        GitChanges.stage(root, List.of(a, new File(root, "gone.txt")));
        GitChanges.commit(GitChanges.read(root), "first", false);
        Files.writeString(a.toPath(), "two\n");
        Files.delete(new File(root, "gone.txt").toPath());
        new File(root, "sub").mkdir();
        Files.writeString(new File(root, "sub/\u00fc.txt").toPath(), "x");
        GitChanges.stage(root, List.of(a));
        Files.writeString(a.toPath(), "three\n");
        GitChanges.State git = GitStatusCommand.read(root);
        org.junit.Assume.assumeTrue("git is installed", git != null);
        GitChanges.State library = GitChanges.readWithLibrary(root);
        assertEquals(letters(library.staged), letters(git.staged));
        assertEquals(letters(library.changes), letters(git.changes));
        assertEquals("a.txt=M gone.txt=D sub/\u00fc.txt=U", letters(git.changes));
    }

    @Test
    public void upstreamAndGitHubPage() {
        File root = new File("/repo");
        GitChanges.State s = GitStatusCommand.parse(root, "## main...origin/main [ahead 10, behind 1]\0 M a\0M  b\0", "main");
        assertEquals("origin/main 10 1", s.upstream + " " + s.ahead + " " + s.behind);
        assertEquals("main*+", RepositoryRow.branchText(s));
        assertEquals("1\u2193 10\u2191", RepositoryRow.syncText(s));
        s = GitStatusCommand.parse(root, "## feature/a.b...origin/feature/a.b\0", "feature/a.b");
        assertEquals("origin/feature/a.b", s.upstream);
        assertEquals("", RepositoryRow.syncText(s));
        s = GitStatusCommand.parse(root, "## dev...origin/dev [behind 3]\0", "dev");
        assertEquals("0 3", s.ahead + " " + s.behind);
        for (String none : new String[] {"## main\0", "## old...origin/old [gone]\0", "## No commits yet on main\0", "## HEAD (no branch)\0"}) {
            s = GitStatusCommand.parse(root, none, "main");
            assertTrue(none, s.upstream == null && s.tracking);
        }
        assertEquals("https://github.com/o/r.x", GitChanges.webPage(GitChanges.webPages("[core]\n\tbare = false\n[remote \"up\"]\n\turl = https://github.com/u/r.git\n"
                + "[remote \"origin\"]\n\turl = git@github.com:o/r.x.git\n\tfetch = +refs\n[branch \"main\"]\n")));
        assertEquals(null, GitChanges.webPage(GitChanges.webPages("[remote \"origin\"]\n\turl = https://gitlab.com/o/r.git\n")));
    }

    /** From HEAD: a branch without commits, a checkout, a checked out commit, a folder inside, a worktree. */
    @Test
    public void branchComesFromHead() throws Exception {
        java.nio.file.Path root = java.nio.file.Files.createTempDirectory("branch");
        java.nio.file.Path head = java.nio.file.Files.createDirectories(root.resolve(".git/worktrees/w")).resolve("../../HEAD").normalize();
        java.nio.file.Path inside = java.nio.file.Files.createDirectories(root.resolve("ide/module"));
        java.nio.file.Files.writeString(head, "ref: refs/heads/feature/new\n");
        assertEquals("feature/new", GitChanges.branchOf(root.toFile()));
        assertEquals("feature/new", GitChanges.branchOf(inside.toFile()));
        assertEquals(head.toFile(), GitChanges.headOf(inside.toFile()));
        java.nio.file.Files.writeString(head, "0a1b2c3d4e5f60718293a4b5c6d7e8f901234567\n");
        assertEquals("0a1b2c3", GitChanges.branchOf(root.toFile()));
        java.nio.file.Path worktree = java.nio.file.Files.createDirectories(root.resolve("w"));
        java.nio.file.Files.writeString(worktree.resolve(".git"), "gitdir: ../.git/worktrees/w\n");
        java.nio.file.Files.writeString(root.resolve(".git/worktrees/w/HEAD"), "ref: refs/heads/fix\n");
        assertEquals("fix", GitChanges.branchOf(worktree.toFile()));
        assertEquals("", GitChanges.branchOf(null));
    }
}
