package io.github.chris2011.netbeans.plugins.vscodelook.focus;

import java.util.ArrayList;
import java.util.List;

/**
 * The block of code around a place of a text, for any language: lines deeper than the line that starts them, with that line
 * and the one that closes them. Braces on a line of their own (C#) belong to the line above.
 */
final class Blocks {

    private static final int TAB = 4;

    private Blocks() {
    }

    /** Start and end of the block in whole lines; null: the place is in none. */
    static int[] around(String text, int offset) {
        List<int[]> lines = new ArrayList<>(); // start, end with the line break, depth (-1: does not count)
        int at = 0;
        for (int start = 0; start < text.length();) {
            int end = text.indexOf('\n', start) + 1;
            end = end == 0 ? text.length() : end;
            if (offset >= start) {
                at = lines.size();
            }
            lines.add(new int[] {start, end, depth(text, start, end)});
            start = end;
        }
        if (lines.isEmpty()) {
            return null;
        }
        int line = next(lines, at, 1); // an empty line belongs to what is around it
        int above = next(lines, at, -1);
        if (line != at) {
            if (line < 0 || above >= 0 && (closes(text, lines.get(line)) || lines.get(above)[2] < lines.get(line)[2])) {
                line = above;
            }
        }
        if (line < 0) {
            return null;
        }
        int head;
        if (opens(text, lines, line)) {
            head = line;
        } else if (closes(text, lines.get(line)) || isOpening(text, lines.get(line))) { // "}": the block it ends
            head = up(lines, line, lines.get(line)[2] + 1);
        } else {
            head = up(lines, line, lines.get(line)[2]);
        }
        if (head < 0) {
            return null;
        }
        int depth = lines.get(head)[2];
        int body = next(lines, head + 1, 1);
        if (body >= 0 && isOpening(text, lines.get(body)) && lines.get(body)[2] == depth) {
            body = next(lines, body + 1, 1);
        }
        int last = head;
        for (int i = body; i >= 0 && i < lines.size(); i = next(lines, i + 1, 1)) {
            if (lines.get(i)[2] <= depth) {
                last = closes(text, lines.get(i)) ? i : last;
                break;
            }
            last = i;
        }
        if (isOpening(text, lines.get(head))) { // "{" alone: with the line above
            int before = next(lines, head - 1, -1);
            head = before >= 0 && lines.get(before)[2] == depth ? before : head;
        }
        return new int[] {lines.get(head)[0], lines.get(last)[1]};
    }

    /** The nearest line above that is less deep than {@code depth}. */
    private static int up(List<int[]> lines, int from, int depth) {
        for (int i = next(lines, from - 1, -1); i >= 0; i = next(lines, i - 1, -1)) {
            if (lines.get(i)[2] < depth) {
                return i;
            }
        }
        return -1;
    }

    /** From {@code i} on in one direction the first line that counts, -1: none. */
    private static int next(List<int[]> lines, int i, int step) {
        while (i >= 0 && i < lines.size()) {
            if (lines.get(i)[2] >= 0) {
                return i;
            }
            i += step;
        }
        return -1;
    }

    /** Whether the lines after this one are deeper, or a "{" comes first. */
    private static boolean opens(String text, List<int[]> lines, int line) {
        int depth = lines.get(line)[2];
        int n = next(lines, line + 1, 1);
        if (n >= 0 && isOpening(text, lines.get(n)) && lines.get(n)[2] == depth) {
            return true;
        }
        return n >= 0 && lines.get(n)[2] > depth;
    }

    private static boolean isOpening(String text, int[] line) {
        String s = text.substring(line[0], line[1]).strip();
        return s.equals("{") || s.equals("(") || s.equals("[") || s.equals("begin");
    }

    private static boolean closes(String text, int[] line) {
        String s = text.substring(line[0], line[1]).strip();
        return s.startsWith("}") || s.startsWith(")") || s.startsWith("]") || s.startsWith("</") || s.matches("(?i)end\\b.*");
    }

    private static int depth(String text, int start, int end) {
        int d = 0;
        for (int i = start; i < end; i++) {
            char c = text.charAt(i);
            if (c == '\t') {
                d += TAB - d % TAB;
            } else if (c == ' ') {
                d++;
            } else {
                return c == '\n' || c == '\r' || c == '#' && d == 0 ? -1 : d; // "#if" stands at the edge in the middle of code
            }
        }
        return -1;
    }
}
