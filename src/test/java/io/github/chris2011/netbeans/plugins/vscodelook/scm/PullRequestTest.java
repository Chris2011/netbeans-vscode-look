package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.file.Files;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** Which branch gets a pull request, in a real repository; its remote branches are made by hand. */
public class PullRequestTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();
    private File root;

    @Before
    public void setUp() throws Exception {
        Assume.assumeTrue(GitStatusCommand.available());
        root = folder.newFolder("repo");
        git("init", "-q", "-b", "main");
        git("remote", "add", "origin", "https://github.com/me/repo.git");
        commit("one");
        git("update-ref", "refs/remotes/origin/main", "HEAD");
        git("symbolic-ref", "refs/remotes/origin/HEAD", "refs/remotes/origin/main");
    }

    private void git(String... args) throws Exception {
        String[] all = new String[args.length + 6];
        System.arraycopy(new String[] {"-c", "user.name=T", "-c", "user.email=t@example.invalid", "-c", "commit.gpgsign=false"}, 0, all, 0, 6);
        System.arraycopy(args, 0, all, 6, args.length);
        GitStatusCommand.run(root, all);
    }

    private void commit(String message) throws Exception {
        git("commit", "-q", "--allow-empty", "-m", message);
    }

    private PullRequest now() throws Exception {
        return GitChanges.read(root).pullRequest;
    }

    @Test
    public void notForTheMainBranch() throws Exception {
        assertNull(now());
        commit("not pushed");
        assertNull("also with commits to push", now());
    }

    @Test
    public void forABranchWithCommits() throws Exception {
        git("switch", "-q", "-c", "feature/a#1");
        assertNull("nothing to merge yet", now());
        commit("two");
        commit("three");
        PullRequest p = now();
        assertEquals("feature/a#1 \u2192 main, 2 commits, not published", p.toString());
        assertEquals("https://github.com/me/repo/compare/main...feature/a%231?expand=1", p.url);
        assertFalse(p.published);
        git("update-ref", "refs/remotes/origin/feature/a#1", "HEAD");
        assertTrue(now().published);
        git("update-ref", "refs/remotes/origin/main", "HEAD");
        assertNull("merged", now());
    }

    @Test
    public void intoTheBranchItSplitOff() throws Exception {
        git("switch", "-q", "-c", "develop");
        commit("on develop");
        git("update-ref", "refs/remotes/origin/develop", "HEAD");
        assertEquals("develop \u2192 main, 1 commit", now().toString());
        git("switch", "-q", "-c", "feature");
        commit("feature");
        assertEquals("feature \u2192 develop, 1 commit, not published", now().toString());
        git("switch", "-q", "main");
        git("switch", "-q", "-c", "hotfix");
        commit("hotfix");
        assertEquals("the default branch when both are as near", "hotfix \u2192 main, 1 commit, not published", now().toString());
    }

    @Test
    public void developAsDefaultBranch() throws Exception {
        git("update-ref", "refs/remotes/origin/develop", "HEAD");
        git("symbolic-ref", "refs/remotes/origin/HEAD", "refs/remotes/origin/develop");
        commit("release");
        assertNull("main never", now());
        git("switch", "-q", "-c", "develop");
        assertNull("the default branch never", now());
    }

    @Test
    public void withoutRemoteHeadDetachedAndElsewhere() throws Exception {
        git("symbolic-ref", "--delete", "refs/remotes/origin/HEAD");
        git("switch", "-q", "-c", "feature");
        commit("two");
        assertEquals("feature \u2192 main, 1 commit, not published", now().toString());
        git("checkout", "-q", "--detach");
        assertNull("no branch", now());
        git("switch", "-q", "feature");
        git("remote", "set-url", "origin", "https://gitlab.com/me/repo.git");
        assertNull("not on GitHub", now());
    }

    @Test
    public void forkAndWorktree() throws Exception {
        git("remote", "add", "upstream", "git@github.com:them/repo.git");
        git("update-ref", "refs/remotes/upstream/main", "HEAD");
        File tree = new File(folder.getRoot(), "tree");
        git("worktree", "add", "-q", "-b", "fix", tree.getPath());
        root = tree;
        commit("fix");
        PullRequest p = now();
        assertEquals("fix \u2192 main, 1 commit, not published", p.toString());
        assertEquals("https://github.com/them/repo/compare/main...me:fix?expand=1", p.url);
        assertEquals("origin", p.remote);
        assertTrue(Files.isRegularFile(new File(tree, ".git").toPath()));
    }
}
