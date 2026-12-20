package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import java.util.ArrayList;
import java.util.List;

/**
 * Commits and the lines between them, as VS Code's source control graph draws them: each branch has a lane of its own, a
 * merge opens one for each further parent, and a lane ends in the commit the branch came from.
 */
final class GitGraph {

    /** Colors of lanes: the checked out branch, its remote branch, then the others in turn. */
    static final int LOCAL = 0;
    static final int REMOTE = 1;
    static final int OTHERS = 2;
    static final int COLORS = 7;

    enum Kind { COMMIT, OUTGOING, INCOMING }

    static final class Commit {
        final Kind kind;
        final String id;
        final List<String> parents;
        String author = "";
        long time;
        String subject = "";
        /** Full names: "refs/heads/main", "refs/remotes/origin/main", "refs/tags/v1". */
        List<String> refs = List.of();
        /** Checked out. */
        boolean head;

        Commit(Kind kind, String id, List<String> parents) {
            this.kind = kind;
            this.id = id;
            this.parents = parents;
        }
    }

    /** A line through a row: to which commit it goes, and its color. */
    static final class Lane {
        final String to;
        final int color;

        Lane(String to, int color) {
            this.to = to;
            this.color = color;
        }
    }

    /** A commit with the lanes above and below it. */
    static final class Row {
        final Commit commit;
        final List<Lane> above;
        final List<Lane> below = new ArrayList<>();
        /** For each lane above where it goes on below; -1: it ends in this commit. */
        final int[] next;
        /** Lanes below that start in this commit, the first parent's first. */
        final List<Integer> starts = new ArrayList<>();
        int lane = -1;
        int color;

        Row(Commit commit, List<Lane> above) {
            this.commit = commit;
            this.above = above;
            this.next = new int[above.size()];
        }

        int width() {
            return Math.max(Math.max(above.size(), below.size()), lane + 1);
        }

        private void start(String parent, int laneColor) {
            starts.add(below.size());
            below.add(new Lane(parent, laneColor));
        }
    }

    private GitGraph() {
    }

    /** {@code commits}: children before their parents. {@code branch}, {@code upstream}: full names, or null. */
    static List<Row> rows(List<Commit> commits, String branch, String upstream) {
        List<Row> rows = new ArrayList<>();
        List<Lane> lanes = List.of();
        int other = OTHERS;
        for (Commit c : commits) {
            Row r = new Row(c, lanes);
            int own = c.kind == Kind.OUTGOING ? LOCAL : c.kind == Kind.INCOMING ? REMOTE
                    : upstream != null && c.refs.contains(upstream) ? REMOTE
                    : c.head || branch != null && c.refs.contains(branch) ? LOCAL : -1;
            for (int i = 0; i < lanes.size(); i++) {
                Lane l = lanes.get(i);
                if (!l.to.equals(c.id)) {
                    r.next[i] = r.below.size();
                    r.below.add(l);
                    continue;
                }
                r.next[i] = -1;
                if (r.lane < 0) { // the others end here: their branches came from this commit
                    r.lane = i;
                    r.color = own >= 0 ? own : l.color;
                    if (!c.parents.isEmpty()) {
                        r.start(c.parents.get(0), r.color);
                    }
                }
            }
            if (r.lane < 0) { // nothing above comes from it: the tip of a branch
                r.lane = r.below.size();
                r.color = own >= 0 ? own : other;
                other = own >= 0 ? other : next(other);
                if (!c.parents.isEmpty()) {
                    r.start(c.parents.get(0), r.color);
                }
            }
            for (int i = 1; i < c.parents.size(); i++) {
                r.start(c.parents.get(i), other);
                other = next(other);
            }
            rows.add(r);
            lanes = r.below;
        }
        return rows;
    }

    private static int next(int color) {
        return color + 1 < COLORS ? color + 1 : OTHERS;
    }
}
