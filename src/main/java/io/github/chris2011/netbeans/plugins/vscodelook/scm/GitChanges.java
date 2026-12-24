package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.netbeans.libs.git.GitClient;
import org.netbeans.libs.git.GitException;
import org.netbeans.libs.git.GitRepository;
import org.netbeans.libs.git.GitStatus;
import org.netbeans.libs.git.progress.ProgressMonitor;
import org.openide.filesystems.FileUtil;

/** Git state and operations of the Source Control view, on the public Git library of NetBeans (SPEC.md 2.5). */
public final class GitChanges {

    /** One row: the file, its path in the repository and the VS Code status letter (M, A, D, U, C). */
    public static final class Entry {
        final File file;
        public final String path;
        public final char letter;

        Entry(File file, String path, char letter) {
            this.file = file;
            this.path = path;
            this.letter = letter;
        }
    }

    /** A repository: root, current branch, staged and unstaged changes. */
    public static final class State {
        final File root;
        final String branch;
        public final List<Entry> staged;
        public final List<Entry> changes;
        /** Instead of the changes: they are still being read, or why they cannot be. Null: read. */
        final String note;
        /** The branch this one is pushed to ("origin/main"), null: none, or not known ({@link #tracking}). */
        String upstream;
        /** Commits only here, commits only there. */
        int ahead;
        int behind;
        /** It is known whether there is an upstream branch. */
        boolean tracking;
        /** Page of the repository on GitHub, or null. */
        String web;
        /** What its branch could get there, or null. */
        PullRequest pullRequest;

        /** Nothing to show anew. */
        boolean sameAs(State o) {
            return root.equals(o.root) && java.util.Objects.equals(note, o.note)
                    && java.util.Objects.equals(upstream, o.upstream) && ahead == o.ahead && behind == o.behind
                    && tracking == o.tracking && java.util.Objects.equals(web, o.web)
                    && String.valueOf(pullRequest).equals(String.valueOf(o.pullRequest)) && branch.equals(o.branch) && same(staged, o.staged) && same(changes, o.changes);
        }

        private static boolean same(List<Entry> a, List<Entry> b) {
            if (a.size() != b.size()) {
                return false;
            }
            for (int i = 0; i < a.size(); i++) {
                if (a.get(i).letter != b.get(i).letter || !a.get(i).path.equals(b.get(i).path)) {
                    return false;
                }
            }
            return true;
        }

        State(File root, String branch, List<Entry> staged, List<Entry> changes) {
            this.root = root;
            this.branch = branch;
            this.staged = staged;
            this.changes = changes;
            this.note = null;
        }

        /** A repository whose changes are not known (yet): it is in the list all the same. */
        State(File root, String branch, String note) {
            this.root = root;
            this.branch = branch;
            this.staged = List.of();
            this.changes = List.of();
            this.note = note;
        }
    }

    private interface Op<T> {
        T run(GitClient client, ProgressMonitor monitor) throws GitException;
    }

    private GitChanges() {
    }

    /** The working tree root containing {@code dir}, or {@code null}. */
    public static File repositoryRoot(File dir) {
        for (File d = dir; d != null; d = d.getParentFile()) {
            if (new File(d, ".git").exists()) {
                return d;
            }
        }
        return null;
    }

    private static <T> T with(File root, Op<T> op) throws GitException {
        GitClient client = GitRepository.getInstance(root).createClient();
        try {
            return op.run(client, new ProgressMonitor.DefaultProgressMonitor());
        } finally {
            client.release();
        }
    }

    /** The branch of the repository containing {@code dir} ("" outside one; short id when detached). Not on the EDT. */
    public static String branchOf(File dir) {
        File root = dir == null ? null : repositoryRoot(dir);
        if (root == null) {
            return "";
        }
        try { // HEAD itself: the Git library knows no branch before its first commit
            String head = Files.readString(headFile(root).toPath()).trim();
            return head.startsWith("ref: ") ? head.substring(5).replaceFirst("^refs/heads/", "")
                    : head.substring(0, Math.min(7, head.length()));
        } catch (IOException ex) {
            return "";
        }
    }

    /** The file that names the branch: in .git, or where the .git file of a worktree or submodule points to. */
    private static File headFile(File root) throws IOException {
        File git = new File(root, ".git");
        if (git.isFile()) {
            git = root.toPath().resolve(Files.readString(git.toPath()).replaceFirst("^gitdir:", "").trim()).toFile();
        }
        return new File(git, "HEAD");
    }

    /** The file that changes on a checkout, for listening; null outside a repository. */
    public static File headOf(File dir) {
        File root = dir == null ? null : repositoryRoot(dir);
        try {
            return root == null ? null : headFile(root);
        } catch (IOException ex) {
            return null;
        }
    }

    static final Comparator<Entry> BY_PATH = Comparator.comparing(e -> e.path, String.CASE_INSENSITIVE_ORDER);

    /** The changes of a repository: from the installed git, else from NetBeans' Git library. Not on the EDT. */
    public static State read(File root) throws GitException {
        State s = GitStatusCommand.read(root);
        if (s == null) {
            s = readWithLibrary(root);
        }
        Map<String, String> pages = webPages(root);
        s.web = webPage(pages);
        s.pullRequest = PullRequest.of(root, s.branch, pages);
        return s;
    }

    /** The GitHub pages of the repository's remotes, by their names. */
    private static Map<String, String> webPages(File root) {
        try {
            File git = headFile(root).getParentFile();
            File common = new File(git, "commondir"); // a worktree has the settings of its repository
            if (common.isFile()) {
                git = git.toPath().resolve(Files.readString(common.toPath()).trim()).normalize().toFile();
            }
            return webPages(Files.readString(new File(git, "config").toPath()));
        } catch (IOException ex) {
            return Map.of();
        }
    }

    private static final java.util.regex.Pattern REMOTE = java.util.regex.Pattern.compile(
            "\\[remote \"([^\"]+)\"\\][^\\[]*?\\n\\s*url\\s*=\\s*(\\S+)");
    private static final java.util.regex.Pattern GITHUB = java.util.regex.Pattern.compile(
            "(?:https://(?:[^@/]+@)?github\\.com/|(?:ssh://)?git@github\\.com[:/])([\\w.-]+)/([\\w.-]+?)(?:\\.git)?/?");

    static Map<String, String> webPages(String config) {
        Map<String, String> pages = new java.util.LinkedHashMap<>();
        for (java.util.regex.Matcher m = REMOTE.matcher(config); m.find();) {
            java.util.regex.Matcher g = GITHUB.matcher(m.group(2));
            if (g.matches()) {
                pages.put(m.group(1), "https://github.com/" + g.group(1) + "/" + g.group(2));
            }
        }
        return pages;
    }

    /** The GitHub page of the repository, or null. Not on the EDT. */
    static String webPage(File root) {
        return webPage(webPages(root));
    }

    /** The one of origin, else the first, or null. */
    static String webPage(Map<String, String> pages) {
        return pages.isEmpty() ? null : pages.getOrDefault("origin", pages.values().iterator().next());
    }

    static State readWithLibrary(File root) throws GitException {
        return with(root, (client, monitor) -> {
            return classify(root, client.getStatus(new File[] {root}, monitor), branchOf(root));
        });
    }

    /** Splits a status map into VS Code's "Staged Changes" and "Changes". */
    static State classify(File root, Map<File, GitStatus> status, String branch) {
        List<Entry> staged = new ArrayList<>();
        List<Entry> changes = new ArrayList<>();
        for (GitStatus s : status.values()) {
            if (s.isFolder()) {
                continue;
            }
            String path = s.getRelativePath();
            if (s.isConflict()) {
                changes.add(new Entry(s.getFile(), path, 'C'));
                continue;
            }
            char index = letter(s.getStatusHeadIndex());
            if (index != 0) {
                staged.add(new Entry(s.getFile(), path, index));
            }
            if (!s.isTracked() && s.getStatusIndexWC() != GitStatus.Status.STATUS_IGNORED) {
                changes.add(new Entry(s.getFile(), path, 'U'));
            } else {
                char wc = letter(s.getStatusIndexWC());
                if (wc != 0) {
                    changes.add(new Entry(s.getFile(), path, wc));
                }
            }
        }
        staged.sort(BY_PATH);
        changes.sort(BY_PATH);
        return new State(root, branch, staged, changes);
    }

    private static char letter(GitStatus.Status s) {
        if (s == GitStatus.Status.STATUS_ADDED) {
            return 'A';
        }
        if (s == GitStatus.Status.STATUS_REMOVED) {
            return 'D';
        }
        if (s == GitStatus.Status.STATUS_MODIFIED) {
            return 'M';
        }
        return 0;
    }

    public static void stage(File root, List<File> files) throws GitException {
        with(root, (client, monitor) -> {
            List<File> deleted = new ArrayList<>();
            List<File> present = new ArrayList<>();
            for (File f : files) {
                (f.exists() ? present : deleted).add(f);
            }
            if (!present.isEmpty()) {
                client.add(present.toArray(new File[0]), monitor);
            }
            if (!deleted.isEmpty()) {
                client.remove(deleted.toArray(new File[0]), true, monitor); // stage the deletion
            }
            return null;
        });
    }

    static void unstage(File root, List<File> files) throws GitException {
        with(root, (client, monitor) -> {
            client.reset(files.toArray(new File[0]), "HEAD", false, monitor);
            return null;
        });
    }

    /** Throws away working tree changes: tracked files go back to the index, untracked files are deleted. */
    static void discard(File root, Entry entry) throws GitException, IOException {
        if (entry.letter == 'U') {
            Files.deleteIfExists(entry.file.toPath());
            return;
        }
        with(root, (client, monitor) -> {
            client.checkout(new File[] {entry.file}, null, false, monitor);
            return null;
        });
    }

    /** What an untracked file can be ignored by: itself, all files with its extension, its folder. */
    static List<String> ignorePatterns(String path) {
        List<String> out = new ArrayList<>(List.of("/" + escape(path)));
        int slash = path.lastIndexOf('/');
        String name = path.substring(slash + 1);
        int dot = name.lastIndexOf('.');
        if (dot > 0 && dot < name.length() - 1) {
            out.add("*" + escape(name.substring(dot)));
        }
        if (slash > 0) {
            out.add(ignoreFolder(path.substring(0, slash)));
        }
        return out;
    }

    static String ignoreFolder(String path) {
        return "/" + escape(path) + "/";
    }

    /** Characters that mean something in a pattern. */
    private static String escape(String path) {
        return path.replaceAll("[\\\\\\[\\]*?]", "\\\\$0").replaceAll(" $", "\\\\ ");
    }

    /** Adds a line to the .gitignore of the repository, the rest of the file stays as it is. */
    static void ignore(File root, String pattern) throws IOException {
        File file = new File(root, ".gitignore");
        String before = file.exists() ? Files.readString(file.toPath(), StandardCharsets.ISO_8859_1) : ""; // any encoding
        String end = before.contains("\r\n") ? "\r\n" : "\n";
        Files.writeString(file.toPath(), (before.isEmpty() || before.endsWith("\n") ? "" : end) + pattern + end,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        FileUtil.refreshFor(file); // an open editor, NetBeans' own Git status
    }

    /** Commits the index; with {@code all} first stages every change (VS Code "smart commit"). */
    public static void commit(State state, String message, boolean all) throws GitException {
        if (all) {
            List<File> files = new ArrayList<>();
            state.changes.forEach(e -> files.add(e.file));
            stage(state.root, files);
        }
        with(state.root, (client, monitor) -> client.commit(new File[0], message, null, null, monitor));
    }

    /** The file as it is in HEAD, empty if it is new. */
    static String headContent(File root, File file) throws GitException {
        return with(root, (client, monitor) -> {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try {
                client.catFile(file, "HEAD", out, monitor);
            } catch (GitException.MissingObjectException ex) {
                return "";
            }
            return out.toString(StandardCharsets.UTF_8);
        });
    }
}
