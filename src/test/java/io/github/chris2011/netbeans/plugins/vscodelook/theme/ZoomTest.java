package io.github.chris2011.netbeans.plugins.vscodelook.theme;

import static org.junit.Assert.assertEquals;

import io.github.chris2011.netbeans.plugins.vscodelook.settings.Settings;
import org.junit.After;
import org.junit.Test;

/** Steps of the zoom and sizes with it. */
public class ZoomTest {

    @After
    public void tearDown() {
        Settings.prefs().remove(Zoom.PERCENT);
    }

    @Test
    public void steps() {
        assertEquals(110, Zoom.next(100, 1));
        assertEquals(90, Zoom.next(100, -1));
        assertEquals("from a value of the user's own", 125, Zoom.next(115, 1));
        assertEquals(110, Zoom.next(115, -1));
        assertEquals("not larger", 200, Zoom.next(200, 1));
        assertEquals("not smaller", 70, Zoom.next(70, -1));
    }

    @Test
    public void sizes() {
        assertEquals(16, Zoom.scale(16));
        Settings.prefs().putInt(Zoom.PERCENT, 150);
        assertEquals(24, Zoom.scale(16));
        assertEquals(19.5f, Zoom.scale(13f), 0.001f);
        Settings.prefs().put(Zoom.PERCENT, "nonsense");
        assertEquals(16, Zoom.scale(16));
    }
}
