package io.github.chris2011.netbeans.plugins.vscodelook.project;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import org.junit.After;
import org.junit.Test;

/** Each window works with its own files (SPEC.md 3). */
public class ProjectScopeTest {

    private final File a = new File("/work/a").getAbsoluteFile();
    private final File b = new File("/work/b").getAbsoluteFile();

    @After
    public void clean() {
        ProjectWindows.windows().clear();
    }

    @Test
    public void aProjectWindowKnowsOnlyItsFilesAndTheMainWindowNotThose() {
        ProjectScope window = new ProjectScope("vscodeProject1");
        assertTrue("without project windows everything is in the main window", ProjectScope.MAIN.contains(new File(a, "x")));
        ProjectWindows.windows().put("vscodeProject1", java.util.Set.of(a));
        assertTrue(window.contains(new File(a, "src/X.java")));
        assertFalse(window.contains(new File(b, "src/X.java")));
        assertFalse("a folder that only starts with the same letters", window.contains(new File(a.getPath() + "b/X.java")));
        assertFalse(window.contains(null));
        assertFalse(ProjectScope.MAIN.contains(new File(a, "src/X.java")));
        assertTrue(ProjectScope.MAIN.contains(new File(b, "src/X.java")));
        assertTrue("files of no project are in the main window", ProjectScope.MAIN.contains(new File("/tmp/note.txt")));
    }

    @Test
    public void aWindowCanHaveSeveralProjectsOrNone() {
        File c = new File("/work/c").getAbsoluteFile();
        ProjectScope two = new ProjectScope("vscodeProject1");
        ProjectScope none = new ProjectScope("vscodeProject2");
        ProjectWindows.windows().put("vscodeProject1", java.util.Set.of(a, b));
        ProjectWindows.windows().put("vscodeProject2", java.util.Set.of());
        assertTrue(two.contains(new File(a, "X.java")) && two.contains(new File(b, "X.java")));
        assertFalse(two.contains(new File(c, "X.java")));
        assertFalse("an empty window has no files", none.contains(new File(c, "X.java")));
        assertTrue(ProjectScope.MAIN.contains(new File(c, "X.java")));
        assertFalse(ProjectScope.MAIN.contains(new File(b, "X.java")));
        assertTrue(ProjectWindows.allDirs().equals(java.util.Set.of(a, b)));
    }

    @Test
    public void outsideAProjectWindowTheScopeIsTheMainWindow() {
        assertTrue(ProjectScope.of(new javax.swing.JLabel()) == ProjectScope.MAIN);
        assertTrue(ProjectScope.of(null) == ProjectScope.MAIN);
    }
}
