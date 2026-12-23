package io.github.chris2011.netbeans.plugins.vscodelook.groups;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import java.io.File;
import java.util.List;
import java.util.Set;
import java.util.prefs.Preferences;
import java.util.stream.Collectors;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.openide.util.NbPreferences;

/** Groups of projects as stored, and what the dialog makes of the input. */
public class ProjectGroupsTest {

    private static final File A = new File("a b").getAbsoluteFile();
    private static final File B = new File("b").getAbsoluteFile();
    private static final File C = new File("c").getAbsoluteFile();

    @Before
    @After
    public void clear() throws Exception {
        Settings.prefs().clear();
    }

    private static String names() {
        return ProjectGroups.all().stream().map(g -> g.name + g.dirs.stream().map(File::getName).collect(Collectors.toList())).collect(Collectors.joining(" "));
    }

    @Test
    public void projectsInSeveralGroups() {
        ProjectGroups.save(null, new ProjectGroups.Group(" one\ttab\n", "#112233", List.of(A, B)));
        ProjectGroups.save(null, new ProjectGroups.Group("two", "#445566", List.of(B)));
        assertEquals("one tab[a b, b] two[b]", names());
        ProjectGroups.change("two", List.of(A, C), true);
        ProjectGroups.change("two", List.of(B), false);
        assertEquals("one tab[a b, b] two[a b, c]", names());
        ProjectGroups.save("one tab", new ProjectGroups.Group("first", "#112233", List.of(C)));
        assertEquals("keeps its place", "first[c] two[a b, c]", names());
        ProjectGroups.delete("first");
        assertEquals("two[a b, c]", names());
        assertEquals("#445566", ProjectGroups.get("two").color);
        ProjectGroups.change("gone", List.of(A), true);
        assertNull(ProjectGroups.get("gone"));
    }

    @Test
    public void aCopyIsIndependent() {
        ProjectGroups.save(null, new ProjectGroups.Group("x", "#112233", List.of(A)));
        ProjectGroups.duplicate("x");
        ProjectGroups.duplicate("x");
        assertEquals("x[a b] x copy[a b] x copy 2[a b]", names());
        ProjectGroups.change("x copy", List.of(B), true);
        ProjectGroups.delete("x");
        assertEquals("x copy[a b, b] x copy 2[a b]", names());
    }

    @Test
    public void brokenLinesAreSkipped() {
        assertEquals(1, ProjectGroups.parse("no color\n\t#112233\nx\tred\ngood\t#112233").size());
    }

    @Test
    public void colorsAreGivenOnce() {
        String first = ProjectGroups.freeColor();
        ProjectGroups.save(null, new ProjectGroups.Group("x", first, List.of()));
        assertFalse(first.equals(ProjectGroups.freeColor()));
    }

    @Test
    public void groupsOfNetBeansAreTakenOver() throws Exception {
        Preferences theirs = NbPreferences.root().node("test/groups");
        theirs.node("g1").put("kind", "adHoc");
        theirs.node("g1").put("name", "Old one");
        theirs.node("g1").put("path", A.toURI() + " " + B.toURI() + "/");
        theirs.node("g2").put("kind", "directory");
        ProjectGroups.importFrom(theirs);
        ProjectGroups.importFrom(theirs);
        assertEquals("Old one[a b, b]", names());
        assertEquals(Set.of(A, B), ProjectGroups.get("Old one").dirs);
    }

    @Test
    public void dialog() {
        ProjectGroups.save(null, new ProjectGroups.Group("old", "#0B4F9E", List.of(C)));
        GroupPanel all = new GroupPanel(List.of(A, B), List.of());
        assertTrue("nothing selected: the whole workspace", all.whole.isSelected());
        assertFalse("no name yet", all.save.isEnabled());
        all.name.setText("old");
        assertFalse("taken", all.save.isEnabled());
        all.name.setText("workspace");
        assertFalse("the name of the default", all.save.isEnabled());
        all.name.setText("new");
        assertTrue(all.save.isEnabled());
        all.whole.doClick();
        assertTrue("an empty group", all.save.isEnabled());
        all.save();
        assertEquals("old[c] new[]", names());
        ProjectGroups.delete("new");

        GroupPanel some = new GroupPanel(List.of(A, B), List.of(B));
        assertFalse(some.whole.isSelected());
        some.name.setText("some");
        some.add(List.of(B, C));
        assertEquals("one that is not open, too", Set.of(B, C), some.entered().dirs);
        some.whole.doClick();
        some.whole.doClick();
        assertEquals("the tick is for the open ones only", Set.of(C), some.entered().dirs);
        some.add(List.of(B));
        some.save();
        assertEquals("old[c] some[b, c]", names());

        GroupPanel edit = new GroupPanel(List.of(A, B), List.of());
        edit.fill("old");
        assertEquals("old", edit.name.getText());
        assertEquals("the closed one, too", Set.of(C), edit.entered().dirs);
        edit.whole.doClick();
        edit.name.setText("renamed");
        edit.save();
        assertEquals("renamed[a b, b, c] some[b, c]", names());
    }
}
