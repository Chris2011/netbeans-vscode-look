package io.github.chris2011.netbeans.plugins.vscodelook.navigator;

import io.github.chris2011.netbeans.plugins.vscodelook.common.Colors;
import io.github.chris2011.netbeans.plugins.vscodelook.palette.Fuzzy;
import java.io.CharConversionException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.openide.nodes.FilterNode;
import org.openide.nodes.Node;
import org.openide.xml.XMLUtil;

/**
 * A node of NetBeans' Navigator with those below it whose name matches a text as in the command palette ("bs": baseSize),
 * or that have such ones below them. The matched letters stand out in its name.
 */
final class FilteredNode extends FilterNode {

    private static final Map<String, Character> ENTITIES = Map.of("lt", '<', "gt", '>', "amp", '&', "quot", '"', "apos", '\'', "nbsp", ' ');

    private final String text;

    /** {@code text} "": all of them. */
    FilteredNode(Node original, String text) {
        super(original, original.isLeaf() ? org.openide.nodes.Children.LEAF : new Kids(original, lower(text)));
        this.text = lower(text);
    }

    /** One character for each: String.toLowerCase makes two of some, and the places of the letters would be wrong. */
    private static String lower(String s) {
        char[] c = s.toCharArray();
        for (int i = 0; i < c.length; i++) {
            c[i] = Character.toLowerCase(c[i]);
        }
        return new String(c);
    }

    /** How well a name matches {@code text} (lower case), {@link Fuzzy#NO_MATCH}: not. {@code at} gets the places of the letters, or is null. */
    static int score(String name, String text, int[] at) {
        if (text.isEmpty()) {
            return 0;
        }
        if (name == null) {
            return Fuzzy.NO_MATCH;
        }
        String lower = lower(name);
        int whole = lower.indexOf(text);
        if (whole < 0) {
            return Fuzzy.score(text, name, lower, at);
        }
        for (int i = 0; at != null && i < at.length; i++) {
            at[i] = whole + i;
        }
        return 100_000 - whole - name.length(); // the text as it is beats scattered letters
    }

    /** The one whose own name matches best, the first of equal ones; null: none. */
    static Node best(Node root, String text) {
        List<Node> all = new ArrayList<>();
        collect(root, all);
        Node best = null;
        int most = Fuzzy.NO_MATCH;
        for (Node n : all) {
            int score = score(n.getDisplayName(), lower(text), null);
            if (score > most) {
                most = score;
                best = n;
            }
        }
        return best;
    }

    private static void collect(Node in, List<Node> out) {
        for (Node n : in.getChildren().getNodes(true)) {
            out.add(n);
            collect(n, out);
        }
    }

    @Override
    public String getHtmlDisplayName() {
        String html = super.getHtmlDisplayName();
        int[] at = new int[text.length()];
        String name = getDisplayName();
        if (text.isEmpty() || score(name, text, at) == Fuzzy.NO_MATCH) {
            return html;
        }
        try {
            return mark(html == null ? XMLUtil.toElementContent(name) : html, name, at,
                    Colors.hex("VSCodeLook.paletteHighlight", "#2AAAFF", "#0069CC"));
        } catch (CharConversionException ex) {
            return html;
        }
    }

    /** The letters of {@code name} at {@code at} bold and in a color, within an HTML text that has the name in it. */
    static String mark(String html, String name, int[] at, String color) {
        StringBuilder shown = new StringBuilder();
        List<int[]> places = new ArrayList<>(); // of each character shown: from and to in the HTML text
        for (int i = 0; i < html.length();) {
            int end = i + 1;
            char c = html.charAt(i);
            if (c == '<') {
                end = html.indexOf('>', i) + 1;
                if (end == 0) {
                    return html;
                }
            } else {
                int semicolon = c == '&' ? html.indexOf(';', i) : -1;
                if (semicolon > 0 && semicolon - i < 10) {
                    end = semicolon + 1;
                    c = ENTITIES.getOrDefault(html.substring(i + 1, semicolon), '\uFFFD');
                }
                shown.append(c);
                places.add(new int[] {i, end});
            }
            i = end;
        }
        int start = shown.indexOf(name);
        if (start < 0) {
            return html;
        }
        StringBuilder out = new StringBuilder(html);
        for (int last = at.length - 1; last >= 0; last--) { // from the end: the places before stay right
            int first = last;
            while (first > 0 && at[first - 1] == at[first] - 1 && places.get(start + at[first - 1])[1] == places.get(start + at[first])[0]) {
                first--;
            }
            out.insert(places.get(start + at[last])[1], "</b></font>");
            out.insert(places.get(start + at[first])[0], "<font color=\"" + color + "\"><b>");
            last = first;
        }
        return out.toString();
    }

    private static final class Kids extends FilterNode.Children {
        private final String text;

        Kids(Node original, String text) {
            super(original);
            this.text = text;
        }

        @Override
        protected Node copyNode(Node n) {
            return new FilteredNode(n, text);
        }

        @Override
        protected Node[] createNodes(Node n) {
            return shown(n) ? super.createNodes(n) : new Node[0];
        }

        private boolean shown(Node n) {
            if (score(n.getDisplayName(), text, null) != Fuzzy.NO_MATCH) {
                return true;
            }
            for (Node c : n.getChildren().getNodes(true)) {
                if (shown(c)) {
                    return true;
                }
            }
            return false;
        }
    }
}
