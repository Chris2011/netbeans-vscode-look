package io.github.chris2011.netbeans.plugins.vscodelook.sidebar;

import static org.junit.Assert.assertEquals;

import javax.swing.SwingUtilities;
import org.junit.Test;
import org.openide.explorer.ExplorerManager;
import org.openide.nodes.AbstractNode;
import org.openide.nodes.Children;
import org.openide.nodes.Node;

public class NodeTreeTest {

    private static Node root(String name) {
        Node n = new AbstractNode(Children.LEAF);
        n.setDisplayName(name);
        return n;
    }

    /** Favorites: NetBeans' window is still empty when the tree is created, its favorites come later. */
    @Test
    public void followsARootThatComesLater() throws Exception {
        ExplorerManager source = new ExplorerManager();
        NodeTree[] tree = new NodeTree[1];
        SwingUtilities.invokeAndWait(() -> {
            tree[0] = new NodeTree(root("empty"));
            tree[0].follow(source);
        });
        SwingUtilities.invokeAndWait(() -> source.setRootContext(root("Favorites")));
        System.gc(); // the listener is weak: the tree must keep it
        SwingUtilities.invokeAndWait(() -> { });
        assertEquals("Favorites", tree[0].getExplorerManager().getRootContext().getDisplayName());
        SwingUtilities.invokeAndWait(() -> source.setRootContext(root("Changed")));
        SwingUtilities.invokeAndWait(() -> { });
        assertEquals("Changed", tree[0].getExplorerManager().getRootContext().getDisplayName());
    }
}
