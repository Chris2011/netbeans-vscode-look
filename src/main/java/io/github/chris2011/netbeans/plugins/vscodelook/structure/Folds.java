package io.github.chris2011.netbeans.plugins.vscodelook.structure;

import io.github.treesitter.ktreesitter.InputEncoding;
import io.github.treesitter.ktreesitter.Node;
import io.github.treesitter.ktreesitter.Parser;
import io.github.treesitter.ktreesitter.QueryCapture;
import io.github.treesitter.ktreesitter.QueryMatch;
import io.github.treesitter.ktreesitter.Tree;
import io.github.treesitter.ktreesitter.TreeCursor;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/**
 * The parts of a file that can be folded, with one set of rules for all languages: brackets and comments of several lines,
 * and in languages without brackets (Python, YAML, HTML, ...) whatever goes on after its first line. One for each line.
 */
public final class Folds {

    /** A part from {@code start} to {@code end}; {@code shown} stands there while it is closed. */
    public record Fold(int start, int end, String shown) {
        public boolean isComment() {
            return shown.equals(COMMENT);
        }
    }

    private static final String COMMENT = "/*...*/";
    private static final Set<String> BY_LINES = Set.of("python", "yaml", "ruby", "bash", "lua", "make", "markdown", "html", "xml",
            "vue", "svelte", "toml");
    /** Nodes that only hold others: their first line is that of their first part. */
    private static final String HOLDERS = "block|body|.*_body|module|document|stream|program|source_file|chunk|fragment|content"
            + "|list|.*_list|statements|block_node|block_mapping|block_sequence|do_group|paragraph|inline|text|raw_text|CharData"
            + "|prolog|component|makefile|pipe_table_.*|.*_content";

    private Folds() {
    }

    /** In the order of the text; empty without a grammar for this file name. Not on the EDT. */
    public static List<Fold> of(String text, String fileName) {
        List<Fold> all = new ArrayList<>();
        String grammar = Grammars.of(fileName);
        if (grammar != null) {
            collect(text, grammar, 0, all);
        }
        all.sort(Comparator.comparingInt(Fold::start).thenComparingInt(f -> -f.end()));
        List<Fold> out = new ArrayList<>();
        int lineEnd = -1;
        for (Fold f : all) {
            if (f.start() > lineEnd) {
                out.add(f);
                lineEnd = text.indexOf('\n', f.start());
            } else if (f.end() > out.get(out.size() - 1).end()) { // the largest that begins in a line
                out.set(out.size() - 1, f);
            }
        }
        return out;
    }

    private static void collect(String text, String grammar, int shift, List<Fold> out) {
        Grammars.Grammar g = Grammars.load(grammar);
        if (g == null) {
            return;
        }
        Tree tree = new Parser(g.language).parse(text, InputEncoding.UTF_16LE, null);
        walk(text, tree, BY_LINES.contains(grammar), shift, out);
        if (g.injects) {
            for (Iterator<QueryMatch> it = g.query.exec(tree.getRootNode()).matches().iterator(); it.hasNext();) {
                for (QueryCapture c : it.next().getCaptures()) {
                    if (c.name().startsWith("inject.")) {
                        int from = Math.min(text.length(), c.node().getStartByte() / 2);
                        collect(text.substring(from, Math.min(text.length(), c.node().getEndByte() / 2)), c.name().substring(7),
                                shift + from, out);
                    }
                }
            }
        }
    }

    /** Without recursion: a long sum is a tree thousands deep. */
    private static void walk(String text, Tree tree, boolean byLines, int shift, List<Fold> out) {
        TreeCursor cursor = tree.walk();
        Deque<int[]> open = new ArrayDeque<>(); // the opening bracket among the parts of each node above, -1: none
        while (true) {
            Node n = cursor.getCurrentNode();
            int start = Math.min(text.length(), n.getStartByte() / 2);
            int end = Math.min(text.length(), n.getEndByte() / 2);
            int lineEnd = text.indexOf('\n', start);
            boolean lines = lineEnd >= 0 && lineEnd < end;
            String type = n.getType();
            if (!n.isNamed() && !open.isEmpty() && end - start == 1) {
                if ("{[(".contains(type)) {
                    open.peek()[0] = start;
                } else if ("}])".contains(type) && open.peek()[0] >= 0) {
                    int from = open.peek()[0];
                    if (text.substring(from, start).indexOf('\n') >= 0) {
                        out.add(new Fold(shift + from, shift + end, text.charAt(from) + "..." + type));
                    }
                    open.peek()[0] = -1;
                }
            }
            boolean comment = n.isNamed() && type.toLowerCase(java.util.Locale.ROOT).contains("comment");
            if (lines && n.isNamed() && !open.isEmpty()) {
                int last = end;
                while (last > start && Character.isWhitespace(text.charAt(last - 1))) {
                    last--;
                }
                if (last > lineEnd && comment) {
                    out.add(new Fold(shift + start, shift + last, text.startsWith("/*", start) ? COMMENT : "..."));
                } else if (last > lineEnd && byLines && !type.matches(HOLDERS)) {
                    out.add(new Fold(shift + lineEnd, shift + last, "..."));
                }
            }
            if (lines && !comment && cursor.gotoFirstChild()) {
                open.push(new int[] {-1});
                continue;
            }
            while (!cursor.gotoNextSibling()) {
                if (!cursor.gotoParent()) {
                    return;
                }
                open.pop();
            }
        }
    }
}
