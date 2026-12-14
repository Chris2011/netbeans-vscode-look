package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.ActivityBarAccess;

import static io.github.chris2011.netbeans.plugins.vscodelook.e2e.Edt.click;
import static io.github.chris2011.netbeans.plugins.vscodelook.e2e.Edt.edt;
import static io.github.chris2011.netbeans.plugins.vscodelook.e2e.Edt.mouse;
import static io.github.chris2011.netbeans.plugins.vscodelook.e2e.Edt.waitFor;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.event.MouseEvent;
import java.util.List;
import javax.swing.JComponent;
import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;
import org.openide.windows.TopComponent;

/**
 * The side bar with real activity bar tabs and MouseEvents (SPEC.md 2.1, 2.2, 2.3): click toggles, one view at a time,
 * the "several views" option stacks them, hover opens only with its option, sections collapse and remember it.
 */
public class SideBarE2ETest {

    private TopComponent sideBar;

    @Before
    public void setUp() throws Exception {
        Assume.assumeFalse("needs a display", GraphicsEnvironment.isHeadless());
        ActivityBarAccess.clearOptions();
        ActivityBarAccess.useViews("explorer", "search", "scm");
        sideBar = edt(ActivityBarAccess::newSideBar);
        String id = ActivityBarAccess.sideBarId();
        ActivityBarAccess.findWindowsWith(wanted -> id.equals(wanted) ? sideBar : null);
    }

    @After
    public void tearDown() throws Exception {
        if (sideBar != null) {
            edt(() -> {
                sideBar.close();
                return null;
            });
        }
        ActivityBarAccess.resetFinder();
        ActivityBarAccess.clearOptions();
    }

    @Test
    public void clickTogglesAndShowsOneViewAtATime() throws Exception {
        JComponent explorer = edt(() -> ActivityBarAccess.viewTab("Explorer", "explorer"));
        JComponent search = edt(() -> ActivityBarAccess.viewTab("Search", "search"));

        click(explorer);
        assertTrue(edt(sideBar::isOpened));
        assertEquals(List.of("explorer"), ActivityBarAccess.shownViews(sideBar));

        click(search);
        assertEquals("search replaces explorer", List.of("search"), ActivityBarAccess.shownViews(sideBar));

        click(search);
        assertFalse("click on the shown view closes the side bar", edt(sideBar::isOpened));
    }

    @Test
    public void sideBarWindowReplacesTheViewInSingleMode() throws Exception {
        TopComponent debugging = edt(() -> {
            TopComponent tc = new TopComponent();
            tc.setName("Debugging");
            return tc;
        });
        String debugId = edt(() -> org.openide.windows.WindowManager.getDefault().findTopComponentID(debugging));
        String barId = ActivityBarAccess.sideBarId();
        ActivityBarAccess.findWindowsWith(w -> barId.equals(w) ? sideBar : debugId.equals(w) ? debugging : null);
        JComponent explorer = edt(() -> ActivityBarAccess.viewTab("Explorer", "explorer"));
        JComponent debug = edt(() -> ActivityBarAccess.sideBarWindowTab("Debugging", debugId));
        try {
            click(explorer);
            click(debug);
            assertTrue(edt(debugging::isOpened));
            assertFalse("the view makes room", edt(sideBar::isOpened));
        } finally {
            edt(() -> {
                debugging.close();
                return null;
            });
        }
    }

    @Test
    public void severalViewsOptionStacksThem() throws Exception {
        ActivityBarAccess.setOption(ActivityBarAccess.multipleViews(), true);
        JComponent explorer = edt(() -> ActivityBarAccess.viewTab("Explorer", "explorer"));
        JComponent search = edt(() -> ActivityBarAccess.viewTab("Search", "search"));

        click(explorer);
        click(search);
        assertEquals(List.of("explorer", "search"), ActivityBarAccess.shownViews(sideBar));

        click(explorer);
        assertEquals("only explorer is hidden", List.of("search"), ActivityBarAccess.shownViews(sideBar));
        assertTrue(edt(sideBar::isOpened));
    }

    @Test
    public void hoverOpensOnlyWithTheOption() throws Exception {
        JComponent scm = edt(() -> ActivityBarAccess.viewTab("Source Control", "scm"));

        mouse(scm, MouseEvent.MOUSE_ENTERED);
        Thread.sleep(700);
        assertFalse("option off: hover does nothing", edt(sideBar::isOpened));
        mouse(scm, MouseEvent.MOUSE_EXITED);

        ActivityBarAccess.setOption(ActivityBarAccess.hoverOpens(), true);
        javax.swing.JFrame frame = edt(() -> { // the hover view lies over the window next to the bar
            javax.swing.JFrame f = new javax.swing.JFrame();
            javax.swing.JPanel column = new javax.swing.JPanel();
            column.add(scm);
            f.getContentPane().add(column, java.awt.BorderLayout.WEST);
            f.setSize(600, 400);
            f.setVisible(true);
            return f;
        });
        try {
            mouse(scm, MouseEvent.MOUSE_ENTERED);
            assertTrue("option on: hover shows the view over the editor",
                    waitFor(() -> "scm".equals(io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBarOverlay.view())));
            assertFalse("the side bar itself is not opened", edt(sideBar::isOpened));
        } finally {
            edt(() -> {
                io.github.chris2011.netbeans.plugins.vscodelook.sidebar.SideBarOverlay.close();
                frame.dispose();
                return null;
            });
        }
    }

    @Test
    public void sectionsCollapseAndRememberIt() throws Exception {
        JComponent sections = edt(() -> ActivityBarAccess.sections("t.projects", "Projects", "t.files", "Files"));
        JComponent files = edt(() -> (JComponent) ((Container) sections.getComponent(1)).getComponent(0));

        assertTrue(ActivityBarAccess.expanded("t.files"));
        click(files);
        assertFalse("header click collapses and is saved", ActivityBarAccess.expanded("t.files"));
        click(files);
        assertTrue(ActivityBarAccess.expanded("t.files"));
    }
}
