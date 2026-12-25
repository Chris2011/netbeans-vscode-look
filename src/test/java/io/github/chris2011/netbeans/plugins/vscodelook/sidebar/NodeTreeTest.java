package io.github.chris2011.netbeans.plugins.vscodelook.sidebar;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import io.github.chris2011.netbeans.plugins.vscodelook.common.StickyScroll;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import javax.swing.JFrame;
import javax.swing.JTree;
import javax.swing.JViewport;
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

    /** Opening a branch or selecting in it leaves the rows where they are; only the user scrolls. */
    @Test
    public void nothingJumpsWhenABranchOpensOrARowIsSelected() throws Exception {
        Node[] branches = new Node[30];
        for (int i = 0; i < branches.length; i++) {
            Node[] leaves = new Node[30];
            for (int k = 0; k < leaves.length; k++) {
                leaves[k] = root("leaf " + i + "." + k);
            }
            Children.Array children = new Children.Array();
            children.add(leaves);
            branches[i] = new AbstractNode(children);
            branches[i].setDisplayName("branch " + i);
        }
        Children.Array top = new Children.Array();
        top.add(branches);
        StickyScroll.install();
        JFrame[] frame = new JFrame[1];
        JTree[] tree = new JTree[1];
        try {
            SwingUtilities.invokeAndWait(() -> {
                NodeTree t = new NodeTree(new AbstractNode(top));
                tree[0] = (JTree) t.view.getViewport().getView();
                frame[0] = new JFrame();
                frame[0].add(t);
                frame[0].setSize(300, 300);
                frame[0].setVisible(true);
            });
            Thread.sleep(500);
            JViewport view = (JViewport) tree[0].getParent();
            int[] y = new int[3];
            SwingUtilities.invokeAndWait(() -> {
                Rectangle row = tree[0].getRowBounds(10);
                view.setViewPosition(new Point(0, row.y - 4 * row.height));
                y[0] = view.getViewPosition().y;
                tree[0].expandRow(10); // as the arrow does
            });
            Thread.sleep(700); // NetBeans scrolls after 250 ms
            SwingUtilities.invokeAndWait(() -> {
                y[1] = view.getViewPosition().y;
                Rectangle leaf = tree[0].getRowBounds(25); // its branch is above the view
                view.setViewPosition(new Point(0, leaf.y - 4 * leaf.height));
                y[2] = view.getViewPosition().y;
                for (int id : new int[] {MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED, MouseEvent.MOUSE_CLICKED}) {
                    tree[0].dispatchEvent(new MouseEvent(tree[0], id, System.currentTimeMillis(),
                            id == MouseEvent.MOUSE_PRESSED ? InputEvent.BUTTON1_DOWN_MASK : 0, leaf.x + 5, leaf.y + 5, 1, false,
                            MouseEvent.BUTTON1));
                }
            });
            Thread.sleep(700);
            assertTrue("scrolled for the test", y[0] > 0 && y[2] > y[0]);
            assertEquals("opened where it is", y[0], y[1]);
            SwingUtilities.invokeAndWait(() -> {
                assertEquals("[25]", java.util.Arrays.toString(tree[0].getSelectionRows()));
                assertEquals("selected where it is", y[2], view.getViewPosition().y);
            });
        } finally {
            SwingUtilities.invokeAndWait(frame[0]::dispose);
            StickyScroll.uninstall();
        }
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
