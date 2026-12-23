package io.github.chris2011.netbeans.plugins.vscodelook.sidebar.sections;

import io.github.chris2011.netbeans.plugins.vscodelook.ActivityBarAccess;
import io.github.chris2011.netbeans.plugins.vscodelook.contrib.Contributions;
import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.util.List;
import java.util.Map;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

/** Movable side bar sections (SPEC.md 2.3b): order per view, moving between views, drop targets. */
public class SectionLayoutTest {

    @Before
    public void setUp() throws Exception {
        Settings.prefs().clear();
        ActivityBarAccess.useViews("explorer", "scm", "services");
        SectionLayout.definitions = () -> Map.of(
                "explorer", List.of(section("explorer.projects"), section("explorer.files"), section("explorer.favorites")),
                "services", List.of(section("services.nodes")));
        SectionLayout.reset();
    }

    @After
    public void tearDown() throws Exception {
        Settings.prefs().clear();
        SectionLayout.reset();
    }

    private static Contributions.Section section(String key) {
        return new Contributions.Section(key, key, true, () -> new JLabel(key));
    }

    @Test
    public void defaultsAreTheHomes() {
        assertEquals(List.of("explorer.projects", "explorer.files", "explorer.favorites"), SectionLayout.keys("explorer"));
        assertEquals(List.of(), SectionLayout.keys("scm"));
        assertEquals(List.of("services.nodes"), SectionLayout.keys("services"));
    }

    @Test
    public void reorderWithinAView() {
        SectionLayout.move("explorer.favorites", "explorer", 0);
        assertEquals(List.of("explorer.favorites", "explorer.projects", "explorer.files"), SectionLayout.keys("explorer"));
        // dropping below the next section: the index counts the dragged section itself
        SectionLayout.move("explorer.favorites", "explorer", 2);
        assertEquals(List.of("explorer.projects", "explorer.favorites", "explorer.files"), SectionLayout.keys("explorer"));
        SectionLayout.move("explorer.projects", "explorer", 99);
        assertEquals(List.of("explorer.favorites", "explorer.files", "explorer.projects"), SectionLayout.keys("explorer"));
    }

    @Test
    public void moveToAnotherViewAndBack() {
        SectionLayout.move("explorer.files", "scm", 0);
        assertEquals(List.of("explorer.files"), SectionLayout.keys("scm"));
        assertEquals(List.of("explorer.projects", "explorer.favorites"), SectionLayout.keys("explorer"));
        assertEquals("scm", SectionLayout.viewOf("explorer.files"));
        SectionLayout.move("explorer.files", "explorer", 1);
        assertEquals(List.of("explorer.projects", "explorer.files", "explorer.favorites"), SectionLayout.keys("explorer"));
        assertEquals(List.of(), SectionLayout.keys("scm"));
    }

    @Test
    public void unknownKeysAreDroppedAndNewSectionsAppear() {
        Settings.prefs().put("sections.explorer", "gone,explorer.favorites,explorer.projects");
        // explorer.files is in no stored list: it shows in its home after the stored ones
        assertEquals(List.of("explorer.favorites", "explorer.projects", "explorer.files"), SectionLayout.keys("explorer"));
    }

    @Test
    public void composeShowsOwnContentFirstThenSections() throws Exception {
        SectionLayout.move("explorer.files", "scm", 0);
        Sections scm = onEdt(() -> SectionLayout.compose("scm", "Source Control", new JLabel("scm view")));
        assertEquals("view.scm", ((Section) scm.getComponent(0)).key);
        assertEquals("explorer.files", ((Section) scm.getComponent(1)).key);
    }

    @Test
    public void dropTargetIsTheStackUnderThePointer() throws Exception {
        Assume.assumeFalse("needs a display", GraphicsEnvironment.isHeadless());
        JFrame frame = onEdt(() -> {
            JFrame f = new JFrame();
            JPanel content = new JPanel(new java.awt.BorderLayout());
            content.add(SectionLayout.compose("explorer", "Explorer", null));
            f.setContentPane(content);
            f.setSize(300, 600);
            f.setVisible(true);
            return f;
        });
        try {
            SwingUtilities.invokeAndWait(() -> { });
            Sections stack = onEdt(() -> (Sections) frame.getContentPane().getComponent(0));
            SectionDrag.Target top = onEdt(() -> SectionDrag.targetAt(frame.getRootPane(),
                    SwingUtilities.convertPoint(stack, 10, 2, frame.getRootPane())));
            assertNotNull(top);
            assertSame(stack, top.stack);
            assertEquals(0, top.index);
            SectionDrag.Target bottom = onEdt(() -> SectionDrag.targetAt(frame.getRootPane(),
                    SwingUtilities.convertPoint(stack, 10, stack.getHeight() - 2, frame.getRootPane())));
            assertEquals(3, bottom.index);
            int line = onEdt(() -> stack.lineY(1));
            assertTrue(line > 0 && line < stack.getHeight());
            Point outside = new Point(-50, -50);
            assertEquals(null, onEdt(() -> SectionDrag.targetAt(frame.getRootPane(), outside)));
        } finally {
            onEdt(() -> {
                frame.dispose();
                return null;
            });
        }
    }

    @Test
    public void localOrderInsideOneStackIsSavedAndKeptOnRebuild() throws Exception {
        java.util.List<String> order = onEdt(() -> {
            Sections s = new Sections(false).localOrder("order.test");
            s.add("a", "A", new JLabel("a"), true);
            s.add("b", "B", new JLabel("b"), true);
            s.add("c", "C", new JLabel("c"), true);
            s.moveLocal("c", 0);
            return s.keys();
        });
        assertEquals(List.of("c", "a", "b"), order);
        java.util.List<String> rebuilt = onEdt(() -> { // like Source Control after a refresh
            Sections s = new Sections(false).localOrder("order.test");
            s.add("a", "A", new JLabel("a"), true);
            s.add("b", "B", new JLabel("b"), true);
            s.add("c", "C", new JLabel("c"), true);
            s.moveLocal("a", 3); // to the end: index counts the dragged section itself
            return s.keys();
        });
        assertEquals(List.of("c", "b", "a"), rebuilt);
    }

    private static <T> T onEdt(java.util.concurrent.Callable<T> c) throws Exception {
        Object[] out = new Object[1];
        Exception[] err = new Exception[1];
        SwingUtilities.invokeAndWait(() -> {
            try {
                out[0] = c.call();
            } catch (Exception ex) {
                err[0] = ex;
            }
        });
        if (err[0] != null) {
            throw err[0];
        }
        @SuppressWarnings("unchecked")
        T t = (T) out[0];
        return t;
    }

    @Test
    public void aSectionAloneKeepsAHeaderToDragItBy() throws Exception {
        String id = CustomViews.create("explorer.files", "projects");
        Settings.setExpanded("explorer.files", false);
        Section alone = onEdt(() -> (Section) SectionLayout.compose(id, "Files", null).getComponent(0));
        assertTrue(alone.header.isVisible());
        assertTrue("always open", alone.content.isVisible());
        Section search = onEdt(() -> (Section) SectionLayout.compose("scm", "Source Control", new JLabel("own")).getComponent(0));
        assertTrue("content of the view itself stays", !search.header.isVisible());
        // its view got another section, and it leaves for one of its own again
        SectionLayout.move("explorer.favorites", id, 1);
        String second = CustomViews.create("explorer.files", "projects");
        assertEquals(List.of("explorer.files"), SectionLayout.keys(second));
        assertEquals(List.of("explorer.favorites"), SectionLayout.keys(id));
        SectionLayout.move("explorer.files", "explorer", 99);
        SectionLayout.move("explorer.favorites", "explorer", 99);
        assertTrue(CustomViews.items().isEmpty());
    }

    @Test
    public void droppedOnTheActivityBarASectionBecomesAViewWithItsGroupsIcon() {
        String id = CustomViews.create("explorer.files", "projects");
        assertTrue(io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar.VIEWS.containsKey(id));
        assertEquals(List.of("explorer.files"), SectionLayout.keys(id));
        assertEquals(List.of("explorer.projects", "explorer.favorites"), SectionLayout.keys("explorer"));
        io.github.chris2011.netbeans.plugins.vscodelook.activitybar.ActivityItem item = CustomViews.items().get(0);
        assertEquals("projects", item.icon);
        assertEquals("explorer.files", item.name);
        assertEquals(id, item.viewId);
        // its last section leaves: the view goes
        SectionLayout.move("explorer.files", "explorer", 99);
        assertTrue(CustomViews.items().isEmpty());
        assertTrue(!io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBar.VIEWS.containsKey(id));
    }
}
