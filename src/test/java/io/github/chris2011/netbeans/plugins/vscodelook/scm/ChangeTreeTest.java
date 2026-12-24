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
