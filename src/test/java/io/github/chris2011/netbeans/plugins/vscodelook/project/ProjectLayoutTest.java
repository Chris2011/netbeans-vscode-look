package io.github.chris2011.netbeans.plugins.vscodelook.project;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

/** The areas of a project window: editors, panel below, panel at the right. */
public class ProjectLayoutTest {

    private static final String[] KEYS = {"output", "terminal", "notifications", "bottom.visible", "right.visible", "bottom.size", "right.size",
        "output.open", "terminal.open", "notifications.open", "bottom.minimized", "right.minimized"};

    @Before
    @After
    public void clean() {
        Assume.assumeFalse("needs a display", java.awt.GraphicsEnvironment.isHeadless());
        for (String k : KEYS) {
            Settings.prefs().remove("projectLayout." + k);
        }
    }

    @Test
    public void areasTabsAndEmptyEditor() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            ProjectLayout l = new ProjectLayout();
            l.setEditors(new JLabel("tabs"));
            assertEquals("empty editor; BOTTOM Output, Terminal, Notifications; (RIGHT) ", l.report());
            l.showFiles(true);
            assertTrue(l.report().startsWith("files;"));

            l.moveTool(ProjectLayout.OUTPUT, ProjectLayout.Place.RIGHT);
            assertEquals("files; BOTTOM Terminal, Notifications; RIGHT Output", l.report());
            assertTrue(l.isShown(ProjectLayout.OUTPUT));
            l.moveTool(ProjectLayout.NOTIFICATIONS, ProjectLayout.Place.RIGHT);
            l.moveTool(ProjectLayout.TERMINAL, ProjectLayout.Place.RIGHT);
            assertFalse("an area without tabs goes", l.isVisible(ProjectLayout.Place.BOTTOM));
            l.setVisible(ProjectLayout.Place.RIGHT, false);
            assertFalse(l.isShown(ProjectLayout.TERMINAL));
            l.terminal.open(); // Ctrl+`
            assertTrue("its area opens with it", l.isShown(ProjectLayout.TERMINAL));
            l.dispose();

            ProjectLayout next = new ProjectLayout(); // another window, or after a restart
            assertEquals("empty editor; (BOTTOM) ; RIGHT Output, Terminal, Notifications", next.report());
            next.dispose();
        });
    }

    /** As in the main window: X closes a tab, the dash minimizes the area to a bar at the bottom. */
    @Test
    public void tabsCloseAndAreasMinimize() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            ProjectLayout l = new ProjectLayout();
            l.moveTool(ProjectLayout.NOTIFICATIONS, ProjectLayout.Place.RIGHT);
            l.close(ProjectLayout.OUTPUT);
            assertEquals("empty editor; BOTTOM Terminal; RIGHT Notifications", l.report());
            l.show(ProjectLayout.OUTPUT); // Window > Output, or a run writes to it
            assertTrue(l.isShown(ProjectLayout.OUTPUT));
            l.close(ProjectLayout.OUTPUT);
            l.close(ProjectLayout.TERMINAL);
            assertFalse("an area without tabs goes", l.isVisible(ProjectLayout.Place.BOTTOM));
            l.toggle(ProjectLayout.Place.BOTTOM);
            assertEquals("its button brings the tabs back", "empty editor; BOTTOM Output, Terminal; RIGHT Notifications", l.report());

            l.minimize(ProjectLayout.Place.BOTTOM);
            l.minimize(ProjectLayout.Place.RIGHT);
            assertEquals(java.util.List.of("Output", "Terminal", "Notifications"), l.minimizedTabs());
            l.pressMinimized("Terminal");
            assertTrue("back with that tab", l.isShown(ProjectLayout.TERMINAL));
            assertEquals(java.util.List.of("Notifications"), l.minimizedTabs());
            l.dispose();

            ProjectLayout next = new ProjectLayout(); // after a restart
            assertEquals("empty editor; BOTTOM Output, Terminal; RIGHT minimized Notifications", next.report());
            next.close(ProjectLayout.NOTIFICATIONS); // its number changes while it is closed
            next.dispose();
            ProjectLayout closed = new ProjectLayout();
            assertEquals("empty editor; BOTTOM Output, Terminal; (RIGHT) ", closed.report());
            assertTrue(closed.minimizedTabs().isEmpty());
            closed.dispose();
        });
    }

    @Test
    public void aWindowWithoutProjectsShowsTheStartPage() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            ProjectLayout l = new ProjectLayout();
            l.showStart(true);
            assertTrue(l.report(), l.report().startsWith("start page;"));
            l.showStart(false);
            assertTrue(l.report(), l.report().startsWith("empty editor;"));
            l.showFiles(true);
            l.showStart(true);
            assertTrue("files hide the start page", l.report().startsWith("files;"));
            l.dispose();
        });
    }

    @Test
    public void startPageOffersStartAndRecent() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            StartPage page = new StartPage();
            page.fillRecent(java.util.List.of());
            java.util.List<String> texts = page.texts();
            assertTrue(texts.toString(), texts.containsAll(java.util.List.of("Start", "New Project...", "Open Project...",
                    "Recent", "No recent projects")));
        });
    }

    @Test
    public void sizesAreKept() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            ProjectLayout l = new ProjectLayout();
            l.moveTool(ProjectLayout.NOTIFICATIONS, ProjectLayout.Place.RIGHT);
            l.setSize(1200, 800);
            layout(l);
            int[] size = l.sizes();
            assertTrue("panel " + size[0] + ", right " + size[1], size[0] >= 200 && size[0] <= 300 && size[1] >= 280 && size[1] <= 340);
            l.dispose();
        });
    }

    private static void layout(java.awt.Container c) {
        c.doLayout();
        for (java.awt.Component child : c.getComponents()) {
            if (child instanceof java.awt.Container) {
                layout((java.awt.Container) child);
            }
        }
    }
}
