package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The pull request the checked out branch could get on GitHub. There is one for a branch that split off another and has
 * commits of its own: not for the main branch, a branch without commits yet, or one that is merged.
 */
final class PullRequest {

    private static final Logger LOG = Logger.getLogger(PullRequest.class.getName());
    /** Branches others split off, besides the default branch of the repository. */
    private static final List<String> BASES = List.of("main", "master", "trunk", "develop", "development", "dev");
    /** They are never merged into another one by a pull request. */
    private static final List<String> MAIN = List.of("main", "master", "trunk");

    final String head;
    /** The branch it split off: of several the one with the fewest commits in between. */
    final String base;
    final int commits;
    /** The remote the branch is pushed to. */
    final String remote;
    /** The branch is there already. */
    final boolean published;
    final String url;

    PullRequest(String head, String base, int commits, String remote, boolean published, String url) {
        this.head = head;
        this.base = base;
        this.commits = commits;
        this.remote = remote;
        this.published = published;
        this.url = url;
    }

    @Override
    public String toString() {
        return head + " \u2192 " + base + ", " + commits + (commits == 1 ? " commit" : " commits") + (published ? "" : ", not published");
    }

    /** {@code pages}: GitHub pages by remote. Null: no pull request. Not on the EDT. */
    static PullRequest of(File root, String branch, Map<String, String> pages) {
        if (pages.isEmpty() || branch.isEmpty() || MAIN.contains(branch) || !GitStatusCommand.available()) {
            return null;
        }
        String own = pages.containsKey("origin") ? "origin" : pages.keySet().iterator().next();
        String target = pages.containsKey("upstream") ? "upstream" : own; // a fork: into the repository it comes from
        try {
            List<String> args = new ArrayList<>(List.of("for-each-ref", "--format=%(refname) %(symref)", "refs/heads/" + branch,
                    "refs/remotes/" + own + "/" + branch, "refs/remotes/" + target + "/HEAD"));
            BASES.forEach(b -> args.add("refs/remotes/" + target + "/" + b));
            Map<String, String> refs = new HashMap<>();
            for (String line : GitStatusCommand.output(root, args.toArray(new String[0])).split("\n")) {
                String[] ref = line.trim().split(" ", 2);
                refs.put(ref[0], ref.length > 1 ? ref[1] : "");
            }
            String prefix = "refs/remotes/" + target + "/";
            String normal = refs.getOrDefault(prefix + "HEAD", "");
            List<String> bases = new ArrayList<>();
            if (normal.startsWith(prefix)) {
                bases.add(normal.substring(prefix.length()));
            }
            BASES.stream().filter(b -> refs.containsKey(prefix + b) && !bases.contains(b)).forEach(bases::add);
            if (bases.isEmpty() || branch.equals(bases.get(0)) || !refs.containsKey("refs/heads/" + branch)) {
                return null; // the default branch, or a commit is checked out without a branch
            }
            bases.remove(branch);
            String base = null;
            int commits = Integer.MAX_VALUE;
            for (String b : bases) {
                int n = Integer.parseInt(GitStatusCommand.output(root, "rev-list", "--count", prefix + b + "..HEAD").trim());
                if (n == 0) {
                    return null; // all of it is there
                }
                if (n < commits) {
                    commits = n;
                    base = b;
                }
            }
            if (base == null) {
                return null;
            }
            String from = target.equals(own) ? branch : pages.get(own).split("/")[3] + ":" + branch;
            String path = new URI(pages.get(target)).getPath() + "/compare/" + base + "..." + from;
            return new PullRequest(branch, base, commits, own, refs.containsKey("refs/remotes/" + own + "/" + branch),
                    new URI("https", "github.com", path, "expand=1", null).toASCIIString());
        } catch (IOException | URISyntaxException | NumberFormatException ex) {
            LOG.log(Level.FINE, "No pull request for " + root, ex);
            return null;
        }
    }
}
