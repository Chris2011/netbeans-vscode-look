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
        assertEquals("getName()", FilteredNode.best(new FilteredNode(root, "name"), "name").getDisplayName());
        assertNull(FilteredNode.best(new FilteredNode(root, "xyz"), "xyz"));
    }

    private static String marked(String html, String name, String text) {
        AbstractNode n = new AbstractNode(Children.LEAF) {
            @Override
            public String getHtmlDisplayName() {
                return html;
            }
        };
        n.setDisplayName(name);
        String out = new FilteredNode(n, text).getHtmlDisplayName();
        return out == null ? null : out.replaceAll("<font color=\"#\\w+\"><b>", "[").replace("</b></font>", "]");
    }

    @Test
    public void lettersApartFromEachOther() {
        Node root = node("a.css", node("base"), node("subSet"), node("baseSize"), node("size"));
        assertEquals("subSet baseSize", print(new FilteredNode(root, "bs")).replace("base ", ""));
        assertEquals("baseSize", FilteredNode.best(new FilteredNode(root, "bsz"), "bsz").getDisplayName());
        assertEquals("the text as it is comes before scattered letters", "subSet",
                FilteredNode.best(node("x", node("baseSize"), node("subSet")), "bs").getDisplayName());
    }

    @Test
    public void matchedLettersStandOut() {
        assertEquals("[b]ase[S]ize", marked(null, "baseSize", "bs"));
        assertEquals("a run stays together", "[bas]eSize", marked(null, "baseSize", "BAS"));
        assertEquals("only in the name", "<s>[b]ase[S]ize</s> : <font color=#808080>bus</font>",
                marked("<s>baseSize</s> : <font color=#808080>bus</font>", "baseSize", "bs"));
        assertEquals("Map[&lt;K]&gt; &amp;", marked("Map&lt;K&gt; &amp;", "Map<K>", "<k"));
        assertEquals("name not in the text", "other", marked("other", "baseSize", "bs"));
        assertEquals("\u0130[s]", marked(null, "\u0130s", "s"));
        assertNull("nothing typed", marked(null, "baseSize", ""));
        assertNull("does not match", marked(null, "baseSize", "x"));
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
