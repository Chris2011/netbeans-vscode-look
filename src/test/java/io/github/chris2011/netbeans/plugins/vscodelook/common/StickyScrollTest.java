package io.github.chris2011.netbeans.plugins.vscodelook.common;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.awt.Point;
import java.util.List;
import javax.swing.JScrollPane;
import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import org.junit.Test;

/** The parents of the first row stay at the top; the next node pushes them out. */
public class StickyScrollTest {

    private static final int ROW = 20;

    /** Rows: A 0, A1 1, x1..x20 2..21, a2 22, B 23, b1..b20 24..43. */
    private static JTree tree() {
        DefaultMutableTreeNode root = new DefaultMutableTreeNode("root");
        DefaultMutableTreeNode a = new DefaultMutableTreeNode("A");
        DefaultMutableTreeNode a1 = new DefaultMutableTreeNode("A1");
        for (int i = 1; i <= 20; i++) {
            a1.add(new DefaultMutableTreeNode("x" + i));
        }
        a.add(a1);
        a.add(new DefaultMutableTreeNode("a2"));
        DefaultMutableTreeNode b = new DefaultMutableTreeNode("B");
        for (int i = 1; i <= 20; i++) {
            b.add(new DefaultMutableTreeNode("b" + i));
        }
        root.add(a);
        root.add(b);
        JTree tree = new JTree(new DefaultTreeModel(root));
        tree.setRootVisible(false);
        tree.setShowsRootHandles(true);
        tree.setRowHeight(ROW);
        for (int r = 0; r < tree.getRowCount(); r++) {
            tree.expandRow(r);
        }
        JScrollPane scroll = new JScrollPane(tree);
        scroll.setSize(200, 10 * ROW);
        scroll.doLayout();
        scroll.getViewport().doLayout();
        return tree;
    }

    private static void at(JTree tree, int y) {
        ((javax.swing.JViewport) tree.getParent()).setViewPosition(new Point(0, y));
    }

    @Test
    public void parentsStayAndArePushedOut() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JTree tree = tree();
            assertEquals(44, tree.getRowCount());
            StickyScroll.attach(tree);
            tree.setScrollsOnExpand(true); // as NetBeans does in some trees
            assertFalse("an opened node stays where it is", tree.getScrollsOnExpand());
            at(tree, 0);
            assertEquals("at the top nothing", List.of(), StickyScroll.shown(tree));
            at(tree, 1); // from the first pixel on: A and A1 stay where they are
            assertEquals(List.of("A", "A1"), StickyScroll.shown(tree));
            assertArrayEquals(new int[] {0, ROW}, StickyScroll.tops(tree));
            at(tree, 23 * ROW + 1);
            assertEquals(List.of("B"), StickyScroll.shown(tree));
            at(tree, 5 * ROW); // x4 at the top
            assertEquals(List.of("A", "A1"), StickyScroll.shown(tree));
            assertArrayEquals(new int[] {0, ROW}, StickyScroll.tops(tree));
            at(tree, 20 * ROW + 10); // x19 and x20 below the two; a2 comes: A1 slides up behind A, A stays
            assertEquals(List.of("A", "A1"), StickyScroll.shown(tree));
            assertArrayEquals(new int[] {0, 22 * ROW - (20 * ROW + 10) - ROW}, StickyScroll.tops(tree));
            at(tree, 22 * ROW + 5); // a2 at the top, B below: A goes up
            assertEquals(List.of("A"), StickyScroll.shown(tree));
            assertArrayEquals(new int[] {23 * ROW - (22 * ROW + 5) - ROW}, StickyScroll.tops(tree));
            at(tree, 30 * ROW);
            assertEquals("the next one replaces it", List.of("B"), StickyScroll.shown(tree));
        });
    }

    @Test
    public void optionOff() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JTree tree = tree();
            StickyScroll.attach(tree);
            Settings.prefs().putBoolean(StickyScroll.KEY, false);
            try {
                at(tree, 5 * ROW);
                assertEquals(List.of(), StickyScroll.shown(tree));
            } finally {
                Settings.prefs().remove(StickyScroll.KEY);
            }
        });
    }
}
