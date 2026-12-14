package io.github.chris2011.netbeans.plugins.vscodelook.palette;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Fuzzy matching of the command palette (SPEC.md 2b), close to VS Code's quick open: the query must appear as a
 * subsequence; word starts, camelCase humps and runs of consecutive characters score higher, gaps lower.
 * Allocation-free per candidate, so it can scan a few hundred thousand file paths per keystroke.
 */
public final class Fuzzy {

    public static final int NO_MATCH = Integer.MIN_VALUE;

    private Fuzzy() {
    }

    /**
     * Score of {@code text} for {@code queryLower} (already lower case), or {@link #NO_MATCH}.
     * {@code textLower} is {@code text.toLowerCase()}, passed in so callers can cache it.
     * When {@code positions} is not null it receives the matched indexes (length = query length).
     */
    public static int score(String queryLower, String text, String textLower, int[] positions) {
        int qn = queryLower.length();
        int tn = textLower.length();
        if (qn == 0) {
            return 0;
        }
        if (qn > tn) {
            return NO_MATCH;
        }
        // cheap reject: is the query a subsequence at all?
        for (int i = 0, t = 0; i < qn; i++, t++) {
            t = textLower.indexOf(queryLower.charAt(i), t);
            if (t < 0) {
                return NO_MATCH;
            }
        }
        int score = 0;
        int t = 0;
        int last = -2;
        for (int i = 0; i < qn; i++) {
            char c = queryLower.charAt(i);
            int found = textLower.indexOf(c, t);
            // prefer a later occurrence on a word boundary, as long as the rest of the query still fits after it
            int boundary = found;
            while (boundary >= 0 && !isBoundary(text, boundary)) {
                boundary = textLower.indexOf(c, boundary + 1);
            }
            if (boundary > found && boundary != last + 1 && fits(queryLower, i + 1, textLower, boundary + 1)) {
                found = boundary;
            }
            int s = 1;
            if (isBoundary(text, found)) {
                s += 8;
            }
            if (found == last + 1) {
                s += 9; // a run of characters beats letters scattered over word starts
            } else if (last >= 0) {
                s -= Math.min(2 * (found - last - 1), 10);
            }
            score += s;
            if (positions != null) {
                positions[i] = found;
            }
            last = found;
            t = found + 1;
        }
        // shorter candidates win ties; a match at the very start is worth a little more
        score -= tn / 16;
        if (positions != null ? positions[0] == 0 : textLower.charAt(0) == queryLower.charAt(0)) {
            score += 3;
        }
        return score;
    }

    private static boolean fits(String q, int from, String text, int start) {
        for (int i = from, t = start; i < q.length(); i++, t++) {
            t = text.indexOf(q.charAt(i), t);
            if (t < 0) {
                return false;
            }
        }
        return true;
    }

    /** Start of the text, after a separator, or a camelCase hump. */
    static boolean isBoundary(String text, int i) {
        if (i == 0) {
            return true;
        }
        char prev = text.charAt(i - 1);
        char c = text.charAt(i);
        if (prev == '/' || prev == '\\' || prev == '.' || prev == '_' || prev == '-' || prev == ' ' || prev == ':') {
            return true;
        }
        return Character.isUpperCase(c) && Character.isLowerCase(prev);
    }

    /** One scored candidate for {@link TopN}. */
    public static final class Scored<T> {
        public final T value;
        public final int score;

        Scored(T value, int score) {
            this.value = value;
            this.score = score;
        }
    }

    /** Keeps the best {@code limit} candidates without sorting everything. */
    public static final class TopN<T> {
        private final int limit;
        private final PriorityQueue<Scored<T>> heap;

        public TopN(int limit) {
            this.limit = limit;
            this.heap = new PriorityQueue<>(limit + 1, (a, b) -> Integer.compare(a.score, b.score));
        }

        public void offer(T value, int score) {
            if (score == NO_MATCH) {
                return;
            }
            if (heap.size() < limit) {
                heap.add(new Scored<>(value, score));
            } else if (score > heap.peek().score) {
                heap.poll();
                heap.add(new Scored<>(value, score));
            }
        }

        /** Best first. */
        public List<Scored<T>> result() {
            List<Scored<T>> list = new ArrayList<>(heap);
            list.sort((a, b) -> Integer.compare(b.score, a.score));
            return Collections.unmodifiableList(list);
        }
    }
}
