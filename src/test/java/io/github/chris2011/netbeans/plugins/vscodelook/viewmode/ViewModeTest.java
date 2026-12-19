package io.github.chris2011.netbeans.plugins.vscodelook.viewmode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.awt.Insets;
import java.awt.Rectangle;
import org.junit.Test;

/** Viewing modes: which one follows, where an area is, margins of the centered text. */
public class ViewModeTest {

    @Test
    public void choosingAModeAgainLeavesIt() {
        assertEquals(ViewMode.ZEN, ViewModes.next(null, ViewMode.ZEN));
        assertNull(ViewModes.next(ViewMode.ZEN, ViewMode.ZEN));
        assertNull("the editor-only button ends every mode with only the editor", ViewModes.next(ViewMode.ZEN, ViewMode.EDITOR_ONLY));
        assertNull("Alt+Shift+Enter ends every full screen", ViewModes.next(ViewMode.PRESENTATION, ViewMode.FULL_SCREEN));
        assertEquals("from one to the other", ViewMode.ZEN, ViewModes.next(ViewMode.EDITOR_ONLY, ViewMode.ZEN));
        assertEquals(ViewMode.EDITOR_ONLY, ViewModes.next(ViewMode.FULL_SCREEN, ViewMode.EDITOR_ONLY));
    }

    @Test
    public void areasOfTheMainWindow() {
        assertEquals(ViewWindow.Area.BOTTOM, MainWindowView.areaOf(new Rectangle(490, 660, 1420, 300), 1920, 950));
        assertEquals(ViewWindow.Area.RIGHT, MainWindowView.areaOf(new Rectangle(1500, 40, 400, 900), 1920, 950));
        assertEquals("right of the panel", ViewWindow.Area.RIGHT, MainWindowView.areaOf(new Rectangle(1300, 660, 600, 290), 1920, 950));
        assertEquals(ViewWindow.Area.LEFT, MainWindowView.areaOf(new Rectangle(50, 40, 430, 900), 1920, 950));
        assertNull(MainWindowView.areaOf(new Rectangle(490, 40, 900, 600), 1920, 950));
    }

    @Test
    public void marginsAndCompactSizes() {
        assertEquals(300, ViewModes.margin(1600, 1000));
        assertEquals("a narrow window has none", 0, ViewModes.margin(800, 1000));
        assertEquals(new Insets(3, 10, 3, 10), CompactMode.smaller(new Insets(6, 12, 6, 12)));
    }
}
