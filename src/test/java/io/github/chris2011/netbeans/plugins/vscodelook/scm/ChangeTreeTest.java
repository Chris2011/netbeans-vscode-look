package io.github.chris2011.netbeans.plugins.vscodelook.scm;

import static org.junit.Assert.assertEquals;

import java.io.File;
import java.util.List;
import javax.swing.tree.DefaultMutableTreeNode;
import org.junit.Test;

/** Staged and unstaged changes as one tree: groups on top, files below (SPEC.md 2.5). */
public class ChangeTreeTest {

    private static GitChanges.Entry entry(String path, char letter) {
        return new GitChanges.Entry(new File("/repo", path), path, letter);
    }

    @Test
    public void groupsAreTheTopNodes() {
        GitChanges.State state = new GitChanges.State(new File("/repo"), "main",
                List.of(entry("a/A.java", 'M')), List.of(entry("b/B.java", 'U'), entry("C.java", 'D')));
        DefaultMutableTreeNode root = ChangeTree.model(state, false);
        assertEquals(2, root.getChildCount());
        assertEquals("Staged Changes  1", root.getChildAt(0).toString());
        assertEquals("Changes  2", root.getChildAt(1).toString());
        assertEquals(2, root.getChildAt(1).getChildCount());
        assertEquals("b/B.java", ((GitChanges.Entry) ((DefaultMutableTreeNode) root.getChildAt(1).getChildAt(0)).getUserObject()).path);
    }

    @Test
    public void withoutStagedOnlyChanges() {
        GitChanges.State state = new GitChanges.State(new File("/repo"), "main", List.of(), List.of(entry("x", 'M')));
        DefaultMutableTreeNode root = ChangeTree.model(state, false);
        assertEquals(1, root.getChildCount());
        assertEquals("Changes  1", root.getChildAt(0).toString());
    }

    @Test
    public void treeNestsFoldersCompactsChainsAndPutsFoldersFirst() {
        GitChanges.State state = new GitChanges.State(new File("/repo"), "main", List.of(),
                List.of(entry("Z.java", 'M'), entry("a/b/c/X.java", 'M'), entry("a/Y.java", 'U')));
        DefaultMutableTreeNode changes = (DefaultMutableTreeNode) ChangeTree.model(state, true).getChildAt(0);
        assertEquals("Changes  3", changes.toString());
        assertEquals("a", changes.getChildAt(0).toString());
        assertEquals("Z.java", ((GitChanges.Entry) ((DefaultMutableTreeNode) changes.getChildAt(1)).getUserObject()).path);
        DefaultMutableTreeNode a = (DefaultMutableTreeNode) changes.getChildAt(0);
        assertEquals("b/c", a.getChildAt(0).toString());
        assertEquals("a/b/c", ((ChangeTree.Folder) ((DefaultMutableTreeNode) a.getChildAt(0)).getUserObject()).path);
        assertEquals("a/Y.java", ((GitChanges.Entry) ((DefaultMutableTreeNode) a.getChildAt(1)).getUserObject()).path);
    }

    /** At the right of the rows: open, discard and stage where they do something; a click between them hits none. */
    @Test
    public void actionsOfARow() {
        GitChanges.State state = new GitChanges.State(new File("/repo"), "main", List.of(entry("s", 'M')),
                List.of(entry("a/gone", 'D'), entry("a/new", 'U')));
        ChangeRows rows = (ChangeRows) ChangeTree.create(null, state).getViewport().getView();
        for (int i = 0; i < rows.getRowCount(); i++) {
            rows.expandRow(i);
        }
        rows.setSize(300, 400);
        rows.dispatchEvent(new java.awt.event.MouseEvent(rows, java.awt.event.MouseEvent.MOUSE_MOVED, 0, 0, 50,
                rows.getRowBounds(5).y + 5, 0, false));
        rows.paint(new java.awt.image.BufferedImage(300, 400, java.awt.image.BufferedImage.TYPE_INT_RGB).createGraphics());
        String[] expected = {"[UNSTAGE]", "[OPEN_FILE, UNSTAGE]", "[DISCARD, STAGE]", "[DISCARD, STAGE]", "[DISCARD, STAGE]",
            "[OPEN_FILE, DISCARD, STAGE]"};
        assertEquals(expected.length, rows.getRowCount());
        for (int row = 0; row < expected.length; row++) {
            java.util.Set<ChangeRows.Action> found = new java.util.LinkedHashSet<>();
            for (int x = 0; x < 300; x++) {
                ChangeRows.Action a = rows.actionAt(new java.awt.Point(x, rows.getRowBounds(row).y + 5));
                if (a != null) {
                    found.add(a);
                }
            }
            assertEquals("row " + row, expected[row], found.toString());
            assertEquals("the letter is no action", null, rows.actionAt(new java.awt.Point(295, rows.getRowBounds(row).y + 5)));
        }
        assertEquals(null, rows.actionAt(new java.awt.Point(250, 390)));
        assertEquals("[]", ChangeRows.actions((DefaultMutableTreeNode) ChangeTree.model(
                new GitChanges.State(new File("/repo"), "main", List.of(), List.of()), true).getChildAt(0)).toString());
    }

    @Test
    public void colorOfAFolder() {
        assertEquals('M', ChangeRows.status(List.of(entry("a", 'U'), entry("b", 'M'), entry("c", 'D'))));
        assertEquals('C', ChangeRows.status(List.of(entry("a", 'M'), entry("b", 'C'))));
        assertEquals('D', ChangeRows.status(List.of(entry("a", 'D'))));
    }

    /** "Add to .gitignore" only where it does something: untracked files and folders with such. */
    @Test
    public void ignoreForUntrackedFiles() {
        GitChanges.Entry fresh = entry("a/b.log", 'U');
        GitChanges.Entry known = entry("a/c.log", 'M');
        GitChanges.State state = new GitChanges.State(new File("/repo"), "main", List.of(), List.of(fresh, known));
        assertEquals("/a/b.log *.log /a/", ignore(ChangeTree.fileMenu(null, state, fresh, false)));
        assertEquals("-", ignore(ChangeTree.fileMenu(null, state, known, false)));
        assertEquals("-", ignore(ChangeTree.fileMenu(null, state, entry("a/d.log", 'A'), true)));
        for (GitChanges.Entry e : state.changes) {
            javax.swing.JPopupMenu menu = new javax.swing.JPopupMenu();
            ChangeTree.addIgnoreFolder(menu, null, state, "a", new ChangeTree.Group(false, state.changes), List.of(e));
            assertEquals(e == fresh ? "" : "-", ignore(menu));
        }
    }

    /** The patterns offered; "" for the item alone, "-" without it. */
    private static String ignore(javax.swing.JPopupMenu menu) {
        for (java.awt.Component c : menu.getComponents()) {
            if (c instanceof javax.swing.JMenuItem && "Add to .gitignore".equals(((javax.swing.JMenuItem) c).getText())) {
                StringBuilder out = new StringBuilder();
                for (java.awt.Component p : c instanceof javax.swing.JMenu ? ((javax.swing.JMenu) c).getMenuComponents() : new java.awt.Component[0]) {
                    out.append(' ').append(((javax.swing.JMenuItem) p).getText());
                }
                return out.toString().trim();
            }
        }
        return "-";
    }
}
