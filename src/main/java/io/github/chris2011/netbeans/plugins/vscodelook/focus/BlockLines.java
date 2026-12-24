package io.github.chris2011.netbeans.plugins.vscodelook.focus;

import java.util.ArrayList;
import java.util.List;

/**
 * The blocks of a whole text, for any language: a line with deeper lines below it starts one ({@link Blocks}). Comments
 * and empty lines do not count.
 */
final class BlockLines {

    static final BlockLines EMPTY = new BlockLines("");

    /** By line; -1: does not count. */
    private final int[] depth;
    private final boolean[] closes;
    /** "{" alone. */
    private final boolean[] brace;

    BlockLines(String text) {
        int n = (int) text.chars().filter(c -> c == '\n').count() + 1;
        depth = new int[n];
        closes = new boolean[n];
        brace = new boolean[n];
        int comment = 0; // where the comment ends
        for (int i = 0, start = 0; i < n; i++) {
            int end = text.indexOf('\n', start) + 1;
            end = end == 0 ? text.length() : end;
            String s = text.substring(start, end).strip();
            if (start >= comment && (s.startsWith("/*") || s.startsWith("<!--"))) {
                String close = s.startsWith("/*") ? "*/" : "-->";
                comment = Math.max(comment, text.indexOf(close, start) + 1);
            }
            int[] line = {start, end};
            depth[i] = start < comment || isComment(s) ? -1
                    : Math.max(s.startsWith("#") ? 0 : -1, Blocks.depth(text, start, end)); // "#main {" counts at the edge, too
            closes[i] = Blocks.closes(text, line);
            brace[i] = Blocks.isOpening(text, line);
            start = end;
        }
    }

    private static boolean isComment(String s) {
        return s.startsWith("//") || s.startsWith("--") || (s.startsWith("*") || s.startsWith("#")) && !s.endsWith("{"); // CSS
    }

    /** The first lines of the blocks {@code line} is in, the outermost first; with its own when it starts one. */
    List<Integer> heads(int line) {
        List<Integer> out = new ArrayList<>();
        if (line >= depth.length) {
            return out;
        }
        int l = next(line, 1);
        if (l != line) { // an empty line belongs to what is around it
            int above = next(line, -1);
            if (l < 0 || above >= 0 && (closes[l] || depth[above] < depth[l])) {
                l = above;
            }
        }
        if (l < 0) {
            return out;
        }
        int d = depth[l];
        if (l > line) {
            // before it: not in the block it starts
        } else if (starts(l)) {
            out.add(l);
        } else if (closes[l] || brace[l]) {
            d++; // the block it ends, or the line above its brace
        }
        for (int i = next(l - 1, -1); i >= 0 && d > 0; i = next(i - 1, -1)) {
            if (depth[i] < d) {
                d = depth[i];
                int before = brace[i] ? next(i - 1, -1) : -1;
                int head = before >= 0 && depth[before] == d ? before : i;
                if (starts(head)) {
                    out.add(0, head);
                }
            }
        }
        return out;
    }

    /** The last line of the block that {@code head} starts, the closing brace with it. */
    int end(int head) {
        int i = next(head + 1, 1);
        if (i >= 0 && brace[i] && depth[i] == depth[head]) {
            i = next(i + 1, 1);
        }
        int last = head;
        while (i >= 0 && depth[i] > depth[head]) {
            last = i;
            i = next(i + 1, 1);
        }
        return i >= 0 && closes[i] && depth[i] == depth[head] ? i : last;
    }

    private boolean starts(int line) {
        int n = next(line + 1, 1);
        return n >= 0 && !brace[line] && (depth[n] > depth[line] || brace[n] && depth[n] == depth[line]);
    }

    private int next(int i, int step) {
        while (i >= 0 && i < depth.length) {
            if (depth[i] >= 0) {
                return i;
            }
            i += step;
        }
        return -1;
    }
}
