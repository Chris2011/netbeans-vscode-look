package io.github.chris2011.netbeans.plugins.vscodelook.e2e;

import io.github.chris2011.netbeans.plugins.vscodelook.ActivityBarAccess;

import static io.github.chris2011.netbeans.plugins.vscodelook.e2e.Edt.click;
import static io.github.chris2011.netbeans.plugins.vscodelook.e2e.Edt.edt;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertSame;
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
import org.openide.windows.WindowManager;

/**
 * Real activity bar tabs, driven by MouseEvents (SPEC.md 2.2): a window item toggles its window,
 * dragging reorders the items and the order is saved.
 */
public class ActivityBarE2ETest {

    @Before
    public void setUp() throws Exception {
        Assume.assumeFalse("needs a display", GraphicsEnvironment.isHeadless());
        ActivityBarAccess.clearOptions();
    }

    @After
    public void tearDown() throws Exception {
        ActivityBarAccess.resetFinder();
        ActivityBarAccess.clearOptions();
    }

    @Test
    public void clickTogglesTheWindowOnAndOff() throws Exception {
        TopComponent window = edt(() -> {
            TopComponent tc = new TopComponent();
            tc.setName("Debugging");
            return tc;
        });
        String id = edt(() -> WindowManager.getDefault().findTopComponentID(window));
        ActivityBarAccess.findWindowsWith(wanted -> id.equals(wanted) ? window : null);
        JComponent tab = edt(() -> ActivityBarAccess.windowTab("Debugging", id));
        try {
            click(tab);
            assertTrue("first click opens", edt(window::isOpened));
            assertSame("and focuses", window, edt(() -> TopComponent.getRegistry().getActivated()));

            click(tab);
            assertFalse("second click closes", edt(window::isOpened));

            click(tab);
            assertTrue("third click opens again", edt(window::isOpened));
        } finally {
            edt(() -> {
                window.close();
                return null;
            });
        }
    }

    @Test
    public void draggingAnIconReordersAndSavesTheOrder() throws Exception {
        JComponent bar = edt(ActivityBarAccess::newBar);
        edt(() -> {
            bar.setSize(48, 600);
            bar.doLayout();
            ((Container) bar.getComponent(0)).doLayout();
            return null;
        });
        List<String> before = edt(() -> ActivityBarAccess.order(bar));
        JComponent first = edt(() -> ActivityBarAccess.topTab(bar, 0));

        edt(() -> {
            first.dispatchEvent(new MouseEvent(first, MouseEvent.MOUSE_PRESSED, 0, MouseEvent.BUTTON1_DOWN_MASK,
                    24, 24, 1, false, MouseEvent.BUTTON1));
            first.dispatchEvent(new MouseEvent(first, MouseEvent.MOUSE_DRAGGED, 0, MouseEvent.BUTTON1_DOWN_MASK,
                    24, 48 * 2 + 10, 0, false, MouseEvent.NOBUTTON));
            first.dispatchEvent(new MouseEvent(first, MouseEvent.MOUSE_RELEASED, 0, 0,
                    24, 48 * 2 + 10, 1, false, MouseEvent.BUTTON1));
            return null;
        });

        List<String> after = edt(() -> ActivityBarAccess.order(bar));
        assertNotEquals(before, after);
        assertEquals("first item now third", before.get(0), after.get(2));
        assertEquals("order saved", after, ActivityBarAccess.savedOrder());
    }
}
