package io.github.chris2011.netbeans.plugins.vscodelook.navigator;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;
import org.openide.nodes.AbstractNode;
import org.openide.nodes.Children;
import org.openide.nodes.Node;

/** What stays in the Navigator while typing. */
public class FilteredNodeTest {

    private static Node node(String name, Node... in) {
        Children c = in.length == 0 ? Children.LEAF : new Children.Array();
        if (in.length > 0) {
            c.add(in);
        }
        AbstractNode n = new AbstractNode(c);
        n.setDisplayName(name);
        return n;
    }

    private static String print(Node n) {
        StringBuilder sb = new StringBuilder();
        for (Node c : n.getChildren().getNodes(true)) {
            sb.append(c.getDisplayName()).append(c.isLeaf() ? "" : "(" + print(c) + ")").append(' ');
        }
        return sb.toString().trim();
    }

    @Test
    public void matchesWithWhatTheyAreIn() {
        Node root = node("A.java", node("A", node("getName()"), node("Inner", node("setName()"), node("run()")), node("run()")));
        assertEquals("A(getName() Inner(setName() run()) run())", print(new FilteredNode(root, "")));
        assertEquals("A(getName() Inner(setName()))", print(new FilteredNode(root, "NAME")));
        assertEquals("the type itself, not what is in it", "A(Inner())", print(new FilteredNode(root, "inner")));
        assertEquals("", print(new FilteredNode(root, "xyz")));
        assertEquals("getName()", FilteredNode.first(new FilteredNode(root, "name"), "name").getDisplayName());
        assertNull(FilteredNode.first(new FilteredNode(root, "xyz"), "xyz"));
    }

    @Test
    public void aNodeWithoutANameDoesNotMatch() {
        Node nameless = new AbstractNode(Children.LEAF) {
            @Override
            public String getDisplayName() {
                return null;
            }
        };
        assertEquals("run()", print(new FilteredNode(node("A.java", nameless, node("run()")), "run")));
    }
}
