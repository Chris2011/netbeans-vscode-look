package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The commits of the graph, read with the installed {@code git}. */
final class GitLog {

    final List<GitGraph.Commit> commits;
    /** Full name of the checked out branch and its remote branch; null: none. */
    final String branch;
    final String upstream;
    /** There are older ones. */
    final boolean more;

    private GitLog(List<GitGraph.Commit> commits, String branch, String upstream, boolean more) {
        this.commits = commits;
        this.branch = branch;
        this.upstream = upstream;
        this.more = more;
    }

    /** The newest commits of the branch and its remote branch, or ({@code all}) of every branch. Not on the EDT. */
    static GitLog read(File root, String upstream, boolean all, int limit) throws IOException {
        List<String> args = new ArrayList<>(List.of("log", "--topo-order", "--decorate=full", "-n", String.valueOf(limit + 1),
                "--format=%H%x00%P%x00%an%x00%at%x00%D%x00%s%x1e"));
        String remote = upstream == null ? null : "refs/remotes/" + upstream;
        if (all) {
            args.addAll(List.of("HEAD", "--branches", "--remotes", "--tags"));
        } else {
            args.add("HEAD");
            if (remote != null) {
                args.add(remote);
            }
        }
        args.add("--");
        return parse(GitStatusCommand.output(root, args.toArray(new String[0])), remote, limit);
    }

    static GitLog parse(String out, String upstream, int limit) {
        List<GitGraph.Commit> commits = new ArrayList<>();
        String branch = null;
        boolean more = false;
        for (String record : out.split("\u001e")) {
            String[] f = record.replaceFirst("^\\s+", "").split("\0", -1);
            if (f.length < 6) {
                continue;
            }
            if (commits.size() == limit) {
                more = true;
                break;
            }
            GitGraph.Commit c = new GitGraph.Commit(GitGraph.Kind.COMMIT, f[0],
                    f[1].isBlank() ? List.of() : Arrays.asList(f[1].split(" ")));
            c.author = f[2];
            c.time = f[3].isEmpty() ? 0 : Long.parseLong(f[3]) * 1000;
            c.subject = f[5];
            c.refs = new ArrayList<>();
            for (String ref : f[4].split(", ")) {
                if (ref.startsWith("HEAD")) {
                    c.head = true;
                    ref = ref.startsWith("HEAD -> ") ? ref.substring(8) : "";
                    branch = ref.isEmpty() ? null : ref;
                }
                ref = ref.startsWith("tag: ") ? ref.substring(5) : ref;
                if (!ref.isEmpty() && !ref.endsWith("/HEAD")) {
                    c.refs.add(ref);
                }
            }
            commits.add(c);
        }
        return new GitLog(commits, branch, upstream, more);
    }

    /** With a row above the checked out commit for commits to push, and above the remote one for commits to pull. */
    List<GitGraph.Commit> withChanges(int ahead, int behind) {
        List<GitGraph.Commit> out = new ArrayList<>();
        for (GitGraph.Commit c : commits) {
            if (c.head && ahead > 0) {
                out.add(change(GitGraph.Kind.OUTGOING, "outgoing", "Outgoing Changes", branch, c));
            }
            if (behind > 0 && upstream != null && c.refs.contains(upstream)) {
                out.add(change(GitGraph.Kind.INCOMING, "incoming", "Incoming Changes", upstream, c));
            }
            out.add(c);
        }
        return out;
    }

    private static GitGraph.Commit change(GitGraph.Kind kind, String id, String subject, String ref, GitGraph.Commit above) {
        GitGraph.Commit c = new GitGraph.Commit(kind, id, List.of(above.id));
        c.subject = subject;
        c.author = shortName(ref);
        return c;
    }

    static String shortName(String ref) {
        return ref == null ? "" : ref.replaceFirst("^refs/(heads|remotes|tags)/", "");
    }

    /** The files of a commit, compared with its first parent. Not on the EDT. */
    static List<GitChanges.Entry> files(File root, String commit) throws IOException {
        String[] f = GitStatusCommand.output(root, "show", "-m", "--first-parent", "--no-renames", "--name-status", "--format=",
                "-z", commit).split("\0");
        List<GitChanges.Entry> out = new ArrayList<>();
        for (int i = 0; i + 1 < f.length; i += 2) {
            String letter = f[i].strip();
            out.add(new GitChanges.Entry(new File(root, f[i + 1]), f[i + 1], letter.isEmpty() ? 'M' : letter.charAt(0)));
        }
        out.sort(GitChanges.BY_PATH);
        return out;
    }

    /** A file as it was in a commit; "" where it is not there. */
    static String content(File root, String commit, String path) {
        try {
            return GitStatusCommand.output(root, "show", commit + ":" + path);
        } catch (IOException ex) {
            return "";
        }
    }
}
