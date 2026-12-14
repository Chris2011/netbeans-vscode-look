package io.github.chris2011.netbeans.plugins.vscodelook.palette;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PaletteSearchBoxTest {

    /** Only the drawn box is clickable; the free title bar width around it is not. */
    @Test
    public void onlyTheBoxTakesTheMouse() {
        PaletteSearchBox box = new PaletteSearchBox();
        box.setSize(1200, 30);
        java.awt.Rectangle r = box.box();
        assertTrue(box.contains(r.x + r.width / 2, r.y + r.height / 2));
        assertFalse(box.contains(5, 15));
        assertFalse(box.contains(1195, 15));
        assertFalse(box.contains(r.x - 2, r.y + r.height / 2));
    }
}
