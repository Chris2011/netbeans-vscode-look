package io.github.chris2011.netbeans.plugins.vscodelook.navigator;

import java.util.Locale;
import org.openide.nodes.FilterNode;
import org.openide.nodes.Node;

/** A node of NetBeans' Navigator as it is, with those below it whose name has a text in it, or that have such ones below them. */
final class FilteredNode extends FilterNode {

    /** {@code text} "": all of them. */
    FilteredNode(Node original, String text) {
        super(original, original.isLeaf() ? org.openide.nodes.Children.LEAF : new Kids(original, text.toLowerCase(Locale.ROOT)));
    }

    /** {@code text} in lower case. */
    static boolean matches(Node n, String text) {
        String name = n.getDisplayName();
        return text.isEmpty() || name != null && name.toLowerCase(Locale.ROOT).contains(text);
    }

    /** The first one, from top to bottom, whose own name matches; null: none. */
    static Node first(Node root, String text) {
        for (Node n : root.getChildren().getNodes(true)) {
            if (matches(n, text.toLowerCase(Locale.ROOT))) {
                return n;
            }
            Node in = first(n, text);
            if (in != null) {
                return in;
            }
        }
        return null;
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
            if (matches(n, text)) {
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
